package com.example.core

import com.example.data.model.Candle
import com.example.data.model.StrategyConfig
import com.example.data.model.StrategySignal
import com.example.data.model.StrategyStatus
import com.example.data.model.StrategyType
import com.example.data.model.TradeBias
import com.example.data.model.TradeType
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/**
 * Deterministic Kotlin implementation of the three institutional MQL5 / Pine Script v5 strategies:
 * 1) Scalp_EMA_ATR (TradeType.SCALP): EMA Ribbon + ATR(14) * mult SL, tunable R:R, GMT window, max spread
 * 2) AsianBreakout_DayTrade (TradeType.DAY_TRADE): 00:00-07:00 GMT M15 High/Low + buffer, 07:00-20:00 GMT
 * 3) Swing_MTF_MACD_ADX (TradeType.SWING): D1 EMA(200) trend + H4 ADX(14) + H4 MACD(12,26,9) cross + ATR*mult SL
 */
object TradingStrategyEngine {

    fun evaluateAll(
        activeCandles: List<Candle>,
        m15Candles: List<Candle>,
        h4Candles: List<Candle>,
        d1Candles: List<Candle>,
        timeframe: String,
        bidPrice: Double,
        askPrice: Double,
        spreadPoints: Int,
        decimals: Int,
        pipSize: Double,
        nowMillis: Long = System.currentTimeMillis(),
        config: StrategyConfig = StrategyConfig()
    ): List<StrategySignal> {
        if (bidPrice <= 0.0 || askPrice <= 0.0) return emptyList()
        return listOf(
            evaluateScalpEmaAtr(
                candles = activeCandles,
                timeframe = timeframe,
                bid = bidPrice,
                ask = askPrice,
                spreadPoints = spreadPoints,
                decimals = decimals,
                pipSize = pipSize,
                nowMillis = nowMillis,
                config = config
            ),
            evaluateAsianBreakout(
                m15Candles = m15Candles,
                bid = bidPrice,
                ask = askPrice,
                decimals = decimals,
                pipSize = pipSize,
                nowMillis = nowMillis,
                config = config
            ),
            evaluateSwingMacdAdx(
                d1Candles = d1Candles,
                h4Candles = h4Candles,
                bid = bidPrice,
                ask = askPrice,
                decimals = decimals,
                pipSize = pipSize,
                config = config
            )
        )
    }

    fun evaluateScalpEmaAtr(
        candles: List<Candle>,
        timeframe: String,
        bid: Double,
        ask: Double,
        spreadPoints: Int,
        decimals: Int,
        pipSize: Double,
        nowMillis: Long = System.currentTimeMillis(),
        config: StrategyConfig = StrategyConfig()
    ): StrategySignal {
        val fmt = "%.${decimals}f"
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMillis }
        val gmtHour = utcCal.get(Calendar.HOUR_OF_DAY)
        val startH = config.scalpStartHourGmt.coerceIn(0, 23)
        val endH = config.scalpEndHourGmt.coerceIn(1, 24)
        val inSession = if (startH < endH) {
            gmtHour in startH until endH
        } else {
            gmtHour >= startH || gmtHour < endH
        }
        val spreadOk = spreadPoints <= config.maxSpreadPoints
        val minBarsNeeded = max(config.slowEmaPeriod + 5, 25)
        val rrText = "1:${"%.1f".format(config.scalpRiskReward)}"

        if (candles.size < minBarsNeeded) {
            return StrategySignal(
                type = StrategyType.SCALP_EMA_ATR,
                tradeType = TradeType.SCALP,
                name = "Scalp_EMA_ATR (${config.fastEmaPeriod}/${config.midEmaPeriod}/${config.slowEmaPeriod} + ATR14)",
                timeframeLabel = timeframe,
                status = StrategyStatus.WAITING,
                bias = TradeBias.CONSOLIDATION,
                entryPrice = bid,
                stopLoss = bid,
                tp1 = bid,
                tp2 = bid,
                slPips = 0.0,
                riskReward = rrText,
                confidence = 40,
                indicatorReadout = "Warming up (${candles.size}/$minBarsNeeded bars needed for EMA ${config.slowEmaPeriod})",
                ruleNote = "${"%02d".format(startH)}:00-${"%02d".format(endH)}:00 GMT • Spread ${spreadPoints}pt (max ${config.maxSpreadPoints}pt)",
                isAutoExecutable = false
            )
        }

