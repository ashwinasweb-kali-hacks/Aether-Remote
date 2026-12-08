package com.aetherremote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Keeps the Bluetooth link alive while the app is in the background.
 *
 * Several OEM skins (realme/ColorOS, MIUI, EMUI) freeze an app's binder the
 * moment it leaves the foreground. Android's Bluetooth stack interprets that
 * as the HID app dying and unregisters our virtual keyboard, which is exactly
 * the "remote dies when I leave the app" failure. A started foreground service
 * with a persistent notification marks the process as user-visible, so the OS
 * keeps the HID registration alive.
 */
class RemoteForegroundService : Service() {

    companion object {
        private const val TAG = "AetherFgService"
        private const val CHANNEL_ID = "aether_remote_link"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, RemoteForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, RemoteForegroundService::class.java)) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // The connection itself is application-scoped. A service restart (STICKY)
        // is a good moment to prove the HID link is still really up.
        runCatching {
            (application as AetherRemoteApp).container.connection.onAppForeground()
        }
        // If the OS killed the service, restart it so the notification - and
        // therefore the exemption from background freeze - comes back.
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.remote_service_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.remote_service_text)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_remote)
            .setContentTitle(getString(R.string.remote_service_title))
            .setContentText(getString(R.string.remote_service_text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onDestroy() {
        Log.i(TAG, "foreground service destroyed")
        super.onDestroy()
    }
}
