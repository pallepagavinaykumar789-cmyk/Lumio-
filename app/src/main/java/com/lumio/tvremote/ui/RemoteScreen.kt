package com.lumio.tvremote.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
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
import com.lumio.tvremote.ui.theme.LumioYellow
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.RemoteHaptics
import com.lumio.tvremote.vm.TvConnectionStatus
import com.lumio.tvremote.wifi.AndroidTvV2Client

// Deep black / dark navy 2D animated remote palette
private val BgDeepBlack = Color(0xFF06090F)
private val BgDarkNavy = Color(0xFF0C1220)
private val ButtonTop = Color(0xFF1F293D)
private val ButtonBottom = Color(0xFF111726)
private val ButtonBorderIdle = Color(0xFF28344E)
private val GlowBlue = Color(0xFF3B82F6)
private val PowerRed = Color(0xFFEF4444)
private val NetflixRed = Color(0xFFE50914)
private val YouTubeRed = Color(0xFFFF0000)
private val PrimeBlue = Color(0xFF00A8E1)
private val LiveTvTeal = Color(0xFF0EA5E9)
private val TldrAmber = Color(0xFFFFB800)

private const val PRESS_SCALE = 0.94f
private const val ANIM_DURATION_MS = 125

@Composable
fun RemoteScreen(
    connectionStatus: TvConnectionStatus,
    pairedName: String,
    hasSavedPairing: Boolean,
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

    val statusDotColor = when (connectionStatus) {
        TvConnectionStatus.ONLINE -> LumioGreen
        TvConnectionStatus.CONNECTING -> LumioYellow
        TvConnectionStatus.OFFLINE -> LumioGrey
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BgDeepBlack, BgDarkNavy, BgDeepBlack),
                ),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 390.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 0. CLEAN TOP STATUS HEADER (No TV IP address shown!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0E1422))
                    .border(BorderStroke(1.dp, ButtonBorderIdle.copy(alpha = 0.7f)), RoundedCornerShape(16.dp))
                    .clickable {
                        if (connectionStatus != TvConnectionStatus.ONLINE) {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            if (hasSavedPairing) onRetryConnect() else onOpenWifi()
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (pairedName.isNotBlank()) pairedName else "Lumio Vision 9",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(statusDotColor, CircleShape),
                        )
                        Text(
                            text = connectionStatus.label,
                            color = statusDotColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Text(
                    text = "LUMIO",
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
            }

            // 1. TOP CONTROL SECTION: Power | Home | Back | Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedCircleButton(
                    icon = Icons.Rounded.PowerSettingsNew,
                    contentDescription = "Power",
                    size = 58.dp,
                    iconTint = PowerRed,
                    glowColor = PowerRed,
                    onClick = { send(RemoteAction.POWER) },
                )
                AnimatedCircleButton(
                    icon = Icons.Rounded.Home,
                    contentDescription = "Home",
                    size = 58.dp,
                    glowColor = GlowBlue,
                    onClick = { send(RemoteAction.HOME) },
                )
                AnimatedCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    size = 58.dp,
                    glowColor = GlowBlue,
                    onClick = { send(RemoteAction.BACK) },
                )
                AnimatedCircleButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    size = 58.dp,
                    glowColor = GlowBlue,
                    onClick = {
                        RemoteHaptics.triggerTap(view, hapticStrength)
                        onOpenSettings()
                    },
                )
            }

            // 2. LARGE 2D ANIMATED CIRCULAR D-PAD (5 independent interactive buttons!)
            Box(
                modifier = Modifier
                    .size(248.dp)
                    .shadow(elevation = 14.dp, shape = CircleShape, ambientColor = GlowBlue.copy(alpha = 0.15f))
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF1A2336), Color(0xFF0E1422)),
                        ),
                    )
                    .border(BorderStroke(1.5.dp, ButtonBorderIdle), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                DpadDirectionButton(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Up",
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
                    onClick = { send(RemoteAction.UP) },
                )
                DpadDirectionButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Down",
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                    onClick = { send(RemoteAction.DOWN) },
                )
                DpadDirectionButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Left",
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp),
                    onClick = { send(RemoteAction.LEFT) },
                )
                DpadDirectionButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Right",
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
                    onClick = { send(RemoteAction.RIGHT) },
                )

                // Independent Center OK Button
                AnimatedOkButton(onClick = { send(RemoteAction.OK) })
            }

            // 3. VOLUME (Left) | VOICE & KEYBOARD (Center) | CHANNEL (Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left Vertical Control: Vol + / Mute / Vol -
                VerticalControlPill(
                    topIcon = Icons.Rounded.Add,
                    topDesc = "Volume Up",
                    onTop = { send(RemoteAction.VOLUME_UP) },
                    centerIcon = Icons.AutoMirrored.Rounded.VolumeOff,
                    centerLabel = if (volumeState != null && volumeState.max > 0) {
                        if (volumeState.muted) "MUTE" else "${volumeState.level}"
                    } else "MUTE",
                    onCenter = { send(RemoteAction.MUTE) },
                    bottomIcon = Icons.Rounded.Remove,
                    bottomDesc = "Volume Down",
                    onBottom = { send(RemoteAction.VOLUME_DOWN) },
                )

                // Center Quick Access: TV Voice Mic + Keyboard
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AnimatedCircleButton(
                        icon = Icons.Rounded.Mic,
                        contentDescription = "TV Voice Control",
                        size = 64.dp,
                        iconTint = if (isVoiceListening) Color(0xFFFF7A18) else GlowBlue,
                        glowColor = if (isVoiceListening) Color(0xFFFF7A18) else GlowBlue,
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onRequestVoiceSearch()
                        },
                    )
                    AnimatedCircleButton(
                        icon = Icons.Rounded.Keyboard,
                        contentDescription = "Keyboard",
                        size = 54.dp,
                        glowColor = GlowBlue,
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onOpenKeyboard()
                        },
                    )
                }

                // Right Vertical Control: Channel + / CH / Channel -
                VerticalControlPill(
                    topIcon = Icons.Rounded.KeyboardArrowUp,
                    topDesc = "Channel Up",
                    onTop = { send(RemoteAction.CHANNEL_UP) },
                    centerIcon = null,
                    centerLabel = "CH",
                    onCenter = null,
                    bottomIcon = Icons.Rounded.KeyboardArrowDown,
                    bottomDesc = "Channel Down",
                    onBottom = { send(RemoteAction.CHANNEL_DOWN) },
                )
            }

            // 4. MEDIA CONTROLS: Previous | Play/Pause | Next
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedPillButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.REWIND) },
                )
                AnimatedPillButton(
                    icon = Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    modifier = Modifier.weight(1.25f),
                    onClick = { send(RemoteAction.PLAY_PAUSE) },
                )
                AnimatedPillButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.FAST_FORWARD) },
                )
            }

            // 5. STREAMING APP SHORTCUTS: YouTube | Netflix | Prime Video | Live TV (+ TLDR)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedAppButton(
                    label = "YouTube",
                    accentColor = YouTubeRed,
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.SHORTCUT_YOUTUBE) },
                )
                AnimatedAppButton(
                    label = "Netflix",
                    accentColor = NetflixRed,
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.SHORTCUT_NETFLIX) },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedAppButton(
                    label = "Prime Video",
                    accentColor = PrimeBlue,
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.SHORTCUT_PRIME) },
                )
                AnimatedAppButton(
                    label = "Live TV",
                    accentColor = LiveTvTeal,
                    icon = Icons.Rounded.LiveTv,
                    modifier = Modifier.weight(1f),
                    onClick = { send(RemoteAction.LIVE_TV) },
                )
            }
            AnimatedAppButton(
                label = "TLDR",
                accentColor = TldrAmber,
                modifier = Modifier.fillMaxWidth(0.55f),
                onClick = { send(RemoteAction.SHORTCUT_TLDR) },
            )

            // Subtle honest command status text
            Text(
                text = feedback,
                color = Color.White.copy(alpha = 0.52f),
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
private fun AnimatedCircleButton(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    iconTint: Color = Color.White,
    glowColor: Color = GlowBlue,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESS_SCALE else 1f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "circle_scale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) glowColor else ButtonBorderIdle,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "circle_border",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.32f else 0f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "circle_glow",
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 14.dp else 6.dp,
                shape = CircleShape,
                ambientColor = glowColor,
                spotColor = glowColor,
            )
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(colors = listOf(ButtonTop, ButtonBottom)),
            )
            .background(
                Brush.radialGradient(colors = listOf(glowColor.copy(alpha = glowAlpha), Color.Transparent)),
            )
            .border(BorderStroke(1.2.dp, borderColor), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = glowColor),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

