package com.recall.app.reminders

import android.content.Context
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Pure logic for evaluating and calculating quiet hours windows, including windows that cross midnight.
 */
object QuietHours {
    /**
     * Returns true if [time] falls strictly inside the quiet hours window from [start] to [end].
     * If start == end, the window is considered empty (false).
     * If start < end (e.g. 13:00 to 17:00), it's inside if start <= time < end.
     * If start > end (e.g. 22:00 to 07:00), it crosses midnight: inside if time >= start OR time < end.
     */
    fun isInside(time: LocalTime, start: LocalTime, end: LocalTime): Boolean {
        if (start == end) return false
        return if (start.isBefore(end)) {
            !time.isBefore(start) && time.isBefore(end)
        } else {
            !time.isBefore(start) || time.isBefore(end)
        }
    }

    fun isInside(epochMillis: Long, start: LocalTime, end: LocalTime, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val time = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime()
        return isInside(time, start, end)
    }

    /**
     * Calculates the delivery time for a reminder scheduled at [scheduledDateTime].
     * If inside quiet hours, returns the next occurrence of [end]. Otherwise returns [scheduledDateTime].
     */
    fun nextDeliveryTime(scheduledDateTime: LocalDateTime, start: LocalTime, end: LocalTime): LocalDateTime {
        if (!isInside(scheduledDateTime.toLocalTime(), start, end)) {
            return scheduledDateTime
        }
        val date = scheduledDateTime.toLocalDate()
        val candidateSameDay = date.atTime(end)
        return if (candidateSameDay.isAfter(scheduledDateTime)) {
            candidateSameDay
        } else {
            date.plusDays(1).atTime(end)
        }
    }

    fun nextDeliveryMillis(scheduledAt: Long, start: LocalTime, end: LocalTime, zone: ZoneId = ZoneId.systemDefault()): Long {
        val local = Instant.ofEpochMilli(scheduledAt).atZone(zone).toLocalDateTime()
        val deliveryLocal = nextDeliveryTime(local, start, end)
        return deliveryLocal.atZone(zone).toInstant().toEpochMilli()
    }
}

/**
 * Persistent preferences for Reminder snooze lengths, morning time, and quiet hours.
 */
class ReminderPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDefaultSnoozeMinutes(): Int {
        val stored = prefs.getInt(KEY_DEFAULT_SNOOZE_MINUTES, 10)
        return if (stored in VALID_SNOOZE_MINUTES) stored else 10
    }

    fun setDefaultSnoozeMinutes(minutes: Int) {
        if (minutes in VALID_SNOOZE_MINUTES) {
            prefs.edit().putInt(KEY_DEFAULT_SNOOZE_MINUTES, minutes).apply()
        }
    }

    fun getDefaultSnoozeMillis(): Long = getDefaultSnoozeMinutes() * 60_000L

    fun getMorningTime(): LocalTime {
        val hour = prefs.getInt(KEY_MORNING_HOUR, 9)
        val minute = prefs.getInt(KEY_MORNING_MINUTE, 0)
        return LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    fun setMorningTime(time: LocalTime) {
        prefs.edit()
            .putInt(KEY_MORNING_HOUR, time.hour)
            .putInt(KEY_MORNING_MINUTE, time.minute)
            .apply()
    }

    fun isQuietHoursEnabled(): Boolean = prefs.getBoolean(KEY_QUIET_HOURS_ENABLED, false)

    fun setQuietHoursEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_QUIET_HOURS_ENABLED, enabled).apply()
    }

    fun getQuietHoursStart(): LocalTime {
        val hour = prefs.getInt(KEY_QUIET_HOURS_START_HOUR, 22)
        val minute = prefs.getInt(KEY_QUIET_HOURS_START_MINUTE, 0)
        return LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    fun setQuietHoursStart(time: LocalTime) {
        prefs.edit()
            .putInt(KEY_QUIET_HOURS_START_HOUR, time.hour)
            .putInt(KEY_QUIET_HOURS_START_MINUTE, time.minute)
            .apply()
    }

    fun getQuietHoursEnd(): LocalTime {
        val hour = prefs.getInt(KEY_QUIET_HOURS_END_HOUR, 7)
        val minute = prefs.getInt(KEY_QUIET_HOURS_END_MINUTE, 0)
        return LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    fun setQuietHoursEnd(time: LocalTime) {
        prefs.edit()
            .putInt(KEY_QUIET_HOURS_END_HOUR, time.hour)
            .putInt(KEY_QUIET_HOURS_END_MINUTE, time.minute)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "recall_reminder_preferences"
        val VALID_SNOOZE_MINUTES = listOf(5, 10, 15, 30, 60)

        private const val KEY_DEFAULT_SNOOZE_MINUTES = "default_snooze_minutes"
        private const val KEY_MORNING_HOUR = "morning_hour"
        private const val KEY_MORNING_MINUTE = "morning_minute"
        private const val KEY_QUIET_HOURS_ENABLED = "quiet_hours_enabled"
        private const val KEY_QUIET_HOURS_START_HOUR = "quiet_hours_start_hour"
        private const val KEY_QUIET_HOURS_START_MINUTE = "quiet_hours_start_minute"
        private const val KEY_QUIET_HOURS_END_HOUR = "quiet_hours_end_hour"
        private const val KEY_QUIET_HOURS_END_MINUTE = "quiet_hours_end_minute"
    }
}
