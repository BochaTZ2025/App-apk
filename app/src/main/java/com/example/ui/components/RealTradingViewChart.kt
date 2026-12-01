package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.InstrumentCatalog
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BorderGlass
import com.example.ui.theme.BullishEmerald
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.TextMuted

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun RealTradingViewChart(
    symbol: String,
    timeframe: String,
    onSwitchToNativeFallback: () -> Unit,
    modifier: Modifier = Modifier,
    onWebViewReady: (WebView?) -> Unit = {}
) {
    val tvSymbol = remember(symbol) { mapToTradingViewSymbol(symbol) }
    val tvInterval = remember(timeframe) { mapToTradingViewInterval(timeframe) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isLoading by remember(tvSymbol, tvInterval, reloadNonce) { mutableStateOf(true) }
    var hasError by remember(tvSymbol, tvInterval, reloadNonce) { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val chartKey = "$tvSymbol|$tvInterval|$reloadNonce"

    DisposableEffect(reloadNonce) {
        onDispose {
            onWebViewReady(null)
            runCatching {
                val existing = webViewRef
                webViewRef = null
                existing?.stopLoading()
                (existing?.parent as? ViewGroup)?.removeView(existing)
                existing?.destroy()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BgPrimary)
            .border(1.dp, BorderGlass, RoundedCornerShape(14.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(350.dp)
                .background(BgPrimary)
        ) {
            if (!hasError) {
                key(reloadNonce) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            try {
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    setBackgroundColor(AndroidColor.parseColor("#0B0E14"))
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                                    }
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.databaseEnabled = true
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.loadsImagesAutomatically = true
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.cacheMode = WebSettings.LOAD_DEFAULT

                                    runCatching {
                                        CookieManager.getInstance().setAcceptCookie(true)
                                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                    }

                                    // Prevent parent Compose verticalScroll from stealing chart pan/pinch gestures
                                    setOnTouchListener { v, event ->
                                        when (event.actionMasked) {
                                            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                                                v.parent?.requestDisallowInterceptTouchEvent(true)
                                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                                v.parent?.requestDisallowInterceptTouchEvent(false)
                                        }
                                        false
                                    }

                                    webChromeClient = WebChromeClient()
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            isLoading = false
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                isLoading = false
                                                hasError = true
                                            }
                                        }

                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val host = request?.url?.host.orEmpty()
                                            return !(host.contains("tradingview.com"))
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            onWebViewReady(null)
                                            webViewRef = null
                                            runCatching {
                                                (view?.parent as? ViewGroup)?.removeView(view)
                                                view?.destroy()
                                            }
                                            isLoading = false
                                            hasError = true
                                            return true
                                        }
                                    }
                                    webViewRef = this
                                    onWebViewReady(this)
                                }
                            } catch (_: Throwable) {
                                isLoading = false
                                hasError = true
                                View(ctx)
                            }
                        },
                        update = { view ->
                            val webView = view as? WebView ?: return@AndroidView
                            if (webView.tag != chartKey) {
                                webView.tag = chartKey
                                isLoading = true
                                hasError = false
                                val html = buildTradingViewHtml(tvSymbol, tvInterval)
                                runCatching {
                                    webView.loadDataWithBaseURL(
                                        "https://www.tradingview.com/",
                                        html,
                                        "text/html",
                                        "UTF-8",
                                        null
                                    )
                                }.onFailure {
                                    isLoading = false
                                    hasError = true
                                }
                            }
                        }
                    )
                }
            }

            if (isLoading && !hasError) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgPrimary.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = BullishEmerald,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Loading real $tvSymbol ($timeframe) feed...",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                    }
                }
            }

            if (hasError) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgPrimary)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Live TradingView stream unreachable",
                            style = MaterialTheme.typography.titleSmall,
                            color = GoldAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Check internet connection or switch to the SMC Overlay chart.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { reloadNonce++ }) {
                                Text("Retry")
                            }
                            OutlinedButton(onClick = onSwitchToNativeFallback) {
                                Text("SMC Chart")
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Feed: $tvSymbol • Real-Time Market",
                style = MaterialTheme.typography.labelSmall,
                color = CyanSignal,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Pinch to zoom • Drag to pan",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}

private fun mapToTradingViewSymbol(symbol: String): String =
    InstrumentCatalog.tradingViewSymbolFor(symbol)

private fun mapToTradingViewInterval(timeframe: String): String = when (timeframe.uppercase()) {
    "M1" -> "1"
    "M5" -> "5"
    "M15" -> "15"
    "M30" -> "30"
    "H1" -> "60"
    "H4" -> "240"
    "D1" -> "D"
    else -> "15"
}

private fun buildTradingViewHtml(tvSymbol: String, tvInterval: String): String = """
<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <style>
    html, body, #tv_chart_container {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      background-color: #0B0E14;
      overflow: hidden;
    }
  </style>
</head>
<body>
  <div id="tv_chart_container"></div>
  <script type="text/javascript" src="https://s3.tradingview.com/tv.js"></script>
  <script type="text/javascript">
    try {
      new TradingView.widget({
        "autosize": true,
        "symbol": "$tvSymbol",
        "interval": "$tvInterval",
        "timezone": "Etc/UTC",
        "theme": "dark",
        "style": "1",
        "locale": "en",
        "backgroundColor": "#0B0E14",
        "gridColor": "rgba(255, 255, 255, 0.06)",
        "hide_top_toolbar": true,
        "hide_side_toolbar": false,
        "allow_symbol_change": false,
        "save_image": false,
        "calendar": false,
        "withdateranges": false,
        "studies": [
          "MAExp@tv-basicstudies",
          "RSI@tv-basicstudies"
        ],
        "container_id": "tv_chart_container"
      });
    } catch (e) {
      document.body.innerHTML = '<div style="color:#FF5252;font-family:sans-serif;padding:16px;">Chart script failed to initialize.</div>';
    }
  </script>
</body>
</html>
""".trimIndent()