@Composable
private fun DpadDirectionButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "dpad_dir_scale",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.45f else 0f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "dpad_dir_glow",
    )
    val tint by animateColorAsState(
        targetValue = if (pressed) Color.White else Color.White.copy(alpha = 0.85f),
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "dpad_dir_tint",
    )

    Box(
        modifier = modifier
            .size(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(GlowBlue.copy(alpha = glowAlpha), Color.Transparent),
                ),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = GlowBlue),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(34.dp),
        )
    }
}

@Composable
private fun AnimatedOkButton(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESS_SCALE else 1f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "ok_scale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) GlowBlue else ButtonBorderIdle,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "ok_border",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.36f else 0f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "ok_glow",
    )

    Box(
        modifier = Modifier
            .size(94.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 16.dp else 8.dp,
                shape = CircleShape,
                ambientColor = GlowBlue,
                spotColor = GlowBlue,
            )
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(colors = listOf(Color(0xFF23304A), Color(0xFF121A2A))),
            )
            .background(
                Brush.radialGradient(colors = listOf(GlowBlue.copy(alpha = glowAlpha), Color.Transparent)),
            )
            .border(BorderStroke(1.5.dp, borderColor), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = GlowBlue),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "OK",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
    }
}

@Composable
private fun VerticalControlPill(
    topIcon: ImageVector,
    topDesc: String,
    onTop: () -> Unit,
    centerIcon: ImageVector?,
    centerLabel: String,
    onCenter: (() -> Unit)?,
    bottomIcon: ImageVector,
    bottomDesc: String,
    onBottom: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(38.dp),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, ButtonBorderIdle),
        shadowElevation = 6.dp,
        modifier = Modifier
            .width(76.dp)
            .height(176.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(colors = listOf(ButtonTop, ButtonBottom))),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            PillSegment(icon = topIcon, contentDescription = topDesc, modifier = Modifier.weight(1f), onClick = onTop)
            if (onCenter != null && centerIcon != null) {
                PillSegment(
                    icon = centerIcon,
                    contentDescription = centerLabel,
                    modifier = Modifier.weight(0.9f),
                    iconSize = 20.dp,
                    onClick = onCenter,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = centerLabel,
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            PillSegment(icon = bottomIcon, contentDescription = bottomDesc, modifier = Modifier.weight(1f), onClick = onBottom)
        }
    }
}

