package com.recall.app.ui.screens

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.ReminderInPastException
import com.recall.app.ui.util.formatPickedDate
import com.recall.app.ui.util.formatPickedTime
import com.recall.app.ui.util.reminderDate
import com.recall.app.ui.util.reminderMillis
import com.recall.app.ui.util.reminderTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToLong
import com.recall.app.reminders.ReminderParser
import com.recall.app.reminders.ParsedReminder
import com.recall.app.reminders.ReminderRepeat

internal const val MAX_HOURS_LATER: Double = 8760.0

internal data class HoursLaterTarget(
    val date: LocalDate,
    val time: LocalTime,
    val triggerAtMillis: Long,
)

/** Parses a positive finite hour offset (supports "." and "," decimals, capped at 1 year / 8760h). */
internal fun parseHoursLaterInput(raw: String): Double? {
    val normalized = raw.trim().replace(',', '.')
    if (normalized.isEmpty()) return null
    val value = normalized.toDoubleOrNull() ?: return null
    if (!value.isFinite() || value <= 0.0 || value > MAX_HOURS_LATER) return null
    return value
}

/** Computes a future date/time target [hours] after [nowMillis] in [zone], aligned cleanly to whole minutes. */
internal fun computeHoursLaterTarget(
    hours: Double,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): HoursLaterTarget? {
    if (!hours.isFinite() || hours <= 0.0 || hours > MAX_HOURS_LATER) return null
    val offsetSeconds = (hours * 3600.0).roundToLong().coerceAtLeast(60L)
    var target = Instant.ofEpochMilli(nowMillis)
        .plusSeconds(offsetSeconds)
        .atZone(zone)
        .withSecond(0)
        .withNano(0)
    if (target.toInstant().toEpochMilli() <= nowMillis) {
        target = target.plusMinutes(1)
    }
    return HoursLaterTarget(
        date = target.toLocalDate(),
        time = target.toLocalTime(),
        triggerAtMillis = target.toInstant().toEpochMilli(),
    )
}

/** Human-readable preview such as "Triggers today at 5:30 PM" or "Triggers tomorrow at 9:00 AM". */
internal fun formatHoursLaterPreview(
    target: HoursLaterTarget,
    is24Hour: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val dayLabel = when (target.date) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> formatPickedDate(target.date)
    }
    return "Triggers $dayLabel at ${formatPickedTime(target.time, is24Hour)}"
}

