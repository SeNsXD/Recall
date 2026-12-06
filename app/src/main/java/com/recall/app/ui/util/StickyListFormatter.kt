package com.recall.app.ui.util

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

object StickyListFormatter {

    private val BULLET_REGEX = Regex("""^(?:•\s*|\-(?!\s*\[)\s+|\*(?!\*)\s+)""")
    private val NUMBER_REGEX = Regex("""^(\d+)\.\s*""")
    val CHECKBOX_REGEX = Regex("""^(\-\s*)?\[([ xX])\]\s*""")
    const val CHECKBOX_PREFIX_UNCHECKED = "[ ] "
    const val CHECKBOX_PREFIX_CHECKED = "[x] "

    data class ChecklistProgress(val completed: Int, val total: Int) {
        val hasChecklist: Boolean get() = total > 0
        val isAllDone: Boolean get() = total > 0 && completed == total
        fun displayText(): String = "$completed/$total done"
    }

    fun isBulletLine(line: String): Boolean = BULLET_REGEX.containsMatchIn(line)
    fun isNumberLine(line: String): Boolean = NUMBER_REGEX.containsMatchIn(line)
    fun isChecklistLine(line: String): Boolean = CHECKBOX_REGEX.containsMatchIn(line)

    fun isChecklistChecked(line: String): Boolean {
        val match = CHECKBOX_REGEX.find(line) ?: return false
        val mark = match.groupValues[2]
        return mark.equals("x", ignoreCase = true)
    }

    /**
     * Toggles bullet list formatting on the selected line(s) or the current line.
     * If all selected lines have bullet formatting, it is removed (toggle off).
     * Otherwise, bullet formatting is applied to each selected line (toggle on).
     * Selection is preserved.
     */
    fun toggleBulletList(value: TextFieldValue): TextFieldValue {
        val text = value.text
        if (text.isEmpty()) {
            return TextFieldValue("• ", TextRange(2))
        }

        val lines = text.split('\n')
        val lineOffsets = computeLineOffsets(lines)
        val (startLine, endLine) = getSpannedLineIndices(value.selection, lineOffsets, lines)

        val allBulleted = (startLine..endLine).all { i -> isBulletLine(lines[i]) }

        val newLines = lines.toMutableList()
        val prefixChanges = IntArray(lines.size)

        for (i in startLine..endLine) {
            val line = lines[i]
            if (allBulleted) {
                // Toggle OFF: remove bullet prefix
                val match = BULLET_REGEX.find(line)
                if (match != null) {
                    val stripped = line.substring(match.range.last + 1)
                    newLines[i] = stripped
                    prefixChanges[i] = stripped.length - line.length
                }
            } else {
                // Toggle ON: apply bullet prefix
                val bulletMatch = BULLET_REGEX.find(line)
                val numberMatch = NUMBER_REGEX.find(line)
                val checkboxMatch = CHECKBOX_REGEX.find(line)
                val stripped = when {
                    checkboxMatch != null -> line.substring(checkboxMatch.range.last + 1)
                    bulletMatch != null -> line.substring(bulletMatch.range.last + 1)
                    numberMatch != null -> line.substring(numberMatch.range.last + 1)
                    else -> line
                }
                val formatted = "• $stripped"
                newLines[i] = formatted
                prefixChanges[i] = formatted.length - line.length
            }
        }

        val newText = newLines.joinToString("\n")
        val newSelection = adjustSelection(value.selection, startLine, endLine, prefixChanges, newLines)
        return TextFieldValue(newText, newSelection)
    }

