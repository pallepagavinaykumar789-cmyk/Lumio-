package com.lumio.tvremote.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates Wi-Fi availability checks, mDNS discovery, port probing,
 * Android TV Remote Protocol V2 pairing (6467), credential pinning,
 * and persistent control socket (6466).
 *
 * Pairing credentials are NEVER erased on transient socket/network disconnects.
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

    private val _controlConnected = MutableStateFlow(false)
    val controlConnected: StateFlow<Boolean> = _controlConnected.asStateFlow()

    private val _lastProtocolEvent = MutableStateFlow<String?>(null)
    val lastProtocolEvent: StateFlow<String?> = _lastProtocolEvent.asStateFlow()

    private var onUnexpectedDisconnect: ((reason: String) -> Unit)? = null

    fun setDisconnectListener(listener: (reason: String) -> Unit) {
        onUnexpectedDisconnect = listener
    }

    fun isWifiConnected(): Boolean {
        val cm = connectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun getSavedPairedHost(): String = prefs.getString(KEY_PAIRED_HOST, "").orEmpty()

    fun hasSavedPairing(): Boolean =
        getSavedPairedHost().isNotBlank() &&
            prefs.getString(KEY_SERVER_CERT_SHA256, "").orEmpty().isNotBlank()

    suspend fun probeAndSelectHost(host: String): TvEndpointProbe {
        val clean = host.trim()
        _targetHost.value = clean
        _pairingState.value = PairingState.Probing(clean)

        val probe = protocolProbe.probeEndpoint(clean)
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

    /**
     * Initiates real TLS pairing on port 6467 so the Lumio Vision 9 displays its 6-character hex PIN.
     */
    suspend fun startPairing(host: String = _targetHost.value): Result<AndroidTvV2Client.PairingStartResult> {
        val clean = host.trim()
        if (clean.isBlank()) {
            val err = IllegalArgumentException("Enter or select the TV IP address first.")
            _pairingState.value = PairingState.Error("", err.message!!)
            return Result.failure(err)
        }
        _targetHost.value = clean
        _pairingState.value = PairingState.Probing(clean)

        val result = v2Client.startPairing(clean)
        result.onSuccess { started ->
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

    /**
     * Verifies the 6-character hex PIN via SHA-256 secret exchange,
     * saves the pinned TV certificate fingerprint permanently, and connects to control port 6466.
     */
    suspend fun submitPairingPin(pin: String): Result<String> {
        val host = _targetHost.value
        if (host.isBlank()) {
            return Result.failure(IllegalStateException("Select or probe a TV IP address first."))
        }
        val result = v2Client.submitPairingPin(pin)
        result.onSuccess { serverSha256 ->
            prefs.edit()
                .putString(KEY_PAIRED_HOST, host)
                .putString(KEY_SERVER_CERT_SHA256, serverSha256)
                .apply()
            _pairedHost.value = host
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

    /**
     * Opens the persistent mutual-TLS control channel on port 6466 using the saved pinned TV cert.
     * Preserves PairingState.Paired so transient disconnects never spam the pairing screen.
     */
    suspend fun connectControl(host: String = _pairedHost.value): Result<Unit> {
        val clean = host.trim()
        if (clean.isBlank()) {
            return Result.failure(IllegalStateException("No paired TV host saved yet."))
        }
        val pinned = prefs.getString(KEY_SERVER_CERT_SHA256, null)
        return v2Client.connectControl(
            host = clean,
            pinnedServerSha256Hex = pinned,
            callbacks = AndroidTvV2Client.ControlCallbacks(
                onConnected = {
                    _controlConnected.value = true
                    _pairingState.value = PairingState.Paired(it)
                    _lastProtocolEvent.value = "Connected to $it:6466"
                },
                onDisconnected = { reason ->
                    _controlConnected.value = false
                    _lastProtocolEvent.value = "Disconnected: $reason"
                    // Keep saved pairing status intact — never revert to Idle/Pairing screen!
                    if (hasSavedPairing()) {
                        _pairingState.value = PairingState.Paired(getSavedPairedHost())
                    }
                    onUnexpectedDisconnect?.invoke(reason)
                },
                onEvent = { msg ->
                    _lastProtocolEvent.value = msg
                },
            ),
        )
    }

    suspend fun sendKey(keyCode: TvKeyCode): Result<Unit> = v2Client.sendKey(keyCode.keyCode)

    suspend fun launchAppLink(appLink: String): Result<Unit> = v2Client.launchAppLink(appLink)

    fun forgetPairing() {
        v2Client.closeAll()
        prefs.edit().remove(KEY_PAIRED_HOST).remove(KEY_SERVER_CERT_SHA256).apply()
        _pairedHost.value = ""
        _controlConnected.value = false
        _pairingState.value = PairingState.Idle
    }

    fun cleanup() {
        discoveryManager.stopDiscovery()
        v2Client.closeAll()
        _controlConnected.value = false
    }

    companion object {
        private const val PREFS_NAME = "lumio_wifi_v2_prefs"
        private const val KEY_PAIRED_HOST = "paired_host"
        private const val KEY_SERVER_CERT_SHA256 = "paired_server_cert_sha256"
    }
}
