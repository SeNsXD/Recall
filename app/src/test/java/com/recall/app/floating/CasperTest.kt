package com.recall.app.floating

import com.recall.app.data.local.MemoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CasperTest {

    @Test
    fun cornerDismiss_detectsAllFourCorners() {
        val screenW = 1080
        val screenH = 2400
        val bubbleSize = 150
        val cornerZone = 300

        // Top-Left corner
        assertTrue(
            CasperDismissHelper.isPositionInCorner(
                x = 20, y = 20,
                width = bubbleSize, height = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Top-Right corner
        assertTrue(
            CasperDismissHelper.isPositionInCorner(
                x = 900, y = 20,
                width = bubbleSize, height = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Bottom-Left corner
        assertTrue(
            CasperDismissHelper.isPositionInCorner(
                x = 20, y = 2200,
                width = bubbleSize, height = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Bottom-Right corner
        assertTrue(
            CasperDismissHelper.isPositionInCorner(
                x = 900, y = 2200,
                width = bubbleSize, height = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Center of screen
        assertFalse(
            CasperDismissHelper.isPositionInCorner(
                x = 450, y = 1000,
                width = bubbleSize, height = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )
    }

    @Test
    fun edgeDetection_andSnapping() {
        val screenW = 1080
        val bubbleW = 150
        val edgeMargin = 30

        // Left side of screen
        assertTrue(CasperDismissHelper.isNearLeftEdge(x = 200, width = bubbleW, screenWidth = screenW))
        val snapLeft = CasperDismissHelper.calculateSnapX(
            x = 200,
            width = bubbleW,
            screenWidth = screenW,
            edgeMarginPx = edgeMargin
        )
        assertEquals(30, snapLeft)

        // Right side of screen
        assertFalse(CasperDismissHelper.isNearLeftEdge(x = 800, width = bubbleW, screenWidth = screenW))
        val snapRight = CasperDismissHelper.calculateSnapX(
            x = 800,
            width = bubbleW,
            screenWidth = screenW,
            edgeMarginPx = edgeMargin
        )
        assertEquals(900, snapRight)
    }

    @Test
    fun minimizedX_calculatesCorrectEdgeDocking() {
        val screenW = 1080
        val tabW = 80

        val leftDockX = CasperDismissHelper.calculateMinimizedX(screenW, tabW, isLeft = true)
        assertEquals(0, leftDockX)

        val rightDockX = CasperDismissHelper.calculateMinimizedX(screenW, tabW, isLeft = false)
        assertEquals(1000, rightDockX)

        // Custom arrow widths (e.g., 24dp, 40dp scaled)
        val customTabW = 120
        val rightDockCustom = CasperDismissHelper.calculateMinimizedX(screenW, customTabW, isLeft = false)
        assertEquals(960, rightDockCustom)
    }

    @Test
    fun dynamicBubbleSize_snapsCorrectlyToEdges() {
        val screenW = 1080
        val edgeMargin = 30

        // Small bubble (100px)
        val snapSmallLeft = CasperDismissHelper.calculateSnapX(x = 100, width = 100, screenWidth = screenW, edgeMarginPx = edgeMargin)
        assertEquals(30, snapSmallLeft)
        val snapSmallRight = CasperDismissHelper.calculateSnapX(x = 900, width = 100, screenWidth = screenW, edgeMarginPx = edgeMargin)
        assertEquals(950, snapSmallRight)

        // Large bubble (200px)
        val snapLargeLeft = CasperDismissHelper.calculateSnapX(x = 100, width = 200, screenWidth = screenW, edgeMarginPx = edgeMargin)
        assertEquals(30, snapLargeLeft)
        val snapLargeRight = CasperDismissHelper.calculateSnapX(x = 800, width = 200, screenWidth = screenW, edgeMarginPx = edgeMargin)
        assertEquals(850, snapLargeRight)
    }

    @Test
    fun clampY_keepsCasperWithinBounds() {
        val screenH = 2400
        val height = 150
        val topMargin = 80
        val bottomMargin = 120

        // Clamped at top
        val topClamped = CasperDismissHelper.clampY(
            y = 10,
            height = height,
            screenHeight = screenH,
            topMarginPx = topMargin,
            bottomMarginPx = bottomMargin
        )
        assertEquals(80, topClamped)

        // Clamped at bottom (2400 - 150 - 120 = 2130)
        val bottomClamped = CasperDismissHelper.clampY(
            y = 2300,
            height = height,
            screenHeight = screenH,
            topMarginPx = topMargin,
            bottomMarginPx = bottomMargin
        )
        assertEquals(2130, bottomClamped)

        // Valid mid position
        val midClamped = CasperDismissHelper.clampY(
            y = 1000,
            height = height,
            screenHeight = screenH,
            topMarginPx = topMargin,
            bottomMarginPx = bottomMargin
        )
        assertEquals(1000, midClamped)
    }

    @Test
    fun securityHelper_neverExposesLockedNotes() {
        // App Lock enabled protects everything
        assertTrue(
            CasperSecurityHelper.isNoteProtected(
                noteId = 42L,
                lockedKeys = emptySet(),
                isAppLockEnabled = true
            )
        )

        // Category lock protects all sticky notes
        assertTrue(
            CasperSecurityHelper.isNoteProtected(
                noteId = 42L,
                lockedKeys = setOf("category-SaveSomething"),
                isAppLockEnabled = false
            )
        )

        // Individual note lock protects only that note
        assertTrue(
            CasperSecurityHelper.isNoteProtected(
                noteId = 42L,
                lockedKeys = setOf("memory-42"),
                isAppLockEnabled = false
            )
        )

        // Unlocked note is not protected
        assertFalse(
            CasperSecurityHelper.isNoteProtected(
                noteId = 99L,
                lockedKeys = setOf("memory-42"),
                isAppLockEnabled = false
            )
        )

        val note1 = MemoryEntity(id = 1L, title = "Note 1", note = "Body 1", createdAt = 1000L, updatedAt = 1000L)
        val note2 = MemoryEntity(id = 2L, title = "Note 2", note = "Body 2", createdAt = 1000L, updatedAt = 1000L)
        val notes = listOf(note1, note2)

        val filtered = CasperSecurityHelper.filterUnlockedNotes(
            notes = notes,
            lockedKeys = setOf("memory-2"),
            isAppLockEnabled = false
        )
        assertEquals(listOf(note1), filtered)

        val emptyOnCategoryLock = CasperSecurityHelper.filterUnlockedNotes(
            notes = notes,
            lockedKeys = setOf("category-SaveSomething"),
            isAppLockEnabled = false
        )
        assertTrue(emptyOnCategoryLock.isEmpty())

        val emptyOnAppLock = CasperSecurityHelper.filterUnlockedNotes(
            notes = notes,
            lockedKeys = emptySet(),
            isAppLockEnabled = true
        )
        assertTrue(emptyOnAppLock.isEmpty())
    }

    @Test
    fun cropBounds_calculatesCorrectCoordinatesAndScaling() {
        val bitmapW = 1080
        val bitmapH = 2400
        val screenW = 1080f
        val screenH = 2400f

        val bounds = CasperCropHelper.calculateCropBounds(
            bitmapWidth = bitmapW,
            bitmapHeight = bitmapH,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            selectionLeft = 100f,
            selectionTop = 200f,
            selectionRight = 500f,
            selectionBottom = 800f
        )

        assertEquals(100, bounds.x)
        assertEquals(200, bounds.y)
        assertEquals(400, bounds.width)
        assertEquals(600, bounds.height)
    }

    @Test
    fun cropBounds_scalesAccuratelyWhenScreenDiffersFromBitmap() {
        // Suppose screen coordinates are half the bitmap resolution
        val bitmapW = 1080
        val bitmapH = 2400
        val screenW = 540f
        val screenH = 1200f

        val bounds = CasperCropHelper.calculateCropBounds(
            bitmapWidth = bitmapW,
            bitmapHeight = bitmapH,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            selectionLeft = 50f,
            selectionTop = 100f,
            selectionRight = 250f,
            selectionBottom = 400f
        )

        assertEquals(100, bounds.x)
        assertEquals(200, bounds.y)
        assertEquals(400, bounds.width)
        assertEquals(600, bounds.height)
    }

    @Test
    fun cropBounds_handlesZeroOrInvalidSelectionGracefully() {
        val bitmapW = 1080
        val bitmapH = 2400

        // Zero width
        val bounds = CasperCropHelper.calculateCropBounds(
            bitmapWidth = bitmapW,
            bitmapHeight = bitmapH,
            screenWidthPx = 1080f,
            screenHeightPx = 2400f,
            selectionLeft = 100f,
            selectionTop = 100f,
            selectionRight = 100f,
            selectionBottom = 200f
        )

        assertEquals(0, bounds.x)
        assertEquals(0, bounds.y)
        assertEquals(1080, bounds.width)
        assertEquals(2400, bounds.height)
    }

    @Test
    fun screenshotWatcher_identifiesScreenshotsAccurately() {
        // Standard Android screenshot names
        assertTrue(ScreenshotWatcher.isScreenshotPath("Screenshot_20261019-123456.png", "Pictures/Screenshots/"))
        assertTrue(ScreenshotWatcher.isScreenshotPath("screen_shot_123.jpg", "DCIM/Camera/"))
        assertTrue(ScreenshotWatcher.isScreenshotPath("Screenshot.png", null))
        assertTrue(ScreenshotWatcher.isScreenshotPath("Screencap_1.png", null))
        assertTrue(ScreenshotWatcher.isScreenshotPath("capture_123.png", "DCIM/Screenshots/"))

        // Non-screenshots should be rejected
        assertFalse(ScreenshotWatcher.isScreenshotPath("IMG_20261019_123456.jpg", "DCIM/Camera/"))
        assertFalse(ScreenshotWatcher.isScreenshotPath("download.png", "Download/"))
        assertFalse(ScreenshotWatcher.isScreenshotPath("PXL_20261019.jpg", "DCIM/Camera/"))
        assertFalse(ScreenshotWatcher.isScreenshotPath("wallpaper.jpg", "Pictures/Wallpapers/"))
    }

    @Test
    fun multiCardDeck_cardManagementAndNavigation() {
        val initialCards = mutableListOf(CasperCard(id = 1L, title = "Card 1"))
        assertEquals(1, initialCards.size)

        // Adding a Library card (Custom Card)
        val customLibCard = CasperCard(
            key = "custom:10",
            type = CasperCardType.CUSTOM_LIBRARY,
            title = "Loyalty Cards",
            customCardId = 10L
        )
        initialCards.add(customLibCard)
        assertEquals(2, initialCards.size)
        assertEquals(CasperCardType.CUSTOM_LIBRARY, initialCards[1].type)
        assertEquals("Loyalty Cards", initialCards[1].title)
        assertEquals(10L, initialCards[1].customCardId)

        // Adding a Library Category card
        val categoryLibCard = CasperCard(
            key = "category:Passwords",
            type = CasperCardType.LIBRARY_CATEGORY,
            title = "Passwords",
            category = com.recall.app.ui.theme.RecallCategory.Passwords
        )
        initialCards.add(categoryLibCard)
        assertEquals(3, initialCards.size)
        assertEquals(CasperCardType.LIBRARY_CATEGORY, initialCards[2].type)

        // Delete card at index 0
        initialCards.removeAt(0)
        assertEquals(2, initialCards.size)
        assertEquals("Loyalty Cards", initialCards[0].title)

        // Delete remaining cards restores fallback empty card
        initialCards.clear()
        if (initialCards.isEmpty()) {
            initialCards.add(CasperCard())
        }
        assertEquals(1, initialCards.size)
        assertEquals(null, initialCards[0].id)
    }

    @Test
    fun stickyCardText_splitsTitleAndBodyCorrectly() {
        val singleLine = "Grocery list"
        val (title1, body1) = com.recall.app.ui.screens.splitStickyText(singleLine)
        assertEquals("Grocery list", title1)
        assertEquals(null, body1)

        val multiLine = "Meeting Notes\n1. Review goals\n2. Discuss design"
        val (title2, body2) = com.recall.app.ui.screens.splitStickyText(multiLine)
        assertEquals("Meeting Notes", title2)
        assertEquals("1. Review goals\n2. Discuss design", body2)
    }

    @Test
    fun deckKeys_areKeptBetweenOneAndFourCards() {
        // Empty deck falls back to a single sticky note (minimum 1 card)
        assertEquals(listOf(CasperPreferences.STICKY_KEY), CasperPreferences.normalizeDeckKeys(emptyList()))

        // More than 4 picks are capped at 4, order preserved, and legacy keys migrate to active ones
        val many = listOf(
            "category:Receipts",
            "category:Passwords",
            "category:Files",
            "category:Warranties",
            CasperPreferences.YOUR_CARDS_KEY,
        )
        assertEquals(
            listOf(
                "category:Receipts",
                "category:Passwords",
                CasperPreferences.DOCUMENTS_KEY,
                CasperPreferences.COMMITMENTS_KEY,
            ),
            CasperPreferences.normalizeDeckKeys(many),
        )
    }

    @Test
    fun deckKeys_collapseOldStickyNotesAndDuplicates() {
        val old = listOf("sticky:12", "category:Vault", "sticky:15", CasperPreferences.SHARED_VAULT_KEY, "sticky:new")
        assertEquals(
            listOf(CasperPreferences.STICKY_KEY, CasperPreferences.DOCUMENTS_KEY),
            CasperPreferences.normalizeDeckKeys(old),
        )
    }

    @Test
    fun edgeTab_hasFixedSize() {
        assertEquals(16, CasperPreferences.ARROW_WIDTH_DP)
        assertEquals(72, CasperPreferences.ARROW_HEIGHT_DP)
    }
}
