package com.recall.app.ui.screens

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallAccent
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.data.DropExpiry
import com.recall.app.data.PinResult
import com.recall.app.ui.components.*
import com.recall.app.ui.components.ViewModeSelector
import com.recall.app.ui.components.ViewMode
import com.recall.app.ui.util.openDropFile
import com.recall.app.ui.util.rememberClipboardImagePaster
import java.io.File

private enum class LibraryTab { Files, Screenshots, Receipts, Warranties, Subscriptions }
private enum class FilesContentFilter(val label: String) { All("All"), Folders("Folders"), Files("Files"), Locked("Locked") }
private enum class ReceiptSort(val label: String) { Newest("Newest"), Oldest("Oldest"), Highest("Highest"), Store("Store A–Z") }

@Composable
private fun PasteImageButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Pill with a thin outline and no fill.
    TextButton(onClick = onClick, modifier = modifier.height(48.dp).border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape), shape = androidx.compose.foundation.shape.CircleShape,
        contentPadding = PaddingValues(horizontal = 10.dp)) {
        Icon(Icons.Outlined.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Paste image", maxLines = 1)
    }
}

@Composable
private fun FloatingFilesSearchBar(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
        shadowElevation = 14.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = "Close search", tint = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun LibraryScreen(
    onBack: (() -> Unit)?,
    onMessage: (String) -> Unit,
    initialTab: String = "",
    initialAction: String = "",
    screenshotOnly: Boolean = false,
    header: (@Composable (title: String?, subtitle: String?, trailing: @Composable () -> Unit, onBack: (() -> Unit)?) -> Unit)? = null,
    matchingKeys: Set<String>? = null,
    onInitialActionHandled: () -> Unit = {},
    vm: LibraryViewModel = viewModel(),
) {
    val context = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun shareContent(file:File?,title:String,mime:String?,text:String?,keys:Set<String>) {
        val result=if(file!=null)com.recall.app.ui.util.RecallShare.file(context,file,title,mime,keys,text)
        else com.recall.app.ui.util.RecallShare.text(context,text ?: title,keys)
        com.recall.app.ui.util.RecallShare.report(result,onMessage)
    }
    var tab by remember(initialTab, screenshotOnly) { mutableStateOf(if (screenshotOnly) LibraryTab.Screenshots else LibraryTab.entries.firstOrNull { it.name.equals(initialTab, true) } ?: LibraryTab.Files) }
    val filesStored by vm.files.collectAsState()
    val allFilesStored by vm.allFiles.collectAsState()
    val foldersStored by vm.folders.collectAsState()
    val warrantiesStored by vm.warranties.collectAsState()
    val shotsStored by vm.screenshots.collectAsState()
    val receiptsStored by vm.receipts.collectAsState()
    val subsStored by vm.subscriptions.collectAsState()
    val pinnedKeys by vm.pinnedKeys.collectAsState()
    val lockedKeys by vm.lockedKeys.collectAsState()
    val files = filesStored.filter { matchingKeys == null || "file-${it.id}" in matchingKeys }
    val warranties = warrantiesStored.filter { matchingKeys == null || "knowledge-${it.id}" in matchingKeys }
    val shots = shotsStored.filter { matchingKeys == null || "knowledge-${it.id}" in matchingKeys }
    val clearableShots = shots.filterNot { "knowledge-${it.id}" in lockedKeys }
    var quickSnapFilter by rememberSaveable { mutableStateOf("All") }
    val filteredShots = remember(shots, quickSnapFilter) {
        when (quickSnapFilter) {
            "Image" -> shots.filterNot { it.mimeType?.startsWith("video/") == true || it.filePath?.endsWith(".mp4", ignoreCase = true) == true }
            "Video" -> shots.filter { it.mimeType?.startsWith("video/") == true || it.filePath?.endsWith(".mp4", ignoreCase = true) == true }
            else -> shots
        }
    }
    val receipts = receiptsStored.filter { matchingKeys == null || "knowledge-${it.id}" in matchingKeys }
    val subs = subsStored.filter { matchingKeys == null || "knowledge-${it.id}" in matchingKeys }
    val msg by vm.message.collectAsState()
    val detectedSubscription by vm.detectedSubscription.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val scanError by vm.scanError.collectAsState()
    val savingSubscription by vm.savingSubscription.collectAsState()
    var subscriptionImage by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var deletingKnowledge by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var splitReceipt by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var amountReceipt by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var writingReceipt by remember { mutableStateOf(false) }
    var editingReceipt by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var receiptDetail by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var textReceipt by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var receiptQuery by rememberSaveable { mutableStateOf("") }
    var receiptCategoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var receiptSort by rememberSaveable { mutableStateOf(ReceiptSort.Newest) }
    val filteredReceipts = remember(receipts, receiptQuery, receiptCategoryFilter, receiptSort) {
        val q = receiptQuery.trim()
        receipts.filter { r ->
            val details = com.recall.app.data.ReceiptMeta.parse(r.note, r.title, r.createdAt, r.expiresAt)
            val categoryMatches = receiptCategoryFilter == null || details.category == receiptCategoryFilter
            val queryMatches = q.isEmpty() ||
                r.title.contains(q, ignoreCase = true) ||
                details.merchant.contains(q, ignoreCase = true) ||
                details.category?.contains(q, ignoreCase = true) == true ||
                details.paymentMethod?.contains(q, ignoreCase = true) == true ||
                details.userNote.contains(q, ignoreCase = true) ||
                r.extractedText?.contains(q, ignoreCase = true) == true
            categoryMatches && queryMatches
        }.let { list ->
            when (receiptSort) {
                ReceiptSort.Newest -> list.sortedByDescending {
                    com.recall.app.data.ReceiptMeta.parse(it.note, it.title, it.createdAt, it.expiresAt).purchaseDateMillis ?: it.createdAt
                }
                ReceiptSort.Oldest -> list.sortedBy {
                    com.recall.app.data.ReceiptMeta.parse(it.note, it.title, it.createdAt, it.expiresAt).purchaseDateMillis ?: it.createdAt
                }
                ReceiptSort.Highest -> list.sortedByDescending { it.amount ?: -1.0 }
                ReceiptSort.Store -> list.sortedBy { it.title.lowercase() }
            }
        }
    }
    var confirmClearScreenshots by remember { mutableStateOf(false) }
    var clearingScreenshots by remember { mutableStateOf(false) }
    var clearTemporaryScreenshotsOnly by remember { mutableStateOf(false) }
    val screenshotsToClear = if (clearTemporaryScreenshotsOnly) clearableShots.filter { it.expiresAt != null } else clearableShots
    var sourceText by remember { mutableStateOf<Pair<String,String>?>(null) }
    var addSub by remember { mutableStateOf(false) }
    var subscriptionDetail by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var editingSub by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var addWarranty by remember { mutableStateOf(false) }
    var warrantyPrefill by remember { mutableStateOf<com.recall.app.data.WarrantyMeta.Prefill?>(null) }
    var warrantyAttachments by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var warrantyDetail by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var editingWarranty by remember { mutableStateOf<com.recall.app.data.local.KnowledgeEntity?>(null) }
    var importWarrantyEmail by remember { mutableStateOf(false) }
    fun openWarrantyForm(prefill: com.recall.app.data.WarrantyMeta.Prefill? = null, files: List<Uri> = emptyList()) {
        warrantyPrefill = prefill; warrantyAttachments = files; addWarranty = true
    }
    var fileQuery by remember { mutableStateOf("") }
    var showFileSearch by rememberSaveable { mutableStateOf(false) }
    val fileSearchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(tab, showFileSearch) {
        if (tab == LibraryTab.Files && showFileSearch) {
            kotlinx.coroutines.delay(90)
            fileSearchFocusRequester.requestFocus()
        }
    }
    var filesFilter by rememberSaveable { mutableStateOf(FilesContentFilter.All) }
    LaunchedEffect(filesFilter) {
        if (filesFilter == FilesContentFilter.Locked) filesFilter = FilesContentFilter.All
    }
    var openFolderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var viewingLockedFolderId by remember { mutableStateOf<Long?>(null) }
    val folderRows = foldersStored.orEmpty().filterNot { it.name == com.recall.app.data.SharedVaultRepository.INTERNAL_FOLDER_NAME }
        .filter { folder -> matchingKeys == null || allFilesStored.any { it.folderId == folder.id && "file-${it.id}" in matchingKeys } }
    val shownFolders = folderRows.filter { fileQuery.isBlank() || it.name.contains(fileQuery, true) }
        .sortedWith(compareByDescending<com.recall.app.data.local.FileFolderEntity> { com.recall.app.data.local.fileFolderKey(it.id) in pinnedKeys }.thenBy { it.name.lowercase() })
    val activeFolder = folderRows.firstOrNull { it.id == openFolderId }
    val activeFolderKey = openFolderId?.let { com.recall.app.data.local.fileFolderKey(it) }
    val canViewActiveFolder = activeFolderKey == null || activeFolderKey !in lockedKeys || viewingLockedFolderId == openFolderId
    val shownFiles = files.filter { it.folderId == openFolderId && canViewActiveFolder && (fileQuery.isBlank() || it.displayName.contains(fileQuery, true) || it.title?.contains(fileQuery, true) == true) }
    val pinnedRootFiles = if (openFolderId == null) files.filter {
        "file-${it.id}" in pinnedKeys &&
            (fileQuery.isBlank() || it.displayName.contains(fileQuery, true) || it.title?.contains(fileQuery, true) == true)
    } else emptyList()
    fun fileIsLocked(file: com.recall.app.data.local.FileItemEntity): Boolean =
        "file-${file.id}" in lockedKeys || file.folderId?.let {
            com.recall.app.data.local.fileFolderKey(it) in lockedKeys && openFolderId != it
        } == true
    val filteredShownFiles = when (filesFilter) {
        FilesContentFilter.All, FilesContentFilter.Files -> shownFiles
        FilesContentFilter.Folders -> emptyList()
        FilesContentFilter.Locked -> shownFiles.filter(::fileIsLocked)
    }
    val scopedPinnedFiles = if (openFolderId == null) pinnedRootFiles else shownFiles.filter { "file-${it.id}" in pinnedKeys }
    val visiblePinnedFiles = scopedPinnedFiles.filter {
        filesFilter != FilesContentFilter.Folders && (filesFilter != FilesContentFilter.Locked || fileIsLocked(it))
    }
    val visibleFilesForSelection = (filteredShownFiles + visiblePinnedFiles).distinctBy { it.id }
    var imagePreview by remember { mutableStateOf<Pair<File, String>?>(null) }
    /** Snap Text image whose full result screen (photo + extracted text) is open. */
    var snapResultId by remember { mutableStateOf<Long?>(null) }
    var filePreview by remember { mutableStateOf<Triple<File, String, String?>?>(null) }
    /** Set only while a locked file is open. The lock itself stays on, and clears when the preview closes. */
    var viewingLockedKey by remember { mutableStateOf<String?>(null) }
    var selectedFiles by remember { mutableStateOf(setOf<Long>()) }
    var lockedFilesOpen by rememberSaveable { mutableStateOf(true) }
    fun fileProtectionKeys(item: com.recall.app.data.local.FileItemEntity): Set<String> =
        setOf("file-${item.id}", "category-Files") + listOfNotNull(item.folderId?.let { com.recall.app.data.local.fileFolderKey(it) })
    fun storedFileRow(file: File) = allFilesStored.firstOrNull { vm.file(it.filePath).absolutePath == file.absolutePath }
    fun previewAllowed(file: File): Boolean {
        val protectedFile = storedFileRow(file)
        if (protectedFile != null) {
            val key = "file-${protectedFile.id}"
            val folderKey = protectedFile.folderId?.let { com.recall.app.data.local.fileFolderKey(it) }
            val fileAllowed = key == viewingLockedKey || key !in lockedKeys
            val folderAllowed = folderKey == null || folderKey !in lockedKeys || viewingLockedFolderId == protectedFile.folderId
            return fileAllowed && folderAllowed
        }
        val protectedKnowledge = (shotsStored + receiptsStored + warrantiesStored + subsStored).firstOrNull { it.filePath?.let(vm::knowledgeFile)?.absolutePath == file.absolutePath }
        return protectedKnowledge != null && "knowledge-${protectedKnowledge.id}" !in lockedKeys
    }
    fun openReceiptAttachment(receipt: com.recall.app.data.local.KnowledgeEntity, file: File?) {
        val attachment = file?.takeIf { it.isFile }
        if (attachment == null) {
            if (receipt.filePath == null) textReceipt = receipt else onMessage("This receipt attachment is unavailable")
            return
        }
        when (com.recall.app.ui.components.recallFilePreviewKind(receipt.mimeType, attachment.name)) {
            com.recall.app.ui.components.RecallFilePreviewKind.IMAGE -> imagePreview = attachment to receipt.title
            else -> filePreview = Triple(attachment, receipt.title, receipt.mimeType)
        }
    }
    fun shareSubscription(sub: com.recall.app.data.local.KnowledgeEntity) {
        val key = "knowledge-${sub.id}"
        val source = sub.filePath?.let(vm::knowledgeFile)?.takeIf { it.isFile }
        val text = listOfNotNull(sub.title, sub.note?.takeIf { it.isNotBlank() }).joinToString("\n\n")
        if (source != null) com.recall.app.ui.util.RecallShare.file(context, source, sub.title, sub.mimeType, setOf(key, "category-Subscriptions"), text)
        else com.recall.app.ui.util.RecallShare.text(context, text, setOf(key, "category-Subscriptions"))
    }
    fun shareWarranty(w: com.recall.app.data.local.KnowledgeEntity) {
        val key = "knowledge-${w.id}"
        val warrantyFile = w.filePath?.let(vm::knowledgeFile)?.takeIf { it.isFile }
        if (warrantyFile != null) com.recall.app.ui.util.RecallShare.file(context, warrantyFile, w.title, w.mimeType, setOf(key, "category-Warranties"))
        else com.recall.app.ui.util.RecallShare.text(context, listOfNotNull(w.title, com.recall.app.data.WarrantyMeta.display(w.note).ifBlank { null }).joinToString("\n\n"), setOf(key, "category-Warranties"))
    }
    /** Tap a subscription: its original source image if one was saved, otherwise the normal details card. */
    fun openSubscription(sub: com.recall.app.data.local.KnowledgeEntity) {
        val source = sub.filePath?.let(vm::knowledgeFile)
        if (source?.isFile == true && previewAllowed(source) &&
            com.recall.app.ui.components.recallFilePreviewKind(sub.mimeType, source.name) == com.recall.app.ui.components.RecallFilePreviewKind.IMAGE) subscriptionImage = sub
        else subscriptionDetail = sub
    }
    var importSubscriptionEmail by remember { mutableStateOf(false) }
    var pendingUnlockKey by remember { mutableStateOf<String?>(null) }
    var afterUnlock by remember { mutableStateOf<(() -> Unit)?>(null) }
    var releaseLock by remember { mutableStateOf(true) }
    var fileImportDialog by remember { mutableStateOf<Uri?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var deletingFolder by remember { mutableStateOf<com.recall.app.data.local.FileFolderEntity?>(null) }
    var renamingFolder by remember { mutableStateOf<com.recall.app.data.local.FileFolderEntity?>(null) }
    var renameFolderName by remember { mutableStateOf("") }
    var showMoveFiles by remember { mutableStateOf(false) }
    val filesViewMode = ViewMode.List
    val (savedShotsViewMode, setShotsViewMode) = rememberSectionViewMode("Screenshots")
    // Snap Text has List and Gallery only: anyone who had Grid picked now sees the List.
    val shotsViewMode = if (savedShotsViewMode == ViewMode.Grid) ViewMode.List else savedShotsViewMode
    // Receipts are permanently locked to Grid view with no view-mode switcher.
    val receiptsMode = ViewMode.Grid
    val (warrantiesViewMode, setWarrantiesViewMode) = rememberSectionViewMode("Warranties")
    val (subsViewMode, setSubsViewMode) = rememberSectionViewMode("Subscriptions")
    var showReceiptImagePicker by remember { mutableStateOf(false) }
    var showSubImagePicker by remember { mutableStateOf(false) }
    var showWarrantyImportPicker by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<Pair<LibraryTab, String>?>(null) }
    val unlockLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val key = pendingUnlockKey
        val action = afterUnlock
        val release = releaseLock
        pendingUnlockKey = null
        afterUnlock = null
        if (result.resultCode == Activity.RESULT_OK && key != null) {
            if (release) {
                vm.toggleLock(key)
                onMessage(when { key.startsWith("file-") -> "File unlocked"; key.startsWith("folder-") -> "Folder unlocked"; else -> "Card unlocked" })
            }
            action?.invoke()
        }
    }
    fun unlock(key: String, release: Boolean = true, then: (() -> Unit)? = null) {
        val manager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val file = key.startsWith("file-")
        val folder = key.startsWith("folder-")
        val intent = manager.createConfirmDeviceCredentialIntent(
            if (folder && !release) "View locked folder" else if (folder) "Unlock folder" else if (file && !release) "View locked file" else if (file) "Unlock file" else "Unlock Recall card",
            if (folder && !release) "Confirm your device lock to view this folder. It stays locked when you go back." else if (folder) "Confirm your device lock to unlock this folder" else if (file && !release) "Confirm your device lock to view this file. It stays locked when you go back." else if (file) "Confirm your device lock to view this file" else "Confirm your device lock to view this card",
        )
        if (intent == null) { onMessage(if (folder) "Set a device screen lock before opening this folder." else "Set a device screen lock before unlocking this card.") }
        else { releaseLock = release; pendingUnlockKey = key; afterUnlock = then; unlockLauncher.launch(intent) }
    }
    fun openFolder(id: Long) {
        val key = com.recall.app.data.local.fileFolderKey(id)
        val show = { openFolderId = id; viewingLockedFolderId = if (key in lockedKeys) id else null; selectedFiles = emptySet(); filesFilter = FilesContentFilter.All }
        if (key in lockedKeys) unlock(key, release = false, then = show) else show()
    }
    fun closeFolder() { openFolderId = null; viewingLockedFolderId = null; fileQuery = ""; showFileSearch = false; filesFilter = FilesContentFilter.All }
    fun toggleFolderLock(folder: com.recall.app.data.local.FileFolderEntity) {
        val key = com.recall.app.data.local.fileFolderKey(folder.id)
        if (key in lockedKeys) unlock(key) else { vm.toggleLock(key); onMessage("Folder locked") }
    }
    fun requestDeleteFolder(folder: com.recall.app.data.local.FileFolderEntity) {
        val key = com.recall.app.data.local.fileFolderKey(folder.id)
        if (key in lockedKeys) unlock(key, release = false) { deletingFolder = folder } else deletingFolder = folder
    }
    fun requestRenameFolder(folder: com.recall.app.data.local.FileFolderEntity) {
        val key = com.recall.app.data.local.fileFolderKey(folder.id)
        val show = { renameFolderName = folder.name; renamingFolder = folder }
        if (key in lockedKeys) unlock(key, release = false, then = show) else show()
    }
    fun pin(key: String) {
        when (vm.togglePin(key)) {
            PinResult.Pinned -> onMessage(if (key.startsWith("folder-") || key.startsWith("file-")) "Pinned in Files" else "Pinned to Home")
            PinResult.Unpinned -> onMessage(if (key.startsWith("folder-") || key.startsWith("file-")) "Removed from Pinned" else "Removed from Home")
            PinResult.LimitReached -> onMessage("You can pin up to 4 Library sections")
        }
    }
    fun lock(key: String) {
        if (key in lockedKeys) unlock(key) else { vm.toggleLock(key); onMessage(when { key.startsWith("file-") -> "File locked"; key.startsWith("folder-") -> "Folder locked"; else -> "Card locked" }) }
    }
    fun pinFiles(ids: Set<Long>) {
        val keys = ids.map { "file-$it" }
        val unpin = keys.isNotEmpty() && keys.all { it in pinnedKeys }
        if (unpin) {
            keys.forEach { vm.togglePin(it) }
            onMessage("Removed from Pinned")
        } else {
            var hitLimit = false
            keys.filter { it !in pinnedKeys }.forEach { key ->
                if (!hitLimit && vm.togglePin(key) == PinResult.LimitReached) hitLimit = true
            }
            onMessage(if (hitLimit) "You have reached the Files pin limit" else "Pinned in Files")
        }
        selectedFiles = emptySet()
    }
    fun lockFiles(ids: Set<Long>) {
        val keys = ids.map { "file-$it" }
        val lockedNow = keys.filter { it in lockedKeys }
        val open = keys.filter { it !in lockedKeys }
        if (open.isEmpty()) {
            val first = lockedNow.firstOrNull() ?: return
            unlock(first) { lockedNow.drop(1).forEach { vm.toggleLock(it) } }
        } else {
            open.forEach { vm.toggleLock(it) }
            onMessage(if (open.size == 1) "File locked" else "Files locked")
        }
        selectedFiles = emptySet()
    }

    LaunchedEffect(msg) {
        msg?.let {
            if (isAddConfirmation(it)) confirmation = tab to it else onMessage(it)
            vm.consume()
        }
    }

    // A receipt image waits here until the Add receipt popup is filled in and saved.
    var newReceiptUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val shotPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) vm.importMediaList(uris)
    }
    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        when {
            uris.size == 1 -> {
                newReceiptUri = uris.first()
                writingReceipt = true
            }
            uris.size > 1 -> vm.importMultipleReceipts(uris)
        }
    }
    val receiptDocumentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            if (uris.size == 1) {
                newReceiptUri = uris.first()
                writingReceipt = true
            } else {
                vm.importMultipleReceipts(uris)
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        when {
            uris.size == 1 -> fileImportDialog = uris.first()
            uris.size > 1 -> vm.importFiles(uris, openFolderId)
        }
    }
    var showDocumentScanner by rememberSaveable { mutableStateOf(false) }
    val warrantyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        when {
            uris.size == 1 -> openWarrantyForm(files = uris)
            uris.size > 1 -> vm.importMultipleWarranties(uris)
        }
    }
    val subscriptionScanPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) vm.scanMultipleSubscriptionImages(uris)
    }

    // "Paste image from clipboard": the clipboard image goes through exactly the same import as a gallery pick.
    val pasteScreenshot = rememberClipboardImagePaster(onMessage) { vm.importScreenshot(it) }
    val pasteReceipt = rememberClipboardImagePaster(onMessage) { newReceiptUri = it }
    val pasteWarranty = rememberClipboardImagePaster(onMessage) { openWarrantyForm(files = listOf(it)) }
    val pasteSubscription = rememberClipboardImagePaster(onMessage) { vm.scanSubscriptionImage(it) }

    // The manifest declares CAMERA (for the card scanner). Once an app declares it, the system camera can only be
    // opened after the user has granted it; launching without it throws SecurityException and closes the app.
    var afterCameraPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val next = afterCameraPermission; afterCameraPermission = null
        if (granted) next?.invoke() else onMessage("Allow camera access to take a photo.")
    }
    fun withCameraPermission(action: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) action()
        else { afterCameraPermission = action; cameraPermission.launch(Manifest.permission.CAMERA) }
    }

    var pendingReceiptPhoto by remember { mutableStateOf<File?>(null) }
    val receiptCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingReceiptPhoto
        if (ok && file != null) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            newReceiptUri = uri
            writingReceipt = true
        }
        if (!ok) file?.delete()
        pendingReceiptPhoto = null
    }
    fun scanReceipt() = withCameraPermission {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
        pendingReceiptPhoto = file
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            receiptCamera.launch(uri)
        } catch (e: Exception) {
            pendingReceiptPhoto = null
            file.delete()
            onMessage("Couldn't open the camera. Check that a camera app is available.")
        }
    }

    val screenshotPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    var showShotPermissionDialog by remember { mutableStateOf(false) }
    var showShotDeniedDialog by remember { mutableStateOf(false) }
    val screenshotPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            com.recall.app.screenshots.ScreenshotSyncWorker.setEnabled(context, true)
            onMessage("Automatic Screenshot Inbox enabled")
        } else showShotDeniedDialog = true
    }

    var handledInitialAction by remember(initialAction) { mutableStateOf(false) }
    LaunchedEffect(initialAction, foldersStored) {
        if (!handledInitialAction && initialAction.isNotBlank()) {
            if (initialAction.startsWith("folder-", ignoreCase = true) && foldersStored == null) return@LaunchedEffect
            handledInitialAction = true
            when (initialAction.lowercase()) {
                "write-receipt" -> {
                    newReceiptUri = null
                    writingReceipt = true
                }
                "scan" -> receiptPicker.launch("image/*")
                "scan-camera" -> scanReceipt()
                "snap" -> shotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                "import" -> filePicker.launch(arrayOf("*/*"))
                "add" -> addSub = true
                "add-subscription" -> if (tab == LibraryTab.Subscriptions) addSub = true
                "add-warranty" -> if (tab == LibraryTab.Warranties) addWarranty = true
                "scan-document" -> if (tab == LibraryTab.Files) showDocumentScanner = true
                "clear-screenshots" -> if (tab == LibraryTab.Screenshots) confirmClearScreenshots = true
                "clear-temporary-screenshots" -> if (tab == LibraryTab.Screenshots) {
                    clearTemporaryScreenshotsOnly = true
                    confirmClearScreenshots = true
                }
                else -> if (initialAction.startsWith("folder-", ignoreCase = true)) {
                    val folderId = initialAction.substringAfter('-').toLongOrNull()
                    if (folderId != null && folderRows.any { it.id == folderId }) openFolder(folderId)
                    else onMessage("This folder is no longer available")
                } else {
                    // "Edit" on the Home expiry page lands here and opens the usual edit form.
                    val editId = if (initialAction.startsWith("edit-knowledge-")) initialAction.removePrefix("edit-knowledge-").toLongOrNull() else null
                    if (editId != null) {
                        val item = vm.getKnowledgeItem(editId)
                        if (item == null) onMessage("This item is no longer available")
                        else if (item.type == com.recall.app.data.local.KnowledgeType.SUBSCRIPTION.name) editingSub = item
                        else if (item.type == com.recall.app.data.local.KnowledgeType.WARRANTY.name) editingWarranty = item
                    }
                    val id = initialAction.removePrefix("open-knowledge-").toLongOrNull()
                    if (id != null) {
                        val item = vm.getKnowledgeItem(id)
                        if (item == null) onMessage("This item is no longer available")
                        else if (item.type == com.recall.app.data.local.KnowledgeType.SUBSCRIPTION.name) subscriptionDetail = item
                        else if (item.type == com.recall.app.data.local.KnowledgeType.WARRANTY.name) warrantyDetail = item
                    }
                }
            }
            onInitialActionHandled()
        }
    }

    // Keep the active tab's primary action on the header's trailing side.
    val viewModeTrailing: @Composable () -> Unit = {
        when (tab) {
            LibraryTab.Files -> Row(verticalAlignment = Alignment.CenterVertically) {
                if (openFolderId == null) Button(
                    onClick = { newFolderName = ""; showCreateFolder = true },
                    modifier = Modifier.height(40.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(13.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("New", style = MaterialTheme.typography.labelLarge)
                }
            }
            LibraryTab.Screenshots -> ViewModeSelector(shotsViewMode, setShotsViewMode, showGrid = false)
            LibraryTab.Receipts -> Unit
            LibraryTab.Warranties -> ViewModeSelector(warrantiesViewMode, setWarrantiesViewMode, stackedFirst = true)
            LibraryTab.Subscriptions -> ViewModeSelector(subsViewMode, setSubsViewMode, stackedFirst = true)
        }
    }

    // Screenshot text: ids being read, and which screenshots have their "Extracted text" panel open.
    val extractingIds by vm.extracting.collectAsState()
    val extractionFailedIds by vm.extractionFailed.collectAsState()
    // Quick extract: which card's option list is open, and the bottom pill shown after a copy.
    val openQuick = remember { mutableStateListOf<Long>() }
    var quickToast by remember { mutableStateOf<QuickExtractToast?>(null) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    fun copyText(t: String) = clipboard.setText(androidx.compose.ui.text.AnnotatedString(t))
    /** Puts a value on the clipboard and shows the small result pill. */
    fun quickCopy(title: String, detail: String?, value: String) {
        copyText(value)
        quickToast = QuickExtractToast(title, detail)
    }
    /** Quick Snap: press and hold an image card to put the picture on the clipboard. */
    fun copyShotImage(file: File?, mime: String?) {
        if (file?.isFile != true || mime?.startsWith("video/") == true || file.name.endsWith(".mp4", ignoreCase = true)) return
        if (com.recall.app.ui.util.ClipboardImage.copyFiles(context, listOf(file)) > 0) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            quickToast = QuickExtractToast("Image copied", null)
        } else onMessage("Couldn't copy this image")
    }
    /** The menu itself reads an image that has not been read yet. */
    fun toggleQuick(shot: com.recall.app.data.local.KnowledgeEntity) {
        if (shot.id in openQuick) openQuick.remove(shot.id) else openQuick.add(shot.id)
    }
    // Click Image: take a photo, add it to this card and open its extracted text.
    var pendingSnapPhoto by remember { mutableStateOf<File?>(null) }
    val snapCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingSnapPhoto
        if (ok && file != null) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            vm.captureScreenshot(uri) { id -> if (id !in openQuick) openQuick.add(id) }
        }
        if (!ok) file?.delete()
        pendingSnapPhoto = null
    }
    fun snapText() = withCameraPermission {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "snaptext_${System.currentTimeMillis()}.jpg")
        pendingSnapPhoto = file
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            snapCamera.launch(uri)
        } catch (e: Exception) {
            pendingSnapPhoto = null
            file.delete()
            onMessage("Couldn't open the camera. Check that a camera app is available.")
        }
    }
    // The list fills the screen and scrolls behind the floating buttons: no cut-off edge or panel above them.
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier=Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                val folderTitle = if (openFolderId != null) activeFolder?.name ?: "Folder" else null
                val folderSubtitle = if (openFolderId != null && activeFolder != null) {
                    if (!canViewActiveFolder) "Locked" else {
                        val count = files.count { it.folderId == activeFolder.id }
                        "$count ${if (count == 1) "file" else "files"}"
                    }
                } else null
                val contextualBack = if (openFolderId != null) ::closeFolder else onBack
                if (header != null) header(folderTitle, folderSubtitle, viewModeTrailing, contextualBack) else ScreenHeader(
                    title = folderTitle ?: if (screenshotOnly) "Screen Snap" else "Library",
                    subtitle = folderSubtitle ?: if (screenshotOnly) "Recent screenshots stay here for 24 hours unless you save them." else "Files, screenshots, receipts and more",
                    onBack = contextualBack,
                    trailing = viewModeTrailing,
                )
                if (!screenshotOnly && header == null) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LibraryTab.entries.size) { index ->
                            val currentTab = LibraryTab.entries[index]
                            RecallFilterChip(
                                label = if (currentTab == LibraryTab.Screenshots) "Screen Snap" else currentTab.name,
                                selected = currentTab == tab,
                                onClick = { tab = currentTab }
                            )
                        }
                    }
                }
                if (tab == LibraryTab.Screenshots && shots.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("All", "Image", "Video").forEach { cat ->
                            RecallFilterChip(
                                label = cat,
                                selected = quickSnapFilter == cat,
                                onClick = { quickSnapFilter = cat },
                                slim = true
                            )
                        }
                    }
                    val shotCountLabel = when {
                        quickSnapFilter == "Video" -> if (filteredShots.size == 1) "1 recording" else "${filteredShots.size} recordings"
                        quickSnapFilter == "Image" -> if (filteredShots.size == 1) "1 image" else "${filteredShots.size} images"
                        filteredShots.all { it.mimeType?.startsWith("video/") == true || it.filePath?.endsWith(".mp4", ignoreCase = true) == true } ->
                            if (filteredShots.size == 1) "1 recording" else "${filteredShots.size} recordings"
                        filteredShots.none { it.mimeType?.startsWith("video/") == true || it.filePath?.endsWith(".mp4", ignoreCase = true) == true } ->
                            if (filteredShots.size == 1) "1 image" else "${filteredShots.size} images"
                        else -> if (filteredShots.size == 1) "1 item" else "${filteredShots.size} items"
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(shotCountLabel, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(enabled = !clearingScreenshots && clearableShots.isNotEmpty(), onClick = { confirmClearScreenshots = true }) {
                            Icon(Icons.Outlined.DeleteSweep, null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (clearingScreenshots) "Moving…" else if (clearableShots.size == shots.size) "Move all to Bin" else "Move unlocked")
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                confirmation?.takeIf { it.first == tab }?.let { CardConfirmationMessage(it.second) }
            }

            when (tab) {
                LibraryTab.Files -> {
                    item(key = "files-controls") {
                        if (openFolderId != null && activeFolder != null && canViewActiveFolder) {
                            val folderKey = com.recall.app.data.local.fileFolderKey(activeFolder.id)
                            val folderItems = files.filter { it.folderId == activeFolder.id }
                            val folderPinnedCount = folderItems.count { "file-${it.id}" in pinnedKeys }
                            val folderLockedCount = folderItems.count { "file-${it.id}" in lockedKeys }
                            Row(
                                Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant).padding(start = 10.dp, end = 5.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    Modifier.size(36.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(11.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Outlined.FolderOpen, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp)) }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text("FOLDER OVERVIEW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${folderItems.size} files · $folderPinnedCount pinned · $folderLockedCount locked",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { pin(folderKey) }, modifier = Modifier.size(38.dp)) {
                                    Icon(if (folderKey in pinnedKeys) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = if (folderKey in pinnedKeys) "Remove folder from pinned" else "Pin folder",
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        val availableFilters = if (openFolderId == null)
                            listOf(FilesContentFilter.All, FilesContentFilter.Folders, FilesContentFilter.Files)
                        else listOf(FilesContentFilter.All, FilesContentFilter.Files)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(availableFilters, key = { it.name }) { filter ->
                                RecallFilterChip(filter.label, selected = filesFilter == filter,
                                    onClick = { filesFilter = filter }, compact = true, slim = true)
                            }
                            item(key = "files-search-pill") {
                                RecallFilterChip(
                                    label = if (showFileSearch) "Close" else "Search",
                                    selected = false,
                                    onClick = {
                                        if (showFileSearch) {
                                            showFileSearch = false
                                            fileQuery = ""
                                        } else showFileSearch = true
                                    },
                                    compact = true,
                                    slim = true,
                                    leadingIcon = if (showFileSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        AnimatedVisibility(
                            visible = showFileSearch,
                            modifier = Modifier.fillMaxWidth(),
                            enter = fadeIn() + slideInVertically { -it / 3 },
                            exit = fadeOut() + slideOutVertically { -it / 3 },
                        ) {
                            FloatingFilesSearchBar(
                                placeholder = if (openFolderId == null) "Search files and folders" else "Search in ${activeFolder?.name ?: "folder"}",
                                value = fileQuery,
                                onValueChange = { fileQuery = it },
                                focusRequester = fileSearchFocusRequester,
                                onClose = { showFileSearch = false; fileQuery = "" },
                            )
                        }
                    }
                    val shownFolderRows = if (openFolderId == null && filesFilter in setOf(FilesContentFilter.All, FilesContentFilter.Folders, FilesContentFilter.Locked)) {
                        if (filesFilter == FilesContentFilter.Locked) shownFolders.filter { com.recall.app.data.local.fileFolderKey(it.id) in lockedKeys } else shownFolders
                    } else emptyList()
                    val shown = filteredShownFiles
                    val openFiles = shown.filterNot(::fileIsLocked)
                    val lockedFileRows = shown.filter(::fileIsLocked)
                    val pinnedFolderRows = shownFolderRows.filter { com.recall.app.data.local.fileFolderKey(it.id) in pinnedKeys }
                    val ordinaryFolderRows = shownFolderRows.filterNot { com.recall.app.data.local.fileFolderKey(it.id) in pinnedKeys }
                    val pinnedFileRows = visiblePinnedFiles
                    val ordinaryOpenFiles = openFiles.filterNot { "file-${it.id}" in pinnedKeys }
                    val ordinaryLockedFiles = lockedFileRows.filterNot { "file-${it.id}" in pinnedKeys }
                    fun LazyListScope.folderCards(rows: List<com.recall.app.data.local.FileFolderEntity>, heading: String? = "Folders") {
                        if (rows.isNotEmpty() && heading != null) item(key = "file-folders-heading-$heading") {
                            Text("$heading  ${rows.size}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
                        }
                        viewModeItems(rows, grid = true, key = { it.id }) { folder ->
                            val key = com.recall.app.data.local.fileFolderKey(folder.id)
                            SwipeActionCard(
                                shareKeys = setOf(key, "category-Files"), onMessage = onMessage,
                                modifier = Modifier.fillMaxWidth(), enabled = selectedFiles.isEmpty(),
                                onDelete = { requestDeleteFolder(folder) }, confirmDelete = false,
                            ) {
                                FileFolderCard(
                                    name = folder.name,
                                    itemCount = files.count { it.folderId == folder.id },
                                    pinned = key in pinnedKeys,
                                    locked = key in lockedKeys,
                                    onOpen = { openFolder(folder.id) },
                                    onTogglePin = { pin(key) },
                                    onToggleLock = { toggleFolderLock(folder) },
                                    onRename = { requestRenameFolder(folder) },
                                    onDelete = { requestDeleteFolder(folder) },
                                    compact = true,
                                )
                            }
                        }
                    }
                    fun LazyListScope.fileCards(rows: List<com.recall.app.data.local.FileItemEntity>, heading: String? = null) {
                        if (rows.isNotEmpty() && heading != null) item(key = "file-items-heading-$heading") {
                            Text("$heading  ${rows.size}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
                        }
                        if (filesViewMode == ViewMode.List) items(rows, key = { it.id }) { file ->
                            val key = "file-${file.id}"
                            val shareKeys = fileProtectionKeys(file)
                            val folderKey = file.folderId?.let { com.recall.app.data.local.fileFolderKey(it) }
                            val folderLocked = folderKey != null && folderKey in lockedKeys && openFolderId != file.folderId
                            val fileLocked = key in lockedKeys && viewingLockedKey != key
                            val locked = folderLocked || fileLocked
                            val displayTitle = file.title ?: file.displayName
                            val subtitle = listOfNotNull(file.description, android.text.format.Formatter.formatFileSize(context, file.sizeBytes)).joinToString(" · ")
                            val stored = vm.file(file.filePath)
                            val selecting = selectedFiles.isNotEmpty()
                            val selected = file.id in selectedFiles
                            fun toggleSelect() {
                                selectedFiles = if (selected) selectedFiles - file.id else selectedFiles + file.id
                            }
                            fun openFile() {
                                val action: () -> Unit = {
                                    val stored = vm.file(file.filePath)
                                    if (stored.isFile) filePreview = Triple(stored, displayTitle, file.mimeType)
                                }
                                val openAfterFolder: () -> Unit = {
                                    if (key in lockedKeys && viewingLockedKey != key) unlock(key, release = false) { viewingLockedKey = key; action() }
                                    else action()
                                }
                                if (folderLocked && folderKey != null) unlock(folderKey, release = false) {
                                    viewingLockedFolderId = file.folderId
                                    openAfterFolder()
                                } else openAfterFolder()
                            }
                            SwipeActionCard(shareKeys = shareKeys, onMessage = onMessage, enabled = !locked && !selecting,
                                onShare = { val f = vm.file(file.filePath); if (f.isFile) com.recall.app.ui.util.RecallShare.file(context, f, displayTitle, file.mimeType, shareKeys, file.description?.takeIf { it.isNotBlank() }) else com.recall.app.ui.util.OpenResult.Failed },
                                onDelete = { vm.deleteFile(file.id) }, deleteTitle = displayTitle) {
                                FilesBrowserCard(
                                    title = displayTitle,
                                    fileName = file.displayName,
                                    meta = subtitle,
                                    mimeType = file.mimeType,
                                    icon = if (locked) Icons.Outlined.LockOpen else dropIconFor(file.mimeType),
                                    file = stored,
                                    mode = ViewMode.List,
                                    available = stored.isFile,
                                    locked = locked,
                                    pinned = key in pinnedKeys,
                                    selected = selected,
                                    onTogglePin = { pin(key) },
                                    onToggleLock = { lock(key) },
                                    onShare = {
                                        val result = if (stored.isFile) com.recall.app.ui.util.RecallShare.file(
                                            context, stored, displayTitle, file.mimeType, shareKeys,
                                            file.description?.takeIf { it.isNotBlank() },
                                        ) else com.recall.app.ui.util.OpenResult.Failed
                                        com.recall.app.ui.util.RecallShare.report(result, onMessage)
                                    },
                                    onDelete = { vm.deleteFile(file.id) },
                                    onLongClick = { toggleSelect() },
                                    onClick = {
                                        if (selecting) { toggleSelect(); return@FilesBrowserCard }
                                        openFile()
                                    },
                                )
                            }
                        } else viewModeItems(rows, grid = true, key = { it.id }) { file ->
                            val key = "file-${file.id}"
                            val shareKeys = fileProtectionKeys(file)
                            val folderKey = file.folderId?.let { com.recall.app.data.local.fileFolderKey(it) }
                            val folderLocked = folderKey != null && folderKey in lockedKeys && openFolderId != file.folderId
                            val fileLocked = key in lockedKeys && viewingLockedKey != key
                            val locked = folderLocked || fileLocked
                            val displayTitle = file.title ?: file.displayName
                            val subtitle = listOfNotNull(file.description, android.text.format.Formatter.formatFileSize(context, file.sizeBytes)).joinToString(" · ")
                            val stored = vm.file(file.filePath)
                            val selecting = selectedFiles.isNotEmpty()
                            val selected = file.id in selectedFiles
                            fun toggleSelect() {
                                selectedFiles = if (selected) selectedFiles - file.id else selectedFiles + file.id
                            }
                            fun openFile() {
                                val action: () -> Unit = { if (stored.isFile) filePreview = Triple(stored, displayTitle, file.mimeType) }
                                val openAfterFolder: () -> Unit = {
                                    if (key in lockedKeys && viewingLockedKey != key) unlock(key, release = false) { viewingLockedKey = key; action() }
                                    else action()
                                }
                                if (folderLocked && folderKey != null) unlock(folderKey, release = false) {
                                    viewingLockedFolderId = file.folderId
                                    openAfterFolder()
                                } else openAfterFolder()
                            }
                            SwipeActionCard(shareKeys = shareKeys, onMessage = onMessage, enabled = !locked && !selecting,
                                onShare = { val f = stored; if (f.isFile) com.recall.app.ui.util.RecallShare.file(context, f, displayTitle, file.mimeType, shareKeys, file.description?.takeIf { it.isNotBlank() }) else com.recall.app.ui.util.OpenResult.Failed },
                                onDelete = { vm.deleteFile(file.id) }, deleteTitle = displayTitle) {
                                FilesBrowserCard(
                                    title = displayTitle,
                                    fileName = file.displayName,
                                    meta = subtitle,
                                    mimeType = file.mimeType,
                                    icon = if (locked) Icons.Outlined.LockOpen else dropIconFor(file.mimeType),
                                    file = stored,
                                    mode = filesViewMode,
                                    available = stored.isFile,
                                    locked = locked,
                                    pinned = key in pinnedKeys,
                                    selected = selected,
                                    onTogglePin = { pin(key) },
                                    onToggleLock = { lock(key) },
                                    onShare = {
                                        val result = if (stored.isFile) com.recall.app.ui.util.RecallShare.file(
                                            context, stored, displayTitle, file.mimeType, shareKeys,
                                            file.description?.takeIf { it.isNotBlank() },
                                        ) else com.recall.app.ui.util.OpenResult.Failed
                                        com.recall.app.ui.util.RecallShare.report(result, onMessage)
                                    },
                                    onDelete = { vm.deleteFile(file.id) },
                                    onLongClick = { toggleSelect() },
                                    onClick = { if (selecting) toggleSelect() else openFile() },
                                )
                            }
                        }
                    }
                    if (pinnedFolderRows.isNotEmpty() || pinnedFileRows.isNotEmpty()) {
                        item(key = "files-pinned-heading") {
                            Text("Pinned  ${pinnedFolderRows.size + pinnedFileRows.size}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
                        }
                        folderCards(pinnedFolderRows, heading = null)
                        fileCards(pinnedFileRows)
                    }
                    folderCards(ordinaryFolderRows)
                    when {
                        openFolderId != null && activeFolder != null && !canViewActiveFolder -> item(key = "locked-folder-message") {
                            RecallCard(Modifier.fillMaxWidth(), borderless = true) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("This folder is locked", style = MaterialTheme.typography.titleMedium)
                                    Text("Confirm your device screen lock to view its files.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    PrimaryButton("Unlock folder", onClick = { openFolder(activeFolder.id) })
                                }
                            }
                        }
                        // Nothing at all in Files (no search, no filter, not inside a folder): the full empty state.
                        canViewActiveFolder && shown.isEmpty() && shownFolderRows.isEmpty() && pinnedFileRows.isEmpty() &&
                            openFolderId == null && filesFilter == FilesContentFilter.All && fileQuery.isBlank() && matchingKeys == null ->
                            recallEmptyStateItem(
                                tint = com.recall.app.ui.theme.RecallCategory.Files.tint,
                                art = EmptyStateArt.Files,
                                title = "No files yet",
                                message = "Keep important documents and photos together in one private place.",
                            )
                        canViewActiveFolder && shown.isEmpty() && shownFolderRows.isEmpty() && pinnedFileRows.isEmpty() -> item {
                            val title = when {
                                filesFilter == FilesContentFilter.Locked -> "No locked items"
                                filesFilter == FilesContentFilter.Folders -> "No folders found"
                                fileQuery.isNotBlank() -> "No matching items"
                                openFolderId != null -> "This folder is empty"
                                else -> "No saved files"
                            }
                            val message = when {
                                filesFilter == FilesContentFilter.Locked -> "Locked files and folders will appear here."
                                filesFilter == FilesContentFilter.Folders -> "Create a folder to organize your saved files."
                                openFolderId != null -> "Add a document, image, video or other file to this folder."
                                else -> "Add a document, PDF, image, video or other file to keep it in Recall."
                            }
                            EmptyState(Icons.Outlined.Folder, title, message)
                        }
                    }
                    if (shown.isNotEmpty()) {
                        fileCards(ordinaryOpenFiles, "Files")
                        if (ordinaryLockedFiles.isNotEmpty()) {
                            item(key = "locked-files") {
                                Row(
                                    Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).clickable { lockedFilesOpen = !lockedFilesOpen }.padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    Text("Locked", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                    Text(ordinaryLockedFiles.size.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Icon(
                                        Icons.Outlined.ExpandMore,
                                        if (lockedFilesOpen) "Collapse locked files" else "Expand locked files",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp).rotate(if (lockedFilesOpen) 0f else -90f),
                                    )
                                }
                            }
                            if (lockedFilesOpen) fileCards(ordinaryLockedFiles)
                        }
                    }
                }

                LibraryTab.Screenshots -> {
                    if (filteredShots.isEmpty()) {
                        if (shotsStored.isEmpty()) recallEmptyStateItem(
                            tint = com.recall.app.ui.theme.RecallCategory.Screenshots.tint,
                            art = EmptyStateArt.SnapText,
                            title = "Nothing snapped yet",
                            message = "Take a photo of any text, a sign, a note or a page, and copy it instantly.",
                        ) else if (shots.isEmpty()) item { EmptyState(Icons.Outlined.Search, "No matches", "No image matches this search.") }
                        else item { EmptyState(Icons.Outlined.Search, "No $quickSnapFilter items", "No ${quickSnapFilter.lowercase()} found in Screen Snap.") }
                    }
                    else if (shotsViewMode == ViewMode.List) items(filteredShots, key = { it.id }) { shot ->
                        val expiry = shot.expiresAt?.let { DropExpiry.remainingLabel(it - 24 * 60 * 60 * 1000L, System.currentTimeMillis()) } ?: "Saved"
                        val screenshotFile = shot.filePath?.let(vm::knowledgeFile)
                        val key = "knowledge-${shot.id}"
                        val locked = key in lockedKeys
                        val openShot: () -> Unit = {
                            val isVid = shot.mimeType?.startsWith("video/") == true || screenshotFile?.name?.endsWith(".mp4", ignoreCase = true) == true
                            if (screenshotFile?.isFile == true) {
                                if (isVid) filePreview = Triple(screenshotFile, shot.title, shot.mimeType ?: "video/mp4")
                                else snapResultId = shot.id
                            }
                        }
                        SwipeActionCard(shareKeys = setOf(key, "category-Screenshots"), onMessage = onMessage, enabled = !locked,
                            onShare = if (screenshotFile?.isFile == true) ({ com.recall.app.ui.util.RecallShare.file(context, screenshotFile, shot.title, shot.mimeType, setOf(key, "category-Screenshots")) }) else null,
                            onDelete = { deletingKnowledge = shot }, confirmDelete = false) {
                            RecallCard(
                                Modifier.fillMaxWidth(),
                                onClick = { if (locked) unlock(key, then = openShot) else openShot() },
                                onLongClick = { if (!locked) copyShotImage(screenshotFile, shot.mimeType) },
                                contentPadding = 9.dp,
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = .35f),
                            ) {
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    if (!locked && screenshotFile?.isFile == true) {
                                        val isShotVid = shot.mimeType?.startsWith("video/") == true || screenshotFile?.name?.endsWith(".mp4", ignoreCase = true) == true
                                        if (isShotVid) {
                                            Box(modifier = Modifier.size(52.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                                VideoFileThumb(screenshotFile, modifier = Modifier.fillMaxSize())
                                            }
                                        } else {
                                            AsyncImage(model = screenshotFile, contentDescription = "Preview of ${shot.title}", contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(11.dp)))
                                        }
                                    } else {
                                        Surface(modifier = Modifier.size(52.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(11.dp), color = MaterialTheme.colorScheme.surfaceVariant) { Box(contentAlignment = androidx.compose.ui.Alignment.Center) { Icon(if (locked) Icons.Outlined.Lock else Icons.Outlined.Image, null) } }
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(if (locked) "Locked screenshot" else shot.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text(if (locked) "Unlock to view" else if (shot.expiresAt == null) "Saved permanently" else expiry, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }

                                }
                                if(!locked){
                                    val isShotVid = shot.mimeType?.startsWith("video/") == true || screenshotFile?.name?.endsWith(".mp4", ignoreCase = true) == true
                                    if (isShotVid) {
                                        val isSaved = shot.expiresAt == null
                                        Button(
                                            onClick = { if (!isSaved) vm.saveScreenshot(shot.id) },
                                            enabled = !isSaved,
                                            modifier = Modifier.fillMaxWidth().height(38.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isSaved) MaterialTheme.colorScheme.surfaceVariant else RecallAccent,
                                                contentColor = if (isSaved) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF14161C),
                                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                            ) {
                                                Icon(
                                                    if (isSaved) Icons.Outlined.Check else Icons.Outlined.Save,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (isSaved) "Saved permanently" else "Save recording",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                )
                                            }
                                        }
                                    } else {
                                        QuickExtractMenu(expanded = shot.id in openQuick, text = shot.extractedText, loading = shot.id in extractingIds,
                                            failed = shot.id in extractionFailedIds, onToggle = { toggleQuick(shot) },
                                            onRetry = { vm.readScreenshotText(shot.id) { } }, onCopy = ::quickCopy,
                                            leading = { SlimCardButton("Save", Icons.Outlined.Save, { vm.saveScreenshot(shot.id) }, enabled = shot.expiresAt != null) })
                                    }
                                }
                            }
                        }
                    } else viewModeItems(filteredShots, grid = shotsViewMode == ViewMode.Grid, key = { it.id }) { shot ->
                        val expiry = shot.expiresAt?.let { DropExpiry.remainingLabel(it - 24 * 60 * 60 * 1000L, System.currentTimeMillis()) } ?: "Saved"
                        val screenshotFile = shot.filePath?.let(vm::knowledgeFile)
                        val key = "knowledge-${shot.id}"
                        val locked = key in lockedKeys
                        val meta = if (locked) "Unlock to view" else if (shot.expiresAt == null) "Saved permanently" else expiry
                        SwipeActionCard(shareKeys = setOf(key, "category-Screenshots"), onMessage = onMessage, enabled = !locked,
                            onShare = if (screenshotFile?.isFile == true) ({ com.recall.app.ui.util.RecallShare.file(context, screenshotFile, shot.title, shot.mimeType, setOf(key, "category-Screenshots")) }) else null,
                            onDelete = { deletingKnowledge = shot }, confirmDelete = false) {
                            CollectionCard(
                                mode = shotsViewMode,
                                title = if (locked) "Locked screenshot" else shot.title,
                                meta = meta,
                                preview = screenshotFile,
                                image = !locked && screenshotFile?.isFile == true,
                                icon = if (locked) Icons.Outlined.Lock else if (shot.mimeType?.startsWith("video/") == true || screenshotFile?.name?.endsWith(".mp4", ignoreCase = true) == true) Icons.Outlined.Videocam else Icons.Outlined.Image,
                                locked = locked,
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = .35f),
                                onLongClick = { if (!locked) copyShotImage(screenshotFile, shot.mimeType) },
                                onClick = {
                                    val isVid = shot.mimeType?.startsWith("video/") == true || screenshotFile?.name?.endsWith(".mp4", ignoreCase = true) == true
                                    val open: () -> Unit = {
                                        if (screenshotFile?.isFile == true) {
                                            if (isVid) filePreview = Triple(screenshotFile, shot.title, shot.mimeType ?: "video/mp4")
                                            else snapResultId = shot.id
                                        }
                                    }
                                    if (locked) unlock(key, then = open) else open()
                                },
                                actions = {
                                    if (!locked) {
                                        val isVid = shot.mimeType?.startsWith("video/") == true || screenshotFile?.name?.endsWith(".mp4", ignoreCase = true) == true
                                        if (isVid) {
                                            val isSaved = shot.expiresAt == null
                                            Button(
                                                onClick = { if (!isSaved) vm.saveScreenshot(shot.id) },
                                                enabled = !isSaved,
                                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (isSaved) MaterialTheme.colorScheme.surfaceVariant else RecallAccent,
                                                    contentColor = if (isSaved) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF14161C),
                                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                ),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center,
                                                ) {
                                                    Icon(
                                                        if (isSaved) Icons.Outlined.Check else Icons.Outlined.Save,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(5.dp))
                                                    Text(
                                                        text = if (isSaved) "Saved" else "Save recording",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    )
                                                }
                                            }
                                        } else {
                                            QuickExtractMenu(expanded = shot.id in openQuick, text = shot.extractedText, loading = shot.id in extractingIds,
                                                failed = shot.id in extractionFailedIds, onToggle = { toggleQuick(shot) },
                                                onRetry = { vm.readScreenshotText(shot.id) { } }, onCopy = ::quickCopy,
                                                leading = { SlimCardButton("Save", Icons.Outlined.Save, { vm.saveScreenshot(shot.id) }, enabled = shot.expiresAt != null) })
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                LibraryTab.Receipts -> {
                    val receiptMenu: @Composable ColumnScope.(com.recall.app.data.local.KnowledgeEntity, File?, () -> Unit) -> Unit = { receipt, receiptFile, close ->
                        val key = "knowledge-${receipt.id}"
                        RecallMenuItem("Edit receipt", { close(); editingReceipt = receipt }, Icons.Outlined.Edit)
                        RecallMenuItem("Split bill", { close(); splitReceipt = receipt }, Icons.Outlined.Groups)
                        RecallMenuItem(if (receipt.amount == null) "Add amount" else "Quick edit amount", { close(); amountReceipt = receipt }, Icons.Outlined.Payments)
                        RecallMenuItem("Share", {
                            close()
                            val cleanNote = com.recall.app.data.ReceiptMeta.cleanUserNote(receipt.note)
                            com.recall.app.ui.util.RecallShare.report(
                                if (receiptFile != null) com.recall.app.ui.util.RecallShare.file(context, receiptFile, receipt.title, receipt.mimeType, setOf(key, "category-Receipts"))
                                else com.recall.app.ui.util.RecallShare.text(context, listOfNotNull(receipt.title, cleanNote.ifBlank { null }).joinToString("\n\n"), setOf(key, "category-Receipts")),
                                onMessage,
                            )
                        }, Icons.Outlined.Share)
                        RecallMenuItem("Delete", { close(); deletingKnowledge = receipt }, Icons.Outlined.Delete, tone = MenuTone.Destructive)
                    }

                    // Summary header card
                    item(key = "receipts-summary") {
                        ReceiptsSummaryHeader(
                            allReceipts = receipts,
                            filteredReceipts = filteredReceipts,
                            isFiltered = receiptQuery.isNotBlank() || receiptCategoryFilter != null,
                            onAddClick = { writingReceipt = true },
                        )
                    }

                    // Search + Sort + Category filter controls when receipts exist
                    if (receipts.isNotEmpty()) {
                        item(key = "receipts-controls") {
                            val colors = MaterialTheme.colorScheme
                            val receiptTint = com.recall.app.ui.theme.RecallCategory.Receipts.tint
                            var sortMenuOpen by remember { mutableStateOf(false) }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = colors.surfaceContainer,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier.weight(1f).height(46.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Outlined.Search, null, tint = receiptTint, modifier = Modifier.size(18.dp))
                                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                                if (receiptQuery.isEmpty()) {
                                                    Text(
                                                        "Search store, category, notes…",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = colors.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                                BasicTextField(
                                                    value = receiptQuery,
                                                    onValueChange = { receiptQuery = it },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                                                    cursorBrush = SolidColor(receiptTint),
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                            if (receiptQuery.isNotEmpty()) {
                                                Icon(
                                                    Icons.Outlined.Close,
                                                    "Clear search",
                                                    tint = colors.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp).clickable { receiptQuery = "" },
                                                )
                                            }
                                        }
                                    }
                                    Box {
                                        Surface(
                                            onClick = { sortMenuOpen = true },
                                            shape = RoundedCornerShape(18.dp),
                                            color = colors.surfaceContainer,
                                            tonalElevation = 0.dp,
                                            modifier = Modifier.height(46.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(Icons.Outlined.Sort, null, tint = receiptTint, modifier = Modifier.size(17.dp))
                                                Text(
                                                    receiptSort.label,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = colors.onSurface,
                                                )
                                            }
                                        }
                                        RecallDropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                                            ReceiptSort.entries.forEach { option ->
                                                RecallMenuItem(
                                                    option.label,
                                                    { receiptSort = option; sortMenuOpen = false },
                                                    selected = receiptSort == option,
                                                )
                                            }
                                        }
                                    }
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    item(key = "cat-all") {
                                        val selected = receiptCategoryFilter == null
                                        Surface(
                                            onClick = { receiptCategoryFilter = null },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) receiptTint else colors.surfaceContainer,
                                            contentColor = if (selected) Color(0xFF052019) else colors.onSurfaceVariant,
                                            tonalElevation = 0.dp,
                                        ) {
                                            Text(
                                                "All",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                            )
                                        }
                                    }
                                    items(com.recall.app.data.ReceiptMeta.categories, key = { it }) { cat ->
                                        val selected = receiptCategoryFilter == cat
                                        val catStyle = receiptCategoryStyle(cat)
                                        Surface(
                                            onClick = { receiptCategoryFilter = if (selected) null else cat },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) catStyle.accent else colors.surfaceContainer,
                                            contentColor = if (selected) Color(0xFF061116) else colors.onSurfaceVariant,
                                            tonalElevation = 0.dp,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Icon(catStyle.icon, null, modifier = Modifier.size(14.dp))
                                                Text(
                                                    cat.substringBefore(" &"),
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredReceipts.isEmpty()) {
                        if (receiptsStored.isEmpty()) recallEmptyStateItem(
                            tint = com.recall.app.ui.theme.RecallCategory.Receipts.tint,
                            art = EmptyStateArt.Receipts,
                            title = "No receipts yet",
                            message = "Scan or add a receipt and Recall extracts the store, amount, date, and category automatically.",
                        ) else item { EmptyState(Icons.Outlined.Search, "No matching receipts", "Try clearing your search or category filter.") }
                    } else viewModeItems(filteredReceipts, grid = true, key = { it.id }) { receipt ->
                        val key = "knowledge-${receipt.id}"
                        val locked = key in lockedKeys
                        val receiptFile = receipt.filePath?.let(vm::knowledgeFile)
                        val receiptIsImage = receiptFile?.let {
                            com.recall.app.ui.components.recallFilePreviewKind(receipt.mimeType, it.name) == com.recall.app.ui.components.RecallFilePreviewKind.IMAGE
                        } == true
                        val details = remember(receipt.id, receipt.note, receipt.title, receipt.createdAt, receipt.expiresAt) {
                            com.recall.app.data.ReceiptMeta.parse(receipt.note, receipt.title, receipt.createdAt, receipt.expiresAt)
                        }
                        SwipeActionCard(
                            shareKeys = setOf(key, "category-Receipts"),
                            onMessage = onMessage,
                            enabled = !locked,
                            onShare = {
                                if (receiptFile != null) com.recall.app.ui.util.RecallShare.file(context, receiptFile, receipt.title, receipt.mimeType, setOf(key, "category-Receipts"))
                                else com.recall.app.ui.util.RecallShare.text(context, listOfNotNull(receipt.title, details.userNote.ifBlank { null }).joinToString("\n\n"), setOf(key, "category-Receipts"))
                            },
                            onDelete = { deletingKnowledge = receipt },
                            confirmDelete = false,
                        ) {
                            ReceiptCard(
                                title = if (locked) "Locked receipt" else receipt.title,
                                dateText = if (locked) "Unlock to view" else receiptDateText(details.purchaseDateMillis ?: receipt.createdAt),
                                amountText = receipt.amount?.let { amt -> receiptAmountText(amt, details.currency) },
                                preview = receiptFile,
                                image = !locked && receiptFile?.isFile == true && receiptIsImage,
                                locked = locked,
                                category = if (locked) null else details.category,
                                paymentMethod = if (locked) null else details.paymentMethod,
                                returnUntilMillis = if (locked) null else details.returnUntilMillis,
                                fileExtension = receiptFile?.extension,
                                onClick = {
                                    val open: () -> Unit = { receiptDetail = receipt }
                                    if (locked) unlock(key, then = open) else open()
                                },
                                onSplit = { splitReceipt = receipt },
                                menu = { close -> receiptMenu(receipt, receiptFile, close) },
                            )
                        }
                    }
                }

                LibraryTab.Warranties -> {
                    if (warranties.isEmpty()) {
                        if (warrantiesStored.isEmpty()) recallEmptyStateItem(
                            tint = com.recall.app.ui.theme.RecallCategory.Warranties.tint,
                            art = EmptyStateArt.Warranties,
                            title = "No warranties yet",
                            message = "Add a product and Recall reminds you before its warranty runs out.",
                        ) else item { EmptyState(Icons.Outlined.Search, "No matches", "No warranty matches this search.") }
                    }
                    else {
                        val ordered = warranties.sortedWith(compareBy<com.recall.app.data.local.KnowledgeEntity> { it.expiresAt ?: Long.MAX_VALUE }.thenBy { it.title })
                        val openWarranty: (com.recall.app.data.local.KnowledgeEntity) -> Unit = { w ->
                            val k = "knowledge-${w.id}"
                            if (k in lockedKeys) unlock(k) { warrantyDetail = w } else warrantyDetail = w
                        }
                        // 1st view: one swipeable stack. 2nd: name and time left, with a drop-down. 3rd: every card in full.
                        if (warrantiesViewMode == ViewMode.Grid) item(key = "warranty-stack") {
                            WarrantyStack(ordered, isLocked = { "knowledge-${it.id}" in lockedKeys }, onOpen = openWarranty)
                        } else items(ordered, key = { it.id }) { w ->
                            val key = "knowledge-${w.id}"
                            val locked = key in lockedKeys
                            val warrantyFile = w.filePath?.let(vm::knowledgeFile)
                            SwipeActionCard(shareKeys = setOf(key, "category-Warranties"), onMessage = onMessage, enabled = !locked,
                                onShare = { if (warrantyFile != null) com.recall.app.ui.util.RecallShare.file(context, warrantyFile, w.title, w.mimeType, setOf(key, "category-Warranties"))
                                else com.recall.app.ui.util.RecallShare.text(context, listOfNotNull(w.title, com.recall.app.data.WarrantyMeta.display(w.note).ifBlank { null }).joinToString("\n\n"), setOf(key, "category-Warranties")) },
                                onDelete = { deletingKnowledge = w }, confirmDelete = false) {
                                if (warrantiesViewMode == ViewMode.List) WarrantyFoldedCard(w, onOpen = { openWarranty(w) }, locked = locked)
                                else WarrantyCard(w, onOpen = { openWarranty(w) }, locked = locked)
                            }
                        }
                    }
                }

                LibraryTab.Subscriptions -> {
                    if(scanning) item { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) { CircularProgressIndicator(Modifier.size(20.dp)); Text("Reading image on-device…") } }
                    if(scanError != null && detectedSubscription == null) item { RecallCard(Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.primary.copy(alpha = .35f)) {
                        Text(scanError.orEmpty())
                        Row { TextButton(onClick=vm::retrySubscriptionScan,enabled=!scanning){Text("Retry")}
                            TextButton(onClick={subscriptionScanPicker.launch("image/*")},enabled=!scanning){Text("Choose image")}
                            TextButton(onClick={ vm.clearScanError(); addSub = true },enabled=!scanning){Text("Enter manually")} }
                    } }
                    if (subs.isEmpty()) {
                        if (subsStored.isEmpty()) recallEmptyStateItem(
                            tint = com.recall.app.ui.theme.RecallCategory.Subscriptions.tint,
                            art = EmptyStateArt.Subscriptions,
                            title = "No subscriptions yet",
                            message = "Track what renews and when, so nothing surprises you.",
                        ) else item { EmptyState(Icons.Outlined.Search, "No matches", "No subscription matches this search.") }
                    }
                    else {
                        val ordered = subs.sortedWith(compareBy<com.recall.app.data.local.KnowledgeEntity> { it.renewsAt ?: it.expiresAt ?: Long.MAX_VALUE }.thenBy { it.title })
                        // 1st view: one swipeable stack. 2nd: name and days left, with a drop-down. 3rd: every detail.
                        if (subsViewMode == ViewMode.Grid) item(key = "subscription-stack") {
                            SubscriptionStack(ordered) { openSubscription(it) }
                        } else items(ordered, key = { it.id }) { sub ->
                            val key = "knowledge-${sub.id}"
                            val source = sub.filePath?.let(vm::knowledgeFile)
                            SwipeActionCard(shareKeys = setOf(key, "category-Subscriptions"), onMessage = onMessage,
                                onShare = { val text = listOfNotNull(sub.title, sub.note?.takeIf { it.isNotBlank() }).joinToString("\n\n")
                                    if (source != null) com.recall.app.ui.util.RecallShare.file(context, source, sub.title, sub.mimeType, setOf(key, "category-Subscriptions"), text)
                                    else com.recall.app.ui.util.RecallShare.text(context, text, setOf(key, "category-Subscriptions")) },
                                onDelete = { deletingKnowledge = sub }, confirmDelete = false) {
                                if (subsViewMode == ViewMode.List) SubscriptionFoldedCard(sub, onOpen = { openSubscription(sub) })
                                else SubscriptionCard(sub = sub, onOpen = { openSubscription(sub) })
                            }
                        }
                    }
                }


            }
        }

        QuickExtractToastView(quickToast, onDismiss = { quickToast = null },
            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 90.dp))

        AnimatedVisibility(
            visible = tab == LibraryTab.Files && selectedFiles.isNotEmpty(),
            enter = slideInVertically(initialOffsetY = { it * 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it * 2 }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            val chosenKeys = selectedFiles.map { "file-$it" }
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).navigationBarsPadding(),
            ) {
                FileSelectionActions(
                    count = selectedFiles.size,
                    allPinned = chosenKeys.isNotEmpty() && chosenKeys.all { it in pinnedKeys },
                    allLocked = chosenKeys.isNotEmpty() && chosenKeys.all { it in lockedKeys },
                    onClear = { selectedFiles = emptySet() },
                    onSelectAll = { selectedFiles = visibleFilesForSelection.map { it.id }.toSet() },
                    onMove = { showMoveFiles = true },
                    canMove = true,
                    onTogglePin = { pinFiles(selectedFiles) },
                    onToggleLock = { lockFiles(selectedFiles) },
                    onCopy = {
                        val images = filesStored
                            .filter { it.id in selectedFiles && it.mimeType?.startsWith("image/") == true && "file-${it.id}" !in lockedKeys }
                            .map { vm.file(it.filePath) }
                        val copied = com.recall.app.ui.util.ClipboardImage.copyFiles(context, images)
                        onMessage(
                            when {
                                copied == 1 -> "Image copied"
                                copied > 1 -> "$copied images copied"
                                else -> "Select an unlocked image to copy"
                            },
                        )
                        if (copied > 0) selectedFiles = emptySet()
                    },
                )
            }
        }
        if (!(tab == LibraryTab.Files && selectedFiles.isNotEmpty())) BottomActionArea(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) {
            when(tab) {
                LibraryTab.Files -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton(if (openFolderId == null) "Add file" else "Add to folder", { filePicker.launch(arrayOf("*/*")) }, Modifier.weight(1f), leadingIcon = Icons.Outlined.Add)
                        IconPillButton(Icons.Outlined.DocumentScanner, "Scan doc", { showDocumentScanner = true })
                    }
                }
                LibraryTab.Receipts -> {
                    PrimaryButton(
                        text = "Write Receipt",
                        onClick = {
                            newReceiptUri = null
                            writingReceipt = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = Icons.Outlined.Edit,
                    )
                }
                LibraryTab.Warranties -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton("Write yourself", { openWarrantyForm() }, Modifier.weight(1f), leadingIcon = Icons.Outlined.Edit)
                        IconPillButton(Icons.Outlined.Description, "Import warranty", { showWarrantyImportPicker = true })
                    }
                }
                LibraryTab.Subscriptions -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton("Write yourself", { addSub = true }, Modifier.weight(1f), leadingIcon = Icons.Outlined.Edit)
                        IconPillButton(Icons.Outlined.Description, "Import subscription", { showSubImagePicker = true }, enabled = !scanning && !savingSubscription)
                    }
                }
                LibraryTab.Screenshots -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton("Add Media", { shotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, Modifier.weight(1f), leadingIcon = Icons.Outlined.PermMedia)
                        IconPillButton(Icons.Outlined.ContentPaste, "Paste image", pasteScreenshot)
                    }
                }
            }
        }
    }
    BackHandler(enabled = tab == LibraryTab.Files && (showFileSearch || openFolderId != null)) {
        if (showFileSearch) { showFileSearch = false; fileQuery = "" } else closeFolder()
    }
    BackHandler(enabled = selectedFiles.isNotEmpty()) { selectedFiles = emptySet() }
    LaunchedEffect(tab) {
        if (tab != LibraryTab.Files) selectedFiles = emptySet()
        if(tab==LibraryTab.Screenshots) {
            val prefs=context.getSharedPreferences("recall_screenshots",Context.MODE_PRIVATE)
            if(!prefs.getBoolean("permission_prompted",false) && androidx.core.content.ContextCompat.checkSelfPermission(context,screenshotPermission)!=android.content.pm.PackageManager.PERMISSION_GRANTED) {
                showShotPermissionDialog = true
            }
        }
    }
    if (showShotPermissionDialog) {
        val markPrompted = { context.getSharedPreferences("recall_screenshots",Context.MODE_PRIVATE).edit().putBoolean("permission_prompted",true).apply() }
        AlertDialog(
            onDismissRequest = { markPrompted(); showShotPermissionDialog = false; showShotDeniedDialog = true },
            title = { Text("Allow Screenshot Inbox?") },
            text = { Text("Recall can automatically collect your new screenshots here so you can keep the ones that matter. It needs access to your photos to do this. Screenshots stay here for 24 hours unless you save them.") },
            confirmButton = { TextButton(onClick = { markPrompted(); showShotPermissionDialog = false; screenshotPermissionLauncher.launch(screenshotPermission) }) { Text("Allow access") } },
            dismissButton = { TextButton(onClick = { markPrompted(); showShotPermissionDialog = false; showShotDeniedDialog = true }) { Text("Not now") } },
        )
    }
    if (showShotDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showShotDeniedDialog = false },
            title = { Text("No problem") },
            text = { Text("You can turn on Screenshot Inbox anytime from the Settings page, under Preferences.") },
            confirmButton = { TextButton(onClick = { showShotDeniedDialog = false }) { Text("Got it") } },
        )
    }
    // Deleting the gallery original needs Android's own confirmation, shown by this launcher.
    val deleteOriginalLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        onMessage(if (result.resultCode == android.app.Activity.RESULT_OK) "Deleted from your phone too" else "Kept in your gallery")
    }
    deletingKnowledge?.let { item ->
        val original = remember(item.id) {
            if (item.type == com.recall.app.data.local.KnowledgeType.SCREENSHOT.name) com.recall.app.screenshots.ScreenshotSources.existingOriginal(context, item.id) else null
        }
        var alsoDeleteFromPhone by remember(item.id) { mutableStateOf(false) }
        AlertDialog(onDismissRequest={deletingKnowledge=null},title={Text("Move to Bin?")},
            text={
                Column {
                    Text("This item and its saved attachment will be kept in the Bin for 30 days.")
                    if (original != null) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .clickable { alsoDeleteFromPhone = !alsoDeleteFromPhone },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = alsoDeleteFromPhone, onCheckedChange = { alsoDeleteFromPhone = it })
                            Text("Also delete from phone", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (alsoDeleteFromPhone) Text(
                            "Android will ask you to confirm. The original in your gallery can't be restored from Recall's Bin.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            },
            confirmButton={TextButton(onClick={
                deletingKnowledge=null
                vm.deleteKnowledge(item.id)
                if (alsoDeleteFromPhone && original != null) {
                    runCatching {
                        val request = android.provider.MediaStore.createDeleteRequest(context.contentResolver, listOf(original))
                        deleteOriginalLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(request.intentSender).build())
                        com.recall.app.screenshots.ScreenshotSources.forget(context, item.id)
                    }.onFailure { onMessage("Couldn't delete the original from your phone") }
                }
            }) { Text(if (alsoDeleteFromPhone) "Move to Bin & delete" else "Move to Bin",color=MaterialTheme.colorScheme.error) }},
            dismissButton={TextButton(onClick={deletingKnowledge=null}) { Text("Cancel") }})
    }
    if(confirmClearScreenshots) AlertDialog(
        onDismissRequest={if(!clearingScreenshots) { confirmClearScreenshots=false; clearTemporaryScreenshotsOnly=false }},
        title={Text("Move screenshots to Bin?")},
        text={Text("Move ${screenshotsToClear.size} ${if(clearTemporaryScreenshotsOnly) "temporary " else ""}screenshot${if(screenshotsToClear.size==1) "" else "s"} to the Bin? They can be restored for 30 days.${if(screenshotsToClear.size < shots.size) " Locked or saved screenshots will be kept." else " Other Library sections won't be affected."}")},
        confirmButton={TextButton(enabled=!clearingScreenshots,onClick={
            if(!clearingScreenshots) {
                clearingScreenshots=true
                vm.deleteKnowledgeOfType(screenshotsToClear.map { it.id }.toSet(),com.recall.app.data.local.KnowledgeType.SCREENSHOT) { ok, removed ->
                    clearingScreenshots=false
                    confirmClearScreenshots=false
                    clearTemporaryScreenshotsOnly=false
                    if(ok) onMessage("$removed Screen Snap item${if(removed==1) "" else "s"} moved to Bin")
                    else onMessage("Couldn't clear Screen Snap. Please try again.")
                }
            }
        }) { Text(if(clearingScreenshots) "Clearing…" else if(clearTemporaryScreenshotsOnly) "Clear old screenshots" else "Clear all",color=MaterialTheme.colorScheme.error) }},
        dismissButton={TextButton(enabled=!clearingScreenshots,onClick={confirmClearScreenshots=false;clearTemporaryScreenshotsOnly=false}) { Text("Cancel") }},
    )
    sourceText?.let { (title,text) -> AlertDialog(onDismissRequest={sourceText=null},title={Text("Sources · $title")},
        text={Text(text,Modifier.heightIn(max=360.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()))},
        confirmButton={TextButton(onClick={sourceText=null}) { Text("Close") }}) }

    subscriptionDetail?.let { sub ->
        val source = sub.filePath?.takeIf { it.isNotBlank() }?.let(vm::knowledgeFile)?.takeIf { it.isFile && it.length() > 0L }
        SubscriptionDetailDialog(
            sub = sub,
            onEdit = { subscriptionDetail = null; editingSub = sub },
            onClose = { subscriptionDetail = null },
            onShare = { shareSubscription(sub) },
            onDelete = { subscriptionDetail = null; deletingKnowledge = sub },
            // A source that is not an image (e.g. a PDF) still opens from here; no source means no Sources button.
            onSources = source?.let { f -> { subscriptionDetail = null; filePreview = Triple(f, sub.title, sub.mimeType) } },
        )
    }
    subscriptionImage?.let { sub ->
        val source = sub.filePath?.let(vm::knowledgeFile)
        if (source?.isFile == true && previewAllowed(source)) {
            SubscriptionSourcePopup(
                title = sub.title, image = source,
                onShare = { shareSubscription(sub) },
                onEdit = { subscriptionImage = null; editingSub = sub },
                onDelete = { subscriptionImage = null; deletingKnowledge = sub },
                onClose = { subscriptionImage = null },
            )
        } else subscriptionImage = null
    }
    editingSub?.let { sub ->
        SubscriptionReviewDialog(
            candidate = run {
                val subMeta = com.recall.app.ui.components.SubscriptionMeta.parse(sub.note)
                com.recall.app.data.SubscriptionCandidate(
                    sub.title, sub.note.orEmpty(), sub.amount, sub.renewsAt, sub.expiresAt,
                    isFreeTrial = subMeta.isFreeTrial,
                )
            },
            busy = false, error = null,
            onSave = { vm.updateSubscription(sub.id, it); editingSub = null },
            onDismiss = { editingSub = null },
            title = "Edit subscription", confirmLabel = "Save changes",
        )
    }
    if (importSubscriptionEmail) {
        var emailText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importSubscriptionEmail = false },
            title = { Text("Import from email") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Copy the subscription or renewal email from your mail app and paste it here. Recall analyzes the text on-device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = emailText,
                        onValueChange = { emailText = it },
                        label = { Text("Email content") },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (emailText.isNotBlank()) {
                        vm.scanSubscriptionEmail(emailText)
                        importSubscriptionEmail = false
                    }
                }) { Text("Analyze") }
            },
            dismissButton = { TextButton(onClick = { importSubscriptionEmail = false }) { Text("Cancel") } },
        )
    }

    if (writingReceipt || newReceiptUri != null || editingReceipt != null) {
        val attachedUri = newReceiptUri
        val editing = editingReceipt
        AddReceiptDialog(
            imageUri = attachedUri,
            editingReceipt = editing,
            onSave = { title, amount, note ->
                writingReceipt = false
                newReceiptUri = null
                editingReceipt = null
                if (editing != null) vm.updateReceipt(editing.id, title, amount, note)
                else if (attachedUri != null) vm.saveReceipt(attachedUri, title, amount, note)
                else vm.saveTextReceipt(title, amount, note)
            },
            onSaveStructured = { title, amount, note, extractedText, returnUntilMillis ->
                writingReceipt = false
                newReceiptUri = null
                editingReceipt = null
                if (editing != null) vm.updateReceipt(editing.id, title, amount, note, returnUntilMillis)
                else if (attachedUri != null) vm.saveReceipt(attachedUri, title, amount, note, extractedText, returnUntilMillis)
                else vm.saveTextReceipt(title, amount, note, returnUntilMillis)
            },
            onCancel = {
                writingReceipt = false
                newReceiptUri = null
                editingReceipt = null
            },
            detect = { vm.detectReceipt(it) },
            onPickGallery = { receiptPicker.launch("image/*") },
            onPickFile = { receiptDocumentPicker.launch(arrayOf("image/*", "application/pdf", "*/*")) },
            onClickImage = { scanReceipt() },
            onRemoveImage = if (attachedUri != null) ({ newReceiptUri = null }) else null,
        )
    }
    receiptDetail?.let { r ->
        val latest = receiptsStored.firstOrNull { it.id == r.id } ?: r
        val receiptFile = latest.filePath?.let(vm::knowledgeFile)
        val isImg = receiptFile?.let {
            com.recall.app.ui.components.recallFilePreviewKind(latest.mimeType, it.name) == com.recall.app.ui.components.RecallFilePreviewKind.IMAGE
        } == true
        val rKey = "knowledge-${latest.id}"
        ReceiptDetailDialog(
            receipt = latest,
            file = receiptFile,
            isImage = isImg,
            onOpenAttachment = {
                receiptDetail = null
                openReceiptAttachment(latest, receiptFile)
            },
            onEdit = {
                receiptDetail = null
                editingReceipt = latest
            },
            onSplit = {
                receiptDetail = null
                splitReceipt = latest
            },
            onShare = {
                receiptDetail = null
                val cleanNote = com.recall.app.data.ReceiptMeta.cleanUserNote(latest.note)
                com.recall.app.ui.util.RecallShare.report(
                    if (receiptFile != null) com.recall.app.ui.util.RecallShare.file(context, receiptFile, latest.title, latest.mimeType, setOf(rKey, "category-Receipts"))
                    else com.recall.app.ui.util.RecallShare.text(context, listOfNotNull(latest.title, cleanNote.ifBlank { null }).joinToString("\n\n"), setOf(rKey, "category-Receipts")),
                    onMessage,
                )
            },
            onCopy = { text ->
                val clip = android.content.ClipData.newPlainText("Receipt", text).apply {
                    description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                }
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(clip)
                onMessage("Copied")
            },
            onDelete = {
                receiptDetail = null
                deletingKnowledge = latest
            },
            onDismiss = { receiptDetail = null },
        )
    }
    textReceipt?.let { r ->
        ReceiptTextDialog(
            title = r.title, amount = r.amount, note = r.note,
            onSplit = { textReceipt = null; splitReceipt = r },
            onCopy = { text ->
                val clip = android.content.ClipData.newPlainText("Receipt", text).apply {
                    description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                }
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(clip)
                onMessage("Copied")
            },
            onDismiss = { textReceipt = null },
        )
    }
    splitReceipt?.let { r ->
        val rKey = "knowledge-${r.id}"
        val currency = com.recall.app.data.ReceiptMeta.parseCurrency(r.note)
        SplitBillDialog(
            title = r.title, savedAmount = r.amount,
            currency = currency,
            onSaveAmount = { total, chosenCurrency ->
                val updatedNote = com.recall.app.data.ReceiptMeta.withCurrency(r.note, chosenCurrency)
                vm.setReceiptAmount(r.id, total, updatedNote)
            },
            onShare = { text ->
                splitReceipt = null
                com.recall.app.ui.util.RecallShare.report(com.recall.app.ui.util.RecallShare.text(context, text, setOf(rKey, "category-Receipts")), onMessage)
            },
            onDismiss = { splitReceipt = null },
        )
    }
    amountReceipt?.let { r ->
        val currency = com.recall.app.data.ReceiptMeta.parseCurrency(r.note)
        ReceiptAmountDialog(
            title = r.title, current = r.amount,
            initialCurrency = currency,
            onSave = { amount, chosenCurrency ->
                val updatedNote = com.recall.app.data.ReceiptMeta.withCurrency(r.note, chosenCurrency)
                vm.setReceiptAmount(r.id, amount, updatedNote)
                amountReceipt = null
            },
            onDismiss = { amountReceipt = null },
        )
    }
    snapResultId?.let { id ->
        val shot = shots.firstOrNull { it.id == id }
        val shotFile = shot?.filePath?.let(vm::knowledgeFile)?.takeIf { it.isFile && previewAllowed(it) }
        if (shot != null && "knowledge-${shot.id}" !in lockedKeys) {
            val busy = id in extractingIds
            val failedNow = id in extractionFailedIds
            // Opening a screenshot that hasn't been read yet starts the extraction right away.
            androidx.compose.runtime.LaunchedEffect(id, shot.extractedText == null) {
                if (shot.extractedText == null && !busy && !failedNow) vm.extractScreenshotText(id)
            }
            SnapTextResultScreen(
                title = shot.title, image = shotFile, text = shot.extractedText, loading = busy, failed = failedNow,
                saved = shot.expiresAt == null,
                onExtract = { vm.extractScreenshotText(id) },
                onSave = { vm.saveScreenshot(id) },
                onShare = shotFile?.let { f -> { com.recall.app.ui.util.RecallShare.file(context, f, shot.title, shot.mimeType, setOf("knowledge-${shot.id}", "category-Screenshots")) } },
                onZoomImage = { shotFile?.let { imagePreview = it to shot.title } },
                onDismiss = { snapResultId = null },
                onMessage = onMessage,
            )
        }
    }
    imagePreview?.takeIf { previewAllowed(it.first) }?.let { (file, title) ->
        ImagePreviewDialog(model = file, title = title, onDismiss = { imagePreview = null })
    }

    filePreview?.takeIf { previewAllowed(it.first) }?.let { (file, title, mime) ->
        FilePreviewDialog(
            file = file,
            title = title,
            mimeType = mime,
            onDismiss = {
                filePreview = null
                viewingLockedKey = null
                if (openFolderId != viewingLockedFolderId) viewingLockedFolderId = null
            },
            onOpenExternally = { if (previewAllowed(file)) openDropFile(context, file, title, mime) },
            onShare = {
                val keys = storedFileRow(file)?.let(::fileProtectionKeys).orEmpty()
                if (previewAllowed(file)) com.recall.app.ui.util.RecallShare.report(com.recall.app.ui.util.RecallShare.file(context, file, title, mime, keys), onMessage)
            },
        )
    }

    detectedSubscription?.let { candidate ->
        SubscriptionReviewDialog(candidate, savingSubscription, scanError, vm::acceptDetectedSubscription, vm::dismissDetectedSubscription)
    }

    if (addWarranty) {
        AddWarrantyScreen(
            prefill = warrantyPrefill, initialAttachments = warrantyAttachments,
            onSave = { draft, files -> addWarranty = false; vm.saveWarranty(draft, files) },
            onDismiss = { addWarranty = false },
        )
    }
    if (importWarrantyEmail) {
        var emailText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importWarrantyEmail = false },
            title = { Text("Import from email") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Copy the order or warranty email from your mail app and paste it here. Recall reads it on-device and fills in what it finds; you can fix anything before saving.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = emailText, onValueChange = { emailText = it }, label = { Text("Email content") }, minLines = 6, maxLines = 12, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = { if (emailText.isNotBlank()) { importWarrantyEmail = false; openWarrantyForm(prefill = com.recall.app.data.WarrantyMeta.parseEmail(emailText)) } }, enabled = emailText.isNotBlank()) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { importWarrantyEmail = false }) { Text("Cancel") } },
        )
    }
    warrantyDetail?.let { w ->
        WarrantyDetailDialog(
            w = w,
            onOpenAttachment = { path ->
                val file = vm.knowledgeFile(path)
                val ext = path.substringAfterLast('.', "").lowercase()
                val mime = if (path == w.filePath) w.mimeType else when (ext) {
                    "pdf" -> "application/pdf"
                    "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp" -> "image/*"
                    else -> null
                }
                if (!file.isFile) onMessage("This file is no longer available")
                else if (mime?.startsWith("image/") == true) imagePreview = file to w.title
                else filePreview = Triple(file, w.title, mime)
            },
            onEdit = { warrantyDetail = null; editingWarranty = w },
            onDelete = { warrantyDetail = null; deletingKnowledge = w },
            onClose = { warrantyDetail = null },
            onShare = { shareWarranty(w) },
        )
    }
    editingWarranty?.let { w ->
        val info = remember(w.id, w.note) { com.recall.app.data.WarrantyMeta.parse(w.note) }
        AddWarrantyScreen(
            prefill = com.recall.app.data.WarrantyMeta.Prefill(
                name = w.title, brand = info.brand.orEmpty(), store = info.store.orEmpty(), purchaseDate = info.purchaseDate,
                price = w.amount, months = info.months, serial = info.serial.orEmpty(), support = info.support.orEmpty(),
                currency = info.currency ?: com.recall.app.data.WarrantyMeta.parseCurrency(w.note),
            ),
            initialAttachments = emptyList(),
            onSave = { draft, files -> editingWarranty = null; vm.updateWarranty(w.id, draft, files) },
            onDismiss = { editingWarranty = null },
            title = "Edit warranty", saveLabel = "Save changes",
            editing = true, initialRemindDays = info.remindDays,
            savedFiles = listOfNotNull(w.filePath).size + info.extraFiles.size,
        )
    }

    if (addSub) {
        SubscriptionReviewDialog(
            candidate = com.recall.app.data.SubscriptionCandidate("", ""), busy = false, error = null,
            onSave = { vm.addSubscription(it); addSub = false },
            onDismiss = { addSub = false },
            title = "Add subscription", confirmLabel = "Save",
        )
    }

    if (showCreateFolder) AlertDialog(
        onDismissRequest = { showCreateFolder = false },
        title = { Text("Create folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a name for this folder.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RecallTextField(newFolderName, { if (it.length <= 60) newFolderName = it }, "Folder name", "Travel documents", singleLine = true)
            }
        },
        confirmButton = { TextButton(enabled = newFolderName.isNotBlank(), onClick = {
            vm.createFolder(newFolderName) { created -> if (created) { showCreateFolder = false; newFolderName = "" } }
        }) { Text("Create") } },
        dismissButton = { TextButton(onClick = { showCreateFolder = false }) { Text("Cancel") } },
    )

    renamingFolder?.let { folder -> AlertDialog(
        onDismissRequest = { renamingFolder = null },
        title = { Text("Rename folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RecallTextField(renameFolderName, { if (it.length <= 60) renameFolderName = it }, "Folder name", "Travel documents", singleLine = true)
            }
        },
        confirmButton = { TextButton(enabled = renameFolderName.isNotBlank(), onClick = {
            vm.renameFolder(folder.id, renameFolderName) { done -> if (done) renamingFolder = null }
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { renamingFolder = null }) { Text("Cancel") } },
    ) }

    if (showMoveFiles) {
        val destinations = buildList<Pair<Long?, String>> {
            add(null to "All files")
            foldersStored.orEmpty().filterNot { it.name == com.recall.app.data.SharedVaultRepository.INTERNAL_FOLDER_NAME }
                .sortedBy { it.name.lowercase() }
                .forEach { add(it.id to it.name) }
        }
        AlertDialog(
            onDismissRequest = { showMoveFiles = false },
            title = { Text("Move ${selectedFiles.size} file${if (selectedFiles.size == 1) "" else "s"}") },
            text = {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    destinations.forEach { (destinationId, destinationName) ->
                        TextButton(
                            onClick = {
                                showMoveFiles = false
                                val moveSelectedFiles: () -> Unit = {
                                    val movingOutOfLockedFolder = openFolderId?.let { sourceId ->
                                        com.recall.app.data.local.fileFolderKey(sourceId) in lockedKeys && destinationId != sourceId
                                    } == true
                                    // Moving out of a protected folder must not silently remove its protection.
                                    if (movingOutOfLockedFolder) {
                                        selectedFiles.forEach { id ->
                                            val key = "file-$id"
                                            if (key !in lockedKeys) vm.toggleLock(key)
                                        }
                                    }
                                    vm.moveFiles(selectedFiles, destinationId) { moved -> if (moved > 0) selectedFiles = emptySet() }
                                }
                                val destinationKey = destinationId?.let { com.recall.app.data.local.fileFolderKey(it) }
                                if (destinationKey != null && destinationKey in lockedKeys && viewingLockedFolderId != destinationId) {
                                    unlock(destinationKey, release = false, then = moveSelectedFiles)
                                } else moveSelectedFiles()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(destinationName, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMoveFiles = false }) { Text("Cancel") } },
        )
    }

    deletingFolder?.let { folder ->
        val count = allFilesStored.count { it.folderId == folder.id }
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            title = { Text("Delete folder?") },
            text = { Text("This folder has $count file${if (count == 1) "" else "s"}. The folder and its files will be moved to the Bin together. Restoring the folder restores the files too.") },
            confirmButton = { TextButton(onClick = {
                vm.deleteFolder(folder.id) { deletingFolder = null }
            }) { Text("Move to Bin", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingFolder = null }) { Text("Cancel") } },
        )
    }

    fileImportDialog?.let { uri ->
        var title by remember(uri) { mutableStateOf("") }
        var description by remember(uri) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { fileImportDialog = null },
            title = { Text("File details") },
            text = { Column(Modifier.heightIn(max = 480.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectedFilePreview(uri)
                RecallTextField(title, { title = it }, "Title (optional)", "College Resume", singleLine = true)
                RecallTextField(description, { description = it }, "Description (optional)", "Latest version sent to HR", minLines = 2)
            } },
            confirmButton = { TextButton(onClick = {
                vm.importFile(uri, title.trim().takeIf { it.isNotEmpty() }, description.trim().takeIf { it.isNotEmpty() }, openFolderId)
                fileImportDialog = null
            }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { fileImportDialog = null }) { Text("Cancel") } },
        )
    }

    if (showReceiptImagePicker) {
        LibraryActionSheet(
            title = "Add receipt or invoice",
            options = listOf(
                Triple(Icons.Outlined.PhotoCamera, "Take receipt photo") { scanReceipt() },
                Triple(Icons.Outlined.PhotoLibrary, "Choose from gallery") { receiptPicker.launch("image/*") },
                Triple(Icons.Outlined.FolderOpen, "Choose from Files") { receiptDocumentPicker.launch(arrayOf("*/*")) },
                Triple(Icons.Outlined.ContentPaste, "Paste image") { pasteReceipt() },
            ),
            onDismiss = { showReceiptImagePicker = false }
        )
    }

    if (showSubImagePicker) {
        LibraryActionSheet(
            title = "Import subscription",
            options = listOf(
                Triple(Icons.Outlined.PhotoLibrary, "Choose from gallery") { subscriptionScanPicker.launch("image/*") },
                Triple(Icons.Outlined.ContentPaste, "Paste image") { pasteSubscription() },
                Triple(Icons.Outlined.Email, "Paste email") { importSubscriptionEmail = true },
            ),
            onDismiss = { showSubImagePicker = false }
        )
    }

    if (showWarrantyImportPicker) {
        LibraryActionSheet(
            title = "Import warranty",
            options = listOf(
                Triple(Icons.Outlined.Description, "Add image or PDF") { warrantyPicker.launch(arrayOf("image/*", "application/pdf")) },
                Triple(Icons.Outlined.ContentPaste, "Paste image") { pasteWarranty() },
                Triple(Icons.Outlined.Email, "Paste email") { importWarrantyEmail = true },
            ),
            onDismiss = { showWarrantyImportPicker = false }
        )
    }

    if (showDocumentScanner) {
        val app = context.applicationContext as com.recall.app.RecallApplication
        com.recall.app.ui.components.DocumentScannerDialog(
            fileRepository = app.fileRepository,
            folderId = openFolderId,
            onDismiss = { showDocumentScanner = false },
            onDocumentSaved = { title ->
                onMessage("Document saved: $title")
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryActionSheet(
    title: String,
    options: List<Triple<ImageVector, String, () -> Unit>>,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = colors.surface,
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = colors.onSurface)
            Column(
                modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                options.forEach { (icon, label, action) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onDismiss(); action() }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                    }
                }
            }
        }
    }
}


