package com.recall.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import com.recall.app.R

/** One link in "Your Socials". [url] always includes its scheme, e.g. https://instagram.com/name. */
data class SocialLink(val id: Long, val name: String, val url: String) {
    /** The link without https:// and www., for showing in a list. */
    val shortUrl: String get() = url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
    val platform: SocialPlatform get() = SocialPlatforms.of(url)
}

/** How a link looks: [badge] is the short letters on its round tile (empty = a globe), [color] its ARGB colour. */
data class SocialPlatform(val label: String, val badge: String, val color: Long, val iconRes: Int? = null)

object SocialPlatforms {
    private val known = listOf(
        listOf("instagram.com", "instagr.am") to SocialPlatform("Instagram", "Ig", 0xFFEC4899, R.drawable.ic_social_instagram),
        listOf("github.com") to SocialPlatform("GitHub", "Gh", 0xFF1F2937, R.drawable.ic_social_github),
        listOf("linkedin.com", "lnkd.in") to SocialPlatform("LinkedIn", "Li", 0xFF0EA5E9, R.drawable.ic_social_linkedin),
        listOf("youtube.com", "youtu.be") to SocialPlatform("YouTube", "Yt", 0xFFEF4444, R.drawable.ic_social_youtube),
        listOf("x.com", "twitter.com") to SocialPlatform("X", "X", 0xFF111827, R.drawable.ic_social_x),
        listOf("facebook.com", "fb.com", "fb.me") to SocialPlatform("Facebook", "Fb", 0xFF2563EB, R.drawable.ic_social_facebook),
        listOf("t.me", "telegram.me", "telegram.org") to SocialPlatform("Telegram", "Tg", 0xFF38BDF8, R.drawable.ic_social_telegram),
        listOf("wa.me", "whatsapp.com") to SocialPlatform("WhatsApp", "Wa", 0xFF16A34A),
        listOf("discord.gg", "discord.com") to SocialPlatform("Discord", "Di", 0xFF5865F2, R.drawable.ic_social_discord),
        listOf("reddit.com") to SocialPlatform("Reddit", "Rd", 0xFFEA580C),
        listOf("threads.net") to SocialPlatform("Threads", "Th", 0xFF374151),
        listOf("snapchat.com") to SocialPlatform("Snapchat", "Sc", 0xFFCA8A04),
        listOf("spotify.com") to SocialPlatform("Spotify", "Sp", 0xFF15803D),
    )

    fun hostOf(url: String): String =
        runCatching { Uri.parse(url).host.orEmpty().lowercase().removePrefix("www.").removePrefix("m.") }.getOrDefault("")

    fun of(url: String): SocialPlatform {
        val host = hostOf(url)
        known.forEach { (hosts, platform) ->
            if (hosts.any { host == it || host.endsWith(".$it") }) return platform
        }
        return SocialPlatform(host.ifBlank { "Link" }, "", 0xFF10B981)
    }
}

enum class AddLinkResult { Added, Invalid, Duplicate, Full }

/** What pasting text into the add form did: how many links went in, how many lines were skipped, and why the last skip happened. */
data class AddManyResult(val added: Int, val skipped: Int, val lastProblem: AddLinkResult?)

/**
 * The links shown by the "Your Socials" card on Home. Kept in a small preferences file. [enabled] is the switch in
 * Settings > Home Life Feed: with it off the card leaves Home but the links stay saved.
 */
class SocialLinksRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)
    private val _links = MutableStateFlow(load())
    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))

    val links: StateFlow<List<SocialLink>> = _links.asStateFlow()
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        _enabled.value = on
    }

    fun add(name: String, rawUrl: String): AddLinkResult {
        val url = normalize(rawUrl) ?: return AddLinkResult.Invalid
        val current = _links.value
        if (current.size >= MAX_LINKS) return AddLinkResult.Full
        if (current.any { it.url.equals(url, ignoreCase = true) }) return AddLinkResult.Duplicate
        val label = name.trim().ifBlank { SocialPlatforms.of(url).label }
        val next = current + SocialLink(id = (current.maxOfOrNull { it.id } ?: 0L) + 1L, name = label, url = url)
        save(next)
        return AddLinkResult.Added
    }

    /**
     * Adds links from pasted text. Each line may be just a link, or "Name link" (like "GitHub https://github.com/you").
     * With a single line and no name in it, [defaultName] is used as the name.
     */
    fun addFromText(defaultName: String, text: String): AddManyResult {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var added = 0
        var skipped = 0
        var problem: AddLinkResult? = null
        lines.forEach { line ->
            val parsed = parseLine(line)
            val result = if (parsed == null) AddLinkResult.Invalid
            else add(parsed.first.ifBlank { if (lines.size == 1) defaultName else "" }, parsed.second)
            if (result == AddLinkResult.Added) added++ else { skipped++; problem = result }
        }
        return AddManyResult(added, skipped, problem)
    }

    fun remove(id: Long) = save(_links.value.filterNot { it.id == id })

    /** After a backup restore or a data reset replaced the stored values. */
    internal fun reloadAfterRestore() {
        _links.value = load()
        _enabled.value = prefs.getBoolean(KEY_ENABLED, true)
    }

    private fun save(list: List<SocialLink>) {
        val array = JSONArray()
        list.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)) }
        prefs.edit().putString(KEY_LINKS, array.toString()).apply()
        _links.value = list
    }

    private fun load(): List<SocialLink> = runCatching {
        val array = JSONArray(prefs.getString(KEY_LINKS, "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            SocialLink(o.getLong("id"), o.getString("name"), o.getString("url"))
        }
    }.getOrDefault(emptyList())

    companion object {
        const val STORE = "recall_socials"
        const val MAX_LINKS = 12
        private const val KEY_LINKS = "links"
        private const val KEY_ENABLED = "enabled"

        /** Splits "Name link" (or just "link") into its name and link. Null when the line has no usable link. */
        fun parseLine(line: String): Pair<String, String>? {
            val tokens = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return null
            val index = tokens.indexOfFirst { it.contains("://") && normalize(it) != null }
                .takeIf { it >= 0 } ?: tokens.indexOfLast { normalize(it) != null }
            if (index < 0) return null
            val name = tokens.filterIndexed { i, _ -> i != index }.joinToString(" ").trim().trimEnd(':', '-', '\u2013', '\u2014').trim()
            return name to tokens[index]
        }

        /** Adds https:// when missing. Returns null when the text cannot be a web link. */
        fun normalize(raw: String): String? {
            val text = raw.trim()
            if (text.isEmpty() || text.any { it.isWhitespace() }) return null
            val withScheme = if (text.contains("://")) text else "https://$text"
            if (!withScheme.startsWith("http://", true) && !withScheme.startsWith("https://", true)) return null
            val host = runCatching { Uri.parse(withScheme).host }.getOrNull().orEmpty()
            return if (host.contains('.') && !host.startsWith('.') && !host.endsWith('.')) withScheme else null
        }
    }
}

/** The text copied or shared for the whole card: one "Name: link" line per link. */
fun socialLinksAsText(links: List<SocialLink>): String =
    "My socials\n" + links.joinToString("\n") { "${it.name}: ${it.url}" }

/** Puts plain text on the clipboard. Returns false if the clipboard could not be reached. */
fun copyTextToClipboard(context: Context, label: String, text: String): Boolean = runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    true
}.getOrDefault(false)

/** Opens a link in the browser or the matching app. Returns false when nothing can open it. */
fun openSocialLink(context: Context, url: String): Boolean = runCatching {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)
