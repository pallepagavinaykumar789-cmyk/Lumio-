package com.lumio.tvremote.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates Wi-Fi availability checks, mDNS discovery, manual IP endpoint probing,
 * and pairing state for Lumio Vision 9.
 */
class WifiRemoteController(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    val discoveryManager = TvDiscoveryManager(appContext)
    private val protocolV2 = AndroidTvProtocolV2()

    private val _pairingState = MutableStateFlow<PairingState>(PairingState.Idle)
    val pairingState: StateFlow<PairingState> = _pairingState.asStateFlow()

    private val _lastProbe = MutableStateFlow<TvEndpointProbe?>(null)
    val lastProbe: StateFlow<TvEndpointProbe?> = _lastProbe.asStateFlow()

    private val _targetHost = MutableStateFlow("")
    val targetHost: StateFlow<String> = _targetHost.asStateFlow()

    fun isWifiConnected(): Boolean {
        val cm = connectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    suspend fun probeAndSelectHost(host: String): TvEndpointProbe {
        val clean = host.trim()
        _targetHost.value = clean
        _pairingState.value = PairingState.Probing(clean)

        val probe = protocolV2.probeEndpoint(clean)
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
     * Validates pairing PIN format locally; refuses to fabricate a paired session
     * until full TLS certificate + protobuf pairing exchange is verified on the live TV.
     */
    fun submitPairingPin(pin: String): Result<String> {
        val trimmed = pin.trim().uppercase()
        val host = _targetHost.value
        if (host.isBlank()) {
            return Result.failure(IllegalStateException("Select or probe a TV IP address first."))
        }
        if (!trimmed.matches(Regex("^[0-9A-F]{6}$"))) {
            return Result.failure(IllegalArgumentException("Pairing code must be a 6-character hex PIN from the TV screen."))
        }
        val msg = "PIN format valid ($trimmed). Live TLS client-cert + protobuf PairingMessage handshake is not yet verified against Lumio Vision 9; session remains UNPAIRED."
        _pairingState.value = PairingState.PinRequired(host = host, detail = msg)
        return Result.failure(UnsupportedOperationException(msg))
    }

    fun cleanup() {
        discoveryManager.stopDiscovery()
    }
}
