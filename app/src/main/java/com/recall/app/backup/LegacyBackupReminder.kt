package com.recall.app.backup

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

private const val DAY_MS = 24L * 60 * 60 * 1000

/** How long the user wants to be left alone after tapping "Remind me later". */
internal enum class RemindAfter(val days: Int, val phrase: String) {
    Days3(3, "3 days"),
    Days7(7, "7 days"),
    Weeks2(14, "2 weeks"),
    Month1(30, "1 month");

    val millis: Long get() = days * DAY_MS
    val label: String get() = "In $phrase"

    companion object {
        fun fromDays(days: Int): RemindAfter? = entries.firstOrNull { it.days == days }
    }
}

/**
 * Decides when Home shows the "Not backed up" warning to people who don't use Google Drive backup.
 * Tune the constants here.
 *
 * [pending] is everything saved since the last exported backup file (or everything at all, if the user
 * has never exported one). Password-vault-only changes aren't counted.
 */
internal object LegacyBackupReminderPolicy {
    /** "A good amount of data": this many items saved on the phone before the first warning. */
    const val MIN_ITEMS = 10

    /** Or this much in Files, even if there are fewer items. */
    const val LARGE_FILES_BYTES = 25L * 1024 * 1024

    fun shouldWarn(pending: PendingChanges, lastExportAt: Long, snoozeUntil: Long, now: Long): Boolean {
        if (now < snoozeUntil) return false
        if (pending.items <= 0) return false
        // After an export, anything new since then is worth another reminder once the chosen wait is over.
        if (lastExportAt > 0) return true
        return pending.items >= MIN_ITEMS || pending.fileBytes >= LARGE_FILES_BYTES
    }
}

internal data class LegacyReminderSnapshot(
    /** Don't show the warning before this time (epoch millis). */
    val snoozeUntil: Long = 0,
    /** When the user last exported a backup file; 0 = never. */
    val lastExportAt: Long = 0,
    /** The wait the user picked last time, in days; 0 = never picked. */
    val preferredDays: Int = 0,
) {
    val preferred: RemindAfter? get() = RemindAfter.fromDays(preferredDays)
}

/**
 * The user's choices for the Legacy Backup warning. Stored in its own preferences file, so every screen that
 * touches it (Home chip, Settings export) sees the same values through [snapshots].
 */
internal class LegacyBackupReminderStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("recall_legacy_backup_reminder", Context.MODE_PRIVATE)

    fun read() = LegacyReminderSnapshot(
        prefs.getLong(SNOOZE_UNTIL, 0), prefs.getLong(LAST_EXPORT, 0), prefs.getInt(PREFERRED_DAYS, 0),
    )

    /** "Remind me later": stay quiet for [option], and remember it as the user's preference. */
    fun snooze(option: RemindAfter, now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(SNOOZE_UNTIL, now + option.millis).putInt(PREFERRED_DAYS, option.days).apply()
    }

    /** A backup file was just saved: the next warning comes after the user's preferred wait (7 days if they never chose). */
    fun recordExport(now: Long = System.currentTimeMillis()) {
        val wait = read().preferred ?: RemindAfter.Days7
        prefs.edit().putLong(LAST_EXPORT, now).putLong(SNOOZE_UNTIL, now + wait.millis).apply()
    }

    /** Emits the current values, then again on every change. */
    fun snapshots(): Flow<LegacyReminderSnapshot> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(read())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private companion object {
        const val SNOOZE_UNTIL = "snooze_until"
        const val LAST_EXPORT = "last_export_at"
        const val PREFERRED_DAYS = "preferred_days"
    }
}
