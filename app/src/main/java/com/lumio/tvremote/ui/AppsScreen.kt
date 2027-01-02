package com.lumio.tvremote.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumio.tvremote.core.RemoteAction
import com.lumio.tvremote.ui.theme.LumioAccent
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioGrey
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioYellow
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.RemoteHaptics
import com.lumio.tvremote.vm.LumioRemoteViewModel
import com.lumio.tvremote.vm.TldrInstallStatus

private val MatteTileTop = Color(0xFF1D2028)
private val MatteTileBottom = Color(0xFF121419)
private val MatteTileBorder = Color(0xFF2B313C)
private val NetflixRed = Color(0xFFE50914)
private val YouTubeRed = Color(0xFFFF1A1A)
private val PrimeBlue = Color(0xFF00A8E1)
private val TldrAmber = Color(0xFFFFB800)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsScreen(
    controlConnected: Boolean,
    currentAppPackage: String?,
    currentAppLabel: String? = null,
    seenTvPackages: List<String> = emptyList(),
    tldrPackageName: String,
    tldrPackageVerified: Boolean = false,
    tldrInstallStatus: TldrInstallStatus = TldrInstallStatus.UNKNOWN,
    tldrChecking: Boolean = false,
    tldrStatusMessage: String? = null,
    hapticStrength: HapticStrength,
    onAction: (RemoteAction) -> Unit,
    onCheckTldrInstalled: () -> Unit = {},
    onSaveTldrPackage: (packageName: String, verifiedFromTv: Boolean) -> Unit,
) {
    val view = LocalView.current
    var manualTldrPkg by remember(tldrPackageName) { mutableStateOf(tldrPackageName) }

    val (statusLabel, statusColor) = when (tldrInstallStatus) {
        TldrInstallStatus.INSTALLED_COMPANION -> "Installed on TV" to LumioGreen
        TldrInstallStatus.DETECTED_BY_TV -> "Detected on TV" to LumioGreen
        TldrInstallStatus.NOT_INSTALLED -> "Not installed on TV" to LumioRed
        TldrInstallStatus.DISABLED_OR_NOT_LAUNCHABLE -> "Disabled / No TV launcher" to LumioYellow
        TldrInstallStatus.COMPANION_UNREACHABLE -> "TV Display offline" to LumioGrey
        TldrInstallStatus.UNKNOWN -> if (tldrPackageVerified) "Verified target" to LumioGreen else "Not checked yet" to LumioGrey
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Apps",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    if (controlConnected) {
                        "Launch directly on your Lumio Vision 9 TV"
                    } else {
                        "Connect to your TV first to launch apps remotely"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(if (controlConnected) LumioGreen else LumioGrey, CircleShape),
                )
                Text(
                    if (controlConnected) "ONLINE" else "OFFLINE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = if (controlConnected) LumioGreen else LumioGrey,
                )
            }
        }

        // Featured official TLDR shortcut card (matches matte-black remote aesthetic)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                width = 1.dp,
                color = if (tldrInstallStatus == TldrInstallStatus.NOT_INSTALLED) {
                    LumioRed.copy(alpha = 0.65f)
                } else {
                    LumioAccent.copy(alpha = 0.35f)
                },
            ),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Recognizable TLDR amber badge matching the physical/digital remote key
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(TldrAmber, Color(0xFFD99400)),
                                ),
                            )
                            .border(1.dp, Color(0xFFFFD866).copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
                    ) {
                        Text(
                            text = "TLDR",
                            color = Color(0xFF0A0B0E),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            letterSpacing = 0.4.sp,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "TLDR",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Official Lumio TV app",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = tldrPackageName,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = LumioAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Honest live installation/detection status pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    val icon = when (tldrInstallStatus) {
                        TldrInstallStatus.INSTALLED_COMPANION,
                        TldrInstallStatus.DETECTED_BY_TV,
                        -> Icons.Rounded.CheckCircle
                        TldrInstallStatus.NOT_INSTALLED,
                        TldrInstallStatus.DISABLED_OR_NOT_LAUNCHABLE,
                        -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.Tv
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = statusLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                    )
                }

                if (!tldrStatusMessage.isNullOrBlank()) {
                    val isError = tldrInstallStatus == TldrInstallStatus.NOT_INSTALLED ||
                        tldrInstallStatus == TldrInstallStatus.DISABLED_OR_NOT_LAUNCHABLE
                    val tint = when {
                        tldrInstallStatus == TldrInstallStatus.NOT_INSTALLED -> LumioRed
                        tldrInstallStatus == TldrInstallStatus.DISABLED_OR_NOT_LAUNCHABLE -> LumioYellow
                        tldrInstallStatus == TldrInstallStatus.INSTALLED_COMPANION -> LumioGreen
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        color = if (isError) tint.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isError) tint.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = tldrStatusMessage,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) tint else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MatteAppShortcutButton(
                        title = "Open TLDR on TV",
                        subtitle = "Direct TV launch",
                        accentColor = TldrAmber,
                        idleBorderColor = LumioAccent.copy(alpha = 0.45f),
                        hapticStrength = hapticStrength,
                        modifier = Modifier.weight(1.4f),
                        onClick = { onAction(RemoteAction.SHORTCUT_TLDR) },
                    )
                    MatteActionPillButton(
                        enabled = !tldrChecking,
                        hapticStrength = hapticStrength,
                        modifier = Modifier.weight(1f),
                        onClick = onCheckTldrInstalled,
                    ) {
                        if (tldrChecking) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = LumioAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Checking…",
                                color = Color(0xFFF2F4F7),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = LumioAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Check on TV",
                                color = Color(0xFFF2F4F7),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Text(
                    "Launches strictly on your Lumio Vision 9 TV — never on your phone. For exact PackageManager detection & direct launch, open 'Lumio TV Display' once on your TV.",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Matte-black 2×2 TV App Shortcuts grid matching the remote layout
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "TV App Shortcuts",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MatteAppShortcutButton(
                        title = "YouTube",
                        subtitle = "TV app",
                        accentColor = YouTubeRed,
                        hapticStrength = hapticStrength,
                        modifier = Modifier.weight(1f),
                        onClick = { onAction(RemoteAction.SHORTCUT_YOUTUBE) },
                    )
                    MatteAppShortcutButton(
                        title = "Netflix",
                        subtitle = "TV app",
                        accentColor = NetflixRed,
                        hapticStrength = hapticStrength,
                        modifier = Modifier.weight(1f),
                        onClick = { onAction(RemoteAction.SHORTCUT_NETFLIX) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MatteAppShortcutButton(
                        title = "Prime Video",
                        subtitle = "TV app",
                        accentColor = PrimeBlue,
                        hapticStrength = hapticStrength,
                        modifier = Modifier.weight(1f),
                        onClick = { onAction(RemoteAction.SHORTCUT_PRIME) },
                    )
                    MatteAppShortcutButton(
                        title = "TLDR",
                        subtitle = if (tldrInstallStatus == TldrInstallStatus.NOT_INSTALLED) "Not installed" else "Lumio TV",
                        accentColor = TldrAmber,
                        hapticStrength = hapticStrength,
                        modifier = Modifier.weight(1f),
                        onClick = { onAction(RemoteAction.SHORTCUT_TLDR) },
                    )
                }
            }
        }

        // Live foreground app detector — lets the user confirm or override the exact TV package
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Live TV App Detector",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Open TLDR on your Lumio Vision 9 with your physical remote while connected here to see the foreground package reported by Android TV Remote V2 (field 20).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            !currentAppPackage.isNullOrBlank() && !currentAppLabel.isNullOrBlank() ->
                                "$currentAppLabel\n$currentAppPackage"
                            !currentAppPackage.isNullOrBlank() -> currentAppPackage
                            else -> "Waiting for TV app report…"
                        },
                        modifier = Modifier.padding(12.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (!currentAppPackage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSaveTldrPackage(currentAppPackage, true)
                        }) {
                            Text("Save & Use as TLDR")
                        }
                    }
                }
                if (seenTvPackages.isNotEmpty()) {
                    Text(
                        "Detected apps (tap to use as TLDR):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        seenTvPackages.forEach { pkg ->
                            val isSelected = pkg.equals(tldrPackageName, ignoreCase = true)
                            val isOfficialTldr = pkg.equals(LumioRemoteViewModel.DEFAULT_TLDR_PACKAGE, ignoreCase = true)
                            val chipBg = when {
                                isSelected -> LumioAccent.copy(alpha = 0.22f)
                                isOfficialTldr -> TldrAmber.copy(alpha = 0.16f)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            val chipBorder = when {
                                isSelected -> LumioAccent
                                isOfficialTldr -> TldrAmber
                                else -> MaterialTheme.colorScheme.outline
                            }
                            val chipText = when {
                                isSelected -> LumioAccent
                                isOfficialTldr -> TldrAmber
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Surface(
                                color = chipBg,
                                border = BorderStroke(1.dp, chipBorder),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        RemoteHaptics.triggerTap(view, hapticStrength)
                                        manualTldrPkg = pkg
                                        onSaveTldrPackage(pkg, true)
                                    },
                            ) {
                                Text(
                                    text = if (isOfficialTldr) "$pkg (TLDR)" else pkg,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = chipText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    "Note: Google TV Android 14 Play Store can block market://launch?id=ai.lumiolabs.tldr links. Open 'Lumio TV Display' on your TV so this remote can check & launch TLDR directly via Android PackageManager.",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = manualTldrPkg,
                    onValueChange = { manualTldrPkg = it },
                    label = { Text("TLDR package identifier") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (tldrPackageName != LumioRemoteViewModel.DEFAULT_TLDR_PACKAGE) {
                        TextButton(
                            onClick = {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                manualTldrPkg = LumioRemoteViewModel.DEFAULT_TLDR_PACKAGE
                                onSaveTldrPackage(LumioRemoteViewModel.DEFAULT_TLDR_PACKAGE, false)
                            },
                        ) {
                            Text("Reset default")
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    OutlinedButton(
                        enabled = manualTldrPkg.isNotBlank(),
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSaveTldrPackage(manualTldrPkg.trim(), false)
                        },
                    ) {
                        Text("Save Target")
                    }
                }
            }
        }

        // Honest OTT Discovery Card (never fabricates movie data or release dates)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "Lumio OTT Discovery",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "No OTT catalog API is configured in this build yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "To avoid showing fabricated release dates or streaming availability, trending movies and OTT posters stay empty until a real catalog API (such as TMDB) is connected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun MatteAppShortcutButton(
    title: String,
    subtitle: String,
    accentColor: Color,
    hapticStrength: HapticStrength,
    modifier: Modifier = Modifier,
    idleBorderColor: Color = MatteTileBorder,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "appBtnScale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed) LumioAccent else idleBorderColor,
        animationSpec = tween(durationMillis = 100),
        label = "appBtnBorder",
    )
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .height(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 10.dp else 2.dp,
                shape = shape,
                ambientColor = if (pressed) LumioAccent else Color.Black,
                spotColor = if (pressed) LumioAccent else Color.Black,
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(MatteTileTop, MatteTileBottom)))
            .then(
                if (pressed) {
                    Modifier.background(LumioAccent.copy(alpha = 0.14f))
                } else {
                    Modifier
                },
            )
            .border(width = if (pressed) 1.5.dp else 1.dp, color = borderColor, shape = shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    RemoteHaptics.triggerTap(view, hapticStrength)
                    onClick()
                },
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(accentColor, CircleShape),
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    color = Color(0xFFF2F4F7),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = Color(0xFF9AA2AE),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MatteActionPillButton(
    enabled: Boolean,
    hapticStrength: HapticStrength,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "pillScale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (pressed && enabled) LumioAccent else MatteTileBorder,
        animationSpec = tween(durationMillis = 100),
        label = "pillBorder",
    )
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .height(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.65f
            }
            .clip(shape)
            .background(Color(0xFF15181E))
            .then(
                if (pressed && enabled) {
                    Modifier.background(LumioAccent.copy(alpha = 0.14f))
                } else {
                    Modifier
                },
            )
            .border(width = if (pressed && enabled) 1.5.dp else 1.dp, color = borderColor, shape = shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    RemoteHaptics.triggerTap(view, hapticStrength)
                    onClick()
                },
            )
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}
