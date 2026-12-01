package com.example.data.model

enum class CurrencyType(val label: String, val shortLabel: String) {
    COMMODITY_METAL("Commodity / Metal", "METAL"),
    MAJOR_FX("Major FX", "MAJOR FX"),
    CROSS_FX("Cross FX", "CROSS FX"),
    INDEX("US Index", "INDEX")
}

data class InstrumentMeta(
    val symbol: String,
    val displayName: String,
    val baseCurrency: String,
    val quoteCurrency: String,
    val currencyType: CurrencyType,
    val fallbackPrice: Double,
    val decimals: Int,
    val pipSize: Double,
    val pipValuePerLotUsd: Double,
    val defaultSpreadPoints: Int,
    val volatility: Double,
    val tradingViewSymbol: String,
    val yahooTickers: List<String>,
    val swissquotePair: Pair<String, String>? = null
)

object InstrumentCatalog {

    val instruments: List<InstrumentMeta> = listOf(
        // Metals / Commodities
        InstrumentMeta(
            symbol = "XAUUSD",
            displayName = "Gold / US Dollar",
            baseCurrency = "XAU",
            quoteCurrency = "USD",
            currencyType = CurrencyType.COMMODITY_METAL,
            fallbackPrice = 2658.40,
            decimals = 2,
            pipSize = 0.10,
            pipValuePerLotUsd = 10.0,
            defaultSpreadPoints = 24,
            volatility = 2.40,
            tradingViewSymbol = "OANDA:XAUUSD",
            yahooTickers = listOf("XAUUSD=X", "GC=F"),
            swissquotePair = "XAU" to "USD"
        ),
        InstrumentMeta(
            symbol = "XAGUSD",
            displayName = "Silver / US Dollar",
            baseCurrency = "XAG",
            quoteCurrency = "USD",
            currencyType = CurrencyType.COMMODITY_METAL,
            fallbackPrice = 31.450,
            decimals = 3,
            pipSize = 0.01,
            pipValuePerLotUsd = 50.0,
            defaultSpreadPoints = 25,
            volatility = 0.22,
            tradingViewSymbol = "OANDA:XAGUSD",
            yahooTickers = listOf("XAGUSD=X", "SI=F"),
            swissquotePair = "XAG" to "USD"
        ),

        // G7 Major FX Pairs
        InstrumentMeta(
            symbol = "EURUSD",
            displayName = "Euro / US Dollar",
            baseCurrency = "EUR",
            quoteCurrency = "USD",
            currencyType = CurrencyType.MAJOR_FX,
            fallbackPrice = 1.05420,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 10.0,
            defaultSpreadPoints = 12,
            volatility = 0.0009,
            tradingViewSymbol = "OANDA:EURUSD",
            yahooTickers = listOf("EURUSD=X"),
            swissquotePair = "EUR" to "USD"
        ),
        InstrumentMeta(
            symbol = "GBPUSD",
            displayName = "British Pound / USD",
            baseCurrency = "GBP",
            quoteCurrency = "USD",
            currencyType = CurrencyType.MAJOR_FX,
            fallbackPrice = 1.26740,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 10.0,
            defaultSpreadPoints = 15,
            volatility = 0.0011,
            tradingViewSymbol = "OANDA:GBPUSD",
            yahooTickers = listOf("GBPUSD=X"),
            swissquotePair = "GBP" to "USD"
        ),
        InstrumentMeta(
            symbol = "USDJPY",
            displayName = "US Dollar / Japanese Yen",
            baseCurrency = "USD",
            quoteCurrency = "JPY",
            currencyType = CurrencyType.MAJOR_FX,
            fallbackPrice = 151.840,
            decimals = 3,
            pipSize = 0.01,
            pipValuePerLotUsd = 6.58,
            defaultSpreadPoints = 14,
            volatility = 0.14,
            tradingViewSymbol = "OANDA:USDJPY",
            yahooTickers = listOf("USDJPY=X"),
            swissquotePair = "USD" to "JPY"
        ),
        InstrumentMeta(
            symbol = "AUDUSD",
            displayName = "Australian Dollar / USD",
            baseCurrency = "AUD",
            quoteCurrency = "USD",
            currencyType = CurrencyType.MAJOR_FX,
            fallbackPrice = 0.65120,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 10.0,
            defaultSpreadPoints = 14,
            volatility = 0.0008,
            tradingViewSymbol = "OANDA:AUDUSD",
            yahooTickers = listOf("AUDUSD=X"),
            swissquotePair = "AUD" to "USD"
        ),
        InstrumentMeta(
            symbol = "USDCAD",
            displayName = "US Dollar / Canadian Dollar",
            baseCurrency = "USD",
            quoteCurrency = "CAD",
            currencyType = CurrencyType.MAJOR_FX,
            fallbackPrice = 1.39850,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 7.15,
            defaultSpreadPoints = 16,
            volatility = 0.0009,
            tradingViewSymbol = "OANDA:USDCAD",
            yahooTickers = listOf("USDCAD=X"),
            swissquotePair = "USD" to "CAD"
        ),
        InstrumentMeta(
            symbol = "USDCHF",
            displayName = "US Dollar / Swiss Franc",
            baseCurrency = "USD",
            quoteCurrency = "CHF",
            currencyType = CurrencyType.MAJOR_FX,
            fallbackPrice = 0.88420,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 11.30,
            defaultSpreadPoints = 15,
            volatility = 0.0008,
            tradingViewSymbol = "OANDA:USDCHF",
            yahooTickers = listOf("USDCHF=X"),
            swissquotePair = "USD" to "CHF"
        ),
        InstrumentMeta(
            symbol = "NZDUSD",
            displayName = "New Zealand Dollar / USD",
            baseCurrency = "NZD",
            quoteCurrency = "USD",
            currencyType = CurrencyType.MAJOR_FX,
            fallbackPrice = 0.59140,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 10.0,
            defaultSpreadPoints = 18,
            volatility = 0.0008,
            tradingViewSymbol = "OANDA:NZDUSD",
            yahooTickers = listOf("NZDUSD=X"),
            swissquotePair = "NZD" to "USD"
        ),

        // Major Cross FX Pairs
        InstrumentMeta(
            symbol = "GBPJPY",
            displayName = "British Pound / Yen",
            baseCurrency = "GBP",
            quoteCurrency = "JPY",
            currencyType = CurrencyType.CROSS_FX,
            fallbackPrice = 192.420,
            decimals = 3,
            pipSize = 0.01,
            pipValuePerLotUsd = 6.58,
            defaultSpreadPoints = 22,
            volatility = 0.22,
            tradingViewSymbol = "OANDA:GBPJPY",
            yahooTickers = listOf("GBPJPY=X"),
            swissquotePair = "GBP" to "JPY"
        ),
        InstrumentMeta(
            symbol = "EURJPY",
            displayName = "Euro / Japanese Yen",
            baseCurrency = "EUR",
            quoteCurrency = "JPY",
            currencyType = CurrencyType.CROSS_FX,
            fallbackPrice = 160.120,
            decimals = 3,
            pipSize = 0.01,
            pipValuePerLotUsd = 6.58,
            defaultSpreadPoints = 18,
            volatility = 0.18,
            tradingViewSymbol = "OANDA:EURJPY",
            yahooTickers = listOf("EURJPY=X"),
            swissquotePair = "EUR" to "JPY"
        ),
        InstrumentMeta(
            symbol = "EURGBP",
            displayName = "Euro / British Pound",
            baseCurrency = "EUR",
            quoteCurrency = "GBP",
            currencyType = CurrencyType.CROSS_FX,
            fallbackPrice = 0.83180,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 12.67,
            defaultSpreadPoints = 14,
            volatility = 0.0006,
            tradingViewSymbol = "OANDA:EURGBP",
            yahooTickers = listOf("EURGBP=X"),
            swissquotePair = "EUR" to "GBP"
        ),
        InstrumentMeta(
            symbol = "AUDJPY",
            displayName = "Australian Dollar / Yen",
            baseCurrency = "AUD",
            quoteCurrency = "JPY",
            currencyType = CurrencyType.CROSS_FX,
            fallbackPrice = 98.880,
            decimals = 3,
            pipSize = 0.01,
            pipValuePerLotUsd = 6.58,
            defaultSpreadPoints = 19,
            volatility = 0.14,
            tradingViewSymbol = "OANDA:AUDJPY",
            yahooTickers = listOf("AUDJPY=X"),
            swissquotePair = "AUD" to "JPY"
        ),
        InstrumentMeta(
            symbol = "EURAUD",
            displayName = "Euro / Australian Dollar",
            baseCurrency = "EUR",
            quoteCurrency = "AUD",
            currencyType = CurrencyType.CROSS_FX,
            fallbackPrice = 1.61880,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 6.51,
            defaultSpreadPoints = 22,
            volatility = 0.0012,
            tradingViewSymbol = "OANDA:EURAUD",
            yahooTickers = listOf("EURAUD=X"),
            swissquotePair = "EUR" to "AUD"
        ),
        InstrumentMeta(
            symbol = "GBPAUD",
            displayName = "British Pound / Aussie",
            baseCurrency = "GBP",
            quoteCurrency = "AUD",
            currencyType = CurrencyType.CROSS_FX,
            fallbackPrice = 1.94620,
            decimals = 5,
            pipSize = 0.0001,
            pipValuePerLotUsd = 6.51,
            defaultSpreadPoints = 25,
            volatility = 0.0014,
            tradingViewSymbol = "OANDA:GBPAUD",
            yahooTickers = listOf("GBPAUD=X"),
            swissquotePair = "GBP" to "AUD"
        ),
        InstrumentMeta(
            symbol = "NZDJPY",
            displayName = "New Zealand Dollar / Yen",
            baseCurrency = "NZD",
            quoteCurrency = "JPY",
            currencyType = CurrencyType.CROSS_FX,
            fallbackPrice = 89.800,
            decimals = 3,
            pipSize = 0.01,
            pipValuePerLotUsd = 6.58,
            defaultSpreadPoints = 22,
            volatility = 0.13,
            tradingViewSymbol = "OANDA:NZDJPY",
            yahooTickers = listOf("NZDJPY=X"),
            swissquotePair = "NZD" to "JPY"
        ),

        // US Equity Indices
        InstrumentMeta(
            symbol = "US30",
            displayName = "Dow Jones 30 Index",
            baseCurrency = "US30",
            quoteCurrency = "USD",
            currencyType = CurrencyType.INDEX,
            fallbackPrice = 44620.0,
            decimals = 1,
            pipSize = 1.0,
            pipValuePerLotUsd = 1.0,
            defaultSpreadPoints = 20,
            volatility = 38.0,
            tradingViewSymbol = "OANDA:US30USD",
            yahooTickers = listOf("YM=F", "^DJI")
        ),
        InstrumentMeta(
            symbol = "NAS100",
            displayName = "Nasdaq 100 Tech Index",
            baseCurrency = "NAS100",
            quoteCurrency = "USD",
            currencyType = CurrencyType.INDEX,
            fallbackPrice = 20890.0,
            decimals = 1,
            pipSize = 1.0,
            pipValuePerLotUsd = 1.0,
            defaultSpreadPoints = 18,
            volatility = 26.0,
            tradingViewSymbol = "OANDA:NAS100USD",
            yahooTickers = listOf("NQ=F", "^IXIC")
        ),
        InstrumentMeta(
            symbol = "SPX500",
            displayName = "S&P 500 Index",
            baseCurrency = "SPX500",
            quoteCurrency = "USD",
            currencyType = CurrencyType.INDEX,
            fallbackPrice = 5985.0,
            decimals = 1,
            pipSize = 1.0,
            pipValuePerLotUsd = 1.0,
            defaultSpreadPoints = 12,
            volatility = 8.5,
            tradingViewSymbol = "OANDA:SPX500USD",
            yahooTickers = listOf("ES=F", "^GSPC")
        )
    )

