package com.recall.app.ask

import com.recall.app.data.*
import com.recall.app.data.local.*
import com.recall.app.ui.navigation.Routes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SearchTokenPattern = Regex("[\\p{L}\\p{N}\\p{M}]+")

/** A lower-cased, accent-folded piece of text with its words, split once and reused for every query term. */
private class SearchText(val text: String) {
    val tokens: List<String> by lazy(LazyThreadSafetyMode.NONE) { SearchTokenPattern.findAll(text).map { it.value }.toList() }
}

data class AskFile(val path: String, val name: String, val mime: String?, val owner: String)
data class AskRecallResult(
    val key: String, val title: String, val detail: String, val category: String,
    val route: String, val lockKeys: Set<String>, val updatedAt: Long,
    val searchable: String, val file: AskFile? = null, val cardId: Long? = null,
    val preview: String? = null, val matchReason: String? = null,
    val actionDate: LocalDate? = null,
)

/** A presentation adapter for RecallSearch. Locked rows are discarded BEFORE matching or snippets. */
object AskRecallSearch {
    private val queryAliases = mapOf(
        "otp" to listOf(
            "one-time password", "one time password", "one-time code", "one time code",
            "verification code", "verification passcode", "security code", "authentication code",
            "authenticator code", "2fa code",
        ),
        "car" to listOf("vehicle", "automobile"),
        "vehicle" to listOf("car", "automobile"),
        "bike" to listOf("motorcycle", "motorbike", "scooter"),
        "tv" to listOf("television"),
        "television" to listOf("tv"),
        "fridge" to listOf("refrigerator"),
        "refrigerator" to listOf("fridge"),
        "ac" to listOf("air conditioner", "air conditioning", "aircon"),
        "phone" to listOf("mobile", "cellphone", "smartphone"),
        "mobile" to listOf("phone", "cellphone", "smartphone"),
        "laptop" to listOf("notebook"),
        "licence" to listOf("license"),
        "license" to listOf("licence"),
        "wifi" to listOf("wi-fi", "wi fi"),
        "insurance" to listOf("policy"),
    )

    private val combiningMarks = Regex("[\\u0300-\\u036F]")

    /** Lower-case and fold Latin accents (cafe = café, istanbul = İstanbul). Marks of other scripts are left alone. */
    private fun normalize(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD).replace(combiningMarks, "")

