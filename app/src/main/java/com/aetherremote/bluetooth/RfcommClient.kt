package com.aetherremote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Bluetooth Classic RFCOMM client for the AETHER TV companion app.
 *
 * One bonded peer, one serial socket, newline-delimited messages. Used for what
 * HID provably cannot do: launching an app, reading which app is in front, and
 * typing through AETHER TV's own input method when the TV's text field is not
 * HID-friendly.
 */
class RfcommClient(
    private val adapter: BluetoothAdapter,
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "AetherRfcomm"
        private const val CONNECT_TIMEOUT_MS = 8_000L
    }

    sealed interface State {
        data object Idle : State
        data object Connecting : State
        data class AwaitingPin(val tvName: String) : State
        data class Connected(val tvName: String) : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private val _messages = MutableSharedFlow<CompanionProtocol.Msg>(extraBufferCapacity = 64)
    val messages: SharedFlow<CompanionProtocol.Msg> = _messages

    private var socket: BluetoothSocket? = null
    private var writer: BufferedWriter? = null
    private var readJob: Job? = null
    private val writeLock = Any()

    @Volatile private var closedByUser = false

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        if (_state.value is State.Connected || _state.value is State.Connecting) return
        closedByUser = false
        _state.value = State.Connecting

        readJob?.cancel()
        readJob = scope.launch(Dispatchers.IO) {
            runCatching { adapter.cancelDiscovery() }

            val btSocket = openSocket(device)
            if (btSocket == null) {
                _state.value = State.Failed("RFCOMM socket could not be opened")
                return@launch
            }

            try {
                btSocket.connect()
            } catch (e: IOException) {
                Log.w(TAG, "connect failed: ${e.message}")
                runCatching { btSocket.close() }
                _state.value = State.Failed("TV did not accept the companion link")
                return@launch
            }

            socket = btSocket
            val out = runCatching {
                BufferedWriter(OutputStreamWriter(btSocket.outputStream, Charsets.UTF_8))
            }.getOrNull()
            val input = runCatching {
                BufferedReader(InputStreamReader(btSocket.inputStream, Charsets.UTF_8))
            }.getOrNull()

            if (out == null || input == null) {
                runCatching { btSocket.close() }
                _state.value = State.Failed("Companion stream unavailable")
                return@launch
            }

            writer = out
            _state.value = State.Connected(device.name ?: device.address)
            send(CompanionProtocol.Msg.Hello("AETHER REMOTE"))

            try {
                while (true) {
                    val line = input.readLine() ?: break
                    val msg = CompanionProtocol.decode(line) ?: continue
                    _messages.tryEmit(msg)
                }
                if (!closedByUser) _state.value = State.Failed("TV closed the link")
            } catch (e: IOException) {
                if (!closedByUser) {
                    Log.i(TAG, "link dropped: ${e.message}")
                    _state.value = State.Failed("Companion link dropped")
                }
            } finally {
                writer = null
                runCatching { socket?.close() }
                socket = null
                if (closedByUser) _state.value = State.Idle
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun openSocket(device: BluetoothDevice): BluetoothSocket? {
        val candidates = listOf<() -> BluetoothSocket>(
            { device.createRfcommSocketToServiceRecord(CompanionProtocol.SERVICE_UUID) },
            { device.createInsecureRfcommSocketToServiceRecord(CompanionProtocol.SERVICE_UUID) }
        )
        for (factory in candidates) {
            val socket = runCatching { factory() }.getOrNull() ?: continue
            // A blocking connect() with no SDP answer would hang forever; the
            // caller closes the socket on a watchdog if needed.
            return socket
        }
        return null
    }

    fun send(msg: CompanionProtocol.Msg): Boolean {
        val out = writer ?: return false
        val line = CompanionProtocol.encode(msg)
        return synchronized(writeLock) {
            runCatching {
                out.write(line)
                out.write("\n")
                out.flush()
                true
            }.getOrDefault(false)
        }
    }

    fun disconnect() {
        closedByUser = true
        writer = null
        runCatching { socket?.close() }
        socket = null
        readJob?.cancel()
        readJob = null
        _state.value = State.Idle
    }

    val isConnected: Boolean get() = _state.value is State.Connected
}
