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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aetherremote.bluetooth.ConnectionManager
import com.aetherremote.bluetooth.HidKeymap
import com.aetherremote.core.RemoteKey
import com.aetherremote.core.TransportMode
import com.aetherremote.domain.TvApp
import com.aetherremote.ui.AetherTab
import com.aetherremote.ui.components.Neu
import com.aetherremote.ui.components.NeuIconButton
import com.aetherremote.ui.components.NeuPalette
import com.aetherremote.ui.components.NeuPill
import com.aetherremote.ui.components.NeuRocker
import com.aetherremote.ui.components.NeuSurface

/**
 * The phone remote, rebuilt to match the supplied Samsung Smart TV reference
 * mockups: power / device pill / mute header, SETUP / SOURCE, a large circular
 * D-pad with OK, EXIT / CH-LIST, a 123 mode switch, VOL / CH rockers, a
 * home / play-pause / back cluster, page dots and three app tiles.
 *
 * Every control here drives the real Bluetooth transport. Nothing is decorative.
 */
@Composable
fun RemoteScreen(
    link: ConnectionManager.LinkState,
    feedback: () -> Unit,
    onKey: (RemoteKey) -> Unit,
    onOpenPicker: () -> Unit,
    onDisconnect: () -> Unit,
    onEnterPin: () -> Unit,
    onNavigate: (AetherTab) -> Unit,
    onType: (String) -> Unit,
    onSpecial: (Int) -> Unit,
    onLaunchApp: (TvApp) -> Unit,
    onRefreshApps: () -> Unit,
    onNotice: (String) -> Unit,
    dark: Boolean
) {
    val p = if (dark) Neu.Dark else Neu.Light
    var numberPad by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(p.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 108.dp)
    ) {
        Spacer(Modifier.height(6.dp))

        // ---- header: power / connected TV pill / mute ----------------------
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NeuIconButton(
                icon = Icons.Rounded.PowerSettingsNew,
                description = "Open TV connection settings",
                palette = p,
                onClick = onOpenPicker,
                size = 44.dp,
                tint = p.power
            )
            DevicePill(p = p, tvName = link.tvName, connected = link.mode != TransportMode.OFFLINE, onClick = onOpenPicker)
            NeuIconButton(
                icon = Icons.Rounded.VolumeOff,
                description = "Mute",
                palette = p,
                onClick = { feedback(); onKey(RemoteKey.MUTE) },
                size = 44.dp
            )
        }

        Spacer(Modifier.height(18.dp))

        // ---- page area: D-pad or number pad --------------------------------
        if (!numberPad) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                NeuPill("SETUP", p, { feedback(); onKey(RemoteKey.MENU) }, Modifier.width(84.dp))
                NeuPill("SOURCE", p, { onOpenPicker() }, Modifier.width(84.dp))
            }

            Spacer(Modifier.height(10.dp))
            Dpad(p, feedback, onKey)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                NeuPill("EXIT", p, { feedback(); onKey(RemoteKey.BACK) }, Modifier.width(84.dp))
                NeuPill("CH-LIST", p, { feedback(); onKey(RemoteKey.MENU) }, Modifier.width(84.dp))
            }
        } else {
            NumberPad(p, feedback, onType, onSpecial)
        }

        Spacer(Modifier.height(16.dp))

        // ---- segmented mode switch: refresh / pointer / 123 ----------------
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            NeuSurface(
                palette = p,
                shape = Neu.Pill,
                modifier = Modifier
                    .height(38.dp)
                    .padding(horizontal = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NeuIconButton(
                        icon = Icons.Rounded.Refresh, description = "Refresh TV apps",
                        palette = p, onClick = { onRefreshApps(); onNotice("Refreshing TV apps") },
                        size = 30.dp, elevation = 2.dp
                    )
                    NeuIconButton(
                        icon = Icons.Rounded.TouchApp, description = "D-pad mode",
                        palette = p, onClick = { numberPad = false },
                        size = 30.dp, elevation = 2.dp,
                        tint = if (!numberPad) p.online else p.textMuted
                    )
                    Box(
                        Modifier
                            .clip(Neu.Pill)
                            .clickable { numberPad = true }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "123",
                            color = if (numberPad) p.online else p.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // ---- volume / home-play-back / channel cluster ---------------------
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeuRocker(
                label = "VOL",
                topIcon = Icons.Rounded.Add,
                bottomIcon = Icons.Rounded.KeyboardArrowDown,
                palette = p,
                onTop = { feedback(); onKey(RemoteKey.VOLUME_UP) },
                onBottom = { feedback(); onKey(RemoteKey.VOLUME_DOWN) },
                modifier = Modifier.size(width = 52.dp, height = 142.dp)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NeuIconButton(
                        icon = Icons.Rounded.Home, description = "Home",
                        palette = p, onClick = { feedback(); onKey(RemoteKey.HOME) }, size = 48.dp
                    )
                    NeuIconButton(
                        icon = Icons.Rounded.Pause, description = "Play or pause",
                        palette = p, onClick = { feedback(); onKey(RemoteKey.PLAY_PAUSE) }, size = 48.dp
                    )
                }
                NeuSurface(
                    palette = p,
                    shape = Neu.Pill,
                    modifier = Modifier
                        .width(108.dp)
                        .height(38.dp)
                        .clickable { feedback(); onKey(RemoteKey.BACK) }
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = p.text, modifier = Modifier.size(18.dp))
                }
            }

            NeuRocker(
                label = "CH",
                topIcon = Icons.Rounded.KeyboardArrowUp,
                bottomIcon = Icons.Rounded.KeyboardArrowDown,
                palette = p,
                onTop = { feedback(); onKey(RemoteKey.NEXT) },
                onBottom = { feedback(); onKey(RemoteKey.PREVIOUS) },
                modifier = Modifier.size(width = 52.dp, height = 142.dp)
            )
        }

        Spacer(Modifier.height(12.dp))
        PageDots(p, second = numberPad) { numberPad = it }

        Spacer(Modifier.height(18.dp))

        // ---- app tiles: reference had YouTube / Netflix / Prime Video ------
        // Netflix and Prime Video were removed per request and replaced with
        // JioHotstar and NetMirror. All three are resolved from the TV's real
        // installed-app list so they work regardless of exact package names.
        AppTiles(
            palette = p,
            apps = link.tvApps,
            feedback = feedback,
            onLaunch = onLaunchApp,
            onRefresh = onRefreshApps,
            onNotice = onNotice
        )

        Spacer(Modifier.height(16.dp))

        // ---- secondary tools stay reachable without a fifth bottom tab ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeuPill("KEYBOARD", p, { onNavigate(AetherTab.KEYBOARD) }, Modifier.weight(1f))
            NeuPill("TOUCHPAD", p, { onNavigate(AetherTab.TOUCHPAD) }, Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))
        LinkNote(link, p, onOpenPicker, onDisconnect, onEnterPin)
    }
}

