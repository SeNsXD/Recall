package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.local.BinEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BinViewModel(app: Application) : AndroidViewModel(app) {
    private val recallApp = app as RecallApplication
    private val repository = recallApp.binRepository
    private val libraryState = recallApp.libraryCardStateRepository
    val items: StateFlow<List<BinEntity>> = repository.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val lockedKeys = (app as RecallApplication).libraryCardStateRepository.lockedKeys
    init { viewModelScope.launch { runCatching { repository.cleanupExpired() } } }
    fun restore(item: BinEntity, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        onResult(runCatching { repository.restore(item.id) }.getOrDefault(false))
    }
    fun deletePermanently(item: BinEntity, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val removed = runCatching { repository.deletePermanently(item.id) }.getOrDefault(false)
        if (removed) libraryState.removeItemKeys(keysForPurge(setOf(item.id)))
        onResult(removed)
    }
    fun clear(ids: Collection<Long>? = null, onResult: (Int?) -> Unit) = viewModelScope.launch {
        val all = items.value
        val keys = keysForPurge(ids?.toSet() ?: all.map { it.id }.toSet())
        val removed = runCatching { repository.clear(ids) }.getOrNull()
        if (removed != null && removed > 0) libraryState.removeItemKeys(keys)
        onResult(removed)
    }
    fun clearAll(onResult: (Int?) -> Unit) = clear(null, onResult)

    private fun keysForPurge(ids: Set<Long>): Set<String> {
        val all = items.value
        val selected = all.filter { it.id in ids }
        val groups = selected.mapNotNull { row ->
            runCatching { org.json.JSONObject(row.payload).optString("folderDeletionGroup").takeIf { it.isNotBlank() } }.getOrNull()
        }.toSet()
        val rows = (selected + all.filter { row ->
            runCatching { org.json.JSONObject(row.payload).optString("folderDeletionGroup") in groups }.getOrDefault(false)
        }).distinctBy { it.id }
        return buildSet {
            rows.forEach { row -> when (row.itemType) {
                "MEMORY" -> add("memory-${row.originalId}")
                "THING" -> add("thing-${row.originalId}")
                "SMART_NOTE" -> add("smartnote-${row.originalId}")
                "FILE" -> add("file-${row.originalId}")
                "FILE_FOLDER" -> add("folder-${row.originalId}")
                "KNOWLEDGE" -> add("knowledge-${row.originalId}")
            } }
        }
    }
}
