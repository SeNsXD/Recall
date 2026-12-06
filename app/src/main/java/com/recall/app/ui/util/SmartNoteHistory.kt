package com.recall.app.ui.util

/**
 * Undo and redo for the body of a Smart Note.
 *
 * It keeps whole-note snapshots (the note's text, which also holds its pictures, tables and checklist ticks), so
 * one step can undo typing, a checklist tap, a removed picture or table, or a restored version.
 *
 * Typing is grouped: letters typed (or deleted) one after another with no pause go back as one step, so Undo
 * does not take away one letter at a time. Anything bigger than a letter or two is a step of its own.
 * Nothing here is saved: the history lives only while the note is open.
 */
class SmartNoteHistory(
    initial: String = "",
    private val maxSteps: Int = 100,
    private val typingGapMs: Long = 1000L,
) {
    private val undoStack = ArrayList<String>()
    private val redoStack = ArrayList<String>()
    private var current = initial
    private var lastChangeAt = 0L
    private var lastWasTyping = false

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Call whenever the note text may have changed. Does nothing when it is the same as the last text seen. */
    fun record(text: String, now: Long) {
        if (text == current) return
        val typing = isTypingEdit(current, text)
        val joinsLastStep = typing && lastWasTyping && undoStack.isNotEmpty() && now - lastChangeAt <= typingGapMs
        if (!joinsLastStep) {
            undoStack.add(current)
            if (undoStack.size > maxSteps) undoStack.removeAt(0)
        }
        redoStack.clear()
        current = text
        lastChangeAt = now
        lastWasTyping = typing
    }

    /** The text one step back, or null if there is nothing to undo. The caller shows it, then calls [rebase]. */
    fun undo(): String? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeAt(undoStack.lastIndex)
        redoStack.add(current)
        if (redoStack.size > maxSteps) redoStack.removeAt(0)
        current = previous
        lastWasTyping = false
        return previous
    }

    /** The text one step forward, or null if there is nothing to redo. The caller shows it, then calls [rebase]. */
    fun redo(): String? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeAt(redoStack.lastIndex)
        undoStack.add(current)
        if (undoStack.size > maxSteps) undoStack.removeAt(0)
        current = next
        lastWasTyping = false
        return next
    }

    /** After an undo or redo was shown: the editor may write the text back slightly tidied, so remember that exact text. */
    fun rebase(text: String) {
        current = text
        lastWasTyping = false
    }

    /** Forget everything and start from [text] (the note was just opened). */
    fun reset(text: String) {
        undoStack.clear()
        redoStack.clear()
        current = text
        lastWasTyping = false
    }

    /** Where two versions of a text differ: [start] is the first changed character, [oldEnd] and [newEnd] where it stops. */
    data class ChangedRegion(val start: Int, val oldEnd: Int, val newEnd: Int)

    companion object {
        fun changedRegion(old: String, new: String): ChangedRegion {
            val shortest = minOf(old.length, new.length)
            var prefix = 0
            while (prefix < shortest && old[prefix] == new[prefix]) prefix++
            var suffix = 0
            while (suffix < shortest - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
            return ChangedRegion(prefix, old.length - suffix, new.length - suffix)
        }

        /** A letter or two typed or deleted. A tick in a checklist (same length) or a pasted block is not typing. */
        internal fun isTypingEdit(old: String, new: String): Boolean {
            val region = changedRegion(old, new)
            val removed = region.oldEnd - region.start
            val inserted = region.newEnd - region.start
            return removed <= 2 && inserted <= 2 && removed != inserted
        }
    }
}
