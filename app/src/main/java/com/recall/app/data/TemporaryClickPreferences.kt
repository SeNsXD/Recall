package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Shared by the screen and camera widget; this is a device preference, not a Room field. */
class TemporaryClickPreferences(private val context: Context) {
    private val prefs = context.getSharedPreferences("recall_temporary_click", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(valid(prefs.getLong("default_hours", 24L)))
    val hours = current.asStateFlow()
    fun select(hours: Long) {
        require(hours in OPTIONS)
        prefs.edit().putLong("default_hours", hours).apply()
        current.value = hours
    }
    /** After a backup restore replaced the stored value. */
    internal fun reloadAfterRestore() {
        current.value = valid(prefs.getLong("default_hours", 24L))
    }
    companion object {
        val OPTIONS = listOf(1L, 6L, 24L, 72L, 168L)
        private fun valid(hours: Long) = hours.takeIf { it in OPTIONS } ?: 24L
        fun shortLabel(hours: Long) = if (hours < 48) "${hours}h" else "${hours / 24}d"
        fun label(hours: Long) = when { hours == 1L -> "1 hour"; hours < 48 -> "$hours hours"; else -> "${hours / 24} days" }
    }
}
