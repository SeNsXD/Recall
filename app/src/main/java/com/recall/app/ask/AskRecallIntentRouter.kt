package com.recall.app.ask

import com.recall.app.data.local.CustomLibraryCardEntity
import com.recall.app.reminders.ParsedReminder
import com.recall.app.reminders.ReminderParser
import com.recall.app.things.ParsedStoredItem
import com.recall.app.things.WhereIPutItParser
import java.time.Clock
import java.util.Locale

enum class ItemActionKind { Delete, Edit }

enum class InAppSettingKind(val label: String, val description: String) {
    QuickAccess("Echo Quick Access / Quick Island", "Floating edge tab / Quick Island for system-wide shortcuts"),
    FloatingBubble("Floating Bubble", "Floating shortcut bubble on screen"),
    ClearChatOnClose("Clear Chat on Close", "Start a fresh Echo conversation on every app launch"),
    DarkTheme("Dark Theme", "App dark theme appearance"),
    Biometrics("Biometric Lock", "Require fingerprint or device credential to unlock Recall"),
}

enum class InAppUtilityKind(val label: String, val description: String) {
    ScanDocument("Document Scanner", "Scan pages, auto-crop, apply filters, and export PDF"),
    EmptyBin("Empty Bin", "Permanently delete all items currently in the Bin"),
    CreateBackup("Backup Data", "Export or sync your Recall data and attachments"),
    OpenVault("Password Vault", "View and manage your stored credentials"),
}

enum class FollowUpKind {
    AttachToLastNote,
    PinLastItem,
    UnpinLastItem,
    LockLastItem,
    DeleteLastItem,
    AppendToLastNote,
    OpenSearchResult,
    RescheduleLastReminder,
    SnoozeLastReminder,
}

sealed interface AskRecallIntent {
    data class Search(val terms: List<String>, val category: String? = null, val cardId: Long? = null) : AskRecallIntent
    data class OpenCategory(val category: String) : AskRecallIntent
    data class OpenCustomCard(val id: Long) : AskRecallIntent
    data class OpenResult(val key: String) : AskRecallIntent
    data object ListActiveReminders : AskRecallIntent
    /** A question answered from the person's own saved items (renewals, spending, counts). */
    data class Insight(val query: InsightQuery) : AskRecallIntent
    /** Cancel, snooze or move an existing reminder. Always confirmed before anything changes. */
    data class ReminderAction(val request: ReminderActionRequest) : AskRecallIntent
    /** Safely delete (move to Bin) or edit a saved item from chat or short-term session context. */
    data class ItemAction(
        val kind: ItemActionKind,
        val query: String? = null,
        val category: String? = null,
        val resultIndex: Int? = null,
    ) : AskRecallIntent
    data class CreateReminder(val input: String, val parsed: ParsedReminder) : AskRecallIntent
    data class SaveLocation(val input: String, val parsed: ParsedStoredItem) : AskRecallIntent
    data class SaveText(val text: String, val category: String, val customId: Long? = null) : AskRecallIntent
    data class RememberPreference(val text: String) : AskRecallIntent
    data object ListEchoMemories : AskRecallIntent
    data class ForgetEchoMemory(val query: String?) : AskRecallIntent
    data object ClearEchoMemories : AskRecallIntent
    data class Conversation(val response: String) : AskRecallIntent
    data object Attachment : AskRecallIntent
    data object ExtractImageText : AskRecallIntent
    data class SaveAttachment(val destination: AttachmentDestination?, val description: String) : AskRecallIntent
    data object Password : AskRecallIntent
    data class InAppSetting(val kind: InAppSettingKind, val targetState: Boolean? = null) : AskRecallIntent
    data class InAppUtility(val kind: InAppUtilityKind) : AskRecallIntent
    data class FollowUp(val kind: FollowUpKind, val text: String? = null) : AskRecallIntent
    data class MathResult(val expression: String, val result: String) : AskRecallIntent
    data class FileQuestion(val field: String, val fileHint: String? = null, val rawQuestion: String) : AskRecallIntent
    data class CreateWarranty(val prefill: com.recall.app.data.WarrantyMeta.Prefill, val receiptHint: String? = null) : AskRecallIntent
    data class CreateSubscription(val candidate: com.recall.app.data.SubscriptionCandidate) : AskRecallIntent
    data class BulkAction(val kind: BulkActionKind, val summary: String) : AskRecallIntent
    data class LinkQuery(val query: String, val targetType: com.recall.app.data.local.LinkedRecordType? = null, val targetName: String? = null) : AskRecallIntent
    data class ShareItem(val query: String) : AskRecallIntent
    data class Unknown(val prompt: String, val chips: List<EchoQuickChip> = emptyList()) : AskRecallIntent
}

data class AttachmentContext(val name: String, val mime: String?, val recognizedText: String = "")
data class AttachmentDestination(val label: String, val customId: Long? = null)

