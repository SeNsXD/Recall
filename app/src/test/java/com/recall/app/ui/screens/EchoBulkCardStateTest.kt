package com.recall.app.ui.screens

import com.recall.app.ask.AskRecallTranscriptLine
import com.recall.app.ask.BulkActionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoBulkCardStateTest {
    private fun row(key: String, action: String?, batch: String? = "100", type: String? = ECHO_BULK_CARD_TYPE, detail: String? = "6") =
        AskRecallTranscriptLine(key, "assistant", "Moved", 1L, true, cardType = type, cardAction = action, cardTarget = batch, cardDetail = detail)

    @Test fun liveCardFollowsTheRealUndoWindow() {
        assertEquals(EchoBulkOutcome.Done, liveBulkOutcome(false, 0L, 9_999L))
        assertEquals(EchoBulkOutcome.Expired, liveBulkOutcome(false, 0L, ECHO_UNDO_WINDOW_MS))
        assertEquals(EchoBulkOutcome.Undone, liveBulkOutcome(true, 0L, 50_000L))
    }

    @Test fun remainingTimeIsClampedAndRoundedUp() {
        assertEquals(ECHO_UNDO_WINDOW_MS, undoRemainingMs(5_000L, 1_000L))
        assertEquals(0L, undoRemainingMs(0L, 60_000L))
        assertEquals(10, undoSecondsLeft(9_100L))
        assertEquals(1, undoSecondsLeft(1L))
        assertEquals(0, undoSecondsLeft(0L))
    }

    @Test fun reloadedDoneRowIsExpiredAndReadOnly() {
        assertEquals(EchoBulkOutcome.Expired, historyBulkOutcome(ECHO_BULK_DONE))
        assertEquals(EchoBulkOutcome.Undone, historyBulkOutcome(ECHO_BULK_UNDONE))
        assertEquals(EchoBulkOutcome.Cancelled, historyBulkOutcome(ECHO_BULK_CANCELLED))
    }

    @Test fun collapsesDoneAndUndoneRowsOfOneBatch() {
        val plain = row("p", null, batch = null, type = null)
        val out = collapseBulkCardLines(listOf(row("a", ECHO_BULK_DONE), plain, row("b", ECHO_BULK_UNDONE), row("c", ECHO_BULK_DONE, batch = "200")))
        assertEquals(listOf("a", "p", "c"), out.map { it.key })
        assertEquals(ECHO_BULK_UNDONE, out[0].cardAction)
        assertEquals(ECHO_BULK_DONE, out[2].cardAction)
    }

    @Test fun historySavesOnlyACount() {
        assertEquals(6, historyBulkCount(row("a", ECHO_BULK_DONE)))
        assertEquals(0, historyBulkCount(row("a", ECHO_BULK_DONE, detail = "Dinner")))
    }

    @Test fun labelsAndSelection() {
        assertEquals("Move 6 to Bin", bulkConfirmLabel(BulkActionKind.MoveReceiptsToBin(), 6))
        assertTrue(bulkItemsSelectable(BulkActionKind.MoveReceiptsToBin()))
        assertFalse(bulkItemsSelectable(BulkActionKind.UntickChecklist("Trip")))
        assertEquals("Moved 1 receipt to Bin", bulkMovedText(1))
    }

    @Test fun splitsTitleAndAmount() {
        assertEquals("Dinner" to "₹1,200", splitBulkLabel("Dinner — ₹1,200"))
        assertEquals("Just a name" to null, splitBulkLabel("Just a name"))
    }

    @Test fun headlineKeepsOnlyTheFirstSentenceWhenRowsFollow() {
        assertEquals("You have 2 things due.", echoAnswerHeadline("You have 2 things due.\n• Laptop\n• Phone", true))
        assertEquals("Hello.\n• a", echoAnswerHeadline("Hello.\n• a", false))
    }
}
