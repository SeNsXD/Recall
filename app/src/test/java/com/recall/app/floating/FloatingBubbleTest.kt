package com.recall.app.floating

import com.recall.app.data.local.MemoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingBubbleTest {

    @Test
    fun cornerDismiss_detectsAllFourCorners() {
        val screenW = 1080
        val screenH = 2400
        val bubbleSize = 150
        val cornerZone = 300

        // Top-Left corner
        assertTrue(
            FloatingBubbleDismissHelper.isPositionInCorner(
                x = 20, y = 20,
                bubbleWidth = bubbleSize, bubbleHeight = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Top-Right corner
        assertTrue(
            FloatingBubbleDismissHelper.isPositionInCorner(
                x = 900, y = 20,
                bubbleWidth = bubbleSize, bubbleHeight = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Bottom-Left corner
        assertTrue(
            FloatingBubbleDismissHelper.isPositionInCorner(
                x = 20, y = 2200,
                bubbleWidth = bubbleSize, bubbleHeight = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Bottom-Right corner
        assertTrue(
            FloatingBubbleDismissHelper.isPositionInCorner(
                x = 900, y = 2200,
                bubbleWidth = bubbleSize, bubbleHeight = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Center of screen (NOT in corner)
        assertFalse(
            FloatingBubbleDismissHelper.isPositionInCorner(
                x = 450, y = 1000,
                bubbleWidth = bubbleSize, bubbleHeight = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Middle of left edge (NOT in corner)
        assertFalse(
            FloatingBubbleDismissHelper.isPositionInCorner(
                x = 10, y = 1200,
                bubbleWidth = bubbleSize, bubbleHeight = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )

        // Middle of top edge (NOT in corner)
        assertFalse(
            FloatingBubbleDismissHelper.isPositionInCorner(
                x = 500, y = 10,
                bubbleWidth = bubbleSize, bubbleHeight = bubbleSize,
                screenWidth = screenW, screenHeight = screenH,
                cornerZonePx = cornerZone
            )
        )
    }

    @Test
    fun edgeSnapping_snapsToNearestEdge() {
        val screenW = 1080
        val bubbleW = 150
        val edgeMargin = 30

        // Bubble on the left side of screen center
        val snapLeft = FloatingBubbleDismissHelper.calculateSnapX(
            x = 200,
            bubbleWidth = bubbleW,
            screenWidth = screenW,
            edgeMarginPx = edgeMargin
        )
        assertEquals(30, snapLeft)

        // Bubble on the right side of screen center
        val snapRight = FloatingBubbleDismissHelper.calculateSnapX(
            x = 800,
            bubbleWidth = bubbleW,
            screenWidth = screenW,
            edgeMarginPx = edgeMargin
        )
        // 1080 - 150 - 30 = 900
        assertEquals(900, snapRight)
    }

    @Test
    fun clampY_keepsBubbleWithinBounds() {
        val screenH = 2400
        val bubbleH = 150
        val topMargin = 80
        val bottomMargin = 120

        // Clamped at top
        val topClamped = FloatingBubbleDismissHelper.clampY(
            y = 10,
            bubbleHeight = bubbleH,
            screenHeight = screenH,
            topMarginPx = topMargin,
            bottomMarginPx = bottomMargin
        )
        assertEquals(80, topClamped)

        // Clamped at bottom (2400 - 150 - 120 = 2130)
        val bottomClamped = FloatingBubbleDismissHelper.clampY(
            y = 2300,
            bubbleHeight = bubbleH,
            screenHeight = screenH,
            topMarginPx = topMargin,
            bottomMarginPx = bottomMargin
        )
        assertEquals(2130, bottomClamped)

        // Valid mid position unmodified
        val midClamped = FloatingBubbleDismissHelper.clampY(
            y = 1000,
            bubbleHeight = bubbleH,
            screenHeight = screenH,
            topMarginPx = topMargin,
            bottomMarginPx = bottomMargin
        )
        assertEquals(1000, midClamped)
    }

    @Test
    fun securityHelper_neverExposesLockedNotes() {
        // 1. App Lock enabled protects everything
        assertTrue(
            FloatingBubbleSecurityHelper.isNoteProtected(
                noteId = 42L,
                lockedKeys = emptySet(),
                isAppLockEnabled = true
            )
        )

        // 2. Category lock protects all sticky notes
        assertTrue(
            FloatingBubbleSecurityHelper.isNoteProtected(
                noteId = 42L,
                lockedKeys = setOf("category-SaveSomething"),
                isAppLockEnabled = false
            )
        )

        // 3. Individual note lock protects only that note
        assertTrue(
            FloatingBubbleSecurityHelper.isNoteProtected(
                noteId = 42L,
                lockedKeys = setOf("memory-42"),
                isAppLockEnabled = false
            )
        )

        // Other unlocked note is not protected
        assertFalse(
            FloatingBubbleSecurityHelper.isNoteProtected(
                noteId = 99L,
                lockedKeys = setOf("memory-42"),
                isAppLockEnabled = false
            )
        )

        // 4. Filtering a list of notes
        val note1 = MemoryEntity(id = 1L, title = "Note 1", note = "Body 1", createdAt = 1000L, updatedAt = 1000L)
        val note2 = MemoryEntity(id = 2L, title = "Note 2", note = "Body 2", createdAt = 1000L, updatedAt = 1000L)
        val note3 = MemoryEntity(id = 3L, title = "Note 3", note = "Body 3", createdAt = 1000L, updatedAt = 1000L)
        val notes = listOf(note1, note2, note3)

        val filtered = FloatingBubbleSecurityHelper.filterUnlockedNotes(
            notes = notes,
            lockedKeys = setOf("memory-2"),
            isAppLockEnabled = false
        )
        assertEquals(listOf(note1, note3), filtered)

        // When category is locked, all notes are hidden
        val emptyOnCategoryLock = FloatingBubbleSecurityHelper.filterUnlockedNotes(
            notes = notes,
            lockedKeys = setOf("category-SaveSomething"),
            isAppLockEnabled = false
        )
        assertTrue(emptyOnCategoryLock.isEmpty())

        // When app lock is enabled, all notes are hidden
        val emptyOnAppLock = FloatingBubbleSecurityHelper.filterUnlockedNotes(
            notes = notes,
            lockedKeys = emptySet(),
            isAppLockEnabled = true
        )
        assertTrue(emptyOnAppLock.isEmpty())
    }
}
