package com.recall.app.ui.util

import com.recall.app.data.SmartNoteImageStore
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartNoteImageWidthTest {
    @Test fun resizedPictureKeepsItsWidthThroughSaveAndLoad() {
        val text = "a\n" + SmartNoteRich.imageLine("p.jpg", 60) + "\nb"
        assertEquals("a\n![image 60](sn-img:p.jpg)\nb", text)
        val blocks = SmartNoteRich.parseBlocks(text) { 0L }
        val picture = blocks.filterIsInstance<SmartNoteRich.ImageBlock>().single()
        assertEquals("p.jpg", picture.file)
        assertEquals(60, picture.widthPercent)
        assertEquals(text, SmartNoteRich.serializeBlocks(blocks))
        // Backups and cleanup only look at the file name, so a resized picture must still be found.
        assertEquals(setOf("p.jpg"), SmartNoteImageStore.referencedFiles(text))
    }

    @Test fun fullWidthPictureStillUsesTheOriginalLine() {
        assertEquals("![image](sn-img:p.jpg)", SmartNoteRich.imageLine("p.jpg"))
        assertEquals("![image](sn-img:p.jpg)", SmartNoteRich.imageLine("p.jpg", 100))
        assertEquals(100, SmartNoteRich.imageWidthOf("![image](sn-img:p.jpg)"))
        assertEquals("p.jpg", SmartNoteRich.imageFileOf("![image 40](sn-img:p.jpg)"))
    }
}
