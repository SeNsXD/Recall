package com.recall.app.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ReminderSnoozeTest {
    @Test fun schedulesExactlyTenMinutesAfterAction() {
        assertEquals(610_000L, ReminderSnooze.triggerAt(10_000L))
    }

    @Test fun declineChoicesAreTenThirtyAndSixtyMinutes() {
        assertEquals(listOf(600_000L, 1_800_000L, 3_600_000L), ReminderSnooze.DECLINE_DELAYS_MILLIS.toList())
        assertEquals(1_810_000L, ReminderSnooze.triggerAt(10_000L, 1_800_000L))
    }

    @Test fun snoozeAlarmIdentityIsSeparateFromReminderAlarm() {
        assertNotEquals(ReminderScheduler.requestCode(42L), ReminderScheduler.snoozeRequestCode(42L))
        assertEquals(ReminderScheduler.snoozeRequestCode(42L), ReminderScheduler.snoozeRequestCode(42L))
    }
}
