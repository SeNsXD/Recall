package com.recall.app.reminders

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * How often a reminder repeats. A reminder without a repeat is one-time (stored as null).
 * Supports standard repeats (Daily, Weekly, Monthly, Yearly) and custom rules:
 * - Every N days / weeks / months
 * - Specific weekdays (weekdays, weekends, or any set like Mon/Wed/Fri)
 * - Specific days of the month (e.g. 1st and 15th, clamped to month length)
 * - Optional end conditions: until a date or after N occurrences
 */
sealed class ReminderRepeat {
    abstract val label: String
    abstract val adverb: String
    open val endCondition: EndCondition? get() = null

    abstract fun toStored(): String
    open val name: String get() = toStored()

    abstract fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long?
    open fun advanceOccurrence(): ReminderRepeat = this

    /** Day of month kept across short months, or null to use whatever day [scheduledAt] falls on. */
    open fun storedMonthDay(): Int? = null

    /** Monthly and yearly rules must remember their day, or February permanently moves them to the 28th. */
    open fun pinsMonthDay(): Boolean = false

    /** Remembers [day] (1–31) for later monthly/yearly occurrences. Other rules ignore it. */
    open fun withMonthDay(day: Int?): ReminderRepeat = this

    /**
     * Remembers the day of [scheduledAt] the first time a monthly or yearly reminder is saved or
     * rolled forward. A later short month then clamps for that month only.
     */
    fun pinnedFor(scheduledAt: Long, zone: ZoneId = ZoneId.systemDefault()): ReminderRepeat {
        if (!pinsMonthDay() || storedMonthDay() != null) return this
        val day = Instant.ofEpochMilli(scheduledAt).atZone(zone).dayOfMonth
        return withMonthDay(day)
    }

    /** Same repeat choice, ignoring a remembered day, so the Monthly chip still looks selected. */
    fun choiceKey(): String = when (this) {
        is DayAnchored -> base.choiceKey()
        else -> toStored().substringBefore("|dom=")
    }

