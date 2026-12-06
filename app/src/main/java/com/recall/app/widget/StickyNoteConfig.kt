package com.recall.app.widget

import android.content.Context

/**
 * Colour choice for each Sticky Note widget: [WidgetThemeMode.App] (Recall's dark Cobalt Sky expressive
 * sticky tone, see [Midnight]) or [WidgetThemeMode.Device] (dark Material You wallpaper colours).
 * Stored per widget so multiple sticky notes on the home screen can differ.
 */
object StickyNoteConfig {
    private const val FILE = "recall_widget_sticky_note"
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Expressive dark cobalt sticky paper matching the app's Cobalt Sky sticky note tone. */
    const val MIDNIGHT_PAPER = 0xFF162444.toInt()
    const val MIDNIGHT_ACCENT = 0xFF8EB8FF.toInt()
    val Midnight = WidgetPalette(
        dark = WidgetColors(
            card = 0xFF0E162B.toInt(),
            border = 0x00000000,
            circle = 0xFF1B2B50.toInt(),
            pill = 0xFF1B2B50.toInt(),
            icon = MIDNIGHT_ACCENT,
            label = 0xFFDCE7FA.toInt(),
            pillLabel = 0xFFF2F6FF.toInt(),
        ),
        light = null,
    )

    fun themeMode(context: Context, widgetId: Int): WidgetThemeMode =
        if (WidgetThemeMode.fromKey(prefs(context).getString("mode_$widgetId", null)) == WidgetThemeMode.Device)
            WidgetThemeMode.Device else WidgetThemeMode.App

    fun setThemeMode(context: Context, widgetId: Int, mode: WidgetThemeMode) {
        val saved = if (mode == WidgetThemeMode.Device) WidgetThemeMode.Device else WidgetThemeMode.App
        prefs(context).edit().putString("mode_$widgetId", saved.key).apply()
        StickyNoteWidget.refresh(context)
    }

    /** Forgets the choice of widgets that were removed from the home screen. */
    fun forget(context: Context, widgetIds: IntArray) {
        prefs(context).edit().apply { widgetIds.forEach { remove("mode_$it") } }.apply()
    }
}
