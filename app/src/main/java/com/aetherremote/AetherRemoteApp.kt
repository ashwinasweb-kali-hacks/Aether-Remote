package com.aetherremote

import android.app.Application
import com.aetherremote.bluetooth.ConnectionManager
import com.aetherremote.settings.SecureStore
import com.aetherremote.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AetherRemoteApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/**
 * Hand-written dependency container: one connection manager for the process, one
 * settings store, one secure store. No DI framework needed for six screens.
 */
class AppContainer(context: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsRepository(context)
    val secureStore = SecureStore(context)
    val connection = ConnectionManager(context, settings, secureStore, appScope)
}
