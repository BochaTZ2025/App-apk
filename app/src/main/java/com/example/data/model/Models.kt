package com.example.data.model

enum class TradeBias {
    BULLISH,
    BEARISH,
    CONSOLIDATION;

    companion object {
        fun fromRaw(raw: String?): TradeBias =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CONSOLIDATION
    }
}

enum class TradeType(val label: String, val shortLabel: String, val description: String) {
    SCALP("Scalp", "SCALP", "M1–M15 intraday momentum"),
    DAY_TRADE("Day Trade", "DAY", "M30–H1 session breakout"),
    SWING("Swing", "SWING", "H4–D1 multi-day structural move");

    companion object {
        fun fromRaw(raw: String?): TradeType =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
            } ?: SCALP

        fun fromTimeframe(timeframe: String?): TradeType {
            val tf = timeframe.orEmpty().trim().uppercase()
            return when {
                tf.contains("D1") || tf.contains("W1") || tf.contains("H4") -> SWING
                tf.contains("H1") || tf.contains("M30") -> DAY_TRADE
                else -> SCALP
            }
        }
    }
}

enum class JournalStatus {
    PENDING,
    WIN,
    LOSS,
    BREAKEVEN;

    companion object {
        fun fromRaw(raw: String?): JournalStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class TradingSession {
    ASIAN,
    LONDON,
    NEW_YORK,
    OVERLAP;

    companion object {
        fun fromRaw(raw: String?): TradingSession =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LONDON
    }
}

enum class AlertSource {
    AI_VISION,
    LIVE_SCANNER,
    ADMIN_BROADCAST;

    companion object {
        fun fromRaw(raw: String?): AlertSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AI_VISION
    }
}

data class TradeSetup(
    val pair: String,
    val timeframe: String,
    val bias: TradeBias,
    val confidence: Int,
    val entryZone: String,
    val stopLoss: String,
    val tp1: String,
    val tp2: String,
    val riskReward: String,
    val slPips: Double,
    val reasoning: List<String>,
    val invalidation: String,
    val marketStructure: String = "",
    val tradeType: TradeType = TradeType.fromTimeframe(timeframe)
) {
    val currencyTypeEnum: CurrencyType get() = InstrumentCatalog.classifyPair(pair)
}

data class JournalEntry(
    val id: String = "",
    val userId: String = "local",
    val pair: String = "XAUUSD",
    val timeframe: String = "M15",
    val bias: String = TradeBias.BULLISH.name,
    val confidence: Long = 80L,
    val entryZone: String = "",
    val stopLoss: String = "",
    val tp1: String = "",
    val tp2: String = "",
    val riskReward: String = "1:2.5",
    val slPips: Double = 25.0,
    val reasoning: List<String> = emptyList(),
    val invalidation: String = "",
    val status: String = JournalStatus.PENDING.name,
    val session: String = TradingSession.LONDON.name,
    val rMultipleResult: Double = 0.0,
    val notes: String = "",
    val tradeType: String = TradeType.fromTimeframe(timeframe).name,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val biasEnum: TradeBias get() = TradeBias.fromRaw(bias)
    val statusEnum: JournalStatus get() = JournalStatus.fromRaw(status)
    val sessionEnum: TradingSession get() = TradingSession.fromRaw(session)
    val tradeTypeEnum: TradeType get() = TradeType.fromRaw(tradeType)
    val currencyTypeEnum: CurrencyType get() = InstrumentCatalog.classifyPair(pair)
}

enum class SignalOutcome {
    ACTIVE,
    TP1_HIT,
    TP2_HIT,
    SL_HIT,
    BREAKEVEN_HIT,
    CLOSED_EARLY;

    val isClosed: Boolean get() = this != ACTIVE
    val isTpHit: Boolean get() = this == TP1_HIT || this == TP2_HIT

    companion object {
        fun fromRaw(raw: String?): SignalOutcome =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

data class EntryAlert(
    val id: String = "",
    val audience: String = "ALL_USERS",
    val createdByUid: String = "",
    val createdByName: String = "FX Vision Signal",
    val pair: String = "XAUUSD",
    val timeframe: String = "M15",
    val bias: String = TradeBias.BULLISH.name,
    val confidence: Long = 85L,
    val entryZone: String = "",
    val stopLoss: String = "",
    val tp1: String = "",
    val tp2: String = "",
    val riskReward: String = "1:2.5",
    val summary: String = "",
    val source: String = AlertSource.AI_VISION.name,
    val tradeType: String = TradeType.fromTimeframe(timeframe).name,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val outcome: String = SignalOutcome.ACTIVE.name,
    val hitPrice: String = "",
    val hitTimestampMillis: Long = 0L,
    val resultPips: Double = 0.0,
    val resultR: Double = 0.0,
    val isBreakevenProtected: Boolean = false,
    val breakevenSetAtMillis: Long = 0L,
    val marketAlertMessage: String = "",
    val marketAlertAtMillis: Long = 0L
) {
    val biasEnum: TradeBias get() = TradeBias.fromRaw(bias)
    val sourceEnum: AlertSource get() = AlertSource.fromRaw(source)
    val outcomeEnum: SignalOutcome get() = SignalOutcome.fromRaw(outcome)
    val tradeTypeEnum: TradeType get() = TradeType.fromRaw(tradeType)
    val currencyTypeEnum: CurrencyType get() = InstrumentCatalog.classifyPair(pair)
}

data class Candle(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

enum class TrendDirection {
    BULLISH,
    BEARISH,
    NEUTRAL
}

enum class StrategyType(val shortTitle: String, val tradeType: TradeType) {
    SCALP_EMA_ATR("EMA 8/21/50 + ATR Scalp", TradeType.SCALP),
    ASIAN_BREAKOUT("Asian Range Breakout", TradeType.DAY_TRADE),
    SWING_MACD_ADX("D1 200 EMA + MACD + ADX", TradeType.SWING)
}

enum class StrategyStatus(val label: String) {
    TRIGGERED("TRIGGERED"),
    ALIGNED("ALIGNED"),
    PENDING_BREAKOUT("BREAKOUT WATCH"),
    WAITING("WAITING")
}

data class StrategySignal(
    val type: StrategyType,
    val tradeType: TradeType = type.tradeType,
    val name: String,
    val timeframeLabel: String,
    val status: StrategyStatus,
    val bias: TradeBias,
    val entryPrice: Double,
    val stopLoss: Double,
    val tp1: Double,
    val tp2: Double,
    val slPips: Double,
    val riskReward: String,
    val confidence: Int,
    val indicatorReadout: String,
    val ruleNote: String,
    val isAutoExecutable: Boolean
)

data class StrategyConfig(
    val fastEmaPeriod: Int = 8,
    val midEmaPeriod: Int = 21,
    val slowEmaPeriod: Int = 50,
    val scalpAtrMultiplier: Double = 1.5,
    val scalpRiskReward: Double = 2.0,
    val maxSpreadPoints: Int = 25,
    val scalpStartHourGmt: Int = 8,
    val scalpEndHourGmt: Int = 16,
    val asianBufferPoints: Int = 20,
    val dayRiskReward: Double = 2.0,
    val swingAdxThreshold: Double = 25.0,
    val swingAtrMultiplier: Double = 2.0,
    val swingRiskReward: Double = 3.0
)

enum class PriceAlertDirection {
    ABOVE,
    BELOW;

    companion object {
        fun fromRaw(raw: String?): PriceAlertDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ABOVE
    }
}

data class PriceAlert(
    val id: String,
    val pair: String,
    val targetPrice: Double,
    val direction: PriceAlertDirection,
    val note: String = "",
    val isTriggered: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val triggeredAtMillis: Long = 0L
)

data class PropFirmConfig(
    val enabled: Boolean = false,
    val firmName: String = "FTMO / Funded Challenge",
    val accountSize: Double = 10000.0,
    val profitTargetPct: Double = 8.0,
    val dailyDrawdownLimitPct: Double = 4.0,
    val maxDrawdownLimitPct: Double = 10.0
)

data class PropFirmProgress(
    val config: PropFirmConfig = PropFirmConfig(),
    val todayPnlUsd: Double = 0.0,
    val todayPnlPct: Double = 0.0,
    val totalPnlUsd: Double = 0.0,
    val totalPnlPct: Double = 0.0,
    val dailyLossLocked: Boolean = false,
    val maxDrawdownBreached: Boolean = false,
    val profitTargetReached: Boolean = false
)

data class DerivAccountStatus(
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val loginId: String = "",
    val currency: String = "USD",
    val balance: Double = 0.0,
    val isVirtual: Boolean = true,
    val openPositionsCount: Int = 0,
    val openPositionsSummary: String = "",
    val errorMessage: String? = null,
    val lastSyncMillis: Long = 0L
)

data class BacktestTradeResult(
    val barIndex: Int,
    val timestampSec: Long,
    val bias: TradeBias,
    val entryPrice: Double,
    val exitPrice: Double,
    val rMultiple: Double,
    val isWin: Boolean
)

data class BacktestSummary(
    val strategyType: StrategyType,
    val tradeType: TradeType,
    val pair: String,
    val timeframe: String,
    val barsTested: Int,
    val totalTrades: Int,
    val wins: Int,
    val losses: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val netR: Double,
    val maxDrawdownR: Double,
    val estimatedPnlUsd: Double,
    val recentTrades: List<BacktestTradeResult> = emptyList()
)

data class ExposureWarning(
    val currency: String,
    val direction: String,
    val activeCount: Int,
    val pairs: List<String>,
    val combinedRiskPct: Double,
    val message: String
)

enum class SignalManagementActionType {
    MOVE_TO_BREAKEVEN,
    MARKET_REVERSAL,
    NEWS_RISK,
    TP_HIT,
    SL_HIT,
    PRICE_ALERT
}

data class SignalManagementNotification(
    val id: String,
    val alertId: String? = null,
    val pair: String,
    val tradeType: TradeType,
    val actionType: SignalManagementActionType,
    val title: String,
    val message: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class MarketInstrument(
    val symbol: String,
    val displayName: String,
    val livePrice: Double,
    val bidPrice: Double = livePrice,
    val askPrice: Double = livePrice,
    val spreadPoints: Int = 0,
    val changePct: Double,
    val decimals: Int,
    val pipSize: Double,
    val pipValuePerStandardLotUsd: Double,
    val candles: List<Candle>,
    val ema20Series: List<Double>,
    val ema50Series: List<Double> = emptyList(),
    val rsi14Series: List<Double> = emptyList(),
    val orderBlockHigh: Double,
    val orderBlockLow: Double,
    val detectedPattern: String,
    val h4Trend: TrendDirection,
    val h1Trend: TrendDirection,
    val m15Trend: TrendDirection,
    val m5Trend: TrendDirection,
    val confluenceScore: Int,
    val isLiveFeedConnected: Boolean,
    val timeframe: String = "M15",
    val dataSourceLabel: String = "Live Feed",
    val atr14: Double = 0.0,
    val lastRsi14: Double = 50.0,
    val swingHigh: Double = 0.0,
    val swingLow: Double = 0.0,
    val strategySignals: List<StrategySignal> = emptyList()
) {
    val currencyTypeEnum: CurrencyType get() = InstrumentCatalog.classifyPair(symbol)
    fun formatPrice(price: Double): String = "%.${decimals}f".format(price)
}

enum class NewsImpact {
    HIGH,
    MEDIUM,
    LOW
}

data class EconomicEvent(
    val id: String,
    val title: String,
    val currency: String,
    val impact: NewsImpact,
    val timestampMillis: Long,
    val forecast: String,
    val previous: String,
    val actual: String,
    val aiBrief: String,
    val sourceName: String = "Finnhub"
)

data class NewsArticle(
    val id: Long,
    val headline: String,
    val source: String,
    val summary: String,
    val url: String,
    val timestampMillis: Long,
    val category: String = "forex",
    val related: String = ""
)

data class NewsFeedBundle(
    val events: List<EconomicEvent> = emptyList(),
    val forexNews: List<NewsArticle> = emptyList(),
    val dataSourceLabel: String = "Finnhub API",
    val isFinnhubKeyConfigured: Boolean = false,
    val finnhubStatusNote: String? = null,
    val lastUpdatedMillis: Long = System.currentTimeMillis()
)

enum class CurrencyStrength {
    STRONG,
    NEUTRAL,
    WEAK
}

data class CurrencySentiment(
    val currency: String,
    val strength: CurrencyStrength,
    val score: Int,
    val summary: String
)

data class RiskCalculationResult(
    val standardLots: Double,
    val miniLots: Double,
    val microLots: Double,
    val dollarRisk: Double,
    val projectedProfitTp1: Double,
    val projectedProfitTp2: Double,
    val exceedsPropGuardrail: Boolean
)
