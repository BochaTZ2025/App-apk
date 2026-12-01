package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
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
import com.example.data.model.EntryAlert
import com.example.data.model.SignalOutcome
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class TradeOutcomeCategory(val label: String) {
    WIN("Win"),
    LOSS("Loss"),
    BREAKEVEN("Breakeven")
}

enum class TpHitState(val label: String) {
    HIT("Hit"),
    NOT_HIT("Not Hit"),
    MISSED("Missed")
}

data class SignalTradeHistorySummary(
    val outcome: TradeOutcomeCategory,
    val tp1Status: TpHitState,
    val tp2Status: TpHitState
)

fun classifyClosedSignal(alert: EntryAlert): SignalTradeHistorySummary {
    return when (alert.outcomeEnum) {
        SignalOutcome.TP1_HIT -> SignalTradeHistorySummary(
            outcome = TradeOutcomeCategory.WIN,
            tp1Status = TpHitState.HIT,
            tp2Status = TpHitState.NOT_HIT
        )
        SignalOutcome.TP2_HIT -> SignalTradeHistorySummary(
            outcome = TradeOutcomeCategory.WIN,
            tp1Status = TpHitState.HIT,
            tp2Status = TpHitState.HIT
        )
        SignalOutcome.SL_HIT -> SignalTradeHistorySummary(
            outcome = TradeOutcomeCategory.LOSS,
            tp1Status = TpHitState.MISSED,
            tp2Status = TpHitState.MISSED
        )
        SignalOutcome.BREAKEVEN_HIT -> SignalTradeHistorySummary(
            outcome = TradeOutcomeCategory.BREAKEVEN,
            tp1Status = TpHitState.NOT_HIT,
            tp2Status = TpHitState.NOT_HIT
        )
        SignalOutcome.CLOSED_EARLY -> {
            val category = when {
                abs(alert.resultR) < 0.05 && abs(alert.resultPips) < 0.5 -> TradeOutcomeCategory.BREAKEVEN
                alert.resultR > 0.0 || alert.resultPips > 0.0 -> TradeOutcomeCategory.WIN
                else -> TradeOutcomeCategory.LOSS
            }
            SignalTradeHistorySummary(
                outcome = category,
                tp1Status = TpHitState.NOT_HIT,
                tp2Status = TpHitState.NOT_HIT
            )
        }
        SignalOutcome.ACTIVE -> SignalTradeHistorySummary(
            outcome = TradeOutcomeCategory.BREAKEVEN,
            tp1Status = TpHitState.NOT_HIT,
            tp2Status = TpHitState.NOT_HIT
        )
    }
}

private enum class TradeHistoryFilter(val label: String, val category: TradeOutcomeCategory?) {
    ALL("All", null),
    WIN("Win", TradeOutcomeCategory.WIN),
    LOSS("Loss", TradeOutcomeCategory.LOSS),
    BREAKEVEN("Breakeven", TradeOutcomeCategory.BREAKEVEN)
}

