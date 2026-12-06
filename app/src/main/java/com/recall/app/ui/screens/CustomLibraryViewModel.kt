package com.recall.app.ui.screens

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.CustomLibraryException
import com.recall.app.data.toFields
import com.recall.app.data.local.CustomLibraryCardEntity
import com.recall.app.data.local.CustomLibraryEntryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class CustomLibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).customLibraryRepository
    val cards: StateFlow<List<CustomLibraryCardEntity>?> = repo.cards
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    fun clearError() { error = null }
    /** Shows a short message in the editor's existing error line (used when the clipboard has no image). */
    fun showError(message: String) { error = message }
    private val archive = (app as RecallApplication).archiveRepository
    fun entries(id: Long) = archive.hide(repo.entries(id)) { com.recall.app.data.customEntryKey(it.id) }
    fun archiveEntry(id: Long) = archive.archive(com.recall.app.data.customEntryKey(id))
    fun file(path: String) = repo.file(path)

    private fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: CustomLibraryException) { error = e.message }
            catch (_: Exception) { error = "Couldn't complete that change. Please try again." }
            finally { busy = false }
        }
    }
    fun saveCard(id: Long?, name: String, description: String, icon: String, accent: String, done: (Long) -> Unit) = act {
        done(repo.saveCard(id, name, description, icon, accent))
    }
    fun deleteCard(id: Long, done: (Boolean) -> Unit) = act { done(repo.deleteCustomCard(id)) }
    fun saveEntry(cardId: Long, id: Long?, title: String, note: String, attachment: Uri?, remove: Boolean, done: () -> Unit) = act {
        repo.saveEntry(cardId, id, title, note, attachment, remove); done()
    }
    fun saveMultipleEntries(cardId: Long, baseTitle: String, note: String, attachments: List<Uri>, done: (Int) -> Unit) = act {
        if (attachments.isEmpty()) {
            repo.saveEntry(cardId, null, baseTitle, note, null, false)
            done(1)
            return@act
        }
        val resolver = getApplication<Application>().contentResolver
        var saved = 0
        attachments.forEach { uri ->
            val fileTitle = runCatching {
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()?.substringBeforeLast('.')?.trim().orEmpty()
            val entryTitle = when {
                attachments.size == 1 && baseTitle.isNotBlank() -> baseTitle
                fileTitle.isNotBlank() && (baseTitle.isBlank() || baseTitle == "Card image") -> fileTitle
                baseTitle.isNotBlank() -> baseTitle
                else -> "Card image"
            }
            repo.saveEntry(cardId, null, entryTitle, note, uri, false)
            saved++
        }
        done(saved)
    }
    fun saveMultipleScannedOrImageCards(cardId: Long, defaultHolder: String, uris: List<Uri>, done: (Int) -> Unit) = act {
        val context = getApplication<Application>()
        val ocr = com.recall.app.data.OcrEngine(context)
        var saved = 0
        uris.forEach { uri ->
            val text = runCatching { ocr.readStrict(uri) }.getOrDefault("")
            val accent = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.recall.app.data.CardColorExtractor.fromUri(context, uri)
            } ?: 0
            val draft = com.recall.app.data.SecureCardParser.parse(text).let {
                if (it.holder.isBlank()) it.copy(holder = defaultHolder, accent = accent) else it.copy(accent = accent)
            }
            val fields = draft.toFields()
            if (fields != null) {
                repo.saveSecureEntry(cardId, null, fields)
            } else {
                val fileTitle = runCatching {
                    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()?.substringBeforeLast('.')?.trim().orEmpty().ifBlank { "Card image" }
                repo.saveEntry(cardId, null, fileTitle, "", uri, false)
            }
            saved++
        }
        done(saved)
    }
    fun saveSecureEntry(cardId: Long, id: Long?, fields: com.recall.app.data.SecureCardFields, done: () -> Unit) = act {
        repo.saveSecureEntry(cardId, id, fields); done()
    }
    fun deleteEntry(cardId: Long, id: Long, done: (Boolean) -> Unit) = act { done(repo.deleteEntry(cardId, id)) }
}
