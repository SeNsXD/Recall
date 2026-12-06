package com.recall.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class RecallFilePreviewKindTest {
    @Test
    fun identifiesImagePdfAndTextFromMimeOrExtension() {
        assertEquals(RecallFilePreviewKind.IMAGE, recallFilePreviewKind("image/jpeg", "passport.jpg"))
        assertEquals(RecallFilePreviewKind.PDF, recallFilePreviewKind(null, "receipt.pdf"))
        assertEquals(RecallFilePreviewKind.TEXT, recallFilePreviewKind("text/plain", "notes.txt"))
    }

    @Test
    fun keepsUnsupportedBinaryTypesOnTheExistingFallbackPath() {
        assertEquals(RecallFilePreviewKind.OTHER, recallFilePreviewKind("application/octet-stream", "archive.bin"))
    }
}
