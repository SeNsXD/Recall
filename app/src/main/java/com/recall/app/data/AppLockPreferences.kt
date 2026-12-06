package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App Lock is 100% mandatory in Recall to protect the user's private vault.
 * [enabled] is always `true` and cannot be turned off.
 */
class AppLockPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    init {
        if (!prefs.getBoolean(KEY_ENABLED, false)) {
            prefs.edit().putBoolean(KEY_ENABLED, true).apply()
        }
    }

    fun setEnabled(@Suppress("UNUSED_PARAMETER") value: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, true).apply()
        _enabled.value = true
    }

    companion object {
        const val PREFS_NAME = "recall_app_lock"
        const val KEY_ENABLED = "enabled"

        fun isMandatory(): Boolean = true

        fun resolveEnabled(@Suppress("UNUSED_PARAMETER") stored: Boolean): Boolean = true
    }
}
