package com.recall.app.data

import java.security.MessageDigest
import java.util.Locale

object SmartNoteMarkdownUtils {

    /**
     * Parse headings from note text and calculate collapsible section spans.
     */
    fun parseHeadingSections(content: String): List<NoteHeadingSection> {
        val lines = content.lines()
        val rawHeadings = mutableListOf<Triple<Int, Int, String>>() // lineIndex, level, title

        for (i in lines.indices) {
            val line = lines[i].trimStart()
            when {
                line.startsWith("# ") -> rawHeadings.add(Triple(i, 1, line.removePrefix("# ").trim()))
                line.startsWith("## ") -> rawHeadings.add(Triple(i, 2, line.removePrefix("## ").trim()))
                line.startsWith("### ") -> rawHeadings.add(Triple(i, 3, line.removePrefix("### ").trim()))
            }
        }

        if (rawHeadings.isEmpty()) return emptyList()

        val sections = mutableListOf<NoteHeadingSection>()
        for (idx in rawHeadings.indices) {
            val (startLine, level, title) = rawHeadings[idx]
            // The section ends where another heading of equal or higher level appears, or end of text
            var endLine = lines.size
            for (nextIdx in (idx + 1) until rawHeadings.size) {
                val (nextStartLine, nextLevel, _) = rawHeadings[nextIdx]
                if (nextLevel <= level) {
                    endLine = nextStartLine
                    break
                }
            }
            sections.add(
                NoteHeadingSection(
                    level = level,
                    title = title,
                    lineStart = startLine,
                    lineEnd = endLine,
                    isCollapsed = false
                )
            )
        }
        return sections
    }

    /**
     * Compute hidden line indices given a set of collapsed section start lines.
     */
    fun computeHiddenLines(content: String, collapsedSectionStarts: Set<Int>): Set<Int> {
        val sections = parseHeadingSections(content)
        val hidden = mutableSetOf<Int>()
        for (sec in sections) {
            if (sec.lineStart in collapsedSectionStarts) {
                for (l in (sec.lineStart + 1) until sec.lineEnd) {
                    hidden.add(l)
                }
            }
        }
        return hidden
    }

    /**
     * Parse checklist items in the note.
     */
    fun parseChecklists(content: String): List<NoteChecklistItem> {
        val lines = content.lines()
        val items = mutableListOf<NoteChecklistItem>()
        for (i in lines.indices) {
            val trimmed = lines[i].trimStart()
            if (trimmed.startsWith("- [ ] ") || trimmed.startsWith("* [ ] ")) {
                items.add(NoteChecklistItem(lineIndex = i, checked = false, text = trimmed.substring(6)))
            } else if (trimmed.startsWith("- [x] ") || trimmed.startsWith("- [X] ") ||
                trimmed.startsWith("* [x] ") || trimmed.startsWith("* [X] ")
            ) {
                items.add(NoteChecklistItem(lineIndex = i, checked = true, text = trimmed.substring(6)))
            }
        }
        return items
    }

    /**
     * Toggle checklist item state at [lineIndex].
     */
    fun toggleChecklistAt(content: String, lineIndex: Int): String {
        val lines = content.lines().toMutableList()
        if (lineIndex !in lines.indices) return content
        val line = lines[lineIndex]
        val prefix = line.takeWhile { it.isWhitespace() }
        val rest = line.trimStart()

        val toggled = when {
            rest.startsWith("- [ ] ") -> prefix + "- [x] " + rest.substring(6)
            rest.startsWith("* [ ] ") -> prefix + "* [x] " + rest.substring(6)
            rest.startsWith("- [x] ") || rest.startsWith("- [X] ") -> prefix + "- [ ] " + rest.substring(6)
            rest.startsWith("* [x] ") || rest.startsWith("* [X] ") -> prefix + "* [ ] " + rest.substring(6)
            else -> line
        }
        lines[lineIndex] = toggled
        return lines.joinToString("\n")
    }

    // ------------------------------------------------------------------------------------------------
    // Arranging checklists: drag to reorder, move finished items to the bottom
    // ------------------------------------------------------------------------------------------------

    /** One checklist item plus any more deeply indented lines under it, so a sub-list moves together with its parent. */
    data class ChecklistGroup(val lines: List<String>) {
        val head: String get() = lines.first()
        val checked: Boolean get() = isCheckedLine(head)
        val label: String get() = head.trimStart().drop(6).trim()
        val subItems: Int get() = lines.size - 1
    }

