package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.NotificationHelper
import com.example.core.configureAppCheck
import com.example.data.model.StrategyConfig
import com.example.data.repository.AiVisionRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.DerivAccountRepository
import com.example.data.repository.LocalDataRepository
import com.example.data.repository.MarketDataRepository
import com.example.data.repository.NewsRepository
import com.example.ui.components.LiveEntryBroadcastBanner
import com.example.ui.components.SignalManagementBanner
import com.example.ui.screens.AccountBalanceModal
import com.example.ui.screens.AlertSettingsModal
import com.example.ui.screens.AnalyzeScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.JournalScreen
import com.example.ui.screens.NewsScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderGlass
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.BullishEmeraldDim
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.FXVisionTheme
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldAccentDim
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.FxVisionViewModel
import com.example.ui.viewmodel.UiState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModels (required for Gemini AI Logic)
        configureAppCheck(this, intent)
        NotificationHelper.ensureChannel(this)

        enableEdgeToEdge()
        setContent {
            FXVisionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BgPrimary
                ) {
                    FxVisionRoot()
                }
            }
        }
    }
}

@Composable
fun FxVisionRoot() {
    val fxViewModel: FxVisionViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                var vmRef: FxVisionViewModel? = null
                val vm = FxVisionViewModel(
                    localRepo = LocalDataRepository(app),
                    aiRepo = AiVisionRepository(),
                    marketRepo = MarketDataRepository(
                        strategyConfigProvider = { vmRef?.currentStrategyConfig() ?: StrategyConfig() }
                    ),
                    newsRepo = NewsRepository(),
                    derivRepo = DerivAccountRepository(),
                    cloudRepo = CloudSyncRepository(app)
                )
                vmRef = vm
                vm
            }
        }
    )
    FxVisionAppShell(viewModel = fxViewModel)
}

