package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CurrencyType
import com.example.data.model.EntryAlert
import com.example.data.model.InstrumentCatalog
import com.example.data.model.MarketInstrument
import com.example.data.model.SignalOutcome
import com.example.data.model.StrategySignal
import com.example.data.model.StrategyStatus
import com.example.data.model.TradeBias
import com.example.data.model.TradeType
import com.example.ui.components.BiasBadge
import com.example.ui.components.CorrelationExposureBanner
import com.example.ui.components.CurrencyTypeBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.LegalDisclaimerFooter
import com.example.ui.components.PropFirmLockoutBanner
import com.example.ui.components.SpreadStatusPill
import com.example.ui.components.TradeTypeBadge
import com.example.ui.components.TrendPill
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BearishCrimsonDim
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderGlass
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.BullishEmeraldDim
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldAccentDim
import com.example.ui.theme.SurfaceHigher
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.FxVisionViewModel
import com.example.ui.viewmodel.SignalDollarMetrics
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class SignalFilter(val label: String) {
    ALL("All"),
    TP_HIT("TP Hit"),
    ACTIVE("Active"),
    SL_HIT("SL Hit"),
    BE_OR_CLOSED("BE / Closed")
}

private enum class TradeTypeFilter(val label: String, val target: TradeType?) {
    ALL("All Types", null),
    SCALP("Scalp", TradeType.SCALP),
    DAY("Day", TradeType.DAY_TRADE),
    SWING("Swing", TradeType.SWING)
}

private enum class CurrencyCategoryFilter(val label: String, val target: CurrencyType?) {
    ALL("All", null),
    METALS("Metals", CurrencyType.COMMODITY_METAL),
    MAJORS("Major FX", CurrencyType.MAJOR_FX),
    CROSSES("Cross FX", CurrencyType.CROSS_FX),
    INDICES("Indices", CurrencyType.INDEX)
}

