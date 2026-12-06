package com.recall.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One thing the user asked Recall to remember (Save Something).
 * Timestamps are epoch milliseconds and are set by the repository, never by the UI.
 */
@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String? = null,
    val category: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    /** Optional picture on the sticky note: a path relative to filesDir (kept in thing_photos/), or null. */
    val imagePath: String? = null,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    @ColumnInfo(defaultValue = "NULL") val imagePaths: String? = null,
    @ColumnInfo(defaultValue = "0") val pinnedOrder: Int = 0,
    @ColumnInfo(defaultValue = "0") val locked: Boolean = false,
) {
    /**
     * All picture paths attached to this note (up to 15).
     * Backwards-compatible with older notes that only populated [imagePath].
     */
    fun images(): List<String> = when {
        !imagePaths.isNullOrBlank() -> {
            val fromJson = runCatching {
                val a = org.json.JSONArray(imagePaths)
                (0 until a.length()).map { a.getString(it) }.filter { it.isNotBlank() }
            }.getOrNull()
            if (fromJson != null) {
                fromJson
            } else if (imagePaths.trim().startsWith("[") && imagePaths.trim().endsWith("]")) {
                imagePaths.trim().removeSurrounding("[", "]")
                    .split(',')
                    .map { it.trim().trim('"', '\'') }
                    .filter { it.isNotBlank() }
            } else {
                imagePaths.split('|').map { it.trim() }.filter { it.isNotBlank() }
            }
        }
        imagePath != null -> listOf(imagePath)
        else -> emptyList()
    }
}

