package com.recall.app.data

import android.content.Context

/**
 * Device-local choice: High priority reminders ring like an incoming call (and read the reminder aloud when answered)
 * instead of showing the plain alarm screen. On by default. Read from receivers, so it needs only a Context.
 */
object PriorityCallPreferences {
    private const val PREFS = "recall_priority_call"
    private const val KEY = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
    }
}
