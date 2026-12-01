package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.JournalEntry
import com.example.data.model.JournalStatus
import com.example.ui.components.BiasBadge
import com.example.ui.components.CurrencyTypeBadge
import com.example.ui.components.DailyPnlCalendarCard
import com.example.ui.components.EquityCurveCard
import com.example.ui.components.GlassCard
import com.example.ui.components.LegalDisclaimerFooter
import com.example.ui.components.TradeHistorySection
import com.example.ui.components.TradeTypeBadge
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BearishCrimsonDim
import com.example.ui.theme.BgPrimary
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
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.FxVisionViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun JournalScreen(
    viewModel: FxVisionViewModel
) {
    val context = LocalContext.current
    val journalState by viewModel.journalState.collectAsStateWithLifecycle()
    val alertsState by viewModel.entryAlertsState.collectAsStateWithLifecycle()
    val accountBalance by viewModel.accountBalance.collectAsStateWithLifecycle()
    val riskPercent by viewModel.riskPercentPerTrade.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()

    var editingEntry by remember { mutableStateOf<JournalEntry?>(null) }

    val alertsList = (alertsState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp)) {
            when (val state = journalState) {
                is UiState.Loading -> {
                    GlassCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = GoldAccent, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Syncing AI Trade Journal...", color = TextMuted)
                        }
                    }
                }

                is UiState.Error -> {
                    GlassCard(borderColor = BearishCrimson.copy(alpha = 0.5f)) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = BearishCrimson
                        )
                    }
                }

                is UiState.Success -> {
                    val entries = state.data
                    val closed = entries.filter { it.statusEnum != JournalStatus.PENDING }
                    val wins = closed.count { it.statusEnum == JournalStatus.WIN }
                    val winRate = if (closed.isNotEmpty()) (wins * 100.0 / closed.size) else 0.0
                    val netR = closed.sumOf { it.rMultipleResult }
                    val bestPair = entries
                        .groupBy { it.pair }
                        .maxByOrNull { (_, list) -> list.sumOf { it.rMultipleResult } }
                        ?.key ?: "--"
                    val bestSession = entries
                        .groupBy { it.sessionEnum.name }
                        .maxByOrNull { (_, list) -> list.sumOf { it.rMultipleResult } }
                        ?.key ?: "--"

                    // EQUITY CURVE CHART
                    EquityCurveCard(
                        alerts = alertsList,
                        journalEntries = entries,
                        currentBalance = accountBalance,
                        riskPercent = riskPercent
                    )

                    Spacer(Modifier.height(14.dp))

                    // DAILY P&L CALENDAR HEATMAP
                    DailyPnlCalendarCard(
                        alerts = alertsList,
                        journalEntries = entries,
                        accountBalance = accountBalance,
                        riskPercent = riskPercent
                    )

                    Spacer(Modifier.height(14.dp))

                    // PERFORMANCE ANALYTICS & EXPORT DASHBOARD
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AutoGraph,
                                    contentDescription = null,
                                    tint = GoldAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Performance Analytics",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BullishEmeraldDim)
                                    .border(1.dp, BullishEmerald.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable { viewModel.exportTradeStatementCsv(context) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("export_csv_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Export CSV statement",
                                    tint = BullishEmerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Export CSV",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BullishEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatTile(
                                label = "WIN RATE",
                                value = "${"%.0f".format(winRate)}%",
                                color = BullishEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = "NET R-MULT",
                                value = "${if (netR >= 0) "+" else ""}%.1fR".format(netR),
                                color = if (netR >= 0) BullishEmerald else BearishCrimson,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatTile(
                                label = "BEST PAIR",
                                value = bestPair,
                                color = GoldAccent,
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = "BEST SESSION",
                                value = bestSession,
                                color = CyanSignal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // OPTIONAL GOOGLE CLOUD SYNC CARD
                    GlassCard(borderColor = CyanSignal.copy(alpha = 0.35f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = if (cloudSyncState.isSignedIn) BullishEmerald else CyanSignal,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (cloudSyncState.isSignedIn) {
                                            "Cloud Sync: ${cloudSyncState.userEmail.ifBlank { cloudSyncState.userDisplayName }}"
                                        } else {
                                            "Cloud Backup (Optional)"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = cloudSyncState.statusMessage ?: "Sync your journal across devices with Google Sign-In",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            if (cloudSyncState.isSignedIn) {
                                OutlinedButton(
                                    onClick = { viewModel.syncJournalWithCloud() },
                                    enabled = !cloudSyncState.isSyncing,
                                    modifier = Modifier.testTag("journal_cloud_sync_button")
                                ) {
                                    Text(if (cloudSyncState.isSyncing) "Syncing..." else "Sync Now", color = BullishEmerald)
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.signInWithGoogleForSync(context) },
                                    enabled = !cloudSyncState.isSyncing,
                                    colors = ButtonDefaults.buttonColors(containerColor = CyanSignal, contentColor = BgPrimary),
                                    modifier = Modifier.testTag("journal_google_signin_button")
                                ) {
                                    Text("Google Sync", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // TRADE HISTORY (CLOSED SIGNALS WITH WIN/LOSS/BREAKEVEN & TP HIT STATUS)
                    TradeHistorySection(
                        alerts = alertsList,
                        computeRealizedUsd = { alert ->
                            viewModel.computeSignalDollarMetrics(
                                alert = alert,
                                balance = accountBalance,
                                riskPct = riskPercent
                            ).realizedUsd
                        },
                        onSelectPair = { pair ->
                            viewModel.selectPair(pair)
                            viewModel.selectTab(AppTab.ANALYZE)
                        }
                    )

                    Spacer(Modifier.height(14.dp))

                    // SAVED SETUPS LIST
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Book,
                                    contentDescription = null,
                                    tint = BullishEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "AI Trade Journal (${entries.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (entries.isEmpty()) {
                            Text(
                                text = "No trades logged yet. Run an AI chart analysis and tap 'Save' to log your first setup.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        } else {
                            entries.forEach { entry ->
                                JournalEntryCard(
                                    entry = entry,
                                    onQuickOutcome = { status ->
                                        val defaultR = when (status) {
                                            JournalStatus.WIN -> 2.5
                                            JournalStatus.LOSS -> -1.0
                                            JournalStatus.BREAKEVEN -> 0.0
                                            JournalStatus.PENDING -> 0.0
                                        }
                                        viewModel.updateJournalOutcome(
                                            entryId = entry.id,
                                            status = status,
                                            rMultiple = defaultR,
                                            notes = entry.notes
                                        )
                                    },
                                    onEditNotes = { editingEntry = entry },
                                    onDelete = { viewModel.deleteJournalEntry(entry.id) }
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

    editingEntry?.let { entry ->
        var notesDraft by remember(entry.id) { mutableStateOf(entry.notes) }
        var rDraft by remember(entry.id) { mutableStateOf(entry.rMultipleResult.toString()) }
        var statusDraft by remember(entry.id) { mutableStateOf(entry.statusEnum) }

        AlertDialog(
            onDismissRequest = { editingEntry = null },
            containerColor = SurfaceElevated,
            title = {
                Text("${entry.pair} ${entry.timeframe} Outcome", color = TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        JournalStatus.entries.forEach { st ->
                            val selected = st == statusDraft
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) GoldAccentDim else SurfaceHigher)
                                    .border(1.dp, if (selected) GoldAccent else BorderGlass, RoundedCornerShape(8.dp))
                                    .clickable {
                                        statusDraft = st
                                        rDraft = when (st) {
                                            JournalStatus.WIN -> "2.5"
                                            JournalStatus.LOSS -> "-1.0"
                                            JournalStatus.BREAKEVEN, JournalStatus.PENDING -> "0.0"
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = st.name.take(4),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) GoldAccent else TextMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = rDraft,
                        onValueChange = { rDraft = it },
                        label = { Text("R-Multiple Result (e.g. 2.5 or -1.0)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesDraft,
                        onValueChange = { notesDraft = it },
                        label = { Text("Execution & Psychology Notes") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateJournalOutcome(
                            entryId = entry.id,
                            status = statusDraft,
                            rMultiple = rDraft.toDoubleOrNull() ?: 0.0,
                            notes = notesDraft
                        )
                        editingEntry = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BullishEmerald, contentColor = BgPrimary)
                ) {
                    Text("Save Outcome", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun StatTile(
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
            .padding(10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalEntryCard(
    entry: JournalEntry,
    onQuickOutcome: (JournalStatus) -> Unit,
    onEditNotes: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (entry.statusEnum) {
        JournalStatus.WIN -> BullishEmerald
        JournalStatus.LOSS -> BearishCrimson
        JournalStatus.BREAKEVEN -> GoldAccent
        JournalStatus.PENDING -> CyanSignal
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
            .clickable { onEditNotes() }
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
                    text = "${entry.pair} ${entry.timeframe}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                CurrencyTypeBadge(pair = entry.pair, compact = true)
                TradeTypeBadge(tradeType = entry.tradeTypeEnum)
                BiasBadge(bias = entry.biasEnum)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${entry.status} (${if (entry.rMultipleResult >= 0) "+" else ""}${entry.rMultipleResult}R)",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Delete trade entry",
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = "Entry ${entry.entryZone} • SL ${entry.stopLoss} • TP1 ${entry.tp1} • ${entry.session}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        if (entry.notes.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Note: ${entry.notes}",
                style = MaterialTheme.typography.bodySmall,
                color = GoldAccent
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                JournalStatus.WIN to BullishEmeraldDim to BullishEmerald,
                JournalStatus.LOSS to BearishCrimsonDim to BearishCrimson,
                JournalStatus.BREAKEVEN to GoldAccentDim to GoldAccent
            ).forEach { (pairStatusBg, fg) ->
                val (st, bg) = pairStatusBg
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .clickable { onQuickOutcome(st) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Mark ${st.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
