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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.ui.theme.LumioAccent
import com.lumio.tvremote.ui.theme.LumioBorder
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioGrey
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioSurface
import com.lumio.tvremote.ui.theme.LumioSurfaceElevated
import com.lumio.tvremote.ui.theme.LumioTextSecondary
import com.lumio.tvremote.ui.theme.LumioYellow
import com.lumio.tvremote.wifi.DiscoveredTv
import com.lumio.tvremote.wifi.PairingState
import com.lumio.tvremote.wifi.TvEndpointProbe

@Composable
fun WifiConnectScreen(
    discoveredTvs: List<DiscoveredTv>,
    isDiscovering: Boolean,
    discoveryError: String?,
    pairingState: PairingState,
    lastProbe: TvEndpointProbe?,
    controlConnected: Boolean,
    pairedHost: String,
    lastProtocolEvent: String?,
    feedback: String?,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onProbeHost: (String) -> Unit,
    onStartPairing: (String) -> Unit,
    onSubmitPin: (String) -> Unit,
    onReconnectControl: () -> Unit,
    onForgetPairing: () -> Unit,
) {
    var selectedHost by remember(pairedHost, discoveredTvs) {
        mutableStateOf(
            discoveredTvs.firstOrNull { it.isLumioMatch }?.host
                ?: discoveredTvs.firstOrNull()?.host
                ?: pairedHost,
        )
    }
    var pinInput by remember { mutableStateOf("") }
    var showForgetConfirm by remember { mutableStateOf(false) }

    if (showForgetConfirm) {
        AlertDialog(
            onDismissRequest = { showForgetConfirm = false },
            title = { Text("Forget TV?") },
            text = {
                Text(
                    "This removes the saved pairing certificate for this TV. You will need to enter a 6-character PIN again the next time you pair.",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showForgetConfirm = false
                        onForgetPairing()
                    },
                ) {
                    Text("Forget TV", color = LumioRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgetConfirm = false }) { Text("Cancel") }
            },
        )
    }

    val statusColor = when {
        controlConnected -> LumioGreen
        pairingState is PairingState.Probing || pairingState is PairingState.PinRequired -> LumioYellow
        else -> LumioGrey
    }
    val statusLabel = when {
        controlConnected -> "Online"
        pairingState is PairingState.Probing || pairingState is PairingState.PinRequired -> "Connecting"
        else -> "Offline"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Wi-Fi Control", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(statusColor, CircleShape),
                )
                Text(statusLabel, color = statusColor, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            "Automatically finds and reconnects to your paired Lumio TV on the same Wi-Fi without asking for a PIN again.",
            style = MaterialTheme.typography.bodySmall,
            color = LumioTextSecondary,
        )

        // Automatic Discovery Card (no Manual IP Probe!)
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Discovered TVs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onStartDiscovery,
                        enabled = !isDiscovering,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (isDiscovering) "Scanning..." else "Scan Wi-Fi")
                    }
                    OutlinedButton(
                        onClick = onStopDiscovery,
                        enabled = isDiscovering,
                    ) {
                        Text("Stop")
                    }
                }
                if (discoveryError != null) {
                    Text(discoveryError, color = LumioRed, style = MaterialTheme.typography.bodySmall)
                }
                if (discoveredTvs.isEmpty()) {
                    Text(
                        "No Lumio / Android TV devices found yet. Make sure the TV is ON and on the same Wi-Fi.",
                        color = LumioTextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    discoveredTvs.forEach { tv ->
                        val isSelected = selectedHost == tv.host
                        Surface(
                            onClick = {
                                selectedHost = tv.host
                                // Safe reconnect-first: uses saved credentials when already paired
                                onProbeHost(tv.host)
                            },
                            color = LumioSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isSelected || tv.isLumioMatch) LumioGreen else LumioBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tv.serviceName.ifBlank { "Android TV" },
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        if (pairedHost.isNotBlank()) "Tap to reconnect (saved pairing)" else "Tap to pair",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LumioTextSecondary,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .background(if (controlConnected && isSelected) LumioGreen else LumioGrey, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Secure Pairing Card
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, if (controlConnected) LumioGreen else LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Pairing & Connection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                if (pairingState is PairingState.Error) {
                    Surface(
                        color = LumioSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, LumioRed),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(pairingState.reason, color = LumioRed, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Quick checks: keep the TV awake (not standby), turn off VPN/Private DNS on your phone, and make sure both devices are on the same main Wi-Fi (not Guest Wi-Fi).",
                                color = LumioTextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                if (pairingState is PairingState.PinRequired) {
                    Surface(
                        color = LumioSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, LumioYellow),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            pairingState.detail,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { ch -> ch.isLetterOrDigit() }.take(6).uppercase() },
                        label = { Text("6-character Hex PIN from TV") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onSubmitPin(pinInput) },
                        enabled = pinInput.length == 6,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Verify PIN & Pair")
                    }
                }

                if (!controlConnected && selectedHost.isNotBlank() && pairingState !is PairingState.PinRequired) {
                    Button(
                        onClick = {
                            if (pairedHost.isNotBlank()) onReconnectControl() else onStartPairing(selectedHost)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LumioAccent),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (pairedHost.isNotBlank()) "Reconnect to TV" else "Pair with TV",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (pairedHost.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { if (selectedHost.isNotBlank()) onStartPairing(selectedHost) else onStartDiscovery() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Pair New TV")
                        }
                        OutlinedButton(
                            onClick = { showForgetConfirm = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Forget TV", color = LumioRed)
                        }
                    }
                }

                if (!lastProtocolEvent.isNullOrBlank()) {
                    Text(
                        lastProtocolEvent,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (controlConnected) LumioGreen else LumioTextSecondary,
                    )
                }
                if (feedback != null && feedback != (pairingState as? PairingState.Error)?.reason) {
                    Text(feedback, style = MaterialTheme.typography.bodySmall, color = LumioTextSecondary)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
