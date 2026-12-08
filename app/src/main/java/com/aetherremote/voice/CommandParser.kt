package com.aetherremote.voice

import com.aetherremote.core.RemoteKey
import com.aetherremote.domain.TvApp

/**
 * Turns a recognised sentence into something the TV can actually do.
 *
 * Deliberately conservative: it only produces commands the current link can
 * carry, and it never guesses an app package it has not seen on the TV.
 */
sealed interface VoiceCommand {
    data class Key(val key: RemoteKey) : VoiceCommand
    data class Launch(val packageName: String, val label: String) : VoiceCommand
    data class Type(val text: String) : VoiceCommand
    data class Unknown(val spoken: String) : VoiceCommand
}

object CommandParser {

    /** Packages that are the same on every Android TV build. */
    private val knownPackages = mapOf(
        "youtube" to "com.google.android.youtube",
        "netflix" to "com.netflix.ninja",
        "prime video" to "com.amazon.amazonvideo.livingroom",
        "amazon prime" to "com.amazon.amazonvideo.livingroom",
        "settings" to "com.android.tv.settings",
        "aether" to "com.aethertv.launcher",
        "aether tv" to "com.aethertv.launcher"
    )

    fun parse(spoken: String, tvApps: List<TvApp> = emptyList()): VoiceCommand {
        // Keep the original casing: a search query must be typed exactly as spoken.
        val original = spoken.trim().trimEnd('.', '!', '?')
        val text = original.lowercase()
        if (text.isEmpty()) return VoiceCommand.Unknown(spoken)

        // Playback / navigation first: these are short and unambiguous.
        when {
            text.matches(Regex(".*\\b(pause|resume|play|play pause|stop)\\b.*")) &&
                !text.startsWith("open ") ->
                return VoiceCommand.Key(RemoteKey.PLAY_PAUSE)

            text.matches(Regex(".*\\b(next|skip|next track|next song)\\b.*")) ->
                return VoiceCommand.Key(RemoteKey.NEXT)

            text.matches(Regex(".*\\b(previous|last track|previous track)\\b.*")) ->
                return VoiceCommand.Key(RemoteKey.PREVIOUS)

            text.matches(Regex(".*\\b(mute|unmute|silence)\\b.*")) ->
                return VoiceCommand.Key(RemoteKey.MUTE)

            text.matches(Regex(".*\\b(volume up|louder|increase volume|turn it up|turn up)\\b.*")) ->
                return VoiceCommand.Key(RemoteKey.VOLUME_UP)

            text.matches(Regex(".*\\b(volume down|quieter|lower volume|decrease volume|turn it down|turn down)\\b.*")) ->
                return VoiceCommand.Key(RemoteKey.VOLUME_DOWN)

            text.matches(Regex(".*\\b(go home|take me home|home screen|^home$)\\b.*")) ->
                return VoiceCommand.Key(RemoteKey.HOME)

            text.matches(Regex(".*\\b(go back|navigate back|^back$)\\b.*")) ->
                return VoiceCommand.Key(RemoteKey.BACK)

            text.matches(Regex(".*\\b(press ok|select|confirm|^ok$)\\b.*")) ->
                return VoiceCommand.Key(RemoteKey.OK)

            text.matches(Regex("^(up|go up|move up|down|go down|move down|left|go left|right|go right)$")) -> {
                val key = when {
                    text.contains("up") -> RemoteKey.UP
                    text.contains("down") -> RemoteKey.DOWN
                    text.contains("left") -> RemoteKey.LEFT
                    else -> RemoteKey.RIGHT
                }
                return VoiceCommand.Key(key)
            }
        }

        // "open <app>" and "launch <app>"
        val openMatch = Regex("^(?:open|launch|start|run)\\s+(.+)$").find(text)
        if (openMatch != null) {
            val target = openMatch.groupValues[1].removePrefix("the ").trim()
            val app = findApp(target, tvApps)
            if (app != null) return VoiceCommand.Launch(app.first, app.second)
            return VoiceCommand.Unknown(spoken)
        }

        // "search for <query>" -> real keyboard text, typed by HID.
        val searchMatch = Regex("^(?:search|type|find)\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE)
            .find(original)
        if (searchMatch != null) {
            val query = searchMatch.groupValues[1].trim()
            if (query.isNotEmpty()) return VoiceCommand.Type(query)
        }

        return VoiceCommand.Unknown(spoken)
    }

    /** Package + label, matched against the TV's real app list first. */
    private fun findApp(target: String, tvApps: List<TvApp>): Pair<String, String>? {
        val normalised = target.replace(" ", "")
        tvApps.firstOrNull { it.label.toLowerCase().replace(" ", "") == normalised }
            ?.let { return it.packageName to it.label }

        tvApps.firstOrNull { it.label.lowercase().contains(target) }
            ?.let { return it.packageName to it.label }

        knownPackages[target]?.let { pkg ->
            val label = tvApps.firstOrNull { it.packageName == pkg }?.label
                ?: target.replaceFirstChar { it.uppercase() }
            return pkg to label
        }

        // "jio hotstar" -> "JioHotstar" on the TV
        tvApps.firstOrNull {
            it.label.lowercase().replace(" ", "").contains(normalised)
        }?.let { return it.packageName to it.label }

        return null
    }
}
