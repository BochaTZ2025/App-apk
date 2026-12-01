package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.CurrencySentiment
import com.example.data.model.CurrencyStrength
import com.example.data.model.EconomicEvent
import com.example.data.model.EntryAlert
import com.example.data.model.InstrumentCatalog
import com.example.data.model.MarketInstrument
import com.example.data.model.NewsArticle
import com.example.data.model.SignalOutcome
import com.example.data.model.TradeBias
import com.example.data.model.TradeSetup
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max

data class AiTpSlVerdict(
    val signalId: String,
    val detectedOutcome: SignalOutcome,
    val hitPrice: String,
    val confidence: Int,
    val reason: String
)

class AiVisionRepository {
    companion object {
        private const val TAG = "AiVisionRepo"
        private const val MODEL_NAME = "gemini-3.8-flash"
    }

    private val setupSchema = Schema.obj(
        properties = mapOf(
            "pair" to Schema.string("Detected currency pair, metal, or index such as XAUUSD, XAGUSD, EURUSD, GBPUSD, USDJPY, AUDUSD, USDCAD, USDCHF, NZDUSD, GBPJPY, EURJPY, EURGBP, AUDJPY, EURAUD, GBPAUD, NZDJPY, US30, NAS100, SPX500"),
            "timeframe" to Schema.string("Detected chart timeframe such as M5, M15, M30, H1, H4, D1"),
            "tradeType" to Schema.enumeration(
                values = listOf("SCALP", "DAY_TRADE", "SWING"),
                description = "Trade classification: SCALP (M1-M15), DAY_TRADE (M30-H1), or SWING (H4-D1)"
            ),
            "bias" to Schema.enumeration(
                values = listOf("BULLISH", "BEARISH", "CONSOLIDATION"),
                description = "Primary directional market bias"
            ),
            "confidence" to Schema.integer("Confidence score from 0 to 100"),
            "marketStructure" to Schema.string("Summary of HH/HL, LH/LL, BOS, or CHoCH market structure"),
            "entryZone" to Schema.string("Exact entry price or narrow price range"),
            "stopLoss" to Schema.string("Exact invalidation stop loss price"),
            "tp1" to Schema.string("First conservative take profit price"),
            "tp2" to Schema.string("Second extended take profit price"),
            "riskReward" to Schema.string("Calculated Risk-to-Reward ratio formatted like 1:2.8"),
            "slPips" to Schema.double("Stop loss distance in pips (positive number)"),
            "reasoning" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 concise Smart Money Concepts and Price Action technical confluence bullets"
            ),
            "invalidation" to Schema.string("Specific price action condition that invalidates this setup")
        )
    )

    private val sentimentSchema = Schema.obj(
        properties = mapOf(
            "currencies" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "currency" to Schema.enumeration(
                            listOf("USD", "EUR", "GBP", "JPY", "AUD", "CAD", "CHF", "NZD", "GOLD", "SILVER")
                        ),
                        "strength" to Schema.enumeration(listOf("STRONG", "NEUTRAL", "WEAK")),
                        "score" to Schema.integer("Directional macro strength score 0 to 100"),
                        "summary" to Schema.string("1-sentence macro/central bank driver summary")
                    )
                ),
                description = "Sentiment assessments for USD, EUR, GBP, JPY, AUD, CAD, CHF, NZD, GOLD, and SILVER"
            )
        )
    )

    private val tpSlVerificationSchema = Schema.obj(
        properties = mapOf(
            "results" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "signalId" to Schema.string("Exact ID of the evaluated active signal"),
                        "detectedOutcome" to Schema.enumeration(
                            values = listOf("ACTIVE", "TP1_HIT", "TP2_HIT", "SL_HIT", "BREAKEVEN_HIT"),
                            description = "Whether Take Profit 1, Take Profit 2, Stop Loss, Breakeven, or neither (ACTIVE) was hit based on live price and post-signal candles"
                        ),
                        "hitPrice" to Schema.string("Exact price at which TP1, TP2, SL, or BE was triggered, or current Bid price if ACTIVE"),
                        "confidence" to Schema.integer("Confidence 0 to 100 in this TP/SL verdict"),
                        "reason" to Schema.string("Concise 1-sentence reason referencing live price or post-signal candle high/low")
                    )
                ),
                description = "TP/SL status check results for each evaluated signal"
            )
        )
    )

    private val chartVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = setupSchema
                temperature = 0.2f
            }
        )
    }

    private val newsSentimentModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = sentimentSchema
                temperature = 0.2f
            }
        )
    }

    private val tpSlVerifierModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = tpSlVerificationSchema
                temperature = 0.1f
            }
        )
    }

    suspend fun analyzeChartImage(bitmap: Bitmap, pairHint: String? = null): TradeSetup {
        val scaledBitmap = scaleDownIfNeeded(bitmap, maxDim = 1440)
        val promptText = buildString {
            append(
                "You are an institutional Forex Technical Analyst specializing in Smart Money Concepts (SMC/ICT) and Price Action. " +
                    "Analyze this candlestick chart screenshot using the 5 core trading frameworks: " +
                    "(1) SMC/ICT (Liquidity Sweeps, BOS/CHoCH, Order Blocks, Fair Value Gaps), " +
                    "(2) Pure Price Action Support & Resistance (key levels, pin bars, engulfing candles), " +
                    "(3) London/NY Session Breakout & Retest, " +
                    "(4) 50/200 EMA Trend + RSI(14) Pullback Confluence, and " +
                    "(5) Killzone Momentum Scalping. " +
                    "Read the price axis accurately: NEVER give vague ranges like 'around 2300' — output exact price zones, " +
                    "explicit Stop Loss, TP1, and TP2 enforcing a minimum 1:2 Risk-to-Reward ratio for directional setups, " +
                    "SL distance in pips, concise confluence bullets naming the active strategy, and explicit invalidation criteria."
            )
            if (!pairHint.isNullOrBlank()) {
                append(" If the ticker label is cropped or unclear, use context hint '$pairHint'.")
            }
        }

        try {
            val response = withTimeout(60_000L) {
                chartVisionModel.generateContent(
                    content {
                        image(scaledBitmap)
                        text(promptText)
                    }
                )
            }
            val rawJson = response.text
                ?: throw IllegalStateException("AI Vision returned an empty response.")
            return parseTradeSetupJson(rawJson)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chart analysis timed out", e)
            throw IllegalStateException("Chart analysis timed out after 60 seconds. Please retry.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chart analysis failed", e)
            throw e
        }
    }

    suspend fun analyzeLiveChartMetrics(
        symbol: String,
        timeframe: String,
        bidPrice: Double,
        askPrice: Double,
        decimals: Int,
        pipSize: Double,
        recentCloses: List<Double>,
        ema20: Double,
        ema50: Double,
        atr14: Double,
        rsi14: Double,
        swingHigh: Double,
        swingLow: Double,
        obLow: Double,
        obHigh: Double,
        h4Trend: String,
        h1Trend: String,
        m15Trend: String,
        m5Trend: String,
        pattern: String,
        activeNewsWarning: String? = null,
        strategySummary: String = ""
    ): TradeSetup {
        val fmt = "%.${decimals}f"
        val atrPips = if (pipSize > 0.0) atr14 / pipSize else 0.0
        val newsLine = if (!activeNewsWarning.isNullOrBlank()) {
            "- RED-FOLDER NEWS ALERT: $activeNewsWarning (prefer CONSOLIDATION or wider SL / reduced risk)"
        } else {
            "- Economic News Risk: Clear of immediate 30-min Red-Folder lockout"
        }
        val strategyBlock = if (strategySummary.isNotBlank()) {
            "\n- Quantitative Rule-Engine Readouts (MQL5/Pine v5):\n$strategySummary"
        } else ""
        val prompt = """
            You are an institutional SMC & Price Action forex analyst generating a real-account execution plan for $symbol on $timeframe.
            Evaluate against the core institutional strategies (Scalp 8/21/50 EMA + ATR(14), Asian Range Breakout 00-07 GMT, MTF D1 200 EMA + H4 MACD/ADX(14), SMC/ICT Order Blocks & FVG, and Pure Price Action S&R):
            - Live Bid / Ask: ${fmt.format(bidPrice)} / ${fmt.format(askPrice)} (pip size: $pipSize)
            - Multi-Timeframe Trends: H4=$h4Trend | H1=$h1Trend | M15=$m15Trend | M5=$m5Trend
            - EMA-20 / EMA-50: ${fmt.format(ema20)} / ${fmt.format(ema50)}
            - RSI(14): ${"%.1f".format(rsi14)}
            - ATR(14): ${fmt.format(atr14)} (${"%.1f".format(atrPips)} pips)
            - 20-Bar Swing High / Low: ${fmt.format(swingHigh)} / ${fmt.format(swingLow)}
            - Nearest Order Block Zone: ${fmt.format(obLow)} - ${fmt.format(obHigh)}
            - Detected Structural Pattern: $pattern
            $newsLine$strategyBlock
            - Last 12 Candle Closes: ${recentCloses.takeLast(12).joinToString(", ") { fmt.format(it) }}
            Compute exact Entry Zone near live Bid/Ask, structural Stop Loss placed beyond swing/OB + ATR buffer (never arbitrary), TP1 & TP2 enforcing >= 1:2.0 Risk:Reward for directional trades, exact slPips, 3-5 confluence bullets referencing the indicators and triggered strategy rules above, and concrete invalidation criteria. If MTF structure conflicts or Red-Folder news makes direction unsafe, output CONSOLIDATION.
        """.trimIndent()

        try {
            val response = withTimeout(45_000L) {
                chartVisionModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: throw IllegalStateException("Live AI scan returned an empty response.")
            return parseTradeSetupJson(rawJson)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Live scan timed out", e)
            throw IllegalStateException("Live AI scan timed out. Please try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Live scan failed", e)
            throw e
        }
    }

    suspend fun analyzeMarketNewsSentiment(
        events: List<EconomicEvent>,
        forexNews: List<NewsArticle> = emptyList()
    ): List<CurrencySentiment> {
        val calendarDigest = if (events.isNotEmpty()) {
            events.take(15).joinToString("\n") { ev ->
                "- [${ev.currency} | ${ev.impact}] ${ev.title} (Actual: ${ev.actual}, Forecast: ${ev.forecast}, Prev: ${ev.previous})"
            }
        } else {
            "- No upcoming calendar releases loaded."
        }
        val headlinesDigest = if (forexNews.isNotEmpty()) {
            forexNews.take(10).joinToString("\n") { art ->
                "- [${art.source}] ${art.headline}"
            }
        } else {
            "- No live headlines loaded."
        }
        val prompt = """
            Analyze these REAL-TIME macroeconomic calendar releases and live Finnhub forex market headlines to compute
            directional currency strength and sentiment for USD, EUR, GBP, JPY, AUD, CAD, CHF, NZD, GOLD (XAU), and SILVER (XAG):
            
            ECONOMIC CALENDAR EVENTS:
            $calendarDigest
            
            LIVE FOREX NEWS HEADLINES:
            $headlinesDigest
            
            Return entries for USD, EUR, GBP, JPY, AUD, CAD, CHF, NZD, GOLD, and SILVER with strength (STRONG, NEUTRAL, WEAK), score 0..100, and concise 1-sentence fundamental rationale grounded in the provided data.
        """.trimIndent()

        try {
            val response = withTimeout(45_000L) {
                newsSentimentModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: throw IllegalStateException("AI Sentiment returned empty response.")
            val root = JSONObject(rawJson)
            val arr = root.getJSONArray("currencies")
            val result = mutableListOf<CurrencySentiment>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val currency = obj.optString("currency", "USD")
                val strengthRaw = obj.optString("strength", "NEUTRAL")
                val strength = CurrencyStrength.entries.firstOrNull {
                    it.name.equals(strengthRaw, ignoreCase = true)
                } ?: CurrencyStrength.NEUTRAL
                val score = obj.optInt("score", 50).coerceIn(0, 100)
                val summary = obj.optString("summary", "Balanced macro outlook.")
                result.add(CurrencySentiment(currency, strength, score, summary))
            }
            return result
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "News sentiment timed out", e)
            throw IllegalStateException("AI macro sentiment timed out. Please retry.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "News sentiment failed", e)
            throw e
        }
    }

    suspend fun verifyActiveSignalsTpSl(
        alerts: List<EntryAlert>,
        market: Map<String, MarketInstrument>
    ): List<AiTpSlVerdict> {
        val candidates = alerts.filter {
            val out = it.outcomeEnum
            (out == SignalOutcome.ACTIVE || out == SignalOutcome.TP1_HIT) &&
                it.biasEnum != TradeBias.CONSOLIDATION
        }.take(10)
        if (candidates.isEmpty()) return emptyList()

        val signalDigests = candidates.mapNotNull { alert ->
            val inst = market[alert.pair] ?: market.values.firstOrNull {
                alert.pair.contains(it.symbol, ignoreCase = true)
            } ?: return@mapNotNull null
            if (!inst.isLiveFeedConnected || inst.bidPrice <= 0.0) return@mapNotNull null

            val postBars = inst.candles
                .filter { (it.timestampSec * 1000L) >= alert.createdAtMillis }
                .takeLast(24)
            val highExtreme = postBars.maxOfOrNull { it.high }?.let { max(it, inst.bidPrice) } ?: inst.bidPrice
            val lowExtreme = postBars.minOfOrNull { it.low }?.let { kotlin.math.min(it, inst.bidPrice) } ?: inst.bidPrice
            val recentBarSummary = if (postBars.isNotEmpty()) {
                postBars.takeLast(8).joinToString(" | ") { b ->
                    "O:${inst.formatPrice(b.open)} H:${inst.formatPrice(b.high)} L:${inst.formatPrice(b.low)} C:${inst.formatPrice(b.close)}"
                }
            } else {
                "No closed candles since open; use live Bid=${inst.formatPrice(inst.bidPrice)} Ask=${inst.formatPrice(inst.askPrice)}"
            }
            val cType = InstrumentCatalog.classifyPair(alert.pair).label
            """
                - signalId=${alert.id} | pair=${alert.pair} ($cType) | currentStatus=${alert.outcome} | bias=${alert.bias} | breakevenProtected=${alert.isBreakevenProtected}
                  entry=${alert.entryZone} | stopLoss=${alert.stopLoss} | tp1=${alert.tp1} | tp2=${alert.tp2}
                  liveBid=${inst.formatPrice(inst.bidPrice)} | liveAsk=${inst.formatPrice(inst.askPrice)}
                  postSignalHigh=${inst.formatPrice(highExtreme)} | postSignalLow=${inst.formatPrice(lowExtreme)}
                  recentBars=[$recentBarSummary]
            """.trimIndent()
        }

        if (signalDigests.isEmpty()) return emptyList()

        val prompt = """
            You are an automated Trade Execution Auditor verifying whether live market prices or post-signal candles have hit Take Profit 1 (TP1), Take Profit 2 (TP2), Stop Loss (SL), or Breakeven (BE).
            Rules:
            - For BULLISH trades: TP1 is hit if postSignalHigh or liveBid >= tp1; TP2 is hit if postSignalHigh or liveBid >= tp2; SL (or BREAKEVEN_HIT if breakevenProtected=true) is hit if postSignalLow or liveBid <= stopLoss.
            - For BEARISH trades: TP1 is hit if postSignalLow or liveAsk <= tp1; TP2 is hit if postSignalLow or liveAsk <= tp2; SL (or BREAKEVEN_HIT if breakevenProtected=true) is hit if postSignalHigh or liveAsk >= stopLoss.
            - If currentStatus is TP1_HIT, only upgrade to TP2_HIT if TP2 was reached; otherwise keep ACTIVE/TP1_HIT semantics (do not downgrade TP1_HIT to SL_HIT).
            - Never guess a hit if prices did not touch or cross the exact level; return ACTIVE when still open between SL and TP1.

            SIGNALS TO AUDIT:
            ${signalDigests.joinToString("\n")}
        """.trimIndent()

        try {
            val response = withTimeout(45_000L) {
                tpSlVerifierModel.generateContent(prompt)
            }
            val rawJson = response.text ?: return emptyList()
            val arr = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
            val verdicts = ArrayList<AiTpSlVerdict>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("signalId", "").trim()
                if (id.isEmpty()) continue
                val outcome = SignalOutcome.fromRaw(obj.optString("detectedOutcome", "ACTIVE"))
                verdicts.add(
                    AiTpSlVerdict(
                        signalId = id,
                        detectedOutcome = outcome,
                        hitPrice = obj.optString("hitPrice", "").trim(),
                        confidence = obj.optInt("confidence", 80).coerceIn(0, 100),
                        reason = obj.optString("reason", "").trim()
                    )
                )
            }
            return verdicts
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI TP/SL verification timed out", e)
            throw IllegalStateException("AI TP/SL check timed out. Please retry.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI TP/SL verification failed", e)
            throw e
        }
    }

    private fun parseTradeSetupJson(rawJson: String): TradeSetup {
        val json = JSONObject(rawJson)
        val reasoningArr = json.optJSONArray("reasoning")
        val reasoningList = mutableListOf<String>()
        if (reasoningArr != null) {
            for (i in 0 until reasoningArr.length()) {
                val item = reasoningArr.optString(i).trim()
                if (item.isNotEmpty()) reasoningList.add(item)
            }
        }
        if (reasoningList.isEmpty()) {
            reasoningList.add("Market structure & institutional order block alignment detected.")
        }
        val tf = json.optString("timeframe", "M15").uppercase().ifBlank { "M15" }
        val rawTradeType = json.optString("tradeType", "")
        val resolvedType = if (rawTradeType.isNotBlank()) {
            com.example.data.model.TradeType.fromRaw(rawTradeType)
        } else {
            com.example.data.model.TradeType.fromTimeframe(tf)
        }
        return TradeSetup(
            pair = json.optString("pair", "XAUUSD").uppercase().ifBlank { "XAUUSD" },
            timeframe = tf,
            bias = TradeBias.fromRaw(json.optString("bias", "BULLISH")),
            confidence = json.optInt("confidence", 80).coerceIn(0, 100),
            entryZone = json.optString("entryZone", "Market"),
            stopLoss = json.optString("stopLoss", "N/A"),
            tp1 = json.optString("tp1", "N/A"),
            tp2 = json.optString("tp2", "N/A"),
            riskReward = json.optString("riskReward", "1:2.5"),
            slPips = json.optDouble("slPips", 25.0).coerceAtLeast(1.0),
            reasoning = reasoningList,
            invalidation = json.optString("invalidation", "Candle close beyond stop loss level."),
            marketStructure = json.optString("marketStructure", ""),
            tradeType = resolvedType
        )
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
