package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BacktestSummary
import com.example.data.model.EconomicEvent
import com.example.data.model.PriceAlertDirection
import com.example.data.model.StrategyConfig
import com.example.data.model.StrategyType
import com.example.data.model.TradeBias
import com.example.data.model.TradeType
import com.example.ui.components.TradeTypeBadge
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BearishCrimsonDim
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderGlass
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.BullishEmeraldDim
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigher
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlin.math.abs

@Composable
fun StrategyTunerModal(
    currentConfig: StrategyConfig,
    onSave: (StrategyConfig) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var fastEma by remember(currentConfig) { mutableStateOf(currentConfig.fastEmaPeriod.toString()) }
    var midEma by remember(currentConfig) { mutableStateOf(currentConfig.midEmaPeriod.toString()) }
    var slowEma by remember(currentConfig) { mutableStateOf(currentConfig.slowEmaPeriod.toString()) }
    var scalpAtr by remember(currentConfig) { mutableStateOf(currentConfig.scalpAtrMultiplier.toString()) }
    var scalpRr by remember(currentConfig) { mutableStateOf(currentConfig.scalpRiskReward.toString()) }
    var maxSpread by remember(currentConfig) { mutableStateOf(currentConfig.maxSpreadPoints.toString()) }
    var adxThresh by remember(currentConfig) { mutableStateOf(currentConfig.swingAdxThreshold.toString()) }
    var swingRr by remember(currentConfig) { mutableStateOf(currentConfig.swingRiskReward.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = CyanSignal)
                Spacer(Modifier.width(8.dp))
                Text("Strategy Parameter Tuner", color = TextPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "SCALP (EMA Ribbon + ATR + Spread Filter)",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSignal,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = fastEma,
                        onValueChange = { fastEma = it },
                        label = { Text("Fast EMA") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = midEma,
                        onValueChange = { midEma = it },
                        label = { Text("Mid EMA") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = slowEma,
                        onValueChange = { slowEma = it },
                        label = { Text("Slow EMA") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = scalpAtr,
                        onValueChange = { scalpAtr = it },
                        label = { Text("ATR SL Mult") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = scalpRr,
                        onValueChange = { scalpRr = it },
                        label = { Text("Scalp R:R") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxSpread,
                        onValueChange = { maxSpread = it },
                        label = { Text("Max Spread") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "SWING (H4 ADX + D1 200 EMA + MACD)",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldAccent,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = adxThresh,
                        onValueChange = { adxThresh = it },
                        label = { Text("Min ADX(14)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = swingRr,
                        onValueChange = { swingRr = it },
                        label = { Text("Swing R:R") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = currentConfig.copy(
                        fastEmaPeriod = fastEma.toIntOrNull()?.coerceIn(3, 50) ?: currentConfig.fastEmaPeriod,
                        midEmaPeriod = midEma.toIntOrNull()?.coerceIn(8, 100) ?: currentConfig.midEmaPeriod,
                        slowEmaPeriod = slowEma.toIntOrNull()?.coerceIn(20, 200) ?: currentConfig.slowEmaPeriod,
                        scalpAtrMultiplier = scalpAtr.toDoubleOrNull()?.coerceIn(0.5, 5.0) ?: currentConfig.scalpAtrMultiplier,
                        scalpRiskReward = scalpRr.toDoubleOrNull()?.coerceIn(1.0, 10.0) ?: currentConfig.scalpRiskReward,
                        maxSpreadPoints = maxSpread.toIntOrNull()?.coerceIn(5, 150) ?: currentConfig.maxSpreadPoints,
                        swingAdxThreshold = adxThresh.toDoubleOrNull()?.coerceIn(10.0, 50.0) ?: currentConfig.swingAdxThreshold,
                        swingRiskReward = swingRr.toDoubleOrNull()?.coerceIn(1.5, 12.0) ?: currentConfig.swingRiskReward
                    )
                    onSave(updated)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = BullishEmerald, contentColor = BgPrimary)
            ) {
                Text("Apply Params")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onReset()
                    onDismiss()
                }) {
                    Text("Reset", color = GoldAccent)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = TextMuted)
                }
            }
        }
    )
}

@Composable
fun BacktestModal(
    initialPair: String,
    summary: BacktestSummary?,
    onRunBacktest: (StrategyType, String) -> Unit,
    onDismiss: () -> Unit
) {
    var pair by remember(initialPair) { mutableStateOf(initialPair) }
    var strategy by remember { mutableStateOf(StrategyType.SCALP_EMA_ATR) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Text("Historical Candle Backtester", color = TextPrimary)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Simulates real entry triggers chronologically on fetched OHLC candles using your active parameters.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("XAUUSD", "EURUSD", "GBPUSD", "USDJPY", "GBPJPY", "US30", "NAS100").forEach { sym ->
                        FilterChip(
                            selected = pair == sym,
                            onClick = { pair = sym },
                            label = { Text(sym, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StrategyType.entries.forEach { st ->
                        val active = strategy == st
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) BullishEmeraldDim else SurfaceHigher)
                                .border(
                                    1.dp,
                                    if (active) BullishEmerald else BorderGlass,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { strategy = st }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = st.shortTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) BullishEmerald else TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            TradeTypeBadge(tradeType = st.tradeType)
                        }
                    }
                }

                Button(
                    onClick = { onRunBacktest(strategy, pair) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanSignal, contentColor = BgPrimary)
                ) {
                    Text("Run Backtest on $pair")
                }

                if (summary != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgPrimary)
                            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${summary.pair} • ${summary.timeframe} (${summary.barsTested} bars)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            TradeTypeBadge(tradeType = summary.tradeType)
                        }
                        Text(
                            text = "Trades: ${summary.totalTrades} (${summary.wins}W / ${summary.losses}L) • Win Rate: ${"%.1f".format(summary.winRatePct)}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (summary.winRatePct >= 50.0) BullishEmerald else GoldAccent
                        )
                        Text(
                            text = "Profit Factor: ${"%.2f".format(summary.profitFactor)} • Net R: ${if (summary.netR >= 0) "+" else ""}%.2fR • Max DD: -%.2fR".format(
                                summary.netR,
                                summary.maxDrawdownR
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                        val pnlPositive = summary.estimatedPnlUsd >= 0
                        Text(
                            text = "Est. P&L @ current risk: ${if (pnlPositive) "+" else "-"}$${"%,.2f".format(abs(summary.estimatedPnlUsd))}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (pnlPositive) BullishEmerald else BearishCrimson,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = BullishEmerald)
            }
        }
    )
}

@Composable
fun PriceAlertModal(
    initialPair: String,
    livePrice: Double,
    decimals: Int,
    onCreate: (pair: String, target: Double, dir: PriceAlertDirection, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var pair by remember(initialPair) { mutableStateOf(initialPair) }
    var targetText by remember(livePrice) {
        mutableStateOf(if (livePrice > 0.0) "%.${decimals}f".format(livePrice) else "")
    }
    var direction by remember { mutableStateOf(PriceAlertDirection.ABOVE) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = GoldAccent)
                Spacer(Modifier.width(8.dp))
                Text("Set Live Price Alert", color = TextPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("XAUUSD", "EURUSD", "GBPUSD", "USDJPY", "GBPJPY", "US30", "NAS100").forEach { sym ->
                        FilterChip(
                            selected = pair == sym,
                            onClick = { pair = sym },
                            label = { Text(sym, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PriceAlertDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = direction == dir,
                            onClick = { direction = dir },
                            label = { Text("Cross ${dir.name}") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target Price") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (e.g. Watch Order Block reaction)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = targetText.toDoubleOrNull() ?: 0.0
                    onCreate(pair, target, direction, note)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = BgPrimary)
            ) {
                Text("Create Alert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

@Composable
fun PreTradeChecklistModal(
    pair: String,
    tradeType: TradeType,
    bias: TradeBias,
    spreadPoints: Int,
    maxSpreadPoints: Int,
    imminentNews: EconomicEvent?,
    riskPercent: Double,
    riskReward: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val newsClear = imminentNews == null
    val spreadOk = spreadPoints <= maxSpreadPoints
    val riskOk = riskPercent <= 2.0
    var htfConfirmed by remember { mutableStateOf(true) }
    var newsConfirmed by remember(newsClear) { mutableStateOf(newsClear) }
    var riskConfirmed by remember(spreadOk, riskOk) { mutableStateOf(spreadOk && riskOk) }
    var rrConfirmed by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = BullishEmerald)
                Text("Pre-Trade Discipline Check", color = TextPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$pair • ${bias.name}",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    TradeTypeBadge(tradeType = tradeType)
                }

                ChecklistRow(
                    checked = htfConfirmed,
                    onToggle = { htfConfirmed = it },
                    title = "1. Higher-Timeframe Structure Aligned",
                    subtitle = "Confirm BOS/CHoCH and key Order Block zone"
                )
                ChecklistRow(
                    checked = newsConfirmed,
                    onToggle = { newsConfirmed = it },
                    title = "2. Economic News Clear (30m Lockout)",
                    subtitle = if (imminentNews == null) "Clear — no imminent red-folder release" else "WARNING: ${imminentNews.currency} ${imminentNews.title} imminent!",
                    isWarning = imminentNews != null
                )
                ChecklistRow(
                    checked = riskConfirmed,
                    onToggle = { riskConfirmed = it },
                    title = "3. Risk <= 2% & Spread Acceptable",
                    subtitle = "Risk ${riskPercent}% • Spread ${spreadPoints}pt (max ${maxSpreadPoints}pt)",
                    isWarning = !spreadOk || !riskOk
                )
                ChecklistRow(
                    checked = rrConfirmed,
                    onToggle = { rrConfirmed = it },
                    title = "4. R:R >= 1:2.0 & Stop Loss Defined",
                    subtitle = "Setup Risk-to-Reward: $riskReward"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                enabled = htfConfirmed && newsConfirmed && riskConfirmed && rrConfirmed,
                colors = ButtonDefaults.buttonColors(containerColor = BullishEmerald, contentColor = BgPrimary)
            ) {
                Text("Confirm & Execute")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

@Composable
private fun ChecklistRow(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    title: String,
    subtitle: String,
    isWarning: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isWarning) BearishCrimsonDim else BgPrimary)
            .border(1.dp, if (isWarning) BearishCrimson.copy(alpha = 0.5f) else BorderGlass, RoundedCornerShape(10.dp))
            .clickable { onToggle(!checked) }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onToggle,
            colors = CheckboxDefaults.colors(checkedColor = BullishEmerald)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isWarning) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = BearishCrimson, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(title, style = MaterialTheme.typography.labelMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
            }
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = if (isWarning) BearishCrimson else TextMuted)
        }
    }
}
