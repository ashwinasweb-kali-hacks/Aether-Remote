package com.aetherremote.bluetooth

/**
 * HID report descriptors and report payloads.
 *
 * One descriptor is shared by both transports:
 *  - the classic HID device profile sends it in the SDP record (registerApp),
 *  - the GATT HOGP server exposes it through the Report Map characteristic.
 *
 * Layout (report IDs are fixed and referenced by every sender):
 *   1 = keyboard, 8 bytes: modifiers, reserved, 6 key slots
 *   2 = mouse,    4 bytes: buttons, dx, dy, wheel
 *   3 = consumer, 2 bytes: one 16-bit consumer usage
 */
object HidDescriptors {

    const val REPORT_ID_KEYBOARD = 1
    const val REPORT_ID_MOUSE = 2
    const val REPORT_ID_CONSUMER = 3

    const val KEYBOARD_REPORT_SIZE = 8
    const val MOUSE_REPORT_SIZE = 4
    const val CONSUMER_REPORT_SIZE = 2

    // Modifier bits (byte 0 of the keyboard report).
    const val MOD_LEFT_CTRL = 0x01
    const val MOD_LEFT_SHIFT = 0x02
    const val MOD_LEFT_ALT = 0x04
    const val MOD_LEFT_GUI = 0x08
    const val MOD_RIGHT_CTRL = 0x10
    const val MOD_RIGHT_SHIFT = 0x20
    const val MOD_RIGHT_ALT = 0x40
    const val MOD_RIGHT_GUI = 0x80

    /** HID usage page 0x07 usage for "no event". */
    const val KEY_NONE = 0x00

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    /**
     * Keyboard (boot-compatible 6KRO) + relative mouse + 16-bit consumer control
     * in a single descriptor, which is what a "combo" HID device advertises.
     */
    val REPORT_MAP: ByteArray = bytes(
        // ---- Keyboard, report ID 1 ----
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x06,             // Usage (Keyboard)
        0xA1, 0x01,             // Collection (Application)
        0x85, 0x01,             //   Report ID (1)
        0x05, 0x07,             //   Usage Page (Keyboard/Keypad)
        0x19, 0xE0,             //   Usage Minimum (Left Control)
        0x29, 0xE7,             //   Usage Maximum (Right GUI)
        0x15, 0x00,             //   Logical Minimum (0)
        0x25, 0x01,             //   Logical Maximum (1)
        0x75, 0x01,             //   Report Size (1)
        0x95, 0x08,             //   Report Count (8)
        0x81, 0x02,             //   Input (Data, Variable, Absolute)  modifiers
        0x95, 0x01,             //   Report Count (1)
        0x75, 0x08,             //   Report Size (8)
        0x81, 0x01,             //   Input (Constant)                  reserved
        0x95, 0x06,             //   Report Count (6)
        0x75, 0x08,             //   Report Size (8)
        0x15, 0x00,             //   Logical Minimum (0)
        0x26, 0xFF, 0x00,       //   Logical Maximum (255)
        0x05, 0x07,             //   Usage Page (Keyboard/Keypad)
        0x19, 0x00,             //   Usage Minimum (0)
        0x2A, 0xFF, 0x00,       //   Usage Maximum (255)
        0x81, 0x00,             //   Input (Data, Array)               6 keys
        0x05, 0x08,             //   Usage Page (LEDs)
        0x19, 0x01,             //   Usage Minimum (Num Lock)
        0x29, 0x05,             //   Usage Maximum (Kana)
        0x95, 0x05,             //   Report Count (5)
        0x75, 0x01,             //   Report Size (1)
        0x91, 0x02,             //   Output (Data, Variable, Absolute)  LEDs
        0x95, 0x01,             //   Report Count (1)
        0x75, 0x03,             //   Report Size (3)
        0x91, 0x01,             //   Output (Constant)
        0xC0,                   // End Collection

        // ---- Mouse, report ID 2 ----
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x02,             // Usage (Mouse)
        0xA1, 0x01,             // Collection (Application)
        0x85, 0x02,             //   Report ID (2)
        0x09, 0x01,             //   Usage (Pointer)
        0xA1, 0x00,             //   Collection (Physical)
        0x05, 0x09,             //     Usage Page (Buttons)
        0x19, 0x01,             //     Usage Minimum (1)
        0x29, 0x03,             //     Usage Maximum (3)
        0x15, 0x00,             //     Logical Minimum (0)
        0x25, 0x01,             //     Logical Maximum (1)
        0x95, 0x03,             //     Report Count (3)
        0x75, 0x01,             //     Report Size (1)
        0x81, 0x02,             //     Input (Data, Variable, Absolute)
        0x95, 0x01,             //     Report Count (1)
        0x75, 0x05,             //     Report Size (5)
        0x81, 0x01,             //     Input (Constant)                 padding
        0x05, 0x01,             //     Usage Page (Generic Desktop)
        0x09, 0x30,             //     Usage (X)
        0x09, 0x31,             //     Usage (Y)
        0x09, 0x38,             //     Usage (Wheel)
        0x15, 0x81,             //     Logical Minimum (-127)
        0x25, 0x7F,             //     Logical Maximum (127)
        0x75, 0x08,             //     Report Size (8)
        0x95, 0x03,             //     Report Count (3)
        0x81, 0x06,             //     Input (Data, Variable, Relative)
        0xC0,                   //   End Collection
        0xC0,                   // End Collection

        // ---- Consumer control, report ID 3 ----
        0x05, 0x0C,             // Usage Page (Consumer)
        0x09, 0x01,             // Usage (Consumer Control)
        0xA1, 0x01,             // Collection (Application)
        0x85, 0x03,             //   Report ID (3)
        0x15, 0x00,             //   Logical Minimum (0)
        0x26, 0x9C, 0x02,       //   Logical Maximum (668)
        0x19, 0x00,             //   Usage Minimum (0)
        0x2A, 0x9C, 0x02,       //   Usage Maximum (668)
        0x95, 0x01,             //   Report Count (1)
        0x75, 0x10,             //   Report Size (16)
        0x81, 0x00,             //   Input (Data, Array, Absolute)
        0xC0                    // End Collection
    )

    /** HID Information: bcdHID 1.11, country 0, normally-connectable + remote-wake. */
    val HID_INFORMATION: ByteArray = bytes(0x11, 0x01, 0x00, 0x03)

    fun keyboardReport(
        modifiers: Int,
        key1: Int = 0,
        key2: Int = 0,
        key3: Int = 0,
        key4: Int = 0,
        key5: Int = 0,
        key6: Int = 0
    ): ByteArray = bytes(
        modifiers and 0xFF, 0x00,
        key1 and 0xFF, key2 and 0xFF, key3 and 0xFF,
        key4 and 0xFF, key5 and 0xFF, key6 and 0xFF
    )

    fun consumerReport(usage: Int): ByteArray = bytes(usage and 0xFF, (usage shr 8) and 0xFF)

    fun mouseReport(buttons: Int, dx: Int, dy: Int, wheel: Int = 0): ByteArray = bytes(
        buttons and 0x07,
        dx.coerceIn(-127, 127),
        dy.coerceIn(-127, 127),
        wheel.coerceIn(-127, 127)
    )

    /** Report reference descriptor (0x2908): report ID + report type. */
    fun reportReference(reportId: Int, reportType: Int): ByteArray =
        bytes(reportId, reportType)

    /** Non-zero while the link is healthy; used by the UI indicator. */
    fun describe(): String =
        "keyboard=${REPORT_MAP.size}B reports=1/2/3"
}
