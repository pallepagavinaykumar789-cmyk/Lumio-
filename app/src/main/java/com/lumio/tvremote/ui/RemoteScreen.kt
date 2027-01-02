package com.lumio.tvremote.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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

// Premium matte-black remote palette with white/soft-grey icons and electric-blue highlights
private val MatteOuterTop = Color(0xFF0A0B0E)
private val MatteOuterBottom = Color(0xFF050608)
private val ChassisTop = Color(0xFF17191E)
private val ChassisBottom = Color(0xFF101216)
private val ChassisRim = Color(0xFF262A32)

private val KeyTop = Color(0xFF22252C)
private val KeyBottom = Color(0xFF16181D)
private val KeyBorderIdle = Color(0xFF2E333D)

private val AccentDiskTop = Color(0xFF0D0F13)
private val AccentDiskBottom = Color(0xFF060709)
private val RingOuterTop = Color(0xFF20232A)
private val RingOuterBottom = Color(0xFF15181E)
private val RingBorder = Color(0xFF2F3540)

private val IconWhite = Color(0xFFF2F4F7)
private val IconSoftGrey = Color(0xFFA6AEBA)
private val ElectricBlue = Color(0xFF3898FF)
private val PowerTint = Color(0xFFF2F4F7)
private val NetflixRed = Color(0xFFE50914)
private val YouTubeRed = Color(0xFFFF1A1A)
private val PrimeBlue = Color(0xFF00A8E1)
private val TldrAmber = Color(0xFFFFB800)

private const val PRESS_SCALE = 0.93f
private const val PRESS_ANIM_MS = 100

/**
 * Full-screen matte-black 2D animated Lumio TV Remote faithfully mirroring the uploaded
 * physical white remote layout (no scrolling on standard phones).
 *
 * Row layout (top → bottom):
 *  1. Power  ·  status pinhole  ·  Input
 *  2. Bookmark  ·  Assistant/Voice (raised)  ·  Settings
 *  3. Large circular D-pad ring (Up / Down / Left / Right / OK)
 *  4. Back  ·  Home (lowered)  ·  TV
 *  5. Volume +/− rocker  ·  Mute  ·  Channel ∧/∨ rocker
 *  6. 2×2 Apps: YouTube / Netflix, Prime Video / TLDR
 *  7. Media playback bar: Rewind · Play · Pause · Stop · Fast Forward
 */
