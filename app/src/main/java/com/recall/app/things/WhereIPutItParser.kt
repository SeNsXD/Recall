package com.recall.app.things

import com.recall.app.reminders.ParsedReminder
import com.recall.app.reminders.ReminderParser
import java.time.Clock
import java.time.LocalDate
import java.util.Locale

data class ParsedStoredItem(
    val item: String?,
    val location: String?,
    val storedOn: LocalDate,
    // Descriptive storage time, never an alarm timestamp (even when it says "8pm").
    val storedTimeText: String? = null,
    val reminderText: String? = null,
    val reminder: ParsedReminder? = null,
    val problem: String? = null,
) {
    val missingItem: Boolean get() = item == null
    val missingLocation: Boolean get() = location == null
}

/** Conservative English location statements. All notification date/time parsing belongs to ReminderParser. */
object WhereIPutItParser {
    private fun re(value: String) = Regex(value, RegexOption.IGNORE_CASE)
    fun parse(input: String, clock: Clock = Clock.systemDefaultZone()): ParsedStoredItem {
        val requests = re("\\bremind\\s+me\\b").findAll(input).toList()
        val request = requests.firstOrNull()
        var statement = (request?.let { input.substring(0, it.range.first) } ?: input)
            .trim().trimEnd(',', '.', ';').replace(re("\\s+and$"), "").trim()
        var problem: String? = null
        val negated = re("\\b(?:don't|do not|never|not to|no need to)(?:\\s+ever)?\\s+remind\\s+me\\b").containsMatchIn(input)
        if (negated || requests.size > 1) problem = "Please describe one item and one optional reminder, or use Edit details."
        val reminderText = request?.takeUnless { negated }?.let { input.substring(it.range.first).trim() }
        val reminder = reminderText?.let { ReminderParser.parse(it, clock) }
        var storedOn = LocalDate.now(clock)
        var storedTime: String? = null
        val days = re("\\b(today|yesterday)\\b").findAll(statement).toList()
        if (days.size > 1) problem = "Choose one stored date in Edit details."
        days.firstOrNull()?.let {
            if (it.value.equals("yesterday", true)) storedOn = storedOn.minusDays(1)
        }
        statement = re("\\b(today|yesterday)\\b").replace(statement, " ").trim()
        val time = re("\\s+at\\s+(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?)\\s*[.!]?$").find(statement)
        if (time != null) {
            storedTime = time.groupValues[1].trim()
            statement = statement.removeRange(time.range).trim()
        }
        if (re("\\b(tomorrow|next|last|ago|tonight)\\b|\\bon\\s+\\d").containsMatchIn(statement)) {
            problem = "Use today or yesterday for the stored date, or correct it in Edit details."
        }
        statement = statement.trim(' ', ',', '.', ';', '!')
        val action = re("^(?:I\\s+)?(?:kept|put|left|stored|placed)\\s+(.*)$").matchEntire(statement)
        val possessive = re("^(?:my|the)\\s+(.*?)\\s+(?:is|are)\\s+(.*)$").matchEntire(statement)
        var item: String? = null
        var location: String? = null
        if (action != null) {
            val body = action.groupValues[1]
            val separator = re("(?:^|\\s+)(?:in|inside|on|at)\\b\\s*").find(body)
            if (separator == null) item = clean(body)
            else {
                item = clean(body.substring(0, separator.range.first))
                location = clean(body.substring(separator.range.last + 1))
            }
        } else if (possessive != null) {
            item = clean(possessive.groupValues[1])
            val place = re("^(?:in|inside|on|at)\\s+(.*)$").matchEntire(possessive.groupValues[2])
            location = place?.groupValues?.get(1)?.let(::clean)
        }
        if (item != null && re("^(it|this|that|something|them)$").matches(item)) item = null
        if (location != null && re("^(there|here|somewhere|it)$").matches(location)) location = null
        if (location != null && re("\\s+(?:or|and then|and my|and I)\\s+").containsMatchIn(location)) {
            problem = "I couldn't identify one location. Please check Edit details."
        }
        return ParsedStoredItem(item, location, storedOn, storedTime, reminderText,
            reminder?.copy(title = item?.let { "Find $it" }.orEmpty()), problem)
    }

    private fun clean(text: String): String? = text.trim(' ', ',', '.', ';', '!')
        .replace(re("^(?:my|the|a|an)\\s+"), "")
        .trim().takeIf { it.isNotBlank() && !re("^(my|the|a|an)$").matches(it) }
        ?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
}
