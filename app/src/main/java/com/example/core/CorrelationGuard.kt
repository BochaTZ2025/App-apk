package com.example.core

import com.example.data.model.EntryAlert
import com.example.data.model.ExposureWarning
import com.example.data.model.InstrumentCatalog
import com.example.data.model.JournalEntry
import com.example.data.model.JournalStatus
import com.example.data.model.SignalOutcome
import com.example.data.model.TradeBias

/**
 * Analyzes all currently active signals and pending journal trades to detect hidden
 * currency correlation / over-exposure (e.g., Long EURUSD + Long GBPUSD = 2x Short USD).
 */
object CorrelationGuard {

    private fun decomposePair(pair: String): Pair<String, String> =
        InstrumentCatalog.decomposePair(pair)

    fun analyzeExposure(
        alerts: List<EntryAlert>,
        journalEntries: List<JournalEntry>,
        riskPercentPerTrade: Double
    ): List<ExposureWarning> {
        val activeSignals = alerts.filter {
            it.outcomeEnum == SignalOutcome.ACTIVE &&
                (it.biasEnum == TradeBias.BULLISH || it.biasEnum == TradeBias.BEARISH)
        }
        val pendingJournals = journalEntries.filter {
            it.statusEnum == JournalStatus.PENDING &&
                (it.biasEnum == TradeBias.BULLISH || it.biasEnum == TradeBias.BEARISH)
        }

        // Key: "<CURRENCY>_<LONG|SHORT>" -> list of pair labels
        val buckets = linkedMapOf<String, MutableList<String>>()

        fun addTrade(pair: String, bias: TradeBias) {
            val (base, quote) = decomposePair(pair)
            val baseDir = if (bias == TradeBias.BULLISH) "LONG" else "SHORT"
            val quoteDir = if (bias == TradeBias.BULLISH) "SHORT" else "LONG"
            buckets.getOrPut("${base}_$baseDir") { mutableListOf() }.add("$pair (${if (bias == TradeBias.BULLISH) "BUY" else "SELL"})")
            buckets.getOrPut("${quote}_$quoteDir") { mutableListOf() }.add("$pair (${if (bias == TradeBias.BULLISH) "BUY" else "SELL"})")
        }

        activeSignals.forEach { addTrade(it.pair, it.biasEnum) }
        // Only add pending journal trades that aren't duplicates of the same active pair+bias
        val activeKeys = activeSignals.map { "${it.pair}_${it.bias}" }.toSet()
        pendingJournals.forEach { j ->
            if (!activeKeys.contains("${j.pair}_${j.bias}")) {
                addTrade(j.pair, j.biasEnum)
            }
        }

        return buckets.entries
            .filter { it.value.size >= 2 }
            .map { (key, pairs) ->
                val parts = key.split("_")
                val currency = parts.getOrElse(0) { "USD" }
                val direction = parts.getOrElse(1) { "LONG" }
                val combinedRisk = pairs.size * riskPercentPerTrade
                ExposureWarning(
                    currency = currency,
                    direction = direction,
                    activeCount = pairs.size,
                    pairs = pairs.distinct(),
                    combinedRiskPct = combinedRisk,
                    message = "${pairs.size} correlated positions are $direction $currency (${"%.1f".format(combinedRisk)}% combined risk): ${pairs.distinct().joinToString(", ")}"
                )
            }
            .sortedByDescending { it.activeCount }
    }
}
