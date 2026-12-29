package com.lumio.tvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumio.tvremote.core.RemoteAction
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioGrey
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioYellow
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.RemoteHaptics
import com.lumio.tvremote.wifi.AndroidTvV2Client

// Minimal dark remote palette with subtle orange nav accents and blue microphone icon
private val PanelBlack = Color(0xFF111419)
private val ButtonCharcoal = Color(0xFF1C2027)
private val NavAccentOrange = Color(0xFFFF7A18)
private val MicAccentBlue = Color(0xFF3B82F6)
private val NetflixBrandRed = Color(0xFFE50914)
private val YouTubeBrandRed = Color(0xFFFF0000)
private val PrimeBrandBlue = Color(0xFF00A8E1)
private val TldrBrandAmber = Color(0xFFFFB800)

@Composable
fun RemoteScreen(
    controlConnected: Boolean,
    isReconnecting: Boolean,
    pairedName: String,
    pairedHost: String,
    volumeState: AndroidTvV2Client.VolumeState?,
    feedback: String,
    isVoiceListening: Boolean,
    voicePartialText: String,
    hapticStrength: HapticStrength,
    onRetryConnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenWifi: () -> Unit,
    onAction: (RemoteAction) -> Unit,
    onRequestVoiceSearch: () -> Unit,
    onCancelVoiceSearch: () -> Unit,
) {
    val view = LocalView.current

    val send: (RemoteAction) -> Unit = { action ->
        RemoteHaptics.triggerTap(view, hapticStrength)
        onAction(action)
    }

    val statusDotColor = when {
        controlConnected -> LumioGreen
        isReconnecting -> LumioYellow
        pairedHost.isNotBlank() -> LumioRed
        else -> LumioGrey
    }
    val statusText = when {
        controlConnected -> "Connected"
        isReconnecting -> "Reconnecting…"
        pairedHost.isNotBlank() -> "Disconnected"
        else -> "Not paired"
    }

    if (isVoiceListening) {
        AlertDialog(
            onDismissRequest = onCancelVoiceSearch,
            title = { Text("Listening…") },
            text = {
                Text(
                    voicePartialText.ifBlank { "Speak your TV search command now." },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = onCancelVoiceSearch) { Text("Cancel") }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090B0E))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. TOP CONNECTION PANEL (Compact rounded black panel)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = PanelBlack,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                when {
                                    pairedHost.isBlank() -> onOpenWifi()
                                    !controlConnected -> {
                                        RemoteHaptics.triggerTap(view, hapticStrength)
                                        onRetryConnect()
                                    }
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .background(statusDotColor, CircleShape),
                                )
                                Text(
                                    text = if (pairedName.isNotBlank()) pairedName else "Lumio TV",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                Text(
                                    text = statusText,
                                    color = statusDotColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = pairedHost.ifBlank { "Tap Wi-Fi tab to pair" },
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 12.sp,
                            )
                        }

                        IconButton(
                            onClick = {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                onOpenSettings()
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }

                    // Quick top actions: Power | Home | Blue Mic | Mute
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MinimalRoundButton(
                            icon = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Power",
                            size = 50.dp,
                            iconTint = LumioRed,
                            onClick = { send(RemoteAction.POWER) },
                        )
                        MinimalRoundButton(
                            icon = Icons.Rounded.Home,
                            contentDescription = "Home",
                            size = 50.dp,
                            onClick = { send(RemoteAction.HOME) },
                        )
                        MinimalRoundButton(
                            icon = Icons.Rounded.Mic,
                            contentDescription = "Voice Search",
                            size = 54.dp,
                            iconTint = if (isVoiceListening) NavAccentOrange else MicAccentBlue,
                            onClick = {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                onRequestVoiceSearch()
                            },
                        )
                        MinimalRoundButton(
                            icon = Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = "Mute",
                            size = 50.dp,
                            onClick = { send(RemoteAction.MUTE) },
                        )
                    }
                }
            }

            // 2. MAIN CIRCULAR NAVIGATION CONTROL (with subtle orange directional accents)
            Box(
                modifier = Modifier
                    .size(236.dp)
                    .clip(CircleShape)
                    .background(ButtonCharcoal),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(
                    onClick = { send(RemoteAction.UP) },
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(60.dp),
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Up",
                        tint = NavAccentOrange,
                        modifier = Modifier.size(34.dp),
                    )
                }
                IconButton(
                    onClick = { send(RemoteAction.DOWN) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(60.dp),
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Down",
                        tint = NavAccentOrange,
                        modifier = Modifier.size(34.dp),
                    )
                }
                IconButton(
                    onClick = { send(RemoteAction.LEFT) },
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(60.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Left",
                        tint = NavAccentOrange,
                        modifier = Modifier.size(34.dp),
                    )
                }
                IconButton(
                    onClick = { send(RemoteAction.RIGHT) },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(60.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Right",
                        tint = NavAccentOrange,
                        modifier = Modifier.size(34.dp),
                    )
                }

                // Central OK button
                Surface(
                    onClick = { send(RemoteAction.OK) },
                    shape = CircleShape,
                    color = PanelBlack,
                    modifier = Modifier.size(92.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            "OK",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // 3. PLAYBACK CONTROLS (3 horizontal buttons)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MinimalPillIconButton(
                    icon = Icons.Rounded.FastRewind,
                    contentDescription = "Rewind",
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.REWIND) },
                )
                MinimalPillIconButton(
                    icon = Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.PLAY_PAUSE) },
                )
                MinimalPillIconButton(
                    icon = Icons.Rounded.FastForward,
                    contentDescription = "Fast Forward",
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.FAST_FORWARD) },
                )
            }

            // 4. SECONDARY CONTROLS (Vertical Volume + Back / Live TV / Menu / Keyboard / Settings)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Vertical Volume + / - control
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = ButtonCharcoal,
                    modifier = Modifier
                        .width(74.dp)
                        .height(148.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clickable { send(RemoteAction.VOLUME_UP) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Volume Up", tint = Color.White)
                        }
                        Text(
                            if (volumeState != null && volumeState.max > 0) {
                                if (volumeState.muted) "MUTE" else "${volumeState.level}"
                            } else "VOL",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clickable { send(RemoteAction.VOLUME_DOWN) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Volume Down", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LabeledActionTile(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            label = "Back",
                            modifier = Modifier.weight(1f),
                            onClick = { send(RemoteAction.BACK) },
                        )
                        LabeledActionTile(
                            icon = Icons.Rounded.LiveTv,
                            label = "Live TV",
                            modifier = Modifier.weight(1f),
                            onClick = { send(RemoteAction.LIVE_TV) },
                        )
                        LabeledActionTile(
                            icon = Icons.Rounded.Menu,
                            label = "Menu",
                            modifier = Modifier.weight(1f),
                            onClick = { send(RemoteAction.MENU) },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LabeledActionTile(
                            icon = Icons.Rounded.Keyboard,
                            label = "Keyboard",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                onOpenKeyboard()
                            },
                        )
                        LabeledActionTile(
                            icon = Icons.Rounded.Settings,
                            label = "TV Config",
                            modifier = Modifier.weight(1f),
                            onClick = { send(RemoteAction.SETTINGS) },
                        )
                    }
                }
            }

            // 5. STREAMING APP SHORTCUTS (Netflix, YouTube, Prime Video, TLDR)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StreamingShortcutButton(
                    label = "Netflix",
                    accentColor = NetflixBrandRed,
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.SHORTCUT_NETFLIX) },
                )
                StreamingShortcutButton(
                    label = "YouTube",
                    accentColor = YouTubeBrandRed,
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.SHORTCUT_YOUTUBE) },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StreamingShortcutButton(
                    label = "Prime Video",
                    accentColor = PrimeBrandBlue,
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.SHORTCUT_PRIME) },
                )
                StreamingShortcutButton(
                    label = "TLDR",
                    accentColor = TldrBrandAmber,
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.SHORTCUT_TLDR) },
                )
            }

            // Compact live command status line
            Text(
                text = feedback,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun MinimalRoundButton(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    iconTint: Color = Color.White,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = ButtonCharcoal,
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(size * 0.46f),
            )
        }
    }
}

@Composable
private fun MinimalPillIconButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = ButtonCharcoal,
        modifier = modifier.height(50.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun LabeledActionTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = ButtonCharcoal,
        modifier = modifier.height(68.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun StreamingShortcutButton(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = ButtonCharcoal,
        modifier = modifier.height(48.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(accentColor, CircleShape),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }
}
