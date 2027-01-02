package com.lumio.tvremote.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates Wi-Fi availability checks, mDNS discovery, port probing,
 * Android TV Remote Protocol V2 pairing (6467), credential pinning,
 * persistent control socket (6466), live TV telemetry, and IME text entry.
 */
class WifiRemoteController(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    val discoveryManager = TvDiscoveryManager(appContext)
    private val protocolProbe = AndroidTvProtocolV2()
    private val identity by lazy { SelfSignedCertHelper.loadOrCreateIdentity(appContext) }
    private val v2Client by lazy { AndroidTvV2Client(identity) }

    private val _pairingState = MutableStateFlow<PairingState>(
        if (hasSavedPairing()) PairingState.Paired(getSavedPairedHost()) else PairingState.Idle,
    )
    val pairingState: StateFlow<PairingState> = _pairingState.asStateFlow()

    private val _lastProbe = MutableStateFlow<TvEndpointProbe?>(null)
    val lastProbe: StateFlow<TvEndpointProbe?> = _lastProbe.asStateFlow()

    private val _targetHost = MutableStateFlow(getSavedPairedHost())
    val targetHost: StateFlow<String> = _targetHost.asStateFlow()

    private val _pairedHost = MutableStateFlow(getSavedPairedHost())
    val pairedHost: StateFlow<String> = _pairedHost.asStateFlow()

    private val _pairedName = MutableStateFlow(prefs.getString(KEY_PAIRED_NAME, "Lumio Vision 9").orEmpty())
    val pairedName: StateFlow<String> = _pairedName.asStateFlow()

    private val _pairedMdnsName = MutableStateFlow(prefs.getString(KEY_PAIRED_MDNS_NAME, "").orEmpty())
    val pairedMdnsName: StateFlow<String> = _pairedMdnsName.asStateFlow()

    private val _controlConnected = MutableStateFlow(false)
    val controlConnected: StateFlow<Boolean> = _controlConnected.asStateFlow()

    private val _controlReady = MutableStateFlow(false)
    val controlReady: StateFlow<Boolean> = _controlReady.asStateFlow()

    private val _lastProtocolEvent = MutableStateFlow<String?>(null)
    val lastProtocolEvent: StateFlow<String?> = _lastProtocolEvent.asStateFlow()

    private val _currentAppPackage = MutableStateFlow<String?>(null)
    val currentAppPackage: StateFlow<String?> = _currentAppPackage.asStateFlow()

    private val _volumeState = MutableStateFlow<AndroidTvV2Client.VolumeState?>(null)
    val volumeState: StateFlow<AndroidTvV2Client.VolumeState?> = _volumeState.asStateFlow()

    private val _imeState = MutableStateFlow(AndroidTvV2Client.ImeState(focused = false))
    val imeState: StateFlow<AndroidTvV2Client.ImeState> = _imeState.asStateFlow()

    private val _tvVoiceSupported = MutableStateFlow(false)
    val tvVoiceSupported: StateFlow<Boolean> = _tvVoiceSupported.asStateFlow()

    private val _tvSystemInfo = MutableStateFlow(AndroidTvV2Client.TvSystemInfo())
    val tvSystemInfo: StateFlow<AndroidTvV2Client.TvSystemInfo> = _tvSystemInfo.asStateFlow()

    private val _credentialRejected = MutableStateFlow(false)
    val credentialRejected: StateFlow<Boolean> = _credentialRejected.asStateFlow()

    private var onUnexpectedDisconnect: ((reason: String) -> Unit)? = null
    private var onRemoteError: ((detail: String) -> Unit)? = null
    private var onVoiceSessionBegin: ((sessionId: Int) -> Unit)? = null
    private var onVoiceSessionEnd: ((sessionId: Int) -> Unit)? = null
    private var wifiCallback: ConnectivityManager.NetworkCallback? = null

    fun setDisconnectListener(listener: (reason: String) -> Unit) {
        onUnexpectedDisconnect = listener
    }

    fun setRemoteErrorListener(listener: (detail: String) -> Unit) {
        onRemoteError = listener
    }

    fun setVoiceSessionListeners(
        onBegin: (sessionId: Int) -> Unit,
        onEnd: (sessionId: Int) -> Unit,
    ) {
        onVoiceSessionBegin = onBegin
        onVoiceSessionEnd = onEnd
    }

    fun getActiveWifiNetwork(): Network? {
        val cm = connectivityManager ?: return null
        val active = cm.activeNetwork
        if (active != null && cm.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            return active
        }
        @Suppress("DEPRECATION")
        return cm.allNetworks.firstOrNull { net ->
            cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    fun isWifiConnected(): Boolean = getActiveWifiNetwork() != null

    fun getSavedPairedHost(): String = prefs.getString(KEY_PAIRED_HOST, "").orEmpty()

    private fun getSavedServerCertSha256(): String {
        val enc = prefs.getString(KEY_SERVER_CERT_SHA256_ENC, "").orEmpty()
        if (enc.isNotBlank()) {
            CredentialVault.decryptString(enc)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        // Seamless one-time migration from legacy plaintext preference
        val legacy = prefs.getString(KEY_SERVER_CERT_SHA256, "").orEmpty()
        if (legacy.isNotBlank()) {
            saveServerCertSha256(legacy)
            return legacy
        }
        return ""
    }

    private fun saveServerCertSha256(sha256Hex: String) {
        val enc = CredentialVault.encryptString(sha256Hex)
        val editor = prefs.edit()
        if (enc != null) {
            editor.putString(KEY_SERVER_CERT_SHA256_ENC, enc)
            editor.remove(KEY_SERVER_CERT_SHA256)
        } else {
            editor.putString(KEY_SERVER_CERT_SHA256, sha256Hex)
        }
        editor.apply()
    }

    fun hasSavedPairing(): Boolean =
        getSavedPairedHost().isNotBlank() && getSavedServerCertSha256().isNotBlank()

    suspend fun probeAndSelectHost(host: String): TvEndpointProbe {
        val clean = host.trim()
        _targetHost.value = clean
        _pairingState.value = PairingState.Probing(clean)

        val probe = protocolProbe.probeEndpoint(clean, getActiveWifiNetwork())
        _lastProbe.value = probe

        _pairingState.value = if (probe.supportsV2Ports) {
            PairingState.ReadyForPairing(
                host = clean,
                pairingPortOpen = probe.pairingPort6467Reachable,
                controlPortOpen = probe.remotePort6466Reachable,
            )
        } else {
            PairingState.Error(host = clean, reason = probe.detail)
        }
        return probe
    }

    suspend fun startPairing(
        host: String = _targetHost.value,
        mdnsName: String? = null,
    ): Result<AndroidTvV2Client.PairingStartResult> {
        val clean = host.trim()
        if (clean.isBlank()) {
            val err = IllegalArgumentException("No TV discovered yet. Ensure your Lumio TV is ON and on the same Wi-Fi.")
            _pairingState.value = PairingState.Error("", err.message!!)
            return Result.failure(err)
        }
        _targetHost.value = clean
        _pairingState.value = PairingState.Probing(clean)

        val result = v2Client.startPairing(clean, getActiveWifiNetwork())
        result.onSuccess { started ->
            val editor = prefs.edit().putString(KEY_PAIRED_NAME, started.serverName)
            if (!mdnsName.isNullOrBlank()) {
                editor.putString(KEY_PAIRED_MDNS_NAME, mdnsName.trim())
                _pairedMdnsName.value = mdnsName.trim()
            }
            editor.apply()
            _pairedName.value = started.serverName
            _pairingState.value = PairingState.PinRequired(
                host = started.host,
                detail = "Pairing PIN is now displayed on ${started.serverName}. Enter the 6-character hex code below.",
            )
        }.onFailure { err ->
            _pairingState.value = PairingState.Error(
                host = clean,
                reason = err.message ?: "Unable to start TLS pairing on port 6467.",
            )
        }
        return result
    }

    suspend fun submitPairingPin(pin: String): Result<String> {
        val host = _targetHost.value
        if (host.isBlank()) {
            return Result.failure(IllegalStateException("Select a discovered TV first."))
        }
        val result = v2Client.submitPairingPin(pin)
        result.onSuccess { serverSha256 ->
            prefs.edit().putString(KEY_PAIRED_HOST, host).apply()
            saveServerCertSha256(serverSha256)
            _pairedHost.value = host
            _credentialRejected.value = false
            _pairingState.value = PairingState.Paired(host)
            connectControl(host)
        }.onFailure { err ->
            _pairingState.value = PairingState.PinRequired(
                host = host,
                detail = err.message ?: "PIN verification failed.",
            )
        }
        return result
    }

    fun registerWifiNetworkCallback(
        onWifiAvailable: () -> Unit,
        onWifiLost: () -> Unit,
    ) {
        val cm = connectivityManager ?: return
        unregisterWifiNetworkCallback()
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onWifiAvailable()
            override fun onLost(network: Network) = onWifiLost()
        }
        wifiCallback = callback
        try {
            cm.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
            wifiCallback = null
        }
    }

    fun unregisterWifiNetworkCallback() {
        val cb = wifiCallback ?: return
        wifiCallback = null
        try {
            connectivityManager?.unregisterNetworkCallback(cb)
        } catch (_: Exception) {
        }
    }

    fun updatePairedHost(newHost: String, mdnsName: String? = null) {
        val clean = newHost.trim()
        if (clean.isBlank() || !hasSavedPairing()) return
        val editor = prefs.edit().putString(KEY_PAIRED_HOST, clean)
        if (!mdnsName.isNullOrBlank()) {
            editor.putString(KEY_PAIRED_MDNS_NAME, mdnsName.trim())
            _pairedMdnsName.value = mdnsName.trim()
        }
        editor.apply()
        _pairedHost.value = clean
        _targetHost.value = clean
    }

    suspend fun connectControl(host: String = _pairedHost.value): Result<Unit> {
        val clean = host.trim()
        if (clean.isBlank()) {
            return Result.failure(IllegalStateException("No paired TV host saved yet."))
        }
        val pinned = getSavedServerCertSha256().takeIf { it.isNotBlank() }
        val result = v2Client.connectControl(
            host = clean,
            pinnedServerSha256Hex = pinned,
            wifiNetwork = getActiveWifiNetwork(),
            callbacks = AndroidTvV2Client.ControlCallbacks(
                onConnected = {
                    _controlConnected.value = true
                    _controlReady.value = false
                    _pairingState.value = PairingState.Paired(it)
                    _lastProtocolEvent.value = "Authenticating with TV…"
                },
                onReady = {
                    _credentialRejected.value = false
                    _controlConnected.value = true
                    _controlReady.value = true
                    _pairingState.value = PairingState.Paired(it)
                    _lastProtocolEvent.value = "ONLINE"
                },
                onDisconnected = { reason ->
                    _controlConnected.value = false
                    _controlReady.value = false
                    _imeState.value = AndroidTvV2Client.ImeState(focused = false)
                    _lastProtocolEvent.value = "Offline ($reason)"
                    if (hasSavedPairing()) {
                        _pairingState.value = PairingState.Paired(getSavedPairedHost())
                    }
                    onUnexpectedDisconnect?.invoke(reason)
                },
                onEvent = { msg ->
                    _lastProtocolEvent.value = msg
                },
                onCurrentApp = { pkg ->
                    _currentAppPackage.value = pkg
                },
                onTvSystemInfoChanged = { info ->
                    _tvSystemInfo.value = info
                },
                onVolumeChanged = { vol ->
                    _volumeState.value = vol
                },
                onImeStateChanged = { ime ->
                    _imeState.value = ime
                },
                onRemoteError = { detail ->
                    onRemoteError?.invoke(detail)
                },
                onVoiceBegin = { sid ->
                    onVoiceSessionBegin?.invoke(sid)
                },
                onVoiceEnd = { sid ->
                    onVoiceSessionEnd?.invoke(sid)
                },
                onVoiceSupported = { supported ->
                    _tvVoiceSupported.value = supported
                },
            ),
        )
        result.onFailure { err ->
            if (isCredentialRejection(err)) {
                _credentialRejected.value = true
                _pairingState.value = PairingState.Error(
                    host = clean,
                    reason = "TV certificate changed or rejected saved pairing. Please re-pair once.",
                )
            }
        }
        return result
    }

    suspend fun sendKey(keyCode: TvKeyCode): Result<Unit> = v2Client.sendKey(keyCode.keyCode)

    suspend fun launchAppLink(appLink: String): Result<Unit> = v2Client.launchAppLink(appLink)

    suspend fun sendVoiceBegin(sessionId: Int): Result<Unit> = v2Client.sendVoiceBegin(sessionId)

    suspend fun sendVoicePayload(sessionId: Int, samples: ByteArray): Result<Unit> =
        v2Client.sendVoicePayload(sessionId, samples)

    suspend fun sendVoiceEnd(sessionId: Int): Result<Unit> = v2Client.sendVoiceEnd(sessionId)

    suspend fun sendText(
        text: String,
        replaceExisting: Boolean = false,
    ): Result<AndroidTvV2Client.TextDeliveryResult> = v2Client.sendText(text, replaceExisting)

    suspend fun sendTextViaKeyFallback(text: String): Result<AndroidTvV2Client.TextDeliveryResult> =
        v2Client.sendTextViaKeyFallback(text)

    suspend fun clearFocusedText(knownTextLengthHint: Int = 0): Result<String> =
        v2Client.clearFocusedText(knownTextLengthHint)

    fun isImeFieldFocused(): Boolean = v2Client.isImeFieldFocused()
    fun hasImeCounter(): Boolean = v2Client.hasImeCounter()

    fun isControlHealthy(): Boolean = _controlReady.value && v2Client.isControlHealthy()

    /**
     * Closes a silent/half-open control socket after screen lock without clearing saved pairing.
     */
    fun disconnectStaleControl() {
        v2Client.closeControl()
        _controlConnected.value = false
        _controlReady.value = false
        _imeState.value = AndroidTvV2Client.ImeState(focused = false)
        _tvSystemInfo.value = AndroidTvV2Client.TvSystemInfo()
    }

    fun forgetPairing() {
        v2Client.closeAll()
        prefs.edit()
            .remove(KEY_PAIRED_HOST)
            .remove(KEY_PAIRED_NAME)
            .remove(KEY_PAIRED_MDNS_NAME)
            .remove(KEY_SERVER_CERT_SHA256)
            .remove(KEY_SERVER_CERT_SHA256_ENC)
            .apply()
        _pairedHost.value = ""
        _pairedName.value = "Lumio Vision 9"
        _pairedMdnsName.value = ""
        _currentAppPackage.value = null
        _volumeState.value = null
        _imeState.value = AndroidTvV2Client.ImeState(focused = false)
        _tvSystemInfo.value = AndroidTvV2Client.TvSystemInfo()
        _controlConnected.value = false
        _controlReady.value = false
        _credentialRejected.value = false
        _pairingState.value = PairingState.Idle
    }

    fun cleanup() {
        unregisterWifiNetworkCallback()
        discoveryManager.stopDiscovery()
        v2Client.closeAll()
        _controlConnected.value = false
        _controlReady.value = false
    }

    companion object {
        private const val PREFS_NAME = "lumio_wifi_v2_prefs"
        private const val KEY_PAIRED_HOST = "paired_host"
        private const val KEY_PAIRED_NAME = "paired_name"
        private const val KEY_PAIRED_MDNS_NAME = "paired_mdns_name"
        private const val KEY_SERVER_CERT_SHA256 = "paired_server_cert_sha256"
        private const val KEY_SERVER_CERT_SHA256_ENC = "paired_server_cert_sha256_enc"

        fun isCredentialRejection(error: Throwable?): Boolean {
            if (error == null) return false
            val msg = (error.message.orEmpty() + " " + (error.cause?.message.orEmpty())).lowercase()
            return error is java.security.cert.CertificateException ||
                error.cause is java.security.cert.CertificateException ||
                msg.contains("certificate changed") ||
                msg.contains("bad_certificate") ||
                msg.contains("unknown_ca")
        }
    }
}
