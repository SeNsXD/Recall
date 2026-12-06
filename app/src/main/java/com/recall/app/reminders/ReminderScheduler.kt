package com.recall.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.recall.app.MainActivity

/**
 * The only class that talks to AlarmManager.
 *
 * Identity: every Reminder gets its own PendingIntent, told apart by its data URI
 * (recall://reminder/<id>) and request code. Re-scheduling the same id replaces that one alarm;
 * cancelling it never touches another reminder's.
 *
 * Timing: reminders must fire on the minute, so they are always scheduled exactly with
 * setExactAndAllowWhileIdle (works through Doze). The manifest declares USE_EXACT_ALARM (Android 13+,
 * granted automatically) and SCHEDULE_EXACT_ALARM (Android 12/12L, granted by default). If the system
 * still refuses exact alarms (permission revoked), it falls back to setAlarmClock, which is also exact
 * and needs no permission, instead of an inexact alarm that Android may deliver many minutes late.
 */
class ReminderScheduler(private val context: Context) {

    private val alarmManager: AlarmManager? = context.getSystemService(AlarmManager::class.java)

    /** Arms (or re-arms) the alarm. Always exact. Throws if it can't be scheduled at all. */
    fun schedule(id: Long, triggerAtMillis: Long): Boolean {
        val pi = pendingIntent(id, PendingIntent.FLAG_UPDATE_CURRENT)
            ?: throw IllegalStateException("Couldn't create the alarm for reminder $id")
        return scheduleExact(pi, triggerAtMillis)
    }

    /** A second, independent exact alarm so snoozing never replaces the reminder's regular alarm. */
    fun scheduleSnooze(id: Long, triggerAtMillis: Long): Boolean {
        val pi = snoozePendingIntent(id, PendingIntent.FLAG_UPDATE_CURRENT)
            ?: throw IllegalStateException("Couldn't create the snooze for reminder $id")
        return scheduleExact(pi, triggerAtMillis)
    }

    private fun scheduleExact(pi: PendingIntent, triggerAtMillis: Long): Boolean {
        val am = alarmManager ?: throw IllegalStateException("AlarmManager is unavailable")
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                return true
            } catch (_: SecurityException) {
                // Permission was revoked between the check and the call: fall through to the alarm-clock path.
            }
        }
        // Exact without needing the exact-alarm permission. Never silently downgrade to a late, inexact alarm.
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, show), pi)
        return true
    }

    /** Cancels this reminder's alarm if one exists. Safe to call when none does. */
    fun cancel(id: Long) {
        val am = alarmManager ?: return
        val pi = pendingIntent(id, PendingIntent.FLAG_NO_CREATE) ?: return
        am.cancel(pi)
        pi.cancel()
    }

    fun cancelSnooze(id: Long) {
        val am = alarmManager ?: return
        val pi = snoozePendingIntent(id, PendingIntent.FLAG_NO_CREATE) ?: return
        am.cancel(pi)
        pi.cancel()
    }

    private fun pendingIntent(id: Long, flag: Int): PendingIntent? {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_FIRE
            data = Uri.parse("recall://reminder/$id")
            putExtra(EXTRA_REMINDER_ID, id)
        }
        return PendingIntent.getBroadcast(context, requestCode(id), intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun snoozePendingIntent(id: Long, flag: Int): PendingIntent? {
        val intent = Intent(context, ReminderSnoozeReceiver::class.java).apply {
            action = ReminderSnoozeReceiver.ACTION_FIRE
            data = Uri.parse("recall://reminder-snooze/$id")
            putExtra(EXTRA_REMINDER_ID, id)
        }
        return PendingIntent.getBroadcast(context, snoozeRequestCode(id), intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val EXTRA_REMINDER_ID = "com.recall.app.extra.REMINDER_ID"

        /** Ids are small autoincrement numbers; masking keeps the cast to Int non-negative. */
        fun requestCode(id: Long): Int = (id and 0x7fffffffL).toInt()
        fun snoozeRequestCode(id: Long): Int = requestCode(id) xor 0x40000000
    }
}