    fun date(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM yyyy · h:mm a"))

    fun shortDate(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM yyyy"))

    fun documents(builtIn: List<RecallSearchResult>, cards: List<CustomLibraryCardEntity>,
        entries: List<CustomLibraryEntryEntity>, locks: Set<String>,
        smartNotes: List<com.recall.app.data.local.SmartNoteEntity> = emptyList()): List<AskRecallResult> = buildList {
        val zone = ZoneId.systemDefault()
        builtIn.forEach { result ->
            val category = when(result) {
                is RecallSearchResult.MemoryResult -> "Notes"
                is RecallSearchResult.ThingResult -> "Things"
                is RecallSearchResult.ReminderResult -> "Reminders"
                is RecallSearchResult.FileResult -> "Files"
                is RecallSearchResult.KnowledgeResult -> when(result.item.type) {
                    "RECEIPT" -> "Receipts"; "WARRANTY" -> "Warranties"; "SUBSCRIPTION" -> "Subscriptions"
                    "SCREENSHOT" -> "Screenshots"; else -> "Voice"
                }
            }
            val gates = result.lockKeys + "category-$category"
            if (gates.any { it in locks }) return@forEach
            var file: AskFile? = null
            var extra = ""
            var itemActionDate: LocalDate? = null
            val (title, detail, route) = when(result) {
                is RecallSearchResult.ThingResult -> Triple(result.thing.name, result.thing.location, Routes.editThing(result.thing.id))
                is RecallSearchResult.MemoryResult -> {
                    itemActionDate = EchoDetailExtractor.extractDateFromText("${result.memory.title} ${result.memory.note.orEmpty()}")
                    Triple(result.memory.title, result.memory.note.orEmpty(), Routes.editMemory(result.memory.id))
                }
                is RecallSearchResult.ReminderResult -> Triple(result.reminder.title,
                    "${date(result.reminder.scheduledAt)}\n${result.reminder.note.orEmpty()}", Routes.reminderForm(result.reminder.id.toString()))
                is RecallSearchResult.FileResult -> {
                    file = AskFile(result.file.filePath, result.file.displayName, result.file.mimeType, "Files")
                    extra = listOfNotNull(result.file.mimeType, result.snippet).joinToString(" ")
                    val fileRoute = result.file.folderId?.let { Routes.library("Files", "folder-$it") } ?: Routes.library("Files")
                    val detailText = if (!result.snippet.isNullOrBlank()) {
                        "${result.file.mimeType ?: "File"} · Page ${result.matchedPage ?: 1}\n${result.snippet}"
                    } else {
                        "${result.file.displayName} · ${result.file.sizeBytes / 1024} KB"
                    }
                    Triple(result.file.displayName, detailText, fileRoute)
                }
                is RecallSearchResult.KnowledgeResult -> {
                    val item = result.item
                    if (item.type == "SCREENSHOT" && item.expiresAt?.let { it <= System.currentTimeMillis() } == true) return@forEach
                    file = item.filePath?.let { AskFile(it, item.title, item.mimeType, "Knowledge") }
                    extra = item.extractedText.orEmpty() + " " + item.mimeType.orEmpty()
                    val targetMillis = item.renewsAt ?: item.expiresAt?.takeIf { category != "Screenshots" }
                    itemActionDate = targetMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                        ?: EchoDetailExtractor.extractDateFromText("${item.title} ${item.note.orEmpty()} ${item.extractedText.orEmpty()}")
                    val detail = listOfNotNull((if (item.type == "WARRANTY") com.recall.app.data.WarrantyMeta.display(item.note) else item.note)?.takeIf { it.isNotBlank() },
                        item.renewsAt?.let { "Renews ${date(it)}" },
                        item.expiresAt?.takeIf { category == "Warranties" }?.let { "Expires ${date(it)}" },
                        item.amount?.let { "Amount: $it" }).joinToString("\n")
                    Triple(item.title, detail.ifBlank { item.extractedText.orEmpty().take(400) }.ifBlank { "Saved $category" }, Routes.library(category))
                }
            }
            add(AskRecallResult(result.key, title, detail, category, route, gates, result.updatedAt, "$title $detail $extra", file, actionDate = itemActionDate))
        }
        cards.filter { customCardKey(it.id) !in locks }.forEach { card ->
            val gates = setOf(customCardKey(card.id))
            add(AskRecallResult("custom-card-${card.id}", card.name, card.description.orEmpty(), "Library card",
                Routes.customLibrary(card.id), gates, card.createdAt, "${card.name} ${card.description.orEmpty()}", cardId = card.id))
            entries.filter { it.cardId == card.id }.forEach { entry ->
                val detail = entry.note.orEmpty()
                val entryDate = EchoDetailExtractor.extractDateFromText("${entry.title} $detail")
                add(AskRecallResult("custom-entry-${entry.id}", entry.title, detail, card.name, Routes.customLibrary(card.id), gates,
                    entry.updatedAt, "${card.name} ${card.description.orEmpty()} ${entry.title} $detail ${entry.attachmentName.orEmpty()} ${entry.attachmentType.orEmpty()}",
                    entry.attachmentPath?.let { AskFile(it, entry.attachmentName ?: entry.title, entry.attachmentType, "Custom") }, card.id, actionDate = entryDate))
            }
        }
    }.also { docs ->
        if (builtIn.isNotEmpty()) {
            AskRecallIntentRouter.activeDocuments = docs
        }
    }

    fun match(intent: AskRecallIntent.Search, documents: List<AskRecallResult>): List<AskRecallResult> {
        if (intent.terms.isEmpty()) return emptyList()
        val terms = intent.terms.map(::normalize).distinct()
        val phrase = terms.joinToString(" ")
        return documents.asSequence()
            .filter { (intent.category == null || it.category == intent.category) && (intent.cardId == null || it.cardId == intent.cardId) }
            .mapNotNull { document ->
                val title = SearchText(normalize(document.title))
                val detail = SearchText(normalize(document.detail))
                val searchable = SearchText(normalize(document.searchable))
                val titleHits = terms.count { term -> containsQueryTerm(title, term) }
                val detailHits = terms.count { term -> containsQueryTerm(detail, term) }
                val allMatch = terms.all { term -> containsQueryTerm(searchable, term) }
                if (!allMatch) return@mapNotNull null
                val exactTitle = title.text.trim() == phrase
                val fullTitle = titleHits == terms.size
                val score = (if (exactTitle) 100_000 else 0) + titleHits * 1_000 + detailHits * 100
                val matchingLine = document.detail.lineSequence()
                    .map { line -> line to SearchText(normalize(line)) }
                    .map { (line, text) -> line to terms.count { containsQueryTerm(text, it) } }
                    .maxByOrNull { it.second }
                    ?.takeIf { it.second > 0 }
                    ?.first
                val reason = when {
                    exactTitle -> "Exact title match"
                    fullTitle -> "All keywords matched the title"
                    titleHits > 0 -> "Title keyword match"
                    detailHits > 0 -> "Matched saved details"
                    else -> "Matched saved metadata"
                }
                score to document.copy(preview = matchingLine?.take(260), matchReason = reason)
            }
            .sortedWith(compareByDescending<Pair<Int, AskRecallResult>> { it.first }
                .thenByDescending { it.second.updatedAt }
                .thenBy { it.second.title.lowercase(Locale.ROOT) })
            .map { it.second }
            .toList()
    }

    /** Word-aware matching: whole words, word starts, plurals and endings (renewing = renewal), typos and swapped letters. */
    private fun containsTerm(n: SearchText, term: String): Boolean {
        if (term.isEmpty()) return false
        // Emoji, symbols and non-Latin scripts (no reliable word boundaries) keep plain substring matching.
        if (term.none { it.isLetterOrDigit() } || term.any { it.code > 0x024F }) return term in n.text
        if (term.length >= 5 && term in n.text) return true
        val termStem = stem(term)
        for (token in n.tokens) {
            if (token == term) return true
            if (term.length >= 3 && token.startsWith(term)) return true
            if (term.length >= 4 && termStem.length >= 4) {
                val tokenStem = stem(token)
                if (tokenStem.length >= 4 && tokenStem == termStem) return true
            }
            if (term.length >= 5 && (oneEditApart(term, token) || transposed(term, token))) return true
        }
        return false
    }

    /** Expand common wording (security codes, car = vehicle, tv = television). Multi-word aliases are matched as phrases. */
    private fun containsQueryTerm(n: SearchText, term: String): Boolean {
        if (containsTerm(n, term)) return true
        val aliases = queryAliases[term] ?: return false
        return aliases.any { alias -> if (alias.any { !it.isLetterOrDigit() }) alias in n.text else containsTerm(n, alias) }
    }

    /** A very light stemmer: plural "s"/"ies", then one ending (ing, ed, al, ly) when at least four letters remain. */
    private fun stem(word: String): String {
        var w = word
        if (w.length > 4) {
            w = when {
                w.endsWith("ies") -> w.dropLast(3) + "y"
                w.endsWith("sses") -> w.dropLast(2)
                w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
                else -> w
            }
        }
        for (suffix in listOf("ing", "ed", "al", "ly")) {
            if (w.length - suffix.length >= 4 && w.endsWith(suffix)) { w = w.dropLast(suffix.length); break }
        }
        return w
    }

    /** Two neighbouring letters swapped (passprot / passport). */
    private fun transposed(first: String, second: String): Boolean {
        if (first.length != second.length || first == second) return false
        val diff = first.indices.filter { first[it] != second[it] }
        return diff.size == 2 && diff[1] == diff[0] + 1 && first[diff[0]] == second[diff[1]] && first[diff[1]] == second[diff[0]]
    }

    private fun oneEditApart(first: String, second: String): Boolean {
        if (kotlin.math.abs(first.length - second.length) > 1 || first == second) return false
        var left = 0
        var right = 0
        var edits = 0
        while (left < first.length && right < second.length) {
            if (first[left] == second[right]) {
                left++
                right++
            } else {
                if (++edits > 1) return false
                if (first.length > second.length) left++
                else if (second.length > first.length) right++
                else { left++; right++ }
            }
        }
        if (left < first.length || right < second.length) edits++
        return edits == 1
    }

    fun label(category: String) = when (category) { "Notes" -> "Sticky Notes"; "Things" -> "Where I Put It"; "Screenshots" -> "Screen Snap"; else -> category }
    fun normalizedCategory(label: String) = when (label) { "Sticky Notes", "Sticky Note", "Notes" -> "Notes"; "Reminders", "Reminder" -> "Reminders"; "Where I Put It" -> "Things"; "Screen Snap", "Quick Snap", "Snap Text" -> "Screenshots"; else -> label }
    fun categoryRoute(category: String) = when(category) {
        "Sticky Notes", "Sticky Note", "Notes" -> Routes.SAVED_NOTES; "Reminders", "Reminder" -> Routes.REMINDERS
        "Library" -> "home"; "Timeline", "Replay" -> Routes.REPLAY; "Settings" -> Routes.YOU; "Today" -> "home"
        else -> Routes.library(category)
    }
}