@Composable
fun RemoteScreen(
    connectionStatus: TvConnectionStatus,
    pairedName: String,
    hasSavedPairing: Boolean,
    credentialRejected: Boolean,
    volumeState: AndroidTvV2Client.VolumeState?,
    feedback: String,
    isVoiceListening: Boolean,
    hapticStrength: HapticStrength,
    tvSearchFocused: Boolean = false,
    onRetryConnect: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenKeyboardSearch: () -> Unit = {},
    onAction: (RemoteAction) -> Unit,
    onRequestVoiceSearch: () -> Unit,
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

    val pulseTransition = rememberInfiniteTransition(label = "status_pulse")
    val connectingAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot_alpha",
    )

    val displayDotAlpha = if (connectionStatus == TvConnectionStatus.CONNECTING || isVoiceListening) {
        connectingAlpha
    } else {
        1f
    }

    // Never display TV IP addresses on the main remote screen.
    val cleanStatusHint = remember(feedback, connectionStatus, credentialRejected) {
        when {
            credentialRejected -> "Re-pair required"
            connectionStatus == TvConnectionStatus.ONLINE && feedback.equals("Connected", ignoreCase = true) -> ""
            connectionStatus == TvConnectionStatus.CONNECTING -> "Reconnecting…"
            feedback.contains(Regex("\\d{1,3}(\\.\\d{1,3}){3}")) -> ""
            else -> feedback
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(colors = listOf(MatteOuterTop, MatteOuterBottom)),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        val totalH = maxHeight
        val totalW = maxWidth

        // Discreet top status bar (~28dp) + remote body fills remaining height with zero scrolling.
        val statusBarH = 28.dp
        val bodyH = (totalH - statusBarH - 8.dp).coerceAtLeast(480.dp)
        val bodyW = minOf(totalW - 8.dp, 368.dp)

        // Proportional dimensions derived from bodyH & bodyW so every row fits without scrolling.
        val vPad = (bodyH * 0.025f).coerceIn(12.dp, 22.dp)
        val hPad = (bodyW * 0.075f).coerceIn(20.dp, 30.dp)
        val cornerRadius = (bodyW * 0.14f).coerceIn(38.dp, 54.dp)

        val topBtnSize = (bodyH * 0.072f).coerceIn(40.dp, 52.dp)
        val clusterBtnSize = (bodyH * 0.075f).coerceIn(42.dp, 54.dp)
        val assistantBtnSize = (clusterBtnSize * 1.12f).coerceIn(46.dp, 60.dp)
        val homeBtnSize = (clusterBtnSize * 1.08f).coerceIn(44.dp, 58.dp)
        val clusterShift = (bodyH * 0.014f).coerceIn(6.dp, 12.dp)

        val dpadSize = minOf(bodyW - (hPad * 1.6f), bodyH * 0.275f).coerceIn(154.dp, 224.dp)
        val okSize = (dpadSize * 0.375f).coerceIn(58.dp, 86.dp)

        val rockerH = (bodyH * 0.185f).coerceIn(104.dp, 152.dp)
        val rockerW = (bodyW * 0.185f).coerceIn(52.dp, 68.dp)
        val muteSize = (bodyH * 0.072f).coerceIn(42.dp, 54.dp)

        val appRowH = (bodyH * 0.056f).coerceIn(32.dp, 46.dp)
        val appGap = (bodyH * 0.011f).coerceIn(5.dp, 10.dp)
        val mediaH = (bodyH * 0.054f).coerceIn(32.dp, 44.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 0. MINIMAL TOP STATUS STRIP (tiny green dot + ONLINE; zero IP address!)
            Row(
                modifier = Modifier
                    .width(bodyW)
                    .height(statusBarH)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (connectionStatus != TvConnectionStatus.ONLINE) {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                if (credentialRejected || !hasSavedPairing) onOpenWifi() else onRetryConnect()
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer { alpha = displayDotAlpha }
                            .background(statusDotColor, CircleShape),
                    )
                    Text(
                        text = connectionStatus.label,
                        color = statusDotColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                    )
                    if (credentialRejected) {
                        Text(
                            text = "• RE-PAIR",
                            color = ElectricBlue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (tvSearchFocused) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElectricBlue.copy(alpha = 0.16f))
                            .border(0.8.dp, ElectricBlue.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .clickable {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                onOpenKeyboardSearch()
                            }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "TYPE ON PHONE",
                            color = ElectricBlue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                        )
                    }
                } else if (cleanStatusHint.isNotBlank()) {
                    Text(
                        text = cleanStatusHint,
                        color = IconSoftGrey.copy(alpha = 0.72f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                    )
                } else {
                    Text(
                        text = if (pairedName.isNotBlank() &&
                            !pairedName.contains(Regex("\\d{1,3}(\\.\\d{1,3}){3}")) &&
                            pairedName.length <= 18
                        ) {
                            pairedName.uppercase()
                        } else {
                            "LUMIO"
                        },
                        color = IconSoftGrey.copy(alpha = 0.55f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.4.sp,
                    )
                }
            }

            // SCULPTED MATTE-BLACK PHYSICAL REMOTE CHASSIS
            Box(
                modifier = Modifier
                    .width(bodyW)
                    .height(bodyH)
                    .shadow(
                        elevation = 20.dp,
                        shape = RoundedCornerShape(cornerRadius),
                        ambientColor = Color.Black,
                        spotColor = Color.Black,
                    )
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(
                        Brush.verticalGradient(colors = listOf(ChassisTop, ChassisBottom)),
                    )
                    .border(
                        BorderStroke(1.dp, ChassisRim.copy(alpha = 0.85f)),
                        RoundedCornerShape(cornerRadius),
                    )
                    .padding(horizontal = hPad, vertical = vPad),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // ROW 1: POWER  ·  tiny mic/LED dot  ·  INPUT
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MatteCircleKey(
                            size = topBtnSize,
                            contentDescription = "Power",
                            glowColor = ElectricBlue,
                            onClick = { send(RemoteAction.POWER) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = null,
                                tint = PowerTint,
                                modifier = Modifier.size(topBtnSize * 0.44f),
                            )
                        }

                        // Tiny center pinhole mirroring the physical remote photo
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .graphicsLayer { alpha = if (isVoiceListening) displayDotAlpha else 0.7f }
                                .background(
                                    color = when {
                                        isVoiceListening -> ElectricBlue
                                        connectionStatus == TvConnectionStatus.ONLINE -> LumioGreen.copy(alpha = 0.85f)
                                        else -> Color(0xFF07080A)
                                    },
                                    shape = CircleShape,
                                )
                                .border(0.5.dp, Color(0xFF2B303A), CircleShape),
                        )

                        MatteCircleKey(
                            size = topBtnSize,
                            contentDescription = "Input",
                            glowColor = ElectricBlue,
                            onClick = { send(RemoteAction.INPUT) },
                        ) {
                            InputGlyph(
                                color = IconWhite,
                                modifier = Modifier.size(topBtnSize * 0.40f),
                            )
                        }
                    }

                    // ROW 2: BOOKMARK  ·  ASSISTANT / VOICE (raised center)  ·  SETTINGS
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MatteCircleKey(
                            size = clusterBtnSize,
                            contentDescription = "Bookmark",
                            glowColor = ElectricBlue,
                            onClick = { send(RemoteAction.BOOKMARK) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = IconSoftGrey,
                                modifier = Modifier.size(clusterBtnSize * 0.42f),
                            )
                        }

                        MatteCircleKey(
                            size = assistantBtnSize,
                            contentDescription = "Assistant Voice Control",
                            topColor = AccentDiskTop,
                            bottomColor = AccentDiskBottom,
                            idleBorder = if (isVoiceListening) ElectricBlue else ElectricBlue.copy(alpha = 0.35f),
                            glowColor = ElectricBlue,
                            modifier = Modifier.offset(y = -clusterShift),
                            onClick = {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                onRequestVoiceSearch()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = if (isVoiceListening) ElectricBlue else IconWhite,
                                modifier = Modifier.size(assistantBtnSize * 0.44f),
                            )
                        }

                        MatteCircleKey(
                            size = clusterBtnSize,
                            contentDescription = "Settings",
                            glowColor = ElectricBlue,
                            onClick = { send(RemoteAction.SETTINGS) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = IconSoftGrey,
                                modifier = Modifier.size(clusterBtnSize * 0.42f),
                            )
                        }
                    }

                    // ROW 3: LARGE CIRCULAR NAVIGATION RING (UP / DOWN / LEFT / RIGHT / OK)
                    MatteDpadRing(
                        ringSize = dpadSize,
                        okSize = okSize,
                        onUp = { send(RemoteAction.UP) },
                        onDown = { send(RemoteAction.DOWN) },
                        onLeft = { send(RemoteAction.LEFT) },
                        onRight = { send(RemoteAction.RIGHT) },
                        onOk = { send(RemoteAction.OK) },
                    )

                    // ROW 4: BACK  ·  HOME (lowered center)  ·  TV
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MatteCircleKey(
                            size = clusterBtnSize,
                            contentDescription = "Back",
                            glowColor = ElectricBlue,
                            onClick = { send(RemoteAction.BACK) },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                tint = IconWhite,
                                modifier = Modifier.size(clusterBtnSize * 0.44f),
                            )
                        }

                        MatteCircleKey(
                            size = homeBtnSize,
                            contentDescription = "Home",
                            topColor = AccentDiskTop,
                            bottomColor = AccentDiskBottom,
                            idleBorder = Color(0xFF282D36),
                            glowColor = ElectricBlue,
                            modifier = Modifier.offset(y = clusterShift),
                            onClick = { send(RemoteAction.HOME) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = null,
                                tint = IconWhite,
                                modifier = Modifier.size(homeBtnSize * 0.44f),
                            )
                        }

                        MatteCircleKey(
                            size = clusterBtnSize,
                            contentDescription = "TV",
                            glowColor = ElectricBlue,
                            onClick = { send(RemoteAction.TV_MODE) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tv,
                                contentDescription = null,
                                tint = IconSoftGrey,
                                modifier = Modifier.size(clusterBtnSize * 0.42f),
                            )
                        }
                    }

                    // ROW 5: VOLUME ROCKER  ·  MUTE  ·  CHANNEL ROCKER
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MatteRockerPill(
                            width = rockerW,
                            height = rockerH,
                            topIcon = Icons.Rounded.Add,
                            topDesc = "Volume Up",
                            centerLabel = if (volumeState != null && volumeState.max > 0 && !volumeState.muted) {
                                "${volumeState.level}"
                            } else {
                                "VOL"
                            },
                            bottomIcon = Icons.Rounded.Remove,
                            bottomDesc = "Volume Down",
                            onTop = { send(RemoteAction.VOLUME_UP) },
                            onBottom = { send(RemoteAction.VOLUME_DOWN) },
                        )

                        MatteCircleKey(
                            size = muteSize,
                            contentDescription = "Mute",
                            idleBorder = if (volumeState?.muted == true) ElectricBlue.copy(alpha = 0.7f) else KeyBorderIdle,
                            glowColor = ElectricBlue,
                            onClick = { send(RemoteAction.MUTE) },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                contentDescription = null,
                                tint = if (volumeState?.muted == true) ElectricBlue else IconWhite,
                                modifier = Modifier.size(muteSize * 0.42f),
                            )
                        }

                        MatteRockerPill(
                            width = rockerW,
                            height = rockerH,
                            topIcon = Icons.Rounded.KeyboardArrowUp,
                            topDesc = "Channel Up",
                            centerLabel = "CH",
                            bottomIcon = Icons.Rounded.KeyboardArrowDown,
                            bottomDesc = "Channel Down",
                            onTop = { send(RemoteAction.CHANNEL_UP) },
                            onBottom = { send(RemoteAction.CHANNEL_DOWN) },
                        )
                    }

                    // ROW 6: 2×2 STREAMING APP SHORTCUTS (YouTube / Netflix, Prime Video / TLDR)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(appGap),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(appGap * 1.15f),
                        ) {
                            AppShortcutPill(
                                height = appRowH,
                                contentDescription = "YouTube",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.SHORTCUT_YOUTUBE) },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    YouTubeBadge(modifier = Modifier.size(width = 16.dp, height = 11.dp))
                                    Text(
                                        text = "YouTube",
                                        color = IconWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            AppShortcutPill(
                                height = appRowH,
                                contentDescription = "Netflix",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.SHORTCUT_NETFLIX) },
                            ) {
                                Text(
                                    text = "NETFLIX",
                                    color = NetflixRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(appGap * 1.15f),
                        ) {
                            AppShortcutPill(
                                height = appRowH,
                                contentDescription = "Prime Video",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.SHORTCUT_PRIME) },
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "prime video",
                                        color = IconWhite,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(26.dp)
                                            .height(2.dp)
                                            .background(PrimeBlue, RoundedCornerShape(2.dp)),
                                    )
                                }
                            }
                            AppShortcutPill(
                                height = appRowH,
                                contentDescription = "TLDR",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.SHORTCUT_TLDR) },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(TldrAmber, CircleShape),
                                    )
                                    Text(
                                        text = "TLDR",
                                        color = IconWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.2.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    // ROW 7: COMPACT MEDIA CONTROLS (Rewind · Play · Pause · Stop · Fast Forward)
                    Surface(
                        shape = RoundedCornerShape(mediaH / 2),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, KeyBorderIdle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(mediaH),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(colors = listOf(KeyTop, KeyBottom))),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MediaSegmentKey(
                                icon = Icons.Rounded.FastRewind,
                                contentDescription = "Rewind",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.REWIND) },
                            )
                            MediaSegmentKey(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.PLAY) },
                            )
                            MediaSegmentKey(
                                icon = Icons.Rounded.Pause,
                                contentDescription = "Pause",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.PAUSE) },
                            )
                            MediaSegmentKey(
                                icon = Icons.Rounded.Stop,
                                contentDescription = "Stop",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.STOP) },
                            )
                            MediaSegmentKey(
                                icon = Icons.Rounded.FastForward,
                                contentDescription = "Fast Forward",
                                modifier = Modifier.weight(1f),
                                onClick = { send(RemoteAction.FAST_FORWARD) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatteCircleKey(
    size: Dp,
    contentDescription: String,
    modifier: Modifier = Modifier,
    topColor: Color = KeyTop,
    bottomColor: Color = KeyBottom,
    idleBorder: Color = KeyBorderIdle,
    glowColor: Color = ElectricBlue,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESS_SCALE else 1f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "matte_circle_scale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) glowColor else idleBorder,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "matte_circle_border",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.28f else 0f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "matte_circle_glow",
    )

    Box(
        modifier = modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 12.dp else 4.dp,
                shape = CircleShape,
                ambientColor = if (pressed) glowColor else Color.Black,
                spotColor = if (pressed) glowColor else Color.Black,
            )
            .clip(CircleShape)
            .background(Brush.verticalGradient(colors = listOf(topColor, bottomColor)))
            .background(Brush.radialGradient(colors = listOf(glowColor.copy(alpha = glowAlpha), Color.Transparent)))
            .border(BorderStroke(1.dp, borderColor), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = glowColor),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MatteDpadRing(
    ringSize: Dp,
    okSize: Dp,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onOk: () -> Unit,
) {
    val dirHitSize = ((ringSize - okSize) / 2f).coerceAtLeast(42.dp)

    Box(
        modifier = Modifier
            .size(ringSize)
            .shadow(elevation = 12.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(Brush.verticalGradient(colors = listOf(RingOuterTop, RingOuterBottom)))
            .border(BorderStroke(1.2.dp, RingBorder), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        DpadArrowKey(
            icon = Icons.Rounded.KeyboardArrowUp,
            contentDescription = "Up",
            hitSize = dirHitSize,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp),
            onClick = onUp,
        )
        DpadArrowKey(
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = "Down",
            hitSize = dirHitSize,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
            onClick = onDown,
        )
        DpadArrowKey(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            contentDescription = "Left",
            hitSize = dirHitSize,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 2.dp),
            onClick = onLeft,
        )
        DpadArrowKey(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "Right",
            hitSize = dirHitSize,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp),
            onClick = onRight,
        )

        MatteCircleKey(
            size = okSize,
            contentDescription = "OK",
            topColor = ChassisTop,
            bottomColor = AccentDiskBottom,
            idleBorder = Color(0xFF333946),
            glowColor = ElectricBlue,
            onClick = onOk,
        ) {
            Text(
                text = "OK",
                color = IconWhite,
                fontSize = (okSize.value * 0.22f).coerceIn(13f, 17f).sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
        }
    }
}

@Composable
private fun DpadArrowKey(
    icon: ImageVector,
    contentDescription: String,
    hitSize: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "dpad_scale",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.34f else 0f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "dpad_glow",
    )
    val tint by animateColorAsState(
        targetValue = if (pressed) ElectricBlue else IconSoftGrey,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "dpad_tint",
    )

    Box(
        modifier = modifier
            .size(hitSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                Brush.radialGradient(colors = listOf(ElectricBlue.copy(alpha = glowAlpha), Color.Transparent)),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = ElectricBlue),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size((hitSize * 0.52f).coerceIn(22.dp, 30.dp)),
        )
    }
}

