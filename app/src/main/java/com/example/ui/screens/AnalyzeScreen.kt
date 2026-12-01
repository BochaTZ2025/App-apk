package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.AlertSource
import com.example.data.model.InstrumentCatalog
import com.example.data.model.TradeBias
import com.example.data.model.TradeSetup
import com.example.ui.components.BiasBadge
import com.example.ui.components.CorrelationExposureBanner
import com.example.ui.components.CurrencyTypeBadge
import com.example.ui.components.DerivChartView
import com.example.ui.components.GlassCard
import com.example.ui.components.LegalDisclaimerFooter
import com.example.ui.components.LiveCandlestickChart
import com.example.ui.components.PropFirmLockoutBanner
import com.example.ui.components.RealTradingViewChart
import com.example.ui.components.SpreadStatusPill
import com.example.ui.components.TradeTypeBadge
import com.example.ui.components.VolatilityLockoutBanner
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
import com.example.ui.viewmodel.AiAnalysisState
import com.example.ui.viewmodel.ChartSource
import com.example.ui.viewmodel.FxVisionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AnalyzeScreen(
    viewModel: FxVisionViewModel
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val selectedPair by viewModel.selectedPair.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val marketMap by viewModel.liveMarketState.collectAsStateWithLifecycle()
    val pickedUri by viewModel.selectedImageUri.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val autoNotify by viewModel.autoNotifyEntries.collectAsStateWithLifecycle()
    val selectedChartSource by viewModel.selectedChartSource.collectAsStateWithLifecycle()
    val accountBalance by viewModel.accountBalance.collectAsStateWithLifecycle()
    val riskPercent by viewModel.riskPercentPerTrade.collectAsStateWithLifecycle()
    val strategyConfig by viewModel.strategyConfig.collectAsStateWithLifecycle()
    val propFirmProgress by viewModel.propFirmProgress.collectAsStateWithLifecycle()
    val exposureWarnings by viewModel.exposureWarnings.collectAsStateWithLifecycle()
    var derivWebView by remember { mutableStateOf<WebView?>(null) }
    var tradingViewWebView by remember { mutableStateOf<WebView?>(null) }
    var showPriceAlertModal by remember { mutableStateOf(false) }
    var checklistSetup by remember { mutableStateOf<TradeSetup?>(null) }

    val currentInstrument = marketMap[selectedPair] ?: marketMap.values.firstOrNull()
    val imminentNews by viewModel.imminentRedFolderEvent.collectAsStateWithLifecycle()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setPickedImageUri(uri)
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeBitmapFromUri(context, uri) }
                if (bmp != null) {
                    viewModel.analyzeChartBitmap(bmp, selectedPair)
                } else {
                    viewModel.notifyToast("Could not decode selected chart image.")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp)) {
            VolatilityLockoutBanner(event = imminentNews)
            if (imminentNews != null) Spacer(Modifier.height(10.dp))
            PropFirmLockoutBanner(progress = propFirmProgress)
            if (propFirmProgress.config.enabled && (propFirmProgress.dailyLossLocked || propFirmProgress.maxDrawdownBreached)) {
                Spacer(Modifier.height(10.dp))
            }
            CorrelationExposureBanner(warnings = exposureWarnings)
            if (exposureWarnings.isNotEmpty()) Spacer(Modifier.height(10.dp))

            // 1. LIVE INTERACTIVE MT5-STYLE CANDLESTICK CHART
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (currentInstrument?.isLiveFeedConnected == true) BullishEmerald else GoldAccent)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = currentInstrument?.dataSourceLabel?.uppercase() ?: "CONNECTING MT5 FEED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (currentInstrument?.isLiveFeedConnected == true) BullishEmerald else GoldAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = when {
                                    currentInstrument == null -> "$selectedPair  Loading..."
                                    currentInstrument.bidPrice > 0.0 -> "${currentInstrument.symbol}  ${currentInstrument.formatPrice(currentInstrument.bidPrice)}"
                                    else -> "${currentInstrument.symbol}  Offline"
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                            CurrencyTypeBadge(pair = selectedPair, compact = true)
                        }
                        if (currentInstrument != null && currentInstrument.bidPrice > 0.0) {
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Bid ${currentInstrument.formatPrice(currentInstrument.bidPrice)} • Ask ${currentInstrument.formatPrice(currentInstrument.askPrice)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                SpreadStatusPill(
                                    spreadPoints = currentInstrument.spreadPoints,
                                    maxSpreadPoints = strategyConfig.maxSpreadPoints
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (currentInstrument != null) {
                            val isPositive = currentInstrument.changePct >= 0.0
                            val pctColor = if (isPositive) BullishEmerald else BearishCrimson
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isPositive) BullishEmeraldDim else BearishCrimsonDim)
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "${if (isPositive) "+" else ""}%.2f%%".format(currentInstrument.changePct),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = pctColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        IconButton(
                            onClick = { showPriceAlertModal = true },
                            modifier = Modifier.testTag("set_price_alert_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = "Set custom price alert",
                                tint = GoldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.refreshMarketFeed() },
                            modifier = Modifier.testTag("refresh_market_feed_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Sync live MT5 chart",
                                tint = CyanSignal,
                                modifier = Modifier.size(20.dp)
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
                    InstrumentCatalog.allSymbols.forEach { sym ->
                        val active = sym == selectedPair
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.selectPair(sym) },
                            label = {
                                Text(
                                    text = sym,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            modifier = Modifier.testTag("analyze_pair_${sym.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (sym == "XAUUSD") GoldAccentDim else BullishEmeraldDim,
                                selectedLabelColor = if (sym == "XAUUSD") GoldAccent else BullishEmerald,
                                containerColor = SurfaceHigher,
                                labelColor = TextMuted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = BorderGlass,
                                selectedBorderColor = if (sym == "XAUUSD") GoldAccent else BullishEmerald
                            )
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("M1", "M5", "M15", "M30", "H1", "H4", "D1").forEach { tf ->
                        val selected = tf == selectedTimeframe
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) CyanSignal.copy(alpha = 0.2f) else SurfaceHigher)
                                .border(
                                    1.dp,
                                    if (selected) CyanSignal else BorderGlass,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { viewModel.selectTimeframe(tf) }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tf,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) CyanSignal else TextMuted,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Chart Source Selector: Deriv | TradingView | SMC Overlay
                Text(
                    text = "CHART SOURCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartSource.entries.forEach { source ->
                        val active = source == selectedChartSource
                        val accentColor = when (source) {
                            ChartSource.DERIV -> BearishCrimson
                            ChartSource.TRADINGVIEW -> BullishEmerald
                            ChartSource.SMC_OVERLAY -> GoldAccent
                        }
                        val accentBg = when (source) {
                            ChartSource.DERIV -> BearishCrimsonDim
                            ChartSource.TRADINGVIEW -> BullishEmeraldDim
                            ChartSource.SMC_OVERLAY -> GoldAccentDim
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) accentBg else SurfaceHigher)
                                .border(
                                    1.dp,
                                    if (active) accentColor else BorderGlass,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { viewModel.selectChartSource(source) }
                                .padding(vertical = 9.dp)
                                .testTag("chart_source_${source.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = source.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) accentColor else TextMuted,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                when (selectedChartSource) {
                    ChartSource.DERIV -> {
                        DerivChartView(
                            onSwitchToFallback = { viewModel.selectChartSource(ChartSource.TRADINGVIEW) },
                            onWebViewReady = { derivWebView = it }
                        )
                    }
                    ChartSource.TRADINGVIEW -> {
                        RealTradingViewChart(
                            symbol = selectedPair,
                            timeframe = selectedTimeframe,
                            onSwitchToNativeFallback = { viewModel.selectChartSource(ChartSource.SMC_OVERLAY) },
                            onWebViewReady = { tradingViewWebView = it }
                        )
                    }
                    ChartSource.SMC_OVERLAY -> {
                        if (currentInstrument != null) {
                            val activeSetup = (analysisState as? AiAnalysisState.Success)?.setup
                            LiveCandlestickChart(
                                instrument = currentInstrument,
                                activeSetup = activeSetup
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(250.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(BgPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = GoldAccent)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            when (selectedChartSource) {
                                ChartSource.DERIV -> {
                                    val captured = derivWebView?.let { captureNonBlankWebViewBitmap(it) }
                                    if (captured != null) {
                                        viewModel.analyzeChartBitmap(captured, null)
                                    } else {
                                        viewModel.scanSelectedLiveChart()
                                    }
                                }
                                ChartSource.TRADINGVIEW -> {
                                    val captured = tradingViewWebView?.let { captureNonBlankWebViewBitmap(it) }
                                    if (captured != null) {
                                        viewModel.analyzeChartBitmap(captured, selectedPair)
                                    } else {
                                        viewModel.scanSelectedLiveChart()
                                    }
                                }
                                ChartSource.SMC_OVERLAY -> {
                                    viewModel.scanSelectedLiveChart()
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("scan_live_chart_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BullishEmerald,
                            contentColor = BgPrimary
                        )
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (selectedChartSource == ChartSource.DERIV) "AI Scan Deriv Chart" else "AI Scan Live Chart",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (currentInstrument != null) {
                        OutlinedButton(
                            onClick = { viewModel.triggerScannerInstrumentAlert(currentInstrument) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("broadcast_live_entry_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAccent),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Default.Campaign, contentDescription = "Notify entry alert", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Notify", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 2. AI CHART SCREENSHOT VISION ANALYZER
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Chart Vision Analyzer",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Upload MT4, MT5 or TradingView screenshot",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(BullishEmeraldDim)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "FREE UNLIMITED",
                            style = MaterialTheme.typography.labelSmall,
                            color = BullishEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(175.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BgPrimary)
                        .border(1.5.dp, BorderGlass, RoundedCornerShape(14.dp))
                        .clickable {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("chart_upload_zone"),
                    contentAlignment = Alignment.Center
                ) {
                    if (pickedUri != null) {
                        AsyncImage(
                            model = pickedUri,
                            contentDescription = "Uploaded chart screenshot",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "Pick chart screenshot",
                                tint = BullishEmerald,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Tap to upload MT4 / MT5 / TradingView chart",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Zero-permission Photo Picker • Real Vision AI setup",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Notify When Entry Found",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Triggers push notifications on setups >= 75% confidence",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Switch(
                        checked = autoNotify,
                        onCheckedChange = { viewModel.setAutoNotifyEntries(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgPrimary,
                            checkedTrackColor = BullishEmerald
                        )
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pick_chart_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BorderGlass)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Chart")
                    }

                    Button(
                        onClick = {
                            val activeWebView = when (selectedChartSource) {
                                ChartSource.DERIV -> derivWebView
                                ChartSource.TRADINGVIEW -> tradingViewWebView
                                ChartSource.SMC_OVERLAY -> null
                            }
                            val captured = activeWebView?.let { captureNonBlankWebViewBitmap(it) }
                            if (captured != null) {
                                viewModel.analyzeChartBitmap(
                                    captured,
                                    if (selectedChartSource == ChartSource.DERIV) null else selectedPair
                                )
                            } else {
                                viewModel.scanSelectedLiveChart()
                            }
                        },
                        modifier = Modifier
                            .weight(1.15f)
                            .height(48.dp)
                            .testTag("analyze_live_feed_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldAccent,
                            contentColor = BgPrimary
                        )
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Analyze Live Feed", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            when (val state = analysisState) {
                is AiAnalysisState.Idle -> {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Ready to analyze live market data. Tap 'AI Scan Live Chart' or upload an MT4/MT5 screenshot for an institutional setup.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                    }
                }

                is AiAnalysisState.Analyzing -> {
                    GlassCard(borderColor = GoldAccent.copy(alpha = 0.4f)) {
                        Text(
                            text = "GEMINI VISION SMC ENGINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = BullishEmerald,
                            trackColor = SurfaceHigher
                        )
                    }
                }

                is AiAnalysisState.Error -> {
                    GlassCard(borderColor = BearishCrimson.copy(alpha = 0.55f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Analysis error",
                                tint = BearishCrimson
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = BearishCrimson,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { viewModel.scanSelectedLiveChart() },
                            modifier = Modifier.height(44.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry Scan")
                        }
                    }
                }

                is AiAnalysisState.Success -> {
                    TradeSetupResultCard(
                        setup = state.setup,
                        accountBalance = accountBalance,
                        riskPercent = riskPercent,
                        onCopy = { label, value ->
                            clipboard.setText(AnnotatedString(value))
                            viewModel.notifyToast("Copied $label: $value")
                        },
                        onCalculateLot = { viewModel.calculateLotSizeFromSetup(state.setup) },
                        onSaveToJournal = { viewModel.saveSetupToJournal(state.setup) },
                        onRunChecklist = { checklistSetup = state.setup },
                        onTriggerAlert = { viewModel.triggerSetupAlert(state.setup, AlertSource.AI_VISION) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            LegalDisclaimerFooter()
        }
    }

    if (showPriceAlertModal) {
        PriceAlertModal(
            initialPair = selectedPair,
            livePrice = currentInstrument?.bidPrice ?: 0.0,
            decimals = currentInstrument?.decimals ?: 2,
            onCreate = { pair, target, dir, note ->
                viewModel.createPriceAlert(pair, target, dir, note)
            },
            onDismiss = { showPriceAlertModal = false }
        )
    }

    checklistSetup?.let { setup ->
        val inst = marketMap[setup.pair] ?: currentInstrument
        PreTradeChecklistModal(
            pair = setup.pair,
            tradeType = setup.tradeType,
            bias = setup.bias,
            spreadPoints = inst?.spreadPoints ?: 0,
            maxSpreadPoints = strategyConfig.maxSpreadPoints,
            imminentNews = imminentNews,
            riskPercent = riskPercent,
            riskReward = setup.riskReward,
            onConfirm = {
                viewModel.saveSetupToJournal(setup)
                if (setup.bias != TradeBias.CONSOLIDATION) {
                    viewModel.triggerSetupAlert(setup, AlertSource.AI_VISION)
                }
            },
            onDismiss = { checklistSetup = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradeSetupResultCard(
    setup: TradeSetup,
    accountBalance: Double,
    riskPercent: Double,
    onCopy: (String, String) -> Unit,
    onCalculateLot: () -> Unit,
    onSaveToJournal: () -> Unit,
    onRunChecklist: () -> Unit,
    onTriggerAlert: () -> Unit
) {
    val accent = when (setup.bias) {
        TradeBias.BULLISH -> BullishEmerald
        TradeBias.BEARISH -> BearishCrimson
        TradeBias.CONSOLIDATION -> GoldAccent
    }
    GlassCard(borderColor = accent.copy(alpha = 0.45f)) {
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
                    text = setup.pair,
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceHigher)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = setup.timeframe,
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanSignal
                    )
                }
                CurrencyTypeBadge(pair = setup.pair, compact = true)
                TradeTypeBadge(tradeType = setup.tradeType)
                BiasBadge(bias = setup.bias)
            }

            Text(
                text = "${setup.confidence}% AI",
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }

        if (setup.marketStructure.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = setup.marketStructure,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LevelBox(
                label = "ENTRY ZONE",
                value = setup.entryZone,
                color = CyanSignal,
                modifier = Modifier.weight(1f),
                onCopy = { onCopy("Entry Zone", setup.entryZone) }
            )
            LevelBox(
                label = "STOP LOSS (${setup.slPips.toInt()}p)",
                value = setup.stopLoss,
                color = BearishCrimson,
                modifier = Modifier.weight(1f),
                onCopy = { onCopy("Stop Loss", setup.stopLoss) }
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LevelBox(
                label = "TAKE PROFIT 1",
                value = setup.tp1,
                color = BullishEmerald,
                modifier = Modifier.weight(1f),
                onCopy = { onCopy("TP1", setup.tp1) }
            )
            LevelBox(
                label = "TAKE PROFIT 2",
                value = setup.tp2,
                color = BullishEmerald,
                modifier = Modifier.weight(1f),
                onCopy = { onCopy("TP2", setup.tp2) }
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(GoldAccentDim)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Risk : Reward Ratio",
                style = MaterialTheme.typography.labelLarge,
                color = GoldAccent
            )
            Text(
                text = setup.riskReward,
                style = MaterialTheme.typography.titleMedium,
                color = GoldAccent,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(8.dp))

        val baseR = setup.riskReward.split(":").lastOrNull()?.trim()?.toDoubleOrNull()?.coerceIn(0.5, 20.0) ?: 2.0
        val riskUsd = accountBalance * (riskPercent / 100.0)
        val tp1Usd = riskUsd * baseR
        val tp2Usd = riskUsd * (baseR * 1.5)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(BullishEmeraldDim)
                .border(1.dp, BullishEmerald.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = "PROJECTED RESULT ON $${"%,.0f".format(accountBalance)} (${riskPercent}% risk)",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "If TP1 hits: +$${"%,.2f".format(tp1Usd)}  •  If TP2 hits: +$${"%,.2f".format(tp2Usd)}",
                style = MaterialTheme.typography.labelMedium,
                color = BullishEmerald,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "New Balance (TP1): $${"%,.2f".format(accountBalance + tp1Usd)}  •  SL Risk: -$${"%,.2f".format(riskUsd)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = "CONFLUENCE & SMC REASONING",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        setup.reasoning.forEach { bullet ->
            Row(modifier = Modifier.padding(vertical = 2.dp)) {
                Text("• ", color = accent, style = MaterialTheme.typography.bodySmall)
                Text(bullet, color = TextPrimary, style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(BearishCrimsonDim)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = BearishCrimson, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Invalidation: ${setup.invalidation}",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onCalculateLot,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("calculate_lot_size_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceHigher,
                    contentColor = TextPrimary
                )
            ) {
                Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Lot Size", style = MaterialTheme.typography.labelLarge)
            }

            Button(
                onClick = onSaveToJournal,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("save_to_journal_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BullishEmerald,
                    contentColor = BgPrimary
                )
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save", fontWeight = FontWeight.Bold)
            }
        }

        if (setup.bias != TradeBias.CONSOLIDATION) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRunChecklist,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pre_trade_checklist_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CyanSignal.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanSignal)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Checklist", fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = onTriggerAlert,
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("broadcast_setup_alert_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAccent)
                ) {
                    Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Send Signal", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun LevelBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    onCopy: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
            .clickable { onCopy() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy $label",
                tint = TextMuted,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

private fun captureNonBlankWebViewBitmap(webView: WebView): Bitmap? {
    if (!webView.isAttachedToWindow || webView.width <= 0 || webView.height <= 0) return null
    return try {
        val bmp = Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        webView.draw(canvas)
        val bgPixel = bmp.getPixel(0, 0)
        var diffCount = 0
        val stepX = (bmp.width / 8).coerceAtLeast(1)
        val stepY = (bmp.height / 8).coerceAtLeast(1)
        for (x in stepX until bmp.width step stepX) {
            for (y in stepY until bmp.height step stepY) {
                if (bmp.getPixel(x, y) != bgPixel) diffCount++
            }
        }
        if (diffCount >= 4) bmp else {
            bmp.recycle()
            null
        }
    } catch (_: Exception) {
        null
    }
}

private fun decodeBitmapFromUri(context: android.content.Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    } catch (_: Exception) {
        null
    }
}
