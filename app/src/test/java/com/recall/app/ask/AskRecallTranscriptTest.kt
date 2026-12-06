package com.recall.app.ask

import com.recall.app.data.local.AskMessageEntity
import com.recall.app.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Test

class AskRecallTranscriptTest {
    @Test
    fun exactReminderAndFollowUpReplaceSanitizedUserSummaries() {
        val history = listOf(
            AskMessageEntity(conversationId = "conversation", role = "user", displayText = "Set a reminder", timestamp = 100),
            AskMessageEntity(conversationId = "conversation", role = "recall", displayText = "Reminder needs a date.", timestamp = 101),
            AskMessageEntity(conversationId = "conversation", role = "user", displayText = "Set a reminder · 2026-10-10 · 00:00", timestamp = 200),
            AskMessageEntity(conversationId = "conversation", role = "recall", displayText = "Reminder ready for your confirmation.", timestamp = 201),
        )
        val originals = listOf(
            AskRecallOriginalMessage(1, 100, "Remind me to go on 12 AM"),
            AskRecallOriginalMessage(2, 200, "Tomorrow"),
        )

        val transcript = mergeAskRecallTranscript(history, originals, activeTurnStartedAt = null)

        assertEquals(
            listOf(
                "Remind me to go on 12 AM",
                "Reminder needs a date.",
                "Tomorrow",
                "Reminder ready for your confirmation.",
            ),
            transcript.map { it.text },
        )
    }

    @Test
    fun activeQuestionIsNotDuplicatedInPriorTranscript() {
        val history = listOf(
            AskMessageEntity(conversationId = "conversation", role = "user", displayText = "Set a reminder", timestamp = 100),
            AskMessageEntity(conversationId = "conversation", role = "user", displayText = "Set a reminder · 2026-10-10 · 00:00", timestamp = 200),
        )
        val originals = listOf(
            AskRecallOriginalMessage(1, 100, "Remind me to go on 12 AM"),
            AskRecallOriginalMessage(2, 200, "Tomorrow"),
        )

        val transcript = mergeAskRecallTranscript(history, originals, activeTurnStartedAt = 200)

        assertEquals(listOf("Remind me to go on 12 AM"), transcript.map { it.text })
    }

    @Test
    fun transcriptPreservesCardFieldsAndAttachmentForRichHistory() {
        val history = listOf(
            AskMessageEntity(
                conversationId = "conversation",
                role = "user",
                displayText = "2+2",
                timestamp = 100,
                attachmentUri = "content://com.recall.app.fileprovider/test.jpg",
                attachmentName = "test.jpg"
            ),
            AskMessageEntity(
                conversationId = "conversation",
                role = "recall",
                displayText = "2 + 2 = 4",
                timestamp = 101,
                cardType = "math",
                cardTitle = "4",
                cardDetail = "2 + 2",
                cardAction = "Copy Result",
                cardTarget = null
            ),
            AskMessageEntity(
                conversationId = "conversation",
                role = "recall",
                displayText = "Saved to Sticky Notes",
                timestamp = 201,
                cardType = "note_saved",
                cardTitle = "Grocery List",
                cardAction = "Open Sticky Notes",
                cardTarget = "Notes"
            )
        )

        val transcript = mergeAskRecallTranscript(history, emptyList(), activeTurnStartedAt = null)

        assertEquals(3, transcript.size)
        // User message with attachment
        assertEquals("content://com.recall.app.fileprovider/test.jpg", transcript[0].attachmentUri)
        assertEquals("test.jpg", transcript[0].attachmentName)

        // Math card
        assertEquals("math", transcript[1].cardType)
        assertEquals("4", transcript[1].cardTitle)
        assertEquals("2 + 2", transcript[1].cardDetail)

        // Note saved card
        assertEquals("note_saved", transcript[2].cardType)
        assertEquals("Grocery List", transcript[2].cardTitle)
        assertEquals("Open Sticky Notes", transcript[2].cardAction)
        assertEquals("Notes", transcript[2].cardTarget)
    }

    @Test
    fun searchCategoryLabelsAndRoutesSupportStickyNotesAndReminders() {
        assertEquals("Sticky Notes", AskRecallSearch.label("Notes"))
        assertEquals("Sticky Notes", AskRecallSearch.label("Sticky Notes"))
        assertEquals("Reminders", AskRecallSearch.label("Reminders"))

        assertEquals("Notes", AskRecallSearch.normalizedCategory("Sticky Notes"))
        assertEquals("Notes", AskRecallSearch.normalizedCategory("Sticky Note"))
        assertEquals("Reminders", AskRecallSearch.normalizedCategory("Reminder"))
        assertEquals("Reminders", AskRecallSearch.normalizedCategory("Reminders"))

        assertEquals(Routes.SAVED_NOTES, AskRecallSearch.categoryRoute("Sticky Notes"))
        assertEquals(Routes.REMINDERS, AskRecallSearch.categoryRoute("Reminders"))
    }
}
