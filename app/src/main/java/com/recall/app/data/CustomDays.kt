package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * A day the user added themselves to get a Home card for: a birthday, an anniversary or any other date.
 * [year] is null when it repeats every year (only [month] and [day] matter), or the single year it happens in.
 */
data class CustomDay(val id: Long, val title: String, val kind: Festival, val month: Int, val day: Int, val year: Int?)

object CustomDays {
    /** What a custom day can be. Birthday and Anniversary get their own card; anything else is [Festival.Custom]. */
    val kinds = listOf(Festival.Birthday, Festival.Anniversary, Festival.Custom)
    const val MAX_DAYS = 50
    const val MAX_TITLE = 40

    /** The next time [day] falls, today included, or null for a one-off that has passed. February 29 falls on the 28th in other years. */
    fun nextDate(day: CustomDay, today: LocalDate): LocalDate? {
        if (day.year != null) return runCatching { LocalDate.of(day.year, day.month, day.day) }.getOrNull()?.takeIf { !it.isBefore(today) }
        fun inYear(year: Int) = LocalDate.of(year, day.month, minOf(day.day, YearMonth.of(year, day.month).lengthOfMonth()))
        val thisYear = inYear(today.year)
        return if (!thisYear.isBefore(today)) thisYear else inYear(today.year + 1)
    }

    /** The custom days that fall within [horizonDays], as cards for Home. */
    fun upcoming(days: List<CustomDay>, today: LocalDate, horizonDays: Int): List<SpecialDay> = days.mapNotNull { d ->
        val date = nextDate(d, today) ?: return@mapNotNull null
        val away = ChronoUnit.DAYS.between(today, date).toInt()
        if (away in 0..horizonDays) SpecialDay(d.title, date, away, d.kind) else null
    }

    /** "14 Nov · every year", "3 Mar 2027". */
    fun describe(day: CustomDay): String {
        val month = java.time.Month.of(day.month).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
        return if (day.year == null) "${day.day} $month \u00B7 every year" else "${day.day} $month ${day.year}"
    }
}

/** The user's own days, kept on the device and observed live so Home updates the moment one is added or removed. */
class CustomDaysRepository(context: Context) {
    private val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
    private val _days = MutableStateFlow(load())
    val days: StateFlow<List<CustomDay>> = _days.asStateFlow()

    /** Adds a day that happens on [date]; with [repeats] it comes back on the same date every year. Returns false when the list is full. */
    fun add(title: String, kind: Festival, date: LocalDate, repeats: Boolean): Boolean {
        val name = title.trim().take(CustomDays.MAX_TITLE)
        val current = _days.value
        if (name.isEmpty() || kind !in CustomDays.kinds || current.size >= CustomDays.MAX_DAYS) return false
        val id = (current.maxOfOrNull { it.id } ?: 0L) + 1L
        save(current + CustomDay(id, name, kind, date.monthValue, date.dayOfMonth, if (repeats) null else date.year))
        return true
    }

    fun remove(id: Long) = save(_days.value.filterNot { it.id == id })

    /** After a backup restore replaced the stored list. */
    internal fun reloadAfterRestore() { _days.value = load() }

    private fun save(list: List<CustomDay>) {
        val array = JSONArray()
        list.forEach {
            array.put(JSONObject().put("id", it.id).put("title", it.title).put("kind", it.kind.name).put("month", it.month).put("day", it.day).apply { if (it.year != null) put("year", it.year) })
        }
        prefs.edit().putString(KEY_DAYS, array.toString()).apply()
        _days.value = list
    }

    private fun load(): List<CustomDay> = runCatching {
        val array = JSONArray(prefs.getString(KEY_DAYS, null) ?: return emptyList())
        (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val kind = runCatching { Festival.valueOf(o.getString("kind")) }.getOrNull()?.takeIf { it in CustomDays.kinds } ?: return@mapNotNull null
            val month = o.getInt("month")
            val day = o.getInt("day")
            if (month !in 1..12 || day !in 1..31) return@mapNotNull null
            CustomDay(o.getLong("id"), o.getString("title"), kind, month, day, if (o.has("year")) o.getInt("year") else null)
        }
    }.getOrDefault(emptyList())

    companion object {
        const val STORE = "recall_custom_days"
        private const val KEY_DAYS = "days"
    }
}
