package com.recall.app.widget

import android.content.Context
import com.recall.app.R

/**
 * Live destinations the quick actions home screen widget can show.
 * Declaration order is the default display order in the picker.
 */
enum class QuickAction(val key: String, val label: String, val icon: Int, val destination: String) {
    Sticky("sticky", "Sticky Note", R.drawable.ic_widget_note, QuickActionsWidget.DEST_STICKY),
    Files("files", "Documents", R.drawable.ic_recall_files, QuickActionsWidget.DEST_FILES),
    Receipts("receipts", "Receipts", R.drawable.ic_recall_receipts, QuickActionsWidget.DEST_LIBRARY_PREFIX + "Receipts"),
    Commitments("commitments", "Commitments", R.drawable.ic_recall_subscriptions_blue, QuickActionsWidget.DEST_COMMITMENTS),
    Captures("captures", "Captures", R.drawable.ic_recall_temporary_click, QuickActionsWidget.DEST_CAPTURES),
    YourCards("yourcards", "Your Cards", R.drawable.ic_recall_cards, QuickActionsWidget.DEST_YOUR_CARDS),
    Passwords("passwords", "Passwords", R.drawable.ic_recall_passwords, QuickActionsWidget.DEST_PASSWORDS),
    Reminders("reminders", "Reminders", R.drawable.ic_widget_bell, QuickActionsWidget.DEST_REMINDERS),
}

/**
 * Device preference (not backed up) read by the widget and edited in Settings > Manage widget.
 * [selected] is [MIN_COUNT] to [MAX_COUNT] actions, in the order the user picked them: the 4x1 shows them all in
 * a row; the 4x2 shows the first four as tiles and, when there is a fifth, it becomes the bottom pill.
 */
object QuickActionsConfig {
    const val MIN_COUNT = 4
    const val MAX_COUNT = 5
    const val MIN_OPACITY = 30
    private const val FILE = "recall_widget_quick_actions"
    val DEFAULT = listOf(
        QuickAction.Sticky,
        QuickAction.Files,
        QuickAction.Receipts,
        QuickAction.Reminders,
        QuickAction.Captures,
    )

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Widget opacity in percent, [MIN_OPACITY]..100. */
    fun opacity(context: Context): Int = prefs(context).getInt("opacity", 100).coerceIn(MIN_OPACITY, 100)

    fun setOpacity(context: Context, percent: Int) {
        prefs(context).edit().putInt("opacity", percent.coerceIn(MIN_OPACITY, 100)).apply()
        QuickActionsWidget.refresh(context)
    }

    /** Which colours the widget uses; see [WidgetThemeMode]. Defaults to following the app's current theme. */
    fun themeMode(context: Context): WidgetThemeMode = WidgetThemeMode.fromKey(prefs(context).getString("theme_mode", null))

    fun setThemeMode(context: Context, mode: WidgetThemeMode) {
        prefs(context).edit().putString("theme_mode", mode.key).apply()
        QuickActionsWidget.refresh(context)
        StickyNoteWidget.refresh(context)
    }

    /** The theme used when the mode is [WidgetThemeMode.Picked]. */
    fun pickedTheme(context: Context): com.recall.app.ui.theme.AppTheme =
        com.recall.app.ui.theme.AppTheme.fromKey(prefs(context).getString("picked_theme", null))

    fun setPickedTheme(context: Context, theme: com.recall.app.ui.theme.AppTheme) {
        prefs(context).edit().putString("picked_theme", theme.key).apply()
        QuickActionsWidget.refresh(context)
        StickyNoteWidget.refresh(context)
    }

    /**
     * Maps saved widget keys (including legacy removed/merged keys) to live [QuickAction] entries.
     * Dead options (Echo, Things/Where, Screenshot, Screen Recording, unknown keys) are stripped,
     * and if fewer than [MIN_COUNT] actions remain, defaults fill the remaining slots gracefully.
     */
    fun normalizeSelectedKeys(rawKeys: List<String>): List<QuickAction> {
        val migrated = rawKeys.mapNotNull { raw ->
            val key = raw.trim().lowercase()
            if (key.isEmpty()) return@mapNotNull null
            val canonical = when (key) {
                "sharedvault", "vault", "documents" -> QuickAction.Files.key
                "warranties", "subscriptions" -> QuickAction.Commitments.key
                "temp", "snaptext", "screenshots", "temporaryclick" -> QuickAction.Captures.key
                "your_cards" -> QuickAction.YourCards.key
                else -> key
            }
            QuickAction.entries.firstOrNull { it.key == canonical }
        }.distinct().take(MAX_COUNT)

        if (migrated.isEmpty()) return DEFAULT
        if (migrated.size >= MIN_COUNT) return migrated
        val padded = migrated.toMutableList()
        for (fallback in DEFAULT) {
            if (padded.size >= MIN_COUNT) break
            if (fallback !in padded) padded.add(fallback)
        }
        return padded
    }

    fun selected(context: Context): List<QuickAction> {
        val raw = prefs(context).getString("selected", null) ?: return DEFAULT
        val keys = raw.split(",")
        val cleaned = normalizeSelectedKeys(keys)
        val cleanedEncoded = cleaned.joinToString(",") { it.key }
        if (cleanedEncoded != raw) {
            prefs(context).edit().putString("selected", cleanedEncoded).apply()
        }
        return cleaned
    }

    /** Ignored unless [MIN_COUNT] to [MAX_COUNT] different actions are given. */
    fun setSelected(context: Context, actions: List<QuickAction>) {
        if (actions.distinct().size !in MIN_COUNT..MAX_COUNT) return
        prefs(context).edit().putString("selected", actions.distinct().joinToString(",") { it.key }).apply()
        QuickActionsWidget.refresh(context)
    }
}
