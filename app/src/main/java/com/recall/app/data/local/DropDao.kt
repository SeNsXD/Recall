package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DropDao {

    @Insert
    suspend fun insert(item: DropItemEntity): Long

    @Query("DELETE FROM drop_items WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT * FROM drop_items WHERE id = :id")
    suspend fun get(id: Long): DropItemEntity?

    /** Newest first. */
    @Query("SELECT * FROM drop_items ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<DropItemEntity>>

    /** Rows that have reached their lifetime: createdAt <= cutoff (see DropExpiry.cutoff). */
    @Query("SELECT * FROM drop_items WHERE (expiresAt IS NULL AND createdAt <= :cutoff) OR (expiresAt IS NOT NULL AND expiresAt <= :now)")
    suspend fun expiredBefore(cutoff: Long, now: Long): List<DropItemEntity>

    /** Private paths still referenced by a row (orphan cleanup keeps exactly these). */
    @Query("SELECT filePath FROM drop_items")
    suspend fun filePaths(): List<String>

    @Query("UPDATE drop_items SET expiresAt = :expiresAt WHERE id = :id")
    suspend fun updateExpiry(id: Long, expiresAt: Long): Int

    /** Bulk reset only (Delete all Recall data). Writes no Replay event. */
    @Query("DELETE FROM drop_items")
    suspend fun deleteAll(): Int
}
