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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.aetherremote.ui.components.AetherShapes
import com.aetherremote.ui.components.GlassCard
import com.aetherremote.ui.components.GlassPanel
import com.aetherremote.ui.components.LocalNeuPalette

/**
 * The TV companion asks for its 6-digit PIN once per phone. Bluetooth pairing
 * already authenticates the radio link; the PIN additionally authenticates the
 * *app*, so a paired device that is not trusted cannot drive the TV.
 */
@Composable
fun PinDialog(
    error: String?,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by rememberSaveable { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = AetherShapes.panel,
            contentPadding = PaddingValues(20.dp)
        ) {
            Column {
                Text(
                    text = "TV PAIRING PIN",
                    color = LocalNeuPalette.current.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "AETHER TV shows a 6-digit PIN in Settings -> Remote link. " +
                        "Enter it once per phone.",
                    color = LocalNeuPalette.current.textMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )

                Spacer(Modifier.height(16.dp))

                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(AetherShapes.key)
                        .background(LocalNeuPalette.current.shade.copy(alpha = 0.45f))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (pin.isEmpty()) {
                        Text(text = "••••••", color = LocalNeuPalette.current.textMuted, fontSize = 20.sp)
                    }
                    BasicTextField(
                        value = pin,
                        onValueChange = { raw ->
                            pin = raw.filter { it.isDigit() }.take(6)
                        },
                        textStyle = TextStyle(
                            color = LocalNeuPalette.current.text,
                            fontSize = 22.sp,
                            letterSpacing = 8.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = SolidColor(LocalNeuPalette.current.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(text = error, color = LocalNeuPalette.current.bad, fontSize = 11.sp)
                }

                Spacer(Modifier.height(16.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassCard(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = AetherShapes.key,
                        contentPadding = PaddingValues(vertical = 13.dp)
                    ) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "LATER",
                                color = LocalNeuPalette.current.textMuted,
                                fontSize = 10.sp,
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    GlassCard(
                        onClick = { if (pin.length >= 4) onSubmit(pin) },
                        modifier = Modifier.weight(1f),
                        shape = AetherShapes.key,
                        tint = if (pin.length >= 4) LocalNeuPalette.current.accent.copy(alpha = 0.55f) else null,
                        contentPadding = PaddingValues(vertical = 13.dp)
                    ) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "LINK",
                                color = LocalNeuPalette.current.text,
                                fontSize = 10.sp,
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Keys and volume work without the PIN; app launching and TV status need it.",
                    color = LocalNeuPalette.current.textMuted,
                    fontSize = 9.sp,
                    lineHeight = 13.sp,
                    modifier = Modifier.clickable { onDismiss() }
                )
            }
        }
    }
}