@Composable
private fun DevicePill(p: NeuPalette, tvName: String?, connected: Boolean, onClick: () -> Unit) {
    NeuSurface(
        palette = p,
        shape = Neu.Pill,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(Neu.Circle)
                    .background(if (connected) p.online else p.textMuted)
            )
            Text(
                text = tvName ?: "Samsung Smart TV",
                color = p.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Dpad(p: NeuPalette, feedback: () -> Unit, onKey: (RemoteKey) -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        NeuSurface(
            palette = p,
            shape = Neu.Circle,
            elevation = 14.dp,
            modifier = Modifier.size(246.dp)
        ) {
            Box(Modifier.size(210.dp)) {
                NeuArrow(p, Icons.Rounded.KeyboardArrowUp, "Up", Modifier.align(Alignment.TopCenter), feedback) { onKey(RemoteKey.UP) }
                NeuArrow(p, Icons.Rounded.KeyboardArrowDown, "Down", Modifier.align(Alignment.BottomCenter), feedback) { onKey(RemoteKey.DOWN) }
                NeuArrow(p, Icons.Rounded.KeyboardArrowLeft, "Left", Modifier.align(Alignment.CenterStart), feedback) { onKey(RemoteKey.LEFT) }
                NeuArrow(p, Icons.Rounded.KeyboardArrowRight, "Right", Modifier.align(Alignment.CenterEnd), feedback) { onKey(RemoteKey.RIGHT) }
                Box(Modifier.align(Alignment.Center)) {
                    NeuSurface(
                        palette = p, shape = Neu.Circle, elevation = 10.dp,
                        modifier = Modifier
                            .size(88.dp)
                            .clickable { feedback(); onKey(RemoteKey.OK) }
                    ) {
                        Text("OK", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun NeuArrow(
    p: NeuPalette,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier,
    feedback: () -> Unit,
    onClick: () -> Unit
) {
    Box(
        modifier
            .size(46.dp)
            .clip(Neu.Circle)
            .clickable { feedback(); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = p.textMuted, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun NumberPad(
    p: NeuPalette,
    feedback: () -> Unit,
    onType: (String) -> Unit,
    onSpecial: (Int) -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(",", "0", "⌫")
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { key ->
                    NeuSurface(
                        palette = p,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clickable {
                                feedback()
                                when (key) {
                                    "⌫" -> onSpecial(HidKeymap.KEY_BACKSPACE)
                                    else -> onType(key)
                                }
                            }
                    ) {
                        Text(key, color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun PageDots(p: NeuPalette, second: Boolean, onSelect: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(false, true).forEachIndexed { index, isSecond ->
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .size(if ((isSecond && second) || (!isSecond && !second)) 8.dp else 6.dp)
                    .clip(Neu.Circle)
                    .background(if ((isSecond && second) || (!isSecond && !second)) p.text else p.textMuted)
                    .clickable { onSelect(isSecond) }
            )
            if (index == 0) Spacer(Modifier.width(2.dp))
        }
    }
}

private fun findTile(apps: List<TvApp>, vararg needles: String): TvApp? =
    apps.firstOrNull { app -> needles.any { n -> app.label.contains(n, ignoreCase = true) } }

@Composable
private fun AppTiles(
    palette: NeuPalette,
    apps: List<TvApp>,
    feedback: () -> Unit,
    onLaunch: (TvApp) -> Unit,
    onRefresh: () -> Unit,
    onNotice: (String) -> Unit
) {
    val tiles = listOf(
        Triple("YouTube", listOf("youtube"), "YouTube"),
        Triple("JioHotstar", listOf("jiohotstar", "hotstar"), "JioHotstar"),
        Triple("NetMirror", listOf("netmirror"), "NetMirror")
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        tiles.forEach { (label, needles, human) ->
            val app = findTile(apps, *needles.toTypedArray())
            NeuSurface(
                palette = palette,
                shape = Neu.Pill,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clickable {
                        feedback()
                        if (app != null && app.launchable) onLaunch(app)
                        else if (app == null) {
                            onRefresh()
                            onNotice("$human not found in TV apps - refreshing list")
                        } else onNotice("$human is not launchable on the TV")
                    }
            ) {
                Text(
                    text = label,
                    color = if (app == null) palette.textMuted else palette.text,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun LinkNote(
    link: ConnectionManager.LinkState,
    p: NeuPalette,
    onOpenPicker: () -> Unit,
    onDisconnect: () -> Unit,
    onEnterPin: () -> Unit
) {
    val status = when {
        link.authRequired -> "TV needs its pairing PIN"
        link.mode == TransportMode.OFFLINE -> "No Bluetooth link - connect a TV"
        else -> "Bluetooth: ${link.hidLabel ?: "no HID"} · ${link.companionLabel ?: "no companion"}"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(status, color = p.textMuted, fontSize = 10.sp, maxLines = 2, modifier = Modifier.weight(1f))
        if (link.mode != TransportMode.OFFLINE) {
            Spacer(Modifier.width(8.dp))
            Text(
                "DISCONNECT",
                color = p.power,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onDisconnect)
            )
        }
    }
    if (link.authRequired) {
        Spacer(Modifier.height(6.dp))
        Text(
            "ENTER PIN",
            color = p.online,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable(onClick = onEnterPin)
        )
    }
    Spacer(Modifier.height(6.dp))
    Text(
        "Power cannot be toggled over Bluetooth; the power button opens TV connection settings.",
        color = p.textMuted.copy(alpha = 0.7f),
        fontSize = 9.sp
    )
}
