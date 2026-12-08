package com.aetherremote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Pairing. The app never implements its own pairing: it asks the Bluetooth stack
 * to bond, the user confirms on the TV, and the stack owns the link keys.
 *
 * Forgetting is asymmetric on Android: a third-party app cannot reliably remove
 * a bond, so we remove our saved record and, when the platform refuses, send the
 * user to the system Bluetooth screen for the last step. That is documented in
 * the UI instead of being silently ignored.
 */
class PairingManager(
    private val context: Context,
    private val adapter: BluetoothAdapter
) {
    data class State(
        val address: String? = null,
        val name: String? = null,
        val bonding: Boolean = false,
        val bonded: Boolean = false,
        val error: String? = null,
        val needsSystemSettings: Boolean = false
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private var receiverRegistered = false

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
            val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            } ?: return
            val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
            val name = runCatching { device.name }.getOrNull() ?: device.address
            when (bondState) {
                BluetoothDevice.BOND_BONDED -> _state.value = State(
                    address = device.address, name = name, bonding = false, bonded = true
                )
                BluetoothDevice.BOND_BONDING -> _state.value = _state.value.copy(
                    address = device.address, name = name, bonding = true
                )
                BluetoothDevice.BOND_NONE -> {
                    val previous = _state.value
                    if (previous.bonding) {
                        _state.value = State(
                            address = device.address,
                            name = name,
                            bonding = false,
                            bonded = false,
                            error = "Pairing was cancelled or refused on the TV"
                        )
                    }
                }
            }
        }
    }

    private fun ensureReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        receiverRegistered = true
    }

    @SuppressLint("MissingPermission")
    fun pair(device: BluetoothDevice) {
        ensureReceiver()
        if (device.bondState == BluetoothDevice.BOND_BONDED) {
            _state.value = State(
                address = device.address,
                name = runCatching { device.name }.getOrNull(),
                bonded = true
            )
            return
        }
        val name = runCatching { device.name }.getOrNull() ?: device.address
        _state.value = State(address = device.address, name = name, bonding = true)
        val started = runCatching { device.createBond() }.getOrDefault(false)
        if (!started) {
            _state.value = State(
                address = device.address,
                name = name,
                error = "The Bluetooth stack refused to start pairing"
            )
        }
    }

    fun unbind() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(receiver) }
        receiverRegistered = false
    }

    /**
     * Best effort bond removal. Returns true when the bond is gone, false when
     * the platform keeps it and the user has to finish in system settings.
     */
    @SuppressLint("MissingPermission")
    fun forget(device: BluetoothDevice): Boolean {
        val removed = runCatching {
            val method = device.javaClass.getMethod("removeBond")
            method.invoke(device) as? Boolean ?: false
        }.getOrDefault(false)
        if (removed) {
            Log.i("AetherPairing", "bond removed for ${device.address}")
            runCatching { device.fetchUuidsWithSdp() }
            return true
        }
        openSystemBluetoothSettings()
        return false
    }

    fun openSystemBluetoothSettings() {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    @SuppressLint("MissingPermission")
    fun isBonded(address: String): Boolean = runCatching {
        adapter.getRemoteDevice(address).bondState == BluetoothDevice.BOND_BONDED
    }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun device(address: String): BluetoothDevice? = runCatching {
        adapter.getRemoteDevice(address)
    }.getOrNull()

    /**
     * Asks the stack for the TV's SDP record so we can tell whether the AETHER TV
     * companion is installed before the user waits for a connection timeout.
     */
    @SuppressLint("MissingPermission")
    fun refreshUuids(device: BluetoothDevice) {
        runCatching { device.fetchUuidsWithSdp() }
    }

    @SuppressLint("MissingPermission")
    fun hasCompanionService(device: BluetoothDevice): Boolean = runCatching {
        device.uuids?.any { it.uuid == CompanionProtocol.SERVICE_UUID } == true
    }.getOrDefault(false)
}
