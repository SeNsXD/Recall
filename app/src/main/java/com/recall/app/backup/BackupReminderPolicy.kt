package com.recall.app.backup

/** What has changed since the last *successful* backup. Pure data so the policy is unit-testable. */
internal data class PendingChanges(val items: Int, val fileBytes: Long, val vaultChanged: Boolean) {
    /** Password-vault edits can't be counted individually, so any change counts as one item. */
    val total: Int get() = items + if (vaultChanged) 1 else 0
}

/**
 * The single place that decides when Home nudges the user to back up. Tune the constants here.
 *
 * Counted: new or edited reminders, Where I Put It entries, notes, Library cards/entries, receipts,
 * warranties, subscriptions, Files, saved screenshots and password-vault changes.
 * Not counted (never backed up, or derived): Drop items, timeline/replay events, Ask history, and
 * screenshots that are still temporary (they expire unless saved).
 */
internal object BackupReminderPolicy {
    /** New or edited items needed before the prompt appears. */
    const val MIN_CHANGED_ITEMS = 5

    /** New Files this large (combined) justify a prompt on their own. */
    const val LARGE_FILES_BYTES = 25L * 1024 * 1024

    /** Once the last good backup is this old, even a small number of changes is worth a prompt. */
    const val STALE_AFTER_MS = 7L * 24 * 60 * 60 * 1000
    const val MIN_ITEMS_WHEN_STALE = 1

    fun shouldPrompt(pending: PendingChanges, lastSuccessAt: Long, now: Long): Boolean {
        val total = pending.total
        if (total <= 0) return false
        if (total >= MIN_CHANGED_ITEMS) return true
        if (pending.fileBytes >= LARGE_FILES_BYTES) return true
        return lastSuccessAt > 0 && now - lastSuccessAt >= STALE_AFTER_MS && total >= MIN_ITEMS_WHEN_STALE
    }
}
