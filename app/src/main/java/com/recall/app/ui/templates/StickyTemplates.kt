package com.recall.app.ui.templates

data class StickyNoteTemplate(
    val id: String,
    val title: String,
    val description: String,
    val iconName: String,
    val defaultTitle: String,
    val body: String,
)

object StickyTemplates {

    val BUILT_IN_TEMPLATES: List<StickyNoteTemplate> = listOf(
        StickyNoteTemplate(
            id = "groceries",
            title = "Grocery List",
            description = "Pantry staples and fresh ingredients",
            iconName = "shopping_cart",
            defaultTitle = "Groceries",
            body = """
                [ ] Milk / oat milk
                [ ] Eggs
                [ ] Fresh bread
                [ ] Leafy greens & vegetables
                [ ] Seasonal fruits
                [ ] Coffee beans
            """.trimIndent()
        ),
        StickyNoteTemplate(
            id = "travel_packing",
            title = "Travel Packing",
            description = "Essentials for flights and weekend getaways",
            iconName = "flight",
            defaultTitle = "Packing List",
            body = """
                [ ] Passport & ID
                [ ] Phone & laptop chargers
                [ ] Power bank
                [ ] Outfits & footwear
                [ ] Toiletries & grooming kit
                [ ] Prescription medications
                [ ] House keys & wallet
            """.trimIndent()
        ),
        StickyNoteTemplate(
            id = "moving_checklist",
            title = "Moving Checklist",
            description = "Stay organized before, during, and after relocation",
            iconName = "local_shipping",
            defaultTitle = "Moving Tasks",
            body = """
                [ ] Pack essentials box (first night items)
                [ ] Label all boxes by room and priority
                [ ] Schedule utilities transfer (electricity, water, wifi)
                [ ] File address change with postal service & banks
                [ ] Deep clean previous home
                [ ] Inspect new apartment & test all meters
            """.trimIndent()
        ),
        StickyNoteTemplate(
            id = "daily_habits",
            title = "Daily Routine",
            description = "Track core morning, focus, and wind-down rituals",
            iconName = "check_circle",
            defaultTitle = "Daily Habits",
            body = """
                [ ] 20-min morning movement / stretch
                [ ] 2L water intake
                [ ] Complete top 3 priority tasks
                [ ] 20-min focused reading
                [ ] Plan tomorrow's priorities
            """.trimIndent()
        ),
        StickyNoteTemplate(
            id = "meeting_notes",
            title = "Meeting / Call Action Items",
            description = "Structured agenda and tracked follow-ups",
            iconName = "groups",
            defaultTitle = "Meeting Action Items",
            body = """
                ## Agenda
                [ ] Review progress & blockers
                [ ] Architecture & design decisions
                ## Follow-Ups
                [ ] Distribute action items summary
                [ ] Schedule follow-up sync
            """.trimIndent()
        )
    )

    fun getById(id: String): StickyNoteTemplate? =
        BUILT_IN_TEMPLATES.firstOrNull { it.id == id }

    fun applyTemplate(template: StickyNoteTemplate, currentText: String): String {
        return if (currentText.isBlank()) {
            "${template.defaultTitle}\n${template.body}"
        } else {
            "${currentText.trimEnd()}\n\n## ${template.defaultTitle}\n${template.body}"
        }
    }
}
