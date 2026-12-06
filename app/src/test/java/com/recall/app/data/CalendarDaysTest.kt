package com.recall.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarDaysTest {
    @Test
    fun onlyHolidayAndFestivalCalendarsCount() {
        assertTrue(CalendarDays.isSpecialDaysCalendar("Holidays in India", "en.indian#holiday@group.v.calendar.google.com"))
        assertTrue(CalendarDays.isSpecialDaysCalendar(null, "en.indian#holiday@group.v.calendar.google.com"))
        assertTrue(CalendarDays.isSpecialDaysCalendar("Hindu Festivals", null))
        assertFalse(CalendarDays.isSpecialDaysCalendar("Work", "me@example.com"))
        assertFalse(CalendarDays.isSpecialDaysCalendar(null, null))
    }
}
