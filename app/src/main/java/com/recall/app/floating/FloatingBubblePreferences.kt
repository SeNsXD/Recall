package com.recall.app.floating

import android.content.Context
import kotlinx.coroutines.flow.StateFlow

/**
 * Backward compatibility wrapper delegating to [CasperPreferences].
 */
class FloatingBubblePreferences(context: Context) {
    private val delegate = CasperPreferences(context)

    val enabled: StateFlow<Boolean> get() = delegate.enabled

    fun isEnabled(): Boolean = delegate.isEnabled()

    fun setEnabled(enabled: Boolean) {
        delegate.setEnabled(enabled)
    }

    fun refresh() {
        delegate.refresh()
    }

    fun getLastX(defaultX: Int = 40): Int = delegate.getLastX(defaultX)
    fun getLastY(defaultY: Int = 200): Int = delegate.getLastY(defaultY)

    fun savePosition(x: Int, y: Int) {
        delegate.savePosition(x, y)
    }

    companion object {
        const val PREFS_NAME = CasperPreferences.PREFS_NAME
        const val KEY_ENABLED = CasperPreferences.KEY_ENABLED
        const val KEY_LAST_X = CasperPreferences.KEY_LAST_X
        const val KEY_LAST_Y = CasperPreferences.KEY_LAST_Y
    }
}
