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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioYellow
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.RemoteHaptics
import com.lumio.tvremote.wifi.AndroidTvV2Client

@Composable
fun KeyboardScreen(
    controlConnected: Boolean,
    imeState: AndroidTvV2Client.ImeState,
    feedback: String,
    hapticStrength: HapticStrength,
    onSendText: (text: String, submitEnter: Boolean, useKeyFallbackOnly: Boolean) -> Unit,
    onSearchOnYouTube: (String) -> Unit,
    onClearTvField: () -> Unit,
    onSendEnter: () -> Unit,
    onSendBackspace: () -> Unit,
    onSendDelete: () -> Unit,
    onOpenSearchOnTv: () -> Unit,
) {
    val view = LocalView.current
    var text by remember { mutableStateOf("") }
    var useKeyFallbackOnly by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("TV Keyboard", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Uses Android TV Remote V2 IME batch edit (supports Unicode/Telugu when TV input is active) with paced ASCII key-injection fallback.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val statusColor = when {
            !controlConnected -> LumioRed
            imeState.focused -> LumioGreen
            else -> LumioYellow
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, statusColor),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    !controlConnected -> "TV is disconnected."
                    imeState.focused -> "TV IME field active${if (imeState.label.isNotBlank()) " (${imeState.label})" else ""} — ready for Unicode/Telugu & English text."
                    else -> "No TV IME field reported — automatic ASCII key-injection fallback will be used."
                },
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Type text or search query (e.g., cat videos)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useKeyFallbackOnly,
                        onClick = { useKeyFallbackOnly = false },
                        label = { Text("Auto (IME → Keys)") },
                    )
                    FilterChip(
                        selected = useKeyFallbackOnly,
                        onClick = { useKeyFallbackOnly = true },
                        label = { Text("Key Fallback Only") },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendText(text, false, useKeyFallbackOnly)
                        },
                        enabled = controlConnected && text.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Send", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendText(text, true, useKeyFallbackOnly)
                        },
                        enabled = controlConnected && text.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Send & Enter", fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    onClick = {
                        RemoteHaptics.triggerTap(view, hapticStrength)
                        onSearchOnYouTube(text)
                    },
                    enabled = controlConnected && text.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Search on YouTube TV", color = Color.White, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendBackspace()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Backspace") }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendDelete()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Delete") }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendEnter()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Enter") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onClearTvField()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Clear TV Field") }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onOpenSearchOnTv()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Open Search") }
                }

                OutlinedButton(
                    onClick = { text = "" },
                    enabled = text.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Clear Phone Box") }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "Status: $feedback",
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}
