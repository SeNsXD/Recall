package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine

/**
 * Archive is a visibility flag only: archived items stay fully stored (rows, files, previews, metadata)
 * and are simply hidden from their normal lists. Keys match [RecallSearchResult.key] ("memory-1",
 * "thing-2", "file-3", "knowledge-4") plus "custom-entry-N" for Custom Library entries.
 * Built-in Library categories are never archivable: only individual user items have keys here.
 */
class ArchiveRepository(context: Context) {
    private val prefs = context.getSharedPreferences("recall_archive", Context.MODE_PRIVATE)
    private val _keys = MutableStateFlow(prefs.getStringSet(KEY, emptySet()).orEmpty().toSet())
    val keys: StateFlow<Set<String>> = _keys.asStateFlow()

    @Synchronized internal fun reloadAfterRestore() { _keys.value = prefs.getStringSet(KEY, emptySet()).orEmpty().toSet() }

    @Synchronized fun archive(key: String) = update(_keys.value + key)
    @Synchronized fun restore(key: String) { if (key in _keys.value) update(_keys.value - key) }
    private fun update(next: Set<String>) {
        prefs.edit().putStringSet(KEY, next).apply()
        _keys.value = next
    }

    /** Hides archived items from a list flow. */
    fun <T> hide(source: Flow<List<T>>, keyOf: (T) -> String): Flow<List<T>> =
        combine(source, keys) { list, hidden -> if (hidden.isEmpty()) list else list.filterNot { keyOf(it) in hidden } }

    private companion object { const val KEY = "archived_keys" }
}

fun customEntryKey(id: Long) = "custom-entry-$id"
