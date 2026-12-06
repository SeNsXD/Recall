package com.recall.app.data

import com.recall.app.data.local.FileItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileIndexSearchTest {

    @Test
    fun extractSnippetFindsTermAndExtractsWindow() {
        val pageText = "This agreement is entered into between party A and party B. The insurance policy number is POL-998877 and covers all accidental damage."
        val snippet = RecallSearch.extractSnippet(pageText, "policy number")

        assertTrue("Snippet must contain term", snippet.contains("policy number"))
        assertTrue("Snippet must contain surrounding value", snippet.contains("POL-998877"))
    }

    @Test
    fun fileResultSupportsSnippetAndPage() {
        val fileEntity = FileItemEntity(
            id = 1,
            displayName = "Insurance.pdf",
            title = "Car Insurance",
            description = "Auto coverage policy",
            mimeType = "application/pdf",
            filePath = "files/insurance.pdf",
            sizeBytes = 2048,
            createdAt = 1000L
        )

        val bodyMatch = RecallSearchResult.FileResult(
            file = fileEntity,
            snippet = "Policy number: POL-998877",
            matchedPage = 3,
            isBodyMatch = true
        )

        assertEquals("file-1", bodyMatch.key)
        assertEquals(3, bodyMatch.matchedPage)
        assertEquals("Policy number: POL-998877", bodyMatch.snippet)
        assertTrue(bodyMatch.isBodyMatch)
    }
}
