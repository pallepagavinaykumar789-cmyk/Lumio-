package com.lumio.tvremote

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lumio.tvremote.ui.AppsScreen
import com.lumio.tvremote.ui.KeyboardScreen
import com.lumio.tvremote.ui.RemoteScreen
import com.lumio.tvremote.ui.SettingsScreen
import com.lumio.tvremote.ui.VoiceAssistantDialog
import com.lumio.tvremote.ui.WifiConnectScreen
import com.lumio.tvremote.ui.theme.LumioTheme
import com.lumio.tvremote.vm.LumioRemoteViewModel
import com.lumio.tvremote.wifi.PairingState

enum class AppTab(val label: String, val icon: ImageVector) {
    REMOTE("Remote", Icons.Rounded.SettingsRemote),
    APPS("Apps", Icons.Rounded.Apps),
    KEYBOARD("Keyboard", Icons.Rounded.Keyboard),
    SETTINGS("Settings", Icons.Rounded.Settings),
    WIFI("Wi-Fi", Icons.Rounded.Wifi),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: LumioRemoteViewModel = viewModel()
            val themeMode by vm.themeMode.collectAsState()

            LumioTheme(themeMode = themeMode) {
                var currentTab by rememberSaveable {
                    mutableStateOf(AppTab.REMOTE)
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> vm.onAppResumed()
                            Lifecycle.Event.ON_PAUSE -> vm.onAppPaused()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    vm.onVoicePermissionResult(granted)
                }

                val locationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    vm.onLocationPermissionResult(granted)
                }

                val hapticStrength by vm.hapticStrength.collectAsState()
                val remoteFeedback by vm.remoteFeedback.collectAsState()
                val tldrPackageName by vm.tldrPackageName.collectAsState()
                val tldrPackageVerified by vm.tldrPackageVerified.collectAsState()
                val tldrInstallStatus by vm.tldrInstallStatus.collectAsState()
                val tldrChecking by vm.tldrChecking.collectAsState()
                val tldrStatusMessage by vm.tldrStatusMessage.collectAsState()
                val isVoiceListening by vm.voiceListening.collectAsState()
                val pendingVoiceQuery by vm.pendingVoiceQuery.collectAsState()
                val assistantState by vm.assistantState.collectAsState()
                val spokenRepliesEnabled by vm.spokenRepliesEnabled.collectAsState()
                val connectionStatus by vm.connectionStatus.collectAsState()
                val discoveredTvs by vm.discoveredTvs.collectAsState()
                val isDiscovering by vm.isDiscovering.collectAsState()
                val discoveryError by vm.discoveryError.collectAsState()
                val pairingState by vm.pairingState.collectAsState()
                val lastProbe by vm.lastProbe.collectAsState()
                val controlReady by vm.controlReady.collectAsState()
                val credentialRejected by vm.credentialRejected.collectAsState()
                val pairedHost by vm.pairedHost.collectAsState()
                val pairedName by vm.pairedName.collectAsState()
                val lastProtocolEvent by vm.lastProtocolEvent.collectAsState()
                val currentAppPackage by vm.currentAppPackage.collectAsState()
                val seenTvPackages by vm.seenTvPackagesFlow.collectAsState()
                val volumeState by vm.volumeState.collectAsState()
                val imeState by vm.imeState.collectAsState()
                val tvSystemInfo by vm.tvSystemInfo.collectAsState()
                val tvVoiceSupported by vm.tvVoiceSupported.collectAsState()
                val searchFieldText by vm.searchFieldText.collectAsState()
                val wifiFeedback by vm.wifiFeedback.collectAsState()
                val healthSnapshot by vm.healthMonitor.snapshot.collectAsState()
                val healthLogs by vm.healthMonitor.logs.collectAsState()
                val testCases by vm.testCases.collectAsState()

