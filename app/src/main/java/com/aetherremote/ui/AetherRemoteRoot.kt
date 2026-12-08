package com.aetherremote.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aetherremote.MainViewModel
import com.aetherremote.ui.components.AetherShapes
import com.aetherremote.ui.components.GlassPanel
import com.aetherremote.ui.components.LocalNeuPalette
import com.aetherremote.ui.components.Neu
import com.aetherremote.ui.components.NeuPalette
import com.aetherremote.ui.components.NeuSurface
import com.aetherremote.ui.components.rememberKeyFeedback
import com.aetherremote.ui.screens.AppsScreen
import com.aetherremote.ui.screens.KeyboardScreen
import com.aetherremote.ui.screens.PinDialog
import com.aetherremote.ui.screens.RemoteScreen
import com.aetherremote.ui.screens.SettingsScreen
import com.aetherremote.ui.screens.TouchpadScreen
import com.aetherremote.ui.screens.TvPickerSheet
import com.aetherremote.ui.screens.VoiceScreen
import com.aetherremote.ui.theme.AetherTheme
import kotlinx.coroutines.delay

enum class AetherTab(val label: String, val icon: ImageVector) {
    REMOTE("Remote", Icons.Rounded.Gamepad),
    KEYBOARD("Keyboard", Icons.Rounded.Keyboard),
    VOICE("Voice", Icons.Rounded.Mic),
    TOUCHPAD("Touchpad", Icons.Rounded.TouchApp),
    APPS("Apps", Icons.Rounded.Apps),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

/** The four tabs shown in the reference bottom bar. */
private val bottomTabs = listOf(AetherTab.REMOTE, AetherTab.APPS, AetherTab.VOICE, AetherTab.SETTINGS)

@Composable
fun AetherRemoteRoot(viewModel: MainViewModel, onRequestMic: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val link by viewModel.link.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val command by viewModel.voiceCommand.collectAsStateWithLifecycle()
    val display by viewModel.voiceDisplay.collectAsStateWithLifecycle()
    val history by viewModel.voiceHistory.collectAsStateWithLifecycle()
    val discovery by viewModel.discovery.collectAsStateWithLifecycle()
    val pairing by viewModel.pairing.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()

    val feedback = rememberKeyFeedback(settings.hapticFeedback, settings.buttonSound)
    val p: NeuPalette = if (settings.darkTheme) Neu.Dark else Neu.Light

    var tabName by rememberSaveable { mutableStateOf(AetherTab.REMOTE.name) }
    val tab = AetherTab.valueOf(tabName)
    var showPicker by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(showPicker) {
        if (showPicker) viewModel.startScan() else viewModel.stopScan()
    }
    LaunchedEffect(Unit) { viewModel.refreshDiagnostics() }

    AetherTheme(dark = settings.darkTheme) {
        CompositionLocalProvider(LocalNeuPalette provides p) {
        Box(Modifier.fillMaxSize().background(p.background)) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {

                // The Remote pane has its own Samsung-style header. Other panes
                // get a compact header with a back arrow to Remote.
                if (tab != AetherTab.REMOTE) {
                    PaneHeader(title = tab.label, palette = p, onBack = { tabName = AetherTab.REMOTE.name })
                }

                Box(Modifier.weight(1f)) {
                    when (tab) {
                        AetherTab.REMOTE -> RemoteScreen(
                            link = link,
                            feedback = feedback,
                            onKey = viewModel::onKey,
                            onOpenPicker = { showPicker = true },
                            onDisconnect = viewModel::disconnect,
                            onEnterPin = { },
                            onNavigate = { tabName = it.name },
                            onType = viewModel::typeText,
                            onSpecial = viewModel::sendSpecial,
                            onLaunchApp = viewModel::launchApp,
                            onRefreshApps = viewModel::requestApps,
                            onNotice = viewModel::toast,
                            dark = settings.darkTheme
                        )

                        AetherTab.KEYBOARD -> KeyboardScreen(
                            link = link,
                            feedback = feedback,
                            onType = viewModel::typeText,
                            onSpecial = viewModel::sendSpecial
                        )

                        AetherTab.VOICE -> VoiceScreen(
                            voiceState = voiceState,
                            providerNote = viewModel.voiceProviderNote,
                            command = command,
                            display = display,
                            history = history,
                            autoSend = settings.voiceAutoSend,
                            onStart = {
                                onRequestMic()
                                viewModel.toast("Speak a command")
                            },
                            onStop = viewModel::stopVoice,
                            onExecute = viewModel::executeVoice,
                            onConfirm = viewModel::confirmVoiceCommand,
                            onReset = viewModel::resetVoice
                        )

                        AetherTab.TOUCHPAD -> TouchpadScreen(
                            link = link,
                            sensitivity = settings.touchpadSensitivity,
                            onSensitivity = viewModel::setTouchpadSensitivity,
                            onMove = viewModel::mouseMove,
                            onClick = viewModel::mouseClick,
                            onButton = viewModel::mouseButton,
                            onScroll = viewModel::mouseScroll,
                            onGesture = viewModel::sendGesture
                        )

                        AetherTab.APPS -> AppsScreen(
                            link = link,
                            onLaunch = viewModel::launchApp,
                            onRefresh = viewModel::requestApps,
                            onOpenPicker = { showPicker = true }
                        )

                        AetherTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            link = link,
                            onSetAutoReconnect = viewModel::setAutoReconnect,
                            onSetHaptics = viewModel::setHaptics,
                            onSetSound = viewModel::setSound,
                            onSetDarkTheme = viewModel::setDarkTheme,
                            onSetSensitivity = viewModel::setTouchpadSensitivity,
                            onSetVoiceOffline = viewModel::setVoiceOffline,
                            onSetVoiceAutoSend = viewModel::setVoiceAutoSend,
                            onConnect = viewModel::connect,
                            onDisconnect = viewModel::disconnect,
                            onForget = viewModel::forget,
                            onOpenPicker = { showPicker = true },
                            onRefreshDiagnostics = viewModel::refreshDiagnostics
                        )
                    }
                }
            }

            BottomNav(
                selected = if (tab in bottomTabs) tab else AetherTab.REMOTE,
                palette = p,
                onSelect = { tabName = it.name },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            AnimatedVisibility(
                visible = toast != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 104.dp, start = 20.dp, end = 20.dp)
            ) {
                GlassPanel(
                    shape = AetherShapes.pill,
                    tint = p.bad,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 16.dp, vertical = 10.dp
                    )
                ) {
                    Text(text = toast.orEmpty(), color = p.text, fontSize = 12.sp)
                }
            }
            LaunchedEffect(toast) {
                if (toast != null) {
                    delay(3200)
                    viewModel.clearToast()
                }
            }
        }

