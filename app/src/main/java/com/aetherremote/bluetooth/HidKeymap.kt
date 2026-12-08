package com.aetherremote.bluetooth

/**
 * ASCII -> HID usage mapping (US layout).
 *
 * The TV applies its own keyboard layout, so this is the US layout by design.
 * Anything outside printable ASCII (emoji, Indic scripts, ...) returns null and
 * the caller says so instead of typing garbage.
 */
object HidKeymap {

    const val KEY_ENTER = 0x28
    const val KEY_ESCAPE = 0x29
    const val KEY_BACKSPACE = 0x2A
    const val KEY_TAB = 0x2B
    const val KEY_SPACE = 0x2C

    data class Stroke(val usage: Int, val shifted: Boolean)

    private val map: Map<Char, Stroke> = buildMap {
        // Letters
        for (c in 'a'..'z') put(c, Stroke(0x04 + (c - 'a'), false))
        for (c in 'A'..'Z') put(c, Stroke(0x04 + (c - 'A'), true))

        // Digits
        put('1', Stroke(0x1E, false)); put('!', Stroke(0x1E, true))
        put('2', Stroke(0x1F, false)); put('@', Stroke(0x1F, true))
        put('3', Stroke(0x20, false)); put('#', Stroke(0x20, true))
        put('4', Stroke(0x21, false)); put('$', Stroke(0x21, true))
        put('5', Stroke(0x22, false)); put('%', Stroke(0x22, true))
        put('6', Stroke(0x23, false)); put('^', Stroke(0x23, true))
        put('7', Stroke(0x24, false)); put('&', Stroke(0x24, true))
        put('8', Stroke(0x25, false)); put('*', Stroke(0x25, true))
        put('9', Stroke(0x26, false)); put('(', Stroke(0x26, true))
        put('0', Stroke(0x27, false)); put(')', Stroke(0x27, true))

        // Punctuation
        put('-', Stroke(0x2D, false)); put('_', Stroke(0x2D, true))
        put('=', Stroke(0x2E, false)); put('+', Stroke(0x2E, true))
        put('[', Stroke(0x2F, false)); put('{', Stroke(0x2F, true))
        put(']', Stroke(0x30, false)); put('}', Stroke(0x30, true))
        put('\\', Stroke(0x31, false)); put('|', Stroke(0x31, true))
        put(';', Stroke(0x33, false)); put(':', Stroke(0x33, true))
        put('\'', Stroke(0x34, false)); put('"', Stroke(0x34, true))
        put('`', Stroke(0x35, false)); put('~', Stroke(0x35, true))
        put(',', Stroke(0x36, false)); put('<', Stroke(0x36, true))
        put('.', Stroke(0x37, false)); put('>', Stroke(0x37, true))
        put('/', Stroke(0x38, false)); put('?', Stroke(0x38, true))

        put(' ', Stroke(KEY_SPACE, false))
        put('\n', Stroke(KEY_ENTER, false))
        put('\b', Stroke(KEY_BACKSPACE, false))
        put('\t', Stroke(KEY_TAB, false))
    }

    fun strokeFor(char: Char): Stroke? = map[char]

    /** True when every character can be typed over HID as-is. */
    fun canType(text: String): Boolean = text.all { map.containsKey(it) }

    /** Characters the phone cannot send over a US HID keyboard. */
    fun unsupported(text: String): List<Char> =
        text.filterNot { map.containsKey(it) }.toList().distinct()
}
