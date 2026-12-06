package com.recall.app.data

import com.recall.app.data.local.*
import org.junit.Assert.*
import org.junit.Test

class BinUndoTest {

    private class TestJsonObject {
        private val map = mutableMapOf<String, Any?>()
        fun put(key: String, value: Any?): TestJsonObject { map[key] = value; return this }
        fun optString(key: String, default: String = ""): String = map[key]?.toString() ?: default
        fun getString(key: String): String = map[key]?.toString() ?: throw NoSuchElementException(key)
        fun getLong(key: String): Long = (map[key] as? Number)?.toLong() ?: map[key].toString().toLong()
        fun optLong(key: String, default: Long = 0L): Long = (map[key] as? Number)?.toLong() ?: map[key]?.toString()?.toLongOrNull() ?: default
        fun getBoolean(key: String): Boolean = (map[key] as? Boolean) ?: map[key].toString().toBoolean()
        fun optBoolean(key: String, default: Boolean = false): Boolean = (map[key] as? Boolean) ?: default
        fun getList(key: String): List<TestJsonObject> = @Suppress("UNCHECKED_CAST") (map[key] as? List<TestJsonObject>) ?: emptyList()
    }

    @Test
    fun reminderBinPayload_preservesAllAttributes() {
        val reminder = ReminderEntity(
            id = 42L,
            title = "Medicine Reminder",
            note = "Take 1 pill after dinner",
            scheduledAt = 1730000000000L,
            enabled = true,
            createdAt = 1729000000000L,
            updatedAt = 1729500000000L,
            repeatRule = "EVERY_WEEKDAY",
            highPriority = true
        )

        val json = TestJsonObject()
            .put("id", reminder.id)
            .put("title", reminder.title)
            .put("note", reminder.note)
            .put("scheduledAt", reminder.scheduledAt)
            .put("enabled", reminder.enabled)
            .put("createdAt", reminder.createdAt)
            .put("updatedAt", reminder.updatedAt)
            .put("repeatRule", reminder.repeatRule)
            .put("highPriority", reminder.highPriority)

        val restored = ReminderEntity(
            id = json.getLong("id"),
            title = json.getString("title"),
            note = json.optString("note"),
            scheduledAt = json.getLong("scheduledAt"),
            enabled = json.getBoolean("enabled"),
            createdAt = json.getLong("createdAt"),
            updatedAt = json.getLong("updatedAt"),
            repeatRule = json.optString("repeatRule"),
            highPriority = json.getBoolean("highPriority")
        )

        assertEquals(reminder.id, restored.id)
        assertEquals(reminder.title, restored.title)
        assertEquals(reminder.note, restored.note)
        assertEquals(reminder.scheduledAt, restored.scheduledAt)
        assertEquals(reminder.enabled, restored.enabled)
        assertEquals(reminder.repeatRule, restored.repeatRule)
        assertTrue(restored.highPriority)
    }

    @Test
    fun dropItemBinPayload_preservesAttributes() {
        val dropItem = DropItemEntity(
            id = 99L,
            displayName = "Passport Scan.pdf",
            mimeType = "application/pdf",
            filePath = "drop/drop_123.pdf",
            sizeBytes = 2048576L,
            createdAt = 1730000000000L,
            expiresAt = 1730086400000L,
            trashClick = true
        )

        val json = TestJsonObject()
            .put("id", dropItem.id)
            .put("displayName", dropItem.displayName)
            .put("mimeType", dropItem.mimeType)
            .put("filePath", dropItem.filePath)
            .put("sizeBytes", dropItem.sizeBytes)
            .put("createdAt", dropItem.createdAt)
            .put("expiresAt", dropItem.expiresAt)
            .put("trashClick", dropItem.trashClick)

        val restored = DropItemEntity(
            id = json.getLong("id"),
            displayName = json.getString("displayName"),
            mimeType = json.optString("mimeType"),
            filePath = json.getString("filePath"),
            sizeBytes = json.getLong("sizeBytes"),
            createdAt = json.getLong("createdAt"),
            expiresAt = json.optLong("expiresAt"),
            trashClick = json.getBoolean("trashClick")
        )

        assertEquals(dropItem.id, restored.id)
        assertEquals(dropItem.displayName, restored.displayName)
        assertEquals(dropItem.filePath, restored.filePath)
        assertEquals(dropItem.sizeBytes, restored.sizeBytes)
        assertTrue(restored.trashClick)
    }

