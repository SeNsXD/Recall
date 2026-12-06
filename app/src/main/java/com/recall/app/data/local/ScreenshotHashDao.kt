package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ScreenshotHashDao {
    @Query("SELECT * FROM screenshot_hashes")
    suspend fun getAll(): List<ScreenshotHashEntity>

    @Query("SELECT * FROM screenshot_hashes WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): ScreenshotHashEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScreenshotHashEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ScreenshotHashEntity>)

    @Query("DELETE FROM screenshot_hashes WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

    @Query("DELETE FROM screenshot_hashes WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM screenshot_hashes")
    suspend fun deleteAll()
}
