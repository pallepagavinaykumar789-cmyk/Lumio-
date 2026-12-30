package com.lumio.tvremote.wifi

import android.net.Network
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Android TV Remote Protocol V2 endpoint probe.
 *
 * Ports defined by Android TV Remote Protocol V2:
 * - 6467 (TLS): Pairing service (6-character hex PIN shown on TV screen)
 * - 6466 (TLS): Remote control service (protobuf key events after pairing)
 *
 * Uses active Wi-Fi Network binding when available so Android (e.g. OnePlus OxygenOS)
 * never aborts or routes LAN sockets over cellular/VPN.
 */
class AndroidTvProtocolV2(
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
) {

    suspend fun probeEndpoint(
        host: String,
        wifiNetwork: Network? = null,
    ): TvEndpointProbe = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (!IpAddressValidator.isValidIpv4OrHostname(cleanHost)) {
            return@withContext TvEndpointProbe(
                host = cleanHost,
                pairingPort6467Reachable = false,
                remotePort6466Reachable = false,
                latencyMs = null,
                detail = "Invalid IP address or hostname format.",
            )
        }

        val startMs = System.currentTimeMillis()
        val pairingRes = checkTcpPort(cleanHost, PAIRING_PORT, wifiNetwork)
        val controlRes = checkTcpPort(cleanHost, REMOTE_CONTROL_PORT, wifiNetwork)
        val elapsed = System.currentTimeMillis() - startMs

        val detail = when {
            pairingRes.open && controlRes.open ->
                "Both Android TV Remote V2 ports (6467 pairing, 6466 control) are reachable. Ready for TLS handshake."
            pairingRes.open ->
                "Pairing port 6467 reachable; control port 6466 closed (${controlRes.errorReason ?: "unreachable"})."
            controlRes.open ->
                "Control port 6466 reachable; pairing port 6467 closed (${pairingRes.errorReason ?: "unreachable"})."
            else -> {
                val reason = pairingRes.errorReason ?: controlRes.errorReason ?: "no response"
                "Neither port 6467 nor 6466 responded ($reason). Check: (1) TV is fully awake (not standby), (2) VPN is OFF on phone, (3) router Guest Wi-Fi / AP isolation is OFF, (4) Android TV Remote Service is enabled on TV."
            }
        }

        TvEndpointProbe(
            host = cleanHost,
            pairingPort6467Reachable = pairingRes.open,
            remotePort6466Reachable = controlRes.open,
            latencyMs = if (pairingRes.open || controlRes.open) elapsed else null,
            detail = detail,
        )
    }

    private data class PortCheckResult(val open: Boolean, val errorReason: String? = null)

    private fun checkTcpPort(host: String, port: Int, wifiNetwork: Network?): PortCheckResult {
        val socket = Socket()
        return try {
            val targetAddr = resolvePreferredIpv4(host)
            wifiNetwork?.bindSocket(socket)
            socket.connect(InetSocketAddress(targetAddr, port), connectTimeoutMs)
            PortCheckResult(open = true)
        } catch (e: Exception) {
            PortCheckResult(open = false, errorReason = classifySocketError(e, host, port))
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val PAIRING_PORT = 6467
        const val REMOTE_CONTROL_PORT = 6466
        const val DEFAULT_CONNECT_TIMEOUT_MS = 3_500

        fun resolvePreferredIpv4(host: String): InetAddress {
            val all = InetAddress.getAllByName(host)
            return all.firstOrNull { it is Inet4Address } ?: all.first()
        }

        fun classifySocketError(e: Throwable, host: String, port: Int): String {
            val msg = e.message.orEmpty()
            val lower = msg.lowercase()
            return when {
                e is SocketTimeoutException ->
                    "Connection timed out on $host:$port (TV standby, firewall, or Wi-Fi isolation)."
                e is UnknownHostException ->
                    "Cannot resolve TV address '$host'."
                lower.contains("software caused connection abort") || lower.contains("econnaborted") ->
                    "Connection aborted by network/OS ($host:$port). Turn off VPN/Private DNS and keep phone on the same Wi-Fi."
                lower.contains("connection refused") || (e is ConnectException && lower.contains("refused")) ->
                    "TV refused connection on port $port (Android TV Remote Service may be stopped or restarting)."
                lower.contains("no route to host") || lower.contains("ehostunreach") || lower.contains("enetunreach") ->
                    "No route to TV ($host:$port). Check same Wi-Fi subnet and router AP/client isolation."
                e is SocketException ->
                    "Network socket error on $host:$port: ${msg.ifBlank { e::class.java.simpleName }}"
                else ->
                    "${e::class.java.simpleName}: ${msg.ifBlank { "connection failed" }}"
            }
        }
    }
}
