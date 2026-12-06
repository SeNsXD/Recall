package com.recall.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.recall.app.R
import kotlin.math.min

/**
 * Resizable home screen widget (4x1 up to 4x2). The layout follows the size the launcher gives it:
 * full 4x2 (four labelled tiles + pill), then a slimmer pill, then one row of five. Which five buttons show,
 * and how see-through it is, come from [QuickActionsConfig]. Each button opens its screen as a floating card (see [WidgetPopupActivity]); Echo has its own.
 */
class QuickActionsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        ids.forEach { update(context, manager, it) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) =
        update(context, manager, id)

    companion object {
        const val ACTION_OPEN = "com.recall.app.action.WIDGET_OPEN"
        const val EXTRA_DESTINATION = "com.recall.app.extra.WIDGET_DESTINATION"
        const val DEST_STICKY = "sticky"
        const val DEST_STICKY_NOTE_POPUP = "sticky_note_popup"
        const val DEST_FILES = "files"
        const val DEST_REMINDERS = "reminders"
        const val DEST_PASSWORDS = "passwords"
        const val DEST_COMMITMENTS = "commitments"
        const val DEST_CAPTURES = "captures"
        const val DEST_YOUR_CARDS = "your_cards"
        /** "library:Receipts" opens that Library section by its category name. */
        const val DEST_LIBRARY_PREFIX = "library:"

        /** Launchers report different heights; one cell is roughly 70 to 110dp, two roughly 150 to 220dp. Shrinking: full 4x2, then the pill slims, then the 4x1 row. */
        private const val TALL_DP = 155
        private const val SLIM_DP = 125
        /** Size lock: the full card is a slim 160dp tall at most, centred in the widget, and never draws taller than this, so stretching it adds empty space instead. Shrinking still works. */
        private const val MAX_CARD_HEIGHT_DP = 160f

        private val tileIds = listOf(
            intArrayOf(R.id.slot1, R.id.slot1_bg, R.id.slot1_icon, R.id.slot1_label),
            intArrayOf(R.id.slot2, R.id.slot2_bg, R.id.slot2_icon, R.id.slot2_label),
            intArrayOf(R.id.slot3, R.id.slot3_bg, R.id.slot3_icon, R.id.slot3_label),
            intArrayOf(R.id.slot4, R.id.slot4_bg, R.id.slot4_icon, R.id.slot4_label),
            intArrayOf(R.id.slot5, R.id.slot5_bg, R.id.slot5_icon, R.id.slot5_label),
        )

        private val circleIds = intArrayOf(R.id.slot1_circle, R.id.slot2_circle, R.id.slot3_circle, R.id.slot4_circle, R.id.slot5_circle)

        /** Sizes worked out from the space the launcher really gives the widget, so nothing overlaps on small, large or odd-shaped screens. */
        private class Fit(val circle: Float, val icon: Float, val labelSp: Float, val showLabels: Boolean, val pillH: Float)

        private fun fit(layout: Int, widthDp: Int, heightDp: Int, labels: List<String>, hasPill: Boolean): Fit {
            val tall = layout == R.layout.widget_quick_actions
            val slim = layout == R.layout.widget_quick_actions_slim
            val n = labels.size.coerceAtLeast(1)
            val tileW = if (widthDp > 0) (widthDp - 20f) / n else 66f
            // Very long names (like "Where I put it") are cut with "…" instead of shrinking every label.
            val longest = (labels.maxOfOrNull { it.length } ?: 8).coerceAtMost(10)
            // Label text shrinks (never wraps or overlaps) as buttons get narrower; below 9dp it is dropped and only icons remain.
            val sp = ((tileW - 2f) / (0.52f * longest)).coerceIn(8f, 11f)
            val labelH = sp * 1.3f
            val cardH = when {
                tall -> min(if (heightDp > 0) heightDp.toFloat() else MAX_CARD_HEIGHT_DP, MAX_CARD_HEIGHT_DP)
                heightDp > 0 -> heightDp.toFloat()
                slim -> 140f
                else -> 80f
            }
            val pillH = when { tall -> if (cardH < 150f) 38f else 42f; slim -> 32f; else -> 0f }
            val padV = if (tall) 24f else 16f
            val pillBlock = if (hasPill) pillH + (if (tall) 8f else 6f) else 0f
            val avail = cardH - padV - pillBlock
            val showLabels = !slim && sp >= 9f && avail - labelH - 5f >= 30f
            val byHeight = if (showLabels) avail - labelH - 5f else avail
            val maxCircle = if (tall) 50f else 40f
            val circle = min(maxCircle, min(tileW - 6f, byHeight)).coerceAtLeast(24f)
            return Fit(circle, circle * 0.62f, sp, showLabels, pillH)
        }

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, QuickActionsWidget::class.java)).forEach { update(context, manager, it) }
        }

        private val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        private fun intentFor(context: Context, action: QuickAction): PendingIntent {
            val code = 100 + action.ordinal
            // Every button opens a floating card over the home screen; "Open Recall" inside it goes to the full app.
            return PendingIntent.getActivity(
                context, code,
                Intent(context, WidgetPopupActivity::class.java).apply { putExtra(EXTRA_DESTINATION, action.destination) },
                flags,
            )
        }

        /**
         * Paints one colour from the palette. For the device theme on Android 14+ both the light and dark colour are
         * handed to the launcher, so it can switch by itself; otherwise the colour for the current mode is used.
         */
        private fun RemoteViews.tint(viewId: Int, method: String, palette: WidgetPalette, active: WidgetColors, pick: (WidgetColors) -> Int) {
            val light = palette.light
            if (light != null && Build.VERSION.SDK_INT >= 34) setColorInt(viewId, method, pick(light), pick(palette.dark))
            else setInt(viewId, method, pick(active))
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val options = manager.getAppWidgetOptions(id)
            val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
            val heightDp = options.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val widthDp = options.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            val row = heightDp in 1 until SLIM_DP
            val layout = when {
                heightDp == 0 || heightDp >= TALL_DP -> R.layout.widget_quick_actions
                !row -> R.layout.widget_quick_actions_slim
                else -> R.layout.widget_quick_actions_row
            }
            val views = RemoteViews(context.packageName, layout)
            val actions = QuickActionsConfig.selected(context)
            val alpha = QuickActionsConfig.opacity(context) * 255 / 100
            views.setInt(R.id.widget_bg, "setImageAlpha", alpha)
            val palette = WidgetPalette.resolve(context)
            val active = palette.active(context)
            views.tint(R.id.widget_bg, "setColorFilter", palette, active) { it.card }
            // Size lock (Android 12+): stretching the widget taller adds empty space instead of a bigger card.
            if (layout == R.layout.widget_quick_actions && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && heightDp > MAX_CARD_HEIGHT_DP)
                views.setViewLayoutHeight(R.id.widget_card, MAX_CARD_HEIGHT_DP, TypedValue.COMPLEX_UNIT_DIP)
            // 4x2: first four chosen buttons sit in the top row; if a fifth is chosen it becomes the bottom pill.
            val pillAction: QuickAction? = if (row) null else actions.getOrNull(4)
            val tileActions = if (row) actions else actions.take(4)
            val f = fit(layout, widthDp, heightDp, tileActions.map { it.label }, !row && pillAction != null)
            val canResize = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val slimLayout = layout == R.layout.widget_quick_actions_slim
            for (i in 0 until 5) {
                val ids = tileIds[i]
                val action = tileActions.getOrNull(i)
                if (action == null) { views.setViewVisibility(ids[0], View.GONE); continue }
                views.setViewVisibility(ids[0], View.VISIBLE)
                views.setOnClickPendingIntent(ids[0], intentFor(context, action))
                views.setContentDescription(ids[0], action.label)
                views.setImageViewResource(ids[2], action.monoIcon)
                views.setInt(ids[1], "setImageAlpha", alpha)
                views.tint(ids[1], "setColorFilter", palette, active) { it.circle }
                views.tint(ids[2], "setColorFilter", palette, active) { it.icon }
                if (!slimLayout) {
                    views.setTextViewText(ids[3], action.label)
                    views.tint(ids[3], "setTextColor", palette, active) { it.label }
                    views.setTextViewTextSize(ids[3], TypedValue.COMPLEX_UNIT_DIP, f.labelSp)
                    views.setViewVisibility(ids[3], if (f.showLabels) View.VISIBLE else View.GONE)
                }
                if (canResize) {
                    views.setViewLayoutWidth(circleIds[i], f.circle, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(circleIds[i], f.circle, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutWidth(ids[2], f.icon, TypedValue.COMPLEX_UNIT_DIP)
                    views.setViewLayoutHeight(ids[2], f.icon, TypedValue.COMPLEX_UNIT_DIP)
                }
            }
            if (!row) {
                if (pillAction == null) views.setViewVisibility(R.id.pill, View.GONE)
                else {
                    views.setViewVisibility(R.id.pill, View.VISIBLE)
                    views.setOnClickPendingIntent(R.id.pill, intentFor(context, pillAction))
                    views.setContentDescription(R.id.pill, pillAction.label)
                    views.setImageViewResource(R.id.pill_icon, pillAction.monoIcon)
                    views.tint(R.id.pill_icon, "setColorFilter", palette, active) { it.icon }
                    views.setTextViewText(R.id.pill_label, pillAction.label)
                    views.tint(R.id.pill_label, "setTextColor", palette, active) { it.pillLabel }
                    // dp (not sp) so a large system font size can't push the bar past its box.
                    views.setTextViewTextSize(R.id.pill_label, TypedValue.COMPLEX_UNIT_DIP, if (slimLayout) 13f else 14f)
                    if (canResize) views.setViewLayoutHeight(R.id.pill, f.pillH, TypedValue.COMPLEX_UNIT_DIP)
                    views.setInt(R.id.pill_bg, "setImageAlpha", alpha)
                    views.tint(R.id.pill_bg, "setColorFilter", palette, active) { it.pill }
                }
            }
            manager.updateAppWidget(id, views)
        }
    }
}
