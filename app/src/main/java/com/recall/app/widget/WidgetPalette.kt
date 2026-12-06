package com.recall.app.widget

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.recall.app.RecallApplication
import com.recall.app.ui.theme.AppTheme

/** How the quick actions widget picks its colours. Saved in [QuickActionsConfig]. */
enum class WidgetThemeMode(val key: String) {
    /** Follows the phone's dark Material You wallpaper colours. */
    Device("device"),
    /** Always matches the dark theme the app is using right now. */
    App("app"),
    /** One of Recall's own dark accent themes, chosen just for the widget. */
    Picked("picked");

    companion object {
        fun fromKey(key: String?): WidgetThemeMode = entries.firstOrNull { it.key == key } ?: App
    }
}

/** One full set of widget colours (ARGB ints). */
class WidgetColors(
    val card: Int,
    val border: Int,
    val circle: Int,
    val pill: Int,
    val icon: Int,
    val label: Int,
    val pillLabel: Int,
)

/**
 * Dark-only Material You Expressive colour palette for Recall's home screen widgets.
 * Light mode and white glare borders are permanently removed.
 */
class WidgetPalette(val dark: WidgetColors, val light: WidgetColors? = null) {
    fun active(@Suppress("UNUSED_PARAMETER") context: Context): WidgetColors = dark

    companion object {
        fun resolve(
            context: Context,
            mode: WidgetThemeMode = QuickActionsConfig.themeMode(context),
            picked: AppTheme = QuickActionsConfig.pickedTheme(context),
        ): WidgetPalette = when (mode) {
            WidgetThemeMode.Device -> device(context)
            WidgetThemeMode.App -> forAppTheme(
                (context.applicationContext as? RecallApplication)?.appThemePreferences?.currentTheme?.value ?: AppTheme.Blue
            )
            WidgetThemeMode.Picked -> forAppTheme(picked)
        }

        /** Deeper-dark Material You Expressive tonal surfaces with zero glare borders. */
        fun forAppTheme(theme: AppTheme): WidgetPalette {
            val accent = theme.accent.toArgb()
            return WidgetPalette(
                dark = WidgetColors(
                    card = 0xFF0D111C.toInt(),
                    border = 0x00000000,
                    circle = ColorUtils.blendARGB(0xFF171F32.toInt(), accent, 0.16f),
                    pill = ColorUtils.blendARGB(0xFF182440.toInt(), accent, 0.24f),
                    icon = accent,
                    label = 0xFFE6ECF7.toInt(),
                    pillLabel = 0xFFF3F7FF.toInt(),
                ),
                light = null,
            )
        }

        /** Android 12+ dark Material You wallpaper colours (dark-only, zero glare borders). */
        private fun device(context: Context): WidgetPalette {
            fun c(res: Int) = context.getColor(res)
            val deepCanvas = ColorUtils.blendARGB(c(android.R.color.system_neutral1_900), 0xFF07090E.toInt(), 0.45f)
            val accent = c(android.R.color.system_accent1_200)
            return WidgetPalette(
                dark = WidgetColors(
                    card = deepCanvas,
                    border = 0x00000000,
                    circle = ColorUtils.blendARGB(c(android.R.color.system_neutral1_800), accent, 0.14f),
                    pill = c(android.R.color.system_accent1_700),
                    icon = accent,
                    label = c(android.R.color.system_neutral1_100),
                    pillLabel = c(android.R.color.system_accent1_50),
                ),
                light = null,
            )
        }
    }
}

/** The one-colour outline icon each widget button uses (tinted to the widget's theme). */
val QuickAction.monoIcon: Int
    get() = when (this) {
        QuickAction.Sticky -> com.recall.app.R.drawable.ic_wq_sticky
        QuickAction.Files -> com.recall.app.R.drawable.ic_wq_files
        QuickAction.Receipts -> com.recall.app.R.drawable.ic_wq_receipt
        QuickAction.Commitments -> com.recall.app.R.drawable.ic_wq_repeat
        QuickAction.Captures -> com.recall.app.R.drawable.ic_wq_temp
        QuickAction.YourCards -> com.recall.app.R.drawable.ic_wq_card
        QuickAction.Passwords -> com.recall.app.R.drawable.ic_wq_lock
        QuickAction.Reminders -> com.recall.app.R.drawable.ic_wq_reminders
    }
