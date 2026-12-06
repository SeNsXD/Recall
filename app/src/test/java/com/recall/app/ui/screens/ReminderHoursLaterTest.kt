package com.recall.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ReminderHoursLaterTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    @Test
    fun parseHoursLaterInput_acceptsValidIntegersAndDecimals() {
        assertEquals(2.0, parseHoursLaterInput("2")!!, 0.0001)
        assertEquals(1.5, parseHoursLaterInput("1.5")!!, 0.0001)
        assertEquals(0.5, parseHoursLaterInput(" 0.5 ")!!, 0.0001)
        assertEquals(2.25, parseHoursLaterInput("2,25")!!, 0.0001)
        assertEquals(MAX_HOURS_LATER, parseHoursLaterInput("8760")!!, 0.0001)
    }

    @Test
    fun parseHoursLaterInput_rejectsBlankNonPositiveAndOutOfRange() {
        assertNull(parseHoursLaterInput(""))
        assertNull(parseHoursLaterInput("   "))
        assertNull(parseHoursLaterInput("0"))
        assertNull(parseHoursLaterInput("-2"))
        assertNull(parseHoursLaterInput("abc"))
        assertNull(parseHoursLaterInput("NaN"))
        assertNull(parseHoursLaterInput("Infinity"))
        assertNull(parseHoursLaterInput("8761"))
    }

    @Test
    fun computeHoursLaterTarget_addsWholeAndFractionalHoursSameDay() {
        val nowMillis = LocalDateTime.of(2026, 6, 15, 10, 0, 0)
            .atZone(utc)
            .toInstant()
            .toEpochMilli()

        val twoHours = computeHoursLaterTarget(2.0, nowMillis = nowMillis, zone = utc)
        assertNotNull(twoHours)
        assertEquals(LocalDate.of(2026, 6, 15), twoHours!!.date)
        assertEquals(LocalTime.of(12, 0), twoHours.time)

        val ninetyMinutes = computeHoursLaterTarget(1.5, nowMillis = nowMillis, zone = utc)
        assertNotNull(ninetyMinutes)
        assertEquals(LocalDate.of(2026, 6, 15), ninetyMinutes!!.date)
        assertEquals(LocalTime.of(11, 30), ninetyMinutes.time)
    }

    @Test
    fun computeHoursLaterTarget_rollsOverMidnightAndMonthEnd() {
        val lateJanMillis = LocalDateTime.of(2026, 1, 31, 23, 15, 0)
            .atZone(utc)
            .toInstant()
            .toEpochMilli()

        val target = computeHoursLaterTarget(2.5, nowMillis = lateJanMillis, zone = utc)
        assertNotNull(target)
        assertEquals(LocalDate.of(2026, 2, 1), target!!.date)
        assertEquals(LocalTime.of(1, 45), target.time)
        assertTrue(target.triggerAtMillis > lateJanMillis)
    }

    @Test
    fun computeHoursLaterTarget_tinyPositiveOffsetAlwaysProducesFutureTimestamp() {
        val nowMillis = LocalDateTime.of(2026, 6, 15, 10, 0, 45)
            .atZone(utc)
            .toInstant()
            .toEpochMilli()

        val target = computeHoursLaterTarget(0.01, nowMillis = nowMillis, zone = utc)
        assertNotNull(target)
        assertTrue(target!!.triggerAtMillis > nowMillis)
    }

    @Test
    fun formatHoursLaterPreview_usesTodayTomorrowAndDateLabels() {
        val nowMillis = LocalDateTime.of(2026, 6, 15, 10, 0, 0)
            .atZone(utc)
            .toInstant()
            .toEpochMilli()

        val todayTarget = computeHoursLaterTarget(3.0, nowMillis = nowMillis, zone = utc)!!
        assertEquals("Triggers today at 13:00", formatHoursLaterPreview(todayTarget, is24Hour = true, nowMillis = nowMillis, zone = utc))

        val tomorrowTarget = computeHoursLaterTarget(20.0, nowMillis = nowMillis, zone = utc)!!
        assertEquals("Triggers tomorrow at 06:00", formatHoursLaterPreview(tomorrowTarget, is24Hour = true, nowMillis = nowMillis, zone = utc))
    }
}
