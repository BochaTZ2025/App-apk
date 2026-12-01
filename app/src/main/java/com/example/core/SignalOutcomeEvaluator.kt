package com.example.core

import com.example.data.model.Candle
import com.example.data.model.EntryAlert
import com.example.data.model.InstrumentCatalog
import com.example.data.model.SignalOutcome
import com.example.data.model.TradeBias
import kotlin.math.abs

data class EvaluatedSignalHit(
    val outcome: SignalOutcome,
    val hitPrice: Double,
    val formattedHitPrice: String,
    val pips: Double,
    val rMultiple: Double,
    val hitTimestampMillis: Long
)

object SignalOutcomeEvaluator {

    fun evaluateHit(
        alert: EntryAlert,
        bidPrice: Double,
        askPrice: Double,
        candles: List<Candle>,
        pipSize: Double,
        decimals: Int,
        atr14: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): EvaluatedSignalHit? {
        val currentOutcome = alert.outcomeEnum
        if (currentOutcome == SignalOutcome.TP2_HIT ||
            currentOutcome == SignalOutcome.SL_HIT ||
            currentOutcome == SignalOutcome.BREAKEVEN_HIT ||
            currentOutcome == SignalOutcome.CLOSED_EARLY
        ) {
            return null
        }
        if (bidPrice <= 0.0) return null

        val entryPrice = parseEntryMidpoint(alert.entryZone) ?: return null
        val slPrice = parseSinglePrice(alert.stopLoss) ?: return null
        val tp1Price = parseSinglePrice(alert.tp1)
        val tp2Price = parseSinglePrice(alert.tp2)
        val effectivePipSize = if (pipSize > 0.0) pipSize else InstrumentCatalog.inferPipSize(alert.pair)
        val riskDist = abs(entryPrice - slPrice).takeIf { it > 0.0 }
            ?: (atr14.takeIf { it > 0.0 } ?: (effectivePipSize * 20.0))

        val isBullish = alert.biasEnum != TradeBias.BEARISH
        val effectiveAsk = if (askPrice > 0.0) askPrice else bidPrice

        // Chronological sweep across all candles opened at/after signal creation
        val postSignalCandles = candles
            .filter { (it.timestampSec * 1000L) >= alert.createdAtMillis }
            .sortedBy { it.timestampSec }

        var workingOutcome = currentOutcome
        var latestHitPrice = bidPrice
        var latestHitTs = nowMillis

        for (bar in postSignalCandles) {
            val barTs = bar.timestampSec * 1000L
            if (isBullish) {
                val slTouched = workingOutcome == SignalOutcome.ACTIVE && bar.low <= slPrice
                val tp2Touched = tp2Price != null && bar.high >= tp2Price
                val tp1Touched = tp1Price != null && bar.high >= tp1Price

                if (slTouched && !tp1Touched && !tp2Touched) {
                    workingOutcome = if (alert.isBreakevenProtected) SignalOutcome.BREAKEVEN_HIT else SignalOutcome.SL_HIT
                    latestHitPrice = slPrice
                    latestHitTs = barTs
                    break
                } else if (slTouched && (tp1Touched || tp2Touched)) {
                    // Within same bar: if open is closer to SL or bar closed bearish, conservatively treat SL first
                    val distOpenSl = abs(bar.open - slPrice)
                    val distOpenTp = tp1Price?.let { abs(it - bar.open) } ?: Double.MAX_VALUE
                    if (distOpenSl <= distOpenTp) {
                        workingOutcome = if (alert.isBreakevenProtected) SignalOutcome.BREAKEVEN_HIT else SignalOutcome.SL_HIT
                        latestHitPrice = slPrice
                        latestHitTs = barTs
                        break
                    }
                }

                if (tp2Touched) {
                    workingOutcome = SignalOutcome.TP2_HIT
                    latestHitPrice = tp2Price!!
                    latestHitTs = barTs
                    break
                } else if (workingOutcome == SignalOutcome.ACTIVE && tp1Touched) {
                    workingOutcome = SignalOutcome.TP1_HIT
                    latestHitPrice = tp1Price!!
                    latestHitTs = barTs
                }
            } else {
                val slTouched = workingOutcome == SignalOutcome.ACTIVE && bar.high >= slPrice
                val tp2Touched = tp2Price != null && bar.low <= tp2Price
                val tp1Touched = tp1Price != null && bar.low <= tp1Price

                if (slTouched && !tp1Touched && !tp2Touched) {
                    workingOutcome = if (alert.isBreakevenProtected) SignalOutcome.BREAKEVEN_HIT else SignalOutcome.SL_HIT
                    latestHitPrice = slPrice
                    latestHitTs = barTs
                    break
                } else if (slTouched && (tp1Touched || tp2Touched)) {
                    val distOpenSl = abs(slPrice - bar.open)
                    val distOpenTp = tp1Price?.let { abs(bar.open - it) } ?: Double.MAX_VALUE
                    if (distOpenSl <= distOpenTp) {
                        workingOutcome = if (alert.isBreakevenProtected) SignalOutcome.BREAKEVEN_HIT else SignalOutcome.SL_HIT
                        latestHitPrice = slPrice
                        latestHitTs = barTs
                        break
                    }
                }

                if (tp2Touched) {
                    workingOutcome = SignalOutcome.TP2_HIT
                    latestHitPrice = tp2Price!!
                    latestHitTs = barTs
                    break
                } else if (workingOutcome == SignalOutcome.ACTIVE && tp1Touched) {
                    workingOutcome = SignalOutcome.TP1_HIT
                    latestHitPrice = tp1Price!!
                    latestHitTs = barTs
                }
            }
        }

        // Finally check real-time Bid/Ask tick
        if (workingOutcome != SignalOutcome.TP2_HIT &&
            workingOutcome != SignalOutcome.SL_HIT &&
            workingOutcome != SignalOutcome.BREAKEVEN_HIT
        ) {
            if (isBullish) {
                when {
                    tp2Price != null && bidPrice >= tp2Price -> {
                        workingOutcome = SignalOutcome.TP2_HIT
                        latestHitPrice = tp2Price
                        latestHitTs = nowMillis
                    }
                    workingOutcome == SignalOutcome.ACTIVE && tp1Price != null && bidPrice >= tp1Price -> {
                        workingOutcome = SignalOutcome.TP1_HIT
                        latestHitPrice = tp1Price
                        latestHitTs = nowMillis
                    }
                    workingOutcome == SignalOutcome.ACTIVE && bidPrice <= slPrice -> {
                        workingOutcome = if (alert.isBreakevenProtected) SignalOutcome.BREAKEVEN_HIT else SignalOutcome.SL_HIT
                        latestHitPrice = slPrice
                        latestHitTs = nowMillis
                    }
                }
            } else {
                when {
                    tp2Price != null && effectiveAsk <= tp2Price -> {
                        workingOutcome = SignalOutcome.TP2_HIT
                        latestHitPrice = tp2Price
                        latestHitTs = nowMillis
                    }
                    workingOutcome == SignalOutcome.ACTIVE && tp1Price != null && effectiveAsk <= tp1Price -> {
                        workingOutcome = SignalOutcome.TP1_HIT
                        latestHitPrice = tp1Price
                        latestHitTs = nowMillis
                    }
                    workingOutcome == SignalOutcome.ACTIVE && effectiveAsk >= slPrice -> {
                        workingOutcome = if (alert.isBreakevenProtected) SignalOutcome.BREAKEVEN_HIT else SignalOutcome.SL_HIT
                        latestHitPrice = slPrice
                        latestHitTs = nowMillis
                    }
                }
            }
        }

        if (workingOutcome == currentOutcome) return null

        return buildHitResult(
            outcome = workingOutcome,
            hitPriceVal = latestHitPrice,
            entryPrice = entryPrice,
            riskDist = riskDist,
            pipSize = effectivePipSize,
            decimals = decimals,
            hitTimestampMillis = latestHitTs
        )
    }

