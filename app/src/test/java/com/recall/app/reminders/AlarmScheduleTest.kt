package com.recall.app.reminders

import com.recall.app.ui.components.AlarmFrequency
import com.recall.app.ui.components.calculateAlarmTargets
import com.recall.app.ui.components.calculateScheduleSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class AlarmScheduleTest {

    private val zone = ZoneId.of("UTC")
    // Base time: Monday 2026-10-26 at 10:00 AM
    private val monday10Am = LocalDateTime.of(2026, 10, 26, 10, 0)

    @Test
    fun onceAlarm_whenTimeIsLaterToday_schedulesToday() {
        val alarmTime = LocalTime.of(14, 30) // 2:30 PM
        val targets = calculateAlarmTargets(
            selectedTime = alarmTime,
            frequency = AlarmFrequency.Once,
            selectedDays = emptySet(),
            cleanLabel = "Wake Up",
            currentDateTime = monday10Am,
            zone = zone
        )

        assertEquals(1, targets.size)
        val (epoch, repeat, label) = targets.first()
        val scheduledDateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epoch), zone)

        assertEquals(LocalDate.of(2026, 10, 26), scheduledDateTime.toLocalDate())
        assertEquals(14, scheduledDateTime.hour)
        assertEquals(30, scheduledDateTime.minute)
        assertNull(repeat)
        assertEquals("Wake Up", label)
    }

    @Test
    fun onceAlarm_whenTimeHasPassedToday_schedulesTomorrow() {
        val alarmTime = LocalTime.of(7, 0) // 7:00 AM (already passed at 10:00 AM)
        val targets = calculateAlarmTargets(
            selectedTime = alarmTime,
            frequency = AlarmFrequency.Once,
            selectedDays = emptySet(),
            cleanLabel = "Wake Up",
            currentDateTime = monday10Am,
            zone = zone
        )

        assertEquals(1, targets.size)
        val (epoch, repeat, label) = targets.first()
        val scheduledDateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epoch), zone)

        assertEquals(LocalDate.of(2026, 10, 27), scheduledDateTime.toLocalDate()) // Tuesday
        assertEquals(7, scheduledDateTime.hour)
        assertEquals(0, scheduledDateTime.minute)
        assertNull(repeat)
        assertEquals("Wake Up", label)
    }

    @Test
    fun dailyAlarm_schedulesNextOccurrenceWithDailyRepeat() {
        val alarmTime = LocalTime.of(6, 30) // 6:30 AM
        val targets = calculateAlarmTargets(
            selectedTime = alarmTime,
            frequency = AlarmFrequency.Daily,
            selectedDays = emptySet(),
            cleanLabel = "Morning Alarm",
            currentDateTime = monday10Am,
            zone = zone
        )

        assertEquals(1, targets.size)
        val (epoch, repeat, label) = targets.first()
        val scheduledDateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epoch), zone)

        assertEquals(LocalDate.of(2026, 10, 27), scheduledDateTime.toLocalDate())
        assertEquals(6, scheduledDateTime.hour)
        assertEquals(30, scheduledDateTime.minute)
        assertEquals(ReminderRepeat.Daily, repeat)
        assertEquals("Morning Alarm", label)
    }

    @Test
    fun dayOfWeekAlarm_singleDay_schedulesWeeklyOnTargetDay() {
        // Today is Monday. Target is Wednesday 8:00 AM
        val alarmTime = LocalTime.of(8, 0)
        val targets = calculateAlarmTargets(
            selectedTime = alarmTime,
            frequency = AlarmFrequency.DayOfWeek,
            selectedDays = setOf(DayOfWeek.WEDNESDAY),
            cleanLabel = "Team Standup",
            currentDateTime = monday10Am,
            zone = zone
        )

        assertEquals(1, targets.size)
        val (epoch, repeat, label) = targets.first()
        val scheduledDateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epoch), zone)

        assertEquals(LocalDate.of(2026, 10, 28), scheduledDateTime.toLocalDate()) // Wednesday
        assertEquals(DayOfWeek.WEDNESDAY, scheduledDateTime.dayOfWeek)
        assertEquals(8, scheduledDateTime.hour)
        assertEquals(0, scheduledDateTime.minute)
        assertEquals(ReminderRepeat.Weekly, repeat)
        assertEquals("Team Standup", label)
    }

    @Test
    fun dayOfWeekAlarm_sameDayEarlierTime_schedulesNextWeek() {
        // Today is Monday 10:00 AM. Target is Monday 7:00 AM (already passed today)
        val alarmTime = LocalTime.of(7, 0)
        val targets = calculateAlarmTargets(
            selectedTime = alarmTime,
            frequency = AlarmFrequency.DayOfWeek,
            selectedDays = setOf(DayOfWeek.MONDAY),
            cleanLabel = "Monday Alarm",
            currentDateTime = monday10Am,
            zone = zone
        )

        assertEquals(1, targets.size)
        val (epoch, repeat, label) = targets.first()
        val scheduledDateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epoch), zone)

        // Next Monday is 2026-11-02
        assertEquals(LocalDate.of(2026, 11, 2), scheduledDateTime.toLocalDate())
        assertEquals(DayOfWeek.MONDAY, scheduledDateTime.dayOfWeek)
        assertEquals(ReminderRepeat.Weekly, repeat)
        assertEquals("Monday Alarm", label)
    }

    @Test
    fun dayOfWeekAlarm_multipleDays_createsAnAlarmForEachDay() {
        val alarmTime = LocalTime.of(7, 0)
        val targets = calculateAlarmTargets(
            selectedTime = alarmTime,
            frequency = AlarmFrequency.DayOfWeek,
            selectedDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
            cleanLabel = "Gym Alarm",
            currentDateTime = monday10Am,
            zone = zone
        )

        assertEquals(2, targets.size)
        targets.forEach { (_, repeat, label) ->
            assertEquals(ReminderRepeat.Weekly, repeat)
            assertTrue(label.startsWith("Gym Alarm ("))
        }
    }

    @Test
    fun scheduleSummary_showsAccurateCountdown() {
        val (summary, countdown) = calculateScheduleSummary(
            time = LocalTime.of(12, 0), // 2 hours after 10:00 AM
            frequency = AlarmFrequency.Once,
            selectedDays = emptySet(),
            is24Hour = false,
            now = monday10Am
        )

        assertTrue(summary.contains("today"))
        assertTrue(countdown.contains("2h"))
    }
}
