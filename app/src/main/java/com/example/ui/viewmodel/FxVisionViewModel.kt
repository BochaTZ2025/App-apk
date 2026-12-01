package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CorrelationGuard
import com.example.core.EvaluatedSignalHit
import com.example.core.MarketSessionStatus
import com.example.core.SessionClock
import com.example.core.SignalOutcomeEvaluator
import com.example.core.StrategyBacktester
import com.example.core.TradeReportExporter
import com.example.data.model.AlertSource
import com.example.data.model.BacktestSummary
import com.example.data.model.CurrencySentiment
import com.example.data.model.DerivAccountStatus
import com.example.data.model.EconomicEvent
import com.example.data.model.EntryAlert
import com.example.data.model.ExposureWarning
import com.example.data.model.InstrumentCatalog
import com.example.data.model.JournalEntry
import com.example.data.model.JournalStatus
import com.example.data.model.MarketInstrument
import com.example.data.model.NewsArticle
import com.example.data.model.NewsFeedBundle
import com.example.data.model.NewsImpact
import com.example.data.model.PriceAlert
import com.example.data.model.PriceAlertDirection
import com.example.data.model.PropFirmConfig
import com.example.data.model.PropFirmProgress
import com.example.data.model.RiskCalculationResult
import com.example.data.model.SignalManagementActionType
import com.example.data.model.SignalManagementNotification
import com.example.data.model.SignalOutcome
import com.example.data.model.StrategyConfig
import com.example.data.model.StrategySignal
import com.example.data.model.StrategyStatus
import com.example.data.model.StrategyType
import com.example.data.model.TradeBias
import com.example.data.model.TradeSetup
import com.example.data.model.TradeType
import com.example.data.model.TrendDirection
import com.example.data.repository.AiVisionRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.DerivAccountRepository
import com.example.data.repository.LocalDataRepository
import com.example.data.repository.MarketDataRepository
import com.example.data.repository.NewsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiAnalysisState {
    data object Idle : AiAnalysisState
    data class Analyzing(val message: String) : AiAnalysisState
    data class Success(val setup: TradeSetup) : AiAnalysisState
    data class Error(val message: String) : AiAnalysisState
}

enum class AppTab(val label: String) {
    ANALYZE("Analyze"),
    SCANNER("Scanner"),
    NEWS("News"),
    CALC("Risk Calc"),
    JOURNAL("Journal")
}

enum class ChartSource(val label: String) {
    DERIV("Deriv"),
    TRADINGVIEW("TradingView"),
    SMC_OVERLAY("SMC Overlay")
}

data class RiskCalcUiState(
    val accountBalanceInput: String = "10000",
    val riskPercent: Double = 1.0,
    val selectedPair: String = "XAUUSD",
    val stopLossPipsInput: String = "25.0",
    val propGuardrailEnabled: Boolean = true,
    val dailyDrawdownLimitPct: Double = 4.0
)

data class SignalDollarMetrics(
    val riskUsd: Double,
    val tp1R: Double,
    val tp2R: Double,
    val tp1ProfitUsd: Double,
    val tp2ProfitUsd: Double,
    val realizedUsd: Double
)

data class CloudSyncUiState(
    val isSignedIn: Boolean = false,
    val userDisplayName: String = "",
    val userEmail: String = "",
    val isSyncing: Boolean = false,
    val lastSyncedMillis: Long = 0L,
    val statusMessage: String? = null
)

