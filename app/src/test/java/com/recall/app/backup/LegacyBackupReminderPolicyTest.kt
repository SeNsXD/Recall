package com.recall.app.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyBackupReminderPolicyTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day
    private fun pending(items: Int, bytes: Long = 0) = PendingChanges(items, bytes, false)

    @Test fun littleDataNeverWarns() {
        assertFalse(LegacyBackupReminderPolicy.shouldWarn(pending(0), 0, 0, now))
        assertFalse(LegacyBackupReminderPolicy.shouldWarn(pending(LegacyBackupReminderPolicy.MIN_ITEMS - 1), 0, 0, now))
    }

    @Test fun goodAmountOfDataWarns() {
        assertTrue(LegacyBackupReminderPolicy.shouldWarn(pending(LegacyBackupReminderPolicy.MIN_ITEMS), 0, 0, now))
    }

    @Test fun fewItemsButLargeFilesWarns() {
        assertTrue(LegacyBackupReminderPolicy.shouldWarn(pending(1, LegacyBackupReminderPolicy.LARGE_FILES_BYTES), 0, 0, now))
    }

    @Test fun snoozeHidesWarningUntilItEnds() {
        val until = now + 3 * day
        assertFalse(LegacyBackupReminderPolicy.shouldWarn(pending(50), 0, until, now))
        assertFalse(LegacyBackupReminderPolicy.shouldWarn(pending(50), 0, until, until - 1))
        assertTrue(LegacyBackupReminderPolicy.shouldWarn(pending(50), 0, until, until))
    }

    @Test fun afterAnExportAnyNewItemWarnsOnceTheWaitIsOver() {
        assertTrue(LegacyBackupReminderPolicy.shouldWarn(pending(1), lastExportAt = now - 8 * day, snoozeUntil = now - day, now = now))
        assertFalse(LegacyBackupReminderPolicy.shouldWarn(pending(0), lastExportAt = now - 8 * day, snoozeUntil = now - day, now = now))
        assertFalse(LegacyBackupReminderPolicy.shouldWarn(pending(5), lastExportAt = now - day, snoozeUntil = now + 6 * day, now = now))
    }

    @Test fun remindChoicesMatchWhatTheUserSees() {
        assertEquals(listOf(3, 7, 14, 30), RemindAfter.entries.map { it.days })
        assertEquals(listOf("3 days", "7 days", "2 weeks", "1 month"), RemindAfter.entries.map { it.phrase })
        assertEquals(3 * day, RemindAfter.Days3.millis)
        assertEquals(RemindAfter.Weeks2, RemindAfter.fromDays(14))
        assertEquals(null, RemindAfter.fromDays(5))
    }
}
