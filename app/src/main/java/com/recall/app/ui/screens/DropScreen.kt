package com.recall.app.ui.screens

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Bookmark
import com.recall.app.ui.components.VideoFileThumb
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.recall.app.data.DropExpiry
import com.recall.app.ui.components.*
import com.recall.app.ui.theme.*
import com.recall.app.ui.util.OpenResult
import com.recall.app.ui.util.openDropFile
import com.recall.app.ui.util.rememberUiTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class TempClickEntry(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val expiresAt: Long,
    val file: File?,
    val mime: String?,
    val bytes: Long?,
    val available: Boolean,
)

private val TempSectionAccent = Color(0xFFC4B5FD)
private val TempSelectedBorder = Color(0xFFD8CEFF)
private val TempUrgentBg = Color(0xFF4A1D24)
private val TempUrgentInk = Color(0xFFF87171)
private val TempWarnBg = Color(0xFF422C14)
private val TempWarnInk = Color(0xFFFBBF24)
private val TempPillBg = Color(0xFF11131A)
private val TempBarBg = Color(0xFF1F2230)
private val TempDeleteCoral = Color(0xFFF87171)

private val PlaceholderPalettes = listOf(
    listOf(Color(0xFF5A3228), Color(0xFF3A1F18)),
    listOf(Color(0xFF3E4E34), Color(0xFF283321)),
    listOf(Color(0xFF5E4A2C), Color(0xFF3C2F1B)),
    listOf(Color(0xFF252E4A), Color(0xFF181E33)),
    listOf(Color(0xFF4B243D), Color(0xFF301627)),
    listOf(Color(0xFF214242), Color(0xFF142B2B)),
)

/**
 * Temporary Click screen (redesigned to match the new grouped square-tile mockup with Expiring soon,
 * Today, multi-select mode, Save, Keep +24h, and Delete).
 */
