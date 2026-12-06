package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.local.ReplayEntityType
import com.recall.app.data.local.ReplayEventEntity
import com.recall.app.data.local.ReplayEventType
import com.recall.app.model.ReplayEvent
import com.recall.app.model.ReplayFilter
import com.recall.app.model.ReplayKind
import com.recall.app.model.ReplayRange
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.util.ReplayDayClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * [loaded] is false until the database has answered, so the empty state never flashes.
 * [hasAnyEvents] is about ALL stored events (ignoring chips) and picks the right empty message.
 */
data class ReplayUiState(
    val range: ReplayRange = ReplayRange.AllTime,
    val filter: ReplayFilter = ReplayFilter.All,
    val groups: List<Pair<String, List<ReplayEvent>>> = emptyList(),
    val loaded: Boolean = false,
    val hasAnyEvents: Boolean = false,
    /** Things saved or added since Monday (deletions not counted), and the same per day Monday..Sunday. */
    val weekTotal: Int = 0,
    val weekBars: List<Int> = List(7) { 0 },
    val todayIndex: Int = 0,
)

class ReplayViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).replayRepository

    private val range = MutableStateFlow(ReplayRange.AllTime)
    private val filter = MutableStateFlow(ReplayFilter.All)

    // combine() takes at most five flows, so the two chip selections are paired first.
    private val chips = combine(range, filter) { r, f -> r to f }

    val state: StateFlow<ReplayUiState> = combine(
        chips, repo.observeEvents(), repo.observeMemoryIds(), repo.observeThingIds(), repo.observeReminderIds(),
    ) { (r, f), events, memoryIds, thingIds, reminderIds ->
        build(r, f, events, memoryIds.toHashSet(), thingIds.toHashSet(), reminderIds.toHashSet())
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReplayUiState())

    fun onRange(r: ReplayRange) { range.value = r }
    fun onFilter(f: ReplayFilter) { filter.value = f }

    private fun build(
        r: ReplayRange,
        f: ReplayFilter,
        stored: List<ReplayEventEntity>,
        memoryIds: Set<Long>,
        thingIds: Set<Long>,
        reminderIds: Set<Long>,
    ): ReplayUiState {
        val clock = ReplayDayClock(System.currentTimeMillis())
        // Stored newest first; groupBy keeps that order inside and across days.
        val events = stored.mapNotNull { toUi(it, clock, memoryIds, thingIds, reminderIds) }
        val shown = events.filter { e ->
            (r.dayKey == null || e.dayKey == r.dayKey) && (f.kind == null || e.kind == f.kind)
        }
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val bars = IntArray(7)
        stored.forEach { e ->
            val type = ReplayEventType.fromName(e.eventType) ?: return@forEach
            if (type.isDeletion || type == ReplayEventType.DROP_EXPIRED) return@forEach
            val day = java.time.Instant.ofEpochMilli(e.timestamp).atZone(zone).toLocalDate()
            val index = java.time.temporal.ChronoUnit.DAYS.between(monday, day).toInt()
            if (index in 0..6) bars[index]++
        }
        return ReplayUiState(
            range = r,
            filter = f,
            groups = shown.groupBy { it.dayLabel }.toList(),
            loaded = true,
            hasAnyEvents = events.isNotEmpty(),
            weekTotal = bars.sum(),
            weekBars = bars.toList(),
            todayIndex = (today.dayOfWeek.value - 1).coerceIn(0, 6),
        )
    }

    private fun toUi(
        e: ReplayEventEntity,
        clock: ReplayDayClock,
        memoryIds: Set<Long>,
        thingIds: Set<Long>,
        reminderIds: Set<Long>,
    ): ReplayEvent? {
        // An event type this version doesn't know is skipped rather than crashing.
        val type = ReplayEventType.fromName(e.eventType) ?: return null
        val (action, kind) = when (type) {
            ReplayEventType.MEMORY_CREATED -> "Saved" to ReplayKind.Memory
            ReplayEventType.MEMORY_UPDATED -> "Updated" to ReplayKind.Memory
            ReplayEventType.MEMORY_DELETED -> "Deleted" to ReplayKind.Memory
            ReplayEventType.THING_CREATED -> "Saved" to ReplayKind.Thing
            ReplayEventType.THING_UPDATED -> "Updated" to ReplayKind.Thing
            ReplayEventType.THING_DELETED -> "Deleted" to ReplayKind.Thing
            ReplayEventType.REMINDER_CREATED -> "Created" to ReplayKind.Reminder
            ReplayEventType.REMINDER_UPDATED -> "Updated" to ReplayKind.Reminder
            ReplayEventType.REMINDER_DELETED -> "Deleted" to ReplayKind.Reminder
            ReplayEventType.DROP_ADDED -> "Captured" to ReplayKind.Snap
            ReplayEventType.DROP_DELETED -> "Deleted" to ReplayKind.Snap
            ReplayEventType.DROP_SAVED -> "Saved" to ReplayKind.File
            ReplayEventType.DROP_EXPIRED -> return null // the 24h clean-up is noise, not something the person did
            ReplayEventType.FILE_CREATED -> "Saved" to ReplayKind.File
            ReplayEventType.FILE_DELETED -> "Deleted" to ReplayKind.File
            ReplayEventType.KNOWLEDGE_CREATED -> "Saved" to knowledgeKind(e.details)
            ReplayEventType.KNOWLEDGE_DELETED -> "Deleted" to knowledgeKind(e.details)
        }
        // Receipts, warranties and subscriptions keep "Receipt · ₹4,299" in details: the kind is the first part, the rest is shown.
        val rest = if (type.entityType == ReplayEntityType.KNOWLEDGE) e.details?.substringAfter(" · ", "")?.takeIf { it.isNotBlank() } else e.details?.takeIf { it.isNotBlank() }
        val isMoney = rest?.startsWith("₹") == true
        // Only events whose item still exists open it. Ids are never reused (AUTOINCREMENT), so a
        // deleted item's old events can never point at a different one. Deletion events never navigate.
        val route = when {
            type.isDeletion -> null
            type.entityType == ReplayEntityType.MEMORY && e.entityId in memoryIds -> Routes.editMemory(e.entityId)
            type.entityType == ReplayEntityType.THING && e.entityId in thingIds -> Routes.editThing(e.entityId)
            type.entityType == ReplayEntityType.REMINDER && e.entityId in reminderIds -> Routes.reminderForm(e.entityId.toString())
            else -> null
        }
        return ReplayEvent(
            id = e.id.toString(),
            dayKey = clock.dayKey(e.timestamp),
            dayLabel = clock.dayLabel(e.timestamp),
            time = clock.time(e.timestamp),
            action = action,
            detail = e.title,
            kind = kind,
            secondary = if (isMoney) null else rest,
            targetRoute = route,
            tag = action,
            deleted = type.isDeletion,
            badge = if (isMoney) rest else null,
        )
    }

    private fun knowledgeKind(details: String?): ReplayKind = when (details?.substringBefore(" · ")) {
        "Receipt" -> ReplayKind.Receipt
        "Warranty" -> ReplayKind.Warranty
        "Subscription" -> ReplayKind.Subscription
        else -> ReplayKind.Snap
    }
}
