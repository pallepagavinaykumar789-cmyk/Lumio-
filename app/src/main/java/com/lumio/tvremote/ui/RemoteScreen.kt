package com.lumio.tvremote.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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

// Physical Lumio remote material palette
private val RemoteBodyTop = Color(0xFF343942)
private val RemoteBodyBottom = Color(0xFF1F2329)
private val RemoteBodyEdge = Color(0xFF454C57)
private val PhysicalButtonBlack = Color(0xFF0E1014)
private val PhysicalButtonEdge = Color(0xFF2F353F)
private val NavRingLight = Color(0xFFD5DAE2)
private val NavRingShadow = Color(0xFFB3BAC5)
private val NavArrowDark = Color(0xFF1D2229)
private val LiveTvBlueTop = Color(0xFF2580FF)
private val LiveTvBlueBottom = Color(0xFF0D5BD9)
private val PrimeBlue = Color(0xFF00A8E1)
private val NetflixRed = Color(0xFFE50914)
private val YouTubeRed = Color(0xFFFF0000)
private val LumioAmber = Color(0xFFFFB800)

@Composable
fun RemoteScreen(
    controlConnected: Boolean,
    isReconnecting: Boolean,
    pairedName: String,
    pairedHost: String,
    volumeState: AndroidTvV2Client.VolumeState?,
    feedback: String,
    tldrPackageName: String,
    isVoiceListening: Boolean,
    voicePartialText: String,
    hapticStrength: HapticStrength,
    onRetryConnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onAction: (RemoteAction) -> Unit,
    onSaveTldrPackage: (String) -> Unit,
    onRequestVoiceSearch: () -> Unit,
    onCancelVoiceSearch: () -> Unit,
) {
    val view = LocalView.current
    var showTldrDialog by remember { mutableStateOf(false) }
    var tldrInput by remember(tldrPackageName) { mutableStateOf(tldrPackageName) }

    val send: (RemoteAction) -> Unit = { action ->
        RemoteHaptics.triggerTap(view, hapticStrength)
        onAction(action)
    }

    val statusColor = when {
        controlConnected -> LumioGreen
        isReconnecting -> LumioYellow
        pairedHost.isNotBlank() -> LumioRed
        else -> LumioGrey
    }
    val statusLabel = when {
        controlConnected -> pairedName.ifBlank { pairedHost }
        isReconnecting -> "Reconnecting…"
        pairedHost.isNotBlank() -> "Offline • Tap"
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

    if (showTldrDialog) {
        AlertDialog(
            onDismissRequest = { showTldrDialog = false },
            title = { Text("Configure TLDR Shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the exact Android TV package name or deep link for TLDR on your Lumio Vision 9. Tip: open TLDR on your TV while connected and check the Apps tab to capture its exact package name.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = tldrInput,
                        onValueChange = { tldrInput = it },
                        label = { Text("Package Name or Deep Link") },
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Realistic dark charcoal vertical remote body
        Box(
            modifier = Modifier
                .widthIn(max = 336.dp)
                .fillMaxWidth()
                .shadow(elevation = 16.dp, shape = RoundedCornerShape(44.dp))
                .clip(RoundedCornerShape(44.dp))
                .background(Brush.verticalGradient(listOf(RemoteBodyTop, RemoteBodyBottom)))
                .padding(1.5.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(43.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, RemoteBodyEdge.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // ROW 1: Power (left) | Small Status LEDs (center) | Mute (right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PhysicalRoundButton(
                            icon = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Power",
                            size = 54.dp,
                            iconTint = LumioRed,
                            onClick = { send(RemoteAction.POWER) },
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (!controlConnected && pairedHost.isNotBlank()) {
                                        RemoteHaptics.triggerTap(view, hapticStrength)
                                        onRetryConnect()
                                    } else if (pairedHost.isBlank()) {
                                        onOpenSettings()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.size(8.dp).background(statusColor, CircleShape))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(
                                            if (controlConnected) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.2f),
                                            CircleShape,
                                        ),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(
                                            if (isVoiceListening) LumioAmber else Color.White.copy(alpha = 0.2f),
                                            CircleShape,
                                        ),
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                statusLabel,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                        }

                        PhysicalRoundButton(
                            icon = Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = "Mute",
                            size = 54.dp,
                            onClick = { send(RemoteAction.MUTE) },
                        )
                    }

                    // ROW 2: Profile (left) | Mic / Voice Search (center) | Settings (right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PhysicalRoundButton(
                            icon = Icons.Rounded.Person,
                            contentDescription = "Profile",
                            size = 50.dp,
                            onClick = { send(RemoteAction.PROFILE) },
                        )
                        PhysicalRoundButton(
                            icon = Icons.Rounded.Mic,
                            contentDescription = "Voice Search",
                            size = 58.dp,
                            borderColor = if (isVoiceListening) LumioAmber else PhysicalButtonEdge,
                            iconTint = if (isVoiceListening) LumioAmber else Color.White,
                            onClick = {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                onRequestVoiceSearch()
                            },
                        )
                        PhysicalRoundButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = "TV Settings",
                            size = 50.dp,
                            onClick = { send(RemoteAction.SETTINGS) },
                        )
                    }

                    // SECTION 3: Light grey circular navigation ring + Black central OK button
                    Box(
                        modifier = Modifier
                            .size(214.dp)
                            .shadow(10.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(NavRingLight, NavRingShadow))),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(
                            onClick = { send(RemoteAction.UP) },
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(56.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up", tint = NavArrowDark, modifier = Modifier.size(34.dp))
                        }
                        IconButton(
                            onClick = { send(RemoteAction.DOWN) },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(56.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down", tint = NavArrowDark, modifier = Modifier.size(34.dp))
                        }
                        IconButton(
                            onClick = { send(RemoteAction.LEFT) },
                            modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(56.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Left", tint = NavArrowDark, modifier = Modifier.size(34.dp))
                        }
                        IconButton(
                            onClick = { send(RemoteAction.RIGHT) },
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(56.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Right", tint = NavArrowDark, modifier = Modifier.size(34.dp))
                        }

                        // Large black central OK button
                        Surface(
                            onClick = { send(RemoteAction.OK) },
                            shape = CircleShape,
                            color = PhysicalButtonBlack,
                            border = BorderStroke(1.5.dp, Color(0xFF3E4552)),
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(86.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("OK", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                        }
                    }

                    // ROW 4: Back (left) | Home (center) | TV (right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PhysicalRoundButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            size = 54.dp,
                            onClick = { send(RemoteAction.BACK) },
                        )
                        PhysicalRoundButton(
                            icon = Icons.Rounded.Home,
                            contentDescription = "Home",
                            size = 58.dp,
                            onClick = { send(RemoteAction.HOME) },
                        )
                        PhysicalRoundButton(
                            icon = Icons.Rounded.Tv,
                            contentDescription = "TV",
                            size = 54.dp,
                            onClick = { send(RemoteAction.TV_MODE) },
                        )
                    }

                    // ROW 5: Wide Blue Live TV Button
                    Surface(
                        onClick = { send(RemoteAction.LIVE_TV) },
                        shape = RoundedCornerShape(26.dp),
                        color = Color.Transparent,
                        shadowElevation = 5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(Brush.verticalGradient(listOf(LiveTvBlueTop, LiveTvBlueBottom))),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("LIVE TV", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontSize = 14.sp)
                        }
                    }

                    // ROW 6: Vertical VOL rocker (left) | Menu (center) | Vertical CH rocker (right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PhysicalVerticalRocker(
                            label = "VOL",
                            onUp = { send(RemoteAction.VOLUME_UP) },
                            onDown = { send(RemoteAction.VOLUME_DOWN) },
                        )

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PhysicalRoundButton(
                                icon = Icons.Rounded.Menu,
                                contentDescription = "Menu",
                                size = 56.dp,
                                onClick = { send(RemoteAction.MENU) },
                            )
                            if (volumeState != null && volumeState.max > 0) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    if (volumeState.muted) "MUTE" else "VOL ${volumeState.level}",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        PhysicalVerticalRocker(
                            label = "CH",
                            onUp = { send(RemoteAction.CHANNEL_UP) },
                            onDown = { send(RemoteAction.CHANNEL_DOWN) },
                        )
                    }

                    // ROWS 7 & 8: App Shortcuts (2x2 grid)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            AppShortcutPill(
                                text = "NETFLIX",
                                background = Color(0xFF0A0B0E),
                                textColor = NetflixRed,
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.SHORTCUT_NETFLIX) },
                            )
                            AppShortcutPill(
                                text = "YouTube",
                                background = Color(0xFFF6F7F9),
                                textColor = YouTubeRed,
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.SHORTCUT_YOUTUBE) },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            AppShortcutPill(
                                text = "prime video",
                                background = PrimeBlue,
                                textColor = Color.White,
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.SHORTCUT_PRIME) },
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                AppShortcutPill(
                                    text = "TLDR",
                                    background = Color(0xFF151820),
                                    textColor = LumioAmber,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { send(RemoteAction.SHORTCUT_TLDR) },
                                )
                                IconButton(
                                    onClick = { showTldrDialog = true },
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Configure TLDR",
                                        tint = Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    // ROW 9: Bottom shortcut row (Assistant/Voice | Input | Keyboard)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PhysicalRoundButton(
                                icon = Icons.Rounded.Mic,
                                contentDescription = "Assistant",
                                size = 48.dp,
                                onClick = {
                                    RemoteHaptics.triggerTap(view, hapticStrength)
                                    onRequestVoiceSearch()
                                },
                            )
                            Spacer(Modifier.height(3.dp))
                            Text("Assistant", color = Color.White.copy(alpha = 0.6f), fontSize = 9.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PhysicalRoundButton(
                                icon = Icons.Rounded.Input,
                                contentDescription = "Input Source",
                                size = 48.dp,
                                onClick = { send(RemoteAction.INPUT) },
                            )
                            Spacer(Modifier.height(3.dp))
                            Text("Input", color = Color.White.copy(alpha = 0.6f), fontSize = 9.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PhysicalRoundButton(
                                icon = Icons.Rounded.Keyboard,
                                contentDescription = "Keyboard",
                                size = 48.dp,
                                onClick = {
                                    RemoteHaptics.triggerTap(view, hapticStrength)
                                    onOpenKeyboard()
                                },
                            )
                            Spacer(Modifier.height(3.dp))
                            Text("Keyboard", color = Color.White.copy(alpha = 0.6f), fontSize = 9.sp)
                        }
                    }

                    // Subtle feedback line
                    Text(
                        feedback,
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )

                    // Lumio Branding at bottom of physical remote
                    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                        Box(
                            modifier = Modifier
                                .offset(x = 14.dp, y = (-4).dp)
                                .width(14.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(LumioAmber),
                        )
                        Text(
                            "Lumio",
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhysicalRoundButton(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    iconTint: Color = Color.White,
    borderColor: Color = PhysicalButtonEdge,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = PhysicalButtonBlack,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 5.dp,
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(size * 0.44f))
        }
    }
}

@Composable
private fun PhysicalVerticalRocker(
    label: String,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = PhysicalButtonBlack,
        border = BorderStroke(1.dp, PhysicalButtonEdge),
        shadowElevation = 6.dp,
        modifier = Modifier
            .width(64.dp)
            .height(144.dp),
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
                    .clickable(onClick = onUp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "$label up", tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 12.dp))
                Text(
                    label,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 12.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(onClick = onDown),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "$label down", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun AppShortcutPill(
    text: String,
    background: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = background,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        shadowElevation = 4.dp,
        modifier = modifier.height(46.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text,
                color = textColor,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                letterSpacing = 0.4.sp,
            )
        }
    }
}
