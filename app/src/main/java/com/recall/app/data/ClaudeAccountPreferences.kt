package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One hidden Claude account slot. [resetsAt] and [reminderId] are null when no timer is running. */
data class ClaudeAccount(val slot: Int, val name: String, val resetsAt: Long?, val reminderId: Long?, val durationMinutes: Int = ClaudeAccountPreferences.DEFAULT_MINUTES)

/**
 * Device preferences for the hidden Claude account timers. Not a Room table: the timer's reminder
 * is a normal reminder (so it is backed up and alarms like any other), and only the slot names,
 * reset times, minimize state, and unlock flag live here.
 */
class ClaudeAccountPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("recall_claude_accounts", Context.MODE_PRIVATE)
    private val _unlocked = MutableStateFlow(prefs.getBoolean("unlocked", false))
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()
    private val _minimized = MutableStateFlow(prefs.getBoolean("minimized", false))
    val minimized: StateFlow<Boolean> = _minimized.asStateFlow()
    private val _accounts = MutableStateFlow(read())
    val accounts: StateFlow<List<ClaudeAccount>> = _accounts.asStateFlow()

    /** After a backup restore replaced the stored values. */
    @Synchronized internal fun reloadAfterRestore() {
        _unlocked.value = prefs.getBoolean("unlocked", false)
        _minimized.value = prefs.getBoolean("minimized", false)
        _accounts.value = read()
    }

    @Synchronized fun setUnlocked(value: Boolean) {
        prefs.edit().putBoolean("unlocked", value).apply()
        _unlocked.value = value
    }

    @Synchronized fun setMinimized(value: Boolean) {
        prefs.edit().putBoolean("minimized", value).apply()
        _minimized.value = value
    }

    /** Blank names go back to "Account N". */
    @Synchronized fun rename(slot: Int, name: String) {
        val clean = name.trim().take(20).takeIf { it.isNotEmpty() }
        prefs.edit().putString("name_$slot", clean).apply()
        _accounts.value = read()
    }

    /** How long this slot's timer runs when started. Applies to the next start. */
    @Synchronized fun setDuration(slot: Int, minutes: Int) {
        prefs.edit().putInt("mins_$slot", minutes.coerceIn(1, MAX_MINUTES)).apply()
        _accounts.value = read()
    }

    @Synchronized fun setTimer(slot: Int, resetsAt: Long?, reminderId: Long?) {
        prefs.edit()
            .putLong("ends_$slot", resetsAt ?: 0L)
            .putLong("rem_$slot", reminderId ?: 0L)
            .apply()
        _accounts.value = read()
    }

    private fun read(): List<ClaudeAccount> = (1..SLOTS).map { slot ->
        ClaudeAccount(
            slot = slot,
            name = prefs.getString("name_$slot", null) ?: "Account $slot",
            resetsAt = prefs.getLong("ends_$slot", 0L).takeIf { it > 0 },
            reminderId = prefs.getLong("rem_$slot", 0L).takeIf { it > 0 },
            durationMinutes = prefs.getInt("mins_$slot", DEFAULT_MINUTES),
        )
    }

    companion object {
        const val SLOTS = 4
        const val DEFAULT_MINUTES = 300
        const val MAX_MINUTES = 24 * 60
    }
}
