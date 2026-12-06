package com.recall.app.ui

import com.recall.app.data.HomeCardPreferences
import com.recall.app.floating.CasperPreferences
import com.recall.app.ui.components.formatStampCaption
import com.recall.app.ui.components.stampAspectRatioFor
import com.recall.app.ui.components.stampPaperToneFor
import com.recall.app.ui.components.stampTiltDegrees
import com.recall.app.widget.QuickAction
import com.recall.app.widget.QuickActionsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RecallUpdatesTest {

    @Test
    fun homeSectionDragReorder_movesItemsAndComputesSwapTargetSafely() {
        val defaults = HomeCardPreferences.DEFAULT_SECTION_ORDER
        val moved = HomeCardPreferences.reorderSectionKeys(defaults, fromIndex = 0, toIndex = 3)
        assertEquals(defaults[0], moved[3])
        assertEquals(defaults[1], moved[0])
        assertEquals(defaults.size, moved.size)

        // Bounds: 3 cards of height 100 separated by 12px spacing
        val bounds = listOf(0 to 100, 112 to 212, 224 to 324)
        // Center at 165 crosses midpoint of index 1 (162) -> swap down to 1
        assertEquals(1, HomeCardPreferences.computeDragSwapTarget(0, 165f, bounds))
        // Center at 40 crosses midpoint of index 0 (50) -> swap up to 0
        assertEquals(0, HomeCardPreferences.computeDragSwapTarget(1, 40f, bounds))
        // Center stays inside own slot -> no swap
        assertEquals(1, HomeCardPreferences.computeDragSwapTarget(1, 162f, bounds))

        // Off-screen null bounds must never trigger spurious swaps
        val partialBounds = listOf(null, 112 to 212, null)
        assertEquals(1, HomeCardPreferences.computeDragSwapTarget(1, -500f, partialBounds))
        assertEquals(1, HomeCardPreferences.computeDragSwapTarget(1, 5000f, partialBounds))
    }

    @Test
    fun quickActionsConfig_stripsDeadOptionsAndMigratesLegacyKeys() {
        val legacyWithDead = listOf(
            "echo",
            "sharedvault",
            "where",
            "warranties",
            "subscriptions",
            "snaptext",
            "temp",
            "screenshot",
            "screenrecord",
            "sticky",
        )
        val normalized = QuickActionsConfig.normalizeSelectedKeys(legacyWithDead)
        assertEquals(
            listOf(
                QuickAction.Files,
                QuickAction.Commitments,
                QuickAction.Captures,
                QuickAction.Sticky,
            ),
            normalized,
        )

        // All-dead saved list gracefully restores default live actions
        val allDead = QuickActionsConfig.normalizeSelectedKeys(listOf("echo", "where", "unknown"))
        assertEquals(QuickActionsConfig.DEFAULT, allDead)

        // Too-short saved list pads cleanly to MIN_COUNT without duplicates
        val shortList = QuickActionsConfig.normalizeSelectedKeys(listOf("passwords", "echo"))
        assertEquals(QuickActionsConfig.MIN_COUNT, shortList.size)
        assertEquals(QuickAction.Passwords, shortList.first())
        assertEquals(shortList.distinct().size, shortList.size)
    }

    @Test
    fun casperDeckKeys_dropsDeadOptionsAndKeepsLiveAndCustomCards() {
        val mixed = listOf(
            "echo",
            "smart_notes",
            "category:Things",
            "screenshot",
            "screen_record",
            "category:Receipts",
            "category:Warranties",
            "category:Screenshots",
            "custom:42",
        )
        val cleaned = CasperPreferences.normalizeDeckKeys(mixed)
        assertEquals(
            listOf(
                "category:Receipts",
                CasperPreferences.COMMITMENTS_KEY,
                CasperPreferences.CAPTURES_KEY,
                "custom:42",
            ),
            cleaned,
        )
        assertFalse("echo" in cleaned)
        assertFalse("category:Things" in cleaned)

        // All dead options fall back cleanly to Sticky Note
        assertEquals(
            listOf(CasperPreferences.STICKY_KEY),
            CasperPreferences.normalizeDeckKeys(listOf("echo", "smart_notes", "category:Things")),
        )
    }

    @Test
    fun postageStampHelpers_preserveNaturalAspectClampTiltAndFormatCaptions() {
        // Tall portrait clamped to 0.68f, wide landscape clamped to 1.42f, 4:3 preserved
        assertEquals(0.68f, stampAspectRatioFor(900, 2400), 0.001f)
        assertEquals(1.42f, stampAspectRatioFor(3000, 1000), 0.001f)
        assertEquals(1.333f, stampAspectRatioFor(1200, 900), 0.01f)
        assertEquals(0.88f, stampAspectRatioFor(0, 0), 0.001f)

        // Tilt is subtle (±0.9° to ±1.8°), deterministic, and never flat 0
        for (seed in 1L..20L) {
            val tilt = stampTiltDegrees(seed)
            assertTrue("Expected non-zero subtle tilt for seed $seed, got $tilt", abs(tilt) in 0.8f..1.9f)
            assertEquals(tilt, stampTiltDegrees(seed), 0.0001f)
            // Paper tone is deterministic
            assertEquals(stampPaperToneFor(seed), stampPaperToneFor(seed))
        }

        // Caption strips extensions & camera prefixes and uppercases cleanly
        assertEquals("COFFEE RECEIPT", formatStampCaption("IMG_coffee_receipt.jpg", "TEMP PHOTO"))
        assertEquals("BOARDING PASS", formatStampCaption("Screenshot_boarding-pass.png", "SCREEN SNAP"))
        assertEquals("SCREEN SNAP", formatStampCaption("Screenshot_20261205_143022.png", "SCREEN SNAP"))
        assertEquals("TEMP PHOTO", formatStampCaption("   ", "Temp Photo"))
    }
}
