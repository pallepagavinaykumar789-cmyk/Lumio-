package com.lumio.tvremote.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioYellow
import com.lumio.tvremote.util.AssistantAnswer

private val AssistantBg = Color(0xFF0E1013)
private val AssistantCard = Color(0xFF171A1F)
private val AssistantBlue = Color(0xFF3898FF)
private val AssistantOrange = Color(0xFFFF7A18)

enum class VoiceAssistantPhase {
    LISTENING,
    PROCESSING,
    RESULT,
    ERROR,
}

data class VoiceAssistantUiState(
    val visible: Boolean = false,
    val phase: VoiceAssistantPhase = VoiceAssistantPhase.LISTENING,
    val transcript: String = "",
    val answer: AssistantAnswer? = null,
    val errorText: String? = null,
    val statusOverride: String? = null,
    val audioLevel: Float = 0f,
    val showPhoneMicFallback: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantDialog(
    state: VoiceAssistantUiState,
    spokenRepliesEnabled: Boolean,
    tvVoiceSupported: Boolean = false,
    onToggleSpokenReplies: () -> Unit,
    onRetryListen: () -> Unit,
    onUsePhoneMic: () -> Unit = onRetryListen,
    onStartTvVoiceStream: (() -> Unit)? = null,
    onRunExampleQuery: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!state.visible) return

    val infinite = rememberInfiniteTransition(label = "lumio_mic_pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(28.dp),
            color = AssistantBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header row: Brand label + TTS toggle + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Lumio Assistant",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onToggleSpokenReplies, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (spokenRepliesEnabled) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                },
                                contentDescription = if (spokenRepliesEnabled) "Mute spoken replies" else "Enable spoken replies",
                                tint = if (spokenRepliesEnabled) AssistantBlue else Color.White.copy(alpha = 0.45f),
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = Color.White.copy(alpha = 0.75f),
                            )
                        }
                    }
                }

                // Animated microphone orb (reacts to live TV mic RMS level when streaming)
                Box(
                    modifier = Modifier.size(98.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.phase == VoiceAssistantPhase.LISTENING) {
                        val effectiveScale = if (state.audioLevel > 0.02f) {
                            1f + (state.audioLevel * 0.45f)
                        } else {
                            pulseScale
                        }
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .scale(effectiveScale)
                                .background(AssistantBlue.copy(alpha = 0.25f), CircleShape),
                        )
                    }
                    Surface(
                        onClick = onRetryListen,
                        shape = CircleShape,
                        color = when (state.phase) {
                            VoiceAssistantPhase.LISTENING -> AssistantBlue
                            VoiceAssistantPhase.PROCESSING -> AssistantOrange
                            VoiceAssistantPhase.ERROR -> LumioRed.copy(alpha = 0.85f)
                            VoiceAssistantPhase.RESULT -> AssistantCard
                        },
                        modifier = Modifier.size(66.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (state.phase == VoiceAssistantPhase.PROCESSING) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(28.dp),
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Mic,
                                    contentDescription = "Speak",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                    }
                }

                // Phase status label
                val statusLabel = state.statusOverride ?: when (state.phase) {
                    VoiceAssistantPhase.LISTENING -> "Listening…"
                    VoiceAssistantPhase.PROCESSING -> "Thinking…"
                    VoiceAssistantPhase.RESULT -> "Done"
                    VoiceAssistantPhase.ERROR -> "Couldn't complete"
                }
                val statusColor = when (state.phase) {
                    VoiceAssistantPhase.LISTENING -> AssistantBlue
                    VoiceAssistantPhase.PROCESSING -> LumioYellow
                    VoiceAssistantPhase.RESULT -> LumioGreen
                    VoiceAssistantPhase.ERROR -> LumioRed
                }
                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )

                if (state.showPhoneMicFallback) {
                    Button(
                        onClick = onUsePhoneMic,
                        colors = ButtonDefaults.buttonColors(containerColor = AssistantOrange),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use Phone Mic → TV", color = Color.White)
                    }
                } else if (tvVoiceSupported && onStartTvVoiceStream != null && state.phase != VoiceAssistantPhase.PROCESSING) {
                    OutlinedButton(
                        onClick = onStartTvVoiceStream,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = AssistantBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stream Mic Directly to TV (V2)", color = AssistantBlue, fontSize = 12.sp)
                    }
                }

                // Recognized speech transcript
                if (state.transcript.isNotBlank()) {
                    Text(
                        text = "\"${state.transcript}\"",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (state.phase == VoiceAssistantPhase.LISTENING) {
                    Text(
                        text = "Try \"What is the weather in Hyderabad?\" or \"Play kite videos on YouTube\"",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                // Error box
                if (state.phase == VoiceAssistantPhase.ERROR && !state.errorText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AssistantCard,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.errorText,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                // Structured assistant answer card
                state.answer?.let { answer ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = AssistantCard,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = answer.headline,
                                color = if (answer.isError) LumioRed else Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = answer.body,
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )

                            answer.items.forEach { item ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = AssistantBg,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = item.title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        if (item.subtitle.isNotBlank()) {
                                            Text(
                                                text = item.subtitle,
                                                color = Color.White.copy(alpha = 0.52f),
                                                fontSize = 11.sp,
                                            )
                                        }
                                    }
                                }
                            }

                            if (answer.needsLocationPermission) {
                                Button(
                                    onClick = onRequestLocationPermission,
                                    colors = ButtonDefaults.buttonColors(containerColor = AssistantBlue),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Allow Location for Local Weather", color = Color.White)
                                }
                            }

                            if (!answer.webSearchUrl.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = { onOpenUrl(answer.webSearchUrl) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        Icons.Rounded.OpenInBrowser,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Google Search")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Source: ${answer.source}",
                                    color = Color.White.copy(alpha = 0.48f),
                                    fontSize = 11.sp,
                                )
                                Text(
                                    text = answer.dateLabel,
                                    color = Color.White.copy(alpha = 0.48f),
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }

                // Quick tap suggestions when listening or on error
                if (state.phase == VoiceAssistantPhase.LISTENING || state.phase == VoiceAssistantPhase.ERROR) {
                    val suggestions = listOf(
                        "Weather in Hyderabad",
                        "Latest Telugu movies",
                        "Today's news",
                        "Play kite videos on YouTube",
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        suggestions.forEach { sample ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AssistantCard,
                                modifier = Modifier.clickable { onRunExampleQuery(sample) },
                            ) {
                                Text(
                                    text = sample,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Bottom Cancel / Retry controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (state.phase == VoiceAssistantPhase.LISTENING) "Cancel" else "Close")
                    }
                    Button(
                        onClick = onRetryListen,
                        colors = ButtonDefaults.buttonColors(containerColor = AssistantBlue),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Speak Again", color = Color.White)
                    }
                }
            }
        }
    }
}
