package com.recall.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartNoteHistoryTest {

    @Test
    fun typingWithoutAPauseIsOneStep() {
        val h = SmartNoteHistory("")
        h.record("h", 0); h.record("he", 100); h.record("hel", 200); h.record("hell", 300); h.record("hello", 400)
        assertEquals("", h.undo())
        assertFalse(h.canUndo)
    }

    @Test
    fun aPauseStartsANewStep() {
        val h = SmartNoteHistory("")
        h.record("a", 0); h.record("ab", 100)
        h.record("abc", 5000)
        assertEquals("ab", h.undo())
        assertEquals("", h.undo())
    }

    @Test
    fun checklistTapIsItsOwnStepEvenRightAfterTyping() {
        val h = SmartNoteHistory("- [ ] milk")
        h.record("- [ ] milk\n", 0)
        h.record("- [x] milk\n", 200)
        assertEquals("- [ ] milk\n", h.undo())
    }

    @Test
    fun removedPictureComesBack() {
        val withPicture = "hello\n![image](sn-img:a.jpg)\nworld"
        val h = SmartNoteHistory(withPicture)
        h.record("hello\nworld", 0)
        assertEquals(withPicture, h.undo())
        assertEquals("hello\nworld", h.redo())
    }

    @Test
    fun aNewEditClearsRedo() {
        val h = SmartNoteHistory("one")
        h.record("one two three", 0)
        assertEquals("one", h.undo())
        assertTrue(h.canRedo)
        h.record("one four five", 10_000)
        assertFalse(h.canRedo)
        assertNull(h.redo())
    }

    @Test
    fun typingAfterUndoDoesNotJoinTheOldStep() {
        val h = SmartNoteHistory("")
        h.record("a", 0)
        h.record("ab", 100)
        assertEquals("", h.undo())
        h.record("x", 200)
        assertEquals("", h.undo())
    }

    @Test
    fun sameTextIsIgnoredAndResetClears() {
        val h = SmartNoteHistory("abc")
        h.record("abc", 0)
        assertFalse(h.canUndo)
        h.record("abcdef", 10)
        assertTrue(h.canUndo)
        h.reset("loaded")
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)
    }

    @Test
    fun historyIsCapped() {
        val h = SmartNoteHistory("", maxSteps = 3)
        listOf("aaaa", "bbbbbbbb", "cccccccccccc", "dddddddddddddddd", "eeeeeeeeeeeeeeeeeeee").forEachIndexed { i, t -> h.record(t, i * 10_000L) }
        var steps = 0
        while (h.undo() != null) steps++
        assertEquals(3, steps)
    }

    @Test
    fun changedRegionPointsAtTheEdit() {
        val region = SmartNoteHistory.changedRegion("hello world", "hello brave world")
        assertEquals(6, region.start)
        assertEquals(6, region.oldEnd)
        assertEquals(12, region.newEnd)
    }
}
