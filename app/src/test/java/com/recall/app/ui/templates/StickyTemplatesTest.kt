package com.recall.app.ui.templates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickyTemplatesTest {

    @Test
    fun builtInTemplates_containCoreWorkflows() {
        val templates = StickyTemplates.BUILT_IN_TEMPLATES
        assertTrue(templates.size >= 5)
        assertNotNull(StickyTemplates.getById("groceries"))
        assertNotNull(StickyTemplates.getById("travel_packing"))
        assertNotNull(StickyTemplates.getById("moving_checklist"))
        assertNotNull(StickyTemplates.getById("daily_habits"))
        assertNotNull(StickyTemplates.getById("meeting_notes"))
    }

    @Test
    fun applyTemplate_onEmptyDraft_prependsDefaultTitle() {
        val template = StickyTemplates.getById("groceries")!!
        val applied = StickyTemplates.applyTemplate(template, "")
        assertTrue(applied.startsWith("Groceries\n"))
        assertTrue(applied.contains("[ ] Milk"))
    }

    @Test
    fun applyTemplate_onExistingContent_appendsAsNewSection() {
        val template = StickyTemplates.getById("travel_packing")!!
        val applied = StickyTemplates.applyTemplate(template, "Trip to Japan in November")
        assertTrue(applied.startsWith("Trip to Japan in November\n\n## Packing List\n"))
        assertTrue(applied.contains("[ ] Passport & ID"))
    }

    @Test
    fun allTemplates_haveProperChecklistPrefixes() {
        StickyTemplates.BUILT_IN_TEMPLATES.forEach { template ->
            val hasChecklist = template.body.lines().any { it.trim().startsWith("[ ]") }
            assertTrue("Template ${template.id} should have checklist items", hasChecklist)
        }
    }
}
