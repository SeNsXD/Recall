package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Test

class AskRecallStorageTest {
    @Test fun formatsBytesAtEachScale() {
        assertEquals("0 B", formatStorageBytes(0))
        assertEquals("812 B", formatStorageBytes(812))
        assertEquals("48 KB", formatStorageBytes(48 * 1024L))
        assertEquals("3.4 MB", formatStorageBytes((3.4 * 1048576).toLong()))
        assertEquals("1.20 GB", formatStorageBytes((1.2 * 1073741824).toLong()))
    }
}
