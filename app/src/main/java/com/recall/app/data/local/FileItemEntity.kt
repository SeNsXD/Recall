package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

@Entity(tableName = "files", indices = [Index(value = ["createdAt"]), Index(value = ["folderId"])])
data class FileItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val title: String? = null,
    val description: String? = null,
    val mimeType: String?,
    val filePath: String,
    val sizeBytes: Long,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "NULL") val folderId: Long? = null,
)
