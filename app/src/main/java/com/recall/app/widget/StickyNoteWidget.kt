package com.recall.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.recall.app.R

/**
 * Sticky Note home screen widget: a sticky note (paper, tape, ruled lines) with "Jot down an idea".
 * Tapping it opens the pop-up to write a new note. It shows no recent notes.
 *
 * Colours are chosen per widget with long-press > Customize: app colour (the midnight blue the sticky notes use)
 * or device colour (the phone's wallpaper colours); see [StickyNoteConfig] and [WidgetPalette].
 */
class StickyNoteWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        super.onUpdate(context, manager, ids)
        ids.forEach { update(context, manager, it) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        StickyNoteConfig.forget(context, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        update(context, manager, id)
    }

    companion object {
        const val ACTION_STICKY_NOTE_POPUP = "com.recall.app.action.STICKY_NOTE_POPUP"
        private val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, StickyNoteWidget::class.java))
            if (ids != null && ids.isNotEmpty()) {
                ids.forEach { update(context, manager, it) }
            }
        }

        private fun buildPopupIntent(context: Context): PendingIntent {
            val intent = Intent(context, WidgetPopupActivity::class.java).apply {
                action = ACTION_STICKY_NOTE_POPUP
                putExtra(QuickActionsWidget.EXTRA_DESTINATION, QuickActionsWidget.DEST_STICKY_NOTE_POPUP)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(context, 501, intent, flags)
        }

        /**
         * Every sticky colour, worked out from one theme colour set so the note always matches the theme.
         * All of them are fully opaque on purpose: ImageView.setColorFilter(int) paints with SRC_ATOP, so a see-through
         * colour lets the white shape underneath show through (white lines and tape).
         * [fixedPaper] pins the paper colour (the app colour uses the exact midnight paper).
         */
        private class StickyColors(c: WidgetColors, fixedPaper: Int?) {
            val paper = fixedPaper ?: ColorUtils.blendARGB(c.card, c.icon, 0.16f)
            val title = c.icon
            val hint = ColorUtils.blendARGB(c.label, paper, 0.4f)
            val line = ColorUtils.blendARGB(paper, c.icon, 0.28f)
            val tape = ColorUtils.blendARGB(paper, c.icon, 0.4f)
        }

        /**
         * Paints views with the theme. For the wallpaper (device) theme on Android 14+ the light and the dark colour
         * are both handed to the launcher so it can switch by itself; otherwise the colour for the current mode is used.
         */
        private class Painter(private val views: RemoteViews, palette: WidgetPalette, active: WidgetColors, fixedPaper: Int?) {
            private val dark = StickyColors(palette.dark, fixedPaper)
            private val light = palette.light?.let { StickyColors(it, fixedPaper) }
            private val now = StickyColors(active, fixedPaper)

            fun paint(viewId: Int, method: String, pick: (StickyColors) -> Int) {
                val l = light
                if (l != null && Build.VERSION.SDK_INT >= 34) views.setColorInt(viewId, method, pick(l), pick(dark))
                else views.setInt(viewId, method, pick(now))
            }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_sticky_note)

            // App colour = the midnight sticky blue; device colour = wallpaper colours
            val device = StickyNoteConfig.themeMode(context, id) == WidgetThemeMode.Device
            val palette = if (device) WidgetPalette.resolve(context, WidgetThemeMode.Device) else StickyNoteConfig.Midnight
            val painter = Painter(views, palette, palette.active(context), if (device) null else StickyNoteConfig.MIDNIGHT_PAPER)
            painter.paint(R.id.widget_sticky_paper, "setColorFilter") { it.paper }
            painter.paint(R.id.widget_sticky_tape, "setColorFilter") { it.tape }
            painter.paint(R.id.widget_sticky_header_title, "setTextColor") { it.title }
            painter.paint(R.id.widget_sticky_jot_text, "setTextColor") { it.hint }
            painter.paint(R.id.widget_sticky_line_1, "setColorFilter") { it.line }
            painter.paint(R.id.widget_sticky_line_2, "setColorFilter") { it.line }
            painter.paint(R.id.widget_sticky_line_3, "setColorFilter") { it.line }
            painter.paint(R.id.widget_sticky_line_4, "setColorFilter") { it.line }

            // Tapping anywhere on the note opens the popup to write a new note
            val newNoteIntent = buildPopupIntent(context)
            views.setOnClickPendingIntent(R.id.widget_sticky_root, newNoteIntent)
            views.setOnClickPendingIntent(R.id.widget_sticky_left_col, newNoteIntent)
            views.setOnClickPendingIntent(R.id.widget_sticky_header_title, newNoteIntent)
            views.setOnClickPendingIntent(R.id.widget_sticky_jot_box, newNoteIntent)
            views.setOnClickPendingIntent(R.id.widget_sticky_jot_text, newNoteIntent)
            manager.updateAppWidget(id, views)
        }
    }
}
