package com.recall.app.data

import java.net.URLDecoder

/** What a scanned QR code turns into: the fields of a new, not yet saved password. Nothing here is stored. */
data class QrPasswordDraft(
    val title: String,
    val username: String = "",
    val password: String = "",
    val website: String = "",
    val note: String = "",
    val section: String = "Uncategorized",
)

/** Reads the text of a QR code and fills in as much of a password card as it can. Pure Kotlin, no Android classes. */
object QrPasswordParser {
    private const val MAX_NOTE = 2000

    fun parse(raw: String): QrPasswordDraft {
        val text = raw.trim()
        return when {
            text.startsWith("WIFI:", ignoreCase = true) -> wifi(text)
            text.startsWith("otpauth://", ignoreCase = true) -> otp(text)
            text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true) -> link(text)
            else -> QrPasswordDraft(title = "Scanned QR code", note = text.take(MAX_NOTE))
        }
    }

    /** `WIFI:T:WPA;S:network;P:password;;`. Values may escape ; , : " and \ with a backslash. */
    private fun wifi(text: String): QrPasswordDraft {
        val fields = splitEscaped(text.substring(5))
        fun field(key: String) = fields.firstOrNull { it.startsWith("$key:", ignoreCase = true) }?.substring(key.length + 1)?.let(::unescape).orEmpty()
        val ssid = field("S")
        val security = field("T").ifBlank { "Wi-Fi" }
        return QrPasswordDraft(
            title = ssid.ifBlank { "Wi-Fi network" },
            password = field("P"),
            note = "Wi-Fi network ($security)",
            section = "Other",
        )
    }

    /** `otpauth://totp/Issuer:account?secret=...&issuer=Issuer`. The full link goes into the note so nothing is lost. */
    private fun otp(text: String): QrPasswordDraft {
        val afterScheme = text.substringAfter("://")
        val path = afterScheme.substringAfter('/', "").substringBefore('?')
        val label = decode(path)
        val query = text.substringAfter('?', "").split('&').filter { it.contains('=') }
            .associate { decode(it.substringBefore('=')).lowercase() to decode(it.substringAfter('=')) }
        val issuer = query["issuer"].orEmpty().ifBlank { label.substringBefore(':', "") }
        val account = label.substringAfter(':', label).trim()
        return QrPasswordDraft(
            title = issuer.ifBlank { account.ifBlank { "Authenticator key" } },
            username = account,
            note = "Two-factor (authenticator) key:\n${text.take(MAX_NOTE)}",
        )
    }

    private fun link(text: String): QrPasswordDraft {
        val host = text.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfterLast('@').substringBefore(':').removePrefix("www.")
        return QrPasswordDraft(title = host.ifBlank { "Website" }, website = text.take(MAX_NOTE))
    }

    private fun splitEscaped(value: String): List<String> {
        val parts = ArrayList<String>()
        val current = StringBuilder()
        var escaped = false
        for (ch in value) {
            when {
                escaped -> { current.append('\\').append(ch); escaped = false }
                ch == '\\' -> escaped = true
                ch == ';' -> { parts.add(current.toString()); current.clear() }
                else -> current.append(ch)
            }
        }
        if (escaped) current.append('\\')
        if (current.isNotEmpty()) parts.add(current.toString())
        return parts.filter { it.isNotEmpty() }
    }

    private fun unescape(value: String): String {
        val out = StringBuilder()
        var escaped = false
        for (ch in value) {
            if (escaped) { out.append(ch); escaped = false }
            else if (ch == '\\') escaped = true
            else out.append(ch)
        }
        return out.toString()
    }

    private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
