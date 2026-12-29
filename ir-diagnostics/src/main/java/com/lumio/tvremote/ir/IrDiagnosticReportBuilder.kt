package com.lumio.tvremote.ir

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a plain-text diagnostic report ready to copy/share from the OnePlus 12.
 */
object IrDiagnosticReportBuilder {

    fun build(
        hardware: IrHardwareReport?,
        logs: List<IrTestLogEntry>,
    ): String = buildString {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        appendLine("=== LUMIO VISION 9 IR DIAGNOSTIC REPORT ===")
        appendLine("Generated: ${formatter.format(Date())}")
        if (hardware == null) {
            appendLine("Hardware Status: NOT INSPECTED")
            return@buildString
        }
        appendLine("Device: ${hardware.manufacturer} ${hardware.model}")
        appendLine("Android: ${hardware.androidVersion} (SDK ${hardware.sdkInt})")
        appendLine("ConsumerIrManager detected: ${if (hardware.managerAvailable) "YES" else "NO"}")
        appendLine("hasIrEmitter(): ${if (hardware.hasIrEmitter) "TRUE" else "FALSE"}")
        if (hardware.carrierRanges.isEmpty()) {
            appendLine("Supported Carrier Ranges: NONE REPORTED")
        } else {
            appendLine("Supported Carrier Ranges (${hardware.carrierRanges.size}):")
            hardware.carrierRanges.forEachIndexed { idx, range ->
                appendLine("  ${idx + 1}. ${range.formatReadable()}")
            }
        }
        hardware.carrierRangeError?.let { appendLine("Carrier Read Error: $it") }
        appendLine()
        appendLine("Verified Lumio Vision 9 Codes Loaded: NO (awaiting real test verification)")
        appendLine()
        appendLine("Test History (${logs.size} entries):")
        if (logs.isEmpty()) {
            appendLine("  (No transmission tests recorded yet)")
        } else {
            logs.take(30).forEach { entry ->
                appendLine(
                    "  - [${formatter.format(Date(entry.timestampEpochMs))}] " +
                        "${entry.signalLabel} | ${entry.format.name} | ${entry.frequencyHz} Hz | " +
                        "pulses=${entry.pulseCount} | TX=${entry.transmitStatus} | TV=${entry.tvResponse.label}",
                )
                if (entry.transmitDetail.isNotBlank()) {
                    appendLine("      TX Detail: ${entry.transmitDetail}")
                }
                if (entry.tvNote.isNotBlank()) {
                    appendLine("      TV Note: ${entry.tvNote}")
                }
            }
        }
    }
}
