package com.recall.app.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class QuietHoursTest {
    private val start = LocalTime.of(22, 0)
    private val end = LocalTime.of(7, 0)

    @Test
    fun isInsideMidnightCrossingWindow() {
        // Window: 22:00 to 07:00
        assertTrue("22:00 is start (inclusive)", QuietHours.isInside(LocalTime.of(22, 0), start, end))
        assertTrue("23:30 is inside", QuietHours.isInside(LocalTime.of(23, 30), start, end))
        assertTrue("00:00 midnight is inside", QuietHours.isInside(LocalTime.of(0, 0), start, end))
        assertTrue("04:15 is inside", QuietHours.isInside(LocalTime.of(4, 15), start, end))
        assertTrue("06:59 is inside", QuietHours.isInside(LocalTime.of(6, 59), start, end))

        assertFalse("07:00 is end (exclusive)", QuietHours.isInside(LocalTime.of(7, 0), start, end))
        assertFalse("08:00 is outside", QuietHours.isInside(LocalTime.of(8, 0), start, end))
        assertFalse("12:00 noon is outside", QuietHours.isInside(LocalTime.of(12, 0), start, end))
        assertFalse("21:59 is outside", QuietHours.isInside(LocalTime.of(21, 59), start, end))
    }

    @Test
    fun isInsideSameDayWindow() {
        val daytimeStart = LocalTime.of(13, 0)
        val daytimeEnd = LocalTime.of(17, 0)

        assertTrue(QuietHours.isInside(LocalTime.of(13, 0), daytimeStart, daytimeEnd))
        assertTrue(QuietHours.isInside(LocalTime.of(15, 30), daytimeStart, daytimeEnd))
        assertFalse(QuietHours.isInside(LocalTime.of(12, 59), daytimeStart, daytimeEnd))
        assertFalse(QuietHours.isInside(LocalTime.of(17, 0), daytimeStart, daytimeEnd))
        assertFalse(QuietHours.isInside(LocalTime.of(20, 0), daytimeStart, daytimeEnd))
    }

    @Test
    fun emptyWindowNeverInside() {
        val same = LocalTime.of(10, 0)
        assertFalse(QuietHours.isInside(LocalTime.of(10, 0), same, same))
        assertFalse(QuietHours.isInside(LocalTime.of(11, 0), same, same))
    }

    @Test
    fun nextDeliveryTimeOutsideQuietHoursRemainsUnchanged() {
        val dt = LocalDateTime.of(2026, 10, 5, 14, 30)
        val delivery = QuietHours.nextDeliveryTime(dt, start, end)
        assertEquals(dt, delivery)
    }

    @Test
    fun nextDeliveryTimeInsideQuietHoursBeforeMidnight() {
        // 23:00 on Oct 5 -> should deliver at 07:00 on Oct 6
        val dt = LocalDateTime.of(2026, 10, 5, 23, 0)
        val delivery = QuietHours.nextDeliveryTime(dt, start, end)
        assertEquals(LocalDateTime.of(2026, 10, 6, 7, 0), delivery)
    }

    @Test
    fun nextDeliveryTimeInsideQuietHoursAfterMidnight() {
        // 03:30 on Oct 6 -> should deliver at 07:00 on Oct 6
        val dt = LocalDateTime.of(2026, 10, 6, 3, 30)
        val delivery = QuietHours.nextDeliveryTime(dt, start, end)
        assertEquals(LocalDateTime.of(2026, 10, 6, 7, 0), delivery)
    }

    @Test
    fun nextDeliveryMillisPreservesZone() {
        val zone = ZoneId.of("Asia/Kolkata")
        val dt = LocalDateTime.of(2026, 10, 5, 23, 0)
        val millis = dt.atZone(zone).toInstant().toEpochMilli()
        val expectedDeliveryMillis = LocalDateTime.of(2026, 10, 6, 7, 0).atZone(zone).toInstant().toEpochMilli()

        val actual = QuietHours.nextDeliveryMillis(millis, start, end, zone)
        assertEquals(expectedDeliveryMillis, actual)
    }
}
