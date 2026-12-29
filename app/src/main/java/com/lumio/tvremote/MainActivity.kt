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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lumio.tvremote.ui.HealthMonitorScreen
import com.lumio.tvremote.ui.RemoteScreen
import com.lumio.tvremote.ui.TestModeScreen
import com.lumio.tvremote.ui.WifiConnectScreen
import com.lumio.tvremote.ui.theme.LumioBackground
import com.lumio.tvremote.ui.theme.LumioSurface
import com.lumio.tvremote.ui.theme.LumioTheme
import com.lumio.tvremote.vm.LumioRemoteViewModel

enum class AppTab(val label: String, val icon: ImageVector) {
    REMOTE("Remote", Icons.Rounded.SettingsRemote),
    WIFI("Wi-Fi", Icons.Rounded.Wifi),
    HEALTH("Health", Icons.Rounded.HealthAndSafety),
    TESTS("Tests", Icons.Rounded.Checklist),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LumioTheme {
                val vm: LumioRemoteViewModel = viewModel()

                // Launch directly onto Remote buttons whenever pairing is already saved;
                // only open Wi-Fi setup screen on first-time unpaired launch.
                var currentTab by rememberSaveable {
                    mutableStateOf(if (vm.hasSavedPairing()) AppTab.REMOTE else AppTab.WIFI)
                }

                // Auto-reconnect quietly on screen unlock / foreground resume (no re-pairing, no spam).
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

                val remoteFeedback by vm.remoteFeedback.collectAsState()
                val tldrPackageName by vm.tldrPackageName.collectAsState()
                val isVoiceListening by vm.voiceListening.collectAsState()
                val isReconnecting by vm.isReconnecting.collectAsState()
                val discoveredTvs by vm.discoveredTvs.collectAsState()
                val isDiscovering by vm.isDiscovering.collectAsState()
                val discoveryError by vm.discoveryError.collectAsState()
                val pairingState by vm.pairingState.collectAsState()
                val lastProbe by vm.lastProbe.collectAsState()
                val controlConnected by vm.controlConnected.collectAsState()
                val pairedHost by vm.pairedHost.collectAsState()
                val lastProtocolEvent by vm.lastProtocolEvent.collectAsState()
                val wifiFeedback by vm.wifiFeedback.collectAsState()
                val healthSnapshot by vm.healthMonitor.snapshot.collectAsState()
                val healthLogs by vm.healthMonitor.logs.collectAsState()
                val testCases by vm.testCases.collectAsState()

                Scaffold(
                    containerColor = LumioBackground,
                    bottomBar = {
                        NavigationBar(containerColor = LumioSurface) {
                            AppTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                )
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
                                controlConnected = controlConnected,
                                isReconnecting = isReconnecting,
                                pairedHost = pairedHost,
                                feedback = remoteFeedback,
                                tldrPackageName = tldrPackageName,
                                isVoiceListening = isVoiceListening,
                                onRetryConnect = { vm.reconnectControl() },
                                onAction = { vm.handleRemoteAction(it) },
                                onSaveTldrPackage = { vm.saveTldrPackage(it) },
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
                            AppTab.WIFI -> WifiConnectScreen(
                                discoveredTvs = discoveredTvs,
                                isDiscovering = isDiscovering,
                                discoveryError = discoveryError,
                                pairingState = pairingState,
                                lastProbe = lastProbe,
                                controlConnected = controlConnected,
                                pairedHost = pairedHost,
                                lastProtocolEvent = lastProtocolEvent,
                                feedback = wifiFeedback,
                                onStartDiscovery = { vm.startWifiDiscovery() },
                                onStopDiscovery = { vm.stopWifiDiscovery() },
                                onProbeHost = { vm.probeTvHost(it) },
                                onStartPairing = { vm.startPairing(it) },
                                onSubmitPin = { pin ->
                                    vm.submitPairingPin(pin) {
                                        // Automatically show remote buttons once pairing succeeds!
                                        currentTab = AppTab.REMOTE
                                    }
                                },
                                onReconnectControl = { vm.reconnectControl() },
                                onForgetPairing = { vm.forgetPairing() },
                            )
                            AppTab.HEALTH -> HealthMonitorScreen(
                                snapshot = healthSnapshot,
                                logs = healthLogs,
                                onRefresh = { vm.refreshNetworkStatus() },
                            )
                            AppTab.TESTS -> TestModeScreen(
                                testCases = testCases,
                                onUpdateStatus = { id, status -> vm.updateTestCase(id, status) },
                                onCopyReport = {
                                    vm.copyTextToClipboard("Lumio Test Report", vm.buildTestReportText())
                                    Toast.makeText(this@MainActivity, "Test report copied", Toast.LENGTH_SHORT).show()
                                },
                                onShareReport = {
                                    vm.shareText("Lumio TV Remote Test Report", vm.buildTestReportText())
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