    fun buildHitResult(
        outcome: SignalOutcome,
        hitPriceVal: Double,
        entryPrice: Double,
        riskDist: Double,
        pipSize: Double,
        decimals: Int,
        hitTimestampMillis: Long = System.currentTimeMillis()
    ): EvaluatedSignalHit {
        val pips = when (outcome) {
            SignalOutcome.SL_HIT -> -riskDist / pipSize
            SignalOutcome.BREAKEVEN_HIT -> 0.0
            else -> abs(hitPriceVal - entryPrice) / pipSize
        }
        val rMult = when (outcome) {
            SignalOutcome.SL_HIT -> -1.0
            SignalOutcome.BREAKEVEN_HIT -> 0.0
            else -> abs(hitPriceVal - entryPrice) / riskDist
        }
        return EvaluatedSignalHit(
            outcome = outcome,
            hitPrice = hitPriceVal,
            formattedHitPrice = "%.${decimals}f".format(hitPriceVal),
            pips = pips,
            rMultiple = rMult,
            hitTimestampMillis = hitTimestampMillis
        )
    }

    fun parseSinglePrice(raw: String): Double? {
        val match = Regex("""\d+(?:\.\d+)?""").find(raw.replace(",", "")) ?: return null
        return match.value.toDoubleOrNull()
    }

    fun parseEntryMidpoint(raw: String): Double? {
        val nums = Regex("""\d+(?:\.\d+)?""")
            .findAll(raw.replace(",", ""))
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
        return when {
            nums.isEmpty() -> null
            nums.size == 1 -> nums[0]
            else -> (nums[0] + nums[1]) / 2.0
        }
    }
}
