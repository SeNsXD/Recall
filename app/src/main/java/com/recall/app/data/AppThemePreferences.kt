package com.recall.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.recall.app.ui.theme.AppTheme
import com.recall.app.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "recall_theme")

/**
 * Persists Recall's Material 3 Expressive appearance preferences:
 * - [themeMode]: Dark (default), System, or Light
 * - [dynamicColor]: Material You wallpaper dynamic palette (default false so the vibrant curated dark palette leads)
 * - [theme]: Fallback seed palette when Dynamic Color is off
 *
 * Includes a one-time [KEY_VIBRANT_DARK_MIGRATED] (`vibrant_dark_v1`) migration so existing installs
 * immediately transition to the bright, colorful curated Material You Dark theme.
 */
class AppThemePreferences(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val themeKey = stringPreferencesKey(KEY_THEME)
    private val themeModeKey = stringPreferencesKey(KEY_THEME_MODE)
    private val dynamicColorKey = booleanPreferencesKey(KEY_DYNAMIC_COLOR)
    private val vibrantDarkMigratedKey = booleanPreferencesKey(KEY_VIBRANT_DARK_MIGRATED)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        const val PREFS_NAME = "recall_app_theme"
        const val KEY_THEME = "app_theme_key"
        const val KEY_THEME_MODE = "app_theme_mode"
        const val KEY_DYNAMIC_COLOR = "app_dynamic_color"
        const val KEY_VIBRANT_DARK_MIGRATED = "vibrant_dark_v1"

        val DEFAULT_THEME_MODE = ThemeMode.Dark
        const val DEFAULT_DYNAMIC_COLOR = false

        internal fun resolveStoredThemeMode(@Suppress("UNUSED_PARAMETER") raw: String?): ThemeMode =
            ThemeMode.Dark

        internal fun resolveStoredDynamicColor(@Suppress("UNUSED_PARAMETER") raw: Boolean): Boolean =
            false
    }

    // Always enforce deeper-dark curated Material You Expressive palette with Dynamic Color permanently off.
    private val didMigrateNow: Boolean = run {
        val needsWrite = !prefs.getBoolean(KEY_VIBRANT_DARK_MIGRATED, false) ||
            prefs.getString(KEY_THEME_MODE, null) != ThemeMode.Dark.key ||
            prefs.getBoolean(KEY_DYNAMIC_COLOR, false)
        if (needsWrite) {
            prefs.edit()
                .putString(KEY_THEME_MODE, ThemeMode.Dark.key)
                .putBoolean(KEY_DYNAMIC_COLOR, false)
                .putBoolean(KEY_VIBRANT_DARK_MIGRATED, true)
                .apply()
            true
        } else {
            false
        }
    }

    private val safeData: Flow<Preferences> = context.themeDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }

    val theme: Flow<AppTheme> = safeData.map { preferences ->
        val stored = AppTheme.fromKey(preferences[themeKey] ?: prefs.getString(KEY_THEME, null))
        AppTheme.selectable.firstOrNull { it == stored } ?: AppTheme.Blue
    }

    val currentTheme: StateFlow<AppTheme> = theme.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AppTheme.fromKey(prefs.getString(KEY_THEME, null)),
    )

    val themeMode: Flow<ThemeMode> = safeData.map { ThemeMode.Dark }

    val currentThemeMode: StateFlow<ThemeMode> = themeMode.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = ThemeMode.Dark,
    )

    /** Dynamic Color is permanently locked OFF so Recall always uses its curated deeper-dark Material You Expressive palette. */
    val dynamicColor: Flow<Boolean> = safeData.map { false }

    val currentDynamicColor: StateFlow<Boolean> = dynamicColor.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = false,
    )

    init {
        scope.launch {
            context.themeDataStore.edit { preferences ->
                if (didMigrateNow || preferences[vibrantDarkMigratedKey] != true || preferences[dynamicColorKey] != false) {
                    preferences[themeModeKey] = ThemeMode.Dark.key
                    preferences[dynamicColorKey] = false
                    preferences[vibrantDarkMigratedKey] = true
                }
            }
        }
        scope.launch {
            theme.collect { appTheme ->
                prefs.edit().putString(KEY_THEME, appTheme.key).apply()
            }
        }
        scope.launch {
            themeMode.collect {
                prefs.edit().putString(KEY_THEME_MODE, ThemeMode.Dark.key).apply()
            }
        }
        scope.launch {
            dynamicColor.collect {
                prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, false).apply()
            }
        }
    }

    fun setTheme(newTheme: AppTheme) {
        prefs.edit().putString(KEY_THEME, newTheme.key).apply()
        scope.launch {
            context.themeDataStore.edit { preferences ->
                preferences[themeKey] = newTheme.key
            }
        }
    }

    suspend fun updateTheme(newTheme: AppTheme) {
        prefs.edit().putString(KEY_THEME, newTheme.key).apply()
        context.themeDataStore.edit { preferences ->
            preferences[themeKey] = newTheme.key
        }
    }

    fun setThemeMode(@Suppress("UNUSED_PARAMETER") mode: ThemeMode) {
        prefs.edit()
            .putString(KEY_THEME_MODE, ThemeMode.Dark.key)
            .putBoolean(KEY_VIBRANT_DARK_MIGRATED, true)
            .apply()
        scope.launch {
            context.themeDataStore.edit { preferences ->
                preferences[themeModeKey] = ThemeMode.Dark.key
                preferences[vibrantDarkMigratedKey] = true
            }
        }
    }

    fun setDynamicColor(@Suppress("UNUSED_PARAMETER") enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_DYNAMIC_COLOR, false)
            .putBoolean(KEY_VIBRANT_DARK_MIGRATED, true)
            .apply()
        scope.launch {
            context.themeDataStore.edit { preferences ->
                preferences[dynamicColorKey] = false
                preferences[vibrantDarkMigratedKey] = true
            }
        }
    }

    /** After a backup restore or data reset replaced the stored preferences. */
    fun reloadAfterRestore() {
        setTheme(AppTheme.fromKey(prefs.getString(KEY_THEME, null)))
        setThemeMode(ThemeMode.Dark)
        setDynamicColor(false)
    }
}
