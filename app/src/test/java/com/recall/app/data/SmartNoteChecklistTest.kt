package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SmartNoteChecklistTest {
    private val note = "Shopping\n- [ ] milk\n- [x] eggs\n  - [ ] free range\n- [ ] bread\n\nNotes here\n- [x] call mom\n- [ ] pay rent"

    @Test fun listsAreSplitByTextBetweenThem() {
        val runs = SmartNoteMarkdownUtils.checklistRuns(note)
        assertEquals(2, runs.size)
        // "free range" is indented under "eggs", so it travels with it
        assertEquals(listOf("milk", "eggs", "bread"), runs[0].map { it.label })
        assertEquals(1, runs[0][1].subItems)
        assertEquals(listOf("call mom", "pay rent"), runs[1].map { it.label })
    }

    @Test fun finishedItemsMoveToTheBottomOfEachList() {
        val expected = "Shopping\n- [ ] milk\n- [ ] bread\n- [x] eggs\n  - [ ] free range\n\nNotes here\n- [ ] pay rent\n- [x] call mom"
        assertEquals(expected, SmartNoteMarkdownUtils.moveFinishedToBottom(note))
    }

    @Test fun draggedOrderIsWrittenBackAndNothingElseChanges() {
        val runs = SmartNoteMarkdownUtils.checklistRuns(note)
        val out = SmartNoteMarkdownUtils.replaceChecklistRuns(note, listOf(runs[0].reversed(), runs[1]))
        assertEquals(listOf("bread", "eggs", "milk"), SmartNoteMarkdownUtils.checklistRuns(out)[0].map { it.label })
        assertEquals("Shopping\n- [ ] bread\n- [x] eggs\n  - [ ] free range\n- [ ] milk\n\nNotes here\n- [x] call mom\n- [ ] pay rent", out)
    }

    @Test fun listsThatDoNotMatchLeaveTheNoteAlone() {
        val runs = SmartNoteMarkdownUtils.checklistRuns(note)
        assertEquals(note, SmartNoteMarkdownUtils.replaceChecklistRuns(note, listOf(runs[0])))
    }
}
