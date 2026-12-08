package com.aetherremote

import com.aetherremote.core.RemoteKey
import com.aetherremote.domain.TvApp
import com.aetherremote.voice.CommandParser
import com.aetherremote.voice.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    private val tvApps = listOf(
        TvApp("com.google.android.youtube", "YouTube"),
        TvApp("com.jiohotstar.tv", "JioHotstar"),
        TvApp("com.netflix.ninja", "Netflix"),
        TvApp("com.aethertv.launcher", "AETHER TV")
    )

    @Test
    fun `volume commands map to real volume keys`() {
        assertEquals(VoiceCommand.Key(RemoteKey.VOLUME_UP), CommandParser.parse("volume up"))
        assertEquals(VoiceCommand.Key(RemoteKey.VOLUME_UP), CommandParser.parse("turn it up"))
        assertEquals(VoiceCommand.Key(RemoteKey.VOLUME_DOWN), CommandParser.parse("decrease volume"))
        assertEquals(VoiceCommand.Key(RemoteKey.MUTE), CommandParser.parse("mute"))
    }

    @Test
    fun `navigation commands`() {
        assertEquals(VoiceCommand.Key(RemoteKey.HOME), CommandParser.parse("go home"))
        assertEquals(VoiceCommand.Key(RemoteKey.BACK), CommandParser.parse("go back"))
        assertEquals(VoiceCommand.Key(RemoteKey.OK), CommandParser.parse("select"))
    }

    @Test
    fun `media transport`() {
        assertEquals(VoiceCommand.Key(RemoteKey.PLAY_PAUSE), CommandParser.parse("pause"))
        assertEquals(VoiceCommand.Key(RemoteKey.PLAY_PAUSE), CommandParser.parse("resume playback"))
        assertEquals(VoiceCommand.Key(RemoteKey.NEXT), CommandParser.parse("next track"))
        assertEquals(VoiceCommand.Key(RemoteKey.PREVIOUS), CommandParser.parse("previous"))
    }

    @Test
    fun `app launch matches the real tv list before the built-in table`() {
        val command = CommandParser.parse("open jio hotstar", tvApps) as VoiceCommand.Launch
        assertEquals("com.jiohotstar.tv", command.packageName)
        assertEquals("JioHotstar", command.label)
    }

    @Test
    fun `known package table covers youtube and netflix`() {
        val youtube = CommandParser.parse("open youtube") as VoiceCommand.Launch
        assertEquals("com.google.android.youtube", youtube.packageName)
        val netflix = CommandParser.parse("launch netflix", tvApps) as VoiceCommand.Launch
        assertEquals("com.netflix.ninja", netflix.packageName)
    }

    @Test
    fun `unknown app is never guessed`() {
        val command = CommandParser.parse("open some random app", tvApps)
        assertTrue(command is VoiceCommand.Unknown)
    }

    @Test
    fun `search phrase becomes real typed text`() {
        val command = CommandParser.parse("search for Wednesday") as VoiceCommand.Type
        assertEquals("Wednesday", command.text)
    }

    @Test
    fun `noise does not produce a command`() {
        assertTrue(CommandParser.parse("what is the weather") is VoiceCommand.Unknown)
        assertTrue(CommandParser.parse("") is VoiceCommand.Unknown)
    }
}
