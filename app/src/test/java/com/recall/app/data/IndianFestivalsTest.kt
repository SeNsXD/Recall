package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class IndianFestivalsTest {
    @Test
    fun matchesCalendarSpellings() {
        assertEquals(Festival.EidUlAdha, IndianFestivals.match("Id-ul-Zuha (Bakrid)"))
        assertEquals(Festival.EidUlFitr, IndianFestivals.match("Eid al-Fitr"))
        assertEquals(Festival.Diwali, IndianFestivals.match("Diwali/Deepavali"))
        assertEquals(Festival.Dussehra, IndianFestivals.match("Dussehra"))
        assertEquals(Festival.KrishnaJanmashtami, IndianFestivals.match("Janmashtami"))
        assertEquals(Festival.GuruNanakJayanti, IndianFestivals.match("Guru Nanak's Birthday"))
        assertEquals(Festival.NewYear, IndianFestivals.match("New Year's Day"))
        assertEquals(Festival.Holi, IndianFestivals.match("Holi"))
    }

    @Test
    fun unlistedOrLookAlikeDaysAreIgnored() {
        assertNull(IndianFestivals.match("Christmas Eve"))
        assertNull(IndianFestivals.match("New Year's Eve"))
        assertNull(IndianFestivals.match("Holika Dahan"))
        assertNull(IndianFestivals.match("Holidays in India"))
        assertNull(IndianFestivals.match("Karka Sankranti"))
        assertNull(IndianFestivals.match(""))
        assertNull(IndianFestivals.match(null))
    }

    @Test
    fun goodFridayIsTwoDaysBeforeEaster() {
        assertEquals(LocalDate.of(2026, 4, 5), IndianFestivals.easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), IndianFestivals.easterSunday(2027))
        val days = IndianFestivals.builtIn(LocalDate.of(2026, 3, 25), 30)
        assertEquals(LocalDate.of(2026, 4, 3), days.single { it.festival == Festival.GoodFriday }.date)
    }

    @Test
    fun builtInKeepsOnlyListedDaysInsideTheHorizon() {
        // 21 Oct + 60 days ends before Christmas, and Gandhi Jayanti and Dussehra have passed.
        val october = IndianFestivals.builtIn(LocalDate.of(2026, 10, 21), 60).sortedBy { it.date }.map { it.festival }
        assertEquals(listOf(Festival.DurgaPuja, Festival.Diwali, Festival.ChhathPuja, Festival.GuruNanakJayanti), october)
        val days = IndianFestivals.builtIn(LocalDate.of(2026, 12, 1), 60)
        assertEquals(listOf(Festival.Christmas, Festival.NewYear, Festival.RepublicDay), days.sortedBy { it.date }.map { it.festival })
        assertEquals(24, days.single { it.festival == Festival.Christmas }.daysAway)
    }

    @Test
    fun ongoingDurgaPujaShowsUntilItEnds() {
        val onLastDay = IndianFestivals.builtIn(LocalDate.of(2026, 10, 21), 60)
        val puja = onLastDay.single { it.festival == Festival.DurgaPuja }
        assertEquals(0, puja.daysAway)
        assertEquals(LocalDate.of(2026, 10, 21), puja.endDate)
        assertEquals(Festival.DurgaPuja, IndianFestivals.soonest(onLastDay, 3).first().festival)
        assertEquals(8, onLastDay.single { it.festival == Festival.Diwali }.date.dayOfMonth)
        assertTrue(IndianFestivals.builtIn(LocalDate.of(2026, 10, 22), 60).none { it.festival == Festival.DurgaPuja })
    }

    @Test
    fun yearEndWrapsIntoNextYear() {
        val days = IndianFestivals.builtIn(LocalDate.of(2026, 12, 30), 60)
        assertTrue(days.any { it.festival == Festival.RepublicDay && it.date == LocalDate.of(2027, 1, 26) })
    }

    @Test
    fun soonestKeepsOneEntryPerFestivalNearestFirst() {
        val today = LocalDate.of(2026, 10, 18)
        val days = listOf(
            SpecialDay("Durga Puja", today.plusDays(2), 2, Festival.DurgaPuja),
            SpecialDay("Durga Puja", today.plusDays(1), 1, Festival.DurgaPuja),
            SpecialDay("Dussehra (Vijayadashami)", today.plusDays(3), 3, Festival.Dussehra),
        )
        val result = IndianFestivals.soonest(days, 3)
        assertEquals(listOf(Festival.DurgaPuja, Festival.Dussehra), result.map { it.festival })
        assertEquals(1, result.first().daysAway)
    }
}
