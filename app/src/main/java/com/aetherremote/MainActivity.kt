package com.aetherremote

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.aetherremote.ui.AetherRemoteRoot

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var debugReceiver: DebugTestReceiver? = null

    private val bluetoothPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        // Whatever the user decides is honoured: the UI shows exactly which
        // transport is unavailable and why.
        if (granted.values.all { it }) viewModel.onForeground()
    }

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoice()
        } else {
            viewModel.toast("Microphone permission is required for voice control")
        }
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Only affects notification visibility; the link works either way. */ }

    private fun neededBluetoothPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
        } else {
            emptyArray()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            AetherRemoteRoot(
                viewModel = viewModel,
                onRequestMic = {
                    if (ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.startVoice()
                    } else {
                        micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            )
        }
        requestBluetoothPermissions()
        keepLinkAliveInBackground()
        debugReceiver = DebugTestReceiver.register(this, viewModel)
    }

    override fun onDestroy() {
        debugReceiver?.let { runCatching { unregisterReceiver(it) } }
        debugReceiver = null
        super.onDestroy()
    }

    private fun requestBluetoothPermissions() {
        val needed = neededBluetoothPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) bluetoothPermissions.launch(needed.toTypedArray())
    }

    /**
     * Start the persistent foreground service and ask the OS not to freeze us.
     * Without this, leaving the app makes Android unregister our virtual HID
     * keyboard and the remote stops answering until the app is reopened.
     */
    private fun keepLinkAliveInBackground() {
        RemoteForegroundService.start(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val power = getSystemService(PowerManager::class.java)
            val prefs = getSharedPreferences("aether_remote_prefs", MODE_PRIVATE)
            val asked = prefs.getBoolean("asked_battery_optimizations", false)
            if (power != null && !power.isIgnoringBatteryOptimizations(packageName) && !asked) {
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:$packageName")
                        }
                    )
                }
                prefs.edit().putBoolean("asked_battery_optimizations", true).apply()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onForeground()
    }

    override fun onPause() {
        super.onPause()
        viewModel.onBackground()
    }
}