    /**
     * Toggles numbered list formatting on the selected line(s) or the current line.
     * If all selected lines have number formatting, it is removed (toggle off).
     * Otherwise, numbered formatting is applied sequentially (toggle on).
     * Renumbers subsequent contiguous numbered lines. Selection is preserved.
     */
    fun toggleNumberedList(value: TextFieldValue): TextFieldValue {
        val text = value.text
        if (text.isEmpty()) {
            return TextFieldValue("1. ", TextRange(3))
        }

        val lines = text.split('\n')
        val lineOffsets = computeLineOffsets(lines)
        val (startLine, endLine) = getSpannedLineIndices(value.selection, lineOffsets, lines)

        val allNumbered = (startLine..endLine).all { i -> isNumberLine(lines[i]) }

        val newLines = lines.toMutableList()
        val prefixChanges = IntArray(lines.size)

        if (allNumbered) {
            // Toggle OFF: remove numbers from selected lines
            for (i in startLine..endLine) {
                val line = lines[i]
                val match = NUMBER_REGEX.find(line)
                if (match != null) {
                    val stripped = line.substring(match.range.last + 1)
                    newLines[i] = stripped
                    prefixChanges[i] = stripped.length - line.length
                }
            }
        } else {
            // Toggle ON: number sequentially
            var startNum = 1
            if (startLine > 0) {
                val prevMatch = NUMBER_REGEX.find(lines[startLine - 1])
                if (prevMatch != null) {
                    startNum = (prevMatch.groupValues[1].toIntOrNull() ?: 0) + 1
                }
            }

            var currentNum = startNum
            for (i in startLine..endLine) {
                val line = lines[i]
                val bulletMatch = BULLET_REGEX.find(line)
                val numberMatch = NUMBER_REGEX.find(line)
                val checkboxMatch = CHECKBOX_REGEX.find(line)
                val stripped = when {
                    checkboxMatch != null -> line.substring(checkboxMatch.range.last + 1)
                    bulletMatch != null -> line.substring(bulletMatch.range.last + 1)
                    numberMatch != null -> line.substring(numberMatch.range.last + 1)
                    else -> line
                }
                val formatted = "$currentNum. $stripped"
                newLines[i] = formatted
                prefixChanges[i] = formatted.length - line.length
                currentNum++
            }
        }

        // Renumber any contiguous numbered list from startLine onwards
        renumberContiguous(newLines, startLine)

        val newText = newLines.joinToString("\n")
        val newSelection = adjustSelection(value.selection, startLine, endLine, prefixChanges, newLines)
        return TextFieldValue(newText, newSelection)
    }

    /**
     * Toggles checklist formatting on the selected line(s) or the current line.
     * If all selected lines have checklist formatting, it is removed (toggle off).
     * Otherwise, checklist formatting ([ ]) is applied to each selected line (toggle on).
     * Selection is preserved.
     */
    fun toggleChecklist(value: TextFieldValue): TextFieldValue {
        val text = value.text
        if (text.isEmpty()) {
            return TextFieldValue(CHECKBOX_PREFIX_UNCHECKED, TextRange(CHECKBOX_PREFIX_UNCHECKED.length))
        }

        val lines = text.split('\n')
        val lineOffsets = computeLineOffsets(lines)
        val (startLine, endLine) = getSpannedLineIndices(value.selection, lineOffsets, lines)

        val allChecklist = (startLine..endLine).all { i -> isChecklistLine(lines[i]) }

        val newLines = lines.toMutableList()
        val prefixChanges = IntArray(lines.size)

        for (i in startLine..endLine) {
            val line = lines[i]
            if (allChecklist) {
                // Toggle OFF: remove checklist prefix
                val match = CHECKBOX_REGEX.find(line)
                if (match != null) {
                    val stripped = line.substring(match.range.last + 1)
                    newLines[i] = stripped
                    prefixChanges[i] = stripped.length - line.length
                }
            } else {
                // Toggle ON: apply checklist prefix ([ ])
                val bulletMatch = BULLET_REGEX.find(line)
                val numberMatch = NUMBER_REGEX.find(line)
                val checkboxMatch = CHECKBOX_REGEX.find(line)
                val stripped = when {
                    checkboxMatch != null -> line.substring(checkboxMatch.range.last + 1)
                    bulletMatch != null -> line.substring(bulletMatch.range.last + 1)
                    numberMatch != null -> line.substring(numberMatch.range.last + 1)
                    else -> line
                }
                val formatted = "$CHECKBOX_PREFIX_UNCHECKED$stripped"
                newLines[i] = formatted
                prefixChanges[i] = formatted.length - line.length
            }
        }

        val newText = newLines.joinToString("\n")
        val newSelection = adjustSelection(value.selection, startLine, endLine, prefixChanges, newLines)
        return TextFieldValue(newText, newSelection)
    }

    /**
     * Toggles the checked status ([ ] <-> [x]) of a specific line index in [value].
     */
    fun toggleCheckboxAtLine(value: TextFieldValue, lineIndex: Int): TextFieldValue {
        val lines = value.text.split('\n').toMutableList()
        if (lineIndex !in lines.indices) return value
        val line = lines[lineIndex]
        val match = CHECKBOX_REGEX.find(line) ?: return value
        val isChecked = match.groupValues[2].equals("x", ignoreCase = true)
        val afterPrefix = line.substring(match.range.last + 1)
        val newPrefix = if (isChecked) CHECKBOX_PREFIX_UNCHECKED else CHECKBOX_PREFIX_CHECKED
        val newLine = "$newPrefix$afterPrefix"
        val oldLineLen = line.length
        lines[lineIndex] = newLine
        val diff = newLine.length - oldLineLen

        val lineOffsets = computeLineOffsets(value.text.split('\n'))
        val lineStart = lineOffsets[lineIndex]
        val curMin = value.selection.min
        val curMax = value.selection.max
        val newMin = if (curMin >= lineStart + oldLineLen) curMin + diff else curMin
        val newMax = if (curMax >= lineStart + oldLineLen) curMax + diff else curMax

        return TextFieldValue(lines.joinToString("\n"), TextRange(newMin.coerceAtLeast(0), newMax.coerceAtLeast(0)))
    }

