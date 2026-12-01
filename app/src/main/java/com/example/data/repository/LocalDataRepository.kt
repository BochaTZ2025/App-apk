package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AlertSource
import com.example.data.model.EntryAlert
import com.example.data.model.JournalEntry
import com.example.data.model.JournalStatus
import com.example.data.model.PriceAlert
import com.example.data.model.PriceAlertDirection
import com.example.data.model.PropFirmConfig
import com.example.data.model.SignalOutcome
import com.example.data.model.StrategyConfig
import com.example.data.model.TradeBias
import com.example.data.model.TradeSetup
import com.example.data.model.TradeType
import com.example.data.model.TradingSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.fxDataStore by preferencesDataStore(name = "fx_vision_local_store")

class LocalDataRepository(private val context: Context) {

    private companion object {
        val KEY_JOURNAL_JSON = stringPreferencesKey("journal_entries_json")
        val KEY_ALERTS_JSON = stringPreferencesKey("entry_alerts_json")
        val KEY_PRICE_ALERTS_JSON = stringPreferencesKey("price_alerts_json")
        val KEY_STRATEGY_CONFIG_JSON = stringPreferencesKey("strategy_config_json")
        val KEY_PROP_FIRM_JSON = stringPreferencesKey("prop_firm_config_json")
        val KEY_DERIV_TOKEN = stringPreferencesKey("deriv_api_token")
        val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val KEY_ACCOUNT_BALANCE = doublePreferencesKey("account_balance_usd")
        val KEY_RISK_PERCENT = doublePreferencesKey("risk_percent_per_trade")
    }

    val notificationsEnabledFlow: Flow<Boolean> = context.fxDataStore.data.map { prefs ->
        prefs[KEY_NOTIFICATIONS_ENABLED] ?: true
    }

    val accountBalanceFlow: Flow<Double> = context.fxDataStore.data.map { prefs ->
        (prefs[KEY_ACCOUNT_BALANCE] ?: 10000.0).coerceAtLeast(0.0)
    }

    val riskPercentFlow: Flow<Double> = context.fxDataStore.data.map { prefs ->
        (prefs[KEY_RISK_PERCENT] ?: 1.0).coerceIn(0.1, 25.0)
    }

    val journalEntriesFlow: Flow<List<JournalEntry>> = context.fxDataStore.data.map { prefs ->
        decodeJournalList(prefs[KEY_JOURNAL_JSON].orEmpty())
    }

    val entryAlertsFlow: Flow<List<EntryAlert>> = context.fxDataStore.data.map { prefs ->
        decodeAlertList(prefs[KEY_ALERTS_JSON].orEmpty())
    }

    val priceAlertsFlow: Flow<List<PriceAlert>> = context.fxDataStore.data.map { prefs ->
        decodePriceAlertList(prefs[KEY_PRICE_ALERTS_JSON].orEmpty())
    }

    val strategyConfigFlow: Flow<StrategyConfig> = context.fxDataStore.data.map { prefs ->
        decodeStrategyConfig(prefs[KEY_STRATEGY_CONFIG_JSON].orEmpty())
    }

    val propFirmConfigFlow: Flow<PropFirmConfig> = context.fxDataStore.data.map { prefs ->
        decodePropFirmConfig(prefs[KEY_PROP_FIRM_JSON].orEmpty())
    }

