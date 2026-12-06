package com.recall.app.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.recall.app.ui.components.PostageStampCaptureCard
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.data.ProtectedSessionManager
import com.recall.app.ui.navigation.LocalRootPageActive
import coil.compose.AsyncImage
import com.recall.app.RecallApplication
import com.recall.app.data.CustomLibraryRepository
import com.recall.app.data.DropExpiry
import com.recall.app.data.LibraryCardStateRepository
import com.recall.app.data.SharedVaultRepository
import com.recall.app.data.SubscriptionCandidate
import com.recall.app.data.TemporaryClickPreferences
import com.recall.app.data.WarrantyMeta
import com.recall.app.data.customCardKey
import com.recall.app.data.local.FileFolderEntity
import com.recall.app.data.local.FileItemEntity
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.ui.components.DocumentScannerDialog
import com.recall.app.ui.components.FilePreviewDialog
import com.recall.app.ui.components.ImagePreviewDialog
import com.recall.app.ui.components.RecallDropdownMenu
import com.recall.app.ui.components.RecallMenuItem
import com.recall.app.ui.components.RecallSearchBar
import com.recall.app.ui.components.SnapTextResultScreen
import com.recall.app.ui.components.SubscriptionDetailDialog
import com.recall.app.ui.components.SubscriptionFoldedCard
import com.recall.app.ui.components.SubscriptionMeta
import com.recall.app.ui.components.SubscriptionReviewDialog
import com.recall.app.ui.components.VideoFileThumb
import com.recall.app.ui.components.WarrantyDetailDialog
import com.recall.app.ui.components.WarrantyFoldedCard
import com.recall.app.ui.components.rememberMlKitDocumentScanner
import com.recall.app.ui.util.OpenResult
import com.recall.app.ui.util.RecallShare
import com.recall.app.ui.util.SecureFlagEffect
import com.recall.app.ui.util.openDropFile
import com.recall.app.ui.util.rememberUiTime
import com.recall.app.ui.util.shareTemporaryImage
import com.recall.app.widget.TemporaryClickCaptureActivity
import kotlinx.coroutines.launch
import java.io.File

/** Material 3 Expressive single-page hub header used across Documents, Passwords, Your Cards, Captures, and Commitments. */
@Composable
private fun ExpressiveHubHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = cs.surfaceContainerHigh,
            modifier = Modifier.size(42.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = cs.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                ),
                color = cs.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