/** Local intent recognition only. Date/time and location extraction remain in the shared parsers. */
object AskRecallIntentRouter {
    private fun re(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private fun namePattern(name: String) = name.trim().split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
    private val categories = linkedMapOf(
        "Things" to "where\\s+i\\s+put\\s+it|things|locations",
        "Receipts" to "receipts?|invoices?|bills?",
        "Warranties" to "warrant(?:y|ies)|coverage|guarantees?",
        "Subscriptions" to "subscriptions?|renewals?|memberships?",
        "Screenshots" to "screenshots?|snap ?text",
        "Files" to "files?|pdfs?|documents?",
        "Reminders" to "reminders?|alarms?|alerts?",
        "Notes" to "notes?|memories|ideas?|save something",
    )

    /** The name Echo greets the person with; set from Settings. Blank means no name. */
    @Volatile var greetingName: String = ""

    private val greetingPhrases = setOf(
        "hi", "hello", "hey", "hi recall", "hello recall", "hi echo", "hello echo", "hey echo",
        "good morning", "good afternoon", "good evening", "morning", "afternoon", "evening", "yo", "howdy",
        "namaste", "namaste echo", "namaste recall", "namaskar", "namaskar echo",
    )
    private val thanksPhrases = setOf(
        "thanks", "thank you", "thanks recall", "thank you recall", "thanks echo", "thank you echo",
        "thx", "ty", "appreciate it", "much appreciated", "thanks a lot", "thank you so much", "thanks so much",
    )
    private val goodbyePhrases = setOf("good night", "goodnight", "bye", "goodbye", "see you", "see ya", "talk later")
    private val capabilityPhrases = setOf(
        "what can you do", "what do you do", "help", "help me", "how does this work", "who are you", "what are you",
    )
    private val smallTalkPhrases = setOf(
        "how are you", "how are you doing", "how's it going", "hows it going", "what's up", "whats up",
        "kaise ho", "kaise ho echo", "kya haal hai", "kya haal hai echo",
    )

    /** Optional unlocked Library documents so off-topic fallback never replaces a search that would return results. */
    @Volatile var activeDocuments: List<AskRecallResult> = emptyList()

    fun route(
        raw: String,
        cards: List<CustomLibraryCardEntity>,
        clock: Clock = Clock.systemDefaultZone(),
        attachment: AttachmentContext? = null,
        documents: List<AskRecallResult> = emptyList(),
    ): AskRecallIntent {
        val sanitized = if (raw.length > 1000) raw.replace(Regex("\\s+"), " ") else raw
        val exactIntent = routeExact(sanitized, cards, clock, attachment, documents)
        if (attachment != null) return exactIntent

        val isUnmatched = exactIntent is AskRecallIntent.Unknown ||
            (exactIntent is AskRecallIntent.Search && exactIntent.category == null && isLikelyMisspelledCommand(sanitized)) ||
            (exactIntent is AskRecallIntent.CreateReminder && exactIntent.parsed.date == null && isLikelyMisspelledCommand(sanitized))

        if (isUnmatched) {
            val corrected = EchoTypoTolerance.correct(sanitized)
            if (corrected != sanitized) {
                val secondPass = routeExact(corrected, cards, clock, attachment, documents)
                // Safety: Never let fuzzy matching trigger a destructive, bulk or share action on its own
                if (secondPass is AskRecallIntent.BulkAction ||
                    secondPass is AskRecallIntent.ShareItem ||
                    (secondPass is AskRecallIntent.ItemAction && secondPass.kind == ItemActionKind.Delete)) {
                    return AskRecallIntent.Unknown("Did you mean: “$corrected”? Please confirm.")
                }
                if (secondPass !is AskRecallIntent.Unknown) {
                    return secondPass
                }
            }
        }
        return exactIntent
    }

    private fun isLikelyMisspelledCommand(text: String): Boolean {
        val lower = text.lowercase(Locale.ROOT)
        return lower.contains("remnd") || lower.contains("reseipt") || lower.contains("receit") ||
            lower.contains("subscrption") || lower.contains("subcription") || lower.contains("waranty") ||
            lower.contains("pakcing") || lower.contains("tomorow") || lower.contains("expriy") ||
            lower.contains("serach") || lower.contains("yesturday")
    }

    private fun routeExact(
        raw: String,
        cards: List<CustomLibraryCardEntity>,
        clock: Clock = Clock.systemDefaultZone(),
        attachment: AttachmentContext? = null,
        documents: List<AskRecallResult> = emptyList(),
    ): AskRecallIntent {
        val input = raw.trim()
        if (attachment != null) {
            if (re("\\b(passwords?|passcodes?|logins?|credentials?|vault)\\b").containsMatchIn(input)) return AskRecallIntent.Password
            if (isTextExtractionRequest(input)) {
                return if (attachment.mime?.startsWith("image/") != true)
                    AskRecallIntent.Unknown("Text extraction supports image files. Choose or attach an image to continue.")
                else AskRecallIntent.ExtractImageText
            }
            if (isNoteFollowUpAttachment(input)) {
                return AskRecallIntent.FollowUp(FollowUpKind.AttachToLastNote)
            }
            return attachmentIntent(input, cards, attachment)
        }
        // Conversation classification precedes search and produces no action card.
        val conversational = re("\\s+").replace(input.lowercase(Locale.ROOT).trim(), " ").trimEnd('.', '!', '?')
        if (conversational in greetingPhrases)
            return AskRecallIntent.Conversation(EchoReplies.greeting(greetingName, clock))
        if (conversational in thanksPhrases || isThanksSentence(conversational))
            return AskRecallIntent.Conversation(EchoReplies.thanks())
        if (conversational in goodbyePhrases)
            return AskRecallIntent.Conversation("Good night! I’ll be here whenever you need me.")
        if (conversational in capabilityPhrases)
            return AskRecallIntent.Conversation(EchoReplies.capabilities())
        if (conversational in smallTalkPhrases)
            return AskRecallIntent.Conversation("Doing great and ready to help! Want to find something, add a note, or set a reminder?")
        matchConversational(conversational, clock)?.let { return it }
        if (input.isBlank()) return AskRecallIntent.Unknown("What would you like to find or remember?")
        val memoryInput = input.trim().trimEnd('.', '!', '?')
        if (listMemoryRequest.matches(memoryInput)) return AskRecallIntent.ListEchoMemories
        if (clearMemoryRequest.matches(memoryInput)) return AskRecallIntent.ClearEchoMemories
        forgetMemoryRequest.matchEntire(memoryInput)?.let {
            return AskRecallIntent.ForgetEchoMemory(it.groupValues[1].takeIf(String::isNotBlank))
        }
        forgetPreferenceRequest.matchEntire(memoryInput)?.let { return AskRecallIntent.ForgetEchoMemory(it.groupValues[1].trim()) }
        val explicitMemory = rememberThatRequest.matchEntire(memoryInput)?.groupValues?.get(1)
            ?: rememberPreferenceRequest.matchEntire(memoryInput)?.groupValues?.get(1)
        if (explicitMemory != null && !re("^(?:where\\s+I\\s+(?:put|kept|left|stored)|I\\s+(?:put|kept|left|stored))\\b").containsMatchIn(explicitMemory))
            return AskRecallIntent.RememberPreference(explicitMemory.trim().trimEnd('.', '!', '?'))
        if (re("\\b(passwords?|passcodes?|logins?|credentials?|vault)\\b").containsMatchIn(input) &&
            !re("^(?:did\\s+i\\s+(?:write|jot|note|save|store)(?:\\s+down)?|do\\s+i\\s+have|have\\s+i\\s+(?:saved|written|jotted|noted|stored)(?:\\s+down)?)\\b").containsMatchIn(input)
        ) return AskRecallIntent.Password
        if (isTextExtractionRequest(input)) return AskRecallIntent.ExtractImageText
        val normalizedInput = re("\\s+").replace(input.lowercase(Locale.ROOT), " ").trim().trimEnd('.', '!', '?')
        if (reminderListRequest.matches(normalizedInput)) return AskRecallIntent.ListActiveReminders
        AskRecallReminderActions.parse(normalizedInput, clock)?.let { request ->
            return request.problem?.let { AskRecallIntent.Unknown(it) } ?: AskRecallIntent.ReminderAction(request)
        }
        AskRecallInsights.parse(normalizedInput)?.let { return AskRecallIntent.Insight(it) }
        EchoInAppActions.parseCreateWarranty(normalizedInput)?.let { return it }
        EchoInAppActions.parseCreateSubscription(normalizedInput)?.let { return it }
        EchoInAppActions.parseBulkAction(normalizedInput)?.let { return it }
        EchoInAppActions.parseLinkQuery(normalizedInput)?.let { return it }
        EchoInAppActions.parseShareItem(normalizedInput)?.let { return it }
        parseInAppUtility(normalizedInput)?.let { return it }
        parseInAppSetting(normalizedInput)?.let { return it }
        parseFollowUpAction(input)?.let { return it }
        EchoMathCalculator.evaluate(input)?.let { math ->
            return AskRecallIntent.MathResult(math.expression, math.result)
        }
        if (re("^(?:please\\s+)?(?:open|show|view|see|go\\s+to|take\\s+me\\s+to)(?:\\s+my)?\\s+(?:library|replay|timeline|settings|home|today)[.!?]*$").matches(input)) {
            val category = when {
                re("library").containsMatchIn(input) -> "Library"
                re("replay|timeline").containsMatchIn(input) -> "Timeline"
                re("settings").containsMatchIn(input) -> "Settings"
                else -> "Today"
            }
            return AskRecallIntent.OpenCategory(category)
        }
        openBuiltInCategoryRequest.matchEntire(normalizedInput)?.let { match ->
            val token = match.groupValues[1]
            val targetCategory = categories.entries.firstOrNull { re("^(?:${it.value})$").matches(token) }?.key
            if (targetCategory == "Reminders") return AskRecallIntent.ListActiveReminders
            if (targetCategory != null) return AskRecallIntent.OpenCategory(targetCategory)
        }
        val locationStatement = !nonLocationSavePattern.containsMatchIn(input) && (
            re("^(?:I\\s+)?(?:kept|put|left|stored|placed)\\b").containsMatchIn(input) ||
                imperativeLocation.matches(input.trim().trimEnd('.', '!', '?'))
            )
        if (!locationStatement) {
            normalizeReminderSentence(input)?.let { sentence ->
                return AskRecallIntent.CreateReminder(sentence, ReminderParser.parse(sentence, clock))
            }
        }
        // Explicit quick-note and item creation phrasings before generic destination resolution
        if (emptyNoteRequest.matches(normalizedInput)) {
            return AskRecallIntent.SaveText("", "Notes")
        }
        val cleanLower = input.lowercase(Locale.ROOT)
        if (input.length <= 1000 && (cleanLower.endsWith("note") || cleanLower.endsWith("notes") || cleanLower.endsWith("sticky"))) {
            trailingStickyNote.matchEntire(input)?.let { match ->
                val noteBody = match.groupValues[1].trim().trimEnd('-', '–', '—', ':', ',', ' ')
                if (noteBody.isNotBlank()) return AskRecallIntent.SaveText(noteBody, "Notes")
            }
        }
        if (input.length <= 1000 && (cleanLower.startsWith("save") || cleanLower.startsWith("add") || cleanLower.startsWith("put") || cleanLower.startsWith("keep") || cleanLower.startsWith("store") || cleanLower.startsWith("jot") || cleanLower.startsWith("write") || cleanLower.startsWith("please"))) {
            leadingStickyNote.matchEntire(input)?.let { match ->
                val noteBody = match.groupValues[1].trim().trimStart(':', '-', '–', '—', ' ')
                if (noteBody.isNotBlank()) return AskRecallIntent.SaveText(noteBody, "Notes")
            }
        }
        explicitNoteRequest.matchEntire(input)?.let { match ->
            return AskRecallIntent.SaveText(match.groupValues[1].trim(), "Notes")
        }
        explicitKnowledgeSaveRequest.matchEntire(input)?.let { match ->
            val kindWord = match.groupValues[1].lowercase(Locale.ROOT)
            val category = when {
                kindWord.startsWith("receipt") || kindWord.startsWith("invoice") || kindWord.startsWith("bill") -> "Receipts"
                kindWord.startsWith("warrant") || kindWord.startsWith("guarantee") -> "Warranties"
                else -> "Subscriptions"
            }
            return AskRecallIntent.SaveText(match.groupValues[2].trim(), category)
        }
        // Resolve a named destination before generic note and file recognition.
        val explicit = destinations(input, cards)
        val actionInput = explicit.filter { it.customId != null }.fold(input) { text, destination ->
            re(namePattern(destination.label)).replace(text, " ")
        }
        val saveAction = re("\\b(?:save|add|put|keep|store|remember|create|make|write|log|record|track)\\b")
            .containsMatchIn(re("\\bwhere\\s+i\\s+put\\s+it\\b").replace(actionInput, " "))
        if (!nonLocationSavePattern.containsMatchIn(input) && re("^I\\s+(?:kept|put|left|stored|placed)\\b").containsMatchIn(input) && explicit.none { it.customId != null })
            return AskRecallIntent.SaveLocation(input, WhereIPutItParser.parse(input, clock))
        if (explicit.none { it.customId != null }) {
            hinglishLocation(input)?.let { sentence ->
                return AskRecallIntent.SaveLocation(sentence, WhereIPutItParser.parse(sentence, clock))
            }
        }
        // "put my passport in the safe" / "keep my keys in the drawer and remind me tomorrow to check them"
        if (explicit.isEmpty() && !nonLocationSavePattern.containsMatchIn(input)) {
            imperativeLocation.matchEntire(input.trim().trimEnd('.', '!', '?'))?.let { m ->
                val verb = when (m.groupValues[1].lowercase(Locale.ROOT)) {
                    "place" -> "placed"; "keep" -> "kept"; "store" -> "stored"; "leave" -> "left"; else -> "put"
                }
                val sentence = "I $verb ${m.groupValues[2]}"
                return AskRecallIntent.SaveLocation(sentence, WhereIPutItParser.parse(sentence, clock))
            }
        }
        if (saveAction && explicit.size > 1) return AskRecallIntent.Unknown("Which Library card should I use? Name one destination.")
        if (saveAction && explicit.size == 1) {
            val destination = explicit.single()
            var body = input
            val pattern = if (destination.customId != null) namePattern(destination.label) else categories[destination.label].orEmpty()
            body = re("\\b(?:(?:to|in|into|as|under)\\s+(?:my\\s+|the\\s+|a\\s+|an\\s+)?)?(?:$pattern)\\b").replace(body, " ")
            body = re("\\b(?:save|add|put|keep|store|remember|create|make|write|log|record|track)\\b").replace(body, " ")
                .replace(re("^(?:a|an|my|new|quick)\\s+"), "")
                .replace(re("\\b(?:to|in|into|for|as)\\s*$"), "").trim(' ', ':', '.', ',', '-')
            if (destination.label == "Things" && destination.customId == null) {
                val sentence = "I put $body"
                return AskRecallIntent.SaveLocation(sentence, WhereIPutItParser.parse(sentence, clock))
            }
            val attachmentWords = re("\\b(?:this|file|image|photo|pdf|attachment|document|screenshot)\\b")
            if (destination.label in listOf("Files", "Screenshots") || (body.isBlank() && destination.label != "Notes") || attachmentWords.containsMatchIn(body))
                return AskRecallIntent.SaveAttachment(destination, "Choose an attachment for ${destination.label}")
            return AskRecallIntent.SaveText(body, destination.label, destination.customId)
        }
        if (isUnrecognizedCardSaveAttempt(input))
            return AskRecallIntent.Unknown("I couldn't identify that Library card. Name an existing destination or open Library to create one.")
        if (!saveAction && explicit.size == 1 && explicit.single().customId != null) {
            val destination = explicit.single()
            val terms = words(re(namePattern(destination.label)).replace(input, " "))
            return if (terms.isEmpty()) AskRecallIntent.OpenCustomCard(destination.customId!!)
            else AskRecallIntent.Search(terms, cardId = destination.customId)
        }
        val isQuestionOrInquiryForLocation = re(
            "^(?:what|where|when|who|which|why|how|is|are|was|were|do|does|did|can|could|will|would|should|have|has|tell\\s+me|let\\s+me\\s+know|inform\\s+me|show\\s+me|i\\s+(?:need|want)\\s+to\\s+know|i\\s+wanna\\s+know|i\\s+need\\s+you\\s+to|check)\\b|\\b(?:what|which|how\\s+(?:many|much|busy|long|far|often|old))\\b"
        )
        val hasPutVerbLocation = re("^(?:I\\s+)?(?:kept|put|left|stored|placed)\\b").containsMatchIn(input)
        val hasItemIsLocation = re("^(?:(?:my|the|our)\\s+)?[\\p{L}\\p{N}]+(?:\\s+[\\p{L}\\p{N}]+){0,2}\\s+(?:is|are)\\s+(?:in|inside|on|under|at)\\s+(?:my|the|our|a|an)\\s+[\\p{L}\\p{N}]").containsMatchIn(input)
        if (!nonLocationSavePattern.containsMatchIn(input) &&
            !isQuestionOrInquiryForLocation.containsMatchIn(input) &&
            (hasPutVerbLocation || hasItemIsLocation)
        ) {
            val parsedDirect = WhereIPutItParser.parse(input, clock)
            val parsedLoc = if (parsedDirect.item != null && parsedDirect.location != null) parsedDirect else WhereIPutItParser.parse("my $input", clock)
            if (re("^I\\s+").containsMatchIn(input) || (parsedLoc.item != null && parsedLoc.location != null)) {
                return AskRecallIntent.SaveLocation(input, parsedLoc)
            }
        }
        normalizeReminderSentence(input)?.let { sentence ->
            return AskRecallIntent.CreateReminder(sentence, ReminderParser.parse(sentence, clock))
        }
        if (re("^(?:save|attach|import|add|upload|drop)\\s+(?:this\\s+|a\\s+|an\\s+|my\\s+)?(?:file|image|photo|pdf|attachment|screenshot)\\b").containsMatchIn(input)) return AskRecallIntent.Attachment
        re("^(?:save|remember|note)(?:\\s+that|\\s+this)?\\s*[: ]\\s*(.+)$").matchEntire(input)?.let {
            return AskRecallIntent.SaveText(it.groupValues[1].trim(), "Notes")
        }
        for (card in cards.sortedByDescending { it.name.length }) {
            val name = Regex.escape(card.name)
            if (re("^(?:open|show|view|see)(?:\\s+my)?\\s+$name(?:\\s+(?:card|stuff))?[.!?]*$").matches(input)) return AskRecallIntent.OpenCustomCard(card.id)
            re("^search\\s+$name\\s+for\\s+(.+)$").matchEntire(input)?.let {
                return AskRecallIntent.Search(words(it.groupValues[1]), cardId = card.id)
            }
        }
        // Check for item delete / edit requests before generic search
        parseItemAction(input)?.let { return it }
        parseFileQuestion(input)?.let { return it }

        val questionInput = reminderQuestionLead.replace(input, "")
        val locationQuestion = re("^where\\s+(?:did\\s+I\\s+(?:put|keep|leave|store)|I\\s+(?:put|kept|left|stored)|is|are)\\b").containsMatchIn(questionInput)
        if (locationQuestion) {
            val locationTerms = words(questionInput)
            if (locationTerms.isEmpty())
                return AskRecallIntent.Unknown("What are you looking for? Try “where is my passport”.")
            return AskRecallIntent.Search(locationTerms, "Things")
        }
        val category = categories.entries.firstOrNull { re("\\b(?:${it.value})\\b").containsMatchIn(input) }?.key
        val terms = words(input, category?.let(categories::get))
        if (category != null && terms.isEmpty()) {
            return if (category == "Reminders") AskRecallIntent.ListActiveReminders else AskRecallIntent.OpenCategory(category)
        }
        if (normalizedInput.length <= 300 && offTopicKeywordTrigger.containsMatchIn(normalizedInput)) {
            val hasSearchLeadOrRecallItem = searchVerbLead.containsMatchIn(normalizedInput) ||
                category != null ||
                recallItemMention.containsMatchIn(normalizedInput)
            if (!hasSearchLeadOrRecallItem && unsupportedGeneralQuestion.containsMatchIn(normalizedInput)) {
                val effectiveDocs = if (documents.isNotEmpty()) documents else activeDocuments
                if (effectiveDocs.isNotEmpty() && terms.isNotEmpty()) {
                    val directSearch = AskRecallIntent.Search(terms, category)
                    if (AskRecallSearch.match(directSearch, effectiveDocs).isNotEmpty()) return directSearch
                    val coreTerms = terms.filter { it !in offTopicLeadWords }
                    if (coreTerms.isNotEmpty()) {
                        val coreSearch = AskRecallIntent.Search(coreTerms, category)
                        if (AskRecallSearch.match(coreSearch, effectiveDocs).isNotEmpty()) return coreSearch
                    }
                }
                return AskRecallIntent.Unknown(EchoReplies.politeFallback(input), EchoReplies.fallbackChipsFor(input))
            }
        }
        if (terms.isEmpty()) return AskRecallIntent.Unknown(EchoReplies.politeFallback(input), EchoReplies.fallbackChipsFor(input))
        return AskRecallIntent.Search(terms, category)
    }

    /**
     * Recognizes natural reminder phrasings ("remind me", "don't let me forget", "alert me", "ping me",
     * "notify me", "set a reminder", "wake me up") and normalizes them for [ReminderParser].
     */
    internal fun normalizeReminderSentence(input: String): String? {
        hinglishReminder(input)?.let { return it }
        val trimmed = input.trim().replace(politeLeadIn, "").replace(shorthandRemind, "remind me")
        val negated = re("\\b(?:don'?t|do\\s+not|never|no\\s+need\\s+to)\\s+(?:ever\\s+)?remind\\s+me\\b").containsMatchIn(trimmed)
        if (negated) return null
        if (reminderQuestionLead.containsMatchIn(trimmed)) return null
        if (re("\\bremind\\s+me\\b").containsMatchIn(trimmed)) return trimmed
        dontLetMeForgetPrefix.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1).trim()
            return if (rest.isBlank()) "Remind me" else "Remind me to $rest"
        }
        alertMePrefix.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1).trim()
            if (rest.isBlank()) return "Remind me"
            val startsWithPrep = re("^(?:to|about|at|on|in|tomorrow|today|tonight|next|every)\\b").containsMatchIn(rest)
            val cleaned = rest.replace(re("^about\\s+"), "to ")
            return if (startsWithPrep) "Remind me $cleaned" else "Remind me to $cleaned"
        }
        wakeMePrefix.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1).trim()
            return if (rest.isBlank()) "Remind me to Wake up" else "Remind me to Wake up $rest"
        }
        setReminderPrefix.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1).trim()
            if (rest.isBlank()) return "Remind me"
            val cleaned = rest.replace(re("^for\\s+me\\s+(?:for\\s+)?"), "")
                .replace(re("^(?:for|about|that)\\s+"), "to ")
            val startsWithPrep = re("^(?:to|at|on|in|tomorrow|today|tonight|next|every)\\b").containsMatchIn(cleaned)
            return if (startsWithPrep) "Remind me $cleaned" else "Remind me to $cleaned"
        }
        return null
    }

    private val shorthandRemind = re("\\b(?:rmnd|rmd|remnd|rmndr|remindr|remnder|remimd)\\s+me\\b")
    private val imperativeLocation = re("^(?:please\\s+)?(put|place|keep|store|leave)\\s+((?:my|the|our)\\s+.+?\\s+(?:in|inside|on|under|at|behind|near|beside|into)\\s+.+)$")
    private val thanksWord = Regex("(?:^|\\s)(?:thanks|thank you|thank u|thanku|thx|ty|cheers|appreciate it|much appreciated|shukriya|shukria|dhanyavad|dhanyavaad|dhanyawad)(?:\\s|$)")
    private val thanksRequestCue = re(
        "\\b(?:remind|find|search|save|add|open|show|delete|remove|set|create|where|what|when|how|why|which|" +
            "note|edit|change|move|cancel|snooze|list|(?:need|want|would\\s+like)(?!\\s+to\\s+thank\\b)|place|put|stop|block|freeze|hold|" +
            "transfer|pay|send|share|call|book|order|track|check|tell|give|make|turn|switch|play|schedule|" +
            "update|modify|clear|forget|backup|scan|unlock|lock|pin|unpin|link|can\\s+you|could\\s+you|would\\s+you|will\\s+you)\\b"
    )
    private val reminderQuestionLead = re("^(?:(?:please|pls|plz|hey|echo|can\\s+you|could\\s+you|will\\s+you)\\s+)*remind\\s+me\\s+(?=(?:where|who|which|whether|what\\s+(?:i|my|did|do|does|is|was|are)|when\\s+(?:i|my|did|do|does|is|was|are)|how\\s+(?:much|many|do|did|long))\\b)")
    private val hinglishLocationPattern = re("^(?:maine|mene|main\\s+ne)\\s+(?:apni\\s+|apna\\s+|apne\\s+|meri\\s+|mera\\s+|mere\\s+)?(.+?)(?:\\s+ke)?\\s+(par|pe|mein|me|andar|upar|neeche|paas)\\s+(?:rakh|chhod|chod|daal|dal)\\w*(?:\\s+\\w+)*$")
    private val hinglishTrigger = re("\\b(?:reminder|yaad)\\b")
    private val hinglishCue = re("\\b(?:mujhe|mera|meri|baje|yaad\\s*(?:dil\\w*|rakh\\w*|kar\\w*)|ke\\s+liye|(?:ka|ki|ko)\\s+reminder|reminder\\s+(?:do|dena|lagao|laga|set|karo|kar))\\b")

    private val conversationalNounSearchGuard = re(
        "\\b(?:cards?|receipts?|invoices?|bills?|warrant(?:y|ies)|subscriptions?|notes?|screenshots?|(?:(?<!on\\s)files?)|pdfs?|documents?|passport|charger|keys|wallet|kitty|letters?|emails?|gifts?|badges?|tags?|tickets?|lists?|passwords?|vault|reminders?|alarms?)\\b"
    )
    private val tolerantGreetingPattern = re(
        "^(?:well\\s+)?(?:hi|hello|hey|howdy|yo|hola|good\\s+(?:morning|afternoon|evening)|morning|afternoon|evening)" +
            "(?:\\s+there)?(?:\\s+(?:echo|recall|ai))?" +
            "(?:[\\s,!.]*(?:good\\s+(?:morning|afternoon|evening)|how(?:'s|\\s+is|\\s+are)\\s+(?:your\\s+day|you(?:\\s+doing|\\s+today)?|it\\s+going|things|everything)(?:\\s+today)?|what(?:'s|\\s+is)\\s+(?:up|new)))?$" +
            "|^it(?:'s|\\s+is)\\s+(?:good|great|nice)\\s+to\\s+see\\s+you$"
    )
    private val tolerantSmallTalkPattern = re(
        "^(?:(?:can|could|would|will)\\s+you\\s+|(?:i\\s+(?:want|need|would\\s+like)|i'd\\s+like)\\s+to\\s+)?(?:please\\s+)?" +
            "(?:(?:tell|let)\\s+me(?:\\s+know)?\\s+|know\\s+)?" +
            "(?:how\\s+(?:are\\s+you(?:\\s+doing|\\s+feeling)?|you\\s+are(?:\\s+doing)?|is\\s+it\\s+going|are\\s+things|the\\s+ai\\s+is\\s+doing|(?:is\\s+)?your\\s+day(?:\\s+going)?)|" +
            "what\\s+are\\s+you\\s+feeling|" +
            "are\\s+you\\s+(?:okay|ok|doing\\s+(?:okay|ok|alright|well|fine|good)|alright|well|fine)|" +
            "is\\s+everything\\s+(?:okay|ok|alright|good|well))(?:\\s+today)?$"
    )
    private val tolerantThanksPattern = re(
        "^(?:(?:ok|okay|alright|well|awesome|great|perfect|nice|cool|good|wonderful|ai|echo|recall|" +
            "(?:that|this|it)\\s+(?:was|is)(?:\\s+(?:so|very|really))?\\s+(?:great|helpful|good|perfect|awesome|nice)|" +
            "you(?:'re|\\s+are)\\s+(?:so\\s+|very\\s+)?(?:helpful|great|awesome|the\\s+best)|" +
            "ai\\s+(?:you\\s+have\\s+given\\s+me\\s+so\\s+much\\s+information|is\\s+a\\s+helpful\\s+item\\s+to\\s+have\\s+in\\s+my\\s+home))[\\s,!.]*)?" +
            "(?:many\\s+thanks?|thanks?\\s+a\\s+(?:lot|bunch|ton|million)|" +
            "thank\\s+you(?:\\s+(?:so|very)\\s+much|\\s+for\\s+(?:your\\s+|the\\s+)?(?:help|time|assistance|everything)(?:\\s+and\\s+trying\\s+to\\s+help)?)?|" +
            "i\\s+(?:really\\s+)?(?:appreciate|apprecaite|appeciate)\\s+(?:it|(?:your|the)\\s+help(?:\\s+from\\s+you)?|you|that)|" +
            "i(?:'m|\\s+am)\\s+grateful\\s+for\\s+(?:your|the)\\s+help)(?:\\s*,\\s*thank\\s+you)?$"
    )
    private val tolerantGoodbyePattern = re(
        "^(?:(?:ok|okay|alright|well)\\s+)?(?:good\\s*bye(?:\\s+then)?|bye(?:\\s+bye)?(?:\\s+then)?|see\\s+(?:you|ya)(?:\\s+(?:later|soon))?|" +
            "catch\\s+you\\s+later|talk\\s+(?:to\\s+you\\s+)?(?:later|soon)(?:\\s*,\\s*bye)?|later|regards|signing\\s+off|" +
            "(?:enjoy\\s+your\\s+day|have\\s+a\\s+(?:good|nice|great)\\s+day)(?:\\s*,\\s*(?:good\\s*bye|bye))?|" +
            "that\\s+will\\s+be\\s+all[\\s,]+have\\s+a\\s+(?:good|nice|great)\\s+day|" +
            "that(?:'s|\\s+is)\\s+all\\s+i\\s+need[\\s,]+i(?:'m|\\s+am)\\s+going\\s+now|" +
            "(?:it\\s+was\\s+(?:really\\s+|very\\s+)?(?:good|great|nice|awesome|a\\s+pleasure)\\s+(?:to\\s+(?:talk|speak|chat)|(?:talking|speaking|chatting))(?:\\s+(?:to|with)\\s+you)?|" +
            "(?:good|nice|great)\\s+(?:speaking|talking|chatting|seeing)(?:\\s+(?:to|with)\\s+you|\\s+you)?|" +
            "i\\s+enjoyed\\s+(?:talking|speaking|chatting)\\s+(?:to|with)\\s+you)(?:[\\s,]+(?:good\\s*bye|bye))?)$"
    )
    private val tolerantCapabilityPattern = re(
        "^(?:(?:can|could|would|will)\\s+(?:you|i)|(?:i\\s+(?:want|need|would\\s+like)|i'd\\s+like|i\\s+will\\s+be\\s+glad)\\s+to|please(?:\\s+help\\s+me\\s+to)?|so)?[\\s,]*" +
            "(?:(?:please\\s+)?(?:tell|show|give)\\s+me(?:\\s+examples\\s+of)?|know)?[\\s,]*" +
            "(?:what\\s+(?:(?:kind|kinds|type|types|sort|sorts|kid)\\s+of\\s+)?(?:things?|tasks?|questions?|subjects?)(?:\\s+or\\s+areas)?\\s+" +
            "(?:can\\s+you\\s+(?:do|help(?:\\s+me)?\\s+with)|you\\s+can\\s+(?:do(?:\\s+for\\s+me)?|help(?:\\s+me)?\\s+with)|" +
            "are\\s+you\\s+(?:able\\s+to\\s+(?:do|help(?:\\s+me)?\\s+with)|familiar\\s+with|experienced\\s+(?:in|with))|" +
            "(?:do\\s+you|you)\\s+(?:know\\s+how\\s+to\\s+do|like|excel\\s+in)|can\\s+i\\s+ask\\s+you|i\\s+can\\s+ask\\s+you)|" +
            "what\\s+(?:can\\s+you|you\\s+can)\\s+(?:help(?:\\s+me)?\\s+with|do(?:\\s+for\\s+me|\\s+to\\s+make\\s+yourself\\s+useful)?)|" +
            "what\\s+would\\s+you\\s+be\\s+able\\s+to\\s+do(?:\\s+with\\s+me|\\s+for\\s+me)?|" +
            "what\\s+are\\s+you\\s+programmed\\s+to\\s+do(?:\\s+for\\s+me)?|" +
            "what\\s+to\\s+ask\\s+you|" +
            "what\\s+knowledge\\s+do\\s+you\\s+have\\s+on\\s+certain\\s+subjects|" +
            "which\\s+subjects\\s+are\\s+you\\s+(?:the\\s+)?most\\s+experienced\\s+with|" +
            "how\\s+can\\s+you\\s+help(?:\\s+me)?)$"
    )
    private val echoNamePattern = re(
        "^(?:(?:ai|hey)[\\s,]+)?(?:(?:can|could|would|will)\\s+you\\s+|please\\s+)?(?:tell\\s+me\\s+|give\\s+me\\s+)?" +
            "(?:what(?:'s|\\s+is)\\s+your\\s+(?:preferred\\s+|given\\s+)?(?:name|designation)(?:\\s+anyway)?|" +
            "what\\s+your\\s+name\\s+is|" +
            "your\\s+name(?:\\s+so\\s+i\\s+can\\s+use\\s+you)?|" +
            "and\\s+your\\s+name\\s+is|" +
            "may\\s+i\\s+have\\s+your\\s+name|" +
            "what\\s+(?:do|can|should|would)\\s+(?:i|they)\\s+call\\s+you|" +
            "what\\s+(?:did\\s+they|do\\s+they)\\s+(?:name|call)\\s+you|" +
            "what\\s+to\\s+call\\s+you|" +
            "what\\s+(?:you\\s+are|are\\s+you|should\\s+you\\s+be)\\s+called|" +
            "what\\s+do\\s+you\\s+like\\s+to\\s+be\\s+called|" +
            "what\\s+would\\s+you\\s+like\\s+me\\s+to\\s+call\\s+you|" +
            "what\\s+name\\s+do\\s+you\\s+(?:go\\s+by|want\\s+me\\s+to\\s+use)|" +
            "what\\s+should\\s+i\\s+use\\s+when\\s+i\\s+refer\\s+to\\s+you|" +
            "how\\s+(?:should\\s+i\\s+address\\s+you|do\\s+i\\s+call\\s+your\\s+attention|do\\s+you\\s+say\\s+your\\s+name)|" +
            "who\\s+(?:am\\s+i\\s+|do\\s+i\\s+have\\s+the\\s+pleasure\\s+of\\s+)speaking\\s+with)" +
            "(?:[\\s,]+ai)?$"
    )
    private val echoMakerPattern = re(
        "^(?:for\\s+this\\s+design[\\s,]+)?(?:(?:can|could|would|will)\\s+you\\s+|do\\s+you\\s+know\\s+)?(?:(?:i\\s+(?:wanna|want\\s+to|must)\\s+know|let\\s+me\\s+know|tell\\s+me|name)\\s+)?" +
            "(?:who\\s+(?:is\\s+(?:the\\s+(?:person|one)\\s+(?:that|who)\\s+)?|was\\s+)?" +
            "(?:made|created|built|programmed|designed|assembled|brought\\s+you\\s+to\\s+life|your\\s+maker)(?:\\s+(?:you|was))?|" +
            "your\\s+maker|" +
            "(?:the\\s+person\\s+or\\s+group\\s+that\\s+programmed\\s+you)|" +
            "what(?:'s|s|\\s+is)\\s+the\\s+name\\s+of\\s+the\\s+person\\s+who\\s+(?:made|created|built|programmed)\\s+you|" +
            "(?:what|which)\\s+(?:was\\s+the\\s+)?company\\s+(?:that\\s+)?(?:made|created|built|programmed|designed|(?:were\\s+you|you\\s+were)\\s+designed\\s+by|did(?:\\s+the\\s+design\\s+for|\\s+this\\s+design|\\s+it)|is\\s+responsible\\s+for\\s+this\\s+design)(?:\\s+(?:you|this(?:\\s+ai)?))?)" +
            "(?:\\s+please)?$"
    )
    private val echoBotPattern = re(
        "^(?:(?:can|could|would|will)\\s+you\\s+tell\\s+me\\s+if\\s+|tell\\s+me\\s+if\\s+|let\\s+me\\s+know\\s+if\\s+|" +
            "(?:i\\s+(?:want|need)\\s+to\\s+know|provide\\s+me\\s+with\\s+the\\s+knowledge\\s+of)\\s+(?:if|whether)\\s+|is\\s+it\\s+true\\s+|i\\s+think\\s+)?" +
            "(?:(?:are\\s+you|you(?:'re|\\s+are)|your)\\s+(?:really\\s+|actually\\s+)?(?:a\\s+)?" +
            "(?:bot|robot|ai|artificial\\s+intelligence|computer(?:\\s+generated\\s+voice)?|" +
            "human(?:\\s+or\\s+(?:are\\s+)?(?:a\\s+)?(?:computer|ai(?:\\s+computer\\s+based)?))?|" +
            "computer\\s+or\\s+(?:a\\s+)?human|" +
            "(?:real(?:\\s+live)?\\s+)?person(?:\\s+that(?:'s|\\s+is)\\s+real|\\s+or\\s+(?:a\\s+)?(?:robot|computer|artificial\\s+intelligence))?|" +
            "real(?:\\s+or\\s+a\\s+computer)?)(?:\\s+aren'?t\\s+you)?|" +
            "is\\s+this\\s+a\\s+(?:bot|robot|ai)|" +
            "could\\s+you\\s+be\\s+(?:a\\s+)?(?:human|person|bot|robot)|" +
            "am\\s+i\\s+(?:talking|speaking)\\s+to\\s+a\\s+(?:real(?:\\s+live)?\\s+person|human|bot|computer)|" +
            "is\\s+your\\s+voice\\s+from\\s+a\\s+human\\s+or\\s+is\\s+it\\s+synthesized|" +
            "(?:would\\s+(?:you\\s+call\\s+yourself|most\\s+people\\s+say\\s+you\\s+are)|how\\s+do\\s+you\\s+describe\\s+yourself\\s*:?\\s*as)\\s+a\\s+(?:human\\s+or\\s+a\\s+computer|computer\\s+or\\s+a\\s+human))$"
    )
    private val userNameQueryPattern = re(
        "^(?:(?:can|could|would|will)\\s+you\\s+|please\\s+|(?:i\\s+(?:want|need|would\\s+like)|i'd\\s+like)\\s+to\\s+)?" +
            "(?:(?:tell|hear)\\s+(?:me\\s+)?|know\\s+)?" +
            "(?:what(?:'s|\\s+is)\\s+(?:my\\s+name(?:\\s+on\\s+file)?|the\\s+name\\s+(?:that\\s+)?you\\s+(?:have|use)\\s+for\\s+me|the\\s+way\\s+you\\s+refer\\s+to\\s+me)|" +
            "(?:the\\s+|what\\s+)?name\\s+(?:that\\s+|do\\s+)?you\\s+have\\s+for\\s+me|" +
            "my\\s+name(?:\\s+for\\s+me)?|" +
            "(?:call|say)\\s+my\\s+name|" +
            "do\\s+you\\s+(?:know\\s+my\\s+name|have\\s+a\\s+name\\s+for\\s+me)|" +
            "what\\s+do\\s+you\\s+(?:call\\s+me|think\\s+(?:my\\s+name\\s+is|i(?:'m|\\s+am)\\s+called)|have\\s+for\\s+my\\s+name|know\\s+me\\s+by)|" +
            "what\\s+do\\s+i\\s+go\\s+by|" +
            "what\\s+did\\s+i\\s+tell\\s+you\\s+to\\s+call\\s+me|" +
            "how\\s+do\\s+you\\s+(?:refer\\s+to\\s+me|address\\s+(?:me|my\\s+name))|" +
            "you\\s+(?:call\\s+me\\s+what|know\\s+me\\s+by\\s+what(?:\\s+right\\s+now)?))$"
    )

    private val userNameChangePattern = re(
        "^(?:(?:can|could|would|will)\\s+you\\s+|please\\s+|(?:i\\s+(?:want|need|would\\s+like)|i'd\\s+like)\\s+to\\s+)?" +
            "(?:please\\s+)?(?:change|update|set|edit|modify|switch)\\s+" +
            "(?:my\\s+(?:user\\s+)?name|the\\s+name\\s+(?:you\\s+(?:call|use\\s+for|have\\s+for)\\s+me|on\\s+my\\s+profile))\\b"
    )
    private val nonLocationSavePattern = re(
        "^(?:[^.!?;]{0,30},\\s*)?what(?:'s|\\s+is|\\s+are)\\s+on\\b|" +
            "\\b(?:what(?:'s|\\s+is|\\s+are)\\s+on\\s+(?:my|the|our)\\b|" +
            "on\\s+hold|put\\s+a\\s+(?:block|freeze|hold|stop|halt|hault)\\s+on|" +
            "(?:volume|sound|audio|brightness|voice|accent|contrast|whisper)(?:\\s+setting|\\s+settings|\\s+level)?\\b|" +
            "setting\\s+on\\s+number|" +
            "placed\\s+an?\\s+order|put\\s+in\\s+(?:a|an|my|the)\\s+(?:order|request|application|claim|pto|vacation)|" +
            "put\\s+on\\s+(?:[^.!?;]{1,40}\\s+)?(?:music|playlist|song|songs|track|album|radio|podcast|program|show|movie|video|tv)|" +
            "put\\s+(?:my\\s+|the\\s+|some\\s+|our\\s+)?(?:music|lights?|lamp|ac|heater|fan|tv|radio)\\s+on\\b|" +
            "put\\s+together\\b|put\\s+words\\s+on|put\\s+into\\s+words|" +
            "(?:dollars?|money|funds|cash|cents|\\$\\d+)\\b[^.!?;]{0,60}\\b(?:into|in|to|from)\\b|" +
            "\\b(?:into|in|to|from|on)\\s+(?:my\\s+|the\\s+|a\\s+|an\\s+|our\\s+)?(?:checking|savings|bank|credit|debit|retirement|money\\s+market)\\s+account|" +
            "\\b(?:on|to|in|into)\\s+(?:my\\s+|the\\s+|a\\s+|an\\s+|our\\s+)?(?:[\\w-]+\\s+){0,2}(?:calendar|schedule|playlists?|to\\s*do\\s+list|todo\\s+list|to-do\\s+list|to\\s+list)\\b|" +
            "\\b(?:on|to|in|into)\\s+(?:my\\s+|the\\s+|a\\s+|our\\s+)?(?:shopping|grocery|to\\s*do|todo|to-do|to|wish|bucket|chore|task|reading|watch|packing)\\s+list|" +
            "\\blist\\s+of\\s+[\\p{L}\\p{N}]+|" +
            "\\bsomewhere\\b|" +
            "\\b(?:check\\s+engine\\s+light|warning\\s+light|indicator\\s+light)\\s+is\\s+on)\\b"
    )

    private fun matchConversational(conversational: String, clock: Clock): AskRecallIntent.Conversation? {
        val normalized = conversational.replace('’', '\'').replace('‘', '\'').trim()
        if (normalized.isEmpty() || normalized.length > 240 || conversationalNounSearchGuard.containsMatchIn(normalized)) return null
        return when {
            userNameChangePattern.containsMatchIn(normalized) ->
                AskRecallIntent.Conversation(EchoReplies.changeUserName())
            userNameQueryPattern.matches(normalized) ->
                AskRecallIntent.Conversation(EchoReplies.userName(greetingName))
            echoNamePattern.matches(normalized) ->
                AskRecallIntent.Conversation(EchoReplies.echoName())
            echoMakerPattern.matches(normalized) ->
                AskRecallIntent.Conversation(EchoReplies.maker())
            echoBotPattern.matches(normalized) ->
                AskRecallIntent.Conversation(EchoReplies.botIdentity())
            tolerantCapabilityPattern.matches(normalized) ->
                AskRecallIntent.Conversation(EchoReplies.capabilities())
            tolerantGreetingPattern.matches(normalized) ->
                AskRecallIntent.Conversation(EchoReplies.greeting(greetingName, clock))
            tolerantSmallTalkPattern.matches(normalized) ->
                AskRecallIntent.Conversation("Doing great and ready to help! Want to find something, add a note, or set a reminder?")
            tolerantThanksPattern.matches(normalized) && !thanksRequestCue.containsMatchIn(normalized) ->
                AskRecallIntent.Conversation(EchoReplies.thanks())
            tolerantGoodbyePattern.matches(normalized) ->
                AskRecallIntent.Conversation("Good night! I’ll be here whenever you need me.")
            else -> null
        }
    }

    /** "thanks!! that was perfect" and "that was great, thank you": a short thank-you that asks for nothing. */
    internal fun isThanksSentence(text: String): Boolean {
        val normalizedApostrophes = text.lowercase(Locale.ROOT).replace(Regex("[’‘ʼ`]"), "'")
        val flat = re("\\s+").replace(re("[^\\p{L}\\p{N}\\s']").replace(normalizedApostrophes, " "), " ").trim()
        if (flat.isEmpty() || flat.split(' ').size > 12) return false
        val strippedClosing = re("\\bthat(?:'s|\\s+is)\\s+all\\s+i\\s+need\\b").replace(flat, " ").trim()
        if (thanksRequestCue.containsMatchIn(strippedClosing) || conversationalNounSearchGuard.containsMatchIn(strippedClosing)) return false
        if (re("^(?:i\\s+(?:really\\s+|just\\s+)?(?:want|need|wanted|needed|would\\s+like)|i'd\\s+like)\\s+to\\s+thank\\s+you\\b").containsMatchIn(flat)) return true
        return thanksWord.containsMatchIn(flat)
    }

    /** "maine apni chabi table par rakhi hai" rewritten as "I kept my chabi on the table" for the location parser. */
    internal fun hinglishLocation(input: String): String? {
        val m = hinglishLocationPattern.matchEntire(input.trim().trimEnd('.', '!', '?')) ?: return null
        val parts = m.groupValues[1].trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val preposition = when (m.groupValues[2].lowercase(Locale.ROOT)) {
            "mein", "me", "andar" -> "in"
            "neeche" -> "under"
            "paas" -> "near"
            else -> "on"
        }
        return "I kept my ${parts.dropLast(1).joinToString(" ")} $preposition the ${parts.last()}"
    }

    /**
     * Hinglish reminders ("mujhe kal subah 6 baje gym ka reminder do", "kal 5 baje yaad dilana doctor ke liye")
     * rewritten into the English sentence [ReminderParser] already understands. Null when the text is not Hinglish.
     */
    internal fun hinglishReminder(input: String): String? {
        var rest = re("\\s+").replace(input.lowercase(Locale.ROOT), " ").trim().trimEnd('.', '!', '?')
        if (!hinglishTrigger.containsMatchIn(rest) || !hinglishCue.containsMatchIn(rest)) return null
        var day: String? = null
        for ((word, label) in listOf("parso" to "day after tomorrow", "kal" to "tomorrow", "aaj" to "today")) {
            val dayWord = re("\\b$word\\b")
            if (day == null && dayWord.containsMatchIn(rest)) day = label
            rest = dayWord.replace(rest, " ")
        }
        var relative: String? = null
        re("\\b(\\d{1,3})\\s*(minutes?|mins?|minat|ghante|ghanta|ghantay|hours?|hrs?|din|days?)\\s+(?:baad|bad|mein|me)\\b").find(rest)?.let { m ->
            val unit = when {
                m.groupValues[2].startsWith("min") -> "minutes"
                m.groupValues[2].startsWith("h") || m.groupValues[2].startsWith("gh") -> "hours"
                else -> "days"
            }
            relative = "in ${m.groupValues[1]} $unit"
            rest = rest.replace(m.value, " ")
        }
        var repeatPhrase: String? = null
        var untilPhrase: String? = null

        // "30 dec tak", "30 december tak"
        re("\\b(\\d{1,2}\\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*)\\s+tak\\b").find(rest)?.let { m ->
            untilPhrase = "until ${m.groupValues[1]}"
            rest = rest.replace(m.value, " ")
        }

        // "har mahine ki 1 aur 15 tarikh", "har mahine 1 aur 15"
        re("\\b(?:har\\s+mahine\\s+(?:ki\\s+)?|har\\s+mahine\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s*(?:aur|and|,)\\s*(\\d{1,2})(?:st|nd|rd|th)?(?:\\s*(?:tarikh|tareekh))?(?:\\s*ko)?(?:\\s*har\\s+mahine)?\\b").find(rest)?.let { m ->
            val d1 = m.groupValues[1].toIntOrNull()
            val d2 = m.groupValues[2].toIntOrNull()
            if (d1 != null && d2 != null && d1 in 1..31 && d2 in 1..31) {
                fun ord(n: Int) = when { n in 11..13 -> "${n}th"; n % 10 == 1 -> "${n}st"; n % 10 == 2 -> "${n}nd"; n % 10 == 3 -> "${n}rd"; else -> "${n}th" }
                repeatPhrase = "${ord(d1)} and ${ord(d2)} of every month"
                rest = rest.replace(m.value, " ")
            }
        }

        // "har 2 hafte", "har 3 din", "har 2 mahine"
        if (repeatPhrase == null) {
            re("\\bhar\\s+(\\d+)\\s*(hafte|weeks?|din|days?|mahine|months?)\\b").find(rest)?.let { m ->
                val num = m.groupValues[1]
                val u = when {
                    m.groupValues[2].startsWith("h") || m.groupValues[2].startsWith("w") -> "weeks"
                    m.groupValues[2].startsWith("d") -> "days"
                    else -> "months"
                }
                repeatPhrase = "every $num $u"
                rest = rest.replace(m.value, " ")
            }
        }

        // "har weekday", "har somwar budhwar shukrawar"
        if (repeatPhrase == null) {
            if (re("\\bhar\\s+weekdays?\\b").containsMatchIn(rest)) {
                repeatPhrase = "every weekday"
                rest = re("\\bhar\\s+weekdays?\\b").replace(rest, " ")
            } else if (re("\\bhar\\s+weekends?\\b").containsMatchIn(rest)) {
                repeatPhrase = "every weekend"
                rest = re("\\bhar\\s+weekends?\\b").replace(rest, " ")
            } else {
                val hindiDaysMap = mapOf(
                    "somwar" to "Mon", "somvaar" to "Mon",
                    "mangalwar" to "Tue", "mangalvaar" to "Tue",
                    "budhwar" to "Wed", "budhvaar" to "Wed",
                    "guruwar" to "Thu", "guruvaar" to "Thu", "veervar" to "Thu", "veervaar" to "Thu",
                    "shukrawar" to "Fri", "shukravaar" to "Fri",
                    "shaniwar" to "Sat", "shanivaar" to "Sat",
                    "ravivar" to "Sun", "ravivaar" to "Sun", "itwar" to "Sun", "itvaar" to "Sun"
                )
                val dayMatch = re("\\bhar\\s+((?:(?:somwar|somvaar|mangalwar|mangalvaar|budhwar|budhvaar|guruwar|guruvaar|veervar|veervaar|shukrawar|shukravaar|shaniwar|shanivaar|ravivar|ravivaar|itwar|itvaar)[\\s,]+(?:aur\\s+)?)+)\\b").find(rest)
                if (dayMatch != null) {
                    val days = Regex("\\b[a-z]+\\b").findAll(dayMatch.groupValues[1])
                        .mapNotNull { hindiDaysMap[it.value] }.distinct().toList()
                    if (days.isNotEmpty()) {
                        repeatPhrase = "every " + days.joinToString(" ")
                        rest = rest.replace(dayMatch.value, " ")
                    }
                }
            }
        }
        val period = when {
            re("\\b(?:subah|savere)\\b").containsMatchIn(rest) -> "am"
            re("\\b(?:shaam|sham|raat|dopahar)\\b").containsMatchIn(rest) -> "pm"
            else -> null
        }
        rest = re("\\b(?:subah|savere|shaam|sham|raat|dopahar)\\b").replace(rest, " ")
        var timeText: String? = null
        val timeMatch = re("\\b(\\d{1,2})(?::(\\d{2}))?\\s*baje\\b").find(rest)
        if (timeMatch != null) {
            val hour = timeMatch.groupValues[1].toInt()
            val minute = timeMatch.groupValues[2]
            val minutePart = if (minute.isEmpty()) "" else ":$minute"
            timeText = when (hour) {
                in 1..12 -> "$hour$minutePart" + (period ?: if (hour == 12 || hour in 1..7) "pm" else "am")
                in 13..23 -> "$hour:" + minute.ifEmpty { "00" }
                else -> null
            }
            rest = rest.replace(timeMatch.value, " ")
        }
        val kaReminder = re("^(.*?)\\s*\\b(?:ka|ki|ke|ko)\\s+reminder\\b").find(rest)
        var title = kaReminder?.groupValues?.get(1) ?: rest
        title = re("\\b(?:mujhe|mera|meri|mere|please|plz|pls|reminder|yaad\\s*(?:dilana|dilao|dila\\s*do|dila|dena|rakhna|karana|karna|kara\\s*do)|ke\\s+liye|ko|ka|ki|ke|do|dena|dijiye|karo|lagao|laga|set|kar|se|par|pe|tak|hai|hain)\\b")
            .replace(title, " ")
        title = re("\\s+").replace(title, " ").trim(' ', ',', '.', '-')
        val relativeText = relative
        val whenPart = relativeText ?: listOfNotNull(repeatPhrase, untilPhrase, day, timeText?.let { "at $it" }).joinToString(" ")
        return if (title.isBlank()) "Remind me $whenPart".trim() else "Remind me to $title $whenPart".trim()
    }

    private val politeLeadIn = re("^(?:(?:can|could|would|will)\\s+you\\s+)(?:please\\s+)?")
    private val dontLetMeForgetPrefix = re("^(?:please\\s+)?(?:(?:don'?t|do\\s+not)\\s+let\\s+me\\s+forget|(?:don'?t|do\\s+not)\\s+forget)(?:\\s+(?:to|about|that))?\\b")
    private val alertMePrefix = re("^(?:please\\s+)?(?:alert|ping|notify|nudge|buzz)\\s+me\\b")
    private val wakeMePrefix = re("^(?:please\\s+)?wake\\s+me(?:\\s+up)?\\b")
    private val setReminderPrefix = re("^(?:please\\s+)?(?:(?:set|create|add|schedule|make)\\s+(?:a\\s+|an\\s+|new\\s+)?(?:reminder|alarm|alert)|(?:new\\s+)?reminder\\s*[:\\-])(?:\\s+to)?\\b")

    private val emptyNoteRequest = re("^(?:please\\s+)?(?:add|create|make|write|take|jot\\s+down|note\\s+down)\\s+(?:a\\s+|an\\s+|new\\s+|quick\\s+)?note$")
    private val trailingStickyNote = re("^(.*?)(?:\\s*[-–—:]\\s*|\\s+)(?:please\\s+)?(?:save|add|put|keep|store|jot|write)(?:\\s+(?:this|it))?\\s+(?:to|in|into|as|on)\\s+(?:my\\s+)?(?:a\\s+)?(?:new\\s+|quick\\s+)?(?:sticky(?:\\s+notes?)?|notes?)$")
    private val leadingStickyNote = re("^(?:please\\s+)?(?:save|add|put|keep|store|jot|write)(?:\\s+(?:this|it))?\\s+(?:to|in|into|as|on)\\s+(?:my\\s+)?(?:a\\s+)?(?:new\\s+|quick\\s+)?(?:sticky(?:\\s+notes?)?|notes?)(?:\\s+(?:that|to|about|for))?(?:\\s*[:\\-–—]\\s*|\\s+)(.+)$")
    private val explicitNoteRequest = re("^(?:please\\s+)?(?:(?:add|create|make|write|take)\\s+(?:a\\s+|an\\s+|new\\s+|quick\\s+)?note(?:\\s+(?:that|to|about|for))?|(?:new|quick)\\s+note|(?:jot|note|write)\\s+down(?:\\s+that)?)(?:\\s*[:\\-]\\s*|\\s+)(.+)$")
    private val explicitKnowledgeSaveRequest = re("^(?:please\\s+)?(?:add|save|log|record|track|create|new)\\s+(?:a\\s+|an\\s+|my\\s+|new\\s+)?(receipt|invoice|bill|warranty|guarantee|subscription|membership)(?:\\s+(?:for|of|on|from))?(?:\\s*[:\\-]\\s*|\\s+)(.+)$")
    private val openBuiltInCategoryRequest = re("^(?:please\\s+)?(?:open|show|view|see|list|check|go\\s+to|take\\s+me\\s+to|browse)(?:\\s+me)?(?:\\s+all)?(?:\\s+of)?(?:\\s+my|\\s+the)?\\s+(receipts?|invoices?|bills?|warrant(?:y|ies)|coverage|subscriptions?|renewals?|notes?|ideas?|memories|save something|screenshots?|snap ?text|files?|pdfs?|documents?|things|locations|where\\s+i\\s+put\\s+it|reminders?|alarms?|alerts?)$")
    private val offTopicKeywordTrigger = re(
        "\\b(?:weather|temperature|forecast|say|translate|italian|spanish|french|german|chinese|japanese|korean|russian|arabic|portuguese|" +
            "time|flight|airport|directions?|get|far|play|music|songs?|playlist|radio|podcast|jazz|rock|pop|" +
            "recipe|make|cook|bake|ingredients|calendar|list|phone|voice|talking|speaking|speed|pin|savings|checking|bank|accounts?|" +
            "text|checkbooks?|location|order|plan|volume|setting|joke|story|riddle|news|capital|population|president|won|invented)\\b"
    )
    private val searchVerbLead = re(
        "^(?:(?:please|pls|plz|hey|yo|ok|okay|echo|recall|can\\s+you|could\\s+you|will\\s+you)\\s+){0,4}" +
            "(?:find|search|show|where|open|view|see|list|check|look\\s+up|locate|browse|" +
            "did\\s+i\\s+(?:save|write|jot|note|store|keep|put|record|log)|" +
            "do\\s+i\\s+have|" +
            "have\\s+i\\s+(?:saved|written|jotted|noted|stored|kept|put|recorded|logged))\\b"
    )
    private val recallItemMention = re(
        "\\b(?:receipts?|invoices?|bills?|notes?|sticky|files?|pdfs?|documents?|warrant(?:y|ies)|guarantees?|coverage|" +
            "subscriptions?|renewals?|memberships?|screenshots?|reminders?|alarms?|alerts?|tickets?|bookings?|" +
            "passports?|chargers?|keys?|wallets?|policies|policy|insurances?|licen[sc]es?|certificates?|" +
            "aadhaar|pan|otp|cellphones?|luggage|where\\s+i\\s+put\\s+it)\\b"
    )
    private val offTopicLeadWords = setOf(
        "give", "play", "some", "like", "how", "would", "say", "get", "status", "time", "tell", "make", "need", "want"
    )
    private val unsupportedGeneralQuestion = re(
        "^(?:what(?:'s|\\s+is)\\s+the\\s+(?:weather|temperature|time|news|capital|population)|tell\\s+me\\s+a\\s+(?:joke|story|riddle)|who\\s+(?:is\\s+the\\s+president|won\\s+the|invented))\\b|" +
            "\\b(?:weather(?:\\s+like|\\s+in|\\s+for|\\s+forecast)?|temperature\\s+(?:in|outside)|forecast\\s+(?:for|in)|" +
            "how\\s+(?:would|do|can)\\s+(?:you|i|they)\\s+say\\b|\\btranslate\\b|\\bin\\s+(?:italian|spanish|french|german|chinese|japanese|korean|russian|arabic|portuguese)\\b|" +
            "what\\s+time\\s+is\\s+it\\b|current\\s+time\\s+in\\b|time\\s+zone\\b|" +
            "status\\s+of\\s+(?:my\\s+|the\\s+)?flight|flight\\s+status|get\\s+to\\s+the\\s+airport|directions?\\s+to\\b|how\\s+(?:do\\s+i\\s+get|far\\s+is\\s+it)\\s+to\\b|" +
            "play\\s+(?:some\\s+|my\\s+|the\\s+|a\\s+)?(?:music|songs?|playlist|radio|podcast|jazz|rock|pop)\\b|" +
            "recipe\\s+for\\b|how\\s+(?:do\\s+(?:i|you)|to)\\s+(?:make|cook|bake)\\s+(?:a\\s+|some\\s+)?(?:pasta|pizza|cake|bread|lasagna|potatoes|mashed\\s+potatoes|chicken|soup|cookies)|" +
            "how\\s+long\\s+does\\s+it\\s+take\\s+to\\s+(?:make|cook|bake)\\b|what\\s+ingredients\\s+do\\s+you\\s+need)\\b|" +
            "\\b(?:from\\s+my\\s+calendar|to\\s+my\\s+calendar|on\\s+my\\s+calendar|to\\s*do\\s+list|todo\\s+list|to-do\\s+list|shopping\\s+list|grocery\\s+list|" +
            "connection\\s+to\\s+(?:my\\s+|the\\s+)?phone|voice\\s+speed|talking\\s+speed|speaking\\s+speed|this\\s+song|" +
            "pin\\s+on\\s+my\\s+(?:savings|checking|bank)\\s+account|(?:savings|checking|bank)\\s+account|" +
            "between\\s+[^.!?;]{1,60}\\s+accounts?|account\\s+on\\s+hold|stop\\s+on\\s+my\\s+(?:bank\\s+)?account|" +
            "send\\s+(?:\\w+\\s+)?a\\s+text|checkbooks?|share\\s+(?:my\\s+|current\\s+)?location|" +
            "track\\s+(?:my\\s+|an?\\s+|the\\s+)?order|placed\\s+an?\\s+order|add\\s+[^.!?;]{1,40}\\s+to\\s+(?:my|the)\\s+(?:phone|family|mobile|data)\\s+plan|" +
            "volume\\s+setting|setting\\s+on\\s+number)\\b"
    )
    private val itemActionDisallowedTargetPattern = re(
        "\\b(?:calendar|to\\s*do\\s+list|todo\\s+list|to-do\\s+list|shopping\\s+list|grocery\\s+list|" +
            "voicemails?|inbox|contacts?|connection\\s+to\\s+(?:my\\s+|the\\s+)?phone|from\\s+my\\s+phone|" +
            "instagram|facebook|twitter|status\\s+on|" +
            "savings\\s+account|checking\\s+account|bank\\s+account|account\\s+pin|pin\\s+on\\s+my|code\\s+of\\s+my|" +
            "voice\\s+speed|talking\\s+speed|speaking\\s+speed|female\\s+voice|females\\s+voice|girl\\s+voice|woman\\s+voice|male\\s+voice|voice\\s+to|sound\\s+like\\s+a|" +
            "accent|whisper\\s+mode|whisper\\s+option|setting\\s+to\\s+whisper|audio\\s+to\\s+whisper|audio\\s+settings?|" +
            "color\\s+contrast|factory\\s+settings?|factory\\s+set\\s*up|original\\s+ones|" +
            "this\\s+song|next\\s+song|previous\\s+song|reservation\\s+for|older\\s+photos)\\b"
    )
    private val itemActionSavedItemCue = re(
        "^(?:my|this|that|the)\\s+(?:last\\s+|latest\\s+|saved\\s+)?(?:[^\\s.!?;]+\\s+){0,2}" +
            "(?:item|entry|card|record|passport|keys|charger|wallet|id|license|licence|policy|ticket|booking|certificate)$"
    )

    /** Parses safe delete or edit commands targeting recent context, ordinal search results, or named saved items. */
    private fun parseItemAction(input: String): AskRecallIntent? {
        val clean = input.trim().trimEnd('.', '!', '?')
        val deleteMatch = re("^(?:please\\s+)?(?:delete|remove|trash|discard|erase)(?:\\s+(.+))?$").matchEntire(clean)
        val editMatch = re("^(?:please\\s+)?(?:edit|change|update|modify)(?:\\s+(.+))?$").matchEntire(clean)
        val kind = when {
            deleteMatch != null -> ItemActionKind.Delete
            editMatch != null -> ItemActionKind.Edit
            else -> return null
        }
        val target = (deleteMatch ?: editMatch)!!.groupValues[1].trim()
        if (target.isBlank() || re("^(?:that|this|it|the\\s+last\\s+one|the\\s+item|the\\s+note|the\\s+result)$").matches(target)) {
            return AskRecallIntent.ItemAction(kind)
        }
        resultIndex("open $target")?.let { idx ->
            return AskRecallIntent.ItemAction(kind, resultIndex = idx)
        }
        if (itemActionDisallowedTargetPattern.containsMatchIn(target)) return null
        val category = categories.entries.firstOrNull { (cat, pattern) ->
            val catPattern = if (cat == "Things") "where\\s+i\\s+put\\s+it|locations?" else pattern
            re("\\b(?:$catPattern)\\b").containsMatchIn(target)
        }?.key
        if (category == "Reminders") {
            return if (kind == ItemActionKind.Delete) {
                val q = words(target, categories["Reminders"]).joinToString(" ").ifBlank { null }
                AskRecallIntent.ReminderAction(ReminderActionRequest(ReminderActionKind.Delete, q))
            } else {
                AskRecallIntent.Unknown("Tell me the new date or time for the reminder, for example “move my dentist reminder to tomorrow at 6pm”.")
            }
        }
        if (category == null && !itemActionSavedItemCue.matches(target)) return null
        val queryWords = words(target, category?.let(categories::get))
        if (queryWords.isEmpty() && category == null) {
            return AskRecallIntent.ItemAction(kind)
        }
        return AskRecallIntent.ItemAction(
            kind = kind,
            query = queryWords.joinToString(" ").ifBlank { null },
            category = category,
        )
    }

    /** Whole-name boundaries, longest names first. File nouns never override a named custom card. */
    private fun destinations(input: String, cards: List<CustomLibraryCardEntity>): List<AttachmentDestination> {
        var remaining = input
        val custom = cards.sortedByDescending { it.name.length }.filter { card ->
            val name = namePattern(card.name)
            val match = re("(?<![\\p{L}\\p{N}])$name(?![\\p{L}\\p{N}])").find(remaining)
            val unambiguous = card.name.trim().length >= 3 || input.trim().equals(card.name.trim(), true) ||
                    re("\\b(?:to|in|into|open|show)\\s+$name(?![\\p{L}\\p{N}])").containsMatchIn(input)
            if (match != null && unambiguous) { remaining = remaining.replaceRange(match.range, " "); true } else false
        }
        if (custom.isNotEmpty()) return custom.map { AttachmentDestination(it.name, it.id) }
        val matches = categories.filterKeys { it !in listOf("Reminders", "Notes") }.filter { (key, pattern) ->
            if (key == "Things") {
                re("\\b(?:where\\s+i\\s+put\\s+it|(?:to|in|into)\\s+(?:my\\s+|the\\s+)?(?:things|locations))\\b").containsMatchIn(input)
            } else {
                re("\\b(?:$pattern)\\b").containsMatchIn(input)
            }
        }.keys.toList()
        // A generic 'file' in an instruction is an object; a receipt/subscription is its destination.
        return matches.filter { it != "Files" || matches.size == 1 }.map { AttachmentDestination(it) }
    }

    /** Attachment instructions and ordinary text share this router; no write is performed here. */
    private fun attachmentIntent(input: String, cards: List<CustomLibraryCardEntity>, attachment: AttachmentContext): AskRecallIntent {
        if (re("\\b(passwords?|passcodes?|credentials?|vault)\\b").containsMatchIn(input)) return AskRecallIntent.Password
        val destinations = destinations(input, cards)
        if (destinations.size > 1) return AskRecallIntent.SaveAttachment(null, "Where should I save this?")
        val image = attachment.mime?.startsWith("image/") == true
        destinations.singleOrNull()?.let {
            if (it.customId == null && it.label == "Things")
                return AskRecallIntent.Unknown("Where I Put It needs an item and its location. Open that card to add the item with its photo.")
            if (!image && it.customId == null && it.label == "Screenshots")
                return AskRecallIntent.SaveAttachment(null, "Screenshots accepts images. Choose another destination for this document.")
            return AskRecallIntent.SaveAttachment(it, "Ready for ${it.label}")
        }
        if (re("\\b(?:to|in|into)\\s+(?:my\\s+|the\\s+)?[\\p{L}].*$").containsMatchIn(input)) {
            return AskRecallIntent.SaveAttachment(null, "I couldn't identify that Library card. Choose a destination.")
        }
        val sample = (attachment.name + " " + attachment.recognizedText).lowercase(Locale.ROOT)
        val suggested = when {
            listOf("receipt", "invoice", "subtotal", "amount paid").any { it in sample } -> "Receipts"
            listOf("warranty", "guarantee").any { it in sample } -> "Warranties"
            image && listOf("subscription", "renewal", "renews").any { it in sample } -> "Subscriptions"
            image && "screenshot" in attachment.name.lowercase(Locale.ROOT) -> "Screenshots"
            else -> "Files"
        }
        val description = when (suggested) { "Receipts" -> "Looks like a receipt"; "Warranties" -> "Looks like a warranty"; "Subscriptions" -> "Looks like a subscription"; "Screenshots" -> "Keep this screenshot"; else -> "Keep this file" }
        return AskRecallIntent.SaveAttachment(AttachmentDestination(suggested), description)
    }

    fun isAttachmentFollowUp(input: String) = re("\\b(?:save|add|put|keep|remember|this|to|in|into)\\b").containsMatchIn(input.trim())

    fun isNoteFollowUpAttachment(input: String): Boolean {
        val s = input.lowercase(Locale.ROOT).trim()
        val followUpNoteRegex = re("\\b(?:same\\s+(?:sticky\\s+)?notes?|that\\s+(?:sticky\\s+)?notes?|last\\s+(?:sticky\\s+)?notes?|the\\s+note\\s+i\\s+(?:just\\s+)?(?:wrote|made|created|saved)|attach\\s+(?:this\\s+|it\\s+)?to\\s+(?:that|the\\s+same|the\\s+last)|to\\s+the\\s+(?:same|last)\\s+(?:sticky\\s+)?notes?|into\\s+the\\s+(?:same|last|that)\\s+(?:sticky\\s+)?notes?)\\b")
        return followUpNoteRegex.containsMatchIn(s)
    }

    private fun parseInAppSetting(input: String): AskRecallIntent? {
        val s = input.lowercase(Locale.ROOT).trim().trimEnd('.', '!', '?')

        // Quick Access / Quick Island / Edge Tab / Casper
        val quickAccessMatch = re("^(?:please\\s+)?(?:(turn\\s+on|enable|activate|start|show)|(turn\\s+off|disable|deactivate|stop|hide))?\\s*(?:the\\s+)?(?:echo\\s+)?(?:quick\\s+island|quick\\s+access|edge\\s+tab|casper)(?:\\s+settings?)?$").matchEntire(s)
            ?: if (re("^(?:echo\\s+)?(?:quick\\s+island|quick\\s+access|edge\\s+tab|casper)$").matches(s)) re("^(.*)$").matchEntire(s) else null
        if (quickAccessMatch != null) {
            val on = quickAccessMatch.groupValues.getOrNull(1)?.isNotBlank() == true
            val off = quickAccessMatch.groupValues.getOrNull(2)?.isNotBlank() == true
            val target = if (on) true else if (off) false else null
            return AskRecallIntent.InAppSetting(InAppSettingKind.QuickAccess, target)
        }

        // Floating Bubble
        val bubbleMatch = re("^(?:please\\s+)?(?:(turn\\s+on|enable|activate|show)|(turn\\s+off|disable|deactivate|hide))?\\s*(?:the\\s+)?(?:floating\\s+(?:bubble|assistant|shortcut))(?:\\s+settings?)?$").matchEntire(s)
            ?: if (re("^floating\\s+(?:bubble|assistant|shortcut)$").matches(s)) re("^(.*)$").matchEntire(s) else null
        if (bubbleMatch != null) {
            val on = bubbleMatch.groupValues.getOrNull(1)?.isNotBlank() == true
            val off = bubbleMatch.groupValues.getOrNull(2)?.isNotBlank() == true
            val target = if (on) true else if (off) false else null
            return AskRecallIntent.InAppSetting(InAppSettingKind.FloatingBubble, target)
        }

        // Dark Theme / Dark Mode
        val darkMatch = re("^(?:please\\s+)?(?:(open|turn\\s+on|enable|activate|switch\\s+to)|(turn\\s+off|disable|deactivate))?\\s*(?:the\\s+)?dark\\s+(?:theme|mode)(?:\\s+settings?)?$").matchEntire(s)
        val lightMatch = re("^(?:please\\s+)?(?:(open|turn\\s+on|enable|activate|switch\\s+to))?\\s*(?:the\\s+)?light\\s+(?:theme|mode)(?:\\s+settings?)?$").matchEntire(s)
        if (darkMatch != null) {
            val off = darkMatch.groupValues.getOrNull(2)?.isNotBlank() == true
            return AskRecallIntent.InAppSetting(InAppSettingKind.DarkTheme, if (off) false else true)
        }
        if (lightMatch != null) {
            return AskRecallIntent.InAppSetting(InAppSettingKind.DarkTheme, false)
        }

        // Biometric / App Lock
        val lockMatch = re("^(?:please\\s+)?(?:(turn\\s+on|enable|activate)|(turn\\s+off|disable|deactivate))?\\s*(?:the\\s+)?(?:biometrics?|biometric\\s+lock|fingerprint(?:\\s+lock)?|app\\s+lock)(?:\\s+settings?)?$").matchEntire(s)
            ?: if (re("^(?:biometrics?|biometric\\s+lock|fingerprint(?:\\s+lock)?|app\\s+lock)$").matches(s)) re("^(.*)$").matchEntire(s) else null
        if (lockMatch != null) {
            val on = lockMatch.groupValues.getOrNull(1)?.isNotBlank() == true
            val off = lockMatch.groupValues.getOrNull(2)?.isNotBlank() == true
            val target = if (on) true else if (off) false else null
            return AskRecallIntent.InAppSetting(InAppSettingKind.Biometrics, target)
        }

        // Clear Chat on Close
        val clearChatMatch = re("^(?:please\\s+)?(?:(turn\\s+on|enable|activate)|(turn\\s+off|disable|deactivate))?\\s*(?:the\\s+)?(?:clear\\s+(?:echo\\s+)?chat\\s+on\\s+close|auto\\s+clear\\s+chat)(?:\\s+settings?)?$").matchEntire(s)
            ?: if (re("^clear\\s+(?:echo\\s+)?chat\\s+on\\s+close$").matches(s)) re("^(.*)$").matchEntire(s) else null
        if (clearChatMatch != null) {
            val on = clearChatMatch.groupValues.getOrNull(1)?.isNotBlank() == true
            val off = clearChatMatch.groupValues.getOrNull(2)?.isNotBlank() == true
            val target = if (on) true else if (off) false else null
            return AskRecallIntent.InAppSetting(InAppSettingKind.ClearChatOnClose, target)
        }

        return null
    }

    private fun parseInAppUtility(input: String): AskRecallIntent? {
        val s = input.lowercase(Locale.ROOT).trim().trimEnd('.', '!', '?')

        // Document Scanner
        if (re("^(?:please\\s+)?(?:open\\s+|launch\\s+|start\\s+)?(?:document\\s+scanner|doc\\s+scanner|camscanner|scan\\s+(?:a\\s+)?(?:document|doc|page|paper))$").matches(s)) {
            return AskRecallIntent.InAppUtility(InAppUtilityKind.ScanDocument)
        }

        // Empty Bin
        if (re("^(?:please\\s+)?(?:empty|purge|clear)(?:\\s+out)?\\s+(?:all\\s+)?(?:the\\s+)?(?:bin|trash|recycle\\s+bin)$").matches(s)) {
            return AskRecallIntent.InAppUtility(InAppUtilityKind.EmptyBin)
        }

        // Backup Data
        if (re("^(?:please\\s+)?(?:create|make|export|start|run)?\\s*(?:a\\s+)?(?:backup|data\\s+backup)|(?:backup\\s+(?:my\\s+)?(?:data|recall|everything))$").matches(s)) {
            return AskRecallIntent.InAppUtility(InAppUtilityKind.CreateBackup)
        }

        return null
    }

    private fun parseFollowUpAction(input: String): AskRecallIntent? {
        val s = input.lowercase(Locale.ROOT).trim().trimEnd('.', '!', '?')

        // Pin last item / note
        if (re("^(?:please\\s+)?pin\\s+(?:that|this|the\\s+last)\\s*(?:note|item|card|one)?$").matches(s)) {
            return AskRecallIntent.FollowUp(FollowUpKind.PinLastItem)
        }
        // Unpin last item / note
        if (re("^(?:please\\s+)?unpin\\s+(?:that|this|the\\s+last)\\s*(?:note|item|card|one)?$").matches(s)) {
            return AskRecallIntent.FollowUp(FollowUpKind.UnpinLastItem)
        }
        // Lock last item / note
        if (re("^(?:please\\s+)?(?:lock|protect)\\s+(?:that|this|the\\s+last)\\s*(?:note|item|card|one)?$").matches(s)) {
            return AskRecallIntent.FollowUp(FollowUpKind.LockLastItem)
        }
        // Append to last note: "append to that note: buy milk" / "add to that note: buy milk"
        re("^(?:please\\s+)?(?:append|add)\\s+to\\s+(?:that|the\\s+same|the\\s+last)\\s+(?:note|sticky\\s+note)\\s*[:\\-]\\s*(.+)$").matchEntire(s)?.let {
            return AskRecallIntent.FollowUp(FollowUpKind.AppendToLastNote, it.groupValues[1].trim())
        }
        // Conversational append: "also add milk" / "and add milk" / "milk bhi add karo"
        re("^(?:also\\s+add|and\\s+add|add\\s+also)\\s+(.+?)(?:\\s+as\\s+well|\\s+too)?$").matchEntire(s)?.let {
            return AskRecallIntent.FollowUp(FollowUpKind.AppendToLastNote, it.groupValues[1].trim())
        }
        re("^(.+?)\\s+bhi\\s+(?:add|likh)\\s*(?:karo|do)?$").matchEntire(s)?.let {
            return AskRecallIntent.FollowUp(FollowUpKind.AppendToLastNote, it.groupValues[1].trim())
        }

        // Conversational search result selection: "the second one", "open that", "the first one", "open the 2nd one"
        re("^(?:open\\s+)?(?:the\\s+)?(first|second|third|fourth|fifth|1st|2nd|3rd|4th|5th|that|it)(?:\\s+one)?$").matchEntire(s)?.let { m ->
            val ord = m.groupValues[1]
            val idx = when (ord) {
                "first", "1st", "that", "it" -> 0
                "second", "2nd" -> 1
                "third", "3rd" -> 2
                "fourth", "4th" -> 3
                "fifth", "5th" -> 4
                else -> 0
            }
            return AskRecallIntent.FollowUp(FollowUpKind.OpenSearchResult, idx.toString())
        }

        // Reschedule reminder follow-up: "make it 5pm instead" / "change time to 5pm" / "move it to 5pm"
        re("^(?:make\\s+it|change\\s+(?:the\\s+)?time\\s+to|reschedule\\s+to|move\\s+it\\s+to)\\s+(.+?)(?:\\s+instead)?$").matchEntire(s)?.let { m ->
            return AskRecallIntent.FollowUp(FollowUpKind.RescheduleLastReminder, m.groupValues[1].trim())
        }

        // Snooze follow-up: "snooze that", "snooze it", "snooze that by 1 hour", "snooze it by 30 mins"
        re("^(?:snooze\\s+(?:that|it|this))(?:\\s+by\\s+(\\d+)\\s*(?:mins?|minutes?|hours?|hrs?))?$").matchEntire(s)?.let { m ->
            val rawTime = m.groupValues.getOrNull(1)
            val mins = if (rawTime.isNullOrBlank()) 10 else {
                val num = rawTime.toIntOrNull() ?: 10
                if (s.contains("hour") || s.contains("hr")) num * 60 else num
            }
            return AskRecallIntent.FollowUp(FollowUpKind.SnoozeLastReminder, mins.toString())
        }

        return null
    }

    private val whichFileMentionsRegex = re("^(?:which|what)\\s+(?:file|document|pdf|scan)\\s+(?:mentions?|has|contains?|includes?)\\s+(?:the\\s+)?(.+?)[.?]*$")
    private val fileQuestionRegex = re("^(?:what(?:'s|\\s+is)\\s+the|which\\s+(?:file|document|pdf|scan)\\s+(?:mentions?|has|contains?|includes?)|find\\s+the|tell\\s+me\\s+the)\\s+(?:the\\s+)?(policy\\s*(?:number|no\\.?|num\\.?|#)?|account\\s*(?:number|no\\.?|num\\.?|#)?|invoice\\s*(?:number|no\\.?|num\\.?|#)?|order\\s*(?:number|no\\.?|num\\.?|#)?|id\\s*(?:number|no\\.?|num\\.?|#)?|passport\\s*(?:number|no\\.?|num\\.?|#)?|licen[sc]e\\s*(?:number|no\\.?|num\\.?|#)?|due\\s+date|expiry\\s+date|expiration\\s+date|date)(?:\\s+(?:on|in|from|inside|of)\\s+(?:my\\s+|the\\s+)?(.+?))?[.?]*$")

    internal fun parseFileQuestion(input: String): AskRecallIntent.FileQuestion? {
        val clean = input.trim().trimEnd('.', '?', '!')
        whichFileMentionsRegex.matchEntire(clean)?.let { m ->
            val target = m.groupValues[1].trim()
            val fileHint = if (re("\\b(?:pdf|document|file|scan)\\b").containsMatchIn(target)) {
                words(target).joinToString(" ").ifBlank { null }
            } else null
            return AskRecallIntent.FileQuestion(field = target, fileHint = fileHint, rawQuestion = input)
        }
        fileQuestionRegex.matchEntire(clean)?.let { m ->
            val field = m.groupValues[1].trim()
            val rawHint = m.groupValues.getOrNull(2)?.trim()?.ifBlank { null }
            val cleanHint = rawHint?.replace(re("(?i)\\b(?:my|the|a|an|file|pdf|document|scan)\\b"), " ")?.trim()?.ifBlank { null }
            return AskRecallIntent.FileQuestion(field = field, fileHint = cleanHint, rawQuestion = input)
        }
        return null
    }

    fun isTextExtractionRequest(input: String) = re("\\b(?:extract|get|read|recognize|ocr)\\b.{0,50}\\b(?:all\\s+the\\s+)?text\\b.{0,50}\\b(?:from|in|on|inside)\\b.{0,24}\\b(?:(?:this|the|attached|selected|latest)\\s+)?(?:image|picture|photo|screenshot)\\b")
        .containsMatchIn(input.trim())

    private val reminderListRequest = re("^(?:(?:list|show|open|view|see|check)(?: me)? (?:all |my |active |upcoming |all active |all upcoming |my active |my upcoming )?reminders?|what are (?:all )?my (?:active |upcoming )?reminders?|what reminders do i have|do i have (?:any )?(?:active |upcoming )?reminders?)$")
    private val listMemoryRequest = re("^(?:what do you remember about (?:my )?(?:preferences|memories|me)|what are my (?:echo )?(?:preferences|memories)|(?:show|list)(?: my)? (?:echo )?(?:preferences|memories))$")
    private val clearMemoryRequest = re("^(?:clear|delete|forget)(?: all)? (?:my )?(?:echo )?(?:memories|preferences)$")
    private val forgetMemoryRequest = re("^(?:forget|delete|remove)(?: that)? (?:my |the )?(?:echo )?(?:preference|memory)(?: (?:about|for|that) (.*))?$")
    private val forgetPreferenceRequest = re("^(?:forget|delete|remove)(?: that)? (I (?:prefer|like|want|need) .+)$")
    private val rememberThatRequest = re("^(?:please\\s+)?remember\\s+that\\s+(.+)$")
    private val rememberPreferenceRequest = re("^(?:please\\s+)?remember\\s+(I\\s+(?:prefer|like|want|need)\\b.+|my\\s+preference\\b.+)$")

    /** Offer choices only for the same ambiguous bare-hour syntax recognized by ReminderParser. */
    fun timeChoices(intent: AskRecallIntent.CreateReminder): List<Pair<String, String>> {
        if (intent.parsed.problem?.contains("AM or PM") != true) return emptyList()
        val match = re("\\bat\\s+(\\d{1,2})\\b(?!\\s*(?:am|pm)|:)").find(intent.input) ?: return emptyList()
        val hour = match.groupValues[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return emptyList()
        return listOf("AM", "PM").map { suffix -> "$hour $suffix" to intent.input.replaceRange(match.range, "at $hour$suffix") }
    }

    fun resultIndex(input: String): Int? {
        val clean = input.trim().trimEnd('.', '!', '?')
        val ordinal = re("^(?:(?:open|show|view|select|pick)(?:\\s+me)?|tell\\s+me\\s+more\\s+about|more\\s+about|what\\s+about)?\\s*(?:the\\s+)?(first|1st|second|2nd|third|3rd|fourth|4th|fifth|5th|[1-5])(?:\\s+(?:one|result|item|match))?$")
            .matchEntire(clean)
        val numbered = re("^(?:open|show|view|select|pick)(?:\\s+me)?\\s+(?:the\\s+)?(?:result\\s+|item\\s+|#)?([1-5])(?:\\s+(?:one|result|item|match))?$")
            .matchEntire(clean)
        // Require a verb if it's a bare digit (so typing "2" alone isn't hijacked unless it says "open 2" or "the second one")
        if (ordinal != null && !re("^(?:open|show|view|select|pick|tell|more|what|the\\s+|first|1st|second|2nd|third|3rd|fourth|4th|fifth|5th)").containsMatchIn(clean)) {
            return null
        }
        val match = ordinal ?: numbered ?: return null
        val position = when (match.groupValues[1].lowercase(Locale.ROOT)) {
            "first", "1st" -> 1
            "second", "2nd" -> 2
            "third", "3rd" -> 3
            "fourth", "4th" -> 4
            "fifth", "5th" -> 5
            else -> match.groupValues[1].toIntOrNull() ?: return null
        }
        return position - 1
    }

    private val unrecognizedCardSavePattern = re(
        "^(?:(?:please|can\\s+you|could\\s+you|would\\s+you|will\\s+you|i\\s+want\\s+to|i\\s+would\\s+like\\s+to|i['’]d\\s+like\\s+to)\\s+)*" +
            "(?:save|add|put|keep|store|log|record|write)\\s+.+?\\s+(?:to|into)\\s+" +
            "(?:my\\s+|the\\s+|a\\s+|an\\s+)?[\\p{L}\\p{N}][\\p{L}\\p{N}\\s'’-]{0,30}\\s+(?:card|cards|folder|collection|library)[.!?]*$"
    )

    private fun isUnrecognizedCardSaveAttempt(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.contains(';') || re("\\b(?:if|when|unless|because|while)\\b").containsMatchIn(trimmed)) return false
        return unrecognizedCardSavePattern.matches(trimmed)
    }

    private val contractionWords = re(
        "\\b(?:(?:i|you|we|they|he|she|it|that|there|here|what|where|when|who|how|let)'(?:m|re|ve|d|ll|s)|" +
            "(?:isn|aren|wasn|weren|don|doesn|didn|can|couldn|won|wouldn|shouldn|haven|hasn|hadn|mustn|mightn|needn|shan|ain)'t)\\b"
    )
    private val trailingClitic = re("'(?:s|ve|re|ll|d|m)\\b")

    private val filler = setOf(
        "where", "did", "i", "put", "keep", "kept", "leave", "left", "store", "stored", "is", "are", "my", "the", "a", "an",
        "me", "find", "show", "search", "open", "view", "see", "list", "check", "look", "up", "for", "about", "in", "on", "of",
        "what", "was", "s", "when", "does", "do", "it", "expire", "expires", "expiration", "information", "details", "saved",
        "save", "please", "that", "which", "this", "with", "containing", "contains", "contain", "including", "include",
        "includes", "has", "have", "mentioned", "earlier", "before", "all", "can", "you", "any",
    )
    fun words(text: String, categoryPattern: String? = null): List<String> {
        val withoutCategory = if (categoryPattern == null) text else re("\\b(?:$categoryPattern)\\b").replace(text, " ")
        val normalizedApostrophes = withoutCategory.lowercase(Locale.ROOT).replace(Regex("[’‘ʼ`]"), "'")
        val withoutContractions = trailingClitic.replace(contractionWords.replace(normalizedApostrophes, " "), "")
        return re("[\\p{L}\\p{N}\\p{M}]+").findAll(withoutContractions).map { it.value }.filter { it !in filler }.distinct().toList()
    }
}