@Composable
fun TradeHistorySection(
    alerts: List<EntryAlert>,
    computeRealizedUsd: (EntryAlert) -> Double,
    onSelectPair: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(TradeHistoryFilter.ALL) }

    val closedItems = remember(alerts) {
        alerts
            .filter { it.outcomeEnum.isClosed }
            .sortedByDescending { maxOf(it.hitTimestampMillis, it.createdAtMillis) }
            .map { it to classifyClosedSignal(it) }
    }

    val winCount = remember(closedItems) { closedItems.count { it.second.outcome == TradeOutcomeCategory.WIN } }
    val lossCount = remember(closedItems) { closedItems.count { it.second.outcome == TradeOutcomeCategory.LOSS } }
    val beCount = remember(closedItems) { closedItems.count { it.second.outcome == TradeOutcomeCategory.BREAKEVEN } }

    val filteredItems = remember(closedItems, selectedFilter) {
        val target = selectedFilter.category
        if (target == null) closedItems else closedItems.filter { it.second.outcome == target }
    }

    GlassCard(modifier = Modifier.testTag("trade_history_section")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = "Trade History",
                    tint = BullishEmerald,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Trade History (${closedItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Closed Signals • Win $winCount / Loss $lossCount / Breakeven $beCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TradeHistoryFilter.entries.forEach { filter ->
                val count = when (filter) {
                    TradeHistoryFilter.ALL -> closedItems.size
                    TradeHistoryFilter.WIN -> winCount
                    TradeHistoryFilter.LOSS -> lossCount
                    TradeHistoryFilter.BREAKEVEN -> beCount
                }
                val selected = filter == selectedFilter
                val chipColor = when (filter) {
                    TradeHistoryFilter.ALL -> CyanSignal
                    TradeHistoryFilter.WIN -> BullishEmerald
                    TradeHistoryFilter.LOSS -> BearishCrimson
                    TradeHistoryFilter.BREAKEVEN -> GoldAccent
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) chipColor.copy(alpha = 0.18f) else SurfaceHigher)
                        .border(1.dp, if (selected) chipColor else BorderGlass, RoundedCornerShape(10.dp))
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("trade_history_filter_${filter.name.lowercase()}"),
                    contentAlignment = Alignment.Center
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

        Spacer(Modifier.height(12.dp))

        if (closedItems.isEmpty()) {
            Text(
                text = "No closed signals yet. Once a signal hits TP1, TP2, SL, Breakeven, or closes early, its Win, Loss, or Breakeven result and TP hit status will appear here.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else if (filteredItems.isEmpty()) {
            Text(
                text = "No closed signals labeled '${selectedFilter.label}'.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredItems.forEach { (alert, summary) ->
                    ClosedSignalHistoryCard(
                        alert = alert,
                        summary = summary,
                        realizedUsd = computeRealizedUsd(alert),
                        onClick = { onSelectPair(alert.pair) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClosedSignalHistoryCard(
    alert: EntryAlert,
    summary: SignalTradeHistorySummary,
    realizedUsd: Double,
    onClick: () -> Unit
) {
    val (outcomeColor, outcomeBg) = when (summary.outcome) {
        TradeOutcomeCategory.WIN -> BullishEmerald to BullishEmeraldDim
        TradeOutcomeCategory.LOSS -> BearishCrimson to BearishCrimsonDim
        TradeOutcomeCategory.BREAKEVEN -> GoldAccent to GoldAccentDim
    }
    val outcomeIcon = when (summary.outcome) {
        TradeOutcomeCategory.WIN -> Icons.Default.CheckCircle
        TradeOutcomeCategory.LOSS -> Icons.Default.Cancel
        TradeOutcomeCategory.BREAKEVEN -> Icons.Default.Shield
    }

    val openedStr = if (alert.createdAtMillis > 0L) formatHistoryTimestamp(alert.createdAtMillis) else "--"
    val closedStr = if (alert.hitTimestampMillis > 0L) formatHistoryTimestamp(alert.hitTimestampMillis) else ""
    val durationStr = if (alert.createdAtMillis > 0L && alert.hitTimestampMillis > alert.createdAtMillis) {
        formatHistoryDuration(alert.hitTimestampMillis - alert.createdAtMillis)
    } else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(1.dp, outcomeColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(12.dp)
            .testTag("trade_history_item_${alert.id}")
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(outcomeBg)
                    .border(1.dp, outcomeColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
                    .testTag("trade_history_outcome_${alert.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = outcomeIcon,
                    contentDescription = summary.outcome.label,
                    tint = outcomeColor,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = summary.outcome.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = outcomeColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = buildString {
                append("Entry ${alert.entryZone.ifBlank { "--" }}  •  SL ${alert.stopLoss.ifBlank { "--" }}")
                if (alert.hitPrice.isNotBlank()) {
                    append("  •  Closed @ ${alert.hitPrice}")
                }
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = buildString {
                append("Opened: $openedStr")
                if (closedStr.isNotEmpty()) {
                    append("  •  Hit: $closedStr")
                    if (durationStr.isNotEmpty()) append(" ($durationStr)")
                }
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        Spacer(Modifier.height(6.dp))

        val pipsPrefix = if (alert.resultPips > 0.0) "+" else ""
        val rPrefix = if (alert.resultR > 0.0) "+" else ""
        val usdText = when {
            realizedUsd > 0.0 -> "+$${"%,.2f".format(realizedUsd)}"
            realizedUsd < 0.0 -> "-$${"%,.2f".format(abs(realizedUsd))}"
            else -> "$0.00"
        }
        val extraTag = when {
            alert.outcomeEnum == SignalOutcome.CLOSED_EARLY -> "  •  Closed Early"
            alert.isBreakevenProtected -> "  •  BE Protected"
            else -> ""
        }
        Text(
            text = "$pipsPrefix${"%.1f".format(alert.resultPips)} pips  •  $rPrefix${"%.2f".format(alert.resultR)}R  •  $usdText$extraTag",
            style = MaterialTheme.typography.labelMedium,
            color = outcomeColor,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TpLevelStatusBox(
                levelName = "TP1",
                targetPrice = alert.tp1.ifBlank { "--" },
                hitState = summary.tp1Status,
                modifier = Modifier
                    .weight(1f)
                    .testTag("trade_history_tp1_status_${alert.id}")
            )
            TpLevelStatusBox(
                levelName = "TP2",
                targetPrice = alert.tp2.ifBlank { "--" },
                hitState = summary.tp2Status,
                modifier = Modifier
                    .weight(1f)
                    .testTag("trade_history_tp2_status_${alert.id}")
            )
        }
    }
}

@Composable
private fun TpLevelStatusBox(
    levelName: String,
    targetPrice: String,
    hitState: TpHitState,
    modifier: Modifier = Modifier
) {
    val (fg, bg, borderColor) = when (hitState) {
        TpHitState.HIT -> Triple(BullishEmerald, BullishEmeraldDim, BullishEmerald.copy(alpha = 0.55f))
        TpHitState.MISSED -> Triple(BearishCrimson, BearishCrimsonDim, BearishCrimson.copy(alpha = 0.4f))
        TpHitState.NOT_HIT -> Triple(TextMuted, SurfaceHigher, BorderGlass)
    }
    val icon = when (hitState) {
        TpHitState.HIT -> Icons.Default.CheckCircle
        TpHitState.MISSED -> Icons.Default.Cancel
        TpHitState.NOT_HIT -> Icons.Default.RadioButtonUnchecked
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = levelName,
                style = MaterialTheme.typography.labelSmall,
                color = GoldAccent,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = "$levelName ${hitState.label}",
                    tint = fg,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = hitState.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = targetPrice,
            style = MaterialTheme.typography.labelMedium,
            color = if (hitState == TpHitState.HIT) TextPrimary else TextMuted,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun formatHistoryTimestamp(tsMillis: Long): String {
    if (tsMillis <= 0L) return ""
    return SimpleDateFormat("MM/dd HH:mm:ss", Locale.getDefault()).format(Date(tsMillis))
}

private fun formatHistoryDuration(durationMs: Long): String {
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
