package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.Index

enum class LinkedRecordType {
    NOTE,
    THING,
    KNOWLEDGE,
    FILE,
    REMINDER,
    CUSTOM_ENTRY
}

@Entity(
    tableName = "record_links",
    primaryKeys = ["sourceType", "sourceId", "targetType", "targetId"],
    indices = [
        Index(value = ["sourceType", "sourceId"], name = "index_record_links_source"),
        Index(value = ["targetType", "targetId"], name = "index_record_links_target")
    ]
)
data class RecordLinkEntity(
    val sourceType: String,
    val sourceId: Long,
    val targetType: String,
    val targetId: Long,
    val createdAt: Long = System.currentTimeMillis()
)
