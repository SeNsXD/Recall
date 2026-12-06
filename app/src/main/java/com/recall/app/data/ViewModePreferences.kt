package com.recall.app.data

import android.content.Context
import com.recall.app.ui.components.ViewMode

class ViewModePreferences(private val context: Context) {
    private val prefs = context.getSharedPreferences("recall_view_modes", Context.MODE_PRIVATE)
    
    fun getMode(section: String): ViewMode {
        val modeName = prefs.getString("view_mode_$section", defaultFor(section)) ?: defaultFor(section)
        return try {
            ViewMode.valueOf(modeName)
        } catch (e: IllegalArgumentException) {
            ViewMode.List
        }
    }
    
    /** Warranties open as the swipeable card stack (the first view button); everything else starts as a list. */
    private fun defaultFor(section: String) = if (section == "Warranties") "Grid" else "List"

    fun setMode(section: String, mode: ViewMode) {
        prefs.edit().putString("view_mode_$section", mode.name).apply()
    }
}
