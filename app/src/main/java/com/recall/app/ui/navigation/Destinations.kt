package com.recall.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    Home("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Passwords("passwords_tab", "Passwords", Icons.Outlined.Key, Icons.Filled.Key),
    Reminders("reminders", "Reminders", Icons.Outlined.NotificationsActive, Icons.Filled.NotificationsActive),
    You("you", "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
}

/** Secondary routes. Form routes take an id, or "new" to create. */
object Routes {
    const val TRASH_CLICK = "trash_click"
    const val YOU = "you"
    const val SEARCH = "recall"
    const val SCREENSHOTS = "screenshots"
    const val NEW = "new"
    const val DROP = "drop"
    const val THINGS = "things"
    const val THING_FORM = "thing_form/{id}?input={input}"
    const val MEMORY_ID = "memoryId"
    const val SAVED_NOTES = "saved_notes"
    /** Same screen, but the note-entry box is focused with the keyboard open. */
    const val SAVED_NOTES_WRITE = "saved_notes_write"
    const val SAVE_SOMETHING = "save_something?memoryId={memoryId}"
    const val REMINDERS = "reminders_list"
    const val REMINDER_FORM = "reminder_form/{id}?input={input}"
    const val REPLAY = "replay"
    const val ARCHIVE = "archive"
    const val BIN = "bin"
    const val SPENDING_ANALYTICS = "spending_analytics"
    const val LIBRARY = "library?tab={tab}&action={action}&customCardId={customCardId}"
    const val LIBRARY_BASE = "library"
    const val LIBRARY_CARD = "library_card?tab={tab}&action={action}&customCardId={customCardId}"
    const val ASK_RECALL = "ask_recall"
    const val CASPER = "casper"
    const val WIDGET_MANAGER = "widget_manager"
    const val PERMISSIONS = "permissions"
    const val PRIVACY = "privacy"
    const val HOME_CARDS = "home_cards"
    /** The page the Your Socials card opens. */
    const val SOCIALS = "socials"
    const val DRIVE_BACKUP = "drive_backup?backupNow={backupNow}"
    /** The Legacy Backup page (export / import a password-protected file) opened from Settings. */
    const val LEGACY_BACKUP = "legacy_backup"
    /** The page a Home expiry card (subscription or warranty) opens. */
    const val EXPIRY_DETAIL = "expiry_detail/{id}"
    const val DOCUMENTS = "documents?action={action}"
    const val PASSWORDS = "passwords?action={action}"
    const val YOUR_CARDS = "your_cards?action={action}"
    const val CAPTURES = "captures?tab={tab}&action={action}"
    const val COMMITMENTS = "commitments?tab={tab}&action={action}"

    fun documents(action: String? = null): String = buildActionRoute("documents", action)
    fun passwords(action: String? = null): String = buildActionRoute("passwords", action)
    fun yourCards(action: String? = null): String = buildActionRoute("your_cards", action)
    fun captures(tab: String? = null, action: String? = null): String = buildMergedRoute("captures", tab, action)
    fun commitments(tab: String? = null, action: String? = null): String = buildMergedRoute("commitments", tab, action)

    private fun encodeRouteParam(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun buildActionRoute(base: String, action: String?): String =
        if (action.isNullOrBlank()) base else "$base?action=${encodeRouteParam(action)}"

    private fun buildMergedRoute(base: String, tab: String?, action: String?): String {
        val parts = buildList {
            if (!tab.isNullOrBlank()) add("tab=${encodeRouteParam(tab)}")
            if (!action.isNullOrBlank()) add("action=${encodeRouteParam(action)}")
        }
        return if (parts.isEmpty()) base else "$base?${parts.joinToString("&")}"
    }

    fun expiryDetail(id: Long) = "expiry_detail/$id"
    fun newMemory() = "save_something"
    fun editMemory(id: Long) = "save_something?memoryId=$id"
    fun thingForm(id: String) = "thing_form/$id"
    fun newThing(input: String) = "thing_form/new?input=${android.net.Uri.encode(input)}"
    fun editThing(id: Long) = "thing_form/$id"
    fun reminderForm(id: String) = "reminder_form/$id"
    fun newReminder(input: String) = "reminder_form/new?input=${android.net.Uri.encode(input)}"
    fun customLibrary(id: Long, action: String? = null): String =
        if (action.isNullOrBlank()) "library_card?customCardId=$id"
        else "library_card?customCardId=$id&action=${android.net.Uri.encode(action)}"
    fun driveBackup(backupNow: Boolean = false) = "drive_backup?backupNow=$backupNow"
    fun library(tab: String? = null, action: String? = null): String {
        if (tab.isNullOrBlank() && action.isNullOrBlank()) return TopLevelDestination.Home.route
        return when (tab?.lowercase()) {
            "documents", "vault", "files", "sharedvault", "shared_vault", "shared vault" -> documents(action = action)
            "security", "passwords" -> passwords(action = action)
            "yourcards", "your_cards", "your cards" -> yourCards(action = action)
            "captures", "screenshots", "screen snap" -> captures(tab = "snaps", action = action)
            "temporaryclick", "temporary_click", "temporary click" -> captures(tab = "temp", action = action)
            "commitments", "subscriptions" -> commitments(tab = "subscriptions", action = action)
            "warranties" -> commitments(tab = "warranties", action = action)
            else -> {
                val parts = buildList {
                    if (!tab.isNullOrBlank()) add("tab=$tab")
                    if (!action.isNullOrBlank()) add("action=$action")
                }
                "library_card?${parts.joinToString("&")}"
            }
        }
    }
}
