package com.recall.app.ui.screens

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.recall.app.RecallApplication
import com.recall.app.data.PasswordVaultEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PasswordVaultViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).passwordVaultRepository
    val entries = repo.entries
    init { reloadIfNeeded() }
    /** Retries a failed vault read (see [PasswordVaultRepository.refreshIfNeeded]); cheap when nothing failed. */
    fun reloadIfNeeded() {
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { repo.refreshIfNeeded() }
    }
    val customSections = repo.customSections
    suspend fun createSection(name: String) = withContext(Dispatchers.IO) { repo.createSection(name) }

    suspend fun renameSection(oldName: String, newName: String) = withContext(Dispatchers.IO) { repo.renameSection(oldName, newName) }
    suspend fun deleteSection(name: String) = withContext(Dispatchers.IO) { repo.deleteSection(name) }
    suspend fun reorderSections(fromIndex: Int, toIndex: Int) = withContext(Dispatchers.IO) { repo.reorderSections(fromIndex, toIndex) }
    suspend fun setSectionOrder(order: List<String>) = withContext(Dispatchers.IO) { repo.setSectionOrder(order) }

    suspend fun save(entry: PasswordVaultEntry) = withContext(Dispatchers.IO) { repo.save(entry) }
    suspend fun delete(id: String) = withContext(Dispatchers.IO) { repo.delete(id) }
    val trash = repo.trash
    suspend fun setFavorite(id: String, favorite: Boolean) = withContext(Dispatchers.IO) { repo.setFavorite(id, favorite) }
    suspend fun setFavoriteMany(ids: Set<String>, favorite: Boolean) = withContext(Dispatchers.IO) { repo.setFavoriteMany(ids, favorite) }
    suspend fun moveToTrashMany(ids: Set<String>) = withContext(Dispatchers.IO) { repo.moveToTrashMany(ids) }
    suspend fun markUsed(id: String) = withContext(Dispatchers.IO) { repo.markUsed(id) }
    suspend fun moveToTrash(id: String) = withContext(Dispatchers.IO) { repo.moveToTrash(id) }
    suspend fun restoreFromTrash(id: String) = withContext(Dispatchers.IO) { repo.restoreFromTrash(id) }
    suspend fun deleteFromTrash(id: String) = withContext(Dispatchers.IO) { repo.deleteFromTrash(id) }
    suspend fun emptyTrash() = withContext(Dispatchers.IO) { repo.emptyTrash() }
    suspend fun attachImage(id: String, uri: Uri) = withContext(Dispatchers.IO) { repo.attachImage(id, uri) }
    suspend fun readImage(fileName: String?) = withContext(Dispatchers.IO) { repo.readImage(fileName) }
    suspend fun importRevision() = withContext(Dispatchers.IO) { repo.currentRevision() }
    suspend fun importPasswords(rows: List<com.recall.app.data.PasswordImportCandidate>, allowDuplicate: Set<Int>, revision: Long,
        authorized: () -> Boolean, progress: (Int, Int) -> Unit) = withContext(Dispatchers.IO) {
        repo.importNew(rows, allowDuplicate, revision, authorized, progress)
    }
    fun displayName(uri: Uri) = repo.displayName(uri)
}
