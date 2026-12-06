package com.recall.app.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataExporterTest {

    @Test
    fun csvEscapingHandlesCommasQuotesAndNewlines() {
        // Plain string without special chars
        assertEquals("Hello World", DataExporter.escapeCsv("Hello World"))

        // Null and empty strings
        assertEquals("", DataExporter.escapeCsv(null))
        assertEquals("", DataExporter.escapeCsv(""))

        // Field with comma
        assertEquals("\"Apples, Bananas, Oranges\"", DataExporter.escapeCsv("Apples, Bananas, Oranges"))

        // Field with double quote
        assertEquals("\"He said \"\"Recall\"\"\"", DataExporter.escapeCsv("He said \"Recall\""))

        // Field with newline
        assertEquals("\"Line 1\nLine 2\"", DataExporter.escapeCsv("Line 1\nLine 2"))

        // Field with comma, quotes, and newline
        val complex = "Item 1, with \"quotes\"\nand newline"
        assertEquals("\"Item 1, with \"\"quotes\"\"\nand newline\"", DataExporter.escapeCsv(complex))
    }

    @Test
    fun sensitiveItemsAreExcludedByDefault() {
        val publicNote = ExportItem(
            id = 1,
            category = "Notes",
            title = "Grocery list",
            details = "Milk, Eggs, Bread",
            isSensitive = false
        )
        val secretNote = ExportItem(
            id = 2,
            category = "Notes",
            title = "Master password",
            details = "Secret123456",
            isSensitive = true
        )
        val items = listOf(publicNote, secretNote)

        // Default exclusion: sensitive items must NOT be present
        val filteredDefault = DataExporter.filterExportItems(items, includeSensitive = false)
        assertEquals(1, filteredDefault.size)
        assertEquals("Grocery list", filteredDefault[0].title)
        assertFalse(filteredDefault.any { it.isSensitive })

        val csvDefault = DataExporter.generateCsv("Notes", items, includeSensitive = false)
        assertTrue(csvDefault.contains("Grocery list"))
        assertFalse("Must not leak secret in default CSV", csvDefault.contains("Master password"))
        assertFalse("Must not leak secret text in default CSV", csvDefault.contains("Secret123456"))
    }

    @Test
    fun sensitiveItemsIncludedOnlyWhenExplicitlyOptedIn() {
        val publicNote = ExportItem(id = 1, category = "Notes", title = "Public", isSensitive = false)
        val secretNote = ExportItem(id = 2, category = "Notes", title = "Secret", isSensitive = true)
        val items = listOf(publicNote, secretNote)

        val filteredOptIn = DataExporter.filterExportItems(items, includeSensitive = true)
        assertEquals(2, filteredOptIn.size)

        val csvOptIn = DataExporter.generateCsv("Notes", items, includeSensitive = true)
        assertTrue(csvOptIn.contains("Public"))
        assertTrue(csvOptIn.contains("Secret"))
        assertTrue("Must include notice header when sensitive data is included", csvOptIn.contains("THIS FILE CONTAINS SENSITIVE DATA"))
    }
}
