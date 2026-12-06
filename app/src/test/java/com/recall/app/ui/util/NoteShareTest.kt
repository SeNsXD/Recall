package com.recall.app.ui.util

import com.recall.app.data.local.MemoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteShareTest {

    @Test
    fun textOnlyNoteHasNoImagesForPdf() {
        val note = MemoryEntity(
            id = 1L,
            title = "Text Note",
            note = "Plain text body",
            createdAt = 1000L,
            updatedAt = 1000L,
            imagePath = null,
            imagePaths = null,
        )
        assertTrue(note.images().isEmpty())
    }

    @Test
    fun noteWithImagesRequiresPdfSharing() {
        val note = MemoryEntity(
            id = 2L,
            title = "Photo Note",
            note = "Check this out",
            createdAt = 1000L,
            updatedAt = 1000L,
            imagePath = "thing_photos/photo.jpg",
            imagePaths = """["thing_photos/photo.jpg"]""",
        )
        assertFalse(note.images().isEmpty())
        assertEquals(listOf("thing_photos/photo.jpg"), note.images())
    }

    @Test
    fun pdfConstantsAreStandardA4() {
        assertEquals(595, NotePdfGenerator.PAGE_WIDTH)
        assertEquals(842, NotePdfGenerator.PAGE_HEIGHT)
        assertEquals(40, NotePdfGenerator.MARGIN)
        assertEquals(515, NotePdfGenerator.PRINTABLE_WIDTH)
    }
}
