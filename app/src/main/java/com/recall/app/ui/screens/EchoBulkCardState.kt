package com.recall.app.ui.screens

import com.recall.app.ask.AskRecallTranscriptLine
import com.recall.app.ask.BulkActionKind
import kotlin.math.ceil

/**
 * Pure rules for the "Move to Bin" action card (Echo UI phase 1). No Android and no Compose here, so the states and
 * the saved-history mapping can be unit tested.
 */

/**
 * How long Undo works after a bulk move. This is the same time the Undo snackbar stays up
 * (`SnackbarDuration.Long`, 10 seconds, see `RecallApp.undoMessage`), so the countdown ring never promises more or
 * less than the app really offers.
 */
internal const val ECHO_UNDO_WINDOW_MS = 10_000L

/** `cardType` of the saved-history row that stands for one finished (or cancelled) bulk move. */
internal const val ECHO_BULK_CARD_TYPE = "bin_batch"

internal const val ECHO_BULK_DONE = "done"
internal const val ECHO_BULK_UNDONE = "undone"
internal const val ECHO_BULK_CANCELLED = "cancelled"

internal enum class EchoBulkOutcome {
    /** Waiting for the person: checklist plus Confirm and Cancel. */
    Confirm,
    /** Moved, and Undo still works. */
    Done,
    /** Moved, then undone. */
    Undone,
    /** The person chose Cancel. Nothing moved. */
    Cancelled,
    /** Moved, and the undo time is over. Read-only; the way back is the Bin. */
    Expired,
}

/** What a live card should show right now. [undone] wins over the clock. */
internal fun liveBulkOutcome(
    undone: Boolean,
    appliedAt: Long,
    now: Long,
    window: Long = ECHO_UNDO_WINDOW_MS,
): EchoBulkOutcome = when {
    undone -> EchoBulkOutcome.Undone
    now - appliedAt >= window -> EchoBulkOutcome.Expired
    else -> EchoBulkOutcome.Done
}

/** Milliseconds of undo time left, never below 0 and never above [window]. */
internal fun undoRemainingMs(appliedAt: Long, now: Long, window: Long = ECHO_UNDO_WINDOW_MS): Long =
    (window - (now - appliedAt)).coerceIn(0L, window)

/** Whole seconds to show inside the ring: 10, 9 ... 1, then 0 only when the time is over. */
internal fun undoSecondsLeft(remainingMs: Long): Int = ceil(remainingMs / 1000.0).toInt()

/** A card loaded from saved history is always read-only. A "done" row means the undo time ran out with the app closed. */
internal fun historyBulkOutcome(cardAction: String?): EchoBulkOutcome = when (cardAction) {
    ECHO_BULK_UNDONE -> EchoBulkOutcome.Undone
    ECHO_BULK_CANCELLED -> EchoBulkOutcome.Cancelled
    else -> EchoBulkOutcome.Expired
}

/**
 * Saved history is insert-only, so one move can leave several rows (done, then undone). They share a batch id in
 * `cardTarget`. This keeps the first row of each batch, in its place in the chat, with the final outcome in
 * `cardAction`: undone beats done. Rows that are not bulk cards pass through untouched.
 */
internal fun collapseBulkCardLines(lines: List<AskRecallTranscriptLine>): List<AskRecallTranscriptLine> {
    val finalAction = HashMap<String, String?>()
    for (line in lines) {
        val batch = line.cardTarget
        if (line.cardType != ECHO_BULK_CARD_TYPE || batch == null) continue
        val previous = finalAction[batch]
        finalAction[batch] = if (previous == ECHO_BULK_UNDONE || line.cardAction == ECHO_BULK_UNDONE) ECHO_BULK_UNDONE else line.cardAction ?: previous
    }
    val seen = HashSet<String>()
    return lines.mapNotNull { line ->
        val batch = line.cardTarget
        when {
            line.cardType != ECHO_BULK_CARD_TYPE || batch == null -> line
            seen.add(batch) -> line.copy(cardAction = finalAction[batch])
            else -> null
        }
    }
}

/** The count saved with a history row. Only a number is saved, never item names. */
internal fun historyBulkCount(line: AskRecallTranscriptLine): Int = line.cardDetail?.toIntOrNull()?.coerceAtLeast(0) ?: 0

/** Label for the main button of the confirm state, for example "Move 6 to Bin". */
internal fun bulkConfirmLabel(kind: BulkActionKind, count: Int): String = when (kind) {
    is BulkActionKind.MoveReceiptsToBin -> "Move $count to Bin"
    is BulkActionKind.SnoozeTodayReminders -> "Snooze $count"
    is BulkActionKind.UntickChecklist -> "Untick $count"
}

/** Only the Bin move and the snooze list let the person untick single items; a checklist untick is all or nothing. */
internal fun bulkItemsSelectable(kind: BulkActionKind): Boolean = kind !is BulkActionKind.UntickChecklist

/** "Moved 6 receipts to Bin" for the done and expired states. */
internal fun bulkMovedText(count: Int): String = "Moved $count ${if (count == 1) "receipt" else "receipts"} to Bin"

/**
 * Echo builds checklist labels as "Title — ₹1234". This splits them so the amount can sit on the right of the row.
 * A label with no amount keeps all of its text as the name.
 */
internal fun splitBulkLabel(label: String): Pair<String, String?> {
    val at = label.lastIndexOf(" — ")
    if (at <= 0) return label to null
    val amount = label.substring(at + 3).trim()
    return if (amount.isEmpty()) label to null else label.substring(0, at).trim() to amount
}

/** Short header for the confirm card: what is about to happen. */
internal fun bulkCardTitle(kind: BulkActionKind): String = when (kind) {
    is BulkActionKind.MoveReceiptsToBin -> "Move to Bin"
    is BulkActionKind.SnoozeTodayReminders -> "Snooze reminders"
    is BulkActionKind.UntickChecklist -> "Untick items"
}
