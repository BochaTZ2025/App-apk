package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.DerivAccountStatus
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderGlass
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.BullishEmeraldDim
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.CloudSyncUiState

@Composable
fun AlertSettingsModal(
    notificationsEnabled: Boolean,
    autoNotifyEntries: Boolean,
    hasNotificationPermission: Boolean,
    cloudSyncState: CloudSyncUiState,
    onRequestNotificationPermission: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleAutoNotify: (Boolean) -> Unit,
    onGoogleSignIn: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = BullishEmerald)
                Spacer(Modifier.width(8.dp))
                Text("Alerts & Cloud Backup", color = TextPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Core trading tools are unlocked immediately. Optionally sign in with Google to back up your Journal across devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Push Notifications", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = if (hasNotificationPermission) "Signals, Breakeven & Market Shifts enabled" else "Tap below to allow notifications",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = notificationsEnabled && hasNotificationPermission,
                        onCheckedChange = { enabled ->
                            if (enabled && !hasNotificationPermission) {
                                onRequestNotificationPermission()
                            }
                            onToggleNotifications(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgPrimary,
                            checkedTrackColor = BullishEmerald
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Detect Live Entries", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Alert automatically when AI or Strategy Scanner finds a setup",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = autoNotifyEntries,
                        onCheckedChange = onToggleAutoNotify,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgPrimary,
                            checkedTrackColor = BullishEmerald
                        )
                    )
                }

                if (!hasNotificationPermission) {
                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Enable System Notifications")
                    }
                }

                HorizontalDivider(color = BorderGlass)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgPrimary)
                        .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = if (cloudSyncState.isSignedIn) BullishEmerald else GoldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Cloud Backup (Google + Firestore)",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (cloudSyncState.isSignedIn) {
                        Text(
                            text = "Signed in: ${cloudSyncState.userEmail.ifBlank { cloudSyncState.userDisplayName }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BullishEmerald
                        )
                        cloudSyncState.statusMessage?.let {
                            Text(text = it, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !cloudSyncState.isSyncing,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BullishEmerald, contentColor = BgPrimary)
                            ) {
                                if (cloudSyncState.isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = BgPrimary)
                                } else {
                                    Text("Sync Now")
                                }
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Sign Out", color = BearishCrimson)
                            }
                        }
                    } else {
                        Text(
                            text = "Back up your Trade Journal across phones securely using Google Sign-In.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        cloudSyncState.statusMessage?.let {
                            Text(text = it, style = MaterialTheme.typography.labelSmall, color = GoldAccent)
                        }
                        Button(
                            onClick = onGoogleSignIn,
                            enabled = !cloudSyncState.isSyncing,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = CyanSignal, contentColor = BgPrimary)
                        ) {
                            if (cloudSyncState.isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = BgPrimary)
                            } else {
                                Text("Sign in with Google")
                            }
                        }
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
fun AccountBalanceModal(
    currentBalance: Double,
    currentRiskPercent: Double,
    derivStatus: DerivAccountStatus,
    savedDerivToken: String,
    onConnectDeriv: (String) -> Unit,
    onDisconnectDeriv: () -> Unit,
    onSave: (balance: Double, riskPercent: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var balanceDraft by remember(currentBalance) {
        mutableStateOf(
            if (currentBalance % 1.0 == 0.0) currentBalance.toLong().toString()
            else "%.2f".format(currentBalance)
        )
    }
    var riskDraft by remember(currentRiskPercent) {
        mutableDoubleStateOf(currentRiskPercent)
    }
    var derivTokenDraft by remember(savedDerivToken) { mutableStateOf(savedDerivToken) }
    val parsedBal = balanceDraft.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val riskAmount = parsedBal * (riskDraft / 100.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Text("Account Balance & Broker Sync", color = TextPrimary)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Set your trading balance manually or connect your real Deriv API token to sync balance & open positions live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )

                OutlinedTextField(
                    value = balanceDraft,
                    onValueChange = { balanceDraft = it },
                    label = { Text("Account Balance (USD)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(100, 500, 1000, 5000, 10000).forEach { preset ->
                        FilterChip(
                            selected = parsedBal.toInt() == preset,
                            onClick = { balanceDraft = preset.toString() },
                            label = {
                                Text(
                                    text = if (preset >= 1000) "$${preset / 1000}k" else "$$preset",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "Risk per Signal (${riskDraft}% = $${"%,.2f".format(riskAmount)})",
                    style = MaterialTheme.typography.labelMedium,
                    color = BullishEmerald
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.5, 1.0, 2.0, 3.0, 5.0).forEach { pct ->
                        FilterChip(
                            selected = riskDraft == pct,
                            onClick = { riskDraft = pct },
                            label = {
                                Text(
                                    text = "${pct}%",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = BorderGlass)

                // Deriv Real-Time WebSocket Broker Sync
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgPrimary)
                        .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = null,
                            tint = if (derivStatus.isConnected) BullishEmerald else GoldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Deriv Live Account Bridge",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (derivStatus.isConnected) {
                        val acctType = if (derivStatus.isVirtual) "DEMO" else "REAL"
                        Text(
                            text = "Connected: ${derivStatus.loginId} ($acctType) • ${derivStatus.currency} ${"%,.2f".format(derivStatus.balance)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BullishEmerald,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (derivStatus.openPositionsSummary.isNotBlank()) {
                            Text(
                                text = "Positions (${derivStatus.openPositionsCount}): ${derivStatus.openPositionsSummary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanSignal
                            )
                        }
                        OutlinedButton(
                            onClick = onDisconnectDeriv,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Disconnect Deriv", color = BearishCrimson)
                        }
                    } else {
                        OutlinedTextField(
                            value = derivTokenDraft,
                            onValueChange = { derivTokenDraft = it },
                            label = { Text("Deriv Read/Trade API Token") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        derivStatus.errorMessage?.let { err ->
                            Text(text = err, style = MaterialTheme.typography.labelSmall, color = BearishCrimson)
                        }
                        Button(
                            onClick = { onConnectDeriv(derivTokenDraft) },
                            enabled = !derivStatus.isConnecting && derivTokenDraft.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = BgPrimary)
                        ) {
                            if (derivStatus.isConnecting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = BgPrimary)
                            } else {
                                Text("Sync Deriv Balance")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(parsedBal, riskDraft)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = BullishEmerald,
                    contentColor = BgPrimary
                )
            ) {
                Text("Save Balance")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}
