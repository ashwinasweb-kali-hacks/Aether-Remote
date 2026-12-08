package com.aetherremote.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherremote.bluetooth.ConnectionManager
import com.aetherremote.bluetooth.HidKeymap
import com.aetherremote.core.TransportMode
import com.aetherremote.ui.components.AetherShapes
import com.aetherremote.ui.components.GlassCard
import com.aetherremote.ui.components.GlassPanel
import com.aetherremote.ui.components.SectionLabel
import com.aetherremote.ui.components.StatusChip
import com.aetherremote.ui.components.LocalNeuPalette

@Composable
fun KeyboardScreen(
    link: ConnectionManager.LinkState,
    feedback: () -> Unit,
    onType: (String) -> Unit,
    onSpecial: (Int) -> Unit
) {
    var text by rememberSaveable { mutableStateOf("") }
    var live by rememberSaveable { mutableStateOf(true) }
    var masked by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    val hid = link.mode.isHid
    val companion = link.mode.hasCompanion

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 112.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("KEYBOARD")
            Spacer(Modifier.weight(1f))
            StatusChip(
                text = when {
                    hid -> "HID KEYSTROKES"
                    companion -> "COMPANION IME"
                    else -> "NO LINK"
                },
                color = when {
                    hid -> LocalNeuPalette.current.accent
                    companion -> LocalNeuPalette.current.accent
                    else -> LocalNeuPalette.current.bad
                }
            )
        }

        Spacer(Modifier.height(10.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp)
        ) {
            Column {
                Text(
                    text = if (masked) "LOCAL PREVIEW HIDDEN" else "TEXT TO SEND",
                    color = LocalNeuPalette.current.textMuted,
                    fontSize = 9.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                Box(Modifier.heightIn(min = 54.dp)) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Type here. It is sent to the TV as you type.",
                            color = LocalNeuPalette.current.textMuted,
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { new ->
                            val cleaned = new.replace("\n", "")
                            if (live) forwardDiff(text, cleaned, onType, onSpecial)
                            text = cleaned
                        },
                        textStyle = TextStyle(
                            color = LocalNeuPalette.current.text,
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(LocalNeuPalette.current.accent),
                        visualTransformation = if (masked) {
                            PasswordVisualTransformation()
                        } else {
                            VisualTransformation.None
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                onSpecial(HidKeymap.KEY_ENTER)
                                text = ""
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KeyAction("LIVE", active = live, Modifier.weight(1f)) {
                live = !live
            }
            KeyAction("MASK", active = masked, Modifier.weight(1f)) {
                masked = !masked
            }
            KeyAction("PASTE", active = false, Modifier.weight(1f)) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val pasted = clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                if (pasted.isNotEmpty()) {
                    if (live) onType(pasted)
                    text += pasted
                }
            }
            KeyAction("COPY", active = false, Modifier.weight(1f)) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("AETHER REMOTE", text))
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KeyAction("SPACE", active = false, Modifier.weight(1f)) {
                if (live) onType(" ")
                text += " "
            }
            KeyAction("⌫", active = false, Modifier.weight(1f)) {
                if (live) onSpecial(HidKeymap.KEY_BACKSPACE)
                if (text.isNotEmpty()) text = text.dropLast(1)
            }
            KeyAction("ENTER", active = false, Modifier.weight(1f)) {
                onSpecial(HidKeymap.KEY_ENTER)
                text = ""
            }
            KeyAction("CLEAR", active = false, Modifier.weight(1f)) {
                text = ""
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard(
            onClick = {
                feedback()
                if (text.isNotEmpty()) {
                    onType(text)
                    text = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
            tint = LocalNeuPalette.current.accent.copy(alpha = 0.55f),
            contentPadding = PaddingValues(vertical = 18.dp)
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "SEND ALL TO TV",
                    color = LocalNeuPalette.current.text,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            shape = AetherShapes.key,
            contentPadding = PaddingValues(14.dp)
        ) {
            Column {
                Text(
                    text = "WHERE THE TEXT GOES",
                    color = LocalNeuPalette.current.textMuted,
                    fontSize = 9.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when {
                        hid ->
                            "HID keystrokes go to whichever field has focus on the TV. Open the TV's " +
                                "search box first (YouTube, JioHotstar, ...), then type. No app can be " +
                                "targeted from the phone: the TV decides where the focus is."
                        companion ->
                            "AETHER TV's input method receives the text. Select \"AETHER Remote\" as the TV " +
                                "keyboard once; after that it commits text into the focused field."
                        else ->
                            "No link yet. Pair the TV on the Remote tab."
                    },
                    color = LocalNeuPalette.current.textMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                if (masked) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Masking hides the preview on the phone only - the TV shows what the TV shows.",
                        color = LocalNeuPalette.current.warn,
                        fontSize = 10.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "US keyboard layout. Characters outside printable ASCII cannot be typed over HID.",
            color = LocalNeuPalette.current.textMuted,
            fontSize = 10.sp
        )
    }
}

/**
 * Sends only the delta between the old and the new text when live typing is on,
 * so the TV receives single keystrokes instead of re-typing everything.
 */
private fun forwardDiff(
    old: String,
    new: String,
    onType: (String) -> Unit,
    onSpecial: (Int) -> Unit
) {
    if (new == old) return
    val commonPrefix = old.zip(new).takeWhile { (a, b) -> a == b }.size
    val removed = old.length - commonPrefix
    repeat(removed) { onSpecial(HidKeymap.KEY_BACKSPACE) }
    val added = new.substring(commonPrefix)
    if (added.isNotEmpty()) onType(added)
}

@Composable
private fun KeyAction(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    GlassCard(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = AetherShapes.key,
        tint = if (active) LocalNeuPalette.current.accent.copy(alpha = 0.45f) else null,
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = LocalNeuPalette.current.text,
                fontSize = 10.sp,
                letterSpacing = 1.1.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
