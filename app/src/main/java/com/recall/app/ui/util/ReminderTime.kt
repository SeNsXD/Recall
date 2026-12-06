package com.recall.app.ui.util

import android.content.Context
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

/** Local-time epoch milliseconds for a picked [date] and [time], using the device's current timezone. */
fun reminderMillis(date: LocalDate, time: LocalTime): Long =
    date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun reminderDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

fun reminderTime(millis: Long): LocalTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0)

/** "Mon, 5 Oct 2026"-style, in the device locale. */
fun formatPickedDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))

/** Honours the device's 12/24-hour setting when [is24Hour] is passed from `DateFormat.is24HourFormat`. */
fun formatPickedTime(time: LocalTime, is24Hour: Boolean): String {
    val pattern = if (is24Hour) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

private fun timeText(millis: Long, context: Context?): String =
    if (context != null) android.text.format.DateFormat.getTimeFormat(context).format(Date(millis))
    else DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis))

/** "Today · 8:00 AM" / "Tomorrow · 9:00 AM" / "5 Oct 2026 · 8:00 AM". */
fun formatReminderWhen(millis: Long, context: Context? = null, now: Long = System.currentTimeMillis()): String {
    val day = reminderDate(millis)
    val today = reminderDate(now)
    val label = when (day) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))
    }
    return "$label · ${timeText(millis, context)}"
}

/** Full date and time, used for the Replay snapshot ("5 Oct 2026, 8:00 AM"). */
fun formatReminderFull(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** Just the clock time, e.g. "5:00 PM", honouring the device's 12/24-hour setting. */
fun formatClockTime(millis: Long, context: Context? = null): String = timeText(millis, context)

/** "in 1h 7m" / "in 12m" / "in 3d". Never negative. */
fun formatTimeUntil(millis: Long, now: Long = System.currentTimeMillis()): String {
    val mins = ((millis - now) / 60_000L).coerceAtLeast(0L)
    val h = mins / 60
    return when {
        h >= 24 -> "in ${h / 24}d"
        h > 0 -> "in ${h}h ${mins % 60}m"
        else -> "in ${mins}m"
    }
}
