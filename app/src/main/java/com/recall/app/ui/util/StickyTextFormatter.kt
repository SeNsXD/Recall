package com.recall.app.ui.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Patterns
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.recall.app.ui.theme.RecallDefaultAccent

object StickyTextFormatter {

    private val HEADING_REGEX = Regex("""^(#{1,3})\s+(.*)$""", RegexOption.MULTILINE)

    // Bold + Italic regexes
    private val BOLD_ITALIC_UNDERSCORE_REGEX = Regex("""\*\*_([^*\n]+?)_\*\*""")
    private val ITALIC_BOLD_UNDERSCORE_REGEX = Regex("""_\*\*([^*\n]+?)\*\*\_""")
    private val LEGACY_BOLD_ITALIC_REGEX = Regex("""\*\*\*([^*\n]+?)\*\*\*""")

    // Bold regex (never matches if preceded/followed by underscore/asterisk)
    private val BOLD_REGEX = Regex("""(?<![*_])\*\*(?![*_\s])([^*\n]+?)(?<![\s*_])\*\*(?![*_])""")

    // Italic regexes
    private val ITALIC_UNDERSCORE_REGEX = Regex("""(?<![a-zA-Z0-9_*])_(?![_\s])([^_\n]+?)(?<![\s_])_(?![a-zA-Z0-9_*])""")
    private val LEGACY_ITALIC_STAR_REGEX = Regex("""(?<![*])\*(?![*\s])([^*\n]+?)(?<![\s*])\*(?![*])""")

    private val COMBINED_MARKDOWN_REGEX = Regex(
        """(?:\*\*_([^*\n]+?)_\*\*)|(?:_\*\*([^*\n]+?)\*\*\_)|(?:\*\*\*([^*\n]+?)\*\*\*)|(?<![*_])\*\*(?![*_\s])([^*\n]+?)(?<![\s*_])\*\*(?![*_])|(?<![a-zA-Z0-9_*])_(?![_\s])([^_\n]+?)(?<![\s_])_(?![a-zA-Z0-9_*])|(?<![*])\*(?![*\s])([^*\n]+?)(?<![\s*])\*(?![*])"""
    )

    data class StyledSpan(
        val start: Int,
        val end: Int,
        val isBold: Boolean = false,
        val isItalic: Boolean = false,
        val isStrikethrough: Boolean = false,
    )

