package com.recall.app.data

import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackReader
import java.net.URI
import java.nio.charset.CodingErrorAction
import java.util.Locale

/** Ephemeral review only. Secret buffers are never part of Compose state or saved-instance state. */
class PasswordImportCandidate(
    val row: Int,
    val title: String,
    val username: String,
    val url: String,
    private val secret: CharArray,
    private val note: CharArray,
    val suggestedCategory: String = "Uncategorized",
) {
    fun entry(section: String = suggestedCategory): PasswordVaultEntry = PasswordVaultEntry(
        id = "", title = title, username = username, password = String(secret),
        note = buildString {
            append(note)
            if (url.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("URL: "); append(url)
            }
        }, section = section, website = url,
    )
    fun clear() { secret.fill('\u0000'); note.fill('\u0000') }
    override fun toString(): String = "PasswordImportCandidate(redacted)"
}

class PasswordImportDocument(val candidates: List<PasswordImportCandidate>, val invalid: Int) {
    fun clear() = candidates.forEach { it.clear() }
    override fun toString(): String = "PasswordImportDocument(redacted)"
}

/** Fixed, non-sensitive errors only; no provider/CSV exception text reaches the UI. */
class PasswordImportException(val displayMessage: String) : Exception(displayMessage)

object PasswordCsvImport {
    const val MAX_BYTES = 10L * 1024 * 1024
    const val MAX_ROWS = 10_000
    const val MAX_FIELD_CHARS = 65_536
    const val MAX_COLUMNS = 16
    private val required = setOf("name", "url", "username", "password")

