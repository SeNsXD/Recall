package com.recall.app.ui.screens

import androidx.compose.ui.graphics.Color
import com.recall.app.data.HomeCardPreferences
import com.recall.app.data.LibraryCardStateRepository
import com.recall.app.data.RecallSearchResult
import com.recall.app.ui.util.MissingPermission
import com.recall.app.data.SharedVaultCategory
import com.recall.app.data.SharedVaultRepository
import com.recall.app.data.local.FileFolderEntity
import com.recall.app.data.local.FileItemEntity
import com.recall.app.data.local.ReminderEntity
import com.recall.app.reminders.ParsedReminder
import com.recall.app.reminders.ReminderRepeat
import com.recall.app.ui.components.HomeAlertKind
import com.recall.app.ui.components.formatAlertTimeBadge
import com.recall.app.ui.components.formatUpcomingEventText
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.navigation.TopLevelDestination
import com.recall.app.ui.theme.RecallCardCapturesBg
import com.recall.app.ui.theme.RecallCardCapturesColor
import com.recall.app.ui.theme.RecallCardCommitmentsBg
import com.recall.app.ui.theme.RecallCardCommitmentsColor
import com.recall.app.ui.theme.RecallCardDocumentsBg
import com.recall.app.ui.theme.RecallCardDocumentsColor
import com.recall.app.ui.theme.RecallCardReceiptsBg
import com.recall.app.ui.theme.RecallCardReceiptsColor
import com.recall.app.ui.theme.RecallCardSecurityBg
import com.recall.app.ui.theme.RecallCardSecurityColor
import com.recall.app.ui.theme.RecallCardStickyNotesBg
import com.recall.app.ui.theme.RecallCardStickyNotesColor
import com.recall.app.ui.theme.RecallCardYourCardsBg
import com.recall.app.ui.theme.RecallCardYourCardsColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class HomePinnedStackLogicTest {

    @Test
    fun bottomNavigationHasFourExpectedTabsWithoutLibrary() {
        val entries = TopLevelDestination.entries
        assertEquals(4, entries.size)
        assertEquals(
            listOf("Home", "Passwords", "Reminders", "Settings"),
            entries.map { it.label },
        )
        assertTrue(entries.none { it.name.equals("Library", ignoreCase = true) || it.route == "library" })
        assertTrue(entries.none { it.label.equals("Quick Access", ignoreCase = true) })
    }

    @Test
    fun libraryHubRouteRedirectsToHomeWhileMergedAndDirectRoutesRemainActive() {
        assertEquals(TopLevelDestination.Home.route, Routes.library())
        assertEquals("bin", Routes.BIN)
        assertEquals("library_card?tab=Receipts", Routes.library("Receipts"))
        assertEquals("documents?action=folder-4", Routes.library("Files", "folder-4"))
        assertEquals("documents", Routes.library("Vault"))
        assertEquals("commitments?tab=warranties", Routes.library("Warranties"))
        assertEquals("passwords", Routes.library("Passwords"))
        assertEquals("your_cards", Routes.library("YourCards"))
        assertEquals("captures?tab=temp", Routes.library("TemporaryClick"))
    }

    @Test
    fun everyHomeCardHasDistinctExpressiveFallbackPaletteAndSixDefaultCards() {
        val defaults = defaultHomeStackCardOptions()
        assertEquals(6, defaults.size)
        assertEquals(
            listOf(
                "category-Receipts",
                LibraryCardStateRepository.DOCUMENTS_KEY,
                LibraryCardStateRepository.COMMITMENTS_KEY,
                LibraryCardStateRepository.CAPTURES_KEY,
                LibraryCardStateRepository.STICKY_NOTES_KEY,
                LibraryCardStateRepository.YOUR_CARDS_KEY,
            ),
            defaults.map { it.key },
        )
        assertTrue(defaults.none { it.key == LibraryCardStateRepository.SOCIALS_KEY })
        assertTrue(defaults.none { it.key == LibraryCardStateRepository.PASSWORDS_KEY })

        assertEquals(RecallCardDocumentsColor, homeCardAccentColor(LibraryCardStateRepository.DOCUMENTS_KEY, Color.Gray))
        assertEquals(RecallCardDocumentsBg, homeCardBackgroundColor(LibraryCardStateRepository.DOCUMENTS_KEY))
        assertEquals(RecallCardReceiptsColor, homeCardAccentColor("category-Receipts", Color.Gray))
        assertEquals(RecallCardReceiptsBg, homeCardBackgroundColor("category-Receipts"))
        assertEquals(RecallCardSecurityColor, homeCardAccentColor(LibraryCardStateRepository.PASSWORDS_KEY, Color.Gray))
        assertEquals(RecallCardSecurityBg, homeCardBackgroundColor(LibraryCardStateRepository.PASSWORDS_KEY))
        assertEquals(RecallCardYourCardsColor, homeCardAccentColor(LibraryCardStateRepository.YOUR_CARDS_KEY, Color.Gray))
        assertEquals(RecallCardYourCardsBg, homeCardBackgroundColor(LibraryCardStateRepository.YOUR_CARDS_KEY))
        assertEquals(RecallCardStickyNotesColor, homeCardAccentColor(LibraryCardStateRepository.STICKY_NOTES_KEY, Color.Gray))
        assertEquals(RecallCardStickyNotesBg, homeCardBackgroundColor(LibraryCardStateRepository.STICKY_NOTES_KEY))
        assertEquals(RecallCardCapturesColor, homeCardAccentColor(LibraryCardStateRepository.CAPTURES_KEY, Color.Gray))
        assertEquals(RecallCardCapturesBg, homeCardBackgroundColor(LibraryCardStateRepository.CAPTURES_KEY))
        assertEquals(RecallCardCommitmentsColor, homeCardAccentColor(LibraryCardStateRepository.COMMITMENTS_KEY, Color.Gray))
        assertEquals(RecallCardCommitmentsBg, homeCardBackgroundColor(LibraryCardStateRepository.COMMITMENTS_KEY))
    }

    @Test
    fun pullDownThresholdOpensSwitcherOnlyWhenPulledPastThreshold() {
        assertFalse(shouldOpenCardSwitcher(0f, 120f))
        assertFalse(shouldOpenCardSwitcher(119.9f, 120f))
        assertTrue(shouldOpenCardSwitcher(120f, 120f))
        assertTrue(shouldOpenCardSwitcher(180f, 120f))
        assertFalse(shouldOpenCardSwitcher(50f, 0f))
    }

    @Test
    fun collapsedBaseOffsetShiftsCollapsedStackDownwardAndCollapsesToZeroWhenExpanded() {
        val collapsedPose = computeStackCardPose(
            depth = 0,
            totalCards = 6,
            progress = 0f,
            peekStepPx = 20f,
            fanStepPx = 70f,
            collapsedBaseOffsetPx = 40f,
        )
        val expandedPose = computeStackCardPose(
            depth = 0,
            totalCards = 6,
            progress = 1f,
            peekStepPx = 20f,
            fanStepPx = 70f,
            collapsedBaseOffsetPx = 40f,
        )
        assertEquals(80f, collapsedPose.translationYPx, 0.01f)
        assertEquals(350f, expandedPose.translationYPx, 0.01f)
    }

    @Test
    fun quickAddSpecAdaptsToEverySupportedCardType() {
        val sticky = quickAddSpecFor(LibraryCardStateRepository.STICKY_NOTES_KEY, "Sticky Notes")
        assertEquals(PinnedQuickAddMode.ActionOpenDirect, sticky.mode)
        assertFalse(sticky.supportsInlineText)
        assertFalse(sticky.supportsAttachment)

        val socials = quickAddSpecFor(LibraryCardStateRepository.SOCIALS_KEY, "Your Socials")
        assertEquals(PinnedQuickAddMode.ActionOpenDirect, socials.mode)
        assertFalse(socials.supportsInlineText)

        val tempClick = quickAddSpecFor("category-TemporaryClick", "Temporary Click")
        assertEquals(PinnedQuickAddMode.ActionTemporaryClick, tempClick.mode)
        assertFalse(tempClick.supportsInlineText)
        assertEquals("capture-temp", tempClick.actionRouteKey)

        val reminders = quickAddSpecFor("category-Reminders", "Reminders")
        assertEquals(PinnedQuickAddMode.InlineReminder, reminders.mode)
        assertTrue(reminders.supportsInlineText)

        val receipts = quickAddSpecFor("category-Receipts", "Receipts")
        assertEquals(PinnedQuickAddMode.ActionScanReceipt, receipts.mode)
        assertFalse(receipts.supportsInlineText)
        assertEquals("write-receipt", receipts.actionRouteKey)

        val warranties = quickAddSpecFor("category-Warranties", "Warranties")
        assertEquals(PinnedQuickAddMode.ActionAddWarranty, warranties.mode)
        assertEquals("add-warranty", warranties.actionRouteKey)

        val snap = quickAddSpecFor("category-Screenshots", "Screen Snap")
        assertEquals(PinnedQuickAddMode.ActionSnapPhoto, snap.mode)
        assertEquals("snap", snap.actionRouteKey)

        val documentsHome = quickAddSpecFor(LibraryCardStateRepository.DOCUMENTS_KEY, "Documents")
        assertEquals(PinnedQuickAddMode.ActionDropFileOrSnippet, documentsHome.mode)
        assertFalse(documentsHome.supportsInlineText)
        assertTrue(documentsHome.supportsAttachment)
        assertEquals("import", documentsHome.actionRouteKey)
        assertEquals("Upload Document", documentsHome.placeholder)

        val files = quickAddSpecFor("category-Files", "Files")
        assertEquals(PinnedQuickAddMode.ActionDropFileOrSnippet, files.mode)
        assertFalse(files.supportsInlineText)
        assertTrue(files.supportsAttachment)

        val vault = quickAddSpecFor(SharedVaultRepository.CARD_KEY, "Shared Vault")
        assertEquals(PinnedQuickAddMode.ActionDropFileOrSnippet, vault.mode)
        assertFalse(vault.supportsInlineText)
        assertTrue(vault.supportsAttachment)

        val passwords = quickAddSpecFor(LibraryCardStateRepository.PASSWORDS_KEY, "Passwords")
        assertEquals(PinnedQuickAddMode.ActionAddStructured, passwords.mode)
        assertFalse(passwords.supportsInlineText)
        assertEquals("add-pass", passwords.actionRouteKey)

        val subscriptions = quickAddSpecFor("category-Subscriptions", "Subscriptions")
        assertEquals(PinnedQuickAddMode.ActionAddStructured, subscriptions.mode)
        assertEquals("add-subscription", subscriptions.actionRouteKey)

        val yourCards = quickAddSpecFor(LibraryCardStateRepository.YOUR_CARDS_KEY, "Your Cards", isYourCards = true)
        assertEquals(PinnedQuickAddMode.ActionAddStructured, yourCards.mode)
        assertFalse(yourCards.supportsInlineText)
        assertEquals("add-card", yourCards.actionRouteKey)

        val customText = quickAddSpecFor("category-custom-42", "Travel Packing", isYourCards = false)
        assertEquals(PinnedQuickAddMode.InlineCustomText, customText.mode)
        assertTrue(customText.supportsInlineText)
        assertTrue(customText.supportsAttachment)
    }

    @Test
    fun cycleStackIndexWrapsCleanlyForwardAndBackward() {
        assertEquals(0, cycleStackIndex(0, 1, 0))
        assertEquals(0, cycleStackIndex(0, -1, 1))
        assertEquals(1, cycleStackIndex(0, 1, 6))
        assertEquals(0, cycleStackIndex(5, 1, 6))
        assertEquals(5, cycleStackIndex(0, -1, 6))
        assertEquals(4, cycleStackIndex(5, -1, 6))
    }

    @Test
    fun orderPinnedItemsHasNoLimitByDefaultAndRetainsAllCards() {
        val items = (1..14).map { "card-$it" }
        val customOrder = listOf("card-5", "card-2", "card-9")

        val ordered = orderPinnedItems(items, customOrder, { it })

        assertEquals(14, ordered.size)
        assertEquals(listOf("card-5", "card-2", "card-9"), ordered.take(3))
        assertTrue("card-10" in ordered)
        assertTrue("card-14" in ordered)
    }

    @Test
    fun orderStackCardsPlacesPinnedFirstAndRetainsAllHomeCards() {
        val items = listOf(
            "Vault",
            "Receipts",
            "Security",
            "Sticky Notes",
            "Captures",
            "Commitments",
            "Your Socials",
        )
        val pinnedKeys = setOf("Sticky Notes", "Security", "Captures")
        val pinnedOrder = listOf("Captures", "Security", "Sticky Notes")

        val ordered = orderStackCards(items, pinnedKeys, pinnedOrder) { it }

        assertEquals(7, ordered.size)
        assertEquals(listOf("Captures", "Security", "Sticky Notes"), ordered.take(3))
        assertEquals(
            listOf("Vault", "Receipts", "Commitments", "Your Socials"),
            ordered.drop(3),
        )
    }

    @Test
    fun formatUpcomingEventTextFormatsTodayTomorrowFutureAndEmptyFallback() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 11, 28, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals("No upcoming events today", formatUpcomingEventText(null, null, now, zone))
        assertEquals("No upcoming events today", formatUpcomingEventText("   ", now + 3600_000, now, zone))

        val todayAt3Pm = ZonedDateTime.of(2026, 11, 28, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            "next: team sync · today at 3:00 pm",
            formatUpcomingEventText("Team Sync", todayAt3Pm, now, zone, is24Hour = false).lowercase(),
        )
        assertEquals(
            "Next: Team Sync · Today at 15:00",
            formatUpcomingEventText("Team Sync", todayAt3Pm, now, zone, is24Hour = true),
        )

        val tomorrowMorning = ZonedDateTime.of(2026, 11, 29, 9, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            "next: dentist · tomorrow at 9:30 am",
            formatUpcomingEventText("Dentist", tomorrowMorning, now, zone, is24Hour = false).lowercase(),
        )

        val nextMonth = ZonedDateTime.of(2026, 12, 5, 14, 15, 0, 0, zone).toInstant().toEpochMilli()
        val futureText = formatUpcomingEventText("Flight", nextMonth, now, zone, is24Hour = false).lowercase()
        assertTrue(futureText.startsWith("next: flight · ") && futureText.contains("5 dec") && futureText.contains("2:15 pm"))
    }

    @Test
    fun formatAlertTimeBadgeHandlesImminentTodayTomorrowAndMultiDayWindows() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 11, 28, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals("in 15m", formatAlertTimeBadge(now + 15 * 60_000L, now, zone, is24Hour = false))
        assertEquals("today · 3:00 pm", formatAlertTimeBadge(now + 5 * 3_600_000L, now, zone, is24Hour = false).lowercase())
        assertEquals("tomorrow · 9:30 am", formatAlertTimeBadge(ZonedDateTime.of(2026, 11, 29, 9, 30, 0, 0, zone).toInstant().toEpochMilli(), now, zone, is24Hour = false).lowercase())
        assertEquals("In 3d", formatAlertTimeBadge(now + 3 * 86_400_000L, now, zone, is24Hour = false))
    }

    @Test
    fun visiblePreviewsAreMaskedWhenCardIsLocked() {
        val sample = listOf(
            PinnedCardPreview("Bank login", "Finance"),
            PinnedCardPreview("Email", "Personal"),
            PinnedCardPreview("Server", "Work"),
            PinnedCardPreview("Fourth", "Extra"),
        )
        assertTrue(visiblePreviewsForCard(locked = true, previews = sample).isEmpty())
        assertEquals(3, visiblePreviewsForCard(locked = false, previews = sample, limit = 3).size)
    }

    @Test
    fun formatQuickReminderPreviewFormatsParsedScheduleAndErrors() {
        val empty = ParsedReminder(title = "Call Mom", date = null, time = null, scheduledAt = null)
        assertNull(formatQuickReminderPreview(empty))

        val problem = ParsedReminder(title = "Call Mom", date = null, time = null, scheduledAt = null, problem = "That time has passed")
        assertEquals("That time has passed", formatQuickReminderPreview(problem))

        val scheduled = ParsedReminder(
            title = "Pay rent",
            date = LocalDate.of(2026, 12, 1),
            time = LocalTime.of(9, 0),
            scheduledAt = 1_796_115_600_000L,
            repeat = ReminderRepeat.Monthly,
        )
        val formatted = formatQuickReminderPreview(scheduled)
        assertTrue(formatted != null && formatted.contains("1 Dec") && formatted.contains("9:00"))
    }

    @Test
    fun filterVisibleStackCardsRespectsHiddenKeysAndNeverReturnsEmpty() {
        val all = listOf("vault", "receipts", "security", "notes")
        assertEquals(all, filterVisibleStackCards(all, emptySet()) { it })
        assertEquals(listOf("vault", "notes"), filterVisibleStackCards(all, setOf("receipts", "security")) { it })
        // Even if every key is hidden, keep at least the first card so Home never renders empty.
        assertEquals(listOf("vault"), filterVisibleStackCards(all, all.toSet()) { it })
    }

    @Test
    fun splitVaultHomeItemsSeparatesRegularAndSharedFilesWithoutDoubleCounting() {
        val folders = listOf(
            FileFolderEntity(id = 10L, name = SharedVaultRepository.INTERNAL_FOLDER_NAME, createdAt = 100L),
            FileFolderEntity(id = 20L, name = "Tax Docs", createdAt = 200L),
        )
        val files = listOf(
            FileItemEntity(id = 1L, displayName = "passport.pdf", title = "Passport", mimeType = "application/pdf", filePath = "/p1", sizeBytes = 100, createdAt = 300L, folderId = null),
            FileItemEntity(id = 2L, displayName = "shared_ticket.png", title = "Flight Ticket", mimeType = "image/png", filePath = "/p2", sizeBytes = 200, createdAt = 500L, folderId = 10L),
            FileItemEntity(id = 3L, displayName = "w2.pdf", title = "W2", mimeType = "application/pdf", filePath = "/p3", sizeBytes = 300, createdAt = 400L, folderId = 20L),
        )

        val summary = splitVaultHomeItems(files, folders)

        assertEquals(2, summary.regularFiles.size)
        assertEquals(1, summary.sharedFiles.size)
        assertEquals(3, summary.totalCount)
        assertEquals(1, summary.visibleFolderCount)
        assertEquals("2 files · 1 shared", summary.subtitle)
        assertEquals(listOf("Flight Ticket", "W2", "Passport"), summary.previews.map { it.title })
        assertEquals("Shared", summary.previews.first().meta)
    }

    @Test
    fun splitVaultHomeItemsExcludesLockedFolderFilesAndBucketsDedicatedSharedFolders() {
        val folders = listOf(
            FileFolderEntity(id = 10L, name = SharedVaultRepository.INTERNAL_FOLDER_NAME, createdAt = 100L),
            FileFolderEntity(id = 11L, name = "Shared Images", createdAt = 150L),
            FileFolderEntity(id = 20L, name = "Private Tax", createdAt = 200L),
            FileFolderEntity(id = 21L, name = "Work", createdAt = 250L),
        )
        val files = listOf(
            FileItemEntity(id = 1L, displayName = "legacy.png", title = "Legacy Share", mimeType = "image/png", filePath = "/p1", sizeBytes = 100, createdAt = 300L, folderId = 10L),
            FileItemEntity(id = 2L, displayName = "photo.jpg", title = "Beach Photo", mimeType = "image/jpeg", filePath = "/p2", sizeBytes = 200, createdAt = 500L, folderId = 11L),
            FileItemEntity(id = 3L, displayName = "secret.pdf", title = "Secret Return", mimeType = "application/pdf", filePath = "/p3", sizeBytes = 300, createdAt = 600L, folderId = 20L),
            FileItemEntity(id = 4L, displayName = "deck.pdf", title = "Roadmap", mimeType = "application/pdf", filePath = "/p4", sizeBytes = 400, createdAt = 400L, folderId = 21L),
        )

        val summary = splitVaultHomeItems(files, folders, lockedKeys = setOf("folder-20"))

        assertEquals(2, summary.sharedFiles.size)
        assertEquals(1, summary.regularFiles.size)
        assertEquals(listOf("Beach Photo", "Roadmap", "Legacy Share"), summary.previews.map { it.title })
        assertTrue(summary.previews.none { it.title == "Secret Return" })
        assertEquals("Shared Images", summary.previews.first().meta)
    }

    @Test
    fun sharedVaultDedicatedFolderHelpersClassifyDedicatedFoldersAccurately() {
        assertTrue(SharedVaultRepository.isSharedFolderName("Shared Images"))
        assertTrue(SharedVaultRepository.isSharedFolderName("Shared PDFs"))
        assertTrue(SharedVaultRepository.isSharedFolderName("Shared Videos"))
        assertTrue(SharedVaultRepository.isSharedFolderName("Shared Text"))
        assertTrue(SharedVaultRepository.isSharedFolderName("Shared Files"))
        assertFalse(SharedVaultRepository.isSharedFolderName("Travel Docs"))

        assertEquals("Shared Images", SharedVaultRepository.dedicatedFolderFor(SharedVaultCategory.IMAGES))
        assertEquals("Shared Videos", SharedVaultRepository.dedicatedFolderFor(SharedVaultCategory.VIDEOS))
        assertEquals("Shared PDFs", SharedVaultRepository.dedicatedFolderFor(SharedVaultCategory.PDF))
        assertEquals("Shared Text", SharedVaultRepository.dedicatedFolderFor(SharedVaultCategory.TEXT))
        assertEquals("Shared Files", SharedVaultRepository.dedicatedFolderFor(SharedVaultCategory.FILES))
    }

    @Test
    fun formatCommitmentDaysRemainingFormatsTodayFutureAndOverdue() {
        val dayMs = 86_400_000L
        val now = 1_796_115_600_000L
        assertNull(formatCommitmentDaysRemaining(null, now))
        assertEquals("Today", formatCommitmentDaysRemaining(now + 2_000L, now))
        assertEquals("3d left", formatCommitmentDaysRemaining(now + 3 * dayMs, now))
        assertEquals("Overdue 2d", formatCommitmentDaysRemaining(now - 2 * dayMs, now))
    }

    @Test
    fun buildHomeAlertsPrioritizesNeedsAttentionAndOverdueBeforeUpcomingItems() {
        val now = 1_796_115_600_000L
        val overdue = RecallSearchResult.ReminderResult(
            ReminderEntity(id = 1L, title = "Pay electricity", scheduledAt = now - 3_600_000L, enabled = true, createdAt = now, updatedAt = now),
        )
        val upcoming = RecallSearchResult.ReminderResult(
            ReminderEntity(id = 2L, title = "Team call", scheduledAt = now + 7_200_000L, enabled = true, createdAt = now, updatedAt = now),
        )
        val missing = listOf(MissingPermission(id = "exact_alarm", title = "Enable exact alarms", detail = "Required for alarm timing", action = "Fix", open = {}))

        val alerts = buildHomeAlerts(
            allItems = listOf(upcoming, overdue),
            missingPermissions = missing,
            now = now,
            is24Hour = false,
            needsAttentionEnabled = true,
            alarmsEnabled = true,
            remindersEnabled = true,
            warrantyAlertsEnabled = true,
            subscriptionAlertsEnabled = true,
            onOpenPermissions = {},
            onOpenReminder = {},
            onOpenCommitments = {},
        )

        assertEquals(3, alerts.size)
        assertEquals(HomeAlertKind.NEEDS_ATTENTION, alerts[0].kind)
        assertEquals("Enable exact alarms", alerts[0].title)
        assertEquals(HomeAlertKind.NEEDS_ATTENTION, alerts[1].kind)
        assertEquals("Pay electricity", alerts[1].title)
        assertEquals(HomeAlertKind.REMINDER, alerts[2].kind)
        assertEquals("Team call", alerts[2].title)
    }

    @Test
    fun buildHomeAlertsExcludesDailyAndRepeatingRoutineRemindersAndDeepLinksMissingPermission() {
        val now = 1_796_115_600_000L
        val dailyRoutine = RecallSearchResult.ReminderResult(
            ReminderEntity(
                id = 10L,
                title = "Drink water",
                scheduledAt = now + 3_600_000L,
                enabled = true,
                createdAt = now,
                updatedAt = now,
                repeatRule = ReminderRepeat.Daily.toStored(),
            ),
        )
        val overdueWeeklyRoutine = RecallSearchResult.ReminderResult(
            ReminderEntity(
                id = 11L,
                title = "Take out trash",
                scheduledAt = now - 3_600_000L,
                enabled = true,
                createdAt = now,
                updatedAt = now,
                repeatRule = ReminderRepeat.Weekly.toStored(),
            ),
        )
        val oneOffImportant = RecallSearchResult.ReminderResult(
            ReminderEntity(
                id = 12L,
                title = "Flight check-in",
                scheduledAt = now + 7_200_000L,
                enabled = true,
                createdAt = now,
                updatedAt = now,
                repeatRule = null,
            ),
        )
        var openedPermId: String? = null
        val missing = listOf(
            MissingPermission(id = "notifications", title = "Allow notifications", detail = "Needed for alerts", action = "Allow", open = {}),
        )

        val alerts = buildHomeAlerts(
            allItems = listOf(dailyRoutine, overdueWeeklyRoutine, oneOffImportant),
            missingPermissions = missing,
            now = now,
            is24Hour = false,
            needsAttentionEnabled = true,
            alarmsEnabled = true,
            remindersEnabled = true,
            warrantyAlertsEnabled = true,
            subscriptionAlertsEnabled = true,
            onOpenPermissions = { openedPermId = "generic" },
            onOpenReminder = {},
            onOpenCommitments = {},
            onOpenPermission = { perm -> openedPermId = perm.id },
        )

        assertTrue(isRoutineRepeatingReminder(ReminderRepeat.Daily.toStored()))
        assertFalse(isRoutineRepeatingReminder(null))
        assertEquals(2, alerts.size)
        assertEquals("Allow notifications", alerts[0].title)
        assertEquals("Flight check-in", alerts[1].title)

        alerts[0].onClick()
        assertEquals("notifications", openedPermId)
    }

    @Test
    fun homeSectionOrderNormalizationAndReorderingPreservesAllSections() {
        val defaults = listOf("a", "b", "c", "d")
        assertEquals(defaults, com.recall.app.data.HomeCardPreferences.normalizeSectionOrder(emptyList(), defaults))
        assertEquals(
            listOf("c", "a", "b", "d"),
            com.recall.app.data.HomeCardPreferences.normalizeSectionOrder(listOf("c", "unknown", "c", "a"), defaults),
        )
        assertEquals(
            listOf("b", "a", "c", "d"),
            HomeCardPreferences.moveSectionKey(defaults, "b", -1, defaults),
        )
        assertEquals(
            listOf("a", "c", "b", "d"),
            HomeCardPreferences.moveSectionKey(defaults, "b", +1, defaults),
        )
        // Clamping at boundaries is a safe no-op
        assertEquals(defaults, HomeCardPreferences.moveSectionKey(defaults, "a", -1, defaults))
        assertEquals(defaults, HomeCardPreferences.moveSectionKey(defaults, "d", +1, defaults))
    }
}
