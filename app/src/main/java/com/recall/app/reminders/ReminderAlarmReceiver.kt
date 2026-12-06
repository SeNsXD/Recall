package com.recall.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.recall.app.RecallApplication
import kotlinx.coroutines.launch

/** Runs when a reminder's alarm fires. Does nothing for a reminder that was deleted or switched off. */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val id = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        if (id < 0) return
        val app = context.applicationContext as? RecallApplication ?: return
        val pending = goAsync()
        app.appScope.launch {
            try {
                // Null when the reminder is gone, disabled, or this is a stale alarm: then nothing is shown.
                val fired = app.reminderRepository.markFired(id)
                if (fired != null) ReminderNotifications.show(app, fired)
            } catch (e: Exception) {
                android.util.Log.e("ReminderAlarmReceiver", "Failed to fire reminder $id", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.recall.app.action.REMINDER_FIRE"
    }
}
