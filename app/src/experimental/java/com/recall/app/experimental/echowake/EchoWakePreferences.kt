package com.recall.app.experimental.echowake

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Sensitivity presets for double-clap acoustic impulse detection.
 *
 * - LOW: Higher peak amplitude threshold, stricter attack-to-ambient ratio.
 *        Requires firm, crisp claps; strongly resists false positives.
 * - MEDIUM: Balanced default threshold suitable for typical home/office environments.
 * - HIGH: Lower threshold for gentle claps or when the device is further away.
 */
enum class ClapSensitivity(val peakThreshold: Int, val energyRatio: Float) {
    LOW(peakThreshold = 18000, energyRatio = 4.0f),
    MEDIUM(peakThreshold = 11000, energyRatio = 2.8f),
    HIGH(peakThreshold = 6500, energyRatio = 2.0f);

    companion object {
        fun fromName(name: String?): ClapSensitivity {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MEDIUM
        }
    }
}

/**
 * Persistent preferences for the Echo Wake feature in Recall X.
 *
 * Echo Wake is disabled by default and requires explicit user consent to activate.
 * All audio analysis runs entirely in-memory with zero disk persistence.
 */
class EchoWakePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _sensitivity = MutableStateFlow(
        ClapSensitivity.fromName(prefs.getString(KEY_SENSITIVITY, ClapSensitivity.MEDIUM.name))
    )
    val sensitivity: StateFlow<ClapSensitivity> = _sensitivity.asStateFlow()

    private val _detectionWindowMs = MutableStateFlow(
        prefs.getLong(KEY_DETECTION_WINDOW_MS, DEFAULT_DETECTION_WINDOW_MS)
    )
    val detectionWindowMs: StateFlow<Long> = _detectionWindowMs.asStateFlow()

    private val _cooldownMs = MutableStateFlow(
        prefs.getLong(KEY_COOLDOWN_MS, DEFAULT_COOLDOWN_MS)
    )
    val cooldownMs: StateFlow<Long> = _cooldownMs.asStateFlow()

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _enabled.value = enabled
    }

    fun setSensitivity(sensitivity: ClapSensitivity) {
        prefs.edit().putString(KEY_SENSITIVITY, sensitivity.name).apply()
        _sensitivity.value = sensitivity
    }

    fun setDetectionWindowMs(windowMs: Long) {
        val clamped = windowMs.coerceIn(MIN_DETECTION_WINDOW_MS, MAX_DETECTION_WINDOW_MS)
        prefs.edit().putLong(KEY_DETECTION_WINDOW_MS, clamped).apply()
        _detectionWindowMs.value = clamped
    }

    fun setCooldownMs(cooldownMs: Long) {
        val clamped = cooldownMs.coerceIn(MIN_COOLDOWN_MS, MAX_COOLDOWN_MS)
        prefs.edit().putLong(KEY_COOLDOWN_MS, clamped).apply()
        _cooldownMs.value = clamped
    }

    companion object {
        const val PREFS_NAME = "echo_wake_prefs"
        private const val KEY_ENABLED = "echo_wake_enabled"
        private const val KEY_SENSITIVITY = "echo_wake_sensitivity"
        private const val KEY_DETECTION_WINDOW_MS = "echo_wake_window_ms"
        private const val KEY_COOLDOWN_MS = "echo_wake_cooldown_ms"

        const val DEFAULT_DETECTION_WINDOW_MS = 650L
        const val MIN_DETECTION_WINDOW_MS = 400L
        const val MAX_DETECTION_WINDOW_MS = 900L

        const val DEFAULT_COOLDOWN_MS = 3000L
        const val MIN_COOLDOWN_MS = 1500L
        const val MAX_COOLDOWN_MS = 5000L
    }
}
