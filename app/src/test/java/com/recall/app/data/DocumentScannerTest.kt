package com.recall.app.data

import com.recall.app.ui.components.PdfPageSize
import com.recall.app.ui.components.PdfQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentScannerTest {

    @Test
    fun documentCorners_fullImage_and_defaultInset() {
        val full = DocumentCorners.fullImage()
        assertTrue(full.isFullImage())
        assertEquals(0f, full.topLeft.x, 0.001f)
        assertEquals(0f, full.topLeft.y, 0.001f)
        assertEquals(1f, full.bottomRight.x, 0.001f)
        assertEquals(1f, full.bottomRight.y, 0.001f)

        val inset = DocumentCorners.defaultInset()
        assertFalse(inset.isFullImage())
        assertEquals(0.05f, inset.topLeft.x, 0.001f)
        assertEquals(0.95f, inset.bottomRight.x, 0.001f)
    }

    @Test
    fun documentCorners_copyWithOffset_clampsCoordinates() {
        val corners = DocumentCorners.defaultInset()
        val clamped = corners.copyWithOffset(CornerId.TOP_LEFT, -0.5f, 1.8f)

        assertEquals(0f, clamped.topLeft.x, 0.001f)
        assertEquals(1f, clamped.topLeft.y, 0.001f)
    }

    @Test
    fun documentFilter_labels() {
        assertEquals("Original", DocumentFilter.ORIGINAL.label)
        assertEquals("Enhance", DocumentFilter.ENHANCE.label)
        assertEquals("B&W", DocumentFilter.BW.label)
        assertEquals("Grayscale", DocumentFilter.GRAYSCALE.label)
    }

    @Test
    fun pdfPageSize_options() {
        assertEquals("A4", PdfPageSize.A4.label)
        assertEquals("Letter", PdfPageSize.LETTER.label)
        assertEquals("Auto / Receipt", PdfPageSize.AUTO.label)
    }

    @Test
    fun pdfQuality_resolutionLimits() {
        assertTrue(PdfQuality.SCREEN.maxDimension in 1000..2000)
        assertTrue(PdfQuality.PRINT.maxDimension in 2000..3000)
        assertTrue(PdfQuality.ARCHIVE.maxDimension >= 3000)
    }
}
