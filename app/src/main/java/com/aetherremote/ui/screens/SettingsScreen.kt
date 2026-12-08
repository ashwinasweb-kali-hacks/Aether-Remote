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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherremote.bluetooth.ConnectionManager
import com.aetherremote.settings.AppSettings
import com.aetherremote.ui.components.AetherShapes
import com.aetherremote.ui.components.GlassCard
import com.aetherremote.ui.components.GlassDivider
import com.aetherremote.ui.components.GlassPanel
import com.aetherremote.ui.components.SectionLabel
import com.aetherremote.ui.components.StatusChip
import com.aetherremote.ui.components.LocalNeuPalette

@Composable
fun SettingsScreen(
    settings: AppSettings,
    link: ConnectionManager.LinkState,
    onSetAutoReconnect: (Boolean) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetSound: (Boolean) -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetSensitivity: (Float) -> Unit,
    onSetVoiceOffline: (Boolean) -> Unit,
    onSetVoiceAutoSend: (Boolean) -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onForget: (String) -> Unit,
    onOpenPicker: () -> Unit,
    onRefreshDiagnostics: () -> Unit
) {
    var showDiagnostics by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 118.dp)
    ) {
        SectionLabel("SAVED TVS")
        Spacer(Modifier.height(8.dp))

        if (settings.savedTvs.isEmpty()) {
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = AetherShapes.card,
                contentPadding = PaddingValues(16.dp)
            ) {
                Column {
                    Text(
                        text = "No TV saved yet",
                        color = LocalNeuPalette.current.text,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Pair once; the phone then reconnects on its own whenever the TV is in range.",
                        color = LocalNeuPalette.current.textMuted,
                        fontSize = 11.sp
                    )
                }
            }
        } else {
            settings.savedTvs.forEach { tv ->
                val isActive = tv.address == link.tvAddress
                GlassPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = AetherShapes.card,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = tv.name,
                                    color = LocalNeuPalette.current.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = tv.address,
                                    color = LocalNeuPalette.current.textMuted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            if (isActive && link.mode != com.aetherremote.core.TransportMode.OFFLINE) {
                                StatusChip("CONNECTED", LocalNeuPalette.current.online)
                            } else {
                                StatusChip("SAVED", LocalNeuPalette.current.textMuted)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallAction(
                                text = if (isActive && link.mode != com.aetherremote.core.TransportMode.OFFLINE) "RECONNECT" else "CONNECT",
                                colour = LocalNeuPalette.current.accent
                            ) { onConnect(tv.address) }
                            SmallAction(text = "DISCONNECT", colour = LocalNeuPalette.current.textMuted) {
                                onDisconnect()
                            }
                            SmallAction(text = "FORGET", colour = LocalNeuPalette.current.bad) {
                                onForget(tv.address)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        GlassCard(
            onClick = onOpenPicker,
            modifier = Modifier.fillMaxWidth(),
            shape = AetherShapes.card,
            tint = LocalNeuPalette.current.accent.copy(alpha = 0.4f),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "PAIR A NEW TV",
                    color = LocalNeuPalette.current.text,
                    fontSize = 11.sp,
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("CONNECTION")
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = "Automatic reconnection",
            subtitle = "Reconnect to the saved TV when the app opens or Bluetooth comes back",
            checked = settings.autoReconnect,
            onChange = onSetAutoReconnect
        )
        link.hidLabel?.let {
            InfoRow(title = "HID status", value = it)
        }
        link.companionLabel?.let {
            InfoRow(title = "Companion", value = it)
        }
        if (link.mode == com.aetherremote.core.TransportMode.OFFLINE) {
            InfoRow(
                title = "Link",
                value = "Offline - Bluetooth only, never Wi-Fi"
            )
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("FEEL")
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = "Haptic feedback",
            subtitle = "A short vibration on every key",
            checked = settings.hapticFeedback,
            onChange = onSetHaptics
        )
        ToggleRow(
            title = "Button sound",
            subtitle = "Quiet system click tone",
            checked = settings.buttonSound,
            onChange = onSetSound
        )
        ToggleRow(
            title = "Dark theme",
            subtitle = "Soft raised panels on a dark base",
            checked = settings.darkTheme,
            onChange = onSetDarkTheme
        )

        Spacer(Modifier.height(20.dp))
        SectionLabel("TOUCHPAD")
        Spacer(Modifier.height(4.dp))
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = AetherShapes.card,
            contentPadding = PaddingValues(14.dp)
        ) {
            Column {
                Text(
                    text = "Pointer speed  ·  ${"%.1f".format(settings.touchpadSensitivity)}x",
                    color = LocalNeuPalette.current.text,
                    fontSize = 13.sp
                )
                Slider(
                    value = settings.touchpadSensitivity,
                    onValueChange = onSetSensitivity,
                    valueRange = 0.4f..2.6f,
                    colors = SliderDefaults.colors(
                        thumbColor = LocalNeuPalette.current.accent,
                        activeTrackColor = LocalNeuPalette.current.accent,
                        inactiveTrackColor = LocalNeuPalette.current.shade
                    )
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("VOICE")
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = "Prefer on-device recognition",
            subtitle = "Asks the system speech service to keep audio on the phone when it can",
            checked = settings.voicePreferOffline,
            onChange = onSetVoiceOffline
        )
        ToggleRow(
            title = "Send commands immediately",
            subtitle = "Off: show the parsed command and wait for SEND",
            checked = settings.voiceAutoSend,
            onChange = onSetVoiceAutoSend
        )

        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("DIAGNOSTICS")
            Spacer(Modifier.weight(1f))
            Text(
                text = if (showDiagnostics) "HIDE" else "SHOW",
                color = LocalNeuPalette.current.accent,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(AetherShapes.pill)
                    .background(LocalNeuPalette.current.accent.copy(alpha = 0.14f))
                    .clickable {
                        showDiagnostics = !showDiagnostics
                        if (showDiagnostics) onRefreshDiagnostics()
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        if (showDiagnostics) {
            Spacer(Modifier.height(8.dp))
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                shape = AetherShapes.card,
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    link.diagnostics.forEach { line ->
                        Text(
                            text = line,
                            color = LocalNeuPalette.current.textMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        SectionLabel("ABOUT")
        Spacer(Modifier.height(8.dp))
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = AetherShapes.card,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "AETHER REMOTE 1.0.0",
                    color = LocalNeuPalette.current.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Bluetooth-only TV remote. No internet permission, no cloud, no analytics, " +
                        "no Wi-Fi transport. Pairing keys stay in the Android Bluetooth stack; the TV " +
                        "companion PIN is encrypted with the Android Keystore.",
                    color = LocalNeuPalette.current.textMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                GlassDivider(Modifier.padding(vertical = 6.dp))
                Text(
                    text = "Works over Bluetooth: D-pad, back/home/menu, volume, media keys, keyboard, " +
                        "pointer, app launch and TV status (with the AETHER TV companion).",
                    color = LocalNeuPalette.current.textMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
                Text(
                    text = "Not possible over Bluetooth: app icons, playback position, or injecting text " +
                        "into an app that does not accept Bluetooth keyboard input.",
                    color = LocalNeuPalette.current.textMuted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        shape = AetherShapes.card,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = title, color = LocalNeuPalette.current.text, fontSize = 13.sp)
                Spacer(Modifier.height(2.dp))
                Text(text = subtitle, color = LocalNeuPalette.current.textMuted, fontSize = 10.sp, lineHeight = 14.sp)
            }
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = LocalNeuPalette.current.background,
                    checkedTrackColor = LocalNeuPalette.current.accent,
                    uncheckedThumbColor = LocalNeuPalette.current.textMuted,
                    uncheckedTrackColor = LocalNeuPalette.current.shade,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(LocalNeuPalette.current.textMuted)
        )
        Spacer(Modifier.size(8.dp))
        Text(text = title, color = LocalNeuPalette.current.textMuted, fontSize = 10.sp)
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            color = LocalNeuPalette.current.textMuted,
            fontSize = 10.sp,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun SmallAction(text: String, colour: Color, onClick: () -> Unit) {
    Text(
        text = text,
        color = colour,
        fontSize = 9.sp,
        letterSpacing = 0.8.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(AetherShapes.pill)
            .background(colour.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}
