package com.recall.app.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "ask_messages", indices = [Index(value = ["conversationId"])])
data class AskMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val role: String,
    val displayText: String,
    val timestamp: Long,
    val cardType: String? = null,
    val cardTitle: String? = null,
    val cardDetail: String? = null,
    val cardAction: String? = null,
    val cardTarget: String? = null,
    val attachmentUri: String? = null,
    val attachmentName: String? = null,
)

data class ConversationSummary(
    val conversationId: String,
    val lastTimestamp: Long,
    val previewText: String?,
)

@Dao
interface AskMessageDao {
    @Insert suspend fun insert(messages: List<AskMessageEntity>)
    @Query("SELECT * FROM ask_messages WHERE conversationId = :conversationId ORDER BY id")
    fun observe(conversationId: String): Flow<List<AskMessageEntity>>
    @Query("SELECT DISTINCT conversationId FROM ask_messages ORDER BY id DESC")
    fun conversations(): Flow<List<String>>
    @Query("SELECT conversationId, MAX(timestamp) as lastTimestamp, (SELECT displayText FROM ask_messages m2 WHERE m2.conversationId = m1.conversationId AND m2.role = 'user' ORDER BY m2.id ASC LIMIT 1) as previewText FROM ask_messages m1 GROUP BY conversationId ORDER BY lastTimestamp DESC")
    fun conversationSummaries(): Flow<List<ConversationSummary>>
    /** Keep only the newest sanitized transcript rows on device. */
    @Query("DELETE FROM ask_messages WHERE id NOT IN (SELECT id FROM ask_messages ORDER BY id DESC LIMIT :retain)")
    suspend fun prune(retain: Int)
    @Query("DELETE FROM ask_messages") suspend fun deleteAll()
}
