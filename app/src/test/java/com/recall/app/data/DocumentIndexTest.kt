package com.recall.app.data

import com.recall.app.data.local.DocumentIndexEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentIndexTest {

    @Test
    fun documentIndexEntity_creationAndPageOrdering() {
        val page1 = DocumentIndexEntity(fileId = 100L, pageNumber = 1, extractedText = "Contract terms and conditions")
        val page2 = DocumentIndexEntity(fileId = 100L, pageNumber = 2, extractedText = "Signatures and dates")

        assertEquals(100L, page1.fileId)
        assertEquals(1, page1.pageNumber)
        assertEquals(2, page2.pageNumber)
        assertTrue(page1.extractedText.contains("Contract"))
    }

    @Test
    fun documentIndexer_constants_enforceSafetyLimits() {
        // Enforce maximum page limits and file size to avoid OOM
        assertTrue(DocumentIndexer.MAX_PDF_PAGES <= 50)
        assertTrue(DocumentIndexer.MAX_DOCUMENT_SIZE_BYTES <= 50L * 1024L * 1024L)
        assertTrue(DocumentIndexer.RENDER_MAX_WIDTH <= 1920)
    }

    @Test
    fun documentSearchMatch_formatting() {
        val match = DocumentSearchMatch(fileId = 100L, pageNumber = 3, matchedSnippet = "...monthly fee of $25...")
        assertEquals(100L, match.fileId)
        assertEquals(3, match.pageNumber)
        assertTrue(match.matchedSnippet.contains("$25"))
    }
}