        if (showPicker) {
            TvPickerSheet(
                discovery = discovery,
                pairing = pairing,
                link = link,
                onStartScan = viewModel::startScan,
                onStopScan = viewModel::stopScan,
                onPick = { address ->
                    viewModel.deviceFor(address)?.let { device -> viewModel.pairDevice(device) }
                    showPicker = false
                },
                onDismiss = { showPicker = false }
            )
        }

        if (link.authRequired && link.mode.hasCompanion) {
            PinDialog(
                error = link.pinError,
                onSubmit = viewModel::submitPin,
                onDismiss = { viewModel.toast("The TV needs its PIN once per phone") }
            )
        }
        }
    }
}

@Composable
private fun PaneHeader(title: String, palette: NeuPalette, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back to remote", tint = palette.text)
        }
        Spacer(Modifier.width(10.dp))
        Text(title, color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BottomNav(
    selected: AetherTab,
    palette: NeuPalette,
    onSelect: (AetherTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NeuSurface(
        palette = palette,
        shape = Neu.Pill,
        elevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp)
            .padding(bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            bottomTabs.forEach { item ->
                val active = item == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(Neu.Pill)
                        .clickable { onSelect(item) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (active) palette.highlight else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (active) palette.text else palette.textMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        color = if (active) palette.text else palette.textMuted,
                        fontSize = 9.sp,
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
