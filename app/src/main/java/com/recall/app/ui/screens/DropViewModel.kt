package com.recall.app.ui.screens

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.local.DropItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** A Drop row plus whether its private file is actually there right now. */
data class DropRow(val item: DropItemEntity, val available: Boolean)

/**
 * Activity-scoped, so the Drop tab and the global + sheet share ONE import pipeline and one
 * "importing" flag (no duplicate imports).
 */
class DropViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).dropRepository

    /** Null until the database has answered, so the empty state never flashes. */
    val items: StateFlow<List<DropRow>?> = repo.observeAll()
        .map { list -> list.map { DropRow(it, repo.file(it.filePath).isFile) } } // file check off the main thread
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _importing = MutableStateFlow(false)
    private val _saving = MutableStateFlow<Set<Long>>(emptySet())
    val saving: StateFlow<Set<Long>> = _saving
    val importing: StateFlow<Boolean> = _importing

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun consumeMessage() {
        _message.value = null
    }

    fun file(path: String): File = repo.file(path)

    /** [onImported] runs only after the copy AND the database write succeeded. */
    fun importFile(uri: Uri, retentionMs: Long? = null, onImported: () -> Unit) {
        if (_importing.value) return
        _importing.value = true // set synchronously so a second tap is ignored
        viewModelScope.launch {
            try {
                repo.import(uri, retentionMs)
                onImported()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Couldn't add that file. Please try again."
            } finally {
                _importing.value = false
            }
        }
    }

    fun importFiles(uris: List<Uri>, retentionMs: Long? = null, onImported: (Int) -> Unit) {
        if (_importing.value || uris.isEmpty()) return
        _importing.value = true
        viewModelScope.launch {
            var count = 0
            try {
                for (uri in uris) {
                    if (runCatching { repo.import(uri, retentionMs) }.isSuccess) count++
                }
                if (count > 0) {
                    onImported(count)
                } else {
                    _message.value = "Couldn't add those files. Please try again."
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _importing.value = false
            }
        }
    }

    /** Removes anything past its lifetime (the same method the worker uses). Quiet on failure. */
    fun cleanupExpired() {
        viewModelScope.launch {
            try {
                repo.cleanupExpired()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun save(id: Long) {
        if (id in _saving.value) return
        _saving.value = _saving.value + id
        viewModelScope.launch {
            try { repo.save(id); _message.value = "Saved in Temporary Click" }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _message.value = "Couldn't save this file" }
            finally { _saving.value = _saving.value - id }
        }
    }

    fun saveAll(ids: Set<Long>, onComplete: () -> Unit = {}) {
        val targets = ids - _saving.value
        if (targets.isEmpty()) return
        _saving.value = _saving.value + targets
        viewModelScope.launch {
            var saved = 0
            try {
                for (id in targets) {
                    if (runCatching { repo.save(id) }.isSuccess) saved++
                }
                _message.value = when {
                    saved == 0 -> "Couldn't save selected files"
                    saved == 1 -> "Saved in Temporary Click"
                    else -> "Saved $saved items in Temporary Click"
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _saving.value = _saving.value - targets
                onComplete()
            }
        }
    }

    fun extendExpiry(ids: Set<Long>, extraMs: Long = com.recall.app.data.DropExpiry.LIFETIME_MS, onComplete: () -> Unit = {}) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val updated = repo.extendExpiryMany(ids, extraMs)
                if (updated > 0) {
                    _message.value = if (updated == 1) "Kept for +24 hours" else "Kept $updated items for +24 hours"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _message.value = "Couldn't extend expiry time"
            } finally {
                onComplete()
            }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            try {
                repo.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Couldn't delete that file. Please try again."
            }
        }
    }

    fun deleteAll(ids: Set<Long>, onComplete: () -> Unit = {}) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            var deleted = 0
            try {
                for (id in ids) {
                    if (runCatching { repo.delete(id) }.isSuccess) deleted++
                }
                if (deleted > 0) {
                    _message.value = if (deleted == 1) "Deleted" else "Deleted $deleted items"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _message.value = "Couldn't delete selected items."
            } finally {
                onComplete()
            }
        }
    }
}
