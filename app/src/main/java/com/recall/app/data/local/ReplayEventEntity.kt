package com.recall.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ReplayEntityType { MEMORY, THING, REMINDER, DROP, FILE, KNOWLEDGE }

/**
 * Everything Replay records. Stored by [name], so values must never be renamed once released
 * (add new ones instead).
 */
enum class ReplayEventType(val entityType: ReplayEntityType) {
    MEMORY_CREATED(ReplayEntityType.MEMORY),
    MEMORY_UPDATED(ReplayEntityType.MEMORY),
    MEMORY_DELETED(ReplayEntityType.MEMORY),
    THING_CREATED(ReplayEntityType.THING),
    THING_UPDATED(ReplayEntityType.THING),
    THING_DELETED(ReplayEntityType.THING),
    REMINDER_CREATED(ReplayEntityType.REMINDER),
    REMINDER_UPDATED(ReplayEntityType.REMINDER),
    REMINDER_DELETED(ReplayEntityType.REMINDER),
    DROP_ADDED(ReplayEntityType.DROP),
    DROP_DELETED(ReplayEntityType.DROP),
    DROP_EXPIRED(ReplayEntityType.DROP),
    DROP_SAVED(ReplayEntityType.DROP),
    FILE_DELETED(ReplayEntityType.FILE),
    FILE_CREATED(ReplayEntityType.FILE),
    KNOWLEDGE_CREATED(ReplayEntityType.KNOWLEDGE),
    KNOWLEDGE_DELETED(ReplayEntityType.KNOWLEDGE);

    val isDeletion: Boolean get() = this == MEMORY_DELETED || this == THING_DELETED || this == REMINDER_DELETED || this == DROP_DELETED || this == DROP_EXPIRED || this == FILE_DELETED || this == KNOWLEDGE_DELETED

    companion object {
        /** Null for a value this version of the app doesn't know, so such rows are skipped, not crashed on. */
        fun fromName(name: String): ReplayEventType? = entries.firstOrNull { it.name == name }
    }
}

/**
 * One persisted, text-only Replay event. [title] and [details] are a snapshot taken when the
 * action happened, so the event stays readable after the Memory/Thing changes or is deleted.
 * No foreign key on purpose: Replay history must outlive the item. Photos are never stored here.
 */
@Entity(tableName = "replay_events", indices = [Index(value = ["timestamp"])])
data class ReplayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** A [ReplayEventType] name. */
    val eventType: String,
    /** A [ReplayEntityType] name. */
    val entityType: String,
    val entityId: Long,
    val title: String,
    /** Memory: its category. Thing: its location. Reminder: its scheduled date/time. Drop: none. May be null. */
    val details: String?,
    /** Epoch milliseconds. */
    val timestamp: Long,
)

/** The details line of a Receipt/Warranty/Subscription/Snap event: "Receipt · ₹4,299". The Timeline reads the kind back from it. */
fun knowledgeReplayDetails(type: String, amount: Double?): String {
    val label = when (type) {
        "RECEIPT" -> "Receipt"; "WARRANTY" -> "Warranty"; "SUBSCRIPTION" -> "Subscription"; "VOICE_NOTE" -> "Voice note"; else -> "Snap"
    }
    val money = amount?.takeIf { it > 0.0 }?.let {
        "₹" + if (it % 1.0 == 0.0) String.format(java.util.Locale.US, "%,.0f", it) else String.format(java.util.Locale.US, "%,.2f", it)
    }
    return if (money == null) label else "$label · $money"
}

fun replayEvent(type: ReplayEventType, entityId: Long, title: String, details: String?, timestamp: Long) =
    ReplayEventEntity(
        eventType = type.name,
        entityType = type.entityType.name,
        entityId = entityId,
        title = title,
        details = details,
        timestamp = timestamp,
    )