    private val bySymbol: Map<String, InstrumentMeta> = instruments.associateBy { it.symbol }

    val allSymbols: List<String> = instruments.map { it.symbol }

    fun findMeta(pair: String): InstrumentMeta? {
        val clean = normalizeSymbol(pair)
        bySymbol[clean]?.let { return it }
        return when {
            clean == "GOLD" || clean.contains("XAU") -> bySymbol["XAUUSD"]
            clean == "SILVER" || clean.contains("XAG") -> bySymbol["XAGUSD"]
            clean == "US500" || clean == "SP500" -> bySymbol["SPX500"]
            clean == "USTEC" || clean == "NDX" -> bySymbol["NAS100"]
            clean == "DJ30" -> bySymbol["US30"]
            else -> instruments.firstOrNull { clean.contains(it.symbol) }
        }
    }

    fun normalizeSymbol(raw: String): String =
        raw.trim().uppercase().replace("/", "").replace("-", "")

    fun classifyPair(pair: String): CurrencyType {
        findMeta(pair)?.let { return it.currencyType }
        val clean = normalizeSymbol(pair)
        return when {
            clean.contains("XAU") || clean.contains("XAG") || clean.contains("OIL") || clean.contains("WTI") ->
                CurrencyType.COMMODITY_METAL
            clean.contains("US30") || clean.contains("NAS") || clean.contains("SPX") ||
                clean.contains("US500") || clean.contains("DAX") || clean.contains("GER") ||
                clean.contains("UK100") || clean.contains("JP225") ->
                CurrencyType.INDEX
            clean.length == 6 && clean.contains("USD") -> CurrencyType.MAJOR_FX
            else -> CurrencyType.CROSS_FX
        }
    }

