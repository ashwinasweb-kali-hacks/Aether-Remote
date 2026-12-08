package com.aetherremote.ui.components

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherremote.core.RemoteKey
import com.aetherremote.core.TransportMode
import com.aetherremote.ui.theme.AetherColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Haptics + optional click tone, resolved once so every control behaves alike.
 */
@Composable
fun rememberKeyFeedback(haptics: Boolean, sound: Boolean): () -> Unit {
    val view = LocalView.current
    val context = LocalContext.current
    val tone = remember {
        if (sound) runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 28) }.getOrNull() else null
    }
    DisposableEffect(sound) {
        onDispose { runCatching { tone?.release() } }
    }
    return remember(haptics, sound) {
        {
            // Fire-and-forget on the next frame. Feedback must never sit in
            // front of the HID report - the vibrator/audio binder calls can
            // block for a few ms, which is felt as key lag. Posting them keeps
            // the key send on the critical path and the buzz right behind it.
            view.post {
                if (haptics) {
                    runCatching {
                        view.performHapticFeedback(
                            HapticFeedbackConstants.VIRTUAL_KEY,
                            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                        )
                    }
                }
                runCatching { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 22) }
            }
        }
    }
}

/**
 * Round glass key. Pressing fires immediately, holding repeats after 380 ms the
 * way a hardware remote does (D-pad navigation on a TV needs repetition).
 */
@Composable
fun RoundKey(
    label: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 66.dp,
    accent: Color? = null,
    labelSize: Int = 16,
    repeat: Boolean = true,
    feedback: () -> Unit = {}
) {
    var pressed by remember { mutableStateOf(false) }
    val currentPress by rememberUpdatedState(onPress)
    val currentFeedback by rememberUpdatedState(feedback)
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 1100f),
        label = "keyScale"
    )

    GlassPanel(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            // Stable key: using the lambda here would tear down the gesture
            // detector on every recomposition, orphaning the repeat coroutine.
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        val gesture = this
                        pressed = true
                        currentFeedback()
                        currentPress()
                        coroutineScope {
                            val repeater = if (repeat) launch {
                                try {
                                    delay(380)
                                    while (isActive) {
                                        currentFeedback()
                                        currentPress()
                                        delay(85)
                                    }
                                } finally {
                                    pressed = false
                                }
                            } else null
                            gesture.tryAwaitRelease()
                            repeater?.cancel()
                        }
                        pressed = false
                    }
                )
            },
        shape = CircleShape,
        tint = accent?.copy(alpha = 0.55f),
        border = true
    ) {
        Box(Modifier.fillMaxWidth().height(size), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (accent != null) Color.White else AetherColors.TextPrimary,
                fontSize = labelSize.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * D-pad: four direction keys around a larger OK key, with a faint orbit ring.
 */
@Composable
fun DirectionalPad(
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 232.dp,
    feedback: () -> Unit = {}
) {
    val keySize = size * 0.30f
    val okSize = size * 0.42f
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            drawCircle(
                color = AetherColors.Accent.copy(alpha = 0.16f),
                radius = this.size.minDimension / 2f - 2f,
                style = Stroke(width = 1.4f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = this.size.minDimension * 0.40f
            )
        }

        RoundKey(
            label = "▲",
            onPress = { onKey(RemoteKey.UP) },
            size = keySize,
            modifier = Modifier.align(Alignment.TopCenter),
            feedback = feedback
        )
        RoundKey(
            label = "▼",
            onPress = { onKey(RemoteKey.DOWN) },
            size = keySize,
            modifier = Modifier.align(Alignment.BottomCenter),
            feedback = feedback
        )
        RoundKey(
            label = "◀",
            onPress = { onKey(RemoteKey.LEFT) },
            size = keySize,
            modifier = Modifier.align(Alignment.CenterStart),
            feedback = feedback
        )
        RoundKey(
            label = "▶",
            onPress = { onKey(RemoteKey.RIGHT) },
            size = keySize,
            modifier = Modifier.align(Alignment.CenterEnd),
            feedback = feedback
        )
        RoundKey(
            label = "OK",
            onPress = { onKey(RemoteKey.OK) },
            size = okSize,
            accent = AetherColors.Accent,
            labelSize = 18,
            feedback = feedback
        )
    }
}

/** Vertical volume rocker: VOL +, MUTE, VOL -. */
@Composable
fun VolumeRocker(
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier = Modifier,
    feedback: () -> Unit = {}
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RoundKey("+", { onKey(RemoteKey.VOLUME_UP) }, size = 54.dp, labelSize = 22, feedback = feedback)
        RoundKey("MUTE", { onKey(RemoteKey.MUTE) }, size = 54.dp, labelSize = 9, repeat = false, feedback = feedback)
        RoundKey("−", { onKey(RemoteKey.VOLUME_DOWN) }, size = 54.dp, labelSize = 22, feedback = feedback)
    }
}

