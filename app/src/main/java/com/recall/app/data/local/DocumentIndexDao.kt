package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentIndexDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPage(page: DocumentIndexEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPages(pages: List<DocumentIndexEntity>)

    @Query("SELECT * FROM document_index WHERE fileId = :fileId ORDER BY pageNumber ASC")
    fun observeForFile(fileId: Long): Flow<List<DocumentIndexEntity>>

    @Query("SELECT * FROM document_index WHERE fileId = :fileId ORDER BY pageNumber ASC")
    suspend fun getForFile(fileId: Long): List<DocumentIndexEntity>

    @Query("""
        SELECT * FROM document_index
        WHERE extractedText LIKE :pattern ESCAPE '\'
        ORDER BY fileId DESC, pageNumber ASC
    """)
    fun search(pattern: String): Flow<List<DocumentIndexEntity>>

    @Query("""
        SELECT * FROM document_index
        WHERE extractedText LIKE :pattern ESCAPE '\'
        ORDER BY fileId DESC, pageNumber ASC
    """)
    suspend fun searchDirect(pattern: String): List<DocumentIndexEntity>

    @Query("DELETE FROM document_index WHERE fileId = :fileId")
    suspend fun deleteForFile(fileId: Long): Int

    @Query("SELECT COUNT(*) FROM document_index WHERE fileId = :fileId")
    suspend fun pageCountForFile(fileId: Long): Int

    @Query("SELECT COUNT(*) FROM document_index")
    suspend fun totalIndexedPages(): Int
}
