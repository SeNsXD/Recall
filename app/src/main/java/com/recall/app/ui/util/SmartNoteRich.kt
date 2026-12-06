package com.recall.app.ui.util

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.math.roundToInt

/**
 * Formatting engine behind Smart Notes.
 *
 * Notes are still stored as Markdown (so search, backups, PDF export and old notes keep working), but the
 * editor never shows the Markdown symbols. This object:
 *  - analyses a note and tells the editor which symbols to hide / replace (# -> big text, "- " -> a dot, ...)
 *  - toggles Title / Section / Sub / lists / bold / italic without the person ever seeing * or #
 *  - splits a note into text blocks and real table blocks
 */
object SmartNoteRich {
    const val ZWSP = "\u200B"
    const val UNCHECKED = "\u2610"
    const val CHECKED = "\u2611"
    const val BULLET = "\u2022"

    private val PREFIX_REGEX = Regex("^(### |## |# |[-*] \\[[ xX]\\] |[-*] |\\d+\\. )")
    private val BOLD_REGEX = Regex("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*")
    private val ITALIC_REGEX = Regex("(?<!\\*)\\*(?![*\\s])(.+?)(?<![*\\s])\\*(?!\\*)")
    private val CELL_SPLIT = Regex("(?<!\\\\)\\|")
    private val SEPARATOR_ROW = Regex("^\\|(\\s*:?-{3,}:?\\s*\\|)+\\s*$")

    // ------------------------------------------------------------------------------------------------
    // Display analysis (which symbols to hide, which text to style)
    // ------------------------------------------------------------------------------------------------

    enum class Kind { TITLE, SECTION, SUB, MARKER, DONE_TEXT, BOLD, ITALIC }

    data class Edit(val start: Int, val end: Int, val repl: String)
    data class Style(val kind: Kind, val start: Int, val end: Int)
    class Analysis(val edits: List<Edit>, val styles: List<Style>)

    class Mapping(val display: String, val o2t: IntArray, val t2o: IntArray)

    fun analyze(raw: String): Analysis {
        val edits = ArrayList<Edit>()
        val styles = ArrayList<Style>()

        var lineStart = 0
        while (lineStart <= raw.length) {
            var lineEnd = raw.indexOf('\n', lineStart)
            if (lineEnd == -1) lineEnd = raw.length
            val line = raw.substring(lineStart, lineEnd)
            val indent = line.length - line.trimStart().length
            val cs = lineStart + indent
            val m = PREFIX_REGEX.find(line.substring(indent))
            if (m != null) {
                val p = m.value
                val pe = cs + p.length
                when {
                    p == "# " -> { edits += Edit(cs, pe, ""); styles += Style(Kind.TITLE, pe, lineEnd) }
                    p == "## " -> { edits += Edit(cs, pe, ""); styles += Style(Kind.SECTION, pe, lineEnd) }
                    p == "### " -> { edits += Edit(cs, pe, ""); styles += Style(Kind.SUB, pe, lineEnd) }
                    p.contains('[') -> {
                        val checked = p[3] != ' '
                        edits += Edit(cs, pe, (if (checked) CHECKED else UNCHECKED) + " ")
                        styles += Style(Kind.MARKER, cs, pe)
                        if (checked) styles += Style(Kind.DONE_TEXT, pe, lineEnd)
                    }
                    p == "- " || p == "* " -> { edits += Edit(cs, pe, "$BULLET "); styles += Style(Kind.MARKER, cs, pe) }
                    else -> styles += Style(Kind.MARKER, cs, pe) // numbers stay visible: "1. "
                }
            }
            if (lineEnd >= raw.length) break
            lineStart = lineEnd + 1
        }

        for (m in BOLD_REGEX.findAll(raw)) {
            val s = m.range.first
            val e = m.range.last + 1
            edits += Edit(s, s + 2, "")
            edits += Edit(e - 2, e, "")
            styles += Style(Kind.BOLD, s + 2, e - 2)
        }
        for (m in ITALIC_REGEX.findAll(raw)) {
            val s = m.range.first
            val e = m.range.last + 1
            edits += Edit(s, s + 1, "")
            edits += Edit(e - 1, e, "")
            styles += Style(Kind.ITALIC, s + 1, e - 1)
        }

        val clean = ArrayList<Edit>()
        var lastEnd = 0
        for (e in edits.sortedBy { it.start }) {
            if (e.start >= lastEnd) {
                clean += e
                lastEnd = e.end
            }
        }
        return Analysis(clean, styles)
    }