@Composable
private fun PillSegment(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.34f else 0f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "pill_seg_glow",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.radialGradient(colors = listOf(GlowBlue.copy(alpha = glowAlpha), Color.Transparent)),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = GlowBlue),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun AnimatedPillButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESS_SCALE else 1f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "media_scale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) GlowBlue else ButtonBorderIdle,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "media_border",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.30f else 0f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "media_glow",
    )

    Box(
        modifier = modifier
            .height(52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(elevation = if (pressed) 12.dp else 4.dp, shape = shape, ambientColor = GlowBlue, spotColor = GlowBlue)
            .clip(shape)
            .background(Brush.verticalGradient(colors = listOf(ButtonTop, ButtonBottom)))
            .background(Brush.radialGradient(colors = listOf(GlowBlue.copy(alpha = glowAlpha), Color.Transparent)))
            .border(BorderStroke(1.1.dp, borderColor), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = GlowBlue),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun AnimatedAppButton(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESS_SCALE else 1f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "app_scale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) accentColor else ButtonBorderIdle,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "app_border",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.25f else 0f,
        animationSpec = tween(durationMillis = ANIM_DURATION_MS),
        label = "app_glow",
    )
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(elevation = if (pressed) 10.dp else 4.dp, shape = shape, ambientColor = accentColor, spotColor = accentColor)
            .clip(shape)
            .background(Brush.verticalGradient(colors = listOf(ButtonTop, ButtonBottom)))
            .background(Brush.radialGradient(colors = listOf(accentColor.copy(alpha = glowAlpha), Color.Transparent)))
            .border(BorderStroke(1.1.dp, borderColor), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = accentColor),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = label, tint = accentColor, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accentColor, CircleShape),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = label,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }
}
