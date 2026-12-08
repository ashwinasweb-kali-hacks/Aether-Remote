package com.aetherremote.bluetooth

import java.util.UUID

/**
 * Wire protocol between the phone and the AETHER TV companion app.
 *
 * Transport: Bluetooth Classic RFCOMM (a serial socket over the paired link).
 * No IP, no Wi-Fi, no WebSocket, no server: one bonded peer, one socket.
 *
 * Format: one message per line, `|` separated, percent-escaped values:
 *
 *   v1|HELLO|name=AETHER+REMOTE|ver=1
 *   v1|AUTH|pin=482913
 *   v1|KEY|up
 *   v1|TEXT|hello%7Cworld
 *   v1|APP.LAUNCH|com.google.android.youtube
 *   v1|APPLIST
 *   v1|GESTURE|tap|0.50|0.50
 *   v1|PING|12
 *
 * Replies from the TV:
 *
 *   v1|HELLO|tv=MiTV-AXSO0|cap=keys,apps,text,gesture
 *   v1|AUTH|ok|token=...
 *   v1|AUTH|fail|reason=bad-pin
 *   v1|APPS|com.google.android.youtube=YouTube|com.netflix.ninja=Netflix
 *   v1|ACK|12|ok
 *   v1|STATE|app=com.google.android.youtube
 *   v1|ERROR|msg=unsupported
 *
 * The PIN is required before any command is accepted: Bluetooth pairing proves
 * the link is encrypted, the PIN proves it is *this* TV and *this* phone, and
 * stops a paired-but-untrusted device from driving the TV.
 */
object CompanionProtocol {

    /** Custom service UUID advertised by AETHER TV over SDP. */
    val SERVICE_UUID: UUID = UUID.fromString("A37E0001-4D3C-4B7A-9F2E-AE7E4C0DE001")

    const val VERSION = 1

    sealed interface Msg {
        data class Hello(val name: String) : Msg
        data class Auth(val pin: String) : Msg
        data class Key(val action: String) : Msg
        data class Text(val text: String) : Msg
        data class Launch(val packageName: String) : Msg
        data object AppList : Msg
        data class Gesture(val kind: String, val x: Float, val y: Float) : Msg
        data class Ping(val id: Int) : Msg
        /** Asks the TV whether its HID *host* really sees this phone as a keyboard. */
        data class HidCheck(val id: Int) : Msg

        // --- TV -> phone ---
        data class TvHello(val tvName: String, val capabilities: Set<String>) : Msg
        /**
         * [connected] is authoritative HID-host state; [available] is false when
         * the TV cannot query the host profile at all (old firmware), in which
         * case the phone keeps its optimistic assumption instead of flapping.
         */
        data class HidState(val id: Int, val connected: Boolean, val available: Boolean = true) : Msg
        data class AuthOk(val token: String) : Msg
        data class AuthFail(val reason: String) : Msg
        data class Apps(val apps: List<Pair<String, String>>) : Msg
        data class Ack(val id: Int, val ok: Boolean) : Msg
        data class State(val appPackage: String?) : Msg
        data class ErrorMsg(val message: String) : Msg
        data object Unknown : Msg
    }