/** Previous / Play-Pause / Next. */
@Composable
fun MediaRow(
    onKey: (RemoteKey) -> Unit,
    modifier: Modifier = Modifier,
    feedback: () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoundKey("⏮", { onKey(RemoteKey.PREVIOUS) }, size = 54.dp, feedback = feedback)
        RoundKey(
            "⏯",
            { onKey(RemoteKey.PLAY_PAUSE) },
            size = 64.dp,
            accent = AetherColors.Violet,
            feedback = feedback
        )
        RoundKey("⏭", { onKey(RemoteKey.NEXT) }, size = 54.dp, feedback = feedback)
    }
}

/** Connection indicator: a breathing dot plus the transport that is really live. */
@Composable
fun ConnectionBadge(
    mode: TransportMode,
    tvName: String?,
    modifier: Modifier = Modifier
) {
    val online = mode != TransportMode.OFFLINE
    val colour = when {
        mode == TransportMode.HID_AND_COMPANION -> AetherColors.Good
        mode.isHid -> AetherColors.Accent
        mode.hasCompanion -> AetherColors.Violet
        else -> AetherColors.Bad
    }
    val label = when (mode) {
        TransportMode.OFFLINE -> "OFFLINE"
        TransportMode.HID_CLASSIC -> "HID LINK"
        TransportMode.HID_GATT -> "BLE HID LINK"
        TransportMode.COMPANION -> "COMPANION"
        TransportMode.HID_AND_COMPANION -> "FULL LINK"
    }

    val animatedColour by animateColorAsState(
        targetValue = if (online) colour else colour.copy(alpha = 0.6f),
        label = "badgeColour"
    )

    GlassPanel(
        modifier = modifier,
        shape = AetherShapes.pill,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(animatedColour)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = tvName ?: label,
                color = AetherColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            if (tvName != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    color = animatedColour,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** Phone battery, from the sticky battery broadcast. */
@Composable
fun BatteryChip(percent: Int, charging: Boolean, modifier: Modifier = Modifier) {
    val colour = when {
        charging -> AetherColors.Good
        percent <= 15 -> AetherColors.Bad
        percent <= 30 -> AetherColors.Warn
        else -> AetherColors.TextSecondary
    }
    Row(
        modifier = modifier
            .clip(AetherShapes.pill)
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(width = 22.dp, height = 11.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                .background(Color.Transparent)
        ) {
            Canvas(Modifier.size(width = 22.dp, height = 11.dp)) {
                drawRoundRect(
                    color = colour.copy(alpha = 0.6f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                    style = Stroke(width = 2.4f)
                )
                val fillWidth = (size.width - 6f) * (percent / 100f)
                drawRoundRect(
                    color = colour,
                    size = androidx.compose.ui.geometry.Size(fillWidth.coerceAtLeast(1.5f), size.height - 6f),
                    topLeft = Offset(3f, 3f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f)
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (charging) "$percent% ⚡" else "$percent%",
            color = colour,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Thin horizontal rule that matches the glass language. */
@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    val p = LocalNeuPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        p.textMuted.copy(alpha = 0.3f),
                        Color.Transparent
                    )
                )
            )
    )
}
