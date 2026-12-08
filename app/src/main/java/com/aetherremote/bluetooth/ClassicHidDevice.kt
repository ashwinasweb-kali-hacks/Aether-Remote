package com.aetherremote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Classic Bluetooth HID device profile (BR/EDR).
 *
 * The phone registers itself as a HID "combo" device: the TV sees a Bluetooth
 * keyboard + mouse and installs the reports through SDP, exactly like a real
 * keyboard. Keys therefore reach whichever app has focus (YouTube search,
 * JioHotstar, Kodi, ...) with no companion app and no Wi-Fi.
 *
 * Availability is not assumed: [isSupported] asks the platform for the
 * HID_DEVICE profile and reports the truth. Several OEM builds do not ship it,
 * which is why [GattHidDevice] exists as a second, standards-based path.
 */
class ClassicHidDevice(
    private val context: Context,
    private val adapter: BluetoothAdapter
) {
    companion object {
        private const val TAG = "AetherHidClassic"
        private const val SDP_NAME = "AETHER REMOTE"
        private const val SDP_DESCRIPTION = "AETHER REMOTE keyboard and pointer"
        private const val SDP_PROVIDER = "AETHER"
    }

    sealed interface State {
        data object Idle : State
        data object Unsupported : State
        data object Registering : State
        data object Registered : State
        data class Connected(val address: String) : State
        data class Error(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "aether-hid-classic").apply { isDaemon = true }
    }

    @Volatile private var proxy: BluetoothHidDevice? = null
    @Volatile private var registered = false
    @Volatile private var target: BluetoothDevice? = null
    @Volatile private var connectedDevice: BluetoothDevice? = null
    private val profileRequested = AtomicBoolean(false)

    /** Host liveness signals, used by the connection manager to heal a ghost link. */
    @Volatile private var connectedAt = 0L
    @Volatile var lastProtocolAt = 0L
        private set
    @Volatile var lastSendFailed = false
        private set

    /** True only when the platform really exposes the HID device profile. */
    var isSupported: Boolean = false
        private set

    /** Notifies the owner that the HID link/app registration was lost. */
    var onLinkLost: (() -> Unit)? = null

    /** Suppresses our own callback while we deliberately cycle registration. */
    @Volatile private var rearming = false

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, isRegistered: Boolean) {
            registered = isRegistered
            if (isRegistered) registering = false
            Log.i(TAG, "app status: registered=$isRegistered plugged=$pluggedDevice")
            if (!isRegistered) {
                // Also fires on our own deliberate unregister during rearm().
                // registerApp() already reports a real rejection via its return
                // value, so treat every unregister as neutral, not an error.
                _state.value = State.Idle
                Log.i(TAG, "HID app unregistered")
                if (!rearming) onLinkLost?.invoke()
                return
            }
            _state.value = State.Registered
            val host = pluggedDevice ?: target
            if (host != null) connectHost(host)
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedDevice = device
                    connectedAt = System.currentTimeMillis()
                    lastProtocolAt = 0L
                    lastSendFailed = false
                    _state.value = State.Connected(device.address)
                    Log.i(TAG, "HID connected to ${device.address}")
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connectedDevice?.address == device.address) connectedDevice = null
                    if (_state.value is State.Connected) _state.value = State.Registered
                    Log.i(TAG, "HID disconnected from ${device.address}")
                    if (!rearming) onLinkLost?.invoke()
                }
            }
        }

        override fun onSetProtocol(device: BluetoothDevice, protocol: Byte) {
            // The host only sends this once it is really driving the device.
            // Absence of this callback after CONNECT means a ghost link.
            lastProtocolAt = System.currentTimeMillis()
            Log.i(TAG, "HID host set protocol=$protocol after " +
                "${lastProtocolAt - connectedAt}ms")
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            // The host asked for the current report. Answer with a neutral one.
            val payload = when (id.toInt()) {
                HidDescriptors.REPORT_ID_MOUSE -> HidDescriptors.mouseReport(0, 0, 0)
                HidDescriptors.REPORT_ID_CONSUMER -> HidDescriptors.consumerReport(0)
                else -> HidDescriptors.keyboardReport(0)
            }
            runCatching { proxy?.replyReport(device, type, id, payload) }
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
            // Keyboard LED state (caps lock etc.) - acknowledged, nothing to display.
            runCatching { proxy?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS) }
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice) {
            connectedDevice = null
            if (_state.value is State.Connected) _state.value = State.Registered
        }
    }

    private val serviceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxyIn: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            val hid = proxyIn as BluetoothHidDevice
            proxy = hid
            isSupported = true
            registerDescriptor(hid)
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                proxy = null
                registered = false
                isSupported = false
                _state.value = State.Unsupported
            }
        }
    }

    /** Ask the platform for the HID device profile and register the descriptor. */
    fun start() {
        // Profile already bound but registration lost: just re-register.
        proxy?.let { hid ->
            if (!registered && !registering && _state.value !is State.Registering) {
                registerDescriptor(hid)
                return
            }
        }
        if (!profileRequested.compareAndSet(false, true)) return
        val requested = runCatching {
            adapter.getProfileProxy(context, serviceListener, BluetoothProfile.HID_DEVICE)
        }.getOrDefault(false)
        if (!requested) {
            _state.value = State.Unsupported
            Log.w(TAG, "HID_DEVICE profile proxy not available on this phone")
        }
    }

    fun stop() {
        connectedDevice = null
        target = null
        val hid = proxy
        if (hid != null && registered) runCatching { hid.unregisterApp() }
        registered = false
        if (proxyRequested()) {
            runCatching { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid) }
        }
        proxy = null
        profileRequested.set(false)
        _state.value = State.Idle
    }

    private fun proxyRequested() = proxy != null

    @Volatile private var registering = false

    private fun registerDescriptor(hid: BluetoothHidDevice, attempt: Int = 0) {
        if (proxy !== hid) return
        if (attempt > 0 && registering) return
        registering = true
        val sdp = BluetoothHidDeviceAppSdpSettings(
            SDP_NAME,
            SDP_DESCRIPTION,
            SDP_PROVIDER,
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidDescriptors.REPORT_MAP
        )
        _state.value = State.Registering
        val ok = runCatching { hid.registerApp(sdp, null, null, executor, callback) }
            .getOrDefault(false)
        if (!ok) {
            // After a force-stop Android can still hold the old process's
            // HID registration briefly. Retry a few times, then report honestly.
            if (attempt < 5) {
                Log.w(TAG, "registerApp refused (attempt $attempt); retrying")
                executor.execute {
                    try { Thread.sleep(1_200L) } catch (_: InterruptedException) {
                        registering = false
                        return@execute
                    }
                    registerDescriptor(hid, attempt + 1)
                }
            } else {
                registering = false
                _state.value = State.Error("registerApp() refused the HID descriptor")
            }
        }
    }

    /**
     * Clear a stale/ghost HID connection by fully cycling the registration and
     * reconnecting. Android's HID callback can report CONNECTED long after the
     * host has dropped the link; only a clean re-arm makes reports land again.
     * Called when the TV companion confirms its HID host does not see us.
     */
    fun rearm() {
        if (registering) return
        val host = connectedDevice ?: target ?: return
        target = host
        val hid = proxy
        if (hid == null) {
            // Profile proxy itself died - re-request it; the service callback
            // re-registers the descriptor and connects to `target`.
            Log.i(TAG, "rearm: re-requesting HID profile proxy")
            profileRequested.set(false)
            start()
            return
        }
        executor.execute {
            rearming = true
            Log.i(TAG, "rearm: cycling HID registration for ${host.address}")
            runCatching { if (connectedDevice != null) hid.disconnect(connectedDevice) }
            runCatching { if (registered) hid.unregisterApp() }
            registered = false
            connectedDevice = null
            try { Thread.sleep(300) } catch (_: InterruptedException) {
                rearming = false
                return@execute
            }
            registerDescriptor(hid)
            rearming = false
        }
    }

    /** Connect to the TV. Pairing is still owned by the Bluetooth stack. */
    fun connectHost(host: BluetoothDevice) {
        target = host
        val hid = proxy ?: return
        if (!registered) return
        val ok = runCatching { hid.connect(host) }.getOrDefault(false)
        Log.i(TAG, "connect(${host.address}) -> $ok")
    }

    fun disconnectHost() {
        val device = connectedDevice ?: return
        runCatching { proxy?.disconnect(device) }
        connectedDevice = null
        if (_state.value is State.Connected) _state.value = State.Registered
    }

    @SuppressLint("MissingPermission")
    fun sendReport(reportId: Int, payload: ByteArray): Boolean {
        val hid = proxy ?: return false
        val device = connectedDevice ?: return false
        val ok = runCatching { hid.sendReport(device, reportId, payload) }.getOrDefault(false)
        lastSendFailed = !ok
        return ok
    }

    /**
     * True when the phone says CONNECTED but the host has not proven the link:
     * either a report was rejected outright, or no SET_PROTOCOL arrived in time.
     * Purely phone-side, so it works with no AETHER TV companion installed.
     */
    fun hidLooksStale(now: Long, noProtocolTimeoutMs: Long): Boolean {
        if (_state.value !is State.Connected || connectedAt == 0L) return false
        if (lastSendFailed) return true
        return lastProtocolAt == 0L && now - connectedAt > noProtocolTimeoutMs
    }

    val connectedAddress: String? get() = connectedDevice?.address

    /** Human-readable capability line for the diagnostics screen. */
    fun capabilityReport(): String = buildString {
        append("Classic HID profile: ")
        append(if (isSupported) "available" else "not exposed by this phone")
        append(" | Android ").append(Build.VERSION.RELEASE)
        append(" | report map ").append(HidDescriptors.REPORT_MAP.size).append(" bytes")
    }
}
