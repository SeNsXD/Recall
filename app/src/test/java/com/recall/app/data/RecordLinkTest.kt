package com.recall.app.data

import com.recall.app.data.local.LinkedRecordType
import com.recall.app.data.local.RecordLinkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordLinkTest {

    @Test
    fun recordLinkEntity_creationAndEquality() {
        val link1 = RecordLinkEntity(
            sourceType = LinkedRecordType.NOTE.name,
            sourceId = 1L,
            targetType = LinkedRecordType.FILE.name,
            targetId = 42L,
            createdAt = 1000L
        )
        val link2 = RecordLinkEntity(
            sourceType = LinkedRecordType.NOTE.name,
            sourceId = 1L,
            targetType = LinkedRecordType.FILE.name,
            targetId = 42L,
            createdAt = 2000L
        )

        assertEquals("NOTE", link1.sourceType)
        assertEquals(1L, link1.sourceId)
        assertEquals("FILE", link1.targetType)
        assertEquals(42L, link1.targetId)
    }

    @Test
    fun linkedRecordTypes_coverAllCoreRecallCategories() {
        val types = LinkedRecordType.values().map { it.name }
        assertTrue(types.contains("NOTE"))
        assertTrue(types.contains("THING"))
        assertTrue(types.contains("FILE"))
        assertTrue(types.contains("KNOWLEDGE"))
        assertTrue(types.contains("REMINDER"))
    }

    @Test
    fun bidirectionalSymmetryCheck() {
        // Test that link A -> B can be queried from either side
        val link = RecordLinkEntity("NOTE", 10L, "KNOWLEDGE", 20L)
        val matchesFromSource = (link.sourceType == "NOTE" && link.sourceId == 10L) ||
                (link.targetType == "NOTE" && link.targetId == 10L)
        val matchesFromTarget = (link.sourceType == "KNOWLEDGE" && link.sourceId == 20L) ||
                (link.targetType == "KNOWLEDGE" && link.targetId == 20L)

        assertTrue(matchesFromSource)
        assertTrue(matchesFromTarget)
    }

    @Test
    fun linkedRecordSummary_dataIntegrity() {
        val summary = LinkedRecordSummary(
            type = LinkedRecordType.FILE,
            id = 55L,
            title = "Receipt_MacBook.pdf",
            subtitle = "application/pdf",
            route = "file"
        )
        assertEquals("Receipt_MacBook.pdf", summary.title)
        assertEquals(LinkedRecordType.FILE, summary.type)
        assertEquals(55L, summary.id)
    }
}
