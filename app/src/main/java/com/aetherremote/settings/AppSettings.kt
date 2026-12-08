package com.aetherremote.settings

/**
 * Everything the user can change. Nothing here is Bluetooth state: that is
 * derived live and shown separately, so a stale preference can never pretend a
 * TV is connected.
 */
data class AppSettings(
    val savedTvs: List<SavedTvEntry> = emptyList(),
    val autoReconnect: Boolean = true,
    val hapticFeedback: Boolean = true,
    val buttonSound: Boolean = false,
    val darkTheme: Boolean = true,
    val touchpadSensitivity: Float = 1.0f,
    val voicePreferOffline: Boolean = true,
    val voiceAutoSend: Boolean = true,
    val activeTvAddress: String? = null
) {
    val activeTv: SavedTvEntry? get() = savedTvs.firstOrNull { it.address == activeTvAddress }
}

data class SavedTvEntry(
    val address: String,
    val name: String,
    val lastConnectedAt: Long = 0L
)