        val closes = candles.map { it.close }
        val fastSeries = computeEma(closes, config.fastEmaPeriod)
        val midSeries = computeEma(closes, config.midEmaPeriod)
        val slowSeries = computeEma(closes, config.slowEmaPeriod)
        val atr14 = computeAtrWilder(candles, 14)

        val currIdx = candles.size - 2
        val prevIdx = candles.size - 3
        val fastCurr = fastSeries[currIdx]
        val fastPrev = fastSeries[prevIdx]
        val midCurr = midSeries[currIdx]
        val midPrev = midSeries[prevIdx]
        val slowCurr = slowSeries[currIdx]

        val bullishCross = fastPrev <= midPrev && fastCurr > midCurr && fastCurr > slowCurr
        val bearishCross = fastPrev >= midPrev && fastCurr < midCurr && fastCurr < slowCurr
        val bullishAligned = fastCurr > midCurr && fastCurr > slowCurr
        val bearishAligned = fastCurr < midCurr && fastCurr < slowCurr

        val bias = when {
            bullishCross || bullishAligned -> TradeBias.BULLISH
            bearishCross || bearishAligned -> TradeBias.BEARISH
            else -> TradeBias.CONSOLIDATION
        }

        val slDist = (atr14 * config.scalpAtrMultiplier).coerceAtLeast(pipSize * 3.0)
        val rr = config.scalpRiskReward.coerceIn(1.0, 10.0)
        val entry = if (bias == TradeBias.BEARISH) bid else ask
        val sl = if (bias == TradeBias.BEARISH) entry + slDist else entry - slDist
        val tp1 = if (bias == TradeBias.BEARISH) entry - (slDist * rr) else entry + (slDist * rr)
        val tp2 = if (bias == TradeBias.BEARISH) entry - (slDist * (rr * 1.5)) else entry + (slDist * (rr * 1.5))
        val slPips = if (pipSize > 0.0) slDist / pipSize else 0.0

        val status = when {
            (bullishCross || bearishCross) && inSession && spreadOk -> StrategyStatus.TRIGGERED
            (bullishCross || bearishCross) || bullishAligned || bearishAligned -> StrategyStatus.ALIGNED
            else -> StrategyStatus.WAITING
        }

        val confidence = when {
            status == StrategyStatus.TRIGGERED -> 90
            bullishCross || bearishCross -> if (spreadOk) 80 else 65
            bullishAligned || bearishAligned -> if (inSession && spreadOk) 74 else 60
            else -> 48
        }

        val crossState = when {
            bullishCross -> "${config.fastEmaPeriod}/${config.midEmaPeriod} Bull Cross > ${config.slowEmaPeriod} EMA"
            bearishCross -> "${config.fastEmaPeriod}/${config.midEmaPeriod} Bear Cross < ${config.slowEmaPeriod} EMA"
            bullishAligned -> "${config.fastEmaPeriod}>${config.midEmaPeriod}>${config.slowEmaPeriod} Bull Ribbon"
            bearishAligned -> "${config.fastEmaPeriod}<${config.midEmaPeriod}<${config.slowEmaPeriod} Bear Ribbon"
            else -> "Ribbon Tangled"
        }

        val sessionMsg = if (inSession) {
            "In Session (${"%02d".format(gmtHour)}:xx GMT)"
        } else {
            "Outside ${"%02d".format(startH)}-${"%02d".format(endH)} GMT"
        }
        val spreadMsg = if (spreadOk) {
            "Spread ${spreadPoints}pt OK"
        } else {
            "SPREAD SPIKE ${spreadPoints}pt > ${config.maxSpreadPoints}pt (Blocked)"
        }