@Composable
private fun MatteRockerPill(
    width: Dp,
    height: Dp,
    topIcon: ImageVector,
    topDesc: String,
    centerLabel: String,
    bottomIcon: ImageVector,
    bottomDesc: String,
    onTop: () -> Unit,
    onBottom: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(width / 2),
        color = Color.Transparent,
        border = BorderStroke(1.dp, KeyBorderIdle),
        shadowElevation = 4.dp,
        modifier = Modifier
            .width(width)
            .height(height),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(colors = listOf(KeyTop, KeyBottom))),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RockerHalf(
                icon = topIcon,
                contentDescription = topDesc,
                modifier = Modifier.weight(1f),
                onClick = onTop,
            )
            Text(
                text = centerLabel,
                color = IconSoftGrey.copy(alpha = 0.7f),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            )
            RockerHalf(
                icon = bottomIcon,
                contentDescription = bottomDesc,
                modifier = Modifier.weight(1f),
                onClick = onBottom,
            )
        }
    }
}

@Composable
private fun RockerHalf(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "rocker_scale",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.30f else 0f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "rocker_glow",
    )
    val tint by animateColorAsState(
        targetValue = if (pressed) ElectricBlue else IconWhite,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "rocker_tint",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.radialGradient(colors = listOf(ElectricBlue.copy(alpha = glowAlpha), Color.Transparent)),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = ElectricBlue),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