    /**
     * Toggles bold formatting (**text**) on the selected text.
     * Uses ** for bold, and combines with italic as **_text_** (NEVER produces ***).
     * If no selection, returns value unchanged.
     */
    fun applyBold(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val min = value.selection.min
        val max = value.selection.max

        if (min == max) return value

        val selected = text.substring(min, max)

        // Case 1: Selected text is already bold & italic (**_text_**): un-bold to _text_
        if (selected.startsWith("**_") && selected.endsWith("_**") && selected.length >= 6) {
            val unbolded = "_" + selected.substring(3, selected.length - 3) + "_"
            val updated = text.replaceRange(min, max, unbolded)
            return TextFieldValue(updated, TextRange(min, min + unbolded.length))
        }

        // Case 2: Selected text is already bold & italic (_**text**_): un-bold to _text_
        if (selected.startsWith("_**") && selected.endsWith("**_") && selected.length >= 6) {
            val unbolded = "_" + selected.substring(3, selected.length - 3) + "_"
            val updated = text.replaceRange(min, max, unbolded)
            return TextFieldValue(updated, TextRange(min, min + unbolded.length))
        }

        // Case 3: Selected text is legacy bold & italic (***text***): un-bold to _text_ (never leaves ***)
        if (selected.startsWith("***") && selected.endsWith("***") && selected.length >= 6) {
            val unbolded = "_" + selected.substring(3, selected.length - 3) + "_"
            val updated = text.replaceRange(min, max, unbolded)
            return TextFieldValue(updated, TextRange(min, min + unbolded.length))
        }

        // Case 4: Selected text is bold only (**text**): un-bold to text
        if (selected.startsWith("**") && selected.endsWith("**") && selected.length >= 4) {
            val unbolded = selected.substring(2, selected.length - 2)
            val updated = text.replaceRange(min, max, unbolded)
            return TextFieldValue(updated, TextRange(min, min + unbolded.length))
        }

        // Case 5: Selected text is italic only (_text_): make it bold & italic (**_text_**)
        if (selected.startsWith("_") && selected.endsWith("_") && selected.length >= 2) {
            val inner = selected.substring(1, selected.length - 1)
            val boldItalic = "**_${inner}_**"
            val updated = text.replaceRange(min, max, boldItalic)
            return TextFieldValue(updated, TextRange(min, min + boldItalic.length))
        }

        // Case 6: Selected text is legacy italic only (*text*): make it bold & italic (**_text_**)
        if (selected.startsWith("*") && selected.endsWith("*") && selected.length >= 2) {
            val inner = selected.substring(1, selected.length - 1)
            val boldItalic = "**_${inner}_**"
            val updated = text.replaceRange(min, max, boldItalic)
            return TextFieldValue(updated, TextRange(min, min + boldItalic.length))
        }

        // Case 7: Selection is surrounded by **_ and _** (cursor inside **_text_**): un-bold to _text_
        if (min >= 3 && max + 3 <= text.length && text.substring(min - 3, min) == "**_" && text.substring(max, max + 3) == "_**") {
            val updated = text.substring(0, min - 2) + selected + text.substring(max + 2)
            return TextFieldValue(updated, TextRange(min - 2, max - 2))
        }

        // Case 8: Selection is surrounded by *** (legacy inside ***text***): un-bold to _text_
        if (min >= 3 && max + 3 <= text.length && text.substring(min - 3, min) == "***" && text.substring(max, max + 3) == "***") {
            val updated = text.substring(0, min - 3) + "_" + selected + "_" + text.substring(max + 3)
            return TextFieldValue(updated, TextRange(min - 2, max - 2))
        }

        // Case 9: Selection is surrounded by ** (cursor inside **text**): un-bold to text
        if (min >= 2 && max + 2 <= text.length && text.substring(min - 2, min) == "**" && text.substring(max, max + 2) == "**") {
            val updated = text.substring(0, min - 2) + selected + text.substring(max + 2)
            return TextFieldValue(updated, TextRange(min - 2, max - 2))
        }

        // Case 10: Selection is surrounded by _ (cursor inside _text_): make it **_text_**
        if (min >= 1 && max + 1 <= text.length && text[min - 1] == '_' && text[max] == '_') {
            val updated = text.substring(0, min - 1) + "**_" + selected + "_**" + text.substring(max + 1)
            return TextFieldValue(updated, TextRange(min + 2, max + 2))
        }

        // Case 11: Selection is surrounded by legacy * (cursor inside *text*): make it **_text_**
        if (min >= 1 && max + 1 <= text.length && text[min - 1] == '*' && text[max] == '*' &&
            (min < 2 || text[min - 2] != '*') && (max + 1 >= text.length || text[max + 1] != '*')
        ) {
            val updated = text.substring(0, min - 1) + "**_" + selected + "_**" + text.substring(max + 1)
            return TextFieldValue(updated, TextRange(min + 2, max + 2))
        }

        // Case 12: Plain text -> apply bold (**selected**)
        val bolded = "**$selected**"
        val updated = text.replaceRange(min, max, bolded)
        return TextFieldValue(updated, TextRange(min, min + bolded.length))
    }

