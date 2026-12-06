package com.recall.app.reminders

import android.content.Context
import androidx.core.app.NotificationManagerCompat

/** Transient snooze state is separate from the reminder row, so its original date/time stays untouched. */
object ReminderSnooze {
    const val DELAY_MILLIS = 10L * 60L * 1000L
    private const val PREFS = "recall_reminder_snoozes"

    /** Choices offered when a priority call is declined. */
    val DECLINE_DELAYS_MILLIS = longArrayOf(10L * 60_000L, 30L * 60_000L, 60L * 60_000L)

    fun schedule(context: Context, id: Long, delayMillis: Long = DELAY_MILLIS): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = id.toString()
        val old = prefs.getLong(key, 0L)
        val trigger = triggerAt(System.currentTimeMillis(), delayMillis)
        prefs.edit().putLong(key, trigger).apply()
        return try {
            ReminderScheduler(context).scheduleSnooze(id, trigger)
            NotificationManagerCompat.from(context).cancel(ReminderScheduler.requestCode(id))
            true
        } catch (_: Exception) {
            if (old > 0L) prefs.edit().putLong(key, old).apply() else prefs.edit().remove(key).apply()
            false
        }
    }

    internal fun triggerAt(nowMillis: Long, delayMillis: Long = DELAY_MILLIS): Long = nowMillis + delayMillis

    fun cancel(context: Context, id: Long) {
        runCatching { ReminderScheduler(context).cancelSnooze(id) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(id.toString()).apply()
    }

    fun cancelAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.all.keys.mapNotNull { it.toLongOrNull() }.forEach { runCatching { ReminderScheduler(context).cancelSnooze(it) } }
        prefs.edit().clear().apply()
    }

    /** Recreates snooze alarms after reboot, app update, or force-stop recovery. */
    fun rescheduleAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.all.forEach { (key, value) ->
            val id = key.toLongOrNull()
            val trigger = value as? Long
            if (id == null || trigger == null) {
                prefs.edit().remove(key).apply()
            } else {
                runCatching { ReminderScheduler(context).scheduleSnooze(id, trigger.coerceAtLeast(System.currentTimeMillis())) }
                    .onFailure { /* A later app start or boot recovery will retry. */ }
            }
        }
    }

    /** Returns true only for the current due snooze. An obsolete alarm cannot post a duplicate. */
    fun consumeIfDue(context: Context, id: Long): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = id.toString()
        val trigger = prefs.getLong(key, 0L)
        if (trigger <= 0L) return false
        if (trigger > System.currentTimeMillis()) {
            runCatching { ReminderScheduler(context).scheduleSnooze(id, trigger) }
            return false
        }
        prefs.edit().remove(key).apply()
        return true
    }
}