@Composable
private fun AppShortcutPill(
    height: Dp,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape: Shape = RoundedCornerShape(height / 2)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESS_SCALE else 1f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "app_pill_scale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) ElectricBlue else KeyBorderIdle,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "app_pill_border",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.24f else 0f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "app_pill_glow",
    )

    Box(
        modifier = modifier
            .height(height)
            .semantics { this.contentDescription = contentDescription }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 10.dp else 3.dp,
                shape = shape,
                ambientColor = if (pressed) ElectricBlue else Color.Black,
                spotColor = if (pressed) ElectricBlue else Color.Black,
            )
            .clip(shape)
            .background(Brush.verticalGradient(colors = listOf(KeyTop, KeyBottom)))
            .background(Brush.radialGradient(colors = listOf(ElectricBlue.copy(alpha = glowAlpha), Color.Transparent)))
            .border(BorderStroke(1.dp, borderColor), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = ElectricBlue),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MediaSegmentKey(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "media_seg_scale",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.30f else 0f,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "media_seg_glow",
    )
    val tint by animateColorAsState(
        targetValue = if (pressed) ElectricBlue else IconSoftGrey,
        animationSpec = tween(durationMillis = PRESS_ANIM_MS),
        label = "media_seg_tint",
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(
                Brush.radialGradient(colors = listOf(ElectricBlue.copy(alpha = glowAlpha), Color.Transparent)),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, color = ElectricBlue),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(19.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

/**
 * Custom crisp Input glyph matching the physical remote's rounded rectangle + right arrow.
 */
@Composable
private fun InputGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = size.minDimension * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        // Rounded box frame on the right
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.22f, h * 0.12f),
            size = Size(w * 0.68f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = stroke,
        )
        // Arrow pointing right into the screen
        val path = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            lineTo(w * 0.58f, h * 0.50f)
            moveTo(w * 0.42f, h * 0.33f)
            lineTo(w * 0.59f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.67f)
        }
        drawPath(path = path, color = color, style = stroke)
    }
}

/**
 * Minimal rounded red play badge for YouTube shortcut button.
 */
@Composable
private fun YouTubeBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = YouTubeRed,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(h * 0.32f, h * 0.32f),
        )
        val play = Path().apply {
            moveTo(w * 0.39f, h * 0.25f)
            lineTo(w * 0.70f, h * 0.50f)
            lineTo(w * 0.39f, h * 0.75f)
            close()
        }
        drawPath(play, color = Color.White)
    }
}
