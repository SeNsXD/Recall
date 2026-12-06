package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface KnowledgeDao {
    @Insert suspend fun insert(item: KnowledgeEntity): Long
    @Update suspend fun update(item: KnowledgeEntity)
    @Query("SELECT * FROM knowledge_items ORDER BY updatedAt DESC, id DESC") fun observeAll(): Flow<List<KnowledgeEntity>>
    @Query("SELECT * FROM knowledge_items WHERE type=:type ORDER BY updatedAt DESC, id DESC") fun observeType(type: String): Flow<List<KnowledgeEntity>>
    @Query("SELECT * FROM knowledge_items WHERE id=:id") suspend fun get(id: Long): KnowledgeEntity?
    @Query("DELETE FROM knowledge_items WHERE id=:id") suspend fun delete(id: Long): Int
    @Query("DELETE FROM knowledge_items") suspend fun deleteAll(): Int
    @Query("SELECT filePath FROM knowledge_items WHERE filePath IS NOT NULL") suspend fun filePaths(): List<String>
    @Query("SELECT * FROM knowledge_items WHERE expiresAt IS NOT NULL AND expiresAt <= :now AND type NOT IN ('SUBSCRIPTION', 'WARRANTY')") suspend fun expired(now: Long): List<KnowledgeEntity>
    @Query("SELECT * FROM knowledge_items WHERE (title LIKE :pattern ESCAPE '\\' OR note LIKE :pattern ESCAPE '\\' OR extractedText LIKE :pattern ESCAPE '\\') ORDER BY updatedAt DESC") fun search(pattern: String): Flow<List<KnowledgeEntity>>
}
