package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PersonalDaysTest {
    @Test
    fun parsesBirthdayAndAnniversaryTitles() {
        assertEquals(PersonalDayTitle(Festival.Birthday, "Riya"), CalendarDays.parsePersonalDay("Riya's birthday"))
        assertEquals(PersonalDayTitle(Festival.Birthday, "Riya"), CalendarDays.parsePersonalDay("Riya\u2019s Birthday"))
        assertEquals(PersonalDayTitle(Festival.Birthday, "Riya"), CalendarDays.parsePersonalDay("Birthday: Riya"))
        assertEquals(PersonalDayTitle(Festival.Anniversary, "Mom & Papa"), CalendarDays.parsePersonalDay("Mom & Papa's anniversary"))
        assertNull(CalendarDays.parsePersonalDay("Team meeting"))
        assertNull(CalendarDays.parsePersonalDay(null))
    }

    @Test
    fun onlyBirthdayCalendarsAreRead() {
        assertTrue(CalendarDays.isPersonalDaysCalendar("Birthdays", "addressbook#contacts@group.v.calendar.google.com"))
        assertTrue(CalendarDays.isPersonalDaysCalendar("Family birthdays", null))
        assertFalse(CalendarDays.isPersonalDaysCalendar("Work", "me@example.com"))
        assertFalse(CalendarDays.isPersonalDaysCalendar("Holidays in India", "en.indian#holiday@group.v.calendar.google.com"))
    }

    @Test
    fun personalDaysKeepEveryPersonAndGoFirstOnTheSameDay() {
        val today = LocalDate.of(2026, 11, 8)
        val festivals = listOf(SpecialDay("Diwali (Deepavali)", today, 0, Festival.Diwali))
        val personal = listOf(
            SpecialDay("Riya", today, 0, Festival.Birthday),
            SpecialDay("Papa", today.plusDays(3), 3, Festival.Birthday),
        )
        val result = IndianFestivals.withPersonal(festivals, personal, 3)
        assertEquals(listOf("Riya", "Diwali (Deepavali)", "Papa"), result.map { it.title })
    }
}
