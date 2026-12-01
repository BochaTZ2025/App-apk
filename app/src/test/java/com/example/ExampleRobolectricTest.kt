package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.CorrelationGuard
import com.example.core.SignalOutcomeEvaluator
import com.example.core.StrategyBacktester
import com.example.core.TradeReportExporter
import com.example.core.TradingStrategyEngine
import com.example.data.model.Candle
import com.example.data.model.CurrencyType
import com.example.data.model.EntryAlert
import com.example.data.model.InstrumentCatalog
import com.example.data.model.SignalOutcome
import com.example.data.model.StrategyConfig
import com.example.data.model.StrategyType
import com.example.data.model.TradeBias
import com.example.data.model.TradeType
import com.example.ui.components.TpHitState
import com.example.ui.components.TradeOutcomeCategory
import com.example.ui.components.classifyClosedSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("FX Vision AI", appName)
    }

    @Test
    fun `main activity launches and navigates across all tabs`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_analyze").assertExists()
        composeTestRule.onNodeWithTag("currency_type_badge_xauusd").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_scanner").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scanner_open_count_badge").assertExists()
        composeTestRule.onNodeWithTag("scanner_category_majors").assertExists()
        composeTestRule.onNodeWithTag("ai_tpsl_monitor_bar").assertExists()
        composeTestRule.onNodeWithTag("ai_verify_tpsl_button").assertExists()
        composeTestRule.onNodeWithTag("trade_type_filter_scalp").assertExists()
        composeTestRule.onNodeWithTag("trade_type_filter_swing").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_news").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_calc").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_prop_firm_button").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_journal").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("trade_history_section").assertExists()
        composeTestRule.onNodeWithTag("trade_history_filter_all").assertExists()
        composeTestRule.onNodeWithTag("trade_history_filter_win").assertExists()
        composeTestRule.onNodeWithTag("trade_history_filter_loss").assertExists()
        composeTestRule.onNodeWithTag("trade_history_filter_breakeven").assertExists()
        composeTestRule.onNodeWithTag("nav_tab_analyze").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `trade type maps timeframes cleanly`() {
        assertEquals(TradeType.SCALP, TradeType.fromTimeframe("M5"))
        assertEquals(TradeType.SCALP, TradeType.fromTimeframe("M15"))
        assertEquals(TradeType.DAY_TRADE, TradeType.fromTimeframe("M30"))
        assertEquals(TradeType.DAY_TRADE, TradeType.fromTimeframe("H1"))
        assertEquals(TradeType.SWING, TradeType.fromTimeframe("H4"))
        assertEquals(TradeType.SWING, TradeType.fromTimeframe("D1"))
    }

    @Test
    fun `strategy engine evaluates scalp day and swing with custom config`() {
        val baseSec = 1_700_000_000L
        val candles = (0 until 240).map { i ->
            val p = 2600.0 + i * 0.4
            Candle(
                timestampSec = baseSec + i * 900L,
                open = p - 0.5,
                high = p + 1.2,
                low = p - 1.1,
                close = p,
                volume = 100.0 + i
            )
        }
        val customConfig = StrategyConfig(
            fastEmaPeriod = 5,
            midEmaPeriod = 13,
            slowEmaPeriod = 34,
            scalpRiskReward = 2.5,
            maxSpreadPoints = 30
        )
        val signals = TradingStrategyEngine.evaluateAll(
            activeCandles = candles,
            m15Candles = candles,
            h4Candles = candles.takeLast(60),
            d1Candles = candles,
            timeframe = "M15",
            bidPrice = 2696.0,
            askPrice = 2696.2,
            spreadPoints = 20,
            decimals = 2,
            pipSize = 0.10,
            config = customConfig
        )
        assertEquals(3, signals.size)
        assertTrue(signals.any { it.tradeType == TradeType.SCALP })
        assertTrue(signals.any { it.tradeType == TradeType.DAY_TRADE })
        assertTrue(signals.any { it.tradeType == TradeType.SWING })
        assertTrue(signals.all { it.name.isNotBlank() })
    }

    @Test
    fun `backtester simulates trades chronologically across historical candles`() {
        val baseSec = 1_700_000_000L
        val candles = (0 until 180).map { i ->
            val wave = kotlin.math.sin(i / 6.0) * 8.0
            val p = 2600.0 + wave + (i * 0.15)
            Candle(
                timestampSec = baseSec + i * 900L,
                open = p - 0.8,
                high = p + 2.5,
                low = p - 2.4,
                close = p,
                volume = 150.0
            )
        }
        val summary = StrategyBacktester.runBacktest(
            strategyType = StrategyType.SCALP_EMA_ATR,
            pair = "XAUUSD",
            timeframe = "M15",
            candles = candles,
            h4Candles = candles.takeLast(60),
            d1Candles = candles,
            decimals = 2,
            pipSize = 0.10,
            spreadPoints = 15,
            accountBalance = 10_000.0,
            riskPercent = 1.0
        )
        assertEquals("XAUUSD", summary.pair)
        assertEquals(TradeType.SCALP, summary.tradeType)
        assertTrue(summary.barsTested >= 180)
    }

    @Test
    fun `correlation guard detects stacked same-direction currency exposure`() {
        val alerts = listOf(
            EntryAlert(
                id = "a1",
                pair = "EURUSD",
                bias = TradeBias.BULLISH.name,
                outcome = SignalOutcome.ACTIVE.name
            ),
            EntryAlert(
                id = "a2",
                pair = "GBPUSD",
                bias = TradeBias.BULLISH.name,
                outcome = SignalOutcome.ACTIVE.name
            )
        )
        val warnings = CorrelationGuard.analyzeExposure(
            alerts = alerts,
            journalEntries = emptyList(),
            riskPercentPerTrade = 1.5
        )
        assertTrue(warnings.any { it.currency == "USD" && it.direction == "SHORT" && it.activeCount >= 2 })
    }

    @Test
    fun `csv trade report exporter formats signal history and timestamps`() {
        val alerts = listOf(
            EntryAlert(
                id = "sig_1",
                pair = "XAUUSD",
                timeframe = "M15",
                tradeType = TradeType.SCALP.name,
                bias = TradeBias.BULLISH.name,
                entryZone = "2650.00",
                stopLoss = "2645.00",
                tp1 = "2660.00",
                tp2 = "2668.00",
                outcome = SignalOutcome.TP1_HIT.name,
                createdAtMillis = 1_700_000_000_000L,
                hitTimestampMillis = 1_700_001_200_000L,
                hitPrice = "2660.00",
                resultPips = 100.0,
                resultR = 2.0
            )
        )
        val csv = TradeReportExporter.buildCsvReport(
            alerts = alerts,
            journalEntries = emptyList(),
            accountBalance = 10_000.0,
            riskPercent = 1.0
        )
        assertTrue(csv.contains("RecordType,Pair,Timeframe,TradeType"))
        assertTrue(csv.contains("XAUUSD"))
        assertTrue(csv.contains("Scalp"))
        assertTrue(csv.contains("TP1_HIT"))
        assertTrue(csv.contains("200.00"))
    }

    @Test
    fun `trade history classifies closed signals into Win Loss Breakeven and TP hit statuses`() {
        val tp1Summary = classifyClosedSignal(
            EntryAlert(id = "1", outcome = SignalOutcome.TP1_HIT.name, resultR = 1.8)
        )
        assertEquals(TradeOutcomeCategory.WIN, tp1Summary.outcome)
        assertEquals("Win", tp1Summary.outcome.label)
        assertEquals(TpHitState.HIT, tp1Summary.tp1Status)
        assertEquals(TpHitState.NOT_HIT, tp1Summary.tp2Status)

        val tp2Summary = classifyClosedSignal(
            EntryAlert(id = "2", outcome = SignalOutcome.TP2_HIT.name, resultR = 3.2)
        )
        assertEquals(TradeOutcomeCategory.WIN, tp2Summary.outcome)
        assertEquals(TpHitState.HIT, tp2Summary.tp1Status)
        assertEquals(TpHitState.HIT, tp2Summary.tp2Status)

        val slSummary = classifyClosedSignal(
            EntryAlert(id = "3", outcome = SignalOutcome.SL_HIT.name, resultR = -1.0)
        )
        assertEquals(TradeOutcomeCategory.LOSS, slSummary.outcome)
        assertEquals("Loss", slSummary.outcome.label)
        assertEquals(TpHitState.MISSED, slSummary.tp1Status)
        assertEquals(TpHitState.MISSED, slSummary.tp2Status)

        val beSummary = classifyClosedSignal(
            EntryAlert(id = "4", outcome = SignalOutcome.BREAKEVEN_HIT.name, resultR = 0.0)
        )
        assertEquals(TradeOutcomeCategory.BREAKEVEN, beSummary.outcome)
        assertEquals("Breakeven", beSummary.outcome.label)
        assertEquals(TpHitState.NOT_HIT, beSummary.tp1Status)
        assertEquals(TpHitState.NOT_HIT, beSummary.tp2Status)

        val earlyWin = classifyClosedSignal(
            EntryAlert(id = "5", outcome = SignalOutcome.CLOSED_EARLY.name, resultPips = 22.0, resultR = 0.9)
        )
        assertEquals(TradeOutcomeCategory.WIN, earlyWin.outcome)
        assertEquals(TpHitState.NOT_HIT, earlyWin.tp1Status)
        assertEquals(TpHitState.NOT_HIT, earlyWin.tp2Status)

        val earlyLoss = classifyClosedSignal(
            EntryAlert(id = "6", outcome = SignalOutcome.CLOSED_EARLY.name, resultPips = -12.0, resultR = -0.5)
        )
        assertEquals(TradeOutcomeCategory.LOSS, earlyLoss.outcome)

        val earlyBe = classifyClosedSignal(
            EntryAlert(id = "7", outcome = SignalOutcome.CLOSED_EARLY.name, resultPips = 0.1, resultR = 0.01)
        )
        assertEquals(TradeOutcomeCategory.BREAKEVEN, earlyBe.outcome)
    }

    @Test
    fun `instrument catalog expands currencies and classifies currency types accurately`() {
        assertTrue(InstrumentCatalog.allSymbols.size >= 18)
        assertEquals(CurrencyType.COMMODITY_METAL, InstrumentCatalog.classifyPair("XAUUSD"))
        assertEquals(CurrencyType.COMMODITY_METAL, InstrumentCatalog.classifyPair("XAGUSD"))
        assertEquals(CurrencyType.MAJOR_FX, InstrumentCatalog.classifyPair("AUDUSD"))
        assertEquals(CurrencyType.MAJOR_FX, InstrumentCatalog.classifyPair("USDCAD"))
        assertEquals(CurrencyType.MAJOR_FX, InstrumentCatalog.classifyPair("USDCHF"))
        assertEquals(CurrencyType.MAJOR_FX, InstrumentCatalog.classifyPair("NZDUSD"))
        assertEquals(CurrencyType.CROSS_FX, InstrumentCatalog.classifyPair("EURJPY"))
        assertEquals(CurrencyType.CROSS_FX, InstrumentCatalog.classifyPair("EURAUD"))
        assertEquals(CurrencyType.INDEX, InstrumentCatalog.classifyPair("SPX500"))
        assertEquals("OANDA:SPX500USD", InstrumentCatalog.tradingViewSymbolFor("SPX500"))
        assertEquals(0.01, InstrumentCatalog.inferPipSize("EURJPY"), 0.0001)
        assertEquals(0.01, InstrumentCatalog.inferPipSize("XAGUSD"), 0.0001)
    }

    @Test
    fun `signal outcome evaluator automatically detects TP1, TP2, and SL hits across post-signal candles`() {
        val openedMs = 1_700_000_000_000L
        val alert = EntryAlert(
            id = "sig_auto_1",
            pair = "EURUSD",
            bias = TradeBias.BULLISH.name,
            entryZone = "1.08000",
            stopLoss = "1.07800",
            tp1 = "1.08400",
            tp2 = "1.08700",
            createdAtMillis = openedMs,
            outcome = SignalOutcome.ACTIVE.name
        )
        val candlesHittingTp2 = listOf(
            Candle(timestampSec = (openedMs / 1000L) - 900L, open = 1.0790, high = 1.0900, low = 1.0750, close = 1.0800, volume = 100.0), // pre-signal ignored
            Candle(timestampSec = (openedMs / 1000L) + 60L, open = 1.0800, high = 1.0845, low = 1.0795, close = 1.0840, volume = 110.0),  // hits TP1
            Candle(timestampSec = (openedMs / 1000L) + 960L, open = 1.0840, high = 1.0875, low = 1.0830, close = 1.0870, volume = 120.0)  // hits TP2
        )
        val tp2Hit = SignalOutcomeEvaluator.evaluateHit(
            alert = alert,
            bidPrice = 1.0865,
            askPrice = 1.0866,
            candles = candlesHittingTp2,
            pipSize = 0.0001,
            decimals = 5,
            atr14 = 0.0015,
            nowMillis = openedMs + 1_200_000L
        )
        assertNotNull(tp2Hit)
        assertEquals(SignalOutcome.TP2_HIT, tp2Hit!!.outcome)
        assertEquals(3.5, tp2Hit.rMultiple, 0.05)

        val slHit = SignalOutcomeEvaluator.evaluateHit(
            alert = alert,
            bidPrice = 1.0778,
            askPrice = 1.0779,
            candles = emptyList(),
            pipSize = 0.0001,
            decimals = 5,
            atr14 = 0.0015,
            nowMillis = openedMs + 60_000L
        )
        assertNotNull(slHit)
        assertEquals(SignalOutcome.SL_HIT, slHit!!.outcome)
        assertEquals(-1.0, slHit.rMultiple, 0.01)
    }
}
