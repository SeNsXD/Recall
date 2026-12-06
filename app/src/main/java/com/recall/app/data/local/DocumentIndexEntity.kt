package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "document_index",
    primaryKeys = ["fileId", "pageNumber"],
    indices = [
        Index(value = ["fileId"], name = "index_document_index_fileId")
    ]
)
data class DocumentIndexEntity(
    val fileId: Long,
    val pageNumber: Int,
    val extractedText: String,
    val indexedAt: Long = System.currentTimeMillis()
)
