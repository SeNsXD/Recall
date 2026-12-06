package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A one-time date/time reminder.
 *
 * [scheduledAt] is an absolute moment (epoch milliseconds, UTC). The form shows it in the user's
 * local timezone, so nothing here assumes a timezone. [enabled] means "an alarm is armed": it is
 * set to false when the reminder fires (one-time) or when the user switches it off.
 */
@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String? = null,
    val scheduledAt: Long,
    val enabled: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    /** [com.recall.app.reminders.ReminderRepeat] name, or null for a one-time reminder. */
    val repeatRule: String? = null,
    /** True = opens a full-screen, alarm-like alert when it fires instead of a normal notification. */
    val highPriority: Boolean = false,
)

val ReminderEntity.isAlarm: Boolean
    get() = note?.startsWith("[ALARM]") == true || title.startsWith("Alarm", ignoreCase = true)

val ReminderEntity.isLocationReminder: Boolean
    get() = note?.contains("[LOCATION]") == true || title.startsWith("Where I Put", ignoreCase = true)

val ReminderEntity.cleanNote: String
    get() = note?.replace("[ALARM]", "")?.replace("[LOCATION]", "")?.trim().orEmpty()

val ReminderEntity.locationPlacement: String?
    get() {
        if (!isLocationReminder) return null
        val clean = cleanNote
        return when {
            clean.startsWith("Stored at:", ignoreCase = true) -> clean.removePrefix("Stored at:").trim()
            clean.startsWith("Where I Put It:", ignoreCase = true) -> clean.removePrefix("Where I Put It:").trim()
            clean.startsWith("At:", ignoreCase = true) -> clean.removePrefix("At:").trim()
            else -> clean.ifBlank { null }
        }
    }
