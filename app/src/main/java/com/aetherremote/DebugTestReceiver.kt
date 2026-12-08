package com.aetherremote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.aetherremote.core.RemoteKey

/**
 * Debug-only harness for verifying real Bluetooth output from the phone.
 *
 * Registered by MainActivity only in debug builds. It is not part of the
 * released APK and cannot be used to control the TV by any other app: the
 * broadcasts are sent with an explicit package name via adb.
 *
 * Examples:
 *   adb shell am broadcast -a com.aetherremote.debug.TEST_KEY \
 *       -n com.aetherremote.debug/.DebugTestReceiver --es key HOME
 *   adb shell am broadcast -a com.aetherremote.debug.TEST_KEY \
 *       -n com.aetherremote.debug/.DebugTestReceiver --es key VOLUME_UP
 */
class DebugTestReceiver(private val viewModel: MainViewModel) : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_KEY -> {
                val name = intent.getStringExtra(EXTRA_KEY).orEmpty()
                val key = runCatching { RemoteKey.valueOf(name) }.getOrNull()
                if (key == null) {
                    Log.w(TAG, "Unknown test key: $name")
                    return
                }
                viewModel.onKey(key)
                Log.i(TAG, "TEST key $key")
            }
            ACTION_TEXT -> {
                val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
                viewModel.typeText(text)
                Log.i(TAG, "TEST text '$text'")
            }
        }
    }

    companion object {
        private const val TAG = "AetherDebugTest"
        const val ACTION_KEY = "com.aetherremote.debug.TEST_KEY"
        const val ACTION_TEXT = "com.aetherremote.debug.TEST_TEXT"
        const val EXTRA_KEY = "key"
        const val EXTRA_TEXT = "text"

        fun register(context: Context, viewModel: MainViewModel): DebugTestReceiver? {
            if (!BuildConfig.DEBUG) return null
            val receiver = DebugTestReceiver(viewModel)
            Log.i(TAG, "register() called, DEBUG=${BuildConfig.DEBUG}")
            val filter = IntentFilter().apply {
                addAction(ACTION_KEY)
                addAction(ACTION_TEXT)
            }
            // Exported on purpose: adb shell (a different UID) must be able to
            // drive the real transport during hardware verification. This class
            // is compiled into the debug variant only and accepts just two
            // actions that mirror buttons already available in the UI.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
            return receiver
        }
    }
}
