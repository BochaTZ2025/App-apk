package com.example.data.repository

import com.example.core.TradingStrategyEngine
import com.example.data.model.Candle
import com.example.data.model.InstrumentCatalog
import com.example.data.model.MarketInstrument
import com.example.data.model.TrendDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class MarketDataRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .build(),
    private val strategyConfigProvider: () -> com.example.data.model.StrategyConfig = {
        com.example.data.model.StrategyConfig()
    }
) {
    private data class InstrumentSpec(
        val symbol: String,
        val displayName: String,
        val fallbackPrice: Double,
        val decimals: Int,
        val pipSize: Double,
        val pipValuePerLotUsd: Double,
        val defaultSpreadPoints: Int,
        val volatility: Double,
        val yahooTickers: List<String>,
        val swissquotePair: Pair<String, String>? = null
    )

    private data class BidAskQuote(
        val bid: Double,
        val ask: Double,
        val source: String
    )

    private data class YahooChartResult(
        val candles: List<Candle>,
        val regularMarketPrice: Double?
    )

    private data class StrategyCandleContext(
        val m15Candles: List<Candle>,
        val h1Candles: List<Candle>,
        val h4Candles: List<Candle>,
        val d1Candles: List<Candle>
    )

    private val d1Cache = ConcurrentHashMap<String, Pair<Long, List<Candle>>>()
    private val strategyContextCache = ConcurrentHashMap<String, StrategyCandleContext>()

    private val specs: List<InstrumentSpec> = InstrumentCatalog.instruments.map { meta ->
        InstrumentSpec(
            symbol = meta.symbol,
            displayName = meta.displayName,
            fallbackPrice = meta.fallbackPrice,
            decimals = meta.decimals,
            pipSize = meta.pipSize,
            pipValuePerLotUsd = meta.pipValuePerLotUsd,
            defaultSpreadPoints = meta.defaultSpreadPoints,
            volatility = meta.volatility,
            yahooTickers = meta.yahooTickers,
            swissquotePair = meta.swissquotePair
        )
    }

    val supportedPairs: List<String> = specs.map { it.symbol }

    fun getCachedStrategyCandles(symbol: String): Triple<List<Candle>, List<Candle>, List<Candle>> {
        val ctx = strategyContextCache[symbol]
        return Triple(
            ctx?.m15Candles.orEmpty(),
            ctx?.h4Candles.orEmpty(),
            ctx?.d1Candles.orEmpty()
        )
    }

    fun observeLiveMarket(
        timeframeProvider: () -> String,
        refreshTrigger: () -> Long = { 0L }
    ): Flow<Map<String, MarketInstrument>> = flow {
        var currentTimeframe = timeframeProvider()
        var lastRefreshToken = refreshTrigger()
        var instruments = bootstrapAllInstruments(currentTimeframe)
        emit(instruments)

        var pollCycle = 0
        while (currentCoroutineContext().isActive) {
            delay(3000L)
            val requestedTf = timeframeProvider()
            val requestedRefresh = refreshTrigger()
            if (requestedTf != currentTimeframe || requestedRefresh != lastRefreshToken) {
                currentTimeframe = requestedTf
                lastRefreshToken = requestedRefresh
                instruments = bootstrapAllInstruments(currentTimeframe)
                emit(instruments)
                pollCycle = 0
                continue
            }

            pollCycle++
            // Poll real-time Bid/Ask quotes every 3 seconds; refresh full OHLC history every 60 seconds
            if (pollCycle % 20 == 0) {
                instruments = bootstrapAllInstruments(currentTimeframe)
            } else {
                val quotes = fetchAllLiveBidAskQuotes()
                if (quotes.isNotEmpty()) {
                    instruments = instruments.mapValues { (sym, inst) ->
                        val spec = specs.first { it.symbol == sym }
                        val quote = quotes[sym]
                        if (quote != null) {
                            applyLiveQuote(spec, inst, quote, currentTimeframe)
                        } else {
                            inst
                        }
                    }
                }
            }
            emit(instruments)
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun bootstrapAllInstruments(timeframe: String): Map<String, MarketInstrument> =
        coroutineScope {
            val quotesDeferred = async { fetchAllLiveBidAskQuotes() }
            val fallbackSpotsDeferred = async { fetchExchangeRateFallbackSpots() }

            val chartsBySymbol = specs.map { spec ->
                async {
                    spec.symbol to fetchBestCandles(spec.symbol, spec.yahooTickers, timeframe)
                }
            }.awaitAll().toMap()

            // Fetch real 1H history for true higher-timeframe (H1 & H4) trend calculation
            val h1BySymbol = if (timeframe != "H1" && timeframe != "H4") {
                specs.map { spec ->
                    async {
                        spec.symbol to fetchBestCandles(spec.symbol, spec.yahooTickers, "H1")
                    }
                }.awaitAll().toMap()
            } else {
                emptyMap()
            }

            // Fetch real M15 history for exact Asian Range (00:00-07:00 GMT) Breakout strategy
            val m15BySymbol = if (timeframe != "M15") {
                specs.map { spec ->
                    async {
                        spec.symbol to fetchBestCandles(spec.symbol, spec.yahooTickers, "M15")
                    }
                }.awaitAll().toMap()
            } else {
                emptyMap()
            }

            // Fetch/cache D1 history (2y / ~500 bars) for exact Daily 200 EMA calculation
            val nowMillis = System.currentTimeMillis()
            val d1BySymbol = if (timeframe != "D1") {
                specs.map { spec ->
                    async {
                        val cached = d1Cache[spec.symbol]
                        if (cached != null && (nowMillis - cached.first) < 15 * 60_000L && cached.second.size >= 200) {
                            spec.symbol to cached.second
                        } else {
                            val fetched = fetchBestCandles(spec.symbol, spec.yahooTickers, "D1")?.candles.orEmpty()
                            if (fetched.isNotEmpty()) {
                                d1Cache[spec.symbol] = nowMillis to fetched
                            }
                            spec.symbol to fetched
                        }
                    }
                }.awaitAll().toMap()
            } else {
                emptyMap()
            }

            val liveQuotes = quotesDeferred.await()
            val fallbackSpots = fallbackSpotsDeferred.await()

            val result = linkedMapOf<String, MarketInstrument>()
            for (spec in specs) {
                val chartRes = chartsBySymbol[spec.symbol]
                val h1ChartRes = h1BySymbol[spec.symbol]
                val m15ChartRes = m15BySymbol[spec.symbol]
                val rawD1Candles = if (timeframe == "D1") {
                    chartRes?.candles.orEmpty()
                } else {
                    d1BySymbol[spec.symbol].orEmpty()
                }
                val quote = liveQuotes[spec.symbol]
                val spotFromFallback = fallbackSpots[spec.symbol]

                val rawCandles = chartRes?.candles.orEmpty()
                val rawBid = quote?.bid ?: chartRes?.regularMarketPrice ?: spotFromFallback

                val adjustedCandles = shiftGoldFuturesBasisIfNeeded(spec.symbol, rawCandles, quote)
                val adjustedH1Candles = shiftGoldFuturesBasisIfNeeded(
                    spec.symbol,
                    h1ChartRes?.candles.orEmpty(),
                    quote
                )
                val adjustedM15Candles = shiftGoldFuturesBasisIfNeeded(
                    spec.symbol,
                    if (timeframe == "M15") rawCandles else m15ChartRes?.candles.orEmpty(),
                    quote
                )
                val adjustedD1Candles = shiftGoldFuturesBasisIfNeeded(spec.symbol, rawD1Candles, quote)

                val isLive = rawCandles.isNotEmpty() || quote != null || spotFromFallback != null
                val pointSize = 10.0.pow(-spec.decimals)
                val finalBid = rawBid ?: adjustedCandles.lastOrNull()?.close ?: 0.0
                val finalAsk = when {
                    quote != null -> quote.ask
                    finalBid > 0.0 -> finalBid + spec.defaultSpreadPoints * pointSize
                    else -> 0.0
                }
                val finalCandles = if (adjustedCandles.isNotEmpty() && finalBid > 0.0) {
                    mergeBidIntoLatestCandle(adjustedCandles, finalBid, timeframe)
                } else {
                    adjustedCandles
                }
                val effectiveH1 = when {
                    adjustedH1Candles.size >= 15 -> adjustedH1Candles
                    timeframe == "H1" -> finalCandles
                    else -> emptyList()
                }
                val effectiveH4 = when {
                    timeframe == "H4" -> finalCandles
                    effectiveH1.size >= 16 -> aggregateToH4(effectiveH1)
                    else -> emptyList()
                }
                val effectiveM15 = if (adjustedM15Candles.isNotEmpty() && finalBid > 0.0) {
                    mergeBidIntoLatestCandle(adjustedM15Candles, finalBid, "M15")
                } else {
                    adjustedM15Candles
                }
                strategyContextCache[spec.symbol] = StrategyCandleContext(
                    m15Candles = effectiveM15,
                    h1Candles = effectiveH1,
                    h4Candles = effectiveH4,
                    d1Candles = adjustedD1Candles
                )

                val sourceLabel = when {
                    rawCandles.isNotEmpty() && quote != null -> "MT5 Spot + OHLC"
                    rawCandles.isNotEmpty() -> "Live Market OHLC"
                    quote != null -> "Live Spot Feed"
                    spotFromFallback != null -> "FX Reference Rate"
                    else -> "Offline"
                }

                result[spec.symbol] = buildInstrument(
                    spec = spec,
                    candles = finalCandles,
                    h1ReferenceCandles = effectiveH1,
                    h4ReferenceCandles = effectiveH4,
                    m15ReferenceCandles = effectiveM15,
                    d1ReferenceCandles = adjustedD1Candles,
                    bidPrice = finalBid,
                    askPrice = finalAsk,
                    isLive = isLive,
                    timeframe = timeframe,
                    dataSourceLabel = sourceLabel
                )
            }
            result
        }

    private fun shiftGoldFuturesBasisIfNeeded(
        symbol: String,
        rawCandles: List<Candle>,
        quote: BidAskQuote?
    ): List<Candle> {
        if ((symbol != "XAUUSD" && symbol != "XAGUSD") || rawCandles.isEmpty() || quote == null) return rawCandles
        val lastClose = rawCandles.last().close
        val basis = quote.bid - lastClose
        return if (abs(basis) > lastClose * 0.002 && abs(basis) < lastClose * 0.05) {
            rawCandles.map { c ->
                c.copy(
                    open = c.open + basis,
                    high = c.high + basis,
                    low = c.low + basis,
                    close = c.close + basis
                )
            }
        } else {
            rawCandles
        }
    }

    private suspend fun fetchAllLiveBidAskQuotes(): Map<String, BidAskQuote> = coroutineScope {
        val fxQuotes = specs.filter { it.swissquotePair != null }.map { spec ->
            async {
                val (base, quoteCurrency) = spec.swissquotePair!!
                val quote = fetchSwissquoteQuote(base, quoteCurrency)
                spec.symbol to quote
            }
        }.awaitAll()

        val map = mutableMapOf<String, BidAskQuote>()
        for ((symbol, quote) in fxQuotes) {
            if (quote != null) map[symbol] = quote
        }
        map
    }

    private suspend fun fetchSwissquoteQuote(base: String, quote: String): BidAskQuote? =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url("https://forex-data-feed.swissquote.com/public-quotes/bboquotes/instrument/$base/$quote")
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.string() ?: return@withContext null
                    val arr = JSONArray(body)
                    for (i in 0 until arr.length()) {
                        val serverObj = arr.optJSONObject(i) ?: continue
                        val profiles = serverObj.optJSONArray("spreadProfilePrices") ?: continue
                        var chosen: JSONObject? = null
                        for (j in 0 until profiles.length()) {
                            val p = profiles.optJSONObject(j) ?: continue
                            val name = p.optString("spreadProfile", "")
                            if (name.equals("standard", ignoreCase = true) || chosen == null) {
                                chosen = p
                            }
                        }
                        if (chosen != null) {
                            val bid = chosen.optDouble("bid", Double.NaN)
                            val ask = chosen.optDouble("ask", Double.NaN)
                            if (!bid.isNaN() && !ask.isNaN() && bid > 0.0 && ask >= bid) {
                                return@withContext BidAskQuote(bid = bid, ask = ask, source = "Swissquote BBO")
                            }
                        }
                    }
                    null
                }
            } catch (_: Exception) {
                null
            }
        }

    private suspend fun fetchBestCandles(
        symbol: String,
        tickers: List<String>,
        timeframe: String
    ): YahooChartResult? {
        for (ticker in tickers) {
            val res = fetchYahooCandles(ticker, timeframe)
            if (res != null && res.candles.size >= 20) {
                return res
            }
        }
        val binanceSymbol = when (symbol) {
            "XAUUSD" -> "PAXGUSDT"
            "EURUSD" -> "EURUSDT"
            "GBPUSD" -> "GBPUSDT"
            "AUDUSD" -> "AUDUSDT"
            else -> null
        }
        if (binanceSymbol != null) {
            val bCandles = fetchBinanceCandles(binanceSymbol, timeframe)
            if (!bCandles.isNullOrEmpty()) {
                return YahooChartResult(
                    candles = bCandles,
                    regularMarketPrice = bCandles.lastOrNull()?.close
                )
            }
        }
        return null
    }

    private suspend fun fetchBinanceCandles(binanceSymbol: String, timeframe: String): List<Candle>? =
        withContext(Dispatchers.IO) {
            val interval = when (timeframe) {
                "M1" -> "1m"
                "M5" -> "5m"
                "M15" -> "15m"
                "M30" -> "30m"
                "H1" -> "1h"
                "H4" -> "4h"
                "D1" -> "1d"
                else -> "15m"
            }
            val limit = if (timeframe == "D1") 300 else 160
            try {
                val req = Request.Builder()
                    .url("https://api.binance.com/api/v3/klines?symbol=$binanceSymbol&interval=$interval&limit=$limit")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.string() ?: return@withContext null
                    val arr = JSONArray(body)
                    val list = ArrayList<Candle>(arr.length())
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONArray(i)
                        list.add(
                            Candle(
                                timestampSec = item.getLong(0) / 1000L,
                                open = item.getString(1).toDouble(),
                                high = item.getString(2).toDouble(),
                                low = item.getString(3).toDouble(),
                                close = item.getString(4).toDouble(),
                                volume = item.getString(5).toDouble()
                            )
                        )
                    }
                    list
                }
            } catch (_: Exception) {
                null
            }
        }

    private suspend fun fetchYahooCandles(
        ticker: String,
        timeframe: String
    ): YahooChartResult? = withContext(Dispatchers.IO) {
        val (interval, range) = when (timeframe) {
            "M1" -> "1m" to "1d"
            "M5" -> "5m" to "5d"
            "M15" -> "15m" to "5d"
            "M30" -> "30m" to "1mo"
            "H1" -> "1h" to "1mo"
            "H4" -> "1h" to "1mo"
            "D1" -> "1d" to "2y"
            else -> "15m" to "5d"
        }
        for (host in listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")) {
            try {
                val url = "https://$host/v8/finance/chart/$ticker?interval=$interval&range=$range"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string() ?: return@use
                    val chart = JSONObject(body).optJSONObject("chart") ?: return@use
                    val resultArr = chart.optJSONArray("result") ?: return@use
                    val first = resultArr.optJSONObject(0) ?: return@use

                val meta = first.optJSONObject("meta")
                val regPrice = meta?.optDouble("regularMarketPrice", Double.NaN)
                    ?.takeIf { !it.isNaN() && it > 0.0 }

                val timestamps = first.optJSONArray("timestamp") ?: return@use
                val quoteObj = first.optJSONObject("indicators")
                    ?.optJSONArray("quote")
                    ?.optJSONObject(0) ?: return@use

                val opens = quoteObj.optJSONArray("open") ?: return@use
                val highs = quoteObj.optJSONArray("high") ?: return@use
                val lows = quoteObj.optJSONArray("low") ?: return@use
                val closes = quoteObj.optJSONArray("close") ?: return@use
                val volumes = quoteObj.optJSONArray("volume")

                val rawCandles = ArrayList<Candle>(timestamps.length())
                for (i in 0 until timestamps.length()) {
                    if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) continue
                    val o = opens.optDouble(i, Double.NaN)
                    val h = highs.optDouble(i, Double.NaN)
                    val l = lows.optDouble(i, Double.NaN)
                    val c = closes.optDouble(i, Double.NaN)
                    if (o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN()) continue
                    if (o <= 0.0 || h <= 0.0 || l <= 0.0 || c <= 0.0) continue
                    val v = if (volumes != null && !volumes.isNull(i)) volumes.optDouble(i, 0.0) else 0.0
                    rawCandles.add(
                        Candle(
                            timestampSec = timestamps.getLong(i),
                            open = o,
                            high = max(h, max(o, c)),
                            low = min(l, min(o, c)),
                            close = c,
                            volume = if (v.isNaN() || v < 0.0) 0.0 else v
                        )
                    )
                }

                    val normalized = if (timeframe == "H4") {
                        aggregateToH4(rawCandles)
                    } else {
                        rawCandles
                    }
                    if (normalized.isNotEmpty()) {
                        val keepBars = if (timeframe == "D1") 320 else 160
                        return@withContext YahooChartResult(
                            candles = normalized.takeLast(keepBars),
                            regularMarketPrice = regPrice
                        )
                    }
                }
            } catch (_: Exception) {
                // Try next host
            }
        }
        null
    }

    private fun aggregateToH4(hourlyCandles: List<Candle>): List<Candle> {
        if (hourlyCandles.isEmpty()) return emptyList()
        val bucketSec = 14400L
        val grouped = LinkedHashMap<Long, MutableList<Candle>>()
        for (c in hourlyCandles) {
            val bucket = c.timestampSec - (c.timestampSec % bucketSec)
            grouped.getOrPut(bucket) { mutableListOf() }.add(c)
        }
        return grouped.entries.map { (bucketTs, bars) ->
            Candle(
                timestampSec = bucketTs,
                open = bars.first().open,
                high = bars.maxOf { it.high },
                low = bars.minOf { it.low },
                close = bars.last().close,
                volume = bars.sumOf { it.volume }
            )
        }
    }

    private suspend fun fetchExchangeRateFallbackSpots(): Map<String, Double> =
        withContext(Dispatchers.IO) {
            val spots = mutableMapOf<String, Double>()
            fun populateFromUsdRates(rates: JSONObject) {
                val eurPerUsd = rates.optDouble("EUR", 0.0)
                val gbpPerUsd = rates.optDouble("GBP", 0.0)
                val jpyPerUsd = rates.optDouble("JPY", 0.0)
                val audPerUsd = rates.optDouble("AUD", 0.0)
                val cadPerUsd = rates.optDouble("CAD", 0.0)
                val chfPerUsd = rates.optDouble("CHF", 0.0)
                val nzdPerUsd = rates.optDouble("NZD", 0.0)
                val xauPerUsd = rates.optDouble("XAU", 0.0)
                val xagPerUsd = rates.optDouble("XAG", 0.0)

                if (eurPerUsd > 0.0) spots["EURUSD"] = 1.0 / eurPerUsd
                if (gbpPerUsd > 0.0) spots["GBPUSD"] = 1.0 / gbpPerUsd
                if (jpyPerUsd > 0.0) spots["USDJPY"] = jpyPerUsd
                if (audPerUsd > 0.0) spots["AUDUSD"] = 1.0 / audPerUsd
                if (cadPerUsd > 0.0) spots["USDCAD"] = cadPerUsd
                if (chfPerUsd > 0.0) spots["USDCHF"] = chfPerUsd
                if (nzdPerUsd > 0.0) spots["NZDUSD"] = 1.0 / nzdPerUsd
                if (xauPerUsd > 0.0) spots["XAUUSD"] = 1.0 / xauPerUsd
                if (xagPerUsd > 0.0) spots["XAGUSD"] = 1.0 / xagPerUsd

                if (gbpPerUsd > 0.0 && jpyPerUsd > 0.0) spots["GBPJPY"] = (1.0 / gbpPerUsd) * jpyPerUsd
                if (eurPerUsd > 0.0 && jpyPerUsd > 0.0) spots["EURJPY"] = (1.0 / eurPerUsd) * jpyPerUsd
                if (eurPerUsd > 0.0 && gbpPerUsd > 0.0) spots["EURGBP"] = (1.0 / eurPerUsd) * gbpPerUsd
                if (audPerUsd > 0.0 && jpyPerUsd > 0.0) spots["AUDJPY"] = (1.0 / audPerUsd) * jpyPerUsd
                if (eurPerUsd > 0.0 && audPerUsd > 0.0) spots["EURAUD"] = (1.0 / eurPerUsd) * audPerUsd
                if (gbpPerUsd > 0.0 && audPerUsd > 0.0) spots["GBPAUD"] = (1.0 / gbpPerUsd) * audPerUsd
                if (nzdPerUsd > 0.0 && jpyPerUsd > 0.0) spots["NZDJPY"] = (1.0 / nzdPerUsd) * jpyPerUsd
            }

            try {
                val req = Request.Builder()
                    .url("https://api.frankfurter.app/latest?from=USD&to=EUR,GBP,JPY,AUD,CAD,CHF,NZD")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val rates = JSONObject(body).optJSONObject("rates")
                        if (rates != null) {
                            populateFromUsdRates(rates)
                        }
                    }
                }
            } catch (_: Exception) {
                // Try open.er-api.com below
            }
            if (spots.isEmpty()) {
                try {
                    val req = Request.Builder()
                        .url("https://open.er-api.com/v6/latest/USD")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            val rates = JSONObject(body).optJSONObject("rates")
                            if (rates != null) {
                                populateFromUsdRates(rates)
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Silent fallback
                }
            }
            spots
        }

    private fun timeframeSeconds(timeframe: String): Long = when (timeframe) {
        "M1" -> 60L
        "M5" -> 300L
        "M15" -> 900L
        "M30" -> 1800L
        "H1" -> 3600L
        "H4" -> 14400L
        "D1" -> 86400L
        else -> 900L
    }

    private fun mergeBidIntoLatestCandle(
        candles: List<Candle>,
        liveBid: Double,
        timeframe: String
    ): List<Candle> {
        if (candles.isEmpty()) return candles
        val tfSec = timeframeSeconds(timeframe)
        val nowSec = System.currentTimeMillis() / 1000L
        val currentBucket = nowSec - (nowSec % tfSec)
        val last = candles.last()
        val lastBucket = last.timestampSec - (last.timestampSec % tfSec)

        // Avoid huge synthetic spikes if last candle came from a delayed/closed feed far from spot
        val relDiff = abs(liveBid - last.close) / last.close.coerceAtLeast(1e-6)
        if (relDiff > 0.04) {
            return candles
        }

        val mutable = candles.toMutableList()
        if (currentBucket > lastBucket && (currentBucket - lastBucket) <= tfSec * 2) {
            val open = last.close
            mutable.add(
                Candle(
                    timestampSec = currentBucket,
                    open = open,
                    high = max(open, liveBid),
                    low = min(open, liveBid),
                    close = liveBid,
                    volume = 1.0
                )
            )
            if (mutable.size > 140) {
                mutable.removeAt(0)
            }
        } else {
            mutable[mutable.lastIndex] = last.copy(
                close = liveBid,
                high = max(last.high, liveBid),
                low = min(last.low, liveBid)
            )
        }
        return mutable
    }

    private fun applyLiveQuote(
        spec: InstrumentSpec,
        inst: MarketInstrument,
        quote: BidAskQuote,
        timeframe: String
    ): MarketInstrument {
        val updatedCandles = mergeBidIntoLatestCandle(inst.candles, quote.bid, timeframe)
        val cachedCtx = strategyContextCache[spec.symbol]
        val updatedM15 = if (cachedCtx != null && cachedCtx.m15Candles.isNotEmpty()) {
            mergeBidIntoLatestCandle(cachedCtx.m15Candles, quote.bid, "M15")
        } else {
            cachedCtx?.m15Candles.orEmpty()
        }
        return buildInstrument(
            spec = spec,
            candles = updatedCandles,
            h1ReferenceCandles = cachedCtx?.h1Candles.orEmpty(),
            h4ReferenceCandles = cachedCtx?.h4Candles.orEmpty(),
            m15ReferenceCandles = updatedM15,
            d1ReferenceCandles = cachedCtx?.d1Candles.orEmpty(),
            bidPrice = quote.bid,
            askPrice = quote.ask,
            isLive = true,
            timeframe = timeframe,
            dataSourceLabel = if (inst.dataSourceLabel.contains("OHLC")) "MT5 Spot + OHLC" else "Live Spot Feed"
        )
    }

    private fun buildInstrument(
        spec: InstrumentSpec,
        candles: List<Candle>,
        h1ReferenceCandles: List<Candle> = emptyList(),
        h4ReferenceCandles: List<Candle> = emptyList(),
        m15ReferenceCandles: List<Candle> = emptyList(),
        d1ReferenceCandles: List<Candle> = emptyList(),
        bidPrice: Double,
        askPrice: Double,
        isLive: Boolean,
        timeframe: String,
        dataSourceLabel: String
    ): MarketInstrument {
        val closes = candles.map { it.close }
        val ema20 = computeEma(closes, 20)
        val ema50 = computeEma(closes, 50)
        val rsi14 = computeRsi(closes, 14)
        val atr14Val = computeAtr(candles, 14)
        val lastRsiVal = rsi14.lastOrNull() ?: 50.0

        val changePct = if (candles.isNotEmpty() && bidPrice > 0.0) {
            val refIndex = (candles.size - 24).coerceAtLeast(0)
            val refOpen = candles[refIndex].open
            if (refOpen > 0.0) ((bidPrice - refOpen) / refOpen) * 100.0 else 0.0
        } else 0.0

        val h4Trend: TrendDirection
        val h1Trend: TrendDirection
        val m15Trend: TrendDirection
        val m5Trend: TrendDirection
        val confluenceScore: Int
        val obHigh: Double
        val obLow: Double
        val swingHighVal: Double
        val swingLowVal: Double
        val pattern: String

        if (candles.isNotEmpty() && bidPrice > 0.0) {
            val effectiveH1 = when {
                h1ReferenceCandles.size >= 15 -> h1ReferenceCandles
                timeframe == "H1" -> candles
                else -> emptyList()
            }
            val effectiveH4 = when {
                timeframe == "H4" || timeframe == "D1" -> candles
                effectiveH1.size >= 16 -> aggregateToH4(effectiveH1)
                else -> emptyList()
            }

            h4Trend = if (effectiveH4.size >= 8) {
                computeTrendFromSeries(effectiveH4, bidPrice)
            } else {
                computeTrendFromSeries(candles, bidPrice)
            }

            h1Trend = if (effectiveH1.size >= 8) {
                computeTrendFromSeries(effectiveH1, bidPrice)
            } else {
                computeTrendFromSeries(candles, bidPrice)
            }

            val lastEma20 = ema20.lastOrNull() ?: bidPrice
            val midEma = ema20.getOrElse((ema20.size - 6).coerceAtLeast(0)) { bidPrice }
            val shortSlope = bidPrice - (candles.getOrElse((candles.size - 4).coerceAtLeast(0)) { candles.first() }.close)

            m15Trend = when {
                bidPrice > lastEma20 && shortSlope > spec.pipSize -> TrendDirection.BULLISH
                bidPrice < lastEma20 && shortSlope < -spec.pipSize -> TrendDirection.BEARISH
                bidPrice > midEma && shortSlope > 0 -> TrendDirection.BULLISH
                bidPrice < midEma && shortSlope < 0 -> TrendDirection.BEARISH
                else -> TrendDirection.NEUTRAL
            }
            m5Trend = when {
                candles.last().close > candles.last().open && shortSlope >= 0 -> TrendDirection.BULLISH
                candles.last().close < candles.last().open && shortSlope <= 0 -> TrendDirection.BEARISH
                else -> TrendDirection.NEUTRAL
            }

            val trends = listOf(h4Trend, h1Trend, m15Trend, m5Trend)
            val bullCount = trends.count { it == TrendDirection.BULLISH }
            val bearCount = trends.count { it == TrendDirection.BEARISH }
            val alignedCount = max(bullCount, bearCount)
            val rsiBonus = when {
                bullCount > bearCount && lastRsiVal in 42.0..66.0 -> 5
                bearCount > bullCount && lastRsiVal in 34.0..58.0 -> 5
                else -> 0
            }
            val baseScore = when (alignedCount) {
                4 -> 90
                3 -> 78
                2 -> 60
                else -> 46
            }
            confluenceScore = (baseScore + rsiBonus).coerceIn(40, 97)

            val swingWindow = candles.takeLast(20)
            swingHighVal = swingWindow.maxOf { it.high }
            swingLowVal = swingWindow.minOf { it.low }
            val obCandle = if (bullCount >= bearCount) {
                swingWindow.filter { it.close < it.open }.minByOrNull { it.low } ?: swingWindow.first()
            } else {
                swingWindow.filter { it.close > it.open }.maxByOrNull { it.high } ?: swingWindow.first()
            }
            obHigh = obCandle.high
            obLow = obCandle.low
            pattern = when {
                alignedCount == 4 && bullCount == 4 -> "4/4 Bullish MTF + Demand OB"
                alignedCount == 4 && bearCount == 4 -> "4/4 Bearish MTF + Supply OB"
                bullCount >= 3 -> "Bullish BOS + Demand OB"
                bearCount >= 3 -> "Bearish CHoCH + Supply OB"
                else -> "Mixed Structure / Consolidation"
            }
        } else {
            h4Trend = TrendDirection.NEUTRAL
            h1Trend = TrendDirection.NEUTRAL
            m15Trend = TrendDirection.NEUTRAL
            m5Trend = TrendDirection.NEUTRAL
            confluenceScore = 0
            obHigh = 0.0
            obLow = 0.0
            swingHighVal = 0.0
            swingLowVal = 0.0
            pattern = if (isLive) "Live Spot Only (Syncing OHLC)" else "Offline — Waiting for Live Feed"
        }

        val pointSize = 10.0.pow(-spec.decimals)
        val spreadPoints = if (askPrice > 0.0 && bidPrice > 0.0) {
            ((askPrice - bidPrice) / pointSize).roundToInt().coerceAtLeast(0)
        } else 0

        val resolvedH1 = when {
            h1ReferenceCandles.size >= 15 -> h1ReferenceCandles
            timeframe == "H1" -> candles
            else -> emptyList()
        }
        val resolvedH4 = when {
            h4ReferenceCandles.isNotEmpty() -> h4ReferenceCandles
            timeframe == "H4" -> candles
            resolvedH1.size >= 16 -> aggregateToH4(resolvedH1)
            else -> emptyList()
        }
        val resolvedM15 = when {
            m15ReferenceCandles.isNotEmpty() -> m15ReferenceCandles
            timeframe == "M15" -> candles
            else -> emptyList()
        }
        val resolvedD1 = when {
            d1ReferenceCandles.isNotEmpty() -> d1ReferenceCandles
            timeframe == "D1" -> candles
            else -> emptyList()
        }

        val strategySignals = if (isLive && bidPrice > 0.0 && askPrice > 0.0) {
            TradingStrategyEngine.evaluateAll(
                activeCandles = candles,
                m15Candles = resolvedM15,
                h4Candles = resolvedH4,
                d1Candles = resolvedD1,
                timeframe = timeframe,
                bidPrice = bidPrice,
                askPrice = askPrice,
                spreadPoints = spreadPoints,
                decimals = spec.decimals,
                pipSize = spec.pipSize,
                config = strategyConfigProvider()
            )
        } else {
            emptyList()
        }

        return MarketInstrument(
            symbol = spec.symbol,
            displayName = spec.displayName,
            livePrice = bidPrice,
            bidPrice = bidPrice,
            askPrice = askPrice,
            spreadPoints = spreadPoints,
            changePct = changePct,
            decimals = spec.decimals,
            pipSize = spec.pipSize,
            pipValuePerStandardLotUsd = spec.pipValuePerLotUsd,
            candles = candles,
            ema20Series = ema20,
            ema50Series = ema50,
            rsi14Series = rsi14,
            orderBlockHigh = obHigh,
            orderBlockLow = obLow,
            detectedPattern = pattern,
            h4Trend = h4Trend,
            h1Trend = h1Trend,
            m15Trend = m15Trend,
            m5Trend = m5Trend,
            confluenceScore = confluenceScore,
            isLiveFeedConnected = isLive,
            timeframe = timeframe,
            dataSourceLabel = dataSourceLabel,
            atr14 = atr14Val,
            lastRsi14 = lastRsiVal,
            swingHigh = swingHighVal,
            swingLow = swingLowVal,
            strategySignals = strategySignals
        )
    }

    private fun computeTrendFromSeries(series: List<Candle>, spotPrice: Double): TrendDirection {
        if (series.size < 5) return TrendDirection.NEUTRAL
        val closes = series.map { it.close }
        val ema20 = computeEma(closes, 20).lastOrNull() ?: spotPrice
        val ema50 = computeEma(closes, 50).lastOrNull() ?: ema20
        val prevEma20 = computeEma(closes, 20).let { list ->
            list.getOrElse((list.size - 4).coerceAtLeast(0)) { ema20 }
        }
        return when {
            spotPrice > ema50 && ema20 >= ema50 && ema20 >= prevEma20 -> TrendDirection.BULLISH
            spotPrice < ema50 && ema20 <= ema50 && ema20 <= prevEma20 -> TrendDirection.BEARISH
            spotPrice > ema20 && ema20 > prevEma20 -> TrendDirection.BULLISH
            spotPrice < ema20 && ema20 < prevEma20 -> TrendDirection.BEARISH
            else -> TrendDirection.NEUTRAL
        }
    }

    private fun computeAtr(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size < 2) return 0.0
        val trs = ArrayList<Double>(candles.size - 1)
        for (i in 1 until candles.size) {
            val curr = candles[i]
            val prevClose = candles[i - 1].close
            val tr = max(
                curr.high - curr.low,
                max(abs(curr.high - prevClose), abs(curr.low - prevClose))
            )
            trs.add(tr)
        }
        val window = trs.takeLast(period)
        return if (window.isNotEmpty()) window.average() else 0.0
    }

    private fun computeEma(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1.0)
        val out = ArrayList<Double>(values.size)
        var ema = values.first()
        out.add(ema)
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            out.add(ema)
        }
        return out
    }

    private fun computeRsi(values: List<Double>, period: Int = 14): List<Double> {
        if (values.isEmpty()) return emptyList()
        val out = MutableList(values.size) { 50.0 }
        if (values.size <= period) return out

        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = values[i] - values[i - 1]
            if (diff >= 0) gainSum += diff else lossSum -= diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))

        for (i in (period + 1) until values.size) {
            val diff = values[i] - values[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }
}
