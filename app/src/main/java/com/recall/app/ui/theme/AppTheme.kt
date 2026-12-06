package com.recall.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Recall runs exclusively in its rich Material You Expressive Dark theme.
 */
enum class ThemeMode(val key: String, val label: String) {
    Dark("dark", "Dark");

    companion object {
        fun fromKey(@Suppress("UNUSED_PARAMETER") key: String?): ThemeMode = Dark
    }
}

/**
 * Recall fallback seed accent when Material You Dynamic Color is turned off.
 */
enum class AppTheme(
    val key: String,
    val displayName: String,
    val accent: Color,
    val onAccent: Color = Color(0xFFFFFFFF),
) {
    Blue(
        key = "blue",
        displayName = "Arctic",
        accent = Color(0xFF2563EB),
    );

    companion object {
        val selectable: List<AppTheme> = listOf(Blue)

        fun fromKey(key: String?): AppTheme = Blue
    }
}