@Composable
fun ScannerScreen(
    viewModel: FxVisionViewModel
) {
    val sessions by viewModel.sessionStatuses.collectAsStateWithLifecycle()
    val marketMap by viewModel.liveMarketState.collectAsStateWithLifecycle()
    val alertsState by viewModel.entryAlertsState.collectAsStateWithLifecycle()
    val accountBalance by viewModel.accountBalance.collectAsStateWithLifecycle()
    val riskPercent by viewModel.riskPercentPerTrade.collectAsStateWithLifecycle()
    val selectedPair by viewModel.selectedPair.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val strategyConfig by viewModel.strategyConfig.collectAsStateWithLifecycle()
    val backtestResult by viewModel.backtestResult.collectAsStateWithLifecycle()
    val priceAlerts by viewModel.priceAlerts.collectAsStateWithLifecycle()
    val propFirmProgress by viewModel.propFirmProgress.collectAsStateWithLifecycle()
    val exposureWarnings by viewModel.exposureWarnings.collectAsStateWithLifecycle()
    val derivStatus by viewModel.derivAccountStatus.collectAsStateWithLifecycle()
    val savedDerivToken by viewModel.savedDerivToken.collectAsStateWithLifecycle()
    val isAiVerifyingTpSl by viewModel.isAiVerifyingTpSl.collectAsStateWithLifecycle()
    val aiTpSlMonitorSummary by viewModel.aiTpSlMonitorSummary.collectAsStateWithLifecycle()

    var selectedFilter by remember { mutableStateOf(SignalFilter.ALL) }
    var selectedTypeFilter by remember { mutableStateOf(TradeTypeFilter.ALL) }
    var selectedCurrencyCategory by remember { mutableStateOf(CurrencyCategoryFilter.ALL) }
    var showBalanceModal by remember { mutableStateOf(false) }
    var showStrategyTunerModal by remember { mutableStateOf(false) }
    var showBacktestModal by remember { mutableStateOf(false) }
    var showPriceAlertModal by remember { mutableStateOf(false) }
    val activeInst = marketMap[selectedPair] ?: marketMap.values.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp)) {
            PropFirmLockoutBanner(progress = propFirmProgress)
            if (propFirmProgress.config.enabled && (propFirmProgress.dailyLossLocked || propFirmProgress.maxDrawdownBreached)) {
                Spacer(Modifier.height(10.dp))
            }
            CorrelationExposureBanner(warnings = exposureWarnings)
            if (exposureWarnings.isNotEmpty()) Spacer(Modifier.height(10.dp))

            // 1. TRADING SESSION & KILLZONE TRACKER
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = CyanSignal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "SESSION & KILLZONE TRACKER",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSignal,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sessions.forEach { s ->
                        val accent = when {
                            s.isKillzone -> GoldAccent
                            s.isOpen -> BullishEmerald
                            else -> TextMuted
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgPrimary)
                                .border(
                                    1.dp,
                                    if (s.isKillzone) GoldAccent.copy(alpha = 0.55f) else BorderGlass,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(10.dp)
                        ) {
                            Text(
                                text = s.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = when {
                                    s.isKillzone -> "KILLZONE"
                                    s.isOpen -> "OPEN"
                                    else -> "CLOSED"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = s.countdownLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 2. MULTI-TIMEFRAME CONFLUENCE WATCHLIST (100% UNLOCKED)
            GlassCard {
                val allInstruments = marketMap.values.toList()
                val filteredInstruments = remember(allInstruments, selectedCurrencyCategory) {
                    val targetType = selectedCurrencyCategory.target
                    if (targetType == null) allInstruments
                    else allInstruments.filter { it.currencyTypeEnum == targetType }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Multi-Timeframe Scanner",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tap any pair to open Live Chart & AI scan",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(BullishEmeraldDim)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("scanner_open_count_badge")
                    ) {
                        Text(
                            text = "ALL ${InstrumentCatalog.allSymbols.size} OPEN",
                            style = MaterialTheme.typography.labelSmall,
                            color = BullishEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Currency Type Filter Chips (All | Metals | Major FX | Cross FX | Indices)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CurrencyCategoryFilter.entries.forEach { cat ->
                        val isSel = cat == selectedCurrencyCategory
                        val catCount = if (cat.target == null) {
                            InstrumentCatalog.instruments.size
                        } else {
                            InstrumentCatalog.instruments.count { it.currencyType == cat.target }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) CyanSignal.copy(alpha = 0.18f) else SurfaceHigher)
                                .border(
                                    1.dp,
                                    if (isSel) CyanSignal else BorderGlass,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedCurrencyCategory = cat }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("scanner_category_${cat.name.lowercase()}")
                        ) {
                            Text(
                                text = "${cat.label} ($catCount)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSel) CyanSignal else TextMuted,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("PAIR / TYPE", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(1.45f))
                    Text("H4", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.75f))
                    Text("H1", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.75f))
                    Text("M15", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.75f))
                    Text("CONF", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.7f))
                    Spacer(Modifier.width(36.dp))
                }

                HorizontalDivider(color = BorderGlass)

                if (allInstruments.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = GoldAccent, modifier = Modifier.size(24.dp))
                    }
                } else {
                    filteredInstruments.forEachIndexed { idx, inst ->
                        ScannerWatchlistRow(
                            instrument = inst,
                            onSelectPair = {
                                viewModel.selectPair(inst.symbol)
                                viewModel.selectTab(AppTab.ANALYZE)
                            },
                            onNotify = {
                                viewModel.triggerScannerInstrumentAlert(inst)
                            }
                        )
                        if (idx < filteredInstruments.lastIndex) {
                            HorizontalDivider(color = BorderGlass)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 2B. INSTITUTIONAL STRATEGY ENGINE (SCALP / DAY / SWING) + TUNER + BACKTESTER
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.AutoGraph,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Live Strategy Engine (Scalp / Day / Swing)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${activeInst?.symbol ?: selectedPair} $selectedTimeframe",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                if (activeInst != null) {
                                    SpreadStatusPill(
                                        spreadPoints = activeInst.spreadPoints,
                                        maxSpreadPoints = strategyConfig.maxSpreadPoints
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceHigher)
                                .border(1.dp, BorderGlass, RoundedCornerShape(8.dp))
                                .clickable { showStrategyTunerModal = true }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("open_strategy_tuner_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = "Tune strategy parameters", tint = CyanSignal, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tune", style = MaterialTheme.typography.labelSmall, color = CyanSignal, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(GoldAccentDim)
                                .border(1.dp, GoldAccent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .clickable {
                                    showBacktestModal = true
                                    viewModel.runStrategyBacktest(
                                        com.example.data.model.StrategyType.SCALP_EMA_ATR,
                                        activeInst?.symbol ?: selectedPair
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("open_backtest_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Backtest strategy", tint = GoldAccent, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Backtest", style = MaterialTheme.typography.labelSmall, color = GoldAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Quick Pair Switcher
                if (marketMap.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        marketMap.keys.forEach { sym ->
                            val isSel = sym == (activeInst?.symbol ?: selectedPair)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) GoldAccentDim else SurfaceHigher)
                                    .border(
                                        1.dp,
                                        if (isSel) GoldAccent else BorderGlass,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { viewModel.selectPair(sym) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("strategy_pair_${sym.lowercase()}")
                            ) {
                                Text(
                                    text = sym,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSel) GoldAccent else TextMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                val signals = activeInst?.strategySignals.orEmpty()
                if (activeInst == null || signals.isEmpty()) {
                    Text(
                        text = if (activeInst?.isLiveFeedConnected == false) {
                            "Strategy engine offline — waiting for live market OHLC & Bid/Ask feed."
                        } else {
                            "Evaluating EMA(${strategyConfig.fastEmaPeriod}/${strategyConfig.midEmaPeriod}/${strategyConfig.slowEmaPeriod}), Asian M15 Box, D1 200 EMA, H4 MACD & ADX(14)..."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        signals.forEach { signal ->
                            StrategySignalCard(
                                instrument = activeInst,
                                signal = signal,
                                onLogSignal = { viewModel.triggerStrategySignal(activeInst, signal) }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 2C. CUSTOM PRICE ALERTS WATCHLIST
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Custom Price Alerts (${priceAlerts.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Notify instantly when price crosses your key level",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(CyanSignal.copy(alpha = 0.16f))
                            .border(1.dp, CyanSignal.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .clickable { showPriceAlertModal = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("scanner_add_price_alert_button")
                    ) {
                        Text("+ Set Alert", style = MaterialTheme.typography.labelSmall, color = CyanSignal, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (priceAlerts.isEmpty()) {
                    Text(
                        text = "No custom price alerts yet. Tap '+ Set Alert' to get notified at any key S/R or Order Block price.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        priceAlerts.forEach { pa ->
                            val fmtPrice = marketMap[pa.pair]?.formatPrice(pa.targetPrice) ?: "%.2f".format(pa.targetPrice)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BgPrimary)
                                    .border(
                                        1.dp,
                                        if (pa.isTriggered) BullishEmerald.copy(alpha = 0.5f) else BorderGlass,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${pa.pair} ${pa.direction.name} $fmtPrice",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (pa.isTriggered) BullishEmerald else TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val statusLabel = if (pa.isTriggered) {
                                        "TRIGGERED at ${formatShortDateTime(pa.triggeredAtMillis)}"
                                    } else {
                                        "ACTIVE • Monitoring live Bid"
                                    }
                                    Text(
                                        text = if (pa.note.isNotBlank()) "$statusLabel • ${pa.note}" else statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (pa.isTriggered) BullishEmerald else TextMuted
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deletePriceAlert(pa.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete price alert",
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3. SIGNAL HISTORY & TP/SL HIT TIMESTAMPS (WITH BREAKEVEN & EARLY CLOSE)
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = BullishEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Signal History & TP/SL Times",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Exact Open / TP / SL timestamps + Market Change Alerts",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(GoldAccentDim)
                            .border(1.dp, GoldAccent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable { showBalanceModal = true }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("signals_edit_balance_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = "Edit account balance",
                            tint = GoldAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Edit Bal",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // AI Automatic TP / Stop Loss Monitor Bar (no manual tapping needed)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CyanSignal.copy(alpha = 0.10f))
                        .border(1.dp, CyanSignal.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("ai_tpsl_monitor_bar"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "AI Auto-Tracking TP and SL",
                            tint = CyanSignal,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "AI Auto-Tracking TP & Stop Loss",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanSignal,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = aiTpSlMonitorSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isAiVerifyingTpSl) SurfaceHigher else GoldAccentDim)
                            .border(1.dp, if (isAiVerifyingTpSl) BorderGlass else GoldAccent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                            .clickable(enabled = !isAiVerifyingTpSl) { viewModel.runAiTpSlVerificationNow() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("ai_verify_tpsl_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isAiVerifyingTpSl) "Checking..." else "AI Check",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAiVerifyingTpSl) TextMuted else GoldAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                when (val state = alertsState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = BullishEmerald, modifier = Modifier.size(24.dp))
                        }
                    }

                    is UiState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = BearishCrimson
                        )
                    }

                    is UiState.Success -> {
                        val allAlerts = state.data
                        val typeFilteredAlerts = if (selectedTypeFilter.target == null) {
                            allAlerts
                        } else {
                            allAlerts.filter { it.tradeTypeEnum == selectedTypeFilter.target }
                        }

                        val tpHitAlerts = typeFilteredAlerts.filter {
                            it.outcomeEnum == SignalOutcome.TP1_HIT || it.outcomeEnum == SignalOutcome.TP2_HIT
                        }
                        val slHitAlerts = typeFilteredAlerts.filter { it.outcomeEnum == SignalOutcome.SL_HIT }
                        val activeAlerts = typeFilteredAlerts.filter { it.outcomeEnum == SignalOutcome.ACTIVE }
                        val beOrClosedAlerts = typeFilteredAlerts.filter {
                            it.outcomeEnum == SignalOutcome.BREAKEVEN_HIT || it.outcomeEnum == SignalOutcome.CLOSED_EARLY
                        }
                        val closedAlerts = typeFilteredAlerts.filter { it.outcomeEnum.isClosed }
                        val decisiveAlerts = tpHitAlerts + slHitAlerts
                        val winRatePct = if (decisiveAlerts.isNotEmpty()) {
                            (tpHitAlerts.size * 100.0 / decisiveAlerts.size)
                        } else 0.0
                        val netPips = closedAlerts.sumOf { it.resultPips }
                        val netUsd = closedAlerts.sumOf {
                            viewModel.computeSignalDollarMetrics(it, accountBalance, riskPercent).realizedUsd
                        }
                        val projectedBalance = (accountBalance + netUsd).coerceAtLeast(0.0)

                        // Balance & Signal Performance Summary Grid
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgPrimary)
                                .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SignalSummaryStat(
                                    label = "MY BALANCE (${riskPercent}% risk)",
                                    value = "$${"%,.2f".format(accountBalance)}",
                                    color = GoldAccent,
                                    modifier = Modifier.weight(1f)
                                )
                                SignalSummaryStat(
                                    label = "BALANCE AFTER SIGNALS",
                                    value = "$${"%,.2f".format(projectedBalance)}",
                                    color = if (netUsd >= 0) BullishEmerald else BearishCrimson,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SignalSummaryStat(
                                    label = "TP HITS (${tpHitAlerts.size}/${decisiveAlerts.size})",
                                    value = if (decisiveAlerts.isEmpty()) "--" else "${"%.0f".format(winRatePct)}%",
                                    color = BullishEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                SignalSummaryStat(
                                    label = "NET PIPS",
                                    value = "${if (netPips >= 0) "+" else ""}%.1fp".format(netPips),
                                    color = if (netPips >= 0) BullishEmerald else BearishCrimson,
                                    modifier = Modifier.weight(1f)
                                )
                                SignalSummaryStat(
                                    label = "NET RESULT",
                                    value = "${if (netUsd >= 0) "+" else "-"}$%.2f".format(abs(netUsd)),
                                    color = if (netUsd >= 0) BullishEmerald else BearishCrimson,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Trade Type Filter Chips (All Types | Scalp | Day | Swing)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TradeTypeFilter.entries.forEach { tFilter ->
                                val selected = tFilter == selectedTypeFilter
                                val count = if (tFilter.target == null) allAlerts.size else allAlerts.count { it.tradeTypeEnum == tFilter.target }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) GoldAccentDim else SurfaceHigher)
                                        .border(1.dp, if (selected) GoldAccent else BorderGlass, RoundedCornerShape(8.dp))
                                        .clickable { selectedTypeFilter = tFilter }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                        .testTag("trade_type_filter_${tFilter.name.lowercase()}")
                                ) {
                                    Text(
                                        text = "${tFilter.label} ($count)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) GoldAccent else TextMuted,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        // Outcome Filter Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SignalFilter.entries.forEach { filter ->
                                val count = when (filter) {
                                    SignalFilter.ALL -> typeFilteredAlerts.size
                                    SignalFilter.TP_HIT -> tpHitAlerts.size
                                    SignalFilter.ACTIVE -> activeAlerts.size
                                    SignalFilter.SL_HIT -> slHitAlerts.size
                                    SignalFilter.BE_OR_CLOSED -> beOrClosedAlerts.size
                                }
                                val selected = filter == selectedFilter
                                val chipColor = when (filter) {
                                    SignalFilter.ALL -> CyanSignal
                                    SignalFilter.TP_HIT -> BullishEmerald
                                    SignalFilter.ACTIVE -> GoldAccent
                                    SignalFilter.SL_HIT -> BearishCrimson
                                    SignalFilter.BE_OR_CLOSED -> Color(0xFFE1BEE7)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) chipColor.copy(alpha = 0.18f) else SurfaceHigher)
                                        .border(
                                            1.dp,
                                            if (selected) chipColor else BorderGlass,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { selectedFilter = filter }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("signal_filter_${filter.name.lowercase()}")
                                ) {
                                    Text(
                                        text = "${filter.label} ($count)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) chipColor else TextMuted,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        val filteredAlerts = when (selectedFilter) {
                            SignalFilter.ALL -> typeFilteredAlerts
                            SignalFilter.TP_HIT -> tpHitAlerts
                            SignalFilter.ACTIVE -> activeAlerts
                            SignalFilter.SL_HIT -> slHitAlerts
                            SignalFilter.BE_OR_CLOSED -> beOrClosedAlerts
                        }

                        if (filteredAlerts.isEmpty()) {
                            Text(
                                text = if (allAlerts.isEmpty()) {
                                    "No signals yet. Scan a chart or tap Notify on any pair to log a signal and track its TP/SL timestamps."
                                } else {
                                    "No signals match '${selectedTypeFilter.label} / ${selectedFilter.label}'."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        } else {
                            filteredAlerts.forEach { alert ->
                                val metrics = viewModel.computeSignalDollarMetrics(
                                    alert = alert,
                                    balance = accountBalance,
                                    riskPct = riskPercent
                                )
                                val liveInst = marketMap[alert.pair]
                                EntryAlertItemCard(
                                    alert = alert,
                                    metrics = metrics,
                                    accountBalance = accountBalance,
                                    liveInstrument = liveInst,
                                    onOpenChart = {
                                        viewModel.selectPair(alert.pair)
                                        viewModel.selectTab(AppTab.ANALYZE)
                                    },
                                    onMoveToBreakeven = { viewModel.moveSignalToBreakeven(alert) },
                                    onCloseEarly = { viewModel.closeSignalEarlyAtMarket(alert) },
                                    onMarkOutcome = { outcome ->
                                        viewModel.markSignalOutcome(alert, outcome)
                                    }
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }

            LegalDisclaimerFooter()
        }
    }

    if (showBalanceModal) {
        AccountBalanceModal(
            currentBalance = accountBalance,
            currentRiskPercent = riskPercent,
            derivStatus = derivStatus,
            savedDerivToken = savedDerivToken,
            onConnectDeriv = { viewModel.connectDerivAccount(it) },
            onDisconnectDeriv = { viewModel.disconnectDerivAccount() },
            onSave = { bal, pct -> viewModel.updateAccountBalanceAndRisk(bal, pct) },
            onDismiss = { showBalanceModal = false }
        )
    }

    if (showStrategyTunerModal) {
        StrategyTunerModal(
            currentConfig = strategyConfig,
            onSave = { viewModel.updateStrategyConfig(it) },
            onReset = { viewModel.resetStrategyConfig() },
            onDismiss = { showStrategyTunerModal = false }
        )
    }

    if (showBacktestModal) {
        BacktestModal(
            initialPair = activeInst?.symbol ?: selectedPair,
            summary = backtestResult,
            onRunBacktest = { st, pair -> viewModel.runStrategyBacktest(st, pair) },
            onDismiss = { showBacktestModal = false }
        )
    }

    if (showPriceAlertModal) {
        PriceAlertModal(
            initialPair = activeInst?.symbol ?: selectedPair,
            livePrice = activeInst?.bidPrice ?: 0.0,
            decimals = activeInst?.decimals ?: 2,
            onCreate = { pair, target, dir, note ->
                viewModel.createPriceAlert(pair, target, dir, note)
            },
            onDismiss = { showPriceAlertModal = false }
        )
    }
}

@Composable
private fun SignalSummaryStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceHigher)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ScannerWatchlistRow(
    instrument: MarketInstrument,
    onSelectPair: () -> Unit,
    onNotify: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectPair() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1.45f)) {
            Text(
                text = instrument.symbol,
                style = MaterialTheme.typography.titleSmall,
                color = if (instrument.symbol == "XAUUSD") GoldAccent else TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (instrument.livePrice > 0.0) {
                    "${instrument.formatPrice(instrument.livePrice)} • ${instrument.currencyTypeEnum.shortLabel}"
                } else {
                    "Offline • ${instrument.currencyTypeEnum.shortLabel}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Box(modifier = Modifier.weight(0.75f).padding(end = 3.dp)) {
            TrendPill(direction = instrument.h4Trend)
        }
        Box(modifier = Modifier.weight(0.75f).padding(end = 3.dp)) {
            TrendPill(direction = instrument.h1Trend)
        }
        Box(modifier = Modifier.weight(0.75f).padding(end = 3.dp)) {
            TrendPill(direction = instrument.m15Trend)
        }
        Text(
            text = if (instrument.confluenceScore > 0) "${instrument.confluenceScore}%" else "--",
            style = MaterialTheme.typography.labelMedium,
            color = if (instrument.confluenceScore >= 75) BullishEmerald else GoldAccent,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(0.7f)
        )
        IconButton(
            onClick = onNotify,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Campaign,
                contentDescription = "Notify ${instrument.symbol} entry alert",
                tint = GoldAccent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryAlertItemCard(
    alert: EntryAlert,
    metrics: SignalDollarMetrics,
    accountBalance: Double,
    liveInstrument: MarketInstrument?,
    onOpenChart: () -> Unit,
    onMoveToBreakeven: () -> Unit,
    onCloseEarly: () -> Unit,
    onMarkOutcome: (SignalOutcome) -> Unit
) {
    val outcome = alert.outcomeEnum
    val outcomeColor = when (outcome) {
        SignalOutcome.TP2_HIT, SignalOutcome.TP1_HIT -> BullishEmerald
        SignalOutcome.SL_HIT -> BearishCrimson
        SignalOutcome.BREAKEVEN_HIT -> GoldAccent
        SignalOutcome.CLOSED_EARLY -> Color(0xFFE1BEE7)
        SignalOutcome.ACTIVE -> CyanSignal
    }
    val outcomeBg = when (outcome) {
        SignalOutcome.TP2_HIT, SignalOutcome.TP1_HIT -> BullishEmeraldDim
        SignalOutcome.SL_HIT -> BearishCrimsonDim
        SignalOutcome.BREAKEVEN_HIT -> GoldAccentDim
        SignalOutcome.CLOSED_EARLY -> Color(0xFFAB47BC).copy(alpha = 0.16f)
        SignalOutcome.ACTIVE -> CyanSignal.copy(alpha = 0.14f)
    }
    val outcomeLabel = when (outcome) {
        SignalOutcome.TP2_HIT -> "TP2 HIT"
        SignalOutcome.TP1_HIT -> "TP1 HIT"
        SignalOutcome.SL_HIT -> "SL HIT"
        SignalOutcome.BREAKEVEN_HIT -> "BREAKEVEN HIT"
        SignalOutcome.CLOSED_EARLY -> "CLOSED EARLY"
        SignalOutcome.ACTIVE -> "ACTIVE"
    }

    val openedStr = if (alert.createdAtMillis > 0L) {
        formatShortDateTime(alert.createdAtMillis)
    } else "Just now"
    val closedStr = if (alert.hitTimestampMillis > 0L) {
        formatShortDateTime(alert.hitTimestampMillis)
    } else ""
    val durationStr = if (alert.createdAtMillis > 0L && alert.hitTimestampMillis > alert.createdAtMillis) {
        formatDuration(alert.hitTimestampMillis - alert.createdAtMillis)
    } else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(1.dp, outcomeColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clickable { onOpenChart() }
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "${alert.pair} ${alert.timeframe}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                CurrencyTypeBadge(pair = alert.pair, compact = true)
                TradeTypeBadge(tradeType = alert.tradeTypeEnum)
                BiasBadge(bias = alert.biasEnum)
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(outcomeBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (outcome == SignalOutcome.TP1_HIT || outcome == SignalOutcome.TP2_HIT) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = BullishEmerald,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = outcomeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = outcomeColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = "${alert.createdByName} • ${alert.confidence}% • R:R ${alert.riskReward}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Text(
            text = buildString {
                append("Opened: $openedStr")
                if (closedStr.isNotEmpty()) {
                    append("  •  Hit/Closed: $closedStr")
                    if (durationStr.isNotEmpty()) append(" ($durationStr)")
                }
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (closedStr.isNotEmpty()) GoldAccent else CyanSignal,
            fontWeight = FontWeight.SemiBold
        )

        if (alert.isBreakevenProtected) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(BullishEmeraldDim)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = BullishEmerald, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "BREAKEVEN PROTECTED (SL @ ${alert.stopLoss})",
                    style = MaterialTheme.typography.labelSmall,
                    color = BullishEmerald,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (alert.marketAlertMessage.isNotBlank() && outcome == SignalOutcome.ACTIVE) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(GoldAccentDim)
                    .border(1.dp, GoldAccent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = alert.marketAlertMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = "Entry ${alert.entryZone}  |  SL ${alert.stopLoss}",
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary
        )
        Text(
            text = "TP1 ${alert.tp1}  |  TP2 ${alert.tp2}",
            style = MaterialTheme.typography.labelMedium,
            color = GoldAccent
        )

        Spacer(Modifier.height(8.dp))

        // Signal TP Result / Projected Balance Impact Banner
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(outcomeBg)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            when (outcome) {
                SignalOutcome.TP1_HIT, SignalOutcome.TP2_HIT -> {
                    val newBal = accountBalance + metrics.realizedUsd
                    Text(
                        text = "$outcomeLabel @ ${alert.hitPrice.ifBlank { alert.tp1 }} ($closedStr)",
                        style = MaterialTheme.typography.labelSmall,
                        color = BullishEmerald,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Result: +${"%.1f".format(alert.resultPips)} pips  •  +${"%.1f".format(alert.resultR)}R  •  +$${"%,.2f".format(metrics.realizedUsd)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Balance after TP: $${"%,.2f".format(newBal)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BullishEmerald
                    )
                }

                SignalOutcome.SL_HIT -> {
                    val newBal = (accountBalance + metrics.realizedUsd).coerceAtLeast(0.0)
                    Text(
                        text = "SL Hit @ ${alert.hitPrice.ifBlank { alert.stopLoss }} ($closedStr)",
                        style = MaterialTheme.typography.labelSmall,
                        color = BearishCrimson,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Result: ${"%.1f".format(alert.resultPips)} pips  •  -1.0R  •  -$${"%,.2f".format(abs(metrics.realizedUsd))}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Balance after SL: $${"%,.2f".format(newBal)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BearishCrimson
                    )
                }

                SignalOutcome.BREAKEVEN_HIT -> {
                    Text(
                        text = "Breakeven Stopped @ ${alert.hitPrice.ifBlank { alert.stopLoss }} ($closedStr)",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Result: 0.0 pips  •  0.0R  •  $0.00 (Capital Saved)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                SignalOutcome.CLOSED_EARLY -> {
                    val pos = metrics.realizedUsd >= 0.0
                    Text(
                        text = "Closed Early @ ${alert.hitPrice} ($closedStr)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pos) BullishEmerald else BearishCrimson,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Result: ${if (alert.resultPips >= 0) "+" else ""}%.1f pips  •  ${if (alert.resultR >= 0) "+" else ""}%.2fR  •  ${if (pos) "+" else "-"}$%.2f".format(
                            alert.resultPips,
                            alert.resultR,
                            abs(metrics.realizedUsd)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                SignalOutcome.ACTIVE -> {
                    val liveText = liveInstrument?.let { "Live ${it.formatPrice(it.bidPrice)}  •  " } ?: ""
                    Text(
                        text = "${liveText}AI Auto-Checking TP1, TP2 & SL",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSignal,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "If TP1 hits: +$${"%,.2f".format(metrics.tp1ProfitUsd)}  •  If TP2 hits: +$${"%,.2f".format(metrics.tp2ProfitUsd)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = BullishEmerald,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Risk if SL hits: -$${"%,.2f".format(metrics.riskUsd)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }

        if (outcome == SignalOutcome.ACTIVE) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(BullishEmeraldDim)
                        .border(1.dp, BullishEmerald.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable { onMoveToBreakeven() }
                        .padding(vertical = 8.dp)
                        .testTag("move_be_${alert.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (alert.isBreakevenProtected) "BE Active ✓" else "Move SL to BE",
                        style = MaterialTheme.typography.labelSmall,
                        color = BullishEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(BearishCrimsonDim)
                        .border(1.dp, BearishCrimson.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable { onCloseEarly() }
                        .padding(vertical = 8.dp)
                        .testTag("close_now_${alert.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Close Now",
                        style = MaterialTheme.typography.labelSmall,
                        color = BearishCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = alert.summary,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = "Auto-tracked by AI • Optional Manual Override",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Spacer(Modifier.height(4.dp))

        // Quick Result Buttons (Verify / Mark TP Hit, BE, or Reset)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf(
                Triple(SignalOutcome.TP1_HIT, "TP1", BullishEmerald),
                Triple(SignalOutcome.TP2_HIT, "TP2", BullishEmerald),
                Triple(SignalOutcome.SL_HIT, "SL", BearishCrimson),
                Triple(SignalOutcome.BREAKEVEN_HIT, "BE", GoldAccent),
                Triple(SignalOutcome.ACTIVE, "Active", CyanSignal)
            ).forEach { (targetOutcome, btnLabel, btnColor) ->
                val isSelected = outcome == targetOutcome
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (isSelected) btnColor.copy(alpha = 0.22f) else SurfaceHigher)
                        .border(
                            1.dp,
                            if (isSelected) btnColor else BorderGlass,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable { onMarkOutcome(targetOutcome) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = btnLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) btnColor else TextMuted,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StrategySignalCard(
    instrument: MarketInstrument,
    signal: StrategySignal,
    onLogSignal: () -> Unit
) {
    val statusColor = when (signal.status) {
        StrategyStatus.TRIGGERED -> BullishEmerald
        StrategyStatus.ALIGNED -> CyanSignal
        StrategyStatus.PENDING_BREAKOUT -> GoldAccent
        StrategyStatus.WAITING -> TextMuted
    }
    val statusBg = when (signal.status) {
        StrategyStatus.TRIGGERED -> BullishEmeraldDim
        StrategyStatus.ALIGNED -> CyanSignal.copy(alpha = 0.14f)
        StrategyStatus.PENDING_BREAKOUT -> GoldAccentDim
        StrategyStatus.WAITING -> SurfaceHigher
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(
                1.dp,
                if (signal.status == StrategyStatus.TRIGGERED) BullishEmerald.copy(alpha = 0.65f) else BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = signal.type.shortTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    CurrencyTypeBadge(pair = instrument.symbol, compact = true)
                    TradeTypeBadge(tradeType = signal.tradeType)
                }
                Text(
                    text = "${signal.timeframeLabel} • R:R ${signal.riskReward} • ${signal.confidence}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (signal.bias != TradeBias.CONSOLIDATION) {
                    BiasBadge(bias = signal.bias)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = signal.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = signal.indicatorReadout,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = signal.ruleNote,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        if (signal.slPips > 0.0 && signal.bias != TradeBias.CONSOLIDATION) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceHigher)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Entry ${instrument.formatPrice(signal.entryPrice)} • SL ${instrument.formatPrice(signal.stopLoss)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "TP1 ${instrument.formatPrice(signal.tp1)} • TP2 ${instrument.formatPrice(signal.tp2)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (signal.status == StrategyStatus.TRIGGERED) BullishEmeraldDim else GoldAccentDim)
                        .border(
                            1.dp,
                            if (signal.status == StrategyStatus.TRIGGERED) BullishEmerald else GoldAccent.copy(alpha = 0.55f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onLogSignal() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("log_strategy_${signal.type.name.lowercase()}")
                ) {
                    Text(
                        text = "Log Signal",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (signal.status == StrategyStatus.TRIGGERED) BullishEmerald else GoldAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun formatShortDateTime(tsMillis: Long): String {
    if (tsMillis <= 0L) return ""
    return SimpleDateFormat("MM/dd HH:mm:ss", Locale.getDefault()).format(Date(tsMillis))
}

private fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(1L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m"
        mins > 0L -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}
