package com.recall.app.ui.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** "Today, 3:45 PM" / "Yesterday, 9:10 AM" / "12 Oct 2026". */
fun formatMemoryDate(millis: Long, now: Long = System.currentTimeMillis()): String {
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
    fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        sameDay(then, today) -> "Today, $time"
        sameDay(then, yesterday) -> "Yesterday, $time"
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
    }
}

private fun sameDay(a: Calendar, b: Calendar) =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

/** 0 = today, 1 = yesterday, 2 = anything earlier. Drives the Replay range chips. */
fun replayDayKey(millis: Long, now: Long = System.currentTimeMillis()): Int {
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        sameDay(then, today) -> 0
        sameDay(then, yesterday) -> 1
        else -> 2
    }
}

/** Replay group heading: "Today", "Yesterday", then the local short date ("1 Oct"; year added if not this year). */
fun formatReplayDay(millis: Long, now: Long = System.currentTimeMillis()): String {
    val locale = Locale.getDefault()
    return when (replayDayKey(millis, now)) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> {
            val then = Calendar.getInstance().apply { timeInMillis = millis }
            val today = Calendar.getInstance().apply { timeInMillis = now }
            val skeleton = if (then.get(Calendar.YEAR) == today.get(Calendar.YEAR)) "MMMd" else "MMMdy"
            val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)
            SimpleDateFormat(pattern, locale).format(Date(millis))
        }
    }
}

/** "10:42 AM", matching the time style used elsewhere in Recall. */
fun formatReplayTime(millis: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))

/**
 * Day math for one Replay build. Does the Calendar work once and then answers "which day is this
 * event?" with plain Long comparisons, reusing the last day label and one time formatter, so a long
 * history doesn't allocate thousands of Calendar / SimpleDateFormat objects per refresh.
 * Results are identical to [replayDayKey], [formatReplayDay] and [formatReplayTime]. Not thread-safe:
 * use one instance per build.
 */
class ReplayDayClock(private val now: Long) {
    private val todayStart: Long
    private val tomorrowStart: Long
    private val yesterdayStart: Long

    init {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        todayStart = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        tomorrowStart = cal.timeInMillis
        cal.timeInMillis = todayStart
        cal.add(Calendar.DAY_OF_YEAR, -1)
        yesterdayStart = cal.timeInMillis
    }

    private val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    private val date = Date()

    private var labelStart = Long.MAX_VALUE
    private var labelEnd = Long.MIN_VALUE
    private var label = ""

    /** 0 = today, 1 = yesterday, 2 = anything else (same rule as [replayDayKey]). */
    fun dayKey(millis: Long): Int = when {
        millis in todayStart until tomorrowStart -> 0
        millis in yesterdayStart until todayStart -> 1
        else -> 2
    }

    fun dayLabel(millis: Long): String {
        if (millis in labelStart until labelEnd) return label
        label = formatReplayDay(millis, now)
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        labelStart = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        labelEnd = cal.timeInMillis
        return label
    }

    fun time(millis: Long): String {
        date.time = millis
        return timeFormat.format(date)
    }
}

/** "Just now", "5 min ago", then the usual Memory date style. */
fun formatDropped(millis: Long, now: Long = System.currentTimeMillis()): String {
    val diff = now - millis
    return when {
        diff < 60_000L -> "Just now"
        diff < 60 * 60_000L -> "${diff / 60_000L} min ago"
        else -> formatMemoryDate(millis, now)
    }
}
