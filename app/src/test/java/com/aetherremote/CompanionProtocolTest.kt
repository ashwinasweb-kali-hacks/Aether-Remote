package com.aetherremote

import com.aetherremote.bluetooth.CompanionProtocol
import com.aetherremote.bluetooth.CompanionProtocol.Msg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionProtocolTest {

    @Test
    fun `hello round trips with the version prefix`() {
        val encoded = CompanionProtocol.encode(Msg.Hello("AETHER REMOTE"))
        assertTrue(encoded.startsWith("v1|HELLO|"))
        val decoded = CompanionProtocol.decode(encoded) as Msg.TvHello
        assertEquals("AETHER REMOTE", decoded.tvName)
    }

    @Test
    fun `tv hello carries capabilities`() {
        val line = "v1|HELLO|tv=MiTV-AXSO0|cap=keys,apps,text,gesture"
        val decoded = CompanionProtocol.decode(line) as Msg.TvHello
        assertEquals("MiTV-AXSO0", decoded.tvName)
        assertEquals(setOf("keys", "apps", "text", "gesture"), decoded.capabilities)
    }

    @Test
    fun `auth success and failure are distinct`() {
        val ok = CompanionProtocol.decode("v1|AUTH|ok|token=abc123") as Msg.AuthOk
        assertEquals("abc123", ok.token)
        val fail = CompanionProtocol.decode("v1|AUTH|fail|reason=bad-pin") as Msg.AuthFail
        assertEquals("bad-pin", fail.reason)
    }

    @Test
    fun `app list keeps packages and labels`() {
        val line = "v1|APPS|com.google.android.youtube=YouTube|com.netflix.ninja=Netflix"
        val decoded = CompanionProtocol.decode(line) as Msg.Apps
        assertEquals(2, decoded.apps.size)
        assertEquals("com.google.android.youtube" to "YouTube", decoded.apps[0])
        assertEquals("com.netflix.ninja" to "Netflix", decoded.apps[1])
    }

    @Test
    fun `text with separators survives escaping`() {
        val payload = "a|b=c 100% 'quoted'"
        val encoded = CompanionProtocol.encode(Msg.Text(payload))
        assertTrue("separators must be escaped: $encoded", !encoded.substringAfter("TEXT|").contains('|'))
        val decoded = CompanionProtocol.decode("v1|TEXT|" + encoded.substringAfter("TEXT|")) as Msg.Text
        assertEquals(payload, decoded.text)
    }

    @Test
    fun `unicode text survives escaping`() {
        val payload = "नमस्ते TV"
        val encoded = CompanionProtocol.encode(Msg.Text(payload))
        val decoded = CompanionProtocol.decode(encoded) as Msg.Text
        assertEquals(payload, decoded.text)
    }

    @Test
    fun `gesture coordinates are fixed precision`() {
        val encoded = CompanionProtocol.encode(Msg.Gesture("tap", 0.5f, 0.75f))
        assertEquals("v1|GESTURE|tap|0.500|0.750", encoded)
    }

    @Test
    fun `unknown and malformed lines never throw`() {
        assertTrue(CompanionProtocol.decode("v1|WHAT|is=this") is Msg.Unknown)
        assertTrue(CompanionProtocol.decode("garbage") is Msg.Unknown)
        assertTrue(CompanionProtocol.decode("v9|KEY|up") is Msg.Unknown)
        assertEquals(null, CompanionProtocol.decode("   "))
    }

    @Test
    fun `ack parses success and failure`() {
        assertEquals(true, (CompanionProtocol.decode("v1|ACK|7|ok") as Msg.Ack).ok)
        assertEquals(false, (CompanionProtocol.decode("v1|ACK|8|fail") as Msg.Ack).ok)
    }

    @Test
    fun `state reports foreground app`() {
        val decoded = CompanionProtocol.decode("v1|STATE|app=com.google.android.youtube") as Msg.State
        assertEquals("com.google.android.youtube", decoded.appPackage)
    }
}
