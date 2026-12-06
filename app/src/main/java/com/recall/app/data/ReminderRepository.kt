package com.recall.app.data

import android.content.Context
import androidx.room.withTransaction
import com.recall.app.data.local.RecallDatabase
import com.recall.app.data.local.ReminderDao
import com.recall.app.data.local.ReminderEntity
import com.recall.app.data.local.ReplayDao
import com.recall.app.data.local.ReplayEventType
import com.recall.app.data.local.replayEvent
import com.recall.app.reminders.ReminderNotifications
import com.recall.app.reminders.ReminderRepeat
import com.recall.app.reminders.ReminderScheduler
import com.recall.app.reminders.ReminderSnooze
import com.recall.app.ui.util.formatReminderFull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Result of [ReminderRepository.rescheduleAllDetailed]. */
data class ReminderRescheduleResult(val armed: Int, val previousTimeZone: ZoneId? = null)

/** Thrown when an enabled reminder would be scheduled for a moment that has already passed. */
class ReminderInPastException : Exception("That time has already passed.")

/**
 * Room is the source of truth; AlarmManager is derived from it.
 *
 * Each write runs in ONE transaction together with its Replay event AND the alarm change. The
 * alarm call is made last inside the transaction, so:
 *  - if the database write fails, no alarm is ever set;
 *  - if the alarm can't be scheduled, the exception rolls the whole transaction back (nothing is
 *    saved, no Replay event) and the caller reports the failure;
 *  - if the commit itself fails after an alarm was set, the alarm is put back to match the
 *    database. A leftover alarm can't misfire anyway: the receiver ignores unknown/disabled ids.
 */
