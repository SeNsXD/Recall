package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface ThingDao {

    @Insert
    suspend fun insert(thing: ThingEntity): Long

    /** Leaves createdAt untouched on purpose. Returns the number of rows changed. */
    @Query(
        "UPDATE things SET name = :name, location = :location, note = :note, " +
            "updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun update(id: Long, name: String, location: String, note: String?, updatedAt: Long): Int

    /** Same as [update] but also sets the photo (pass null to clear it). */
    @Query(
        "UPDATE things SET name = :name, location = :location, note = :note, " +
            "photoPath = :photoPath, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun updateWithPhoto(
        id: Long, name: String, location: String, note: String?, photoPath: String?, updatedAt: Long,
    ): Int

    @Query("SELECT photoPath FROM things WHERE photoPath IS NOT NULL")
    suspend fun photoPaths(): List<String>

    @Query("DELETE FROM things WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT * FROM things WHERE id = :id")
    suspend fun get(id: Long): ThingEntity?

    @Query("SELECT * FROM things ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<ThingEntity>>

    /** Ids of the Things that currently exist (Replay uses this to know which events can open an item). */
    @Query("SELECT id FROM things")
    fun observeIds(): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM things")
    fun observeCount(): Flow<Int>

    /** Built by [com.recall.app.data.ThingRepository]; always parameterised, never string-concatenated. */
    @RawQuery(observedEntities = [ThingEntity::class])
    fun search(query: SupportSQLiteQuery): Flow<List<ThingEntity>>

    /** Bulk reset only (Delete all Recall data). Writes no Replay event. */
    @Query("DELETE FROM things")
    suspend fun deleteAll(): Int
}