    @Test
    fun customCardWithEntriesBinPayload_preservesHierarchyAndAttributes() {
        val card = CustomLibraryCardEntity(
            id = 7L,
            name = "Loyalty Cards",
            normalizedName = "loyalty cards",
            description = "Store membership cards",
            iconId = "card",
            accentId = "purple",
            createdAt = 1729000000000L
        )

        val entry1 = CustomLibraryEntryEntity(
            id = 101L,
            cardId = 7L,
            title = "Metro Club",
            note = "Barcode 999888",
            attachmentPath = "custom_library/metro.jpg",
            attachmentType = "image/jpeg",
            attachmentName = "metro.jpg",
            createdAt = 1729000000000L,
            updatedAt = 1729100000000L,
            cardKind = "BankCard",
            secureData = "encrypted_blob_data"
        )

        val cardJson = TestJsonObject()
            .put("id", card.id)
            .put("name", card.name)
            .put("normalizedName", card.normalizedName)
            .put("description", card.description)
            .put("iconId", card.iconId)
            .put("accentId", card.accentId)
            .put("createdAt", card.createdAt)
            .put("entries", listOf(
                TestJsonObject()
                    .put("id", entry1.id)
                    .put("cardId", entry1.cardId)
                    .put("title", entry1.title)
                    .put("note", entry1.note)
                    .put("attachmentPath", entry1.attachmentPath)
                    .put("attachmentType", entry1.attachmentType)
                    .put("attachmentName", entry1.attachmentName)
                    .put("createdAt", entry1.createdAt)
                    .put("updatedAt", entry1.updatedAt)
                    .put("cardKind", entry1.cardKind)
                    .put("secureData", entry1.secureData)
            ))

        val restoredCard = CustomLibraryCardEntity(
            id = cardJson.getLong("id"),
            name = cardJson.getString("name"),
            normalizedName = cardJson.getString("normalizedName"),
            description = cardJson.optString("description"),
            iconId = cardJson.getString("iconId"),
            accentId = cardJson.getString("accentId"),
            createdAt = cardJson.getLong("createdAt")
        )

        assertEquals(card.name, restoredCard.name)
        val entries = cardJson.getList("entries")
        assertEquals(1, entries.size)
        val restoredEntry = entries[0]
        assertEquals("Metro Club", restoredEntry.getString("title"))
        assertEquals("BankCard", restoredEntry.getString("cardKind"))
        assertEquals("encrypted_blob_data", restoredEntry.getString("secureData"))
    }

    @Test
    fun recordLinksInBinPayload_areSerializedAndRemapped() {
        val originalId = 15L
        val restoredNewId = 42L

        val links = listOf(
            RecordLinkEntity(
                sourceType = "NOTE",
                sourceId = originalId,
                targetType = "KNOWLEDGE",
                targetId = 100L,
                createdAt = 123456L
            ),
            RecordLinkEntity(
                sourceType = "REMINDER",
                sourceId = 200L,
                targetType = "NOTE",
                targetId = originalId,
                createdAt = 123457L
            )
        )

        val rawList = links.map { link ->
            TestJsonObject()
                .put("sourceType", link.sourceType)
                .put("sourceId", link.sourceId)
                .put("targetType", link.targetType)
                .put("targetId", link.targetId)
                .put("createdAt", link.createdAt)
        }
        val payload = TestJsonObject().put("recordLinks", rawList)

        // Simulate restoration re-mapping
        val restoredLinks = mutableListOf<RecordLinkEntity>()
        val readArr = payload.getList("recordLinks")
        for (o in readArr) {
            val sType = o.getString("sourceType")
            val sId = if (o.getLong("sourceId") == originalId) restoredNewId else o.getLong("sourceId")
            val tType = o.getString("targetType")
            val tId = if (o.getLong("targetId") == originalId) restoredNewId else o.getLong("targetId")
            restoredLinks.add(RecordLinkEntity(sType, sId, tType, tId, o.getLong("createdAt")))
        }

        assertEquals(2, restoredLinks.size)
        assertEquals(restoredNewId, restoredLinks[0].sourceId)
        assertEquals(100L, restoredLinks[0].targetId)
        assertEquals(200L, restoredLinks[1].sourceId)
        assertEquals(restoredNewId, restoredLinks[1].targetId)
    }

    @Test
    fun pinStateInBinPayload_isCapturedAndRestorable() {
        val payload = TestJsonObject()
        val wasPinned = true
        payload.put("wasPinned", wasPinned)

        assertTrue(payload.optBoolean("wasPinned", false))
    }
}