@Composable
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
fun DropScreen(
    vm: DropViewModel,
    onDropFile: () -> Unit,
    onMessage: (String) -> Unit,
    onScreenshotOptions: () -> Unit = {},
    onTemporaryClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    libraryVm: LibraryViewModel = viewModel(),
    initialTrashClick: Boolean = true,
    onBack: (() -> Unit)? = null,
    captureVm: TemporaryCaptureViewModel = viewModel(),
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var trashClick by rememberSaveable { mutableStateOf(false) }
    val chosenImage = captureVm.chosenImage
    val retentionPrefs = (context.applicationContext as com.recall.app.RecallApplication).temporaryClickPreferences
    val retentionHours by retentionPrefs.hours.collectAsState()

    LaunchedEffect(chosenImage) {
        if (chosenImage != null) trashClick = true
    }

    fun takePhoto() {
        try {
            context.startActivity(android.content.Intent(context, com.recall.app.widget.TemporaryClickCaptureActivity::class.java))
        } catch (_: RuntimeException) {
            onMessage("Couldn't open the camera. Please try again.")
        }
    }

    fun recordVideo() {
        try {
            context.startActivity(
                android.content.Intent(context, com.recall.app.widget.TemporaryClickCaptureActivity::class.java)
                    .putExtra(com.recall.app.widget.TemporaryClickCaptureActivity.EXTRA_VIDEO, true)
            )
        } catch (_: RuntimeException) {
            onMessage("Couldn't open the camera. Please try again.")
        }
    }

    val lifecycleScope = rememberCoroutineScope()
    DisposableEffect(context, captureVm) {
        onDispose {
            val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                .filterIsInstance<android.app.Activity>().firstOrNull()
            if (activity?.isChangingConfigurations != true && !vm.importing.value) captureVm.clear()
        }
    }

    val drops by vm.items.collectAsState()
    val inboxLocks by libraryVm.lockedKeys.collectAsState()
    val importing by vm.importing.collectAsState()
    val saving by vm.saving.collectAsState()
    LaunchedEffect(importing) { if (!importing) captureVm.releaseImport() }
    val message by libraryVm.message.collectAsState()
    val dropNote by vm.message.collectAsState()
    var confirmation by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(message) {
        message?.let {
            if (isAddConfirmation(it)) confirmation = it else onMessage(it)
            libraryVm.consume()
        }
    }
    LaunchedEffect(dropNote) {
        dropNote?.let {
            if (isAddConfirmation(it)) {
                confirmation = it
            } else {
                onMessage(it)
            }
            vm.consumeMessage()
        }
    }

    val now = rememberUiTime()
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmBulkDelete by rememberSaveable { mutableStateOf(false) }
    var imagePreview by remember { mutableStateOf<TempClickEntry?>(null) }

    // Selection state for batch actions (Save, Keep +24h, Delete).
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.cleanupExpired()
                if (captureVm.cameraInFlight) lifecycleScope.launch {
                    kotlinx.coroutines.delay(500)
                    if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) captureVm.reconcileOnResume()
                }
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val rows by produceState<List<TempClickEntry>?>(null, drops, now) {
        value = withContext(Dispatchers.IO) {
            drops.orEmpty().map { row ->
                val d = row.item
                TempClickEntry(
                    id = d.id,
                    title = d.displayName,
                    createdAt = d.createdAt,
                    expiresAt = d.expiresAt ?: DropExpiry.expiresAt(d.createdAt),
                    file = vm.file(d.filePath),
                    mime = d.mimeType,
                    bytes = d.sizeBytes,
                    available = row.available,
                )
            }
        }
    }

    val visibleRows = remember(rows) { rows.orEmpty() }
    LaunchedEffect(visibleRows) {
        val validIds = visibleRows.map { it.id }.toSet()
        val filtered = selectedIds.intersect(validIds)
        if (filtered.size != selectedIds.size) selectedIds = filtered
        if (visibleRows.isEmpty() && selectionMode) selectionMode = false
    }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedIds = emptySet()
    }

    val savedRows = remember(visibleRows) {
        visibleRows.filter { it.expiresAt == Long.MAX_VALUE }.sortedByDescending { it.createdAt }
    }

    // Group into "Expiring soon" (<= 3 hours left) and date groups ("Today", "Yesterday", or formatted date), excluding saved items.
    val expiringSoonThresholdMs = 3 * DropExpiry.HOUR_MS
    val (expiringSoon, regularRows) = remember(visibleRows, now) {
        val activeRows = visibleRows.filter { it.expiresAt != Long.MAX_VALUE }
        val soon = activeRows
            .filter { (it.expiresAt - now) <= expiringSoonThresholdMs }
            .sortedBy { it.expiresAt }
        val rest = activeRows
            .filter { (it.expiresAt - now) > expiringSoonThresholdMs }
            .sortedByDescending { it.createdAt }
        soon to rest
    }

    val dateGroups = remember(regularRows, now) {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val yesterday = today.minusDays(1)
        val fmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
        regularRows.groupBy { entry ->
            val date = Instant.ofEpochMilli(entry.createdAt).atZone(zone).toLocalDate()
            when (date) {
                today -> "Today"
                yesterday -> "Yesterday"
                else -> date.format(fmt)
            }
        }.entries.map { it.key to it.value }
    }

    Box(modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 196.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "top-header") {
                if (selectionMode) {
                    TempSelectionHeader(
                        selectedCount = selectedIds.size,
                        allSelected = visibleRows.isNotEmpty() && selectedIds.size == visibleRows.size,
                        onClose = {
                            selectionMode = false
                            selectedIds = emptySet()
                        },
                        onSelectAll = {
                            selectedIds = if (selectedIds.size == visibleRows.size) {
                                emptySet()
                            } else {
                                visibleRows.map { it.id }.toSet()
                            }
                        },
                    )
                } else {
                    ScreenHeader(
                        title = "Temporary Click",
                        subtitle = "Your temporary photos and videos. Gallery originals stay completely untouched.",
                        onBack = onBack,
                        trailing = {
                            IconButton(onClick = {
                                onMessage(com.recall.app.shortcut.TemporaryClickShortcut.requestPin(context))
                            }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.AddToHomeScreen,
                                    contentDescription = androidx.compose.ui.res.stringResource(com.recall.app.R.string.temporary_click_shortcut_add),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        },
                        inlineWithBackTitle = true,
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Keep for: 24 hours ⌄ pill on the left, Select text button on the right (in normal mode).
                var retentionMenuOpen by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box {
                        Surface(
                            onClick = { retentionMenuOpen = true },
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF171923),
                            border = BorderStroke(1.dp, Color(0xFF262938)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Keep for:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF94A3B8),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    com.recall.app.data.TemporaryClickPreferences.label(retentionHours),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TempSectionAccent,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = TempSectionAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        RecallDropdownMenu(
                            expanded = retentionMenuOpen,
                            onDismissRequest = { retentionMenuOpen = false },
                            modifier = Modifier.heightIn(max = 300.dp),
                        ) {
                            com.recall.app.data.TemporaryClickPreferences.OPTIONS.forEach { hours ->
                                RecallMenuItem(
                                    text = com.recall.app.data.TemporaryClickPreferences.label(hours),
                                    onClick = {
                                        retentionPrefs.select(hours)
                                        retentionMenuOpen = false
                                    },
                                    selected = hours == retentionHours,
                                )
                            }
                        }
                    }

                    if (!selectionMode && visibleRows.isNotEmpty()) {
                        Text(
                            text = "Select",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                            ),
                            color = TempSectionAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    selectionMode = true
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                confirmation?.let {
                    Spacer(Modifier.height(10.dp))
                    CardConfirmationMessage(it)
                }
            }

            if (rows == null || drops == null) {
                item(key = "loading") {
                    Text("Loading items…", color = RecallTextSecondary)
                }
            } else if (visibleRows.isEmpty()) {
                recallEmptyStateItem(
                    tint = RecallCategory.TemporaryClick.tint,
                    art = EmptyStateArt.TemporaryClick,
                    title = "No temporary photos",
                    message = "Quick photos and files you only need for a while show up here, then clear themselves.",
                )
            } else {
                if (savedRows.isNotEmpty()) {
                    item(key = "section-saved") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TempSectionHeader(title = "Saved")
                            savedRows.chunked(3).forEach { rowEntries ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    rowEntries.forEach { entry ->
                                        key(entry.id) {
                                            TempClickTile(
                                                entry = entry,
                                                now = now,
                                                expiringSoonStyle = false,
                                                selectionMode = selectionMode,
                                                selected = entry.id in selectedIds,
                                                saving = entry.id in saving,
                                                cornerRadius = 20.dp,
                                                onClick = {
                                                    if (selectionMode) {
                                                        selectedIds = if (entry.id in selectedIds) selectedIds - entry.id else selectedIds + entry.id
                                                    } else if (!entry.available || entry.file == null) {
                                                        onMessage("This file is no longer available")
                                                    } else {
                                                        imagePreview = entry
                                                    }
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    selectionMode = true
                                                    selectedIds = selectedIds + entry.id
                                                },
                                                onSave = {
                                                    if (entry.id !in saving) vm.save(entry.id)
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                    repeat(3 - rowEntries.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                if (expiringSoon.isNotEmpty()) {
                    item(key = "section-expiring-soon") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TempSectionHeader(title = "Expiring soon")
                            expiringSoon.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    pair.forEach { entry ->
                                        key(entry.id) {
                                            TempClickTile(
                                                entry = entry,
                                                now = now,
                                                expiringSoonStyle = true,
                                                selectionMode = selectionMode,
                                                selected = entry.id in selectedIds,
                                                saving = entry.id in saving,
                                                cornerRadius = 22.dp,
                                                onClick = {
                                                    if (selectionMode) {
                                                        selectedIds = if (entry.id in selectedIds) selectedIds - entry.id else selectedIds + entry.id
                                                    } else if (!entry.available || entry.file == null) {
                                                        onMessage("This file is no longer available")
                                                    } else {
                                                        imagePreview = entry
                                                    }
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    selectionMode = true
                                                    selectedIds = selectedIds + entry.id
                                                },
                                                onSave = {
                                                    if (entry.id !in saving) vm.save(entry.id)
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                    if (pair.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                dateGroups.forEach { (groupTitle, entries) ->
                    item(key = "section-$groupTitle") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TempSectionHeader(title = groupTitle)
                            entries.chunked(3).forEach { rowEntries ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    rowEntries.forEach { entry ->
                                        key(entry.id) {
                                            TempClickTile(
                                                entry = entry,
                                                now = now,
                                                expiringSoonStyle = false,
                                                selectionMode = selectionMode,
                                                selected = entry.id in selectedIds,
                                                saving = entry.id in saving,
                                                cornerRadius = 20.dp,
                                                onClick = {
                                                    if (selectionMode) {
                                                        selectedIds = if (entry.id in selectedIds) selectedIds - entry.id else selectedIds + entry.id
                                                    } else if (!entry.available || entry.file == null) {
                                                        onMessage("This file is no longer available")
                                                    } else {
                                                        imagePreview = entry
                                                    }
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    selectionMode = true
                                                    selectedIds = selectedIds + entry.id
                                                },
                                                onSave = {
                                                    if (entry.id !in saving) vm.save(entry.id)
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                    repeat(3 - rowEntries.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom bar: either Selection Action Bar (Save / Keep +24h / Delete) or Capture Controls
        if (selectionMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF2B2D33),
                border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.45f)),
                shadowElevation = 16.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TempBottomBarAction(
                        icon = Icons.Outlined.BookmarkAdd,
                        label = "Save",
                        color = Color(0xFFE2E8F0),
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val targets = selectedIds
                            vm.saveAll(targets) {
                                selectionMode = false
                                selectedIds = emptySet()
                            }
                        },
                    )
                    TempBottomBarAction(
                        icon = Icons.Outlined.Timer,
                        label = "Keep +24h",
                        color = Color(0xFFE2E8F0),
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val targets = selectedIds
                            vm.extendExpiry(targets, DropExpiry.LIFETIME_MS) {
                                selectionMode = false
                                selectedIds = emptySet()
                            }
                        },
                    )
                    TempBottomBarAction(
                        icon = Icons.Outlined.ContentCopy,
                        label = "Copy",
                        color = Color(0xFFE2E8F0),
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val images = rows.orEmpty()
                                .filter { it.id in selectedIds && it.available && it.mime?.startsWith("image/") == true }
                                .mapNotNull { it.file }
                            val copied = com.recall.app.ui.util.ClipboardImage.copyFiles(context, images)
                            onMessage(
                                when {
                                    copied == 1 -> "Image copied"
                                    copied > 1 -> "$copied images copied"
                                    else -> "Select an image to copy"
                                },
                            )
                            if (copied > 0) {
                                selectionMode = false
                                selectedIds = emptySet()
                            }
                        },
                    )
                    TempBottomBarAction(
                        icon = Icons.Outlined.DeleteOutline,
                        label = "Delete",
                        color = TempDeleteCoral,
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            if (selectedIds.isNotEmpty()) confirmBulkDelete = true
                        },
                    )
                }
            }
        } else {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter),
                color = Color.Transparent,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (captureVm.validating) LinearProgressIndicator(Modifier.fillMaxWidth())
                    captureVm.error?.let { Text(it, color = RecallWarning, style = MaterialTheme.typography.bodySmall) }
                    val captureEnabled = !importing && !captureVm.cameraInFlight && !captureVm.validating
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Take Photo", ::takePhoto, Modifier.weight(1f), enabled = captureEnabled, leadingIcon = Icons.Outlined.PhotoCamera)
                        PrimaryButton("Record Video", ::recordVideo, Modifier.weight(1f), enabled = captureEnabled, leadingIcon = Icons.Outlined.Videocam)
                    }
                }
            }
        }
    }

    if (trashClick) {
        AlertDialog(
            onDismissRequest = { if (!importing) { trashClick = false; captureVm.clear() } },
            title = { Text("Temporary Click") },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Only Recall's private copy expires. Your gallery original stays untouched.", style = MaterialTheme.typography.bodySmall)
                    chosenImage?.let { uri ->
                        val isVideo = remember(uri) { context.contentResolver.getType(uri)?.startsWith("video/") == true }
                        if (isVideo) {
                            Column(
                                Modifier.fillMaxWidth().height(140.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(Icons.Outlined.Movie, null, Modifier.size(40.dp))
                                Text("Video selected", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Selected image",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().height(140.dp),
                            )
                        }
                    }
                    if (captureVm.validating) LinearProgressIndicator(Modifier.fillMaxWidth())
                    captureVm.error?.let { Text(it, color = RecallWarning, style = MaterialTheme.typography.bodySmall) }
                    Text("Keeps for " + com.recall.app.data.TemporaryClickPreferences.label(retentionHours), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(
                    colors = recallTextButtonColors(),
                    enabled = chosenImage != null && !importing,
                    onClick = {
                        val uri = chosenImage ?: return@TextButton
                        val hours = retentionHours
                        captureVm.holdForImport()
                        vm.importFile(uri, hours * 3_600_000L) {
                            captureVm.imported()
                            trashClick = false
                            captureVm.clear()
                            confirmation = "Saved temporarily · Deletes " + android.text.format.DateFormat.format("EEE, d MMM · h:mm a", System.currentTimeMillis() + hours * 3_600_000L)
                        }
                    },
                ) { Text(if (importing) "Saving…" else "Keep Temporarily") }
            },
            dismissButton = {
                TextButton(onClick = { trashClick = false; captureVm.clear() }, enabled = !importing) { Text("Cancel") }
            },
        )
    }

    imagePreview?.takeIf { "category-TemporaryClick" !in inboxLocks }?.let { selected ->
        selected.file?.let { file ->
            FilePreviewDialog(
                file = file,
                title = selected.title,
                mimeType = selected.mime,
                onDismiss = { imagePreview = null },
                onOpenExternally = { openDropFile(context, file, selected.title, selected.mime) },
                onShare = if (selected.mime?.startsWith("image/") == true) ({
                    when (com.recall.app.ui.util.shareTemporaryImage(context, file, selected.title, selected.mime)) {
                        OpenResult.Opened -> Unit
                        OpenResult.NoApp -> onMessage("No app is available to share this image")
                        OpenResult.Failed -> onMessage("This image couldn't be shared. Please try again.")
                    }
                }) else null,
            )
        }
    }

    deleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("Delete this item?") },
            text = { Text("This removes the temporary file from Recall.") },
            confirmButton = {
                TextButton(onClick = { deleteId = null; vm.delete(id) }) {
                    Text("Delete", color = RecallError)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteId = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmBulkDelete) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text(if (count == 1) "Delete 1 item?" else "Delete $count items?") },
            text = { Text("Selected temporary items will be moved to Bin.") },
            confirmButton = {
                TextButton(onClick = {
                    val targets = selectedIds
                    confirmBulkDelete = false
                    vm.deleteAll(targets) {
                        selectionMode = false
                        selectedIds = emptySet()
                    }
                }) {
                    Text("Delete", color = RecallError)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkDelete = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun TempSelectionHeader(
    selectedCount: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            onClick = onClose,
            shape = CircleShape,
            color = Color(0xFF171923),
            border = BorderStroke(1.dp, Color(0xFF262938)),
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "Exit selection",
                    tint = Color(0xFFE2E8F0),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                ),
                color = Color.White,
            )
            Text(
                text = "Tap photos to add or remove",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = Color(0xFF94A3B8),
            )
        }
        Text(
            text = if (allSelected) "None" else "All",
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            ),
            color = TempSectionAccent,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onSelectAll)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun TempSectionHeader(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(20.dp)
                .clip(CircleShape)
                .background(TempSectionAccent),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
            ),
            color = Color.White,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TempClickTile(
    entry: TempClickEntry,
    now: Long,
    expiringSoonStyle: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    saving: Boolean,
    cornerRadius: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val palette = PlaceholderPalettes[(entry.id.mod(PlaceholderPalettes.size.toLong())).toInt()]
    val isImage = entry.available && entry.mime?.startsWith("image/") == true && entry.file?.isFile == true
    val isVideo = entry.mime?.startsWith("video/") == true
    val remainingMs = (entry.expiresAt - now).coerceAtLeast(0L)
    val isUrgentUnderHour = remainingMs < DropExpiry.HOUR_MS

    val (badgeBg, badgeInk, badgeText) = remember(remainingMs, expiringSoonStyle, entry.expiresAt) {
        if (entry.expiresAt == Long.MAX_VALUE) {
            Triple(TempPillBg.copy(alpha = 0.88f), TempSectionAccent, "Saved")
        } else {
            val shortLabel = formatShortRemaining(remainingMs)
            when {
                expiringSoonStyle && isUrgentUnderHour -> Triple(TempUrgentBg.copy(alpha = 0.92f), TempUrgentInk, shortLabel)
                expiringSoonStyle -> Triple(TempWarnBg.copy(alpha = 0.92f), TempWarnInk, shortLabel)
                else -> Triple(TempPillBg.copy(alpha = 0.82f), Color.White, shortLabel)
            }
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(Brush.linearGradient(palette))
            .then(
                if (selected) Modifier.border(2.dp, TempSelectedBorder, shape)
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.07f), shape)
            )
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        if (isImage && entry.file != null) {
            AsyncImage(
                model = entry.file,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (isVideo && entry.file != null) {
            VideoFileThumb(entry.file, Modifier.fillMaxSize())
        } else if (!isVideo) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = dropIconFor(entry.mime),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Video play triangle in center
        if (isVideo) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Video",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp),
            )
        }

        // Top-left selection checkmark OR Top-right circular Save/Download button
        if (selectionMode) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(TempSectionAccent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected",
                        tint = Color(0xFF12101B),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(TempPillBg.copy(alpha = 0.78f))
                    .clickable(
                        enabled = entry.available && !saving,
                        role = Role.Button,
                        onClick = onSave,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (entry.expiresAt == Long.MAX_VALUE) Icons.Filled.Bookmark else Icons.Outlined.BookmarkAdd,
                    contentDescription = if (entry.expiresAt == Long.MAX_VALUE) "Saved in Temporary Click" else "Save ${entry.title} in Temporary Click",
                    tint = if (entry.expiresAt == Long.MAX_VALUE) TempSectionAccent else Color.White,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        // Bottom-left time/size pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(badgeBg)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                ),
                color = badgeInk,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TempBottomBarAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) color else color.copy(alpha = 0.4f),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            ),
            color = if (enabled) color else color.copy(alpha = 0.4f),
        )
    }
}

private fun formatShortRemaining(remainingMs: Long): String {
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

@Preview(showBackground = true, backgroundColor = 0xFF07080C, widthDp = 360)
@Composable
private fun TemporaryClickPreview() = RecallTheme {
    Column(Modifier.padding(18.dp)) {
        ScreenHeader("Temporary Click")
        Spacer(Modifier.height(16.dp))
        EmptyState(Icons.Outlined.Timer, "No temporary photos", "Quick photos you only need for a while show up here, then clear themselves.")
    }
}
