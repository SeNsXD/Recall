package com.recall.app.ask

import com.recall.app.reminders.ReminderParser
import java.time.Clock

sealed interface ContextualItemResolution {
    data class TargetFound(val item: AskRecallResult) : ContextualItemResolution
    data class Ambiguous(val message: String, val candidates: List<AskRecallResult> = emptyList()) : ContextualItemResolution
    data class MissingContext(val message: String) : ContextualItemResolution
}

/** Small, bounded follow-up resolver for the active Echo session; it never stores conversation text on disk. */
object AskRecallContext {
    private val screenshotReference = Regex(
        "^(?:find|show|search for|open)(?: me)? (?:that |the |my )?screenshot(?: I (?:mentioned|showed|sent)(?: earlier| before)?)?[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val extractedNoteReference = Regex(
        "^(?:save|keep|remember|add) (?:this|that|it|the extracted text|this information|that information) (?:as )?(?:a )?note[.!?]*$|^turn (?:this|that|it|the extracted text) into a note[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val reminderReference = Regex(
        "^(?:remind me|don'?t let me forget|alert me|set a reminder) (?:about|for|to check) (?:this|that|it)(?:\\s+(.+))?[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val singleResultReference = Regex(
        "^(?:(?:open|show|view)(?: me)? (?:it|that|this)|tell me more about (?:it|that|this))[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val deleteReference = Regex(
        "^(?:please\\s+)?(?:delete|remove|trash|cancel)\\s+(?:that|this|it|the\\s+last\\s+one)[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val editReference = Regex(
        "^(?:please\\s+)?(?:edit|change|update|modify)\\s+(?:that|this|it|the\\s+last\\s+one)[.!?]*$",
        RegexOption.IGNORE_CASE,
    )

    /** Carry the previous query into a screenshot reference without broadening its item terms. */
    fun screenshotSearch(input: String, previous: AskRecallIntent.Search?): AskRecallIntent? {
        if (!screenshotReference.matches(input.trim())) return null
        return previous?.copy(category = "Screenshots", cardId = null)
            ?: AskRecallIntent.Unknown("Which screenshot do you mean? Search for a detail from it first.")
    }

    /** The user must still review and confirm this as a new note. */
    fun extractedTextNote(input: String, extractedText: String?): AskRecallIntent.SaveText? {
        if (extractedText.isNullOrBlank() || !extractedNoteReference.matches(input.trim())) return null
        return AskRecallIntent.SaveText(extractedText, "Notes")
    }

    fun isSingleResultReference(input: String): Boolean = singleResultReference.matches(input.trim())

    fun isDeleteReference(input: String): Boolean = deleteReference.matches(input.trim())

    fun isEditReference(input: String): Boolean = editReference.matches(input.trim())

    /** Resolve a referential reminder only when the last open result or search is unambiguous. */
    fun reminderAboutReference(input: String, resultTitle: String?, clock: Clock = Clock.systemDefaultZone()): AskRecallIntent? {
        val match = reminderReference.matchEntire(input.trim()) ?: return null
        val title = resultTitle?.trim()?.takeIf(String::isNotBlank)
            ?: return AskRecallIntent.Unknown("Which saved item should I remind you about? Open one result or name the item.")
        val datePhrase = match.groupValues.getOrNull(1).orEmpty()
        val parsed = ReminderParser.parse("Remind me to check $title $datePhrase".trim(), clock)
        return AskRecallIntent.CreateReminder("Remind me to check $title $datePhrase".trim(), parsed)
    }

    /**
     * Resolves an item delete/edit request safely.
     * When [action] is a referential command like "delete that" with no earlier session context, it NEVER guesses or
     * falls back to arbitrary Library documents — it returns [ContextualItemResolution.MissingContext].
     */
    fun resolveItemTarget(
        action: AskRecallIntent.ItemAction,
        lastTargetKey: String?,
        lastSearchResults: List<AskRecallResult>,
        unlockedDocs: List<AskRecallResult>,
    ): ContextualItemResolution {
        val verb = if (action.kind == ItemActionKind.Delete) "remove" else "edit"
        return when {
            action.resultIndex != null -> {
                val item = lastSearchResults.getOrNull(action.resultIndex)
                if (item != null) ContextualItemResolution.TargetFound(item)
                else ContextualItemResolution.MissingContext("I don't have that recent result to $verb. Search first or name the item.")
            }
            !action.query.isNullOrBlank() -> {
                val terms = AskRecallIntentRouter.words(action.query)
                val matches = AskRecallSearch.match(AskRecallIntent.Search(terms, action.category), unlockedDocs)
                when {
                    matches.isEmpty() -> ContextualItemResolution.MissingContext("I couldn't find an unlocked item matching “${action.query}”.")
                    matches.size == 1 -> ContextualItemResolution.TargetFound(matches.single())
                    else -> ContextualItemResolution.Ambiguous(
                        "More than one item matches “${action.query}”. Which one did you mean?",
                        matches.take(4)
                    )
                }
            }
            else -> {
                val fromKey = lastTargetKey?.let { key -> unlockedDocs.firstOrNull { it.key == key } }
                when {
                    fromKey != null -> ContextualItemResolution.TargetFound(fromKey)
                    lastSearchResults.size == 1 -> ContextualItemResolution.TargetFound(lastSearchResults.single())
                    lastSearchResults.size > 1 -> ContextualItemResolution.Ambiguous(
                        "More than one recent result is shown. Which one did you mean?",
                        lastSearchResults.take(4)
                    )
                    else -> ContextualItemResolution.MissingContext(
                        "Which item should I $verb? Search for it first or name the item.",
                    )
                }
            }
        }
    }
}
