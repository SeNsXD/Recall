package com.recall.app.data

import com.recall.app.data.local.MemoryDao
import com.recall.app.data.local.ReminderDao
import com.recall.app.data.local.ReplayDao
import com.recall.app.data.local.ReplayEventEntity
import com.recall.app.data.local.ThingDao
import kotlinx.coroutines.flow.Flow

/** Read side of Replay. Events are only ever written by the Memory, Thing and Reminder repositories. */
class ReplayRepository(
    private val replay: ReplayDao,
    private val memories: MemoryDao,
    private val things: ThingDao,
    private val reminders: ReminderDao,
) {
    /** Newest first. */
    fun observeEvents(): Flow<List<ReplayEventEntity>> = replay.observeAll()

    /** Which Memories / Things still exist, so only their events open an item. */
    fun observeMemoryIds(): Flow<List<Long>> = memories.observeIds()
    fun observeThingIds(): Flow<List<Long>> = things.observeIds()
    fun observeReminderIds(): Flow<List<Long>> = reminders.observeIds()
}
