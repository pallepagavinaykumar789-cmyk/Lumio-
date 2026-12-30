package com.lumio.tvremote.wifi

import android.net.Network
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Local Wi-Fi HTTP client for pushing rich Voice Assistant display cards
 * (weather, news, Telugu movies, cricket updates, general knowledge)
 * directly to the **Lumio TV Companion** app running on the Lumio Vision 9 TV.
 *
 * Uses the active Wi-Fi Network when available and respects a 3s timeout so
 * the phone never hangs if the companion app is not installed or not running.
 */
object TvCompanionClient {

    const val DEFAULT_PORT = 8787
    private const val CONNECT_TIMEOUT_MS = 2_500
    private const val READ_TIMEOUT_MS = 3_000

    data class DisplayItem(
        val title: String,
        val subtitle: String,
    )

    data class DisplayPayload(
        val category: String, // "WEATHER", "NEWS", "MOVIES", "INFO"
        val query: String,
        val headline: String,
        val body: String,
        val source: String,
        val dateLabel: String,
        val items: List<DisplayItem> = emptyList(),
    )

    suspend fun ping(
        host: String,
        port: Int = DEFAULT_PORT,
        wifiNetwork: Network? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val clean = host.trim()
        if (clean.isBlank()) return@withContext false
        var conn: HttpURLConnection? = null
        try {
            val targetAddr = AndroidTvProtocolV2.resolvePreferredIpv4(clean).hostAddress ?: clean
            val url = URL("http://$targetAddr:$port/ping")
            conn = ((wifiNetwork?.openConnection(url) ?: url.openConnection()) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1_500
                readTimeout = 1_500
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun sendDisplay(
        host: String,
        payload: DisplayPayload,
        port: Int = DEFAULT_PORT,
        token: String? = null,
        wifiNetwork: Network? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val clean = host.trim()
        if (clean.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No TV address available."))
        }
        var conn: HttpURLConnection? = null
        try {
            val targetAddr = AndroidTvProtocolV2.resolvePreferredIpv4(clean).hostAddress ?: clean
            val url = URL("http://$targetAddr:$port/display")
            conn = ((wifiNetwork?.openConnection(url) ?: url.openConnection()) as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (!token.isNullOrBlank()) {
                    setRequestProperty("X-Lumio-Token", token)
                }
            }

            val json = JSONObject().apply {
                put("category", payload.category)
                put("query", payload.query)
                put("headline", payload.headline)
                put("body", payload.body)
                put("source", payload.source)
                put("dateLabel", payload.dateLabel)
                put(
                    "items",
                    JSONArray().apply {
                        payload.items.forEach { item ->
                            put(
                                JSONObject()
                                    .put("title", item.title)
                                    .put("subtitle", item.subtitle),
                            )
                        }
                    },
                )
            }

            conn.outputStream.use { os ->
                os.write(json.toString().toByteArray(Charsets.UTF_8))
                os.flush()
            }

            val code = conn.responseCode
            if (code in 200..299) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("TV Companion returned HTTP $code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }
}
