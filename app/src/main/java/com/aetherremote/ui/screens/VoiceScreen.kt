package com.aetherremote.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherremote.MainViewModel
import com.aetherremote.ui.components.AetherShapes
import com.aetherremote.ui.components.GlassCard
import com.aetherremote.ui.components.GlassPanel
import com.aetherremote.ui.components.SectionLabel
import com.aetherremote.ui.components.StatusChip
import com.aetherremote.ui.components.LocalNeuPalette
import com.aetherremote.voice.VoiceCommand
import com.aetherremote.voice.VoiceManager

@Composable
fun VoiceScreen(
    voiceState: VoiceManager.State,
    providerNote: String,
    command: VoiceCommand?,
    display: String,
    history: List<MainViewModel.VoiceHistoryEntry>,
    autoSend: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onExecute: (String) -> Unit,
    onConfirm: () -> Unit,
    onReset: () -> Unit
) {
    val palette = LocalNeuPalette.current
    // A finished recognition result is executed exactly once.
    LaunchedEffect(voiceState) {
        val state = voiceState
        if (state is VoiceManager.State.Result && !state.partial) {
            onExecute(state.text)
        }
    }

    val listening = voiceState is VoiceManager.State.Listening || voiceState is VoiceManager.State.Processing
    val transition = rememberInfiniteTransition(label = "voicePulse")
    val pulse by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 112.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("VOICE")
            Spacer(Modifier.weight(1f))
            StatusChip(
                text = if (listening) "LISTENING" else "READY",
                color = if (listening) palette.online else palette.textMuted
            )
        }

        Spacer(Modifier.height(18.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (listening) {
                    Canvas(Modifier.size(228.dp).scale(pulse)) {
                        drawCircle(
                            color = palette.accent.copy(alpha = 0.18f),
                            radius = size.minDimension / 2f,
                            style = Stroke(width = 2.2f)
                        )
                        drawCircle(
                            color = palette.accent.copy(alpha = 0.14f),
                            radius = size.minDimension * 0.38f,
                            center = Offset(size.width * 0.55f, size.height * 0.52f)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(if (listening) 142.dp else 126.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    palette.accent.copy(alpha = 0.42f),
                                    palette.accent.copy(alpha = 0.20f),
                                    Color.Transparent
                                )
                            )
                        )
                        .clickable { if (listening) onStop() else { onReset(); onStart() } },
                    contentAlignment = Alignment.Center
                ) {
                    GlassPanel(
                        modifier = Modifier.size(if (listening) 96.dp else 86.dp),
                        shape = CircleShape,
                        tint = palette.accent.copy(alpha = 0.6f)
                    ) {
                        Box(Modifier.fillMaxWidth().height(if (listening) 96.dp else 86.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (listening) "Stop listening" else "Start listening",
                                tint = palette.text,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = when (voiceState) {
                VoiceManager.State.Idle -> "Tap the orb and speak a command"
                VoiceManager.State.Listening -> "Listening..."
                VoiceManager.State.Processing -> "Understanding..."
                is VoiceManager.State.Result -> voiceState.text
                is VoiceManager.State.Error -> voiceState.message
            },
            color = when (voiceState) {
                is VoiceManager.State.Error -> palette.bad
                is VoiceManager.State.Result -> palette.text
                else -> palette.textMuted
            },
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        if (display.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Column {
                    Text(
                        text = "HEARD",
                        color = palette.textMuted,
                        fontSize = 9.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(text = display, color = palette.text, fontSize = 16.sp)
                    command?.let {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusChip(
                                text = describe(it).uppercase(),
                                color = if (it is VoiceCommand.Unknown) palette.warn else palette.accent
                            )
                            if (!autoSend && it !is VoiceCommand.Unknown) {
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = "SEND",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(AetherShapes.pill)
                                        .background(palette.accent.copy(alpha = 0.16f))
                                        .clickable { onConfirm() }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("EXAMPLES")
        Spacer(Modifier.height(8.dp))
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = AetherShapes.key,
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(
                    "\"Open YouTube\"  -  launches it on the TV (companion)",
                    "\"Volume up\" / \"Mute\"  -  real volume keys",
                    "\"Go back\" / \"Go home\"  -  navigation",
                    "\"Pause\" / \"Next\"  -  media transport",
                    "\"Search for Wednesday\"  -  types into the focused field"
                ).forEach {
                    Text(text = it, color = palette.textMuted, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .size(5.dp)
                    .clip(AetherShapes.pill)
                    .background(palette.textMuted)
            )
            Spacer(Modifier.size(8.dp))
            Text(text = providerNote, color = palette.textMuted, fontSize = 10.sp, lineHeight = 15.sp)
        }

        if (history.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            SectionLabel("RECENT")
            Spacer(Modifier.height(8.dp))
            history.forEach { entry ->
                GlassPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = AetherShapes.key,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column {
                        Text(text = entry.spoken, color = palette.text, fontSize = 12.sp)
                        Spacer(Modifier.height(3.dp))
                        Text(text = entry.outcome, color = palette.textMuted, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

private fun describe(command: VoiceCommand): String = when (command) {
    is VoiceCommand.Key -> command.key.label
    is VoiceCommand.Launch -> "open ${command.label}"
    is VoiceCommand.Type -> "type \"${command.text}\""
    is VoiceCommand.Unknown -> "not understood"
}
