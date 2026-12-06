package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FileDao {
    @Insert suspend fun insert(item: FileItemEntity): Long
    @Query("SELECT * FROM files ORDER BY createdAt DESC, id DESC") fun observeAll(): Flow<List<FileItemEntity>>
    @Query("SELECT * FROM files WHERE id=:id") suspend fun get(id: Long): FileItemEntity?
    @Query("SELECT * FROM files WHERE folderId=:folderId ORDER BY createdAt DESC, id DESC") suspend fun inFolder(folderId: Long): List<FileItemEntity>
    @Query("UPDATE files SET folderId=:folderId WHERE id IN (:ids)") suspend fun moveToFolder(ids: List<Long>, folderId: Long?): Int
    @Query("DELETE FROM files WHERE id=:id") suspend fun delete(id: Long): Int
    @Query("DELETE FROM files") suspend fun deleteAll(): Int
    @Query("SELECT filePath FROM files") suspend fun filePaths(): List<String>
    @Query("SELECT * FROM files WHERE displayName LIKE :pattern ESCAPE '\\' AND (folderId IS NULL OR folderId NOT IN (SELECT id FROM file_folders WHERE name = '__recall_internal_shared_vault__')) ORDER BY createdAt DESC") fun search(pattern: String): Flow<List<FileItemEntity>>
}
