package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCardStatePolicyTest {

    @Test
    fun pinLimitIsRemovedSoAllHomeCardsCanBePinnedWithoutRestriction() {
        assertEquals(LibraryCardStateRepository.MAX_PINNED_KEYS, LibraryCardStateRepository.MAX_PINNED)
        val twelveCards = (1..12).map { "category-custom-$it" } +
            listOf("category-TemporaryClick", "category-StickyNotes")
        val normalized = LibraryCardStateRepository.normalizePinnedKeys(twelveCards, navKey = null)

        assertEquals(14, normalized.size)
        assertTrue("category-TemporaryClick" in normalized)
        assertTrue("category-StickyNotes" in normalized)
        assertTrue("category-custom-12" in normalized)
    }

    @Test
    fun excludesDefunctAndNavigationCardWhileRetainingTemporaryClickAndStickyNotes() {
        val navKey = "category-Reminders"
        val keys = listOf(
            "category-TemporaryClick",
            "category-StickyNotes",
            "category-Things", // defunct
            "category-Passwords",
            "category-Receipts",
            "category-Warranties",
            "category-Subscriptions",
            "category-Files",
            "category-Screenshots",
            SmartNotesRepository.CARD_KEY,
            SharedVaultRepository.CARD_KEY,
            "category-custom-1",
            "category-custom-2",
            navKey,
        )

        assertTrue(LibraryCardStateRepository.isVisibleHomeCategoryPin("category-TemporaryClick", navKey))
        assertTrue(LibraryCardStateRepository.isVisibleHomeCategoryPin("category-StickyNotes", navKey))
        assertFalse(LibraryCardStateRepository.isVisibleHomeCategoryPin("category-Things", navKey))
        assertFalse(LibraryCardStateRepository.isVisibleHomeCategoryPin(SmartNotesRepository.CARD_KEY, navKey))
        assertFalse(LibraryCardStateRepository.isVisibleHomeCategoryPin(navKey, navKey))

        val normalized = LibraryCardStateRepository.normalizePinnedKeys(keys, navKey)
        assertFalse("category-Things" in normalized)
        assertFalse(SmartNotesRepository.CARD_KEY in normalized)
        assertFalse(navKey in normalized)
        assertTrue("category-TemporaryClick" in normalized)
        assertTrue("category-StickyNotes" in normalized)
        assertTrue("category-custom-2" in normalized)
        assertEquals(11, LibraryCardStateRepository.countVisibleHomeCategoryPins(normalized, navKey))
    }

    @Test
    fun preservesNonCategoryPinsAlongsideAllCategoryPins() {
        val keys = (1..12).map { "category-custom-$it" } + listOf("file-42", "folder-7")
        val normalized = LibraryCardStateRepository.normalizePinnedKeys(keys, navKey = null)

        assertEquals(14, normalized.size)
        assertTrue("file-42" in normalized)
        assertTrue("folder-7" in normalized)
    }
}
