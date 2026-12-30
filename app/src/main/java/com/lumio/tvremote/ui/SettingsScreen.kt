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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.core.DeviceTestCase
import com.lumio.tvremote.core.DiagnosticLogEntry
import com.lumio.tvremote.core.HealthSnapshot
import com.lumio.tvremote.core.TestResultStatus
import com.lumio.tvremote.ui.theme.ThemeMode
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.RemoteHaptics
import com.lumio.tvremote.wifi.DiscoveredTv
import com.lumio.tvremote.wifi.PairingState
import com.lumio.tvremote.wifi.TvEndpointProbe

private enum class SettingsSection(val label: String) {
    GENERAL("General"),
    WIFI("Wi-Fi Pairing"),
    HEALTH("Health"),
    TESTS("Tests"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    hapticStrength: HapticStrength,
    onThemeModeChange: (ThemeMode) -> Unit,
    onHapticStrengthChange: (HapticStrength) -> Unit,
    onVibrationToggle: (Boolean) -> Unit,
    discoveredTvs: List<DiscoveredTv>,
    isDiscovering: Boolean,
    discoveryError: String?,
    pairingState: PairingState,
    lastProbe: TvEndpointProbe?,
    controlConnected: Boolean,
    pairedHost: String,
    lastProtocolEvent: String?,
    wifiFeedback: String?,
    healthSnapshot: HealthSnapshot,
    healthLogs: List<DiagnosticLogEntry>,
    testCases: List<DeviceTestCase>,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onProbeHost: (String) -> Unit,
    onStartPairing: (String) -> Unit,
    onSubmitPin: (String) -> Unit,
    onReconnectControl: () -> Unit,
    onForgetPairing: () -> Unit,
    onRefreshHealth: () -> Unit,
    onUpdateTestStatus: (Int, TestResultStatus) -> Unit,
    onCopyTestReport: () -> Unit,
    onShareTestReport: () -> Unit,
) {
    val view = LocalView.current
    var section by remember { mutableStateOf(SettingsSection.GENERAL) }

    Column(modifier = Modifier.fillMaxSize()) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingsSection.entries.forEach { item ->
                FilterChip(
                    selected = section == item,
                    onClick = { section = item },
                    label = { Text(item.label) },
                )
            }
        }

        when (section) {
            SettingsSection.GENERAL -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "Remote Haptic Feedback",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = hapticStrength != HapticStrength.OFF,
                                    onCheckedChange = { enabled ->
                                        onVibrationToggle(enabled)
                                        if (enabled) {
                                            RemoteHaptics.triggerTap(view, HapticStrength.VERY_LIGHT)
                                        }
                                    },
                                )
                            }
                            Text(
                                "Enable or disable subtle tactile response for direct button presses. Never vibrates on background events or auto-reconnect.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                HapticStrength.entries.forEach { option ->
                                    FilterChip(
                                        selected = hapticStrength == option,
                                        onClick = {
                                            onHapticStrengthChange(option)
                                            RemoteHaptics.triggerTap(view, option)
                                        },
                                        label = { Text(option.label) },
                                    )
                                }
                            }
                            Text(
                                "Note: Physical vibration strength on Android is controlled by system settings and device hardware. Very Light (2/10) uses the lightest supported haptic tick.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Theme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = themeMode == mode,
                                        onClick = { onThemeModeChange(mode) },
                                        label = { Text(mode.label) },
                                    )
                                }
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Wi-Fi Pairing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (pairedHost.isNotBlank()) "Paired with $pairedHost" else "No TV paired yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { section = SettingsSection.WIFI }) {
                                    Text("Manage TV Connection")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }
            }

            SettingsSection.WIFI -> WifiConnectScreen(
                discoveredTvs = discoveredTvs,
                isDiscovering = isDiscovering,
                discoveryError = discoveryError,
                pairingState = pairingState,
                lastProbe = lastProbe,
                controlConnected = controlConnected,
                pairedHost = pairedHost,
                lastProtocolEvent = lastProtocolEvent,
                feedback = wifiFeedback,
                onStartDiscovery = onStartDiscovery,
                onStopDiscovery = onStopDiscovery,
                onProbeHost = onProbeHost,
                onStartPairing = onStartPairing,
                onSubmitPin = onSubmitPin,
                onReconnectControl = onReconnectControl,
                onForgetPairing = onForgetPairing,
            )

            SettingsSection.HEALTH -> HealthMonitorScreen(
                snapshot = healthSnapshot,
                logs = healthLogs,
                onRefresh = onRefreshHealth,
            )

            SettingsSection.TESTS -> TestModeScreen(
                testCases = testCases,
                onUpdateStatus = onUpdateTestStatus,
                onCopyReport = onCopyTestReport,
                onShareReport = onShareTestReport,
            )
        }
    }
}
