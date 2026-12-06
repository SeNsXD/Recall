package com.recall.app.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ReminderRepeatTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun toMillis(date: LocalDate, time: LocalTime = LocalTime.of(9, 0)): Long =
        date.atTime(time).atZone(zone).toInstant().toEpochMilli()

    private fun fromMillis(millis: Long): LocalDate =
        java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    @Test
    fun intervalEveryTwoDays() {
        val repeat = ReminderRepeat.Interval(2, ReminderRepeat.IntervalUnit.Days)
        val start = toMillis(LocalDate.of(2026, 10, 1))
        val next1 = repeat.nextAfter(start, start, zone)
        assertNotNull(next1)
        assertEquals(LocalDate.of(2026, 10, 3), fromMillis(next1!!))

        val next2 = repeat.nextAfter(start, next1, zone)
        assertNotNull(next2)
        assertEquals(LocalDate.of(2026, 10, 5), fromMillis(next2!!))
    }

    @Test
    fun intervalEveryTwoWeeks() {
        val repeat = ReminderRepeat.Interval(2, ReminderRepeat.IntervalUnit.Weeks)
        val start = toMillis(LocalDate.of(2026, 10, 1))
        val next = repeat.nextAfter(start, start, zone)
        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 10, 15), fromMillis(next!!))
    }

    @Test
    fun intervalEveryMonthClampsShortMonth() {
        // Scheduled on Jan 31 -> Next occurrence in Feb should be Feb 28 (non-leap year 2026)
        val repeat = ReminderRepeat.Interval(1, ReminderRepeat.IntervalUnit.Months)
        val start = toMillis(LocalDate.of(2026, 1, 31))
        val nextFeb = repeat.nextAfter(start, start, zone)
        assertNotNull(nextFeb)
        assertEquals(LocalDate.of(2026, 2, 28), fromMillis(nextFeb!!))

        // Following month from anchor Jan 31 should be March 31
        val nextMar = repeat.nextAfter(start, nextFeb, zone)
        assertNotNull(nextMar)
        assertEquals(LocalDate.of(2026, 3, 31), fromMillis(nextMar!!))
    }

    @Test
    fun daysOfWeekWeekdaysOnly() {
        val repeat = ReminderRepeat.DaysOfWeek(ReminderRepeat.WEEKDAY_SET)
        // Friday Oct 2, 2026
        val friday = toMillis(LocalDate.of(2026, 10, 2))
        val nextMonday = repeat.nextAfter(friday, friday, zone)
        assertNotNull(nextMonday)
        assertEquals(LocalDate.of(2026, 10, 5), fromMillis(nextMonday!!))
        assertEquals(DayOfWeek.MONDAY, fromMillis(nextMonday).dayOfWeek)

        val nextTuesday = repeat.nextAfter(friday, nextMonday, zone)
        assertNotNull(nextTuesday)
        assertEquals(LocalDate.of(2026, 10, 6), fromMillis(nextTuesday!!))
    }

    @Test
    fun daysOfWeekMonWedFri() {
        val repeat = ReminderRepeat.DaysOfWeek(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        // Monday Oct 5, 2026
        val monday = toMillis(LocalDate.of(2026, 10, 5))
        val wednesday = repeat.nextAfter(monday, monday, zone)
        assertNotNull(wednesday)
        assertEquals(LocalDate.of(2026, 10, 7), fromMillis(wednesday!!))

        val friday = repeat.nextAfter(monday, wednesday, zone)
        assertNotNull(friday)
        assertEquals(LocalDate.of(2026, 10, 9), fromMillis(friday!!))

        val nextMonday = repeat.nextAfter(monday, friday, zone)
        assertNotNull(nextMonday)
        assertEquals(LocalDate.of(2026, 10, 12), fromMillis(nextMonday!!))
    }

    @Test
    fun daysOfMonthFirstAndFifteenth() {
        val repeat = ReminderRepeat.DaysOfMonth(setOf(1, 15))
        // Scheduled on Oct 1
        val oct1 = toMillis(LocalDate.of(2026, 10, 1))
        val oct15 = repeat.nextAfter(oct1, oct1, zone)
        assertNotNull(oct15)
        assertEquals(LocalDate.of(2026, 10, 15), fromMillis(oct15!!))

        val nov1 = repeat.nextAfter(oct1, oct15, zone)
        assertNotNull(nov1)
        assertEquals(LocalDate.of(2026, 11, 1), fromMillis(nov1!!))
    }

    @Test
    fun daysOfMonthClampingAndLeapYear() {
        val repeat = ReminderRepeat.DaysOfMonth(setOf(31))
        // In 2026 (non-leap year), Feb has 28 days
        val jan31 = toMillis(LocalDate.of(2026, 1, 31))
        val feb28 = repeat.nextAfter(jan31, jan31, zone)
        assertNotNull(feb28)
        assertEquals(LocalDate.of(2026, 2, 28), fromMillis(feb28!!))

        // In 2028 (leap year), Feb has 29 days
        val jan31_2028 = toMillis(LocalDate.of(2028, 1, 31))
        val feb29_2028 = repeat.nextAfter(jan31_2028, jan31_2028, zone)
        assertNotNull(feb29_2028)
        assertEquals(LocalDate.of(2028, 2, 29), fromMillis(feb29_2028!!))

        // In April (30 days), clamps to April 30
        val mar31 = toMillis(LocalDate.of(2026, 3, 31))
        val apr30 = repeat.nextAfter(mar31, mar31, zone)
        assertNotNull(apr30)
        assertEquals(LocalDate.of(2026, 4, 30), fromMillis(apr30!!))
    }

    @Test
    fun endConditionUntilDate() {
        val untilDate = LocalDate.of(2026, 10, 10)
        val repeat = ReminderRepeat.Interval(
            count = 2,
            unit = ReminderRepeat.IntervalUnit.Days,
            endCondition = ReminderRepeat.EndCondition.UntilDate(untilDate)
        )
        val oct6 = toMillis(LocalDate.of(2026, 10, 6))
        val oct8 = repeat.nextAfter(oct6, oct6, zone)
        assertEquals(LocalDate.of(2026, 10, 8), fromMillis(oct8!!))

        val oct10 = repeat.nextAfter(oct6, oct8, zone)
        assertEquals(LocalDate.of(2026, 10, 10), fromMillis(oct10!!))

        // Oct 12 is past untilDate Oct 10 -> returns null
        val pastEnd = repeat.nextAfter(oct6, oct10, zone)
        assertNull(pastEnd)
    }

    @Test
    fun endConditionAfterOccurrences() {
        val repeat = ReminderRepeat.Interval(
            count = 1,
            unit = ReminderRepeat.IntervalUnit.Weeks,
            endCondition = ReminderRepeat.EndCondition.AfterOccurrences(count = 3, current = 1)
        )
        val start = toMillis(LocalDate.of(2026, 10, 1))

        // Occurrence 2
        val occ2 = repeat.nextAfter(start, start, zone)
        assertNotNull(occ2)
        val advanced1 = repeat.advanceOccurrence()

        // Occurrence 3
        val occ3 = advanced1.nextAfter(start, occ2!!, zone)
        assertNotNull(occ3)
        val advanced2 = advanced1.advanceOccurrence()

        // Occurrence 4 is past count 3 -> returns null
        val occ4 = advanced2.nextAfter(start, occ3!!, zone)
        assertNull(occ4)
    }

    @Test
    fun dstSurvivalKeepsWallClockTime() {
        val nyZone = ZoneId.of("America/New_York")
        // Schedule across Spring DST (March 2026): clock jumps from 2am to 3am
        val startNy = LocalDateTime.of(2026, 3, 7, 9, 0).atZone(nyZone).toInstant().toEpochMilli()
        val dailyNy = ReminderRepeat.Daily
        val nextNy = dailyNy.nextAfter(startNy, startNy, nyZone)
        assertNotNull(nextNy)
        val nextDt = java.time.Instant.ofEpochMilli(nextNy).atZone(nyZone).toLocalDateTime()
        assertEquals(LocalTime.of(9, 0), nextDt.toLocalTime())
        assertEquals(LocalDate.of(2026, 3, 8), nextDt.toLocalDate())
    }

    @Test
    fun roundTripSerialization() {
        val interval = ReminderRepeat.Interval(2, ReminderRepeat.IntervalUnit.Weeks, ReminderRepeat.EndCondition.UntilDate(LocalDate.of(2026, 12, 30)))
        val storedInterval = interval.toStored()
        val restoredInterval = ReminderRepeat.fromStored(storedInterval)
        assertEquals(interval, restoredInterval)

        val weekdays = ReminderRepeat.DaysOfWeek(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        val storedWeekdays = weekdays.toStored()
        val restoredWeekdays = ReminderRepeat.fromStored(storedWeekdays)
        assertEquals(weekdays, restoredWeekdays)

        val monthDays = ReminderRepeat.DaysOfMonth(setOf(1, 15), ReminderRepeat.EndCondition.AfterOccurrences(5, 2))
        val storedMonthDays = monthDays.toStored()
        val restoredMonthDays = ReminderRepeat.fromStored(storedMonthDays)
        assertEquals(monthDays, restoredMonthDays)

        // Legacy values still work
        assertEquals(ReminderRepeat.Daily, ReminderRepeat.fromStored("Daily"))
        assertEquals(ReminderRepeat.Weekly, ReminderRepeat.fromStored("Weekly"))
        assertEquals(ReminderRepeat.Monthly, ReminderRepeat.fromStored("Monthly"))
        assertEquals(ReminderRepeat.Yearly, ReminderRepeat.fromStored("Yearly"))
        assertNull(ReminderRepeat.fromStored(null))
        assertNull(ReminderRepeat.fromStored(""))
    }

    @Test
    fun plainWordsFormatting() {
        val interval = ReminderRepeat.Interval(2, ReminderRepeat.IntervalUnit.Weeks)
        assertEquals("Every 2 weeks", interval.label)

        val weekdays = ReminderRepeat.DaysOfWeek(ReminderRepeat.WEEKDAY_SET)
        assertEquals("Every weekday", weekdays.label)

        val monWedFri = ReminderRepeat.DaysOfWeek(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals("Every Mon, Wed, Fri", monWedFri.label)

        val monthDays = ReminderRepeat.DaysOfMonth(setOf(1, 15))
        assertEquals("1st and 15th of every month", monthDays.label)

        val untilDate = ReminderRepeat.Interval(
            1,
            ReminderRepeat.IntervalUnit.Months,
            ReminderRepeat.EndCondition.UntilDate(LocalDate.of(2026, 12, 30))
        )
        assertTrue(untilDate.label.contains("until 30 Dec"))
    }

    @Test
    fun monthlyKeepsOriginalDayAfterShortMonthIsStored() {
        val jan31 = toMillis(LocalDate.of(2026, 1, 31))
        val pinned = ReminderRepeat.Monthly.pinnedFor(jan31, zone)
        val feb = pinned.nextAfter(jan31, jan31, zone)
        assertEquals(LocalDate.of(2026, 2, 28), fromMillis(feb!!))

        // The next alarm is stored as 28 Feb, but the rule still remembers the 31st.
        val stored = ReminderRepeat.fromStored(pinned.toStored())
        assertEquals(31, stored?.storedMonthDay())
        val mar = stored!!.nextAfter(feb, feb, zone)
        assertEquals(LocalDate.of(2026, 3, 31), fromMillis(mar!!))
        val apr = stored.nextAfter(mar, mar, zone)
        assertEquals(LocalDate.of(2026, 4, 30), fromMillis(apr!!))
        val may = stored.nextAfter(apr, apr, zone)
        assertEquals(LocalDate.of(2026, 5, 31), fromMillis(may!!))
        assertEquals("Monthly", stored.label)
        assertEquals(ReminderRepeat.Monthly.choiceKey(), stored.choiceKey())
    }

    @Test
    fun yearlyLeapDayReturnsOnTheNextLeapDay() {
        val leap = toMillis(LocalDate.of(2024, 2, 29))
        val pinned = ReminderRepeat.Yearly.pinnedFor(leap, zone)
        var at = leap
        val seen = mutableListOf<LocalDate>()
        repeat(4) {
            val next = pinned.nextAfter(at, at, zone)!!
            seen += fromMillis(next)
            at = next
        }
        assertEquals(LocalDate.of(2025, 2, 28), seen[0])
        assertEquals(LocalDate.of(2026, 2, 28), seen[1])
        assertEquals(LocalDate.of(2027, 2, 28), seen[2])
        assertEquals(LocalDate.of(2028, 2, 29), seen[3])
    }
}
