package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {

    @Insert
    suspend fun insert(memory: MemoryEntity): Long

    /** Leaves createdAt untouched on purpose. Returns the number of rows changed. */
    @Query(
        "UPDATE memories SET title = :title, note = :note, category = :category, " +
            "updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun update(id: Long, title: String, note: String?, category: String?, updatedAt: Long): Int

    /** Same as [update] but also sets the sticky note picture (null clears it). */
    @Query(
        "UPDATE memories SET title = :title, note = :note, category = :category, " +
            "imagePath = :imagePath, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun updateWithImage(id: Long, title: String, note: String?, category: String?, imagePath: String?, updatedAt: Long): Int

    /** Updates note including cover image and JSON array of all image paths. */
    @Query(
        "UPDATE memories SET title = :title, note = :note, category = :category, " +
            "imagePath = :imagePath, imagePaths = :imagePaths, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun updateWithImages(id: Long, title: String, note: String?, category: String?, imagePath: String?, imagePaths: String?, updatedAt: Long): Int

    @Query("SELECT imagePath FROM memories WHERE imagePath IS NOT NULL")
    suspend fun singleImagePaths(): List<String>

    @Query("SELECT imagePaths FROM memories WHERE imagePaths IS NOT NULL")
    suspend fun multiImagePaths(): List<String>

    /** Every sticky note picture still referenced (the orphan sweep must keep these). */
    suspend fun imagePaths(): List<String> {
        val single = singleImagePaths()
        val multi = multiImagePaths().flatMap { json ->
            runCatching {
                val a = org.json.JSONArray(json)
                (0 until a.length()).map { a.getString(it) }.filter { it.isNotBlank() }
            }.getOrDefault(emptyList())
        }
        return (single + multi).distinct()
    }

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT * FROM memories WHERE id = :id")
    suspend fun get(id: Long): MemoryEntity?

    @Query("SELECT * FROM memories WHERE category IS NULL ORDER BY pinned DESC, pinnedOrder ASC, updatedAt DESC, id DESC LIMIT :limit")
    suspend fun getRecentStickyNotes(limit: Int = 20): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE category = :category ORDER BY updatedAt DESC, id DESC LIMIT :limit")
    suspend fun getRecentByCategory(category: String, limit: Int = 20): List<MemoryEntity>

    @Query("UPDATE memories SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean): Int

    @Query("UPDATE memories SET pinnedOrder = :order WHERE id = :id")
    suspend fun updatePinnedOrder(id: Long, order: Int): Int

    @Query("UPDATE memories SET locked = :locked WHERE id = :id")
    suspend fun setLocked(id: Long, locked: Boolean): Int

    @Query("SELECT * FROM memories ORDER BY pinned DESC, pinnedOrder ASC, updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    /** Built by [com.recall.app.data.MemoryRepository]; always parameterised, never string-concatenated. */
    @RawQuery(observedEntities = [MemoryEntity::class])
    fun search(query: SupportSQLiteQuery): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY updatedAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<MemoryEntity>>

    /** Ids of the Memories that currently exist (Replay uses this to know which events can open an item). */
    @Query("SELECT id FROM memories")
    fun observeIds(): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM memories")
    fun observeCount(): Flow<Int>

    /** Bulk reset only (Delete all Recall data). Writes no Replay event. */
    @Query("DELETE FROM memories")
    suspend fun deleteAll(): Int
}