    /**
     * Toggles the checked status ([ ] <-> [x]) of a specific line in a plain text string.
     */
    fun toggleCheckboxInText(text: String, lineIndex: Int): String {
        val lines = text.split('\n').toMutableList()
        if (lineIndex !in lines.indices) return text
        val line = lines[lineIndex]
        val match = CHECKBOX_REGEX.find(line) ?: return text
        val isChecked = match.groupValues[2].equals("x", ignoreCase = true)
        val afterPrefix = line.substring(match.range.last + 1)
        val newPrefix = if (isChecked) CHECKBOX_PREFIX_UNCHECKED else CHECKBOX_PREFIX_CHECKED
        lines[lineIndex] = "$newPrefix$afterPrefix"
        return lines.joinToString("\n")
    }

    /**
     * Calculates total and completed items from all non-empty checklist lines.
     */
    fun parseChecklistProgress(text: String): ChecklistProgress {
        var total = 0
        var completed = 0
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            val match = CHECKBOX_REGEX.find(line)
            if (match != null) {
                val content = line.substring(match.range.last + 1).trim()
                if (content.isNotEmpty()) {
                    total++
                    if (match.groupValues[2].equals("x", ignoreCase = true)) {
                        completed++
                    }
                }
            }
        }
        return ChecklistProgress(completed, total)
    }

    /**
     * Handles the Enter key action inside a list (bullets, numbers, or checklists).
     * - If cursor is on an empty list item with no text, ends the list by clearing the prefix.
     * - If cursor is on a non-empty list item, continues the list on the next line.
     * - Returns null if the cursor is not in a list item.
     */
    fun handleEnter(value: TextFieldValue): TextFieldValue? {
        val text = value.text
        val selection = value.selection
        val cursor = selection.min

        val lines = text.split('\n')
        val lineOffsets = computeLineOffsets(lines)
        val lineIdx = findLineIndex(cursor, lineOffsets, lines)
        val lineText = lines[lineIdx]
        val lineStart = lineOffsets[lineIdx]
        val colInLine = cursor - lineStart

        val bulletMatch = BULLET_REGEX.find(lineText)
        val numberMatch = NUMBER_REGEX.find(lineText)
        val checkboxMatch = CHECKBOX_REGEX.find(lineText)

        if (bulletMatch == null && numberMatch == null && checkboxMatch == null) {
            return null // Not in a list
        }

        val prefix = (bulletMatch ?: numberMatch ?: checkboxMatch)!!.value
        val isBullet = bulletMatch != null
        val isCheckbox = checkboxMatch != null
        val contentAfterPrefix = lineText.substring(prefix.length).trim()

        if (contentAfterPrefix.isEmpty()) {
            // Empty list item: end the list by removing prefix
            val newLines = lines.toMutableList()
            newLines[lineIdx] = ""
            if (!isBullet && !isCheckbox) {
                renumberContiguous(newLines, lineIdx + 1)
            }
            val newText = newLines.joinToString("\n")
            val newCursor = lineStart
            return TextFieldValue(newText, TextRange(newCursor))
        }

        // Non-empty list item: continue the list
        val clampedCol = colInLine.coerceIn(0, lineText.length)
        val head = lineText.substring(0, clampedCol)
        val tail = lineText.substring(clampedCol)

        val newLines = lines.toMutableList()
        val nextPrefix: String

        if (isBullet) {
            nextPrefix = "• "
            newLines[lineIdx] = head
            newLines.add(lineIdx + 1, nextPrefix + tail)
        } else if (isCheckbox) {
            nextPrefix = CHECKBOX_PREFIX_UNCHECKED
            newLines[lineIdx] = head
            newLines.add(lineIdx + 1, nextPrefix + tail)
        } else {
            val currentNum = numberMatch!!.groupValues[1].toIntOrNull() ?: 1
            val nextNum = currentNum + 1
            nextPrefix = "$nextNum. "
            newLines[lineIdx] = head
            newLines.add(lineIdx + 1, nextPrefix + tail)
            renumberContiguous(newLines, lineIdx + 2)
        }

        val newText = newLines.joinToString("\n")
        val newLineStart = lineStart + head.length + 1 // +1 for the newline
        val newCursor = newLineStart + nextPrefix.length
        return TextFieldValue(newText, TextRange(newCursor))
    }

    /**
     * Intercepts text changes from soft keyboard where Enter might have been typed directly.
     */
    fun handleTextChange(oldValue: TextFieldValue, newValue: TextFieldValue): TextFieldValue {
        // Backspace right after a list marker ("[ ] ", "[x] ", "- [ ] ", "• ", "1. ") would only delete the trailing space and leave
        // a bare "[ ]" in the text. Remove the whole marker instead, like removing the checkbox.
        run {
            val pos = oldValue.selection.min
            if (oldValue.selection.collapsed &&
                newValue.selection.collapsed &&
                pos > 0 &&
                newValue.text.length == oldValue.text.length - 1 &&
                newValue.selection.min == pos - 1 &&
                oldValue.text[pos - 1] == ' '
            ) {
                val text = oldValue.text
                val lineStart = text.lastIndexOf('\n', pos - 1) + 1
                val head = text.substring(lineStart, pos)
                val marker = CHECKBOX_REGEX.find(head) ?: BULLET_REGEX.find(head) ?: NUMBER_REGEX.find(head)
                if (marker != null && marker.range.last + 1 == head.length) {
                    return TextFieldValue(text.removeRange(lineStart, pos), TextRange(lineStart))
                }
            }
        }
        // Check if an Enter / newline was inserted
        val oldMin = oldValue.selection.min
        val oldMax = oldValue.selection.max
        if (oldMin == oldMax &&
            newValue.text.length == oldValue.text.length + 1 &&
            newValue.selection.min == oldMin + 1 &&
            oldMin < newValue.text.length &&
            newValue.text[oldMin] == '\n'
        ) {
            val handled = handleEnter(oldValue)
            if (handled != null) {
                return handled
            }
        }
        return newValue
    }

    /**
     * Renumbers contiguous numbered lines starting around [fromIndex].
     */
    fun renumberNumberedLists(text: String): String {
        val lines = text.split('\n').toMutableList()
        renumberContiguous(lines, 0)
        return lines.joinToString("\n")
    }

    private fun renumberContiguous(lines: MutableList<String>, fromIndex: Int) {
        var i = (fromIndex - 1).coerceAtLeast(0)
        // Find start of contiguous block
        while (i > 0 && isNumberLine(lines[i - 1])) {
            i--
        }

        var inBlock = false
        var nextNum = 1
        while (i < lines.size) {
            val line = lines[i]
            val match = NUMBER_REGEX.find(line)
            if (match != null) {
                if (!inBlock) {
                    inBlock = true
                    nextNum = 1
                }
                val stripped = line.substring(match.range.last + 1)
                lines[i] = "$nextNum. $stripped"
                nextNum++
            } else {
                inBlock = false
                nextNum = 1
            }
            i++
        }
    }

    fun computeLineOffsets(lines: List<String>): IntArray {
        val offsets = IntArray(lines.size)
        var running = 0
        for (i in lines.indices) {
            offsets[i] = running
            running += lines[i].length + 1 // +1 for '\n'
        }
        return offsets
    }

    fun findLineIndex(offset: Int, offsets: IntArray, lines: List<String>): Int {
        for (i in lines.indices.reversed()) {
            if (offset >= offsets[i]) return i
        }
        return 0
    }

    private fun getSpannedLineIndices(
        selection: TextRange,
        offsets: IntArray,
        lines: List<String>
    ): Pair<Int, Int> {
        val min = selection.min
        val max = selection.max
        val startLine = findLineIndex(min, offsets, lines)
        if (min == max) {
            return startLine to startLine
        }
        var endLine = findLineIndex(max, offsets, lines)
        // If max is exactly at the start of endLine and endLine > startLine, don't include endLine
        if (endLine > startLine && max == offsets[endLine]) {
            endLine--
        }
        return startLine to endLine
    }

    private fun adjustSelection(
        oldSelection: TextRange,
        startLine: Int,
        endLine: Int,
        prefixChanges: IntArray,
        newLines: List<String>
    ): TextRange {
        val newOffsets = computeLineOffsets(newLines)
        val oldMin = oldSelection.min
        val oldMax = oldSelection.max

        if (oldMin == oldMax) {
            // Collapsed cursor
            val change = prefixChanges[startLine]
            val newCursor = (oldMin + change).coerceIn(newOffsets[startLine], newOffsets[startLine] + newLines[startLine].length)
            return TextRange(newCursor)
        }

        var deltaBeforeStart = 0
        for (i in 0 until startLine) {
            deltaBeforeStart += prefixChanges[i]
        }
        var deltaStartToEnd = 0
        for (i in startLine..endLine) {
            deltaStartToEnd += prefixChanges[i]
        }

        val newMin = (oldMin + deltaBeforeStart + prefixChanges[startLine]).coerceIn(0, newOffsets.last() + newLines.last().length)
        val newMax = (oldMax + deltaBeforeStart + deltaStartToEnd).coerceIn(newMin, newOffsets.last() + newLines.last().length)
        return TextRange(newMin, newMax)
    }
}