/** Backs the New / Edit Reminder form. */
class ReminderFormViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).reminderRepository

    var title by mutableStateOf("")
    var note by mutableStateOf("")
    var date by mutableStateOf<LocalDate?>(null)
    var time by mutableStateOf<LocalTime?>(null)
    var enabled by mutableStateOf(true)
    /** null = one-time. */
    var repeat by mutableStateOf<ReminderRepeat?>(null)
    /** True = full-screen alarm-style alert when it fires. */
    var highPriority by mutableStateOf(false)

    var useHoursLater by mutableStateOf(false)
        private set
    var hoursLaterInput by mutableStateOf("")
        private set
    private var hoursLaterScheduledAt: Long? = null

    var input by mutableStateOf("")
        private set
    var parsed by mutableStateOf<ParsedReminder?>(null)
        private set
    var editingDetails by mutableStateOf(false)
        private set
    private var parsedZone: ZoneId? = null

    fun onInputChanged(value: String) {
        if (isBusy) return
        input = value
        useHoursLater = false
        hoursLaterScheduledAt = null
        val result = ReminderParser.parse(value)
        parsed = result
        parsedZone = ZoneId.systemDefault()
        title = result.title
        date = result.date
        time = result.time
        repeat = result.repeat
        error = null
    }

    fun editDetails() { editingDetails = true; error = null }

    fun setScheduleMode(hoursLater: Boolean) {
        if (isBusy) return
        useHoursLater = hoursLater
        editingDetails = true
        error = null
        if (hoursLater) {
            if (title.isBlank() && input.isNotBlank()) {
                title = parsed?.title?.takeIf { it.isNotBlank() } ?: input.trim()
            }
            val parsedHours = parseHoursLaterInput(hoursLaterInput)
            if (parsedHours != null) {
                applyHoursLater(parsedHours)
            } else {
                hoursLaterScheduledAt = null
                date = null
                time = null
            }
        } else {
            hoursLaterScheduledAt = null
        }
    }

    fun onHoursLaterInputChanged(raw: String) {
        if (isBusy) return
        hoursLaterInput = raw
        useHoursLater = true
        editingDetails = true
        error = null
        val parsedHours = parseHoursLaterInput(raw)
        if (parsedHours != null) {
            applyHoursLater(parsedHours)
        } else {
            hoursLaterScheduledAt = null
            date = null
            time = null
        }
    }

    fun applyHoursLater(
        hours: Double,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val target = computeHoursLaterTarget(hours, nowMillis, zone) ?: return false
        if (date != null && target.date != date) repeat = repeat?.withMonthDay(null)
        date = target.date
        time = target.time
        hoursLaterScheduledAt = target.triggerAtMillis
        if (editingId != null) enabled = true
        error = null
        return true
    }

    val canConfirm: Boolean get() {
        val hasSchedule = if (useHoursLater) parseHoursLaterInput(hoursLaterInput) != null else (date != null && time != null)
        return canSave && hasSchedule && (editingDetails || parsed?.problem == null)
    }

    var isLoading by mutableStateOf(false)
        private set
    var notFound by mutableStateOf(false)
        private set
    var isBusy by mutableStateOf(false) // saving or deleting; blocks repeated taps
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var editingId: Long? = null
    private var initialised = false

    fun load(reminderId: Long?, initialInput: String = "") {
        if (initialised) return
        initialised = true
        editingId = reminderId
        if (reminderId == null) {
            if (initialInput.isNotBlank()) onInputChanged(initialInput)
            return
        }
        editingDetails = true
        isLoading = true
        viewModelScope.launch {
            try {
                val r = repo.get(reminderId)
                if (r == null) {
                    notFound = true
                } else {
                    title = r.title
                    note = r.note.orEmpty()
                    date = reminderDate(r.scheduledAt)
                    time = reminderTime(r.scheduledAt)
                    enabled = r.enabled
                    repeat = ReminderRepeat.fromStored(r.repeatRule)
                    highPriority = r.highPriority
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't open this reminder."
                notFound = true
            } finally {
                isLoading = false
            }
        }
    }

    val canSave: Boolean get() = title.isNotBlank() && !isBusy && !isLoading

    fun onDatePicked(d: LocalDate) {
        useHoursLater = false
        hoursLaterScheduledAt = null
        // A new date is a new day-of-month. Keep a remembered 31st only when the date itself didn't change.
        if (date != null && d != date) repeat = repeat?.withMonthDay(null)
        date = d
        if (editingId != null) enabled = true
        error = null
    }
    fun onTimePicked(t: LocalTime) {
        useHoursLater = false
        hoursLaterScheduledAt = null
        time = t
        if (editingId != null) enabled = true
        error = null
    }
    fun onRepeatPicked(r: ReminderRepeat?) {
        val sameChoice = r == null && repeat == null || r != null && repeat != null && r.choiceKey() == repeat?.choiceKey()
        if (!sameChoice) repeat = r
        error = null
    }

    private fun scheduledAt(d: LocalDate, t: LocalTime): Long =
        when {
            useHoursLater -> hoursLaterScheduledAt ?: reminderMillis(d, t)
            !editingDetails -> parsed?.scheduledAt ?: reminderMillis(d, t)
            else -> reminderMillis(d, t)
        }

    /**
     * Title, date, time, and (for an enabled reminder) a moment in the future. On failure sets
     * [error] with a clear message and returns false. Nothing is saved or scheduled.
     */
    fun validate(): Boolean {
        if (useHoursLater) {
            val hours = parseHoursLaterInput(hoursLaterInput)
            if (hours == null) {
                error = if (hoursLaterInput.isBlank()) {
                    "Enter how many hours later to remind you."
                } else {
                    "Enter a valid number of hours (e.g. 2 or 1.5)."
                }
                return false
            }
            applyHoursLater(hours)
        }
        val d = date
        val t = time
        error = when {
            !editingDetails && parsed?.problem != null -> parsed?.problem
            !editingDetails && parsedZone != null && parsedZone != ZoneId.systemDefault() ->
                "Your timezone changed. Edit details to confirm the local date and time."
            title.isBlank() -> "Give this reminder a title."
            d == null -> "Choose a date."
            t == null -> "Choose a time."
            !(useHoursLater && hoursLaterScheduledAt != null) &&
                (editingDetails || parsed?.scheduledAt == null) &&
                ZoneId.systemDefault().rules.getValidOffsets(d.atTime(t)).size != 1 ->
                "The clock changes at that time. Choose a different time."
            enabled && scheduledAt(d, t) <= System.currentTimeMillis() ->
                "That time has already passed. Pick a time in the future."
            else -> null
        }
        return error == null
    }

    /** [onDone] runs only after the reminder was saved AND (if enabled) its alarm was scheduled. */
    fun save(onDone: (Boolean) -> Unit) {
        if (isBusy || isLoading) return
        if (!validate()) return
        isBusy = true // set synchronously so a second tap is ignored
        val scheduledAt = scheduledAt(date!!, time!!)
        val t = title.trim()
        val n = note.trim().ifEmpty { null }
        val on = enabled
        val rep = repeat
        val urgent = highPriority
        val id = editingId
        viewModelScope.launch {
            try {
                if (id == null) repo.create(t, n, scheduledAt, on, rep, urgent) else repo.update(id, t, n, scheduledAt, on, rep, urgent)
                onDone(on) // stays busy: the screen is closing
            } catch (e: CancellationException) {
                throw e
            } catch (e: ReminderInPastException) {
                isBusy = false
                error = "That time has already passed. Pick a time in the future."
            } catch (e: Exception) {
                isBusy = false
                error = "Couldn't save this reminder. Please try again."
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = editingId ?: return
        if (isBusy) return
        isBusy = true
        error = null
        viewModelScope.launch {
            try {
                repo.delete(id) // also cancels the alarm
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                isBusy = false
                error = "Couldn't delete this reminder. Please try again."
            }
        }
    }
}
