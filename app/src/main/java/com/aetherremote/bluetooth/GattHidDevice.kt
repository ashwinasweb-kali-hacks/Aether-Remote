package com.aetherremote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.IdentityHashMap
import java.util.UUID

/**
 * HID over GATT (HOGP) peripheral built directly on the public GATT server API.
 *
 * This is the fallback for phones whose Bluetooth stack does not expose the
 * classic HID device profile. The phone advertises the standard HID service
 * (0x1812) with a report map; Android TV's HID host accepts it as a BLE
 * keyboard/mouse. No vendor support is required beyond a GATT server, which is
 * a public, documented API since API 21.
 *
 * Honest scope: bonding/encryption is handled by the TV's Bluetooth stack; this
 * class only serves the HID service and pushes input reports.
 */
class GattHidDevice(
    private val context: Context,
    private val adapter: BluetoothAdapter
) {
    companion object {
        private const val TAG = "AetherHidGatt"

        val HID_SERVICE: UUID = uuid(0x1812)
        val HID_INFORMATION: UUID = uuid(0x2A4A)
        val REPORT_MAP: UUID = uuid(0x2A4B)
        val HID_CONTROL_POINT: UUID = uuid(0x2A4C)
        val REPORT: UUID = uuid(0x2A4D)
        val PROTOCOL_MODE: UUID = uuid(0x2A4E)
        val REPORT_REFERENCE: UUID = uuid(0x2908)
        val CCC: UUID = uuid(0x2902)
        val GAP_SERVICE: UUID = uuid(0x1800)
        val DEVICE_NAME: UUID = uuid(0x2A00)
        val APPEARANCE: UUID = uuid(0x2A01)
        val BATTERY_SERVICE: UUID = uuid(0x180F)
        val BATTERY_LEVEL: UUID = uuid(0x2A19)

        val SERVICE_UUID: ParcelUuid = ParcelUuid(HID_SERVICE)

        private fun uuid(short: Int): UUID =
            UUID.fromString(String.format("0000%04X-0000-1000-8000-00805F9B34FB", short))

        const val APPEARANCE_KEYBOARD = 0x03C1
        const val APPEARANCE_MOUSE = 0x03C2

        private const val REPORT_TYPE_INPUT = 1
        private const val REPORT_TYPE_OUTPUT = 2
    }

    sealed interface State {
        data object Idle : State
        data object Advertising : State
        data class Connected(val address: String) : State
        data class Error(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var connected: BluetoothDevice? = null
    private var mtu = 23

    private lateinit var keyboardInput: BluetoothGattCharacteristic
    private lateinit var mouseInput: BluetoothGattCharacteristic
    private lateinit var consumerInput: BluetoothGattCharacteristic
    private lateinit var keyboardOutput: BluetoothGattCharacteristic
    private lateinit var batteryLevel: BluetoothGattCharacteristic

    private val descriptorValues = IdentityHashMap<BluetoothGattDescriptor, ByteArray>()
    private val reportTypes = IdentityHashMap<BluetoothGattCharacteristic, Pair<Int, Int>>()
    private val subscribed = mutableSetOf<UUID>()
    private var ledState: ByteArray = ByteArray(1)

    var isAdvertising: Boolean = false
        private set

    /** GATT server needs the LE advertiser; every BLE phone has it. */
    val isSupported: Boolean
        get() = adapter.bluetoothLeAdvertiser != null

    val connectedAddress: String? get() = connected?.address

    @SuppressLint("MissingPermission")
    fun start() {
        if (server != null) return
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val gattServer = runCatching { manager.openGattServer(context, callback) }.getOrNull()
        if (gattServer == null) {
            _state.value = State.Error("Could not open a GATT server")
            return
        }
        server = gattServer
        runCatching {
            gattServer.addService(buildGapService())
            gattServer.addService(buildHidService())
            gattServer.addService(buildBatteryService())
        }.onFailure {
            Log.e(TAG, "addService failed", it)
            _state.value = State.Error("GATT service registration failed: ${it.message}")
            return
        }
        startAdvertising()
    }

    @SuppressLint("MissingPermission")
    private fun startAdvertising() {
        val le = adapter.bluetoothLeAdvertiser
        if (le == null) {
            _state.value = State.Error("This phone has no BLE advertiser")
            return
        }
        advertiser = le
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .addServiceUuid(SERVICE_UUID)
            .build()

        val scanResponse = AdvertiseData.Builder()
            .addServiceData(SERVICE_UUID, HidDescriptors.HID_INFORMATION.copyOf(2))
            .build()

        runCatching {
            le.startAdvertising(settings, data, scanResponse, advertiseCallback)
        }.onFailure {
            Log.e(TAG, "startAdvertising failed", it)
            _state.value = State.Error("BLE advertising failed: ${it.message}")
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            isAdvertising = true
            _state.value = State.Advertising
            Log.i(TAG, "advertising as BLE HID device")
        }

        override fun onStartFailure(errorCode: Int) {
            isAdvertising = false
            _state.value = State.Error("BLE advertising error $errorCode")
            Log.e(TAG, "advertising failed: $errorCode")
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        runCatching { advertiser?.stopAdvertising(advertiseCallback) }
        isAdvertising = false
        runCatching { server?.clearServices() }
        runCatching { server?.close() }
        server = null
        connected = null
        subscribed.clear()
        _state.value = State.Idle
    }

    private fun buildGapService(): BluetoothGattService {
        val service = BluetoothGattService(GAP_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)

        val name = BluetoothGattCharacteristic(
            DEVICE_NAME,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        ).apply { value = "AETHER REMOTE".toByteArray() }

        val appearance = BluetoothGattCharacteristic(
            APPEARANCE,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        ).apply { value = byteArrayOf(APPEARANCE_KEYBOARD.toByte(), (APPEARANCE_KEYBOARD shr 8).toByte()) }

        service.addCharacteristic(name)
        service.addCharacteristic(appearance)
        return service
    }

    private fun buildBatteryService(): BluetoothGattService {
        val service = BluetoothGattService(BATTERY_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        batteryLevel = BluetoothGattCharacteristic(
            BATTERY_LEVEL,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        ).apply { value = byteArrayOf(100.toByte()) }
        service.addCharacteristic(batteryLevel)
        return service
    }

    private fun buildHidService(): BluetoothGattService {
        val service = BluetoothGattService(HID_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)

        // HID Information (read)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                HID_INFORMATION,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            ).apply { value = HidDescriptors.HID_INFORMATION }
        )

        // Report Map (read, long value -> host uses offset reads)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                REPORT_MAP,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            ).apply { value = HidDescriptors.REPORT_MAP }
        )

        // HID Control Point (write without response)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                HID_CONTROL_POINT,
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )
        )

        // Protocol Mode (read/write): 1 = report protocol
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                PROTOCOL_MODE,
                BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE
            ).apply { value = byteArrayOf(0x01) }
        )

        // Input reports
        keyboardInput = inputReport(HidDescriptors.REPORT_ID_KEYBOARD)
        mouseInput = inputReport(HidDescriptors.REPORT_ID_MOUSE)
        consumerInput = inputReport(HidDescriptors.REPORT_ID_CONSUMER)
        service.addCharacteristic(keyboardInput)
        service.addCharacteristic(mouseInput)
        service.addCharacteristic(consumerInput)

        // Output report: keyboard LEDs
        keyboardOutput = BluetoothGattCharacteristic(
            REPORT,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        keyboardOutput.addDescriptor(reportReference(HidDescriptors.REPORT_ID_KEYBOARD, REPORT_TYPE_OUTPUT))
        reportTypes[keyboardOutput] = HidDescriptors.REPORT_ID_KEYBOARD to REPORT_TYPE_OUTPUT
        service.addCharacteristic(keyboardOutput)

        return service
    }

    private fun inputReport(reportId: Int): BluetoothGattCharacteristic {
        val characteristic = BluetoothGattCharacteristic(
            REPORT,
            BluetoothGattCharacteristic.PROPERTY_READ or
                BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        characteristic.addDescriptor(reportReference(reportId, REPORT_TYPE_INPUT))
        characteristic.addDescriptor(cccDescriptor())
        reportTypes[characteristic] = reportId to REPORT_TYPE_INPUT
        return characteristic
    }

    private fun reportReference(reportId: Int, type: Int): BluetoothGattDescriptor {
        val descriptor = BluetoothGattDescriptor(
            REPORT_REFERENCE,
            BluetoothGattDescriptor.PERMISSION_READ
        )
        val value = HidDescriptors.reportReference(reportId, type)
        descriptor.value = value
        descriptorValues[descriptor] = value
        return descriptor
    }

    private fun cccDescriptor(): BluetoothGattDescriptor {
        val descriptor = BluetoothGattDescriptor(
            CCC,
            BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
        )
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        descriptor.value = value
        descriptorValues[descriptor] = value
        return descriptor
    }

    private val callback = object : BluetoothGattServerCallback() {

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connected = device
                    subscribed.clear()
                    _state.value = State.Connected(device.address)
                    Log.i(TAG, "GATT client connected: ${device.address}")
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connected?.address == device.address) connected = null
                    subscribed.clear()
                    _state.value = if (isAdvertising) State.Advertising else State.Idle
                    Log.i(TAG, "GATT client disconnected: ${device.address}")
                }
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtuIn: Int) {
            mtu = mtuIn
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            val full = when (characteristic.uuid) {
                REPORT_MAP -> HidDescriptors.REPORT_MAP
                HID_INFORMATION -> HidDescriptors.HID_INFORMATION
                DEVICE_NAME -> "AETHER REMOTE".toByteArray()
                APPEARANCE -> byteArrayOf(APPEARANCE_KEYBOARD.toByte(), (APPEARANCE_KEYBOARD shr 8).toByte())
                PROTOCOL_MODE -> byteArrayOf(0x01)
                BATTERY_LEVEL -> characteristic.value ?: byteArrayOf(100)
                REPORT -> characteristic.value ?: ByteArray(8)
                else -> characteristic.value ?: ByteArray(0)
            }
            respondValue(device, requestId, offset, full)
        }

        override fun onDescriptorReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            descriptor: BluetoothGattDescriptor
        ) {
            val value = descriptorValues[descriptor] ?: ByteArray(2)
            respondValue(device, requestId, offset, value)
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            when (characteristic.uuid) {
                HID_CONTROL_POINT -> Unit // Suspend/exit suspend: nothing to do for a remote.
                REPORT -> if (reportTypes[characteristic]?.second == REPORT_TYPE_OUTPUT) {
                    ledState = value ?: ledState
                }
                PROTOCOL_MODE -> Unit
            }
            if (responseNeeded) {
                runCatching {
                    server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
                }
            }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (descriptor.uuid == CCC && value != null) {
                val characteristic = descriptor.characteristic
                val reportId = reportTypes[characteristic]?.first
                val enable = value.any { it != 0.toByte() }
                if (reportId != null) {
                    if (enable) subscribed.add(characteristic.uuid) else subscribed.remove(characteristic.uuid)
                }
            }
            if (responseNeeded) {
                runCatching {
                    server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
                }
            }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            // Nothing to retry: a dropped report is a dropped key press, never a crash.
        }
    }

    private fun respondValue(device: BluetoothDevice, requestId: Int, offset: Int, full: ByteArray) {
        val slice = if (offset >= full.size) {
            ByteArray(0)
        } else {
            val end = minOf(full.size, offset + (mtu - 1).coerceAtLeast(1))
            full.copyOfRange(offset, end)
        }
        runCatching {
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
        }
    }

    /** Push an input report to the connected TV. */
    fun notifyReport(reportId: Int, payload: ByteArray): Boolean {
        val gattServer = server ?: return false
        val device = connected ?: return false
        val characteristic = when (reportId) {
            HidDescriptors.REPORT_ID_KEYBOARD -> keyboardInput
            HidDescriptors.REPORT_ID_MOUSE -> mouseInput
            HidDescriptors.REPORT_ID_CONSUMER -> consumerInput
            else -> return false
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gattServer.notifyCharacteristicChanged(
                    device,
                    characteristic,
                    false,
                    payload
                ) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                gattServer.notifyCharacteristicChanged(device, characteristic, false)
            }
        }.getOrDefault(false)
    }

    fun updateBattery(percent: Int) {
        val value = byteArrayOf(percent.coerceIn(0, 100).toByte())
        batteryLevel.value = value
        val device = connected ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                server?.notifyCharacteristicChanged(device, batteryLevel, false, value)
            } else {
                @Suppress("DEPRECATION")
                server?.notifyCharacteristicChanged(device, batteryLevel, false)
            }
        }
    }

    fun capabilityReport(): String = buildString {
        append("BLE HOGP server: ")
        append(if (isSupported) "advertiser available" else "no BLE advertiser")
        append(" | report map ").append(HidDescriptors.REPORT_MAP.size).append(" bytes")
    }
}
