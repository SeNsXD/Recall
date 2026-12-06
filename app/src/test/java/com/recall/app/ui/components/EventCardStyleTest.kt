package com.recall.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventCardStyleTest {
    private fun palette(seed: Int) = Math.floorMod(seed, EventRandomPalettes.size)

    @Test
    fun neighbouringCardsNeverShareAColour() {
        val keys = listOf("thing-1", "thing-2", "thing-3", "reminder-8", "reminder-9", "festival-Birthday-2026-10-25-Riya")
        val seeds = eventStyleSeeds(keys)
        for (i in 1 until seeds.size) assertNotEquals(palette(seeds[i - 1]), palette(seeds[i]))
        assertNotEquals(palette(seeds.first()), palette(seeds.last()))
    }

    @Test
    fun aCardKeepsItsLookBetweenRuns() {
        assertEquals(eventStyleSeeds(listOf("thing-1", "thing-2")), eventStyleSeeds(listOf("thing-1", "thing-2")))
    }

    @Test
    fun manyDifferentItemsUseManyColours() {
        val colours = (1..60).map { palette(mixSeed(it, 3)) }.toSet()
        assertTrue(colours.size >= 8)
    }
}
