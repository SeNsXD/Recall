package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "screenshot_hashes",
    indices = [
        Index("dHash")
    ]
)
data class ScreenshotHashEntity(
    @PrimaryKey val uri: String,
    val mediaStoreId: Long,
    val displayName: String,
    val width: Int,
    val height: Int,
    val dateAdded: Long,
    val sizeBytes: Long,
    val dHash: Long
)