class FxVisionViewModel(
    private val localRepo: LocalDataRepository,
    private val aiRepo: AiVisionRepository,
    private val marketRepo: MarketDataRepository,
    private val newsRepo: NewsRepository = NewsRepository(),
    private val derivRepo: DerivAccountRepository = DerivAccountRepository(),
    private val cloudRepo: CloudSyncRepository? = null
) : ViewModel() {

    companion object {
        private const val STOP_TIMEOUT_MS = 5000L
    }

    private val _selectedTab = MutableStateFlow(AppTab.ANALYZE)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _selectedPair = MutableStateFlow("XAUUSD")
    val selectedPair: StateFlow<String> = _selectedPair.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow("M15")
    val selectedTimeframe: StateFlow<String> = _selectedTimeframe.asStateFlow()

    private val _selectedChartSource = MutableStateFlow(ChartSource.SMC_OVERLAY)
    val selectedChartSource: StateFlow<ChartSource> = _selectedChartSource.asStateFlow()

    private val _marketRefreshToken = MutableStateFlow(0L)

    private val _selectedImageUri = MutableStateFlow<Uri?>(null)
    val selectedImageUri: StateFlow<Uri?> = _selectedImageUri.asStateFlow()

    private val _analysisState = MutableStateFlow<AiAnalysisState>(AiAnalysisState.Idle)
    val analysisState: StateFlow<AiAnalysisState> = _analysisState.asStateFlow()

    private val _autoNotifyEntries = MutableStateFlow(true)
    val autoNotifyEntries: StateFlow<Boolean> = _autoNotifyEntries.asStateFlow()

    private val _riskCalcState = MutableStateFlow(RiskCalcUiState())
    val riskCalcState: StateFlow<RiskCalcUiState> = _riskCalcState.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _newEntryNotificationEvent = MutableSharedFlow<EntryAlert>(extraBufferCapacity = 8)
    val newEntryNotificationEvent: SharedFlow<EntryAlert> = _newEntryNotificationEvent.asSharedFlow()

    private val _signalManagementNotificationEvent = MutableSharedFlow<SignalManagementNotification>(extraBufferCapacity = 12)
    val signalManagementNotificationEvent: SharedFlow<SignalManagementNotification> =
        _signalManagementNotificationEvent.asSharedFlow()

    private val _activeBannerAlert = MutableStateFlow<EntryAlert?>(null)
    val activeBannerAlert: StateFlow<EntryAlert?> = _activeBannerAlert.asStateFlow()

    private val _activeManagementBanner = MutableStateFlow<SignalManagementNotification?>(null)
    val activeManagementBanner: StateFlow<SignalManagementNotification?> = _activeManagementBanner.asStateFlow()

    private val _backtestResult = MutableStateFlow<BacktestSummary?>(null)
    val backtestResult: StateFlow<BacktestSummary?> = _backtestResult.asStateFlow()

    private val _cloudSyncState = MutableStateFlow(CloudSyncUiState())
    val cloudSyncState: StateFlow<CloudSyncUiState> = _cloudSyncState.asStateFlow()

    private val _isAiVerifyingTpSl = MutableStateFlow(false)
    val isAiVerifyingTpSl: StateFlow<Boolean> = _isAiVerifyingTpSl.asStateFlow()

    private val _aiTpSlMonitorSummary = MutableStateFlow("AI Auto-Watch: monitoring live prices & candles for TP/SL")
    val aiTpSlMonitorSummary: StateFlow<String> = _aiTpSlMonitorSummary.asStateFlow()

    private val seenAlertIds = mutableSetOf<String>()
    private var hasLoadedInitialAlerts = false
    private val lastAutoAlertKeyBySymbol = mutableMapOf<String, String>()
    private val processedHitKeys = mutableSetOf<String>()
    private val sentManagementKeys = mutableSetOf<String>()
    private var lastAiTpSlAuditMillis = 0L

    val derivAccountStatus: StateFlow<DerivAccountStatus> = derivRepo.accountStatus

    val savedDerivToken: StateFlow<String> = localRepo.derivTokenFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ""
        )

    val strategyConfig: StateFlow<StrategyConfig> = localRepo.strategyConfigFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = StrategyConfig()
        )

    val propFirmConfig: StateFlow<PropFirmConfig> = localRepo.propFirmConfigFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = PropFirmConfig()
        )

    val priceAlerts: StateFlow<List<PriceAlert>> = localRepo.priceAlertsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val accountBalance: StateFlow<Double> = localRepo.accountBalanceFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = 10000.0
        )

    val riskPercentPerTrade: StateFlow<Double> = localRepo.riskPercentFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = 1.0
        )

    val notificationsEnabled: StateFlow<Boolean> = localRepo.notificationsEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = true
        )

    val journalState: StateFlow<UiState<List<JournalEntry>>> = localRepo.journalEntriesFlow
        .map<List<JournalEntry>, UiState<List<JournalEntry>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(error.message ?: "Failed to read trade journal"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val entryAlertsState: StateFlow<UiState<List<EntryAlert>>> = localRepo.entryAlertsFlow
        .map<List<EntryAlert>, UiState<List<EntryAlert>>> { alerts ->
            processIncomingAlerts(alerts)
            UiState.Success(alerts)
        }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(error.message ?: "Failed to read entry alerts"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val propFirmProgress: StateFlow<PropFirmProgress> = combine(
        propFirmConfig,
        entryAlertsState,
        journalState,
        accountBalance,
        riskPercentPerTrade
    ) { cfg, alertsState, jState, bal, riskPct ->
        computePropFirmProgress(
            cfg = cfg,
            alerts = (alertsState as? UiState.Success)?.data.orEmpty(),
            journal = (jState as? UiState.Success)?.data.orEmpty(),
            balance = bal,
            riskPct = riskPct
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = PropFirmProgress()
    )

    val exposureWarnings: StateFlow<List<ExposureWarning>> = combine(
        entryAlertsState,
        journalState,
        riskPercentPerTrade
    ) { alertsState, jState, riskPct ->
        CorrelationGuard.analyzeExposure(
            alerts = (alertsState as? UiState.Success)?.data.orEmpty(),
            journalEntries = (jState as? UiState.Success)?.data.orEmpty(),
            riskPercentPerTrade = riskPct
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    private val _newsFeedState = MutableStateFlow<UiState<NewsFeedBundle>>(UiState.Loading)
    val newsFeedState: StateFlow<UiState<NewsFeedBundle>> = _newsFeedState.asStateFlow()

    val economicEvents: StateFlow<List<EconomicEvent>> = _newsFeedState
        .map { (it as? UiState.Success)?.data?.events.orEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    private val newsClockFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000L)
        }
    }

    val imminentRedFolderEvent: StateFlow<EconomicEvent?> = combine(
        _newsFeedState,
        newsClockFlow
    ) { state, nowMillis ->
        val events = (state as? UiState.Success)?.data?.events.orEmpty()
        findImminentRedFolderEvent(events, nowMillis)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null
    )

    private val _currencySentimentsState = MutableStateFlow<UiState<List<CurrencySentiment>>>(
        UiState.Loading
    )
    val currencySentimentsState: StateFlow<UiState<List<CurrencySentiment>>> = _currencySentimentsState.asStateFlow()

    val liveMarketState: StateFlow<Map<String, MarketInstrument>> =
        marketRepo.observeLiveMarket(
            timeframeProvider = { _selectedTimeframe.value },
            refreshTrigger = { _marketRefreshToken.value }
        )
            .map { market ->
                checkLiveMarketForEntries(market)
                checkSignalsForTpSlHits(market)
                maybeScheduleAiTpSlAudit(market)
                monitorActiveSignalsForMarketChanges(market)
                checkPriceAlerts(market)
                market
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyMap()
            )

    val sessionStatuses: StateFlow<List<MarketSessionStatus>> = flow {
        while (true) {
            emit(SessionClock.getSessionStatuses())
            delay(1000L)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SessionClock.getSessionStatuses()
    )

    init {
        viewModelScope.launch {
            localRepo.accountBalanceFlow.collect { bal ->
                val formatted = if (bal % 1.0 == 0.0) bal.toLong().toString() else "%.2f".format(bal)
                _riskCalcState.update { state ->
                    if (state.accountBalanceInput.toDoubleOrNull() == bal) state
                    else state.copy(accountBalanceInput = formatted)
                }
            }
        }
        viewModelScope.launch {
            localRepo.riskPercentFlow.collect { pct ->
                _riskCalcState.update { it.copy(riskPercent = pct) }
            }
        }
        viewModelScope.launch {
            localRepo.propFirmConfigFlow.collect { prop ->
                _riskCalcState.update {
                    it.copy(
                        propGuardrailEnabled = prop.enabled || it.propGuardrailEnabled,
                        dailyDrawdownLimitPct = prop.dailyDrawdownLimitPct
                    )
                }
            }
        }
        viewModelScope.launch {
            val savedToken = localRepo.derivTokenFlow.first()
            if (savedToken.isNotBlank()) {
                connectDerivAccount(savedToken, saveToken = false)
            }
        }
        viewModelScope.launch {
            refreshCloudAuthState()
        }
        viewModelScope.launch {
            loadRealEconomicNews(autoAnalyzeSentiment = true)
            while (isActive) {
                delay(5 * 60_000L)
                loadRealEconomicNews(autoAnalyzeSentiment = false)
            }
        }
        viewModelScope.launch {
            entryAlertsState.collect { state ->
                if (state is UiState.Success && liveMarketState.value.isNotEmpty()) {
                    checkSignalsForTpSlHits(liveMarketState.value)
                }
            }
        }
    }

    fun currentStrategyConfig(): StrategyConfig = strategyConfig.value

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectPair(pair: String) {
        _selectedPair.value = pair
        _riskCalcState.update { it.copy(selectedPair = pair) }
    }

    fun selectTimeframe(tf: String) {
        _selectedTimeframe.value = tf
    }

    fun selectChartSource(source: ChartSource) {
        _selectedChartSource.value = source
    }

    fun refreshMarketFeed() {
        _marketRefreshToken.value = System.currentTimeMillis()
        _toastMessage.tryEmit("Syncing live MT5 market candles...")
    }

    fun setAutoNotifyEntries(enabled: Boolean) {
        _autoNotifyEntries.value = enabled
    }

    fun dismissBannerAlert() {
        _activeBannerAlert.value = null
    }

    fun dismissManagementBanner() {
        _activeManagementBanner.value = null
    }

    fun setPickedImageUri(uri: Uri?) {
        _selectedImageUri.value = uri
    }

    fun updateStrategyConfig(config: StrategyConfig) {
        viewModelScope.launch {
            localRepo.saveStrategyConfig(config)
            _marketRefreshToken.value = System.currentTimeMillis()
            _toastMessage.tryEmit("Strategy parameters updated & recalculating...")
        }
    }

    fun resetStrategyConfig() {
        updateStrategyConfig(StrategyConfig())
    }

    fun updatePropFirmConfig(config: PropFirmConfig) {
        viewModelScope.launch {
            localRepo.savePropFirmConfig(config)
            _toastMessage.tryEmit(
                if (config.enabled) "Prop-Firm Challenge Guard active (${config.firmName})"
                else "Prop-Firm Challenge Guard paused"
            )
        }
    }

    fun createPriceAlert(
        pair: String,
        targetPrice: Double,
        direction: PriceAlertDirection,
        note: String
    ) {
        if (targetPrice <= 0.0) {
            _toastMessage.tryEmit("Enter a valid positive target price.")
            return
        }
        viewModelScope.launch {
            localRepo.addPriceAlert(pair, targetPrice, direction, note)
                .onSuccess {
                    _toastMessage.tryEmit("Price alert set: $pair ${direction.name} $targetPrice")
                }
                .onFailure {
                    _toastMessage.tryEmit(it.localizedMessage ?: "Failed to create price alert")
                }
        }
    }

    fun deletePriceAlert(alertId: String) {
        viewModelScope.launch {
            localRepo.deletePriceAlert(alertId)
            _toastMessage.tryEmit("Price alert removed")
        }
    }

    fun runStrategyBacktest(strategyType: StrategyType, pair: String) {
        val inst = liveMarketState.value[pair]
        if (inst == null || inst.candles.isEmpty()) {
            _toastMessage.tryEmit("Waiting for historical candles on $pair to run backtest...")
            return
        }
        viewModelScope.launch {
            val summary = withContext(Dispatchers.Default) {
                val (cachedM15, cachedH4, cachedD1) = marketRepo.getCachedStrategyCandles(pair)
                val baseCandles = when (strategyType) {
                    StrategyType.ASIAN_BREAKOUT -> if (cachedM15.size >= 40) cachedM15 else inst.candles
                    else -> inst.candles
                }
                StrategyBacktester.runBacktest(
                    strategyType = strategyType,
                    pair = pair,
                    timeframe = inst.timeframe,
                    candles = baseCandles,
                    h4Candles = cachedH4,
                    d1Candles = cachedD1,
                    decimals = inst.decimals,
                    pipSize = inst.pipSize,
                    spreadPoints = inst.spreadPoints,
                    accountBalance = accountBalance.value,
                    riskPercent = riskPercentPerTrade.value,
                    config = strategyConfig.value
                )
            }
            _backtestResult.value = summary
        }
    }

    fun clearBacktestResult() {
        _backtestResult.value = null
    }

    fun connectDerivAccount(apiToken: String, saveToken: Boolean = true) {
        val clean = apiToken.trim()
        if (saveToken) {
            viewModelScope.launch { localRepo.setDerivToken(clean) }
        }
        derivRepo.connectWithToken(clean) { syncedBalance ->
            viewModelScope.launch {
                localRepo.setAccountBalance(syncedBalance)
            }
        }
    }

    fun refreshDerivPortfolio() {
        derivRepo.refreshPortfolio()
    }

    fun disconnectDerivAccount() {
        viewModelScope.launch {
            localRepo.setDerivToken("")
            derivRepo.disconnect()
            _toastMessage.tryEmit("Deriv account disconnected")
        }
    }

    private fun refreshCloudAuthState() {
        val user = cloudRepo?.currentUser()
        _cloudSyncState.update {
            it.copy(
                isSignedIn = user != null,
                userDisplayName = user?.displayName ?: "",
                userEmail = user?.email ?: ""
            )
        }
    }

    fun signInWithGoogleForSync(activityContext: Context) {
        val repo = cloudRepo ?: return
        viewModelScope.launch {
            _cloudSyncState.update { it.copy(isSyncing = true, statusMessage = "Signing in with Google...") }
            repo.signInWithGoogle(activityContext)
                .onSuccess { user ->
                    _cloudSyncState.update {
                        it.copy(
                            isSignedIn = true,
                            userDisplayName = user.displayName ?: "Trader",
                            userEmail = user.email ?: "",
                            isSyncing = false,
                            statusMessage = "Signed in as ${user.email ?: user.displayName}"
                        )
                    }
                    syncJournalWithCloud()
                }
                .onFailure { err ->
                    _cloudSyncState.update {
                        it.copy(
                            isSyncing = false,
                            statusMessage = err.localizedMessage ?: "Google Sign-In cancelled or failed"
                        )
                    }
                }
        }
    }

    fun syncJournalWithCloud() {
        val repo = cloudRepo ?: return
        if (repo.currentUser() == null) {
            _toastMessage.tryEmit("Sign in with Google first to sync to the cloud.")
            return
        }
        viewModelScope.launch {
            _cloudSyncState.update { it.copy(isSyncing = true, statusMessage = "Syncing Trade Journal...") }
            val localEntries = (journalState.value as? UiState.Success)?.data
                ?: localRepo.journalEntriesFlow.first()
            val pushRes = repo.syncJournalEntriesToCloud(localEntries)
            if (pushRes.isSuccess) {
                try {
                    val cloudEntries = repo.observeCloudJournalEntries().first()
                    localRepo.upsertSyncedJournalEntries(cloudEntries)
                    val syncedCount = maxOf(pushRes.getOrDefault(0), cloudEntries.size)
                    _cloudSyncState.update {
                        it.copy(
                            isSyncing = false,
                            lastSyncedMillis = System.currentTimeMillis(),
                            statusMessage = "Synced $syncedCount journal trade(s) with Cloud"
                        )
                    }
                    _toastMessage.tryEmit("Cloud backup complete ($syncedCount trades synced)")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _cloudSyncState.update {
                        it.copy(isSyncing = false, statusMessage = e.localizedMessage ?: "Cloud pull failed")
                    }
                }
            } else {
                val err = pushRes.exceptionOrNull()
                _cloudSyncState.update {
                    it.copy(isSyncing = false, statusMessage = err?.localizedMessage ?: "Cloud sync failed")
                }
                _toastMessage.tryEmit(err?.localizedMessage ?: "Cloud sync failed")
            }
        }
    }

    fun signOutCloudSync(context: Context) {
        val repo = cloudRepo ?: return
        viewModelScope.launch {
            repo.signOut(context)
            _cloudSyncState.value = CloudSyncUiState(statusMessage = "Signed out from Cloud Sync")
            _toastMessage.tryEmit("Signed out from Cloud Sync")
        }
    }

    fun exportTradeStatementCsv(context: Context) {
        val alerts = (entryAlertsState.value as? UiState.Success)?.data.orEmpty()
        val journal = (journalState.value as? UiState.Success)?.data.orEmpty()
        if (alerts.isEmpty() && journal.isEmpty()) {
            _toastMessage.tryEmit("No signals or journal trades to export yet.")
            return
        }
        TradeReportExporter.shareCsvStatement(
            context = context,
            alerts = alerts,
            journalEntries = journal,
            accountBalance = accountBalance.value,
            riskPercent = riskPercentPerTrade.value
        ).onFailure { err ->
            _toastMessage.tryEmit(err.localizedMessage ?: "Could not export CSV statement")
        }
    }

    fun analyzeChartBitmap(bitmap: Bitmap, pairHint: String? = null) {
        viewModelScope.launch {
            _analysisState.value = AiAnalysisState.Analyzing("Scanning SMC structure, Order Blocks & FVGs...")
            try {
                val setup = aiRepo.analyzeChartImage(bitmap, pairHint)
                _analysisState.value = AiAnalysisState.Success(setup)
                if (_autoNotifyEntries.value &&
                    setup.bias != TradeBias.CONSOLIDATION &&
                    setup.confidence >= 75 &&
                    !propFirmProgress.value.dailyLossLocked
                ) {
                    emitSetupAlertInternal(setup, AlertSource.AI_VISION, silentIfSuccessful = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _analysisState.value = AiAnalysisState.Error(
                    e.localizedMessage ?: "AI chart analysis failed. Please try again."
                )
            }
        }
    }

    fun scanSelectedLiveChart() {
        val inst = liveMarketState.value[_selectedPair.value] ?: run {
            _toastMessage.tryEmit("Live market data still initializing...")
            return
        }
        if (!inst.isLiveFeedConnected || inst.livePrice <= 0.0 || inst.candles.isEmpty()) {
            _toastMessage.tryEmit("Live OHLC feed not ready for ${inst.symbol}. Switch to Deriv/TradingView or tap Refresh.")
            return
        }
        val tf = _selectedTimeframe.value
        val activeNews = hasImminentRedFolderNews()?.let { "${it.currency} ${it.title}" }
        val strategyDigest = inst.strategySignals.joinToString("\n") { s ->
            "  * [${s.tradeType.shortLabel}] ${s.name} [${s.timeframeLabel}] -> ${s.status.label} (${s.bias.name}): ${s.indicatorReadout} | ${s.ruleNote}"
        }
        viewModelScope.launch {
            _analysisState.value = AiAnalysisState.Analyzing("Evaluating live ${inst.symbol} $tf structure, EMA/ATR/MACD/ADX & Asian Range...")
            try {
                val setup = aiRepo.analyzeLiveChartMetrics(
                    symbol = inst.symbol,
                    timeframe = tf,
                    bidPrice = inst.bidPrice,
                    askPrice = inst.askPrice,
                    decimals = inst.decimals,
                    pipSize = inst.pipSize,
                    recentCloses = inst.candles.map { it.close },
                    ema20 = inst.ema20Series.lastOrNull() ?: inst.bidPrice,
                    ema50 = inst.ema50Series.lastOrNull() ?: inst.bidPrice,
                    atr14 = inst.atr14,
                    rsi14 = inst.lastRsi14,
                    swingHigh = inst.swingHigh,
                    swingLow = inst.swingLow,
                    obLow = inst.orderBlockLow,
                    obHigh = inst.orderBlockHigh,
                    h4Trend = inst.h4Trend.name,
                    h1Trend = inst.h1Trend.name,
                    m15Trend = inst.m15Trend.name,
                    m5Trend = inst.m5Trend.name,
                    pattern = inst.detectedPattern,
                    activeNewsWarning = activeNews,
                    strategySummary = strategyDigest
                )
                _analysisState.value = AiAnalysisState.Success(setup)
                if (_autoNotifyEntries.value &&
                    setup.bias != TradeBias.CONSOLIDATION &&
                    setup.confidence >= 75 &&
                    !propFirmProgress.value.dailyLossLocked
                ) {
                    emitSetupAlertInternal(setup, AlertSource.LIVE_SCANNER, silentIfSuccessful = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _analysisState.value = AiAnalysisState.Error(
                    e.localizedMessage ?: "Live chart AI scan failed."
                )
            }
        }
    }

    fun triggerSetupAlert(setup: TradeSetup, source: AlertSource = AlertSource.AI_VISION) {
        if (setup.bias == TradeBias.CONSOLIDATION) {
            _toastMessage.tryEmit("Consolidation setups cannot trigger directional entry alerts.")
            return
        }
        if (propFirmProgress.value.dailyLossLocked) {
            _toastMessage.tryEmit("Daily Drawdown Limit reached — new entries locked by Prop-Firm Guard.")
            return
        }
        viewModelScope.launch {
            emitSetupAlertInternal(setup, source, silentIfSuccessful = false)
        }
    }

    fun triggerStrategySignal(instrument: MarketInstrument, signal: StrategySignal) {
        if (!instrument.isLiveFeedConnected || instrument.livePrice <= 0.0) {
            _toastMessage.tryEmit("Waiting for live feed on ${instrument.symbol}...")
            return
        }
        if (signal.bias == TradeBias.CONSOLIDATION) {
            _toastMessage.tryEmit("${signal.type.shortTitle} on ${instrument.symbol} is currently neutral/waiting.")
            return
        }
        if (propFirmProgress.value.dailyLossLocked) {
            _toastMessage.tryEmit("Daily Drawdown Limit reached — Prop-Firm Guard blocked new signal.")
            return
        }
        val newsWarning = hasImminentRedFolderNews()?.let { " • [NEWS RISK: ${it.currency} ${it.title}]" }.orEmpty()
        viewModelScope.launch {
            val res = localRepo.addEntryAlert(
                pair = instrument.symbol,
                timeframe = signal.timeframeLabel,
                bias = signal.bias,
                confidence = signal.confidence.coerceIn(50, 99),
                entryZone = instrument.formatPrice(signal.entryPrice),
                stopLoss = instrument.formatPrice(signal.stopLoss),
                tp1 = instrument.formatPrice(signal.tp1),
                tp2 = instrument.formatPrice(signal.tp2),
                riskReward = signal.riskReward,
                summary = "${signal.indicatorReadout} | ${signal.ruleNote}$newsWarning",
                source = AlertSource.LIVE_SCANNER,
                tradeType = signal.tradeType,
                createdByName = signal.type.shortTitle
            )
            res.onSuccess {
                _toastMessage.tryEmit("[${signal.tradeType.label}] ${signal.type.shortTitle} logged for ${instrument.symbol}")
            }.onFailure { err ->
                _toastMessage.tryEmit(err.localizedMessage ?: "Failed to log strategy signal")
            }
        }
    }

    fun triggerScannerInstrumentAlert(instrument: MarketInstrument) {
        if (!instrument.isLiveFeedConnected || instrument.livePrice <= 0.0 || instrument.candles.size < 15) {
            _toastMessage.tryEmit("Waiting for live OHLC feed on ${instrument.symbol}...")
            return
        }
        if (propFirmProgress.value.dailyLossLocked) {
            _toastMessage.tryEmit("Daily Drawdown Limit reached — Prop-Firm Guard blocked new signal.")
            return
        }
        val bestRuleSignal = instrument.strategySignals
            .filter {
                it.bias != TradeBias.CONSOLIDATION &&
                    (it.status == StrategyStatus.TRIGGERED || it.status == StrategyStatus.ALIGNED || it.status == StrategyStatus.PENDING_BREAKOUT)
            }
            .sortedWith(
                compareByDescending<StrategySignal> { it.status == StrategyStatus.TRIGGERED }
                    .thenByDescending { it.confidence }
            )
            .firstOrNull()

        if (bestRuleSignal != null) {
            triggerStrategySignal(instrument, bestRuleSignal)
            return
        }

        val trends = listOf(instrument.h4Trend, instrument.h1Trend, instrument.m15Trend, instrument.m5Trend)
        val bullCount = trends.count { it == TrendDirection.BULLISH }
        val bearCount = trends.count { it == TrendDirection.BEARISH }
        val bias = if (bearCount > bullCount) TradeBias.BEARISH else TradeBias.BULLISH

        val entry = if (bias == TradeBias.BULLISH) instrument.askPrice else instrument.bidPrice
        val atr = instrument.atr14.takeIf { it > 0.0 } ?: (instrument.pipSize * 20.0)
        val rawStructDist = if (bias == TradeBias.BULLISH && instrument.swingLow > 0.0 && instrument.swingLow < entry) {
            (entry - instrument.swingLow) + atr * 0.25
        } else if (bias == TradeBias.BEARISH && instrument.swingHigh > entry) {
            (instrument.swingHigh - entry) + atr * 0.25
        } else {
            atr * 1.6
        }
        val slDist = rawStructDist.coerceIn(atr * 1.2, atr * 3.0)
        val sl = if (bias == TradeBias.BULLISH) entry - slDist else entry + slDist
        val tp1 = if (bias == TradeBias.BULLISH) entry + slDist * 2.0 else entry - slDist * 2.0
        val tp2 = if (bias == TradeBias.BULLISH) entry + slDist * 3.2 else entry - slDist * 3.2
        val slPips = slDist / instrument.pipSize
        val newsWarning = hasImminentRedFolderNews()?.let { " • [NEWS RISK: ${it.currency} ${it.title}]" }.orEmpty()
        val tradeType = TradeType.fromTimeframe(_selectedTimeframe.value)

        viewModelScope.launch {
            val res = localRepo.addEntryAlert(
                pair = instrument.symbol,
                timeframe = _selectedTimeframe.value,
                bias = bias,
                confidence = instrument.confluenceScore.coerceIn(50, 99),
                entryZone = instrument.formatPrice(entry),
                stopLoss = instrument.formatPrice(sl),
                tp1 = instrument.formatPrice(tp1),
                tp2 = instrument.formatPrice(tp2),
                riskReward = "1:2.0",
                summary = "${instrument.detectedPattern} | SL ${"%.1f".format(slPips)}p (ATR ${instrument.formatPrice(atr)}) | RSI ${"%.0f".format(instrument.lastRsi14)}$newsWarning",
                source = AlertSource.LIVE_SCANNER,
                tradeType = tradeType,
                createdByName = "MTF Structural Scanner"
            )
            res.onSuccess {
                _toastMessage.tryEmit("[${tradeType.label}] Live signal logged for ${instrument.symbol}!")
            }.onFailure { err ->
                _toastMessage.tryEmit(err.localizedMessage ?: "Failed to create entry alert")
            }
        }
    }

    fun moveSignalToBreakeven(alert: EntryAlert) {
        val entryMid = parseEntryMidpoint(alert.entryZone)
        val inst = findInstrument(liveMarketState.value, alert.pair)
        val newSl = when {
            entryMid != null && inst != null -> inst.formatPrice(entryMid)
            else -> alert.entryZone.split("-").firstOrNull()?.trim()?.ifBlank { alert.stopLoss } ?: alert.stopLoss
        }
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            localRepo.moveSignalToBreakeven(
                alertId = alert.id,
                newStopLoss = newSl,
                timestampMillis = now,
                message = "SL moved to Breakeven ($newSl) — capital protected."
            )
            if (_activeManagementBanner.value?.alertId == alert.id) {
                _activeManagementBanner.value = null
            }
            _toastMessage.tryEmit("${alert.pair} SL moved to Breakeven ($newSl)")
        }
    }

    fun closeSignalEarlyAtMarket(alert: EntryAlert) {
        val inst = findInstrument(liveMarketState.value, alert.pair)
        val entryPrice = parseEntryMidpoint(alert.entryZone)
        val slPrice = parseSinglePrice(alert.stopLoss)
        val livePrice = inst?.bidPrice?.takeIf { it > 0.0 } ?: entryPrice ?: 0.0
        val pipSize = inst?.pipSize ?: inferPipSize(alert.pair)

        val signedDiff = if (entryPrice != null && livePrice > 0.0) {
            if (alert.biasEnum == TradeBias.BEARISH) entryPrice - livePrice else livePrice - entryPrice
        } else 0.0
        val pips = signedDiff / pipSize
        val riskDist = if (entryPrice != null && slPrice != null) abs(entryPrice - slPrice).takeIf { it > 0.0 } else null
        val rMult = if (riskDist != null && riskDist > 0.0) {
            (signedDiff / riskDist).coerceIn(-2.0, 15.0)
        } else 0.0

        val formattedClose = inst?.formatPrice(livePrice) ?: "%.2f".format(livePrice)
        val now = System.currentTimeMillis()
        processedHitKeys.add("${alert.id}_CLOSED_EARLY")

        viewModelScope.launch {
            localRepo.updateEntryAlertOutcome(
                alertId = alert.id,
                outcome = SignalOutcome.CLOSED_EARLY,
                hitPrice = formattedClose,
                hitTimestampMillis = now,
                resultPips = pips,
                resultR = rMult
            )
            if (_activeManagementBanner.value?.alertId == alert.id) {
                _activeManagementBanner.value = null
            }
            val usd = accountBalance.value * (riskPercentPerTrade.value / 100.0) * rMult
            val sign = if (usd >= 0) "+" else "-"
            _toastMessage.tryEmit("${alert.pair} closed @ $formattedClose (${sign}$${"%.2f".format(abs(usd))})")
        }
    }

    private fun checkLiveMarketForEntries(market: Map<String, MarketInstrument>) {
        if (!_autoNotifyEntries.value) return
        if (hasImminentRedFolderNews() != null) return
        if (propFirmProgress.value.dailyLossLocked) return

        val candidate = market.values
            .asSequence()
            .filter { it.isLiveFeedConnected && it.livePrice > 0.0 }
            .flatMap { inst ->
                inst.strategySignals
                    .asSequence()
                    .filter { it.status == StrategyStatus.TRIGGERED && it.isAutoExecutable && it.bias != TradeBias.CONSOLIDATION }
                    .map { sig -> inst to sig }
            }
            .maxByOrNull { (_, sig) -> sig.confidence }
            ?: return

        val (inst, sig) = candidate
        val key = "${inst.symbol}_${sig.type.name}_${sig.bias.name}_${sig.timeframeLabel}"
        if (lastAutoAlertKeyBySymbol[inst.symbol] == key) return

        lastAutoAlertKeyBySymbol[inst.symbol] = key
        triggerStrategySignal(inst, sig)
    }

    private fun checkSignalsForTpSlHits(market: Map<String, MarketInstrument>) {
        val alerts = (entryAlertsState.value as? UiState.Success)?.data ?: return
        if (alerts.isEmpty()) return

        for (alert in alerts) {
            val inst = findInstrument(market, alert.pair) ?: continue
            if (!inst.isLiveFeedConnected || inst.bidPrice <= 0.0) continue

            val hit = SignalOutcomeEvaluator.evaluateHit(
                alert = alert,
                bidPrice = inst.bidPrice,
                askPrice = inst.askPrice,
                candles = inst.candles,
                pipSize = inst.pipSize,
                decimals = inst.decimals,
                atr14 = inst.atr14
            ) ?: continue

            applyEvaluatedSignalHit(
                alert = alert,
                hit = hit,
                detectedByAi = false,
                reasonNote = null
            )
        }
    }

    private fun maybeScheduleAiTpSlAudit(market: Map<String, MarketInstrument>) {
        if (_isAiVerifyingTpSl.value) return
        val alerts = (entryAlertsState.value as? UiState.Success)?.data.orEmpty()
        val hasOpenSignals = alerts.any {
            (it.outcomeEnum == SignalOutcome.ACTIVE || it.outcomeEnum == SignalOutcome.TP1_HIT) &&
                it.biasEnum != TradeBias.CONSOLIDATION
        }
        if (!hasOpenSignals) {
            _aiTpSlMonitorSummary.value = "AI Auto-Watch ready — log any signal to track TP1, TP2 & SL automatically"
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastAiTpSlAuditMillis < 55_000L) return
        lastAiTpSlAuditMillis = now
        runAiTpSlVerificationInternal(alerts = alerts, market = market, userInitiated = false)
    }

    fun runAiTpSlVerificationNow() {
        val alerts = (entryAlertsState.value as? UiState.Success)?.data.orEmpty()
        val market = liveMarketState.value
        val openSignals = alerts.filter {
            (it.outcomeEnum == SignalOutcome.ACTIVE || it.outcomeEnum == SignalOutcome.TP1_HIT) &&
                it.biasEnum != TradeBias.CONSOLIDATION
        }
        if (openSignals.isEmpty()) {
            _toastMessage.tryEmit("No active signals waiting for TP/SL check.")
            return
        }
        if (market.isEmpty()) {
            _toastMessage.tryEmit("Waiting for live market prices to run AI TP/SL check...")
            return
        }
        // First run instant candle/tick sweep
        checkSignalsForTpSlHits(market)
        lastAiTpSlAuditMillis = System.currentTimeMillis()
        runAiTpSlVerificationInternal(alerts = alerts, market = market, userInitiated = true)
    }

    private fun runAiTpSlVerificationInternal(
        alerts: List<EntryAlert>,
        market: Map<String, MarketInstrument>,
        userInitiated: Boolean
    ) {
        if (_isAiVerifyingTpSl.value) return
        viewModelScope.launch {
            _isAiVerifyingTpSl.value = true
            try {
                val openSignals = alerts.filter {
                    (it.outcomeEnum == SignalOutcome.ACTIVE || it.outcomeEnum == SignalOutcome.TP1_HIT) &&
                        it.biasEnum != TradeBias.CONSOLIDATION
                }
                if (openSignals.isEmpty()) return@launch

                val verdicts = aiRepo.verifyActiveSignalsTpSl(openSignals, market)
                var hitCount = 0
                for (verdict in verdicts) {
                    val alert = openSignals.firstOrNull { it.id == verdict.signalId } ?: continue
                    val targetOutcome = verdict.detectedOutcome
                    if (targetOutcome == SignalOutcome.ACTIVE || targetOutcome == alert.outcomeEnum) continue
                    if (alert.outcomeEnum == SignalOutcome.TP1_HIT && targetOutcome != SignalOutcome.TP2_HIT) continue
                    if (verdict.confidence < 75) continue

                    val inst = findInstrument(market, alert.pair)
                    val entryPrice = parseEntryMidpoint(alert.entryZone) ?: inst?.bidPrice ?: continue
                    val slPrice = parseSinglePrice(alert.stopLoss)
                    val tp1Price = parseSinglePrice(alert.tp1)
                    val tp2Price = parseSinglePrice(alert.tp2)
                    val pipSize = inst?.pipSize ?: inferPipSize(alert.pair)
                    val decimals = inst?.decimals ?: InstrumentCatalog.findMeta(alert.pair)?.decimals ?: 4
                    val riskDist = slPrice?.let { abs(entryPrice - it) }?.takeIf { it > 0.0 }
                        ?: (inst?.atr14?.takeIf { it > 0.0 } ?: (pipSize * 20.0))

                    val resolvedOutcome = if (targetOutcome == SignalOutcome.SL_HIT && alert.isBreakevenProtected) {
                        SignalOutcome.BREAKEVEN_HIT
                    } else {
                        targetOutcome
                    }
                    val parsedHit = parseSinglePrice(verdict.hitPrice) ?: when (resolvedOutcome) {
                        SignalOutcome.TP2_HIT -> tp2Price
                        SignalOutcome.TP1_HIT -> tp1Price
                        SignalOutcome.SL_HIT, SignalOutcome.BREAKEVEN_HIT -> slPrice
                        else -> inst?.bidPrice
                    } ?: entryPrice

                    val hit = SignalOutcomeEvaluator.buildHitResult(
                        outcome = resolvedOutcome,
                        hitPriceVal = parsedHit,
                        entryPrice = entryPrice,
                        riskDist = riskDist,
                        pipSize = pipSize,
                        decimals = decimals
                    )
                    applyEvaluatedSignalHit(
                        alert = alert,
                        hit = hit,
                        detectedByAi = true,
                        reasonNote = verdict.reason
                    )
                    hitCount++
                }
                val watchedPairs = openSignals.map { it.pair }.distinct().take(4).joinToString(", ")
                _aiTpSlMonitorSummary.value = if (hitCount > 0) {
                    "AI confirmed $hitCount TP/SL hit(s) automatically!"
                } else {
                    "AI Auto-Watch verified $watchedPairs — all open trades still within SL/TP"
                }
                if (userInitiated) {
                    _toastMessage.tryEmit(
                        if (hitCount > 0) "AI detected & recorded $hitCount TP/SL hit(s)!"
                        else "AI checked ${openSignals.size} signal(s): none hit TP/SL yet."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val openPairs = alerts.count {
                    (it.outcomeEnum == SignalOutcome.ACTIVE || it.outcomeEnum == SignalOutcome.TP1_HIT)
                }
                _aiTpSlMonitorSummary.value =
                    "Auto price-sweep active on $openPairs signal(s) • AI audit standby"
                if (userInitiated) {
                    _toastMessage.tryEmit(e.localizedMessage ?: "AI TP/SL check unavailable right now")
                }
            } finally {
                _isAiVerifyingTpSl.value = false
            }
        }
    }

    private fun applyEvaluatedSignalHit(
        alert: EntryAlert,
        hit: EvaluatedSignalHit,
        detectedByAi: Boolean,
        reasonNote: String?
    ) {
        val detectedOutcome = hit.outcome
        val hitKey = "${alert.id}_${detectedOutcome.name}"
        if (!processedHitKeys.add(hitKey)) return

        viewModelScope.launch {
            localRepo.updateEntryAlertOutcome(
                alertId = alert.id,
                outcome = detectedOutcome,
                hitPrice = hit.formattedHitPrice,
                hitTimestampMillis = hit.hitTimestampMillis,
                resultPips = hit.pips,
                resultR = hit.rMultiple
            )
            val usd = accountBalance.value * (riskPercentPerTrade.value / 100.0) * hit.rMultiple
            val sign = if (usd >= 0) "+" else ""
            val label = when (detectedOutcome) {
                SignalOutcome.TP2_HIT -> "TP2 HIT"
                SignalOutcome.TP1_HIT -> "TP1 HIT"
                SignalOutcome.SL_HIT -> "SL HIT"
                SignalOutcome.BREAKEVEN_HIT -> "BREAKEVEN HIT"
                SignalOutcome.CLOSED_EARLY -> "CLOSED EARLY"
                SignalOutcome.ACTIVE -> "ACTIVE"
            }
            val aiPrefix = if (detectedByAi) "AI Auto-Detected: " else "Auto-Detected: "
            _toastMessage.tryEmit("$aiPrefix$label on ${alert.pair}! ${sign}${"%.1f".format(hit.pips)}p (${sign}$${"%.2f".format(usd)})")

            if (notificationsEnabled.value) {
                val actionType = if (detectedOutcome == SignalOutcome.SL_HIT) {
                    SignalManagementActionType.SL_HIT
                } else {
                    SignalManagementActionType.TP_HIT
                }
                val suffix = if (!reasonNote.isNullOrBlank()) " ($reasonNote)" else ""
                _signalManagementNotificationEvent.tryEmit(
                    SignalManagementNotification(
                        id = hitKey,
                        alertId = alert.id,
                        pair = alert.pair,
                        tradeType = alert.tradeTypeEnum,
                        actionType = actionType,
                        title = "[${alert.tradeTypeEnum.shortLabel}] ${alert.pair} $label @ ${hit.formattedHitPrice}",
                        message = "Result: ${sign}${"%.1f".format(hit.pips)} pips (${sign}$${"%.2f".format(usd)}). Recorded automatically$suffix.",
                        timestampMillis = hit.hitTimestampMillis
                    )
                )
            }
        }
    }

    /**
     * Monitors all ACTIVE signals on every live tick for:
     * 1) +1.0R Breakeven Milestone (remind user to move SL to BE)
     * 2) Market Trend/Structure Reversal against signal bias (notify user to close or move SL to BE)
     * 3) Imminent Red-Folder News (< 15 min) threatening active pair
     */
    private fun monitorActiveSignalsForMarketChanges(market: Map<String, MarketInstrument>) {
        val alerts = (entryAlertsState.value as? UiState.Success)?.data ?: return
        val activeSignals = alerts.filter { it.outcomeEnum == SignalOutcome.ACTIVE }
        if (activeSignals.isEmpty()) return

        val now = System.currentTimeMillis()
        val imminentNews = findImminentRedFolderEvent(economicEvents.value, now)

        for (alert in activeSignals) {
            val inst = findInstrument(market, alert.pair) ?: continue
            if (!inst.isLiveFeedConnected || inst.bidPrice <= 0.0) continue

            val entryPrice = parseEntryMidpoint(alert.entryZone)
            val slPrice = parseSinglePrice(alert.stopLoss)
            val isBullish = alert.biasEnum != TradeBias.BEARISH
            val riskDist = if (entryPrice != null && slPrice != null) {
                abs(entryPrice - slPrice).takeIf { it > 0.0 }
            } else null

            // 1. Check +1.0R Breakeven Protection Milestone
            if (!alert.isBreakevenProtected && entryPrice != null && riskDist != null) {
                val favorableMove = if (isBullish) inst.bidPrice - entryPrice else entryPrice - inst.bidPrice
                if (favorableMove >= riskDist) {
                    val beKey = "${alert.id}_BE_MILESTONE"
                    if (sentManagementKeys.add(beKey)) {
                        val msg = "+1.0R reached at ${inst.formatPrice(inst.bidPrice)} — move SL to Breakeven (${inst.formatPrice(entryPrice)}) or close partial profits."
                        emitManagementAlert(
                            alert = alert,
                            eventId = beKey,
                            actionType = SignalManagementActionType.MOVE_TO_BREAKEVEN,
                            title = "[${alert.tradeTypeEnum.shortLabel}] ${alert.pair}: Move SL to Breakeven!",
                            message = msg,
                            timestampMillis = now
                        )
                        continue
                    }
                }
            }

            // 2. Check Market Structure / Trend Reversal against Signal Bias
            val oppositeTrend = if (isBullish) TrendDirection.BEARISH else TrendDirection.BULLISH
            val reversed = when (alert.tradeTypeEnum) {
                TradeType.SCALP -> inst.m5Trend == oppositeTrend && inst.m15Trend == oppositeTrend
                TradeType.DAY_TRADE -> inst.m15Trend == oppositeTrend && inst.h1Trend == oppositeTrend
                TradeType.SWING -> inst.h1Trend == oppositeTrend && inst.h4Trend == oppositeTrend
            }
            if (reversed) {
                val revKey = "${alert.id}_REVERSAL_${oppositeTrend.name}"
                if (sentManagementKeys.add(revKey)) {
                    val tfNote = when (alert.tradeTypeEnum) {
                        TradeType.SCALP -> "M5 & M15"
                        TradeType.DAY_TRADE -> "M15 & H1"
                        TradeType.SWING -> "H1 & H4"
                    }
                    val msg = "Market shift: $tfNote flipped ${oppositeTrend.name} against your ${alert.bias}. Move SL to Breakeven or Close Now."
                    emitManagementAlert(
                        alert = alert,
                        eventId = revKey,
                        actionType = SignalManagementActionType.MARKET_REVERSAL,
                        title = "MARKET SHIFT • ${alert.pair} (${alert.tradeTypeEnum.label})",
                        message = msg,
                        timestampMillis = now
                    )
                    continue
                }
            }

            // 3. Check Imminent Red-Folder News (< 15 minutes) affecting active pair
            if (imminentNews != null &&
                (imminentNews.timestampMillis - now) <= 15 * 60_000L &&
                alert.pair.contains(imminentNews.currency, ignoreCase = true)
            ) {
                val newsKey = "${alert.id}_NEWS_${imminentNews.id}"
                if (sentManagementKeys.add(newsKey)) {
                    val msg = "${imminentNews.currency} ${imminentNews.title} imminent! Move SL to Breakeven or close before volatility spike."
                    emitManagementAlert(
                        alert = alert,
                        eventId = newsKey,
                        actionType = SignalManagementActionType.NEWS_RISK,
                        title = "NEWS RISK • ${alert.pair} (${imminentNews.currency})",
                        message = msg,
                        timestampMillis = now
                    )
                }
            }
        }
    }

    private fun emitManagementAlert(
        alert: EntryAlert,
        eventId: String,
        actionType: SignalManagementActionType,
        title: String,
        message: String,
        timestampMillis: Long
    ) {
        val notification = SignalManagementNotification(
            id = eventId,
            alertId = alert.id,
            pair = alert.pair,
            tradeType = alert.tradeTypeEnum,
            actionType = actionType,
            title = title,
            message = message,
            timestampMillis = timestampMillis
        )
        _activeManagementBanner.value = notification
        if (notificationsEnabled.value) {
            _signalManagementNotificationEvent.tryEmit(notification)
        }
        viewModelScope.launch {
            localRepo.recordSignalMarketWarning(alert.id, message, timestampMillis)
        }
    }

    private fun checkPriceAlerts(market: Map<String, MarketInstrument>) {
        val activePriceAlerts = priceAlerts.value.filter { !it.isTriggered }
        if (activePriceAlerts.isEmpty()) return
        val now = System.currentTimeMillis()

        for (pa in activePriceAlerts) {
            val inst = market[pa.pair] ?: continue
            if (!inst.isLiveFeedConnected || inst.bidPrice <= 0.0) continue

            val crossed = when (pa.direction) {
                PriceAlertDirection.ABOVE -> inst.bidPrice >= pa.targetPrice
                PriceAlertDirection.BELOW -> inst.bidPrice <= pa.targetPrice
            }
            if (crossed && sentManagementKeys.add("PA_${pa.id}")) {
                viewModelScope.launch {
                    localRepo.markPriceAlertTriggered(pa.id, now)
                }
                val notePart = if (pa.note.isNotBlank()) " — ${pa.note}" else ""
                val msg = "${pa.pair} reached ${inst.formatPrice(inst.bidPrice)} (Target ${pa.direction.name} ${inst.formatPrice(pa.targetPrice)})$notePart"
                _toastMessage.tryEmit("Price Alert: $msg")
                if (notificationsEnabled.value) {
                    _signalManagementNotificationEvent.tryEmit(
                        SignalManagementNotification(
                            id = "pa_${pa.id}",
                            alertId = null,
                            pair = pa.pair,
                            tradeType = TradeType.SCALP,
                            actionType = SignalManagementActionType.PRICE_ALERT,
                            title = "Price Alert • ${pa.pair}",
                            message = msg,
                            timestampMillis = now
                        )
                    )
                }
            }
        }
    }

    fun markSignalOutcome(alert: EntryAlert, outcome: SignalOutcome) {
        val inst = findInstrument(liveMarketState.value, alert.pair)
        val pipSize = inst?.pipSize ?: inferPipSize(alert.pair)
        val entryPrice = parseEntryMidpoint(alert.entryZone)
        val slPrice = parseSinglePrice(alert.stopLoss)
        val tp1Price = parseSinglePrice(alert.tp1)
        val tp2Price = parseSinglePrice(alert.tp2)
        val riskDist = if (entryPrice != null && slPrice != null) abs(entryPrice - slPrice).takeIf { it > 0.0 } else null

        val (hitPriceStr, pips, rMult) = when (outcome) {
            SignalOutcome.ACTIVE -> Triple("", 0.0, 0.0)
            SignalOutcome.BREAKEVEN_HIT -> Triple(entryPrice?.let { inst?.formatPrice(it) ?: alert.entryZone } ?: alert.entryZone, 0.0, 0.0)
            SignalOutcome.CLOSED_EARLY -> {
                val live = inst?.bidPrice?.takeIf { it > 0.0 } ?: entryPrice ?: 0.0
                val diff = if (entryPrice != null && live > 0.0) {
                    if (alert.biasEnum == TradeBias.BEARISH) entryPrice - live else live - entryPrice
                } else 0.0
                val p = diff / pipSize
                val r = if (riskDist != null && riskDist > 0.0) diff / riskDist else 0.0
                Triple(inst?.formatPrice(live) ?: "%.2f".format(live), p, r)
            }
            SignalOutcome.SL_HIT -> {
                val p = if (riskDist != null) -(riskDist / pipSize) else -25.0
                Triple(alert.stopLoss, p, -1.0)
            }
            SignalOutcome.TP1_HIT -> {
                val reward = if (entryPrice != null && tp1Price != null) abs(tp1Price - entryPrice) else null
                val r = if (reward != null && riskDist != null) reward / riskDist else parseBaseRatio(alert.riskReward)
                val p = if (reward != null) reward / pipSize else 50.0
                Triple(alert.tp1, p, r)
            }
            SignalOutcome.TP2_HIT -> {
                val reward = if (entryPrice != null && tp2Price != null) abs(tp2Price - entryPrice) else null
                val r = if (reward != null && riskDist != null) reward / riskDist else (parseBaseRatio(alert.riskReward) * 1.5)
                val p = if (reward != null) reward / pipSize else 85.0
                Triple(alert.tp2, p, r)
            }
        }

        if (outcome == SignalOutcome.ACTIVE) {
            processedHitKeys.removeAll { it.startsWith("${alert.id}_") }
            sentManagementKeys.removeAll { it.startsWith("${alert.id}_") }
        }

        viewModelScope.launch {
            localRepo.updateEntryAlertOutcome(
                alertId = alert.id,
                outcome = outcome,
                hitPrice = hitPriceStr,
                hitTimestampMillis = if (outcome == SignalOutcome.ACTIVE) 0L else System.currentTimeMillis(),
                resultPips = pips,
                resultR = rMult
            )
            val usd = accountBalance.value * (riskPercentPerTrade.value / 100.0) * rMult
            val msg = when (outcome) {
                SignalOutcome.ACTIVE -> "${alert.pair} signal reset to Active"
                SignalOutcome.TP1_HIT -> "${alert.pair} TP1 Hit! +$${"%.2f".format(usd)} (+${"%.1f".format(pips)}p)"
                SignalOutcome.TP2_HIT -> "${alert.pair} TP2 Hit! +$${"%.2f".format(usd)} (+${"%.1f".format(pips)}p)"
                SignalOutcome.SL_HIT -> "${alert.pair} SL Hit: -$${"%.2f".format(abs(usd))}"
                SignalOutcome.BREAKEVEN_HIT -> "${alert.pair} closed at Breakeven ($0.00)"
                SignalOutcome.CLOSED_EARLY -> "${alert.pair} closed early (${if (usd >= 0) "+" else "-"}$${"%.2f".format(abs(usd))})"
            }
            _toastMessage.tryEmit(msg)
        }
    }

    fun computeSignalDollarMetrics(
        alert: EntryAlert,
        balance: Double = accountBalance.value,
        riskPct: Double = riskPercentPerTrade.value
    ): SignalDollarMetrics {
        val riskUsd = balance * (riskPct / 100.0)
        val entryPrice = parseEntryMidpoint(alert.entryZone)
        val slPrice = parseSinglePrice(alert.stopLoss)
        val tp1Price = parseSinglePrice(alert.tp1)
        val tp2Price = parseSinglePrice(alert.tp2)
        val riskDist = if (entryPrice != null && slPrice != null) abs(entryPrice - slPrice).takeIf { it > 0.0 } else null

        val fallbackR = parseBaseRatio(alert.riskReward)
        val tp1R = if (entryPrice != null && tp1Price != null && riskDist != null) {
            (abs(tp1Price - entryPrice) / riskDist).coerceIn(0.5, 25.0)
        } else fallbackR
        val tp2R = if (entryPrice != null && tp2Price != null && riskDist != null) {
            (abs(tp2Price - entryPrice) / riskDist).coerceIn(tp1R, 40.0)
        } else (tp1R * 1.5)

        val realizedR = when (alert.outcomeEnum) {
            SignalOutcome.ACTIVE -> 0.0
            SignalOutcome.TP1_HIT -> if (alert.resultR != 0.0) alert.resultR else tp1R
            SignalOutcome.TP2_HIT -> if (alert.resultR != 0.0) alert.resultR else tp2R
            SignalOutcome.SL_HIT -> if (alert.resultR != 0.0) alert.resultR else -1.0
            SignalOutcome.BREAKEVEN_HIT -> 0.0
            SignalOutcome.CLOSED_EARLY -> alert.resultR
        }

        return SignalDollarMetrics(
            riskUsd = riskUsd,
            tp1R = tp1R,
            tp2R = tp2R,
            tp1ProfitUsd = riskUsd * tp1R,
            tp2ProfitUsd = riskUsd * tp2R,
            realizedUsd = riskUsd * realizedR
        )
    }

    private fun computePropFirmProgress(
        cfg: PropFirmConfig,
        alerts: List<EntryAlert>,
        journal: List<JournalEntry>,
        balance: Double,
        riskPct: Double
    ): PropFirmProgress {
        val riskUsd = balance * (riskPct / 100.0)
        val todayCal = Calendar.getInstance()
        val todayYear = todayCal.get(Calendar.YEAR)
        val todayDoy = todayCal.get(Calendar.DAY_OF_YEAR)

        fun isToday(ts: Long): Boolean {
            if (ts <= 0L) return false
            val c = Calendar.getInstance().apply { timeInMillis = ts }
            return c.get(Calendar.YEAR) == todayYear && c.get(Calendar.DAY_OF_YEAR) == todayDoy
        }

        val closedSignals = alerts.filter { it.outcomeEnum.isClosed }
        val closedJournal = journal.filter { it.statusEnum != JournalStatus.PENDING }

        val todaySignalUsd = closedSignals
            .filter { isToday(it.hitTimestampMillis.takeIf { h -> h > 0L } ?: it.createdAtMillis) }
            .sumOf { riskUsd * it.resultR }
        val todayJournalUsd = closedJournal
            .filter { isToday(it.updatedAtMillis) }
            .sumOf { riskUsd * it.rMultipleResult }
        val todayPnlUsd = todaySignalUsd + todayJournalUsd

        val totalSignalUsd = closedSignals.sumOf { riskUsd * it.resultR }
        val totalJournalUsd = closedJournal.sumOf { riskUsd * it.rMultipleResult }
        val totalPnlUsd = totalSignalUsd + totalJournalUsd

        val baseSize = cfg.accountSize.coerceAtLeast(100.0)
        val todayPct = (todayPnlUsd / baseSize) * 100.0
        val totalPct = (totalPnlUsd / baseSize) * 100.0

        val dailyLocked = cfg.enabled && todayPct <= -cfg.dailyDrawdownLimitPct
        val maxDdBreached = cfg.enabled && totalPct <= -cfg.maxDrawdownLimitPct
        val targetReached = cfg.enabled && totalPct >= cfg.profitTargetPct

        return PropFirmProgress(
            config = cfg,
            todayPnlUsd = todayPnlUsd,
            todayPnlPct = todayPct,
            totalPnlUsd = totalPnlUsd,
            totalPnlPct = totalPct,
            dailyLossLocked = dailyLocked,
            maxDrawdownBreached = maxDdBreached,
            profitTargetReached = targetReached
        )
    }

    private fun findInstrument(market: Map<String, MarketInstrument>, pair: String): MarketInstrument? {
        val canonical = InstrumentCatalog.findMeta(pair)?.symbol ?: InstrumentCatalog.normalizeSymbol(pair)
        return market[canonical] ?: market[pair] ?: market.values.firstOrNull {
            pair.contains(it.symbol, ignoreCase = true)
        }
    }

    private fun inferPipSize(pair: String): Double =
        InstrumentCatalog.inferPipSize(pair)

    private fun parseSinglePrice(raw: String): Double? {
        val match = Regex("""\d+(?:\.\d+)?""").find(raw.replace(",", "")) ?: return null
        return match.value.toDoubleOrNull()
    }

    private fun parseEntryMidpoint(raw: String): Double? {
        val nums = Regex("""\d+(?:\.\d+)?""")
            .findAll(raw.replace(",", ""))
            .mapNotNull { it.value.toDoubleOrNull() }
            .toList()
        return when {
            nums.isEmpty() -> null
            nums.size == 1 -> nums[0]
            else -> (nums[0] + nums[1]) / 2.0
        }
    }

    private fun parseBaseRatio(rr: String): Double {
        val parts = rr.split(":")
        val parsed = parts.lastOrNull()?.trim()?.toDoubleOrNull()
        return parsed?.coerceIn(0.5, 20.0) ?: 2.0
    }

    private suspend fun emitSetupAlertInternal(
        setup: TradeSetup,
        source: AlertSource,
        silentIfSuccessful: Boolean
    ) {
        val summary = setup.reasoning.firstOrNull() ?: setup.marketStructure.ifBlank {
            "Entry found on ${setup.pair} ${setup.timeframe}"
        }
        val res = localRepo.addEntryAlert(
            pair = setup.pair,
            timeframe = setup.timeframe,
            bias = setup.bias,
            confidence = setup.confidence.coerceIn(50, 100),
            entryZone = setup.entryZone,
            stopLoss = setup.stopLoss,
            tp1 = setup.tp1,
            tp2 = setup.tp2,
            riskReward = setup.riskReward,
            summary = summary,
            source = source,
            tradeType = setup.tradeType
        )
        res.onSuccess {
            _toastMessage.tryEmit(
                if (silentIfSuccessful) "[${setup.tradeType.label}] Entry found & notified (${setup.pair})"
                else "[${setup.tradeType.label}] Entry alert sent!"
            )
        }.onFailure { err ->
            _toastMessage.tryEmit(err.localizedMessage ?: "Alert failed")
        }
    }

    private fun processIncomingAlerts(alerts: List<EntryAlert>) {
        if (!hasLoadedInitialAlerts) {
            alerts.forEach { if (it.id.isNotBlank()) seenAlertIds.add(it.id) }
            hasLoadedInitialAlerts = true
            return
        }
        val newestUnseen = alerts.firstOrNull { it.id.isNotBlank() && !seenAlertIds.contains(it.id) }
        alerts.forEach { if (it.id.isNotBlank()) seenAlertIds.add(it.id) }
        if (newestUnseen != null) {
            _activeBannerAlert.value = newestUnseen
            if (notificationsEnabled.value) {
                _newEntryNotificationEvent.tryEmit(newestUnseen)
            }
        }
    }

    fun calculateLotSizeFromSetup(setup: TradeSetup) {
        val normalizedPair = marketRepo.supportedPairs.firstOrNull {
            setup.pair.contains(it, ignoreCase = true)
        } ?: "XAUUSD"
        _riskCalcState.update {
            it.copy(
                selectedPair = normalizedPair,
                stopLossPipsInput = "%.1f".format(setup.slPips.coerceAtLeast(1.0))
            )
        }
        _selectedTab.value = AppTab.CALC
        _toastMessage.tryEmit("Imported ${setup.pair} SL (${"%.1f".format(setup.slPips)} pips) into Risk Calc")
    }

    fun saveSetupToJournal(setup: TradeSetup) {
        viewModelScope.launch {
            val session = SessionClock.activeSession()
            val res = localRepo.saveJournalEntry(setup, session)
            res.onSuccess {
                _toastMessage.tryEmit("Saved [${setup.tradeType.label}] ${setup.pair} setup to Trade Journal")
            }.onFailure { err ->
                _toastMessage.tryEmit(err.localizedMessage ?: "Failed to save to journal")
            }
        }
    }

    fun updateJournalOutcome(entryId: String, status: JournalStatus, rMultiple: Double, notes: String) {
        viewModelScope.launch {
            val res = localRepo.updateJournalEntryOutcome(entryId, status, rMultiple, notes)
            res.onSuccess {
                _toastMessage.tryEmit("Updated trade outcome to ${status.name}")
            }.onFailure { err ->
                _toastMessage.tryEmit(err.localizedMessage ?: "Failed to update journal entry")
            }
        }
    }

    fun deleteJournalEntry(entryId: String) {
        viewModelScope.launch {
            val res = localRepo.deleteJournalEntry(entryId)
            res.onSuccess {
                _toastMessage.tryEmit("Deleted journal entry")
            }.onFailure { err ->
                _toastMessage.tryEmit(err.localizedMessage ?: "Delete failed")
            }
        }
    }

    fun refreshRealEconomicNews() {
        viewModelScope.launch {
            loadRealEconomicNews(autoAnalyzeSentiment = false)
            _toastMessage.tryEmit("Economic calendar & Finnhub news synced")
        }
    }

    private suspend fun loadRealEconomicNews(autoAnalyzeSentiment: Boolean) {
        if (_newsFeedState.value !is UiState.Success) {
            _newsFeedState.value = UiState.Loading
        }
        try {
            val bundle = newsRepo.fetchRealEconomicData()
            _newsFeedState.value = UiState.Success(bundle)
            if (autoAnalyzeSentiment && (bundle.events.isNotEmpty() || bundle.forexNews.isNotEmpty())) {
                analyzeSentimentInternal(bundle.events, bundle.forexNews, showToast = false)
            } else if (_currencySentimentsState.value is UiState.Loading && bundle.events.isEmpty() && bundle.forexNews.isEmpty()) {
                _currencySentimentsState.value = UiState.Error(
                    bundle.finnhubStatusNote ?: "Waiting for live Finnhub economic data."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _newsFeedState.value = UiState.Error(
                e.localizedMessage ?: "Failed to fetch live economic news."
            )
            if (_currencySentimentsState.value is UiState.Loading) {
                _currencySentimentsState.value = UiState.Error("Unable to load economic feed for AI sentiment.")
            }
        }
    }

    fun refreshAiMacroSentiment() {
        val bundle = (_newsFeedState.value as? UiState.Success)?.data
        viewModelScope.launch {
            val activeBundle = bundle ?: try {
                val fresh = newsRepo.fetchRealEconomicData()
                _newsFeedState.value = UiState.Success(fresh)
                fresh
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            analyzeSentimentInternal(
                events = activeBundle?.events.orEmpty(),
                forexNews = activeBundle?.forexNews.orEmpty(),
                showToast = true
            )
        }
    }

    private suspend fun analyzeSentimentInternal(
        events: List<EconomicEvent>,
        forexNews: List<NewsArticle>,
        showToast: Boolean
    ) {
        _currencySentimentsState.value = UiState.Loading
        try {
            val sentiments = aiRepo.analyzeMarketNewsSentiment(events, forexNews)
            _currencySentimentsState.value = UiState.Success(sentiments)
            if (showToast) {
                _toastMessage.tryEmit("AI Currency Sentiment updated from live news")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _currencySentimentsState.value = UiState.Error(
                e.localizedMessage ?: "Failed to refresh AI macro sentiment"
            )
        }
    }

    fun hasImminentRedFolderNews(nowMillis: Long = System.currentTimeMillis()): EconomicEvent? {
        val events = (_newsFeedState.value as? UiState.Success)?.data?.events.orEmpty()
        return findImminentRedFolderEvent(events, nowMillis)
    }

    private fun findImminentRedFolderEvent(
        events: List<EconomicEvent>,
        nowMillis: Long
    ): EconomicEvent? {
        val thirtyMinutesMs = 30 * 60_000L
        return events.firstOrNull { ev ->
            ev.impact == NewsImpact.HIGH &&
                ev.timestampMillis >= nowMillis - 5 * 60_000L &&
                ev.timestampMillis <= nowMillis + thirtyMinutesMs
        }
    }

    fun updateAccountBalanceAndRisk(balance: Double, riskPct: Double) {
        val cleanBal = balance.coerceIn(0.0, 100_000_000.0)
        val cleanRisk = riskPct.coerceIn(0.1, 25.0)
        val balStr = if (cleanBal % 1.0 == 0.0) cleanBal.toLong().toString() else "%.2f".format(cleanBal)
        _riskCalcState.update {
            it.copy(accountBalanceInput = balStr, riskPercent = cleanRisk)
        }
        viewModelScope.launch {
            localRepo.setAccountBalance(cleanBal)
            localRepo.setRiskPercent(cleanRisk)
            _toastMessage.tryEmit("Balance saved: $${"%,.2f".format(cleanBal)} (${cleanRisk}% risk)")
        }
    }

    fun updateBalanceInput(value: String) {
        _riskCalcState.update { it.copy(accountBalanceInput = value) }
        val parsed = value.toDoubleOrNull()
        if (parsed != null && parsed >= 0.0) {
            viewModelScope.launch { localRepo.setAccountBalance(parsed) }
        }
    }

    fun updateRiskPercent(pct: Double) {
        _riskCalcState.update { it.copy(riskPercent = pct) }
        viewModelScope.launch { localRepo.setRiskPercent(pct) }
    }

    fun updateCalcPair(pair: String) {
        _riskCalcState.update { it.copy(selectedPair = pair) }
    }

    fun updateStopLossPips(pips: String) {
        _riskCalcState.update { it.copy(stopLossPipsInput = pips) }
    }

    fun togglePropGuardrail(enabled: Boolean) {
        _riskCalcState.update { it.copy(propGuardrailEnabled = enabled) }
    }

    fun computeRiskResult(state: RiskCalcUiState): RiskCalculationResult {
        val balance = state.accountBalanceInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val slPips = state.stopLossPipsInput.toDoubleOrNull()?.coerceAtLeast(0.1) ?: 25.0
        val pipValuePerStandardLot = InstrumentCatalog.inferPipValuePerLotUsd(state.selectedPair)
        val dollarRisk = balance * (state.riskPercent / 100.0)
        val standardLots = if (slPips > 0.0) dollarRisk / (slPips * pipValuePerStandardLot) else 0.0
        return RiskCalculationResult(
            standardLots = standardLots,
            miniLots = standardLots * 10.0,
            microLots = standardLots * 100.0,
            dollarRisk = dollarRisk,
            projectedProfitTp1 = dollarRisk * 2.0,
            projectedProfitTp2 = dollarRisk * 3.5,
            exceedsPropGuardrail = state.propGuardrailEnabled && state.riskPercent > state.dailyDrawdownLimitPct
        )
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localRepo.setNotificationsEnabled(enabled)
            _toastMessage.tryEmit(if (enabled) "Entry notifications enabled" else "Entry notifications muted")
        }
    }

    fun notifyToast(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    override fun onCleared() {
        derivRepo.disconnect()
        super.onCleared()
    }
}
