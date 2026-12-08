package com.aetherremote

import android.app.Application
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aetherremote.bluetooth.ConnectionManager
import com.aetherremote.bluetooth.DeviceDiscovery
import com.aetherremote.core.RemoteKey
import com.aetherremote.domain.TvApp
import com.aetherremote.settings.AppSettings
import com.aetherremote.voice.CommandParser
import com.aetherremote.voice.VoiceCommand
import com.aetherremote.voice.VoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One view model for the whole app: the remote is a single activity with six
 * panes sharing the same link, so hiding that behind six view models would only
 * add plumbing.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as AetherRemoteApp).container
    private val connection: ConnectionManager = container.connection
    private val settingsRepository = container.settings

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val link: StateFlow<ConnectionManager.LinkState> = connection.link
    val discovery: StateFlow<DeviceDiscovery.State> = connection.discovery.state
    val pairing: StateFlow<com.aetherremote.bluetooth.PairingManager.State> = connection.pairing.state

    private val voice = VoiceManager(app)
    val voiceState: StateFlow<VoiceManager.State> = voice.state
    val voiceProviderNote: String = voice.providerNote()

    private val _battery = MutableStateFlow(BatteryState(100, false))
    val battery: StateFlow<BatteryState> = _battery

    private val _voiceCommand = MutableStateFlow<VoiceCommand?>(null)
    val voiceCommand: StateFlow<VoiceCommand?> = _voiceCommand

    private val _voiceDisplay = MutableStateFlow("")
    val voiceDisplay: StateFlow<String> = _voiceDisplay

    private val _voiceHistory = MutableStateFlow<List<VoiceHistoryEntry>>(emptyList())
    val voiceHistory: StateFlow<List<VoiceHistoryEntry>> = _voiceHistory

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast

    data class BatteryState(val percent: Int, val charging: Boolean)
    data class VoiceHistoryEntry(val spoken: String, val outcome: String)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (level >= 0 && scale > 0) {
                val percent = (level * 100 / scale).coerceIn(0, 100)
                _battery.value = BatteryState(
                    percent = percent,
                    charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                )
            }
        }
    }

    init {
        connection.start()
        readBattery(app)
        app.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    private fun readBattery(context: Context) {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent != null) batteryReceiver.onReceive(context, intent)
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { getApplication<Application>().unregisterReceiver(batteryReceiver) }
        voice.stop()
        // The Bluetooth link is application-scoped on purpose: tearing it down
        // here killed the remote every time Android recreated the activity
        // (background, rotation, OEM cleanup). It must survive the UI.
        // connection.stop() is only used by an explicit Forget/Disconnect.
    }

    // ------------------------------------------------------------------ remote

    fun onKey(key: RemoteKey) {
        connection.sendKey(key)
    }

    fun typeText(text: String) {
        connection.typeText(text)
    }

    fun sendSpecial(usage: Int) = connection.sendSpecialKey(usage)

    fun launchApp(app: TvApp) = connection.launchApp(app.packageName)

    fun requestApps() = connection.requestAppList()

    fun mouseMove(dx: Int, dy: Int) = connection.mouseMove(dx, dy)

    fun mouseClick(button: Int = 1) = connection.mouseClick(button)

    fun mouseButton(button: Int, down: Boolean) = connection.mouseButton(button, down)

    fun mouseScroll(notches: Int) = connection.mouseScroll(notches)

    fun sendGesture(kind: String, x: Float, y: Float) = connection.sendGesture(kind, x, y)

    // ------------------------------------------------------------- connections

    fun connect(tvAddress: String) = connection.connectTo(tvAddress)

    fun connectDevice(device: BluetoothDevice) = connection.connectTo(device)

    fun pairDevice(device: BluetoothDevice) {
        connection.pairing.pair(device)
        connection.connectTo(device)
    }

    fun disconnect() = connection.disconnect()

    fun forget(address: String) = connection.forget(address)

    fun submitPin(pin: String) = connection.submitPin(pin)

    fun startScan() {
        connection.discovery.clear()
        connection.discovery.start()
    }

    fun stopScan() = connection.discovery.stop()

    fun refreshDiagnostics() = connection.updateDiagnostics()

    fun deviceFor(address: String): BluetoothDevice? = connection.pairing.device(address)

    fun clearToast() {
        _toast.value = null
    }

    fun toast(message: String) {
        _toast.value = message
    }

    // ------------------------------------------------------------------- voice

    fun startVoice() {
        _voiceCommand.value = null
        voice.start(preferOffline = settings.value.voicePreferOffline)
    }

    fun stopVoice() = voice.stop()

    fun resetVoice() {
        voice.reset()
        _voiceDisplay.value = ""
        _voiceCommand.value = null
    }

    fun executeVoice(text: String) {
        val spoken = text.trim()
        if (spoken.isEmpty()) return
        _voiceDisplay.value = spoken
        val command = CommandParser.parse(spoken, link.value.tvApps)
        _voiceCommand.value = command

        if (!settings.value.voiceAutoSend) {
            _voiceHistory.value = (listOf(VoiceHistoryEntry(spoken, "ready: ${describe(command)}")) +
                _voiceHistory.value).take(5)
            return
        }
        val outcome = runVoiceCommand(command, spoken)
        _voiceHistory.value = (listOf(VoiceHistoryEntry(spoken, outcome)) + _voiceHistory.value).take(5)
    }

    fun confirmVoiceCommand() {
        val command = _voiceCommand.value ?: return
        val spoken = _voiceDisplay.value
        val outcome = runVoiceCommand(command, spoken)
        _voiceHistory.value = (listOf(VoiceHistoryEntry(spoken, outcome)) + _voiceHistory.value).take(5)
        _voiceCommand.value = null
    }

    private fun runVoiceCommand(command: VoiceCommand, spoken: String): String {
        val mode = link.value.mode
        return when (command) {
            is VoiceCommand.Key -> {
                if (mode.isHid || mode.hasCompanion) {
                    connection.sendKey(command.key)
                    "sent ${command.key.label}"
                } else {
                    "no Bluetooth link"
                }
            }

            is VoiceCommand.Launch -> {
                if (mode.hasCompanion) {
                    connection.launchApp(command.packageName)
                    "launching ${command.label}"
                } else {
                    "app launch needs the AETHER TV companion"
                }
            }

            is VoiceCommand.Type -> {
                if (mode.isHid) {
                    connection.typeText(command.text)
                    "typed \"${command.text}\""
                } else if (mode.hasCompanion) {
                    connection.typeText(command.text)
                    "typed via companion"
                } else {
                    "no Bluetooth link"
                }
            }

            is VoiceCommand.Unknown -> "no matching command for \"$spoken\""
        }
    }

    private fun describe(command: VoiceCommand): String = when (command) {
        is VoiceCommand.Key -> command.key.label
        is VoiceCommand.Launch -> "open ${command.label}"
        is VoiceCommand.Type -> "type ${command.text}"
        is VoiceCommand.Unknown -> "unknown"
    }

    // ----------------------------------------------------------------- settings

    fun setAutoReconnect(value: Boolean) = viewModelScope.launch { settingsRepository.setAutoReconnect(value) }
    fun setHaptics(value: Boolean) = viewModelScope.launch { settingsRepository.setHaptics(value) }
    fun setSound(value: Boolean) = viewModelScope.launch { settingsRepository.setSound(value) }
    fun setDarkTheme(value: Boolean) = viewModelScope.launch { settingsRepository.setDarkTheme(value) }
    fun setTouchpadSensitivity(value: Float) = viewModelScope.launch { settingsRepository.setTouchpadSensitivity(value) }
    fun setVoiceOffline(value: Boolean) = viewModelScope.launch { settingsRepository.setVoiceOffline(value) }
    fun setVoiceAutoSend(value: Boolean) = viewModelScope.launch { settingsRepository.setVoiceAutoSend(value) }

    fun onForeground() = connection.onAppForeground()
    fun onBackground() = connection.onAppBackground()
}