    /**
     * Toggles italic formatting (_text_) on the selected text.
     * Uses _ for italic, and combines with bold as **_text_** (NEVER produces ***).
     * If no selection, returns value unchanged.
     */
    fun applyItalic(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val min = value.selection.min
        val max = value.selection.max

        if (min == max) return value

        val selected = text.substring(min, max)

        // Case 1: Selected text is already bold & italic (**_text_**): un-italic to **text**
        if (selected.startsWith("**_") && selected.endsWith("_**") && selected.length >= 6) {
            val unitalic = "**" + selected.substring(3, selected.length - 3) + "**"
            val updated = text.replaceRange(min, max, unitalic)
            return TextFieldValue(updated, TextRange(min, min + unitalic.length))
        }

        // Case 2: Selected text is already bold & italic (_**text**_): un-italic to **text**
        if (selected.startsWith("_**") && selected.endsWith("**_") && selected.length >= 6) {
            val unitalic = "**" + selected.substring(3, selected.length - 3) + "**"
            val updated = text.replaceRange(min, max, unitalic)
            return TextFieldValue(updated, TextRange(min, min + unitalic.length))
        }

        // Case 3: Selected text is legacy bold & italic (***text***): un-italic to **text**
        if (selected.startsWith("***") && selected.endsWith("***") && selected.length >= 6) {
            val unitalic = "**" + selected.substring(3, selected.length - 3) + "**"
            val updated = text.replaceRange(min, max, unitalic)
            return TextFieldValue(updated, TextRange(min, min + unitalic.length))
        }

        // Case 4: Selected text is bold only (**text**): make it bold & italic (**_text_**)
        if (selected.startsWith("**") && selected.endsWith("**") && selected.length >= 4) {
            val inner = selected.substring(2, selected.length - 2)
            val boldItalic = "**_${inner}_**"
            val updated = text.replaceRange(min, max, boldItalic)
            return TextFieldValue(updated, TextRange(min, min + boldItalic.length))
        }

        // Case 5: Selected text is italic only (_text_): un-italic to text
        if (selected.startsWith("_") && selected.endsWith("_") && selected.length >= 2) {
            val unitalic = selected.substring(1, selected.length - 1)
            val updated = text.replaceRange(min, max, unitalic)
            return TextFieldValue(updated, TextRange(min, min + unitalic.length))
        }

        // Case 6: Selected text is legacy italic only (*text*): un-italic to text
        if (selected.startsWith("*") && selected.endsWith("*") && selected.length >= 2) {
            val unitalic = selected.substring(1, selected.length - 1)
            val updated = text.replaceRange(min, max, unitalic)
            return TextFieldValue(updated, TextRange(min, min + unitalic.length))
        }

        // Case 7: Selection is surrounded by **_ and _**: un-italic to **text**
        if (min >= 3 && max + 3 <= text.length && text.substring(min - 3, min) == "**_" && text.substring(max, max + 3) == "_**") {
            val updated = text.substring(0, min - 1) + selected + text.substring(max + 1)
            return TextFieldValue(updated, TextRange(min - 1, max - 1))
        }

        // Case 8: Selection is surrounded by *** (legacy): un-italic to **text**
        if (min >= 3 && max + 3 <= text.length && text.substring(min - 3, min) == "***" && text.substring(max, max + 3) == "***") {
            val updated = text.substring(0, min - 1) + selected + text.substring(max + 1)
            return TextFieldValue(updated, TextRange(min - 1, max - 1))
        }

        // Case 9: Selection is surrounded by **: make it surrounded by **_ and _**
        if (min >= 2 && max + 2 <= text.length && text.substring(min - 2, min) == "**" && text.substring(max, max + 2) == "**") {
            val updated = text.substring(0, min) + "_" + selected + "_" + text.substring(max)
            return TextFieldValue(updated, TextRange(min + 1, max + 1))
        }

        // Case 10: Selection is surrounded by _: un-italic to text
        if (min >= 1 && max + 1 <= text.length && text[min - 1] == '_' && text[max] == '_') {
            val updated = text.substring(0, min - 1) + selected + text.substring(max + 1)
            return TextFieldValue(updated, TextRange(min - 1, max - 1))
        }

        // Case 11: Selection is surrounded by legacy *: un-italic to text
        if (min >= 1 && max + 1 <= text.length && text[min - 1] == '*' && text[max] == '*' &&
            (min < 2 || text[min - 2] != '*') && (max + 1 >= text.length || text[max + 1] != '*')
        ) {
            val updated = text.substring(0, min - 1) + selected + text.substring(max + 1)
            return TextFieldValue(updated, TextRange(min - 1, max - 1))
        }

        // Case 12: Plain text -> apply italic (_selected_)
        val italicized = "_${selected}_"
        val updated = text.replaceRange(min, max, italicized)
        return TextFieldValue(updated, TextRange(min, min + italicized.length))
    }

    /**
     * Toggles heading (# ) on the current line or selected lines.
     */
    fun applyHeading(value: TextFieldValue): TextFieldValue {
        val text = value.text
        if (text.isEmpty()) {
            return TextFieldValue("# ", TextRange(2))
        }

        val lines = text.split('\n')
        val offsets = computeLineOffsets(lines)
        val lineIdx = findLineIndex(value.selection.min, offsets, lines)
        val line = lines[lineIdx]

        val newLines = lines.toMutableList()
        val newLine: String
        val diff: Int

        if (line.startsWith("## ")) {
            newLine = line.removePrefix("## ")
            diff = -3
        } else if (line.startsWith("# ")) {
            newLine = line.removePrefix("# ")
            diff = -2
        } else {
            newLine = "# $line"
            diff = 2
        }

        newLines[lineIdx] = newLine
        val newText = newLines.joinToString("\n")
        val newCursor = (value.selection.min + diff).coerceIn(0, newText.length)
        return TextFieldValue(newText, TextRange(newCursor))
    }

    /**
     * Checks if the cursor at [offset] is currently inside a bold+italic block.
     */
    fun isOffsetBoldItalic(text: String, offset: Int): Boolean {
        if (text.isEmpty()) return false
        return BOLD_ITALIC_UNDERSCORE_REGEX.findAll(text).any { offset > it.range.first && offset < it.range.last + 1 } ||
               ITALIC_BOLD_UNDERSCORE_REGEX.findAll(text).any { offset > it.range.first && offset < it.range.last + 1 } ||
               LEGACY_BOLD_ITALIC_REGEX.findAll(text).any { offset > it.range.first && offset < it.range.last + 1 }
    }

