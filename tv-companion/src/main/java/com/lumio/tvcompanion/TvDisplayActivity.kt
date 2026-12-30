package com.lumio.tvcompanion

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight Android TV Companion Display for Lumio Vision 9.
 * Listens on local Wi-Fi port 8787 for JSON payloads sent from the phone's
 * Lumio TV Remote Voice Assistant:
 * - GET /ping    -> 200 OK ("lumio-tv-companion")
 * - POST /display -> Displays large, 10-foot readable cards for Weather, News,
 *                    Telugu Movies, Cricket updates, and Web/Info summaries.
 */
class TvDisplayActivity : Activity() {

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newCachedThreadPool()

    private lateinit var badgeView: TextView
    private lateinit var queryView: TextView
    private lateinit var headlineView: TextView
    private lateinit var bodyView: TextView
    private lateinit var itemsContainer: LinearLayout
    private lateinit var footerView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(buildTvUi())
        startHttpServer()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopHttpServer()
        executor.shutdownNow()
    }

    private fun buildTvUi(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#090B0E"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(96, 68, 96, 68)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }

        badgeView = TextView(this).apply {
            text = "LUMIO ASSISTANT  •  WAITING ON PORT $PORT"
            setTextColor(Color.parseColor("#3B82F6"))
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 20)
        }

        queryView = TextView(this).apply {
            text = "Speak into your Lumio TV Remote phone app"
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 22f
            setPadding(0, 0, 0, 24)
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(52, 44, 52, 44)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111419"))
                cornerRadius = 36f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        headlineView = TextView(this).apply {
            text = "Ready for Voice Search"
            setTextColor(Color.WHITE)
            textSize = 44f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 18)
        }

        bodyView = TextView(this).apply {
            text = "Weather, latest Telugu movies, news headlines, cricket updates, and general answers from your phone will appear right here on your Lumio Vision 9."
            setTextColor(Color.parseColor("#E5E7EB"))
            textSize = 26f
            setLineSpacing(8f, 1.15f)
            setPadding(0, 0, 0, 24)
        }

        itemsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        footerView = TextView(this).apply {
            text = "Local Wi-Fi Display • Port $PORT"
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 18f
            gravity = Gravity.START
            setPadding(0, 28, 0, 0)
        }

        card.addView(headlineView)
        card.addView(bodyView)
        card.addView(itemsContainer)
        card.addView(footerView)

        root.addView(badgeView)
        root.addView(queryView)
        root.addView(card)
        scroll.addView(root)
        return scroll
    }

    private fun startHttpServer() {
        if (!running.compareAndSet(false, true)) return
        executor.execute {
            try {
                val ss = ServerSocket(PORT).apply { reuseAddress = true }
                serverSocket = ss
                while (running.get() && !ss.isClosed) {
                    val client = ss.accept()
                    executor.execute { handleClient(client) }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun stopHttpServer() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 4_000
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0).orEmpty()
            val path = parts.getOrNull(1).orEmpty()

            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            if (method == "GET" && path == "/ping") {
                sendResponse(s, 200, "lumio-tv-companion")
                return
            }

            if (method == "POST" && path == "/display") {
                val buf = CharArray(contentLength.coerceIn(0, 65536))
                var total = 0
                while (total < buf.size) {
                    val read = reader.read(buf, total, buf.size - total)
                    if (read <= 0) break
                    total += read
                }
                val rawBody = String(buf, 0, total)
                try {
                    val json = JSONObject(rawBody)
                    runOnUiThread { renderPayload(json) }
                    sendResponse(s, 200, """{"ok":true}""")
                } catch (e: Exception) {
                    sendResponse(s, 400, """{"ok":false,"error":"invalid json"}""")
                }
                return
            }

            sendResponse(s, 404, """{"ok":false}""")
        }
    }

    private fun renderPayload(json: JSONObject) {
        val category = json.optString("category", "INFO").uppercase()
        val query = json.optString("query", "")
        val headline = json.optString("headline", "Lumio Assistant")
        val body = json.optString("body", "")
        val source = json.optString("source", "")
        val dateLabel = json.optString("dateLabel", "")
        val items = json.optJSONArray("items") ?: JSONArray()

        val badgeColor = when (category) {
            "WEATHER" -> "#3B82F6"
            "NEWS" -> "#FF7A18"
            "MOVIES" -> "#FFB800"
            else -> "#10B981"
        }
        badgeView.text = "LUMIO ASSISTANT  •  $category"
        badgeView.setTextColor(Color.parseColor(badgeColor))
        queryView.text = if (query.isNotBlank()) "“$query”" else ""
        headlineView.text = headline
        bodyView.text = body

        itemsContainer.removeAllViews()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim()
            val subtitle = obj.optString("subtitle", "").trim()
            if (title.isEmpty()) continue

            val itemBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(28, 22, 28, 22)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1C2027"))
                    cornerRadius = 20f
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    bottomMargin = 16
                }
            }
            itemBox.addView(
                TextView(this).apply {
                    text = title
                    setTextColor(Color.WHITE)
                    textSize = 24f
                    typeface = Typeface.DEFAULT_BOLD
                },
            )
            if (subtitle.isNotBlank()) {
                itemBox.addView(
                    TextView(this).apply {
                        text = subtitle
                        setTextColor(Color.parseColor("#9CA3AF"))
                        textSize = 18f
                        setPadding(0, 6, 0, 0)
                    },
                )
            }
            itemsContainer.addView(itemBox)
        }

        val footerParts = listOfNotNull(
            source.takeIf { it.isNotBlank() }?.let { "Source: $it" },
            dateLabel.takeIf { it.isNotBlank() },
        )
        footerView.text = footerParts.joinToString("  •  ").ifBlank { "Lumio TV Companion" }
    }

    private fun sendResponse(socket: Socket, code: Int, body: String) {
        val statusText = if (code == 200) "OK" else "Error"
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $code $statusText\r\n" +
            "Content-Type: application/json; charset=UTF-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    companion object {
        const val PORT = 8787
    }
}
