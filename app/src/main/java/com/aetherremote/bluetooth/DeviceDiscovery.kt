package com.aetherremote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.aetherremote.core.DiscoveredTv
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Classic Bluetooth discovery. No Wi-Fi, no mDNS, no network scan: this is the
 * platform's own inquiry procedure, the same one Android's Bluetooth settings
 * uses.
 */
class DeviceDiscovery(
    private val context: Context,
    private val adapter: BluetoothAdapter
) {
    data class State(
        val scanning: Boolean = false,
        val devices: List<DiscoveredTv> = emptyList(),
        val error: String? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private val found = linkedMapOf<String, DiscoveredTv>()

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = deviceFrom(intent) ?: return
                    val name = runCatching { device.name }.getOrNull()
                    if (name.isNullOrBlank()) return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    found[device.address] = DiscoveredTv(
                        address = device.address,
                        name = name,
                        bonded = device.bondState == BluetoothDevice.BOND_BONDED,
                        rssi = rssi,
                        lastSeenAt = System.currentTimeMillis()
                    )
                    pub()
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _state.value = _state.value.copy(scanning = true, error = null)
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _state.value = _state.value.copy(scanning = false)
                }

                BluetoothDevice.ACTION_NAME_CHANGED -> {
                    val device = deviceFrom(intent) ?: return
                    val name = runCatching { device.name }.getOrNull() ?: return
                    found[device.address] = (found[device.address] ?: DiscoveredTv(
                        device.address, name,
                        device.bondState == BluetoothDevice.BOND_BONDED, null,
                        System.currentTimeMillis()
                    )).copy(name = name)
                    pub()
                }
            }
        }

        @Suppress("DEPRECATION")
        private fun deviceFrom(intent: Intent): BluetoothDevice? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
    }

    private fun pub() {
        val list = found.values.sortedWith(
            compareByDescending<DiscoveredTv> { it.bonded }
                .thenByDescending { looksLikeTv(it.name) }
                .thenByDescending { it.rssi ?: -127 }
        )
        _state.value = _state.value.copy(devices = list)
    }

    /** Android TV / set-top boxes advertise these names far more often than phones do. */
    private fun looksLikeTv(name: String): Boolean {
        val n = name.lowercase()
        return listOf("tv", "mitv", "mi box", "android", "bravia", "shield", "google", "samsung", "lg ")
            .any { n.contains(it) }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!adapter.isEnabled) {
            _state.value = _state.value.copy(error = "Bluetooth is off")
            return
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }

        // Bonded devices are the ones we actually care about; list them first.
        runCatching { adapter.bondedDevices }.getOrDefault(emptySet()).forEach { device ->
            val name = runCatching { device.name }.getOrNull() ?: return@forEach
            found[device.address] = DiscoveredTv(
                address = device.address,
                name = name,
                bonded = true,
                rssi = null,
                lastSeenAt = System.currentTimeMillis()
            )
        }
        pub()

        val started = runCatching { adapter.startDiscovery() }.getOrDefault(false)
        if (!started) {
            _state.value = _state.value.copy(
                scanning = false,
                error = "Discovery could not start (another scan may be running)"
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        runCatching { adapter.cancelDiscovery() }
        runCatching { context.unregisterReceiver(receiver) }
        _state.value = _state.value.copy(scanning = false)
    }

    fun clear() {
        found.clear()
        _state.value = State()
    }
}
