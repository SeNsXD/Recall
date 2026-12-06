package com.recall.app.shortcut

import com.recall.app.backup.BackupCollections
import com.recall.app.backup.BackupSettings
import com.recall.app.data.AppLockPreferences
import com.recall.app.data.AppThemePreferences
import com.recall.app.data.HomeCardPreferences
import com.recall.app.data.LibraryCardStateRepository
import com.recall.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecallShortcutsAndSecurityTest {

    @Test
    fun launcherShortcutsFollowDefaultHomeOrderPlusPasswordsFor4Slots() {
        val specs = RecallShortcuts.orderedShortcutSpecs(HomeCardPreferences.DEFAULT_SECTION_ORDER, maxCount = 4)
        assertEquals(
            listOf("Receipts", "Documents", "Commitments", "Passwords"),
            specs.map { it.shortLabel },
        )
    }

    @Test
    fun launcherShortcutsFollowCustomHomeOrderPlusPasswordsFor4Slots() {
        val customOrder = listOf(
            LibraryCardStateRepository.STICKY_NOTES_KEY,
            LibraryCardStateRepository.CAPTURES_KEY,
            LibraryCardStateRepository.YOUR_CARDS_KEY,
            "category-Receipts",
            LibraryCardStateRepository.DOCUMENTS_KEY,
            LibraryCardStateRepository.COMMITMENTS_KEY,
        )
        val specs = RecallShortcuts.orderedShortcutSpecs(customOrder, maxCount = 4)
        assertEquals(
            listOf("Sticky Notes", "Captures", "Your Cards", "Passwords"),
            specs.map { it.shortLabel },
        )
    }

    @Test
    fun launcherShortcutsIncludeAllSevenCardsWhenLauncherAllowsIt() {
        val specs = RecallShortcuts.orderedShortcutSpecs(HomeCardPreferences.DEFAULT_SECTION_ORDER, maxCount = 10)
        assertEquals(7, specs.size)
        assertEquals(
            listOf("Receipts", "Documents", "Commitments", "Captures", "Sticky Notes", "Your Cards", "Passwords"),
            specs.map { it.shortLabel },
        )
    }

    @Test
    fun appLockIsAlwaysMandatoryAndDynamicColorAlwaysOff() {
        assertTrue(AppLockPreferences.isMandatory())
        assertTrue(AppLockPreferences.resolveEnabled(false))
        assertTrue(AppLockPreferences.resolveEnabled(true))
        assertEquals(ThemeMode.Dark, AppThemePreferences.resolveStoredThemeMode("light"))
        assertEquals(ThemeMode.Dark, AppThemePreferences.resolveStoredThemeMode("system"))
        assertFalse(AppThemePreferences.resolveStoredDynamicColor(true))
        assertFalse(AppThemePreferences.resolveStoredDynamicColor(false))
    }

    @Test
    fun backupSettingsAndCollectionsCoverAllUserDataAndTemporaryCaptures() {
        val stores = BackupSettings.stores
        assertTrue(stores.contains("recall_priority_call"))
        assertTrue(stores.contains("recall_reminder_preferences"))
        assertTrue(stores.contains("recall_shared_vault"))
        assertTrue(stores.contains("recall_screenshot_sources"))
        assertTrue(stores.contains("recall_home_cards"))

        val tempCollection = BackupCollections.first { it.name == "temporary" }
        assertEquals("drop_items", tempCollection.table)
        assertTrue(tempCollection.fields.any { it.name == "filePath" && it.required })
    }
}
