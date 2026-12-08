package com.aetherremote.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Neumorphic surface tokens matching the Samsung Smart TV remote reference.
 * Two palettes are provided: the dark mockup (the primary one) and the light
 * mockup shown beside it in the reference images.
 */
data class NeuPalette(
    val background: Color,
    val surface: Color,
    val highlight: Color,
    val shade: Color,
    val rim: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val power: Color,
    val online: Color,
    val warn: Color,
    val bad: Color,
    /** Soft shadow colour: black on dark, cool grey on light. */
    val shadow: Color
)

object Neu {
    val Dark = NeuPalette(
        background = Color(0xFF060606),
        surface = Color(0xFF1B1B1D),
        highlight = Color(0xFF333336),
        shade = Color(0xFF0B0B0C),
        rim = Color(0x12FFFFFF),
        text = Color(0xFFF2F2F4),
        textMuted = Color(0xFF9E9EA4),
        accent = Color(0xFFE8E8EC),
        power = Color(0xFFFF453A),
        online = Color(0xFF32D74B),
        warn = Color(0xFFFFB340),
        bad = Color(0xFFFF6B6B),
        shadow = Color.Black.copy(alpha = 0.55f)
    )

    val Light = NeuPalette(
        background = Color(0xFFEFF1F3),
        surface = Color(0xFFE4E8EC),
        highlight = Color(0xFFFFFFFF),
        shade = Color(0xFFBFC5CC),
        // A white rim is invisible on a pale surface - use a soft dark one so
        // raised panels still read as raised in light mode.
        rim = Color(0x22000000),
        text = Color(0xFF14161A),
        // Kept deliberately dark: muted text here is still body copy, and a
        // lighter grey lost contrast on the pale raised panels.
        textMuted = Color(0xFF363C45),
        accent = Color(0xFF14161A),
        power = Color(0xFFD9362B),
        online = Color(0xFF1E8E38),
        warn = Color(0xFF9A5B00),
        bad = Color(0xFFC5221F),
        shadow = Color(0xFF7C8794).copy(alpha = 0.32f)
    )

    val Circle: Shape = CircleShape
    val Pill: Shape = RoundedCornerShape(50)
    fun rounded(dp: Int) = RoundedCornerShape(dp.dp)
}

/**
 * The active surface palette. Provided once by [com.aetherremote.ui.AetherRemoteRoot]
 * so every shared component - and every screen's text - follows the same
 * dark/light language. This is what makes light mode readable instead of white
 * text pasted on a pale panel.
 */
val LocalNeuPalette = compositionLocalOf<NeuPalette> { Neu.Dark }

/**
 * A raised neumorphic surface: a soft drop shadow, a diagonal light-to-dark
 * gradient and a hairline rim. [pressed] flips the gradient and removes the
 * elevation so the control looks pushed into the panel.
 */
@Composable
fun NeuSurface(
    palette: NeuPalette,
    shape: Shape,
    modifier: Modifier = Modifier,
    pressed: Boolean = false,
    elevation: Dp = 8.dp,
    content: @Composable () -> Unit
) {
    val colors = if (pressed) {
        listOf(palette.shade, palette.surface, palette.highlight)
    } else {
        listOf(palette.highlight, palette.surface, palette.shade)
    }
    Box(
        modifier = modifier
            .then(
                if (pressed) Modifier else Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = palette.shadow,
                    spotColor = palette.shadow
                )
            )
            .background(Brush.linearGradient(colors), shape)
            .border(BorderStroke(1.dp, palette.rim), shape)
            .clip(shape),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Round icon button used for power, mute, home and play/pause. */
@Composable
fun NeuIconButton(
    icon: ImageVector,
    description: String,
    palette: NeuPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    tint: Color = palette.text,
    pressed: Boolean = false,
    elevation: Dp = 8.dp
) {
    NeuSurface(
        palette = palette,
        shape = Neu.Circle,
        pressed = pressed,
        elevation = elevation,
        modifier = modifier
            .size(size)
            .clickable(onClick = onClick, enabled = !pressed)
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(size * 0.46f))
    }
}

/** Capsule button with a short text label (SETUP, SOURCE, EXIT, CH-LIST, 123). */
@Composable
fun NeuPill(
    label: String,
    palette: NeuPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 12.sp,
    active: Boolean = false,
    textColor: Color = if (active) palette.online else palette.textMuted
) {
    NeuSurface(
        palette = palette,
        shape = Neu.Pill,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .background(if (active) palette.online.copy(alpha = 0.12f) else Color.Transparent)
        )
    }
}

/** Vertical rocker: top action, centre label, bottom action (+/VOL/- or ^/CH/v). */
@Composable
fun NeuRocker(
    label: String,
    topIcon: ImageVector,
    bottomIcon: ImageVector,
    palette: NeuPalette,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    modifier: Modifier = Modifier
) {
    NeuSurface(
        palette = palette,
        shape = Neu.rounded(28),
        modifier = modifier
    ) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly
        ) {
            NeuIconButton(
                icon = topIcon, description = "$label up", palette = palette,
                onClick = onTop, size = 36.dp, elevation = 3.dp
            )
            Text(text = label, color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            NeuIconButton(
                icon = bottomIcon, description = "$label down", palette = palette,
                onClick = onBottom, size = 36.dp, elevation = 3.dp
            )
        }
    }
}
