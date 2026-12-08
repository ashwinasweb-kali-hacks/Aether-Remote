package com.aetherremote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AetherColors {
    val Void = Color(0xFF04060B)
    val Deep = Color(0xFF0A101C)
    val Surface = Color(0xFF10192A)
    val Accent = Color(0xFF5FE3FF)
    val AccentSoft = Color(0xFF2AA8C8)
    val Violet = Color(0xFF9B8CFF)
    val Good = Color(0xFF4ADE80)
    val Warn = Color(0xFFFBBF24)
    val Bad = Color(0xFFFB7185)
    val TextPrimary = Color(0xFFF3F8FF)
    val TextSecondary = Color(0xFFAEBBCE)
    val TextTertiary = Color(0xFF6F7F96)
    val Hairline = Color(0x22FFFFFF)
    val HairlineStrong = Color(0x33FFFFFF)
}

/** Light theme keeps the same accent language but over a pale glass base. */
object AetherLightColors {
    val Void = Color(0xFFEFF3FA)
    val Deep = Color(0xFFE3EAF6)
    val Accent = Color(0xFF0E7C96)
    val Violet = Color(0xFF6B5BD6)
    val TextPrimary = Color(0xFF0B1420)
    val TextSecondary = Color(0xFF3C4A5E)
    val TextTertiary = Color(0xFF6B7A90)
    val Hairline = Color(0x22000000)
}

private val darkScheme = darkColorScheme(
    primary = AetherColors.Accent,
    onPrimary = AetherColors.Void,
    secondary = AetherColors.Violet,
    background = AetherColors.Void,
    onBackground = AetherColors.TextPrimary,
    surface = AetherColors.Surface,
    onSurface = AetherColors.TextPrimary,
    error = AetherColors.Bad
)

private val lightScheme = lightColorScheme(
    primary = AetherLightColors.Accent,
    onPrimary = Color.White,
    secondary = AetherLightColors.Violet,
    background = AetherLightColors.Void,
    onBackground = AetherLightColors.TextPrimary,
    surface = Color.White,
    onSurface = AetherLightColors.TextPrimary,
    error = Color(0xFFB3261E)
)

@Composable
fun AetherTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) darkScheme else lightScheme,
        typography = AetherTypography,
        content = content
    )
}
