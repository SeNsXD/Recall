package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.RecallSearchResult
import com.recall.app.data.PinResult
import com.recall.app.data.local.KnowledgeType
import com.recall.app.ui.theme.RecallCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** Read-only presentation of existing search results. No new queries, storage or write behavior. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryBrowserViewModel(app: Application) : AndroidViewModel(app) {
    private val app = app as RecallApplication
    val query = MutableStateFlow("")
    val all: StateFlow<List<RecallSearchResult>?> = this.app.recallSearch.searchAll("")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val results: StateFlow<List<RecallSearchResult>?> = query.flatMapLatest { this.app.recallSearch.searchAll(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val pinnedKeys: StateFlow<Set<String>> = this.app.libraryCardStateRepository.pinnedKeys
    val lockedKeys: StateFlow<Set<String>> = this.app.libraryCardStateRepository.lockedKeys
    val navigationLibraryCardKey: StateFlow<String?> = this.app.libraryCardStateRepository.navigationLibraryCardKey
    val archivedKeys: StateFlow<Set<String>> = this.app.archiveRepository.keys
    val customCards = this.app.customLibraryRepository.cards
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val folders = this.app.fileRepository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val files = this.app.archiveRepository.hide(this.app.fileRepository.observeAll()) { "file-${it.id}" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyKept:StateFlow<List<RecentlyKeptItem>?> = combine(
        this.app.recallSearch.searchAll(""),this.app.recallSearch.customContent(this.app.customLibraryRepository),lockedKeys
    ) { results,custom,locks -> recentlyKept(results,custom.first,custom.second,locks) }
        .stateIn(viewModelScope,SharingStarted.WhileSubscribed(5_000),null)
    val allRecentlyKept:StateFlow<List<RecentlyKeptItem>?> = combine(
        this.app.recallSearch.searchAll(""),this.app.recallSearch.customContent(this.app.customLibraryRepository),lockedKeys
    ) { results,custom,locks -> allRecentlyKept(results,custom.first,custom.second,locks) }
        .stateIn(viewModelScope,SharingStarted.WhileSubscribed(5_000),null)
    fun recentAllowed(item:RecentlyKeptItem)=item.lockKeys.none { it in lockedKeys.value }

    init {
        viewModelScope.launch {
            combine(this@LibraryBrowserViewModel.app.recallSearch.searchAll(""),
                this@LibraryBrowserViewModel.app.customLibraryRepository.cards,
                this@LibraryBrowserViewModel.app.fileRepository.observeFolders(),
                this@LibraryBrowserViewModel.app.binRepository.observeAll()) { results, cards, folders, bin ->
                buildSet<String> {
                    results.filter { it.category() != null }.forEach { add(it.key) }
                    cards.forEach { add(com.recall.app.data.customCardKey(it.id)) }
                    folders.forEach { add(com.recall.app.data.local.fileFolderKey(it.id)) }
                    bin.filter { it.itemType == "FILE" || it.itemType == "FILE_FOLDER" }.forEach { row ->
                        if (row.itemType == "FILE_FOLDER") add(com.recall.app.data.local.fileFolderKey(row.originalId))
                        else {
                            add("file-${row.originalId}")
                            val folderId = runCatching { org.json.JSONObject(row.payload).optLong("folderId", -1L) }
                                .getOrDefault(-1L)
                            if (folderId > 0L) add(com.recall.app.data.local.fileFolderKey(folderId))
                        }
                    }
                }
            }.collect { valid ->
                this@LibraryBrowserViewModel.app.libraryCardStateRepository.prune(valid)
            }
        }
    }

    val orderedKeys = this.app.libraryCardStateRepository.orderedKeys
    val pinnedOrder = this.app.libraryCardStateRepository.pinnedOrder
    fun setOrder(keys: List<String>) = app.libraryCardStateRepository.setOrder(keys)
    fun setSectionOrder(pinned: Boolean, keys: List<String>) = app.libraryCardStateRepository.setSectionOrder(pinned, keys)
    fun reconcileOrder(keys: List<String>) = app.libraryCardStateRepository.reconcileOrder(keys)
    fun togglePin(key: String): PinResult = app.libraryCardStateRepository.togglePin(key)
    fun toggleLock(key: String): Boolean = app.libraryCardStateRepository.toggleLock(key)
    fun archiveCard(key: String) = app.archiveRepository.archive(key)
    fun archiveNotes(ids: Set<Long>) = ids.forEach { app.archiveRepository.archive("memory-$it") }
    fun unarchiveNotes(ids: Set<Long>) = ids.forEach { app.archiveRepository.restore("memory-$it") }
    val archivedNotes: StateFlow<List<com.recall.app.data.local.MemoryEntity>> = combine(
        this.app.memoryRepository.observeAll(),
        this.app.archiveRepository.keys,
    ) { list, hidden ->
        list.filter { "memory-${it.id}" in hidden }
            .sortedWith(compareByDescending<com.recall.app.data.local.MemoryEntity> { it.updatedAt }.thenByDescending { it.createdAt })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun deleteThing(id:Long,onMessage:(String)->Unit) {
        viewModelScope.launch {
            try { app.thingRepository.delete(id);onMessage("Moved to Bin") }
            catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(_:Exception) { onMessage("Couldn't delete this location") }
        }
    }

    fun photo(path: String) = app.thingRepository.photoFile(path)

    /** Deletes the given sticky notes. [onDone] gets false if any delete failed. */
    fun deleteNotes(ids: Set<Long>, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            var ok = true
            ids.forEach { id ->
                try { app.memoryRepository.delete(id) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { ok = false }
            }
            onDone(ok)
        }
    }

    fun togglePinNote(id: Long) {
        viewModelScope.launch {
            app.memoryRepository.togglePin(id)
        }
    }

    fun togglePinNotes(ids: Set<Long>) {
        viewModelScope.launch {
            ids.forEach { app.memoryRepository.togglePin(it) }
        }
    }

    fun restoreNote(id: Long) {
        viewModelScope.launch {
            app.binRepository.restoreLatestMemory(id)
        }
    }

    fun reorderPinnedNotes(orderedIds: List<Long>) {
        viewModelScope.launch {
            app.memoryRepository.reorderPinned(orderedIds)
        }
    }

    fun setNoteLocked(id: Long, locked: Boolean) {
        viewModelScope.launch {
            app.memoryRepository.setLocked(id, locked)
            val currentLocks = app.libraryCardStateRepository.lockedKeys.value
            val key = "memory-$id"
            if (locked && key !in currentLocks) {
                app.libraryCardStateRepository.toggleLock(key)
            } else if (!locked && key in currentLocks) {
                app.libraryCardStateRepository.toggleLock(key)
            }
        }
    }

    /** One-step sticky note: first line becomes the title, the rest the body. [imagePath] or [imagePaths] must come from [importNoteImage]. */
    fun quickSaveNote(
        text: String,
        imagePath: String? = null,
        imagePaths: List<String> = if (imagePath != null) listOf(imagePath) else emptyList(),
        onDone: (Boolean) -> Unit,
    ) {
        val (rawTitle, note) = splitStickyText(text)
        val finalImages = if (imagePaths.isNotEmpty()) imagePaths.take(15) else listOfNotNull(imagePath)
        val title = rawTitle.ifBlank { if (finalImages.isNotEmpty()) "Photo note" else "" }
        if (title.isBlank()) return onDone(false)
        viewModelScope.launch {
            val ok = try {
                app.memoryRepository.create(
                    title = title,
                    note = note,
                    category = null,
                    imagePath = finalImages.firstOrNull(),
                    images = finalImages,
                )
                true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            onDone(ok)
        }
    }

    /** Copies a picked or pasted image into private storage for a note that is not saved yet. Null on failure. */
    suspend fun importNoteImage(uri: android.net.Uri): String? =
        try { app.memoryRepository.importImage(uri) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }

    fun noteImage(path: String) = app.memoryRepository.photoFile(path)

    /** The id the next saved sticky note will get; its colour is derived from it. */
    suspend fun nextNoteId(): Long = app.memoryRepository.nextId()

    /** Removes an image that was staged for a note but never saved. */
    fun discardNoteImage(path: String?) = app.memoryRepository.discardImage(path)
}

fun RecallSearchResult.category(): RecallCategory? = when (this) {
    is RecallSearchResult.MemoryResult -> null
    is RecallSearchResult.ThingResult -> null
    is RecallSearchResult.FileResult -> RecallCategory.Files
    is RecallSearchResult.ReminderResult -> RecallCategory.Reminders
    is RecallSearchResult.KnowledgeResult -> when (item.type) {
        KnowledgeType.SCREENSHOT.name -> RecallCategory.Screenshots
        KnowledgeType.RECEIPT.name -> RecallCategory.Receipts
        KnowledgeType.WARRANTY.name -> RecallCategory.Warranties
        KnowledgeType.SUBSCRIPTION.name -> RecallCategory.Subscriptions
        else -> null
    }
}

private const val STICKY_TITLE_MAX = 80

/** Splits free text typed on a sticky note into (title, body). A long first line keeps the whole text as the body. */
fun splitStickyText(text: String): Pair<String, String?> {
    val clean = text.trim()
    if (clean.isEmpty()) return "" to null
    val first = clean.lineSequence().first().trim()
    val rest = clean.removePrefix(clean.lineSequence().first()).trim()
    return if (first.length > STICKY_TITLE_MAX) (first.take(STICKY_TITLE_MAX).trimEnd() + "…") to clean
    else first to rest.ifEmpty { null }
}

/** Inverse of [splitStickyText] for editing. */
fun joinStickyText(title: String, note: String?): String = when {
    note.isNullOrBlank() -> title
    title.endsWith("…") -> note
    else -> "$title\n$note"
}
