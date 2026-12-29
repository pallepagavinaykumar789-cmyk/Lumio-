package com.lumio.tvremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.ui.theme.LumioAccent
import com.lumio.tvremote.ui.theme.LumioBorder
import com.lumio.tvremote.ui.theme.LumioGreen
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
    var manualIp by remember(pairedHost) { mutableStateOf(pairedHost) }
    var pinInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Wi-Fi Control (V2)", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Android TV Remote Protocol V2 uses mutual TLS + Protobuf: port 6467 (pairing) and port 6466 (remote control).",
            style = MaterialTheme.typography.bodySmall,
            color = LumioTextSecondary,
        )

        // Discovery Card
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Automatic TV Discovery", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
                        "No Android TV V2 devices discovered yet.",
                        color = LumioTextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    discoveredTvs.forEach { tv ->
                        Surface(
                            onClick = {
                                manualIp = tv.host
                                onProbeHost(tv.host)
                            },
                            color = LumioSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (tv.isLumioMatch) LumioGreen else LumioBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    tv.serviceName + if (tv.isLumioMatch) " (Lumio Match)" else "",
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "${tv.host}:${tv.port} • ${tv.serviceType}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = LumioTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Manual IP Probe Card
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Manual IP Probe", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = { manualIp = it },
                    label = { Text("Lumio Vision 9 IP Address (e.g., 192.168.1.133)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onProbeHost(manualIp) },
                    enabled = manualIp.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Probe Ports 6466 / 6467")
                }

                if (lastProbe != null) {
                    Surface(
                        color = LumioSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, LumioBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Host: ${lastProbe.host}", fontFamily = FontFamily.Monospace)
                            Text(
                                "Port 6467 (Pairing): ${if (lastProbe.pairingPort6467Reachable) "OPEN" else "CLOSED"}",
                                color = if (lastProbe.pairingPort6467Reachable) LumioGreen else LumioRed,
                            )
                            Text(
                                "Port 6466 (Control): ${if (lastProbe.remotePort6466Reachable) "OPEN" else "CLOSED"}",
                                color = if (lastProbe.remotePort6466Reachable) LumioGreen else LumioRed,
                            )
                            Text(lastProbe.detail, style = MaterialTheme.typography.bodySmall, color = LumioTextSecondary)
                        }
                    }
                }
            }
        }

        // Real Secure Pairing Card
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, if (controlConnected) LumioGreen else LumioBorder),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Secure Pairing (V2 TLS)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "State: ${pairingState::class.simpleName}" +
                        if (controlConnected) " • Control CONNECTED (6466)" else "",
                    color = when {
                        controlConnected -> LumioGreen
                        pairingState is PairingState.Paired -> LumioGreen
                        pairingState is PairingState.Error -> LumioRed
                        pairingState is PairingState.Idle -> LumioTextSecondary
                        else -> LumioYellow
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )

                Button(
                    onClick = { onStartPairing(manualIp.ifBlank { lastProbe?.host.orEmpty() }) },
                    enabled = manualIp.isNotBlank() || !lastProbe?.host.isNullOrBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = LumioAccent),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Start Pairing (Show PIN on TV)",
                        fontWeight = FontWeight.SemiBold,
                    )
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

                if (pairedHost.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onReconnectControl, modifier = Modifier.weight(1f)) {
                            Text("Reconnect")
                        }
                        OutlinedButton(onClick = onForgetPairing, modifier = Modifier.weight(1f)) {
                            Text("Unpair")
                        }
                    }
                }

                if (!lastProtocolEvent.isNullOrBlank()) {
                    Text("Protocol: $lastProtocolEvent", style = MaterialTheme.typography.bodySmall, color = LumioGreen)
                }
                if (feedback != null) {
                    Text(feedback, style = MaterialTheme.typography.bodySmall, color = LumioTextSecondary)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
