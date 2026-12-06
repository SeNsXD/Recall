package com.recall.app.ask

import com.recall.app.data.local.ReminderEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskRecallReminderActionsTest {
    private val now = 1_000_000L
    private fun reminder(id: Long, title: String, at: Long) = ReminderEntity(id, title, null, at, true, 0, 0)

    @Test fun cancelNamesTheReminder() {
        val request = AskRecallReminderActions.parse("cancel my dentist reminder")
        assertEquals(ReminderActionKind.Delete, request?.kind)
        assertEquals("dentist", request?.query)
    }

    @Test fun cancelWithoutNameMeansTheNextOne() {
        assertNull(AskRecallReminderActions.parse("delete the next reminder")?.query)
    }

    @Test fun cancellingEverythingIsRefused() {
        assertNotNull(AskRecallReminderActions.parse("cancel all my reminders")?.problem)
    }

    @Test fun otherCancellationsAreNotReminderActions() {
        assertNull(AskRecallReminderActions.parse("cancel my netflix subscription"))
        assertNull(AskRecallReminderActions.parse("remind me to call mom at 6pm"))
    }

    @Test fun snoozeUnderstandsDurations() {
        val half = AskRecallReminderActions.parse("snooze my reminder by 30 minutes")
        assertEquals(ReminderActionKind.Snooze, half?.kind)
        assertEquals(30L, half?.deltaMinutes)
        assertNull(half?.query)
        assertEquals(120L, AskRecallReminderActions.parse("postpone the dentist reminder by 2 hours")?.deltaMinutes)
        assertEquals(30L, AskRecallReminderActions.parse("snooze my reminder for half an hour")?.deltaMinutes)
        assertEquals(10L, AskRecallReminderActions.parse("snooze my reminder")?.deltaMinutes)
        assertEquals(1440L, AskRecallReminderActions.parse("postpone the gym reminder to tomorrow")?.deltaMinutes)
    }

    @Test fun resolveListsInsteadOfGuessing() {
        val list = listOf(reminder(1, "Dentist visit", now + 10), reminder(2, "Dentist bill", now + 20), reminder(3, "Gym", now + 30))
        assertTrue(AskRecallReminderActions.resolve("dentist", list, now) is ReminderMatch.Many)
        assertEquals(3L, (AskRecallReminderActions.resolve("gym", list, now) as ReminderMatch.One).reminder.id)
        assertEquals(1L, (AskRecallReminderActions.resolve(null, list, now) as ReminderMatch.One).reminder.id)
        assertTrue(AskRecallReminderActions.resolve("passport", list, now) is ReminderMatch.None)
    }
}