        return StrategySignal(
            type = StrategyType.SCALP_EMA_ATR,
            tradeType = TradeType.SCALP,
            name = "Scalp_EMA_ATR (${config.fastEmaPeriod}/${config.midEmaPeriod}/${config.slowEmaPeriod} + ATR14)",
            timeframeLabel = timeframe,
            status = status,
            bias = bias,
            entryPrice = entry,
            stopLoss = sl,
            tp1 = tp1,
            tp2 = tp2,
            slPips = slPips,
            riskReward = rrText,
            confidence = confidence,
            indicatorReadout = "$crossState • EMA${config.fastEmaPeriod} ${fmt.format(fastCurr)} | EMA${config.midEmaPeriod} ${fmt.format(midCurr)} | EMA${config.slowEmaPeriod} ${fmt.format(slowCurr)} • ATR14 ${fmt.format(atr14)}",
            ruleNote = "$sessionMsg • $spreadMsg • SL=${config.scalpAtrMultiplier}×ATR (${"%.1f".format(slPips)}p)",
            isAutoExecutable = status == StrategyStatus.TRIGGERED
        )
    }

    fun evaluateAsianBreakout(
        m15Candles: List<Candle>,
        bid: Double,
        ask: Double,
        decimals: Int,
        pipSize: Double,
        nowMillis: Long = System.currentTimeMillis(),
        config: StrategyConfig = StrategyConfig()
    ): StrategySignal {
        val fmt = "%.${decimals}f"
        val utcTz = TimeZone.getTimeZone("UTC")
        val nowCal = Calendar.getInstance(utcTz).apply { timeInMillis = nowMillis }
        val todayYear = nowCal.get(Calendar.YEAR)
        val todayDoy = nowCal.get(Calendar.DAY_OF_YEAR)
        val utcHour = nowCal.get(Calendar.HOUR_OF_DAY)

        val barCal = Calendar.getInstance(utcTz)
        val todaysAsianBars = m15Candles.filter { bar ->
            barCal.timeInMillis = bar.timestampSec * 1000L
            barCal.get(Calendar.YEAR) == todayYear &&
                barCal.get(Calendar.DAY_OF_YEAR) == todayDoy &&
                barCal.get(Calendar.HOUR_OF_DAY) in 0..6
        }

        var usingPreviousDay = false
        val asianBars = if (todaysAsianBars.isNotEmpty()) {
            todaysAsianBars
        } else {
            usingPreviousDay = true
            val groupedByDay = m15Candles.filter { bar ->
                barCal.timeInMillis = bar.timestampSec * 1000L
                barCal.get(Calendar.HOUR_OF_DAY) in 0..6
            }.groupBy { bar ->
                barCal.timeInMillis = bar.timestampSec * 1000L
                barCal.get(Calendar.YEAR) * 1000 + barCal.get(Calendar.DAY_OF_YEAR)
            }
            val latestDayKey = groupedByDay.keys.maxOrNull()
            if (latestDayKey != null) groupedByDay[latestDayKey].orEmpty() else emptyList()
        }

        val rr = config.dayRiskReward.coerceIn(1.0, 10.0)
        val rrText = "1:${"%.1f".format(rr)}"

        if (asianBars.isEmpty()) {
            return StrategySignal(
                type = StrategyType.ASIAN_BREAKOUT,
                tradeType = TradeType.DAY_TRADE,
                name = "AsianBreakout_DayTrade (00-07 GMT)",
                timeframeLabel = "M15",
                status = StrategyStatus.WAITING,
                bias = TradeBias.CONSOLIDATION,
                entryPrice = bid,
                stopLoss = bid,
                tp1 = bid,
                tp2 = bid,
                slPips = 0.0,
                riskReward = rrText,
                confidence = 40,
                indicatorReadout = "No 00:00-07:00 GMT M15 bars in current feed window",
                ruleNote = "Trade window 07:00-20:00 GMT • Buffer ${config.asianBufferPoints}pt • EOD close 20:00 GMT",
                isAutoExecutable = false
            )
        }

        val rangeHigh = asianBars.maxOf { it.high }
        val rangeLow = asianBars.minOf { it.low }
        val pointSize = 10.0.pow(-decimals)
        val buffer = config.asianBufferPoints.toDouble() * pointSize
        val buyEntry = rangeHigh + buffer
        val sellEntry = rangeLow - buffer
        val slDist = (buyEntry - sellEntry).coerceAtLeast(pipSize * 4.0)
        val slPips = if (pipSize > 0.0) slDist / pipSize else 0.0

        val inTradeWindow = utcHour in 7..19 && !usingPreviousDay
        val brokeAbove = ask >= buyEntry
        val brokeBelow = bid <= sellEntry

        val bias: TradeBias
        val entry: Double
        val sl: Double
        val tp1: Double
        val tp2: Double
        val status: StrategyStatus
        val confidence: Int

        when {
            inTradeWindow && brokeAbove -> {
                bias = TradeBias.BULLISH
                entry = ask
                sl = sellEntry
                tp1 = entry + slDist * rr
                tp2 = entry + slDist * (rr * 1.5)
                status = StrategyStatus.TRIGGERED
                confidence = 88
            }
            inTradeWindow && brokeBelow -> {
                bias = TradeBias.BEARISH
                entry = bid
                sl = buyEntry
                tp1 = entry - slDist * rr
                tp2 = entry - slDist * (rr * 1.5)
                status = StrategyStatus.TRIGGERED
                confidence = 88
            }
            inTradeWindow -> {
                val distToBuy = abs(buyEntry - ask)
                val distToSell = abs(bid - sellEntry)
                if (distToBuy <= distToSell) {
                    bias = TradeBias.BULLISH
                    entry = buyEntry
                    sl = sellEntry
                    tp1 = buyEntry + slDist * rr
                    tp2 = buyEntry + slDist * (rr * 1.5)
                } else {
                    bias = TradeBias.BEARISH
                    entry = sellEntry
                    sl = buyEntry
                    tp1 = sellEntry - slDist * rr
                    tp2 = sellEntry - slDist * (rr * 1.5)
                }
                status = StrategyStatus.PENDING_BREAKOUT
                confidence = 72
            }
            else -> {
                bias = TradeBias.CONSOLIDATION
                entry = buyEntry
                sl = sellEntry
                tp1 = buyEntry + slDist * rr
                tp2 = sellEntry - slDist * rr
                status = StrategyStatus.WAITING
                confidence = 52
            }
        }

        val sessionTag = when {
            usingPreviousDay -> "Prev Asian Box (forming 00-07 GMT)"
            utcHour >= 20 -> "EOD Flat >= 20:00 GMT"
            utcHour < 7 -> "Building Asian Box (${"%02d".format(utcHour)}:xx GMT)"
            brokeAbove -> "Bullish Breakout Active"
            brokeBelow -> "Bearish Breakout Active"
            else -> "Inside Box — BuyStop ${fmt.format(buyEntry)} / SellStop ${fmt.format(sellEntry)}"
        }

        return StrategySignal(
            type = StrategyType.ASIAN_BREAKOUT,
            tradeType = TradeType.DAY_TRADE,
            name = "AsianBreakout_DayTrade (00-07 GMT)",
            timeframeLabel = "M15",
            status = status,
            bias = bias,
            entryPrice = entry,
            stopLoss = sl,
            tp1 = tp1,
            tp2 = tp2,
            slPips = slPips,
            riskReward = rrText,
            confidence = confidence,
            indicatorReadout = "Asian High ${fmt.format(rangeHigh)} / Low ${fmt.format(rangeLow)} • BuyStop ${fmt.format(buyEntry)} | SellStop ${fmt.format(sellEntry)}",
            ruleNote = "$sessionTag • Box SL ${"%.1f".format(slPips)}p • EOD Close 20:00 GMT",
            isAutoExecutable = status == StrategyStatus.TRIGGERED
        )
    }

    fun evaluateSwingMacdAdx(
        d1Candles: List<Candle>,
        h4Candles: List<Candle>,
        bid: Double,
        ask: Double,
        decimals: Int,
        pipSize: Double,
        config: StrategyConfig = StrategyConfig()
    ): StrategySignal {
        val fmt = "%.${decimals}f"
        val rr = config.swingRiskReward.coerceIn(1.5, 12.0)
        val rrText = "1:${"%.1f".format(rr)}"
        val adxMin = config.swingAdxThreshold.coerceIn(10.0, 50.0)

        if (d1Candles.size < 200 || h4Candles.size < 36) {
            return StrategySignal(
                type = StrategyType.SWING_MACD_ADX,
                tradeType = TradeType.SWING,
                name = "Swing_MTF_MACD_ADX (D1 200 EMA)",
                timeframeLabel = "H4 / D1",
                status = StrategyStatus.WAITING,
                bias = TradeBias.CONSOLIDATION,
                entryPrice = bid,
                stopLoss = bid,
                tp1 = bid,
                tp2 = bid,
                slPips = 0.0,
                riskReward = rrText,
                confidence = 40,
                indicatorReadout = "Loading MTF history (D1: ${d1Candles.size}/200 bars, H4: ${h4Candles.size}/36 bars)",
                ruleNote = "Requires ADX(14) >= ${"%.0f".format(adxMin)} + D1 200 EMA + H4 MACD(12,26,9) cross",
                isAutoExecutable = false
            )
        }

        val d1Ema200 = computeEma(d1Candles.map { it.close }, 200).lastOrNull() ?: bid
        val h4Closes = h4Candles.map { it.close }
        val (macdLine, signalLine) = computeMacd(h4Closes, 12, 26, 9)
        val adx14 = computeAdx(h4Candles, 14)
        val h4Atr14 = computeAtrWilder(h4Candles, 14)

        val h4LastClose = h4Candles.last().close
        val hasEnoughMacd = macdLine.size >= 3 && signalLine.size >= 3
        val currIdx = if (macdLine.size >= 3) macdLine.size - 2 else macdLine.lastIndex
        val prevIdx = (currIdx - 1).coerceAtLeast(0)

        val macdCurr = if (hasEnoughMacd) macdLine[currIdx] else 0.0
        val macdPrev = if (hasEnoughMacd) macdLine[prevIdx] else 0.0
        val sigCurr = if (hasEnoughMacd) signalLine[currIdx] else 0.0
        val sigPrev = if (hasEnoughMacd) signalLine[prevIdx] else 0.0

        val trendBull = h4LastClose > d1Ema200
        val trendBear = h4LastClose < d1Ema200
        val adxStrong = adx14 >= adxMin

        val macdBullCrossBelowZero = macdPrev <= sigPrev && macdCurr > sigCurr && macdCurr < 0.0
        val macdBearCrossAboveZero = macdPrev >= sigPrev && macdCurr < sigCurr && macdCurr > 0.0

        val bullMomentumAligned = trendBull && macdCurr > sigCurr
        val bearMomentumAligned = trendBear && macdCurr < sigCurr

        val bullishTrigger = trendBull && adxStrong && macdBullCrossBelowZero
        val bearishTrigger = trendBear && adxStrong && macdBearCrossAboveZero

        val bias = when {
            bullishTrigger || bullMomentumAligned -> TradeBias.BULLISH
            bearishTrigger || bearMomentumAligned -> TradeBias.BEARISH
            else -> TradeBias.CONSOLIDATION
        }

        val slDist = (h4Atr14 * config.swingAtrMultiplier).coerceAtLeast(pipSize * 10.0)
        val entry = if (bias == TradeBias.BEARISH) bid else ask
        val sl = if (bias == TradeBias.BEARISH) entry + slDist else entry - slDist
        val tp1 = if (bias == TradeBias.BEARISH) entry - (slDist * rr) else entry + (slDist * rr)
        val tp2 = if (bias == TradeBias.BEARISH) entry - (slDist * (rr * 1.5)) else entry + (slDist * (rr * 1.5))
        val beTrigger = if (bias == TradeBias.BEARISH) entry - slDist else entry + slDist
        val slPips = if (pipSize > 0.0) slDist / pipSize else 0.0

        val status = when {
            bullishTrigger || bearishTrigger -> StrategyStatus.TRIGGERED
            (bullMomentumAligned || bearMomentumAligned) && adxStrong -> StrategyStatus.ALIGNED
            else -> StrategyStatus.WAITING
        }

        val confidence = when {
            status == StrategyStatus.TRIGGERED -> 92
            status == StrategyStatus.ALIGNED -> 78
            bullMomentumAligned || bearMomentumAligned -> 64
            else -> 46
        }

        val d1Pos = if (trendBull) "> D1 EMA200" else "< D1 EMA200"
        val adxTag = if (adxStrong) "ADX ${"%.1f".format(adx14)} (>=${"%.0f".format(adxMin)} OK)" else "ADX ${"%.1f".format(adx14)} (<${"%.0f".format(adxMin)} Weak)"
        val macdTag = when {
            macdBullCrossBelowZero -> "MACD Bull Cross < 0"
            macdBearCrossAboveZero -> "MACD Bear Cross > 0"
            macdCurr > sigCurr -> "MACD > Sig"
            else -> "MACD < Sig"
        }

        return StrategySignal(
            type = StrategyType.SWING_MACD_ADX,
            tradeType = TradeType.SWING,
            name = "Swing_MTF_MACD_ADX (D1 200 EMA)",
            timeframeLabel = "H4 / D1",
            status = status,
            bias = bias,
            entryPrice = entry,
            stopLoss = sl,
            tp1 = tp1,
            tp2 = tp2,
            slPips = slPips,
            riskReward = rrText,
            confidence = confidence,
            indicatorReadout = "H4 $d1Pos (${fmt.format(d1Ema200)}) • $adxTag • $macdTag",
            ruleNote = "SL=${config.swingAtrMultiplier}×H4 ATR (${"%.1f".format(slPips)}p) • Move SL to BE at +1R (${fmt.format(beTrigger)})",
            isAutoExecutable = status == StrategyStatus.TRIGGERED
        )
    }

    fun computeEma(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val k = 2.0 / (period + 1.0)
        val out = ArrayList<Double>(values.size)
        if (values.size <= period) {
            var ema = values.first()
            out.add(ema)
            for (i in 1 until values.size) {
                ema = values[i] * k + ema * (1.0 - k)
                out.add(ema)
            }
            return out
        }

        var sum = 0.0
        for (i in 0 until period) {
            sum += values[i]
            val runningAvg = sum / (i + 1)
            out.add(runningAvg)
        }
        var ema = sum / period
        out[period - 1] = ema
        for (i in period until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            out.add(ema)
        }
        return out
    }

    fun computeAtrWilder(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size < 2) return 0.0
        val trs = DoubleArray(candles.size - 1)
        for (i in 1 until candles.size) {
            val curr = candles[i]
            val prevClose = candles[i - 1].close
            trs[i - 1] = max(
                curr.high - curr.low,
                max(abs(curr.high - prevClose), abs(curr.low - prevClose))
            )
        }
        if (trs.size <= period) return trs.average()
        var rma = 0.0
        for (i in 0 until period) rma += trs[i]
        rma /= period
        for (i in period until trs.size) {
            rma = ((rma * (period - 1)) + trs[i]) / period
        }
        return rma
    }

    fun computeMacd(
        closes: List<Double>,
        fast: Int = 12,
        slow: Int = 26,
        signal: Int = 9
    ): Pair<List<Double>, List<Double>> {
        if (closes.size < slow) return emptyList<Double>() to emptyList()
        val fastEma = computeEma(closes, fast)
        val slowEma = computeEma(closes, slow)
        val macdLine = closes.indices.map { idx -> fastEma[idx] - slowEma[idx] }
        val signalLine = computeEma(macdLine, signal)
        return macdLine to signalLine
    }

    fun computeAdx(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size <= period * 2) return 0.0
        val n = candles.size - 1
        val tr = DoubleArray(n)
        val plusDm = DoubleArray(n)
        val minusDm = DoubleArray(n)

        for (i in 1 until candles.size) {
            val curr = candles[i]
            val prev = candles[i - 1]
            val idx = i - 1
            tr[idx] = max(
                curr.high - curr.low,
                max(abs(curr.high - prev.close), abs(curr.low - prev.close))
            )
            val upMove = curr.high - prev.high
            val downMove = prev.low - curr.low
            plusDm[idx] = if (upMove > downMove && upMove > 0.0) upMove else 0.0
            minusDm[idx] = if (downMove > upMove && downMove > 0.0) downMove else 0.0
        }

        var smoothTr = 0.0
        var smoothPlus = 0.0
        var smoothMinus = 0.0
        for (i in 0 until period) {
            smoothTr += tr[i]
            smoothPlus += plusDm[i]
            smoothMinus += minusDm[i]
        }

        val dxValues = ArrayList<Double>(n - period + 1)
        for (i in period until n) {
            if (i > period) {
                smoothTr = smoothTr - (smoothTr / period) + tr[i]
                smoothPlus = smoothPlus - (smoothPlus / period) + plusDm[i]
                smoothMinus = smoothMinus - (smoothMinus / period) + minusDm[i]
            }
            val plusDi = if (smoothTr > 0.0) 100.0 * (smoothPlus / smoothTr) else 0.0
            val minusDi = if (smoothTr > 0.0) 100.0 * (smoothMinus / smoothTr) else 0.0
            val diSum = plusDi + minusDi
            val dx = if (diSum > 0.0) 100.0 * abs(plusDi - minusDi) / diSum else 0.0
            dxValues.add(dx)
        }

        if (dxValues.size < period) return dxValues.averageOrZero()
        var adx = 0.0
        for (i in 0 until period) adx += dxValues[i]
        adx /= period
        for (i in period until dxValues.size) {
            adx = ((adx * (period - 1)) + dxValues[i]) / period
        }
        return adx
    }

    private fun List<Double>.averageOrZero(): Double = if (isEmpty()) 0.0 else average()
}
