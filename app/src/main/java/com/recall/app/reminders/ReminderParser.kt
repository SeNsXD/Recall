package com.recall.app.reminders

import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class ParsedReminder(
    val title: String,
    val note: String? = null,
    val date: LocalDate?,
    val time: LocalTime?,
    val scheduledAt: Long?,
    val missingDate: Boolean = date == null,
    val missingTime: Boolean = time == null,
    val problem: String? = null,
    val explanation: String? = null,
    val dateSpecified: Boolean = false,
    val timeSpecified: Boolean = false,
    val repeat: ReminderRepeat? = null,
)

/** English reminders: one-time, or custom repeat rules. No persistence and no Android dependencies.
 * Explicit clock times without a date mean today; past times never roll forward.
 * Month/day dates without a year mean the current year. "Next Monday" is strictly future.
 */
object ReminderParser {
    val morningTime: LocalTime = LocalTime.of(9, 0)
    private fun pattern(value: String) = Regex(value, RegexOption.IGNORE_CASE)
    private val months = Month.values().associateBy { it.name.lowercase(Locale.ROOT).take(3) }
    private val monthNames = "January|February|March|April|May|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec"

    fun parse(input: String, clock: Clock = Clock.systemDefaultZone()): ParsedReminder {
        val now = clock.instant()
        val today = LocalDate.now(clock)
        val numbers = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3,
            "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8,
            "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12)
        val normalized = pattern("(?<![\\p{L}])([ap])\\s*\\.?\\s*m\\.?(?![\\p{L}])")
            .replace(input.trim()) { it.groupValues[1].lowercase(Locale.ROOT) + "m" }
        var remaining = pattern("\\bin\\s+(a|an|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)\\s+(minutes?|mins?|hours?|hrs?|days?|weeks?)\\b")
            .replace(normalized) { "in ${numbers.getValue(it.groupValues[1].lowercase(Locale.ROOT))} ${it.groupValues[2]}" }
        var problem: String? = null
        var explanation: String? = null
        var date: LocalDate? = null
        var time: LocalTime? = null
        var instant: Long? = null
        var dateCount = 0
        var timeCount = 0
        var dateSpecified = false
        var timeSpecified = false
        fun consume(regex: Regex, action: (MatchResult) -> Unit) {
            val matches = regex.findAll(remaining).toList()
            matches.forEach(action)
            remaining = regex.replace(remaining, " ")
        }
        fun reject(message: String) { if (problem == null) problem = message }
        fun setDate(value: LocalDate) { date = value; dateCount++ }
        fun setTime(value: LocalTime) { time = value; timeCount++ }

        var repeat: ReminderRepeat? = null
        var endCondition: ReminderRepeat.EndCondition? = null

        // End condition: "until 30 Dec", "until December 30th", etc.
        consume(pattern("\\buntil\\s+(?:($monthNames)\\s+(\\d{1,2})(?:st|nd|rd|th)?|(\\d{1,2})(?:st|nd|rd|th)?\\s+($monthNames))(?:,?\\s+(\\d{4}))?\\b")) { m ->
            val month = (m.groupValues[1].ifEmpty { m.groupValues[4] }).lowercase(Locale.ROOT).take(3)
            val day = m.groupValues[2].ifEmpty { m.groupValues[3] }.toInt()
            val year = m.groupValues[5].toIntOrNull() ?: today.year
            val uDate = runCatching { LocalDate.of(year, months.getValue(month), day) }.getOrNull()
            if (uDate != null) {
                val finalDate = if (m.groupValues[5].isEmpty() && uDate.isBefore(today)) uDate.plusYears(1) else uDate
                endCondition = ReminderRepeat.EndCondition.UntilDate(finalDate)
            }
        }
        consume(pattern("\\b(?:for|after)\\s+(\\d+)\\s+times?\\b")) { m ->
            m.groupValues[1].toIntOrNull()?.let { count ->
                if (count > 0) endCondition = ReminderRepeat.EndCondition.AfterOccurrences(count)
            }
        }

        if (pattern("\\b(UTC|GMT|EST|EDT|PST|PDT|IST|CST|CET)\\b").containsMatchIn(remaining)) {
            reject("Choose the date and time in your device's local timezone using Edit details.")
        }
        consume(pattern("\\bin\\s+(\\d+)\\s*(minutes?|mins?|hours?|hrs?|days?|weeks?)\\b")) { m ->
            dateSpecified = true
            timeSpecified = true
            val amount = m.groupValues[1].toLongOrNull()
            val unitWord = m.groupValues[2].lowercase(Locale.ROOT)
            val factor = when {
                unitWord.startsWith("h") -> 3600L
                unitWord.startsWith("d") -> 86400L
                unitWord.startsWith("w") -> 7L * 86400L
                else -> 60L
            }
            val target = runCatching {
                now.plusSeconds(Math.multiplyExact(amount ?: -1, factor)).also {
                    it.toEpochMilli()
                    it.atZone(clock.zone)
                }
            }.getOrNull()
            if (amount == null || amount <= 0 || target == null) reject("Choose a valid amount of time in the future.")
            else {
                val local = target.atZone(clock.zone)
                setDate(local.toLocalDate()); setTime(local.toLocalTime())
                instant = target.toEpochMilli()
            }
        }

        // "every 2 weeks", "every 3 days", "every 6 months", "every 2 years"
        consume(pattern("\\bevery\\s+(\\d+)\\s+(days?|weeks?|months?|years?)\\b")) { m ->
            val count = m.groupValues[1].toIntOrNull()
            val unitWord = m.groupValues[2].lowercase(Locale.ROOT)
            val unit = when {
                unitWord.startsWith("day") -> ReminderRepeat.IntervalUnit.Days
                unitWord.startsWith("week") -> ReminderRepeat.IntervalUnit.Weeks
                unitWord.startsWith("year") -> ReminderRepeat.IntervalUnit.Years
                else -> ReminderRepeat.IntervalUnit.Months
            }
            if (count == null || count < 1) reject("Choose how often it should repeat, at least every 1.")
            else {
                dateSpecified = true
                repeat = ReminderRepeat.Interval(count, unit, endCondition)
                setDate(today)
            }
        }

        // "every weekday" / "weekdays" repeat. A bare "weekday" is not a repeat.
        consume(pattern("\\b(?:every\\s+weekdays?|weekdays)\\b")) {
            dateSpecified = true
            repeat = ReminderRepeat.DaysOfWeek(ReminderRepeat.WEEKDAY_SET, endCondition)
            val firstDay = if (today.dayOfWeek in ReminderRepeat.WEEKDAY_SET) today else today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            setDate(firstDay)
        }

        // "every weekend" / "weekends" repeat. "this weekend" is one Saturday/Sunday, not a repeat.
        consume(pattern("\\b(?:every\\s+weekends?|weekends)\\b")) {
            dateSpecified = true
            repeat = ReminderRepeat.DaysOfWeek(ReminderRepeat.WEEKEND_SET, endCondition)
            val firstDay = if (today.dayOfWeek in ReminderRepeat.WEEKEND_SET) today else today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
            setDate(firstDay)
        }

        consume(pattern("\\b(?:this\\s+)?weekend\\b")) {
            dateSpecified = true
            val firstDay = if (today.dayOfWeek in ReminderRepeat.WEEKEND_SET) today
            else today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
            setDate(firstDay)
        }

        // "every Mon Wed Fri", "every Monday, Wednesday and Friday"
        consume(pattern("\\bevery\\s+((?:(?:Mon(?:day)?|Tue(?:sday)?|Wed(?:nesday)?|Thu(?:rsday)?|Fri(?:day)?|Sat(?:urday)?|Sun(?:day)?)(?:[\\s,]+(?:and\\s+)?|[\\s,]+)?)+)\\b")) { m ->
            val daysText = m.groupValues[1]
            val dayNames = Regex("(Mon(?:day)?|Tue(?:sday)?|Wed(?:nesday)?|Thu(?:rsday)?|Fri(?:day)?|Sat(?:urday)?|Sun(?:day)?)", RegexOption.IGNORE_CASE)
                .findAll(daysText).map { it.value.take(3).uppercase(Locale.ROOT) }.toList()
            val parsedDays = dayNames.mapNotNull {
                when (it) {
                    "MON" -> DayOfWeek.MONDAY
                    "TUE" -> DayOfWeek.TUESDAY
                    "WED" -> DayOfWeek.WEDNESDAY
                    "THU" -> DayOfWeek.THURSDAY
                    "FRI" -> DayOfWeek.FRIDAY
                    "SAT" -> DayOfWeek.SATURDAY
                    "SUN" -> DayOfWeek.SUNDAY
                    else -> null
                }
            }.toSet()
            if (parsedDays.isNotEmpty()) {
                dateSpecified = true
                repeat = if (parsedDays.size == 1 && endCondition == null) {
                    ReminderRepeat.Weekly
                } else {
                    ReminderRepeat.DaysOfWeek(parsedDays, endCondition)
                }
                val firstDay = (0..6).map { today.plusDays(it.toLong()) }.first { it.dayOfWeek in parsedDays }
                setDate(firstDay)
            }
        }

        // "1st and 15th of every month", "5th of every month"
        consume(pattern("\\b(\\d{1,2}(?:st|nd|rd|th)?(?:[\\s,]+(?:and\\s+)?\\d{1,2}(?:st|nd|rd|th)?)*)\\s+of\\s+every\\s+month\\b")) { m ->
            val daysText = m.groupValues[1]
            val days = Regex("(\\d{1,2})").findAll(daysText).mapNotNull { it.value.toIntOrNull() }.filter { it in 1..31 }.toSet()
            if (days.isNotEmpty()) {
                dateSpecified = true
                repeat = ReminderRepeat.DaysOfMonth(days, endCondition)
                val firstDate = (0..60).map { today.plusDays(it.toLong()) }.first { candidate ->
                    candidate.dayOfMonth in days.map { minOf(it, candidate.lengthOfMonth()) }
                }
                setDate(firstDate)
            }
        }

        // "every Monday" repeats weekly and also gives the first date.
        consume(pattern("\\bevery\\s+(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)\\b")) { m ->
            dateSpecified = true
            repeat = if (endCondition != null) {
                val dow = DayOfWeek.valueOf(m.groupValues[1].uppercase(Locale.ROOT))
                ReminderRepeat.DaysOfWeek(setOf(dow), endCondition)
            } else {
                ReminderRepeat.Weekly
            }
            setDate(today.with(TemporalAdjusters.nextOrSame(DayOfWeek.valueOf(m.groupValues[1].uppercase(Locale.ROOT)))))
        }
        consume(pattern("\\b(?:every\\s+(day|week|month|year)|(daily|weekly|monthly|yearly|annually))\\b")) { m ->
            val word = (m.groupValues[1].ifEmpty { m.groupValues[2] }).lowercase(Locale.ROOT)
            val unit = when (word) {
                "day", "daily" -> ReminderRepeat.IntervalUnit.Days
                "week", "weekly" -> ReminderRepeat.IntervalUnit.Weeks
                "month", "monthly" -> ReminderRepeat.IntervalUnit.Months
                else -> ReminderRepeat.IntervalUnit.Years
            }
            repeat = if (endCondition != null) {
                ReminderRepeat.Interval(1, unit, endCondition)
            } else {
                when (unit) {
                    ReminderRepeat.IntervalUnit.Days -> ReminderRepeat.Daily
                    ReminderRepeat.IntervalUnit.Weeks -> ReminderRepeat.Weekly
                    ReminderRepeat.IntervalUnit.Months -> ReminderRepeat.Monthly
                    ReminderRepeat.IntervalUnit.Years -> ReminderRepeat.Yearly
                }
            }
        }
        if (pattern("\\bevery\\b").containsMatchIn(remaining)) {
            reject("I can repeat daily, weekly, monthly, yearly, or custom intervals and weekdays. Choose one in Edit details.")
        }
        val tonight = pattern("\\btonight\\b").containsMatchIn(remaining)
        val morning = pattern("\\bmorning\\b").containsMatchIn(remaining)
        consume(pattern("\\b(?:on\\s+)?(day after tomorrow|tomorrow|today|tonight)\\b")) { m ->
            dateSpecified = true
            setDate(today.plusDays(when (m.groupValues[1].lowercase(Locale.ROOT)) { "day after tomorrow" -> 2; "tomorrow" -> 1; else -> 0 }))
        }
        consume(pattern("\\b(?:on\\s+)?(next\\s+)?(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)\\b")) { m ->
            dateSpecified = true
            val day = DayOfWeek.valueOf(m.groupValues[2].uppercase(Locale.ROOT))
            setDate(today.with(if (m.groupValues[1].isNotBlank()) TemporalAdjusters.next(day) else TemporalAdjusters.nextOrSame(day)))
        }
        val namedDate = pattern("\\b(?:on\\s+)?(?:($monthNames)\\s+(\\d{1,2})(?:st|nd|rd|th)?|(\\d{1,2})(?:st|nd|rd|th)?\\s+($monthNames))(?:,?\\s+(\\d{4}))?\\b")
        consume(namedDate) { m ->
            dateSpecified = true
            dateCount++
            val month = (m.groupValues[1].ifEmpty { m.groupValues[4] }).lowercase(Locale.ROOT).take(3)
            val day = m.groupValues[2].ifEmpty { m.groupValues[3] }.toInt()
            date = runCatching { LocalDate.of(m.groupValues[5].toIntOrNull() ?: today.year, months.getValue(month), day) }.getOrNull()
            if (date == null) reject("That date isn't valid. Choose a date in Edit details.")
        }
        // "on the 1st" / "on 15th": the next time that day of the month comes round ("every month on the 1st" repeats monthly).
        consume(pattern("\\bon\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)\\b")) { m ->
            dateSpecified = true
            val day = m.groupValues[1].toInt()
            val found = (0..13).firstNotNullOfOrNull { offset ->
                val month = java.time.YearMonth.from(today).plusMonths(offset.toLong())
                if (day in 1..month.lengthOfMonth()) month.atDay(day).takeIf { !it.isBefore(today) } else null
            }
            if (found == null) reject("That date isn't valid. Choose a date in Edit details.") else setDate(found)
        }
        // Consume the complete numeric expression, including invalid values, rather than accepting a suffix.
        consume(pattern("\\b(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b")) { m ->
            timeSpecified = true
            val h = m.groupValues[1].toInt(); val minute = m.groupValues[2].toIntOrNull() ?: 0
            if (h !in 1..12 || minute !in 0..59) reject("That time isn't valid. Choose a time in Edit details.")
            else setTime(LocalTime.of(h % 12 + if (m.groupValues[3].equals("pm", true)) 12 else 0, minute))
        }
        consume(pattern("\\b(?:at\\s+)?(\\d{1,2}):(\\d{2})\\b")) { m ->
            timeSpecified = true
            val h = m.groupValues[1].toInt(); val minute = m.groupValues[2].toInt()
            if (h !in 0..23 || minute !in 0..59) reject("That time isn't valid. Choose a time in Edit details.")
            else setTime(LocalTime.of(h, minute))
        }
        consume(pattern("\\bat\\s+(\\d{1,2})\\b")) { m ->
            timeSpecified = true
            val h = m.groupValues[1].toInt()
            when {
                tonight && h in 1..11 -> setTime(LocalTime.of(h + 12, 0))
                morning && h in 1..11 -> setTime(LocalTime.of(h, 0))
                h in 13..23 || h == 0 -> setTime(LocalTime.of(h, 0))
                else -> reject("Is that AM or PM? Choose a time or add AM/PM to your sentence.")
            }
        }
        consume(pattern("\\b(?:in the\\s+)?morning\\b")) {
            timeSpecified = true
            if (time == null && problem == null) {
                setTime(morningTime)
                explanation = "Morning means 9:00 AM. You can change it in Edit details."
            } else if (time != null && time!!.hour >= 12) reject("Morning and the given time don't match. Please clarify the time.")
        }
        if (tonight && time != null && time!!.hour < 12) reject("Tonight and the given time don't match. Please clarify the time.")
        if (pattern("\\b(later|sometime|evening|afternoon|noon|midnight|yesterday|week|weekend|next|tonite|$monthNames)\\b|\\d[/:\\-]\\d|:\\d|\\b(?:at|on|in|after|before|around|about)\\s+\\d|\\b(?:am|pm)\\b").containsMatchIn(remaining)) {
            reject("Please give a specific date and time, or choose them in Edit details.")
        }
        if (dateCount > 1 || timeCount > 1) reject("I found more than one date or time. Please choose one in Edit details.")
        if (date == null && dateCount == 0 && time != null) date = today
        // Repeating reminders whose initial occurrence has already passed roll forward to their next occurrence
        // (e.g. "every day at 8am", "every Monday at 9am", "weekly at 9am" said after that time has passed today).
        if (repeat != null && date != null && time != null && problem == null) {
            val local = date!!.atTime(time)
            val offsets = clock.zone.rules.getValidOffsets(local)
            if (offsets.size == 1 && local.toInstant(offsets.single()).toEpochMilli() <= now.toEpochMilli()) {
                val nextOcc = repeat!!.nextAfter(local.toInstant(offsets.single()).toEpochMilli(), now.toEpochMilli(), clock.zone)
                if (nextOcc != null) {
                    val nextInstant = java.time.Instant.ofEpochMilli(nextOcc).atZone(clock.zone)
                    date = nextInstant.toLocalDate()
                    time = nextInstant.toLocalTime()
                }
            }
        }
        if (date != null && time != null && problem == null) {
            val local = date!!.atTime(time)
            val offsets = clock.zone.rules.getValidOffsets(local)
            if (instant == null && offsets.size != 1) reject("The clock changes at that time. Choose a different time in Edit details.")
            else if (instant == null) instant = local.toInstant(offsets.single()).toEpochMilli()
            if (instant != null && instant!! <= now.toEpochMilli()) reject("That time has already passed. Choose a future date and time.")
        }
        val title = remaining
            .replace(pattern("^\\s*(?:please\\s+)?remind\\s+me\\b"), "")
            .replace(pattern("^\\s*to\\s+"), "")
            .replace(pattern("\\b(?:at|on)\\s*$"), "")
            .replace(Regex("\\s+"), " ").trim(' ', ',', '.', '!', '?')
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
        return ParsedReminder(title = title, date = date, time = time,
            scheduledAt = instant.takeIf { problem == null }, problem = problem, explanation = explanation,
            dateSpecified = dateSpecified, timeSpecified = timeSpecified, repeat = repeat)
    }
}
