package com.lumio.tvremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.ir.IrCodeFormat
import com.lumio.tvremote.ir.IrHardwareReport
import com.lumio.tvremote.ir.IrTestLogEntry
import com.lumio.tvremote.ir.LumioIrButton
import com.lumio.tvremote.ir.TvVerificationStatus
import com.lumio.tvremote.ui.theme.LumioAccent
import com.lumio.tvremote.ui.theme.LumioBorder
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioGrey
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioSurface
import com.lumio.tvremote.ui.theme.LumioSurfaceElevated
import com.lumio.tvremote.ui.theme.LumioTextSecondary
import com.lumio.tvremote.ui.theme.LumioYellow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IrDiagnosticsScreen(
    report: IrHardwareReport?,
    logs: List<IrTestLogEntry>,
    statusBanner: String?,
    onRefreshHardware: () -> Unit,
    onTransmitCustom: (label: String, format: IrCodeFormat, freq: String, pattern: String) -> Unit,
    onMarkTvResponse: (entryId: Long, status: TvVerificationStatus) -> Unit,
    onClearLogs: () -> Unit,
    onCopyReport: () -> Unit,
    onShareReport: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var selectedFormat by remember { mutableStateOf(IrCodeFormat.RAW) }
    var signalLabel by remember { mutableStateOf("Documented Test Code") }
    var freqInput by remember { mutableStateOf("38000") }
    var patternInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    "IR Hardware Lab",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "OnePlus 12 (CPH2573) • Lumio Vision 9",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumioTextSecondary,
                )
            }
            OutlinedButton(onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRefreshHardware()
            }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Re-check IR hardware")
                Spacer(Modifier.width(4.dp))
                Text("Re-check")
            }
        }

        // Hardware Detection Card
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Hardware Detection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (report == null) {
                    Text("Not inspected yet.", color = LumioGrey)
                } else {
                    DiagnosticRow("Device", "${report.manufacturer} ${report.model}", null)
                    DiagnosticRow("Android OS", "${report.androidVersion} (SDK ${report.sdkInt})", null)
                    DiagnosticRow(
                        "ConsumerIrManager",
                        if (report.managerAvailable) "DETECTED" else "NOT FOUND",
                        if (report.managerAvailable) LumioGreen else LumioRed,
                    )
                    DiagnosticRow(
                        "hasIrEmitter()",
                        if (report.hasIrEmitter) "TRUE" else "FALSE",
                        if (report.hasIrEmitter) LumioGreen else LumioRed,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Supported Carrier Frequency Ranges:",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumioTextSecondary,
                    )
                    if (report.carrierRanges.isEmpty()) {
                        Text(
                            report.carrierRangeError ?: "None reported by device.",
                            color = LumioYellow,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        report.carrierRanges.forEach { range ->
                            Surface(
                                color = LumioSurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, LumioBorder),
                            ) {
                                Text(
                                    range.formatReadable(),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    fontFamily = FontFamily.Monospace,
                                    color = LumioGreen,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Report export actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onCopyReport,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Copy Report")
            }
            OutlinedButton(
                onClick = onShareReport,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Share Report")
            }
        }

        // Safe Documented Code Tester
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Safe Documented Code Tester",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Only paste documented, verified IR codes. No Lumio codes are preloaded or guessed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumioTextSecondary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IrCodeFormat.entries.forEach { format ->
                        FilterChip(
                            selected = selectedFormat == format,
                            onClick = { selectedFormat = format },
                            label = { Text(format.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = signalLabel,
                    onValueChange = { signalLabel = it },
                    label = { Text("Label (e.g., Power candidate)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (selectedFormat == IrCodeFormat.RAW) {
                    OutlinedTextField(
                        value = freqInput,
                        onValueChange = { freqInput = it },
                        label = { Text("Carrier Frequency (Hz)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = patternInput,
                    onValueChange = { patternInput = it },
                    label = {
                        Text(
                            if (selectedFormat == IrCodeFormat.RAW) {
                                "Pulse Pattern (µs mark/space, comma-separated)"
                            } else {
                                "Pronto Hex (0000 ...)"
                            },
                        )
                    },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTransmitCustom(signalLabel, selectedFormat, freqInput, patternInput)
                    },
                    enabled = report?.hasIrEmitter == true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = LumioAccent),
                ) {
                    Text(
                        if (report?.hasIrEmitter == true) "Transmit Validated IR Code" else "IR Emitter Unavailable",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (statusBanner != null) {
                    Surface(
                        color = LumioSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, LumioBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            statusBanner,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        // Locked Lumio Buttons
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = LumioYellow)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Lumio Vision 9 Buttons (Locked)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    "Disabled until verified Lumio Vision 9 IR codes are identified and confirmed against your real TV.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumioTextSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LumioIrButton.entries.forEach { button ->
                        OutlinedButton(onClick = {}, enabled = false) {
                            Text(button.label)
                        }
                    }
                }
            }
        }

        // Separate Transmission vs TV Response History
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Test Log (TX vs Real TV)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (logs.isNotEmpty()) {
                        OutlinedButton(onClick = onClearLogs) { Text("Clear") }
                    }
                }
                if (logs.isEmpty()) {
                    Text(
                        "No IR transmission tests recorded yet. Firing a code never marks TV Response as PASS automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumioTextSecondary,
                    )
                } else {
                    logs.forEach { entry ->
                        Surface(
                            color = LumioSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LumioBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "${entry.signalLabel} • ${entry.frequencyHz} Hz (${entry.pulseCount} pulses)",
                                    fontWeight = FontWeight.SemiBold,
                                )
                                DiagnosticRow(
                                    "Phone TX Status",
                                    entry.transmitStatus,
                                    if (entry.transmitSucceeded) LumioGreen else LumioRed,
                                )
                                DiagnosticRow(
                                    "Actual TV Response",
                                    entry.tvResponse.label,
                                    when (entry.tvResponse) {
                                        TvVerificationStatus.PASS -> LumioGreen
                                        TvVerificationStatus.FAIL -> LumioRed
                                        TvVerificationStatus.NOT_TESTED -> LumioYellow
                                    },
                                )
                                Text(
                                    entry.transmitDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LumioTextSecondary,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TvVerificationStatus.entries.forEach { status ->
                                        FilterChip(
                                            selected = entry.tvResponse == status,
                                            onClick = { onMarkTvResponse(entry.id, status) },
                                            label = { Text("TV: ${status.label}") },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = LumioTextSecondary, style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            fontWeight = FontWeight.SemiBold,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
