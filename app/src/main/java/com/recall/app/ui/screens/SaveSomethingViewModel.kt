package com.recall.app.ui.screens

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.PhotoChange
import com.recall.app.ui.util.ClipboardImage
import com.recall.app.ui.util.NO_CLIPBOARD_IMAGE_MESSAGE
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Backs the Save Something form for both creating and editing a memory. */
class SaveSomethingViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).memoryRepository

    /** One free-text sticky note with selection awareness for list formatting. */
    var textValue by mutableStateOf(TextFieldValue(""))
        private set

    /** String accessor for compatibility. */
    var text: String
        get() = textValue.text
        set(value) {
            if (textValue.text != value) {
                textValue = TextFieldValue(value, TextRange(value.length))
                scheduleAutoSave()
            }
        }

    fun onTextValueChange(value: TextFieldValue) {
        textValue = value
        scheduleAutoSave()
    }

    var category by mutableStateOf<String?>(null)

    var isLoading by mutableStateOf(false)
        private set
    var notFound by mutableStateOf(false)
        private set
    var isBusy by mutableStateOf(false) // saving or deleting; blocks repeated taps
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var savedAt by mutableStateOf<Long?>(null)
        private set
    var isPinned by mutableStateOf(false)
        private set
    var isLocked by mutableStateOf(false)
        private set
    var isUnlockedInSession by mutableStateOf(false)
        private set

    fun unlockSession() {
        isUnlockedInSession = true
    }

    fun setNoteLocked(locked: Boolean) {
        isLocked = locked
        if (locked) {
            isUnlockedInSession = true
        }
        val id = editingId
        if (id != null) {
            viewModelScope.launch {
                repo.setLocked(id, locked)
                val cardRepo = (getApplication<Application>() as RecallApplication).libraryCardStateRepository
                val key = "memory-$id"
                if (locked && key !in cardRepo.lockedKeys.value) {
                    cardRepo.toggleLock(key)
                } else if (!locked && key in cardRepo.lockedKeys.value) {
                    cardRepo.toggleLock(key)
                }
            }
        } else {
            scheduleAutoSave()
        }
    }

    fun togglePinned() {
        isPinned = !isPinned
        val id = editingId
        if (id != null) {
            viewModelScope.launch {
                repo.setPinned(id, isPinned)
            }
        } else {
            scheduleAutoSave()
        }
    }

    companion object {
        const val MAX_IMAGES = 15
        const val MAX_IMAGES_MESSAGE = "Maximum 15 images per note"
        private const val NO_CLIPBOARD_IMAGE_MESSAGE = "No image on the clipboard."
    }

    var imagePaths by mutableStateOf<List<String>>(emptyList())
        private set

    /** First image path or null, for backwards compatibility. */
    val imagePath: String? get() = imagePaths.firstOrNull()

    var isImageBusy by mutableStateOf(false) // copying a picked/pasted image in
        private set

    /** For a new note: the id it will get when saved, so the note-entry box can wear the colour the saved note will have. */
    var nextId by mutableStateOf(com.recall.app.ui.components.StickyToneCache.nextNoteId.takeIf { it > 0L } ?: 1L)
        private set

    var editingId: Long? = null
        private set

    val activeToneId: Long get() = editingId ?: nextId

    /** False until the next-note colour is known, so that first colour is applied instantly instead of animating. */
    var toneSettled by mutableStateOf(com.recall.app.ui.components.StickyToneCache.nextNoteId > 0L)
        private set

    private var initialised = false
    private var originalImagePaths: List<String> = emptyList()
    private var saved = false
    private var autoSaveJob: Job? = null
    private val autoSaveMutex = Mutex()

    fun imageFile(path: String) = repo.photoFile(path)

    /** Picks an image from the gallery/files (already chosen by the user as [uri]). */
    fun addImage(uri: Uri) {
        if (imagePaths.size >= MAX_IMAGES) {
            error = MAX_IMAGES_MESSAGE
            return
        }
        stageImage { uri }
    }

    /** Adds multiple images from picker or keyboard. */
    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (imagePaths.size >= MAX_IMAGES) {
            error = MAX_IMAGES_MESSAGE
            return
        }
        val remaining = MAX_IMAGES - imagePaths.size
        val toProcess = uris.take(remaining)
        if (uris.size > remaining) {
            error = MAX_IMAGES_MESSAGE
        }
        stageMultipleImages(toProcess)
    }

    /** Pastes the image currently on the clipboard. */
    fun addImageFromClipboard() {
        if (imagePaths.size >= MAX_IMAGES) {
            error = MAX_IMAGES_MESSAGE
            return
        }
        stageImage { ClipboardImage.importToCache(getApplication<Application>()) ?: run { error = NO_CLIPBOARD_IMAGE_MESSAGE; null } }
    }

    /** Removes the image at [index]. */
    fun removeImageAt(index: Int) {
        if (isBusy || isImageBusy) return
        if (index !in imagePaths.indices) return
        val removed = imagePaths[index]
        imagePaths = imagePaths.toMutableList().apply { removeAt(index) }
        if (removed !in originalImagePaths) {
            repo.discardImage(removed)
        }
        scheduleAutoSave()
    }

    /** Removes the primary/first image. */
    fun removeImage() {
        if (imagePaths.isNotEmpty()) removeImageAt(0)
    }

    /** Reorders an image from [fromIndex] to [toIndex]. */
    fun moveImage(fromIndex: Int, toIndex: Int) {
        if (isBusy || isImageBusy) return
        if (fromIndex !in imagePaths.indices || toIndex !in imagePaths.indices || fromIndex == toIndex) return
        val list = imagePaths.toMutableList()
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        imagePaths = list
        scheduleAutoSave()
    }

    private fun stageImage(source: suspend () -> Uri?) {
        if (isBusy || isImageBusy) return
        isImageBusy = true
        error = null
        viewModelScope.launch {
            try {
                val uri = source()
                if (uri != null) {
                    val path = repo.importImage(uri)
                    if (path == null) {
                        error = "Couldn't use that image. Please try a different one."
                    } else {
                        if (imagePaths.size >= MAX_IMAGES) {
                            repo.discardImage(path)
                            error = MAX_IMAGES_MESSAGE
                        } else {
                            imagePaths = imagePaths + path
                            scheduleAutoSave()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't add that image. Please try again."
            } finally {
                isImageBusy = false
            }
        }
    }

    private fun stageMultipleImages(uris: List<Uri>) {
        if (isBusy || isImageBusy || uris.isEmpty()) return
        isImageBusy = true
        error = null
        viewModelScope.launch {
            try {
                val added = mutableListOf<String>()
                for (uri in uris) {
                    if (imagePaths.size + added.size >= MAX_IMAGES) {
                        error = MAX_IMAGES_MESSAGE
                        break
                    }
                    val path = repo.importImage(uri)
                    if (path != null) {
                        added.add(path)
                    }
                }
                if (added.isNotEmpty()) {
                    imagePaths = imagePaths + added
                    scheduleAutoSave()
                } else if (uris.isNotEmpty() && error == null) {
                    error = "Couldn't add the selected images. Please try different ones."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't add images. Please try again."
            } finally {
                isImageBusy = false
            }
        }
    }

    /** Deletes pictures added in this session that were never saved. */
    private fun discardStagedImages() {
        val staged = imagePaths.filter { it !in originalImagePaths }
        staged.forEach { repo.discardImage(it) }
    }

    override fun onCleared() {
        autoSaveJob?.cancel()
        if (!saved) discardStagedImages()
        super.onCleared()
    }

    fun load(memoryId: Long?) {
        if (initialised) return
        initialised = true
        editingId = memoryId
        if (memoryId == null) {
            viewModelScope.launch {
                val next = repo.nextId()
                com.recall.app.ui.components.StickyToneCache.nextNoteId = next
                nextId = next
                kotlinx.coroutines.delay(100)
                toneSettled = true
            }
            return
        }
        isLoading = true
        viewModelScope.launch {
            try {
                val m = repo.get(memoryId)
                if (m == null) {
                    notFound = true
                } else {
                    val combined = joinStickyText(m.title, m.note)
                    textValue = TextFieldValue(combined, TextRange(combined.length))
                    category = m.category
                    isPinned = m.pinned
                    val cardRepo = (getApplication<Application>() as RecallApplication).libraryCardStateRepository
                    val isCardLocked = "memory-$memoryId" in cardRepo.lockedKeys.value
                    isLocked = m.locked || isCardLocked
                    isUnlockedInSession = !isLocked
                    val imgs = m.images()
                    imagePaths = imgs
                    originalImagePaths = imgs
                    savedAt = m.createdAt
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't open this memory."
                notFound = true
            } finally {
                isLoading = false
            }
        }
    }

    val canSave: Boolean get() = (textValue.text.isNotBlank() || imagePaths.isNotEmpty()) && !isBusy && !isLoading && !isImageBusy

    /** Schedules debounced auto-save (~500ms after typing stops). */
    fun scheduleAutoSave() {
        if (!canSave) return
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(500)
            persistChangesInternal()
        }
    }

    /** Immediately flushes pending changes (e.g. on onPause, onStop, or back navigation). */
    fun flushAutoSave() {
        autoSaveJob?.cancel()
        if (canSave) {
            viewModelScope.launch {
                persistChangesInternal()
            }
        }
    }

    private suspend fun persistChangesInternal() = autoSaveMutex.withLock {
        val curText = textValue.text
        val imgs = imagePaths
        if (curText.isBlank() && imgs.isEmpty()) return@withLock

        val split = splitStickyText(curText)
        val t = split.first.ifBlank { "Photo note" }
        val n = split.second
        val c = category
        val id = editingId
        try {
            if (id == null) {
                val newId = repo.create(t, n, c, images = imgs, pinned = isPinned, locked = isLocked)
                editingId = newId
                if (isLocked) {
                    val cardRepo = (getApplication<Application>() as RecallApplication).libraryCardStateRepository
                    val key = "memory-$newId"
                    if (key !in cardRepo.lockedKeys.value) cardRepo.toggleLock(key)
                }
                originalImagePaths = imgs
                saved = true
                savedAt = System.currentTimeMillis()
            } else {
                repo.update(id, t, n, c, images = imgs)
                repo.setPinned(id, isPinned)
                repo.setLocked(id, isLocked)
                val cardRepo = (getApplication<Application>() as RecallApplication).libraryCardStateRepository
                val key = "memory-$id"
                if (isLocked && key !in cardRepo.lockedKeys.value) cardRepo.toggleLock(key)
                else if (!isLocked && key in cardRepo.lockedKeys.value) cardRepo.toggleLock(key)
                originalImagePaths = imgs
                saved = true
                savedAt = System.currentTimeMillis()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Couldn't save this note."
        }
    }

    /** [onDone] runs only after the database write succeeded. */
    fun save(onDone: () -> Unit) {
        autoSaveJob?.cancel()
        if (!canSave) return
        isBusy = true
        error = null
        viewModelScope.launch {
            try {
                persistChangesInternal()
                saved = true
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                isBusy = false
                error = "Couldn't save this memory. Please try again."
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        autoSaveJob?.cancel()
        val id = editingId ?: return
        if (isBusy) return
        isBusy = true
        error = null
        viewModelScope.launch {
            try {
                repo.delete(id)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                isBusy = false
                error = "Couldn't delete this memory. Please try again."
            }
        }
    }
}
