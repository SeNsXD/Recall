package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class KnowledgeType { SCREENSHOT, RECEIPT, WARRANTY, SUBSCRIPTION, VOICE_NOTE }

@Entity(tableName = "knowledge_items", indices = [Index(value=["type"]), Index(value=["createdAt"]), Index(value=["expiresAt"])])
data class KnowledgeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val note: String? = null,
    val extractedText: String? = null,
    val filePath: String? = null,
    val mimeType: String? = null,
    val amount: Double? = null,
    val renewsAt: Long? = null,
    val expiresAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
