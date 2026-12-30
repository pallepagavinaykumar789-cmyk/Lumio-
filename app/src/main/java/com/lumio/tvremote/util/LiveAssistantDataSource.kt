package com.lumio.tvremote.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.lumio.tvremote.wifi.VoiceAssistantRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AssistantResultItem(
    val title: String,
    val subtitle: String,
)

data class AssistantAnswer(
    val headline: String,
    val body: String,
    val spokenText: String,
    val source: String,
    val dateLabel: String,
    val items: List<AssistantResultItem> = emptyList(),
    val webSearchUrl: String? = null,
    val needsLocationPermission: Boolean = false,
    val isError: Boolean = false,
)

/**
 * Fetches real, current answers from free public endpoints (no API key required):
 * - Weather: Open-Meteo Geocoding & Forecast API
 * - News & Telugu Movies: Google News RSS (India edition, en-IN)
 * - General Knowledge: Wikipedia REST Summary + DuckDuckGo Instant Answer
 *
 * Never invents outdated or hardcoded facts. Always cites source and date.
 */
object LiveAssistantDataSource {

    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 7_000

    private fun todayLabel(): String {
        return SimpleDateFormat("EEE, dd MMM yyyy", Locale.ENGLISH).format(Date())
    }

    suspend fun fetchWeather(
        context: Context,
        city: String?,
        asksTomorrow: Boolean,
    ): AssistantAnswer = withContext(Dispatchers.IO) {
        try {
            val coords: Triple<Double, Double, String>? = if (!city.isNullOrBlank()) {
                geocodeCity(city)
            } else {
                getCoarseDeviceLocation(context)?.let { (lat, lon) ->
                    Triple(lat, lon, "Your Location")
                }
            }

            if (coords == null) {
                return@withContext if (city.isNullOrBlank()) {
                    val hasPerm = hasLocationPermission(context)
                    AssistantAnswer(
                        headline = "Which city?",
                        body = if (hasPerm) {
                            "Could not read your phone's location right now. Ask something like \"What is the temperature in Hyderabad?\""
                        } else {
                            "Allow location permission for local weather, or ask \"What is the weather in Hyderabad?\""
                        },
                        spokenText = if (hasPerm) {
                            "I could not read your location. Please say a city name, like weather in Hyderabad."
                        } else {
                            "Please allow location permission or say a city name, like weather in Hyderabad."
                        },
                        source = "Open-Meteo",
                        dateLabel = todayLabel(),
                        needsLocationPermission = !hasPerm,
                    )
                } else {
                    AssistantAnswer(
                        headline = "City not found",
                        body = "Could not find weather coordinates for \"$city\". Try another city name.",
                        spokenText = "I could not find weather data for $city.",
                        source = "Open-Meteo",
                        dateLabel = todayLabel(),
                        isError = true,
                    )
                }
            }

            val (lat, lon, displayCity) = coords
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code" +
                "&timezone=auto&forecast_days=2"

            val json = JSONObject(httpGet(url))
            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val dates = daily.getJSONArray("time")
            val maxArr = daily.getJSONArray("temperature_2m_max")
            val minArr = daily.getJSONArray("temperature_2m_min")
            val rainArr = daily.getJSONArray("precipitation_probability_max")
            val codeArr = daily.getJSONArray("weather_code")

            if (asksTomorrow && dates.length() > 1) {
                val maxT = maxArr.optDouble(1)
                val minT = minArr.optDouble(1)
                val rain = rainArr.optInt(1, 0)
                val desc = describeWmoCode(codeArr.optInt(1, 0))
                val tmrDate = dates.optString(1, "Tomorrow")
                val headline = "$displayCity tomorrow: $desc"
                val body = "High ${maxT.toInt()}°C / Low ${minT.toInt()}°C · Rain chance: $rain%"
                AssistantAnswer(
                    headline = headline,
                    body = body,
                    spokenText = "Tomorrow in $displayCity, expect $desc with a high of ${maxT.toInt()} degrees, low of ${minT.toInt()}, and a $rain percent chance of rain.",
                    source = "Open-Meteo",
                    dateLabel = tmrDate,
                )
            } else {
                val temp = current.optDouble("temperature_2m")
                val humidity = current.optInt("relative_humidity_2m", 0)
                val wind = current.optDouble("wind_speed_10m", 0.0)
                val desc = describeWmoCode(current.optInt("weather_code", 0))
                val maxT = maxArr.optDouble(0)
                val minT = minArr.optDouble(0)
                val rain = rainArr.optInt(0, 0)
                val headline = "$displayCity: ${temp.toInt()}°C · $desc"
                val body = "High ${maxT.toInt()}°C / Low ${minT.toInt()}°C · Rain chance $rain% · Humidity $humidity% · Wind ${wind.toInt()} km/h"
                AssistantAnswer(
                    headline = headline,
                    body = body,
                    spokenText = "It is currently ${temp.toInt()} degrees and $desc in $displayCity, with a $rain percent chance of rain today.",
                    source = "Open-Meteo",
                    dateLabel = todayLabel(),
                )
            }
        } catch (e: Exception) {
            offlineError("Open-Meteo", e)
        }
    }

