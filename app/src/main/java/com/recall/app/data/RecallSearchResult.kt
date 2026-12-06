package com.recall.app.data

import com.recall.app.data.local.*

sealed interface RecallSearchResult {
    val key: String
    val createdAt: Long
    val updatedAt: Long
    val lockKeys: Set<String> get() = setOf(key)

    data class MemoryResult(val memory: MemoryEntity) : RecallSearchResult {
        override val key = "memory-${memory.id}"
        override val createdAt = memory.createdAt
        override val updatedAt = memory.updatedAt
    }

    data class ThingResult(val thing: ThingEntity) : RecallSearchResult {
        override val key = "thing-${thing.id}"
        override val createdAt = thing.createdAt
        override val updatedAt = thing.updatedAt
    }

    data class ReminderResult(val reminder: ReminderEntity) : RecallSearchResult {
        override val key = "reminder-${reminder.id}"
        override val createdAt = reminder.createdAt
        override val updatedAt = reminder.updatedAt
    }

    data class FileResult(
        val file: FileItemEntity,
        val snippet: String? = null,
        val matchedPage: Int? = null,
        val isBodyMatch: Boolean = false,
    ) : RecallSearchResult {
        override val key = "file-${file.id}"
        override val lockKeys = setOf(key, "category-Files") + listOfNotNull(file.folderId?.let { "folder-$it" })
        override val createdAt = file.createdAt
        override val updatedAt = file.createdAt
    }

    data class KnowledgeResult(val item: KnowledgeEntity) : RecallSearchResult {
        override val key = "knowledge-${item.id}"
        override val createdAt = item.createdAt
        override val updatedAt = item.updatedAt
    }
}
