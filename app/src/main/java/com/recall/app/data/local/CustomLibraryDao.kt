package com.recall.app.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomLibraryDao {
    @Query("SELECT * FROM custom_library_cards ORDER BY createdAt, id")
    fun observeCards(): Flow<List<CustomLibraryCardEntity>>
    @Query("SELECT * FROM custom_library_cards ORDER BY createdAt, id")
    suspend fun getAllCards(): List<CustomLibraryCardEntity>
    @Query("SELECT * FROM custom_library_entries ORDER BY updatedAt DESC, id DESC")
    fun observeAllEntries(): Flow<List<CustomLibraryEntryEntity>>
    @Query("SELECT * FROM custom_library_entries WHERE cardId = :cardId ORDER BY updatedAt DESC, id DESC LIMIT :limit")
    suspend fun getRecentEntries(cardId: Long, limit: Int = 30): List<CustomLibraryEntryEntity>
    @Query("SELECT * FROM custom_library_cards WHERE id = :id")
    suspend fun card(id: Long): CustomLibraryCardEntity?
    @Query("SELECT id FROM custom_library_cards WHERE normalizedName = :name AND id != :exceptId LIMIT 1")
    suspend fun duplicate(name: String, exceptId: Long): Long?
    @Insert suspend fun insertCard(card: CustomLibraryCardEntity): Long
    @Update suspend fun updateCard(card: CustomLibraryCardEntity): Int
    @Query("DELETE FROM custom_library_cards WHERE id = :id")
    suspend fun deleteCustomCard(id: Long): Int
    @Query("SELECT * FROM custom_library_entries WHERE cardId = :cardId ORDER BY updatedAt DESC, id DESC")
    fun observeEntries(cardId: Long): Flow<List<CustomLibraryEntryEntity>>
    @Query("SELECT * FROM custom_library_entries WHERE id = :id AND cardId = :cardId")
    suspend fun entry(cardId: Long, id: Long): CustomLibraryEntryEntity?
    @Query("SELECT * FROM custom_library_entries WHERE cardId = :cardId AND cardKind IS NOT NULL")
    suspend fun secureEntries(cardId: Long): List<CustomLibraryEntryEntity>
    @Insert suspend fun insertEntry(entry: CustomLibraryEntryEntity): Long
    @Update suspend fun updateEntry(entry: CustomLibraryEntryEntity): Int
    @Query("DELETE FROM custom_library_entries WHERE id = :id AND cardId = :cardId")
    suspend fun deleteEntry(cardId: Long, id: Long): Int
    @Query("SELECT attachmentPath FROM custom_library_entries WHERE attachmentPath IS NOT NULL")
    suspend fun attachmentPaths(): List<String>
    @Query("DELETE FROM custom_library_cards")
    suspend fun deleteAllCustomCards()
}
