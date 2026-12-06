package com.recall.app.ui.components

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParseFlexibleDateTest {
    private val today = LocalDate.of(2026, 10, 12)

    @Test fun acceptsYearsOtherThanThisOne() {
        assertEquals(LocalDate.of(2027, 8, 26), parseFlexibleDate("26 Aug 2027", today))
        assertEquals(LocalDate.of(2027, 8, 26), parseFlexibleDate("26/08/27", today))
        assertEquals(LocalDate.of(2028, 1, 5), parseFlexibleDate("5-1-2028", today))
        assertEquals(LocalDate.of(2027, 8, 26), parseFlexibleDate("2027-08-26", today))
    }

    @Test fun stillAcceptsThisYearAndDatesWithoutYear() {
        assertEquals(LocalDate.of(2026, 10, 22), parseFlexibleDate("22/10/2026", today))
        assertEquals(LocalDate.of(2027, 3, 1), parseFlexibleDate("1 Mar", today))
        assertEquals(LocalDate.of(2026, 12, 1), parseFlexibleDate("1 Dec", today))
    }

    @Test fun rejectsNonsense() {
        assertNull(parseFlexibleDate("32/01/2027", today))
        assertNull(parseFlexibleDate("hello", today))
    }
}