    /**
     * Checks if the cursor at [offset] is currently inside a bold block.
     */
    fun isOffsetBold(text: String, offset: Int): Boolean {
        if (text.isEmpty()) return false
        return isOffsetBoldItalic(text, offset) || BOLD_REGEX.findAll(text).any { match ->
            offset > match.range.first && offset < match.range.last + 1
        }
    }

    /**
     * Checks if the cursor at [offset] is currently inside an italic block.
     */
    fun isOffsetItalic(text: String, offset: Int): Boolean {
        if (text.isEmpty()) return false
        return isOffsetBoldItalic(text, offset) ||
               ITALIC_UNDERSCORE_REGEX.findAll(text).any { match ->
                   offset > match.range.first && offset < match.range.last + 1
               } ||
               LEGACY_ITALIC_STAR_REGEX.findAll(text).any { match ->
                   offset > match.range.first && offset < match.range.last + 1
               }
    }

    /**
     * Steps the cursor outside of a bold+italic block if it is right before the closing markers.
     */
    fun stepOutsideBoldItalic(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val cursor = value.selection.min
        if (cursor + 3 <= text.length) {
            val next3 = text.substring(cursor, cursor + 3)
            if (next3 == "_**" || next3 == "**_" || next3 == "***") {
                return TextFieldValue(text, TextRange(cursor + 3))
            }
        }
        return value
    }

    /**
     * Steps the cursor outside of a bold block if it is right before the closing markers.
     */
    fun stepOutsideBold(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val cursor = value.selection.min
        if (cursor + 3 <= text.length) {
            val next3 = text.substring(cursor, cursor + 3)
            if (next3 == "_**" || next3 == "**_" || next3 == "***") {
                return TextFieldValue(text, TextRange(cursor + 3))
            }
        }
        if (cursor + 2 <= text.length && text.substring(cursor, cursor + 2) == "**") {
            return TextFieldValue(text, TextRange(cursor + 2))
        }
        return value
    }

    /**
     * Steps the cursor outside of an italic block if it is right before the closing markers.
     */
    fun stepOutsideItalic(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val cursor = value.selection.min
        if (cursor + 3 <= text.length) {
            val next3 = text.substring(cursor, cursor + 3)
            if (next3 == "_**" || next3 == "**_" || next3 == "***") {
                return TextFieldValue(text, TextRange(cursor + 3))
            }
        }
        if (cursor + 1 <= text.length && text[cursor] == '_') {
            return TextFieldValue(text, TextRange(cursor + 1))
        }
        if (cursor + 1 <= text.length && text[cursor] == '*' &&
            (cursor + 2 > text.length || text[cursor + 1] != '*')
        ) {
            return TextFieldValue(text, TextRange(cursor + 1))
        }
        return value
    }

