package com.lumio.tvremote.vm

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumio.tvremote.core.CommandGuard
import com.lumio.tvremote.core.ConnectionManager
import com.lumio.tvremote.core.DeviceTestCase
import com.lumio.tvremote.core.DiagnosticSeverity
import com.lumio.tvremote.core.HealthIndicator
import com.lumio.tvremote.core.HealthMonitor
import com.lumio.tvremote.core.RemoteAction
import com.lumio.tvremote.core.TestResultStatus
import com.lumio.tvremote.wifi.DiscoveredTv
import com.lumio.tvremote.wifi.PairingState
import com.lumio.tvremote.wifi.TvEndpointProbe
import com.lumio.tvremote.wifi.TvKeyCode
import com.lumio.tvremote.wifi.WifiRemoteController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LumioRemoteViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    val wifiController = WifiRemoteController(context)
    val connectionManager = ConnectionManager(context)
    val healthMonitor = HealthMonitor()
    private val commandGuard = CommandGuard()

    private val prefs = context.getSharedPreferences("lumio_app_prefs", Context.MODE_PRIVATE)
    private val _tldrPackageName = MutableStateFlow(prefs.getString("tldr_package_name", "").orEmpty())
    val tldrPackageName: StateFlow<String> = _tldrPackageName.asStateFlow()

    private val _voiceListening = MutableStateFlow(false)
    val voiceListening: StateFlow<Boolean> = _voiceListening.asStateFlow()

    private val _isReconnecting = MutableStateFlow(false)
    val isReconnecting: StateFlow<Boolean> = _isReconnecting.asStateFlow()

    private val _remoteFeedback = MutableStateFlow(
        if (wifiController.hasSavedPairing()) "Reconnecting…" else "Connect your Lumio Vision 9 on the Wi-Fi tab to get started.",
    )
    val remoteFeedback: StateFlow<String> = _remoteFeedback.asStateFlow()

    private val _wifiFeedback = MutableStateFlow<String?>(null)
    val wifiFeedback: StateFlow<String?> = _wifiFeedback.asStateFlow()

    private val _testCases = MutableStateFlow(initialTestCases())
    val testCases: StateFlow<List<DeviceTestCase>> = _testCases.asStateFlow()

    val discoveredTvs: StateFlow<List<DiscoveredTv>> = wifiController.discoveryManager.devices
    val isDiscovering: StateFlow<Boolean> = wifiController.discoveryManager.isDiscovering
    val discoveryError: StateFlow<String?> = wifiController.discoveryManager.lastError
    val pairingState: StateFlow<PairingState> = wifiController.pairingState
    val lastProbe: StateFlow<TvEndpointProbe?> = wifiController.lastProbe
    val controlConnected: StateFlow<Boolean> = wifiController.controlConnected
    val pairedHost: StateFlow<String> = wifiController.pairedHost
    val lastProtocolEvent: StateFlow<String?> = wifiController.lastProtocolEvent

    private var reconnectJob: Job? = null
    private var isAppInForeground: Boolean = true

    init {
        wifiController.setDisconnectListener { reason ->
            healthMonitor.addLog(
                DiagnosticSeverity.WARN,
                "Wi-Fi Control",
                "Connection dropped: $reason",
                "Kept saved pairing; will reconnect quietly",
            )
            healthMonitor.updateTvConnectionHealth(HealthIndicator.YELLOW, "Reconnecting…")
            _remoteFeedback.value = "Reconnecting…"
            if (isAppInForeground && wifiController.hasSavedPairing()) {
                scheduleQuietReconnect()
            }
        }
        refreshNetworkStatus()
        if (wifiController.hasSavedPairing()) {
            scheduleQuietReconnect()
        }
    }

    fun hasSavedPairing(): Boolean = wifiController.hasSavedPairing()

    /**
     * Called when the phone screen unlocks or the app returns to the foreground (ON_RESUME).
     * Never opens pairing screens or wipes credentials — quietly reconnects with backoff.
     */
    fun onAppResumed() {
        isAppInForeground = true
        refreshNetworkStatus()
        if (wifiController.hasSavedPairing() && !controlConnected.value) {
            scheduleQuietReconnect()
        }
    }

    fun onAppPaused() {
        isAppInForeground = false
        reconnectJob?.cancel()
        reconnectJob = null
        _isReconnecting.value = false
    }

    fun refreshNetworkStatus() {
        val wifiConnected = wifiController.isWifiConnected()
        healthMonitor.updateWifiHealth(
            status = if (wifiConnected) HealthIndicator.GREEN else HealthIndicator.RED,
            detail = if (wifiConnected) "Wi-Fi transport active" else "Not connected to Wi-Fi",
        )
        connectionManager.updateWifiAvailability(wifiConnected)

        when {
            controlConnected.value -> {
                healthMonitor.updateTvConnectionHealth(HealthIndicator.GREEN, "Connected to ${pairedHost.value}:6466")
            }
            wifiController.hasSavedPairing() -> {
                healthMonitor.updateTvConnectionHealth(HealthIndicator.YELLOW, "Reconnecting… (${pairedHost.value})")
            }
            else -> {
                healthMonitor.updateTvConnectionHealth(HealthIndicator.GREY, "Not paired yet")
            }
        }
    }

    /**
     * Single cancellable quiet reconnect loop with exponential backoff (1s -> 2s -> 4s -> 8s -> 12s).
     * Logs errors cleanly, never crashes, never spams pairing screens.
     */
    fun scheduleQuietReconnect() {
        if (!wifiController.hasSavedPairing() || controlConnected.value) return
        if (reconnectJob?.isActive == true) return

        reconnectJob = viewModelScope.launch {
            _isReconnecting.value = true
            _remoteFeedback.value = "Reconnecting…"
            healthMonitor.updateTvConnectionHealth(HealthIndicator.YELLOW, "Reconnecting…")

            val delaysMs = listOf(0L, 1_000L, 2_000L, 4_000L, 8_000L, 12_000L)
            for ((index, waitMs) in delaysMs.withIndex()) {
                if (!isAppInForeground || controlConnected.value || !wifiController.hasSavedPairing()) break
                if (waitMs > 0L) delay(waitMs)

                if (!wifiController.isWifiConnected()) {
                    healthMonitor.updateWifiHealth(HealthIndicator.RED, "Waiting for Wi-Fi…")
                    _remoteFeedback.value = "Reconnecting… (waiting for Wi-Fi)"
                    continue
                }

                healthMonitor.recordRecoveryAttempt()
                val host = wifiController.getSavedPairedHost()
                val result = try {
                    wifiController.connectControl(host)
                } catch (e: Exception) {
                    Result.failure(e)
                }

                if (result.isSuccess) {
                    _isReconnecting.value = false
                    _remoteFeedback.value = "Connected to $host"
                    _wifiFeedback.value = "Connected to $host:6466 — remote commands active."
                    healthMonitor.updateTvConnectionHealth(HealthIndicator.GREEN, "Connected to $host:6466")
                    healthMonitor.addLog(
                        DiagnosticSeverity.INFO,
                        "AutoReconnect",
                        "Reconnected silently on attempt ${index + 1}",
                        "Restored control session without re-pairing",
                    )
                    return@launch
                }

                val errMsg = result.exceptionOrNull()?.message ?: "Unable to reach TV"
                healthMonitor.addLog(
                    DiagnosticSeverity.WARN,
                    "AutoReconnect",
                    "Attempt ${index + 1}/${delaysMs.size} failed: $errMsg",
                    "Keeping saved pairing; retrying quietly",
                )
            }

            _isReconnecting.value = false
            if (!controlConnected.value) {
                _remoteFeedback.value = "Could not reach TV — tap status to retry."
                healthMonitor.updateTvConnectionHealth(HealthIndicator.RED, "Offline — saved pairing kept")
            }
        }
    }

    fun handleRemoteAction(action: RemoteAction) {
        when (val decision = commandGuard.evaluate(action)) {
            is CommandGuard.GuardDecision.Suppress -> {
                _remoteFeedback.value = decision.reason
                healthMonitor.addLog(DiagnosticSeverity.WARN, "CommandGuard", decision.reason, "Suppressed duplicate")
                return
            }
            CommandGuard.GuardDecision.Allow -> Unit
        }

        if (!controlConnected.value) {
            if (wifiController.hasSavedPairing()) {
                _remoteFeedback.value = "Reconnecting…"
                scheduleQuietReconnect()
            } else {
                _remoteFeedback.value = "Not paired yet. Open Wi-Fi tab once to pair with Lumio Vision 9."
            }
            return
        }

        when (action) {
            RemoteAction.SHORTCUT_NETFLIX -> launchWifiAppLink("https://www.netflix.com/title", "Netflix")
            RemoteAction.SHORTCUT_YOUTUBE -> launchWifiAppLink("https://www.youtube.com", "YouTube")
            RemoteAction.SHORTCUT_TLDR -> {
                val pkg = _tldrPackageName.value.trim()
                if (pkg.isEmpty()) {
                    _remoteFeedback.value = "TLDR package not set yet. Tap the edit icon on TLDR to configure it."
                } else {
                    val link = if (pkg.contains("://")) pkg else "market://launch?id=$pkg"
                    launchWifiAppLink(link, "TLDR ($pkg)")
                }
            }
            RemoteAction.VOICE_SEARCH -> sendWifiKey(action, TvKeyCode.SEARCH)
            else -> {
                val key = mapActionToTvKey(action)
                if (key != null) {
                    sendWifiKey(action, key)
                } else {
                    _remoteFeedback.value = "${action.label} has no mapped Android TV key code."
                }
            }
        }
    }

    private fun sendWifiKey(action: RemoteAction, keyCode: TvKeyCode) {
        viewModelScope.launch {
            val result = try {
                wifiController.sendKey(keyCode)
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess {
                _remoteFeedback.value = "Sent ${action.label}"
                healthMonitor.recordSuccessfulCommand("Wi-Fi: ${action.label}")
            }.onFailure { err ->
                val msg = "Failed to send ${action.label}: ${err.message ?: "Socket error"}"
                _remoteFeedback.value = "Reconnecting…"
                healthMonitor.recordCommandFailure("Wi-Fi V2", msg)
                if (wifiController.hasSavedPairing()) {
                    scheduleQuietReconnect()
                }
            }
        }
    }

    private fun launchWifiAppLink(link: String, label: String) {
        viewModelScope.launch {
            val result = try {
                wifiController.launchAppLink(link)
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess {
                _remoteFeedback.value = "Launched $label"
                healthMonitor.recordSuccessfulCommand("App Link: $label")
            }.onFailure { err ->
                val msg = "Failed to launch $label: ${err.message ?: "Socket error"}"
                _remoteFeedback.value = msg
                healthMonitor.recordCommandFailure("Wi-Fi V2", msg)
            }
        }
    }

    private fun mapActionToTvKey(action: RemoteAction): TvKeyCode? = when (action) {
        RemoteAction.POWER -> TvKeyCode.POWER
        RemoteAction.UP -> TvKeyCode.DPAD_UP
        RemoteAction.DOWN -> TvKeyCode.DPAD_DOWN
        RemoteAction.LEFT -> TvKeyCode.DPAD_LEFT
        RemoteAction.RIGHT -> TvKeyCode.DPAD_RIGHT
        RemoteAction.OK -> TvKeyCode.DPAD_CENTER
        RemoteAction.BACK -> TvKeyCode.BACK
        RemoteAction.HOME -> TvKeyCode.HOME
        RemoteAction.SETTINGS -> TvKeyCode.SETTINGS
        RemoteAction.MENU -> TvKeyCode.MENU
        RemoteAction.VOLUME_UP -> TvKeyCode.VOLUME_UP
        RemoteAction.VOLUME_DOWN -> TvKeyCode.VOLUME_DOWN
        RemoteAction.MUTE -> TvKeyCode.VOLUME_MUTE
        RemoteAction.CHANNEL_UP -> TvKeyCode.CHANNEL_UP
        RemoteAction.CHANNEL_DOWN -> TvKeyCode.CHANNEL_DOWN
        RemoteAction.INPUT -> TvKeyCode.TV_INPUT
        RemoteAction.PLAY_PAUSE -> TvKeyCode.MEDIA_PLAY_PAUSE
        RemoteAction.STOP -> TvKeyCode.MEDIA_STOP
        RemoteAction.REWIND -> TvKeyCode.MEDIA_REWIND
        RemoteAction.FAST_FORWARD -> TvKeyCode.MEDIA_FAST_FORWARD
        RemoteAction.DIGIT_0 -> TvKeyCode.KEY_0
        RemoteAction.DIGIT_1 -> TvKeyCode.KEY_1
        RemoteAction.DIGIT_2 -> TvKeyCode.KEY_2
        RemoteAction.DIGIT_3 -> TvKeyCode.KEY_3
        RemoteAction.DIGIT_4 -> TvKeyCode.KEY_4
        RemoteAction.DIGIT_5 -> TvKeyCode.KEY_5
        RemoteAction.DIGIT_6 -> TvKeyCode.KEY_6
        RemoteAction.DIGIT_7 -> TvKeyCode.KEY_7
        RemoteAction.DIGIT_8 -> TvKeyCode.KEY_8
        RemoteAction.DIGIT_9 -> TvKeyCode.KEY_9
        else -> null
    }

    fun saveTldrPackage(packageName: String) {
        val cleaned = packageName.trim()
        _tldrPackageName.value = cleaned
        prefs.edit().putString("tldr_package_name", cleaned).apply()
        _remoteFeedback.value = if (cleaned.isEmpty()) {
            "TLDR package cleared."
        } else {
            "Saved TLDR package: $cleaned"
        }
    }

    fun onVoicePermissionResult(granted: Boolean) {
        if (!granted) {
            _voiceListening.value = false
            _remoteFeedback.value = "Microphone permission denied. Voice search requires RECORD_AUDIO."
            return
        }
        if (!controlConnected.value) {
            _voiceListening.value = false
            _remoteFeedback.value = if (wifiController.hasSavedPairing()) "Reconnecting…" else "Pair via Wi-Fi tab first."
            if (wifiController.hasSavedPairing()) scheduleQuietReconnect()
            return
        }
        _voiceListening.value = true
        sendWifiKey(RemoteAction.VOICE_SEARCH, TvKeyCode.SEARCH)
        viewModelScope.launch {
            delay(1_200L)
            _voiceListening.value = false
        }
    }

    fun startWifiDiscovery() {
        if (!wifiController.isWifiConnected()) {
            _wifiFeedback.value = "Phone is not on Wi-Fi. Connect to the same Wi-Fi network as Lumio Vision 9."
            healthMonitor.updateWifiHealth(HealthIndicator.RED, "Wi-Fi disconnected")
            return
        }
        healthMonitor.updateWifiHealth(HealthIndicator.GREEN, "Scanning mDNS…")
        wifiController.discoveryManager.startDiscovery()
        _wifiFeedback.value = "Scanning for Android TV V2 devices…"
    }

    fun stopWifiDiscovery() {
        wifiController.discoveryManager.stopDiscovery()
        _wifiFeedback.value = "Discovery stopped."
    }

    fun probeTvHost(host: String) {
        viewModelScope.launch {
            val probe = try {
                wifiController.probeAndSelectHost(host)
            } catch (e: Exception) {
                _wifiFeedback.value = "Probe error: ${e.message ?: "Unknown"}"
                healthMonitor.recordCommandFailure("Wi-Fi Probe", e.message ?: "Probe failed")
                return@launch
            }
            _wifiFeedback.value = probe.detail
        }
    }

    fun startPairing(host: String) {
        if (!wifiController.isWifiConnected()) {
            _wifiFeedback.value = "Phone is not on Wi-Fi. Connect to the same network as Lumio Vision 9."
            return
        }
        viewModelScope.launch {
            _wifiFeedback.value = "Opening TLS pairing session to $host:6467…"
            val result = wifiController.startPairing(host)
            result.onSuccess { started ->
                _wifiFeedback.value = "PIN is now shown on ${started.serverName}. Enter the 6-character code below."
            }.onFailure { err ->
                val msg = err.message ?: "Unable to start pairing."
                _wifiFeedback.value = msg
                healthMonitor.recordCommandFailure("Wi-Fi Pairing", msg)
            }
        }
    }

    fun submitPairingPin(pin: String, onPairedSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _wifiFeedback.value = "Verifying PIN via SHA-256 secret exchange…"
            val result = wifiController.submitPairingPin(pin)
            result.onSuccess {
                _wifiFeedback.value = "Paired successfully! Connected to ${pairedHost.value}:6466."
                _remoteFeedback.value = "Connected to ${pairedHost.value}"
                healthMonitor.updateTvConnectionHealth(HealthIndicator.GREEN, "Connected to ${pairedHost.value}:6466")
                healthMonitor.addLog(
                    DiagnosticSeverity.INFO,
                    "Wi-Fi Pairing",
                    "PIN verified and TV certificate pinned",
                    "Saved permanently; switched to Remote buttons",
                )
                onPairedSuccess()
            }.onFailure { err ->
                val msg = err.message ?: "PIN verification failed."
                _wifiFeedback.value = msg
                healthMonitor.recordCommandFailure("Wi-Fi Pairing", msg)
            }
        }
    }

    fun reconnectControl() {
        scheduleQuietReconnect()
    }

    fun forgetPairing() {
        reconnectJob?.cancel()
        reconnectJob = null
        _isReconnecting.value = false
        wifiController.forgetPairing()
        _wifiFeedback.value = "Saved pairing cleared. Tap Start Pairing to pair again."
        _remoteFeedback.value = "Not paired yet. Open Wi-Fi tab to pair with Lumio Vision 9."
        healthMonitor.updateTvConnectionHealth(HealthIndicator.GREY, "Unpaired")
    }

    fun updateTestCase(id: Int, status: TestResultStatus) {
        _testCases.update { list ->
            list.map { tc ->
                if (tc.id == id) {
                    val detail = when (status) {
                        TestResultStatus.PASS -> "Verified on real hardware"
                        TestResultStatus.FAIL -> "Failed during real hardware test"
                        TestResultStatus.NOT_TESTED -> "Awaiting real hardware test"
                    }
                    tc.copy(status = status, detail = detail)
                } else {
                    tc
                }
            }
        }
    }

    fun copyTextToClipboard(label: String, text: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cb.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareText(subject: String, body: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, subject).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun buildTestReportText(): String = buildString {
        appendLine("=== LUMIO TV REMOTE (WI-FI ONLY) TEST REPORT ===")
        testCases.value.forEach { tc ->
            appendLine("${tc.id}. [${tc.status.label}] ${tc.title} (${tc.category}) — ${tc.detail}")
        }
    }

    override fun onCleared() {
        super.onCleared()
        reconnectJob?.cancel()
        wifiController.cleanup()
    }

    private fun initialTestCases(): List<DeviceTestCase> = listOf(
        DeviceTestCase(1, "App installation", "Core"),
        DeviceTestCase(2, "App startup (auto-opens Remote when paired)", "Core"),
        DeviceTestCase(3, "Wi-Fi mDNS discovery", "Wi-Fi"),
        DeviceTestCase(4, "TLS pairing with 6-char PIN", "Wi-Fi"),
        DeviceTestCase(5, "Screen lock/unlock auto-reconnect (no re-pair)", "Reconnect"),
        DeviceTestCase(6, "Quiet 'Reconnecting…' banner & backoff retry", "Reconnect"),
        DeviceTestCase(7, "D-pad (Up/Down/Left/Right/OK)", "Remote"),
        DeviceTestCase(8, "Back and Home", "Remote"),
        DeviceTestCase(9, "Volume Up/Down and Mute", "Remote"),
        DeviceTestCase(10, "Power (guarded against double-send)", "Remote"),
        DeviceTestCase(11, "Netflix shortcut", "Shortcuts"),
        DeviceTestCase(12, "YouTube shortcut", "Shortcuts"),
        DeviceTestCase(13, "TLDR shortcut (configured package)", "Shortcuts"),
        DeviceTestCase(14, "Voice search (mic permission + search key)", "Voice"),
        DeviceTestCase(15, "Connection error logging (no crash)", "Stability"),
    )
}
