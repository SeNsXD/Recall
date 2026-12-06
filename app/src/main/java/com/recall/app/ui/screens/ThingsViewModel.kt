package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.PinResult
import com.recall.app.data.local.ThingEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class ThingsViewModel(app: Application) : AndroidViewModel(app) {
    private val recallApp = app as RecallApplication
    private val repo = recallApp.thingRepository

    val pinnedThingIds: StateFlow<Set<Long>> = recallApp.libraryCardStateRepository.pinnedKeys
        .map { keys -> keys.mapNotNull { key -> if (key.startsWith("thing-")) key.substringAfter("thing-").toLongOrNull() else null }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    // Kept separate from [things] so the text field always reflects typing immediately.
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Null until the database has answered, so the empty state never flashes. */
    val things: StateFlow<List<ThingEntity>?> = _query
        .flatMapLatest { recallApp.archiveRepository.hide(repo.search(it)) { t -> "thing-${t.id}" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun deleteThing(id:Long,onMessage:(String)->Unit) {
        viewModelScope.launch {
            try { repo.delete(id);onMessage("Deleted") }
            catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(_:Exception) { onMessage("Couldn't delete this location") }
        }
    }

    fun archiveThing(id: Long) = recallApp.archiveRepository.archive("thing-$id")

    fun photoFile(relativePath: String) = repo.photoFile(relativePath)

    fun onQueryChange(q: String) { _query.value = q }

    fun togglePin(id: Long): PinResult = recallApp.libraryCardStateRepository.togglePin("thing-$id")
}
