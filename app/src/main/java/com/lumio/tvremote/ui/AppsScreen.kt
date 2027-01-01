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
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.core.RemoteAction
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.RemoteHaptics

@Composable
fun AppsScreen(
    controlConnected: Boolean,
    currentAppPackage: String?,
    tldrPackageName: String,
    tldrPackageVerified: Boolean = false,
    hapticStrength: HapticStrength,
    onAction: (RemoteAction) -> Unit,
    onSaveTldrPackage: (packageName: String, verifiedFromTv: Boolean) -> Unit,
) {
    val view = LocalView.current
    var manualTldrPkg by remember(tldrPackageName) { mutableStateOf(tldrPackageName) }
    val tap: (RemoteAction) -> Unit = { action ->
        RemoteHaptics.triggerTap(view, hapticStrength)
        onAction(action)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Apps & Discover", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            if (controlConnected) "Launch apps directly on your Lumio TV via Wi-Fi." else "Connect to your TV first to launch apps remotely.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("TV App Shortcuts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { tap(RemoteAction.SHORTCUT_NETFLIX) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914)),
                        modifier = Modifier.weight(1f).height(50.dp),
                    ) {
                        Text("Netflix", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { tap(RemoteAction.SHORTCUT_YOUTUBE) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000)),
                        modifier = Modifier.weight(1f).height(50.dp),
                    ) {
                        Text("YouTube", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { tap(RemoteAction.SHORTCUT_PRIME) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A8E1)),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Prime Video", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(
                        onClick = { tap(RemoteAction.SHORTCUT_TLDR) },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(
                            if (tldrPackageName.isBlank()) "TLDR (Setup)" else "Open TLDR",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    "TLDR target: $tldrPackageName (${if (tldrPackageVerified) "Verified from TV" else "Default — verify below if launch fails"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Note: Google TV Remote V2 uses app deep links (netflix:// / youtube.com / market://launch?id=...) and cannot list installed TV apps automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Live foreground app detector — makes finding Lumio's exact TLDR package effortless & verified!
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Live TV App Detector (TLDR Fix)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Open TLDR on your Lumio Vision 9 with your physical remote while connected here to capture its exact installed package name (Remote V2 reports the active package in field 20).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        currentAppPackage ?: "Waiting for TV app report…",
                        modifier = Modifier.padding(12.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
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
                OutlinedTextField(
                    value = manualTldrPkg,
                    onValueChange = { manualTldrPkg = it },
                    label = { Text("TLDR package or deep link") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(
                        enabled = manualTldrPkg.isNotBlank(),
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSaveTldrPackage(manualTldrPkg.trim(), false)
                        },
                    ) {
                        Text("Save Manual Target")
                    }
                }
            }
        }

        // Honest OTT Discovery Card (never fabricates movie data or release dates)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Lumio OTT Discovery", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "No OTT catalog API is configured in this build yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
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
