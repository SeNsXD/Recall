package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A physical object and where the user put it. Timestamps are epoch milliseconds set by the repository. */
@Entity(tableName = "things")
data class ThingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val location: String,
    val note: String? = null,
    /** Path of Recall's private copy of the photo, relative to filesDir (e.g. "thing_photos/x.jpg"). */
    val photoPath: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