    fun read(input: InputStream, cancelled: () -> Boolean, categories: List<String> = PasswordVaultRepository.DEFAULT_SECTIONS): PasswordImportDocument {
        val candidates = ArrayList<PasswordImportCandidate>()
        var invalid = 0
        try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            PushbackReader(InputStreamReader(LimitedInput(input), decoder), 1).use { reader ->
                val first = reader.read()
                if (first >= 0 && first != 0xFEFF) reader.unread(first)
                val csv = CsvReader(reader, cancelled)
                val header = csv.record() ?: unsupported()
                val names = try { header.mapIndexed { index, value ->
                    String(value).trim().let { if (index == 0) it.removePrefix("\uFEFF") else it }.lowercase(Locale.ROOT)
                } } finally { header.forEach { it.fill('\u0000') } }
                if (names.any { it.isBlank() } || names.distinct().size != names.size || !names.containsAll(required)) unsupported()
                val columns = names.withIndex().associate { it.value to it.index }
                var row = 0
                while (true) {
                    val fields = csv.record() ?: break
                    try {
                        if (++row > MAX_ROWS) fail("This export has too many rows. The limit is 10,000.")
                        if (fields.all { value -> value.all(Char::isWhitespace) }) continue
                        if (fields.size != names.size) { invalid++; continue }
                        fun value(name: String): CharArray = columns[name]?.let { fields[it] } ?: charArrayOf()
                        val url = String(value("url")).trim()
                        val title = String(value("name")).trim().ifBlank { host(url).orEmpty() }
                        val password = value("password")
                        // Password whitespace is significant. Never trim or normalize secret values.
                        if (title.isBlank() || password.isEmpty() || fields.any { '\u0000' in it }) { invalid++; continue }
                        val username = String(value("username"))
                        candidates.add(PasswordImportCandidate(row, title, username, url,
                            password.copyOf(), value("note").copyOf(), categoryFor(title, url, categories)))
                    } finally { fields.forEach { it.fill('\u0000') } }
                }
            }
            return PasswordImportDocument(candidates, invalid)
        } catch (e: Exception) {
            candidates.forEach { it.clear() }
            throw e
        }
    }

    /** Matching never uses the password. Usernames are case sensitive, except email-shaped values. */
    fun identifiers(title: String, username: String, url: String): Set<Pair<String, String>> {
        val user = username.trim().let { if ('@' in it) it.lowercase(Locale.ROOT) else it }
        return buildSet {
            title.trim().lowercase(Locale.ROOT).takeIf { it.isNotBlank() }?.let { add("service:$it" to user) }
            host(url)?.let { add("host:$it" to user) }
            host(title)?.let { add("host:$it" to user) }
        }
    }

    fun identifiers(entry: PasswordVaultEntry): Set<Pair<String, String>> {
        val urls = entry.note.lineSequence().filter { it.startsWith("URL:", ignoreCase = true) }
            .flatMap { identifiers(entry.title, entry.username, it.substringAfter(':').trim()).asSequence() }.toSet()
        return urls + identifiers(entry.title, entry.username, "")
    }

    fun duplicates(document: PasswordImportDocument, existing: List<PasswordVaultEntry>): Set<Int> {
        val seen = existing.flatMap(::identifiers).toMutableSet()
        return buildSet {
            document.candidates.forEach { row ->
                val keys = identifiers(row.title, row.username, row.url)
                if (keys.any(seen::contains)) add(row.row)
                seen.addAll(keys)
            }
        }
    }

    /** Conservative categorization based only on exported service and URL metadata. */
    fun categoryFor(title: String, url: String, available: List<String> = PasswordVaultRepository.DEFAULT_SECTIONS): String {
        fun existing(name: String) = available.firstOrNull { it.equals(name, ignoreCase = true) }
        val hostname = host(url).orEmpty()
        val searchable = (title + " " + url + " " + hostname).lowercase(Locale.ROOT)
        val tokens = searchable.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()
        fun service(vararg domains: String): Boolean = domains.any { domain ->
            if ('.' !in domain) domain in tokens
            else hostname == domain || hostname.endsWith(".$domain") ||
                domain.substringBefore('.') in tokens
        }

        val identified = when {
            hostname == "x.com" || hostname.endsWith(".x.com") || service("facebook.com", "instagram.com", "twitter.com", "tiktok.com", "reddit.com", "snapchat.com", "threads.net", "discord.com", "telegram.org", "whatsapp.com", "pinterest.com", "linkedin.com") -> "Social Media"
            service("amazon.com", "amazon.in", "flipkart.com", "walmart.com", "ebay.com", "etsy.com", "myntra.com", "target.com", "aliexpress.com", "shopify.com", "swiggy.com", "zomato.com", "blinkit.com", "zepto.com") -> "Shopping"
            service("paypal.com", "venmo.com", "wise.com", "stripe.com", "coinbase.com", "binance.com", "zerodha.com", "groww.in", "hdfcbank.com", "icicibank.com", "chase.com", "bankofamerica.com", "wellsfargo.com", "citi.com", "sbi.co.in", "axisbank.com", "paytm.com", "phonepe.com") -> "Finance"
            service("netflix.com", "spotify.com", "youtube.com", "disneyplus.com", "primevideo.com", "hotstar.com", "hulu.com", "twitch.tv", "crunchyroll.com", "jiosaavn.com", "apple.com", "steamcommunity.com", "epicgames.com", "playstation.com") -> "Entertainment"
            service("microsoft.com", "office.com", "slack.com", "zoom.us", "atlassian.com", "github.com", "gitlab.com", "notion.so", "dropbox.com", "adobe.com", "canva.com", "openai.com", "google.com", "gmail.com", "figma.com", "trello.com", "asana.com") -> "Work"
            hostname.isNotBlank() && (url.startsWith("http://", true) || url.startsWith("https://", true)) -> "Websites"
            else -> null
        }
        return identified?.let { existing(it) ?: it }
            ?: if (hostname.isNotBlank() && (url.startsWith("http://", true) || url.startsWith("https://", true))) existing("Websites") ?: "Websites"
            else "Uncategorized"
    }

    private fun host(value: String): String? = runCatching {
        if (value.isBlank() || value.any(Char::isWhitespace)) return@runCatching null
        val uri = URI(if ("://" in value) value else "https://$value")
        // Web domains and exported Android app facets are metadata only; nothing is opened.
        if (uri.scheme.lowercase(Locale.ROOT) !in setOf("http", "https", "android")) return@runCatching null
        uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')?.takeIf { '.' in it || it == "localhost" }
    }.getOrNull()

    private fun unsupported(): Nothing = fail("This doesn't look like a supported Google Password Manager export.")
    private fun fail(message: String): Nothing = throw PasswordImportException(message)

    private class LimitedInput(input: InputStream) : FilterInputStream(input) {
        private var count = 0L
        private fun account(n: Int) { if (n > 0) { count += n; if (count > MAX_BYTES) fail("This export is too large. The limit is 10 MB.") } }
        override fun read(): Int = `in`.read().also { if (it >= 0) account(1) }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            `in`.read(buffer, offset, length).also(::account)
    }

    /** Strict bounded CSV state machine: quoted commas/newlines, escaped quotes, CRLF and LF. */
    private class CsvReader(private val reader: PushbackReader, private val cancelled: () -> Boolean) {
        private val buffer = CharArray(MAX_FIELD_CHARS)
        fun record(): List<CharArray>? {
            val fields = ArrayList<CharArray>()
            var size = 0
            var quoted = false
            var closed = false
            var started = false
            fun field() {
                if (fields.size >= MAX_COLUMNS) fail("This export has too many columns. The limit is 16.")
                fields.add(buffer.copyOf(size)); buffer.fill('\u0000', 0, size)
                size = 0; closed = false
            }
            fun append(c: Char) {
                if (size >= buffer.size) fail("A field in this export is too long. The limit is 65,536 characters.")
                buffer[size++] = c
            }
            try {
                while (true) {
                    if (cancelled()) throw java.util.concurrent.CancellationException()
                    val code = reader.read()
                    if (code < 0) {
                        if (quoted) fail("This CSV has malformed quoting. Export it again from Google Password Manager.")
                        if (!started) return null
                        field(); return fields
                    }
                    started = true
                    val c = code.toChar()
                    if (quoted) {
                        if (c == '"') {
                            val next = reader.read()
                            if (next == '"'.code) append('"')
                            else { quoted = false; closed = true; if (next >= 0) reader.unread(next) }
                        } else append(c)
                    } else when (c) {
                        ',' -> field()
                        '\r', '\n' -> {
                            if (c == '\r') { val next = reader.read(); if (next >= 0 && next != '\n'.code) reader.unread(next) }
                            field(); return fields
                        }
                        '"' -> {
                            if (size != 0 || closed) fail("This CSV has malformed quoting. Export it again from Google Password Manager.")
                            quoted = true
                        }
                        else -> {
                            if (closed) fail("This CSV has malformed quoting. Export it again from Google Password Manager.")
                            append(c)
                        }
                    }
                }
            } catch (e: Exception) { fields.forEach { it.fill('\u0000') }; throw e }
            finally { buffer.fill('\u0000', 0, size) }
        }
    }
}
