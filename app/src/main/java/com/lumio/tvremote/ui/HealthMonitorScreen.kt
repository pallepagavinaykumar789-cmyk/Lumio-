package com.lumio.tvremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.core.DiagnosticLogEntry
import com.lumio.tvremote.core.HealthIndicator
import com.lumio.tvremote.core.HealthSnapshot
import com.lumio.tvremote.ui.theme.LumioBorder
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioGrey
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioSurface
import com.lumio.tvremote.ui.theme.LumioSurfaceElevated
import com.lumio.tvremote.ui.theme.LumioTextSecondary
import com.lumio.tvremote.ui.theme.LumioYellow
import java.util.Locale

@Composable
fun HealthMonitorScreen(
    snapshot: HealthSnapshot,
    logs: List<DiagnosticLogEntry>,
    onRefresh: () -> Unit,
) {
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
            Text("System Health", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = onRefresh) { Text("Refresh") }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HealthStatusRow("Wi-Fi Connection", snapshot.wifiStatus, snapshot.wifiDetail)
                HealthStatusRow("TV Connection", snapshot.tvConnectionStatus, snapshot.tvDetail)
                HealthStatusRow("IR Hardware", snapshot.irStatus, snapshot.irDetail)
                HealthStatusRow(
                    "Command Response",
                    snapshot.commandResponseStatus,
                    snapshot.lastSuccessfulCommand ?: "No successful command recorded",
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Runtime Metrics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    String.format(
                        Locale.US,
                        "App Memory: %.1f MB / %.1f MB",
                        snapshot.memoryUsedMb,
                        snapshot.memoryMaxMb,
                    ),
                    fontFamily = FontFamily.Monospace,
                )
                Text("Error Count: ${snapshot.errorCount}", fontFamily = FontFamily.Monospace)
                Text("Recovery Attempts: ${snapshot.recoveryAttemptCount}", fontFamily = FontFamily.Monospace)
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Diagnostic Log (${logs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (logs.isEmpty()) {
                    Text("No diagnostic events yet.", color = LumioTextSecondary, style = MaterialTheme.typography.bodySmall)
                } else {
                    logs.take(25).forEach { entry ->
                        Surface(
                            color = LumioSurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, LumioBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    "[${entry.severity.name}] ${entry.component}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(entry.cause, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Action: ${entry.actionTaken}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LumioTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun HealthStatusRow(
    title: String,
    indicator: HealthIndicator,
    detail: String,
) {
    val dotColor = when (indicator) {
        HealthIndicator.GREEN -> LumioGreen
        HealthIndicator.YELLOW -> LumioYellow
        HealthIndicator.RED -> LumioRed
        HealthIndicator.GREY -> LumioGrey
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(dotColor, CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = LumioTextSecondary)
        }
        Text(indicator.label, color = dotColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}
