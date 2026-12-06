package com.recall.app.ui.screens

import com.recall.app.ask.InsightItem
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EchoNextDaysCardTest {
    private fun item(days: Int?) = InsightItem(
        title = "x", subtitle = "y", badge = "", date = days?.let { LocalDate.of(2026, 11, 10).plusDays(it.toLong()) }, daysAway = days,
    )

    @Test fun headlineCountsItemsAndNamesTheFirstOne() {
        assertEquals(
            "Three things need you in the next 7 days. The first one is in 2 days.",
            echoNextDaysHeadline(listOf(item(2), item(5), item(6))),
        )
    }

    @Test fun headlineHandlesOneItemAndNearDates() {
        assertEquals("One thing needs you in the next 7 days. It is today.", echoNextDaysHeadline(listOf(item(0))))
        assertEquals("Two things need you in the next 7 days. The first one is tomorrow.", echoNextDaysHeadline(listOf(item(1), item(3))))
    }

    @Test fun headlineIsNullWhenEmptyAndOmitsDateWhenUnknown() {
        assertNull(echoNextDaysHeadline(emptyList()))
        assertEquals("One thing needs you in the next 7 days.", echoNextDaysHeadline(listOf(item(null))))
    }

    @Test fun shortcutMatchIgnoresCaseAndPunctuation() {
        assertEquals(EchoShortcutAsk.COMING_UP, EchoShortcutAsk.match("What’s coming up?"))
        assertEquals(EchoShortcutAsk.RECENT, EchoShortcutAsk.match("what did I add this week"))
        assertNull(EchoShortcutAsk.match("remind me to call mom"))
        assertNull(EchoShortcutAsk.match(null))
    }
}
