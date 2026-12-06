package com.recall.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeTest {

    @Test
    fun testAllThemesDefinedWithExactAccents() {
        assertEquals(1, AppTheme.entries.size)

        assertEquals("blue", AppTheme.Blue.key)
        assertEquals("Arctic", AppTheme.Blue.displayName)
        assertEquals(Color(0xFF2563EB), AppTheme.Blue.accent)
    }

    @Test
    fun testEveryThemeUsesWhiteOnAccent() {
        val expectedOnAccent = Color(0xFFFFFFFF)
        AppTheme.entries.forEach { theme ->
            assertEquals("Theme ${theme.name} must use white text #FFFFFF", expectedOnAccent, theme.onAccent)
        }
    }

    @Test
    fun testEveryThemeMeetsContrastRequirement() {
        AppTheme.entries.forEach { theme ->
            val ratio = contrastRatio(theme.onAccent, theme.accent)
            assertTrue("Theme ${theme.name} contrast ratio ($ratio) must be >= 4.4:1", ratio >= 4.4f)
        }
    }

    @Test
    fun testFromKeyFallback() {
        assertEquals(AppTheme.Blue, AppTheme.fromKey(null))
        assertEquals(AppTheme.Blue, AppTheme.fromKey(""))
        assertEquals(AppTheme.Blue, AppTheme.fromKey("unknown"))
        assertEquals(AppTheme.Blue, AppTheme.fromKey("blue"))
        assertEquals(AppTheme.Blue, AppTheme.fromKey("arctic"))
        assertEquals(AppTheme.Blue, AppTheme.fromKey("classic"))
    }

    @Test
    fun testBuildRecallColorSchemeUsesDeepDarkExpressiveRolesWithoutGlare() {
        val dark = buildRecallDarkColorScheme()
        assertEquals(Color(0xFF8EB8FF), dark.primary)
        assertEquals(Color(0xFF062A68), dark.onPrimary)
        assertEquals(Color(0xFF07090E), dark.background)
        assertEquals(Color(0xFF07090E), dark.surface)
        assertEquals(Color(0xFFF2F5FF), dark.onSurface)
        assertEquals(Color(0xFFBDC6DF), dark.onSurfaceVariant)
        assertEquals(Color(0xFF1C438A), dark.primaryContainer)
        assertEquals(Color(0xFF7CE8D2), dark.secondary)
        assertEquals(Color(0xFFF5A3E6), dark.tertiary)
        assertEquals(Color.Transparent, dark.surfaceTint)
    }

    @Test
    fun testThemeModeIsStrictlyDarkOnly() {
        assertEquals(listOf(ThemeMode.Dark), ThemeMode.entries)
        assertEquals(ThemeMode.Dark, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.Dark, ThemeMode.fromKey("unknown"))
        assertEquals(ThemeMode.Dark, ThemeMode.fromKey("system"))
        assertEquals(ThemeMode.Dark, ThemeMode.fromKey("light"))
        assertEquals(ThemeMode.Dark, ThemeMode.fromKey("dark"))
    }
}