    suspend fun fetchNews(topic: String? = null): AssistantAnswer = withContext(Dispatchers.IO) {
        try {
            val rssUrl = if (topic.isNullOrBlank()) {
                "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"
            } else {
                val encoded = URLEncoder.encode(topic.trim(), StandardCharsets.UTF_8.name())
                "https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"
            }
            val items = parseGoogleNewsRss(httpGet(rssUrl), limit = 5)
            if (items.isEmpty()) {
                return@withContext AssistantAnswer(
                    headline = "No headlines found",
                    body = "Google News returned no current items for your query.",
                    spokenText = "I could not find any current headlines for that.",
                    source = "Google News",
                    dateLabel = todayLabel(),
                    webSearchUrl = VoiceAssistantRouter.buildGoogleSearchUri(topic ?: "India news today"),
                )
            }
            val spoken = "Here is the top headline: ${items.first().title}"
            AssistantAnswer(
                headline = if (topic.isNullOrBlank()) "Latest News Headlines" else "News: $topic",
                body = "Showing ${items.size} live headlines.",
                spokenText = spoken,
                source = "Google News (India)",
                dateLabel = todayLabel(),
                items = items,
                webSearchUrl = VoiceAssistantRouter.buildGoogleSearchUri(topic ?: "India news today"),
            )
        } catch (e: Exception) {
            offlineError("Google News", e)
        }
    }

    suspend fun fetchMovieInfo(query: String): AssistantAnswer = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
            val rssUrl = "https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"
            val items = parseGoogleNewsRss(httpGet(rssUrl), limit = 5)
            val webUrl = VoiceAssistantRouter.buildGoogleSearchUri(query)