                VoiceAssistantDialog(
                    state = assistantState,
                    spokenRepliesEnabled = spokenRepliesEnabled,
                    tvVoiceSupported = controlReady && tvVoiceSupported,
                    onToggleSpokenReplies = { vm.toggleSpokenReplies() },
                    onRetryListen = {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            vm.onVoicePermissionResult(true)
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onUsePhoneMic = {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            vm.startPhoneSpeechFallback()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onStartTvVoiceStream = {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            vm.triggerTvNativeAssistant()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onRunExampleQuery = { query -> vm.runAssistantTextQuery(query) },
                    onRequestLocationPermission = {
                        val hasLoc = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasLoc) {
                            vm.onLocationPermissionResult(true)
                        } else {
                            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                    },
                    onOpenUrl = { url -> vm.openExternalUrl(url) },
                    onDismiss = { vm.cancelVoiceSearch() },
                )

                // Editable confirmation dialog for phone speech-to-text before sending to TV
                pendingVoiceQuery?.let { initialSpoken ->
                    var edited by remember(initialSpoken) { mutableStateOf(initialSpoken) }
                    AlertDialog(
                        onDismissRequest = { vm.dismissVoicePreview() },
                        title = { Text("Voice Search Preview") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = edited,
                                    onValueChange = { edited = it },
                                    label = { Text("Edit recognized text") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    "Phone speech-to-text sends your query via YouTube TV deep link or TV text input (does not trigger the physical TV microphone).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = { vm.confirmVoiceSearchYouTube(edited) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Search on YouTube TV", color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = { vm.confirmVoiceSendToTvInput(edited) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Send to TV Input & Enter")
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { vm.dismissVoicePreview() }) { Text("Cancel") }
                        },
                    )
                }

                val pinState = pairingState as? PairingState.PinRequired
                if (currentTab == AppTab.REMOTE && pinState != null && (!vm.hasSavedPairing() || credentialRejected)) {
                    var pinInput by remember(pinState.host) { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = { },
                        title = { Text("Enter TV Pairing Code") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Your Lumio TV is showing a 6-character code. Enter it once to connect automatically from now on.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedTextField(
                                    value = pinInput,
                                    onValueChange = { if (it.length <= 6) pinInput = it.uppercase() },
                                    label = { Text("6-character PIN") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = { vm.submitPairingPin(pinInput.trim()) },
                                enabled = pinInput.trim().length == 6,
                            ) {
                                Text("Pair")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { currentTab = AppTab.WIFI }) {
                                Text("Wi-Fi Settings")
                            }
                        },
                    )
                }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0C0E12))
                                .navigationBarsPadding(),
                        ) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1F232B))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val tint = if (selected) Color(0xFF3898FF) else Color(0xFF7B8391)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                            .clickable { currentTab = tab },
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            tint = tint,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = tab.label,
                                            color = tint,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    },
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                    ) {
                        when (currentTab) {
                            AppTab.REMOTE -> RemoteScreen(
                                connectionStatus = connectionStatus,
                                pairedName = pairedName,
                                hasSavedPairing = vm.hasSavedPairing(),
                                credentialRejected = credentialRejected,
                                volumeState = volumeState,
                                feedback = remoteFeedback,
                                isVoiceListening = isVoiceListening,
                                hapticStrength = hapticStrength,
                                tvSearchFocused = imeState.focused,
                                onRetryConnect = { vm.reconnectControl() },
                                onOpenWifi = { currentTab = AppTab.WIFI },
                                onOpenKeyboardSearch = { currentTab = AppTab.KEYBOARD },
                                onAction = { vm.handleRemoteAction(it) },
                                onRequestVoiceSearch = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        vm.onVoicePermissionResult(true)
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                            )
                            AppTab.APPS -> AppsScreen(
                                controlConnected = controlReady,
                                currentAppPackage = currentAppPackage,
                                currentAppLabel = tvSystemInfo.activeAppLabel,
                                seenTvPackages = seenTvPackages,
                                tldrPackageName = tldrPackageName,
                                tldrPackageVerified = tldrPackageVerified,
                                tldrInstallStatus = tldrInstallStatus,
                                tldrChecking = tldrChecking,
                                tldrStatusMessage = tldrStatusMessage,
                                hapticStrength = hapticStrength,
                                onAction = { vm.handleRemoteAction(it) },
                                onCheckTldrInstalled = { vm.checkTldrInstalledOnTv() },
                                onSaveTldrPackage = { pkg, verifiedFromTv ->
                                    vm.saveTldrPackage(pkg, verifiedFromTv)
                                    val label = if (verifiedFromTv) "Saved verified TLDR: $pkg" else "Saved TLDR target: $pkg"
                                    Toast.makeText(this@MainActivity, label, Toast.LENGTH_SHORT).show()
                                },
                            )
                            AppTab.KEYBOARD -> KeyboardScreen(
                                controlConnected = controlReady,
                                imeState = imeState,
                                tvSystemInfo = tvSystemInfo,
                                searchText = searchFieldText,
                                feedback = remoteFeedback,
                                hapticStrength = hapticStrength,
                                onSearchTextChange = { vm.updateSearchFieldText(it) },
                                onSyncLiveText = { vm.syncLiveTextToTv(it) },
                                onSendText = { text, submitEnter, useKeyFallbackOnly, onSubmitted ->
                                    vm.sendTextToTv(text, submitEnter, useKeyFallbackOnly, onSubmitted)
                                },
                                onSearchOnYouTube = { query, onSubmitted ->
                                    vm.searchOnYouTube(query, onSubmitted)
                                },
                                onClearTvField = { vm.clearTvTextField() },
                                onSendEnter = { vm.sendEnterKey() },
                                onSendBackspace = { vm.sendBackspaceKey() },
                                onSendDelete = { vm.sendDeleteKey() },
                                onOpenSearchOnTv = { vm.openSearchOnTv() },
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                themeMode = themeMode,
                                hapticStrength = hapticStrength,
                                onThemeModeChange = { vm.setThemeMode(it) },
                                onHapticStrengthChange = { vm.setHapticStrength(it) },
                                onVibrationToggle = { vm.setVibrationEnabled(it) },
                                discoveredTvs = discoveredTvs,
                                isDiscovering = isDiscovering,
                                discoveryError = discoveryError,
                                pairingState = pairingState,
                                lastProbe = lastProbe,
                                controlConnected = controlReady,
                                pairedHost = pairedHost,
                                lastProtocolEvent = lastProtocolEvent,
                                wifiFeedback = wifiFeedback,
                                healthSnapshot = healthSnapshot,
                                healthLogs = healthLogs,
                                testCases = testCases,
                                onStartDiscovery = { vm.startWifiDiscovery() },
                                onStopDiscovery = { vm.stopWifiDiscovery() },
                                onProbeHost = { vm.connectOrPairDiscoveredTv(it) },
                                onStartPairing = { vm.startPairing(it) },
                                onSubmitPin = { pin ->
                                    vm.submitPairingPin(pin) { currentTab = AppTab.REMOTE }
                                },
                                onReconnectControl = { vm.reconnectControl() },
                                onForgetPairing = { vm.forgetPairing() },
                                onRefreshHealth = { vm.refreshNetworkStatus() },
                                onUpdateTestStatus = { id, status -> vm.updateTestCase(id, status) },
                                onCopyTestReport = {
                                    vm.copyTextToClipboard("Lumio Test Report", vm.buildTestReportText())
                                    Toast.makeText(this@MainActivity, "Test report copied", Toast.LENGTH_SHORT).show()
                                },
                                onShareTestReport = {
                                    vm.shareText("Lumio TV Remote Test Report", vm.buildTestReportText())
                                },
                            )
                            AppTab.WIFI -> WifiConnectScreen(
                                discoveredTvs = discoveredTvs,
                                isDiscovering = isDiscovering,
                                discoveryError = discoveryError,
                                pairingState = pairingState,
                                lastProbe = lastProbe,
                                controlConnected = controlReady,
                                pairedHost = pairedHost,
                                lastProtocolEvent = lastProtocolEvent,
                                feedback = wifiFeedback,
                                onStartDiscovery = { vm.startWifiDiscovery() },
                                onStopDiscovery = { vm.stopWifiDiscovery() },
                                onProbeHost = { vm.connectOrPairDiscoveredTv(it) },
                                onStartPairing = { vm.startPairing(it) },
                                onSubmitPin = { pin ->
                                    vm.submitPairingPin(pin) { currentTab = AppTab.REMOTE }
                                },
                                onReconnectControl = { vm.reconnectControl() },
                                onForgetPairing = { vm.forgetPairing() },
                            )
                        }
                    }
                }
            }
        }
    }
}
