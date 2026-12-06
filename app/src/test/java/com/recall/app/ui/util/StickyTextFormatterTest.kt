package com.recall.app.ui.util

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickyTextFormatterTest {

    @Test
    fun bold_withSelection_wrapsSelection() {
        val input = TextFieldValue("Hello world", TextRange(6, 11))
        val result = StickyTextFormatter.applyBold(input)
        assertEquals("Hello **world**", result.text)
        assertEquals(6, result.selection.min)
        assertEquals(15, result.selection.max)
    }

    @Test
    fun bold_noSelection_doesNotInsertMarkers() {
        val input = TextFieldValue("Hello ", TextRange(6))
        val result = StickyTextFormatter.applyBold(input)
        assertEquals("Hello ", result.text)
        assertEquals(6, result.selection.min)
    }

    @Test
    fun italic_noSelection_doesNotInsertMarkers() {
        val input = TextFieldValue("Idea ", TextRange(5))
        val result = StickyTextFormatter.applyItalic(input)
        assertEquals("Idea ", result.text)
        assertEquals(5, result.selection.min)
    }

    @Test
    fun handleFormattingTyping_boldActive_wrapsTypedText() {
        val old = TextFieldValue("Hello ", TextRange(6))
        val next = TextFieldValue("Hello w", TextRange(7))
        val result = StickyTextFormatter.handleFormattingTyping(old, next, isBold = true, isItalic = false)
        assertEquals("Hello **w**", result.text)
        assertEquals(9, result.selection.min) // inside ** before closing **
    }

    @Test
    fun stepOutsideBold_stepsPastClosingAsterisks() {
        val input = TextFieldValue("Hello **world**", TextRange(13)) // right before closing **
        val stepped = StickyTextFormatter.stepOutsideBold(input)
        assertEquals(15, stepped.selection.min) // after closing **
    }

    @Test
    fun italic_withSelection_wrapsSelectionInUnderscore() {
        val input = TextFieldValue("Quick idea", TextRange(0, 5))
        val result = StickyTextFormatter.applyItalic(input)
        assertEquals("_Quick_ idea", result.text)
        assertEquals(0, result.selection.min)
        assertEquals(7, result.selection.max)
    }

    @Test
    fun heading_togglesHeadingOnCurrentLine() {
        val input = TextFieldValue("Meeting Notes", TextRange(5))
        val withH1 = StickyTextFormatter.applyHeading(input)
        assertEquals("# Meeting Notes", withH1.text)

        val withoutHeading = StickyTextFormatter.applyHeading(withH1)
        assertEquals("Meeting Notes", withoutHeading.text)
    }

    @Test
    fun urlValidation_detectsSafeWebLinks() {
        assertTrue(StickyTextFormatter.isValidWebUrl("https://example.com"))
        assertTrue(StickyTextFormatter.isValidWebUrl("http://sub.domain.org/path?arg=1#top"))
        assertFalse(StickyTextFormatter.isValidWebUrl("javascript:alert(1)"))
        assertFalse(StickyTextFormatter.isValidWebUrl("not a url"))
    }

    @Test
    fun phoneValidation_detectsPhoneNumbers() {
        assertTrue(StickyTextFormatter.isValidPhoneNumber("+91 9876543210"))
        assertTrue(StickyTextFormatter.isValidPhoneNumber("+91-98765-43210"))
        assertTrue(StickyTextFormatter.isValidPhoneNumber("9876543210"))
        assertTrue(StickyTextFormatter.isValidPhoneNumber("98765 43210"))
        assertFalse(StickyTextFormatter.isValidPhoneNumber("+1 555-123-4567"))
        assertFalse(StickyTextFormatter.isValidPhoneNumber("123"))
        assertFalse(StickyTextFormatter.isValidPhoneNumber("1234567"))
        assertFalse(StickyTextFormatter.isValidPhoneNumber("abc-defg"))
    }

    @Test
    fun visualTransformation_preservesCharacterCountAndIdentityMapping() {
        val text = "Line 1\n# Heading\n**Bold** and _Italic_ and **_Both_**\n[x] Done item\nhttps://recall.app\n"
        val transformation = StickyTextFormatter.StickyRichTextVisualTransformation(ink = androidx.compose.ui.graphics.Color.White)
        val transformed = transformation.filter(androidx.compose.ui.text.AnnotatedString(text))

        assertEquals(text.length, transformed.text.length)
        assertEquals(5, transformed.offsetMapping.originalToTransformed(5))
        assertEquals(5, transformed.offsetMapping.transformedToOriginal(5))
    }

    @Test
    fun extractWebUrls_extractsUrlsFromText() {
        val text = "Visit https://recall.app or http://example.com/test?q=1 for more details."
        val urls = StickyTextFormatter.extractWebUrls(text)
        assertEquals(listOf("https://recall.app", "http://example.com/test?q=1"), urls)
    }

    @Test
    fun extractPhoneNumbers_extractsPhonesFromText() {
        val text = "Call +91 9876543210 or 9123456789 or 12345 today."
        val phones = StickyTextFormatter.extractPhoneNumbers(text)
        assertTrue(phones.contains("+91 9876543210"))
        assertTrue(phones.contains("9123456789"))
        assertFalse(phones.contains("12345"))
    }

    @Test
    fun boldAndItalic_combined_togglesSeamlesslyWithoutTripleAsterisks() {
        // 1. Select text, apply bold
        val plain = TextFieldValue("Hello world", TextRange(6, 11))
        val bold = StickyTextFormatter.applyBold(plain)
        assertEquals("Hello **world**", bold.text)

        // 2. While bold is selected, apply italic -> becomes **_world_** (NEVER ***world***)
        val boldItalic = StickyTextFormatter.applyItalic(bold)
        assertEquals("Hello **_world_**", boldItalic.text)
        assertFalse(boldItalic.text.contains("***"))

        // 3. Un-italic -> becomes **world**
        val unItalic = StickyTextFormatter.applyItalic(boldItalic)
        assertEquals("Hello **world**", unItalic.text)

        // 4. Un-bold -> becomes world
        val unBold = StickyTextFormatter.applyBold(unItalic)
        assertEquals("Hello world", unBold.text)
    }

    @Test
    fun italicThenBold_combined_togglesSeamlesslyWithoutTripleAsterisks() {
        // 1. Select text, apply italic
        val plain = TextFieldValue("Hello world", TextRange(6, 11))
        val italic = StickyTextFormatter.applyItalic(plain)
        assertEquals("Hello _world_", italic.text)

        // 2. While italic is selected, apply bold -> becomes **_world_** (NEVER ***world***)
        val boldItalic = StickyTextFormatter.applyBold(italic)
        assertEquals("Hello **_world_**", boldItalic.text)
        assertFalse(boldItalic.text.contains("***"))

        // 3. Un-bold -> becomes _world_
        val unBold = StickyTextFormatter.applyBold(boldItalic)
        assertEquals("Hello _world_", unBold.text)

        // 4. Un-italic -> becomes world
        val unItalic = StickyTextFormatter.applyItalic(unBold)
        assertEquals("Hello world", unItalic.text)
    }

    @Test
    fun multiLine_italicOnLine1_boldOnLine2_doesNotCrossNewlines() {
        val text = "_Test_\n**Bold**"
        // Cursor on line 2 inside bold
        assertTrue(StickyTextFormatter.isOffsetBold(text, 9))
        assertFalse(StickyTextFormatter.isOffsetItalic(text, 9))

        // Cursor on line 1 inside italic
        assertFalse(StickyTextFormatter.isOffsetBold(text, 2))
        assertTrue(StickyTextFormatter.isOffsetItalic(text, 2))
    }

    @Test
    fun handleFormattingTyping_bothBoldAndItalicActive_wrapsWithoutTripleAsterisk() {
        val old = TextFieldValue("Note: ", TextRange(6))
        val next = TextFieldValue("Note: A", TextRange(7))
        val result = StickyTextFormatter.handleFormattingTyping(old, next, isBold = true, isItalic = true)
        assertEquals("Note: **_A_**", result.text)
        assertFalse(result.text.contains("***"))
        assertEquals(10, result.selection.min) // inside **_ before closing _**

        // Next character should not add more asterisks
        val old2 = result
        val next2 = TextFieldValue("Note: **_AB_**", TextRange(11))
        val result2 = StickyTextFormatter.handleFormattingTyping(old2, next2, isBold = true, isItalic = true)
        assertEquals("Note: **_AB_**", result2.text)
    }

    @Test
    fun handleFormattingTyping_backspaceCleansUpEmptyFormattingMarkers() {
        val old = TextFieldValue("**_A_**", TextRange(4))
        val next = TextFieldValue("**__**", TextRange(3))
        val result = StickyTextFormatter.handleFormattingTyping(old, next, isBold = true, isItalic = true)
        assertEquals("", result.text)
        assertEquals(0, result.selection.min)
    }

    @Test
    fun formatCardText_stripsMarkersAndAppliesStyles() {
        val raw = "Hello **world** and _italic_ and **_both_**!"
        val formatted = StickyTextFormatter.formatCardText(raw)
        assertEquals("Hello world and italic and both!", formatted.text)
        assertFalse(formatted.text.contains("*"))
        assertFalse(formatted.text.contains("_"))

        // Verify span styles exist
        val styles = formatted.spanStyles
        assertTrue(styles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(styles.any { it.item.fontStyle == FontStyle.Italic })
    }

    @Test
    fun formatCardText_handlesChecklistsAndHeadings() {
        val raw = "# Title\n- [x] Done\n- [ ] Pending"
        val formatted = StickyTextFormatter.formatCardText(raw)
        assertTrue(formatted.text.startsWith("Title\n☑ Done\n☐ Pending"))

        val styles = formatted.spanStyles
        assertTrue(styles.any { it.item.textDecoration == TextDecoration.LineThrough })
    }
}
