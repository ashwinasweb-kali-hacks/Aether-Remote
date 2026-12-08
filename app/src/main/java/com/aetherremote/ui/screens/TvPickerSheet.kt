package com.aetherremote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherremote.bluetooth.ConnectionManager
import com.aetherremote.bluetooth.DeviceDiscovery
import com.aetherremote.bluetooth.PairingManager
import com.aetherremote.core.TransportMode
import com.aetherremote.ui.components.AetherShapes
import com.aetherremote.ui.components.GlassCard
import com.aetherremote.ui.components.GlassPanel
import com.aetherremote.ui.components.StatusChip
import com.aetherremote.ui.components.LocalNeuPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvPickerSheet(
    discovery: DeviceDiscovery.State,
    pairing: PairingManager.State,
    link: ConnectionManager.LinkState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        dragHandle = null
    ) {
        GlassPanel(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(max = 700.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(
                topStart = 30.dp, topEnd = 30.dp, bottomStart = 0.dp, bottomEnd = 0.dp
            ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 42.dp, height = 4.dp)
                        .clip(AetherShapes.pill)
                        .background(LocalNeuPalette.current.textMuted.copy(alpha = 0.35f))
                )
                Spacer(Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "PAIR A TV",
                            color = LocalNeuPalette.current.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Bluetooth inquiry only - no network scan",
                            color = LocalNeuPalette.current.textMuted,
                            fontSize = 10.sp
                        )
                    }
                    StatusChip(
                        text = if (discovery.scanning) "SCANNING" else "IDLE",
                        color = if (discovery.scanning) LocalNeuPalette.current.online else LocalNeuPalette.current.textMuted
                    )
                }

                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassCard(
                        onClick = if (discovery.scanning) onStopScan else onStartScan,
                        modifier = Modifier.weight(1f),
                        shape = AetherShapes.key,
                        tint = LocalNeuPalette.current.accent.copy(alpha = 0.45f),
                        contentPadding = PaddingValues(vertical = 13.dp)
                    ) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (discovery.scanning) "STOP SCAN" else "SCAN FOR TVS",
                                color = LocalNeuPalette.current.text,
                                fontSize = 10.sp,
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                pairing.error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(text = it, color = LocalNeuPalette.current.bad, fontSize = 11.sp)
                }
                if (pairing.bonding) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Pairing ${pairing.name ?: ""}... accept the prompt on the TV.",
                        color = LocalNeuPalette.current.warn,
                        fontSize = 11.sp
                    )
                }

                discovery.error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(text = it, color = LocalNeuPalette.current.warn, fontSize = 11.sp)
                }

                Spacer(Modifier.height(12.dp))

                if (discovery.devices.isEmpty()) {
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AetherShapes.card,
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = if (discovery.scanning) {
                                "Looking for devices..."
                            } else {
                                "No devices yet. Tap SCAN, then make sure the TV's Bluetooth is on " +
                                    "(TV Settings -> Remotes & accessories)."
                            },
                            color = LocalNeuPalette.current.textMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        discovery.devices.forEach { device ->
                            androidx.compose.runtime.key(device.address) {
                            GlassCard(
                                onClick = { onPick(device.address) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = AetherShapes.card,
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (device.bonded) {
                                                    LocalNeuPalette.current.online.copy(alpha = 0.20f)
                                                } else {
                                                    LocalNeuPalette.current.shade.copy(alpha = 0.45f)
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = device.name.take(1).uppercase(),
                                            color = if (device.bonded) LocalNeuPalette.current.online else LocalNeuPalette.current.textMuted,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Spacer(Modifier.size(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = device.name,
                                            color = LocalNeuPalette.current.text,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = device.address,
                                            color = LocalNeuPalette.current.textMuted,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    if (device.bonded) {
                                        StatusChip("PAIRED", LocalNeuPalette.current.online)
                                    } else {
                                        Text(
                                            text = device.rssi?.let { "$it dBm" } ?: "PAIR",
                                            color = LocalNeuPalette.current.accent,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }

                Spacer(Modifier.height(14.dp))
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AetherShapes.key,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "WHAT HAPPENS NEXT",
                            color = LocalNeuPalette.current.textMuted,
                            fontSize = 9.sp,
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (link.classicHidSupported || link.mode.isHid) {
                                "1. Pick the TV above.  2. Accept the pairing prompt on the TV.  " +
                                    "3. The phone registers as a Bluetooth keyboard (HID) and the remote is live."
                            } else {
                                "This phone does not expose the classic HID device profile. After pairing, " +
                                    "open the TV's Remotes & accessories menu and add \"AETHER REMOTE\" - the " +
                                    "phone advertises a standard BLE HID keyboard instead."
                            },
                            color = LocalNeuPalette.current.textMuted,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        if (!link.mode.hasCompanion && link.mode != TransportMode.OFFLINE) {
                            Text(
                                text = "App launching needs the AETHER TV companion app on the TV.",
                                color = LocalNeuPalette.current.textMuted,
                                fontSize = 9.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