    fun decomposePair(pair: String): Pair<String, String> {
        findMeta(pair)?.let { return it.baseCurrency to it.quoteCurrency }
        val clean = normalizeSymbol(pair)
        return if (clean.length >= 6) {
            clean.substring(0, 3) to clean.substring(3, 6)
        } else {
            clean to "USD"
        }
    }

    fun inferPipSize(pair: String): Double {
        findMeta(pair)?.let { return it.pipSize }
        val clean = normalizeSymbol(pair)
        return when {
            clean.contains("XAU") -> 0.10
            clean.contains("XAG") -> 0.01
            clean.contains("JPY") -> 0.01
            clean.contains("US30") || clean.contains("NAS") || clean.contains("SPX") -> 1.0
            else -> 0.0001
        }
    }

    fun inferPipValuePerLotUsd(pair: String): Double {
        findMeta(pair)?.let { return it.pipValuePerLotUsd }
        val clean = normalizeSymbol(pair)
        return when {
            clean.contains("JPY") -> 6.58
            clean.contains("US30") || clean.contains("NAS") || clean.contains("SPX") -> 1.0
            clean.contains("XAG") -> 50.0
            else -> 10.0
        }
    }

    fun tradingViewSymbolFor(pair: String): String {
        findMeta(pair)?.let { return it.tradingViewSymbol }
        val clean = normalizeSymbol(pair)
        return if (clean.length == 6) "OANDA:$clean" else "OANDA:XAUUSD"
    }
}
