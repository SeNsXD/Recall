package com.recall.app.reminders

import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReminderParserTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-03T06:30:15Z"), ZoneId.of("Asia/Kolkata")) // Saturday, noon
    private fun parse(text: String) = ReminderParser.parse(text, clock)
    private fun assertReminder(text: String, title: String, date: String, time: String) {
        val result = parse(text)
        assertEquals(title, result.title)
        assertEquals(LocalDate.parse(date), result.date)
        assertEquals(LocalTime.parse(time), result.time)
        assertNull(result.problem)
        assertNotNull(result.scheduledAt)
        assertFalse(result.missingDate)
        assertFalse(result.missingTime)
    }

    @Test fun tonight() = assertReminder("Remind me to buy eggs at 8pm tonight", "Buy eggs", "2026-10-03", "20:00")
    @Test fun tomorrow() = assertReminder("Call mom tomorrow at 6pm", "Call mom", "2026-10-04", "18:00")
    @Test fun nextWeekday() = assertReminder("Meeting next Monday at 11am", "Meeting", "2026-10-05", "11:00")
    @Test fun relativeMinutes() {
        val result = parse("Take medicine in 30 minutes")
        assertEquals("Take medicine", result.title)
        assertEquals(clock.millis() + 30 * 60_000, result.scheduledAt)
    }
    @Test fun relativeWeeks() {
        val result = parse("Call mom in 2 weeks")
        assertEquals("Call mom", result.title)
        assertEquals(clock.millis() + 14L * 86_400_000L, result.scheduledAt)
        assertNull(result.problem)
    }
    @Test fun everyTwoYears() {
        val result = parse("Renew passport every 2 years at 9am")
        assertEquals(ReminderRepeat.Interval(2, ReminderRepeat.IntervalUnit.Years), result.repeat)
        assertEquals(LocalDate.parse("2028-10-03"), result.date)
        assertNull(result.problem)
    }
    @Test fun thisWeekendIsOnce() {
        val result = parse("Call mom this weekend at 5pm")
        assertEquals("Call mom", result.title)
        assertNull(result.repeat)
        assertEquals(LocalDate.parse("2026-10-03"), result.date)
        assertEquals(LocalTime.parse("17:00"), result.time)
        assertNull(result.problem)
    }
    @Test fun relativeHours() {
        val result = parse("Call John in 2 hours")
        assertEquals("Call John", result.title)
        assertEquals(clock.millis() + 2 * 3_600_000, result.scheduledAt)
    }
    @Test fun missingTitleAndTime() {
        val result = parse("Remind me tomorrow")
        assertEquals("", result.title)
        assertEquals(LocalDate.of(2026, 10, 4), result.date)
        assertTrue(result.missingTime)
        assertNull(result.scheduledAt)
    }
    @Test fun noDateOrTime() {
        val result = parse("Remind me to buy eggs")
        assertEquals("Buy eggs", result.title)
        assertTrue(result.missingDate)
        assertTrue(result.missingTime)
        assertNull(result.scheduledAt)
    }
    @Test fun pastDoesNotRollForward() {
        val result = parse("Gym at 7am")
        assertEquals(LocalDate.of(2026, 10, 3), result.date)
        assertNotNull(result.problem)
        assertNull(result.scheduledAt)
    }
    @Test fun ambiguousBareHour() {
        listOf("Buy eggs at 8", "Pay electricity bill tomorrow at 10").forEach {
            val result = parse(it)
            assertTrue(result.missingTime)
            assertTrue(result.problem!!.contains("AM or PM"))
            assertNull(result.scheduledAt)
        }
    }
    @Test fun tonightResolvesBareHour() = assertReminder("Remind me tonight at 9 to charge my phone", "Charge my phone", "2026-10-03", "21:00")
    @Test fun morningHasVisibleRule() {
        val result = parse("Remind me tomorrow morning to call the bank")
        assertEquals("Call the bank", result.title)
        assertEquals(ReminderParser.morningTime, result.time)
        assertNotNull(result.explanation)
        assertNotNull(result.scheduledAt)
    }
    @Test fun namedDates() {
        listOf("October 10", "10 October", "Oct 10", "October 10, 2026").forEach {
            assertReminder("Submit assignment on $it at 4pm", "Submit assignment", "2026-10-10", "16:00")
        }
    }
    @Test fun clockFormats() {
        listOf("8pm", "8 pm", "20:00").forEach { assertReminder("Buy eggs at $it", "Buy eggs", "2026-10-03", "20:00") }
        listOf("8:30pm", "8:30 pm", "20:30").forEach { assertReminder("Buy eggs at $it", "Buy eggs", "2026-10-03", "20:30") }
        assertReminder("Call mom tomorrow at 8 AM", "Call mom", "2026-10-04", "08:00")
    }
    @Test fun dayAfterTomorrow() = assertReminder("Call mom day after tomorrow at 18:30", "Call mom", "2026-10-05", "18:30")
    @Test fun vagueAndConflictingTimesCannotSchedule() {
        listOf("Call mom later", "Call mom tomorrow evening", "Call mom tomorrow at 6pm or 8pm",
            "Call mom today tomorrow at 6pm", "Call mom tonight at 9am",
            "Call mom at 25:00", "Call mom on February 30 at 8pm", "Call mom in 0 minutes").forEach {
            val result = parse(it)
            assertNotNull(it, result.problem)
            assertNull(it, result.scheduledAt)
        }
    }
    @Test fun repeatingReminders() {
        val daily = parse("Take medicine every day at 8pm")
        assertEquals(ReminderRepeat.Daily, daily.repeat)
        assertEquals("Take medicine", daily.title)
        assertNull(daily.problem)
        assertEquals(ReminderRepeat.Weekly, parse("Call mom every Monday at 6pm").repeat)
        assertEquals(LocalDate.parse("2026-10-05"), parse("Call mom every Monday at 6pm").date)
        assertEquals(ReminderRepeat.Monthly, parse("Pay rent monthly on October 10 at 9am").repeat)
        assertEquals(ReminderRepeat.Yearly, parse("Birthday yearly on October 20 at 9am").repeat)
        assertNull(parse("Call mom tomorrow at 6pm").repeat)
    }
    @Test fun dailyAfterTodaysTimeStartsTomorrow() {
        val result = parse("Stretch daily at 9am")
        assertEquals(LocalDate.parse("2026-10-04"), result.date)
        assertNull(result.problem)
    }
    @Test fun repeatsAfterTodaysTimeAdvanceProperly() {
        val weekday = parse("Call mom every Saturday at 9am")
        assertEquals(LocalDate.parse("2026-10-10"), weekday.date)
        assertEquals(ReminderRepeat.Weekly, weekday.repeat)
        assertNull(weekday.problem)

        val weekly = parse("Check report weekly at 9am")
        assertEquals(LocalDate.parse("2026-10-10"), weekly.date)
        assertEquals(ReminderRepeat.Weekly, weekly.repeat)
        assertNull(weekly.problem)

        val monthly = parse("Review budget monthly at 9am")
        assertEquals(LocalDate.parse("2026-11-03"), monthly.date)
        assertEquals(ReminderRepeat.Monthly, monthly.repeat)
        assertNull(monthly.problem)

        val yearly = parse("Inspect car yearly at 9am")
        assertEquals(LocalDate.parse("2027-10-03"), yearly.date)
        assertEquals(ReminderRepeat.Yearly, yearly.repeat)
        assertNull(yearly.problem)
    }
    @Test fun customRepeatInterval() {
        val twoDays = parse("Call mom every 2 days at 6pm")
        assertEquals(ReminderRepeat.Interval(2, ReminderRepeat.IntervalUnit.Days), twoDays.repeat)
        assertEquals("Call mom", twoDays.title)

        val twoWeeks = parse("Water plants every 2 weeks at 10am")
        assertEquals(ReminderRepeat.Interval(2, ReminderRepeat.IntervalUnit.Weeks), twoWeeks.repeat)
    }
    @Test fun customRepeatWeekdaysAndWeekends() {
        val weekdays = parse("Standup every weekday at 10am")
        assertEquals(ReminderRepeat.DaysOfWeek(ReminderRepeat.WEEKDAY_SET), weekdays.repeat)

        val weekends = parse("Cycling every weekend at 7am")
        assertEquals(ReminderRepeat.DaysOfWeek(ReminderRepeat.WEEKEND_SET), weekends.repeat)
    }
    @Test fun customRepeatSpecificWeekdays() {
        val monWedFri = parse("Workout every Mon Wed Fri at 7am")
        assertEquals(
            ReminderRepeat.DaysOfWeek(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
            monWedFri.repeat
        )
    }
    @Test fun customRepeatDaysOfMonth() {
        val result = parse("Pay team 1st and 15th of every month at 9am")
        assertEquals(ReminderRepeat.DaysOfMonth(setOf(1, 15)), result.repeat)
    }
    @Test fun customRepeatEndConditionUntilDate() {
        val result = parse("Gym every weekday at 6am until 30 Dec")
        assertNotNull(result.repeat)
        assertTrue(result.repeat is ReminderRepeat.DaysOfWeek)
        val end = (result.repeat as ReminderRepeat.DaysOfWeek).endCondition
        assertTrue(end is ReminderRepeat.EndCondition.UntilDate)
    }
    @Test fun unsupportedRepeatsAreRejected() {
        listOf("Call mom every 5 hours at 6pm", "Call mom every second at 6pm").forEach {
            assertNotNull(it, parse(it).problem)
        }
    }
    @Test fun repeatAdvancesFromOriginalAnchor() {
        val zone = ZoneId.of("Asia/Kolkata")
        val start = LocalDate.of(2026, 1, 31).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val now = LocalDate.of(2026, 2, 1).atTime(0, 0).atZone(zone).toInstant().toEpochMilli()
        val next = java.time.Instant.ofEpochMilli(ReminderRepeat.Monthly.nextAfter(start, now, zone)).atZone(zone)
        assertEquals(LocalDate.of(2026, 2, 28), next.toLocalDate())
        val after = java.time.Instant.ofEpochMilli(ReminderRepeat.Monthly.nextAfter(start, next.toInstant().toEpochMilli(), zone)).atZone(zone)
        assertEquals(LocalDate.of(2026, 3, 31), after.toLocalDate())
    }
    @Test fun nextWeekdayDoesNotMeanToday() {
        assertReminder("Meeting next Saturday at 8pm", "Meeting", "2026-10-10", "20:00")
        assertReminder("Meeting Saturday at 8pm", "Meeting", "2026-10-03", "20:00")
    }
    @Test fun usesClockZoneAcrossMidnight() {
        val local = Clock.fixed(Instant.parse("2026-10-03T23:30:00Z"), ZoneId.of("Pacific/Auckland"))
        val result = ReminderParser.parse("Call mom tomorrow at 6pm", local)
        assertEquals(LocalDate.of(2026, 10, 5), result.date)
    }
    @Test fun daylightSavingGapAndOverlapNeedCorrection() {
        val local = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("America/New_York"))
        listOf("Call mom on March 8 at 2:30am", "Call mom on November 1 at 1:30am").forEach {
            val result = ReminderParser.parse(it, local)
            assertNull(result.scheduledAt)
            assertNotNull(result.problem)
        }
    }
    @Test fun largeDurationCannotCrash() {
        assertNotNull(parse("Call mom in 9999999999999999999999 hours").problem)
        assertNotNull(parse("Call mom in 9000000000000000 hours").problem)
    }
    @Test fun unsupportedDatesAndMalformedTimesNeverBecomeToday() {
        listOf("Call mom on October 100 at 8pm", "Call mom on 10/10 at 8pm",
            "Call mom at 20:00:30", "Call mom next month at 8pm").forEach {
            assertNull(it, parse(it).scheduledAt)
            assertNotNull(it, parse(it).problem)
        }
    }
    @Test fun relativeAbbreviationsAndRollover() {
        assertEquals(clock.millis() + 20 * 60_000, parse("Check the oven in 20 mins").scheduledAt)
        assertEquals(clock.millis() + 3_600_000, parse("Call John in 1 hour").scheduledAt)
        val late = Clock.fixed(Instant.parse("2026-10-03T18:20:00Z"), clock.zone)
        val result = ReminderParser.parse("Call mom in 30 minutes", late)
        assertEquals(LocalDate.of(2026, 10, 4), result.date)
        assertEquals(late.millis() + 30 * 60_000, result.scheduledAt)
    }
    @Test fun relativeTimeIsUnambiguousDuringClockOverlap() {
        val overlap = Clock.fixed(Instant.parse("2026-11-01T05:15:00Z"), ZoneId.of("America/New_York"))
        val result = ReminderParser.parse("Call mom in 30 minutes", overlap)
        assertNull(result.problem)
        assertEquals(overlap.millis() + 30 * 60_000, result.scheduledAt)
    }
}
