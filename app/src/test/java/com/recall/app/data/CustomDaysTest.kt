package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CustomDaysTest {
    private val yearly = CustomDay(1, "Riya", Festival.Birthday, 11, 14, null)

    @Test
    fun yearlyDayComesBackEveryYear() {
        assertEquals(LocalDate.of(2026, 11, 14), CustomDays.nextDate(yearly, LocalDate.of(2026, 11, 8)))
        assertEquals(LocalDate.of(2026, 11, 14), CustomDays.nextDate(yearly, LocalDate.of(2026, 11, 14)))
        assertEquals(LocalDate.of(2027, 11, 14), CustomDays.nextDate(yearly, LocalDate.of(2026, 11, 15)))
    }

    @Test
    fun leapDayFallsOnTheTwentyEighthInOtherYears() {
        val leap = CustomDay(2, "Leap", Festival.Custom, 2, 29, null)
        assertEquals(LocalDate.of(2027, 2, 28), CustomDays.nextDate(leap, LocalDate.of(2026, 12, 1)))
        assertEquals(LocalDate.of(2028, 2, 29), CustomDays.nextDate(leap, LocalDate.of(2028, 1, 1)))
    }

    @Test
    fun oneOffDayIsGoneOncePassed() {
        val once = CustomDay(3, "Wedding", Festival.Custom, 3, 3, 2027)
        assertEquals(LocalDate.of(2027, 3, 3), CustomDays.nextDate(once, LocalDate.of(2026, 10, 21)))
        assertNull(CustomDays.nextDate(once, LocalDate.of(2027, 3, 4)))
    }

    @Test
    fun upcomingKeepsOnlyDaysInsideTheHorizon() {
        val today = LocalDate.of(2026, 10, 21)
        val far = CustomDay(4, "Far", Festival.Anniversary, 12, 25, null)
        val result = CustomDays.upcoming(listOf(yearly, far), today, 30)
        assertEquals(listOf("Riya"), result.map { it.title })
        assertEquals(24, result.single().daysAway)
        assertEquals(Festival.Birthday, result.single().festival)
    }
}
