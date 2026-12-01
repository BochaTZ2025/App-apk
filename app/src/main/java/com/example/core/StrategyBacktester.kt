package com.example.core

import com.example.data.model.BacktestSummary
import com.example.data.model.BacktestTradeResult
import com.example.data.model.Candle
import com.example.data.model.StrategyConfig
import com.example.data.model.StrategyStatus
import com.example.data.model.StrategyType
import com.example.data.model.TradeBias
import kotlin.math.max
import kotlin.math.min

/**
 * Simulates the three real quantitative strategy engines chronologically across historical candles
 * to calculate Win Rate, Profit Factor, Net R-Multiple, Max Drawdown, and Dollar P&L.
 */
object StrategyBacktester {

    fun runBacktest(
        strategyType: StrategyType,
        pair: String,
        timeframe: String,
        candles: List<Candle>,
        h4Candles: List<Candle>,
        d1Candles: List<Candle>,
        decimals: Int,
        pipSize: Double,
        spreadPoints: Int,
        accountBalance: Double,
        riskPercent: Double,
        config: StrategyConfig = StrategyConfig()
    ): BacktestSummary {
        val targetCandles = when (strategyType) {
            StrategyType.SCALP_EMA_ATR -> candles
            StrategyType.ASIAN_BREAKOUT -> candles
            StrategyType.SWING_MACD_ADX -> h4Candles.ifEmpty { candles }
        }
        val minWarmup = when (strategyType) {
            StrategyType.SCALP_EMA_ATR -> max(config.slowEmaPeriod + 6, 56)
            StrategyType.ASIAN_BREAKOUT -> 32
            StrategyType.SWING_MACD_ADX -> 40
        }

        if (targetCandles.size <= minWarmup + 2) {
            return BacktestSummary(
                strategyType = strategyType,
                tradeType = strategyType.tradeType,
                pair = pair,
                timeframe = timeframe,
                barsTested = targetCandles.size,
                totalTrades = 0,
                wins = 0,
                losses = 0,
                winRatePct = 0.0,
                profitFactor = 0.0,
                netR = 0.0,
                maxDrawdownR = 0.0,
                estimatedPnlUsd = 0.0
            )
        }

        val trades = mutableListOf<BacktestTradeResult>()
        var idx = minWarmup

        while (idx < targetCandles.size - 1) {
            val slice = targetCandles.subList(0, idx + 1)
            val currBar = slice.last()
            val signal = when (strategyType) {
                StrategyType.SCALP_EMA_ATR -> TradingStrategyEngine.evaluateScalpEmaAtr(
                    candles = slice,
                    timeframe = timeframe,
                    bid = currBar.close,
                    ask = currBar.close,
                    spreadPoints = spreadPoints,
                    decimals = decimals,
                    pipSize = pipSize,
                    nowMillis = currBar.timestampSec * 1000L,
                    config = config
                )
                StrategyType.ASIAN_BREAKOUT -> TradingStrategyEngine.evaluateAsianBreakout(
                    m15Candles = slice,
                    bid = currBar.close,
                    ask = currBar.close,
                    decimals = decimals,
                    pipSize = pipSize,
                    nowMillis = currBar.timestampSec * 1000L,
                    config = config
                )
                StrategyType.SWING_MACD_ADX -> {
                    val d1Slice = d1Candles.filter { it.timestampSec <= currBar.timestampSec }
                    TradingStrategyEngine.evaluateSwingMacdAdx(
                        d1Candles = if (d1Slice.size >= 200) d1Slice else d1Candles,
                        h4Candles = slice,
                        bid = currBar.close,
                        ask = currBar.close,
                        decimals = decimals,
                        pipSize = pipSize,
                        config = config
                    )
                }
            }

            if (signal.status == StrategyStatus.TRIGGERED &&
                (signal.bias == TradeBias.BULLISH || signal.bias == TradeBias.BEARISH)
            ) {
                val entry = signal.entryPrice
                val sl = signal.stopLoss
                val tp1 = signal.tp1
                val rrTarget = when (strategyType) {
                    StrategyType.SCALP_EMA_ATR -> config.scalpRiskReward
                    StrategyType.ASIAN_BREAKOUT -> config.dayRiskReward
                    StrategyType.SWING_MACD_ADX -> config.swingRiskReward
                }

                var exitIdx = targetCandles.lastIndex
                var exitPrice = targetCandles.last().close
                var rResult = 0.0
                var resolved = false

                for (j in (idx + 1) until targetCandles.size) {
                    val future = targetCandles[j]
                    if (signal.bias == TradeBias.BULLISH) {
                        if (future.low <= sl) {
                            exitPrice = sl
                            rResult = -1.0
                            exitIdx = j
                            resolved = true
                            break
                        }
                        if (future.high >= tp1) {
                            exitPrice = tp1
                            rResult = rrTarget
                            exitIdx = j
                            resolved = true
                            break
                        }
                    } else {
                        if (future.high >= sl) {
                            exitPrice = sl
                            rResult = -1.0
                            exitIdx = j
                            resolved = true
                            break
                        }
                        if (future.low <= tp1) {
                            exitPrice = tp1
                            rResult = rrTarget
                            exitIdx = j
                            resolved = true
                            break
                        }
                    }
                }

                if (resolved) {
                    trades.add(
                        BacktestTradeResult(
                            barIndex = idx,
                            timestampSec = currBar.timestampSec,
                            bias = signal.bias,
                            entryPrice = entry,
                            exitPrice = exitPrice,
                            rMultiple = rResult,
                            isWin = rResult > 0.0
                        )
                    )
                    idx = exitIdx + 1
                    continue
                }
            }
            idx++
        }

        val wins = trades.count { it.isWin }
        val losses = trades.count { !it.isWin }
        val grossWinR = trades.filter { it.rMultiple > 0.0 }.sumOf { it.rMultiple }
        val grossLossR = trades.filter { it.rMultiple < 0.0 }.sumOf { -it.rMultiple }
        val netR = trades.sumOf { it.rMultiple }
        val winRate = if (trades.isNotEmpty()) (wins * 100.0 / trades.size) else 0.0
        val profitFactor = when {
            grossLossR > 0.0 -> grossWinR / grossLossR
            grossWinR > 0.0 -> grossWinR
            else -> 0.0
        }

        var cumulativeR = 0.0
        var peakR = 0.0
        var maxDdR = 0.0
        trades.forEach { t ->
            cumulativeR += t.rMultiple
            peakR = max(peakR, cumulativeR)
            val dd = peakR - cumulativeR
            maxDdR = max(maxDdR, dd)
        }

        val riskUsd = accountBalance * (riskPercent / 100.0)
        val estUsd = netR * riskUsd

        return BacktestSummary(
            strategyType = strategyType,
            tradeType = strategyType.tradeType,
            pair = pair,
            timeframe = if (strategyType == StrategyType.SWING_MACD_ADX) "H4/D1" else timeframe,
            barsTested = targetCandles.size,
            totalTrades = trades.size,
            wins = wins,
            losses = losses,
            winRatePct = winRate,
            profitFactor = min(profitFactor, 99.9),
            netR = netR,
            maxDrawdownR = maxDdR,
            estimatedPnlUsd = estUsd,
            recentTrades = trades.takeLast(8).reversed()
        )
    }
}
