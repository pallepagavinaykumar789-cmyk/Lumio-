package com.lumio.tvremote.vm

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.lumio.tvremote.ui.VoiceAssistantPhase
import com.lumio.tvremote.ui.VoiceAssistantUiState
import com.lumio.tvremote.ui.theme.ThemeMode
import com.lumio.tvremote.util.AssistantAnswer
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.LiveAssistantDataSource
import com.lumio.tvremote.util.TvVoiceStreamer
import com.lumio.tvremote.util.VoiceSearchHelper
import com.lumio.tvremote.util.VoiceTtsHelper
import com.lumio.tvremote.wifi.AndroidTvV2Client
import com.lumio.tvremote.wifi.DiscoveredTv
import com.lumio.tvremote.wifi.PairingState
import com.lumio.tvremote.wifi.TvEndpointProbe
import com.lumio.tvremote.wifi.TvKeyCode
import com.lumio.tvremote.wifi.VoiceAssistantRouter
import com.lumio.tvremote.wifi.WifiRemoteController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TvConnectionStatus(val label: String) {
    ONLINE("ONLINE"),
    CONNECTING("RECONNECTING"),
    OFFLINE("OFFLINE"),
}

enum class TldrInstallStatus {
    UNKNOWN,
    INSTALLED_COMPANION,
    DISABLED_OR_NOT_LAUNCHABLE,
    DETECTED_BY_TV,
    NOT_INSTALLED,
    COMPANION_UNREACHABLE,
}

class LumioRemoteViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    val wifiController = WifiRemoteController(context)
    val connectionManager = ConnectionManager(context)
    val healthMonitor = HealthMonitor()
    private val commandGuard = CommandGuard()

    private val prefs = context.getSharedPreferences("lumio_app_prefs", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _hapticStrength = MutableStateFlow(loadHapticStrength())
    val hapticStrength: StateFlow<HapticStrength> = _hapticStrength.asStateFlow()

    private var seenTvPackages: Set<String> =
        prefs.getStringSet("seen_tv_packages", emptySet())?.toSet() ?: emptySet()

    private val _tldrPackageName = MutableStateFlow(
        prefs.getString("tldr_package_name", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_TLDR_PACKAGE,
    )
    val tldrPackageName: StateFlow<String> = _tldrPackageName.asStateFlow()

    private val _tldrPackageVerified = MutableStateFlow(
        prefs.getBoolean("tldr_package_verified", false),
    )
    val tldrPackageVerified: StateFlow<Boolean> = _tldrPackageVerified.asStateFlow()

    private val _tldrInstallStatus = MutableStateFlow(
        if (seenTvPackages.any { it.equals(_tldrPackageName.value.trim(), ignoreCase = true) }) {
            TldrInstallStatus.DETECTED_BY_TV
        } else {
            TldrInstallStatus.UNKNOWN
        },
    )
    val tldrInstallStatus: StateFlow<TldrInstallStatus> = _tldrInstallStatus.asStateFlow()

    private val _tldrChecking = MutableStateFlow(false)
    val tldrChecking: StateFlow<Boolean> = _tldrChecking.asStateFlow()

    private val _tldrStatusMessage = MutableStateFlow<String?>(null)
    val tldrStatusMessage: StateFlow<String?> = _tldrStatusMessage.asStateFlow()

    private val _voiceListening = MutableStateFlow(false)
    val voiceListening: StateFlow<Boolean> = _voiceListening.asStateFlow()

    private val _voicePartialText = MutableStateFlow("")
    val voicePartialText: StateFlow<String> = _voicePartialText.asStateFlow()

    private val _searchFieldText = MutableStateFlow("")
    val searchFieldText: StateFlow<String> = _searchFieldText.asStateFlow()

    private val _pendingVoiceQuery = MutableStateFlow<String?>(null)
    val pendingVoiceQuery: StateFlow<String?> = _pendingVoiceQuery.asStateFlow()

    private val _spokenRepliesEnabled = MutableStateFlow(prefs.getBoolean("assistant_tts_enabled", true))
    val spokenRepliesEnabled: StateFlow<Boolean> = _spokenRepliesEnabled.asStateFlow()

    private val _assistantState = MutableStateFlow(VoiceAssistantUiState())
    val assistantState: StateFlow<VoiceAssistantUiState> = _assistantState.asStateFlow()

    private val _isReconnecting = MutableStateFlow(false)
    val isReconnecting: StateFlow<Boolean> = _isReconnecting.asStateFlow()

    private val _connectionStatus = MutableStateFlow(TvConnectionStatus.OFFLINE)
    val connectionStatus: StateFlow<TvConnectionStatus> = _connectionStatus.asStateFlow()

    private val _remoteFeedback = MutableStateFlow(
        if (wifiController.hasSavedPairing()) "Connecting…" else "Searching for Lumio TV on Wi-Fi…",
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
    val controlReady: StateFlow<Boolean> = wifiController.controlReady
    val credentialRejected: StateFlow<Boolean> = wifiController.credentialRejected
    val pairedHost: StateFlow<String> = wifiController.pairedHost
    val pairedName: StateFlow<String> = wifiController.pairedName
    val lastProtocolEvent: StateFlow<String?> = wifiController.lastProtocolEvent
    val currentAppPackage: StateFlow<String?> = wifiController.currentAppPackage
    val volumeState: StateFlow<AndroidTvV2Client.VolumeState?> = wifiController.volumeState
    val imeState: StateFlow<AndroidTvV2Client.ImeState> = wifiController.imeState
    val tvSystemInfo: StateFlow<AndroidTvV2Client.TvSystemInfo> = wifiController.tvSystemInfo
    val tvVoiceSupported: StateFlow<Boolean> = wifiController.tvVoiceSupported

    private var reconnectJob: Job? = null
    private var assistantJob: Job? = null
    private var voiceSessionWaitJob: Job? = null
    private var isAppInForeground: Boolean = true
    private val autoPairAttemptedHosts = mutableSetOf<String>()
    private var lastAssistantQuery: String = ""
    private var lastAssistantQueryAtMs: Long = 0L
    private var lastShortcutAttemptLabel: String = ""
    private var lastShortcutAttemptAtMs: Long = 0L
    private var lastLiveSyncedText: String = ""
    private var pendingLocalWeatherQuery: VoiceAssistantRouter.AssistantIntent.WeatherQuery? = null
    @Volatile private var activeTvVoiceSessionId: Int = -1

    private val ttsHelper = VoiceTtsHelper(context)

    private val tvVoiceStreamer = TvVoiceStreamer(
        scope = viewModelScope,
        onAudioChunk = { sid, pcm ->
            wifiController.sendVoicePayload(sid, pcm)
        },
        onRmsChanged = { rms ->
            if (_assistantState.value.visible && activeTvVoiceSessionId >= 0) {
                _assistantState.update { it.copy(audioLevel = rms) }
            }
        },
        onCompleted = { sid, reason ->
            if (activeTvVoiceSessionId == sid) {
                activeTvVoiceSessionId = -1
            }
            viewModelScope.launch {
                runCatching { wifiController.sendVoiceEnd(sid) }
            }
            _voiceListening.value = false
            _assistantState.update {
                it.copy(
                    phase = VoiceAssistantPhase.RESULT,
                    audioLevel = 0f,
                    statusOverride = "Sent voice to TV",
                    answer = AssistantAnswer(
                        headline = "Voice sent to Lumio TV",
                        body = "$reason. Look at your TV screen for Google Assistant's response.",
                        spokenText = "",
                        source = "Android TV Remote V2",
                        dateLabel = "On TV",
                    ),
                )
            }
            healthMonitor.recordSuccessfulCommand("TV Voice Stream (#$sid)")
        },
        onError = { err ->
            _voiceListening.value = false
            _assistantState.update {
                it.copy(
                    phase = VoiceAssistantPhase.ERROR,
                    audioLevel = 0f,
                    errorText = err,
                    showPhoneMicFallback = true,
                )
            }
            healthMonitor.addLog(DiagnosticSeverity.WARN, "TvVoiceStream", err, "Offered phone mic fallback")
        },
    )

    private val voiceHelper = VoiceSearchHelper(
        context = context,
        onListeningChanged = { listening ->
            _voiceListening.value = listening
            if (listening && _assistantState.value.visible) {
                _assistantState.update {
                    it.copy(
                        phase = VoiceAssistantPhase.LISTENING,
                        statusOverride = if (controlReady.value) {
                            "Listening — speak command for TV…"
                        } else {
                            "Listening (TV offline — won't send to TV)…"
                        },
                        errorText = null,
                        showPhoneMicFallback = false,
                    )
                }
            }
        },
        onRmsChanged = { rms ->
            if (_assistantState.value.visible && activeTvVoiceSessionId < 0) {
                _assistantState.update { it.copy(audioLevel = rms) }
            }
        },
        onPartialText = { partial ->
            val cleanPartial = com.lumio.tvremote.wifi.VoiceQueryParser.formatDisplayQuery(partial)
            _voicePartialText.value = cleanPartial
            if (_assistantState.value.visible && _assistantState.value.phase == VoiceAssistantPhase.LISTENING) {
                _assistantState.update { it.copy(transcript = cleanPartial) }
            }
        },
        onFinalText = { spoken -> handleRecognizedVoiceQuery(spoken) },
        onError = { err ->
            _voicePartialText.value = ""
            _remoteFeedback.value = err
            if (_assistantState.value.visible) {
                _assistantState.update {
                    it.copy(
                        phase = VoiceAssistantPhase.ERROR,
                        errorText = err,
                    )
                }
            }
            healthMonitor.addLog(DiagnosticSeverity.WARN, "VoiceAssistant", err, "No crash")
        },
    )

    init {
        wifiController.setDisconnectListener { reason ->
            tvVoiceStreamer.stop(notifyEnd = false)
            voiceSessionWaitJob?.cancel()
            activeTvVoiceSessionId = -1
            healthMonitor.addLog(
                DiagnosticSeverity.WARN,
                "Wi-Fi Control",
                "Connection dropped: $reason",
                "Kept saved pairing; will reconnect quietly",
            )
            _connectionStatus.value = if (isAppInForeground && wifiController.isWifiConnected()) {
                TvConnectionStatus.CONNECTING
            } else {
                TvConnectionStatus.OFFLINE
            }
            healthMonitor.updateTvConnectionHealth(HealthIndicator.YELLOW, "Connecting…")
            _remoteFeedback.value = "Connecting…"
            if (isAppInForeground && wifiController.hasSavedPairing()) {
                ensureAutoConnect()
            }
        }
        wifiController.setRemoteErrorListener { detail ->
            val now = System.currentTimeMillis()
            val friendly = if (lastShortcutAttemptLabel.startsWith("TLDR", ignoreCase = true) &&
                (now - lastShortcutAttemptAtMs) <= 4_000L
            ) {
                val pkg = _tldrPackageName.value.trim().ifEmpty { DEFAULT_TLDR_PACKAGE }
                val msg = "TLDR ($pkg) failed to launch via Remote V2. Open 'Lumio TV Display' on your TV to verify install status & launch directly, or confirm the package name in Apps."
                _tldrStatusMessage.value = msg
                msg
            } else {
                detail
            }
            _remoteFeedback.value = friendly
            healthMonitor.recordCommandFailure("Wi-Fi V2", friendly)
        }
        wifiController.setVoiceSessionListeners(
            onBegin = { sessionId ->
                voiceSessionWaitJob?.cancel()
                voiceSessionWaitJob = null
                activeTvVoiceSessionId = sessionId
                _voiceListening.value = true
                _assistantState.value = VoiceAssistantUiState(
                    visible = true,
                    phase = VoiceAssistantPhase.LISTENING,
                    statusOverride = "Speaking directly to Lumio TV…",
                    transcript = "",
                    showPhoneMicFallback = false,
                )
                tvVoiceStreamer.startStreaming(sessionId)
            },
            onEnd = { sessionId ->
                if (activeTvVoiceSessionId == sessionId) {
                    tvVoiceStreamer.stop(notifyEnd = false)
                    activeTvVoiceSessionId = -1
                    _voiceListening.value = false
                }
            },
        )

        // Track packages genuinely reported by the TV over Remote V2 (field 20).
        viewModelScope.launch {
            wifiController.currentAppPackage.collect { pkg ->
                val clean = pkg?.trim().orEmpty()
                if (clean.isNotEmpty() && com.lumio.tvremote.wifi.TvCompanionClient.isValidPackageName(clean)) {
                    if (seenTvPackages.none { it.equals(clean, ignoreCase = true) }) {
                        val updated = seenTvPackages + clean
                        seenTvPackages = updated
                        prefs.edit().putStringSet("seen_tv_packages", updated).apply()
                    }
                    val target = _tldrPackageName.value.trim().ifEmpty { DEFAULT_TLDR_PACKAGE }
                    if (clean.equals(target, ignoreCase = true) &&
                        _tldrInstallStatus.value != TldrInstallStatus.INSTALLED_COMPANION
                    ) {
                        _tldrInstallStatus.value = TldrInstallStatus.DETECTED_BY_TV
                        if (!_tldrPackageVerified.value) {
                            _tldrPackageVerified.value = true
                            prefs.edit().putBoolean("tldr_package_verified", true).apply()
                        }
                    }
                }
            }
        }

        // Keep TvConnectionStatus strictly honest based on controlReady (authenticated V2 session).
        viewModelScope.launch {
            wifiController.controlReady.collect { ready ->
                if (ready) {
                    _isReconnecting.value = false
                    _connectionStatus.value = TvConnectionStatus.ONLINE
                    wifiController.discoveryManager.stopDiscovery()
                    _remoteFeedback.value = "Connected"
                    healthMonitor.updateTvConnectionHealth(HealthIndicator.GREEN, "Online")
                } else {
                    refreshConnectionStatus()
                }
            }
        }
        viewModelScope.launch {
            wifiController.controlConnected.collect { refreshConnectionStatus() }
        }
        viewModelScope.launch {
            _isReconnecting.collect { refreshConnectionStatus() }
        }
        viewModelScope.launch {
            wifiController.pairingState.collect { refreshConnectionStatus() }
        }

        // Automatically handle discovered TVs (update DHCP IP when paired, or auto-pair ONCE only when never paired).
        viewModelScope.launch {
            discoveredTvs.collect { devices ->
                if (!isAppInForeground || controlReady.value || devices.isEmpty()) return@collect
                if (!wifiController.isWifiConnected()) return@collect

                val savedMdns = wifiController.pairedMdnsName.value.trim()
                val savedServer = pairedName.value.trim()
                val preferred = devices.firstOrNull {
                    savedMdns.isNotBlank() && it.serviceName.equals(savedMdns, ignoreCase = true)
                } ?: devices.firstOrNull {
                    savedServer.isNotBlank() && it.serviceName.equals(savedServer, ignoreCase = true)
                } ?: devices.firstOrNull {
                    it.serviceName.contains("lumio", ignoreCase = true)
                } ?: if (devices.size == 1) devices.first() else null

                if (preferred == null) return@collect

                if (wifiController.hasSavedPairing()) {
                    if (preferred.host != pairedHost.value || savedMdns.isBlank()) {
                        wifiController.updatePairedHost(preferred.host, preferred.serviceName)
                        healthMonitor.addLog(
                            DiagnosticSeverity.INFO,
                            "AutoConnect",
                            "Matched paired TV '${preferred.serviceName}'",
                            "Reusing encrypted saved pairing credentials",
                        )
                    }
                    if (!controlConnected.value) {
                        scheduleQuietReconnect()
                    }
                } else if (pairingState.value is PairingState.Idle && !autoPairAttemptedHosts.contains(preferred.host)) {
                    autoPairAttemptedHosts.add(preferred.host)
                    _remoteFeedback.value = "Connecting to ${preferred.serviceName}…"
                    startPairing(preferred.host, preferred.serviceName)
                }
            }
        }

        // React to Wi-Fi availability changes cleanly.
        wifiController.registerWifiNetworkCallback(
            onWifiAvailable = {
                viewModelScope.launch {
                    refreshNetworkStatus()
                    if (isAppInForeground) {
                        ensureAutoConnect()
                    }
                }
            },
            onWifiLost = {
                viewModelScope.launch {
                    reconnectJob?.cancel()
                    reconnectJob = null
                    _isReconnecting.value = false
                    wifiController.discoveryManager.stopDiscovery()
                    _connectionStatus.value = TvConnectionStatus.OFFLINE
                    _remoteFeedback.value = "Offline — Wi-Fi disconnected"
                    healthMonitor.updateWifiHealth(HealthIndicator.RED, "Wi-Fi disconnected")
                    healthMonitor.updateTvConnectionHealth(HealthIndicator.GREY, "Offline")
                }
            },
        )

        refreshNetworkStatus()
        ensureAutoConnect()
    }

    private fun refreshConnectionStatus() {
        _connectionStatus.value = when {
            controlReady.value -> TvConnectionStatus.ONLINE
            controlConnected.value || _isReconnecting.value || pairingState.value is PairingState.Probing ->
                TvConnectionStatus.CONNECTING
            else -> TvConnectionStatus.OFFLINE
        }
    }

    private fun ensureAutoConnect() {
        if (!wifiController.isWifiConnected()) {
            _connectionStatus.value = TvConnectionStatus.OFFLINE
            _remoteFeedback.value = "Offline — connect to Wi-Fi"
            return
        }
        if (controlReady.value && wifiController.isControlHealthy()) {
            _connectionStatus.value = TvConnectionStatus.ONLINE
            return
        }
        if (controlReady.value && !wifiController.isControlHealthy()) {
            healthMonitor.addLog(
                DiagnosticSeverity.WARN,
                "AutoReconnect",
                "Control socket went silent during sleep/lock",
                "Closing stale socket and reconnecting with saved pairing",
            )
            wifiController.disconnectStaleControl()
        }
        if (credentialRejected.value) {
            _connectionStatus.value = TvConnectionStatus.OFFLINE
            _remoteFeedback.value = "Pairing credentials rejected. Re-pair in Wi-Fi Settings."
            return
        }
        if (wifiController.hasSavedPairing()) {
            if (!isDiscovering.value) {
                wifiController.discoveryManager.startDiscovery()
            }
            scheduleQuietReconnect()
        } else {
            if (!isDiscovering.value && pairingState.value is PairingState.Idle) {
                _connectionStatus.value = TvConnectionStatus.CONNECTING
                _remoteFeedback.value = "Searching for Lumio TV…"
                wifiController.discoveryManager.startDiscovery()
            }
        }
    }

    fun hasSavedPairing(): Boolean = wifiController.hasSavedPairing()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun setHapticStrength(strength: HapticStrength) {
        _hapticStrength.value = strength
        val editor = prefs.edit().putString("haptic_strength", strength.name)
        if (strength != HapticStrength.OFF) {
            editor.putString("last_nonzero_haptic_strength", strength.name)
        }
        editor.apply()
    }

    fun setVibrationEnabled(enabled: Boolean) {
        if (enabled) {
            val raw = prefs.getString("last_nonzero_haptic_strength", HapticStrength.VERY_LIGHT.name)
            val restored = HapticStrength.entries.firstOrNull { it.name == raw && it != HapticStrength.OFF }
                ?: HapticStrength.VERY_LIGHT
            setHapticStrength(restored)
        } else {
            setHapticStrength(HapticStrength.OFF)
        }
    }

    fun onAppResumed() {
        isAppInForeground = true
        refreshNetworkStatus()
        ensureAutoConnect()
    }

    fun onAppPaused() {
        isAppInForeground = false
        voiceHelper.stop()
        ttsHelper.stop()
        reconnectJob?.cancel()
        reconnectJob = null
        wifiController.discoveryManager.stopDiscovery()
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
            controlReady.value && wifiController.isControlHealthy() ->
                healthMonitor.updateTvConnectionHealth(HealthIndicator.GREEN, "ONLINE")
            controlConnected.value || _isReconnecting.value ->
                healthMonitor.updateTvConnectionHealth(HealthIndicator.YELLOW, "Reconnecting…")
            wifiController.hasSavedPairing() ->
                healthMonitor.updateTvConnectionHealth(HealthIndicator.GREY, "Offline — saved pairing kept")
            else ->
                healthMonitor.updateTvConnectionHealth(HealthIndicator.GREY, "Not paired yet")
        }
        refreshConnectionStatus()
    }

    fun scheduleQuietReconnect() {
        if (!wifiController.hasSavedPairing() || credentialRejected.value) return
        if (controlReady.value && wifiController.isControlHealthy()) return
        if (reconnectJob?.isActive == true) return

        reconnectJob = viewModelScope.launch {
            _isReconnecting.value = true
            _connectionStatus.value = TvConnectionStatus.CONNECTING
            _remoteFeedback.value = "Reconnecting…"
            healthMonitor.updateTvConnectionHealth(HealthIndicator.YELLOW, "Reconnecting…")

            // Bounded exponential backoff (never loops forever or wipes saved credentials).
            val delaysMs = listOf(0L, 1_500L, 3_000L, 6_000L, 12_000L, 20_000L)
            for ((index, waitMs) in delaysMs.withIndex()) {
                if (!isAppInForeground || controlReady.value || !wifiController.hasSavedPairing()) break
                if (waitMs > 0L) delay(waitMs)

                if (!wifiController.isWifiConnected()) {
                    healthMonitor.updateWifiHealth(HealthIndicator.RED, "Waiting for Wi-Fi…")
                    _remoteFeedback.value = "Offline — waiting for Wi-Fi"
                    _connectionStatus.value = TvConnectionStatus.OFFLINE
                    continue
                }

                _connectionStatus.value = TvConnectionStatus.CONNECTING
                healthMonitor.recordRecoveryAttempt()
                val host = wifiController.getSavedPairedHost()
                val result = try {
                    wifiController.connectControl(host)
                } catch (e: Exception) {
                    Result.failure(e)
                }

                if (result.isSuccess) {
                    // Wait for the V2 protocol handshake (RM_SET_ACTIVE/RM_START) to mark controlReady = true.
                    repeat(25) {
                        if (controlReady.value) return@repeat
                        delay(100L)
                    }
                    if (controlReady.value) {
                        _isReconnecting.value = false
                        _connectionStatus.value = TvConnectionStatus.ONLINE
                        _remoteFeedback.value = "Connected"
                        _wifiFeedback.value = "Connected — remote commands active."
                        healthMonitor.updateTvConnectionHealth(HealthIndicator.GREEN, "ONLINE")
                        healthMonitor.addLog(
                            DiagnosticSeverity.INFO,
                            "AutoReconnect",
                            "Reconnected silently on attempt ${index + 1}",
                            "Restored control session without re-pairing",
                        )
                        return@launch
                    } else {
                        healthMonitor.addLog(
                            DiagnosticSeverity.WARN,
                            "AutoReconnect",
                            "Attempt ${index + 1}/${delaysMs.size} opened TLS but TV handshake timed out",
                            "Retrying quietly with saved pairing",
                        )
                        continue
                    }
                }

                val err = result.exceptionOrNull()
                if (WifiRemoteController.isCredentialRejection(err)) {
                    _isReconnecting.value = false
                    _connectionStatus.value = TvConnectionStatus.OFFLINE
                    _remoteFeedback.value = "Pairing credentials rejected. Re-pair in Wi-Fi Settings."
                    _wifiFeedback.value = "TV rejected saved certificate (factory reset or revoked). Re-pair once."
                    healthMonitor.updateTvConnectionHealth(HealthIndicator.RED, "Re-pair required")
                    healthMonitor.addLog(
                        DiagnosticSeverity.ERROR,
                        "AutoReconnect",
                        "TV rejected saved credentials: ${err?.message ?: "certificate mismatch"}",
                        "Stopped auto-retry; requested user re-pairing",
                    )
                    return@launch
                }

                val errMsg = err?.message ?: "Unable to reach TV"
                healthMonitor.addLog(
                    DiagnosticSeverity.WARN,
                    "AutoReconnect",
                    "Attempt ${index + 1}/${delaysMs.size} failed: $errMsg",
                    "Keeping saved pairing; retrying quietly",
                )
            }

            _isReconnecting.value = false
            if (!controlReady.value) {
                _connectionStatus.value = TvConnectionStatus.OFFLINE
                _remoteFeedback.value = "Offline — tap status to retry."
                healthMonitor.updateTvConnectionHealth(HealthIndicator.GREY, "Offline — saved pairing kept")
            }
        }
    }

    fun handleRemoteAction(action: RemoteAction) {
        when (val decision = commandGuard.evaluate(action)) {
            is CommandGuard.GuardDecision.Suppress -> {
                _remoteFeedback.value = decision.reason
                return
            }
            CommandGuard.GuardDecision.Allow -> Unit
        }

        if (!controlReady.value) {
            if (credentialRejected.value) {
                _remoteFeedback.value = "Re-pair required in Wi-Fi Settings."
            } else if (wifiController.hasSavedPairing()) {
                _remoteFeedback.value = "Reconnecting…"
                ensureAutoConnect()
            } else {
                _remoteFeedback.value = "Offline — waiting for Lumio TV."
                ensureAutoConnect()
            }
            return
        }

        when (action) {
            RemoteAction.SHORTCUT_NETFLIX -> launchWifiAppLink("https://www.netflix.com/title/80018499", "Netflix")
            RemoteAction.SHORTCUT_YOUTUBE -> launchWifiAppLink("https://www.youtube.com", "YouTube")
            RemoteAction.SHORTCUT_PRIME -> launchWifiAppLink("https://www.primevideo.com", "Prime Video")
            RemoteAction.SHORTCUT_TLDR -> {
                viewModelScope.launch {
                    performTldrLaunchOnTv()
                }
            }
            RemoteAction.VOICE_SEARCH -> sendWifiKey(action, TvKeyCode.SEARCH)
            else -> {
                val key = mapActionToTvKey(action)
                if (key != null) sendWifiKey(action, key)
            }
        }
    }

    /**
     * Checks whether the configured TLDR package is genuinely installed, enabled, and launchable
     * on the connected Lumio Vision 9 TV using the integrated Lumio TV Display companion.
     * Never guesses installation status when the TV Display companion is offline.
     */
    fun checkTldrInstalledOnTv() {
        val pkg = _tldrPackageName.value.trim().ifEmpty { DEFAULT_TLDR_PACKAGE }
        val host = pairedHost.value.trim()
        if (!controlReady.value || host.isBlank()) {
            val msg = "Connect to your Lumio Vision 9 TV first to check whether TLDR ($pkg) is installed."
            _tldrStatusMessage.value = msg
            _remoteFeedback.value = msg
            return
        }
        if (!com.lumio.tvremote.wifi.TvCompanionClient.isValidPackageName(pkg)) {
            val msg = "Custom URI '$pkg' cannot be queried via PackageManager. Use '$DEFAULT_TLDR_PACKAGE' for exact TV detection."
            _tldrInstallStatus.value = TldrInstallStatus.UNKNOWN
            _tldrStatusMessage.value = msg
            _remoteFeedback.value = msg
            return
        }
        if (_tldrChecking.value) return
        viewModelScope.launch {
            _tldrChecking.value = true
            _tldrStatusMessage.value = "Checking $pkg on your Lumio Vision 9 TV…"
            val res = com.lumio.tvremote.wifi.TvCompanionClient.checkAppInstalled(
                host = host,
                packageName = pkg,
                wifiNetwork = wifiController.getActiveWifiNetwork(),
            )
            _tldrChecking.value = false
            res.onSuccess { info ->
                when {
                    info.installed && info.enabled && info.launchable -> {
                        _tldrInstallStatus.value = TldrInstallStatus.INSTALLED_COMPANION
                        if (!_tldrPackageVerified.value) {
                            _tldrPackageVerified.value = true
                            prefs.edit().putBoolean("tldr_package_verified", true).apply()
                        }
                        val msg = "Verified on TV: TLDR ($pkg) is installed and ready to launch."
                        _tldrStatusMessage.value = msg
                        _remoteFeedback.value = msg
                        healthMonitor.addLog(DiagnosticSeverity.INFO, "TLDR", msg, "Verified via Lumio TV Display")
                    }
                    info.installed && !info.enabled -> {
                        _tldrInstallStatus.value = TldrInstallStatus.DISABLED_OR_NOT_LAUNCHABLE
                        val msg = "TLDR ($pkg) is installed on your Lumio Vision 9 TV, but it is currently disabled."
                        _tldrStatusMessage.value = msg
                        _remoteFeedback.value = msg
                    }
                    info.installed -> {
                        _tldrInstallStatus.value = TldrInstallStatus.DISABLED_OR_NOT_LAUNCHABLE
                        val msg = "TLDR ($pkg) is installed on your TV, but has no launchable TV activity."
                        _tldrStatusMessage.value = msg
                        _remoteFeedback.value = msg
                    }
                    else -> {
                        _tldrInstallStatus.value = TldrInstallStatus.NOT_INSTALLED
                        val msg = "TLDR ($pkg) is not installed on your Lumio Vision 9 TV."
                        _tldrStatusMessage.value = msg
                        _remoteFeedback.value = msg
                        healthMonitor.addLog(DiagnosticSeverity.WARN, "TLDR", msg, "Verified via Lumio TV Display")
                    }
                }
            }.onFailure {
                val seen = seenTvPackages.any { it.equals(pkg, ignoreCase = true) }
                _tldrInstallStatus.value = if (seen) {
                    TldrInstallStatus.DETECTED_BY_TV
                } else {
                    TldrInstallStatus.COMPANION_UNREACHABLE
                }
                val msg = if (seen) {
                    "TLDR ($pkg) was previously reported by your TV. Open 'Lumio TV Display' on the TV for live PackageManager check."
                } else {
                    "Cannot verify install status via Remote V2 alone. Open 'Lumio TV Display' on your Lumio Vision 9 TV once, then tap Check on TV."
                }
                _tldrStatusMessage.value = msg
                _remoteFeedback.value = msg
            }
        }
    }

    /**
     * Launches TLDR strictly on the connected Lumio Vision 9 TV (never on the phone).
     * Prefers direct TV-side Android PackageManager launch (Leanback intent preferred)
     * via Lumio TV Display; falls back to Remote V2 app-link only if port 8787 is unreachable.
     */
    private suspend fun performTldrLaunchOnTv(): Result<String> {
        val pkg = _tldrPackageName.value.trim().ifEmpty { DEFAULT_TLDR_PACKAGE }
        val host = pairedHost.value.trim()
        if (!controlReady.value || host.isBlank()) {
            val msg = "Your Lumio TV is offline — could not launch TLDR."
            _tldrStatusMessage.value = msg
            _remoteFeedback.value = msg
            if (wifiController.hasSavedPairing()) ensureAutoConnect()
            return Result.failure(IllegalStateException(msg))
        }

        lastShortcutAttemptLabel = "TLDR ($pkg)"
        lastShortcutAttemptAtMs = System.currentTimeMillis()

        // Custom URI override (e.g. scheme://...) goes directly via Remote V2 to the TV.
        if (pkg.contains("://")) {
            val res = try {
                wifiController.launchAppLink(pkg)
            } catch (e: Exception) {
                Result.failure(e)
            }
            return res.fold(
                onSuccess = {
                    val msg = "Sent custom TLDR link ($pkg) to Lumio TV via Remote V2."
                    _tldrStatusMessage.value = msg
                    _remoteFeedback.value = msg
                    healthMonitor.recordSuccessfulCommand("App Link: TLDR ($pkg)")
                    Result.success(msg)
                },
                onFailure = { err ->
                    val msg = "Failed to launch TLDR ($pkg): ${err.message ?: "Socket error"}"
                    _tldrStatusMessage.value = msg
                    _remoteFeedback.value = msg
                    healthMonitor.recordCommandFailure("Wi-Fi V2", msg)
                    Result.failure(err)
                },
            )
        }

        if (!com.lumio.tvremote.wifi.TvCompanionClient.isValidPackageName(pkg)) {
            val msg = "Invalid TLDR package name: '$pkg'. Reset to '$DEFAULT_TLDR_PACKAGE' in Apps."
            _tldrStatusMessage.value = msg
            _remoteFeedback.value = msg
            return Result.failure(IllegalArgumentException(msg))
        }

        // 1) Preferred: direct TV-side launch via official Leanback/standard launch intent on TV.
        val companionRes = com.lumio.tvremote.wifi.TvCompanionClient.launchAppOnTv(
            host = host,
            packageName = pkg,
            wifiNetwork = wifiController.getActiveWifiNetwork(),
        )
        if (companionRes.isSuccess) {
            val launch = companionRes.getOrThrow()
            return when {
                launch.launched -> {
                    _tldrInstallStatus.value = TldrInstallStatus.INSTALLED_COMPANION
                    if (!_tldrPackageVerified.value) {
                        _tldrPackageVerified.value = true
                        prefs.edit().putBoolean("tldr_package_verified", true).apply()
                    }
                    val msg = "Launched TLDR ($pkg) directly on Lumio Vision 9."
                    _tldrStatusMessage.value = msg
                    _remoteFeedback.value = msg
                    healthMonitor.recordSuccessfulCommand("TV Launch: TLDR ($pkg)")
                    Result.success(msg)
                }
                !launch.installed -> {
                    _tldrInstallStatus.value = TldrInstallStatus.NOT_INSTALLED
                    val msg = "TLDR ($pkg) is not installed on your Lumio Vision 9 TV."
                    _tldrStatusMessage.value = msg
                    _remoteFeedback.value = msg
                    healthMonitor.recordCommandFailure("TLDR Launch", msg)
                    Result.failure(IllegalStateException(msg))
                }
                else -> {
                    _tldrInstallStatus.value = TldrInstallStatus.DISABLED_OR_NOT_LAUNCHABLE
                    val msg = launch.message.ifBlank {
                        "TLDR ($pkg) is installed on your TV but disabled or has no TV launch intent."
                    }
                    _tldrStatusMessage.value = msg
                    _remoteFeedback.value = msg
                    healthMonitor.recordCommandFailure("TLDR Launch", msg)
                    Result.failure(IllegalStateException(msg))
                }
            }
        }

        // 2) Fallback when Lumio TV Display companion on port 8787 is not running:
        //    send market://launch?id=<pkg> strictly to the TV over Remote V2 (never opens on phone).
        val seen = seenTvPackages.any { it.equals(pkg, ignoreCase = true) }
        if (!seen) {
            _tldrInstallStatus.value = TldrInstallStatus.COMPANION_UNREACHABLE
        }
        val link = "market://launch?id=$pkg"
        val v2Res = try {
            wifiController.launchAppLink(link)
        } catch (e: Exception) {
            Result.failure(e)
        }
        return v2Res.fold(
            onSuccess = {
                val msg = "Sent TLDR ($pkg) launch request to TV via Remote V2. (Open 'Lumio TV Display' on your TV for direct launch & exact install check.)"
                _tldrStatusMessage.value = msg
                _remoteFeedback.value = "Sent TLDR ($pkg) to TV"
                healthMonitor.recordSuccessfulCommand("App Link: TLDR ($pkg)")
                Result.success(msg)
            },
            onFailure = { err ->
                val msg = "Failed to launch TLDR ($pkg): ${err.message ?: "Socket error"}"
                _tldrStatusMessage.value = msg
                _remoteFeedback.value = msg
                healthMonitor.recordCommandFailure("Wi-Fi V2", msg)
                Result.failure(err)
            },
        )
    }

    private fun sendWifiKey(action: RemoteAction, keyCode: TvKeyCode) {
        viewModelScope.launch {
            val result = try { wifiController.sendKey(keyCode) } catch (e: Exception) { Result.failure(e) }
            result.onSuccess {
                _remoteFeedback.value = "Sent ${action.label}"
                healthMonitor.recordSuccessfulCommand("Wi-Fi: ${action.label}")
            }.onFailure { err ->
                _remoteFeedback.value = "Reconnecting…"
                healthMonitor.recordCommandFailure("Wi-Fi V2", err.message ?: "Socket error")
                if (wifiController.hasSavedPairing()) scheduleQuietReconnect()
            }
        }
    }

    private fun launchWifiAppLink(link: String, label: String) {
        lastShortcutAttemptLabel = label
        lastShortcutAttemptAtMs = System.currentTimeMillis()
        viewModelScope.launch {
            val result = try { wifiController.launchAppLink(link) } catch (e: Exception) { Result.failure(e) }
            result.onSuccess {
                _remoteFeedback.value = if (label.startsWith("TLDR", ignoreCase = true)) {
                    "Sent TLDR launch command ($link) — if TV doesn't open TLDR, capture its package in Apps."
                } else {
                    "Sent $label launch link to TV"
                }
                healthMonitor.recordSuccessfulCommand("App Link: $label")
            }.onFailure { err ->
                val msg = "Failed to launch $label: ${err.message ?: "Socket error"}"
                _remoteFeedback.value = msg
                healthMonitor.recordCommandFailure("Wi-Fi V2", msg)
            }
        }
    }

    fun updateSearchFieldText(value: String) {
        _searchFieldText.value = value
    }

    /**
     * Live-syncs text edits to an active TV IME field using full-range replacement
     * so typing, spaces, backspace, punctuation, and Unicode/Telugu never duplicate.
     */
    fun syncLiveTextToTv(text: String) {
        if (!controlReady.value || !wifiController.isImeFieldFocused()) return
        val formatted = com.lumio.tvremote.wifi.VoiceQueryParser.formatDisplayQuery(text)
        if (formatted == lastLiveSyncedText) return
        viewModelScope.launch {
            val result = wifiController.sendText(formatted, replaceExisting = true)
            result.onSuccess {
                lastLiveSyncedText = formatted
                _remoteFeedback.value = "Live-synced to TV IME: \"$formatted\""
            }.onFailure { err ->
                healthMonitor.addLog(
                    DiagnosticSeverity.WARN,
                    "LiveKeyboard",
                    err.message ?: "Live sync skipped",
                    "Will retry on next edit or Send",
                )
            }
        }
    }

    fun sendTextToTv(
        text: String,
        submitEnter: Boolean = false,
        useKeyFallbackOnly: Boolean = false,
        onSubmitted: (Boolean) -> Unit = {},
    ) {
        if (!controlReady.value) {
            _remoteFeedback.value = if (wifiController.hasSavedPairing()) "Reconnecting…" else "Connect to TV first."
            onSubmitted(false)
            return
        }
        val payload = com.lumio.tvremote.wifi.VoiceQueryParser.formatDisplayQuery(text)
        if (payload.isEmpty()) {
            _remoteFeedback.value = "Type some text first."
            onSubmitted(false)
            return
        }
        _searchFieldText.value = payload
        viewModelScope.launch {
            val usingIme = !useKeyFallbackOnly && wifiController.isImeFieldFocused()
            val alreadySynced = usingIme && payload == lastLiveSyncedText && submitEnter
            val result = when {
                alreadySynced -> Result.success(
                    com.lumio.tvremote.wifi.AndroidTvV2Client.TextDeliveryResult(
                        method = "TV IME (already synced)",
                        sentCharacters = 0,
                    ),
                )
                usingIme -> wifiController.sendText(payload, replaceExisting = true)
                else -> wifiController.sendTextViaKeyFallback(payload)
            }

            result.onSuccess { delivery ->
                if (usingIme) {
                    lastLiveSyncedText = payload
                }
                val unsupportedNote = if (delivery.unsupportedChars.isNotEmpty()) {
                    " (unsupported chars skipped: ${delivery.unsupportedChars.joinToString("")})"
                } else ""
                _remoteFeedback.value =
                    "Sent \"$payload\" (${delivery.sentCharacters} char(s) via ${delivery.method})$unsupportedNote"
                healthMonitor.recordSuccessfulCommand("${delivery.method}: ${delivery.sentCharacters} chars")
                if (submitEnter) {
                    delay(120L)
                    wifiController.sendKey(TvKeyCode.ENTER)
                    lastLiveSyncedText = ""
                }
                onSubmitted(true)
            }.onFailure { err ->
                val msg = err.message ?: "Failed to deliver text to TV."
                _remoteFeedback.value = msg
                healthMonitor.addLog(DiagnosticSeverity.WARN, "Keyboard", msg, "Did not report fake success")
                onSubmitted(false)
            }
        }
    }

    fun clearTvTextField() {
        if (!controlReady.value) {
            _remoteFeedback.value = "Connect to TV first."
            return
        }
        val lengthHint = maxOf(_searchFieldText.value.length, lastLiveSyncedText.length)
        viewModelScope.launch {
            val result = wifiController.clearFocusedText(knownTextLengthHint = lengthHint)
            result.onSuccess { msg ->
                lastLiveSyncedText = ""
                _remoteFeedback.value = msg
                healthMonitor.recordSuccessfulCommand("Clear TV Field")
            }.onFailure { err ->
                _remoteFeedback.value = "Clear failed: ${err.message ?: "Socket error"}"
            }
        }
    }

    fun searchOnYouTube(
        rawQuery: String,
        onSubmitted: (Boolean) -> Unit = {},
    ) {
        if (!controlReady.value) {
            _remoteFeedback.value = if (wifiController.hasSavedPairing()) "Reconnecting…" else "Connect to TV first."
            onSubmitted(false)
            return
        }
        val parsed = com.lumio.tvremote.wifi.VoiceQueryParser.parse(rawQuery)
        val cleanQuery = when (parsed) {
            is com.lumio.tvremote.wifi.VoiceQueryParser.ParsedQuery.YouTubeSearch -> parsed.query
            is com.lumio.tvremote.wifi.VoiceQueryParser.ParsedQuery.GeneralSearch -> parsed.query
        }
        _searchFieldText.value = cleanQuery
        val uri = com.lumio.tvremote.wifi.VoiceQueryParser.buildYouTubeSearchUri(cleanQuery)
        viewModelScope.launch {
            val res = wifiController.launchAppLink(uri)
            res.onSuccess {
                _remoteFeedback.value =
                    "Sent YouTube search for \"$cleanQuery\" to TV. (Note: V2 protocol does not confirm visual results.)"
                healthMonitor.recordSuccessfulCommand("YouTube Search: $cleanQuery")
                onSubmitted(true)
            }.onFailure { err ->
                val msg = "YouTube search failed: ${err.message ?: "Socket error"}"
                _remoteFeedback.value = msg
                healthMonitor.recordCommandFailure("YouTube Search", msg)
                onSubmitted(false)
            }
        }
    }

    fun sendEnterKey() = sendWifiKey(RemoteAction.OK, TvKeyCode.ENTER)
    fun sendBackspaceKey() = sendWifiKey(RemoteAction.BACK, TvKeyCode.DEL)
    fun sendDeleteKey() = sendWifiKey(RemoteAction.BACK, TvKeyCode.FORWARD_DEL)
    fun openSearchOnTv() = sendWifiKey(RemoteAction.VOICE_SEARCH, TvKeyCode.SEARCH)

    fun saveTldrPackage(packageName: String, verifiedFromTv: Boolean = true) {
        val cleaned = packageName.trim().ifEmpty { DEFAULT_TLDR_PACKAGE }
        _tldrPackageName.value = cleaned
        _tldrPackageVerified.value = verifiedFromTv
        _tldrInstallStatus.value = when {
            verifiedFromTv -> TldrInstallStatus.DETECTED_BY_TV
            seenTvPackages.any { it.equals(cleaned, ignoreCase = true) } -> TldrInstallStatus.DETECTED_BY_TV
            else -> TldrInstallStatus.UNKNOWN
        }
        _tldrStatusMessage.value = null
        prefs.edit()
            .putString("tldr_package_name", cleaned)
            .putBoolean("tldr_package_verified", verifiedFromTv)
            .apply()
        _remoteFeedback.value = if (verifiedFromTv) {
            "Saved verified TLDR package: $cleaned"
        } else {
            "Saved TLDR target: $cleaned"
        }
    }

    fun toggleSpokenReplies() {
        val next = !_spokenRepliesEnabled.value
        _spokenRepliesEnabled.value = next
        prefs.edit().putBoolean("assistant_tts_enabled", next).apply()
        if (!next) ttsHelper.stop()
    }

    fun onVoicePermissionResult(granted: Boolean) {
        if (!granted) {
            _voiceListening.value = false
            val msg = "Microphone permission denied. Allow RECORD_AUDIO in Android Settings to use voice search."
            _remoteFeedback.value = msg
            _assistantState.value = VoiceAssistantUiState(
                visible = true,
                phase = VoiceAssistantPhase.ERROR,
                statusOverride = "Microphone Permission Needed",
                errorText = msg,
            )
            return
        }
        ttsHelper.stop()
        tvVoiceStreamer.stop(notifyEnd = false)
        voiceSessionWaitJob?.cancel()
        _voicePartialText.value = ""

        val tvOnline = controlReady.value
        _assistantState.value = VoiceAssistantUiState(
            visible = true,
            phase = VoiceAssistantPhase.LISTENING,
            statusOverride = if (tvOnline) {
                "Listening — speak command for TV…"
            } else {
                "TV offline — listening on phone only"
            },
            transcript = "",
            errorText = null,
            showPhoneMicFallback = false,
        )
        if (!tvOnline && wifiController.hasSavedPairing()) {
            ensureAutoConnect()
        }
        voiceHelper.start()
    }

    /**
     * Optional secondary trigger for the TV's own built-in Google Assistant (KEYCODE_ASSIST).
     */
    fun triggerTvNativeAssistant() {
        ttsHelper.stop()
        voiceHelper.stop()
        tvVoiceStreamer.stop(notifyEnd = false)
        voiceSessionWaitJob?.cancel()
        if (!controlReady.value) {
            _assistantState.value = VoiceAssistantUiState(
                visible = true,
                phase = VoiceAssistantPhase.ERROR,
                statusOverride = "TV Offline",
                errorText = "Your Lumio TV is offline — could not activate TV Google Assistant.",
                showPhoneMicFallback = true,
            )
            if (wifiController.hasSavedPairing()) ensureAutoConnect()
            return
        }
        _assistantState.value = VoiceAssistantUiState(
            visible = true,
            phase = VoiceAssistantPhase.PROCESSING,
            statusOverride = "Waking TV Google Assistant…",
            transcript = "",
            showPhoneMicFallback = false,
        )
        viewModelScope.launch {
            // Android TV Remote Protocol V2 sends RemoteVoiceBegin in response to KEYCODE_SEARCH (84).
            val res = runCatching { wifiController.sendKey(TvKeyCode.SEARCH) }.getOrElse { Result.failure(it) }
            if (res.isFailure) {
                val err = res.exceptionOrNull()?.message ?: "Failed to send Assistant key to TV."
                _assistantState.value = VoiceAssistantUiState(
                    visible = true,
                    phase = VoiceAssistantPhase.ERROR,
                    errorText = err,
                    showPhoneMicFallback = true,
                )
                return@launch
            }
            val waitMs = if (wifiController.tvVoiceSupported.value) 2_600L else 1_200L
            voiceSessionWaitJob = viewModelScope.launch {
                delay(waitMs)
                if (activeTvVoiceSessionId < 0 && _assistantState.value.visible) {
                    _assistantState.value = VoiceAssistantUiState(
                        visible = true,
                        phase = VoiceAssistantPhase.RESULT,
                        statusOverride = "TV Assistant wake sent",
                        answer = AssistantAnswer(
                            headline = "Sent Assistant key to TV",
                            body = "Your TV did not open a remote phone-mic audio stream. Speak to your physical TV remote, or tap 'Use Phone Mic → TV' below.",
                            spokenText = "",
                            source = "Android TV Remote V2",
                            dateLabel = "On TV",
                        ),
                        showPhoneMicFallback = true,
                    )
                }
            }
        }
    }

    fun startPhoneSpeechFallback() {
        voiceSessionWaitJob?.cancel()
        tvVoiceStreamer.stop(notifyEnd = false)
        ttsHelper.stop()
        _voicePartialText.value = ""
        _assistantState.value = VoiceAssistantUiState(
            visible = true,
            phase = VoiceAssistantPhase.LISTENING,
            statusOverride = "Listening (Phone Mic → TV)…",
            transcript = "",
            showPhoneMicFallback = false,
        )
        voiceHelper.start()
    }

    fun cancelVoiceSearch() {
        voiceSessionWaitJob?.cancel()
        voiceSessionWaitJob = null
        tvVoiceStreamer.stop(notifyEnd = true)
        voiceHelper.stop()
        ttsHelper.stop()
        assistantJob?.cancel()
        assistantJob = null
        _voicePartialText.value = ""
        _assistantState.value = VoiceAssistantUiState(visible = false)
        _remoteFeedback.value = "Voice assistant closed."
    }

    fun onLocationPermissionResult(granted: Boolean) {
        val pending = pendingLocalWeatherQuery
        pendingLocalWeatherQuery = null
        if (!granted) {
            showAssistantAnswer(
                AssistantAnswer(
                    headline = "Location permission skipped",
                    body = "No problem! Just say a city name, like \"What is the weather in Hyderabad?\"",
                    spokenText = "No problem. Say a city name, like weather in Hyderabad.",
                    source = "Open-Meteo",
                    dateLabel = "",
                ),
            )
            return
        }
        if (pending != null) {
            assistantJob?.cancel()
            assistantJob = viewModelScope.launch {
                _assistantState.update { it.copy(phase = VoiceAssistantPhase.PROCESSING) }
                val answer = LiveAssistantDataSource.fetchWeather(context, pending.city, pending.asksTomorrow)
                showAssistantAnswer(answer)
            }
        }
    }

    fun runAssistantTextQuery(query: String) {
        voiceHelper.stop()
        processVoiceQuery(query, bypassDebounce = true)
    }

    fun openExternalUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            _remoteFeedback.value = "Could not open browser: ${e.message ?: "unknown error"}"
        }
    }

    fun dismissVoicePreview() {
        _pendingVoiceQuery.value = null
    }

    fun confirmVoiceSearchYouTube(editedText: String) {
        _pendingVoiceQuery.value = null
        searchOnYouTube(editedText)
    }

    fun confirmVoiceSendToTvInput(editedText: String) {
        _pendingVoiceQuery.value = null
        val parsed = com.lumio.tvremote.wifi.VoiceQueryParser.parse(editedText)
        val cleanQuery = when (parsed) {
            is com.lumio.tvremote.wifi.VoiceQueryParser.ParsedQuery.YouTubeSearch -> parsed.query
            is com.lumio.tvremote.wifi.VoiceQueryParser.ParsedQuery.GeneralSearch -> parsed.query
        }
        sendTextToTv(cleanQuery, submitEnter = true)
    }

    private fun handleRecognizedVoiceQuery(spoken: String) {
        _voicePartialText.value = ""
        processVoiceQuery(spoken, bypassDebounce = false)
    }

    private fun processVoiceQuery(spoken: String, bypassDebounce: Boolean) {
        val cleaned = com.lumio.tvremote.wifi.VoiceQueryParser.formatDisplayQuery(spoken)
        if (cleaned.isEmpty()) return

        // Prevent duplicate accidental executions within 1.5s
        val now = System.currentTimeMillis()
        if (!bypassDebounce &&
            cleaned.equals(lastAssistantQuery, ignoreCase = true) &&
            now - lastAssistantQueryAtMs < 1_500L
        ) {
            return
        }
        lastAssistantQuery = cleaned
        lastAssistantQueryAtMs = now
        _searchFieldText.value = cleaned

        _assistantState.value = VoiceAssistantUiState(
            visible = true,
            phase = VoiceAssistantPhase.PROCESSING,
            transcript = cleaned,
        )

        val intent = VoiceAssistantRouter.route(cleaned)
        assistantJob?.cancel()
        assistantJob = viewModelScope.launch {
            when (intent) {
                is VoiceAssistantRouter.AssistantIntent.WeatherQuery -> {
                    val answer = LiveAssistantDataSource.fetchWeather(context, intent.city, intent.asksTomorrow)
                    if (answer.needsLocationPermission) {
                        pendingLocalWeatherQuery = intent
                        showAssistantAnswer(answer)
                    } else {
                        deliverAnswerToTv(category = "WEATHER", query = cleaned, answer = answer)
                    }
                }
                is VoiceAssistantRouter.AssistantIntent.NewsQuery -> {
                    val answer = LiveAssistantDataSource.fetchNews(intent.topic)
                    deliverAnswerToTv(category = "NEWS", query = cleaned, answer = answer)
                }
                is VoiceAssistantRouter.AssistantIntent.MovieInfoQuery -> {
                    val answer = LiveAssistantDataSource.fetchMovieInfo(intent.query)
                    deliverAnswerToTv(category = "MOVIES", query = cleaned, answer = answer)
                }
                is VoiceAssistantRouter.AssistantIntent.GeneralKnowledge -> {
                    val answer = LiveAssistantDataSource.fetchGeneralKnowledge(intent.query)
                    deliverAnswerToTv(category = "INFO", query = cleaned, answer = answer)
                }
                is VoiceAssistantRouter.AssistantIntent.Unsupported -> {
                    _remoteFeedback.value = "Unsupported voice command"
                    healthMonitor.addLog(
                        DiagnosticSeverity.INFO,
                        "VoiceAssistant",
                        "Unsupported command: ${intent.query}",
                        "Reported limitation honestly",
                    )
                    showAssistantAnswer(
                        AssistantAnswer(
                            headline = "Not supported on Lumio TV Remote",
                            body = intent.reason,
                            spokenText = intent.reason,
                            source = "Lumio TV Remote",
                            dateLabel = "Unsupported",
                            isError = true,
                        ),
                    )
                }
                is VoiceAssistantRouter.AssistantIntent.YouTubeSearch -> {
                    executeYouTubeAssistantSearch(intent)
                }
                is VoiceAssistantRouter.AssistantIntent.TvControl -> {
                    executeTvAssistantControl(intent.action)
                }
            }
        }
    }

    private suspend fun deliverAnswerToTv(
        category: String,
        query: String,
        answer: AssistantAnswer,
    ) {
        if (answer.isError) {
            showAssistantAnswer(answer)
            return
        }

        val host = pairedHost.value.trim()
        if (!controlReady.value || host.isBlank()) {
            // TV is offline — show answer cleanly on phone with honest note
            showAssistantAnswer(
                answer.copy(
                    body = "${answer.body}\n\n(TV is offline — showing result on phone.)",
                ),
            )
            return
        }

        val companionPayload = com.lumio.tvremote.wifi.TvCompanionClient.DisplayPayload(
            category = category,
            query = query,
            headline = answer.headline,
            body = answer.body,
            source = answer.source,
            dateLabel = answer.dateLabel,
            items = answer.items.map {
                com.lumio.tvremote.wifi.TvCompanionClient.DisplayItem(it.title, it.subtitle)
            },
        )
        val companionRes = com.lumio.tvremote.wifi.TvCompanionClient.sendDisplay(
            host = host,
            payload = companionPayload,
            wifiNetwork = wifiController.getActiveWifiNetwork(),
        )

        if (companionRes.isSuccess) {
            // Bring integrated Lumio TV Display activity to foreground if needed
            runCatching { wifiController.launchAppLink("market://launch?id=${context.packageName}") }
            _remoteFeedback.value = "Sent to TV"
            healthMonitor.recordSuccessfulCommand("TV Display: $category")
            showAssistantAnswer(
                AssistantAnswer(
                    headline = "Sent to TV",
                    body = "Displayed \"${answer.headline}\" on your Lumio Vision 9.",
                    spokenText = answer.spokenText,
                    source = "Lumio TV Display",
                    dateLabel = "On TV",
                ),
            )
            return
        }

        // Companion app not running yet: honestly open the search URL on TV via V2 if available
        val searchUrl = answer.webSearchUrl ?: VoiceAssistantRouter.buildGoogleSearchUri(query)
        val v2Res = try {
            wifiController.launchAppLink(searchUrl)
        } catch (e: Exception) {
            Result.failure(e)
        }
        val note = if (v2Res.isSuccess) {
            "Sent search link to TV browser. For rich Weather/News/Movie TV cards, open the Lumio TV Display app on your TV."
        } else {
            "Could not deliver to TV (port 8787 closed and V2 link failed: ${v2Res.exceptionOrNull()?.message ?: "connection error"})."
        }
        showAssistantAnswer(
            answer.copy(
                headline = if (v2Res.isSuccess) "Sent to TV Browser" else "TV Did Not Receive Command",
                body = if (v2Res.isSuccess) note else "${answer.body}\n\n($note)",
                isError = v2Res.isFailure,
            ),
        )
    }

    private suspend fun executeYouTubeAssistantSearch(intent: VoiceAssistantRouter.AssistantIntent.YouTubeSearch) {
        if (!controlReady.value) {
            showAssistantAnswer(
                AssistantAnswer(
                    headline = "TV is offline",
                    body = "Turn on your Lumio TV on the same Wi-Fi to search YouTube for \"${intent.query}\". General questions still work while the TV is offline.",
                    spokenText = "Your Lumio TV is offline. Please turn it on to search YouTube.",
                    source = "Lumio TV Remote",
                    dateLabel = "Wi-Fi V2",
                    isError = true,
                ),
            )
            ensureAutoConnect()
            return
        }

        val res = try {
            wifiController.launchAppLink(intent.youtubeSearchUri)
        } catch (e: Exception) {
            Result.failure(e)
        }
        res.onSuccess {
            val note = "Sent YouTube TV search for \"${intent.query}\". (Android TV Remote V2 opens the search results on your TV; it cannot auto-click play or verify on-screen playback.)"
            _remoteFeedback.value = "Sent YouTube search: \"${intent.query}\""
            healthMonitor.recordSuccessfulCommand("Assistant YouTube: ${intent.query}")
            showAssistantAnswer(
                AssistantAnswer(
                    headline = "Opened YouTube search on TV",
                    body = note,
                    spokenText = "Opened YouTube search for ${intent.query} on your TV.",
                    source = "Android TV Remote V2",
                    dateLabel = "Sent to TV",
                ),
            )
        }.onFailure { err ->
            val msg = "Could not reach TV YouTube: ${err.message ?: "Socket error"}"
            _remoteFeedback.value = msg
            healthMonitor.recordCommandFailure("Assistant YouTube", msg)
            showAssistantAnswer(
                AssistantAnswer(
                    headline = "YouTube command failed",
                    body = msg,
                    spokenText = "Sorry, I could not send the YouTube search to your TV.",
                    source = "Android TV Remote V2",
                    dateLabel = "Error",
                    isError = true,
                ),
            )
        }
    }

    private suspend fun executeTvAssistantControl(action: VoiceAssistantRouter.TvAssistantAction) {
        if (!controlReady.value) {
            showAssistantAnswer(
                AssistantAnswer(
                    headline = "TV is offline",
                    body = "Turn on your Lumio TV on the same Wi-Fi to run \"${action.label}\". General questions like weather and news still work offline.",
                    spokenText = "Your Lumio TV is offline. I cannot run ${action.label} right now.",
                    source = "Lumio TV Remote",
                    dateLabel = "Wi-Fi V2",
                    isError = true,
                ),
            )
            ensureAutoConnect()
            return
        }

        if (action == VoiceAssistantRouter.TvAssistantAction.OPEN_TLDR) {
            val tldrRes = performTldrLaunchOnTv()
            tldrRes.onSuccess { msg ->
                showAssistantAnswer(
                    AssistantAnswer(
                        headline = "TLDR on Lumio TV",
                        body = msg,
                        spokenText = "Sent TLDR launch command to your TV.",
                        source = "Lumio TV Display / V2",
                        dateLabel = "On TV",
                    ),
                )
            }.onFailure { err ->
                val msg = err.message ?: "Could not launch TLDR on your TV."
                showAssistantAnswer(
                    AssistantAnswer(
                        headline = "TLDR could not launch",
                        body = msg,
                        spokenText = msg,
                        source = "Lumio TV Display / V2",
                        dateLabel = "Error",
                        isError = true,
                    ),
                )
            }
            return
        }

        val sendResult: Result<Unit> = try {
            when (action) {
                VoiceAssistantRouter.TvAssistantAction.OPEN_NETFLIX ->
                    wifiController.launchAppLink("https://www.netflix.com/title/80018499")
                VoiceAssistantRouter.TvAssistantAction.OPEN_YOUTUBE ->
                    wifiController.launchAppLink("https://www.youtube.com")
                VoiceAssistantRouter.TvAssistantAction.OPEN_PRIME ->
                    wifiController.launchAppLink("https://www.primevideo.com")
                VoiceAssistantRouter.TvAssistantAction.OPEN_TLDR ->
                    Result.success(Unit)
                VoiceAssistantRouter.TvAssistantAction.OPEN_LIVE_TV -> wifiController.sendKey(TvKeyCode.GUIDE)
                VoiceAssistantRouter.TvAssistantAction.GO_HOME -> wifiController.sendKey(TvKeyCode.HOME)
                VoiceAssistantRouter.TvAssistantAction.GO_BACK -> wifiController.sendKey(TvKeyCode.BACK)
                VoiceAssistantRouter.TvAssistantAction.VOLUME_UP -> wifiController.sendKey(TvKeyCode.VOLUME_UP)
                VoiceAssistantRouter.TvAssistantAction.VOLUME_DOWN -> wifiController.sendKey(TvKeyCode.VOLUME_DOWN)
                VoiceAssistantRouter.TvAssistantAction.MUTE -> wifiController.sendKey(TvKeyCode.VOLUME_MUTE)
                VoiceAssistantRouter.TvAssistantAction.PAUSE -> wifiController.sendKey(TvKeyCode.MEDIA_PLAY_PAUSE)
                VoiceAssistantRouter.TvAssistantAction.RESUME -> wifiController.sendKey(TvKeyCode.MEDIA_PLAY_PAUSE)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }

        sendResult.onSuccess {
            val isApp = action == VoiceAssistantRouter.TvAssistantAction.OPEN_NETFLIX ||
                action == VoiceAssistantRouter.TvAssistantAction.OPEN_YOUTUBE ||
                action == VoiceAssistantRouter.TvAssistantAction.OPEN_PRIME ||
                action == VoiceAssistantRouter.TvAssistantAction.OPEN_TLDR
            val desc = if (isApp) {
                "Sent launch command for ${action.label} to your TV. (The TV protocol does not confirm whether the app finished loading.)"
            } else {
                "Sent ${action.label} command to your Lumio TV."
            }
            _remoteFeedback.value = "Sent ${action.label}"
            healthMonitor.recordSuccessfulCommand("Assistant: ${action.label}")
            showAssistantAnswer(
                AssistantAnswer(
                    headline = "Sent: ${action.label}",
                    body = desc,
                    spokenText = "Done, sent ${action.label} to your TV.",
                    source = "Android TV Remote V2",
                    dateLabel = "Sent to TV",
                ),
            )
        }.onFailure { err ->
            val msg = "Failed to send ${action.label}: ${err.message ?: "Socket error"}"
            _remoteFeedback.value = msg
            healthMonitor.recordCommandFailure("Assistant TV", msg)
            showAssistantAnswer(
                AssistantAnswer(
                    headline = "TV command failed",
                    body = msg,
                    spokenText = "Sorry, failed to send ${action.label}.",
                    source = "Android TV Remote V2",
                    dateLabel = "Error",
                    isError = true,
                ),
            )
        }
    }

    private fun showAssistantAnswer(answer: AssistantAnswer) {
        _assistantState.update {
            it.copy(
                visible = true,
                phase = if (answer.isError) VoiceAssistantPhase.ERROR else VoiceAssistantPhase.RESULT,
                answer = answer,
                errorText = if (answer.isError) answer.body else null,
            )
        }
        _remoteFeedback.value = answer.headline
        if (_spokenRepliesEnabled.value) {
            ttsHelper.speak(answer.spokenText)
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
        RemoteAction.PROFILE -> TvKeyCode.PROFILE_SWITCH
        RemoteAction.LIVE_TV -> TvKeyCode.GUIDE
        RemoteAction.TV_MODE -> TvKeyCode.TV
        RemoteAction.SETTINGS -> TvKeyCode.SETTINGS
        RemoteAction.BOOKMARK -> TvKeyCode.BOOKMARK
        RemoteAction.MENU -> TvKeyCode.MENU
        RemoteAction.VOLUME_UP -> TvKeyCode.VOLUME_UP
        RemoteAction.VOLUME_DOWN -> TvKeyCode.VOLUME_DOWN
        RemoteAction.MUTE -> TvKeyCode.VOLUME_MUTE
        RemoteAction.CHANNEL_UP -> TvKeyCode.CHANNEL_UP
        RemoteAction.CHANNEL_DOWN -> TvKeyCode.CHANNEL_DOWN
        RemoteAction.INPUT -> TvKeyCode.TV_INPUT
        RemoteAction.PLAY -> TvKeyCode.MEDIA_PLAY
        RemoteAction.PAUSE -> TvKeyCode.MEDIA_PAUSE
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

    fun startWifiDiscovery() {
        if (!wifiController.isWifiConnected()) {
            _wifiFeedback.value = "Phone is not on Wi-Fi. Connect to the same Wi-Fi network as Lumio TV."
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

    fun connectOrPairDiscoveredTv(host: String, mdnsName: String? = null) {
        if (wifiController.hasSavedPairing()) {
            wifiController.updatePairedHost(host, mdnsName)
            _remoteFeedback.value = "Connecting…"
            _wifiFeedback.value = "Reconnecting with saved pairing credentials…"
            scheduleQuietReconnect()
        } else {
            startPairing(host, mdnsName)
        }
    }

    fun startPairing(host: String, mdnsName: String? = null) {
        if (!wifiController.isWifiConnected()) {
            _wifiFeedback.value = "Phone is not on Wi-Fi. Connect to the same network as Lumio TV."
            return
        }
        viewModelScope.launch {
            _wifiFeedback.value = "Opening TLS pairing session…"
            val result = wifiController.startPairing(host, mdnsName)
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
                _wifiFeedback.value = "Paired successfully! Connecting to your Lumio TV…"
                _remoteFeedback.value = "Connecting…"
                healthMonitor.updateTvConnectionHealth(HealthIndicator.YELLOW, "Connecting…")
                onPairedSuccess()
            }.onFailure { err ->
                val msg = err.message ?: "PIN verification failed."
                _wifiFeedback.value = msg
                healthMonitor.recordCommandFailure("Wi-Fi Pairing", msg)
            }
        }
    }

    fun reconnectControl() = scheduleQuietReconnect()

    fun forgetPairing() {
        reconnectJob?.cancel()
        reconnectJob = null
        _isReconnecting.value = false
        autoPairAttemptedHosts.clear()
        wifiController.forgetPairing()
        _connectionStatus.value = TvConnectionStatus.OFFLINE
        _wifiFeedback.value = "Saved pairing cleared. Tap Start Pairing to pair again."
        _remoteFeedback.value = "Offline — waiting for Lumio TV."
        healthMonitor.updateTvConnectionHealth(HealthIndicator.GREY, "Offline")
    }

    fun updateTestCase(id: Int, status: TestResultStatus) {
        _testCases.update { list ->
            list.map { tc ->
                if (tc.id == id) {
                    tc.copy(
                        status = status,
                        detail = when (status) {
                            TestResultStatus.PASS -> "Verified on real hardware"
                            TestResultStatus.FAIL -> "Failed during real hardware test"
                            TestResultStatus.NOT_TESTED -> "Awaiting real hardware test"
                        },
                    )
                } else tc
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
        appendLine("=== LUMIO TV REMOTE TEST REPORT ===")
        testCases.value.forEach { tc ->
            appendLine("${tc.id}. [${tc.status.label}] ${tc.title} (${tc.category}) — ${tc.detail}")
        }
    }

    private fun loadThemeMode(): ThemeMode {
        val raw = prefs.getString("theme_mode", ThemeMode.DARK.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK
    }

    private fun loadHapticStrength(): HapticStrength {
        val raw = prefs.getString("haptic_strength", HapticStrength.VERY_LIGHT.name)
        return HapticStrength.entries.firstOrNull { it.name == raw } ?: HapticStrength.VERY_LIGHT
    }

    override fun onCleared() {
        super.onCleared()
        voiceSessionWaitJob?.cancel()
        tvVoiceStreamer.stop(notifyEnd = false)
        voiceHelper.stop()
        ttsHelper.shutdown()
        assistantJob?.cancel()
        reconnectJob?.cancel()
        wifiController.cleanup()
    }

    private fun initialTestCases(): List<DeviceTestCase> = listOf(
        DeviceTestCase(1, "App installation & startup", "Core"),
        DeviceTestCase(2, "Wi-Fi mDNS discovery & TLS pairing", "Wi-Fi"),
        DeviceTestCase(3, "Screen lock/unlock quiet auto-reconnect", "Reconnect"),
        DeviceTestCase(4, "D-pad (Up/Down/Left/Right/OK)", "Remote"),
        DeviceTestCase(5, "Back, Home, Menu, Input", "Remote"),
        DeviceTestCase(6, "Volume Up/Down & Mute", "Remote"),
        DeviceTestCase(7, "Power (guarded against double-send)", "Remote"),
        DeviceTestCase(8, "Very Light (2/10) haptic feedback", "Haptics"),
        DeviceTestCase(9, "Voice search (SpeechRecognizer + TV IME)", "Voice"),
        DeviceTestCase(10, "Keyboard live text entry", "Keyboard"),
        DeviceTestCase(11, "Netflix deep-link launch", "Apps"),
        DeviceTestCase(12, "YouTube deep-link launch", "Apps"),
        DeviceTestCase(13, "TLDR live package capture & launch", "Apps"),
        DeviceTestCase(14, "Dark / Light / System theme switch", "UI"),
        DeviceTestCase(15, "Connection error logging (no crash)", "Stability"),
    )

    companion object {
        const val DEFAULT_TLDR_PACKAGE = "ai.lumiolabs.tldr"
    }
}
