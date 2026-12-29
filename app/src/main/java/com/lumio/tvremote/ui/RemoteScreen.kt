package com.lumio.tvremote.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.core.RemoteAction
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
fun RemoteScreen(
    controlConnected: Boolean,
    isReconnecting: Boolean,
    pairedHost: String,
    feedback: String,
    tldrPackageName: String,
    isVoiceListening: Boolean,
    onRetryConnect: () -> Unit,
    onAction: (RemoteAction) -> Unit,
    onSaveTldrPackage: (String) -> Unit,
    onRequestVoiceSearch: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var showKeypad by remember { mutableStateOf(false) }
    var showTldrDialog by remember { mutableStateOf(false) }
    var tldrInput by remember(tldrPackageName) { mutableStateOf(tldrPackageName) }

    val send: (RemoteAction) -> Unit = { action ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onAction(action)
    }

    val statusColor = when {
        controlConnected -> LumioGreen
        isReconnecting -> LumioYellow
        pairedHost.isNotBlank() -> LumioRed
        else -> LumioGrey
    }
    val statusText = when {
        controlConnected -> "Connected • $pairedHost"
        isReconnecting -> "Reconnecting…"
        pairedHost.isNotBlank() -> "Disconnected — tap to retry"
        else -> "Not paired yet"
    }

    if (showTldrDialog) {
        AlertDialog(
            onDismissRequest = { showTldrDialog = false },
            title = { Text("Configure TLDR Shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the exact Android TV package name installed on your Lumio Vision 9. Leave blank if unknown.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumioTextSecondary,
                    )
                    OutlinedTextField(
                        value = tldrInput,
                        onValueChange = { tldrInput = it },
                        label = { Text("Package Name (e.g., com.example.tldr)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveTldrPackage(tldrInput)
                    showTldrDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTldrDialog = false }) { Text("Cancel") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top status, Settings, Power bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Lumio Vision 9", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Wi-Fi Remote",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumioTextSecondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { send(RemoteAction.SETTINGS) }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "TV Settings")
                }
                Surface(
                    onClick = { send(RemoteAction.POWER) },
                    shape = CircleShape,
                    color = LumioRed.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, LumioRed),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Power", tint = LumioRed)
                    }
                }
            }
        }

        // Live Wi-Fi Connection Status Pill (tapping retries quietly without opening pairing screen)
        Surface(
            onClick = { if (!controlConnected && pairedHost.isNotBlank()) onRetryConnect() },
            color = LumioSurface,
            border = BorderStroke(1.dp, statusColor),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(statusColor, CircleShape),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Subtle command/status feedback line
        Text(
            feedback,
            style = MaterialTheme.typography.bodySmall,
            color = LumioTextSecondary,
        )

        // Rounded D-Pad Circle
        Surface(
            shape = CircleShape,
            color = LumioSurface,
            border = BorderStroke(1.5.dp, LumioBorder),
            modifier = Modifier.size(224.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                IconButton(
                    onClick = { send(RemoteAction.UP) },
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(56.dp),
                ) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up", modifier = Modifier.size(34.dp))
                }
                IconButton(
                    onClick = { send(RemoteAction.DOWN) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).size(56.dp),
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down", modifier = Modifier.size(34.dp))
                }
                IconButton(
                    onClick = { send(RemoteAction.LEFT) },
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(56.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Left", modifier = Modifier.size(34.dp))
                }
                IconButton(
                    onClick = { send(RemoteAction.RIGHT) },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(56.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Right", modifier = Modifier.size(34.dp))
                }
                Surface(
                    onClick = { send(RemoteAction.OK) },
                    shape = CircleShape,
                    color = LumioAccent.copy(alpha = 0.22f),
                    border = BorderStroke(1.5.dp, LumioAccent),
                    modifier = Modifier.align(Alignment.Center).size(74.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("OK", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        // Back / Home / Menu / Input row
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = { send(RemoteAction.BACK) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Back")
            }
            FilledTonalButton(onClick = { send(RemoteAction.HOME) }) {
                Icon(Icons.Rounded.Home, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Home")
            }
            FilledTonalButton(onClick = { send(RemoteAction.MENU) }) {
                Icon(Icons.Rounded.Menu, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Menu")
            }
            FilledTonalButton(onClick = { send(RemoteAction.INPUT) }) {
                Text("Input")
            }
        }

        // Volume & Channel Rockers + Mute / Keypad
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RockerCard("VOL", { send(RemoteAction.VOLUME_UP) }, { send(RemoteAction.VOLUME_DOWN) })
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = { send(RemoteAction.MUTE) },
                    modifier = Modifier.size(62.dp),
                    shape = CircleShape,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = "Mute")
                }
                OutlinedButton(onClick = { showKeypad = !showKeypad }) {
                    Icon(Icons.Rounded.Dialpad, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (showKeypad) "Hide" else "0–9")
                }
            }
            RockerCard("CH", { send(RemoteAction.CHANNEL_UP) }, { send(RemoteAction.CHANNEL_DOWN) })
        }

        // Expandable Number Keypad (0-9)
        AnimatedVisibility(visible = showKeypad) {
            Card(
                colors = CardDefaults.cardColors(containerColor = LumioSurface),
                border = BorderStroke(1.dp, LumioBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val rows = listOf(
                    listOf(RemoteAction.DIGIT_1, RemoteAction.DIGIT_2, RemoteAction.DIGIT_3),
                    listOf(RemoteAction.DIGIT_4, RemoteAction.DIGIT_5, RemoteAction.DIGIT_6),
                    listOf(RemoteAction.DIGIT_7, RemoteAction.DIGIT_8, RemoteAction.DIGIT_9),
                    listOf(RemoteAction.DIGIT_0),
                )
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { digit ->
                                FilledTonalButton(
                                    onClick = { send(digit) },
                                    modifier = Modifier.width(78.dp).height(48.dp),
                                ) {
                                    Text(digit.label, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Media Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = { send(RemoteAction.REWIND) }) {
                    Icon(Icons.Rounded.FastRewind, contentDescription = "Rewind")
                }
                IconButton(onClick = { send(RemoteAction.PLAY_PAUSE) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play/Pause")
                }
                IconButton(onClick = { send(RemoteAction.STOP) }) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop")
                }
                IconButton(onClick = { send(RemoteAction.FAST_FORWARD) }) {
                    Icon(Icons.Rounded.FastForward, contentDescription = "Fast Forward")
                }
            }
        }

        // Four Prominent Smart Shortcuts: Netflix, YouTube, TLDR, Voice Search
        Card(
            colors = CardDefaults.cardColors(containerColor = LumioSurface),
            border = BorderStroke(1.dp, LumioBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Smart Shortcuts",
                    style = MaterialTheme.typography.labelLarge,
                    color = LumioTextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { send(RemoteAction.SHORTCUT_NETFLIX) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914)),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Netflix", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { send(RemoteAction.SHORTCUT_YOUTUBE) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000)),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("YouTube", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = { send(RemoteAction.SHORTCUT_TLDR) },
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = LumioSurfaceElevated),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(
                            if (tldrPackageName.isBlank()) "TLDR (Setup)" else "TLDR",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = { showTldrDialog = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Configure TLDR package")
                    }
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRequestVoiceSearch()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isVoiceListening) LumioRed else LumioAccent,
                        ),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isVoiceListening) "Listening..." else "Voice", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun RockerCard(
    title: String,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(36.dp),
        color = LumioSurface,
        border = BorderStroke(1.dp, LumioBorder),
        modifier = Modifier.width(74.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(onClick = onUp) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "$title up")
            }
            Text(title, style = MaterialTheme.typography.labelMedium, color = LumioTextSecondary)
            IconButton(onClick = onDown) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "$title down")
            }
        }
    }
}
