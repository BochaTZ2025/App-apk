package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.InstrumentCatalog
import com.example.data.model.PropFirmConfig
import com.example.ui.components.CurrencyTypeBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.LegalDisclaimerFooter
import com.example.ui.components.PropFirmLockoutBanner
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
import com.example.ui.viewmodel.FxVisionViewModel
import kotlin.math.abs

@Composable
fun CalculatorScreen(
    viewModel: FxVisionViewModel
) {
    val state by viewModel.riskCalcState.collectAsStateWithLifecycle()
    val result = viewModel.computeRiskResult(state)
    val propConfig by viewModel.propFirmConfig.collectAsStateWithLifecycle()
    val propProgress by viewModel.propFirmProgress.collectAsStateWithLifecycle()

    var propFirmName by remember(propConfig.firmName) { mutableStateOf(propConfig.firmName) }
    var propAccountSize by remember(propConfig.accountSize) { mutableStateOf(propConfig.accountSize.toLong().toString()) }
    var propTargetPct by remember(propConfig.profitTargetPct) { mutableStateOf(propConfig.profitTargetPct.toString()) }
    var propDailyDdPct by remember(propConfig.dailyDrawdownLimitPct) { mutableStateOf(propConfig.dailyDrawdownLimitPct.toString()) }
    var propMaxDdPct by remember(propConfig.maxDrawdownLimitPct) { mutableStateOf(propConfig.maxDrawdownLimitPct.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp)) {
            PropFirmLockoutBanner(progress = propProgress)
            if (propProgress.config.enabled && (propProgress.dailyLossLocked || propProgress.maxDrawdownBreached)) {
                Spacer(Modifier.height(12.dp))
            }

            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = null,
                        tint = BullishEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Smart Position Size & Risk Calculator",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }

                Spacer(Modifier.height(14.dp))

                OutlinedTextField(
                    value = state.accountBalanceInput,
                    onValueChange = { viewModel.updateBalanceInput(it) },
                    label = { Text("Account Balance (USD)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_balance_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BullishEmerald,
                        unfocusedBorderColor = BorderGlass,
                        focusedLabelColor = BullishEmerald,
                        unfocusedLabelColor = TextMuted
                    )
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "Risk Percentage",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.5, 1.0, 2.0, 5.0).forEach { pct ->
                        val active = state.riskPercent == pct
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.updateRiskPercent(pct) },
                            label = {
                                Text(
                                    text = "${pct}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (pct >= 5.0) BearishCrimsonDim else BullishEmeraldDim,
                                selectedLabelColor = if (pct >= 5.0) BearishCrimson else BullishEmerald,
                                containerColor = SurfaceHigher,
                                labelColor = TextMuted
                            )
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Instrument (${InstrumentCatalog.allSymbols.size} Pairs)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    CurrencyTypeBadge(pair = state.selectedPair)
                }
                Spacer(Modifier.height(4.dp))
                val meta = InstrumentCatalog.findMeta(state.selectedPair)
                if (meta != null) {
                    Text(
                        text = "${meta.displayName} • Pip value ~$${"%.2f".format(meta.pipValuePerLotUsd)}/1.0 lot",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InstrumentCatalog.allSymbols.forEach { sym ->
                        val active = state.selectedPair == sym
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.updateCalcPair(sym) },
                            label = { Text(sym, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("calc_pair_${sym.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldAccentDim,
                                selectedLabelColor = GoldAccent,
                                containerColor = SurfaceHigher,
                                labelColor = TextMuted
                            )
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = state.stopLossPipsInput,
                    onValueChange = { viewModel.updateStopLossPips(it) },
                    label = { Text("Stop Loss Distance (Pips)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_sl_pips_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldAccent,
                        unfocusedBorderColor = BorderGlass,
                        focusedLabelColor = GoldAccent,
                        unfocusedLabelColor = TextMuted
                    )
                )

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Prop-Firm Daily Drawdown Guardrail",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Warns if single-trade risk exceeds ${state.dailyDrawdownLimitPct}% daily max",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Switch(
                        checked = state.propGuardrailEnabled,
                        onCheckedChange = { viewModel.togglePropGuardrail(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgPrimary,
                            checkedTrackColor = GoldAccent
                        )
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (result.exceedsPropGuardrail) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BearishCrimsonDim)
                        .border(1.dp, BearishCrimson.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = BearishCrimson)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "PROP-FIRM BREACH WARNING: ${state.riskPercent}% risk exceeds the ${state.dailyDrawdownLimitPct}% daily drawdown safety threshold!",
                        style = MaterialTheme.typography.bodySmall,
                        color = BearishCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // OUTPUTS CARD
            GlassCard(borderColor = BullishEmerald.copy(alpha = 0.4f)) {
                Text(
                    text = "CALCULATED POSITION SIZE",
                    style = MaterialTheme.typography.labelSmall,
                    color = BullishEmerald,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalcMetricBox(
                        label = "STANDARD LOTS",
                        value = "%.2f".format(result.standardLots),
                        color = BullishEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    CalcMetricBox(
                        label = "MINI LOTS",
                        value = "%.2f".format(result.miniLots),
                        color = GoldAccent,
                        modifier = Modifier.weight(1f)
                    )
                    CalcMetricBox(
                        label = "MICRO LOTS",
                        value = "%.1f".format(result.microLots),
                        color = CyanSignal,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalcMetricBox(
                        label = "DOLLAR RISK",
                        value = "$%.2f".format(result.dollarRisk),
                        color = BearishCrimson,
                        modifier = Modifier.weight(1f)
                    )
                    CalcMetricBox(
                        label = "TP1 (1:2.0)",
                        value = "+$%.2f".format(result.projectedProfitTp1),
                        color = BullishEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    CalcMetricBox(
                        label = "TP2 (1:3.5)",
                        value = "+$%.2f".format(result.projectedProfitTp2),
                        color = BullishEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // PROP-FIRM CHALLENGE TRACKER & DAILY LOSS GUARDRAIL
            GlassCard(
                borderColor = when {
                    propProgress.dailyLossLocked || propProgress.maxDrawdownBreached -> BearishCrimson.copy(alpha = 0.7f)
                    propProgress.profitTargetReached -> BullishEmerald.copy(alpha = 0.7f)
                    else -> GoldAccent.copy(alpha = 0.45f)
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Prop-Firm Challenge Tracker",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Locks auto & manual alerts if daily loss limit hits",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                    Switch(
                        checked = propConfig.enabled,
                        onCheckedChange = { enabled ->
                            viewModel.updatePropFirmConfig(propConfig.copy(enabled = enabled))
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgPrimary,
                            checkedTrackColor = BullishEmerald
                        )
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Live Progress Bars
                val targetFrac = if (propConfig.profitTargetPct > 0.0) {
                    (propProgress.totalPnlPct / propConfig.profitTargetPct).toFloat().coerceIn(0f, 1f)
                } else 0f
                val dailyDdUsedFrac = if (propConfig.dailyDrawdownLimitPct > 0.0 && propProgress.todayPnlPct < 0.0) {
                    ((-propProgress.todayPnlPct) / propConfig.dailyDrawdownLimitPct).toFloat().coerceIn(0f, 1f)
                } else 0f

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
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Challenge Profit Target (${propConfig.profitTargetPct}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = "${if (propProgress.totalPnlPct >= 0) "+" else ""}%.2f%% (${if (propProgress.totalPnlUsd >= 0) "+" else "-"}$%.2f)".format(
                                propProgress.totalPnlPct,
                                abs(propProgress.totalPnlUsd)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (propProgress.totalPnlPct >= 0) BullishEmerald else BearishCrimson,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { targetFrac },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = BullishEmerald,
                        trackColor = SurfaceHigher
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Today's Daily Loss Limit (-${propConfig.dailyDrawdownLimitPct}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = "${if (propProgress.todayPnlPct >= 0) "+" else ""}%.2f%% (${if (propProgress.todayPnlUsd >= 0) "+" else "-"}$%.2f)".format(
                                propProgress.todayPnlPct,
                                abs(propProgress.todayPnlUsd)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (propProgress.dailyLossLocked) BearishCrimson else CyanSignal,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { dailyDdUsedFrac },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (dailyDdUsedFrac >= 0.8f) BearishCrimson else GoldAccent,
                        trackColor = SurfaceHigher
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(10000L, 50000L, 100000L, 200000L).forEach { sz ->
                        val active = (propAccountSize.toLongOrNull() ?: 0L) == sz
                        FilterChip(
                            selected = active,
                            onClick = { propAccountSize = sz.toString() },
                            label = { Text("$${sz / 1000}k", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                OutlinedTextField(
                    value = propFirmName,
                    onValueChange = { propFirmName = it },
                    label = { Text("Challenge Name (e.g. FTMO Phase 1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = propTargetPct,
                        onValueChange = { propTargetPct = it },
                        label = { Text("Target %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = propDailyDdPct,
                        onValueChange = { propDailyDdPct = it },
                        label = { Text("Daily DD %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = propMaxDdPct,
                        onValueChange = { propMaxDdPct = it },
                        label = { Text("Max DD %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        viewModel.updatePropFirmConfig(
                            PropFirmConfig(
                                enabled = propConfig.enabled,
                                firmName = propFirmName.ifBlank { "FTMO / Funded Challenge" },
                                accountSize = propAccountSize.toDoubleOrNull()?.coerceAtLeast(100.0) ?: propConfig.accountSize,
                                profitTargetPct = propTargetPct.toDoubleOrNull()?.coerceIn(1.0, 50.0) ?: propConfig.profitTargetPct,
                                dailyDrawdownLimitPct = propDailyDdPct.toDoubleOrNull()?.coerceIn(1.0, 20.0) ?: propConfig.dailyDrawdownLimitPct,
                                maxDrawdownLimitPct = propMaxDdPct.toDoubleOrNull()?.coerceIn(2.0, 30.0) ?: propConfig.maxDrawdownLimitPct
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_prop_firm_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = BgPrimary)
                ) {
                    Text("Save Challenge Rules", fontWeight = FontWeight.Bold)
                }
            }

            LegalDisclaimerFooter()
        }
    }
}

@Composable
private fun CalcMetricBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}
