package com.aetherremote.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherremote.bluetooth.ConnectionManager
import com.aetherremote.ui.components.AetherShapes
import com.aetherremote.ui.components.GlassCard
import com.aetherremote.ui.components.GlassPanel
import com.aetherremote.ui.components.SectionLabel
import com.aetherremote.ui.components.StatusChip
import com.aetherremote.ui.components.LocalNeuPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class PadMode { POINTER, SCROLL }

@Composable
fun TouchpadScreen(
    link: ConnectionManager.LinkState,
    sensitivity: Float,
    onSensitivity: (Float) -> Unit,
    onMove: (Int, Int) -> Unit,
    onClick: (Int) -> Unit,
    onButton: (Int, Boolean) -> Unit,
    onScroll: (Int) -> Unit,
    onGesture: (String, Float, Float) -> Unit
) {
    val palette = LocalNeuPalette.current
    var mode by rememberSaveable { mutableStateOf(PadMode.POINTER.name) }
    val padMode = PadMode.valueOf(mode)
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var scrollAccum by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    var taps by remember { mutableStateOf(0) }

    val hasHid = link.mode.isHid
    val hasCompanion = link.mode.hasCompanion

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 112.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("TOUCHPAD")
            Spacer(Modifier.weight(1f))
            StatusChip(
                text = when {
                    hasHid -> "HID POINTER"
                    hasCompanion -> "TAP ONLY"
                    else -> "NO LINK"
                },
                color = when {
                    hasHid -> palette.accent
                    hasCompanion -> palette.warn
                    else -> palette.bad
                }
            )
        }

        Spacer(Modifier.height(12.dp))

        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .clip(AetherShapes.card)
                    .background(palette.shade.copy(alpha = 0.3f))
                    .pointerInput(padMode, sensitivity, hasHid) {
                        detectDragGestures(
                            onDragStart = { dragX = 0f; dragY = 0f; scrollAccum = 0f }
                        ) { change, dragAmount ->
                            change.consume()
                            when {
                                padMode == PadMode.SCROLL && hasHid -> {
                                    scrollAccum += dragAmount.y
                                    val notches = (scrollAccum / 22f).toInt()
                                    if (notches != 0) {
                                        onScroll(notches)
                                        scrollAccum -= notches * 22f
                                    }
                                }
                                hasHid -> {
                                    val dx = dragAmount.x * sensitivity
                                    val dy = dragAmount.y * sensitivity
                                    dragX += dx
                                    dragY += dy
                                    val stepX = dragX.roundToInt()
                                    val stepY = dragY.roundToInt()
                                    if (stepX != 0 || stepY != 0) {
                                        onMove(stepX, stepY)
                                        dragX -= stepX
                                        dragY -= stepY
                                    }
                                }
                                hasCompanion -> {
                                    // No pointer on the TV: real swipe gestures via the companion.
                                    if (dragAmount.y < -12f) { onGesture("swipe_up", 0.5f, 0.5f); dragY = 0f }
                                    if (dragAmount.y > 12f) { onGesture("swipe_down", 0.5f, 0.5f); dragY = 0f }
                                    if (dragAmount.x < -12f) { onGesture("swipe_left", 0.5f, 0.5f) }
                                    if (dragAmount.x > 12f) { onGesture("swipe_right", 0.5f, 0.5f) }
                                }
                            }
                        }
                    }
                    .pointerInput(padMode, hasHid, hasCompanion) {
                        detectTapGestures(
                            onTap = {
                                taps = 1
                                if (hasHid) onClick(1) else if (hasCompanion) onGesture("tap", 0.5f, 0.5f)
                            },
                            onDoubleTap = {
                                if (hasHid) {
                                    onClick(1)
                                    scope.launch { delay(70); onClick(1) }
                                } else if (hasCompanion) {
                                    onGesture("double_tap", 0.5f, 0.5f)
                                }
                            },
                            onLongPress = {
                                if (hasHid) {
                                    onButton(1, true)
                                    scope.launch {
                                        delay(700)
                                        onButton(1, false)
                                    }
                                } else if (hasCompanion) {
                                    onGesture("long_press", 0.5f, 0.5f)
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxWidth().height(360.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.10f),
                        radius = size.minDimension * 0.32f,
                        center = center,
                        style = Stroke(width = 1.2f)
                    )
                    drawCircle(
                        color = palette.textMuted.copy(alpha = 0.5f),
                        radius = 3.2f,
                        center = center
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = when (padMode) {
                            PadMode.POINTER -> "DRAG TO MOVE"
                            PadMode.SCROLL -> "DRAG TO SCROLL"
                        },
                        color = palette.textMuted,
                        fontSize = 10.sp,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tap = select   ·   Double tap = open   ·   Hold = press and hold",
                        color = palette.textMuted,
                        fontSize = 9.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModeChip("POINTER", padMode == PadMode.POINTER, Modifier.weight(1f)) {
                mode = PadMode.POINTER.name
            }
            ModeChip("SCROLL", padMode == PadMode.SCROLL, Modifier.weight(1f)) {
                mode = PadMode.SCROLL.name
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("SENSITIVITY")
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "SLOW",
                color = palette.textMuted,
                fontSize = 9.sp,
                letterSpacing = 1.sp
            )
            Slider(
                value = sensitivity,
                onValueChange = onSensitivity,
                valueRange = 0.4f..2.6f,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                colors = SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.shade
                )
            )
            Text(
                text = "FAST",
                color = palette.textMuted,
                fontSize = 9.sp,
                letterSpacing = 1.sp
            )
        }

        Spacer(Modifier.height(6.dp))
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = AetherShapes.key,
            contentPadding = PaddingValues(14.dp)
        ) {
            Column {
                Text(
                    text = "HONEST LIMITS",
                    color = palette.textMuted,
                    fontSize = 9.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when {
                        hasHid ->
                            "Pointer movement is a standard HID relative mouse report. Android TV only draws " +
                                "a pointer in apps that request one; in D-pad-only apps the tap becomes a click " +
                                "in the middle of the screen. Double tap and hold are real button events."
                        hasCompanion ->
                            "Without a HID pointer the TV cannot be driven by a mouse. The companion converts " +
                                "swipes and taps into real touch gestures on the TV screen, which Android TV " +
                                "only accepts in apps that support touch."
                        else -> "Connect the TV first."
                    },
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalNeuPalette.current
    GlassCard(
        onClick = onClick,
        modifier = modifier,
        shape = AetherShapes.key,
        tint = if (active) palette.accent.copy(alpha = 0.5f) else null,
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = palette.text,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
