package com.aetherremote.core

/**
 * Every button on the remote, described once, in a transport-neutral way.
 *
 * The HID columns are real HID usages (not Android key codes):
 *  - [keyboardUsage] is a Usage ID from HID Usage Page 0x07 (Keyboard/Keypad).
 *  - [consumerUsage] is a Usage ID from Usage Page 0x0C (Consumer Control).
 *
 * Nothing is "simulated": each value below was chosen because Android's HID
 * input stack maps it to the key code in [androidKeyCode]. The Consumer-page
 * HOME/BACK usages were corrected after measuring real key events on the
 * Mi TV 4A - the values in the generic HID spec table are off by one here.
 */
enum class RemoteKey(
    val label: String,
    val shortLabel: String,
    val keyboardUsage: Int?,
    val consumerUsage: Int? = null,
    val androidKeyCode: Int,
    val companionAction: String?
) {
    UP("Up", "▲", 0x52, androidKeyCode = 19, companionAction = "up"),
    DOWN("Down", "▼", 0x51, androidKeyCode = 20, companionAction = "down"),
    LEFT("Left", "◀", 0x50, androidKeyCode = 21, companionAction = "left"),
    RIGHT("Right", "▶", 0x4F, androidKeyCode = 22, companionAction = "right"),
    OK("OK", "OK", 0x28, androidKeyCode = 23, companionAction = "ok"),
    // Android maps Consumer-page 0x0223 to KEYCODE_HOME and 0x0224 to
    // KEYCODE_BACK (verified on the Mi TV 4A with a live HID link).
    BACK("Back", "BACK", null, consumerUsage = 0x0224, androidKeyCode = 4, companionAction = "back"),
    HOME("Home", "HOME", null, consumerUsage = 0x0223, androidKeyCode = 3, companionAction = "home"),
    MENU("Menu", "MENU", 0x65, androidKeyCode = 82, companionAction = "menu"),

    VOLUME_UP("Volume up", "VOL+", 0x80, androidKeyCode = 24, companionAction = "volume_up"),
    VOLUME_DOWN("Volume down", "VOL-", 0x81, androidKeyCode = 25, companionAction = "volume_down"),
    MUTE("Mute", "MUTE", 0x7F, androidKeyCode = 164, companionAction = "mute"),

    PLAY_PAUSE("Play/Pause", "⏯", 0xCD, androidKeyCode = 85, companionAction = "play_pause"),
    PREVIOUS("Previous", "⏮", 0xB6, androidKeyCode = 88, companionAction = "previous"),
    NEXT("Next", "⏭", 0xB5, androidKeyCode = 87, companionAction = "next");

    val isMediaKey: Boolean
        get() = this == PLAY_PAUSE || this == PREVIOUS || this == NEXT

    val isVolumeKey: Boolean
        get() = this == VOLUME_UP || this == VOLUME_DOWN || this == MUTE
}

/**
 * How the link to the TV currently works. Reported in the UI exactly as it is,
 * never upgraded to "all good" when something is missing.
 */
enum class TransportMode {
    /** No Bluetooth link at all. */
    OFFLINE,

    /** Classic HID device profile: the TV sees a Bluetooth keyboard. */
    HID_CLASSIC,

    /** Our own HOGP GATT server: the TV sees a BLE keyboard/mouse. */
    HID_GATT,

    /** Bluetooth Classic RFCOMM to the AETHER TV companion app. */
    COMPANION,

    /** HID + companion together: keys, text, apps and TV status. */
    HID_AND_COMPANION;

    val isHid: Boolean
        get() = this == HID_CLASSIC || this == HID_GATT || this == HID_AND_COMPANION

    val hasCompanion: Boolean
        get() = this == COMPANION || this == HID_AND_COMPANION
}

/** A TV the user has paired with (or is about to). */
data class SavedTv(
    val address: String,
    val name: String,
    val bondState: Int,
    val lastConnectedAt: Long = 0L,
    val supportsCompanion: Boolean = false,
    val supportsHid: Boolean = false
) {
    val isBonded: Boolean get() = bondState == android.bluetooth.BluetoothDevice.BOND_BONDED
}

/** Bluetooth discovery result, kept separate from UI so it stays testable. */
data class DiscoveredTv(
    val address: String,
    val name: String,
    val bonded: Boolean,
    val rssi: Int?,
    val lastSeenAt: Long
)
