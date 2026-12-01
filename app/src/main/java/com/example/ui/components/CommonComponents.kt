package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyType
import com.example.data.model.EconomicEvent
import com.example.data.model.EntryAlert
import com.example.data.model.ExposureWarning
import com.example.data.model.InstrumentCatalog
import com.example.data.model.PropFirmProgress
import com.example.data.model.SignalManagementActionType
import com.example.data.model.SignalManagementNotification
import com.example.data.model.TradeBias
import com.example.data.model.TradeType
import com.example.data.model.TrendDirection
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BearishCrimsonDim
import com.example.ui.theme.BorderGlass
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.BullishEmeraldDim
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldAccentDim
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigher
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSubtle

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = BorderGlass,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun BiasBadge(bias: TradeBias, modifier: Modifier = Modifier) {
    val (bg, fg, label) = when (bias) {
        TradeBias.BULLISH -> Triple(BullishEmeraldDim, BullishEmerald, "BULLISH")
        TradeBias.BEARISH -> Triple(BearishCrimsonDim, BearishCrimson, "BEARISH")
        TradeBias.CONSOLIDATION -> Triple(GoldAccentDim, GoldAccent, "CONSOLIDATION")
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun TradeTypeBadge(tradeType: TradeType, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tradeType) {
        TradeType.SCALP -> CyanSignal.copy(alpha = 0.16f) to CyanSignal
        TradeType.DAY_TRADE -> GoldAccentDim to GoldAccent
        TradeType.SWING -> Color(0xFFAB47BC).copy(alpha = 0.22f) to Color(0xFFE1BEE7)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = tradeType.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun CurrencyTypeBadge(
    pair: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val currencyType = InstrumentCatalog.classifyPair(pair)
    val (bg, fg) = when (currencyType) {
        CurrencyType.COMMODITY_METAL -> GoldAccentDim to GoldAccent
        CurrencyType.MAJOR_FX -> BullishEmeraldDim to BullishEmerald
        CurrencyType.CROSS_FX -> CyanSignal.copy(alpha = 0.16f) to CyanSignal
        CurrencyType.INDEX -> Color(0xFFAB47BC).copy(alpha = 0.22f) to Color(0xFFE1BEE7)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
            .testTag("currency_type_badge_${InstrumentCatalog.normalizeSymbol(pair).lowercase()}")
    ) {
        Text(
            text = if (compact) currencyType.shortLabel else currencyType.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SpreadStatusPill(
    spreadPoints: Int,
    maxSpreadPoints: Int,
    modifier: Modifier = Modifier
) {
    val isSpike = spreadPoints > maxSpreadPoints
    val isElevated = !isSpike && spreadPoints > (maxSpreadPoints * 0.75)
    val (bg, fg, label) = when {
        isSpike -> Triple(BearishCrimsonDim, BearishCrimson, "SPREAD SPIKE ${spreadPoints}pt")
        isElevated -> Triple(GoldAccentDim, GoldAccent, "SPREAD ${spreadPoints}pt")
        else -> Triple(BullishEmeraldDim, BullishEmerald, "SPREAD ${spreadPoints}pt OK")
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun TrendPill(direction: TrendDirection, modifier: Modifier = Modifier) {
    val (bg, fg, text) = when (direction) {
        TrendDirection.BULLISH -> Triple(BullishEmeraldDim, BullishEmerald, "BULL")
        TrendDirection.BEARISH -> Triple(BearishCrimsonDim, BearishCrimson, "BEAR")
        TrendDirection.NEUTRAL -> Triple(SurfaceHigher, TextMuted, "FLAT")
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun CorrelationExposureBanner(warnings: List<ExposureWarning>) {
    AnimatedVisibility(visible = warnings.isNotEmpty()) {
        val top = warnings.firstOrNull() ?: return@AnimatedVisibility
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(GoldAccentDim)
                .border(1.dp, GoldAccent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(10.dp)
                .testTag("correlation_exposure_banner"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Correlation exposure warning",
                tint = GoldAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CORRELATION EXPOSURE GUARD (${top.currency} ${top.direction})",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldAccent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = top.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
fun PropFirmLockoutBanner(progress: PropFirmProgress) {
    AnimatedVisibility(visible = progress.config.enabled && (progress.dailyLossLocked || progress.maxDrawdownBreached)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(BearishCrimsonDim)
                .border(1.dp, BearishCrimson.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                .padding(10.dp)
                .testTag("prop_firm_lockout_banner"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = "Prop firm daily loss lockout",
                tint = BearishCrimson,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PROP-FIRM DAILY LOSS LOCKOUT (${progress.config.firmName})",
                    style = MaterialTheme.typography.labelSmall,
                    color = BearishCrimson,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Today's P&L is ${"%.2f".format(progress.todayPnlPct)}% (limit -${progress.config.dailyDrawdownLimitPct}%). New signal alerts locked to protect your challenge.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
fun VolatilityLockoutBanner(event: EconomicEvent?) {
    AnimatedVisibility(visible = event != null) {
        if (event != null) {
            val diffMins = (event.timestampMillis - System.currentTimeMillis()) / 60_000L
            val timingText = when {
                diffMins > 0L -> "in ${diffMins}m"
                diffMins == 0L -> "NOW"
                else -> "RELEASED ${-diffMins}m ago"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(BearishCrimsonDim, SurfaceElevated)
                        )
                    )
                    .border(1.dp, BearishCrimson.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .testTag("volatility_lockout_banner"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "High impact news warning",
                    tint = BearishCrimson,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VOLATILITY LOCKOUT GUARD • ${event.currency} RED FOLDER",
                        style = MaterialTheme.typography.labelSmall,
                        color = BearishCrimson,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${event.title} ($timingText) — spreads may widen; reduce risk or stand aside.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    if (event.forecast != "--" || event.previous != "--") {
                        Text(
                            text = "Forecast: ${event.forecast}  •  Prev: ${event.previous}  •  Source: ${event.sourceName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveEntryBroadcastBanner(
    alert: EntryAlert?,
    onInspect: (EntryAlert) -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = alert != null) {
        if (alert != null) {
            val accent = if (alert.biasEnum == TradeBias.BEARISH) BearishCrimson else BullishEmerald
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.18f), SurfaceElevated)
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .clickable { onInspect(alert) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("live_entry_banner"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "New trade entry alert",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "ENTRY • ${alert.pair} ${alert.timeframe} (${alert.bias} ${alert.confidence}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        CurrencyTypeBadge(pair = alert.pair, compact = true)
                        TradeTypeBadge(tradeType = alert.tradeTypeEnum)
                    }
                    Text(
                        text = "Entry ${alert.entryZone} • SL ${alert.stopLoss} • TP1 ${alert.tp1}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss entry alert banner",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SignalManagementBanner(
    event: SignalManagementNotification?,
    onMoveToBreakeven: (String) -> Unit,
    onCloseEarly: (String) -> Unit,
    onInspect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = event != null) {
        if (event != null) {
            val accent = when (event.actionType) {
                SignalManagementActionType.MOVE_TO_BREAKEVEN -> BullishEmerald
                SignalManagementActionType.MARKET_REVERSAL,
                SignalManagementActionType.NEWS_RISK -> BearishCrimson
                else -> GoldAccent
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.22f), SurfaceElevated)
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .clickable { onInspect(event.pair) }
                    .padding(10.dp)
                    .testTag("signal_management_banner")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Signal management alert",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = event.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss signal alert",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (event.alertId != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(BullishEmeraldDim)
                                .border(1.dp, BullishEmerald, RoundedCornerShape(8.dp))
                                .clickable { onMoveToBreakeven(event.alertId) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Move SL to BE",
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
                                .border(1.dp, BearishCrimson, RoundedCornerShape(8.dp))
                                .clickable { onCloseEarly(event.alertId) }
                                .padding(vertical = 6.dp),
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
            }
        }
    }
}

@Composable
fun LegalDisclaimerFooter(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Disclaimer: AI-generated analysis is for educational and informational purposes only and does not constitute financial advice. Trading forex and CFDs carries a high level of risk.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSubtle,
            textAlign = TextAlign.Center
        )
    }
}
