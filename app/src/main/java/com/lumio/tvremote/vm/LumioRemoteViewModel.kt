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
import com.lumio.tvremote.core.ConnectionMode
import com.lumio.tvremote.core.DeviceTestCase
import com.lumio.tvremote.core.DiagnosticSeverity
import com.lumio.tvremote.core.HealthIndicator
import com.lumio.tvremote.core.HealthMonitor
import com.lumio.tvremote.core.RecoveryEngine
import com.lumio.tvremote.core.RemoteAction
import com.lumio.tvremote.core.TestResultStatus
import com.lumio.tvremote.ir.IrCodeFormat
import com.lumio.tvremote.ir.IrCodeParser
import com.lumio.tvremote.ir.IrDiagnosticReportBuilder
import com.lumio.tvremote.ir.IrHardwareController
import com.lumio.tvremote.ir.IrHardwareReport
import com.lumio.tvremote.ir.IrTestLogEntry
import com.lumio.tvremote.ir.IrTransmitResult
import com.lumio.tvremote.ir.TvVerificationStatus
import com.lumio.tvremote.wifi.DiscoveredTv
import com.lumio.tvremote.wifi.PairingState
import com.lumio.tvremote.wifi.TvEndpointProbe
import com.lumio.tvremote.wifi.WifiRemoteController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

class LumioRemoteViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    val irController = IrHardwareController(context)
    val wifiController = WifiRemoteController(context)
    val connectionManager = ConnectionManager(context)
    val healthMonitor = HealthMonitor()
    private val commandGuard = CommandGuard()
    private val recoveryEngine = RecoveryEngine()
    private val nextIrLogId = AtomicLong(1L)

    private val _irReport = MutableStateFlow<IrHardwareReport?>(null)
    val irReport: StateFlow<IrHardwareReport?> = _irReport.asStateFlow()

    private val _irLogs = MutableStateFlow<List<IrTestLogEntry>>(emptyList())
    val irLogs: StateFlow<List<IrTestLogEntry>> = _irLogs.asStateFlow()

    private val _irStatusBanner = MutableStateFlow<String?>(null)
    val irStatusBanner: StateFlow<String?> = _irStatusBanner.asStateFlow()

    private val _remoteFeedback = MutableStateFlow("Ready — select a control mode and verify hardware first.")
    val remoteFeedback: StateFlow<String> = _remoteFeedback.asStateFlow()

    private val _wifiFeedback = MutableStateFlow<String?>(null)
    val wifiFeedback: StateFlow<String?> = _wifiFeedback.asStateFlow()

    private val prefs = context.getSharedPreferences("lumio_app_prefs", Context.MODE_PRIVATE)
    private val _tldrPackageName = MutableStateFlow(prefs.getString("tldr_package_name", "").orEmpty())
    val tldrPackageName: StateFlow<String> = _tldrPackageName.asStateFlow()

    private val _voiceListening = MutableStateFlow(false)
    val voiceListening: StateFlow<Boolean> = _voiceListening.asStateFlow()

    private val _testCases = MutableStateFlow(initialTestCases())
    val testCases: StateFlow<List<DeviceTestCase>> = _testCases.asStateFlow()

    val selectedMode: StateFlow<ConnectionMode> = connectionManager.selectedMode
    val discoveredTvs: StateFlow<List<DiscoveredTv>> = wifiController.discoveryManager.devices
    val isDiscovering: StateFlow<Boolean> = wifiController.discoveryManager.isDiscovering
    val discoveryError: StateFlow<String?> = wifiController.discoveryManager.lastError
    val pairingState: StateFlow<PairingState> = wifiController.pairingState
    val lastProbe: StateFlow<TvEndpointProbe?> = wifiController.lastProbe

    init {
        refreshHardwareAndNetwork()
    }

    fun refreshHardwareAndNetwork() {
        val report = irController.inspectHardware()
        _irReport.value = report

        val irHealth = when {
            !report.managerAvailable -> HealthIndicator.RED
            !report.hasIrEmitter -> HealthIndicator.GREY
            report.carrierRanges.isEmpty() -> HealthIndicator.YELLOW
            else -> HealthIndicator.GREEN
        }
        val irDetail = when {
            !report.managerAvailable -> "ConsumerIrManager not found"
            !report.hasIrEmitter -> "hasIrEmitter() == false"
            report.carrierRanges.isEmpty() -> "Emitter detected; no carrier ranges reported"
            else -> "Emitter ready (${report.carrierRanges.size} range(s))"
        }
        healthMonitor.updateIrHealth(irHealth, irDetail)

        val wifiConnected = wifiController.isWifiConnected()
        healthMonitor.updateWifiHealth(
            status = if (wifiConnected) HealthIndicator.GREEN else HealthIndicator.RED,
            detail = if (wifiConnected) "Wi-Fi transport active" else "Not connected to Wi-Fi",
        )
        healthMonitor.updateTvConnectionHealth(
            status = HealthIndicator.GREY,
            detail = "No verified Lumio Vision 9 session yet",
        )
        connectionManager.updateAvailability(
            irAvailable = report.managerAvailable && report.hasIrEmitter,
            wifiAvailable = wifiConnected,
        )

        healthMonitor.addLog(
            DiagnosticSeverity.INFO,
            "Diagnostics",
            "Hardware & network refresh complete",
            "IR=${irHealth.label}, Wi-Fi=${if (wifiConnected) "Connected" else "Offline"}",
        )
    }

    fun selectConnectionMode(mode: ConnectionMode) {
        connectionManager.selectMode(mode)
        _remoteFeedback.value = "Mode switched to ${mode.label}. Auto double-send is disabled."
        healthMonitor.addLog(
            DiagnosticSeverity.INFO,
            "ConnectionManager",
            "User selected ${mode.label}",
            "Saved preference; no command re-sent",
        )
    }

    fun transmitCustomIr(
        label: String,
        format: IrCodeFormat,
        frequencyInput: String,
        patternOrProntoInput: String,
    ) {
        val parseResult = when (format) {
            IrCodeFormat.RAW -> IrCodeParser.parseRaw(
                label = label,
                frequencyInput = frequencyInput,
                patternInput = patternOrProntoInput,
            )
            IrCodeFormat.PRONTO_HEX -> IrCodeParser.parseProntoHex(
                label = label,
                prontoInput = patternOrProntoInput,
            )
        }

        if (parseResult is IrCodeParser.ParseResult.Error) {
            _irStatusBanner.value = "Validation error: ${parseResult.message}"
            healthMonitor.recordCommandFailure("IR Parser", parseResult.message)
            return
        }

        val signal = (parseResult as IrCodeParser.ParseResult.Success).signal
        val currentReport = _irReport.value ?: irController.inspectHardware().also { _irReport.value = it }

        viewModelScope.launch {
            val result = irController.transmit(signal, currentReport)
            val entry = when (result) {
                is IrTransmitResult.Transmitted -> {
                    _irStatusBanner.value =
                        "Phone IR transmitted ${signal.frequencyHz} Hz (${signal.patternMicros.size} pulses). " +
                            "Confirm actual TV response separately below!"
                    healthMonitor.recordSuccessfulCommand("IR TX: ${signal.label}")
                    IrTestLogEntry(
                        id = nextIrLogId.getAndIncrement(),
                        signalLabel = signal.label,
                        format = signal.format,
                        frequencyHz = signal.frequencyHz,
                        pulseCount = signal.patternMicros.size,
                        transmitStatus = "TRANSMITTED",
                        transmitSucceeded = true,
                        transmitDetail = "${result.totalDurationMicros} µs total burst",
                        tvResponse = TvVerificationStatus.NOT_TESTED,
                    )
                }
                is IrTransmitResult.Failed -> {
                    _irStatusBanner.value = "TX Failed (${result.code.name}): ${result.message}"
                    healthMonitor.recordCommandFailure("IR Emitter", result.message)
                    IrTestLogEntry(
                        id = nextIrLogId.getAndIncrement(),
                        signalLabel = signal.label,
                        format = signal.format,
                        frequencyHz = signal.frequencyHz,
                        pulseCount = signal.patternMicros.size,
                        transmitStatus = "FAILED (${result.code.name})",
                        transmitSucceeded = false,
                        transmitDetail = result.message,
                        tvResponse = TvVerificationStatus.NOT_TESTED,
                    )
                }
            }
            _irLogs.update { listOf(entry) + it }
        }
    }

    fun markIrTvResponse(entryId: Long, status: TvVerificationStatus, note: String = "") {
        _irLogs.update { list ->
            list.map { item ->
                if (item.id == entryId) item.copy(tvResponse = status, tvNote = note) else item
            }
        }
        healthMonitor.addLog(
            DiagnosticSeverity.INFO,
            "IR Verify",
            "User marked entry #$entryId TV response as ${status.label}",
            note.ifBlank { "Manual real-TV verification" },
        )
    }

    fun clearIrLogs() {
        _irLogs.value = emptyList()
        _irStatusBanner.value = "IR test history cleared."
    }

    fun handleRemoteAction(action: RemoteAction) {
        when (val decision = commandGuard.evaluate(action)) {
            is CommandGuard.GuardDecision.Suppress -> {
                _remoteFeedback.value = decision.reason
                healthMonitor.addLog(
                    DiagnosticSeverity.WARN,
                    "CommandGuard",
                    decision.reason,
                    "Suppressed duplicate command",
                )
                return
            }
            CommandGuard.GuardDecision.Allow -> Unit
        }

        val mode = selectedMode.value
        val message = when (action) {
            RemoteAction.SHORTCUT_NETFLIX ->
                "Netflix launch requires a verified Wi-Fi Android TV V2 pairing session (target package: com.netflix.ninja). Not launched yet."
            RemoteAction.SHORTCUT_YOUTUBE ->
                "YouTube launch requires a verified Wi-Fi Android TV V2 pairing session (target package: com.google.android.youtube.tv). Not launched yet."
            RemoteAction.SHORTCUT_TLDR -> {
                val pkg = _tldrPackageName.value.trim()
                if (pkg.isEmpty()) {
                    "TLDR package name is not configured. Tap the edit/gear icon on TLDR to enter the verified Lumio Vision 9 package name — never invented."
                } else {
                    "TLDR configured ($pkg). Launch requires a verified Wi-Fi Android TV V2 pairing session. Not launched yet."
                }
            }
            RemoteAction.VOICE_SEARCH ->
                "Voice Search requires verified Android TV V2 voice/mic protocol support and an active paired Wi-Fi session. Cannot transmit voice until paired."
            else -> when (mode) {
                ConnectionMode.INFRARED ->
                    "${action.label} blocked: no verified Lumio Vision 9 IR code is loaded yet. Use IR Lab to test documented codes first."
                ConnectionMode.WIFI ->
                    "${action.label} blocked: Lumio Vision 9 Wi-Fi V2 TLS pairing session is not yet verified. Open Wi-Fi tab to discover & probe TV IP."
            }
        }
        _remoteFeedback.value = message
        healthMonitor.addLog(DiagnosticSeverity.WARN, mode.label, message, "Prevented fake success")
    }

    fun saveTldrPackage(packageName: String) {
        val cleaned = packageName.trim()
        _tldrPackageName.value = cleaned
        prefs.edit().putString("tldr_package_name", cleaned).apply()
        _remoteFeedback.value = if (cleaned.isEmpty()) {
            "TLDR package cleared."
        } else {
            "Saved TLDR target package: $cleaned (will launch once Wi-Fi V2 pairing is verified)."
        }
    }

    fun onVoicePermissionResult(granted: Boolean) {
        if (!granted) {
            _voiceListening.value = false
            _remoteFeedback.value = "Microphone permission denied. Voice search requires RECORD_AUDIO permission."
            healthMonitor.addLog(DiagnosticSeverity.WARN, "VoiceSearch", "Microphone permission denied", "Requested only on tap")
            return
        }
        val paired = pairingState.value is PairingState.Paired
        if (!paired) {
            _voiceListening.value = false
            _remoteFeedback.value = "Microphone permission granted, but Lumio Vision 9 is not paired via Wi-Fi V2. Voice audio is NOT sent or faked."
            healthMonitor.addLog(DiagnosticSeverity.WARN, "VoiceSearch", "No paired V2 TV session", "Blocked fake voice search")
            return
        }
        _voiceListening.value = true
        _remoteFeedback.value = "Listening... (supported only when TV protocol accepts voice stream)"
    }

    fun stopVoiceListening() {
        _voiceListening.value = false
    }

    fun startWifiDiscovery() {
        if (!wifiController.isWifiConnected()) {
            _wifiFeedback.value = "Phone is not on Wi-Fi. Connect OnePlus 12 and Lumio Vision 9 to the same Wi-Fi network."
            healthMonitor.updateWifiHealth(HealthIndicator.RED, "Wi-Fi disconnected")
            return
        }
        healthMonitor.updateWifiHealth(HealthIndicator.GREEN, "Wi-Fi connected; scanning mDNS")
        wifiController.discoveryManager.startDiscovery()
        _wifiFeedback.value = "Scanning local network for _androidtvremote2._tcp. services..."
    }

    fun stopWifiDiscovery() {
        wifiController.discoveryManager.stopDiscovery()
        _wifiFeedback.value = "Discovery stopped."
    }

    fun probeTvHost(host: String) {
        viewModelScope.launch {
            healthMonitor.updateTvConnectionHealth(HealthIndicator.YELLOW, "Probing $host...")
            val outcome = recoveryEngine.executeWithSafeRecovery(
                component = "Wi-Fi Probe",
                isIdempotent = true,
                onDiagnostic = { sev, cause, action -> healthMonitor.addLog(sev, "Wi-Fi Probe", cause, action) },
                onRecoveryAttempt = { healthMonitor.recordRecoveryAttempt() },
            ) {
                val probe = wifiController.probeAndSelectHost(host)
                Result.success(probe)
            }

            val probe = outcome.value
            if (probe == null) {
                _wifiFeedback.value = "Probe failed: ${outcome.errorMessage ?: "Unknown error"}"
                healthMonitor.updateTvConnectionHealth(HealthIndicator.RED, "Probe failed")
                return@launch
            }
            _wifiFeedback.value = probe.detail
            healthMonitor.updateTvConnectionHealth(
                status = if (probe.supportsV2Ports) HealthIndicator.YELLOW else HealthIndicator.RED,
                detail = if (probe.supportsV2Ports) {
                    "V2 ports open on ${probe.host} (unpaired)"
                } else {
                    "V2 ports unreachable on ${probe.host}"
                },
            )
        }
    }

    fun submitPairingPin(pin: String) {
        val result = wifiController.submitPairingPin(pin)
        _wifiFeedback.value = result.exceptionOrNull()?.message ?: "PIN check completed."
    }

    fun updateTestCase(id: Int, status: TestResultStatus) {
        _testCases.update { list ->
            list.map { tc ->
                if (tc.id == id) {
                    val detail = when (status) {
                        TestResultStatus.PASS -> "Verified by user on real hardware"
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

    fun buildFullIrReport(): String =
        IrDiagnosticReportBuilder.build(_irReport.value, _irLogs.value)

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
        appendLine("=== LUMIO TV REMOTE REAL-DEVICE TEST REPORT ===")
        testCases.value.forEach { tc ->
            appendLine("${tc.id}. [${tc.status.label}] ${tc.title} (${tc.category}) — ${tc.detail}")
        }
    }

    override fun onCleared() {
        super.onCleared()
        wifiController.cleanup()
    }

    private fun initialTestCases(): List<DeviceTestCase> = listOf(
        DeviceTestCase(1, "App installation", "Core"),
        DeviceTestCase(2, "App startup", "Core"),
        DeviceTestCase(3, "Wi-Fi discovery", "Wi-Fi"),
        DeviceTestCase(4, "TV pairing", "Wi-Fi"),
        DeviceTestCase(5, "Wi-Fi remote commands", "Wi-Fi"),
        DeviceTestCase(6, "IR hardware detection", "IR"),
        DeviceTestCase(7, "IR commands (verified codes only)", "IR"),
        DeviceTestCase(8, "Power (guarded against double-send)", "Remote"),
        DeviceTestCase(9, "Volume Up/Down", "Remote"),
        DeviceTestCase(10, "Mute", "Remote"),
        DeviceTestCase(11, "Navigation (Up/Down/Left/Right/OK)", "Remote"),
        DeviceTestCase(12, "Home and Back", "Remote"),
        DeviceTestCase(13, "Netflix shortcut", "Shortcuts"),
        DeviceTestCase(14, "YouTube shortcut", "Shortcuts"),
        DeviceTestCase(15, "TLDR shortcut (configured package)", "Shortcuts"),
        DeviceTestCase(16, "Voice search (mic permission + protocol)", "Voice"),
        DeviceTestCase(17, "Connection switching (IR ↔ Wi-Fi)", "Connection"),
        DeviceTestCase(18, "Automatic recovery", "Recovery"),
        DeviceTestCase(19, "Reconnection", "Recovery"),
        DeviceTestCase(20, "Application stability", "Stability"),
    )
}