            if (items.isEmpty()) {
                return@withContext AssistantAnswer(
                    headline = "Movie Results",
                    body = "No live news entries matched \"$query\". Tap Open Google Search for full theater & cast listings.",
                    spokenText = "Tap Open Google Search to see the latest results for $query.",
                    source = "Google Search",
                    dateLabel = todayLabel(),
                    webSearchUrl = webUrl,
                )
            }
            AssistantAnswer(
                headline = "Latest Movie Info",
                body = "Live updates for \"$query\". Tap below for full theater showtimes.",
                spokenText = "Here is the latest update: ${items.first().title}",
                source = "Google News (India)",
                dateLabel = todayLabel(),
                items = items,
                webSearchUrl = webUrl,
            )
        } catch (e: Exception) {
            offlineError("Google News", e)
        }
    }

    suspend fun fetchGeneralKnowledge(query: String): AssistantAnswer = withContext(Dispatchers.IO) {
        val webUrl = VoiceAssistantRouter.buildGoogleSearchUri(query)
        try {
            // 1. Try DuckDuckGo Instant Answer first (fast factual summary)
            val ddgEncoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
            val ddgJson = JSONObject(
                httpGet("https://api.duckduckgo.com/?q=$ddgEncoded&format=json&no_html=1&skip_disambig=1"),
            )
            val abstractText = ddgJson.optString("AbstractText").trim()
            val abstractSource = ddgJson.optString("AbstractSource").ifBlank { "DuckDuckGo" }
            if (abstractText.isNotEmpty()) {
                val heading = ddgJson.optString("Heading").ifBlank { query }
                return@withContext AssistantAnswer(
                    headline = heading,
                    body = abstractText,
                    spokenText = abstractText.take(260),
                    source = abstractSource,
                    dateLabel = todayLabel(),
                    webSearchUrl = webUrl,
                )
            }

            // 2. Fallback to Wikipedia REST summary search
            val wikiSearchArr = org.json.JSONArray(
                httpGet("https://en.wikipedia.org/w/api.php?action=opensearch&search=$ddgEncoded&limit=1&format=json"),
            )
            val titles = wikiSearchArr.optJSONArray(1)
            if (titles != null && titles.length() > 0) {
                val title = titles.optString(0).trim()
                val titleEnc = URLEncoder.encode(title.replace(" ", "_"), StandardCharsets.UTF_8.name())
                val summaryJson = JSONObject(
                    httpGet("https://en.wikipedia.org/api/rest_v1/page/summary/$titleEnc"),
                )
                val extract = summaryJson.optString("extract").trim()
                if (extract.isNotEmpty()) {
                    return@withContext AssistantAnswer(
                        headline = title,
                        body = extract,
                        spokenText = extract.take(260),
                        source = "Wikipedia",
                        dateLabel = todayLabel(),
                        webSearchUrl = webUrl,
                    )
                }
            }

            // 3. Final live fallback: Google News headlines + Google Search button
            val newsItems = runCatching {
                parseGoogleNewsRss(
                    httpGet("https://news.google.com/rss/search?q=$ddgEncoded&hl=en-IN&gl=IN&ceid=IN:en"),
                    limit = 3,
                )
            }.getOrDefault(emptyList())

            AssistantAnswer(
                headline = query,
                body = if (newsItems.isNotEmpty()) {
                    "Related live results found. Tap Open Google Search for complete details."
                } else {
                    "No instant summary available. Tap Open Google Search for full live results."
                },
                spokenText = if (newsItems.isNotEmpty()) {
                    newsItems.first().title
                } else {
                    "I found no instant summary. Tap Open Google Search to view results for $query."
                },
                source = if (newsItems.isNotEmpty()) "Google News (India)" else "Google Search",
                dateLabel = todayLabel(),
                items = newsItems,
                webSearchUrl = webUrl,
            )
        } catch (e: Exception) {
            offlineError("Web Search", e)
        }
    }

    private fun geocodeCity(city: String): Triple<Double, Double, String>? {
        val enc = URLEncoder.encode(city.trim(), StandardCharsets.UTF_8.name())
        val json = JSONObject(
            httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1&language=en&format=json"),
        )
        val results = json.optJSONArray("results") ?: return null
        if (results.length() == 0) return null
        val first = results.getJSONObject(0)
        val lat = first.getDouble("latitude")
        val lon = first.getDouble("longitude")
        val name = first.optString("name", city)
        return Triple(lat, lon, name)
    }

    private fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    private fun getCoarseDeviceLocation(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            if (loc != null) return loc.latitude to loc.longitude
        }
        return null
    }

    private fun parseGoogleNewsRss(xml: String, limit: Int): List<AssistantResultItem> {
        val items = mutableListOf<AssistantResultItem>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var insideItem = false
        var title = ""
        var source = ""
        var pubDate = ""
        var currentTag = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && items.size < limit) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (currentTag == "item") {
                        insideItem = true
                        title = ""
                        source = ""
                        pubDate = ""
                    }
                }
                XmlPullParser.TEXT -> if (insideItem) {
                    val text = parser.text.orEmpty()
                    when (currentTag) {
                        "title" -> title += text
                        "source" -> source += text
                        "pubDate" -> pubDate += text
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "item" && insideItem) {
                        val cleanTitle = title.trim()
                        val cleanDate = pubDate.trim().take(16)
                        val meta = listOfNotNull(
                            source.trim().takeIf { it.isNotEmpty() },
                            cleanDate.takeIf { it.isNotEmpty() },
                        ).joinToString(" · ")
                        if (cleanTitle.isNotEmpty()) {
                            items.add(AssistantResultItem(title = cleanTitle, subtitle = meta))
                        }
                        insideItem = false
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return items
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "LumioTvRemote/0.9 (Android)")
            setRequestProperty("Accept", "application/json, application/xml, text/xml")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun offlineError(source: String, e: Exception): AssistantAnswer {
        return AssistantAnswer(
            headline = "Cannot reach live data",
            body = "No internet connection or service timed out (${e.message ?: "network error"}). Please check Wi-Fi/mobile data and retry.",
            spokenText = "I could not retrieve live information. Please check your internet connection.",
            source = source,
            dateLabel = todayLabel(),
            isError = true,
        )
    }

    private fun describeWmoCode(code: Int): String = when (code) {
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Mixed conditions"
    }
}
