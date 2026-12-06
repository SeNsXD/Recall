package com.recall.app.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SmartNoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: SmartNoteEntity): Long

    @Update
    suspend fun updateNote(note: SmartNoteEntity): Int

    @Delete
    suspend fun deleteNote(note: SmartNoteEntity): Int

    @Query("DELETE FROM smart_notes WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM smart_notes WHERE id = :id")
    suspend fun getNoteById(id: Long): SmartNoteEntity?

    @Query("SELECT * FROM smart_notes WHERE id = :id")
    fun observeNoteById(id: Long): Flow<SmartNoteEntity?>

    @Query("SELECT * FROM smart_notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllNotes(): Flow<List<SmartNoteEntity>>

    @Query("SELECT * FROM smart_notes WHERE isLocked = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun observeUnlockedNotes(): Flow<List<SmartNoteEntity>>

    @Query("SELECT * FROM smart_notes ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllNotesSync(): List<SmartNoteEntity>

    @Query("SELECT * FROM smart_notes WHERE isLocked = 0 ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getUnlockedNotesSync(): List<SmartNoteEntity>

    @Query("SELECT * FROM smart_notes WHERE folderId = :folderId ORDER BY isPinned DESC, updatedAt DESC")
    fun observeNotesByFolder(folderId: Long): Flow<List<SmartNoteEntity>>

    @Query("SELECT * FROM smart_notes WHERE isPinned = 1 AND isLocked = 0 ORDER BY updatedAt DESC")
    fun observePinnedUnlockedNotes(): Flow<List<SmartNoteEntity>>

    @Query("SELECT * FROM smart_notes WHERE isPinned = 1 AND isLocked = 0 ORDER BY updatedAt DESC")
    suspend fun getPinnedUnlockedNotesSync(): List<SmartNoteEntity>

    @Query("SELECT COUNT(*) FROM smart_notes")
    fun observeNotesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM smart_notes")
    suspend fun getNotesCount(): Int

    @Query("""
        SELECT * FROM smart_notes 
        WHERE isLocked = 0 AND (title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%')
        ORDER BY isPinned DESC, updatedAt DESC
    """)
    suspend fun searchUnlockedNotes(query: String): List<SmartNoteEntity>

    @Query("""
        SELECT * FROM smart_notes 
        WHERE id != :excludeId AND isLocked = 0 AND (
            title LIKE '%' || :titleQuery || '%' OR :titleQuery LIKE '%' || title || '%'
        )
    """)
    suspend fun findNotesWithMatchingTitle(titleQuery: String, excludeId: Long): List<SmartNoteEntity>
}

@Dao
interface SmartFolderDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: SmartFolderEntity): Long

    @Update
    suspend fun updateFolder(folder: SmartFolderEntity): Int

    @Delete
    suspend fun deleteFolder(folder: SmartFolderEntity): Int

    @Query("DELETE FROM smart_folders WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM smart_folders WHERE id = :id")
    suspend fun getFolderById(id: Long): SmartFolderEntity?

    @Query("SELECT * FROM smart_folders ORDER BY name ASC")
    fun observeAllFolders(): Flow<List<SmartFolderEntity>>

    @Query("SELECT * FROM smart_folders ORDER BY name ASC")
    suspend fun getAllFoldersSync(): List<SmartFolderEntity>
}

@Dao
interface SmartNoteVersionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(version: SmartNoteVersionEntity): Long

    @Query("SELECT * FROM smart_note_versions WHERE noteId = :noteId ORDER BY versionNumber DESC")
    fun observeVersionsForNote(noteId: Long): Flow<List<SmartNoteVersionEntity>>

    @Query("SELECT * FROM smart_note_versions WHERE noteId = :noteId ORDER BY versionNumber DESC")
    suspend fun getVersionsForNote(noteId: Long): List<SmartNoteVersionEntity>

    @Query("SELECT MAX(versionNumber) FROM smart_note_versions WHERE noteId = :noteId")
    suspend fun getLatestVersionNumber(noteId: Long): Int?

    @Query("DELETE FROM smart_note_versions WHERE noteId = :noteId")
    suspend fun deleteVersionsForNote(noteId: Long): Int
}

@Dao
interface SmartNoteAnnotationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotation(annotation: SmartNoteAnnotationEntity): Long

    @Delete
    suspend fun deleteAnnotation(annotation: SmartNoteAnnotationEntity): Int

    @Query("DELETE FROM smart_note_annotations WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM smart_note_annotations WHERE noteId = :noteId ORDER BY pageIndex ASC, createdAt ASC")
    fun observeAnnotationsForNote(noteId: Long): Flow<List<SmartNoteAnnotationEntity>>

    @Query("SELECT * FROM smart_note_annotations WHERE fileId = :fileId ORDER BY pageIndex ASC, createdAt ASC")
    fun observeAnnotationsForFile(fileId: Long): Flow<List<SmartNoteAnnotationEntity>>

    @Query("SELECT * FROM smart_note_annotations WHERE fileId = :fileId ORDER BY pageIndex ASC, createdAt ASC")
    suspend fun getAnnotationsForFileSync(fileId: Long): List<SmartNoteAnnotationEntity>
}
