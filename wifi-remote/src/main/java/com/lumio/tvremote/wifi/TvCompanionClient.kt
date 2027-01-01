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

    data class AppCheckResult(
        val packageName: String,
        val installed: Boolean,
        val enabled: Boolean,
        val launchable: Boolean,
    )

    data class AppLaunchResult(
        val packageName: String,
        val installed: Boolean,
        val launched: Boolean,
        val message: String,
    )

    fun isValidPackageName(pkg: String): Boolean =
        Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$").matches(pkg.trim())

    /**
     * Queries the Lumio TV Display companion running on the TV itself using official
     * Android PackageManager APIs (never invents activities or queries the phone).
     */
    suspend fun checkAppInstalled(
        host: String,
        packageName: String,
        port: Int = DEFAULT_PORT,
        wifiNetwork: Network? = null,
    ): Result<AppCheckResult> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val cleanPkg = packageName.trim()
        if (cleanHost.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No TV address available."))
        }
        if (!isValidPackageName(cleanPkg)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid package identifier: $cleanPkg"))
        }
        var conn: HttpURLConnection? = null
        try {
            val targetAddr = AndroidTvProtocolV2.resolvePreferredIpv4(cleanHost).hostAddress ?: cleanHost
            val encodedPkg = java.net.URLEncoder.encode(cleanPkg, Charsets.UTF_8.name())
            val url = URL("http://$targetAddr:$port/app/check?package=$encodedPkg")
            conn = ((wifiNetwork?.openConnection(url) ?: url.openConnection()) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1_800
                readTimeout = 2_000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("TV Companion returned HTTP $code"))
            }
            val json = JSONObject(body)
            Result.success(
                AppCheckResult(
                    packageName = json.optString("package", cleanPkg),
                    installed = json.optBoolean("installed", false),
                    enabled = json.optBoolean("enabled", false),
                    launchable = json.optBoolean("launchable", false),
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Asks the Lumio TV Display companion running on the TV to launch [packageName] directly
     * using official Android TV launch intents (Leanback launcher preferred, standard fallback).
     */
    suspend fun launchAppOnTv(
        host: String,
        packageName: String,
        port: Int = DEFAULT_PORT,
        wifiNetwork: Network? = null,
    ): Result<AppLaunchResult> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val cleanPkg = packageName.trim()
        if (cleanHost.isBlank()) {
            return@withContext Result.failure(IllegalStateException("No TV address available."))
        }
        if (!isValidPackageName(cleanPkg)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid package identifier: $cleanPkg"))
        }
        var conn: HttpURLConnection? = null
        try {
            val targetAddr = AndroidTvProtocolV2.resolvePreferredIpv4(cleanHost).hostAddress ?: cleanHost
            val url = URL("http://$targetAddr:$port/app/launch")
            conn = ((wifiNetwork?.openConnection(url) ?: url.openConnection()) as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val payload = JSONObject().put("package", cleanPkg).toString()
            conn.outputStream.use { os ->
                os.write(payload.toByteArray(Charsets.UTF_8))
                os.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrElse { JSONObject() }
            if (code in 200..299 && json.optBoolean("launched", false)) {
                Result.success(
                    AppLaunchResult(
                        packageName = cleanPkg,
                        installed = json.optBoolean("installed", true),
                        launched = true,
                        message = json.optString("message", "Launched $cleanPkg on TV."),
                    ),
                )
            } else {
                val installed = json.optBoolean("installed", code != 404)
                val msg = json.optString("error", "TV Companion returned HTTP $code")
                Result.success(
                    AppLaunchResult(
                        packageName = cleanPkg,
                        installed = installed,
                        launched = false,
                        message = msg,
                    ),
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }
}
