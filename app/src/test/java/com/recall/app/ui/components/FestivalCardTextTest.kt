package com.recall.app.ui.components

import com.recall.app.data.Festival
import com.recall.app.data.SpecialDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FestivalCardTextTest {

    @Test
    fun headlineBreaksIntoBalancedLines() {
        assertEquals("Shubho\nDurga Puja", balancedHeadline("Shubho Durga Puja"))
        assertEquals("Happy Diwali", balancedHeadline("Happy Diwali"))
        assertEquals("Holi", balancedHeadline("Holi"))
    }

    @Test
    fun dateChipShowsEndWhileUnderWay() {
        val durga = SpecialDay("Durga Puja", LocalDate.of(2026, 10, 16), 0, Festival.DurgaPuja, LocalDate.of(2026, 10, 21))
        assertEquals("Ends 21 Oct", festivalDateChip(durga))
        val ahead = durga.copy(daysAway = 3)
        assertEquals("16 Oct \u2013 21 Oct", festivalDateChip(ahead))
    }

    @Test
    fun specialDaysGetTodayWordingAndTwoDesigns() {
        val birthday = SpecialDay("Riya", LocalDate.of(2026, 10, 21), 0, Festival.Birthday)
        assertEquals("Today, 21 Oct", festivalDateChip(birthday))
        assertEquals("Tomorrow, 22 Oct", festivalDateChip(birthday.copy(date = LocalDate.of(2026, 10, 22), daysAway = 1)))
        assertEquals("In 3 days, 24 Oct", festivalDateChip(birthday.copy(date = LocalDate.of(2026, 10, 24), daysAway = 3)))
        val day1 = specialDayVariant(birthday, LocalDate.of(2026, 10, 21))
        val day2 = specialDayVariant(birthday, LocalDate.of(2026, 10, 22))
        assertTrue(day1 != day2)
        assertEquals(0, specialDayVariant(SpecialDay("Holi", LocalDate.of(2027, 3, 4), 10, Festival.Holi), LocalDate.of(2026, 10, 21)))
    }
}
