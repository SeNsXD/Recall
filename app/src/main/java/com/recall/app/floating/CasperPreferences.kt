package com.recall.app.floating

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists user preferences and overlay state for Casper (Floating Assistant).
 * Features:
 * - Disabled (off) by default; explicitly enabled by user.
 * - Migrates legacy preferences from recall_floating_bubble on first access.
 * - Tracks enabled state, minimized (edge-docked arrow) state, and screen coordinates.
 */
class CasperPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val legacyPrefs: SharedPreferences = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(readInitialEnabled())
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _minimized = MutableStateFlow(prefs.getBoolean(KEY_MINIMIZED, false))
    val minimized: StateFlow<Boolean> = _minimized.asStateFlow()

    private val _hideBubble = MutableStateFlow(prefs.getBoolean(KEY_HIDE_BUBBLE, false))
    val hideBubble: StateFlow<Boolean> = _hideBubble.asStateFlow()

    private fun readInitialEnabled(): Boolean {
        return if (prefs.contains(KEY_ENABLED)) {
            prefs.getBoolean(KEY_ENABLED, false)
        } else if (legacyPrefs.contains(LEGACY_KEY_ENABLED)) {
            val legacy = legacyPrefs.getBoolean(LEGACY_KEY_ENABLED, false)
            prefs.edit().putBoolean(KEY_ENABLED, legacy).apply()
            legacy
        } else {
            false
        }
    }

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).commit()
        _enabled.value = enabled
    }

    fun isMinimized(): Boolean = prefs.getBoolean(KEY_MINIMIZED, false)

    fun setMinimized(minimized: Boolean) {
        prefs.edit().putBoolean(KEY_MINIMIZED, minimized).commit()
        _minimized.value = minimized
    }

    /**
     * How the docked edge tab opens. false (default) = tap the tab; true = swipe the tab toward the middle of the screen.
     * In swipe mode a tap does nothing, so the tab can't open by accident.
     */
    fun isEdgeSwipeToOpen(): Boolean = prefs.getBoolean(KEY_EDGE_SWIPE_OPEN, false)

    fun setEdgeSwipeToOpen(swipe: Boolean) {
        prefs.edit().putBoolean(KEY_EDGE_SWIPE_OPEN, swipe).commit()
    }

    fun isHideBubble(): Boolean = prefs.getBoolean(KEY_HIDE_BUBBLE, false)

    fun setHideBubble(hide: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_BUBBLE, hide).commit()
        _hideBubble.value = hide
    }

    // Screenshot and Screen Recording have been removed from Echo Quick Access.
    fun isScreenshotEnabled(): Boolean = false

    fun setScreenshotEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREENSHOT_ENABLED, false).commit()
    }

    fun isScreenshotAreaOnTap(): Boolean = prefs.getBoolean(KEY_SCREENSHOT_AREA_ON_TAP, false)

    fun setScreenshotAreaOnTap(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREENSHOT_AREA_ON_TAP, enabled).commit()
    }

    fun isScreenRecordEnabled(): Boolean = false

    fun setScreenRecordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREEN_RECORD_ENABLED, false).commit()
    }

    fun isScreenRecordAreaOnTap(): Boolean = prefs.getBoolean(KEY_SCREEN_RECORD_AREA_ON_TAP, false)

    fun setScreenRecordAreaOnTap(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREEN_RECORD_AREA_ON_TAP, enabled).commit()
    }

    fun isScreenshotInfoSeen(): Boolean = prefs.getBoolean(KEY_SCREENSHOT_INFO_SEEN, false)

    fun setScreenshotInfoSeen(seen: Boolean) {
        prefs.edit().putBoolean(KEY_SCREENSHOT_INFO_SEEN, seen).commit()
    }

    fun refresh() {
        _enabled.value = isEnabled()
        _minimized.value = isMinimized()
        _hideBubble.value = isHideBubble()
    }

    fun getLastX(defaultX: Int = 40): Int {
        return if (prefs.contains(KEY_LAST_X)) {
            prefs.getInt(KEY_LAST_X, defaultX)
        } else if (legacyPrefs.contains(LEGACY_KEY_LAST_X)) {
            legacyPrefs.getInt(LEGACY_KEY_LAST_X, defaultX)
        } else {
            defaultX
        }
    }

    fun getLastY(defaultY: Int = 200): Int {
        return if (prefs.contains(KEY_LAST_Y)) {
            prefs.getInt(KEY_LAST_Y, defaultY)
        } else if (legacyPrefs.contains(LEGACY_KEY_LAST_Y)) {
            legacyPrefs.getInt(LEGACY_KEY_LAST_Y, defaultY)
        } else {
            defaultY
        }
    }

    fun savePosition(x: Int, y: Int) {
        prefs.edit().putInt(KEY_LAST_X, x).putInt(KEY_LAST_Y, y).commit()
    }

    fun getArrowAlpha(): Float = prefs.getFloat(KEY_ARROW_ALPHA, 0.70f)
    fun setArrowAlpha(alpha: Float) {
        prefs.edit().putFloat(KEY_ARROW_ALPHA, alpha).commit()
    }

    // The resting edge tab has a fixed size (no customization): 16dp thick, 72dp long.
    // Any size saved by older versions is ignored.
    fun getArrowWidthDp(): Int = ARROW_WIDTH_DP

    fun getArrowHeightDp(): Int = ARROW_HEIGHT_DP

    // The floating bubble has a fixed size (no customization). Any size saved by older versions is ignored.
    fun getBubbleSizeDp(): Int = BUBBLE_SIZE_DP

    fun getArrowSize(): String = prefs.getString(KEY_ARROW_SIZE, "standard") ?: "standard"
    fun setArrowSize(size: String) {
        prefs.edit().putString(KEY_ARROW_SIZE, size).commit()
    }

    // Default to false so initially only Extract Text, Screenshot, and Sticky Note are shown
    fun isShowSearchEcho(): Boolean = prefs.getBoolean(KEY_SHOW_SEARCH_ECHO, false)
    fun setShowSearchEcho(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_SEARCH_ECHO, show).commit()
    }

    fun isShowSetReminder(): Boolean = prefs.getBoolean(KEY_SHOW_SET_REMINDER, false)
    fun setShowSetReminder(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_SET_REMINDER, show).commit()
    }

    fun isDeleteScreenshotAfterExtract(): Boolean = prefs.getBoolean(KEY_DELETE_SCREENSHOT_AFTER_EXTRACT, false)
    fun setDeleteScreenshotAfterExtract(delete: Boolean) {
        prefs.edit().putBoolean(KEY_DELETE_SCREENSHOT_AFTER_EXTRACT, delete).commit()
    }

    /**
     * Cards shown in Casper's popup, in order. Always between [MIN_DECK_CARDS] and [MAX_DECK_CARDS].
     * Older saved decks (several sticky notes, more than 4 cards, or empty) are cleaned up here.
     */
    fun getDeckKeys(): List<String> {
        val raw = prefs.getString(KEY_DECK_KEYS, null)
        val saved = if (raw == null) emptyList() else runCatching {
            val arr = org.json.JSONArray(raw)
            List(arr.length()) { arr.getString(it) }
        }.getOrDefault(emptyList())
        val cleaned = normalizeDeckKeys(saved)
        if (raw != null && cleaned != saved) {
            val arr = org.json.JSONArray(cleaned)
            prefs.edit().putString(KEY_DECK_KEYS, arr.toString()).apply()
        }
        return cleaned
    }

    fun setDeckKeys(keys: List<String>) {
        val arr = org.json.JSONArray(normalizeDeckKeys(keys))
        prefs.edit().putString(KEY_DECK_KEYS, arr.toString()).commit()
    }

    companion object {
        const val PREFS_NAME = "recall_casper"
        const val BUBBLE_SIZE_DP = 28
        const val ARROW_WIDTH_DP = 16
        const val ARROW_HEIGHT_DP = 72
        // Invisible touch area around the edge tab so it is easy to hit (the visible tab stays 16 x 72dp)
        const val ARROW_TOUCH_EXTRA_W_DP = 22
        const val ARROW_TOUCH_EXTRA_H_DP = 28
        const val MIN_DECK_CARDS = 1
        const val MAX_DECK_CARDS = 4
        const val STICKY_KEY = "sticky:new"
        const val SHARED_VAULT_KEY = "shared_vault"
        const val DOCUMENTS_KEY = "documents"
        const val COMMITMENTS_KEY = "commitments"
        const val CAPTURES_KEY = "captures"
        const val YOUR_CARDS_KEY = "your_cards"

        private val LIVE_BUILT_IN_KEYS = setOf(
            STICKY_KEY,
            DOCUMENTS_KEY,
            COMMITMENTS_KEY,
            CAPTURES_KEY,
            YOUR_CARDS_KEY,
            "category:Receipts",
            "category:Passwords",
            "category:Reminders",
        )

        /**
         * Blank entries, duplicates, and dead/removed options (Echo, Things/Where, Smart Notes,
         * Screenshot, Screen Recording, etc.) are dropped; sticky notes collapse into one;
         * legacy keys migrate to their live counterparts; capped at 4, never empty.
         */
        fun normalizeDeckKeys(keys: List<String>): List<String> {
            val result = mutableListOf<String>()
            for (raw in keys) {
                val key = raw.trim()
                if (key.isBlank()) continue
                val normalized = when {
                    key.startsWith("sticky") -> STICKY_KEY
                    key.equals(SHARED_VAULT_KEY, true) ||
                        key.equals("category:Files", true) ||
                        key.equals("category:Vault", true) ||
                        key.equals("category:SharedVault", true) ||
                        key.equals("category:Documents", true) ||
                        key.equals(DOCUMENTS_KEY, true) -> DOCUMENTS_KEY
                    key.equals("category:Warranties", true) ||
                        key.equals("category:Subscriptions", true) ||
                        key.equals("category:Commitments", true) ||
                        key.equals(COMMITMENTS_KEY, true) -> COMMITMENTS_KEY
                    key.equals("category:Screenshots", true) ||
                        key.equals("category:TemporaryClick", true) ||
                        key.equals("category:Captures", true) ||
                        key.equals(CAPTURES_KEY, true) -> CAPTURES_KEY
                    key.equals("category:YourCards", true) ||
                        key.equals(YOUR_CARDS_KEY, true) -> YOUR_CARDS_KEY
                    key.equals("category:Receipts", true) -> "category:Receipts"
                    key.equals("category:Passwords", true) -> "category:Passwords"
                    key.equals("category:Reminders", true) -> "category:Reminders"
                    key.startsWith("custom:") && key.removePrefix("custom:").toLongOrNull() != null -> key
                    else -> null
                }
                if (normalized != null &&
                    (normalized in LIVE_BUILT_IN_KEYS || normalized.startsWith("custom:")) &&
                    normalized !in result
                ) {
                    result.add(normalized)
                }
            }
            val capped = result.take(MAX_DECK_CARDS)
            return capped.ifEmpty { listOf(STICKY_KEY) }
        }
        const val KEY_DECK_KEYS = "casper_deck_keys"
        const val KEY_ENABLED = "casper_enabled"
        const val KEY_MINIMIZED = "casper_minimized"
        const val KEY_LAST_X = "casper_x"
        const val KEY_LAST_Y = "casper_y"
        const val KEY_ARROW_ALPHA = "casper_arrow_alpha"
        const val KEY_ARROW_SIZE = "casper_arrow_size"
        const val KEY_SHOW_SEARCH_ECHO = "casper_show_search_echo"
        const val KEY_SHOW_SET_REMINDER = "casper_show_set_reminder"
        const val KEY_HIDE_BUBBLE = "casper_hide_bubble"
        const val KEY_EDGE_SWIPE_OPEN = "casper_edge_swipe_open"
        const val KEY_SCREENSHOT_ENABLED = "casper_screenshot_enabled"
        const val KEY_SCREENSHOT_AREA_ON_TAP = "casper_screenshot_area_on_tap"
        const val KEY_SCREENSHOT_INFO_SEEN = "casper_screenshot_info_seen"
        const val KEY_SCREEN_RECORD_ENABLED = "casper_screen_record_enabled"
        const val KEY_SCREEN_RECORD_AREA_ON_TAP = "casper_screen_record_area_on_tap"
        const val KEY_DELETE_SCREENSHOT_AFTER_EXTRACT = "casper_delete_screenshot_after_extract"

        private const val LEGACY_PREFS_NAME = "recall_floating_bubble"
        private const val LEGACY_KEY_ENABLED = "floating_bubble_enabled"
        private const val LEGACY_KEY_LAST_X = "floating_bubble_x"
        private const val LEGACY_KEY_LAST_Y = "floating_bubble_y"
    }
}