    fun encode(msg: Msg): String = when (msg) {
        is Msg.Hello -> listOf("v$VERSION", "HELLO", "name=${escape(msg.name)}", "ver=$VERSION").joinToString("|")
        is Msg.Auth -> listOf("v$VERSION", "AUTH", "pin=${escape(msg.pin)}").joinToString("|")
        is Msg.Key -> listOf("v$VERSION", "KEY", escape(msg.action)).joinToString("|")
        is Msg.Text -> listOf("v$VERSION", "TEXT", escape(msg.text)).joinToString("|")
        is Msg.Launch -> listOf("v$VERSION", "APP.LAUNCH", escape(msg.packageName)).joinToString("|")
        Msg.AppList -> "v$VERSION|APPLIST"
        is Msg.Gesture -> listOf(
            "v$VERSION", "GESTURE", escape(msg.kind),
            String.format("%.3f", msg.x), String.format("%.3f", msg.y)
        ).joinToString("|")
        is Msg.Ping -> "v$VERSION|PING|${msg.id}"
        is Msg.HidCheck -> "v$VERSION|HIDCHECK|${msg.id}"
        is Msg.HidState -> listOf(
            "v$VERSION", "HIDSTATE", "${msg.id}",
            if (msg.connected) "1" else "0",
            if (msg.available) "1" else "0"
        ).joinToString("|")

        is Msg.TvHello -> listOf(
            "v$VERSION", "HELLO", "tv=${escape(msg.tvName)}",
            "cap=${escape(msg.capabilities.joinToString(","))}"
        ).joinToString("|")
        is Msg.AuthOk -> listOf("v$VERSION", "AUTH", "ok", "token=${escape(msg.token)}").joinToString("|")
        is Msg.AuthFail -> listOf("v$VERSION", "AUTH", "fail", "reason=${escape(msg.reason)}").joinToString("|")
        is Msg.Apps -> buildString {
            append("v$VERSION|APPS")
            msg.apps.forEach { (pkg, label) ->
                append('|').append(escape(pkg)).append('=').append(escape(label))
            }
        }
        is Msg.Ack -> "v$VERSION|ACK|${msg.id}|${if (msg.ok) "ok" else "fail"}"
        is Msg.State -> "v$VERSION|STATE" + (msg.appPackage?.let { "|app=${escape(it)}" } ?: "")
        is Msg.ErrorMsg -> listOf("v$VERSION", "ERROR", "msg=${escape(msg.message)}").joinToString("|")
        Msg.Unknown -> "v$VERSION|UNKNOWN"
    }

    /** Returns null for a blank line, [Msg.Unknown] for something we do not understand. */
    fun decode(line: String): Msg? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split('|')
        if (parts.size < 2) return Msg.Unknown
        if (parts[0] != "v$VERSION") return Msg.Unknown

        val type = parts[1]
        val fields = parts.drop(2)
        val kv: Map<String, String> = fields
            .filter { it.contains('=') }
            .associate { it.substringBefore('=') to unescape(it.substringAfter('=')) }

        return when (type) {
            "HELLO" -> Msg.TvHello(
                tvName = kv["tv"] ?: kv["name"] ?: "TV",
                capabilities = (kv["cap"] ?: "").split(',').filter { it.isNotBlank() }.toSet()
            )
            "AUTH" -> when {
                fields.contains("ok") -> Msg.AuthOk(kv["token"] ?: "")
                fields.contains("fail") -> Msg.AuthFail(kv["reason"] ?: "rejected")
                else -> Msg.Unknown
            }
            "APPS" -> Msg.Apps(
                fields.mapNotNull { field ->
                    val eq = field.indexOf('=')
                    if (eq <= 0) null
                    else unescape(field.substring(0, eq)) to unescape(field.substring(eq + 1))
                }
            )
            "ACK" -> Msg.Ack(
                id = fields.firstOrNull()?.toIntOrNull() ?: 0,
                ok = fields.getOrNull(1) == "ok"
            )
            "STATE" -> Msg.State(kv["app"])
            "ERROR" -> Msg.ErrorMsg(kv["msg"] ?: "error")
            "KEY" -> Msg.Key(unescape(fields.firstOrNull() ?: ""))
            "TEXT" -> Msg.Text(unescape(fields.firstOrNull() ?: ""))
            "PING" -> Msg.Ping(fields.firstOrNull()?.toIntOrNull() ?: 0)
            "PONG" -> Msg.Ping(fields.firstOrNull()?.toIntOrNull() ?: 0)
            "HIDCHECK" -> Msg.HidCheck(fields.firstOrNull()?.toIntOrNull() ?: 0)
            "HIDSTATE" -> Msg.HidState(
                id = fields.firstOrNull()?.toIntOrNull() ?: 0,
                connected = fields.getOrNull(1) == "1",
                available = fields.getOrNull(2) != "0"
            )
            else -> Msg.Unknown
        }
    }

    private const val SAFE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789._-"

    fun escape(value: String): String = buildString {
        value.toByteArray(Charsets.UTF_8).forEach { byte ->
            val c = (byte.toInt() and 0xFF).toChar()
            if (c in SAFE) append(c) else append('%').append(String.format("%02X", byte.toInt() and 0xFF))
        }
    }

    fun unescape(value: String): String {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '%' && i + 2 < value.length) {
                val hex = value.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    out.write(hex)
                    i += 3
                    continue
                }
            }
            out.write(c.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }
}
