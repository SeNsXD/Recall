package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The name Echo uses for the person, plus Echo chat habits. Stays on this phone. */
class ProfilePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("recall_profile", Context.MODE_PRIVATE)
    private val _name = MutableStateFlow(prefs.getString("name", "").orEmpty())
    private val _clearEchoOnClose = MutableStateFlow(prefs.getBoolean("clear_echo_on_close", false))
    private val _dailyBriefingInEcho = MutableStateFlow(prefs.getBoolean("daily_briefing_in_echo", true))
    private val _proactiveWarrantyPrompt = MutableStateFlow(prefs.getBoolean("proactive_warranty_prompt", true))
    private val _speakingSpeed = MutableStateFlow(prefs.getFloat("speaking_speed", 1.0f))
    private val _preferredVoiceName = MutableStateFlow(prefs.getString("preferred_voice_name", "").orEmpty())

    /** What Echo should call the person. Blank until they set it. */
    val name: StateFlow<String> = _name
    /** When on, Echo opens with a fresh chat every time the app is opened again. */
    val clearEchoOnClose: StateFlow<Boolean> = _clearEchoOnClose
    /** When on, Echo delivers full structured briefing; when off, gives a one-line summary. */
    val dailyBriefingInEcho: StateFlow<Boolean> = _dailyBriefingInEcho
    /** When on, Echo offers to add a warranty when saving an electronics or appliance receipt. */
    val proactiveWarrantyPrompt: StateFlow<Boolean> = _proactiveWarrantyPrompt
    /** Speech rate multiplier for Echo read-aloud (0.8x - 1.5x). Default is 1.0x. */
    val speakingSpeed: StateFlow<Float> = _speakingSpeed
    /** Name of preferred offline TTS voice, or blank for system default. */
    val preferredVoiceName: StateFlow<String> = _preferredVoiceName

    fun setName(value: String) {
        val clean = value.trim().replace(Regex("\\s+"), " ").take(40)
        prefs.edit().putString("name", clean).apply()
        _name.value = clean
    }

    fun setClearEchoOnClose(on: Boolean) {
        prefs.edit().putBoolean("clear_echo_on_close", on).apply()
        _clearEchoOnClose.value = on
    }

    fun setDailyBriefingInEcho(on: Boolean) {
        prefs.edit().putBoolean("daily_briefing_in_echo", on).apply()
        _dailyBriefingInEcho.value = on
    }

    fun setProactiveWarrantyPrompt(on: Boolean) {
        prefs.edit().putBoolean("proactive_warranty_prompt", on).apply()
        _proactiveWarrantyPrompt.value = on
    }

    fun setSpeakingSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        prefs.edit().putFloat("speaking_speed", clamped).apply()
        _speakingSpeed.value = clamped
    }

    fun setPreferredVoiceName(name: String) {
        val clean = name.trim()
        prefs.edit().putString("preferred_voice_name", clean).apply()
        _preferredVoiceName.value = clean
    }

    /** After a backup restore replaced the stored values. */
    internal fun reloadAfterRestore() {
        _name.value = prefs.getString("name", "").orEmpty()
        _clearEchoOnClose.value = prefs.getBoolean("clear_echo_on_close", false)
        _dailyBriefingInEcho.value = prefs.getBoolean("daily_briefing_in_echo", true)
        _proactiveWarrantyPrompt.value = prefs.getBoolean("proactive_warranty_prompt", true)
        _speakingSpeed.value = prefs.getFloat("speaking_speed", 1.0f)
        _preferredVoiceName.value = prefs.getString("preferred_voice_name", "").orEmpty()
    }

    /** Used by "Delete all Recall data". */
    fun clear() {
        prefs.edit().clear().apply()
        _name.value = ""
        _clearEchoOnClose.value = false
        _speakingSpeed.value = 1.0f
        _preferredVoiceName.value = ""
    }
}
