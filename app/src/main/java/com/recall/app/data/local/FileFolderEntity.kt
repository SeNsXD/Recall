package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "file_folders", indices = [Index(value = ["createdAt"])])
data class FileFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Dao
interface FileFolderDao {
    @Insert suspend fun insert(folder: FileFolderEntity): Long
    @Query("SELECT * FROM file_folders ORDER BY name COLLATE NOCASE, id") fun observeAll(): Flow<List<FileFolderEntity>>
    @Query("SELECT * FROM file_folders WHERE id = :id") suspend fun get(id: Long): FileFolderEntity?
    @Query("SELECT * FROM file_folders WHERE name = :name COLLATE NOCASE LIMIT 1") suspend fun getByName(name: String): FileFolderEntity?
    @Query("UPDATE file_folders SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String): Int
    @Query("DELETE FROM file_folders WHERE id = :id") suspend fun delete(id: Long): Int
    @Query("DELETE FROM file_folders") suspend fun deleteAll(): Int
}

fun fileFolderKey(id: Long) = "folder-$id"
