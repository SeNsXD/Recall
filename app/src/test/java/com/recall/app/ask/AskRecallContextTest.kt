package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class AskRecallContextTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-12T12:00:00Z"), ZoneId.of("Asia/Kolkata"))

    @Test
    fun screenshotReferenceReusesOnlyRecentSearchTerms() {
        val previous = AskRecallIntent.Search(listOf("email", "confirmation"))
        val result = AskRecallContext.screenshotSearch("Find that screenshot I mentioned earlier", previous)
        assertEquals(AskRecallIntent.Search(listOf("email", "confirmation"), "Screenshots"), result)
        assertTrue(AskRecallContext.screenshotSearch("Find that screenshot I mentioned earlier", null) is AskRecallIntent.Unknown)
        assertEquals(AskRecallIntent.Search(listOf("email"), "Screenshots"),
            AskRecallContext.screenshotSearch("Show me the screenshot", AskRecallIntent.Search(listOf("email"))))
    }

    @Test
    fun extractedTextMustBeExplicitlySavedAsANote() {
        assertEquals(AskRecallIntent.SaveText("Meeting at 6 PM", "Notes"),
            AskRecallContext.extractedTextNote("Save this information as a note", "Meeting at 6 PM"))
        assertEquals(null, AskRecallContext.extractedTextNote("What does this say?", "Meeting at 6 PM"))
    }

    @Test
    fun referencedReminderUsesTheUnambiguousItemAndLocalDate() {
        val result = AskRecallContext.reminderAboutReference("Remind me about this tomorrow", "Laptop warranty", clock)
        assertTrue(result is AskRecallIntent.CreateReminder)
        assertEquals(LocalDate.of(2026, 10, 13), (result as AskRecallIntent.CreateReminder).parsed.date)
        assertEquals("Which saved item should I remind you about? Open one result or name the item.",
            (AskRecallContext.reminderAboutReference("Remind me about this tomorrow", null, clock) as AskRecallIntent.Unknown).prompt)
    }
}
