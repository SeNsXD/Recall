package com.recall.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {

    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    /** Leaves createdAt untouched on purpose. Returns the number of rows changed. */
    @Query(
        "UPDATE reminders SET title = :title, note = :note, scheduledAt = :scheduledAt, " +
            "enabled = :enabled, repeatRule = :repeatRule, highPriority = :highPriority, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun update(id: Long, title: String, note: String?, scheduledAt: Long, enabled: Boolean, repeatRule: String?, highPriority: Boolean, updatedAt: Long): Int

    /** Moves a repeating reminder to its next occurrence. */
    @Query("UPDATE reminders SET scheduledAt = :scheduledAt, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateScheduledAt(id: Long, scheduledAt: Long, updatedAt: Long): Int

    /** Enabled repeating reminders; boot / app start roll any missed ones forward. */
    @Query("SELECT * FROM reminders WHERE enabled = 1 AND repeatRule IS NOT NULL")
    suspend fun getEnabledRepeating(): List<ReminderEntity>

    /** Reminders that older versions created by themselves for a warranty's end date. */
    @Query("SELECT id FROM reminders WHERE title LIKE '% warranty ends in % days' AND note LIKE 'Ends %'")
    suspend fun autoWarrantyIds(): List<Long>

    @Query("UPDATE reminders SET enabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean, updatedAt: Long): Int

    @Query("UPDATE reminders SET highPriority = :highPriority, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setHighPriority(id: Long, highPriority: Boolean, updatedAt: Long): Int

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun get(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders ORDER BY scheduledAt ASC, id ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    /** Enabled reminders still in the future, nearest first. [now] is epoch milliseconds. */
    @Query("SELECT * FROM reminders WHERE enabled = 1 AND scheduledAt > :now ORDER BY scheduledAt ASC, id ASC LIMIT :limit")
    fun observeUpcoming(now: Long, limit: Int): Flow<List<ReminderEntity>>

    /** What boot / app start re-arms. */
    @Query("SELECT * FROM reminders WHERE enabled = 1 AND scheduledAt > :now")
    suspend fun getEnabledFuture(now: Long): List<ReminderEntity>

    /** Enabled one-time reminders that were scheduled in the past. */
    @Query("SELECT * FROM reminders WHERE enabled = 1 AND repeatRule IS NULL AND scheduledAt > 0 AND scheduledAt <= :now")
    suspend fun getEnabledPastOneTime(now: Long): List<ReminderEntity>

    /** Ids of the Reminders that currently exist (Replay uses this to know which events can open one). */
    @Query("SELECT id FROM reminders")
    fun observeIds(): Flow<List<Long>>

    /** Every reminder id, so a bulk reset can cancel each alarm first. */
    @Query("SELECT id FROM reminders")
    suspend fun allIds(): List<Long>

    @Query("SELECT * FROM reminders WHERE title LIKE :pattern ESCAPE '\\' OR note LIKE :pattern ESCAPE '\\' ORDER BY updatedAt DESC")
    fun search(pattern: String): Flow<List<ReminderEntity>>

    /** Completed one-time reminders only. Still-armed rows are left so a missed alarm can be reported first. */
    @Query("SELECT * FROM reminders WHERE enabled = 0 AND scheduledAt > 0 AND scheduledAt <= :cutoff AND repeatRule IS NULL")
    suspend fun expired(cutoff:Long):List<ReminderEntity>

    /** Bulk reset only (Delete all Recall data). Writes no Replay event. */
    @Query("DELETE FROM reminders")
    suspend fun deleteAll(): Int
}
