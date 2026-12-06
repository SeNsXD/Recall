package com.recall.app.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureParserTest {

    @Test
    fun cleanHtml_stripsHtmlTagsAndConvertsBreaks() {
        val html = "<p>Hello <b>World</b></p><br/>Check this out &amp; enjoy &lt;3"
        val cleaned = CaptureParser.cleanHtml(html)
        assertEquals("Hello World\n\nCheck this out & enjoy <3", cleaned)
    }

    @Test
    fun cleanHtml_handlesEntitiesProperly() {
        val html = "Price &quot;100&quot; &amp; &apos;discount&apos; &#39;free&#39;&nbsp;now"
        val cleaned = CaptureParser.cleanHtml(html)
        assertEquals("Price \"100\" & 'discount' 'free' now", cleaned)
    }

    @Test
    fun isUrlText_detectsStandardUrls() {
        assertTrue(ParsedCapture.isUrlText("https://example.com"))
        assertTrue(ParsedCapture.isUrlText("http://sub.domain.org/path?q=1#ref"))
        assertFalse(ParsedCapture.isUrlText("Hello https://example.com"))
        assertFalse(ParsedCapture.isUrlText("Just a note"))
    }

    @Test
    fun extractDomain_extractsCleanDomainNames() {
        assertEquals("github.com", ParsedCapture.extractDomain("https://github.com/SeNsXD/recall"))
        assertEquals("nytimes.com", ParsedCapture.extractDomain("http://www.nytimes.com/article/123"))
        assertEquals("sub.domain.co.uk", ParsedCapture.extractDomain("https://sub.domain.co.uk/path"))
        assertNull(ParsedCapture.extractDomain("invalid-url"))
    }

    @Test
    fun parsedCapture_plainText_suggestsNoteAndTitle() {
        val capture = ParsedCapture(
            text = "Meeting with Sarah tomorrow at 10 AM regarding project architecture",
            subject = null,
            mediaItems = emptyList()
        )
        assertTrue(capture.hasText)
        assertFalse(capture.hasMedia)
        assertFalse(capture.isUrl)
        assertEquals(listOf(CaptureDestination.SHARED_VAULT), capture.availableDestinations)
        assertEquals(CaptureDestination.SHARED_VAULT, capture.defaultDestination)
        assertEquals("Meeting with Sarah tomorrow at 10 AM regarding project architecture", capture.suggestedTitle)
    }

    @Test
    fun parsedCapture_urlWithSubject_usesSubjectAsTitle() {
        val capture = ParsedCapture(
            text = "https://android.com/new-features",
            subject = "Android 15 Features",
            mediaItems = emptyList()
        )
        assertTrue(capture.isUrl)
        assertEquals("Android 15 Features", capture.suggestedTitle)
        assertEquals(CaptureDestination.SHARED_VAULT, capture.defaultDestination)
    }

    @Test
    fun parsedCapture_urlWithoutSubject_usesDomainAsTitle() {
        val capture = ParsedCapture(
            text = "https://www.theverge.com/tech-news-article-slug",
            subject = null,
            mediaItems = emptyList()
        )
        assertTrue(capture.isUrl)
        assertEquals("theverge.com", capture.suggestedTitle)
    }

    @Test
    fun parsedCapture_singleImage_offersSnapTextNoteAndFiles() {
        val item = CaptureMediaItem(
            uri = null,
            displayName = "receipt_october.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 204850
        )
        val capture = ParsedCapture(
            text = null,
            subject = null,
            mediaItems = listOf(item)
        )
        assertTrue(capture.isSingleImage)
        assertFalse(capture.isMultipleImages)
        assertFalse(capture.isDocument)
        assertEquals(
            listOf(CaptureDestination.SHARED_VAULT),
            capture.availableDestinations
        )
        assertEquals(CaptureDestination.SHARED_VAULT, capture.defaultDestination)
        assertEquals("receipt_october", capture.suggestedTitle)
    }

    @Test
    fun parsedCapture_multipleImages_offersNoteAndFiles() {
        val items = listOf(
            CaptureMediaItem(uri = null, displayName = "page1.png", mimeType = "image/png"),
            CaptureMediaItem(uri = null, displayName = "page2.png", mimeType = "image/png")
        )
        val capture = ParsedCapture(
            text = "Notes from whiteboard",
            subject = null,
            mediaItems = items
        )
        assertTrue(capture.isMultipleImages)
        assertFalse(capture.isSingleImage)
        assertEquals(
            listOf(CaptureDestination.SHARED_VAULT),
            capture.availableDestinations
        )
        assertEquals(CaptureDestination.SHARED_VAULT, capture.defaultDestination)
        assertEquals("Notes from whiteboard", capture.suggestedTitle)
    }

    @Test
    fun parsedCapture_documentPdf_offersFilesDestination() {
        val item = CaptureMediaItem(
            uri = null,
            displayName = "contract_signed.pdf",
            mimeType = "application/pdf",
            sizeBytes = 1048576
        )
        val capture = ParsedCapture(
            text = null,
            subject = null,
            mediaItems = listOf(item)
        )
        assertTrue(capture.isDocument)
        assertFalse(capture.isSingleImage)
        assertEquals(listOf(CaptureDestination.SHARED_VAULT), capture.availableDestinations)
        assertEquals(CaptureDestination.SHARED_VAULT, capture.defaultDestination)
        assertEquals("contract_signed", capture.suggestedTitle)
    }

    @Test
    fun parsedCapture_empty_hasNoDestinations() {
        val capture = ParsedCapture()
        assertTrue(capture.isEmpty)
        assertTrue(capture.availableDestinations.isEmpty())
        assertEquals("Captured Note", capture.suggestedTitle)
    }
}