    /** Builds the on-screen text plus offset maps in both directions. Hidden characters take no space. */
    fun buildMapping(raw: String, edits: List<Edit>): Mapping {
        val n = raw.length
        val o2t = IntArray(n + 1)
        val t2o = ArrayList<Int>(n + 1)
        val sb = StringBuilder(n)
        var i = 0
        for (e in edits) {
            while (i < e.start) {
                o2t[i] = sb.length
                t2o.add(i)
                sb.append(raw[i])
                i++
            }
            val base = sb.length
            for (k in e.repl.indices) t2o.add((e.start + k).coerceAtMost(e.end - 1))
            for (r in e.start until e.end) o2t[r] = base + minOf(r - e.start, e.repl.length)
            sb.append(e.repl)
            i = e.end
        }
        while (i < n) {
            o2t[i] = sb.length
            t2o.add(i)
            sb.append(raw[i])
            i++
        }
        o2t[n] = sb.length
        t2o.add(n)
        return Mapping(sb.toString(), o2t, t2o.toIntArray())
    }

    // ------------------------------------------------------------------------------------------------
    // Line prefixes (Title / Section / Sub / checklist / dots / numbers)
    // ------------------------------------------------------------------------------------------------

    fun prefixOf(line: String): String = PREFIX_REGEX.find(line)?.value ?: ""

    private fun family(prefix: String): String = when {
        prefix.isEmpty() -> ""
        prefix.contains('[') -> "- [ ] "
        prefix[0].isDigit() -> "1. "
        prefix == "* " -> "- "
        else -> prefix
    }

