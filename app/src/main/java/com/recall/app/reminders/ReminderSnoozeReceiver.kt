package com.recall.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.recall.app.RecallApplication
import kotlinx.coroutines.launch

/** Handles both the notification action and the separate snooze alarm in the background. */
class ReminderSnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        if (id < 0L) return
        if (intent.action == ACTION_DISMISS) {
            // Stops the alarm sound and clears the notification. The reminder itself already fired and stays as it was.
            androidx.core.app.NotificationManagerCompat.from(context).cancel(ReminderScheduler.requestCode(id))
            return
        }
        val app = context.applicationContext as? RecallApplication ?: return
        val pending = goAsync()
        app.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_SNOOZE -> {
                        val r = app.reminderRepository.get(id)
                        if (r != null) {
                            if (ReminderRepeat.fromStored(r.repeatRule) == null) {
                                app.reminderRepository.snoozeFromCard(id, ReminderSnooze.DELAY_MILLIS)
                            } else {
                                ReminderSnooze.schedule(app, id)
                            }
                            androidx.core.app.NotificationManagerCompat.from(app).cancel(ReminderScheduler.requestCode(id))
                        }
                    }
                    ACTION_FIRE -> {
                        if (ReminderSnooze.consumeIfDue(app, id)) {
                            val reminder = app.reminderRepository.get(id)
                            if (reminder != null) ReminderNotifications.show(app, reminder)
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("ReminderSnoozeReceiver", "Failed to handle reminder snooze/dismiss for $id", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "com.recall.app.action.REMINDER_SNOOZE"
        const val ACTION_DISMISS = "com.recall.app.action.REMINDER_DISMISS"
        const val ACTION_FIRE = "com.recall.app.action.REMINDER_SNOOZE_FIRE"
    }
}
