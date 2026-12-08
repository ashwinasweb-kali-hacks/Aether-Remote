package com.aetherremote.ui.screens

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherremote.bluetooth.ConnectionManager
import com.aetherremote.domain.TvApp
import com.aetherremote.ui.components.AetherShapes
import com.aetherremote.ui.components.GlassCard
import com.aetherremote.ui.components.GlassPanel
import com.aetherremote.ui.components.SectionLabel
import com.aetherremote.ui.components.LocalNeuPalette

@Composable
fun AppsScreen(
    link: ConnectionManager.LinkState,
    onLaunch: (TvApp) -> Unit,
    onRefresh: () -> Unit,
    onOpenPicker: () -> Unit
) {
    val apps = link.tvApps
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("TV APPS")
            Spacer(Modifier.weight(1f))
            Text(
                text = if (apps.isEmpty()) "REFRESH" else "${apps.size} FOUND  ·  REFRESH",
                color = LocalNeuPalette.current.accent,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(AetherShapes.pill)
                    .background(LocalNeuPalette.current.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .clickable { onRefresh() }
            )
        }

        Spacer(Modifier.height(6.dp))

        if (apps.isEmpty()) {
            EmptyApps(link, onOpenPicker)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(top = 10.dp, bottom = 118.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(apps, key = { it.packageName }) { app ->
                    AppCard(app) { onLaunch(app) }
                }
            }
        }
    }
}

@Composable
private fun AppCard(app: TvApp, onClick: () -> Unit) {
    val palette = listOf(
        LocalNeuPalette.current.accent to LocalNeuPalette.current.accent,
        Color(0xFF66E3B0) to Color(0xFF2AA8C8),
        Color(0xFFFFB56B) to Color(0xFFFF7A9A),
        Color(0xFFB9A4FF) to Color(0xFF6E63FF)
    )
    val colors = palette[(app.packageName.hashCode() and 0x7FFFFFFF) % palette.size]

    GlassCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = AetherShapes.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(colors.first.copy(alpha = 0.55f), colors.second.copy(alpha = 0.35f)))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = app.initial,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = app.label,
                color = LocalNeuPalette.current.text,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = app.packageName,
                color = LocalNeuPalette.current.textMuted,
                fontSize = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyApps(link: ConnectionManager.LinkState, onOpenPicker: () -> Unit) {
    GlassPanel(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = AetherShapes.card,
        contentPadding = PaddingValues(18.dp)
    ) {
        Column {
            Text(
                text = "No app list yet",
                color = LocalNeuPalette.current.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Light
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    link.mode == com.aetherremote.core.TransportMode.OFFLINE ->
                        "No Bluetooth link. Connect the TV on the Remote tab first."
                    !link.mode.hasCompanion ->
                        "Bluetooth has no standard \"launch app\" command, so this list comes from the " +
                            "AETHER TV companion: install AETHER TV on the TV and keep it as the home app. " +
                            "The companion answers with the real, installed app list - nothing is faked here."
                    else ->
                        "The companion is connected but has not answered yet. Tap REFRESH."
                },
                color = LocalNeuPalette.current.textMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "PAIR A TV",
                color = LocalNeuPalette.current.accent,
                fontSize = 11.sp,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(AetherShapes.pill)
                    .background(LocalNeuPalette.current.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clickable { onOpenPicker() }
            )
        }
    }
}