/** Material 3 Expressive collapsible section header with tonal count pill. */
@Composable
private fun ExpressiveSectionHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = cs.onBackground,
        )
        Surface(
            shape = CircleShape,
            color = cs.secondaryContainer,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = cs.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        trailing()
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = if (expanded) "Collapse $title" else "Expand $title",
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Floating Material You Expressive full-pill action button with crisp contrast and zero truncation. */
@Composable
private fun ExpressiveHubActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    tonalTertiary: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val container = when {
        emphasized -> cs.primary
        tonalTertiary -> cs.tertiaryContainer
        else -> cs.secondaryContainer
    }
    val content = when {
        emphasized -> cs.onPrimary
        tonalTertiary -> cs.onTertiaryContainer
        else -> cs.onSecondaryContainer
    }
    val borderColor = when {
        emphasized -> cs.primary.copy(alpha = 0.45f)
        tonalTertiary -> cs.tertiary.copy(alpha = 0.35f)
        else -> cs.secondary.copy(alpha = 0.32f)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = container,
        contentColor = content,
        shadowElevation = 6.dp,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.height(50.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp,
                ),
                color = content,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Helper to run Keyguard biometric/PIN confirmation consistently across hub screens. */
@Composable
private fun rememberDeviceAuthenticator(
    onMessage: (String) -> Unit,
): (title: String, requireDeviceLock: Boolean, rejected: () -> Unit, granted: () -> Unit) -> Unit {
    val context = LocalContext.current
    var afterGrant by remember { mutableStateOf<(() -> Unit)?>(null) }
    var afterReject by remember { mutableStateOf<(() -> Unit)?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val grant = afterGrant
        val reject = afterReject
        afterGrant = null
        afterReject = null
        if (result.resultCode == Activity.RESULT_OK) grant?.invoke() else reject?.invoke()
    }

    return remember(context, launcher, onMessage) {
        { title, requireDeviceLock, rejected, granted ->
            val manager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            @Suppress("DEPRECATION")
            val intent = manager.createConfirmDeviceCredentialIntent(
                title,
                "Confirm your device lock to continue",
            )
            if (intent == null) {
                if (requireDeviceLock) {
                    onMessage("Set a device screen lock to protect this collection.")
                    rejected()
                } else {
                    granted()
                }
            } else {
                afterGrant = granted
                afterReject = rejected
                try {
                    launcher.launch(intent)
                } catch (_: Exception) {
                    afterGrant = null
                    afterReject = null
                    onMessage("Device authentication couldn't start. Please try again.")
                    rejected()
                }
            }
        }
    }
}

/**
 * Unified Documents Screen — Replaces legacy Vault with zero data loss.
 * All existing Vault folders, files, scanned documents, and migrated Shared Vault items live here
 * in a clean Material 3 Expressive interface with Upload, Scan Doc, and Folder creation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DocumentsHubScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    onUndoMessage: ((String, () -> Unit, () -> Unit) -> Unit)? = null,
    initialAction: String = "",
    vm: LibraryBrowserViewModel = viewModel(),
    libVm: LibraryViewModel = viewModel(),
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedUndo = onUndoMessage
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val app = context.applicationContext as RecallApplication
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val lockedKeys by vm.lockedKeys.collectAsState()
    val pinnedFolderOrder by app.libraryCardStateRepository.pinnedFolderOrder.collectAsState()
    val authenticate = rememberDeviceAuthenticator(onMessage)

    val allStoredFiles by libVm.files.collectAsState()
    val allFolders by libVm.folders.collectAsState()
    val libMessage by libVm.message.collectAsState()

    LaunchedEffect(libMessage) {
        libMessage?.let {
            onMessage(it)
            libVm.message.value = null
        }
    }
    LaunchedEffect(app.sharedVaultRepository) {
        app.sharedVaultRepository.migrateStagedItemsToDocuments()
    }

    var pendingAction by rememberSaveable(initialAction) { mutableStateOf(initialAction) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var openFolderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var foldersExpanded by rememberSaveable { mutableStateOf(true) }
    var filesExpanded by rememberSaveable { mutableStateOf(true) }
    var showDocumentScanner by rememberSaveable { mutableStateOf(false) }

    var showCreateFolder by rememberSaveable { mutableStateOf(false) }
    var newFolderName by rememberSaveable { mutableStateOf("") }

    var previewFile by remember { mutableStateOf<Triple<File, String, String?>?>(null) }
    var previewImage by remember { mutableStateOf<Pair<File, String>?>(null) }
    var deletingFile by remember { mutableStateOf<FileItemEntity?>(null) }
    var deletingFolder by remember { mutableStateOf<FileFolderEntity?>(null) }
    var folderOptionsTarget by remember { mutableStateOf<FileFolderEntity?>(null) }

    val sessionManager = app.protectedSessionManager
    val unlockedSessions by sessionManager.unlockedKeys.collectAsState()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val documentsLocked = LibraryCardStateRepository.DOCUMENTS_KEY in lockedKeys ||
        LibraryCardStateRepository.VAULT_KEY in lockedKeys ||
        "category-Files" in lockedKeys ||
        SharedVaultRepository.CARD_KEY in lockedKeys
    val unlocked = !documentsLocked || LibraryCardStateRepository.DOCUMENTS_KEY in unlockedSessions
    var promptLaunched by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val safeBack: () -> Unit = {
        isExiting = true
        onBack()
    }

    fun requestDocumentsUnlock() {
        sessionManager.beginAuthPrompt()
        authenticate(
            "Unlock Documents",
            true,
            { sessionManager.endAuthPrompt() },
        ) {
            sessionManager.endAuthPrompt()
            sessionManager.markUnlocked(LibraryCardStateRepository.DOCUMENTS_KEY)
        }
    }

    LaunchedEffect(documentsLocked, unlocked, lifecycleState, isExiting) {
        if (ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = documentsLocked,
                unlocked = unlocked,
                isScreenActive = true,
                isLifecycleResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED),
                hasPrompted = promptLaunched,
                isExiting = isExiting,
            )
        ) {
            promptLaunched = true
            requestDocumentsUnlock()
        }
    }
    SecureFlagEffect(documentsLocked)

    BackHandler(enabled = openFolderId != null) { openFolderId = null }

    val launchDocumentScan = rememberMlKitDocumentScanner(
        fileRepository = app.fileRepository,
        folderId = openFolderId,
        onFallbackToInApp = { showDocumentScanner = true },
        onSaved = { title -> onMessage("Saved \"$title\" to Documents") },
        onMessage = onMessage,
    )

    val uploadPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                var added = 0
                uris.forEach { uri ->
                    val name = queryDocumentFileName(context, uri)
                    if (runCatching { app.fileRepository.import(uri, title = name, folderId = openFolderId) }.isSuccess) added++
                }
                if (added > 0) {
                    onMessage(if (added == 1) "Uploaded 1 file to Documents" else "Uploaded $added files to Documents")
                } else {
                    onMessage("Couldn't upload selected files")
                }
            }
        }
    }

    LaunchedEffect(pendingAction) {
        when {
            pendingAction.equals("scan-document", ignoreCase = true) ||
                pendingAction.equals("scan-doc", ignoreCase = true) ||
                pendingAction.equals("scan", ignoreCase = true) -> {
                pendingAction = ""
                launchDocumentScan()
            }
            pendingAction.equals("import", ignoreCase = true) -> {
                pendingAction = ""
                sessionManager.markTransientSystemFlow()
                uploadPicker.launch(arrayOf("*/*"))
            }
            pendingAction.startsWith("folder-", ignoreCase = true) -> {
                val targetId = pendingAction.removePrefix("folder-").toLongOrNull()
                pendingAction = ""
                if (targetId != null) {
                    if ("folder-$targetId" in lockedKeys) {
                        sessionManager.beginAuthPrompt()
                        authenticate("Unlock folder", true, { sessionManager.endAuthPrompt() }) {
                            sessionManager.endAuthPrompt()
                            openFolderId = targetId
                        }
                    } else {
                        openFolderId = targetId
                    }
                }
            }
        }
    }

    if (documentsLocked && !unlocked) {
        PasswordLockScreen(
            title = "Documents",
            onUnlock = ::requestDocumentsUnlock,
            onBack = safeBack,
        )
        return
    }

    val pinnedRank = remember(pinnedFolderOrder) {
        pinnedFolderOrder.withIndex().associate { it.value to it.index }
    }
    val visibleFolders = remember(allFolders, pinnedRank) {
        allFolders.orEmpty()
            .filterNot { it.name == SharedVaultRepository.INTERNAL_FOLDER_NAME }
            .sortedWith(
                compareBy<FileFolderEntity> { pinnedRank["folder-${it.id}"] ?: Int.MAX_VALUE }
                    .thenBy { it.name.lowercase() },
            )
    }
    val openFolder = remember(visibleFolders, openFolderId) {
        visibleFolders.firstOrNull { it.id == openFolderId }
    }
    val q = searchQuery.trim().lowercase()

    val filteredFolders = remember(visibleFolders, openFolderId, q) {
        if (openFolderId != null) emptyList()
        else if (q.isEmpty()) visibleFolders
        else visibleFolders.filter { it.name.lowercase().contains(q) }
    }

    val filteredFiles = remember(allStoredFiles, openFolderId, q, lockedKeys) {
        val scoped = when {
            openFolderId != null -> allStoredFiles.filter { it.folderId == openFolderId }
            q.isNotEmpty() -> allStoredFiles.filter { file ->
                val fid = file.folderId
                fid == null || "folder-$fid" !in lockedKeys
            }
            else -> allStoredFiles.filter { it.folderId == null }
        }
        val matching = if (q.isEmpty()) scoped else scoped.filter {
            it.title.orEmpty().lowercase().contains(q) ||
                it.displayName.lowercase().contains(q) ||
                it.description.orEmpty().lowercase().contains(q)
        }
        matching.sortedByDescending { it.createdAt }
    }

    fun openFolderSafely(folder: FileFolderEntity) {
        val key = "folder-${folder.id}"
        if (key in lockedKeys) {
            authenticate("Unlock ${folder.name}", true, {}) { openFolderId = folder.id }
        } else {
            openFolderId = folder.id
        }
    }

    fun openFilePreview(item: FileItemEntity) {
        val f = libVm.file(item.filePath)
        if (!f.isFile) {
            onMessage("This file is no longer available")
            return
        }
        val title = item.title.orEmpty().ifBlank { item.displayName }
        if (item.mimeType?.startsWith("image/") == true) {
            previewImage = f to title
        } else {
            previewFile = Triple(f, title, item.mimeType)
        }
    }

    if (showDocumentScanner) {
        DocumentScannerDialog(
            fileRepository = app.fileRepository,
            folderId = openFolderId,
            onDismiss = { showDocumentScanner = false },
            onDocumentSaved = { title ->
                showDocumentScanner = false
                onMessage("Saved \"$title\" to Documents")
            },
        )
    }

    if (showCreateFolder) {
        AlertDialog(
            onDismissRequest = { showCreateFolder = false },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            title = { Text("New folder", color = cs.onSurface, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { if (it.length <= 60) newFolderName = it },
                    label = { Text("Folder name") },
                    placeholder = { Text("e.g. Travel documents") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newFolderName.isNotBlank(),
                    onClick = {
                        libVm.createFolder(newFolderName.trim()) { created ->
                            if (created) {
                                newFolderName = ""
                                showCreateFolder = false
                            }
                        }
                    },
                ) {
                    Text("Create", color = cs.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolder = false }) {
                    Text("Cancel", color = cs.onSurfaceVariant)
                }
            },
        )
    }

    folderOptionsTarget?.let { folder ->
        val folderKey = "folder-${folder.id}"
        val isPinned = folderKey in pinnedFolderOrder
        val isLocked = folderKey in lockedKeys
        ModalBottomSheet(
            onDismissRequest = { folderOptionsTarget = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = cs.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                DocumentFolderSheetOption(
                    icon = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    label = if (isPinned) "Unpin folder" else "Pin to top",
                    destructive = false,
                    onClick = {
                        folderOptionsTarget = null
                        val pinnedNow = app.libraryCardStateRepository.togglePinFolder(folderKey)
                        onMessage(if (pinnedNow) "Pinned \"${folder.name}\" to top" else "Unpinned \"${folder.name}\"")
                    },
                )
                DocumentFolderSheetOption(
                    icon = if (isLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    label = if (isLocked) "Unlock folder" else "Lock folder",
                    destructive = false,
                    onClick = {
                        folderOptionsTarget = null
                        if (isLocked) {
                            authenticate("Unlock ${folder.name}", true, {}) {
                                vm.toggleLock(folderKey)
                                onMessage("Unlocked \"${folder.name}\"")
                            }
                        } else {
                            vm.toggleLock(folderKey)
                            onMessage("Locked \"${folder.name}\"")
                        }
                    },
                )
                DocumentFolderSheetOption(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Delete folder",
                    destructive = true,
                    onClick = {
                        folderOptionsTarget = null
                        if (isLocked) {
                            authenticate("Unlock ${folder.name}", true, {}) { deletingFolder = folder }
                        } else {
                            deletingFolder = folder
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    deletingFile?.let { fileItem ->
        AlertDialog(
            onDismissRequest = { deletingFile = null },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Move to Bin?", color = cs.onSurface, fontWeight = FontWeight.Bold) },
            text = { Text("\"${fileItem.title.orEmpty().ifBlank { fileItem.displayName }}\" will be kept in Bin for 30 days.", color = cs.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    deletingFile = null
                    libVm.deleteFile(fileItem.id)
                }) { Text("Move to Bin", color = cs.error, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { deletingFile = null }) { Text("Cancel", color = cs.onSurfaceVariant) }
            },
        )
    }

    deletingFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Delete folder?", color = cs.onSurface, fontWeight = FontWeight.Bold) },
            text = { Text("Move folder \"${folder.name}\" to Bin? It can be restored for 30 days.", color = cs.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    if (openFolderId == folder.id) openFolderId = null
                    deletingFolder = null
                    libVm.deleteFolder(folder.id)
                }) { Text("Delete", color = cs.error, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolder = null }) { Text("Cancel", color = cs.onSurfaceVariant) }
            },
        )
    }

    previewImage?.let { (file, title) ->
        ImagePreviewDialog(model = file, title = title, onDismiss = { previewImage = null })
    }
    previewFile?.let { (file, title, mime) ->
        FilePreviewDialog(
            file = file,
            title = title,
            mimeType = mime,
            onDismiss = { previewFile = null },
            onOpenExternally = { openDropFile(context, file, title, mime) },
            onShare = { RecallShare.report(RecallShare.file(context, file, title, mime, setOf("category-Files")), onMessage) },
        )
    }

    val docsSubtitle = buildString {
        append("${allStoredFiles.size} ${if (allStoredFiles.size == 1) "document" else "documents"}")
        if (visibleFolders.isNotEmpty()) append(" \u00B7 ${visibleFolders.size} ${if (visibleFolders.size == 1) "folder" else "folders"}")
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ExpressiveHubHeader(
                title = openFolder?.name ?: "Documents",
                subtitle = if (openFolder != null) "${filteredFiles.size} ${if (filteredFiles.size == 1) "item" else "items"}" else docsSubtitle,
                onBack = { if (openFolderId != null) openFolderId = null else safeBack() },
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "documents-search") {
                    RecallSearchBar(
                        placeholder = "Search documents & folders…",
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // Folders section (includes migrated Shared folders + user folders)
                if (openFolderId == null && filteredFolders.isNotEmpty()) {
                    item(key = "folders-header") {
                        ExpressiveSectionHeader(
                            title = "Folders",
                            count = filteredFolders.size,
                            expanded = foldersExpanded,
                            onToggle = { foldersExpanded = !foldersExpanded },
                        )
                    }

                    if (foldersExpanded) {
                        items(filteredFolders, key = { "folder-${it.id}" }) { folder ->
                            val folderKey = "folder-${folder.id}"
                            val folderCount = allStoredFiles.count { it.folderId == folder.id }
                            val icon = if (SharedVaultRepository.isSharedFolderName(folder.name)) {
                                sharedFolderIcon(folder.name)
                            } else {
                                Icons.Outlined.Folder
                            }
                            DocumentFolderRow(
                                name = folder.name,
                                fileCount = folderCount,
                                icon = icon,
                                pinned = folderKey in pinnedFolderOrder,
                                locked = folderKey in lockedKeys,
                                onClick = { openFolderSafely(folder) },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    folderOptionsTarget = folder
                                },
                            )
                        }
                    }
                }

                // Files & Documents section
                if (filteredFiles.isNotEmpty() || openFolder != null || q.isNotEmpty()) {
                    item(key = "files-header") {
                        ExpressiveSectionHeader(
                            title = if (openFolder != null) "Files in ${openFolder.name}" else "Files",
                            count = filteredFiles.size,
                            expanded = filesExpanded,
                            onToggle = { filesExpanded = !filesExpanded },
                        )
                    }

                    if (filesExpanded) {
                        if (filteredFiles.isEmpty()) {
                            item(key = "files-empty") {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = cs.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = if (q.isNotEmpty()) "No documents match \"$searchQuery\"" else "No files in this folder yet. Tap Upload or Scan Doc below.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp),
                                    )
                                }
                            }
                        } else {
                            items(filteredFiles, key = { "file-${it.id}" }) { item ->
                                val title = item.title.orEmpty().ifBlank { item.displayName }
                                val file = remember(item.filePath) { libVm.file(item.filePath) }
                                val isImg = item.mimeType?.startsWith("image/") == true && file.isFile
                                val ext = item.displayName.substringAfterLast('.', "").uppercase().take(6)
                                val meta = buildString {
                                    if (ext.isNotBlank()) append("$ext \u00B7 ")
                                    append(Formatter.formatShortFileSize(context, item.sizeBytes))
                                }

                                Surface(
                                    onClick = { openFilePreview(item) },
                                    shape = RoundedCornerShape(24.dp),
                                    color = cs.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        if (isImg) {
                                            AsyncImage(
                                                model = file,
                                                contentDescription = title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(15.dp)),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(15.dp))
                                                    .background(cs.primaryContainer),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = documentFileIcon(item.mimeType),
                                                    contentDescription = null,
                                                    tint = cs.onPrimaryContainer,
                                                    modifier = Modifier.size(23.dp),
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                if (file.isFile) {
                                                    RecallShare.report(
                                                        RecallShare.file(context, file, title, item.mimeType, setOf("file-${item.id}", "category-Files")),
                                                        onMessage,
                                                    )
                                                }
                                            },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(Icons.Outlined.Share, "Share document", tint = cs.primary, modifier = Modifier.size(18.dp))
                                        }

                                        IconButton(
                                            onClick = { deletingFile = item },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, "Delete document", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (filteredFolders.isEmpty()) {
                    item(key = "documents-empty") {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = cs.surfaceContainerHigh,
                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.24f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(cs.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DocumentScanner,
                                        contentDescription = null,
                                        tint = cs.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Text(
                                    text = "Your Documents vault is ready",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onSurface,
                                )
                                Text(
                                    text = "Upload files, scan multi-page PDFs with auto edge detection, or organize with folders below.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean floating Material You Expressive action pills (no dark bottom container bar, zero label truncation)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveHubActionPill(
                label = "Upload",
                icon = Icons.Outlined.UploadFile,
                onClick = { uploadPicker.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(0.95f),
            )
            ExpressiveHubActionPill(
                label = "Scan Doc",
                icon = Icons.Outlined.DocumentScanner,
                onClick = launchDocumentScan,
                emphasized = true,
                modifier = Modifier.weight(1.22f),
            )
            if (openFolderId == null) {
                ExpressiveHubActionPill(
                    label = "Folder",
                    icon = Icons.Outlined.CreateNewFolder,
                    onClick = { showCreateFolder = true },
                    tonalTertiary = true,
                    modifier = Modifier.weight(0.95f),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentFolderRow(
    name: String,
    fileCount: Int,
    icon: ImageVector,
    pinned: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Surface(
        shape = shape,
        color = cs.surfaceContainerHigh,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (locked) cs.tertiaryContainer else cs.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
            Icon(
                imageVector = if (locked) Icons.Outlined.Lock else icon,
                contentDescription = null,
                tint = if (locked) cs.onTertiaryContainer else cs.onSecondaryContainer,
                modifier = Modifier.size(21.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (locked) "Locked" else "$fileCount ${if (fileCount == 1) "file" else "files"}",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (pinned) {
            Icon(
                imageVector = Icons.Filled.PushPin,
                contentDescription = "Pinned",
                tint = cs.primary,
                modifier = Modifier.size(16.dp),
            )
        }
        if (locked) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = "Locked",
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
        }
    }
}

@Composable
private fun DocumentFolderSheetOption(
    icon: ImageVector,
    label: String,
    destructive: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (destructive) cs.errorContainer.copy(alpha = 0.45f) else cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (destructive) cs.error else cs.primary,
                modifier = Modifier.size(21.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = if (destructive) cs.error else cs.onSurface,
            )
        }
    }
}

private fun sharedFolderIcon(folderName: String): ImageVector = when {
    folderName.equals("Shared Images", ignoreCase = true) -> Icons.Outlined.Image
    folderName.equals("Shared Videos", ignoreCase = true) -> Icons.Outlined.VideoFile
    folderName.equals("Shared PDFs", ignoreCase = true) -> Icons.Outlined.PictureAsPdf
    folderName.equals("Shared Text", ignoreCase = true) -> Icons.Outlined.Notes
    else -> Icons.Outlined.FolderShared
}

private fun documentFileIcon(mimeType: String?): ImageVector = when {
    mimeType?.startsWith("image/") == true -> Icons.Outlined.Image
    mimeType?.startsWith("video/") == true -> Icons.Outlined.VideoFile
    else -> Icons.Outlined.Description
}

/**
 * Dedicated standalone Passwords Screen — Always protected behind device biometric/PIN authentication.
 * Focused purely on saved logins & credentials.
 */
@Composable
fun PasswordsScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    initialAction: String = "",
    isRootTab: Boolean = false,
    vm: LibraryBrowserViewModel = viewModel(),
    passwordVm: PasswordVaultViewModel = viewModel(),
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecallApplication }
    val sessionManager = app.protectedSessionManager
    val unlockedSessions by sessionManager.unlockedKeys.collectAsState()
    val lockedKeys by vm.lockedKeys.collectAsState()
    val authenticate = rememberDeviceAuthenticator(onMessage)
    var pendingAction by rememberSaveable(initialAction) { mutableStateOf(initialAction) }

    val keyguard = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    }
    val deviceSecure = remember(keyguard) { keyguard.isDeviceSecure }
    val needsAuth = deviceSecure ||
        LibraryCardStateRepository.PASSWORDS_KEY in lockedKeys ||
        LibraryCardStateRepository.SECURITY_KEY in lockedKeys ||
        "category-Passwords" in lockedKeys
    val requireLock = LibraryCardStateRepository.PASSWORDS_KEY in lockedKeys ||
        LibraryCardStateRepository.SECURITY_KEY in lockedKeys ||
        "category-Passwords" in lockedKeys

    val isScreenActive = if (isRootTab) LocalRootPageActive.current else true
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val unlocked = !needsAuth || LibraryCardStateRepository.PASSWORDS_KEY in unlockedSessions
    var authPrompted by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val safeBack: () -> Unit = {
        isExiting = true
        onBack()
    }

    // Reset auto-prompt gate when user switches away from the locked tab so returning prompts cleanly once.
    LaunchedEffect(isScreenActive) {
        if (!isScreenActive && !unlocked) {
            authPrompted = false
        }
    }

    fun requestUnlock() {
        sessionManager.beginAuthPrompt()
        authenticate(
            "Unlock Password Manager",
            requireLock,
            { sessionManager.endAuthPrompt() },
        ) {
            sessionManager.endAuthPrompt()
            sessionManager.markUnlocked(LibraryCardStateRepository.PASSWORDS_KEY)
        }
    }

    SecureFlagEffect(isScreenActive)

    LaunchedEffect(needsAuth, unlocked, isScreenActive, lifecycleState, isExiting) {
        if (ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = needsAuth,
                unlocked = unlocked,
                isScreenActive = isScreenActive,
                isLifecycleResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED),
                hasPrompted = authPrompted,
                isExiting = isExiting,
            )
        ) {
            authPrompted = true
            requestUnlock()
        }
    }

    if (needsAuth && !unlocked) {
        PasswordLockScreen(
            title = "Password Manager",
            onUnlock = ::requestUnlock,
            onBack = safeBack,
            showBackButton = !isRootTab,
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PasswordVaultContent(
            vm = passwordVm,
            authenticateImport = { granted, rejected ->
                sessionManager.beginAuthPrompt()
                authenticate(
                    "Unlock Password Manager",
                    true,
                    { sessionManager.endAuthPrompt(); rejected() },
                ) {
                    sessionManager.endAuthPrompt()
                    sessionManager.markUnlocked(LibraryCardStateRepository.PASSWORDS_KEY)
                    granted()
                }
            },
            onBack = safeBack,
            onMessage = onMessage,
            initialAction = pendingAction,
            onInitialActionHandled = { pendingAction = "" },
            showBackButton = !isRootTab,
        )
    }
}

/**
 * Dedicated standalone Your Cards Screen — Always protected behind device biometric/PIN authentication.
 * Houses saved payment, loyalty, and identity cards.
 */
@Composable
fun YourCardsScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    initialAction: String = "",
    vm: LibraryBrowserViewModel = viewModel(),
    customVm: CustomLibraryViewModel = viewModel(),
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecallApplication }
    val sessionManager = app.protectedSessionManager
    val unlockedSessions by sessionManager.unlockedKeys.collectAsState()
    val cs = MaterialTheme.colorScheme
    val customCards by customVm.cards.collectAsState()
    val lockedKeys by vm.lockedKeys.collectAsState()
    val authenticate = rememberDeviceAuthenticator(onMessage)
    var pendingAction by rememberSaveable(initialAction) { mutableStateOf(initialAction) }

    val yourCardsEntity = remember(customCards) {
        customCards.orEmpty().firstOrNull {
            it.normalizedName == CustomLibraryRepository.YOUR_CARDS_NAME.lowercase()
        }
    }

    val keyguard = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    }
    val deviceSecure = remember(keyguard) { keyguard.isDeviceSecure }
    val yourCardsKey = yourCardsEntity?.let { customCardKey(it.id) }
    val needsAuth = deviceSecure ||
        LibraryCardStateRepository.YOUR_CARDS_KEY in lockedKeys ||
        LibraryCardStateRepository.SECURITY_KEY in lockedKeys ||
        (yourCardsKey != null && yourCardsKey in lockedKeys)
    val requireLock = LibraryCardStateRepository.YOUR_CARDS_KEY in lockedKeys ||
        LibraryCardStateRepository.SECURITY_KEY in lockedKeys ||
        (yourCardsKey != null && yourCardsKey in lockedKeys)

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val unlocked = !needsAuth || LibraryCardStateRepository.YOUR_CARDS_KEY in unlockedSessions
    var authPrompted by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val safeBack: () -> Unit = {
        isExiting = true
        onBack()
    }

    fun requestUnlock() {
        sessionManager.beginAuthPrompt()
        authenticate(
            "Unlock Your Cards",
            requireLock,
            { sessionManager.endAuthPrompt() },
        ) {
            sessionManager.endAuthPrompt()
            sessionManager.markUnlocked(LibraryCardStateRepository.YOUR_CARDS_KEY)
        }
    }

    SecureFlagEffect(true)

    LaunchedEffect(needsAuth, unlocked, lifecycleState, isExiting) {
        if (ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = needsAuth,
                unlocked = unlocked,
                isScreenActive = true,
                isLifecycleResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED),
                hasPrompted = authPrompted,
                isExiting = isExiting,
            )
        ) {
            authPrompted = true
            requestUnlock()
        }
    }

    if (needsAuth && !unlocked) {
        PasswordLockScreen(
            title = "Your Cards",
            onUnlock = ::requestUnlock,
            onBack = safeBack,
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ExpressiveHubHeader(
            title = "Your Cards",
            subtitle = "Payment, transit & ID cards",
            onBack = safeBack,
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (yourCardsEntity == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (customCards == null) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = cs.primary)
                    } else {
                        Text("Your Cards is getting ready…", color = cs.onSurfaceVariant)
                    }
                }
            } else {
                CustomLibraryScreen(
                    card = yourCardsEntity,
                    vm = customVm,
                    onBack = safeBack,
                    onEditCard = { onMessage("Your Cards is a built-in protected collection") },
                    onDeleteCard = { onMessage("Your Cards is a built-in protected collection") },
                    onMessage = onMessage,
                    initialAction = pendingAction,
                    onInitialActionHandled = { pendingAction = "" },
                    embeddedInHub = true,
                )
            }
        }
    }
}

/**
 * Unified Captures Screen (Screen Snaps + Temporary Click) — Material 3 Expressive redesign.
 * Shared retention pill controls auto-delete timing for both sections in a 3-column square grid.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CapturesHubScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    dropVm: DropViewModel,
    initialTab: String = "",
    initialAction: String = "",
    vm: LibraryBrowserViewModel = viewModel(),
    libVm: LibraryViewModel = viewModel(),
) {
    @Suppress("UNUSED_VARIABLE")
    val ignoredInitialTab = initialTab
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val app = context.applicationContext as RecallApplication
    val cs = MaterialTheme.colorScheme
    val lockedKeys by vm.lockedKeys.collectAsState()
    val authenticate = rememberDeviceAuthenticator(onMessage)

    val screenshots by libVm.screenshots.collectAsState()
    val drops by dropVm.items.collectAsState()
    val savingDrops by dropVm.saving.collectAsState()
    val extractingIds by libVm.extracting.collectAsState()
    val extractionFailedIds by libVm.extractionFailed.collectAsState()
    val libMessage by libVm.message.collectAsState()
    val dropMessage by dropVm.message.collectAsState()

    val retentionPrefs = app.temporaryClickPreferences
    val retentionHours by retentionPrefs.hours.collectAsState()
    val now = rememberUiTime()

    LaunchedEffect(libMessage) {
        libMessage?.let {
            onMessage(it)
            libVm.consume()
        }
    }
    LaunchedEffect(dropMessage) {
        dropMessage?.let {
            onMessage(it)
            dropVm.consumeMessage()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        dropVm.cleanupExpired()
    }

    val sessionManager = app.protectedSessionManager
    val unlockedSessions by sessionManager.unlockedKeys.collectAsState()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val capturesLocked = "category-TemporaryClick" in lockedKeys ||
        "category-Screenshots" in lockedKeys ||
        LibraryCardStateRepository.CAPTURES_KEY in lockedKeys
    val unlocked = !capturesLocked || LibraryCardStateRepository.CAPTURES_KEY in unlockedSessions
    var promptLaunched by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val safeBack: () -> Unit = {
        isExiting = true
        onBack()
    }

    fun requestCapturesUnlock() {
        sessionManager.beginAuthPrompt()
        authenticate(
            "Unlock Captures",
            true,
            { sessionManager.endAuthPrompt() },
        ) {
            sessionManager.endAuthPrompt()
            sessionManager.markUnlocked(LibraryCardStateRepository.CAPTURES_KEY)
        }
    }

    LaunchedEffect(capturesLocked, unlocked, lifecycleState, isExiting) {
        if (ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = capturesLocked,
                unlocked = unlocked,
                isScreenActive = true,
                isLifecycleResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED),
                hasPrompted = promptLaunched,
                isExiting = isExiting,
            )
        ) {
            promptLaunched = true
            requestCapturesUnlock()
        }
    }
    SecureFlagEffect(capturesLocked)

    var pendingAction by rememberSaveable(initialAction) { mutableStateOf(initialAction) }
    var snapsExpanded by rememberSaveable { mutableStateOf(true) }
    var tempExpanded by rememberSaveable { mutableStateOf(true) }
    var retentionMenuOpen by remember { mutableStateOf(false) }

    var previewFile by remember { mutableStateOf<Triple<File, String, String?>?>(null) }
    var previewImage by remember { mutableStateOf<Pair<File, String>?>(null) }
    var snapResultId by remember { mutableStateOf<Long?>(null) }
    var deletingShot by remember { mutableStateOf<KnowledgeEntity?>(null) }
    var managingDrop by remember { mutableStateOf<com.recall.app.data.local.DropItemEntity?>(null) }

    val shotPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) libVm.importMediaList(uris)
    }

    fun takeTempPhoto() {
        try {
            sessionManager.markTransientSystemFlow()
            context.startActivity(Intent(context, TemporaryClickCaptureActivity::class.java))
        } catch (_: RuntimeException) {
            onMessage("Couldn't open the camera. Please try again.")
        }
    }

    fun recordTempVideo() {
        try {
            sessionManager.markTransientSystemFlow()
            context.startActivity(
                Intent(context, TemporaryClickCaptureActivity::class.java)
                    .putExtra(TemporaryClickCaptureActivity.EXTRA_VIDEO, true),
            )
        } catch (_: RuntimeException) {
            onMessage("Couldn't open the camera. Please try again.")
        }
    }

    LaunchedEffect(pendingAction) {
        when (pendingAction.lowercase()) {
            "snap" -> {
                pendingAction = ""
                sessionManager.markTransientSystemFlow()
                shotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            }
            "photo" -> {
                pendingAction = ""
                takeTempPhoto()
            }
            "video" -> {
                pendingAction = ""
                recordTempVideo()
            }
        }
    }

    if (capturesLocked && !unlocked) {
        PasswordLockScreen(
            title = "Captures",
            onUnlock = ::requestCapturesUnlock,
            onBack = safeBack,
        )
        return
    }

    val dropRows = remember(drops) { drops.orEmpty() }
    val subtitle = "${screenshots.size} ${if (screenshots.size == 1) "snap" else "snaps"} \u00B7 ${dropRows.size} temporary"

    snapResultId?.let { id ->
        val shot = screenshots.firstOrNull { it.id == id }
        val shotFile = shot?.filePath?.let(libVm::knowledgeFile)?.takeIf { it.isFile }
        if (shot != null) {
            val busy = id in extractingIds
            val failedNow = id in extractionFailedIds
            LaunchedEffect(id, shot.extractedText == null) {
                if (shot.extractedText == null && !busy && !failedNow) libVm.extractScreenshotText(id)
            }
            SnapTextResultScreen(
                title = shot.title,
                image = shotFile,
                text = shot.extractedText,
                loading = busy,
                failed = failedNow,
                saved = shot.expiresAt == null,
                onExtract = { libVm.extractScreenshotText(id) },
                onSave = { libVm.saveScreenshot(id) },
                onShare = shotFile?.let { f ->
                    { RecallShare.report(RecallShare.file(context, f, shot.title, shot.mimeType, setOf("knowledge-${shot.id}", "category-Screenshots")), onMessage) }
                },
                onZoomImage = { shotFile?.let { previewImage = it to shot.title } },
                onDismiss = { snapResultId = null },
                onMessage = onMessage,
            )
        } else {
            snapResultId = null
        }
    }

    previewImage?.let { (file, title) ->
        ImagePreviewDialog(model = file, title = title, onDismiss = { previewImage = null })
    }

    previewFile?.let { (file, title, mime) ->
        FilePreviewDialog(
            file = file,
            title = title,
            mimeType = mime,
            onDismiss = { previewFile = null },
            onOpenExternally = { openDropFile(context, file, title, mime) },
            onShare = if (mime?.startsWith("image/") == true) ({
                when (shareTemporaryImage(context, file, title, mime)) {
                    OpenResult.Opened -> Unit
                    OpenResult.NoApp -> onMessage("No app is available to share this image")
                    OpenResult.Failed -> onMessage("This image couldn't be shared. Please try again.")
                }
            }) else ({
                RecallShare.report(RecallShare.file(context, file, title, mime, emptySet()), onMessage)
            }),
        )
    }

    deletingShot?.let { shot ->
        AlertDialog(
            onDismissRequest = { deletingShot = null },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Screen Snap", color = cs.onSurface, fontWeight = FontWeight.Bold) },
            text = { Text("Manage \"${shot.title}\" or move it to Bin (recoverable for 30 days).", color = cs.onSurfaceVariant) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (shot.expiresAt != null) {
                        TextButton(onClick = {
                            libVm.saveScreenshot(shot.id)
                            deletingShot = null
                        }) { Text("Keep forever", color = cs.primary, fontWeight = FontWeight.SemiBold) }
                    }
                    TextButton(onClick = {
                        libVm.deleteKnowledge(shot.id)
                        deletingShot = null
                    }) { Text("Move to Bin", color = cs.error, fontWeight = FontWeight.SemiBold) }
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingShot = null }) { Text("Cancel", color = cs.onSurfaceVariant) }
            },
        )
    }

    managingDrop?.let { drop ->
        val isSaved = drop.expiresAt == Long.MAX_VALUE
        AlertDialog(
            onDismissRequest = { managingDrop = null },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Temporary Click", color = cs.onSurface, fontWeight = FontWeight.Bold) },
            text = { Text("Manage \"${drop.displayName}\".", color = cs.onSurfaceVariant) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!isSaved) {
                        TextButton(onClick = {
                            dropVm.save(drop.id)
                            managingDrop = null
                        }) { Text("Save", color = cs.primary, fontWeight = FontWeight.SemiBold) }
                        TextButton(onClick = {
                            dropVm.extendExpiry(setOf(drop.id), DropExpiry.LIFETIME_MS)
                            managingDrop = null
                        }) { Text("+24h", color = cs.secondary, fontWeight = FontWeight.SemiBold) }
                    }
                    TextButton(onClick = {
                        dropVm.delete(drop.id)
                        managingDrop = null
                    }) { Text("Delete", color = cs.error, fontWeight = FontWeight.SemiBold) }
                }
            },
            dismissButton = {
                TextButton(onClick = { managingDrop = null }) { Text("Cancel", color = cs.onSurfaceVariant) }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ExpressiveHubHeader(
                title = "Captures",
                subtitle = subtitle,
                onBack = safeBack,
            )

            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 108.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalItemSpacing = 10.dp,
            ) {
                item(key = "captures-retention", span = StaggeredGridItemSpan.FullLine) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cs.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(cs.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = cs.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Auto-delete window",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onSurface,
                                )
                                Text(
                                    text = "Temporary snaps & clicks expire automatically",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box {
                                Surface(
                                    onClick = { retentionMenuOpen = true },
                                    shape = RoundedCornerShape(999.dp),
                                    color = cs.primaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = TemporaryClickPreferences.label(retentionHours),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = cs.onPrimaryContainer,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.ExpandMore,
                                            contentDescription = null,
                                            tint = cs.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                RecallDropdownMenu(
                                    expanded = retentionMenuOpen,
                                    onDismissRequest = { retentionMenuOpen = false },
                                    modifier = Modifier.heightIn(max = 300.dp),
                                ) {
                                    TemporaryClickPreferences.OPTIONS.forEach { hours ->
                                        RecallMenuItem(
                                            text = TemporaryClickPreferences.label(hours),
                                            onClick = {
                                                retentionPrefs.select(hours)
                                                retentionMenuOpen = false
                                                onMessage("Auto-delete set to ${TemporaryClickPreferences.label(hours)}")
                                            },
                                            selected = hours == retentionHours,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "snaps-header", span = StaggeredGridItemSpan.FullLine) {
                    ExpressiveSectionHeader(
                        title = "Screen Snaps",
                        count = screenshots.size,
                        expanded = snapsExpanded,
                        onToggle = { snapsExpanded = !snapsExpanded },
                    )
                }

                if (snapsExpanded) {
                    if (screenshots.isEmpty()) {
                        item(key = "snaps-empty", span = StaggeredGridItemSpan.FullLine) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = cs.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "No screen snaps saved yet. Tap \"Add Snap\" below to extract text or keep quick visual references.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                                )
                            }
                        }
                    } else {
                        staggeredItems(screenshots, key = { shot -> "snap-${shot.id}" }) { shot ->
                            val file = remember(shot.filePath) { shot.filePath?.let(libVm::knowledgeFile) }
                            val isVideo = shot.mimeType?.startsWith("video/") == true ||
                                shot.filePath?.endsWith(".mp4", ignoreCase = true) == true
                            val isSaved = shot.expiresAt == null || (shot.expiresAt ?: 0L) >= Long.MAX_VALUE / 2L
                            val remainingMs = if (isSaved) Long.MAX_VALUE else ((shot.expiresAt ?: 0L) - now).coerceAtLeast(0L)
                            PostageStampCaptureCard(
                                idSeed = shot.id,
                                title = shot.title,
                                sourceLabel = if (isVideo) "Video Snap" else "Screen Snap",
                                capturedAtMs = shot.createdAt,
                                file = file,
                                mime = shot.mimeType,
                                isVideo = isVideo,
                                isSaved = isSaved,
                                remainingLabel = formatCaptureShortRemaining(remainingMs),
                                remainingMs = remainingMs,
                                saving = false,
                                onClick = {
                                    if (file?.isFile != true) {
                                        onMessage("This file is no longer available")
                                    } else if (isVideo) {
                                        previewFile = Triple(file, shot.title, shot.mimeType ?: "video/mp4")
                                    } else {
                                        snapResultId = shot.id
                                    }
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    deletingShot = shot
                                },
                                onSave = {
                                    if (!isSaved) libVm.saveScreenshot(shot.id)
                                },
                                videoThumbnail = { f, mod -> VideoFileThumb(f, mod) },
                            )
                        }
                    }
                }

                item(key = "temp-header", span = StaggeredGridItemSpan.FullLine) {
                    ExpressiveSectionHeader(
                        title = "Temporary Click",
                        count = dropRows.size,
                        expanded = tempExpanded,
                        onToggle = { tempExpanded = !tempExpanded },
                    )
                }

                if (tempExpanded) {
                    if (dropRows.isEmpty()) {
                        item(key = "temp-empty", span = StaggeredGridItemSpan.FullLine) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = cs.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "No temporary photos or videos yet. Tap Photo or Video below for clutter-free auto-expiring captures.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                                )
                            }
                        }
                    } else {
                        staggeredItems(dropRows, key = { row -> "drop-${row.item.id}" }) { row ->
                            val drop = row.item
                            val file = remember(drop.filePath) { dropVm.file(drop.filePath) }
                            val isVideo = drop.mimeType?.startsWith("video/") == true
                            val expiresAt = drop.expiresAt ?: DropExpiry.expiresAt(drop.createdAt, retentionHours * DropExpiry.HOUR_MS)
                            val isSaved = expiresAt >= Long.MAX_VALUE / 2L
                            val remainingMs = if (isSaved) Long.MAX_VALUE else (expiresAt - now).coerceAtLeast(0L)
                            PostageStampCaptureCard(
                                idSeed = drop.id + 10_000L,
                                title = drop.displayName,
                                sourceLabel = if (isVideo) "Temp Video" else "Temp Photo",
                                capturedAtMs = drop.createdAt,
                                file = if (row.available) file else null,
                                mime = drop.mimeType,
                                isVideo = isVideo,
                                isSaved = isSaved,
                                remainingLabel = formatCaptureShortRemaining(remainingMs),
                                remainingMs = remainingMs,
                                saving = drop.id in savingDrops,
                                onClick = {
                                    if (!row.available || !file.isFile) {
                                        onMessage("This file is no longer available")
                                    } else {
                                        previewFile = Triple(file, drop.displayName, drop.mimeType)
                                    }
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    managingDrop = drop
                                },
                                onSave = {
                                    if (!isSaved && drop.id !in savingDrops) dropVm.save(drop.id)
                                },
                                videoThumbnail = { f, mod -> VideoFileThumb(f, mod) },
                            )
                        }
                    }
                }
            }
        }

        // Clean floating Material You Expressive capture pills (no heavy dark bar container)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveHubActionPill(
                label = "Photo",
                icon = Icons.Outlined.PhotoCamera,
                onClick = ::takeTempPhoto,
                emphasized = true,
                modifier = Modifier.weight(1f),
            )
            ExpressiveHubActionPill(
                label = "Video",
                icon = Icons.Outlined.Videocam,
                onClick = ::recordTempVideo,
                modifier = Modifier.weight(1f),
            )
            ExpressiveHubActionPill(
                label = "Add Snap",
                icon = Icons.Outlined.PermMedia,
                onClick = { shotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                tonalTertiary = true,
                modifier = Modifier.weight(1.15f),
            )
        }
    }
}

private fun formatCaptureShortRemaining(remainingMs: Long): String {
    if (remainingMs <= 0L) return "0m"
    val totalMinutes = (remainingMs / DropExpiry.MINUTE_MS).coerceAtLeast(1L)
    val totalHours = remainingMs / DropExpiry.HOUR_MS
    val days = totalHours / 24L
    return when {
        totalMinutes < 60L -> "${totalMinutes}m"
        days >= 2L -> "${days}d"
        else -> "${totalHours.coerceAtLeast(1L)}h"
    }
}

/**
 * Unified Commitments Screen (Subscriptions + Warranties) — Material 3 Expressive redesign.
 */
@Composable
fun CommitmentsHubScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    initialTab: String = "",
    initialAction: String = "",
    libVm: LibraryViewModel = viewModel(),
) {
    @Suppress("UNUSED_VARIABLE")
    val ignoredInitialTab = initialTab
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val subscriptions by libVm.subscriptions.collectAsState()
    val warranties by libVm.warranties.collectAsState()
    val lockedKeys by libVm.lockedKeys.collectAsState()
    val libMessage by libVm.message.collectAsState()
    val authenticate = rememberDeviceAuthenticator(onMessage)

    LaunchedEffect(libMessage) {
        libMessage?.let {
            onMessage(it)
            libVm.message.value = null
        }
    }

    var pendingAction by rememberSaveable(initialAction) { mutableStateOf(initialAction) }
    var subsExpanded by rememberSaveable { mutableStateOf(true) }
    var warrantiesExpanded by rememberSaveable { mutableStateOf(true) }

    var addSub by rememberSaveable { mutableStateOf(false) }
    var addWarranty by rememberSaveable { mutableStateOf(false) }
    var subscriptionDetail by remember { mutableStateOf<KnowledgeEntity?>(null) }
    var editingSub by remember { mutableStateOf<KnowledgeEntity?>(null) }
    var warrantyDetail by remember { mutableStateOf<KnowledgeEntity?>(null) }
    var editingWarranty by remember { mutableStateOf<KnowledgeEntity?>(null) }
    var deletingItem by remember { mutableStateOf<KnowledgeEntity?>(null) }
    var filePreview by remember { mutableStateOf<Triple<File, String, String?>?>(null) }
    var imagePreview by remember { mutableStateOf<Pair<File, String>?>(null) }

    LaunchedEffect(pendingAction) {
        when {
            pendingAction.equals("add-warranty", ignoreCase = true) -> {
                pendingAction = ""
                addWarranty = true
            }
            pendingAction.equals("add", ignoreCase = true) || pendingAction.equals("add-subscription", ignoreCase = true) -> {
                pendingAction = ""
                addSub = true
            }
        }
    }

    val orderedSubs = remember(subscriptions) {
        subscriptions.sortedWith(
            compareBy<KnowledgeEntity> { it.renewsAt ?: it.expiresAt ?: Long.MAX_VALUE }
                .thenBy { it.title },
        )
    }
    val orderedWarranties = remember(warranties) {
        warranties.sortedWith(
            compareBy<KnowledgeEntity> { it.expiresAt ?: Long.MAX_VALUE }
                .thenBy { it.title },
        )
    }

    fun shareSubscription(sub: KnowledgeEntity) {
        val key = "knowledge-${sub.id}"
        val source = sub.filePath?.let(libVm::knowledgeFile)?.takeIf { it.isFile }
        val text = listOfNotNull(sub.title, sub.note?.takeIf { it.isNotBlank() }).joinToString("\n\n")
        RecallShare.report(
            if (source != null) RecallShare.file(context, source, sub.title, sub.mimeType, setOf(key, "category-Subscriptions"), text)
            else RecallShare.text(context, text, setOf(key, "category-Subscriptions")),
            onMessage,
        )
    }

    fun shareWarranty(w: KnowledgeEntity) {
        val key = "knowledge-${w.id}"
        val file = w.filePath?.let(libVm::knowledgeFile)?.takeIf { it.isFile }
        val text = listOfNotNull(w.title, WarrantyMeta.display(w.note).ifBlank { null }).joinToString("\n\n")
        RecallShare.report(
            if (file != null) RecallShare.file(context, file, w.title, w.mimeType, setOf(key, "category-Warranties"), text)
            else RecallShare.text(context, text, setOf(key, "category-Warranties")),
            onMessage,
        )
    }

    if (addSub) {
        SubscriptionReviewDialog(
            candidate = SubscriptionCandidate("", ""),
            busy = false,
            error = null,
            onSave = {
                libVm.addSubscription(it)
                addSub = false
            },
            onDismiss = { addSub = false },
            title = "Add subscription",
            confirmLabel = "Save",
        )
    }

    if (addWarranty) {
        AddWarrantyScreen(
            prefill = null,
            initialAttachments = emptyList(),
            onSave = { draft, files ->
                addWarranty = false
                libVm.saveWarranty(draft, files)
            },
            onDismiss = { addWarranty = false },
        )
    }

    subscriptionDetail?.let { sub ->
        val source = sub.filePath?.takeIf { it.isNotBlank() }?.let(libVm::knowledgeFile)?.takeIf { it.isFile && it.length() > 0L }
        SubscriptionDetailDialog(
            sub = sub,
            onEdit = {
                subscriptionDetail = null
                editingSub = sub
            },
            onClose = { subscriptionDetail = null },
            onShare = { shareSubscription(sub) },
            onDelete = {
                subscriptionDetail = null
                deletingItem = sub
            },
            onSources = source?.let { f ->
                {
                    subscriptionDetail = null
                    filePreview = Triple(f, sub.title, sub.mimeType)
                }
            },
        )
    }

    editingSub?.let { sub ->
        val subMeta = SubscriptionMeta.parse(sub.note)
        SubscriptionReviewDialog(
            candidate = SubscriptionCandidate(
                name = sub.title,
                details = sub.note.orEmpty(),
                amount = sub.amount,
                renewsAt = sub.renewsAt,
                expiresAt = sub.expiresAt,
                paymentMode = subMeta.paymentMode,
                currency = subMeta.currency,
                isFreeTrial = subMeta.isFreeTrial,
            ),
            busy = false,
            error = null,
            onSave = {
                libVm.updateSubscription(sub.id, it)
                editingSub = null
            },
            onDismiss = { editingSub = null },
            title = "Edit subscription",
            confirmLabel = "Save changes",
        )
    }

    warrantyDetail?.let { w ->
        WarrantyDetailDialog(
            w = w,
            onOpenAttachment = { path ->
                val file = libVm.knowledgeFile(path)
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
            onEdit = {
                warrantyDetail = null
                editingWarranty = w
            },
            onDelete = {
                warrantyDetail = null
                deletingItem = w
            },
            onClose = { warrantyDetail = null },
            onShare = { shareWarranty(w) },
        )
    }

    editingWarranty?.let { w ->
        val info = remember(w.id, w.note) { WarrantyMeta.parse(w.note) }
        AddWarrantyScreen(
            prefill = WarrantyMeta.Prefill(
                name = w.title,
                brand = info.brand.orEmpty(),
                store = info.store.orEmpty(),
                purchaseDate = info.purchaseDate,
                price = w.amount,
                months = info.months,
                serial = info.serial.orEmpty(),
                support = info.support.orEmpty(),
                currency = info.currency ?: WarrantyMeta.parseCurrency(w.note),
            ),
            initialAttachments = emptyList(),
            onSave = { draft, files ->
                editingWarranty = null
                libVm.updateWarranty(w.id, draft, files)
            },
            onDismiss = { editingWarranty = null },
            title = "Edit warranty",
            saveLabel = "Save changes",
            editing = true,
            initialRemindDays = info.remindDays,
            savedFiles = listOfNotNull(w.filePath).size + info.extraFiles.size,
        )
    }

    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Move to Bin?", color = cs.onSurface, fontWeight = FontWeight.Bold) },
            text = { Text("This item and its saved attachment will be kept in the Bin for 30 days.", color = cs.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    deletingItem = null
                    libVm.deleteKnowledge(item.id)
                }) { Text("Move to Bin", color = cs.error, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) { Text("Cancel", color = cs.onSurfaceVariant) }
            },
        )
    }

    imagePreview?.let { (file, title) ->
        ImagePreviewDialog(model = file, title = title, onDismiss = { imagePreview = null })
    }
    filePreview?.let { (file, title, mime) ->
        FilePreviewDialog(
            file = file,
            title = title,
            mimeType = mime,
            onDismiss = { filePreview = null },
            onOpenExternally = { openDropFile(context, file, title, mime) },
            onShare = { RecallShare.report(RecallShare.file(context, file, title, mime, emptySet()), onMessage) },
        )
    }

    val subtitle = "${orderedSubs.size} ${if (orderedSubs.size == 1) "subscription" else "subscriptions"} \u00B7 ${orderedWarranties.size} ${if (orderedWarranties.size == 1) "warranty" else "warranties"}"

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ExpressiveHubHeader(
                title = "Commitments",
                subtitle = subtitle,
                onBack = onBack,
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "subs-header") {
                    ExpressiveSectionHeader(
                        title = "Subscriptions",
                        count = orderedSubs.size,
                        expanded = subsExpanded,
                        onToggle = { subsExpanded = !subsExpanded },
                    )
                }

                if (subsExpanded) {
                    if (orderedSubs.isEmpty()) {
                        item(key = "subs-empty") {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = cs.surfaceContainerHigh,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "No subscriptions tracked yet. Tap \"Add subscription\" below to track renewals.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                                )
                            }
                        }
                    } else {
                        items(orderedSubs, key = { "sub-${it.id}" }) { sub ->
                            SubscriptionFoldedCard(
                                sub = sub,
                                onOpen = { subscriptionDetail = sub },
                            )
                        }
                    }
                }

                item(key = "warranties-header") {
                    ExpressiveSectionHeader(
                        title = "Warranties",
                        count = orderedWarranties.size,
                        expanded = warrantiesExpanded,
                        onToggle = { warrantiesExpanded = !warrantiesExpanded },
                    )
                }

                if (warrantiesExpanded) {
                    if (orderedWarranties.isEmpty()) {
                        item(key = "warranties-empty") {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = cs.surfaceContainerHigh,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "No warranties saved yet. Tap \"Add warranty\" below to keep track of expiry dates.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                                )
                            }
                        }
                    } else {
                        items(orderedWarranties, key = { "warranty-${it.id}" }) { w ->
                            val locked = "knowledge-${w.id}" in lockedKeys
                            WarrantyFoldedCard(
                                w = w,
                                locked = locked,
                                onOpen = {
                                    if (locked) {
                                        authenticate("Unlock warranty", true, {}) { warrantyDetail = w }
                                    } else {
                                        warrantyDetail = w
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // Clean floating Material You Expressive action pills (no dark bottom container bar)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveHubActionPill(
                label = "Add subscription",
                icon = Icons.Outlined.Autorenew,
                onClick = { addSub = true },
                emphasized = true,
                modifier = Modifier.weight(1.08f),
            )
            ExpressiveHubActionPill(
                label = "Add warranty",
                icon = Icons.Outlined.VerifiedUser,
                onClick = { addWarranty = true },
                tonalTertiary = true,
                modifier = Modifier.weight(0.96f),
            )
        }
    }
}

private fun queryDocumentFileName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Uploaded document"
}
