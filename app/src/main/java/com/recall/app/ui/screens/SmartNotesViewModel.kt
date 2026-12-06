package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.*
import com.recall.app.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SmartNotesFilterMode {
    ALL,
    PINNED,
    HIGH_PRIORITY,
    LOCKED,
    FOLDER
}

class SmartNotesViewModel(application: Application) : AndroidViewModel(application) {
    private val repo: SmartNotesRepository =
        (application as RecallApplication).smartNotesRepository

    init {
        // Pictures in notes locked before pictures were encrypted get protected the first time Notes is opened.
        viewModelScope.launch { runCatching { repo.protectLockedNotePictures() } }
    }

    val allFolders: StateFlow<List<SmartFolderEntity>> = repo.allFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCount: StateFlow<Int> = repo.totalCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _selectedFolder = MutableStateFlow<SmartFolderEntity?>(null)
    val selectedFolder: StateFlow<SmartFolderEntity?> = _selectedFolder.asStateFlow()

    private val _filterMode = MutableStateFlow(SmartNotesFilterMode.ALL)
    val filterMode: StateFlow<SmartNotesFilterMode> = _filterMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isGridView = MutableStateFlow(true)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _duplicateCandidates = MutableStateFlow<List<NoteDuplicateCandidate>>(emptyList())
    val duplicateCandidates: StateFlow<List<NoteDuplicateCandidate>> = _duplicateCandidates.asStateFlow()

    private val _isScanningDuplicates = MutableStateFlow(false)
    val isScanningDuplicates: StateFlow<Boolean> = _isScanningDuplicates.asStateFlow()

    val displayedNotes: StateFlow<List<SmartNoteEntity>> = combine(
        repo.allNotes,
        _selectedFolder,
        _filterMode,
        _searchQuery
    ) { notes, folder, mode, query ->
        var list = notes

        // 1. Folder / Mode filtering
        list = when (mode) {
            SmartNotesFilterMode.ALL -> list
            SmartNotesFilterMode.PINNED -> list.filter { it.isPinned }
            SmartNotesFilterMode.HIGH_PRIORITY -> list.filter { it.priority == SmartNotePriority.HIGH.name }
            SmartNotesFilterMode.LOCKED -> list.filter { it.isLocked }
            SmartNotesFilterMode.FOLDER -> {
                if (folder == null) list
                else if (!folder.isSmart) {
                    list.filter { it.folderId == folder.id }
                } else {
                    val rules = SmartFolderRules.fromJson(folder.rulesJson)
                    list.filter { note ->
                        val plain = repo.getDecryptedContent(note)
                        rules.matches(note, plain)
                    }
                }
            }
        }

        // 2. Search query filtering
        if (query.isNotBlank()) {
            val q = query.trim()
            list = list.filter { note ->
                val plain = repo.getDecryptedContent(note)
                note.title.contains(q, ignoreCase = true) || plain.contains(q, ignoreCase = true)
            }
        }

        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectFilterMode(mode: SmartNotesFilterMode) {
        _filterMode.value = mode
        if (mode != SmartNotesFilterMode.FOLDER) {
            _selectedFolder.value = null
        }
    }

    fun selectFolder(folder: SmartFolderEntity?) {
        _selectedFolder.value = folder
        _filterMode.value = if (folder != null) SmartNotesFilterMode.FOLDER else SmartNotesFilterMode.ALL
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleViewMode() {
        _isGridView.value = !_isGridView.value
    }

    fun getDecryptedContent(note: SmartNoteEntity): String = repo.getDecryptedContent(note)

    fun togglePin(note: SmartNoteEntity) {
        viewModelScope.launch {
            val plain = repo.getDecryptedContent(note)
            repo.saveNote(note.copy(isPinned = !note.isPinned), plain, autoVersion = false)
        }
    }

    fun toggleLock(note: SmartNoteEntity, plainContent: String) {
        viewModelScope.launch {
            val newLocked = !note.isLocked
            repo.saveNote(note.copy(isLocked = newLocked), plainContent, autoVersion = false)
        }
    }

    fun deleteNote(noteId: Long, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            onDone(repo.deleteNote(noteId))
        }
    }

    /** The "Undo" after Move to Bin. Runs on the app scope so it still finishes if this screen is left meanwhile. */
    fun restoreNote(noteId: Long) {
        getApplication<RecallApplication>().appScope.launch { repo.undoDeleteNote(noteId) }
    }

    fun scanDuplicates() {
        viewModelScope.launch {
            _isScanningDuplicates.value = true
            _duplicateCandidates.value = repo.detectDuplicates()
            _isScanningDuplicates.value = false
        }
    }

    fun mergeDuplicate(keepId: Long, duplicateId: Long) {
        viewModelScope.launch {
            repo.mergeNotes(keepId, duplicateId)
            _duplicateCandidates.value = repo.detectDuplicates()
        }
    }

    fun dismissDuplicate(candidate: NoteDuplicateCandidate) {
        _duplicateCandidates.value = _duplicateCandidates.value.filter {
            !(it.originalNote.id == candidate.originalNote.id && it.candidateNote.id == candidate.candidateNote.id)
        }
    }

    fun createFolder(name: String, isSmart: Boolean, rules: SmartFolderRules = SmartFolderRules()) {
        viewModelScope.launch {
            repo.createFolder(name, isSmart, rules)
        }
    }

    fun updateFolder(folder: SmartFolderEntity) {
        viewModelScope.launch {
            repo.updateFolder(folder)
        }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch {
            if (_selectedFolder.value?.id == folderId) {
                _selectedFolder.value = null
                _filterMode.value = SmartNotesFilterMode.ALL
            }
            repo.deleteFolder(folderId)
        }
    }

    suspend fun createSelectiveBackup(
        noteIds: Set<Long>,
        folderIds: Set<Long>,
        includeVersions: Boolean
    ): String = repo.createSelectiveBackupJson(noteIds, folderIds, includeVersions)

    suspend fun restoreSelectiveBackup(json: String): Int = repo.restoreSelectiveBackup(json)

    suspend fun exportMarkdown(notes: List<SmartNoteEntity>): String = repo.exportMarkdown(notes)

    suspend fun importMarkdown(title: String, content: String, folderId: Long? = null): Long =
        repo.saveNote(
            SmartNoteEntity(
                title = title.ifBlank { "Imported Note" },
                content = content,
                folderId = folderId
            ),
            content,
            autoVersion = true
        )
}
