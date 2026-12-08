package com.aetherremote.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object AetherShapes {
    val panel = RoundedCornerShape(28.dp)
    val card = RoundedCornerShape(24.dp)
    val key = RoundedCornerShape(20.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/**
 * Raised surface used by every non-remote pane. It is intentionally the same
 * soft, monochrome language as the Samsung-style Remote screen - there is no
 * separate "glass" look any more, so Settings/Apps/Voice cannot drift back to
 * an old UI. All colours come from [LocalNeuPalette], which means light mode
 * gets dark text on pale surfaces instead of white-on-white.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = AetherShapes.panel,
    tint: Color? = null,
    base: Color? = null,
    border: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalNeuPalette.current
    val colors = if (tint != null) {
        listOf(
            palette.highlight,
            tint.copy(alpha = 0.28f),
            palette.surface
        )
    } else {
        listOf(palette.highlight, palette.surface, palette.shade)
    }
    Box(
        modifier = modifier
            .background(shape = shape, color = palette.background)
            .then(
                Modifier.shadow(
                    elevation = 5.dp,
                    shape = shape,
                    ambientColor = palette.shadow,
                    spotColor = palette.shadow
                )
            )
            .background(Brush.linearGradient(colors), shape)
            .then(
                if (border) Modifier.border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(palette.rim, palette.rim.copy(alpha = 0.3f), palette.rim)
                    ),
                    shape = shape
                ) else Modifier
            )
            .clip(shape)
            .padding(contentPadding),
        contentAlignment = Alignment.TopStart,
        content = content
    )
}

/**
 * Interactive neumorphic card with a press animation and a stable gesture
 * target. Every tappable surface outside the D-pad goes through here so the
 * whole app feels identical.
 */
@Composable
fun GlassCard(
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    shape: Shape = AetherShapes.card,
    tint: Color? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
        label = "cardPress"
    )
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = onClick
        )
    } else {
        Modifier
    }
    GlassPanel(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(clickableModifier),
        shape = shape,
        tint = tint,
        contentPadding = contentPadding,
        content = content
    )
}

/** Small uppercase section label used across the panes. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val palette = LocalNeuPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .background(palette.accent.copy(alpha = 0.16f), AetherShapes.pill)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = text,
                color = palette.text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Inline status chip (READY / OFFLINE / PIN). */
@Composable
fun StatusChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false
) {
    Box(
        modifier = modifier
            .clip(AetherShapes.pill)
            .background(color.copy(alpha = if (filled) 0.24f else 0.12f))
            .border(1.dp, color.copy(alpha = 0.5f), AetherShapes.pill)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Text style helper so secondary copy is consistent everywhere. */
@Composable
fun MutedText(text: String, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    val palette = LocalNeuPalette.current
    CompositionLocalProvider(LocalContentColor provides palette.textMuted) {
        Text(
            text = text,
            modifier = modifier,
            color = palette.textMuted,
            fontSize = MaterialTheme.typography.bodyMedium.fontSize
        )
    }
}
