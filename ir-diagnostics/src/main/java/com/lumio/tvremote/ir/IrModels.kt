package com.lumio.tvremote.ir

/**
 * A single supported carrier frequency range reported by Android's ConsumerIrManager.
 */
data class FrequencyRange(
    val minHz: Int,
    val maxHz: Int,
) {
    fun contains(frequencyHz: Int): Boolean = frequencyHz in minHz..maxHz

    fun formatReadable(): String = "${minHz} Hz – ${maxHz} Hz"
}

/**
 * Full hardware capability snapshot read directly from the device's ConsumerIrManager.
 */
data class IrHardwareReport(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val managerAvailable: Boolean,
    val hasIrEmitter: Boolean,
    val carrierRanges: List<FrequencyRange>,
    val carrierRangeError: String? = null,
    val checkedAtEpochMs: Long = System.currentTimeMillis(),
) {
    val supportsAnyFrequency: Boolean get() = carrierRanges.isNotEmpty()

    fun supportsFrequency(frequencyHz: Int): Boolean =
        carrierRanges.any { it.contains(frequencyHz) }
}

enum class IrCodeFormat(val label: String) {
    RAW("Raw (Hz + µs pulses)"),
    PRONTO_HEX("Pronto Hex"),
}

/**
 * A validated, documented IR signal provided by the user or a verified source.
 * Never synthesized or guessed for Lumio Vision 9.
 */
data class IrSignal(
    val label: String,
    val format: IrCodeFormat,
    val frequencyHz: Int,
    val patternMicros: IntArray,
    val sourceNote: String = "User-supplied",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IrSignal) return false
        return label == other.label &&
            format == other.format &&
            frequencyHz == other.frequencyHz &&
            patternMicros.contentEquals(other.patternMicros) &&
            sourceNote == other.sourceNote
    }

    override fun hashCode(): Int {
        var result = label.hashCode()
        result = 31 * result + format.hashCode()
        result = 31 * result + frequencyHz
        result = 31 * result + patternMicros.contentHashCode()
        result = 31 * result + sourceNote.hashCode()
        return result
    }
}

/**
 * Transmission result from the phone's IR hardware ONLY.
 * Never implies that the TV received or reacted to the command.
 */
sealed class IrTransmitResult {
    data class Transmitted(
        val frequencyHz: Int,
        val pulseCount: Int,
        val totalDurationMicros: Long,
        val timestampEpochMs: Long,
    ) : IrTransmitResult()

    data class Failed(
        val code: IrFailureCode,
        val message: String,
        val timestampEpochMs: Long = System.currentTimeMillis(),
    ) : IrTransmitResult()
}

enum class IrFailureCode {
    MANAGER_UNAVAILABLE,
    NO_EMITTER,
    FREQUENCY_OUT_OF_RANGE,
    INVALID_PATTERN,
    SECURITY_EXCEPTION,
    HARDWARE_EXCEPTION,
}

/**
 * Separate user-confirmed verification status from the real Lumio Vision 9 TV.
 */
enum class TvVerificationStatus(val label: String) {
    NOT_TESTED("NOT TESTED"),
    PASS("PASS"),
    FAIL("FAIL"),
}

/**
 * Recorded diagnostic test entry keeping phone transmission status and TV response strictly separate.
 */
data class IrTestLogEntry(
    val id: Long,
    val signalLabel: String,
    val format: IrCodeFormat,
    val frequencyHz: Int,
    val pulseCount: Int,
    val transmitStatus: String,
    val transmitSucceeded: Boolean,
    val transmitDetail: String,
    val tvResponse: TvVerificationStatus = TvVerificationStatus.NOT_TESTED,
    val tvNote: String = "",
    val timestampEpochMs: Long = System.currentTimeMillis(),
)

/**
 * Locked Lumio button slots that remain disabled until verified codes are supplied.
 */
enum class LumioIrButton(val label: String) {
    POWER("Power"),
    VOLUME_UP("Volume Up"),
    VOLUME_DOWN("Volume Down"),
    MUTE("Mute"),
}
