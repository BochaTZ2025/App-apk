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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CurrencySentiment
import com.example.data.model.CurrencyStrength
import com.example.data.model.EconomicEvent
import com.example.data.model.NewsArticle
import com.example.data.model.NewsFeedBundle
import com.example.data.model.NewsImpact
import com.example.ui.components.GlassCard
import com.example.ui.components.LegalDisclaimerFooter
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
import com.example.ui.viewmodel.FxVisionViewModel
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CalendarFilter(val label: String) {
    ALL("All Impact"),
    RED_FOLDER("Red Folder"),
    UPCOMING("Upcoming")
}

@Composable
fun NewsScreen(
    viewModel: FxVisionViewModel
) {
    val newsFeedState by viewModel.newsFeedState.collectAsStateWithLifecycle()
    val sentimentsState by viewModel.currencySentimentsState.collectAsStateWithLifecycle()
    val imminent by viewModel.imminentRedFolderEvent.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    var selectedFilter by remember { mutableStateOf(CalendarFilter.ALL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp)) {
            VolatilityLockoutBanner(event = imminent)
            if (imminent != null) Spacer(Modifier.height(12.dp))

            // 0. FUNDAMENTAL & HIGH-IMPACT NEWS GUARD HEADER
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Fundamental News Guard",
                            tint = BullishEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Fundamental & News Guard",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            val subtitle = when (val nf = newsFeedState) {
                                is UiState.Success -> {
                                    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
                                        .format(Date(nf.data.lastUpdatedMillis))
                                    "${nf.data.dataSourceLabel} • Updated $timeStr"
                                }
                                is UiState.Loading -> "Connecting to Finnhub real-time API..."
                                is UiState.Error -> "Feed error — tap refresh to retry"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (newsFeedState is UiState.Success) CyanSignal else TextMuted
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.refreshRealEconomicNews() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("refresh_news_feed_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Sync real-time Finnhub economic news",
                            tint = GoldAccent
                        )
                    }
                }

                val bundle = (newsFeedState as? UiState.Success)?.data
                if (bundle != null && bundle.finnhubStatusNote != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GoldAccentDim)
                            .border(1.dp, GoldAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = bundle.finnhubStatusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 1. AI CURRENCY SENTIMENT METER
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Currency Sentiment Guard",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Live Finnhub macro analysis via Gemini 3.8 Flash",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Button(
                        onClick = { viewModel.refreshAiMacroSentiment() },
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("refresh_ai_sentiment_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceHigher,
                            contentColor = GoldAccent
                        )
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("AI Refresh", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(Modifier.height(12.dp))

                when (val sState = sentimentsState) {
                    is UiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = GoldAccent, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Analyzing live economic events & headlines...", color = TextMuted)
                        }
                    }

                    is UiState.Error -> {
                        Text(
                            text = sState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = BearishCrimson
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { viewModel.refreshAiMacroSentiment() }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry AI Sentiment")
                        }
                    }

                    is UiState.Success -> {
                        sState.data.forEach { sentiment ->
                            SentimentMeterRow(sentiment)
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 2. REAL-TIME ECONOMIC CALENDAR
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = BearishCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Real-Time Economic Calendar",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalendarFilter.entries.forEach { filter ->
                        val active = filter == selectedFilter
                        val color = when (filter) {
                            CalendarFilter.ALL -> CyanSignal
                            CalendarFilter.RED_FOLDER -> BearishCrimson
                            CalendarFilter.UPCOMING -> GoldAccent
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) color.copy(alpha = 0.18f) else SurfaceHigher)
                                .border(1.dp, if (active) color else BorderGlass, RoundedCornerShape(8.dp))
                                .clickable { selectedFilter = filter }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("calendar_filter_${filter.name.lowercase()}")
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) color else TextMuted,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                when (val nf = newsFeedState) {
                    is UiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = BullishEmerald, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Fetching real economic calendar...", color = TextMuted)
                        }
                    }

                    is UiState.Error -> {
                        Text(
                            text = nf.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = BearishCrimson
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { viewModel.refreshRealEconomicNews() }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry Feed")
                        }
                    }

                    is UiState.Success -> {
                        val bundle: NewsFeedBundle = nf.data
                        val now = System.currentTimeMillis()
                        val filteredEvents = when (selectedFilter) {
                            CalendarFilter.ALL -> bundle.events
                            CalendarFilter.RED_FOLDER -> bundle.events.filter { it.impact == NewsImpact.HIGH }
                            CalendarFilter.UPCOMING -> bundle.events.filter { it.timestampMillis >= now - 5 * 60_000L }
                        }

                        if (filteredEvents.isEmpty()) {
                            Text(
                                text = if (bundle.events.isEmpty()) {
                                    "No economic calendar events returned yet. Check network connectivity or tap refresh."
                                } else {
                                    "No events match '${selectedFilter.label}'."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        } else {
                            filteredEvents.forEach { ev ->
                                EconomicEventCard(ev, now)
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }

            // 3. LIVE FINNHUB FOREX HEADLINES
            val forexNews = (newsFeedState as? UiState.Success)?.data?.forexNews.orEmpty()
            Spacer(Modifier.height(14.dp))
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Newspaper,
                            contentDescription = null,
                            tint = CyanSignal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Finnhub Live Forex News",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    if (forexNews.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(BullishEmeraldDim)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${forexNews.size} LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = BullishEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (forexNews.isEmpty()) {
                    Text(
                        text = "Configure FINNHUB_API_KEY in AI Studio Secrets to stream live Reuters, MarketWatch & Bloomberg forex market headlines.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    forexNews.forEach { article ->
                        ForexNewsArticleCard(
                            article = article,
                            onClick = {
                                if (article.url.startsWith("http")) {
                                    try {
                                        uriHandler.openUri(article.url)
                                    } catch (_: Exception) {
                                        viewModel.notifyToast("Unable to open article URL")
                                    }
                                }
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

            LegalDisclaimerFooter()
        }
    }
}

@Composable
private fun SentimentMeterRow(sentiment: CurrencySentiment) {
    val (color, label) = when (sentiment.strength) {
        CurrencyStrength.STRONG -> BullishEmerald to "STRONG"
        CurrencyStrength.NEUTRAL -> GoldAccent to "NEUTRAL"
        CurrencyStrength.WEAK -> BearishCrimson to "WEAK"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = sentiment.currency,
                style = MaterialTheme.typography.titleSmall,
                color = if (sentiment.currency == "GOLD") GoldAccent else TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "$label (${sentiment.score}/100)",
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { sentiment.score / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = SurfaceHigher
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = sentiment.summary,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )
    }
}

@Composable
private fun EconomicEventCard(event: EconomicEvent, nowMillis: Long) {
    val isHigh = event.impact == NewsImpact.HIGH
    val isMedium = event.impact == NewsImpact.MEDIUM
    val badgeBg = when {
        isHigh -> BearishCrimsonDim
        isMedium -> GoldAccentDim
        else -> SurfaceHigher
    }
    val badgeFg = when {
        isHigh -> BearishCrimson
        isMedium -> GoldAccent
        else -> TextMuted
    }
    val impactLabel = when {
        isHigh -> "RED FOLDER"
        isMedium -> "MEDIUM"
        else -> "LOW"
    }

    val diffMins = (event.timestampMillis - nowMillis) / 60_000L
    val isImminent = isHigh && diffMins in -5L..30L
    val countdownText = when {
        diffMins >= 1440L -> "in ${diffMins / 1440L}d ${(diffMins % 1440L) / 60L}h"
        diffMins >= 60L -> "in ${diffMins / 60L}h ${diffMins % 60L}m"
        diffMins > 0L -> "in ${diffMins}m"
        diffMins in -5L..0L -> "LIVE NOW"
        diffMins > -60L -> "${-diffMins}m ago"
        else -> "${-diffMins / 60L}h ago"
    }
    val exactTime = SimpleDateFormat("EEE MMM d • HH:mm", Locale.getDefault())
        .format(Date(event.timestampMillis))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(
                1.dp,
                if (isImminent) BearishCrimson.copy(alpha = 0.65f) else BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${event.currency} • $impactLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = countdownText,
                    style = MaterialTheme.typography.labelMedium,
                    color = when {
                        isImminent -> BearishCrimson
                        diffMins >= 0L -> CyanSignal
                        else -> TextMuted
                    },
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = exactTime,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = event.title,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary
        )
        Spacer(Modifier.height(4.dp))
        val actualText = if (event.actual != "--") "Actual: ${event.actual}   •   " else ""
        Text(
            text = "${actualText}Forecast: ${event.forecast}   •   Prev: ${event.previous}",
            style = MaterialTheme.typography.labelSmall,
            color = if (event.actual != "--") BullishEmerald else GoldAccent,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = event.aiBrief,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )
    }
}

@Composable
private fun ForexNewsArticleCard(
    article: NewsArticle,
    onClick: () -> Unit
) {
    val minsAgo = ((System.currentTimeMillis() - article.timestampMillis) / 60_000L).coerceAtLeast(0L)
    val timeLabel = when {
        minsAgo >= 1440L -> "${minsAgo / 1440L}d ago"
        minsAgo >= 60L -> "${minsAgo / 60L}h ago"
        else -> "${minsAgo}m ago"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgPrimary)
            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${article.source.uppercase()} • $timeLabel",
                style = MaterialTheme.typography.labelSmall,
                color = CyanSignal,
                fontWeight = FontWeight.Bold
            )
            if (article.url.startsWith("http")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open news article",
                    tint = TextMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = article.headline,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (article.summary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = article.summary,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
