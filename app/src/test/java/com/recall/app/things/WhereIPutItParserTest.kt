package com.recall.app.things

import com.recall.app.reminders.ReminderParser
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class WhereIPutItParserTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-03T06:30:00Z"), ZoneId.of("Asia/Kolkata"))
    private fun parse(text: String) = WhereIPutItParser.parse(text, clock)

    @Test fun passport() {
        val result = parse("I kept my passport in the blue suitcase")
        assertEquals("Passport", result.item)
        assertEquals("Blue suitcase", result.location)
        assertEquals(LocalDate.of(2026, 10, 3), result.storedOn)
        assertNull(result.reminder)
    }
    @Test fun airPodsYesterday() {
        val result = parse("I put my AirPods in my desk drawer yesterday")
        assertEquals("AirPods", result.item)
        assertEquals("Desk drawer", result.location)
        assertEquals(LocalDate.of(2026, 10, 2), result.storedOn)
    }
    @Test fun keys() {
        val result = parse("My keys are in the kitchen drawer")
        assertEquals("Keys", result.item)
        assertEquals("Kitchen drawer", result.location)
    }
    @Test fun tomorrowReminderUsesSharedParser() {
        val result = parse("I kept my passport in the blue suitcase, remind me tomorrow at 8pm")
        assertEquals("Blue suitcase", result.location)
        assertEquals(LocalDate.of(2026, 10, 3), result.storedOn)
        assertEquals(ReminderParser.parse("remind me tomorrow at 8pm", clock).scheduledAt, result.reminder?.scheduledAt)
        assertEquals("Find Passport", result.reminder?.title)
    }
    @Test fun nextMondayReminder() {
        val result = parse("I put my documents in the cupboard, remind me next Monday at 10am")
        assertEquals("Documents", result.item)
        assertEquals("Cupboard", result.location)
        assertEquals(LocalDate.of(2026, 10, 5), result.reminder?.date)
        assertNotNull(result.reminder?.scheduledAt)
    }
    @Test fun missingItem() {
        val result = parse("I kept in the drawer")
        assertTrue(result.missingItem)
        assertEquals("Drawer", result.location)
    }
    @Test fun missingLocation() {
        val result = parse("I kept my passport")
        assertEquals("Passport", result.item)
        assertTrue(result.missingLocation)
        assertTrue(parse("I kept my passport in").missingLocation)
    }
    @Test fun storageTimeIsNotAnAlarm() {
        val result = parse("I put my passport in the drawer at 8pm")
        assertEquals("Passport", result.item)
        assertEquals("Drawer", result.location)
        assertEquals("8pm", result.storedTimeText)
        assertNull(result.reminderText)
        assertNull(result.reminder)
    }
    @Test fun commonVerbsAndArticles() {
        assertEquals("Bedroom cupboard", parse("I left my documents in the bedroom cupboard").location)
        assertEquals("Black backpack", parse("I stored my charger in the black backpack").location)
        assertEquals("Blue suitcase", parse("I kept my passport inside the blue suitcase today").location)
        assertEquals("Spare keys", parse("My spare keys are in the kitchen drawer").item)
    }
    @Test fun incompleteReminderDoesNotGuess() {
        listOf("remind me tomorrow", "remind me at 8", "remind me tomorrow at 8").forEach {
            val result = parse("I kept my passport in the drawer, $it")
            assertNotNull(result.reminder)
            assertNull(result.reminder?.scheduledAt)
        }
    }
    @Test fun spokenNumberUsesSharedParser() {
        val result = parse("I kept my passport in the drawer, remind me in two hours")
        assertEquals(clock.millis() + 2 * 3_600_000, result.reminder?.scheduledAt)
    }
    @Test fun noGuessForUnknownOrNegatedRequest() {
        assertTrue(parse("Somewhere over there").missingItem)
        assertTrue(parse("I kept it in the drawer").missingItem)
        assertTrue(parse("I kept my keys somewhere").missingLocation)
        val result = parse("I kept my keys in the drawer, don't remind me at 8pm")
        assertNull(result.reminder)
        assertNotNull(result.problem)
    }
    @Test fun storedYesterdayAndFutureReminderRemainSeparate() {
        val result = parse("I put my watch in the drawer yesterday, remind me tomorrow at 8pm")
        assertEquals(LocalDate.of(2026, 10, 2), result.storedOn)
        assertEquals(LocalDate.of(2026, 10, 4), result.reminder?.date)
    }
}