    /** Switches the line under the cursor to [newPrefix]; tapping the same style again switches it off. */
    fun toggleLinePrefix(v: TextFieldValue, newPrefix: String): TextFieldValue {
        val text = v.text
        val start = v.selection.min.coerceIn(0, text.length)
        val lineStart = if (start == 0) 0 else text.lastIndexOf('\n', start - 1).let { if (it == -1) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', start).let { if (it == -1) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val existing = prefixOf(line)
        val turnOff = existing.isNotEmpty() && family(existing) == family(newPrefix)
        val applied = if (turnOff) "" else newPrefix
        val newLine = applied + line.substring(existing.length)
        val newText = text.substring(0, lineStart) + newLine + text.substring(lineEnd)
        val cursor = maxOf(lineStart + applied.length, v.selection.start + applied.length - existing.length)
            .coerceIn(lineStart, lineStart + newLine.length)
        return TextFieldValue(newText, TextRange(cursor))
    }

    fun activePrefixFamily(v: TextFieldValue): String {
        val text = v.text
        val start = v.selection.min.coerceIn(0, text.length)
        val lineStart = if (start == 0) 0 else text.lastIndexOf('\n', start - 1).let { if (it == -1) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', start).let { if (it == -1) text.length else it }
        return family(prefixOf(text.substring(lineStart, lineEnd)))
    }

    // ------------------------------------------------------------------------------------------------
    // Bold / Italic (a switch: stays on until pressed again, no symbols shown)
    // ------------------------------------------------------------------------------------------------

    private fun runs(text: String, delimiter: String): List<IntRange> =
        (if (delimiter == "**") BOLD_REGEX else ITALIC_REGEX).findAll(text).map { it.range }.toList()

    fun isInlineActive(v: TextFieldValue, delimiter: String): Boolean {
        if (!v.selection.collapsed) return false
        val c = v.selection.start
        return runs(v.text, delimiter).any { c >= it.first + delimiter.length && c <= it.last + 1 - delimiter.length }
    }

    fun toggleInline(v: TextFieldValue, delimiter: String): TextFieldValue {
        val text = v.text
        val d = delimiter
        val start = v.selection.min.coerceIn(0, text.length)
        val end = v.selection.max.coerceIn(0, text.length)

        if (start != end) {
            val selected = text.substring(start, end)
            // Already styled? remove the style from the selection.
            val outside = start >= d.length && end + d.length <= text.length &&
                text.substring(start - d.length, start) == d && text.substring(end, end + d.length) == d &&
                (d == "**" || !(start >= 2 && text[start - 2] == '*') && !(end + 1 < text.length && text[end + 1] == '*'))
            if (outside) {
                val newText = text.substring(0, start - d.length) + selected + text.substring(end + d.length)
                return TextFieldValue(newText, TextRange(start - d.length, start - d.length + selected.length))
            }
            val wrapped = d + selected + d
            val newText = text.substring(0, start) + wrapped + text.substring(end)
            return TextFieldValue(newText, TextRange(start + d.length, start + d.length + selected.length))
        }

        // Cursor only: if we are inside a styled run, step out of it (style off). Otherwise start a new run.
        val inside = runs(text, d).firstOrNull { start >= it.first + d.length && start <= it.last + 1 - d.length }
        if (inside != null) {
            return TextFieldValue(text, TextRange(inside.last + 1))
        }
        val insert = d + ZWSP + d
        val newText = text.substring(0, start) + insert + text.substring(start)
        return TextFieldValue(newText, TextRange(start + d.length + ZWSP.length))
    }

    // ------------------------------------------------------------------------------------------------
    // Typing rules: Enter continues lists, Backspace removes a whole hidden prefix
    // ------------------------------------------------------------------------------------------------

    fun processTextChange(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        // Enter pressed
        if (new.text.length == old.text.length + 1 &&
            old.selection.collapsed && new.selection.collapsed &&
            new.selection.start > 0 && new.text[new.selection.start - 1] == '\n'
        ) {
            val cursor = old.selection.start
            val textBefore = old.text.substring(0, cursor)
            val lineStart = textBefore.lastIndexOf('\n').let { if (it == -1) 0 else it + 1 }
            val lastLine = textBefore.substring(lineStart)
            val prefix = prefixOf(lastLine)
            val isHeading = prefix == "# " || prefix == "## " || prefix == "### "
            if (prefix.isNotEmpty() && !isHeading) {
                // Enter on an empty list item ends the list.
                if (lastLine == prefix || lastLine.trim() == prefix.trim()) {
                    val newText = old.text.substring(0, lineStart) + old.text.substring(cursor)
                    return TextFieldValue(newText, TextRange(lineStart))
                }
                val insertPrefix = when {
                    prefix.contains('[') -> "- [ ] "
                    prefix[0].isDigit() -> "${(prefix.trim().trimEnd('.').toIntOrNull() ?: 0) + 1}. "
                    else -> "- "
                }
                val pos = new.selection.start
                val newText = new.text.substring(0, pos) + insertPrefix + new.text.substring(pos)
                return TextFieldValue(newText, TextRange(pos + insertPrefix.length))
            }
            // Headings: Enter simply ends the heading, the next line is normal text.
            return new
        }

        // Backspace
        if (new.text.length == old.text.length - 1 && old.selection.collapsed && new.selection.collapsed) {
            val idx = new.selection.start.coerceIn(0, old.text.length - 1)
            val oldText = old.text

            // Deleting the invisible placeholder inside an empty bold/italic pair removes the whole pair.
            if (oldText[idx] == '\u200B') {
                if (idx >= 2 && idx + 3 <= oldText.length && oldText.substring(idx - 2, idx) == "**" && oldText.substring(idx + 1, idx + 3) == "**") {
                    return TextFieldValue(oldText.removeRange(idx - 2, idx + 3), TextRange(idx - 2))
                }
                if (idx >= 1 && idx + 2 <= oldText.length && oldText[idx - 1] == '*' && oldText[idx + 1] == '*') {
                    return TextFieldValue(oldText.removeRange(idx - 1, idx + 2), TextRange(idx - 1))
                }
            }

            // Deleting inside a hidden prefix removes the whole prefix, so no stray "#" or "-" is left behind.
            val lineStart = if (idx == 0) 0 else oldText.lastIndexOf('\n', idx - 1).let { if (it == -1) 0 else it + 1 }
            val lineEnd = oldText.indexOf('\n', lineStart).let { if (it == -1) oldText.length else it }
            val prefix = prefixOf(oldText.substring(lineStart, lineEnd))
            if (prefix.isNotEmpty() && idx >= lineStart && idx < lineStart + prefix.length) {
                return TextFieldValue(oldText.removeRange(lineStart, lineStart + prefix.length), TextRange(lineStart))
            }
        }
        return new
    }

    // ------------------------------------------------------------------------------------------------
    // Blocks: normal text and real tables
    // ------------------------------------------------------------------------------------------------

    sealed class Block { abstract val id: Long }
    data class TextBlock(override val id: Long, val value: TextFieldValue) : Block()
    data class TableBlock(override val id: Long, val rows: List<List<String>>, val weights: List<Float>) : Block()
    /**
     * A picture inside the note. Stored as one line: ![image](sn-img:<file name>). A picture that was made smaller keeps
     * its size in the alt text, ![image 60](sn-img:<file name>) for 60% of the note width, so nothing that reads the
     * file name (backups, cleanup, sharing) has to know about it.
     */
    data class ImageBlock(override val id: Long, val file: String, val widthPercent: Int = 100) : Block()

    private val IMAGE_REGEX = Regex("^!\\[[^\\]]*\\]\\(sn-img:([^)\\s]+)\\)\\s*$")
    private val IMAGE_WIDTH_REGEX = Regex("^!\\[image (\\d{1,3})\\]")
    fun imageLine(file: String, widthPercent: Int = 100) =
        if (widthPercent in 20..99) "![image $widthPercent](sn-img:$file)" else "![image](sn-img:$file)"
    fun imageWidthOf(line: String): Int =
        IMAGE_WIDTH_REGEX.find(line.trim())?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(20, 100) ?: 100
    fun imageFileOf(line: String): String? = IMAGE_REGEX.find(line.trim())?.groupValues?.get(1)

    private fun isTableRow(line: String) = line.trimStart().startsWith("|")

    private fun isSeparator(line: String) = SEPARATOR_ROW.matches(line.trim())

    private fun splitCells(line: String): List<String> {
        var t = line.trim()
        if (t.startsWith("|")) t = t.substring(1)
        if (t.endsWith("|") && !t.endsWith("\\|")) t = t.substring(0, t.length - 1)
        return t.split(CELL_SPLIT).map { it.trim().replace("\\|", "|") }
    }

    fun parseBlocks(content: String, nextId: () -> Long): List<Block> {
        val lines = content.split("\n")
        val out = ArrayList<Block>()
        val textLines = ArrayList<String>()
        var i = 0
        while (i < lines.size) {
            val imageFile = imageFileOf(lines[i])
            if (imageFile != null) {
                if (textLines.isNotEmpty()) {
                    out += TextBlock(nextId(), TextFieldValue(textLines.joinToString("\n")))
                    textLines.clear()
                }
                out += ImageBlock(nextId(), imageFile, imageWidthOf(lines[i]))
                i++
            } else if (isTableRow(lines[i]) && i + 1 < lines.size && isSeparator(lines[i + 1])) {
                if (textLines.isNotEmpty() || out.isEmpty() || out.last() is TableBlock) {
                    out += TextBlock(nextId(), TextFieldValue(textLines.joinToString("\n")))
                    textLines.clear()
                }
                var j = i
                while (j < lines.size && isTableRow(lines[j])) j++
                val rawRows = ArrayList<List<String>>()
                for (k in i until j) if (k != i + 1) rawRows += splitCells(lines[k])
                val sepCells = lines[i + 1].trim().trim('|').split("|")
                val cols = maxOf(rawRows.maxOf { it.size }, 1)
                val rows = rawRows.map { r -> List(cols) { c -> r.getOrElse(c) { "" } } }
                val weights = List(cols) { c ->
                    val dashes = sepCells.getOrNull(c)?.count { it == '-' } ?: 10
                    if (dashes <= 3) 1f else (dashes / 10f).coerceIn(0.5f, 4f)
                }
                out += TableBlock(nextId(), rows, weights)
                i = j
            } else {
                textLines += lines[i]
                i++
            }
        }
        if (textLines.isNotEmpty() || out.isEmpty() || out.last() !is TextBlock) {
            out += TextBlock(nextId(), TextFieldValue(textLines.joinToString("\n")))
        }
        return out
    }

    fun serializeTable(rows: List<List<String>>, weights: List<Float>): String {
        fun esc(s: String) = s.replace("\n", " ").replace("|", "\\|")
        val cols = weights.size
        val sb = StringBuilder()
        rows.forEachIndexed { r, row ->
            sb.append("| ").append(List(cols) { c -> esc(row.getOrElse(c) { "" }) }.joinToString(" | ")).append(" |")
            if (r == 0) {
                sb.append("\n|").append(weights.joinToString("|") { "-".repeat(maxOf(4, (it * 10f).roundToInt())) }).append("|")
            }
            if (r < rows.size - 1) sb.append("\n")
        }
        return sb.toString()
    }

    fun serializeBlocks(blocks: List<Block>): String = blocks.joinToString("\n") { b ->
        when (b) {
            is TextBlock -> b.value.text
            is TableBlock -> serializeTable(b.rows, b.weights)
            is ImageBlock -> imageLine(b.file, b.widthPercent)
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Plain, readable text for sharing (no # * - [ ] symbols)
    // ------------------------------------------------------------------------------------------------

    fun toPlainText(title: String, content: String): String {
        val sb = StringBuilder()
        if (title.isNotBlank()) sb.append(title.trim()).append("\n\n")
        for (b in parseBlocks(content) { 0L }) {
            when (b) {
                is TextBlock -> b.value.text.split("\n").forEach { sb.append(plainLine(it)).append('\n') }
                is TableBlock -> b.rows.forEach { r -> sb.append(r.joinToString("   |   ")).append('\n') }
                is ImageBlock -> sb.append("[Image]\n")
            }
        }
        return sb.toString().replace(ZWSP, "").trim()
    }

    fun plainLine(line: String): String {
        val prefix = prefixOf(line.trimStart())
        var body = line.trimStart().substring(prefix.length)
        body = BOLD_REGEX.replace(body) { it.groupValues[1] }
        body = ITALIC_REGEX.replace(body) { it.groupValues[1] }
        val lead = when {
            prefix.contains('[') -> (if (prefix[3] != ' ') CHECKED else UNCHECKED) + " "
            prefix == "- " || prefix == "* " -> "$BULLET "
            prefix.isNotEmpty() && prefix[0].isDigit() -> prefix
            else -> ""
        }
        return lead + body
    }
}
