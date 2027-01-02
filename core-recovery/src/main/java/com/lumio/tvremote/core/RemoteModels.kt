package com.lumio.tvremote.core

enum class ConnectionMode(val label: String) {
    WIFI("Wi-Fi (V2)"),
}

enum class HealthIndicator(val label: String) {
    GREEN("Working"),
    YELLOW("Reconnecting"),
    RED("Error"),
    GREY("Not Paired"),
}

enum class RemoteAction(
    val label: String,
    val isNonIdempotent: Boolean = false,
) {
    POWER("Power", isNonIdempotent = true),
    UP("Up"),
    DOWN("Down"),
    LEFT("Left"),
    RIGHT("Right"),
    OK("OK"),
    BACK("Back"),
    HOME("Home"),
    PROFILE("Profile"),
    LIVE_TV("Live TV"),
    TV_MODE("TV"),
    SETTINGS("Settings"),
    BOOKMARK("Bookmark"),
    MENU("Menu"),
    VOLUME_UP("Volume Up"),
    VOLUME_DOWN("Volume Down"),
    MUTE("Mute", isNonIdempotent = true),
    CHANNEL_UP("Channel Up", isNonIdempotent = true),
    CHANNEL_DOWN("Channel Down", isNonIdempotent = true),
    INPUT("Input/Source"),
    PLAY("Play"),
    PAUSE("Pause"),
    PLAY_PAUSE("Play/Pause", isNonIdempotent = true),
    STOP("Stop"),
    REWIND("Rewind"),
    FAST_FORWARD("Fast Forward"),
    DIGIT_0("0"),
    DIGIT_1("1"),
    DIGIT_2("2"),
    DIGIT_3("3"),
    DIGIT_4("4"),
    DIGIT_5("5"),
    DIGIT_6("6"),
    DIGIT_7("7"),
    DIGIT_8("8"),
    DIGIT_9("9"),
    SHORTCUT_YOUTUBE("YouTube"),
    SHORTCUT_NETFLIX("Netflix"),
    SHORTCUT_PRIME("Prime Video"),
    SHORTCUT_TLDR("TLDR"),
    VOICE_SEARCH("Voice Search"),
}

enum class DiagnosticSeverity {
    INFO,
    WARN,
    ERROR,
    RECOVERY,
}

data class DiagnosticLogEntry(
    val id: Long,
    val timestampEpochMs: Long,
    val severity: DiagnosticSeverity,
    val component: String,
    val cause: String,
    val actionTaken: String,
)

data class HealthSnapshot(
    val wifiStatus: HealthIndicator = HealthIndicator.GREY,
    val wifiDetail: String = "Not checked",
    val tvConnectionStatus: HealthIndicator = HealthIndicator.GREY,
    val tvDetail: String = "Not paired",
    val commandResponseStatus: HealthIndicator = HealthIndicator.GREY,
    val memoryUsedMb: Double = 0.0,
    val memoryMaxMb: Double = 0.0,
    val errorCount: Int = 0,
    val recoveryAttemptCount: Int = 0,
    val lastSuccessfulCommand: String? = null,
    val lastSuccessfulCommandAtMs: Long? = null,
)

enum class TestResultStatus(val label: String) {
    PASS("PASS"),
    FAIL("FAIL"),
    NOT_TESTED("NOT TESTED"),
}

data class DeviceTestCase(
    val id: Int,
    val title: String,
    val category: String,
    val status: TestResultStatus = TestResultStatus.NOT_TESTED,
    val detail: String = "Awaiting real hardware test",
)
