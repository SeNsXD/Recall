package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BinDao {
    @Insert suspend fun insert(item: BinEntity): Long
    @Query("SELECT * FROM bin_items ORDER BY deletedAt DESC, id DESC") fun observeAll(): Flow<List<BinEntity>>
    @Query("SELECT * FROM bin_items WHERE id=:id") suspend fun get(id: Long): BinEntity?
    @Query("SELECT * FROM bin_items WHERE itemType = 'MEMORY' AND originalId = :originalId ORDER BY deletedAt DESC LIMIT 1") suspend fun getLatestForMemory(originalId: Long): BinEntity?
    @Query("SELECT * FROM bin_items WHERE itemType = 'SMART_NOTE' AND originalId = :originalId ORDER BY deletedAt DESC LIMIT 1") suspend fun getLatestForSmartNote(originalId: Long): BinEntity?
    @Query("SELECT * FROM bin_items ORDER BY deletedAt DESC, id DESC") suspend fun all(): List<BinEntity>
    @Query("DELETE FROM bin_items WHERE id=:id") suspend fun delete(id: Long): Int
    @Query("DELETE FROM bin_items") suspend fun deleteAll(): Int
    @Query("SELECT * FROM bin_items WHERE deletedAt <= :cutoff") suspend fun expired(cutoff: Long): List<BinEntity>
    @Query("SELECT payload FROM bin_items") suspend fun payloads(): List<String>
}
