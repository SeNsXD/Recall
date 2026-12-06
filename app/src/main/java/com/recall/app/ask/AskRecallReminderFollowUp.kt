package com.recall.app.ask

import com.recall.app.reminders.ReminderParser
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface ReminderFollowUpOutcome {
    data class Updated(val intent: AskRecallIntent.CreateReminder) : ReminderFollowUpOutcome
    data class Clarification(val prompt: String) : ReminderFollowUpOutcome
    data object Cancelled : ReminderFollowUpOutcome
    data object Replaced : ReminderFollowUpOutcome
    data object None : ReminderFollowUpOutcome
}

/** Per-Ask-Recall-session context for correcting or completing a reminder in short-term chat memory. */
class AskRecallReminderFollowUp {
    var pending: AskRecallIntent.CreateReminder? = null
        private set

    fun begin(intent: AskRecallIntent.CreateReminder) {
        pending = intent
    }

    fun resolve(input: String, clock: Clock = Clock.systemDefaultZone()): ReminderFollowUpOutcome {
        val active = pending ?: return ReminderFollowUpOutcome.None
        val rawReply = input.trim().trimEnd('.', '!', '?')
        var reply = correctionPattern.matchEntire(rawReply)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
            ?: actuallyPattern.matchEntire(rawReply)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
            ?: rawReply
        reply = reply.replace(trailingInsteadPattern, "").trim()
        if (cancelPattern.matches(reply)) {
            pending = null
            return ReminderFollowUpOutcome.Cancelled
        }
        if (replacementPattern.containsMatchIn(reply) || reply.length > 80) {
            pending = null
            return ReminderFollowUpOutcome.Replaced
        }

        // If the user replies with a bare hour like "make it 8 instead" or "8", infer AM/PM from the prior time if known (or default PM for 1..8, AM for 9..11).
        bareHourPattern.matchEntire(reply)?.let { m ->
            val hour = m.groupValues[1].toIntOrNull()
            val minutePart = m.groupValues[2].takeIf { it.isNotBlank() }?.let { ":$it" }.orEmpty()
            if (hour != null && hour in 1..12) {
                val priorHour = active.parsed.time?.hour
                val suffix = when {
                    priorHour != null && priorHour >= 12 -> "pm"
                    priorHour != null -> "am"
                    hour in 1..8 -> "pm"
                    else -> "am"
                }
                reply = "$hour$minutePart $suffix"
            }
        }

        val cleanBaseTitle = active.parsed.title
            .replace(vagueTimeWords, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Case 1: The pending reminder had no title yet (e.g., "Remind me tomorrow at 6pm"), and the user just supplied the title.
        if (cleanBaseTitle.isBlank()) {
            val combinedTitle = buildString {
                append("Remind me to ").append(reply)
                if (active.parsed.dateSpecified && active.parsed.date != null) {
                    append(" on ").append(active.parsed.date.format(DateTimeFormatter.ofPattern("MMMM d yyyy", Locale.ENGLISH)))
                }
                if (active.parsed.timeSpecified && active.parsed.time != null) {
                    append(" at ").append(active.parsed.time)
                }
            }
            val parsedWithTitle = ReminderParser.parse(combinedTitle, clock)
            if (parsedWithTitle.title.isNotBlank()) {
                val updated = AskRecallIntent.CreateReminder(combinedTitle, parsedWithTitle)
                pending = updated
                return ReminderFollowUpOutcome.Updated(updated)
            }
        }

        val probe = ReminderParser.parse("Remind me to $cleanBaseTitle $reply", clock)
        if (!probe.dateSpecified && !probe.timeSpecified || !probe.title.equals(cleanBaseTitle, ignoreCase = true)) {
            return ReminderFollowUpOutcome.Clarification("Please give a specific date or time, or say cancel.")
        }

        val combined = buildString {
            append("Remind me to ")
            append(cleanBaseTitle)
            when {
                probe.dateSpecified && !probe.timeSpecified -> active.parsed.time?.let { append(" at ").append(it) }
                probe.timeSpecified && !probe.dateSpecified && active.parsed.dateSpecified -> {
                    active.parsed.date?.let {
                        append(" on ").append(it.format(DateTimeFormatter.ofPattern("MMMM d yyyy", Locale.ENGLISH)))
                    }
                }
            }
            append(' ').append(reply)
        }
        val updated = AskRecallIntent.CreateReminder(combined, ReminderParser.parse(combined, clock))
        pending = updated
        return ReminderFollowUpOutcome.Updated(updated)
    }

    fun clear() {
        pending = null
    }

    fun markSaved() {
        pending = null
    }

    private companion object {
        val cancelPattern = Regex("^(?:cancel(?:\\s+(?:the\\s+|that\\s+)?reminder)?|never\\s*mind|stop|forget it)$", RegexOption.IGNORE_CASE)
        val correctionPattern = Regex("^(?:actually\\s*[,;:]?\\s*)?(?:make (?:it|that)|change (?:it|that|the reminder|the time) to|set (?:it|that|the reminder) to|move (?:it|that) to|update (?:it|that) to|how about|let's do)\\s+(.+)$", RegexOption.IGNORE_CASE)
        val actuallyPattern = Regex("^(?:actually|wait|sorry|oops|no)\\s*[,;:]?\\s+(?:at\\s+)?(.+)$", RegexOption.IGNORE_CASE)
        val trailingInsteadPattern = Regex("\\s+(?:instead|please|now|then)$", RegexOption.IGNORE_CASE)
        val bareHourPattern = Regex("^(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?$", RegexOption.IGNORE_CASE)
        val vagueTimeWords = Regex("\\b(?:in the\\s+)?(?:evening|afternoon|later|sometime)\\b", RegexOption.IGNORE_CASE)
        val replacementPattern = Regex("^(?:find|search|show|open|save|remember|note|set|create|add|remind me|don't let me forget|alert me|delete|remove|i\\s+(?:kept|put|left|stored))\\b", RegexOption.IGNORE_CASE)
    }
}