@Composable
fun FxVisionAppShell(
    viewModel: FxVisionViewModel
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val activeBannerAlert by viewModel.activeBannerAlert.collectAsStateWithLifecycle()
    val activeManagementBanner by viewModel.activeManagementBanner.collectAsStateWithLifecycle()
    val alertsState by viewModel.entryAlertsState.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val autoNotifyEntries by viewModel.autoNotifyEntries.collectAsStateWithLifecycle()
    val accountBalance by viewModel.accountBalance.collectAsStateWithLifecycle()
    val riskPercent by viewModel.riskPercentPerTrade.collectAsStateWithLifecycle()
    val derivStatus by viewModel.derivAccountStatus.collectAsStateWithLifecycle()
    val savedDerivToken by viewModel.savedDerivToken.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()

    var showSettingsModal by remember { mutableStateOf(false) }
    var showBalanceModal by remember { mutableStateOf(false) }
    var hasNotifPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        viewModel.notifyToast(
            if (granted) "Entry alert notifications enabled!"
            else "Notifications permission denied; in-app banners remain active."
        )
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.newEntryNotificationEvent.collect { alert ->
            NotificationHelper.showEntryAlertNotification(context, alert)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.signalManagementNotificationEvent.collect { mgmtEvent ->
            NotificationHelper.showSignalManagementNotification(context, mgmtEvent)
        }
    }

    val navItems = remember {
        listOf(
            Triple(AppTab.ANALYZE, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
            Triple(AppTab.SCANNER, Icons.Filled.CandlestickChart, Icons.Outlined.CandlestickChart),
            Triple(AppTab.NEWS, Icons.Filled.Newspaper, Icons.Outlined.Newspaper),
            Triple(AppTab.CALC, Icons.Filled.Calculate, Icons.Outlined.Calculate),
            Triple(AppTab.JOURNAL, Icons.Filled.Book, Icons.Outlined.Book)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = BgPrimary,
            contentWindowInsets = WindowInsets.navigationBars,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceElevated)
                        .border(1.dp, BorderGlass)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (derivStatus.isConnected) CyanSignal else BullishEmerald)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "FX Vision AI",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(GoldAccentDim)
                                    .border(
                                        1.dp,
                                        if (derivStatus.isConnected) BullishEmerald.copy(alpha = 0.7f) else GoldAccent.copy(alpha = 0.55f),
                                        RoundedCornerShape(50)
                                    )
                                    .clickable { showBalanceModal = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("top_bar_balance_button")
                            ) {
                                Text(
                                    text = if (derivStatus.isConnected) {
                                        "Live $${"%,.0f".format(accountBalance)}"
                                    } else {
                                        "Bal $${"%,.0f".format(accountBalance)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (derivStatus.isConnected) BullishEmerald else GoldAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            IconButton(
                                onClick = { viewModel.selectTab(AppTab.SCANNER) },
                                modifier = Modifier.size(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "View entry alerts",
                                    tint = BullishEmerald
                                )
                            }

                            IconButton(
                                onClick = { showSettingsModal = true },
                                modifier = Modifier
                                    .size(42.dp)
                                    .testTag("alert_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Notification and backup settings",
                                    tint = if (cloudSyncState.isSignedIn) CyanSignal else TextPrimary
                                )
                            }
                        }
                    }

                    if (activeManagementBanner != null) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            val currentAlerts = (alertsState as? UiState.Success)?.data.orEmpty()
                            SignalManagementBanner(
                                event = activeManagementBanner,
                                onMoveToBreakeven = { alertId ->
                                    currentAlerts.firstOrNull { it.id == alertId }?.let {
                                        viewModel.moveSignalToBreakeven(it)
                                    }
                                },
                                onCloseEarly = { alertId ->
                                    currentAlerts.firstOrNull { it.id == alertId }?.let {
                                        viewModel.closeSignalEarlyAtMarket(it)
                                    }
                                },
                                onInspect = { pair ->
                                    viewModel.selectPair(pair)
                                    viewModel.selectTab(AppTab.SCANNER)
                                    viewModel.dismissManagementBanner()
                                },
                                onDismiss = { viewModel.dismissManagementBanner() }
                            )
                        }
                    }

                    if (activeBannerAlert != null) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            LiveEntryBroadcastBanner(
                                alert = activeBannerAlert,
                                onInspect = { alert ->
                                    viewModel.selectPair(alert.pair)
                                    viewModel.selectTab(AppTab.ANALYZE)
                                    viewModel.dismissBannerAlert()
                                },
                                onDismiss = { viewModel.dismissBannerAlert() }
                            )
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SurfaceElevated,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { (tab, filledIcon, outlinedIcon) ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) filledIcon else outlinedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = BullishEmerald,
                                    selectedTextColor = BullishEmerald,
                                    indicatorColor = BullishEmeraldDim,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SurfaceElevated,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { (tab, filledIcon, outlinedIcon) ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) filledIcon else outlinedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = BullishEmerald,
                                    selectedTextColor = BullishEmerald,
                                    indicatorColor = BullishEmeraldDim,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        AppTab.ANALYZE -> AnalyzeScreen(viewModel = viewModel)
                        AppTab.SCANNER -> ScannerScreen(viewModel = viewModel)
                        AppTab.NEWS -> NewsScreen(viewModel = viewModel)
                        AppTab.CALC -> CalculatorScreen(viewModel = viewModel)
                        AppTab.JOURNAL -> JournalScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }

    if (showSettingsModal) {
        AlertSettingsModal(
            notificationsEnabled = notificationsEnabled,
            autoNotifyEntries = autoNotifyEntries,
            hasNotificationPermission = hasNotifPermission,
            cloudSyncState = cloudSyncState,
            onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onToggleNotifications = { viewModel.setNotificationsEnabled(it) },
            onToggleAutoNotify = { viewModel.setAutoNotifyEntries(it) },
            onGoogleSignIn = { viewModel.signInWithGoogleForSync(context) },
            onSyncNow = { viewModel.syncJournalWithCloud() },
            onSignOut = { viewModel.signOutCloudSync(context) },
            onDismiss = { showSettingsModal = false }
        )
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
}
