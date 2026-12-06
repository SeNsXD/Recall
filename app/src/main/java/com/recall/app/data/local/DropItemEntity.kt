package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A file in Drop, Recall's temporary inbox. [displayName] is the user-facing name from the source
 * provider (cleaned); the physical file has its own safe unique name. [filePath] is relative to
 * filesDir (e.g. "drop/drop_1730000000000_ab12cd34.pdf"). [sizeBytes] is the actual copied byte count.
 * Timestamps are epoch milliseconds set by the repository.
 */
@Entity(tableName = "drop_items")
data class DropItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val mimeType: String? = null,
    val filePath: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val expiresAt: Long? = null,
    @androidx.room.ColumnInfo(defaultValue = "0") val trashClick: Boolean = false,
)
