package com.aetherremote

import com.aetherremote.bluetooth.HidDescriptors
import com.aetherremote.bluetooth.HidKeymap
import com.aetherremote.core.RemoteKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HidTest {

    @Test
    fun `report map starts with keyboard usage page and ends with end collection`() {
        val map = HidDescriptors.REPORT_MAP
        assertTrue(map.size > 100)
        assertEquals(0x05.toByte(), map[0])
        assertEquals(0x01.toByte(), map[1])
        assertEquals(0xC0.toByte(), map[map.lastIndex])
    }

    @Test
    fun `report map declares all three report ids`() {
        val map = HidDescriptors.REPORT_MAP.map { it.toInt() and 0xFF }
        assertTrue(map.windowed(2).any { it == listOf(0x85, 0x01) })
        assertTrue(map.windowed(2).any { it == listOf(0x85, 0x02) })
        assertTrue(map.windowed(2).any { it == listOf(0x85, 0x03) })
    }

    @Test
    fun `keyboard report is eight bytes with modifiers first`() {
        val report = HidDescriptors.keyboardReport(HidDescriptors.MOD_LEFT_SHIFT, 0x04)
        assertEquals(8, report.size)
        assertEquals(0x02.toByte(), report[0])
        assertEquals(0x04.toByte(), report[2])
        assertEquals(0, report[1].toInt())
    }

    @Test
    fun `mouse report clamps deltas to the descriptor range`() {
        val report = HidDescriptors.mouseReport(1, 400, -400, 0)
        assertEquals(4, report.size)
        assertEquals(127.toByte(), report[1])
        assertEquals((-127).toByte(), report[2])
    }

    @Test
    fun `consumer report is little endian`() {
        val report = HidDescriptors.consumerReport(0x0223)
        assertEquals(0x23.toByte(), report[0])
        assertEquals(0x02.toByte(), report[1])
    }

    @Test
    fun `every remote key has a usable hid usage`() {
        RemoteKey.entries.forEach { key ->
            assertTrue(
                "${key.name} needs a keyboard or consumer usage",
                key.keyboardUsage != null || key.consumerUsage != null
            )
        }
    }

    @Test
    fun `media and volume keys use the keyboard page`() {
        assertEquals(0xCD, RemoteKey.PLAY_PAUSE.keyboardUsage)
        assertEquals(0xB6, RemoteKey.PREVIOUS.keyboardUsage)
        assertEquals(0xB5, RemoteKey.NEXT.keyboardUsage)
        assertEquals(0x80, RemoteKey.VOLUME_UP.keyboardUsage)
        assertEquals(0x81, RemoteKey.VOLUME_DOWN.keyboardUsage)
        assertEquals(0x7F, RemoteKey.MUTE.keyboardUsage)
        // Home/Back need consumer page usages: the keyboard page has no such key.
        // Values corrected after measuring real key events on the Mi TV 4A:
        // Consumer 0x0223 -> KEYCODE_HOME, 0x0224 -> KEYCODE_BACK.
        assertNull(RemoteKey.HOME.keyboardUsage)
        assertEquals(0x0223, RemoteKey.HOME.consumerUsage)
        assertEquals(0x0224, RemoteKey.BACK.consumerUsage)
    }

    @Test
    fun `ascii keymap covers a full sentence`() {
        val sentence = "Hello, World! 123 (test) - ok?"
        assertTrue(HidKeymap.canType(sentence))
        assertTrue(HidKeymap.unsupported(sentence).isEmpty())
    }

    @Test
    fun `ascii keymap reports characters it cannot send`() {
        assertFalse(HidKeymap.canType("héllo"))
        assertEquals(listOf('é'), HidKeymap.unsupported("héllo"))
        assertNull(HidKeymap.strokeFor('\u00A9'))
    }

    @Test
    fun `shifted characters set the shift bit`() {
        val upper = HidKeymap.strokeFor('A')!!
        assertEquals(0x04, upper.usage)
        assertTrue(upper.shifted)

        val lower = HidKeymap.strokeFor('a')!!
        assertEquals(0x04, lower.usage)
        assertFalse(lower.shifted)

        val questionMark = HidKeymap.strokeFor('?')
        assertNotNull(questionMark)
        assertTrue(questionMark!!.shifted)
        assertEquals(0x38, questionMark.usage)
    }
}
