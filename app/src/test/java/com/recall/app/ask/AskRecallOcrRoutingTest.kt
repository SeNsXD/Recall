package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class AskRecallOcrRoutingTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-03T06:30:15Z"), ZoneId.of("Asia/Kolkata"))

    @Test
    fun recognizesImageTextExtractionPhrasesWithoutSearching() {
        listOf(
            "Extract text from this image",
            "Extract text from the attached image",
            "Extract text from latest screenshot",
            "Read the text in this screenshot",
            "Get all the text from this picture",
        ).forEach { phrase ->
            assertEquals(AskRecallIntent.ExtractImageText, AskRecallIntentRouter.route(phrase, emptyList(), clock))
        }
    }

    @Test
    fun extractionUsesAttachedImageAndRejectsUnsupportedAttachmentTypes() {
        val phrase = "Read the text in this screenshot"
        val image = AskRecallIntentRouter.route(phrase, emptyList(), clock,
            AttachmentContext("photo.png", "image/png"))
        val pdf = AskRecallIntentRouter.route(phrase, emptyList(), clock,
            AttachmentContext("document.pdf", "application/pdf"))
        val vault = AskRecallIntentRouter.route("Extract text from this image of my passwords", emptyList(), clock,
            AttachmentContext("photo.png", "image/png"))

        assertEquals(AskRecallIntent.ExtractImageText, image)
        assertTrue(pdf is AskRecallIntent.Unknown)
        assertEquals(AskRecallIntent.Password, vault)
    }

    @Test
    fun ordinaryNoteSearchIsNotAnOcrRequest() {
        val intent = AskRecallIntentRouter.route("Find text in my notes", emptyList(), clock)

        assertTrue(intent is AskRecallIntent.Search)
    }
}
