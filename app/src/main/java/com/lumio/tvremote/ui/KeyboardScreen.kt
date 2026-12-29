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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.ui.theme.LumioGreen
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
    onSendText: (String) -> Unit,
    onSendEnter: () -> Unit,
    onSendBackspace: () -> Unit,
    onOpenSearchOnTv: () -> Unit,
) {
    val view = LocalView.current
    var text by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("TV Keyboard", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Type directly into a focused search or text box on your Lumio TV using Android TV Remote V2 IME.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (imeState.focused) LumioGreen else LumioYellow),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    !controlConnected -> "TV is not connected yet."
                    imeState.focused -> "TV text field active${if (imeState.label.isNotBlank()) ": ${imeState.label}" else ""}."
                    else -> "No text field focused on TV. Tap 'Open Search' or select a text box on your TV."
                },
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (imeState.focused) LumioGreen else LumioYellow,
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
                    label = { Text("Text to send to TV") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        RemoteHaptics.triggerTap(view, hapticStrength)
                        onSendText(text)
                    },
                    enabled = controlConnected && text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Send Text to TV", fontWeight = FontWeight.SemiBold)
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
                    ) {
                        Text("Backspace")
                    }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendEnter()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Enter")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onOpenSearchOnTv()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Open Search")
                    }
                    OutlinedButton(
                        onClick = { text = "" },
                        enabled = text.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Clear")
                    }
                }
            }
        }

        Text(
            feedback,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
    }
}
