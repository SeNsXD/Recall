package com.recall.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.ui.layout.layoutId
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import com.recall.app.ui.components.RecallFilterChip
import com.recall.app.ui.util.StickyListFormatter
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import com.recall.app.ui.util.RecallShare
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.data.RecallSearchResult
import com.recall.app.data.local.MemoryEntity
import com.recall.app.ui.components.*
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.theme.*

@Composable
fun SavedNotesScreen(
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onMessage: (String) -> Unit,
    onUndoMessage: ((String, () -> Unit, () -> Unit) -> Unit)? = null,
    vm: LibraryBrowserViewModel = viewModel(),
    focusComposer: Boolean = false,
) {
    val all by vm.all.collectAsState()
    var isWriting by rememberSaveable { mutableStateOf(false) }
    var noteValue by remember { mutableStateOf(TextFieldValue("")) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var selectedNotes by remember { mutableStateOf(emptySet<Long>()) }
    val context = LocalContext.current

    val sortPrefs = remember { context.getSharedPreferences("recall_saved_notes_prefs", android.content.Context.MODE_PRIVATE) }
    var sortOrder by remember { mutableStateOf(sortPrefs.getString("sort_order", "newest") ?: "newest") }

    val composerFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(focusComposer) { if (focusComposer) isWriting = true }
    LaunchedEffect(isWriting) {
        if (isWriting) {
            kotlinx.coroutines.delay(100)
            runCatching { composerFocus.requestFocus(); keyboard?.show() }
        } else keyboard?.hide()
    }
    val lockedKeys by vm.lockedKeys.collectAsState()
    var sessionUnlocked by rememberSaveable { mutableStateOf(false) }
    val archivedNotes by vm.archivedNotes.collectAsState()
    var archiveOpen by rememberSaveable { mutableStateOf(false) }
    // Pictures for the note being typed: copied in as soon as they are picked/pasted, saved with the note.
    val scope = rememberCoroutineScope()
    var draftImages by remember { mutableStateOf<List<String>>(emptyList()) }
    var draftImageBusy by remember { mutableStateOf(false) }
    var previewDraftImageIndex by remember { mutableStateOf<Int?>(null) }
    val latestDraftImages by rememberUpdatedState(draftImages)
    DisposableEffect(Unit) { onDispose { latestDraftImages.forEach { vm.discardNoteImage(it) } } }
    fun stageDraftImages(uris: List<android.net.Uri>) {
        if (uris.isEmpty() || draftImageBusy) return
        val remaining = (15 - draftImages.size).coerceAtLeast(0)
        if (remaining == 0) {
            onMessage("Maximum 15 images per note")
            return
        }
        draftImageBusy = true
        scope.launch {
            val imported = mutableListOf<String>()
            for (uri in uris.take(remaining)) {
                val path = vm.importNoteImage(uri)
                if (path != null) imported.add(path)
            }
            draftImageBusy = false
            if (imported.isEmpty()) onMessage("Couldn't use that image") else {
                draftImages = (draftImages + imported).take(15)
            }
        }
    }
    var pendingCapturePath by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = pendingCapturePath
        pendingCapturePath = null
        if (success && path != null) {
            val file = File(path)
            if (file.isFile) {
                val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                stageDraftImages(listOf(uri))
            }
        }
    }
    fun takePhoto() {
        try {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "note_${System.currentTimeMillis()}.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCapturePath = file.absolutePath
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            onMessage("Couldn't open camera")
        }
    }
    val noteImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris -> if (uris.isNotEmpty()) stageDraftImages(uris) }
    val pasteNoteImage = com.recall.app.ui.util.rememberClipboardImagePaster(onMessage) { stageDraftImages(listOf(it)) }
    fun cancelWriting() {
        isWriting = false
        noteValue = TextFieldValue("")
        draftImages.forEach { vm.discardNoteImage(it) }
        draftImages = emptyList()
        keyboard?.hide()
    }
    BackHandler(isWriting || selectedNotes.isNotEmpty() || archiveOpen) {
        when {
            archiveOpen -> archiveOpen = false
            isWriting -> cancelWriting()
            else -> selectedNotes = emptySet()
        }
    }
    val notes = all.orEmpty().filterIsInstance<RecallSearchResult.MemoryResult>()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var noteFilter by rememberSaveable { mutableStateOf("All") }
    val snackbarHostState = remember { SnackbarHostState() }

    val filteredNotes = remember(notes, searchQuery, noteFilter) {
        val bySearch = if (searchQuery.isBlank()) notes
        else {
            val terms = searchQuery.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
            notes.filter { result ->
                val m = result.memory
                terms.all { term ->
                    m.title.contains(term, ignoreCase = true) ||
                        (m.note?.contains(term, ignoreCase = true) == true)
                }
            }
        }
        when (noteFilter) {
            "Images" -> bySearch.filter { it.memory.images().isNotEmpty() }
            "Lists" -> bySearch.filter { r ->
                (r.memory.title + "\n" + (r.memory.note ?: "")).lines()
                    .any { StickyListFormatter.isBulletLine(it) || StickyListFormatter.isNumberLine(it) }
            }
            "Pinned" -> bySearch.filter { it.memory.pinned }
            else -> bySearch
        }
    }
    val imageCount = notes.count { it.memory.images().isNotEmpty() }

    val pinnedNotes = remember(filteredNotes) {
        filteredNotes.filter { it.memory.pinned }
            .sortedWith(compareBy<RecallSearchResult.MemoryResult> { it.memory.pinnedOrder }
                .thenByDescending { it.memory.updatedAt }
                .thenByDescending { it.memory.createdAt }
                .thenByDescending { it.memory.id })
    }
    val otherNotes = remember(filteredNotes, sortOrder) {
        val unpinned = filteredNotes.filterNot { it.memory.pinned }
        if (sortOrder == "oldest") {
            unpinned.sortedWith(compareBy<RecallSearchResult.MemoryResult> { it.memory.updatedAt }
                .thenBy { it.memory.createdAt }
                .thenBy { it.memory.id })
        } else {
            unpinned.sortedWith(compareByDescending<RecallSearchResult.MemoryResult> { it.memory.updatedAt }
                .thenByDescending { it.memory.createdAt }
                .thenByDescending { it.memory.id })
        }
    }

    fun showUndoSnackbar(message: String, onUndo: () -> Unit) {
        if (onUndoMessage != null) {
            onUndoMessage(message, onUndo, {})
        } else {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = "Undo",
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    onUndo()
                }
            }
        }
    }

    fun deleteWithUndo(id: Long) {
        vm.deleteNotes(setOf(id)) { ok ->
            if (ok) {
                showUndoSnackbar("Moved to Bin") { vm.restoreNote(id) }
            } else {
                onMessage("Couldn't move that note to Bin")
            }
        }
    }

    fun archiveWithUndo(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val targets = ids.toSet()
        vm.archiveNotes(targets)
        selectedNotes = emptySet()
        val label = if (targets.size == 1) "Archived" else "${targets.size} notes archived"
        showUndoSnackbar(label) { vm.unarchiveNotes(targets) }
    }

    // The note-entry box wears the colour the next note will have. Saving adds a note, which refreshes this and changes the colour.
    // Starts from the remembered value so the box is the right colour on its first frame (0 = not known yet).
    var nextNoteId by remember { mutableStateOf(com.recall.app.ui.components.StickyToneCache.nextNoteId) }
    var animateTone by remember { mutableStateOf(nextNoteId > 0L) }
    LaunchedEffect(notes.map { it.memory.id }) {
        val next = vm.nextNoteId()
        com.recall.app.ui.components.StickyToneCache.nextNoteId = next
        nextNoteId = next
    }
    // The first colour that arrives is applied instantly; later changes (after saving a note) animate as before.
    LaunchedEffect(nextNoteId) { if (nextNoteId > 0L && !animateTone) { kotlinx.coroutines.yield(); animateTone = true } }
    LaunchedEffect(notes.map { it.memory.id }, all != null) { if (all != null) selectedNotes = selectedNotes.intersect(notes.map { it.memory.id }.toSet()) }

    val notesApp = remember(context) { context.applicationContext as com.recall.app.RecallApplication }
    val unlockedSessions by notesApp.protectedSessionManager.unlockedKeys.collectAsState()
    val stickyLocked = "category-SaveSomething" in lockedKeys ||
        com.recall.app.data.LibraryCardStateRepository.STICKY_NOTES_KEY in lockedKeys
    if (stickyLocked && !sessionUnlocked && com.recall.app.data.LibraryCardStateRepository.STICKY_NOTES_KEY !in unlockedSessions) {
        val activity = context as? androidx.fragment.app.FragmentActivity
        PasswordLockScreen(
            title = "Sticky Notes",
            onUnlock = {
                if (activity != null) {
                    notesApp.protectedSessionManager.beginAuthPrompt()
                    com.recall.app.ui.components.AuthHelper.authenticate(
                        activity = activity,
                        title = "Unlock Sticky Notes",
                        subtitle = "Confirm identity to view Sticky Notes",
                    ) { success ->
                        notesApp.protectedSessionManager.endAuthPrompt()
                        if (success) {
                            sessionUnlocked = true
                            notesApp.protectedSessionManager.markUnlocked(com.recall.app.data.LibraryCardStateRepository.STICKY_NOTES_KEY)
                        } else {
                            onMessage("Authentication failed")
                        }
                    }
                } else {
                    sessionUnlocked = true
                    notesApp.protectedSessionManager.markUnlocked(com.recall.app.data.LibraryCardStateRepository.STICKY_NOTES_KEY)
                }
            },
            onBack = onBack,
        )
        return
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(18.dp, 20.dp, 18.dp, if (selectedNotes.isNotEmpty()) 96.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().imePadding(),
        ) {
            item {
                NotesHeader(
                    title = "Sticky Notes",
                    subtitle = "${notes.size} notes · $imageCount with images",
                    archivedCount = archivedNotes.size,
                    selecting = selectedNotes.isNotEmpty(),
                    onArchiveClick = {
                        if (selectedNotes.isNotEmpty()) {
                            archiveWithUndo(selectedNotes)
                        } else {
                            archiveOpen = true
                        }
                    },
                    onBack = {
                        when {
                            isWriting -> cancelWriting()
                            selectedNotes.isNotEmpty() -> selectedNotes = emptySet()
                            else -> onBack()
                        }
                    }
                )
                confirmation?.let { CardConfirmationMessage(it) }
            }
            item {
                RecallSearchBar(
                    placeholder = "Search notes…",
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NoteFilterChips(
                        selectedFilter = noteFilter,
                        onSelectFilter = { noteFilter = it },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box {
                        var sortMenuOpen by remember { mutableStateOf(false) }
                        Surface(
                            onClick = { sortMenuOpen = true },
                            shape = RoundedCornerShape(999.dp),
                            color = if (sortOrder == "oldest") MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.height(38.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Sort,
                                    contentDescription = "Sort notes",
                                    tint = if (sortOrder == "oldest") MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (sortOrder == "oldest") "Oldest" else "Newest",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (sortOrder == "oldest") MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDropDown,
                                    contentDescription = null,
                                    tint = if (sortOrder == "oldest") MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        RecallDropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false }
                        ) {
                            RecallMenuItem(
                                text = "Newest first",
                                onClick = {
                                    sortOrder = "newest"
                                    sortPrefs.edit().putString("sort_order", "newest").apply()
                                    sortMenuOpen = false
                                },
                                selected = sortOrder == "newest"
                            )
                            RecallMenuItem(
                                text = "Oldest first",
                                onClick = {
                                    sortOrder = "oldest"
                                    sortPrefs.edit().putString("sort_order", "oldest").apply()
                                    sortMenuOpen = false
                                },
                                selected = sortOrder == "oldest"
                            )
                        }
                    }
                }
            }
            if (searchQuery.isBlank()) item {
                // Written in place (no popup): starts as a normal note and grows as you type.
                if (isWriting) {
                    val currentTone = stickyToneFor(nextNoteId.coerceAtLeast(1L))
                    val draftFiles = remember(draftImages) { draftImages.map { vm.noteImage(it) } }
                    StickyComposer(
                        value = noteValue,
                        onValueChange = { noteValue = it },
                        onSave = {
                            val textToSave = noteValue.text.trim()
                            if (textToSave.isNotEmpty() || draftImages.isNotEmpty()) {
                                vm.quickSaveNote(textToSave, imagePaths = draftImages) { ok ->
                                    if (ok) {
                                        // The images now belong to the saved note; cancelWriting would delete them as unsaved drafts.
                                        draftImages = emptyList()
                                        cancelWriting()
                                        confirmation = "Note saved"
                                    } else onMessage("Couldn't save that note")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "Jot down an idea…",
                        minHeight = 56.dp,
                        focusRequester = composerFocus,
                        canSave = (noteValue.text.isNotBlank() || draftImages.isNotEmpty()) && !draftImageBusy,
                        tone = currentTone,
                        animateTone = animateTone,
                        imageFiles = draftFiles,
                        onImageClick = { previewDraftImageIndex = it },
                        onRemoveImageAt = { index ->
                            val removed = draftImages.getOrNull(index)
                            if (removed != null) {
                                vm.discardNoteImage(removed)
                                draftImages = draftImages.filterIndexed { i, _ -> i != index }
                            }
                        },
                        onMoveImage = { from, to ->
                            if (from in draftImages.indices && to in draftImages.indices && from != to) {
                                val mutable = draftImages.toMutableList()
                                val item = mutable.removeAt(from)
                                mutable.add(to, item)
                                draftImages = mutable
                            }
                        },
                        onAddImage = { noteImagePicker.launch("image/*") },
                        onPasteImage = pasteNoteImage,
                        onTakePhoto = ::takePhoto,
                        onImagesReceived = { uris -> stageDraftImages(uris) },
                        imageActionsEnabled = !draftImageBusy,
                        trailing = {
                            IconButton(onClick = { cancelWriting() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Close, "Cancel", tint = currentTone.accent.copy(alpha = 0.8f), modifier = Modifier.size(19.dp))
                            }
                        },
                    )
                } else {
                    StickyBlankCard(
                        tone = stickyToneFor(nextNoteId.coerceAtLeast(1L)),
                        onClick = { isWriting = true },
                        animateTone = animateTone,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (all == null) item { Text("Loading…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else if (notes.isEmpty() && searchQuery.isBlank()) item {
                val cs = MaterialTheme.colorScheme
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = cs.surfaceContainer,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Start a colorful sticky note",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface,
                        )
                        Text(
                            text = "Tap the note pad above to capture quick thoughts, checklists, or photo notes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            } else if (filteredNotes.isEmpty()) item {
                EmptyState(
                    icon = Icons.Outlined.Search,
                    title = "No matching notes",
                    message = "No notes found matching \"$searchQuery\".",
                )
            } else {
                if (pinnedNotes.isNotEmpty()) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                        ) {
                            Text(
                                "Pinned",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    pinnedNotes.size.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    item(key = "pinned-grid") {
                        NotesGrid(
                            notes = pinnedNotes,
                            selectedNotes = selectedNotes,
                            onOpen = onOpen,
                            onShare = { RecallShare.notes(context, listOf(it)) },
                            onTogglePin = vm::togglePinNote,
                            onDelete = ::deleteWithUndo,
                            onSelect = { id -> selectedNotes = if (id in selectedNotes) selectedNotes - id else selectedNotes + id },
                            onLongClick = { id -> selectedNotes = selectedNotes + id },
                            searchQuery = searchQuery,
                        )
                    }
                }
                if (otherNotes.isNotEmpty()) {
                    if (pinnedNotes.isNotEmpty()) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            ) {
                                Text(
                                    if (sortOrder == "oldest") "Notes · Oldest first" else "All Notes",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        otherNotes.size.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                    item(key = "other-grid") {
                        NotesGrid(
                            notes = otherNotes,
                            selectedNotes = selectedNotes,
                            onOpen = onOpen,
                            onShare = { RecallShare.notes(context, listOf(it)) },
                            onTogglePin = vm::togglePinNote,
                            onDelete = ::deleteWithUndo,
                            onSelect = { id -> selectedNotes = if (id in selectedNotes) selectedNotes - id else selectedNotes + id },
                            onLongClick = { id -> selectedNotes = selectedNotes + id },
                            searchQuery = searchQuery,
                        )
                    }
                }
            }
        }

        if (onUndoMessage == null) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (selectedNotes.isNotEmpty()) 80.dp else 16.dp),
            ) { data -> RecallSwipeDismissSnackbar(data) }
        }
        AnimatedVisibility(
            visible = selectedNotes.isNotEmpty() && !archiveOpen,
            enter = slideInVertically(initialOffsetY = { it * 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it * 2 }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .navigationBarsPadding()
                .imePadding()
        ) {
            com.recall.app.ui.components.StickyActionBarSurface(Modifier.fillMaxWidth()) {
                StickySelectionActions(
                    selected = selectedNotes,
                    notes = notes.map { it.memory },
                    onSelection = { selectedNotes = it },
                    deleteNotes = { ids, onDone ->
                        vm.deleteNotes(ids) { ok ->
                            onDone(ok)
                            if (ok) {
                                showUndoSnackbar("Moved to Bin") {
                                    ids.forEach { vm.restoreNote(it) }
                                }
                            }
                        }
                    },
                    onMessage = onMessage,
                    onSelectAll = { selectedNotes = notes.map { it.memory.id }.toSet() },
                    onArchive = ::archiveWithUndo,
                    onTogglePin = vm::togglePinNotes,
                    onToggleLock = { ids ->
                        val lock = notes.filter { it.memory.id in ids }.any { !it.memory.locked }
                        ids.forEach { vm.setNoteLocked(it, lock) }
                    },
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        if (archiveOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                NotesArchivePage(
                    archivedNotes = archivedNotes,
                    onOpen = onOpen,
                    onTogglePin = vm::togglePinNote,
                    onRestore = { id ->
                        vm.unarchiveNotes(setOf(id))
                        onMessage("Restored")
                    },
                    onBack = { archiveOpen = false },
                )
            }
        }
    }

    val activePreviewIndex = previewDraftImageIndex
    if (activePreviewIndex != null && draftImages.isNotEmpty()) {
        val draftFiles = remember(draftImages) { draftImages.map { vm.noteImage(it) }.filter { it.exists() } }
        if (draftFiles.isNotEmpty()) {
            MultiImagePreviewDialog(
                images = draftFiles,
                initialIndex = activePreviewIndex.coerceIn(0, draftFiles.lastIndex),
                title = "Note image",
                onDismiss = { previewDraftImageIndex = null },
            )
        }
    }
}

/**
 * Two columns. A note with a photo is either a square all-photo card (no text), a one-column card with a little text
 * above its photo, or a full-width card with the text beside the photo (a lot of text). See [StickyImageLayout].
 */
@Composable
internal fun NotesGrid(
    notes: List<RecallSearchResult.MemoryResult>,
    selectedNotes: Set<Long>,
    onOpen: (String) -> Unit,
    onShare: (MemoryEntity) -> Unit,
    onTogglePin: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onSelect: (Long) -> Unit,
    onLongClick: (Long) -> Unit,
    searchQuery: String,
) {
    val selecting = selectedNotes.isNotEmpty()
    // Measured masonry: each note goes under the shorter column; only a note with a lot of text and a photo spans both.
    NotesMasonry(Modifier.fillMaxWidth(), gap = 12.dp) {
        notes.forEach { result ->
            val wide = stickyImageLayout(result.memory) == StickyImageLayout.TextBeside
            key(result.memory.id) {
                Box(Modifier.layoutId(if (wide) "wide" else "narrow")) {
                    NotesGridItem(
                        result = result,
                        selectedNotes = selectedNotes,
                        selecting = selecting,
                        searchQuery = searchQuery,
                        onOpen = onOpen,
                        onShare = onShare,
                        onTogglePin = onTogglePin,
                        onDelete = onDelete,
                        onSelect = onSelect,
                        onLongClick = onLongClick,
                    )
                }
            }
        }
    }
}

/** Two-column layout that measures real heights, so a short note never leaves a hole under it. */
@Composable
private fun NotesMasonry(modifier: Modifier = Modifier, gap: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val full = constraints.maxWidth
        val colWidth = (full - gapPx) / 2
        val heights = intArrayOf(0, 0)
        val placed = ArrayList<Triple<androidx.compose.ui.layout.Placeable, Int, Int>>()
        measurables.forEach { m ->
            val wide = m.layoutId == "wide"
            if (wide) {
                val pl = m.measure(constraints.copy(minWidth = full, maxWidth = full, minHeight = 0))
                val y = maxOf(heights[0], heights[1])
                placed.add(Triple(pl, 0, y))
                heights[0] = y + pl.height + gapPx
                heights[1] = heights[0]
            } else {
                val pl = m.measure(constraints.copy(minWidth = colWidth, maxWidth = colWidth, minHeight = 0))
                val col = if (heights[0] <= heights[1]) 0 else 1
                placed.add(Triple(pl, col * (colWidth + gapPx), heights[col]))
                heights[col] += pl.height + gapPx
            }
        }
        val total = (maxOf(heights[0], heights[1]) - gapPx).coerceAtLeast(0)
        layout(full, total) { placed.forEach { (pl, x, y) -> pl.place(x, y) } }
    }
}

@Composable
private fun NotesGridItem(
    result: RecallSearchResult.MemoryResult,
    selectedNotes: Set<Long>,
    selecting: Boolean,
    searchQuery: String,
    onOpen: (String) -> Unit,
    onShare: (MemoryEntity) -> Unit,
    onTogglePin: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onSelect: (Long) -> Unit,
    onLongClick: (Long) -> Unit,
) {
    val id = result.memory.id
    key(id) {
        SwipeToDeleteSticky(
            onDelete = { onDelete(id) },
            enabled = !selecting,
            onShare = { onShare(result.memory) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
        ) {
            StickyNoteCard(
                memory = result.memory,
                onClick = { if (selecting) onSelect(id) else onOpen(Routes.editMemory(id)) },
                onLongClick = { onLongClick(id) },
                selected = id in selectedNotes,
                selectionMode = selecting,
                searchQuery = searchQuery,
                onTogglePin = { onTogglePin(id) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
            )
        }
    }
}

/** Round back button, title, note count, and top Archive box button. */
@Composable
private fun NotesHeader(
    title: String,
    subtitle: String,
    archivedCount: Int,
    selecting: Boolean,
    onArchiveClick: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        com.recall.app.ui.components.RecallBackButton(onClick = onBack)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = colors.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Box {
            Surface(
                onClick = onArchiveClick,
                shape = CircleShape,
                color = if (selecting) colors.primaryContainer else colors.surfaceContainerHigh,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Inventory2,
                        contentDescription = if (selecting) "Archive selected sticky notes" else if (archivedCount > 0) "Archive box, $archivedCount archived notes" else "Archive box",
                        tint = if (selecting) colors.onPrimaryContainer else colors.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (archivedCount > 0 && !selecting) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .defaultMinSize(minWidth = 16.dp)
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(colors.primary)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = archivedCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Full-screen Archive page inside Sticky Notes rendering sticky note previews that can be opened & edited or restored. */
@Composable
private fun NotesArchivePage(
    archivedNotes: List<MemoryEntity>,
    onOpen: (String) -> Unit,
    onTogglePin: (Long) -> Unit,
    onRestore: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val visibleArchived = remember(archivedNotes, searchQuery) {
        if (searchQuery.isBlank()) archivedNotes
        else {
            val terms = searchQuery.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
            archivedNotes.filter { m ->
                terms.all { term ->
                    m.title.contains(term, ignoreCase = true) ||
                        (m.note?.contains(term, ignoreCase = true) == true)
                }
            }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp, 20.dp, 18.dp, 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ScreenHeader(
                title = "Archive",
                subtitle = if (archivedNotes.isEmpty()) "Hidden notes stay here. Restore anytime." else "${archivedNotes.size} archived note${if (archivedNotes.size == 1) "" else "s"} · tap any note to open & edit",
                onBack = onBack,
                inlineWithBackTitle = true,
            )
        }
        if (archivedNotes.isNotEmpty()) {
            item {
                RecallSearchBar(
                    placeholder = "Search archived notes…",
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                )
            }
        }
        if (archivedNotes.isEmpty()) {
            recallEmptyStateItem(
                tint = colors.primary,
                art = EmptyStateArt.Cards,
                title = "Nothing archived",
                message = "Hold a sticky note and tap Archive to tuck it away without deleting it.",
            )
        } else if (visibleArchived.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Outlined.Search,
                    title = "No matching archived notes",
                    message = "No archived notes found matching \"$searchQuery\".",
                )
            }
        } else {
            item(key = "archived-notes-masonry") {
                NotesMasonry(Modifier.fillMaxWidth(), gap = 12.dp) {
                    visibleArchived.forEach { note ->
                        val wide = stickyImageLayout(note) == StickyImageLayout.TextBeside
                        val tone = stickyToneFor(note.id)
                        key(note.id) {
                            Column(
                                modifier = Modifier.layoutId(if (wide) "wide" else "narrow").fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                StickyNoteCard(
                                    memory = note,
                                    onClick = { onOpen(Routes.editMemory(note.id)) },
                                    searchQuery = searchQuery,
                                    onTogglePin = { onTogglePin(note.id) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
                                )
                                Surface(
                                    onClick = { onRestore(note.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = tone.paper,
                                    tonalElevation = 0.dp,
                                    modifier = Modifier.fillMaxWidth().height(36.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Restore,
                                            contentDescription = "Restore note",
                                            tint = tone.accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Restore",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = tone.ink,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Filter by All / Pinned / Images / Lists using expressive tonal pills. */
@Composable
private fun NoteFilterChips(
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("All", "Pinned", "Images", "Lists").forEach { name ->
            RecallFilterChip(
                label = name,
                selected = name == selectedFilter,
                onClick = { onSelectFilter(name) }
            )
        }
    }
}

