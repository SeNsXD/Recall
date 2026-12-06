package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps the small set of Things the user wants surfaced on Home. */
class ThingPinRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _pinnedIds = MutableStateFlow(readIds())
    val pinnedIds: StateFlow<Set<Long>> = _pinnedIds.asStateFlow()

    @Synchronized
    fun toggle(id: Long): PinResult {
        val current = _pinnedIds.value.toMutableSet()
        if (id in current) {
            current.remove(id)
            persist(current)
            return PinResult.Unpinned
        }
        if (current.size >= MAX_PINNED) return PinResult.LimitReached
        current.add(id)
        persist(current)
        return PinResult.Pinned
    }

    /** Removes pins whose Thing was deleted, preventing an old id from resurfacing later. */
    @Synchronized
    fun prune(validIds: Set<Long>) {
        val cleaned = _pinnedIds.value.intersect(validIds)
        if (cleaned != _pinnedIds.value) persist(cleaned)
    }

    private fun readIds(): Set<Long> = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
        .mapNotNull { it.toLongOrNull() }
        .take(MAX_PINNED)
        .toSet()

    @Synchronized
    internal fun reloadAfterRestore() { _pinnedIds.value=readIds() }

    private fun persist(ids: Set<Long>) {
        val limited = ids.take(MAX_PINNED).toSet()
        prefs.edit().putStringSet(KEY_IDS, limited.map(Long::toString).toSet()).apply()
        _pinnedIds.value = limited
    }

    companion object {
        const val MAX_PINNED = 4
        private const val PREFS = "recall_home_pins"
        private const val KEY_IDS = "thing_ids"
    }
}

enum class PinResult { Pinned, Unpinned, LimitReached }