    val derivTokenFlow: Flow<String> = context.fxDataStore.data.map { prefs ->
        prefs[KEY_DERIV_TOKEN].orEmpty()
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.fxDataStore.edit { prefs ->
            prefs[KEY_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setAccountBalance(balance: Double) {
        context.fxDataStore.edit { prefs ->
            prefs[KEY_ACCOUNT_BALANCE] = balance.coerceIn(0.0, 100_000_000.0)
        }
    }

    suspend fun setRiskPercent(riskPercent: Double) {
        context.fxDataStore.edit { prefs ->
            prefs[KEY_RISK_PERCENT] = riskPercent.coerceIn(0.1, 25.0)
        }
    }

    suspend fun setDerivToken(token: String) {
        context.fxDataStore.edit { prefs ->
            prefs[KEY_DERIV_TOKEN] = token.trim()
        }
    }

    suspend fun saveStrategyConfig(config: StrategyConfig) {
        context.fxDataStore.edit { prefs ->
            prefs[KEY_STRATEGY_CONFIG_JSON] = encodeStrategyConfig(config)
        }
    }

    suspend fun savePropFirmConfig(config: PropFirmConfig) {
        context.fxDataStore.edit { prefs ->
            prefs[KEY_PROP_FIRM_JSON] = encodePropFirmConfig(config)
        }
    }

    suspend fun addPriceAlert(
        pair: String,
        targetPrice: Double,
        direction: PriceAlertDirection,
        note: String
    ): Result<PriceAlert> = runCatching {
        val alert = PriceAlert(
            id = UUID.randomUUID().toString(),
            pair = pair.trim().uppercase(),
            targetPrice = targetPrice,
            direction = direction,
            note = note.trim(),
            isTriggered = false,
            createdAtMillis = System.currentTimeMillis()
        )
        context.fxDataStore.edit { prefs ->
            val current = decodePriceAlertList(prefs[KEY_PRICE_ALERTS_JSON].orEmpty()).toMutableList()
            current.add(0, alert)
            prefs[KEY_PRICE_ALERTS_JSON] = encodePriceAlertList(current.take(40))
        }
        alert
    }

    suspend fun markPriceAlertTriggered(alertId: String, timestampMillis: Long) {
        context.fxDataStore.edit { prefs ->
            val updated = decodePriceAlertList(prefs[KEY_PRICE_ALERTS_JSON].orEmpty()).map { a ->
                if (a.id == alertId) a.copy(isTriggered = true, triggeredAtMillis = timestampMillis) else a
            }
            prefs[KEY_PRICE_ALERTS_JSON] = encodePriceAlertList(updated)
        }
    }

    suspend fun deletePriceAlert(alertId: String) {
        context.fxDataStore.edit { prefs ->
            val remaining = decodePriceAlertList(prefs[KEY_PRICE_ALERTS_JSON].orEmpty())
                .filterNot { it.id == alertId }
            prefs[KEY_PRICE_ALERTS_JSON] = encodePriceAlertList(remaining)
        }
    }

    suspend fun saveJournalEntry(
        setup: TradeSetup,
        session: TradingSession,
        notes: String = ""
    ): Result<String> = runCatching {
        val id = UUID.randomUUID().toString()
        val nowMillis = System.currentTimeMillis()
        val newEntry = JournalEntry(
            id = id,
            userId = "local",
            pair = setup.pair.trim().ifBlank { "XAUUSD" },
            timeframe = setup.timeframe.trim().ifBlank { "M15" },
            bias = setup.bias.name,
            confidence = setup.confidence.coerceIn(0, 100).toLong(),
            entryZone = setup.entryZone.trim().ifBlank { "Market" },
            stopLoss = setup.stopLoss.trim().ifBlank { "N/A" },
            tp1 = setup.tp1.trim().ifBlank { "N/A" },
            tp2 = setup.tp2.trim().ifBlank { "N/A" },
            riskReward = setup.riskReward.trim().ifBlank { "1:2.0" },
            slPips = setup.slPips.coerceAtLeast(1.0),
            reasoning = setup.reasoning.take(12),
            invalidation = setup.invalidation.trim().ifBlank { "Break of structure invalidates setup." },
            status = JournalStatus.PENDING.name,
            session = session.name,
            rMultipleResult = 0.0,
            notes = notes.trim().take(500),
            tradeType = setup.tradeType.name,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
        context.fxDataStore.edit { prefs ->
            val current = decodeJournalList(prefs[KEY_JOURNAL_JSON].orEmpty()).toMutableList()
            current.add(0, newEntry)
            prefs[KEY_JOURNAL_JSON] = encodeJournalList(current)
        }
        id
    }

    suspend fun upsertSyncedJournalEntries(cloudEntries: List<JournalEntry>) {
        if (cloudEntries.isEmpty()) return
        context.fxDataStore.edit { prefs ->
            val local = decodeJournalList(prefs[KEY_JOURNAL_JSON].orEmpty()).associateBy { it.id }.toMutableMap()
            cloudEntries.forEach { cloud ->
                val existing = local[cloud.id]
                if (existing == null || cloud.updatedAtMillis > existing.updatedAtMillis) {
                    local[cloud.id] = cloud
                }
            }
            val merged = local.values.sortedByDescending { it.createdAtMillis }
            prefs[KEY_JOURNAL_JSON] = encodeJournalList(merged)
        }
    }

    suspend fun updateJournalEntryOutcome(
        entryId: String,
        status: JournalStatus,
        rMultipleResult: Double,
        notes: String
    ): Result<Unit> = runCatching {
        val nowMillis = System.currentTimeMillis()
        context.fxDataStore.edit { prefs ->
            val updated = decodeJournalList(prefs[KEY_JOURNAL_JSON].orEmpty()).map { entry ->
                if (entry.id == entryId) {
                    entry.copy(
                        status = status.name,
                        rMultipleResult = rMultipleResult.coerceIn(-20.0, 100.0),
                        notes = notes.trim().take(500),
                        updatedAtMillis = nowMillis
                    )
                } else {
                    entry
                }
            }
            prefs[KEY_JOURNAL_JSON] = encodeJournalList(updated)
        }
    }

    suspend fun deleteJournalEntry(entryId: String): Result<Unit> = runCatching {
        context.fxDataStore.edit { prefs ->
            val remaining = decodeJournalList(prefs[KEY_JOURNAL_JSON].orEmpty())
                .filterNot { it.id == entryId }
            prefs[KEY_JOURNAL_JSON] = encodeJournalList(remaining)
        }
    }

    suspend fun addEntryAlert(
        pair: String,
        timeframe: String,
        bias: TradeBias,
        confidence: Int,
        entryZone: String,
        stopLoss: String,
        tp1: String,
        tp2: String,
        riskReward: String,
        summary: String,
        source: AlertSource,
        tradeType: TradeType = TradeType.fromTimeframe(timeframe),
        createdByName: String = "FX Vision AI"
    ): Result<EntryAlert> = runCatching {
        require(bias == TradeBias.BULLISH || bias == TradeBias.BEARISH) {
            "Only directional BULLISH or BEARISH entries can trigger alerts."
        }
        val nowMillis = System.currentTimeMillis()
        val alert = EntryAlert(
            id = UUID.randomUUID().toString(),
            audience = "ALL_USERS",
            createdByUid = "fx_vision_engine",
            createdByName = createdByName.trim().ifBlank { "FX Vision AI" },
            pair = pair.trim().ifBlank { "XAUUSD" },
            timeframe = timeframe.trim().ifBlank { "M15" },
            bias = bias.name,
            confidence = confidence.coerceIn(50, 100).toLong(),
            entryZone = entryZone.trim().ifBlank { "Market" },
            stopLoss = stopLoss.trim().ifBlank { "N/A" },
            tp1 = tp1.trim().ifBlank { "N/A" },
            tp2 = tp2.trim().ifBlank { "N/A" },
            riskReward = riskReward.trim().ifBlank { "1:2.0" },
            summary = summary.trim().ifBlank { "High-probability entry detected." },
            source = source.name,
            tradeType = tradeType.name,
            createdAtMillis = nowMillis
        )
        context.fxDataStore.edit { prefs ->
            val current = decodeAlertList(prefs[KEY_ALERTS_JSON].orEmpty()).toMutableList()
            current.add(0, alert)
            prefs[KEY_ALERTS_JSON] = encodeAlertList(current.take(80))
        }
        alert
    }

    suspend fun updateEntryAlertOutcome(
        alertId: String,
        outcome: SignalOutcome,
        hitPrice: String,
        hitTimestampMillis: Long,
        resultPips: Double,
        resultR: Double
    ): Result<Unit> = runCatching {
        context.fxDataStore.edit { prefs ->
            val updated = decodeAlertList(prefs[KEY_ALERTS_JSON].orEmpty()).map { alert ->
                if (alert.id == alertId) {
                    alert.copy(
                        outcome = outcome.name,
                        hitPrice = hitPrice,
                        hitTimestampMillis = hitTimestampMillis,
                        resultPips = resultPips,
                        resultR = resultR,
                        isBreakevenProtected = if (outcome == SignalOutcome.ACTIVE) false else alert.isBreakevenProtected,
                        breakevenSetAtMillis = if (outcome == SignalOutcome.ACTIVE) 0L else alert.breakevenSetAtMillis,
                        marketAlertMessage = if (outcome == SignalOutcome.ACTIVE) "" else alert.marketAlertMessage
                    )
                } else {
                    alert
                }
            }
            prefs[KEY_ALERTS_JSON] = encodeAlertList(updated)
        }
    }

    suspend fun moveSignalToBreakeven(
        alertId: String,
        newStopLoss: String,
        timestampMillis: Long,
        message: String
    ): Result<Unit> = runCatching {
        context.fxDataStore.edit { prefs ->
            val updated = decodeAlertList(prefs[KEY_ALERTS_JSON].orEmpty()).map { alert ->
                if (alert.id == alertId) {
                    alert.copy(
                        stopLoss = newStopLoss,
                        isBreakevenProtected = true,
                        breakevenSetAtMillis = timestampMillis,
                        marketAlertMessage = message,
                        marketAlertAtMillis = timestampMillis
                    )
                } else {
                    alert
                }
            }
            prefs[KEY_ALERTS_JSON] = encodeAlertList(updated)
        }
    }

    suspend fun recordSignalMarketWarning(
        alertId: String,
        message: String,
        timestampMillis: Long
    ) {
        context.fxDataStore.edit { prefs ->
            val updated = decodeAlertList(prefs[KEY_ALERTS_JSON].orEmpty()).map { alert ->
                if (alert.id == alertId) {
                    alert.copy(
                        marketAlertMessage = message,
                        marketAlertAtMillis = timestampMillis
                    )
                } else {
                    alert
                }
            }
            prefs[KEY_ALERTS_JSON] = encodeAlertList(updated)
        }
    }

    private fun encodeJournalList(list: List<JournalEntry>): String {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("userId", e.userId)
                    put("pair", e.pair)
                    put("timeframe", e.timeframe)
                    put("bias", e.bias)
                    put("confidence", e.confidence)
                    put("entryZone", e.entryZone)
                    put("stopLoss", e.stopLoss)
                    put("tp1", e.tp1)
                    put("tp2", e.tp2)
                    put("riskReward", e.riskReward)
                    put("slPips", e.slPips)
                    put("reasoning", JSONArray(e.reasoning))
                    put("invalidation", e.invalidation)
                    put("status", e.status)
                    put("session", e.session)
                    put("rMultipleResult", e.rMultipleResult)
                    put("notes", e.notes)
                    put("tradeType", e.tradeType)
                    put("createdAtMillis", e.createdAtMillis)
                    put("updatedAtMillis", e.updatedAtMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeJournalList(raw: String): List<JournalEntry> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val rArr = obj.optJSONArray("reasoning")
                val reasons = if (rArr != null) {
                    (0 until rArr.length()).map { idx -> rArr.optString(idx) }
                } else emptyList()
                val tf = obj.optString("timeframe", "M15")
                JournalEntry(
                    id = obj.optString("id"),
                    userId = obj.optString("userId", "local"),
                    pair = obj.optString("pair", "XAUUSD"),
                    timeframe = tf,
                    bias = obj.optString("bias", TradeBias.BULLISH.name),
                    confidence = obj.optLong("confidence", 80L),
                    entryZone = obj.optString("entryZone"),
                    stopLoss = obj.optString("stopLoss"),
                    tp1 = obj.optString("tp1"),
                    tp2 = obj.optString("tp2"),
                    riskReward = obj.optString("riskReward", "1:2.0"),
                    slPips = obj.optDouble("slPips", 25.0),
                    reasoning = reasons,
                    invalidation = obj.optString("invalidation"),
                    status = obj.optString("status", JournalStatus.PENDING.name),
                    session = obj.optString("session", TradingSession.LONDON.name),
                    rMultipleResult = obj.optDouble("rMultipleResult", 0.0),
                    notes = obj.optString("notes"),
                    tradeType = obj.optString("tradeType", TradeType.fromTimeframe(tf).name),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeAlertList(list: List<EntryAlert>): String {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("pair", a.pair)
                    put("timeframe", a.timeframe)
                    put("bias", a.bias)
                    put("confidence", a.confidence)
                    put("entryZone", a.entryZone)
                    put("stopLoss", a.stopLoss)
                    put("tp1", a.tp1)
                    put("tp2", a.tp2)
                    put("riskReward", a.riskReward)
                    put("summary", a.summary)
                    put("source", a.source)
                    put("tradeType", a.tradeType)
                    put("createdByName", a.createdByName)
                    put("createdAtMillis", a.createdAtMillis)
                    put("outcome", a.outcome)
                    put("hitPrice", a.hitPrice)
                    put("hitTimestampMillis", a.hitTimestampMillis)
                    put("resultPips", a.resultPips)
                    put("resultR", a.resultR)
                    put("isBreakevenProtected", a.isBreakevenProtected)
                    put("breakevenSetAtMillis", a.breakevenSetAtMillis)
                    put("marketAlertMessage", a.marketAlertMessage)
                    put("marketAlertAtMillis", a.marketAlertAtMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeAlertList(raw: String): List<EntryAlert> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val tf = obj.optString("timeframe", "M15")
                EntryAlert(
                    id = obj.optString("id"),
                    audience = "ALL_USERS",
                    createdByUid = "fx_vision_engine",
                    createdByName = obj.optString("createdByName", "FX Vision AI"),
                    pair = obj.optString("pair", "XAUUSD"),
                    timeframe = tf,
                    bias = obj.optString("bias", TradeBias.BULLISH.name),
                    confidence = obj.optLong("confidence", 85L),
                    entryZone = obj.optString("entryZone"),
                    stopLoss = obj.optString("stopLoss"),
                    tp1 = obj.optString("tp1"),
                    tp2 = obj.optString("tp2"),
                    riskReward = obj.optString("riskReward", "1:2.5"),
                    summary = obj.optString("summary"),
                    source = obj.optString("source", AlertSource.AI_VISION.name),
                    tradeType = obj.optString("tradeType", TradeType.fromTimeframe(tf).name),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                    outcome = obj.optString("outcome", SignalOutcome.ACTIVE.name),
                    hitPrice = obj.optString("hitPrice", ""),
                    hitTimestampMillis = obj.optLong("hitTimestampMillis", 0L),
                    resultPips = obj.optDouble("resultPips", 0.0),
                    resultR = obj.optDouble("resultR", 0.0),
                    isBreakevenProtected = obj.optBoolean("isBreakevenProtected", false),
                    breakevenSetAtMillis = obj.optLong("breakevenSetAtMillis", 0L),
                    marketAlertMessage = obj.optString("marketAlertMessage", ""),
                    marketAlertAtMillis = obj.optLong("marketAlertAtMillis", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodePriceAlertList(list: List<PriceAlert>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("pair", p.pair)
                    put("targetPrice", p.targetPrice)
                    put("direction", p.direction.name)
                    put("note", p.note)
                    put("isTriggered", p.isTriggered)
                    put("createdAtMillis", p.createdAtMillis)
                    put("triggeredAtMillis", p.triggeredAtMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun decodePriceAlertList(raw: String): List<PriceAlert> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                PriceAlert(
                    id = obj.optString("id"),
                    pair = obj.optString("pair", "XAUUSD"),
                    targetPrice = obj.optDouble("targetPrice", 0.0),
                    direction = PriceAlertDirection.fromRaw(obj.optString("direction")),
                    note = obj.optString("note", ""),
                    isTriggered = obj.optBoolean("isTriggered", false),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                    triggeredAtMillis = obj.optLong("triggeredAtMillis", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeStrategyConfig(c: StrategyConfig): String = JSONObject().apply {
        put("fastEmaPeriod", c.fastEmaPeriod)
        put("midEmaPeriod", c.midEmaPeriod)
        put("slowEmaPeriod", c.slowEmaPeriod)
        put("scalpAtrMultiplier", c.scalpAtrMultiplier)
        put("scalpRiskReward", c.scalpRiskReward)
        put("maxSpreadPoints", c.maxSpreadPoints)
        put("scalpStartHourGmt", c.scalpStartHourGmt)
        put("scalpEndHourGmt", c.scalpEndHourGmt)
        put("asianBufferPoints", c.asianBufferPoints)
        put("dayRiskReward", c.dayRiskReward)
        put("swingAdxThreshold", c.swingAdxThreshold)
        put("swingAtrMultiplier", c.swingAtrMultiplier)
        put("swingRiskReward", c.swingRiskReward)
    }.toString()

    private fun decodeStrategyConfig(raw: String): StrategyConfig {
        if (raw.isBlank()) return StrategyConfig()
        return try {
            val obj = JSONObject(raw)
            StrategyConfig(
                fastEmaPeriod = obj.optInt("fastEmaPeriod", 8).coerceIn(3, 50),
                midEmaPeriod = obj.optInt("midEmaPeriod", 21).coerceIn(8, 100),
                slowEmaPeriod = obj.optInt("slowEmaPeriod", 50).coerceIn(20, 200),
                scalpAtrMultiplier = obj.optDouble("scalpAtrMultiplier", 1.5).coerceIn(0.5, 5.0),
                scalpRiskReward = obj.optDouble("scalpRiskReward", 2.0).coerceIn(1.0, 10.0),
                maxSpreadPoints = obj.optInt("maxSpreadPoints", 25).coerceIn(5, 150),
                scalpStartHourGmt = obj.optInt("scalpStartHourGmt", 8).coerceIn(0, 23),
                scalpEndHourGmt = obj.optInt("scalpEndHourGmt", 16).coerceIn(1, 24),
                asianBufferPoints = obj.optInt("asianBufferPoints", 20).coerceIn(0, 100),
                dayRiskReward = obj.optDouble("dayRiskReward", 2.0).coerceIn(1.0, 10.0),
                swingAdxThreshold = obj.optDouble("swingAdxThreshold", 25.0).coerceIn(10.0, 50.0),
                swingAtrMultiplier = obj.optDouble("swingAtrMultiplier", 2.0).coerceIn(0.5, 5.0),
                swingRiskReward = obj.optDouble("swingRiskReward", 3.0).coerceIn(1.5, 12.0)
            )
        } catch (_: Exception) {
            StrategyConfig()
        }
    }

    private fun encodePropFirmConfig(p: PropFirmConfig): String = JSONObject().apply {
        put("enabled", p.enabled)
        put("firmName", p.firmName)
        put("accountSize", p.accountSize)
        put("profitTargetPct", p.profitTargetPct)
        put("dailyDrawdownLimitPct", p.dailyDrawdownLimitPct)
        put("maxDrawdownLimitPct", p.maxDrawdownLimitPct)
    }.toString()

    private fun decodePropFirmConfig(raw: String): PropFirmConfig {
        if (raw.isBlank()) return PropFirmConfig()
        return try {
            val obj = JSONObject(raw)
            PropFirmConfig(
                enabled = obj.optBoolean("enabled", false),
                firmName = obj.optString("firmName", "FTMO / Funded Challenge"),
                accountSize = obj.optDouble("accountSize", 10000.0).coerceAtLeast(100.0),
                profitTargetPct = obj.optDouble("profitTargetPct", 8.0).coerceIn(1.0, 50.0),
                dailyDrawdownLimitPct = obj.optDouble("dailyDrawdownLimitPct", 4.0).coerceIn(0.5, 20.0),
                maxDrawdownLimitPct = obj.optDouble("maxDrawdownLimitPct", 10.0).coerceIn(1.0, 30.0)
            )
        } catch (_: Exception) {
            PropFirmConfig()
        }
    }
}
