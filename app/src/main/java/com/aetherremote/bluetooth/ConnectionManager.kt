package com.aetherremote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.aetherremote.core.RemoteKey
import com.aetherremote.core.TransportMode
import com.aetherremote.domain.TvApp
import com.aetherremote.settings.SecureStore
import com.aetherremote.settings.SavedTvEntry
import com.aetherremote.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single owner of the TV link.
 *
 * Transport policy, decided from what the phone actually reports:
 *  1. Classic HID device profile (if available) -> the TV sees a real Bluetooth
 *     keyboard/mouse. Keys, text and pointer work in every TV app.
 *  2. Otherwise a HOGP GATT server -> the TV pairs with the phone as a BLE
 *     keyboard when the user adds it from the TV's accessory menu.
 *  3. Always, in parallel, RFCOMM to the optional AETHER TV companion, which is
 *     the only way to launch apps, read the foreground app and type through the
 *     TV's input method.
 *
 * Nothing here ever falls back to Wi-Fi: if no Bluetooth path is available the
 * UI says so.
 */
class ConnectionManager(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val secureStore: SecureStore,
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "AetherConnection"
        private const val HID_HOLD_MS = 28L
        private const val KEY_GAP_MS = 14L
    }

    /**
     * The adapter is guaranteed by the manifest feature declaration; if a device
     * ever reports no adapter the app fails fast instead of pretending to work.
     */
    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager

    val adapter: BluetoothAdapter = bluetoothManager.adapter

    val discovery = DeviceDiscovery(context, adapter)
    val pairing = PairingManager(context, adapter)

    private val classicHid = ClassicHidDevice(context, adapter)
    private val gattHid = GattHidDevice(context, adapter)
    private val rfcomm = RfcommClient(adapter, scope)

    data class LinkState(
        val mode: TransportMode = TransportMode.OFFLINE,
        val tvName: String? = null,
        val tvAddress: String? = null,
        val hidLabel: String? = null,
        val companionLabel: String? = null,
        val capabilities: Set<String> = emptySet(),
        val tvAppPackage: String? = null,
        val tvApps: List<TvApp> = emptyList(),
        val connecting: Boolean = false,
        val classicHidSupported: Boolean = false,
        val gattAdvertising: Boolean = false,
        val authRequired: Boolean = false,
        val pinError: String? = null,
        val lastError: String? = null,
        val diagnostics: List<String> = emptyList()
    )

    private val _link = MutableStateFlow(LinkState())
    val link: StateFlow<LinkState> = _link

    private var settings = com.aetherremote.settings.AppSettings()
    private var targetAddress: String? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private val textMutex = Mutex()
    private val keyReleases = mutableMapOf<Int, Job>()
    private var started = false

    // HID liveness. The phone's own connected callback can be stale (the TV host
    // silently drops the link), so the companion's authoritative answer gates
    // key routing. Optimistic until the TV tells us otherwise.
    @Volatile private var hidVerified = true
    private var healthJob: Job? = null
    private var hidCheckId = 0
    private var lastRearmAt = 0L
    private var startedAt = 0L

    /** Companion KEY actions the TV can actually inject (rest need real HID). */
    private val companionInjectable = setOf(
        "volume_up", "volume_down", "mute", "back", "home",
        "recents", "notifications", "quick_settings"
    )

    @SuppressLint("MissingPermission")
    private fun requireConnectPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun requireAdvertisePermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED

    // ---------------------------------------------------------------- lifecycle

    fun start() {
        if (started) return
        started = true
        startedAt = System.currentTimeMillis()

        scope.launch {
            settingsRepository.settings.collect { settings = it }
        }

        scope.launch {
            classicHid.state?.collect { refresh() }
        }
        scope.launch {
            gattHid.state?.collect { refresh() }
        }
        scope.launch {
            rfcomm.state?.collect {
                when (it) {
                    is RfcommClient.State.Connected -> {
                        _link.value = _link.value.copy(
                            companionLabel = "Companion: ${it.tvName}",
                            lastError = null
                        )
                        startHealthMonitor()
                    }
                    is RfcommClient.State.AwaitingPin -> _link.value = _link.value.copy(
                        authRequired = true,
                        companionLabel = "Companion: PIN required"
                    )
                    is RfcommClient.State.Failed -> _link.value = _link.value.copy(
                        companionLabel = "Companion: ${it.message}"
                    )
                    else -> Unit
                }
                refresh()
            }
        }
        scope.launch {
            rfcomm.messages?.collect { onCompanionMessage(it) }
        }

        registerAdapterReceiver()
        // Phone-only self-healing: whenever the platform reports the HID link or
        // app registration dropped, re-arm immediately. No TV app required.
        classicHid.onLinkLost = {
            scope.launch {
                Log.w(TAG, "HID link lost - re-arming keyboard")
                delay(600)
                maybeRearm()
            }
        }
        if (requireConnectPermission()) {
            classicHid.start()
        }

        scope.launch {
            val current = settingsRepository.current()
            settings = current
            val address = current.activeTvAddress
            if (current.autoReconnect && !address.isNullOrBlank()) {
                val device = pairing.device(address)
                if (device != null && device.bondState == BluetoothDevice.BOND_BONDED) {
                    connectTo(device, announce = false)
                }
            }
        }

        updateDiagnostics()
    }

    fun stop() {
        reconnectJob?.cancel()
        healthJob?.cancel()
        rfcomm.disconnect()
        classicHid.disconnectHost()
        if (started) {
            classicHid.stop()
            gattHid.stop()
            unregisterAdapterReceiver()
        }
        started = false
        _link.value = LinkState()
    }

    /** Called when the app comes to the foreground: retry without user action. */
    fun onAppForeground() {
        if (!requireConnectPermission()) return
        classicHid.start()
        // A resume often follows a TV reboot or a stack-side drop. Force a fresh
        // keyboard registration so the first tap after reopening works.
        if (targetAddress != null &&
            classicHid.state?.value !is ClassicHidDevice.State.Connected
        ) maybeRearm()
        val current = _link.value
        if (current.mode == TransportMode.OFFLINE && settings.autoReconnect) {
            val address = targetAddress ?: settings.activeTvAddress
            val device = address?.let { pairing.device(it) } ?: return
            if (device.bondState == BluetoothDevice.BOND_BONDED) connectTo(device, announce = false)
        } else if (rfcomm.state?.value is RfcommClient.State.Connected) {
            // Re-check immediately after a resume; a TV reboot may have dropped
            // HID while we were in the background.
            startHealthMonitor()
        }
        updateDiagnostics()
    }

    /** Ask the TV, over the reliable RFCOMM link, whether HID is really live. */
    private fun startHealthMonitor() {
        healthJob?.cancel()
        healthJob = scope.launch {
            var first = true
            while (isActive && rfcomm.state?.value is RfcommClient.State.Connected) {
                hidCheckId++
                rfcomm.send(CompanionProtocol.Msg.HidCheck(hidCheckId))
                delay(if (first) 350L else 2500L)
                first = false
            }
        }
    }

    /** Full HID re-registration, throttled so a dead TV cannot cause a loop. */
    private fun maybeRearm() {
        val now = System.currentTimeMillis()
        // Let the initial registration + connect finish. Rearming while the
        // profile is Registering causes exactly the ghost link we are fixing.
        if (now - startedAt < 4_000L) return
        if (classicHid.state?.value is ClassicHidDevice.State.Registering) return
        if (now - lastRearmAt < 6_000L) return
        lastRearmAt = now
        Log.w(TAG, "HID needs a clean re-arm (state=${classicHid.state?.value})")
        classicHid.rearm()
    }

    fun onAppBackground() {
        // Advertising and HID connections stay up: the TV expects its remote to
        // keep working while the phone screen is off.
    }

    // ------------------------------------------------------------- connect flow

    @SuppressLint("MissingPermission")
    fun connectTo(device: BluetoothDevice, announce: Boolean = true) {
        if (!requireConnectPermission()) {
            _link.value = _link.value.copy(lastError = "Bluetooth permission missing")
            return
        }
        targetAddress = device.address
        reconnectJob?.cancel()
        _link.value = _link.value.copy(
            connecting = true,
            lastError = null,
            tvName = runCatching { device.name }.getOrNull() ?: device.address,
            tvAddress = device.address
        )

        if (device.bondState != BluetoothDevice.BOND_BONDED) {
            pairing.pair(device)
            return
        }

        scope.launch {
            settingsRepository.touchTv(device.address)
            settingsRepository.saveTv(
                SavedTvEntry(
                    address = device.address,
                    name = runCatching { device.name }.getOrNull() ?: device.address,
                    lastConnectedAt = System.currentTimeMillis()
                )
            )
        }

        // 1) HID: classic profile first, HOGP only when classic is unavailable.
        if (classicHid.isSupported) {
            classicHid.start()
            classicHid.connectHost(device)
        } else {
            if (requireAdvertisePermission()) gattHid.start() else {
                _link.value = _link.value.copy(
                    lastError = "Bluetooth advertise permission is needed for the BLE HID path"
                )
            }
        }

        // 2) Companion (optional, adds app launch + TV status).
        rfcomm.connect(device)
        pairing.refreshUuids(device)

        scope.launch {
            // HID pairing + report-map install can take a couple of seconds.
            // Checking too early made us call connect() again while the first
            // attempt was still in flight, which left a ghost HID state where
            // the phone said "connected" but the TV never got a keyboard.
            delay(2000)
            pairing.refreshUuids(device)
            _link.value = _link.value.copy(connecting = false)
            refresh()
            if (_link.value.mode == TransportMode.OFFLINE && !connectionPending()) {
                scheduleReconnect()
            }
        }
    }

    /** True while HID or the companion is still trying to come up. */
    private fun connectionPending(): Boolean {
        val hid = classicHid.state?.value
        val hidAttempt = hid is ClassicHidDevice.State.Registering ||
            hid is ClassicHidDevice.State.Connected ||
            (hid is ClassicHidDevice.State.Registered && targetAddress != null)
        return hidAttempt ||
            rfcomm.state?.value is RfcommClient.State.Connecting ||
            _link.value.connecting
    }

    @SuppressLint("MissingPermission")
    fun connectTo(address: String) {
        val device = pairing.device(address) ?: return
        connectTo(device)
    }

    fun disconnect() {
        reconnectJob?.cancel()
        healthJob?.cancel()
        reconnectAttempt = 0
        hidVerified = true
        rfcomm.disconnect()
        classicHid.disconnectHost()
        gattHid.stop()
        _link.value = _link.value.copy(
            mode = TransportMode.OFFLINE,
            companionLabel = null,
            hidLabel = null,
            authRequired = false
        )
    }

    fun forget(address: String) {
        disconnect()
        val device = pairing.device(address)
        scope.launch { settingsRepository.removeTv(address) }
        if (device != null) pairing.forget(device)
        _link.value = LinkState()
    }

    private fun scheduleReconnect() {
        if (!settings.autoReconnect) return
        val address = targetAddress ?: return
        reconnectAttempt += 1
        if (reconnectAttempt > 8) return
        val delayMs = (1500L * reconnectAttempt).coerceAtMost(12_000L)
        Log.i(TAG, "reconnect attempt $reconnectAttempt in ${delayMs}ms")
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            val device = pairing.device(address) ?: return@launch
            if (device.bondState == BluetoothDevice.BOND_BONDED &&
                _link.value.mode == TransportMode.OFFLINE
            ) {
                connectTo(device, announce = false)
            }
        }
    }

    // ------------------------------------------------------------- companion I/O

    private suspend fun currentSettings() = settingsRepository.current()

    private fun onCompanionMessage(msg: CompanionProtocol.Msg) {
        when (msg) {
            is CompanionProtocol.Msg.TvHello -> {
                _link.value = _link.value.copy(
                    capabilities = msg.capabilities,
                    tvName = msg.tvName,
                    companionLabel = "Companion: ${msg.tvName}"
                )
                val pin = targetAddress?.let { secureStore.get("pin_$it") }
                if (pin.isNullOrBlank()) {
                    _link.value = _link.value.copy(authRequired = true)
                } else {
                    rfcomm.send(CompanionProtocol.Msg.Auth(pin))
                }
            }

            is CompanionProtocol.Msg.AuthOk -> {
                // The PIN was already saved by submitPin(); never overwrite it
                // with an empty value here (that broke first-time pairing).
                _link.value = _link.value.copy(authRequired = false, pinError = null, lastError = null)
                rfcomm.send(CompanionProtocol.Msg.AppList)
            }

            is CompanionProtocol.Msg.AuthFail -> {
                targetAddress?.let { secureStore.put("pin_$it", null) }
                _link.value = _link.value.copy(
                    authRequired = true,
                    pinError = "The TV rejected that PIN"
                )
            }

            is CompanionProtocol.Msg.Apps -> {
                val apps = msg.apps.map { (pkg, label) -> TvApp(pkg, label) }
                    .sortedBy { it.label.lowercase() }
                _link.value = _link.value.copy(tvApps = apps)
            }

            is CompanionProtocol.Msg.Ack -> Unit

            is CompanionProtocol.Msg.HidState -> {
                // Ignore replies to checks we sent before a reconnect.
                if (msg.id < hidCheckId - 1) return
                if (msg.available) {
                    val changed = hidVerified != msg.connected
                    hidVerified = msg.connected
                    if (changed) {
                        Log.i(TAG, "TV HID host says connected=$hidVerified")
                        _link.value = _link.value.copy(
                            lastError = if (hidVerified) null
                                else "HID link dropped - reconnecting keyboard"
                        )
                    }
                    if (!hidVerified &&
                        classicHid.state?.value is ClassicHidDevice.State.Connected
                    ) maybeRearm()
                    refresh()
                }
            }

            is CompanionProtocol.Msg.State -> {
                _link.value = _link.value.copy(tvAppPackage = msg.appPackage)
            }

            is CompanionProtocol.Msg.ErrorMsg -> {
                _link.value = _link.value.copy(lastError = msg.message)
            }

            else -> Unit
        }
        refresh()
    }

    fun submitPin(pin: String) {
        val address = targetAddress ?: return
        if (pin.length < 4) {
            _link.value = _link.value.copy(pinError = "The TV PIN is 6 digits")
            return
        }
        secureStore.put("pin_$address", pin)
        rfcomm.send(CompanionProtocol.Msg.Auth(pin))
        _link.value = _link.value.copy(pinError = null)
    }

    // ------------------------------------------------------------------- remote

    private val hidReady: Boolean
        get() = _link.value.mode.isHid

    private val companionReady: Boolean
        get() = _link.value.mode.hasCompanion

    fun sendKey(key: RemoteKey) {
        val action = key.companionAction
        when {
            // Verified HID: reports really reach the TV. Lowest latency path.
            hidReady && hidVerified -> sendHidKey(key)

            // HID is a ghost (or absent): use the companion for the keys it can
            // genuinely inject. For the rest, try HID as a last resort and heal.
            companionReady -> {
                if (action != null && action in companionInjectable) {
                    rfcomm.send(CompanionProtocol.Msg.Key(action))
                } else if (hidReady) {
                    sendHidKey(key)
                    maybeRearm()
                } else {
                    _link.value = _link.value.copy(
                        lastError = "This key needs the Bluetooth keyboard link"
                    )
                }
            }

            hidReady -> {
                // No companion to verify against: keep the old behaviour rather
                // than regressing phones that have a working HID link.
                sendHidKey(key)
            }

            else -> reportOffline()
        }
    }

    private fun sendHidKey(key: RemoteKey) {
        keyReleases[key.ordinal]?.cancel()

        // Send KEY DOWN synchronously, on the calling (UI) thread. BluetoothHidDevice
        // .sendReport is a one-way binder call, so this is safe and removes the
        // coroutine dispatch hop that used to sit in front of every key. Only the
        // timed release runs on a background dispatcher.
        val down: Pair<Int, ByteArray>? = when {
            key.keyboardUsage != null ->
                HidDescriptors.REPORT_ID_KEYBOARD to
                    HidDescriptors.keyboardReport(0, key.keyboardUsage)
            key.consumerUsage != null ->
                HidDescriptors.REPORT_ID_CONSUMER to
                    HidDescriptors.consumerReport(key.consumerUsage)
            else -> null
        }
        if (down == null) return

        sendHid(down.first, down.second)
        keyReleases[key.ordinal] = scope.launch(Dispatchers.Default) {
            try {
                delay(HID_HOLD_MS)
                val up = when (down.first) {
                    HidDescriptors.REPORT_ID_KEYBOARD -> HidDescriptors.keyboardReport(0)
                    HidDescriptors.REPORT_ID_CONSUMER -> HidDescriptors.consumerReport(0)
                    else -> HidDescriptors.mouseReport(0, 0, 0)
                }
                sendHid(down.first, up)
            } finally {
                keyReleases.remove(key.ordinal)
            }
        }
    }

    private fun sendHid(reportId: Int, payload: ByteArray): Boolean {
        val sent = when {
            classicHid.connectedAddress != null -> classicHid.sendReport(reportId, payload)
            gattHid.connectedAddress != null -> gattHid.notifyReport(reportId, payload)
            else -> false
        }
        if (!sent) Log.w(TAG, "HID send FAILED report=$reportId")
        return sent
    }

    /** Types printable ASCII through HID, or the companion IME when HID is absent. */
    fun typeText(text: String) {
        if (text.isEmpty()) return
        when {
            hidReady && hidVerified -> scope.launch(Dispatchers.Default) {
                textMutex.withLock {
                    for (char in text) {
                        val stroke = HidKeymap.strokeFor(char)
                        if (stroke == null) continue
                        val modifiers = if (stroke.shifted) HidDescriptors.MOD_LEFT_SHIFT else 0
                        sendHid(
                            HidDescriptors.REPORT_ID_KEYBOARD,
                            HidDescriptors.keyboardReport(modifiers, stroke.usage)
                        )
                        delay(KEY_GAP_MS)
                        sendHid(HidDescriptors.REPORT_ID_KEYBOARD, HidDescriptors.keyboardReport(0))
                        delay(KEY_GAP_MS)
                    }
                }
            }
            companionReady -> rfcomm.send(CompanionProtocol.Msg.Text(text))
            hidReady -> scope.launch(Dispatchers.Default) {
                for (char in text) {
                    val stroke = HidKeymap.strokeFor(char) ?: continue
                    val modifiers = if (stroke.shifted) HidDescriptors.MOD_LEFT_SHIFT else 0
                    sendHid(
                        HidDescriptors.REPORT_ID_KEYBOARD,
                        HidDescriptors.keyboardReport(modifiers, stroke.usage)
                    )
                    delay(KEY_GAP_MS)
                    sendHid(HidDescriptors.REPORT_ID_KEYBOARD, HidDescriptors.keyboardReport(0))
                    delay(KEY_GAP_MS)
                }
            }
            else -> reportOffline()
        }
    }

    fun sendSpecialKey(usage: Int) {
        if (hidReady && hidVerified) {
            scope.launch(Dispatchers.Default) {
                sendHid(
                    HidDescriptors.REPORT_ID_KEYBOARD,
                    HidDescriptors.keyboardReport(0, usage)
                )
                delay(KEY_GAP_MS)
                sendHid(HidDescriptors.REPORT_ID_KEYBOARD, HidDescriptors.keyboardReport(0))
            }
        } else if (companionReady) {
            val action = when (usage) {
                HidKeymap.KEY_ENTER -> "ok"
                HidKeymap.KEY_BACKSPACE -> "delete"
                else -> null
            }
            action?.let { rfcomm.send(CompanionProtocol.Msg.Key(it)) }
        }
    }

    fun launchApp(packageName: String) {
        if (companionReady) {
            rfcomm.send(CompanionProtocol.Msg.Launch(packageName))
        } else {
            _link.value = _link.value.copy(
                lastError = "App launching needs the AETHER TV companion on the TV"
            )
        }
    }

    fun requestAppList() {
        if (companionReady) rfcomm.send(CompanionProtocol.Msg.AppList)
    }

    fun mouseMove(dx: Int, dy: Int) {
        if (hidReady) sendHid(HidDescriptors.REPORT_ID_MOUSE, HidDescriptors.mouseReport(0, dx, dy))
        else if (companionReady) {
            rfcomm.send(CompanionProtocol.Msg.Gesture("move", dx / 300f, dy / 300f))
        }
    }

    fun mouseClick(button: Int) {
        if (!hidReady) {
            if (companionReady) rfcomm.send(CompanionProtocol.Msg.Gesture("tap", 0.5f, 0.5f))
            return
        }
        scope.launch(Dispatchers.Default) {
            sendHid(HidDescriptors.REPORT_ID_MOUSE, HidDescriptors.mouseReport(button, 0, 0))
            delay(40)
            sendHid(HidDescriptors.REPORT_ID_MOUSE, HidDescriptors.mouseReport(0, 0, 0))
        }
    }

    /** Explicit button down/up so the touchpad can implement tap-hold. */
    fun mouseButton(button: Int, down: Boolean) {
        if (hidReady) {
            sendHid(
                HidDescriptors.REPORT_ID_MOUSE,
                HidDescriptors.mouseReport(if (down) button else 0, 0, 0)
            )
        } else if (down && companionReady) {
            rfcomm.send(CompanionProtocol.Msg.Gesture("long_press", 0.5f, 0.5f))
        }
    }

    /** Scroll wheel: one notch per call, HID only (standard mouse report). */
    fun mouseScroll(notches: Int) {
        if (!hidReady || notches == 0) return
        val step = notches.coerceIn(-3, 3)
        scope.launch(Dispatchers.Default) {
            sendHid(
                HidDescriptors.REPORT_ID_MOUSE,
                HidDescriptors.mouseReport(0, 0, 0, step)
            )
            delay(16)
            sendHid(HidDescriptors.REPORT_ID_MOUSE, HidDescriptors.mouseReport(0, 0, 0))
        }
    }

    fun sendGesture(kind: String, x: Float, y: Float) {
        if (companionReady) rfcomm.send(CompanionProtocol.Msg.Gesture(kind, x, y))
        else _link.value = _link.value.copy(
            lastError = "Swipe gestures need the AETHER TV companion"
        )
    }

    private fun reportOffline() {
        _link.value = _link.value.copy(
            lastError = "No Bluetooth link - connect a TV first"
        )
    }

    // ------------------------------------------------------------- state helpers

    private fun refresh() {
        val classicConnected = classicHid.state?.value is ClassicHidDevice.State.Connected
        val gattConnected = gattHid.state?.value is GattHidDevice.State.Connected
        val companionConnected = rfcomm.state?.value is RfcommClient.State.Connected

        val hidMode = when {
            classicConnected -> TransportMode.HID_CLASSIC
            gattConnected -> TransportMode.HID_GATT
            else -> null
        }
        val mode = when {
            hidMode != null && companionConnected -> TransportMode.HID_AND_COMPANION
            hidMode != null -> hidMode
            companionConnected -> TransportMode.COMPANION
            else -> TransportMode.OFFLINE
        }

        val hidLabel = when {
            classicConnected && hidVerified -> "HID: Bluetooth keyboard (classic)"
            classicConnected -> "HID: reconnecting keyboard..."
            gattConnected -> "HID: Bluetooth keyboard (BLE)"
            classicHid.isSupported -> "HID: waiting for TV"
            gattHid.isAdvertising -> "HID: advertising, add AETHER REMOTE on the TV"
            else -> null
        }

        val current = _link.value
        _link.value = current.copy(
            mode = mode,
            hidLabel = hidLabel,
            classicHidSupported = classicHid.isSupported,
            gattAdvertising = gattHid.isAdvertising,
            companionLabel = if (companionConnected) current.companionLabel else current.companionLabel,
            tvAddress = targetAddress ?: current.tvAddress
        )

        if (mode != TransportMode.OFFLINE) reconnectAttempt = 0
    }

    fun updateDiagnostics() {
        val lines = mutableListOf<String>()
        lines += "Bluetooth: ${if (adapter.isEnabled == true) "on" else "off"}"
        lines += classicHid.capabilityReport()
        lines += gattHid.capabilityReport()
        lines += "Companion UUID: ${CompanionProtocol.SERVICE_UUID}"
        lines += "Report map: ${HidDescriptors.REPORT_MAP.size} bytes (keyboard + mouse + consumer)"
        lines += "Link: ${_link.value.mode.name}"
        lines += "TV apps from companion: ${_link.value.tvApps.size}"
        lines += "Internet permission: not requested by this app"
        _link.value = _link.value.copy(diagnostics = lines)
    }

    // ------------------------------------------------------- adapter broadcast

    private val adapterReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                        BluetoothAdapter.STATE_OFF -> {
                            _link.value = _link.value.copy(
                                mode = TransportMode.OFFLINE,
                                lastError = "Bluetooth was turned off"
                            )
                        }
                        BluetoothAdapter.STATE_ON -> {
                            _link.value = _link.value.copy(lastError = null)
                            onAppForeground()
                        }
                    }
                }
            }
        }
    }

    private var adapterReceiverRegistered = false

    private fun registerAdapterReceiver() {
        if (adapterReceiverRegistered) return
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(adapterReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(adapterReceiver, filter)
        }
        adapterReceiverRegistered = true
    }

    private fun unregisterAdapterReceiver() {
        if (!adapterReceiverRegistered) return
        runCatching { context.unregisterReceiver(adapterReceiver) }
        adapterReceiverRegistered = false
    }

    suspend fun activeTvSettings() = currentSettings()
}
