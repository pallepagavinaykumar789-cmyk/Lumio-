package com.lumio.tvremote.wifi

import java.net.Inet4Address

/**
 * Discovered Android TV / Google TV device on the local Wi-Fi network.
 */
data class DiscoveredTv(
    val serviceName: String,
    val host: String,
    val port: Int,
    val serviceType: String,
    val isLumioMatch: Boolean = serviceName.contains("lumio", ignoreCase = true) ||
        serviceName.contains("vision 9", ignoreCase = true),
)

/**
 * Current pairing state for Android TV Remote Protocol V2 (TLS port 6467).
 */
sealed class PairingState {
    data object Idle : PairingState()
    data class Probing(val host: String) : PairingState()
    data class ReadyForPairing(val host: String, val pairingPortOpen: Boolean, val controlPortOpen: Boolean) : PairingState()
    data class PinRequired(val host: String, val detail: String) : PairingState()
    data class Paired(val host: String) : PairingState()
    data class Error(val host: String, val reason: String) : PairingState()
}

/**
 * High-level Wi-Fi connection probe result.
 * We never claim a TV is fully paired unless the TLS pairing handshake actually succeeds.
 */
data class TvEndpointProbe(
    val host: String,
    val pairingPort6467Reachable: Boolean,
    val remotePort6466Reachable: Boolean,
    val latencyMs: Long?,
    val detail: String,
    val checkedAtEpochMs: Long = System.currentTimeMillis(),
) {
    val supportsV2Ports: Boolean get() = pairingPort6467Reachable || remotePort6466Reachable
}

/**
 * Standard Android KeyEvent codes mapped to TV remote actions.
 * Ref: Android TV Remote Protocol V2 RemoteKeyCode / Android KeyEvent.
 */
enum class TvKeyCode(val label: String, val keyCode: Int) {
    POWER("Power", 26),
    DPAD_UP("Up", 19),
    DPAD_DOWN("Down", 20),
    DPAD_LEFT("Left", 21),
    DPAD_RIGHT("Right", 22),
    DPAD_CENTER("OK", 23),
    BACK("Back", 4),
    HOME("Home", 3),
    SETTINGS("Settings", 176),
    BOOKMARK("Bookmark", 174),
    MENU("Menu", 82),
    PROFILE_SWITCH("Profile", 288),
    TV("TV", 170),
    GUIDE("Live TV Guide", 172),
    SEARCH("Search", 84),
    ASSIST("Assistant", 219),
    VOICE_ASSIST("Voice Assistant", 231),
    ENTER("Enter", 66),
    DEL("Backspace", 67),
    FORWARD_DEL("Delete", 112),
    SPACE("Space", 62),
    VOLUME_UP("Volume Up", 24),
    VOLUME_DOWN("Volume Down", 25),
    VOLUME_MUTE("Mute", 164),
    CHANNEL_UP("Channel Up", 166),
    CHANNEL_DOWN("Channel Down", 167),
    MEDIA_PLAY("Play", 126),
    MEDIA_PAUSE("Pause", 127),
    MEDIA_PLAY_PAUSE("Play/Pause", 85),
    MEDIA_STOP("Stop", 86),
    MEDIA_REWIND("Rewind", 89),
    MEDIA_FAST_FORWARD("Fast Forward", 90),
    TV_INPUT("Input", 178),
    KEY_0("0", 7),
    KEY_1("1", 8),
    KEY_2("2", 9),
    KEY_3("3", 10),
    KEY_4("4", 11),
    KEY_5("5", 12),
    KEY_6("6", 13),
    KEY_7("7", 14),
    KEY_8("8", 15),
    KEY_9("9", 16),
}

object IpAddressValidator {
    fun isValidIpv4OrHostname(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains(" ")) return false
        val ipv4Regex = Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")
        if (ipv4Regex.matches(trimmed)) return true
        // Reject dotted numeric strings (e.g. "999.999.1.1") that are malformed IPv4 addresses.
        if (Regex("^[0-9.]+$").matches(trimmed)) return false
        val hostnameRegex = Regex("^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$")
        return hostnameRegex.matches(trimmed)
    }

    fun isLocalIpv4(address: String): Boolean {
        return try {
            val inet = Inet4Address.getByName(address)
            inet.isSiteLocalAddress || inet.isLoopbackAddress || inet.isLinkLocalAddress
        } catch (_: Exception) {
            false
        }
    }
}
