package com.lumio.tvremote.wifi

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Discovers Android TV / Google TV devices on the local Wi-Fi network using Android's NsdManager.
 *
 * Service type: `_androidtvremote2._tcp.` (Android TV Remote Protocol V2).
 */
class TvDiscoveryManager(context: Context) {

    private val nsdManager: NsdManager? =
        context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val _devices = MutableStateFlow<List<DiscoveredTv>>(emptyList())
    val devices: StateFlow<List<DiscoveredTv>> = _devices.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val active = AtomicBoolean(false)
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    fun startDiscovery(serviceType: String = ANDROID_TV_REMOTE_V2_SERVICE) {
        val manager = nsdManager
        if (manager == null) {
            _lastError.value = "NsdManager service unavailable on this device."
            return
        }
        if (!active.compareAndSet(false, true)) return

        _devices.value = emptyList()
        _lastError.value = null

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _isDiscovering.value = true
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                try {
                    @Suppress("DEPRECATION")
                    manager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                            _lastError.value = "Failed to resolve ${serviceInfo.serviceName} (error $errorCode)"
                        }

                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = serviceInfo.host?.hostAddress ?: return
                            val discovered = DiscoveredTv(
                                serviceName = serviceInfo.serviceName.orEmpty(),
                                host = host,
                                port = serviceInfo.port,
                                serviceType = serviceInfo.serviceType.orEmpty(),
                            )
                            _devices.update { current ->
                                if (current.any { it.host == discovered.host && it.port == discovered.port }) {
                                    current
                                } else {
                                    (current + discovered).sortedByDescending { it.isLumioMatch }
                                }
                            }
                        }
                    })
                } catch (e: Exception) {
                    _lastError.value = "Resolve error: ${e.message ?: e::class.java.simpleName}"
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _devices.update { list -> list.filterNot { it.serviceName == service.serviceName } }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _isDiscovering.value = false
                active.set(false)
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isDiscovering.value = false
                active.set(false)
                _lastError.value = "Discovery start failed (code $errorCode). Ensure Wi-Fi is connected."
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isDiscovering.value = false
                active.set(false)
                _lastError.value = "Discovery stop failed (code $errorCode)."
            }
        }

        discoveryListener = listener
        try {
            manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            active.set(false)
            _isDiscovering.value = false
            _lastError.value = "Discovery exception: ${e.message ?: e::class.java.simpleName}"
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        if (active.compareAndSet(true, false)) {
            try {
                nsdManager?.stopServiceDiscovery(listener)
            } catch (_: Exception) {
                // Already stopped or unregistered.
            }
        }
        _isDiscovering.value = false
    }

    companion object {
        const val ANDROID_TV_REMOTE_V2_SERVICE = "_androidtvremote2._tcp."
    }
}