    fun isCheckedLine(line: String): Boolean {
        val t = line.trimStart()
        return t.startsWith("- [x] ") || t.startsWith("- [X] ") || t.startsWith("* [x] ") || t.startsWith("* [X] ")
    }

    fun isChecklistLine(line: String): Boolean {
        val t = line.trimStart()
        return t.startsWith("- [ ] ") || t.startsWith("* [ ] ") || isCheckedLine(line)
    }

    /** Runs of neighbouring checklist lines, as ranges of line numbers. Text between two lists splits them into two runs. */
    private fun checklistRanges(lines: List<String>): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = -1
        for (i in lines.indices) {
            if (isChecklistLine(lines[i])) {
                if (start < 0) start = i
            } else if (start >= 0) {
                out += start..(i - 1)
                start = -1
            }
        }
        if (start >= 0) out += start..lines.lastIndex
        return out
    }

    private fun indentOf(line: String) = line.takeWhile { it == ' ' || it == '\t' }.length

    private fun groupsOf(lines: List<String>): List<ChecklistGroup> {
        if (lines.isEmpty()) return emptyList()
        val base = lines.minOf { indentOf(it) }
        val groups = mutableListOf<MutableList<String>>()
        for (line in lines) {
            if (groups.isEmpty() || indentOf(line) <= base) groups += mutableListOf(line) else groups.last() += line
        }
        return groups.map { ChecklistGroup(it) }
    }

    /** Every checklist in the note, one list of items per run of checklist lines. */
    fun checklistRuns(content: String): List<List<ChecklistGroup>> {
        val lines = content.split("\n")
        return checklistRanges(lines).map { groupsOf(lines.slice(it)) }
    }

    /** Writes rearranged checklists back. Only the order of the checklist lines changes. Returns [content] unchanged if the lists do not match. */
    fun replaceChecklistRuns(content: String, runs: List<List<ChecklistGroup>>): String {
        val lines = content.split("\n").toMutableList()
        val ranges = checklistRanges(lines)
        if (ranges.size != runs.size) return content
        val flat = runs.map { run -> run.flatMap { it.lines } }
        if (ranges.indices.any { flat[it].size != ranges[it].count() }) return content
        for (k in ranges.indices) for ((n, i) in ranges[k].withIndex()) lines[i] = flat[k][n]
        return lines.joinToString("\n")
    }

    /** Within every checklist, puts ticked items after the unticked ones. The order inside each group stays the same. */
    fun moveFinishedToBottom(content: String): String =
        replaceChecklistRuns(content, checklistRuns(content).map { run -> run.filterNot { it.checked } + run.filter { it.checked } })

    /**
     * Find in-note search matches.
     */
    data class SearchMatch(val startIndex: Int, val endIndex: Int, val lineIndex: Int)

    fun findMatches(content: String, query: String): List<SearchMatch> {
        if (query.isBlank() || content.isBlank()) return emptyList()
        val matches = mutableListOf<SearchMatch>()
        val lowerContent = content.lowercase(Locale.ROOT)
        val lowerQuery = query.lowercase(Locale.ROOT)
        var cursor = 0

        val lines = content.lines()
        val lineOffsets = mutableListOf<Int>()
        var off = 0
        for (line in lines) {
            lineOffsets.add(off)
            off += line.length + 1 // +1 for newline
        }

        while (cursor < lowerContent.length) {
            val idx = lowerContent.indexOf(lowerQuery, cursor)
            if (idx < 0) break
            val lineIdx = lineOffsets.indexOfLast { it <= idx }.coerceAtLeast(0)
            matches.add(SearchMatch(startIndex = idx, endIndex = idx + query.length, lineIndex = lineIdx))
            cursor = idx + query.length
        }
        return matches
    }

    /**
     * Compute token similarity (Jaccard) between two texts for duplicate detection.
     */
    fun computeSimilarity(text1: String, text2: String): Float {
        val words1 = tokenize(text1)
        val words2 = tokenize(text2)
        if (words1.isEmpty() && words2.isEmpty()) return 1.0f
        if (words1.isEmpty() || words2.isEmpty()) return 0.0f

        val intersection = words1.intersect(words2).size
        val union = words1.union(words2).size
        return if (union == 0) 0f else intersection.toFloat() / union.toFloat()
    }

    private fun tokenize(text: String): Set<String> {
        return text.lowercase(Locale.ROOT)
            .split(Regex("[^a-zA-Z0-9]+"))
            .filter { it.length > 2 }
            .toSet()
    }

    /**
     * SHA-256 hash for file or string comparison.
     */
    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(bytes)
        return hash.joinToString("") { "%02x".format(it) }
    }
}
