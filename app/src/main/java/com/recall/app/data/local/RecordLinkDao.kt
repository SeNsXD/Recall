package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordLinkDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLink(link: RecordLinkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLinks(links: List<RecordLinkEntity>)

    @Query("""
        SELECT * FROM record_links
        WHERE (sourceType = :type AND sourceId = :id)
           OR (targetType = :type AND targetId = :id)
        ORDER BY createdAt DESC
    """)
    fun observeLinksForRecord(type: String, id: Long): Flow<List<RecordLinkEntity>>

    @Query("""
        SELECT * FROM record_links
        WHERE (sourceType = :type AND sourceId = :id)
           OR (targetType = :type AND targetId = :id)
    """)
    suspend fun getLinksForRecord(type: String, id: Long): List<RecordLinkEntity>

    @Query("""
        DELETE FROM record_links
        WHERE (sourceType = :sourceType AND sourceId = :sourceId AND targetType = :targetType AND targetId = :targetId)
           OR (sourceType = :targetType AND sourceId = :targetId AND targetType = :sourceType AND targetId = :sourceId)
    """)
    suspend fun deleteLink(sourceType: String, sourceId: Long, targetType: String, targetId: Long): Int

    @Query("""
        DELETE FROM record_links
        WHERE (sourceType = :type AND sourceId = :id)
           OR (targetType = :type AND targetId = :id)
    """)
    suspend fun deleteAllForRecord(type: String, id: Long): Int

    @Query("SELECT COUNT(*) FROM record_links")
    suspend fun count(): Int
}
