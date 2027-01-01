package com.lumio.tvremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioYellow
import com.lumio.tvremote.util.HapticStrength
import com.lumio.tvremote.util.RemoteHaptics
import com.lumio.tvremote.wifi.AndroidTvV2Client
import com.lumio.tvremote.wifi.VoiceQueryParser
import kotlinx.coroutines.delay

@Composable
fun KeyboardScreen(
    controlConnected: Boolean,
    imeState: AndroidTvV2Client.ImeState,
    searchText: String,
    feedback: String,
    hapticStrength: HapticStrength,
    onSearchTextChange: (String) -> Unit,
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

    // Auto-open phone keyboard when user enters Keyboard / TV Search screen.
    LaunchedEffect(Unit) {
        delay(120L)
        openPhoneKeyboard()
    }

    // Re-open phone keyboard automatically whenever the TV activates a search/text field.
    LaunchedEffect(imeState.focused) {
        if (imeState.focused) {
            delay(80L)
            openPhoneKeyboard()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("TV Search & Keyboard", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Automatically opens your phone keyboard for TV search. Uses Android TV V2 IME batch edit (supports Unicode/Telugu) with paced ASCII key-injection fallback.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val statusColor = when {
            !controlConnected -> LumioRed
            imeState.focused -> LumioGreen
            else -> LumioYellow
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, statusColor),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    !controlConnected -> "TV is disconnected."
                    imeState.focused -> "TV IME field active${if (imeState.label.isNotBlank()) " (${imeState.label})" else ""} — type below and press Search."
                    else -> "No TV IME field reported — automatic ASCII key-injection fallback will be used."
                },
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { onSearchTextChange(it) },
                    label = { Text("TV search (e.g., cat videos)") },
                    placeholder = { Text("Type or speak your search…") },
                    singleLine = true,
                    maxLines = 1,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                        )
                    },
                    trailingIcon = {
                        if (searchText.isNotEmpty()) {
                            IconButton(onClick = { onSearchTextChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search text",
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useKeyFallbackOnly,
                        onClick = { useKeyFallbackOnly = false },
                        label = { Text("Auto (IME → Keys)") },
                    )
                    FilterChip(
                        selected = useKeyFallbackOnly,
                        onClick = { useKeyFallbackOnly = true },
                        label = { Text("Key Fallback Only") },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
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
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Send", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = submitSearch,
                        enabled = controlConnected && searchText.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Send & Enter", fontWeight = FontWeight.SemiBold)
                    }
                }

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
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Search on YouTube TV", color = Color.White, fontWeight = FontWeight.Bold)
                }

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
                        modifier = Modifier.weight(1f),
                    ) { Text("Backspace") }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendDelete()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Delete") }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onSendEnter()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Enter") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onClearTvField()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Clear TV Field") }
                    OutlinedButton(
                        onClick = {
                            RemoteHaptics.triggerTap(view, hapticStrength)
                            onOpenSearchOnTv()
                            openPhoneKeyboard()
                        },
                        enabled = controlConnected,
                        modifier = Modifier.weight(1f),
                    ) { Text("Open Search") }
                }

                OutlinedButton(
                    onClick = { onSearchTextChange("") },
                    enabled = searchText.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Clear Phone Box") }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "Status: $feedback",
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}
