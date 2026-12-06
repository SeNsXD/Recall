package com.recall.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.SecondaryButton
import com.recall.app.ui.theme.RecallAccent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Surface
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.ui.text.style.TextOverflow
import com.recall.app.ui.util.StickyTextFormatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.recall.app.ui.components.StickyComposer
import com.recall.app.ui.components.ImagePreviewDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.ui.components.EmptyState
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.RecallFilterChip
import com.recall.app.ui.components.RecallTextField
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.components.SecondaryButton
import com.recall.app.ui.util.formatMemoryDate

/** Create or edit a Save Something sticky note. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SaveSomethingScreen(
    memoryId: Long?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    vm: SaveSomethingViewModel = viewModel(),
) {
    LaunchedEffect(memoryId) { vm.load(memoryId) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                vm.flushAutoSave()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.flushAutoSave()
        }
    }

    BackHandler {
        vm.flushAutoSave()
        onBack()
    }

    val isEdit = memoryId != null
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var previewImageIndex by remember { mutableStateOf<Int?>(null) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) vm.addImages(uris)
    }
    var pendingCapturePath by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = pendingCapturePath
        pendingCapturePath = null
        if (success && path != null) {
            val file = java.io.File(path)
            if (file.isFile) {
                val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                vm.addImage(uri)
            }
        }
    }
    fun takePhoto() {
        try {
            val dir = java.io.File(context.cacheDir, "camera").apply { mkdirs() }
            val file = java.io.File(dir, "note_${System.currentTimeMillis()}.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCapturePath = file.absolutePath
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            // Camera not available
        }
    }

    val imageFiles = remember(vm.imagePaths) { vm.imagePaths.map { vm.imageFile(it) } }

    if (vm.isLocked && !vm.isUnlockedInSession) {
        val activity = context as? androidx.fragment.app.FragmentActivity
        val app = remember(context) { context.applicationContext as com.recall.app.RecallApplication }
        var prompted by remember { mutableStateOf(false) }
        var isExiting by remember { mutableStateOf(false) }
        fun triggerUnlock() {
            if (activity != null) {
                app.protectedSessionManager.beginAuthPrompt()
                com.recall.app.ui.components.AuthHelper.authenticate(
                    activity = activity,
                    title = "Unlock Sticky Note",
                    subtitle = "Confirm identity to access this note",
                ) { success ->
                    app.protectedSessionManager.endAuthPrompt()
                    if (success) vm.unlockSession()
                }
            }
        }
        LaunchedEffect(isExiting) {
            if (!prompted && !isExiting) {
                prompted = true
                triggerUnlock()
            }
        }
        PasswordLockScreen(
            title = "Sticky Note",
            onUnlock = ::triggerUnlock,
            onBack = {
                isExiting = true
                onBack()
            },
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
    ) {
        ScreenHeader(
            if (isEdit) "Edit note" else "New note",
            subtitle = if (isEdit) "Changes auto-save as you write" else "Capture ideas, checklists, or photos",
            onBack = { vm.flushAutoSave(); onBack() },
            trailing = if (!vm.notFound) ({
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val activity = context as? androidx.fragment.app.FragmentActivity
                    com.recall.app.ui.components.StickyRevealItem(0) {
                        Surface(
                            onClick = {
                                if (vm.isLocked) {
                                    if (activity != null) {
                                        com.recall.app.ui.components.AuthHelper.authenticate(
                                            activity = activity,
                                            title = "Unlock Note",
                                            subtitle = "Confirm identity to remove note lock",
                                        ) { success ->
                                            if (success) vm.setNoteLocked(false)
                                        }
                                    } else {
                                        vm.setNoteLocked(false)
                                    }
                                } else {
                                    vm.setNoteLocked(true)
                                }
                            },
                            enabled = !vm.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            color = if (vm.isLocked) colors.primaryContainer else colors.surfaceContainerHigh,
                            tonalElevation = 0.dp,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (vm.isLocked) Icons.Filled.Lock else Icons.Outlined.Lock,
                                    contentDescription = if (vm.isLocked) "Unlock note" else "Lock note",
                                    tint = if (vm.isLocked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                    com.recall.app.ui.components.StickyRevealItem(1) {
                        Surface(
                            onClick = { vm.togglePinned() },
                            enabled = !vm.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            color = if (vm.isPinned) colors.secondaryContainer else colors.surfaceContainerHigh,
                            tonalElevation = 0.dp,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (vm.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = if (vm.isPinned) "Unpin note" else "Pin note",
                                    tint = if (vm.isPinned) colors.onSecondaryContainer else colors.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp).rotate(if (vm.isPinned) 25f else 0f),
                                )
                            }
                        }
                    }
                    if (isEdit) {
                        com.recall.app.ui.components.StickyRevealItem(2) {
                            Surface(
                                onClick = { if (!vm.isBusy) confirmDelete = true },
                                enabled = !vm.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                color = colors.errorContainer.copy(alpha = 0.55f),
                                tonalElevation = 0.dp,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    com.recall.app.ui.components.DeleteAction({ if (!vm.isBusy) confirmDelete = true }, "Delete note", !vm.isBusy)
                                }
                            }
                        }
                    }
                }
            }) else null,
        )
        Spacer(Modifier.height(18.dp))

        if (vm.notFound) {
            EmptyState(
                icon = Icons.Outlined.BookmarkBorder,
                title = "This note is gone.",
                message = "It may have been deleted.",
            )
            return@Column
        }

        val focus = remember { FocusRequester() }
        LaunchedEffect(vm.notFound, vm.isLoading) { if (!isEdit && !vm.notFound) runCatching { focus.requestFocus() } }
        StickyComposer(
            value = vm.textValue,
            onValueChange = vm::onTextValueChange,
            onSave = { vm.save(onBack) },
            placeholder = "Write your idea…",
            // Use the id from the route straight away. vm.load() runs after the first frame, so vm.activeToneId would
            // start on a default colour and then animate to the note's real colour.
            tone = com.recall.app.ui.components.stickyToneFor(memoryId ?: vm.activeToneId),
            animateTone = !isEdit && vm.toneSettled,
            minHeight = 150.dp,
            focusRequester = focus,
            trailing = { if (!isEdit) com.recall.app.ui.components.RecordVoiceNoteButton() },
            canSave = vm.canSave,
            imageFiles = imageFiles,
            onImageClick = { index -> previewImageIndex = index },
            onRemoveImageAt = vm::removeImageAt,
            onMoveImage = vm::moveImage,
            onAddImage = { imagePicker.launch("image/*") },
            onPasteImage = vm::addImageFromClipboard,
            onTakePhoto = ::takePhoto,
            onImagesReceived = vm::addImages,
            imageActionsEnabled = !vm.isBusy && !vm.isImageBusy,
            animateEntrance = isEdit,
        )
        Spacer(Modifier.height(14.dp))
        val savedAt = vm.savedAt
        val wordCount = remember(vm.textValue.text) {
            vm.textValue.text.trim().split(Regex("""\s+""")).count { it.isNotEmpty() }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (isEdit && savedAt != null) "Saved ${formatMemoryDate(savedAt)}" else "Auto-timestamped on save",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            if (wordCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceContainer,
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        text = "$wordCount ${if (wordCount == 1) "word" else "words"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }
        vm.error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error)
        }

        val detectedUrls = remember(vm.textValue.text) { StickyTextFormatter.extractWebUrls(vm.textValue.text) }
        val detectedPhones = remember(vm.textValue.text) { StickyTextFormatter.extractPhoneNumbers(vm.textValue.text) }
        if (detectedUrls.isNotEmpty() || detectedPhones.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                detectedUrls.forEach { url ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.surfaceContainer,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .combinedClickable(
                                onClick = { StickyTextFormatter.openWebLink(context, url) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Link", url))
                                    android.widget.Toast.makeText(context, "Link copied", android.widget.Toast.LENGTH_SHORT).show()
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(colors.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = "Open link",
                                    tint = colors.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Open link",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurface,
                                )
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ArrowOutward,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                detectedPhones.forEach { phone ->
                    Surface(
                        onClick = { StickyTextFormatter.dialPhoneNumber(context, phone) },
                        shape = RoundedCornerShape(22.dp),
                        color = colors.surfaceContainer,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(colors.tertiaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Phone,
                                    contentDescription = "Open phone number",
                                    tint = colors.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Call phone number",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurface,
                                )
                                Text(
                                    text = phone,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ArrowOutward,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    val activePreviewIndex = previewImageIndex
    if (activePreviewIndex != null && activePreviewIndex in imageFiles.indices) {
        com.recall.app.ui.components.MultiImagePreviewDialog(
            images = imageFiles,
            initialIndex = activePreviewIndex,
            title = "Note image",
            onDismiss = { previewImageIndex = null },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surfaceContainerLow,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(28.dp),
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Move note to Bin?", fontWeight = FontWeight.SemiBold) },
            text = { Text("This note will be kept in the Bin for 30 days.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(onBack)
                }) { Text("Move to Bin", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = colors.onSurface) }
            },
        )
    }
}