class ReminderRepository(
    private val context: Context,
    private val db: RecallDatabase,
    private val dao: ReminderDao,
    private val replay: ReplayDao,
    private val scheduler: ReminderScheduler,
) {

    private val rescheduleMutex = Mutex()
    private val schedulePreferences by lazy { context.getSharedPreferences("reminder_schedule_prefs", Context.MODE_PRIVATE) }

    fun search(query: String) = dao.search("%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%")

    fun observeAll(): Flow<List<ReminderEntity>> = dao.observeAll()

    /** Enabled reminders still in the future, nearest first (Home → Coming up). */
    fun observeUpcoming(limit: Int): Flow<List<ReminderEntity>> = dao.observeUpcoming(System.currentTimeMillis(), limit)

    fun observeIds(): Flow<List<Long>> = dao.observeIds()

    suspend fun get(id: Long): ReminderEntity? = dao.get(id)

    /** Returns the new id. Throws [ReminderInPastException] for a past time on an enabled reminder. */
    suspend fun create(title: String, note: String?, scheduledAt: Long, enabled: Boolean = true, repeat: ReminderRepeat? = null, highPriority: Boolean = false): Long = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        if (enabled && scheduledAt <= now) throw ReminderInPastException()
        val storedRepeat = repeat?.pinnedFor(scheduledAt)
        var armedId: Long? = null
        try {
            return@access db.withTransaction {
                val id = dao.insert(
                    ReminderEntity(
                        title = title,
                        note = note?.takeIf { it.isNotBlank() },
                        scheduledAt = scheduledAt,
                        enabled = enabled,
                        createdAt = now,
                        updatedAt = now,
                        repeatRule = storedRepeat?.name,
                        highPriority = highPriority,
                    )
                )
                replay.insert(replayEvent(ReplayEventType.REMINDER_CREATED, id, title, formatReminderFull(scheduledAt), now))
                if (enabled) {
                    scheduler.schedule(id, scheduledAt)
                    armedId = id
                }
                id
            }
        } catch (e: Exception) {
            armedId?.let { scheduler.cancel(it) }
            throw e
        }
    }

    /**
     * Updates content, time or repeat rule. Replaces any pending alarm. Throws [IllegalStateException] if the
     * reminder no longer exists. Nothing is written when nothing changed.
     */
    suspend fun update(id: Long, title: String, note: String?, scheduledAt: Long, enabled: Boolean, repeat: ReminderRepeat? = null, highPriority: Boolean = false): Unit = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        if (enabled && scheduledAt <= now) throw ReminderInPastException()
        val storedRepeat = repeat?.pinnedFor(scheduledAt)
        var before: ReminderEntity? = null
        var alarmTouched = false
        try {
            db.withTransaction<Unit> {
                val old = dao.get(id) ?: error("Reminder $id no longer exists")
                before = old
                val unchanged = old.title == title && old.note == note &&
                    old.scheduledAt == scheduledAt && old.enabled == enabled && old.repeatRule == storedRepeat?.name && old.highPriority == highPriority
                if (unchanged) return@withTransaction
                check(dao.update(id, title, note, scheduledAt, enabled, storedRepeat?.name, highPriority, now) == 1) { "Reminder $id no longer exists" }
                replay.insert(replayEvent(ReplayEventType.REMINDER_UPDATED, id, title, formatReminderFull(scheduledAt), now))
                alarmTouched = true
                if (enabled) scheduler.schedule(id, scheduledAt) else scheduler.cancel(id)
            }
        } catch (e: Exception) {
            if (alarmTouched) restoreAlarm(before)
            throw e
        }
        ReminderSnooze.cancel(context, id)
    }

    /** Updates highPriority flag without rescheduling or throwing past time exceptions. */
    suspend fun setHighPriority(id: Long, highPriority: Boolean): Unit = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        db.withTransaction {
            check(dao.setHighPriority(id, highPriority, now) == 1) { "Reminder $id no longer exists" }
        }
    }

    /**
     * The switch on a reminder row. Disabling cancels the alarm and keeps the row. Enabling
     * re-arms it, but throws [ReminderInPastException] if its time has already passed (the user
     * must pick a new time first). No Replay event: switching on/off isn't a content change.
     */
    suspend fun setEnabled(id: Long, enabled: Boolean): Unit = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        var before: ReminderEntity? = null
        var alarmTouched = false
        try {
            db.withTransaction<Unit> {
                val old = dao.get(id) ?: error("Reminder $id no longer exists")
                before = old
                if (old.enabled == enabled) return@withTransaction
                if (enabled && old.scheduledAt <= now) {
                    val repeat = ReminderRepeat.fromStored(old.repeatRule)
                    if (repeat != null) {
                        val pinned = repeat.pinnedFor(old.scheduledAt)
                        val next = pinned.nextAfter(old.scheduledAt, now)
                        if (next != null) {
                            check(dao.update(id, old.title, old.note, next, true, pinned.toStored(), old.highPriority, now) == 1) { "Reminder $id no longer exists" }
                            alarmTouched = true
                            scheduler.schedule(id, next)
                            return@withTransaction
                        } else {
                            throw ReminderInPastException()
                        }
                    } else {
                        throw ReminderInPastException()
                    }
                }
                check(dao.setEnabled(id, enabled, now) == 1) { "Reminder $id no longer exists" }
                alarmTouched = true
                if (enabled) scheduler.schedule(id, old.scheduledAt) else scheduler.cancel(id)
            }
        } catch (e: Exception) {
            if (alarmTouched) restoreAlarm(before)
            throw e
        }
        ReminderSnooze.cancel(context, id)
    }

    /**
     * "Remind me later" on the reminder card. A one-time reminder that has fired is switched off, which the Reminders
     * page lists as completed. So it is moved to the new time and switched back on, and the page shows it coming up
     * again. Repeating reminders already point at their next occurrence, so they use the separate snooze and keep their
     * schedule. Returns false if it couldn't be set.
     */
    suspend fun snoozeFromCard(id: Long, delayMillis: Long): Boolean {
        val old = get(id) ?: return false
        if (ReminderRepeat.fromStored(old.repeatRule) != null) return ReminderSnooze.schedule(context, id, delayMillis)
        return try {
            com.recall.app.backup.RecallDataGate.access {
                val now = System.currentTimeMillis()
                val trigger = now + delayMillis
                var alarmTouched = false
                try {
                    db.withTransaction<Unit> {
                        val r = dao.get(id) ?: error("Reminder $id no longer exists")
                        check(dao.update(id, r.title, r.note, trigger, true, r.repeatRule, r.highPriority, now) == 1) { "Reminder $id no longer exists" }
                        alarmTouched = true
                        scheduler.schedule(id, trigger)
                    }
                } catch (e: Exception) {
                    if (alarmTouched) restoreAlarm(old)
                    throw e
                }
                ReminderSnooze.cancel(context, id)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Snapshots title/time into a "Deleted" event, removes the row, then cancels its alarm. */
    suspend fun delete(id: Long): Unit = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        db.withTransaction<Unit> {
            val old = dao.get(id)
            val removed = dao.delete(id)
            if (removed > 0 && old != null) {
                replay.insert(replayEvent(ReplayEventType.REMINDER_DELETED, id, old.title, formatReminderFull(old.scheduledAt), now))
            }
        }
        // Always, even if the row was already gone: a deleted reminder must never fire.
        scheduler.cancel(id)
        ReminderSnooze.cancel(context, id)
    }

    /** Deletes only completed rows from the snapshot; active, upcoming and missed reminders are guarded in SQL. */
    suspend fun deleteCompleted(ids: Set<Long>): Int = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        val removed = mutableListOf<ReminderEntity>()
        db.withTransaction {
            ids.distinct().forEach { id ->
                val old = dao.get(id) ?: return@forEach
                if (old.enabled || old.scheduledAt > now) return@forEach
                if (dao.delete(id) > 0) {
                    removed += old
                    replay.insert(replayEvent(ReplayEventType.REMINDER_DELETED, old.id, old.title, formatReminderFull(old.scheduledAt), now))
                }
            }
        }
        removed.forEach { old ->
            scheduler.cancel(old.id)
            ReminderSnooze.cancel(context, old.id)
        }
        removed.size
    }

    /**
     * Called when the alarm fires:
     * One-time: the reminder is switched off (kept in the database) so it can't fire again.
     * Repeating: it moves to its next occurrence and stays on.
     */
    suspend fun markFired(id: Long): ReminderEntity? = rescheduleMutex.withLock {
        com.recall.app.backup.RecallDataGate.access {
            val now = System.currentTimeMillis()
            return@access db.withTransaction {
                val r = dao.get(id) ?: return@withTransaction null
                if (!r.enabled) return@withTransaction null
                // An alarm that arrives early must be put back, not dropped. Dropping it leaves no alarm at all.
                if (r.scheduledAt > now + STALE_ALARM_SLACK_MS) {
                    scheduler.schedule(id, r.scheduledAt)
                    return@withTransaction null
                }
                val repeat = ReminderRepeat.fromStored(r.repeatRule)
                if (repeat != null) {
                    // Repeating: stay enabled and arm the next occurrence instead of switching off.
                    val pinned = repeat.pinnedFor(r.scheduledAt)
                    val next = pinned.nextAfter(r.scheduledAt, now)
                    if (next != null) {
                        val advanced = pinned.advanceOccurrence()
                        dao.update(r.id, r.title, r.note, next, true, advanced.toStored(), r.highPriority, now)
                        scheduler.schedule(id, next)
                    } else {
                        dao.setEnabled(id, false, now)
                        scheduler.cancel(id)
                    }
                } else dao.setEnabled(id, false, now)
                // A snooze left over from the previous ring must not fire again on top of this one.
                ReminderSnooze.cancel(context, id)
                r
            }
        }
    }

    /**
     * The reminder was answered and read out: it is done. A one-time reminder is switched off (kept as Completed, which
     * firing already does, so this is safe to repeat); a repeating one keeps its next occurrence. Any pending snooze is cleared
     * so a finished reminder can't ring again.
     */
    suspend fun markCompleted(id: Long): Unit = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        db.withTransaction<Unit> {
            val r = dao.get(id) ?: return@withTransaction
            if (ReminderRepeat.fromStored(r.repeatRule) == null && r.enabled) {
                dao.setEnabled(id, false, now)
                scheduler.cancel(id)
            }
        }
        ReminderSnooze.cancel(context, id)
    }

    /** Deletes the reminders older versions created for warranties (they are automatic alerts now). Quiet: no Replay entries. */
    suspend fun removeAutoWarrantyReminders(): Int = com.recall.app.backup.RecallDataGate.access {
        val ids = dao.autoWarrantyIds()
        ids.forEach { id ->
            if (dao.delete(id) > 0) {
                scheduler.cancel(id)
                ReminderSnooze.cancel(context, id)
            }
        }
        ids.size
    }

    /** Keep completed/missed one-time reminders for 24 hours after their actual scheduled time. */
    suspend fun cleanupExpired(now:Long=System.currentTimeMillis()):Int = com.recall.app.backup.RecallDataGate.access {
        val cutoff=now-24L*60*60*1000
        var removed=0
        db.withTransaction {
            for(old in dao.expired(cutoff)) {
                // Selection and deletion share the transaction: an edit cannot move a candidate into the future between them.
                if(dao.delete(old.id)>0) {
                    scheduler.cancel(old.id)
                    ReminderSnooze.cancel(context, old.id)
                    replay.insert(replayEvent(ReplayEventType.REMINDER_DELETED,old.id,old.title,formatReminderFull(old.scheduledAt),now))
                    removed++
                }
            }
        }
        removed
    }

    /** Re-arms every enabled, future reminder (boot, app update, app start). Returns how many were armed. */
    suspend fun rescheduleAll(): Int = rescheduleAllDetailed().armed

    /** Also returns the timezone used by the previous successful alarm reconciliation, for date-only alerts. */
    suspend fun rescheduleAllDetailed(): ReminderRescheduleResult = rescheduleMutex.withLock {
        com.recall.app.backup.RecallDataGate.access {
            val now = System.currentTimeMillis()
            var armed = 0
            val currentZone = ZoneId.systemDefault()
            val previousZone = schedulePreferences.getString(KEY_LAST_TIME_ZONE, null)
                ?.let { runCatching { ZoneId.of(it) }.getOrNull() }

            val timezoneShiftedIds = mutableSetOf<Long>()
            if (previousZone != null && previousZone != currentZone) {
                db.withTransaction {
                    for (r in dao.getEnabledRepeating()) {
                        val localDateTime = Instant.ofEpochMilli(r.scheduledAt).atZone(previousZone).toLocalDateTime()
                        val adjusted = localDateTime.atZone(currentZone).toInstant().toEpochMilli()
                        if (r.scheduledAt > now && adjusted <= now) {
                            timezoneShiftedIds.add(r.id)
                        }
                        dao.updateScheduledAt(r.id, adjusted, now)
                    }
                }
            }
            schedulePreferences.edit().putString(KEY_LAST_TIME_ZONE, currentZone.id).commit()

            val pastCutoff = now - 24L * 60 * 60 * 1000

            // Repeating reminders missed while the device was off roll forward to their next occurrence.
            // If the reminder is due right now (within STALE_ALARM_SLACK_MS), do not advance it here;
            // it is currently firing or about to be handled by markFired.
            for (r in dao.getEnabledRepeating()) {
                val repeat = ReminderRepeat.fromStored(r.repeatRule) ?: continue
                if (r.scheduledAt <= now) {
                    if (now - r.scheduledAt <= STALE_ALARM_SLACK_MS && r.id !in timezoneShiftedIds) continue
                    try {
                        if (r.scheduledAt >= pastCutoff && r.id !in timezoneShiftedIds) {
                            ReminderNotifications.showMissedPastReminder(context, r)
                        }
                        val pinned = repeat.pinnedFor(r.scheduledAt)
                        val next = pinned.nextAfter(r.scheduledAt, now)
                        if (next != null) {
                            if (pinned.toStored() == r.repeatRule) dao.updateScheduledAt(r.id, next, now)
                            else dao.update(r.id, r.title, r.note, next, true, pinned.toStored(), r.highPriority, now)
                        } else {
                            dao.setEnabled(r.id, false, now)
                            scheduler.cancel(r.id)
                        }
                    } catch (_: Exception) {}
                }
            }
            // One-time reminders scheduled to fire while the phone was off/rebooting:
            // Within past 24 hours: mark disabled and notify user quietly so the alarm is not missed silently without ringing.
            for (r in dao.getEnabledPastOneTime(now)) {
                try {
                    dao.setEnabled(r.id, false, now)
                    if (r.scheduledAt >= pastCutoff) {
                        ReminderNotifications.showMissedPastReminder(context, r)
                    }
                } catch (_: Exception) {}
            }
            for (r in dao.getEnabledFuture(now)) {
                try {
                    scheduler.schedule(r.id, r.scheduledAt)
                    armed++
                } catch (_: Exception) {
                    // One bad alarm must not stop the rest from being restored.
                }
            }
            ReminderRescheduleResult(armed, previousZone)
        }
    }

    /** Puts the alarm back to match [old] after a failed write. Best effort. */
    private fun restoreAlarm(old: ReminderEntity?) {
        if (old == null) return
        try {
            if (old.enabled && old.scheduledAt > System.currentTimeMillis()) scheduler.schedule(old.id, old.scheduledAt)
            else scheduler.cancel(old.id)
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val KEY_LAST_TIME_ZONE = "last_scheduled_zone_id"
        /** An alarm may arrive slightly before the stored time on some devices. */
        const val STALE_ALARM_SLACK_MS = 60_000L
    }
}
