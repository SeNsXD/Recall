package com.recall.app.ask

import com.recall.app.data.local.ReminderEntity
import com.recall.app.reminders.ReminderParser
import java.time.Clock
import java.util.Locale

enum class ReminderActionKind { Delete, Snooze, Reschedule }

/**
 * A request to change a reminder that already exists. [query] names it (null means "the next one").
 * [deltaMinutes] is how far to push it back, [newAt] the new absolute time. [problem] is set when the request
 * can't be carried out as written and the chat should explain why instead of acting.
 */
data class ReminderActionRequest(
    val kind: ReminderActionKind,
    val query: String? = null,
    val deltaMinutes: Long? = null,
    val newAt: Long? = null,
    val problem: String? = null,
)

sealed interface ReminderMatch {
    data class One(val reminder: ReminderEntity) : ReminderMatch
    data class Many(val reminders: List<ReminderEntity>) : ReminderMatch
    data object None : ReminderMatch
}

/**
 * Understands "cancel my dentist reminder", "snooze my reminder by 30 minutes", "postpone the gym reminder to
 * tomorrow" and "move my dentist reminder to Friday 5pm". Nothing here changes data: the chat shows what it found
 * and waits for a confirmation first. No Android dependencies.
 */
object AskRecallReminderActions {
    private fun re(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private val wordPattern = Regex("[\\p{L}\\p{N}]+")
    private fun words(text: String) = wordPattern.findAll(text.lowercase(Locale.ROOT)).map { it.value }.toList()

    private val deleteVerb = re("^(?:please )?(?:cancel|delete|remove|clear|drop|scrap|turn off|disable)\\b(.*)$")
    private val snoozeVerb = re("^(?:please )?(snooze|postpone|delay|defer|push back|push)\\b(.*)$")
    private val moveVerb = re("^(?:please )?(?:reschedule|move|shift|change|edit|update)\\b(.*)$")
    private val fillers = setOf(
        "my", "the", "a", "an", "that", "this", "next", "upcoming", "first", "reminder", "reminders", "about", "for", "to",
        "of", "called", "named", "by", "please", "it", "one", "back", "till", "until", "on", "at", "in", "tomorrow",
    )
    private val duration = re(
        "\\b(?:(?:by|for)\\s+)?(\\d+|(?:an?|one|two|three|four|five|six|half an?)(?=\\s))\\s*(minutes?|mins?|hours?|hrs?|days?)\\b",
    )

    private fun amount(word: String): Double = when (word.lowercase(Locale.ROOT)) {
        "a", "an", "one" -> 1.0
        "two" -> 2.0
        "three" -> 3.0
        "four" -> 4.0
        "five" -> 5.0
        "six" -> 6.0
        "half a", "half an" -> 0.5
        else -> word.toDoubleOrNull() ?: 0.0
    }

    private fun query(text: String): String? =
        words(text).filter { it !in fillers }.joinToString(" ").ifBlank { null }

    /** [text] is the person's message in lower case. Null means it isn't about changing a reminder. */
    fun parse(text: String, clock: Clock = Clock.systemDefaultZone()): ReminderActionRequest? {
        val input = text.trim().trimEnd('.', '!', '?')
        val mentionsReminder = re("\\breminders?\\b").containsMatchIn(input)

        deleteVerb.matchEntire(input)?.let { match ->
            val rest = match.groupValues[1]
            if (!mentionsReminder) return null
            if (re("\\ball\\b").containsMatchIn(rest))
                return ReminderActionRequest(ReminderActionKind.Delete, problem = "I remove one reminder at a time so nothing goes by mistake. Which one should I remove?")
            return ReminderActionRequest(ReminderActionKind.Delete, query(rest))
        }

        snoozeVerb.matchEntire(input)?.let { match ->
            val verb = match.groupValues[1].lowercase(Locale.ROOT)
            val rest = match.groupValues[2]
            if (verb != "snooze" && !mentionsReminder) return null
            var remainder = rest
            var minutes: Long? = null
            duration.find(rest)?.let { found ->
                val unit = found.groupValues[2].lowercase(Locale.ROOT)
                val unitMinutes = when {
                    unit.startsWith("h") -> 60.0
                    unit.startsWith("d") -> 1440.0
                    else -> 1.0
                }
                minutes = Math.round(amount(found.groupValues[1]) * unitMinutes)
                remainder = rest.removeRange(found.range)
            }
            if (minutes == null && re("\\btomorrow\\b").containsMatchIn(rest)) minutes = 1440L
            val delta = minutes ?: if (verb == "snooze") 10L else 60L
            if (delta <= 0L) return ReminderActionRequest(ReminderActionKind.Snooze, problem = "Tell me how long to push it back, for example “snooze my reminder by 30 minutes”.")
            if (delta > 60L * 24L * 30L) return ReminderActionRequest(ReminderActionKind.Snooze, problem = "That's too far ahead to push a reminder back. Try a shorter time, or name a new date.")
            return ReminderActionRequest(ReminderActionKind.Snooze, query(remainder), deltaMinutes = delta)
        }

        moveVerb.matchEntire(input)?.let { match ->
            if (!mentionsReminder) return null
            val split = re("^(.*)\\b(?:to|until|till|for)\\s+(.+)$").matchEntire(match.groupValues[1].trim()) ?: return null
            val target = split.groupValues[1]
            val whenText = split.groupValues[2].trim().replace(re("\\s+instead$"), "")
            val parsed = ReminderParser.parse("Remind me to check $whenText", clock)
            val newAt = parsed.scheduledAt
            if (parsed.problem != null || newAt == null)
                return ReminderActionRequest(ReminderActionKind.Reschedule, query(target), problem = "Tell me the new date and time, for example “move my dentist reminder to tomorrow at 5pm”.")
            return ReminderActionRequest(ReminderActionKind.Reschedule, query(target), newAt = newAt)
        }
        return null
    }

    /** Finds the upcoming reminder the person means. Several matches are listed back instead of guessing. */
    fun resolve(query: String?, reminders: List<ReminderEntity>, now: Long): ReminderMatch {
        val active = activeAskReminders(reminders, now)
        if (active.isEmpty()) return ReminderMatch.None
        if (query == null) return ReminderMatch.One(active.first())
        val tokens = words(query)
        if (tokens.isEmpty()) return ReminderMatch.One(active.first())
        val strict = active.filter { r -> tokens.all { it in r.title.lowercase(Locale.ROOT) } }
        val hits = strict.ifEmpty { active.filter { r -> tokens.any { it in r.title.lowercase(Locale.ROOT) } } }
        return when {
            hits.isEmpty() -> ReminderMatch.None
            hits.size == 1 -> ReminderMatch.One(hits.single())
            else -> ReminderMatch.Many(hits.take(4))
        }
    }
}
