package com.lumio.tvremote.wifi

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Discovers Android TV / Google TV devices on the local Wi-Fi network using Android's NsdManager.
 *
 * Improvements in v0.9.1:
 * - Holds a Wi-Fi MulticastLock safely while scanning so mDNS multicast isn't dropped by Android.
 * - Prefers IPv4 addresses (avoids IPv6 link-local connection aborts).
 * - Deduplicates by serviceName AND updates DHCP IP addresses in place instead of keeping stale IPs.
 * - Cleans up MulticastLock and listener safely on stop.
 */
class TvDiscoveryManager(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var multicastLock: WifiManager.MulticastLock? = null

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

        _lastError.value = null
        acquireMulticastLock()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _isDiscovering.value = true
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                val type = service.serviceType.orEmpty()
                if (!type.contains("androidtvremote2", ignoreCase = true)) return
                resolveTvService(manager, service)
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                val lostName = service.serviceName.orEmpty()
                if (lostName.isNotBlank()) {
                    _devices.update { list -> list.filterNot { it.serviceName == lostName } }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _isDiscovering.value = false
                active.set(false)
                releaseMulticastLock()
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isDiscovering.value = false
                active.set(false)
                releaseMulticastLock()
                _lastError.value = "Discovery start failed (code $errorCode). Ensure Wi-Fi is connected."
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isDiscovering.value = false
                active.set(false)
                releaseMulticastLock()
                _lastError.value = "Discovery stop failed (code $errorCode)."
            }
        }

        discoveryListener = listener
        try {
            manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            active.set(false)
            _isDiscovering.value = false
            releaseMulticastLock()
            _lastError.value = "Discovery exception: ${e.message ?: e::class.java.simpleName}"
        }
    }

    private fun resolveTvService(manager: NsdManager, service: NsdServiceInfo) {
        try {
            @Suppress("DEPRECATION")
            manager.resolveService(service, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    if (errorCode != NsdManager.FAILURE_ALREADY_ACTIVE) {
                        _lastError.value = "Failed to resolve ${serviceInfo.serviceName} (error $errorCode)"
                    }
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val host = extractPreferredIpv4(serviceInfo) ?: return
                    val name = serviceInfo.serviceName.orEmpty().trim()
                    val discovered = DiscoveredTv(
                        serviceName = name,
                        host = host,
                        port = serviceInfo.port,
                        serviceType = serviceInfo.serviceType.orEmpty(),
                    )
                    _devices.update { current ->
                        // Deduplicate by serviceName (updating IP in place on DHCP change) OR by host:port.
                        val filtered = current.filterNot {
                            (name.isNotBlank() && it.serviceName.equals(name, ignoreCase = true)) ||
                                (it.host == discovered.host && it.port == discovered.port)
                        }
                        (filtered + discovered).sortedByDescending { it.isLumioMatch }
                    }
                }
            })
        } catch (e: Exception) {
            _lastError.value = "Resolve error: ${e.message ?: e::class.java.simpleName}"
        }
    }

    private fun extractPreferredIpv4(serviceInfo: NsdServiceInfo): String? {
        val candidates: List<InetAddress> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            serviceInfo.hostAddresses
        } else {
            @Suppress("DEPRECATION")
            listOfNotNull(serviceInfo.host)
        }
        val ipv4 = candidates.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        return ipv4?.hostAddress ?: candidates.firstOrNull { !it.isLoopbackAddress }?.hostAddress
    }

    private fun acquireMulticastLock() {
        try {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("lumio_tv_mdns_lock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null && active.compareAndSet(true, false)) {
            try {
                nsdManager?.stopServiceDiscovery(listener)
            } catch (_: Exception) {
                // Already stopped or unregistered.
            }
        } else {
            active.set(false)
        }
        releaseMulticastLock()
        _isDiscovering.value = false
    }

    companion object {
        const val ANDROID_TV_REMOTE_V2_SERVICE = "_androidtvremote2._tcp."
    }
}
