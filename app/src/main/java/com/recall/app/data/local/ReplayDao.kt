package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReplayDao {

    /** Always called from inside the same transaction as the write it describes. */
    @Insert
    suspend fun insert(event: ReplayEventEntity): Long

    @Query("SELECT * FROM replay_events ORDER BY timestamp DESC, id DESC")
    fun observeAll(): Flow<List<ReplayEventEntity>>

    /** Bulk reset only (Delete all Recall data). */
    @Query("DELETE FROM replay_events")
    suspend fun deleteAll(): Int
}
