package com.recall.app.ask

import com.recall.app.reminders.ReminderParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AskRecallReminderFollowUpTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-03T06:30:15Z"), ZoneId.of("Asia/Kolkata"))

    private fun start(input: String): AskRecallReminderFollowUp {
        val intent = AskRecallIntentRouter.route(input, emptyList(), clock) as AskRecallIntent.CreateReminder
        return AskRecallReminderFollowUp().also { it.begin(intent) }
    }

    private fun updated(outcome: ReminderFollowUpOutcome): AskRecallIntent.CreateReminder =
        (outcome as ReminderFollowUpOutcome.Updated).intent

    @Test
    fun pastTimeFollowedByTomorrowUpdatesSameReminder() {
        val context = start("Remind me 12 AM XYZ")
        val original = ReminderParser.parse("Remind me 12 AM XYZ", clock)
        assertNotNull(original.problem)
        assertFalse(original.dateSpecified)

        val correction = updated(context.resolve("tomorrow", clock))

        assertEquals(original.title, correction.parsed.title)
        assertEquals(LocalDate.of(2026, 10, 4), correction.parsed.date)
        assertEquals(LocalTime.MIDNIGHT, correction.parsed.time)
        assertTrue(correction.parsed.scheduledAt!! > clock.millis())
        assertNull(correction.parsed.problem)
    }

    @Test
    fun dateCorrectionPreservesOriginalTimeAndTitle() {
        val context = start("Remind me to submit report on October 2 at 2 PM")

        val correction = updated(context.resolve("next Monday", clock))

        assertEquals("Submit report", correction.parsed.title)
        assertEquals(LocalDate.of(2026, 10, 5), correction.parsed.date)
        assertEquals(LocalTime.of(14, 0), correction.parsed.time)
    }

    @Test
    fun timeCorrectionPreservesExplicitDateAndTitle() {
        val context = start("Remind me to call dentist tomorrow at 8 AM")

        val correction = updated(context.resolve("2 PM", clock))

        assertEquals("Call dentist", correction.parsed.title)
        assertEquals(LocalDate.of(2026, 10, 4), correction.parsed.date)
        assertEquals(LocalTime.of(14, 0), correction.parsed.time)
    }

    @Test
    fun naturalCorrectionPrefixUpdatesThePendingReminder() {
        val context = start("Remind me to call dentist tomorrow at 8 AM")

        val correction = updated(context.resolve("Actually, make it 6 PM", clock))

        assertEquals("Call dentist", correction.parsed.title)
        assertEquals(LocalDate.of(2026, 10, 4), correction.parsed.date)
        assertEquals(LocalTime.of(18, 0), correction.parsed.time)
    }

    @Test
    fun ambiguousReplyAsksAndKeepsPendingReminder() {
        val context = start("Remind me to call dentist tomorrow at 8 AM")

        val outcome = context.resolve("maybe", clock)

        assertTrue(outcome is ReminderFollowUpOutcome.Clarification)
        assertNotNull(context.pending)
    }

    @Test
    fun cancellationClearsPendingReminder() {
        val context = start("Remind me to call dentist tomorrow at 8 AM")

        assertEquals(ReminderFollowUpOutcome.Cancelled, context.resolve("cancel reminder", clock))
        assertNull(context.pending)
    }

    @Test
    fun successfulSaveClearsPendingReminder() {
        val context = start("Remind me to call dentist tomorrow at 8 AM")
        context.resolve("2 PM", clock)

        context.markSaved()

        assertNull(context.pending)
    }

    @Test
    fun explicitReplacementClearsPendingReminder() {
        val context = start("Remind me to call dentist tomorrow at 8 AM")

        assertEquals(ReminderFollowUpOutcome.Replaced, context.resolve("open the second one", clock))
        assertNull(context.pending)
    }
}