    /**
     * Handles text typing changes when bold or italic mode is active.
     * When active and typing new characters outside formatting, automatically formats them
     * without displaying raw asterisks to the user or creating ***.
     */
    fun handleFormattingTyping(
        oldValue: TextFieldValue,
        newValue: TextFieldValue,
        isBold: Boolean,
        isItalic: Boolean
    ): TextFieldValue {
        val oldText = oldValue.text
        val newText = newValue.text

        // Case 1: Backspace cleanup of empty formatting markers
        if (newText.length < oldText.length) {
            val cursor = newValue.selection.min
            // Clean up empty **__** or _****_ or legacy ******
            if (cursor >= 3 && cursor + 3 <= newText.length) {
                val sub = newText.substring(cursor - 3, cursor + 3)
                if (sub == "**__**" || sub == "_****_" || sub == "******") {
                    val cleaned = newText.removeRange(cursor - 3, cursor + 3)
                    return TextFieldValue(cleaned, TextRange(cursor - 3))
                }
            }
            // Clean up empty **** (from bold)
            if (cursor >= 2 && cursor + 2 <= newText.length &&
                newText.substring(cursor - 2, cursor + 2) == "****"
            ) {
                val cleaned = newText.removeRange(cursor - 2, cursor + 2)
                return TextFieldValue(cleaned, TextRange(cursor - 2))
            }
            // Clean up empty __ (from italic)
            if (cursor >= 1 && cursor + 1 <= newText.length &&
                newText.substring(cursor - 1, cursor + 1) == "__"
            ) {
                val cleaned = newText.removeRange(cursor - 1, cursor + 1)
                return TextFieldValue(cleaned, TextRange(cursor - 1))
            }
            // Clean up legacy empty ** (from single star italic)
            if (cursor >= 1 && cursor + 1 <= newText.length &&
                newText.substring(cursor - 1, cursor + 1) == "**" &&
                (cursor < 2 || newText[cursor - 2] != '*') &&
                (cursor + 2 > newText.length || newText[cursor + 1] != '*')
            ) {
                val cleaned = newText.removeRange(cursor - 1, cursor + 1)
                return TextFieldValue(cleaned, TextRange(cursor - 1))
            }
            return newValue
        }

        if (!isBold && !isItalic) return newValue

        // Case 2: New text entered
        val oldMin = oldValue.selection.min
        val oldMax = oldValue.selection.max
        if (oldMin != oldMax) return newValue

        val insertedLen = newText.length - oldText.length
        if (insertedLen <= 0) return newValue

        val insertOffset = oldMin
        val insertedText = newText.substring(insertOffset, insertOffset + insertedLen)
        if (insertedText == "\n") return newValue

        val isAlreadyBoldItalic = isOffsetBoldItalic(oldText, insertOffset)
        val isAlreadyBold = isAlreadyBoldItalic || isOffsetBold(oldText, insertOffset)
        val isAlreadyItalic = isAlreadyBoldItalic || isOffsetItalic(oldText, insertOffset)

        if (isBold && isItalic) {
            if (isAlreadyBoldItalic) return newValue
            val prefix = "**_"
            val suffix = "_**"
            val updated = oldText.substring(0, insertOffset) + prefix + insertedText + suffix + oldText.substring(insertOffset)
            val newCursor = insertOffset + prefix.length + insertedText.length
            return TextFieldValue(updated, TextRange(newCursor))
        }

        if (isBold) {
            if (isAlreadyBold) return newValue
            val prefix = "**"
            val suffix = "**"
            val updated = oldText.substring(0, insertOffset) + prefix + insertedText + suffix + oldText.substring(insertOffset)
            val newCursor = insertOffset + prefix.length + insertedText.length
            return TextFieldValue(updated, TextRange(newCursor))
        }

        if (isItalic) {
            if (isAlreadyItalic) return newValue
            val prefix = "_"
            val suffix = "_"
            val updated = oldText.substring(0, insertOffset) + prefix + insertedText + suffix + oldText.substring(insertOffset)
            val newCursor = insertOffset + prefix.length + insertedText.length
            return TextFieldValue(updated, TextRange(newCursor))
        }

        return newValue
    }

