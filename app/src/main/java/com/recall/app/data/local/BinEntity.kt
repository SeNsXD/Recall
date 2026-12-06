package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Snapshot of a recoverable record. Attachments remain in private storage until this row is purged. */
@Entity(tableName = "bin_items", indices = [Index(value = ["deletedAt"])])
data class BinEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemType: String,
    val originalId: Long,
    val title: String,
    val payload: String,
    val deletedAt: Long,
)
