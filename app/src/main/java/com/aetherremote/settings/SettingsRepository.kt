package com.aetherremote.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "aether_remote_settings")

/**
 * Preferences + the list of saved TVs. The saved-TV list is deliberately kept in
 * DataStore (non-secret), while the companion PIN is kept in [SecureStore].
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val savedTvs = stringPreferencesKey("saved_tvs")
        val activeTv = stringPreferencesKey("active_tv")
        val autoReconnect = booleanPreferencesKey("auto_reconnect")
        val haptics = booleanPreferencesKey("haptics")
        val sound = booleanPreferencesKey("sound")
        val darkTheme = booleanPreferencesKey("dark_theme")
        val touchpad = floatPreferencesKey("touchpad_sensitivity")
        val voiceOffline = booleanPreferencesKey("voice_offline")
        val voiceAutoSend = booleanPreferencesKey("voice_auto_send")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            savedTvs = decodeTvs(prefs[Keys.savedTvs]),
            autoReconnect = prefs[Keys.autoReconnect] ?: true,
            hapticFeedback = prefs[Keys.haptics] ?: true,
            buttonSound = prefs[Keys.sound] ?: false,
            darkTheme = prefs[Keys.darkTheme] ?: true,
            touchpadSensitivity = prefs[Keys.touchpad] ?: 1.0f,
            voicePreferOffline = prefs[Keys.voiceOffline] ?: true,
            voiceAutoSend = prefs[Keys.voiceAutoSend] ?: true,
            activeTvAddress = prefs[Keys.activeTv]
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun saveTv(entry: SavedTvEntry) {
        context.dataStore.edit { prefs ->
            val existing = decodeTvs(prefs[Keys.savedTvs]).filterNot { it.address == entry.address }
            val updated = (listOf(entry) + existing).sortedByDescending { it.lastConnectedAt }
            prefs[Keys.savedTvs] = encodeTvs(updated)
            prefs[Keys.activeTv] = entry.address
        }
    }

    suspend fun removeTv(address: String) {
        context.dataStore.edit { prefs ->
            val remaining = decodeTvs(prefs[Keys.savedTvs]).filterNot { it.address == address }
            prefs[Keys.savedTvs] = encodeTvs(remaining)
            if (prefs[Keys.activeTv] == address) {
                val next = remaining.firstOrNull()?.address
                if (next == null) prefs.remove(Keys.activeTv) else prefs[Keys.activeTv] = next
            }
        }
    }

    suspend fun setActiveTv(address: String?) {
        context.dataStore.edit { prefs ->
            if (address == null) prefs.remove(Keys.activeTv) else prefs[Keys.activeTv] = address
        }
    }

    suspend fun touchTv(address: String) {
        context.dataStore.edit { prefs ->
            val list = decodeTvs(prefs[Keys.savedTvs]).map {
                if (it.address == address) it.copy(lastConnectedAt = System.currentTimeMillis()) else it
            }
            prefs[Keys.savedTvs] = encodeTvs(list)
            prefs[Keys.activeTv] = address
        }
    }

    suspend fun setAutoReconnect(value: Boolean) = put(Keys.autoReconnect, value)
    suspend fun setHaptics(value: Boolean) = put(Keys.haptics, value)
    suspend fun setSound(value: Boolean) = put(Keys.sound, value)
    suspend fun setDarkTheme(value: Boolean) = put(Keys.darkTheme, value)
    suspend fun setTouchpadSensitivity(value: Float) = put(Keys.touchpad, value)
    suspend fun setVoiceOffline(value: Boolean) = put(Keys.voiceOffline, value)
    suspend fun setVoiceAutoSend(value: Boolean) = put(Keys.voiceAutoSend, value)

    private suspend fun <T> put(key: androidx.datastore.preferences.core.Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }

    // address|name|lastConnectedAt, records separated by '\n'. Names cannot
    // contain '|' because Bluetooth names are normalised before saving.
    private fun encodeTvs(list: List<SavedTvEntry>): String = list.joinToString("\n") {
        "${it.address}|${it.name.replace('|', ' ')}|${it.lastConnectedAt}"
    }

    private fun decodeTvs(raw: String?): List<SavedTvEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n').mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 2) return@mapNotNull null
            SavedTvEntry(
                address = parts[0],
                name = parts[1],
                lastConnectedAt = parts.getOrNull(2)?.toLongOrNull() ?: 0L
            )
        }
    }
}