    /**
     * Formats sticky note text for card display:
     * - Strips headings (#, ##, ###) and checklist markers ([x], [ ])
     * - Strips bold/italic markers (**_..._**, **...**, _..._, legacy ***...***)
     * - Applies true bold and italic styling
     * - Applies strikethrough for completed checklist items
     * - Highlights search query matches
     */
    fun formatCardText(
        text: String,
        searchQuery: String = "",
        ink: Color = Color.White,
        paper: Color = Color.Transparent,
        accent: Color = RecallDefaultAccent,
    ): AnnotatedString {
        if (text.isBlank()) return AnnotatedString("")

        val lines = text.lines()
        val spans = mutableListOf<StyledSpan>()
        val finalString = StringBuilder()

        lines.forEachIndexed { index, line ->
            if (index > 0) {
                finalString.append("\n")
            }
            val lineStartOffset = finalString.length

            val isChecklist = StickyListFormatter.isChecklistLine(line)
            val isChecked = isChecklist && StickyListFormatter.isChecklistChecked(line)

            val rawContent = when {
                isChecklist -> {
                    val match = StickyListFormatter.CHECKBOX_REGEX.find(line)
                    val afterBox = if (match != null) line.substring(match.range.last + 1) else line
                    if (isChecked) "☑ $afterBox" else "☐ $afterBox"
                }
                line.startsWith("### ") -> line.removePrefix("### ")
                line.startsWith("## ") -> line.removePrefix("## ")
                line.startsWith("# ") -> line.removePrefix("# ")
                else -> line
            }

            val isHeading = line.startsWith("#")

            var lastIdx = 0
            val lineBuilder = StringBuilder()
            val matches = COMBINED_MARKDOWN_REGEX.findAll(rawContent).toList()

            for (match in matches) {
                if (match.range.first > lastIdx) {
                    lineBuilder.append(rawContent.substring(lastIdx, match.range.first))
                }
                val g1 = match.groups[1]?.value
                val g2 = match.groups[2]?.value
                val g3 = match.groups[3]?.value
                val g4 = match.groups[4]?.value
                val g5 = match.groups[5]?.value
                val g6 = match.groups[6]?.value

                val inner = g1 ?: g2 ?: g3 ?: g4 ?: g5 ?: g6 ?: match.value
                val isB = (g1 != null || g2 != null || g3 != null || g4 != null || isHeading)
                val isI = (g1 != null || g2 != null || g3 != null || g5 != null || g6 != null)

                val spanStart = lineStartOffset + lineBuilder.length
                lineBuilder.append(inner)
                val spanEnd = lineStartOffset + lineBuilder.length

                spans.add(StyledSpan(spanStart, spanEnd, isBold = isB, isItalic = isI))
                lastIdx = match.range.last + 1
            }

            if (lastIdx < rawContent.length) {
                val remaining = rawContent.substring(lastIdx)
                val spanStart = lineStartOffset + lineBuilder.length
                lineBuilder.append(remaining)
                val spanEnd = lineStartOffset + lineBuilder.length
                if (isHeading) {
                    spans.add(StyledSpan(spanStart, spanEnd, isBold = true))
                }
            }

            finalString.append(lineBuilder)
            val lineEndOffset = finalString.length

            if (isChecked) {
                spans.add(StyledSpan(lineStartOffset, lineEndOffset, isStrikethrough = true))
            }
        }

        val renderedText = finalString.toString()
        val builder = AnnotatedString.Builder(renderedText)

        // Default text color
        builder.addStyle(SpanStyle(color = ink), 0, renderedText.length)

        // Apply spans
        for (span in spans) {
            val safeStart = span.start.coerceIn(0, renderedText.length)
            val safeEnd = span.end.coerceIn(safeStart, renderedText.length)
            if (safeStart < safeEnd) {
                if (span.isBold && span.isItalic) {
                    builder.addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic), safeStart, safeEnd)
                } else if (span.isBold) {
                    builder.addStyle(SpanStyle(fontWeight = FontWeight.Bold), safeStart, safeEnd)
                } else if (span.isItalic) {
                    builder.addStyle(SpanStyle(fontStyle = FontStyle.Italic), safeStart, safeEnd)
                }
                if (span.isStrikethrough) {
                    builder.addStyle(
                        SpanStyle(textDecoration = TextDecoration.LineThrough, color = ink.copy(alpha = 0.55f)),
                        safeStart, safeEnd
                    )
                }
            }
        }

        // Apply search query highlighting
        if (searchQuery.isNotBlank()) {
            val terms = searchQuery.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
            for (term in terms) {
                var index = renderedText.indexOf(term, ignoreCase = true)
                while (index >= 0) {
                    builder.addStyle(
                        SpanStyle(
                            color = paper,
                            background = accent.copy(alpha = 0.40f),
                            fontWeight = FontWeight.Bold
                        ),
                        index,
                        (index + term.length).coerceAtMost(renderedText.length)
                    )
                    index = renderedText.indexOf(term, index + term.length, ignoreCase = true)
                }
            }
        }

        return builder.toAnnotatedString()
    }

    /**
     * Validates that a string is a safe, valid web URL (http/https scheme only, no javascript/file schemes).
     */
    fun isValidWebUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.startsWith("javascript:", ignoreCase = true) ||
            trimmed.startsWith("file:", ignoreCase = true) ||
            trimmed.startsWith("content:", ignoreCase = true)
        ) {
            return false
        }
        val withScheme = if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            "https://$trimmed"
        } else trimmed

        val androidMatch = runCatching {
            Patterns.WEB_URL?.matcher(withScheme)?.matches()
        }.getOrNull()
        if (androidMatch == true) return true

        return WEB_URL_REGEX.matches(withScheme)
    }

    /**
     * Validates that a string contains a valid phone number (exactly 10 digits or starting with +91 followed by 10 digits).
     */
    fun isValidPhoneNumber(raw: String): Boolean {
        val trimmed = raw.trim()
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (trimmed.startsWith("+91")) {
            return digitsOnly.length == 12 && digitsOnly.startsWith("91")
        }
        return digitsOnly.length == 10
    }

    /**
     * Safely opens a web URL using Intent.ACTION_VIEW, ensuring http/https scheme.
     */
    fun openWebLink(context: Context, url: String): Boolean = runCatching {
        val trimmed = url.trim()
        val safeUri = if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            Uri.parse("https://$trimmed")
        } else {
            Uri.parse(trimmed)
        }
        val scheme = safeUri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return false
        val intent = Intent(Intent.ACTION_VIEW, safeUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    /**
     * Safely opens the system dialer with the phone number pre-filled.
     * Uses Intent.ACTION_DIAL so that a call is NEVER placed automatically without user consent.
     */
    fun dialPhoneNumber(context: Context, phone: String): Boolean = runCatching {
        val clean = phone.trim().filter { it.isDigit() || it == '+' }
        if (clean.isEmpty()) return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(clean)}")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private val WEB_URL_REGEX = Regex("""(?:https?://|www\.)[a-zA-Z0-9.\-_]+(?::\d+)?(?:/[^\s]*)?""", RegexOption.IGNORE_CASE)
    private val PHONE_REGEX = Regex("""(?:\+91[\s\-]?)?\b\d{5}[\s\-]?\d{5}\b|(?:\+91[\s\-]?)?\b\d{10}\b|\+91[\s\-]?\d{10}\b""")

    /**
     * Extracts distinct web URLs present in the given text.
     */
    fun extractWebUrls(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val urlRanges: List<Pair<Int, Int>> = runCatching {
            val matcher = Patterns.WEB_URL?.matcher(text) ?: return@runCatching emptyList()
            val list = mutableListOf<Pair<Int, Int>>()
            while (matcher.find()) {
                list.add(matcher.start() to matcher.end())
            }
            list
        }.getOrNull().takeUnless { it.isNullOrEmpty() }
            ?: WEB_URL_REGEX.findAll(text).map { it.range.first to (it.range.last + 1) }.toList()

        return urlRanges.mapNotNull { (start, end) ->
            val candidate = text.substring(start, end).trim().trimEnd('.', ',', ';', ':', '!', '?', ')')
            if (isValidWebUrl(candidate)) candidate else null
        }.distinct()
    }

    /**
     * Extracts distinct phone numbers present in the given text.
     */
    fun extractPhoneNumbers(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val phoneRanges: List<Pair<Int, Int>> = runCatching {
            val matcher = Patterns.PHONE?.matcher(text) ?: return@runCatching emptyList()
            val list = mutableListOf<Pair<Int, Int>>()
            while (matcher.find()) {
                list.add(matcher.start() to matcher.end())
            }
            list
        }.getOrNull().takeUnless { it.isNullOrEmpty() }
            ?: PHONE_REGEX.findAll(text).map { it.range.first to (it.range.last + 1) }.toList()

        return phoneRanges.mapNotNull { (start, end) ->
            val candidate = text.substring(start, end).trim().trimEnd('.', ',', ';', ':', '!', '?')
            if (isValidPhoneNumber(candidate)) candidate else null
        }.distinct()
    }

    /**
     * Visual transformation for the sticky note editor that formats:
     * - Headings (# Heading)
     * - Bold (**text**)
     * - Italic (_text_)
     * - Bold+Italic (**_text_**)
     * - Completed checklist items ([x] with strikethrough)
     * - Safe web URLs and phone numbers (underlined with accent color)
     */
    class StickyRichTextVisualTransformation(
        private val ink: Color = Color.White,
        private val accent: Color = RecallDefaultAccent,
    ) : VisualTransformation {
        override fun filter(text: AnnotatedString): TransformedText {
            val raw = text.text
            val annotated = buildAnnotatedString {
                append(raw)

                // 1. Headings (# Heading)
                HEADING_REGEX.findAll(raw).forEach { match ->
                    val range = match.range
                    val marker = match.groupValues[1]
                    val markerEnd = (range.first + marker.length + 1).coerceAtMost(raw.length)
                    addStyle(
                        SpanStyle(color = Color.Transparent, fontSize = 20.sp),
                        range.first, markerEnd
                    )
                    addStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = ink
                        ),
                        markerEnd, range.last + 1
                    )
                }

                // 2. Bold+Italic (**_text_**)
                BOLD_ITALIC_UNDERSCORE_REGEX.findAll(raw).forEach { match ->
                    val range = match.range
                    val start = range.first
                    val end = range.last + 1
                    addStyle(SpanStyle(color = Color.Transparent), start, start + 3)
                    addStyle(SpanStyle(color = Color.Transparent), end - 3, end)
                    addStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                        start + 3, end - 3
                    )
                }

                // 3. Bold+Italic (_**text**_)
                ITALIC_BOLD_UNDERSCORE_REGEX.findAll(raw).forEach { match ->
                    val range = match.range
                    val start = range.first
                    val end = range.last + 1
                    addStyle(SpanStyle(color = Color.Transparent), start, start + 3)
                    addStyle(SpanStyle(color = Color.Transparent), end - 3, end)
                    addStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                        start + 3, end - 3
                    )
                }

                // 4. Legacy Bold+Italic (***text***)
                LEGACY_BOLD_ITALIC_REGEX.findAll(raw).forEach { match ->
                    val range = match.range
                    val start = range.first
                    val end = range.last + 1
                    addStyle(SpanStyle(color = Color.Transparent), start, start + 3)
                    addStyle(SpanStyle(color = Color.Transparent), end - 3, end)
                    addStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                        start + 3, end - 3
                    )
                }

                // 5. Bold (**text**)
                BOLD_REGEX.findAll(raw).forEach { match ->
                    val range = match.range
                    val start = range.first
                    val end = range.last + 1
                    addStyle(SpanStyle(color = Color.Transparent), start, start + 2)
                    addStyle(SpanStyle(color = Color.Transparent), end - 2, end)
                    addStyle(
                        SpanStyle(fontWeight = FontWeight.Bold),
                        start + 2, end - 2
                    )
                }

                // 6. Italic (_text_)
                ITALIC_UNDERSCORE_REGEX.findAll(raw).forEach { match ->
                    val range = match.range
                    val start = range.first
                    val end = range.last + 1
                    addStyle(SpanStyle(color = Color.Transparent), start, start + 1)
                    addStyle(SpanStyle(color = Color.Transparent), end - 1, end)
                    addStyle(
                        SpanStyle(fontStyle = FontStyle.Italic),
                        start + 1, end - 1
                    )
                }

                // 7. Legacy Italic (*text*)
                LEGACY_ITALIC_STAR_REGEX.findAll(raw).forEach { match ->
                    val range = match.range
                    val start = range.first
                    val end = range.last + 1
                    addStyle(SpanStyle(color = Color.Transparent), start, start + 1)
                    addStyle(SpanStyle(color = Color.Transparent), end - 1, end)
                    addStyle(
                        SpanStyle(fontStyle = FontStyle.Italic),
                        start + 1, end - 1
                    )
                }

                // 8. Completed Checklists ([x] or [X] with strikethrough, transparent prefix)
                val lines = raw.split('\n')
                var lineOffset = 0
                for (line in lines) {
                    val match = StickyListFormatter.CHECKBOX_REGEX.find(line)
                    if (match != null) {
                        val prefixLen = match.value.length
                        addStyle(
                            SpanStyle(color = Color.Transparent),
                            lineOffset, (lineOffset + prefixLen).coerceAtMost(raw.length)
                        )
                        if (StickyListFormatter.isChecklistChecked(line)) {
                            addStyle(
                                SpanStyle(
                                    textDecoration = TextDecoration.LineThrough,
                                    color = ink.copy(alpha = 0.5f)
                                ),
                                (lineOffset + prefixLen).coerceAtMost(raw.length), lineOffset + line.length
                            )
                        }
                    }
                    lineOffset += line.length + 1
                }

                // 9. Web URLs (underline + link accent)
                val urlRanges: List<Pair<Int, Int>> = runCatching {
                    val matcher = Patterns.WEB_URL?.matcher(raw) ?: return@runCatching emptyList()
                    val list = mutableListOf<Pair<Int, Int>>()
                    while (matcher.find()) {
                        list.add(matcher.start() to matcher.end())
                    }
                    list
                }.getOrNull().takeUnless { it.isNullOrEmpty() }
                    ?: WEB_URL_REGEX.findAll(raw).map { it.range.first to (it.range.last + 1) }.toList()

                urlRanges.forEach { (start, end) ->
                    val candidate = raw.substring(start, end)
                    if (isValidWebUrl(candidate)) {
                        addStyle(
                            SpanStyle(
                                color = accent,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            ),
                            start, end
                        )
                    }
                }

                // 10. Phone Numbers (underline + link accent)
                val phoneRanges: List<Pair<Int, Int>> = runCatching {
                    val matcher = Patterns.PHONE?.matcher(raw) ?: return@runCatching emptyList()
                    val list = mutableListOf<Pair<Int, Int>>()
                    while (matcher.find()) {
                        list.add(matcher.start() to matcher.end())
                    }
                    list
                }.getOrNull().takeUnless { it.isNullOrEmpty() }
                    ?: PHONE_REGEX.findAll(raw).map { it.range.first to (it.range.last + 1) }.toList()

                phoneRanges.forEach { (start, end) ->
                    val candidate = raw.substring(start, end)
                    if (isValidPhoneNumber(candidate)) {
                        addStyle(
                            SpanStyle(
                                color = accent,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            ),
                            start, end
                        )
                    }
                }
            }

            return TransformedText(annotated, OffsetMapping.Identity)
        }
    }

    private fun computeLineOffsets(lines: List<String>): IntArray {
        val offsets = IntArray(lines.size)
        var running = 0
        for (i in lines.indices) {
            offsets[i] = running
            running += lines[i].length + 1
        }
        return offsets
    }

    private fun findLineIndex(offset: Int, offsets: IntArray, lines: List<String>): Int {
        for (i in lines.indices.reversed()) {
            if (offset >= offsets[i]) return i
        }
        return 0
    }
}
