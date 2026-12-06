package com.recall.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.recall.app.RecallApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Rich, deeper-dark Material You Expressive Dark ColorScheme.
 * Deeper obsidian canvas (#07090E) gives colorful tonal containers higher contrast with zero white glare.
 */
fun buildRecallDarkColorScheme(
    accent: Color = Color(0xFF8EB8FF),
    onAccent: Color = Color(0xFF062A68),
): ColorScheme = darkColorScheme(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = Color(0xFF1C438A),
    onPrimaryContainer = Color(0xFFDCE9FF),
    secondary = Color(0xFF7CE8D2),
    onSecondary = Color(0xFF003730),
    secondaryContainer = Color(0xFF124D45),
    onSecondaryContainer = Color(0xFFC4FFF1),
    tertiary = Color(0xFFF5A3E6),
    onTertiary = Color(0xFF4F134B),
    tertiaryContainer = Color(0xFF63255E),
    onTertiaryContainer = Color(0xFFFFD8F6),
    background = Color(0xFF07090E),
    onBackground = Color(0xFFF2F5FF),
    surface = Color(0xFF07090E),
    onSurface = Color(0xFFF2F5FF),
    surfaceVariant = Color(0xFF20283D),
    onSurfaceVariant = Color(0xFFBDC6DF),
    surfaceContainerLowest = Color(0xFF040509),
    surfaceContainerLow = Color(0xFF0F131E),
    surfaceContainer = Color(0xFF151B2A),
    surfaceContainerHigh = Color(0xFF1D2437),
    surfaceContainerHighest = Color(0xFF273049),
    outline = Color(0xFF6E7B9C),
    outlineVariant = Color(0xFF2C354E),
    error = Color(0xFFFF8F8A),
    onError = Color(0xFF5D080D),
    errorContainer = Color(0xFF721921),
    onErrorContainer = Color(0xFFFFDAD8),
    inverseSurface = Color(0xFFEAF0FF),
    inverseOnSurface = Color(0xFF161C2B),
    inversePrimary = Color(0xFF255BB8),
    surfaceTint = Color.Transparent,
)

/** Legacy helper kept for compatibility with callers and unit tests. */
fun buildRecallColorScheme(accent: Color, onAccent: Color): ColorScheme =
    buildRecallDarkColorScheme(accent = accent, onAccent = onAccent)

@Composable
private fun rememberSavedAppTheme(): AppTheme {
    val app = LocalContext.current.applicationContext as? RecallApplication ?: return LocalAppTheme.current
    val saved = remember { runBlocking { app.appThemePreferences.theme.first() } }
    return app.appThemePreferences.theme.collectAsState(initial = saved).value
}

@Composable
fun RecallTheme(
    theme: AppTheme? = null,
    @Suppress("UNUSED_PARAMETER") themeMode: ThemeMode? = null,
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val resolvedTheme = theme ?: rememberSavedAppTheme()
    val colorScheme = remember { buildRecallDarkColorScheme() }

    CompositionLocalProvider(
        LocalAppTheme provides resolvedTheme,
        LocalRecallAccent provides colorScheme.primary,
        LocalRecallOnAccent provides colorScheme.onPrimary,
        LocalRecallDarkTheme provides true,
        LocalContentColor provides colorScheme.onSurface,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RecallTypography,
            shapes = RecallShapes,
            content = content,
        )
    }
}
