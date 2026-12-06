package com.recall.app.reminders

import com.recall.app.RecallApplication
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Serializes full alarm recovery so a simultaneous app start and system broadcast can't overwrite each other's schedule. */
object AlarmReconciler {
    private val mutex = Mutex()

    suspend fun rescheduleAll(app: RecallApplication) = mutex.withLock {
        val result = app.reminderRepository.rescheduleAllDetailed()
        ReminderSnooze.rescheduleAll(app)
        SubscriptionAlerts.rescheduleAll(app, result.previousTimeZone ?: ZoneId.systemDefault())
    }
}
