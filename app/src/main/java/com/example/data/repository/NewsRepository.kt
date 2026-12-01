package com.example.data.repository

import android.util.Log
import android.util.Xml
import com.example.BuildConfig
import com.example.data.model.EconomicEvent
import com.example.data.model.NewsArticle
import com.example.data.model.NewsFeedBundle
import com.example.data.model.NewsImpact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class NewsRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val TAG = "NewsRepository"
        private const val PLACEHOLDER_KEY = "MY_FINNHUB_API_KEY"
        private const val FINNHUB_BASE_URL = "https://finnhub.io/api/v1"
        private const val ONE_DAY_MS = 86_400_000L

        private val CALENDAR_MIRROR_URLS = listOf(
            "https://nfs.faireconomy.media/ff_calendar_thisweek.json",
            "https://cdn-nfs.faireconomy.media/ff_calendar_thisweek.json",
            "https://nfs.faireconomy.media/ff_calendar_nextweek.json",
            "https://cdn-nfs.faireconomy.media/ff_calendar_nextweek.json"
        )

        private val PUBLIC_FOREX_RSS_FEEDS = listOf(
            "FXStreet" to "https://www.fxstreet.com/rss/news",
            "ForexLive" to "https://www.forexlive.com/feed/news",
            "Yahoo Finance" to "https://feeds.finance.yahoo.com/rss/2.0/headline?s=EURUSD=X,GBPUSD=X,USDJPY=X,AUDUSD=X,USDCAD=X,GC=F,SI=F&region=US&lang=en-US"
        )
    }

    private data class CalendarFetchOutcome(
        val events: List<EconomicEvent>,
        val httpStatus: Int? = null,
        val errorNote: String? = null
    )

    fun isFinnhubKeyConfigured(): Boolean {
        val key = BuildConfig.FINNHUB_API_KEY.trim()
        return key.isNotBlank() &&
            !key.equals(PLACEHOLDER_KEY, ignoreCase = true) &&
            !key.startsWith("YOUR_", ignoreCase = true)
    }

    suspend fun fetchRealEconomicData(): NewsFeedBundle = coroutineScope {
        val apiKey = BuildConfig.FINNHUB_API_KEY.trim()
        val keyConfigured = isFinnhubKeyConfigured()
        val now = System.currentTimeMillis()

        val finnhubCalDeferred = async {
            if (keyConfigured) fetchFinnhubEconomicCalendar(apiKey, now)
            else CalendarFetchOutcome(emptyList())
        }
        val finnhubNewsDeferred = async {
            if (keyConfigured) fetchFinnhubForexNews(apiKey) else emptyList()
        }
        val publicCalendarDeferred = async {
            fetchPublicWeeklyCalendars()
        }

        val finnhubCal = finnhubCalDeferred.await()
        val finnhubNews = finnhubNewsDeferred.await()
        val publicCalEvents = if (finnhubCal.events.isNotEmpty()) emptyList() else publicCalendarDeferred.await()

        val rssNews = if (finnhubNews.isNotEmpty()) {
            emptyList()
        } else {
            fetchPublicForexRssNews()
        }

        val finalEvents = if (finnhubCal.events.isNotEmpty()) finnhubCal.events else publicCalEvents
        val finalNews = if (finnhubNews.isNotEmpty()) finnhubNews else rssNews

        val calSourceName = when {
            finnhubCal.events.isNotEmpty() -> "Finnhub Calendar"
            publicCalEvents.isNotEmpty() -> "ForexFactory Live Calendar"
            else -> null
        }
        val newsSourceName = when {
            finnhubNews.isNotEmpty() -> "Finnhub Forex News"
            rssNews.isNotEmpty() -> "FXStreet / Yahoo Live RSS"
            else -> null
        }

        val sourceLabel = listOfNotNull(calSourceName, newsSourceName)
            .joinToString(" + ")
            .ifBlank { "Offline — Check Connection" }

        val statusNote = when {
            !keyConfigured && finalNews.isNotEmpty() ->
                "Streaming live public FX feeds ($sourceLabel). Optional: add FINNHUB_API_KEY in AI Studio Secrets for direct Finnhub tier data."
            !keyConfigured ->
                "Add FINNHUB_API_KEY in AI Studio Secrets for Finnhub Economic Calendar & Reuters/Forex headlines."
            finnhubCal.httpStatus == 401 ->
                "Finnhub returned HTTP 401 for FINNHUB_API_KEY; showing live public feeds instead."
            finnhubCal.httpStatus == 403 && publicCalEvents.isNotEmpty() ->
                "Finnhub /calendar/economic requires a higher Finnhub plan (HTTP 403); using live public Economic Calendar + Finnhub Forex News."
            else -> null
        }

        val sortedEvents = sortCalendarForTrader(finalEvents, now)

        NewsFeedBundle(
            events = sortedEvents,
            forexNews = finalNews,
            dataSourceLabel = sourceLabel,
            isFinnhubKeyConfigured = keyConfigured,
            finnhubStatusNote = statusNote,
            lastUpdatedMillis = now
        )
    }

    private suspend fun fetchFinnhubEconomicCalendar(
        apiKey: String,
        nowMillis: Long
    ): CalendarFetchOutcome = withContext(Dispatchers.IO) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val fromDate = fmt.format(Date(nowMillis - ONE_DAY_MS))
        val toDate = fmt.format(Date(nowMillis + 7L * ONE_DAY_MS))
        val url = "$FINNHUB_BASE_URL/calendar/economic?from=$fromDate&to=$toDate&token=$apiKey"

        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Finnhub calendar HTTP ${resp.code}")
                    return@withContext CalendarFetchOutcome(
                        events = emptyList(),
                        httpStatus = resp.code,
                        errorNote = "Finnhub calendar returned HTTP ${resp.code}."
                    )
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext CalendarFetchOutcome(emptyList())

                val root = JSONObject(body)
                val arr = root.optJSONArray("economicCalendar")
                    ?: return@withContext CalendarFetchOutcome(emptyList())

                val parsed = ArrayList<EconomicEvent>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("event", "").trim()
                    if (title.isEmpty()) continue

                    val currency = mapCountryToCurrency(obj.optString("country", ""))
                    if (currency !in MAJOR_CURRENCIES) continue

                    val impact = parseImpact(obj.optString("impact", ""))
                    val timestampMs = parseFinnhubUtcTime(obj.optString("time", "")) ?: continue
                    val unit = if (obj.isNull("unit")) "" else obj.optString("unit", "").trim()
                    val estimate = formatValueWithUnit(obj, "estimate", unit)
                    val previous = formatValueWithUnit(obj, "prev", unit)
                    val actual = formatValueWithUnit(obj, "actual", unit)

                    parsed.add(
                        EconomicEvent(
                            id = "fh_${currency}_${timestampMs}_${title.hashCode()}",
                            title = title,
                            currency = currency,
                            impact = impact,
                            timestampMillis = timestampMs,
                            forecast = estimate,
                            previous = previous,
                            actual = actual,
                            aiBrief = buildFactualBrief(currency, impact, estimate, previous, actual),
                            sourceName = "Finnhub"
                        )
                    )
                }
                CalendarFetchOutcome(events = parsed, httpStatus = resp.code)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Finnhub calendar fetch failed", e)
            CalendarFetchOutcome(emptyList(), errorNote = e.localizedMessage)
        }
    }

    private suspend fun fetchFinnhubForexNews(apiKey: String): List<NewsArticle> =
        withContext(Dispatchers.IO) {
            val url = "$FINNHUB_BASE_URL/news?category=forex&token=$apiKey"
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "Finnhub forex news HTTP ${resp.code}")
                        return@withContext emptyList()
                    }
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank() || !body.trimStart().startsWith("[")) {
                        return@withContext emptyList()
                    }
                    val arr = JSONArray(body)
                    val list = ArrayList<NewsArticle>(minOf(arr.length(), 20))
                    for (i in 0 until minOf(arr.length(), 20)) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val headline = obj.optString("headline", "").trim()
                        if (headline.isEmpty()) continue
                        val dtSec = obj.optLong("datetime", 0L)
                        list.add(
                            NewsArticle(
                                id = obj.optLong("id", i.toLong()),
                                headline = headline,
                                source = obj.optString("source", "Finnhub").ifBlank { "Finnhub" },
                                summary = obj.optString("summary", "").trim(),
                                url = obj.optString("url", "").trim(),
                                timestampMillis = if (dtSec > 0L) dtSec * 1000L else System.currentTimeMillis(),
                                category = obj.optString("category", "forex"),
                                related = obj.optString("related", "")
                            )
                        )
                    }
                    list
                }
            } catch (e: Exception) {
                Log.e(TAG, "Finnhub forex news fetch failed", e)
                emptyList()
            }
        }

    private suspend fun fetchPublicWeeklyCalendars(): List<EconomicEvent> =
        withContext(Dispatchers.IO) {
            val dedup = LinkedHashMap<String, EconomicEvent>()
            // Try this week & next week JSON mirrors
            val thisWeekUrls = CALENDAR_MIRROR_URLS.take(2)
            val nextWeekUrls = CALENDAR_MIRROR_URLS.drop(2)

            for (url in thisWeekUrls) {
                val items = fetchSingleCalendarJson(url)
                if (items.isNotEmpty()) {
                    items.forEach { dedup[it.id] = it }
                    break
                }
            }
            for (url in nextWeekUrls) {
                val items = fetchSingleCalendarJson(url)
                if (items.isNotEmpty()) {
                    items.forEach { dedup[it.id] = it }
                    break
                }
            }
            dedup.values.toList()
        }

    private fun fetchSingleCalendarJson(url: String): List<EconomicEvent> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank() || !body.trimStart().startsWith("[")) return emptyList()

                val arr = JSONArray(body)
                val parsed = ArrayList<EconomicEvent>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    val impactRaw = obj.optString("impact", "").trim()
                    if (title.isEmpty() || impactRaw.equals("Holiday", ignoreCase = true)) continue

                    val currency = mapCountryToCurrency(obj.optString("country", ""))
                    if (currency !in MAJOR_CURRENCIES) continue

                    val impact = parseImpact(impactRaw)
                    val ts = parseIso8601Timestamp(obj.optString("date", "")) ?: continue
                    val forecast = obj.optString("forecast", "").trim().ifBlank { "--" }
                    val previous = obj.optString("previous", "").trim().ifBlank { "--" }
                    val actual = obj.optString("actual", "").trim().ifBlank { "--" }

                    parsed.add(
                        EconomicEvent(
                            id = "ff_${currency}_${ts}_${title.hashCode()}",
                            title = title,
                            currency = currency,
                            impact = impact,
                            timestampMillis = ts,
                            forecast = forecast,
                            previous = previous,
                            actual = actual,
                            aiBrief = buildFactualBrief(currency, impact, forecast, previous, actual),
                            sourceName = "ForexFactory"
                        )
                    )
                }
                parsed
            }
        } catch (e: Exception) {
            Log.w(TAG, "Calendar fetch failed for $url", e)
            emptyList()
        }
    }

    private suspend fun fetchPublicForexRssNews(): List<NewsArticle> = coroutineScope {
        val allArticles = mutableListOf<NewsArticle>()
        val jobs = PUBLIC_FOREX_RSS_FEEDS.map { (sourceName, url) ->
            async(Dispatchers.IO) {
                fetchRssFeed(sourceName, url)
            }
        }
        jobs.forEach { deferred ->
            allArticles.addAll(deferred.await())
        }
        allArticles
            .distinctBy { it.headline.lowercase(Locale.US) }
            .sortedByDescending { it.timestampMillis }
            .take(20)
    }

    private fun fetchRssFeed(sourceName: String, url: String): List<NewsArticle> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .header("Accept", "application/rss+xml, application/xml, text/xml")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val xml = resp.body?.string().orEmpty()
                if (xml.isBlank()) return emptyList()
                parseRssItems(sourceName, xml)
            }
        } catch (e: Exception) {
            Log.w(TAG, "RSS feed failed for $sourceName", e)
            emptyList()
        }
    }

    private fun parseRssItems(sourceName: String, xml: String): List<NewsArticle> {
        val articles = mutableListOf<NewsArticle>()
        try {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(StringReader(xml))
            }
            var eventType = parser.eventType
            var insideItem = false
            var title = ""
            var link = ""
            var description = ""
            var pubDate = ""

            while (eventType != XmlPullParser.END_DOCUMENT && articles.size < 10) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.lowercase(Locale.US)
                        if (tag == "item" || tag == "entry") {
                            insideItem = true
                            title = ""
                            link = ""
                            description = ""
                            pubDate = ""
                        } else if (insideItem) {
                            when (tag) {
                                "title" -> title = parser.nextText().trim()
                                "link" -> {
                                    val href = parser.getAttributeValue(null, "href")
                                    link = href?.trim() ?: parser.nextText().trim()
                                }
                                "description", "summary" -> description = stripHtml(parser.nextText())
                                "pubdate", "published", "updated" -> pubDate = parser.nextText().trim()
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.lowercase(Locale.US)
                        if ((tag == "item" || tag == "entry") && insideItem) {
                            insideItem = false
                            if (title.isNotBlank()) {
                                val ts = parseRssDate(pubDate) ?: System.currentTimeMillis()
                                articles.add(
                                    NewsArticle(
                                        id = (sourceName + title).hashCode().toLong(),
                                        headline = stripHtml(title),
                                        source = sourceName,
                                        summary = description.take(220),
                                        url = link,
                                        timestampMillis = ts,
                                        category = "forex"
                                    )
                                )
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            Log.w(TAG, "RSS parse error for $sourceName", e)
        }
        return articles
    }

    private fun stripHtml(raw: String): String =
        raw.replace(Regex("<[^>]*>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun parseRssDate(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                val parsed = sdf.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Next pattern
            }
        }
        return null
    }

    private fun sortCalendarForTrader(events: List<EconomicEvent>, nowMillis: Long): List<EconomicEvent> {
        val recentCutoff = nowMillis - 2L * 3600_000L
        val upcomingAndLive = events
            .filter { it.timestampMillis >= recentCutoff }
            .sortedBy { it.timestampMillis }
        val earlier = events
            .filter { it.timestampMillis < recentCutoff }
            .sortedByDescending { it.timestampMillis }
            .take(8)
        return (upcomingAndLive + earlier).take(40)
    }

    private fun mapCountryToCurrency(rawCountry: String): String {
        val c = rawCountry.trim().uppercase(Locale.US)
        return when (c) {
            "US", "USA", "USD", "UNITED STATES" -> "USD"
            "EU", "EMU", "EA", "EZ", "EUR", "DE", "FR", "IT", "ES", "EUROZONE" -> "EUR"
            "GB", "UK", "GBR", "GBP", "UNITED KINGDOM" -> "GBP"
            "JP", "JPN", "JPY", "JAPAN" -> "JPY"
            "AU", "AUS", "AUD", "AUSTRALIA" -> "AUD"
            "CA", "CAN", "CAD", "CANADA" -> "CAD"
            "CH", "CHE", "CHF", "SWITZERLAND" -> "CHF"
            "NZ", "NZL", "NZD", "NEW ZEALAND" -> "NZD"
            "CN", "CHN", "CNY", "CHINA" -> "CNY"
            else -> c.take(3)
        }
    }

    private fun parseImpact(rawImpact: String): NewsImpact {
        val v = rawImpact.trim().lowercase(Locale.US)
        return when {
            v == "high" || v == "3" || v.contains("high") -> NewsImpact.HIGH
            v == "medium" || v == "2" || v.contains("med") -> NewsImpact.MEDIUM
            else -> NewsImpact.LOW
        }
    }

    private fun formatValueWithUnit(obj: JSONObject, key: String, unit: String): String {
        if (!obj.has(key) || obj.isNull(key)) return "--"
        val raw = obj.opt(key) ?: return "--"
        val str = when (raw) {
            is Number -> {
                val d = raw.toDouble()
                if (d.isNaN()) return "--"
                if (d % 1.0 == 0.0) d.toLong().toString() else "%.2f".format(Locale.US, d).trimEnd('0').trimEnd('.')
            }
            else -> raw.toString().trim()
        }
        if (str.isBlank() || str.equals("null", ignoreCase = true) || str.equals("NaN", ignoreCase = true)) {
            return "--"
        }
        return if (unit.isNotBlank() && !str.endsWith(unit)) "$str$unit" else str
    }

    private fun buildFactualBrief(
        currency: String,
        impact: NewsImpact,
        forecast: String,
        previous: String,
        actual: String
    ): String {
        val pairHint = when (currency) {
            "USD" -> "USD majors, Gold (XAUUSD), Silver (XAGUSD) & US indices"
            "EUR" -> "EURUSD, EURJPY, EURGBP & EURAUD"
            "GBP" -> "GBPUSD, GBPJPY, EURGBP & GBPAUD"
            "JPY" -> "USDJPY, GBPJPY, EURJPY, AUDJPY & NZDJPY"
            "AUD" -> "AUDUSD, AUDJPY, EURAUD & GBPAUD"
            "CAD" -> "USDCAD"
            "CHF" -> "USDCHF"
            "NZD" -> "NZDUSD & NZDJPY"
            else -> "$currency pairs"
        }
        return if (actual != "--") {
            "Released Actual: $actual vs Forecast $forecast (Prev $previous) — drives $pairHint."
        } else {
            if (impact == NewsImpact.HIGH) {
                "Red-folder volatility & spread widening risk on $pairHint."
            } else {
                "Scheduled $currency macro release affecting $pairHint."
            }
        }
    }

    private fun parseFinnhubUtcTime(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        val patterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = sdf.parse(cleaned)
                if (date != null) return date.time
            } catch (_: Exception) {
                // Try next format
            }
        }
        return parseIso8601Timestamp(cleaned)
    }

    private fun parseIso8601Timestamp(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    if (pattern.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = sdf.parse(cleaned)
                if (date != null) return date.time
            } catch (_: Exception) {
                // Try next pattern
            }
        }
        return null
    }

    private val MAJOR_CURRENCIES = setOf("USD", "EUR", "GBP", "JPY", "AUD", "CAD", "CHF", "NZD", "CNY")
}
