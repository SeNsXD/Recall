package com.recall.app.ui.util

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickyListFormatterTest {

    @Test
    fun bulletList_emptyText_addsBullet() {
        val input = TextFieldValue("", TextRange.Zero)
        val result = StickyListFormatter.toggleBulletList(input)
        assertEquals("• ", result.text)
        assertEquals(2, result.selection.min)
    }

    @Test
    fun bulletList_italicAndBold_notDetectedAsBullet() {
        org.junit.Assert.assertFalse(StickyListFormatter.isBulletLine("*Italic text*"))
        org.junit.Assert.assertFalse(StickyListFormatter.isBulletLine("**Bold text**"))
        assertTrue(StickyListFormatter.isBulletLine("• Real bullet"))
        assertTrue(StickyListFormatter.isBulletLine("* Real bullet with space"))
        assertTrue(StickyListFormatter.isBulletLine("- Real bullet with space"))
    }

    @Test
    fun bulletList_singleLineNoSelection_togglesOnAndOff() {
        // Toggle ON
        val input = TextFieldValue("Buy milk", TextRange(4))
        val turnedOn = StickyListFormatter.toggleBulletList(input)
        assertEquals("• Buy milk", turnedOn.text)
        assertEquals(6, turnedOn.selection.min)

        // Toggle OFF
        val turnedOff = StickyListFormatter.toggleBulletList(turnedOn)
        assertEquals("Buy milk", turnedOff.text)
        assertEquals(4, turnedOff.selection.min)
    }

    @Test
    fun bulletList_multiLineSelection_appliesToAllLinesInPlace() {
        val text = "Apple\nBanana\nCherry"
        // Select from inside "Apple" to inside "Banana"
        val input = TextFieldValue(text, TextRange(2, 8))
        val result = StickyListFormatter.toggleBulletList(input)

        assertEquals("• Apple\n• Banana\nCherry", result.text)
        // Check that selection is preserved over the text
        assertTrue(result.selection.min >= 0 && result.selection.max > result.selection.min)
    }

    @Test
    fun bulletList_multiLineAllBulleted_togglesOff() {
        val text = "• Apple\n• Banana"
        val input = TextFieldValue(text, TextRange(0, text.length))
        val result = StickyListFormatter.toggleBulletList(input)

        assertEquals("Apple\nBanana", result.text)
    }

    @Test
    fun bulletList_mixedLines_togglesOnForAll() {
        val text = "• Apple\nBanana"
        val input = TextFieldValue(text, TextRange(0, text.length))
        val result = StickyListFormatter.toggleBulletList(input)

        assertEquals("• Apple\n• Banana", result.text)
    }

    @Test
    fun numberedList_emptyText_addsFirstNumber() {
        val input = TextFieldValue("", TextRange.Zero)
        val result = StickyListFormatter.toggleNumberedList(input)
        assertEquals("1. ", result.text)
        assertEquals(3, result.selection.min)
    }

    @Test
    fun numberedList_singleLineNoSelection_togglesOnAndOff() {
        val input = TextFieldValue("Do chores", TextRange(3))
        val turnedOn = StickyListFormatter.toggleNumberedList(input)
        assertEquals("1. Do chores", turnedOn.text)

        val turnedOff = StickyListFormatter.toggleNumberedList(turnedOn)
        assertEquals("Do chores", turnedOff.text)
    }

    @Test
    fun numberedList_multiLineSelection_numbersSequentially() {
        val text = "First\nSecond\nThird"
        val input = TextFieldValue(text, TextRange(0, text.length))
        val result = StickyListFormatter.toggleNumberedList(input)

        assertEquals("1. First\n2. Second\n3. Third", result.text)
    }

    @Test
    fun numberedList_allNumbered_togglesOff() {
        val text = "1. First\n2. Second"
        val input = TextFieldValue(text, TextRange(0, text.length))
        val result = StickyListFormatter.toggleNumberedList(input)

        assertEquals("First\nSecond", result.text)
    }

    @Test
    fun handleEnter_insideBulletItem_continuesBulletList() {
        val text = "• Grocery list"
        // Cursor at the end of the line
        val input = TextFieldValue(text, TextRange(text.length))
        val result = StickyListFormatter.handleEnter(input)

        assertNotNull(result)
        assertEquals("• Grocery list\n• ", result!!.text)
        assertEquals(result.text.length, result.selection.min)
    }

    @Test
    fun handleEnter_onEmptyBulletItem_endsList() {
        val text = "• First\n• "
        // Cursor at the empty bullet line
        val input = TextFieldValue(text, TextRange(text.length))
        val result = StickyListFormatter.handleEnter(input)

        assertNotNull(result)
        assertEquals("• First\n", result!!.text)
    }

    @Test
    fun handleEnter_insideNumberedItem_continuesNumberedListAndRenumbers() {
        val text = "1. First\n2. Third"
        // Cursor at end of "1. First"
        val input = TextFieldValue(text, TextRange(8))
        val result = StickyListFormatter.handleEnter(input)

        assertNotNull(result)
        assertEquals("1. First\n2. \n3. Third", result!!.text)
    }

    @Test
    fun handleEnter_onEmptyNumberedItem_endsList() {
        val text = "1. First\n2. "
        // Cursor at the empty numbered line
        val input = TextFieldValue(text, TextRange(text.length))
        val result = StickyListFormatter.handleEnter(input)

        assertNotNull(result)
        assertEquals("1. First\n", result!!.text)
    }

    @Test
    fun handleEnter_notInList_returnsNull() {
        val input = TextFieldValue("Normal text", TextRange(6))
        val result = StickyListFormatter.handleEnter(input)
        assertNull(result)
    }

    @Test
    fun renumberNumberedLists_fixesBrokenSequence() {
        val text = "1. First\n5. Second\n9. Third\n\nOther text\n4. Another"
        val renumbered = StickyListFormatter.renumberNumberedLists(text)
        assertEquals("1. First\n2. Second\n3. Third\n\nOther text\n1. Another", renumbered)
    }

    @Test
    fun checklist_emptyText_addsUncheckedBox() {
        val input = TextFieldValue("", TextRange.Zero)
        val result = StickyListFormatter.toggleChecklist(input)
        assertEquals("[ ] ", result.text)
        assertEquals(4, result.selection.min)
    }

    @Test
    fun checklist_singleLineNoSelection_togglesOnAndOff() {
        val input = TextFieldValue("Buy groceries", TextRange(4))
        val turnedOn = StickyListFormatter.toggleChecklist(input)
        assertEquals("[ ] Buy groceries", turnedOn.text)

        val turnedOff = StickyListFormatter.toggleChecklist(turnedOn)
        assertEquals("Buy groceries", turnedOff.text)
    }

    @Test
    fun checklist_multiLineSelection_appliesChecklistToAll() {
        val text = "Task 1\nTask 2\nTask 3"
        val input = TextFieldValue(text, TextRange(0, text.length))
        val result = StickyListFormatter.toggleChecklist(input)
        assertEquals("[ ] Task 1\n[ ] Task 2\n[ ] Task 3", result.text)
    }

    @Test
    fun checklist_toggleCheckboxState_flipsBetweenCheckedAndUnchecked() {
        val text = "[ ] Do laundry\n[ ] Wash dishes"
        val input = TextFieldValue(text, TextRange.Zero)

        // Toggle first line
        val checkedFirst = StickyListFormatter.toggleCheckboxAtLine(input, 0)
        assertEquals("[x] Do laundry\n[ ] Wash dishes", checkedFirst.text)

        // Toggle second line
        val checkedBoth = StickyListFormatter.toggleCheckboxAtLine(checkedFirst, 1)
        assertEquals("[x] Do laundry\n[x] Wash dishes", checkedBoth.text)

        // Toggle first line back
        val uncheckedFirst = StickyListFormatter.toggleCheckboxAtLine(checkedBoth, 0)
        assertEquals("[ ] Do laundry\n[x] Wash dishes", uncheckedFirst.text)
    }

    @Test
    fun handleEnter_insideChecklistItem_continuesChecklist() {
        val text = "[ ] First task"
        val input = TextFieldValue(text, TextRange(text.length))
        val result = StickyListFormatter.handleEnter(input)

        assertNotNull(result)
        assertEquals("[ ] First task\n[ ] ", result!!.text)
        assertEquals(result.text.length, result.selection.min)
    }

    @Test
    fun handleEnter_onEmptyChecklistItem_endsList() {
        val text = "[ ] First task\n[ ] "
        val input = TextFieldValue(text, TextRange(text.length))
        val result = StickyListFormatter.handleEnter(input)

        assertNotNull(result)
        assertEquals("[ ] First task\n", result!!.text)
    }

    @Test
    fun parseChecklistProgress_calculatesCorrectly() {
        val text = """
            My Note Title
            [ ] Item 1
            [x] Item 2
            [x] Item 3
            Some other text
            • Bullet item
            [ ] Item 4
            [ ] Item 5
        """.trimIndent()

        val progress = StickyListFormatter.parseChecklistProgress(text)
        assertTrue(progress.hasChecklist)
        assertEquals(2, progress.completed)
        assertEquals(5, progress.total)
        assertEquals("2/5 done", progress.displayText())
        assertEquals(false, progress.isAllDone)

        val allDoneText = """
            [x] Only 1
            [x] Only 2
        """.trimIndent()
        val allDoneProgress = StickyListFormatter.parseChecklistProgress(allDoneText)
        assertTrue(allDoneProgress.isAllDone)
        assertEquals("2/2 done", allDoneProgress.displayText())

        val emptyText = "Just regular text with no boxes"
        val noProgress = StickyListFormatter.parseChecklistProgress(emptyText)
        assertEquals(false, noProgress.hasChecklist)
        assertEquals(0, noProgress.total)
        assertEquals(0, noProgress.completed)
    }
}