    object Daily : ReminderRepeat() {
        override val label: String get() = "Daily"
        override val adverb: String get() = "every day"
        override fun toStored(): String = "Daily"
        override fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId): Long {
            return computeNextInterval(scheduledAt, now, zone, 1, IntervalUnit.Days, null)!!
        }
    }

    object Weekly : ReminderRepeat() {
        override val label: String get() = "Weekly"
        override val adverb: String get() = "every week"
        override fun toStored(): String = "Weekly"
        override fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId): Long {
            return computeNextInterval(scheduledAt, now, zone, 1, IntervalUnit.Weeks, null)!!
        }
    }

    object Monthly : ReminderRepeat() {
        override val label: String get() = "Monthly"
        override val adverb: String get() = "every month"
        override fun toStored(): String = "Monthly"
        override fun pinsMonthDay(): Boolean = true
        override fun withMonthDay(day: Int?): ReminderRepeat =
            if (day == null || day !in 1..31) this else DayAnchored(this, day)
        override fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId): Long {
            return computeNextInterval(scheduledAt, now, zone, 1, IntervalUnit.Months, null)!!
        }
    }

    object Yearly : ReminderRepeat() {
        override val label: String get() = "Yearly"
        override val adverb: String get() = "every year"
        override fun toStored(): String = "Yearly"
        override fun pinsMonthDay(): Boolean = true
        override fun withMonthDay(day: Int?): ReminderRepeat =
            if (day == null || day !in 1..31) this else DayAnchored(this, day)
        override fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId): Long {
            return computeNextInterval(scheduledAt, now, zone, 1, IntervalUnit.Years, null)!!
        }
    }

    enum class IntervalUnit { Days, Weeks, Months, Years }

    sealed interface EndCondition {
        data class UntilDate(val date: LocalDate) : EndCondition
        data class AfterOccurrences(val count: Int, val current: Int = 1) : EndCondition
    }

    data class Interval(
        val count: Int,
        val unit: IntervalUnit,
        override val endCondition: EndCondition? = null,
        val monthDay: Int? = null,
    ) : ReminderRepeat() {
        override val label: String
            get() {
                val base = when (unit) {
                    IntervalUnit.Days -> if (count == 1) "Every day" else "Every $count days"
                    IntervalUnit.Weeks -> if (count == 1) "Every week" else "Every $count weeks"
                    IntervalUnit.Months -> if (count == 1) "Every month" else "Every $count months"
                    IntervalUnit.Years -> if (count == 1) "Every year" else "Every $count years"
                }
                return formatWithEnd(base, endCondition)
            }
        override val adverb: String get() = label.lowercase(Locale.ROOT)
        override fun toStored(): String = buildString {
            append("CUSTOM:INTERVAL|count=").append(count).append("|unit=").append(unit.name)
            if (monthDay != null) append("|dom=").append(monthDay)
            appendEndCondition(this, endCondition)
        }
        override fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId): Long? {
            val pin = if (unit == IntervalUnit.Months || unit == IntervalUnit.Years) monthDay else null
            return computeNextInterval(scheduledAt, now, zone, count, unit, endCondition, pin)
        }
        override fun storedMonthDay(): Int? = monthDay
        override fun pinsMonthDay(): Boolean = unit == IntervalUnit.Months || unit == IntervalUnit.Years
        override fun withMonthDay(day: Int?): ReminderRepeat = if (day == monthDay) this else copy(monthDay = day)
        override fun advanceOccurrence(): ReminderRepeat {
            val cond = endCondition as? EndCondition.AfterOccurrences ?: return this
            return copy(endCondition = cond.copy(current = cond.current + 1))
        }
    }

    data class DaysOfWeek(
        val days: Set<DayOfWeek>,
        override val endCondition: EndCondition? = null,
    ) : ReminderRepeat() {
        override val label: String
            get() {
                val isWeekday = days.size == 5 && days.containsAll(WEEKDAY_SET)
                val isWeekend = days.size == 2 && days.containsAll(WEEKEND_SET)
                val base = when {
                    isWeekday -> "Every weekday"
                    isWeekend -> "Weekends"
                    else -> "Every " + days.sorted().joinToString(", ") { shortDayName(it) }
                }
                return formatWithEnd(base, endCondition)
            }
        override val adverb: String get() = label.lowercase(Locale.ROOT)
        override fun toStored(): String = buildString {
            append("CUSTOM:WEEKDAYS|days=").append(days.sorted().joinToString(",") { it.name })
            appendEndCondition(this, endCondition)
        }
        override fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId): Long? {
            return computeNextDaysOfWeek(scheduledAt, now, zone, days, endCondition)
        }
        override fun advanceOccurrence(): ReminderRepeat {
            val cond = endCondition as? EndCondition.AfterOccurrences ?: return this
            return copy(endCondition = cond.copy(current = cond.current + 1))
        }
    }

    data class DaysOfMonth(
        val days: Set<Int>,
        override val endCondition: EndCondition? = null,
    ) : ReminderRepeat() {
        override val label: String
            get() {
                val base = days.sorted().joinToString(" and ") { ordinal(it) } + " of every month"
                return formatWithEnd(base, endCondition)
            }
        override val adverb: String get() = label.lowercase(Locale.ROOT)
        override fun toStored(): String = buildString {
            append("CUSTOM:MONTH_DAYS|days=").append(days.sorted().joinToString(","))
            appendEndCondition(this, endCondition)
        }
        override fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId): Long? {
            return computeNextDaysOfMonth(scheduledAt, now, zone, days, endCondition)
        }
        override fun advanceOccurrence(): ReminderRepeat {
            val cond = endCondition as? EndCondition.AfterOccurrences ?: return this
            return copy(endCondition = cond.copy(current = cond.current + 1))
        }
    }

    /**
     * Monthly or yearly rule that still remembers the day the person picked (for example the 31st)
     * after a short month has stored the 28th or 30th as the next alarm time.
     */
    data class DayAnchored(
        val base: ReminderRepeat,
        val anchorDay: Int,
    ) : ReminderRepeat() {
        override val label: String get() = base.label
        override val adverb: String get() = base.adverb
        override val endCondition: EndCondition? get() = base.endCondition
        override fun toStored(): String = base.toStored() + "|dom=" + anchorDay
        override fun storedMonthDay(): Int = anchorDay
        override fun pinsMonthDay(): Boolean = true
        override fun withMonthDay(day: Int?): ReminderRepeat = when {
            day == null -> base.withMonthDay(null)
            day == anchorDay -> this
            else -> copy(anchorDay = day)
        }
        override fun nextAfter(scheduledAt: Long, now: Long, zone: ZoneId): Long? = when (base) {
            Yearly -> computeNextInterval(scheduledAt, now, zone, 1, IntervalUnit.Years, null, anchorDay)
            Monthly -> computeNextInterval(scheduledAt, now, zone, 1, IntervalUnit.Months, null, anchorDay)
            is Interval -> base.withMonthDay(anchorDay).nextAfter(scheduledAt, now, zone)
            else -> base.nextAfter(scheduledAt, now, zone)
        }
        override fun advanceOccurrence(): ReminderRepeat = DayAnchored(base.advanceOccurrence(), anchorDay)
    }

    companion object {
        private const val MAX_STEPS = 100_000L
        val WEEKDAY_SET = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val WEEKEND_SET = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

        fun values(): Array<ReminderRepeat> = arrayOf(Daily, Weekly, Monthly, Yearly)

        fun valueOf(value: String): ReminderRepeat =
            fromStored(value) ?: throw IllegalArgumentException("No repeat for $value")

        /** Reads the value stored in the database; unknown or null means one-time. */
        fun fromStored(value: String?): ReminderRepeat? {
            if (value.isNullOrBlank()) return null
            val domMatch = Regex("\\|dom=(\\d{1,2})").find(value)
            val dom = domMatch?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..31 }
            val core = if (domMatch != null) value.removeRange(domMatch.range) else value
            val parsed = parseCore(core) ?: return null
            return if (dom != null && parsed.pinsMonthDay()) parsed.withMonthDay(dom) else parsed
        }

        private fun parseCore(value: String): ReminderRepeat? {
            when (value) {
                "Daily" -> return Daily
                "Weekly" -> return Weekly
                "Monthly" -> return Monthly
                "Yearly" -> return Yearly
            }
            if (!value.startsWith("CUSTOM:")) return null
            val raw = value.removePrefix("CUSTOM:")
            val parts = raw.split("|").associate {
                val kv = it.split("=", limit = 2)
                if (kv.size == 2) kv[0] to kv[1] else kv[0] to ""
            }
            val untilDate = parts["until"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val afterCount = parts["after"]?.toIntOrNull()
            val current = parts["current"]?.toIntOrNull() ?: 1
            val endCondition: EndCondition? = when {
                untilDate != null -> EndCondition.UntilDate(untilDate)
                afterCount != null -> EndCondition.AfterOccurrences(afterCount, current)
                else -> null
            }
            val type = when {
                parts.containsKey("INTERVAL") -> "INTERVAL"
                parts.containsKey("WEEKDAYS") -> "WEEKDAYS"
                parts.containsKey("MONTH_DAYS") -> "MONTH_DAYS"
                else -> parts["type"]
            }
            return when (type) {
                "INTERVAL" -> {
                    val count = parts["count"]?.toIntOrNull() ?: 1
                    val unitStr = parts["unit"] ?: "Days"
                    val unit = runCatching { IntervalUnit.valueOf(unitStr) }.getOrDefault(IntervalUnit.Days)
                    Interval(count, unit, endCondition)
                }
                "WEEKDAYS" -> {
                    val daysStr = parts["days"].orEmpty()
                    val days = daysStr.split(",").mapNotNull { name ->
                        runCatching { DayOfWeek.valueOf(name.trim().uppercase(Locale.ROOT)) }.getOrNull()
                    }.toSet()
                    if (days.isEmpty()) null else DaysOfWeek(days, endCondition)
                }
                "MONTH_DAYS" -> {
                    val daysStr = parts["days"].orEmpty()
                    val days = daysStr.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..31 }.toSet()
                    if (days.isEmpty()) null else DaysOfMonth(days, endCondition)
                }
                else -> null
            }
        }

        private fun appendEndCondition(builder: StringBuilder, cond: EndCondition?) {
            when (cond) {
                is EndCondition.UntilDate -> builder.append("|until=").append(cond.date.toString())
                is EndCondition.AfterOccurrences -> builder.append("|after=").append(cond.count).append("|current=").append(cond.current)
                null -> Unit
            }
        }

        fun shortDayName(d: DayOfWeek): String = when (d) {
            DayOfWeek.MONDAY -> "Mon"
            DayOfWeek.TUESDAY -> "Tue"
            DayOfWeek.WEDNESDAY -> "Wed"
            DayOfWeek.THURSDAY -> "Thu"
            DayOfWeek.FRIDAY -> "Fri"
            DayOfWeek.SATURDAY -> "Sat"
            DayOfWeek.SUNDAY -> "Sun"
        }

        fun ordinal(n: Int): String = when {
            n in 11..13 -> "${n}th"
            n % 10 == 1 -> "${n}st"
            n % 10 == 2 -> "${n}nd"
            n % 10 == 3 -> "${n}rd"
            else -> "${n}th"
        }

        fun formatWithEnd(base: String, end: EndCondition?): String = when (end) {
            is EndCondition.UntilDate -> {
                val formatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
                "$base until ${end.date.format(formatter)}"
            }
            is EndCondition.AfterOccurrences -> {
                "$base for ${end.count} times"
            }
            null -> base
        }

        internal fun computeNextInterval(
            scheduledAt: Long,
            now: Long,
            zone: ZoneId,
            intervalCount: Int,
            unit: IntervalUnit,
            endCondition: EndCondition?,
            monthDay: Int? = null,
        ): Long? {
            if (intervalCount < 1) return null
            if (endCondition is EndCondition.AfterOccurrences && endCondition.current >= endCondition.count && scheduledAt <= now) {
                return null
            }
            val anchor = Instant.ofEpochMilli(scheduledAt).atZone(zone)
            val anchorDate = anchor.toLocalDate()
            val preservedDay = (monthDay ?: anchorDate.dayOfMonth).coerceIn(1, 31)
            val localTime = anchor.toLocalTime()
            var steps = 1L
            fun stepInstant(s: Long): Instant {
                val nextDate = when (unit) {
                    IntervalUnit.Days -> anchorDate.plusDays(s * intervalCount)
                    IntervalUnit.Weeks -> anchorDate.plusWeeks(s * intervalCount)
                    IntervalUnit.Months -> {
                        val shifted = anchorDate.plusMonths(s * intervalCount)
                        shifted.withDayOfMonth(minOf(preservedDay, shifted.lengthOfMonth()))
                    }
                    IntervalUnit.Years -> {
                        val shifted = anchorDate.plusYears(s * intervalCount)
                        shifted.withDayOfMonth(minOf(preservedDay, shifted.lengthOfMonth()))
                    }
                }
                return nextDate.atTime(localTime).atZone(zone).toInstant()
            }
            var next = stepInstant(steps)
            while (next.toEpochMilli() <= now && steps < MAX_STEPS) {
                steps++
                next = stepInstant(steps)
            }
            val candidateDate = next.atZone(zone).toLocalDate()
            if (endCondition is EndCondition.UntilDate && candidateDate.isAfter(endCondition.date)) {
                return null
            }
            return next.toEpochMilli()
        }

        internal fun computeNextDaysOfWeek(
            scheduledAt: Long,
            now: Long,
            zone: ZoneId,
            days: Set<DayOfWeek>,
            endCondition: EndCondition?,
        ): Long? {
            if (days.isEmpty()) return null
            if (endCondition is EndCondition.AfterOccurrences && endCondition.current >= endCondition.count && scheduledAt <= now) {
                return null
            }
            val anchor = Instant.ofEpochMilli(scheduledAt).atZone(zone)
            val localTime = anchor.toLocalTime()
            val startInstant = Instant.ofEpochMilli(maxOf(scheduledAt, now))
            var candidateDate = startInstant.atZone(zone).toLocalDate()
            val candidateToday = candidateDate.atTime(localTime).atZone(zone).toInstant()
            if (candidateToday.toEpochMilli() <= maxOf(scheduledAt, now)) {
                candidateDate = candidateDate.plusDays(1)
            }
            var steps = 0
            while (candidateDate.dayOfWeek !in days && steps < 14) {
                candidateDate = candidateDate.plusDays(1)
                steps++
            }
            if (endCondition is EndCondition.UntilDate && candidateDate.isAfter(endCondition.date)) {
                return null
            }
            return candidateDate.atTime(localTime).atZone(zone).toInstant().toEpochMilli()
        }

        internal fun computeNextDaysOfMonth(
            scheduledAt: Long,
            now: Long,
            zone: ZoneId,
            days: Set<Int>,
            endCondition: EndCondition?,
        ): Long? {
            if (days.isEmpty()) return null
            if (endCondition is EndCondition.AfterOccurrences && endCondition.current >= endCondition.count && scheduledAt <= now) {
                return null
            }
            val anchor = Instant.ofEpochMilli(scheduledAt).atZone(zone)
            val localTime = anchor.toLocalTime()
            val startInstant = Instant.ofEpochMilli(maxOf(scheduledAt, now))
            var candidateDate = startInstant.atZone(zone).toLocalDate()
            val candidateToday = candidateDate.atTime(localTime).atZone(zone).toInstant()
            if (candidateToday.toEpochMilli() <= maxOf(scheduledAt, now)) {
                candidateDate = candidateDate.plusDays(1)
            }
            var steps = 0
            while (steps < 400) {
                val monthLength = candidateDate.lengthOfMonth()
                val effectiveDays = days.map { minOf(it, monthLength) }.toSet()
                if (candidateDate.dayOfMonth in effectiveDays) break
                candidateDate = candidateDate.plusDays(1)
                steps++
            }
            if (endCondition is EndCondition.UntilDate && candidateDate.isAfter(endCondition.date)) {
                return null
            }
            return candidateDate.atTime(localTime).atZone(zone).toInstant().toEpochMilli()
        }
    }
}
