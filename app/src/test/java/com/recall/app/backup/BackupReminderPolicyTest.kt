package com.recall.app.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupReminderPolicyTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day
    private fun pending(items: Int, bytes: Long = 0, vault: Boolean = false) = PendingChanges(items, bytes, vault)

    @Test fun nothingPendingNeverPrompts() {
        assertFalse(BackupReminderPolicy.shouldPrompt(pending(0), lastSuccessAt = 0, now = now))
        assertFalse(BackupReminderPolicy.shouldPrompt(pending(0), lastSuccessAt = now - 30 * day, now = now))
    }

    @Test fun smallChangeAfterRecentBackupStaysQuiet() {
        assertFalse(BackupReminderPolicy.shouldPrompt(pending(BackupReminderPolicy.MIN_CHANGED_ITEMS - 1), now - day, now))
    }

    @Test fun reachingThresholdPrompts() {
        assertTrue(BackupReminderPolicy.shouldPrompt(pending(BackupReminderPolicy.MIN_CHANGED_ITEMS), now - day, now))
    }

    @Test fun vaultChangeCountsAsOneItem() {
        assertEquals(BackupReminderPolicy.MIN_CHANGED_ITEMS, pending(BackupReminderPolicy.MIN_CHANGED_ITEMS - 1, vault = true).total)
        assertTrue(BackupReminderPolicy.shouldPrompt(pending(BackupReminderPolicy.MIN_CHANGED_ITEMS - 1, vault = true), now - day, now))
    }

    @Test fun oneLargeFilePrompts() {
        assertTrue(BackupReminderPolicy.shouldPrompt(pending(1, BackupReminderPolicy.LARGE_FILES_BYTES), now - day, now))
    }

    @Test fun staleBackupPromptsForEvenOneChange() {
        assertTrue(BackupReminderPolicy.shouldPrompt(pending(1), now - BackupReminderPolicy.STALE_AFTER_MS, now))
        assertFalse(BackupReminderPolicy.shouldPrompt(pending(1), now - BackupReminderPolicy.STALE_AFTER_MS + 1, now))
    }

    @Test fun neverBackedUpWithFewItemsDoesNotCountAsStale() {
        assertFalse(BackupReminderPolicy.shouldPrompt(pending(2), lastSuccessAt = 0, now = now))
    }
}
