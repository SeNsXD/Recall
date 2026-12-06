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
import com.recall.app.data.ThingPhotoStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import com.recall.app.things.WhereIPutItParser
import com.recall.app.things.ParsedStoredItem
import com.recall.app.reminders.ReminderParser
import com.recall.app.reminders.ParsedReminder

/**
 * Backs the Add / Edit Thing form.
 *
 * Photo handling never touches saved state until Save succeeds:
 *  - [existingPhoto] is what the database currently holds (never modified here).
 *  - [stagedPhoto] is a freshly imported private copy that nothing references yet.
 *  - [removeExisting] records that the user chose to drop the saved photo.
 * Leaving the form without saving deletes the staged copy and leaves the saved photo alone.
 */
class ThingFormViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).thingRepository
    private val reminders = (app as RecallApplication).reminderRepository

    var name by mutableStateOf("")
    var location by mutableStateOf("")
    var note by mutableStateOf("")
    var input by mutableStateOf("")
        private set
    var parsed by mutableStateOf<ParsedStoredItem?>(null)
        private set
    var editingDetails by mutableStateOf(false)
        private set
    var storedOnText by mutableStateOf(LocalDate.now().toString())
    private var storedTimeText: String? = null
    var reminderInput by mutableStateOf("")
        private set
    var reminder by mutableStateOf<ParsedReminder?>(null)
        private set
    private var reminderZone: ZoneId? = null
    var itemSaved by mutableStateOf(false)
        private set

    fun onInputChanged(value: String) {
        if (isBusy || itemSaved) return
        input = value
        val clock = Clock.systemDefaultZone()
        val result = WhereIPutItParser.parse(value, clock)
        parsed = result
        name = result.item.orEmpty()
        location = result.location.orEmpty()
        storedOnText = result.storedOn.toString()
        storedTimeText = result.storedTimeText
        reminderInput = result.reminderText.orEmpty()
        reminder = result.reminder
        reminderZone = clock.zone
        error = null
    }

    fun fallbackRawInput(raw: String) {
        val clean = raw.trim()
        if (clean.isNotBlank()) {
            if (name.isBlank()) name = clean
            if (location.isBlank()) location = "Not specified"
            parsed = parsed?.copy(problem = null)
            error = null
        }
    }

    fun editDetails() { editingDetails = true; error = null }

    fun onReminderInputChanged(value: String) {
        if (isBusy) return
        reminderInput = value
        val clock = Clock.systemDefaultZone()
        reminder = value.takeIf { it.isNotBlank() }?.let { ReminderParser.parse(it, clock) }
        reminderZone = clock.zone
        error = null
    }

    private var existingPhoto by mutableStateOf<String?>(null)
    private var stagedPhoto by mutableStateOf<String?>(null)
    private var removeExisting by mutableStateOf(false)

    /** The photo the form should show right now (relative path), or null for none. */
    val displayedPhoto: String?
        get() = stagedPhoto ?: if (removeExisting) null else existingPhoto

    var isLoading by mutableStateOf(false)
        private set
    var notFound by mutableStateOf(false)
        private set
    var isBusy by mutableStateOf(false) // saving or deleting; blocks repeated taps
        private set
    var isImportingPhoto by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var editingId: Long? = null
    private var initialised = false

    fun photoFile(relativePath: String): File = repo.photoFile(relativePath)

    fun load(thingId: Long?, initialInput: String = "") {
        if (initialised) return
        initialised = true
        editingId = thingId
        if (thingId == null) {
            if (initialInput.isNotBlank()) onInputChanged(initialInput)
            return
        }
        editingDetails = true
        isLoading = true
        viewModelScope.launch {
            try {
                val t = repo.get(thingId)
                if (t == null) {
                    notFound = true
                } else {
                    name = t.name
                    location = t.location
                    note = t.note.orEmpty()
                    existingPhoto = t.photoPath
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't open this saved item."
                notFound = true
            } finally {
                isLoading = false
            }
        }
    }

    /** Called with the URI chosen in the system Photo Picker. */
    fun onPhotoPicked(uri: Uri) {
        if (isBusy || isImportingPhoto || itemSaved) return
        stagePhoto { repo.importPhoto(uri) }
    }

    /** A temp file for the camera app plus its URI, or null (and an error) if it can't be made. */
    fun beginCapture(): ThingPhotoStore.CaptureTarget? {
        if (isBusy || isImportingPhoto || itemSaved) return null
        val target = repo.newCaptureTarget()
        if (target == null) error = "Couldn't start the camera. Please try again."
        return target
    }

    fun reportError(message: String) {
        error = message
    }

    /** Camera finished. The temp file is always deleted; on success its image is staged like a gallery pick. */
    fun onPhotoCaptured(file: File, success: Boolean) {
        if (!success || isBusy || isImportingPhoto) {
            repo.discardCapture(file)
            return
        }
        stagePhoto(cleanup = { repo.discardCapture(file) }) { repo.importCapture(file) }
    }

    /** Imports via [import] into private storage; replaces (and deletes) any previously staged, unsaved photo. */
    private fun stagePhoto(cleanup: () -> Unit = {}, import: suspend () -> String?) {
        isImportingPhoto = true
        error = null
        viewModelScope.launch {
            try {
                val imported = import()
                if (imported == null) {
                    error = "Couldn't use that photo. Please try another."
                } else {
                    repo.discardPhoto(stagedPhoto) // a previously staged, still-unsaved choice
                    stagedPhoto = imported
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't use that photo. Please try another."
            } finally {
                cleanup()
                isImportingPhoto = false
            }
        }
    }

    fun removePhoto() {
        if (isBusy) return
        repo.discardPhoto(stagedPhoto)
        stagedPhoto = null
        if (existingPhoto != null) removeExisting = true
    }

    val canSave: Boolean
        get() = (name.isNotBlank() && location.isNotBlank() || displayedPhoto != null) && !isBusy && !isLoading && !isImportingPhoto

    fun validate(): Boolean {
        val stored = runCatching { LocalDate.parse(storedOnText) }.getOrNull()
        error = when {
            !editingDetails && parsed?.problem != null -> parsed?.problem
            displayedPhoto == null && name.isBlank() -> "What item did you put away?"
            displayedPhoto == null && location.isBlank() -> "Where did you put it?"
            editingId == null && (stored == null || stored.isAfter(LocalDate.now())) -> "Choose a stored date of today or earlier (YYYY-MM-DD)."
            reminderInput.isNotBlank() && reminderZone != ZoneId.systemDefault() -> "Your timezone changed. Re-enter the reminder time to confirm it."
            reminderInput.isNotBlank() && reminder?.problem != null -> reminder?.problem
            reminderInput.isNotBlank() && reminder?.scheduledAt == null -> "Your reminder needs a clear date and time. Complete it in Edit details."
            reminderInput.isNotBlank() && reminder!!.scheduledAt!! <= System.currentTimeMillis() -> "The reminder time has passed. Choose a future time."
            else -> null
        }
        return error == null
    }

    /** [onDone] runs only after the database write succeeded. */
    fun save(onDone: (Boolean) -> Unit) {
        if (!canSave || !validate()) return
        isBusy = true // set synchronously so a second tap is ignored
        error = null
        val n = name.trim().takeIf { it.isNotBlank() } ?: "Photo"
        val l = location.trim().takeIf { it.isNotBlank() } ?: "Saved location"
        val noteText = if (editingId == null) {
            listOfNotNull("Stored: $storedOnText" + (storedTimeText?.let { " at $it" } ?: ""),
                note.trim().takeIf { it.isNotBlank() }).joinToString("\n")
        } else note.trim().ifEmpty { null }
        val reminderAt = reminder?.scheduledAt.takeIf { reminderInput.isNotBlank() }
        val id = editingId
        val staged = stagedPhoto
        val change = when {
            staged != null -> PhotoChange.Replace(staged)
            removeExisting -> PhotoChange.Clear
            else -> PhotoChange.Keep
        }
        viewModelScope.launch {
            try {
                if (!itemSaved) {
                    if (id == null) repo.create(n, l, noteText, staged) else repo.update(id, n, l, noteText, change)
                    stagedPhoto = null // now owned by the saved item; must not be cleaned up
                    itemSaved = true
                }
                if (reminderAt != null) reminders.create("Find $n", "Where I Put It: $l", reminderAt, enabled = true)
                onDone(reminderAt != null) // runs after the optional reminder is scheduled
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                isBusy = false
                error = if (itemSaved) "Your item is saved, but the reminder wasn't created. Retry the reminder or keep the item without it."
                    else "Couldn't save this item. Please try again."
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = editingId ?: return
        if (isBusy) return
        isBusy = true
        error = null
        viewModelScope.launch {
            try {
                repo.delete(id) // also removes the saved photo file
                repo.discardPhoto(stagedPhoto)
                stagedPhoto = null
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                isBusy = false
                error = "Couldn't delete this saved item. Please try again."
            }
        }
    }

    override fun onCleared() {
        // Form closed without saving: drop the unsaved staged copy. Skipped mid-write, where
        // the file might already be referenced; the start-up sweep handles that rare case.
        if (!isBusy) repo.discardPhoto(stagedPhoto)
        super.onCleared()
    }
}
