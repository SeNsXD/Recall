package com.recall.app.backup

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSettingsAndCollectionsTest {

    @Test
    fun testBackupSettingsIncludesRequiredStores() {
        val stores = BackupSettings.stores
        assertTrue("recall_socials must be in BackupSettings.stores", stores.contains("recall_socials"))
        assertTrue("echo_memory must be in BackupSettings.stores", stores.contains("echo_memory"))
        assertTrue("recall_app_theme must be in BackupSettings.stores", stores.contains("recall_app_theme"))
        assertTrue("recall_widget_quick_actions must be in BackupSettings.stores", stores.contains("recall_widget_quick_actions"))
        assertTrue("recall_widget_sticky_note must be in BackupSettings.stores", stores.contains("recall_widget_sticky_note"))
        assertTrue("recall_home_cards must be in BackupSettings.stores", stores.contains("recall_home_cards"))
        assertTrue("recall_casper must be in BackupSettings.stores", stores.contains("recall_casper"))
    }

    @Test
    fun testBackupSettingsValidatesHomeSectionOrderAndStickyWidgetMode() {
        val payload = JSONObject().apply {
            put(
                "recall_home_cards",
                JSONObject().apply {
                    put(
                        "home_section_order",
                        JSONObject().put("t", "S").put("v", """["category-Receipts","category-Documents","category-StickyNotes"]"""),
                    )
                },
            )
            put(
                "recall_widget_sticky_note",
                JSONObject().apply {
                    put("mode_42", JSONObject().put("t", "S").put("v", "device"))
                },
            )
        }
        BackupSettings.validate(payload)
    }

    @Test
    fun testBackupCollectionsIncludesSmartNoteVersionsRecordLinksAndReceiptFields() {
        val names = BackupCollections.map { it.name }
        assertTrue("smart_note_versions must be in BackupCollections", names.contains("smart_note_versions"))
        assertTrue("record_links must be in BackupCollections", names.contains("record_links"))
        assertTrue("knowledge must be in BackupCollections", names.contains("knowledge"))

        val versionsCol = BackupCollections.first { it.name == "smart_note_versions" }
        assertEquals("smart_note_versions", versionsCol.table)
        val versionFields = versionsCol.fields.map { it.name }
        assertTrue(versionFields.containsAll(listOf("id", "noteId", "title", "content", "versionNumber", "timestamp", "summary")))

        val linksCol = BackupCollections.first { it.name == "record_links" }
        assertEquals("record_links", linksCol.table)
        val linkFields = linksCol.fields.map { it.name }
        assertTrue(linkFields.containsAll(listOf("sourceType", "sourceId", "targetType", "targetId", "createdAt")))

        val knowledgeCol = BackupCollections.first { it.name == "knowledge" }
        val knowledgeFields = knowledgeCol.fields.map { it.name }
        assertTrue(
            knowledgeFields.containsAll(
                listOf("id", "type", "title", "note", "extractedText", "filePath", "mimeType", "amount", "renewsAt", "expiresAt", "createdAt", "updatedAt"),
            ),
        )
    }
}
