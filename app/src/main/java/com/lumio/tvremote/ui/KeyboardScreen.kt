package com.lumio.tvremote.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumio.tvremote.ui.theme.LumioAccent
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioGrey
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioYellow
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.RemoteHaptics
import com.lumio.tvremote.wifi.AndroidTvV2Client
import com.lumio.tvremote.wifi.VoiceQueryParser
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardScreen(
    controlConnected: Boolean,
    imeState: AndroidTvV2Client.ImeState,
    tvSystemInfo: AndroidTvV2Client.TvSystemInfo = AndroidTvV2Client.TvSystemInfo(),
    searchText: String,
    feedback: String,
    hapticStrength: HapticStrength,
    onSearchTextChange: (String) -> Unit,
    onSyncLiveText: (String) -> Unit = {},
    onSendText: (
        text: String,
        submitEnter: Boolean,
        useKeyFallbackOnly: Boolean,
        onSubmitted: (Boolean) -> Unit,
    ) -> Unit,
    onSearchOnYouTube: (query: String, onSubmitted: (Boolean) -> Unit) -> Unit,
    onClearTvField: () -> Unit,
    onSendEnter: () -> Unit,
    onSendBackspace: () -> Unit,
    onSendDelete: () -> Unit,
    onOpenSearchOnTv: () -> Unit,
) {
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var useKeyFallbackOnly by rememberSaveable { mutableStateOf(false) }
    var liveSyncEnabled by rememberSaveable { mutableStateOf(true) }
    var showMoreOptions by rememberSaveable { mutableStateOf(false) }

    val openPhoneKeyboard: () -> Unit = {
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    val hidePhoneKeyboard: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    val submitSearch: () -> Unit = {
        val cleaned = VoiceQueryParser.formatDisplayQuery(searchText)
        if (controlConnected && cleaned.isNotEmpty()) {
            onSearchTextChange(cleaned)
            RemoteHaptics.triggerTap(view, hapticStrength)
            onSendText(cleaned, true, useKeyFallbackOnly) { succeeded ->
                if (succeeded) {
                    hidePhoneKeyboard()
                }
            }
        }
    }

    // Auto-open phone keyboard when entering the Keyboard tab.
    LaunchedEffect(Unit) {
        delay(120L)
        openPhoneKeyboard()
    }

    // Re-open phone keyboard whenever the TV focuses a search/text field.
    LaunchedEffect(imeState.focused) {
        if (imeState.focused) {
            delay(80L)
            openPhoneKeyboard()
        }
    }

    // Debounced live sync via full-range replacement (prevents duplicate characters).
    LaunchedEffect(searchText, liveSyncEnabled, imeState.focused, useKeyFallbackOnly, controlConnected) {
        if (!controlConnected || !liveSyncEnabled || useKeyFallbackOnly || !imeState.focused) return@LaunchedEffect
        delay(220L)
        val cleaned = VoiceQueryParser.formatDisplayQuery(searchText)
        if (cleaned.isNotEmpty() && cleaned != imeState.value) {
            onSyncLiveText(cleaned)
        }
    }

    val activePkg = tvSystemInfo.activeAppPackage
    val activeLabel = tvSystemInfo.activeAppLabel
    val isCustomKeyboardApp = activePkg.contains("youtube", ignoreCase = true) ||
        activePkg.contains("netflix", ignoreCase = true) ||
        activePkg.contains("amazon", ignoreCase = true) ||
        activePkg.contains("primevideo", ignoreCase = true)

    val statusColor = when {
        !controlConnected -> LumioRed
        imeState.focused -> LumioGreen
        else -> LumioYellow
    }
    val statusText = when {
        !controlConnected -> "TV is offline"
        imeState.focused -> "Ready to type on TV${if (imeState.label.isNotBlank()) " • ${imeState.label}" else ""}"
        isCustomKeyboardApp -> "In ${activeLabel.ifBlank { activePkg }} — use YouTube Search or Open Search"
        else -> "Select a box on TV, or tap Open Search"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Compact Header row matching Remote & Apps tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Keyboard",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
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

        // Single-glance plain-language TV typing status
        Surface(
            color = statusColor.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = statusColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (imeState.focused && imeState.value.isNotEmpty()) {
                    Text(
                        text = "On TV: \"${imeState.value}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Main compact input & action card — fits cleanly above phone keyboard
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { onSearchTextChange(it) },
                    placeholder = { Text("Type here…", maxLines = 1) },
                    singleLine = true,
                    maxLines = 1,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (searchText.isNotEmpty()) {
                            IconButton(onClick = { onSearchTextChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear text",
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { submitSearch() },
                        onDone = { submitSearch() },
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )

                // Primary row: Type | Search
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val cleaned = VoiceQueryParser.formatDisplayQuery(searchText)
                            onSearchTextChange(cleaned)
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendText(cleaned, false, useKeyFallbackOnly) { succeeded ->
                                if (succeeded) {
                                    hidePhoneKeyboard()
                                }
                            }
                        },
                        enabled = controlConnected && searchText.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Type", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = submitSearch,
                        enabled = controlConnected && searchText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = LumioAccent, contentColor = Color(0xFF04111F)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Search", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                // YouTube quick search button
                Button(
                    onClick = {
                        val cleaned = VoiceQueryParser.formatDisplayQuery(searchText)
                        onSearchTextChange(cleaned)
                        RemoteHaptics.triggerTap(view, hapticStrength)
                        onSearchOnYouTube(cleaned) { succeeded ->
                            if (succeeded) {
                                hidePhoneKeyboard()
                            }
                        }
                    },
                    enabled = controlConnected && searchText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("YouTube Search", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                // Simple 1-word TV key controls (never wrap on small phones!)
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
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Back", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendEnter()
                        },
                        enabled = controlConnected,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Enter", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onClearTvField()
                        },
                        enabled = controlConnected,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ClearAll,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                // Helpful 2-button row to open search on TV or reopen phone keyboard
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onOpenSearchOnTv()
                            openPhoneKeyboard()
                        },
                        enabled = controlConnected,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                    ) {
                        Text("Open Search", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            openPhoneKeyboard()
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Keyboard,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Keyboard", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Collapsible More Options (keeps default screen clean and clutter-free)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { showMoreOptions = !showMoreOptions },
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "More Options",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = if (showMoreOptions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AnimatedVisibility(visible = showMoreOptions) {
                    Column(
                        modifier = Modifier.padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilterChip(
                                selected = !useKeyFallbackOnly,
                                onClick = { useKeyFallbackOnly = false },
                                label = { Text("Smart Typing", maxLines = 1) },
                            )
                            FilterChip(
                                selected = useKeyFallbackOnly,
                                onClick = { useKeyFallbackOnly = true },
                                label = { Text("Simple Keys", maxLines = 1) },
                            )
                            FilterChip(
                                selected = liveSyncEnabled && !useKeyFallbackOnly,
                                enabled = !useKeyFallbackOnly,
                                onClick = { liveSyncEnabled = !liveSyncEnabled },
                                label = { Text("Live Typing", maxLines = 1) },
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                RemoteHaptics.triggerTap(view, hapticStrength)
                                onSendDelete()
                            },
                            enabled = controlConnected,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Delete Next Letter", fontSize = 12.sp, maxLines = 1)
                        }

                        if (controlConnected && tvSystemInfo.configured) {
                            val appSuffix = when {
                                activeLabel.isNotBlank() && activePkg.isNotBlank() -> "$activeLabel ($activePkg)"
                                activePkg.isNotBlank() -> activePkg
                                else -> "Unknown"
                            }
                            val pwr = when (tvSystemInfo.isTvOn) {
                                true -> "ON"
                                false -> "STANDBY"
                                null -> "—"
                            }
                            Text(
                                "TV: ${tvSystemInfo.displayName()} ($pwr)\nApp: $appSuffix\nFeatures: ${tvSystemInfo.featureSummary()}\nIME: #${imeState.imeCounter}/${imeState.fieldCounter} (req: ${imeState.showRequestCount})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }

        // Concise feedback line
        if (feedback.isNotBlank()) {
            Text(
                text = feedback,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}
