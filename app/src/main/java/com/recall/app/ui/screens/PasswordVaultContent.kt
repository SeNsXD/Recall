package com.recall.app.ui.screens

import com.recall.app.ui.navigation.excludeFromPageSwipe
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.delay
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.zIndex
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.recall.app.data.PasswordVaultEntry
import com.recall.app.data.PasswordVaultRepository
import com.recall.app.data.QrPasswordParser
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.recall.app.ui.components.*
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallGlass
import com.recall.app.ui.theme.RecallGlassEdge
import com.recall.app.ui.theme.recallTopGlow
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallWarning
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.io.File
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider

/** Soft tints (from the app's category palette) used for the letter avatars. Stable per title. */
private val avatarTints = listOf(
    Color(0xFFFFB547), Color(0xFF62E6B4), Color(0xFFFF86A6), Color(0xFFDDF56F),
    Color(0xFFFF9F7A), Color(0xFF92C8A0), Color(0xFFE9A3BA),
)

private fun avatarTint(key: String): Color =
    avatarTints[(key.lowercase(java.util.Locale.ROOT).hashCode() and 0x7fffffff) % avatarTints.size]

/** Kept behind Library's existing category authentication. Secrets stay in memory until encrypted save. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun PasswordVaultContent(
    vm: PasswordVaultViewModel,
    authenticateImport: (granted: () -> Unit, rejected: () -> Unit) -> Unit,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    initialAction: String = "",
    onInitialActionHandled: () -> Unit = {},
    showBackButton: Boolean = true,
) {
    val vaultContext = LocalContext.current
    // A vault read that failed earlier (phone was locked when Recall started) is retried every time this screen opens.
    LaunchedEffect(Unit) { vm.reloadIfNeeded() }
    com.recall.app.ui.util.SecureFlagEffect(true)
    val entries by vm.entries.collectAsState()
    val categories by vm.customSections.collectAsState()
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    // null = normal grouped list, "New" = recently added, "Recent" = recently used.
    // Remembered on the device, so a shrunk Pinned section stays shrunk after leaving the page or closing the app.
    val vaultUiPrefs = remember { vaultContext.getSharedPreferences("vault_ui", Context.MODE_PRIVATE) }
    var shrinkPinned by remember { mutableStateOf(vaultUiPrefs.getBoolean("shrink_pinned", false)) }
    var quickFilter by remember { mutableStateOf<String?>(null) }
    var createCategory by remember { mutableStateOf(false) }
    var manageCategories by remember { mutableStateOf(false) }
    var renameCategory by remember { mutableStateOf<String?>(null) }
    var deleteCategory by remember { mutableStateOf<String?>(null) }
    var categoryDeleting by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(categories) { if(selectedCategory != null && categories.none { it.equals(selectedCategory, true) }) selectedCategory = null }
    var query by remember { mutableStateOf("") } // memory only, scoped to the protected vault
    // Password health is worked out in memory only and never stored. Strength sets the card colour (red weak, green good,
    // blue strong); a password used on 2+ entries is also flagged as a duplicate.
    val healthInfo = remember(entries) {
        val uses = entries.filter { it.password.isNotEmpty() }.groupingBy { it.password }.eachCount()
        val strength = entries.associate { e ->
            e.id to when {
                e.password.isEmpty() -> VaultHealth.None
                passwordStrength(e.password) <= 2 -> VaultHealth.Weak
                passwordStrength(e.password) == 3 -> VaultHealth.Good
                else -> VaultHealth.Strong
            }
        }
        val duplicates = entries.filter { it.password.isNotEmpty() && (uses[it.password] ?: 0) > 1 }.map { it.id }.toSet()
        strength to duplicates
    }
    val health = healthInfo.first
    val duplicateIds = healthInfo.second
    val nowMillis = remember(entries) { System.currentTimeMillis() }
    val isSearching = query.trim().isNotEmpty()
    val filtered = remember(entries, query, selectedCategory) {
        val term = query.trim()
        val categoryFiltered = if (selectedCategory == null) entries else entries.filter { it.section.equals(selectedCategory, true) }
        if (term.isEmpty()) {
            categoryFiltered
        } else {
            categoryFiltered
                .mapNotNull { entry ->
                    val score = scorePasswordSearchMatch(entry, term)
                    if (score > 0) entry to score else null
                }
                .sortedWith(
                    compareByDescending<Pair<PasswordVaultEntry, Int>> { it.second }
                        .thenByDescending { it.first.favorite }
                        .thenBy { it.first.title.lowercase(java.util.Locale.ROOT) }
                )
                .map { it.first }
        }
    }
    val trashItems by vm.trash.collectAsState()
    // Top of the list: pinned passwords first, then newly added, History (recently used, updated, deleted), and Shared Vault passwords.
    val quickList = remember(filtered, quickFilter, nowMillis) {
        when (quickFilter) {
            "New" -> filtered.filter { isNewEntry(it, nowMillis) }.sortedByDescending { it.createdAt }
            else -> emptyList()
        }
    }
    val historyEntries = remember(entries, selectedCategory) {
        if (selectedCategory == null) entries else entries.filter { it.section.equals(selectedCategory, true) }
    }
    val timelineRecentlyUsed = remember(historyEntries, nowMillis) {
        historyEntries.filter { isHistoryRecentUse(it, nowMillis) }.sortedByDescending { it.lastUsedAt }
    }
    val timelineUpdated = remember(historyEntries, nowMillis) {
        historyEntries.filter { isUpdatedEntry(it, nowMillis) }.sortedByDescending { it.updatedAt }
    }
    val timelineDeleted = remember(trashItems, selectedCategory) {
        val categoryFiltered = if (selectedCategory == null) trashItems else trashItems.filter { it.section.equals(selectedCategory, true) }
        categoryFiltered.sortedByDescending { it.deletedAt }
    }
    var historyTag by remember { mutableStateOf("Recently used") }
    var historyOpen by remember { mutableStateOf(false) }
    val pinned = remember(filtered, quickFilter, isSearching) {
        if (quickFilter != null || isSearching) emptyList() else filtered.filter { it.favorite }
    }
    val featured = remember(filtered, quickFilter, isSearching) {
        if (quickFilter != null || isSearching) return@remember emptyList<PasswordVaultEntry>()
        filtered.filter { !it.favorite && isSharedEntry(it) }
            .sortedByDescending { it.createdAt }
    }
    val groups = remember(filtered, categories, pinned, featured, isSearching) {
        if (quickFilter != null || isSearching) return@remember emptyList<Pair<String, List<PasswordVaultEntry>>>()
        // Sections follow the order set under Categories (hold + drag to rearrange). Anything not in that list goes last.
        val rank = categories.withIndex().associate { (index, name) -> name.lowercase(java.util.Locale.ROOT) to index }
        val onTop = (pinned + featured).map { it.id }.toSet()
        filtered.filter { it.id !in onTop && !isSharedEntry(it) }.groupBy { it.section.ifBlank { "Uncategorized" }.lowercase(java.util.Locale.ROOT) }.values
            .map { group -> group.first().section.ifBlank { "Uncategorized" } to group }
            .sortedWith(compareBy<Pair<String, List<PasswordVaultEntry>>>(
                { rank[it.first.lowercase(java.util.Locale.ROOT)] ?: Int.MAX_VALUE },
                { it.first.lowercase(java.util.Locale.ROOT) },
            ))
    }
    val categoryCounts = remember(entries, categories) {
        categories.associateWith { category -> entries.count { it.section.equals(category, true) } }
    }
    var collapsedSections by remember { mutableStateOf<Set<String>>(emptySet()) }
    var importingPasswords by remember { mutableStateOf(false) }
    var qrOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var duplicatesPageOpen by remember { mutableStateOf(false) }
    val duplicateGroups = remember(entries) { buildDuplicatePasswordGroups(entries) }
    val totalDuplicateEntries = remember(duplicateGroups) { duplicateGroups.sumOf { it.entries.size } }
    // Passwords picked by holding a card; while any are picked, taps add/remove cards and the bottom bar offers Pin and Delete.
    var picked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = picked.isNotEmpty()) { picked = emptySet() }
    androidx.activity.compose.BackHandler(enabled = searchOpen && picked.isEmpty()) { searchOpen = false; query = "" }
    androidx.activity.compose.BackHandler(enabled = duplicatesPageOpen && !searchOpen && picked.isEmpty()) { duplicatesPageOpen = false }
    LaunchedEffect(entries) {
        val valid = picked.filter { id -> entries.any { it.id == id } }.toSet()
        if (valid.size != picked.size) picked = valid
    }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<PasswordVaultEntry?>(null) }
    var initialImage by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var handledInitialAction by remember(initialAction) { mutableStateOf(false) }
    LaunchedEffect(initialAction) {
        if (!handledInitialAction && initialAction.equals("add", ignoreCase = true)) {
            handledInitialAction = true
            initialImage = null
            error = null
            editing = PasswordVaultEntry(UUID.randomUUID().toString(), "")
            onInitialActionHandled()
        }
    }
    var confirmation by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val quickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        when {
            uris.size == 1 -> {
                initialImage = uris.first()
                editing = PasswordVaultEntry(UUID.randomUUID().toString(), "")
                error = null
            }
            uris.size > 1 -> {
                if (!busy) {
                    busy = true
                    error = null
                    scope.launch {
                        var savedCount = 0
                        try {
                            uris.forEach { uri ->
                                val entryId = UUID.randomUUID().toString()
                                val fileName = vm.attachImage(entryId, uri)
                                if (fileName != null) {
                                    val rawName = vm.displayName(uri)?.substringBeforeLast('.')?.trim().orEmpty().ifBlank { "Saved image" }
                                    vm.save(PasswordVaultEntry(id = entryId, title = rawName, imageFile = fileName))
                                    savedCount++
                                }
                            }
                            if (savedCount > 0) {
                                confirmation = if (savedCount == 1) "Password saved" else "$savedCount password entries saved"
                            } else {
                                onMessage("Couldn't add images. Please try again.")
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            onMessage("Couldn't save images. Please try again.")
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }
    }
    // Camera: the system camera app writes into Recall's private cache; the file is deleted as soon as the editor closes.
    var capturePath by remember { mutableStateOf<String?>(null) }
    var pendingCapture by remember { mutableStateOf<File?>(null) }
    var imageSourceOpen by remember { mutableStateOf(false) }
    var generatorOpen by remember { mutableStateOf(false) }
    fun discardCapture() { capturePath?.let { runCatching { File(it).delete() } }; capturePath = null }
    DisposableEffect(Unit) {
        onDispose {
            discardCapture()
            pendingCapture?.let { runCatching { it.delete() } }
            pendingCapture = null
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingCapture
        pendingCapture = null
        if (ok && file != null && file.length() > 0) {
            capturePath = file.path
            initialImage = Uri.fromFile(file)
            editing = PasswordVaultEntry(UUID.randomUUID().toString(), "")
            error = null
        } else file?.let { runCatching { it.delete() } }
    }
    fun launchCamera() {
        try {
            val dir = File(vaultContext.cacheDir, "camera").apply { mkdirs() }
            val file = File.createTempFile("vault_", ".jpg", dir)
            pendingCapture = file
            val uri = FileProvider.getUriForFile(vaultContext, "${vaultContext.packageName}.fileprovider", file)
            takePicture.launch(uri)
        } catch (_: Exception) {
            pendingCapture?.let { runCatching { it.delete() } }; pendingCapture = null
            onMessage("No camera available on this device.")
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else onMessage("Camera permission is needed to click an image.")
    }
    fun clickImage() {
        if (ContextCompat.checkSelfPermission(vaultContext, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) launchCamera()
        else cameraPermission.launch(android.Manifest.permission.CAMERA)
    }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var copiedId by remember { mutableStateOf<String?>(null) }
    var copiedAt by remember { mutableLongStateOf(0L) }
    var pill by remember { mutableStateOf<String?>(null) }
    var pillShown by remember { mutableStateOf("") }
    var pillTick by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<PasswordVaultEntry?>(null) }
    var menuOpenCompact by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    fun showPill(text: String) { pillShown = text; pill = text; pillTick++ }
    LaunchedEffect(pillTick) { if (pill != null) { delay(2600); pill = null } }
    // The clipboard itself is cleared after 30 s by SensitiveClipboardHelper; this only resets the ring on the card.
    LaunchedEffect(copiedAt) { if (copiedId != null) { delay(30_000); copiedId = null } }
    // Remembers the copy so the card shows up under "recent"; never blocks or fails the copy itself.
    fun markUsed(id: String) {
        scope.launch {
            try { vm.markUsed(id) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { }
        }
    }
    fun togglePin(entry: PasswordVaultEntry) {
        val pin = !entry.favorite
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            try { vm.setFavorite(entry.id, pin); showPill(if (pin) "Pinned" else "Unpinned") }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { onMessage("Couldn't update the pin. Please try again.") }
        }
    }
    fun bulkPin() {
        val ids = picked
        val pin = entries.any { it.id in ids && !it.favorite }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            try {
                vm.setFavoriteMany(ids, pin)
                showPill(if (pin) "Pinned ${ids.size}" else "Unpinned ${ids.size}")
                picked = emptySet()
            }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { onMessage("Couldn't update the pins. Please try again.") }
        }
    }
    fun copyPassword(entry: PasswordVaultEntry) {
        if (entry.password.isEmpty()) { onMessage("No password saved on this card"); return }
        copyCredential(vaultContext, entry.password)
        copiedId = entry.id; copiedAt = System.nanoTime()
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        markUsed(entry.id)
    }
    fun copyUsername(entry: PasswordVaultEntry) {
        if (entry.username.isBlank()) { onMessage("No username saved on this card"); return }
        copyCredential(vaultContext, entry.username)
        copiedId = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val density = LocalDensity.current
    val headerPx = remember(density) { with(density) { 150.dp.toPx() } }
    val scrolledPast by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > headerPx } }
    val allCollapsedNow = groups.isNotEmpty() && collapsedSections.size >= groups.size
    val vaultRow: @Composable (PasswordVaultEntry) -> Unit = { entry ->
        SwipeVaultRow(
            enabled = picked.isEmpty(),
            onCopyUsername = { copyUsername(entry) },
            onCopyPassword = { copyPassword(entry) },
        ) {
            VaultCard(
                entry = entry,
                health = health[entry.id] ?: VaultHealth.None,
                duplicate = entry.id in duplicateIds,
                nowMillis = nowMillis,
                expanded = expandedId == entry.id,
                selecting = picked.isNotEmpty(),
                selected = entry.id in picked,
                onToggle = {
                    if (picked.isNotEmpty()) picked = if (entry.id in picked) picked - entry.id else picked + entry.id
                    else expandedId = if (expandedId == entry.id) null else entry.id
                },
                onLongPress = { picked = picked + entry.id },
                onEdit = { editing = entry; initialImage = null; error = null },
                onDelete = { deleteTarget = entry },
                onDetails = { selectedId = entry.id; error = null },
                onUse = { markUsed(entry.id) },
            )
        }
    }
    val compactRow: @Composable (PasswordVaultEntry, Modifier) -> Unit = { entry, mod ->
        // Shrunk pinned tiles swipe too: right copies the username / email, left copies the password.
        SwipeVaultRow(
            enabled = picked.isEmpty(),
            onCopyUsername = { copyUsername(entry) },
            onCopyPassword = { copyPassword(entry) },
            modifier = mod,
            compact = true,
        ) {
            VaultCompactCard(
                entry = entry,
                health = health[entry.id] ?: VaultHealth.None,
                selecting = picked.isNotEmpty(),
                selected = entry.id in picked,
                onClick = {
                    if (picked.isNotEmpty()) picked = if (entry.id in picked) picked - entry.id else picked + entry.id
                    else { selectedId = entry.id; error = null }
                },
                onLongPress = { picked = picked + entry.id },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    val optionsMenu: @Composable (Boolean, () -> Unit) -> Unit = { open, dismiss ->
        VaultOptionsMenu(
            expanded = open,
            onDismiss = dismiss,
            onCreate = { dismiss(); createCategory = true },
            onReorder = { dismiss(); manageCategories = true },
            onImport = { dismiss(); importingPasswords = true },
            onScanDuplicates = { dismiss(); duplicatesPageOpen = true },
            duplicateCount = totalDuplicateEntries,
            shrinkPinned = shrinkPinned,
            onToggleShrink = {
                dismiss()
                shrinkPinned = !shrinkPinned
                vaultUiPrefs.edit().putBoolean("shrink_pinned", shrinkPinned).apply()
            },
            allCollapsed = allCollapsedNow,
            hasSections = groups.isNotEmpty(),
            onToggleAllSections = {
                dismiss()
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                collapsedSections = if (allCollapsedNow) emptySet() else groups.map { it.first }.toSet()
            },
        )
    }
    Box(Modifier.fillMaxSize()) {
        if (duplicatesPageOpen) {
            DuplicatePasswordsPage(
                groups = duplicateGroups,
                busy = busy,
                onBack = { duplicatesPageOpen = false },
                onCopyPassword = { copyPassword(it); showPill("Password copied") },
                onCopyUsername = { copyUsername(it); showPill("Username copied") },
                onEdit = { editing = it; initialImage = null; error = null },
                onTrashSingle = { deleteTarget = it },
                onKeepOnly = { keepEntry, groupEntries ->
                    val others = groupEntries.filter { it.id != keepEntry.id }.map { it.id }.toSet()
                    if (others.isNotEmpty() && !busy) {
                        busy = true
                        scope.launch {
                            try {
                                vm.moveToTrashMany(others)
                                onMessage(if (others.size == 1) "Kept “${keepEntry.title.ifBlank { "password" }}” · 1 duplicate moved to trash" else "Kept “${keepEntry.title.ifBlank { "password" }}” · ${others.size} duplicates moved to trash")
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { onMessage("Couldn't move duplicates to trash. Please try again.") }
                            finally { busy = false }
                        }
                    }
                },
                onKeepAllRecommended = {
                    val others = duplicateGroups.flatMap { grp ->
                        grp.entries.filter { it.id != grp.recommendedKeepId }.map { it.id }
                    }.toSet()
                    if (others.isNotEmpty() && !busy) {
                        busy = true
                        scope.launch {
                            try {
                                vm.moveToTrashMany(others)
                                onMessage(if (others.size == 1) "Moved 1 duplicate password to trash" else "Moved ${others.size} duplicate passwords to trash")
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { onMessage("Couldn't clean up duplicates. Please try again.") }
                            finally { busy = false }
                        }
                    }
                },
            )
        } else if (historyOpen) {
            Box(Modifier.fillMaxSize()) {
            PasswordHistoryPage(
                tag = historyTag,
                onTag = { historyTag = it },
                onBack = { picked = emptySet(); historyOpen = false },
                recentlyUsed = timelineRecentlyUsed,
                updated = timelineUpdated,
                deleted = timelineDeleted,
                recentRow = { entry -> vaultRow(entry) },
                updatedCard = { entry ->
                    TimelineUpdatedPasswordCard(
                        entry = entry,
                        health = health[entry.id] ?: VaultHealth.None,
                        nowMillis = nowMillis,
                        expanded = expandedId == entry.id,
                        onToggle = { expandedId = if (expandedId == entry.id) null else entry.id },
                        onCopyOldPassword = {
                            if (entry.previousPassword.isNotEmpty()) {
                                copyCredential(vaultContext, entry.previousPassword)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                showPill("Old password copied")
                            }
                        },
                        onCopyNewPassword = {
                            copyPassword(entry)
                            showPill("Updated password copied")
                        },
                        onEdit = { editing = entry; initialImage = null; error = null },
                        onDelete = { deleteTarget = entry },
                        onUse = { markUsed(entry.id) },
                    )
                },
                deletedCard = { entry ->
                    TimelineDeletedPasswordCard(
                        entry = entry,
                        nowMillis = nowMillis,
                        busy = busy,
                        onRestore = {
                            if (!busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        vm.restoreFromTrash(entry.id)
                                        showPill("Password restored")
                                    } catch (e: CancellationException) { throw e }
                                    catch (_: Exception) { onMessage("Couldn't restore this password. Please try again.") }
                                    finally { busy = false }
                                }
                            }
                        },
                        onDeleteForever = {
                            if (!busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        vm.deleteFromTrash(entry.id)
                                        showPill("Deleted forever")
                                    } catch (e: CancellationException) { throw e }
                                    catch (_: Exception) { onMessage("Couldn't delete this password. Please try again.") }
                                    finally { busy = false }
                                }
                            }
                        },
                    )
                },
            )
            if (picked.isNotEmpty()) com.recall.app.ui.components.BottomActionArea(Modifier.align(Alignment.BottomCenter)) {
                val allPinned = entries.filter { it.id in picked }.all { it.favorite }
                Surface(shape = RoundedCornerShape(28.dp), color = VaultTonal, shadowElevation = 10.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { picked = emptySet() }) { Icon(Icons.Outlined.Close, "Clear selection", tint = VaultText) }
                        Text(if (picked.size == 1) "1 selected" else "${picked.size} selected", style = MaterialTheme.typography.titleSmall, color = VaultText, maxLines = 1, modifier = Modifier.weight(1f))
                        VaultSelectionAction(if (allPinned) "Unpin" else "Pin", Icons.Outlined.PushPin, VaultText) { bulkPin() }
                        VaultSelectionAction("Delete", Icons.Outlined.Delete, MaterialTheme.colorScheme.error) { confirmBulkDelete = true }
                    }
                }
            }
            }
        } else {
            val animatedTopPadding by animateDpAsState(
                targetValue = if (searchOpen) 84.dp else 20.dp,
                animationSpec = tween(durationMillis = 220),
                label = "vaultSearchTopPad",
            )
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, animatedTopPadding, 18.dp, 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    val cs = MaterialTheme.colorScheme
                    val countText = "${entries.size} ${if (entries.size == 1) "login" else "logins"} saved"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (showBackButton) {
                            com.recall.app.ui.components.RecallBackButton(onClick = onBack)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Passwords",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.4).sp,
                                ),
                                color = cs.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                onClick = { qrOpen = true },
                                shape = CircleShape,
                                color = cs.secondaryContainer,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.QrCodeScanner, "Scan QR code", tint = cs.onSecondaryContainer, modifier = Modifier.size(19.dp))
                                }
                            }
                            Surface(
                                onClick = { generatorOpen = true },
                                shape = CircleShape,
                                color = cs.tertiaryContainer,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.AutoAwesome, "Password generator", tint = cs.onTertiaryContainer, modifier = Modifier.size(19.dp))
                                }
                            }
                            Box {
                                Surface(
                                    onClick = { menuOpen = true },
                                    shape = CircleShape,
                                    color = cs.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Outlined.MoreVert, "More options", tint = cs.onSurface, modifier = Modifier.size(19.dp))
                                    }
                                }
                                optionsMenu(menuOpen) { menuOpen = false }
                            }
                        }
                    }
                    confirmation?.let { CardConfirmationMessage(it) }
                    if (entries.isNotEmpty() || trashItems.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        VaultFilterBar(
                            selectedCategory = selectedCategory,
                            categories = categories,
                            categoryCounts = categoryCounts,
                            totalCount = entries.size,
                            quickFilter = quickFilter,
                            onCategory = { selectedCategory = it },
                            onQuickFilter = { quickFilter = it },
                            onHistory = { historyOpen = true },
                            onNewCategory = { createCategory = true },
                        )
                    }
                }
                if (entries.isEmpty()) recallEmptyStateItem(
                    tint = RecallCategory.Passwords.tint,
                    art = EmptyStateArt.Passwords,
                    title = "No passwords saved",
                    message = "Keep logins safe behind your fingerprint, and copy them in one tap.",
                )
                if (entries.isNotEmpty() && filtered.isEmpty()) item {
                    RecallCard {
                        Text("No matching passwords")
                        Text("Try searching by service name, username, email, website, or category.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (isSearching && filtered.isNotEmpty() && quickFilter == null) {
                    item(key = "search-results") {
                        VaultTopSection("Search results", filtered.size) {
                            filtered.forEach { entry -> key("search-${entry.id}") { vaultRow(entry) } }
                        }
                    }
                }
                if (quickFilter == "New") {
                    if (quickList.isEmpty()) item(key = "quick-empty") {
                        RecallCard { Text("No newly added passwords") }
                    } else item(key = "quick-list") {
                        VaultTopSection("New", quickList.size) {
                            quickList.forEach { entry -> key(entry.id) { vaultRow(entry) } }
                        }
                    }
                }
                if (pinned.isNotEmpty()) item(key = "top-pinned") { VaultTopSection("Pinned", pinned.size) {
                    if (shrinkPinned) {
                        // Two tiles per row; an odd last one stretches across the full width.
                        pinned.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { entry -> key(entry.id) { compactRow(entry, Modifier.weight(1f)) } }
                            }
                        }
                    } else pinned.forEach { entry -> key(entry.id) { vaultRow(entry) } }
                } }
                if (featured.isNotEmpty()) item(key = "top-featured") { VaultTopSection("Shared", featured.size) { featured.forEach { entry -> key("featured-${entry.id}") { vaultRow(entry) } } } }
                groups.forEach { (section, sectionEntries) ->
                    item(key = "section-$section") {
                        val isCollapsed = section in collapsedSections
                        val rotation by animateFloatAsState(
                            targetValue = if (isCollapsed) -90f else 0f,
                            animationSpec = androidx.compose.animation.core.spring(
                                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
                            ),
                            label = "expandChevron"
                        )
                        Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        collapsedSections = if (isCollapsed) collapsedSections - section else collapsedSections + section
                                    }
                                    .padding(horizontal = 2.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(section, style = vaultSectionStyle(), color = VaultMuted)
                                Text(sectionEntries.size.toString(), style = vaultSectionStyle().copy(fontWeight = FontWeight.SemiBold), color = VaultMuted)
                                Spacer(Modifier.weight(1f))
                                Icon(
                                    imageVector = Icons.Outlined.ExpandMore,
                                    contentDescription = if (isCollapsed) "Expand category" else "Collapse category",
                                    tint = VaultMuted,
                                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation }
                                )
                            }
                            AnimatedVisibility(
                                visible = !isCollapsed,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    sectionEntries.forEach { entry -> key(entry.id) { vaultRow(entry) } }
                                }
                            }
                        }
                    }
                }
            }
            // Compact header + pinned search once the large header has scrolled away.
            AnimatedVisibility(
                visible = scrolledPast && entries.isNotEmpty(),
                modifier = Modifier.align(Alignment.TopCenter),
                enter = fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) +
                    slideInVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { -it / 3 },
                exit = fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) +
                    slideOutVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { -it / 3 },
            ) {
                Row(
                    Modifier.fillMaxWidth().recallTopGlow().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showBackButton) {
                        com.recall.app.ui.components.RecallBackButton(onClick = onBack)
                    }
                    VaultFilterBar(
                        selectedCategory = selectedCategory,
                        categories = categories,
                        categoryCounts = categoryCounts,
                        totalCount = entries.size,
                        quickFilter = quickFilter,
                        onCategory = { selectedCategory = it },
                        onQuickFilter = { quickFilter = it },
                        onHistory = { historyOpen = true },
                        onNewCategory = { createCategory = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            // Search: smoothly slides & expands in at the top with the keyboard ready.
            AnimatedVisibility(
                visible = searchOpen,
                modifier = Modifier.align(Alignment.TopCenter),
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it / 2 } + expandVertically(tween(220)),
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { -it / 2 } + shrinkVertically(tween(180)),
            ) {
                Row(
                    Modifier.fillMaxWidth().recallTopGlow()
                        .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.weight(1f)) { VaultSearchBar(query, autoFocus = true) { query = it } }
                    VaultTopButton(Icons.Outlined.Close, "Close search", size = 40.dp, plain = true) { searchOpen = false; query = "" }
                }
            }
            if (picked.isNotEmpty()) com.recall.app.ui.components.BottomActionArea(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) {
                // Selection bar: appears after holding a card. Tap more cards to add them, then Pin or Delete them all at once.
                val allPinned = entries.filter { it.id in picked }.all { it.favorite }
                Surface(shape = RoundedCornerShape(28.dp), color = VaultTonal, shadowElevation = 10.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { picked = emptySet() }) { Icon(Icons.Outlined.Close, "Clear selection", tint = VaultText) }
                        Text(if (picked.size == 1) "1 selected" else "${picked.size} selected", style = MaterialTheme.typography.titleSmall, color = VaultText, maxLines = 1, modifier = Modifier.weight(1f))
                        VaultSelectionAction(if (allPinned) "Unpin" else "Pin", Icons.Outlined.PushPin, VaultText) { bulkPin() }
                        VaultSelectionAction("Delete", Icons.Outlined.Delete, MaterialTheme.colorScheme.error) { confirmBulkDelete = true }
                    }
                }
            } else com.recall.app.ui.components.BottomActionArea(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) {
                // Floating Material You Expressive Add Login pill + Search pill.
                val cs = MaterialTheme.colorScheme
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = {
                            initialImage = null; editing = PasswordVaultEntry(UUID.randomUUID().toString(), ""); error = null
                        },
                        shape = CircleShape,
                        color = cs.primary,
                        contentColor = cs.onPrimary,
                        shadowElevation = 6.dp,
                        modifier = Modifier.weight(1f).height(50.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Outlined.Add, null, Modifier.size(20.dp), tint = cs.onPrimary)
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "Add Login",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = cs.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Surface(
                        onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" },
                        shape = CircleShape,
                        color = cs.secondaryContainer,
                        contentColor = cs.onSecondaryContainer,
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(50.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Search, "Search passwords", tint = cs.onSecondaryContainer, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
        // Short confirmation pill (password copied, favourite changed ...).
        AnimatedVisibility(
            visible = pill != null,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (duplicatesPageOpen) 28.dp else 92.dp),
            enter = fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) +
                slideInVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it / 2 },
            exit = fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
        ) {
            Surface(shape = CircleShape, color = VaultAccent, shadowElevation = 8.dp) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = VaultOnAccent)
                    Text(pillShown, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = VaultOnAccent)
                }
            }
        }
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleteTarget = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Move to trash?") },
            text = { Text("“${target.title.ifBlank { "This password" }}” goes to History and is deleted for good after ${PasswordVaultRepository.TRASH_DAYS} days. You can restore it until then.") },
            confirmButton = {
                TextButton(colors = recallTextButtonColors(), enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            vm.moveToTrash(target.id)
                            if (selectedId == target.id) selectedId = null
                            if (expandedId == target.id) expandedId = null
                            deleteTarget = null
                            onMessage("Moved to History")
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { onMessage("Couldn't move this password to trash. Please try again.") }
                        finally { busy = false }
                    }
                }) { Text("Move to trash", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(colors = recallTextButtonColors(), enabled = !busy, onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
    if (confirmBulkDelete) AlertDialog(
        onDismissRequest = { if (!busy) confirmBulkDelete = false },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(if (picked.size == 1) "Move 1 password to trash?" else "Move ${picked.size} passwords to trash?") },
        text = { Text("They go to History and are deleted for good after ${PasswordVaultRepository.TRASH_DAYS} days. You can restore them until then.") },
        confirmButton = {
            TextButton(colors = recallTextButtonColors(), enabled = !busy, onClick = {
                val ids = picked
                busy = true
                scope.launch {
                    try {
                        vm.moveToTrashMany(ids)
                        if (expandedId in ids) expandedId = null
                        picked = emptySet()
                        confirmBulkDelete = false
                        onMessage(if (ids.size == 1) "Moved to History" else "Moved ${ids.size} passwords to History")
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { onMessage("Couldn't move these passwords to trash. Please try again.") }
                    finally { busy = false }
                }
            }) { Text("Move to trash", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(colors = recallTextButtonColors(), enabled = !busy, onClick = { confirmBulkDelete = false }) { Text("Cancel") } },
    )
    if(createCategory) CategoryNameDialog(vm, onDismiss = { createCategory = false }, onSaved = { createCategory = false })
    renameCategory?.let { old -> CategoryNameDialog(vm, old,
        onDismiss = { renameCategory = null }, onSaved = { name ->
            if(selectedCategory.equals(old, true)) selectedCategory = name
            renameCategory = null
        }) }
    if (manageCategories) VaultPopup(
        title = "Reorder categories",
        subtitle = "Hold a category, then drag it up or down. This order is used on the vault screen.",
        icon = Icons.Outlined.SwapVert,
        onDismiss = { manageCategories = false },
    ) {
        val view = LocalView.current
        val orderState = remember(categories) { mutableStateOf(categories) }
        var dragging by remember { mutableStateOf<String?>(null) }
        var dragOffset by remember { mutableFloatStateOf(0f) }
        val order = orderState.value
        Column(Modifier.weight(1f, fill = false).heightIn(max = 380.dp).verticalScroll(rememberScrollState(), enabled = dragging == null), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (order.isEmpty()) Text("No categories yet. Create one to group your logins.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            order.forEach { name ->
                key(name) {
                    val active = dragging == name
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        shadowElevation = if (active) 8.dp else 0.dp,
                        modifier = Modifier.fillMaxWidth().zIndex(if (active) 1f else 0f).graphicsLayer {
                            translationY = if (active) dragOffset else 0f
                        }.pointerInput(name) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { _ ->
                                    dragging = name
                                    dragOffset = 0f
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                },
                                onDragCancel = { dragging = null; dragOffset = 0f },
                                onDragEnd = {
                                    val next = orderState.value
                                    dragging = null
                                    dragOffset = 0f
                                    scope.launch {
                                        try { vm.setSectionOrder(next) }
                                        catch (e: CancellationException) { throw e }
                                        catch (_: Exception) { onMessage("Couldn't reorder categories") }
                                    }
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    val height = size.height.toFloat().coerceAtLeast(1f)
                                    val list = orderState.value.toMutableList()
                                    var from = list.indexOfFirst { it.equals(name, true) }
                                    if (from < 0) return@detectDragGesturesAfterLongPress
                                    var moved = false
                                    while (dragOffset > height * 0.55f && from < list.lastIndex) {
                                        val item = list.removeAt(from)
                                        list.add(from + 1, item)
                                        dragOffset -= height
                                        from += 1
                                        moved = true
                                    }
                                    while (dragOffset < -height * 0.55f && from > 0) {
                                        val item = list.removeAt(from)
                                        list.add(from - 1, item)
                                        dragOffset += height
                                        from -= 1
                                        moved = true
                                    }
                                    if (moved) orderState.value = list
                                },
                            )
                        },
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.DragIndicator, null, Modifier.padding(end = 10.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val count = entries.count { it.section.equals(name, true) }
                                Text(if (count == 1) "1 password" else "$count passwords", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!name.equals("Uncategorized", true)) {
                                IconButton(colors = recallIconButtonColors(), onClick = { manageCategories = false; renameCategory = name }) { Icon(Icons.Outlined.Edit, "Rename $name") }
                                val passwordCount = entries.count { it.section.equals(name, true) }
                                DeleteAction({
                                    if (passwordCount == 0) {
                                        scope.launch {
                                            try { vm.deleteSection(name); onMessage("Category deleted") }
                                            catch (e: CancellationException) { throw e }
                                            catch (_: Exception) { onMessage("Couldn't delete this category. Please try again.") }
                                        }
                                    } else {
                                        manageCategories = false; deleteCategory = name
                                    }
                                }, "Delete category $name")
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { manageCategories = false; createCategory = true },
                modifier = Modifier.weight(1f).height(48.dp), shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("New", maxLines = 1) }
            PrimaryButton("Done", { manageCategories = false }, Modifier.weight(1f))
        }
    }
    deleteCategory?.let { name -> AlertDialog(onDismissRequest = { if(!categoryDeleting) deleteCategory = null },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Delete “$name”?") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${entries.count { it.section.equals(name, true) }} passwords will be moved to Uncategorized. Your passwords will not be deleted.")

        } }, confirmButton = { TextButton(colors = recallTextButtonColors(), enabled = !categoryDeleting, onClick = {
            categoryDeleting = true
            scope.launch {
                try { vm.deleteSection(name); deleteCategory = null; onMessage("Category deleted; passwords kept") }
                catch(e: CancellationException) { throw e }
                catch(_: Exception) { onMessage("Couldn't delete this category. Please try again.") }
                finally { categoryDeleting = false }
            }
        }) { Text(if(categoryDeleting) "Deleting…" else "Delete Category", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(colors = recallTextButtonColors(), enabled = !categoryDeleting, onClick = { deleteCategory = null }) { Text("Cancel") } }) }
    if (generatorOpen) PasswordGeneratorDialog(
        onDismiss = { generatorOpen = false },
        onCopy = { copyCredential(vaultContext, it); showPill("Password copied") },
        onSave = { pw ->
            generatorOpen = false
            initialImage = null
            editing = PasswordVaultEntry(UUID.randomUUID().toString(), "", password = pw); error = null
        },
    )
    if (importingPasswords) PasswordImportDialog(vm, authenticateImport, onDismiss = { importingPasswords = false })
    if (qrOpen) QrScannerDialog(
        onFound = { raw ->
            qrOpen = false
            val draft = QrPasswordParser.parse(raw)
            initialImage = null
            editing = PasswordVaultEntry(
                id = UUID.randomUUID().toString(), title = draft.title, username = draft.username, password = draft.password,
                note = draft.note, section = draft.section, website = draft.website,
            )
            error = null
        },
        onCancel = { qrOpen = false },
    )
    val edit = editing
    val selected = entries.firstOrNull { it.id == selectedId }
    if (edit != null) {
        PasswordEditor(edit, initialImage, vm, busy, error,
            onDismiss = { if (!busy) { editing = null; initialImage = null; error = null; discardCapture() } },
            onSave = { draft, image ->
                if (!busy) {
                    busy = true; error = null
                    scope.launch {
                        try {
                            val file = if (image != null) vm.attachImage(draft.id, image)
                                ?: error("Image import failed") else draft.imageFile
                            vm.save(draft.copy(imageFile = file))
                            // Close the editor AND the details sheet it was opened from; otherwise the details
                            // sheet appears in its place and the editor looks like it never closed.
                            editing = null; initialImage = null; selectedId = null; discardCapture()
                            confirmation = "Password saved"
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { error = "Couldn't save this password. Please try again." }
                        finally { busy = false }
                    }
                }
            })
    } else if (selected != null) {
        PasswordDetails(selected, vm, busy, error,
            onDismiss = { if (!busy) { selectedId = null; error = null } },
            onEdit = { editing = selected; initialImage = null; error = null },
            onMessage = onMessage,
            onDelete = {
                if (!busy) {
                    busy = true; error = null
                    scope.launch {
                        try { vm.moveToTrash(selected.id); selectedId = null; onMessage("Moved to History") }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { error = "Couldn't move this password to trash. Please try again." }
                        finally { busy = false }
                    }
                }
            })
    }
}

// Bright Material You Expressive surface tokens for Password Manager cards & pills.
private val VaultCardBg: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh
private val VaultCardBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
private val VaultRoundBg: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh
private val VaultRoundBorder: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
private val VaultText: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
private val VaultMuted: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val VaultAccent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
private val VaultOnAccent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onPrimary
private val VaultTonal: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHighest
private val HealthGood = Color(0xFF5EE08A)
private val HealthReused = Color(0xFFFF7A7A)

// Card accent by password strength: red = weak, green = good, blue = strong.
private val StrengthWeakColor = Color(0xFFFF6B5B)
private val StrengthGoodColor = Color(0xFF4ADE80)
private val StrengthStrongColor = Color(0xFF5EA4FF)
private val VaultPinTint = Color(0xFFFBBF24)
private val VaultNewTint = Color(0xFFFBBF24)
private val VaultUpdatedTint = Color(0xFF60A5FA)
private val VaultRecentTint = Color(0xFF34D399)
private val VaultSharedTint = Color(0xFF5EEAD4)
private val VaultDuplicateTint = Color(0xFFC4B5FD)

/** In-memory only. Never saved: worked out from the decrypted entries each time the vault changes. */
private enum class VaultHealth { None, Weak, Good, Strong }

private fun VaultHealth.accent(): Color? = when (this) {
    VaultHealth.Weak -> StrengthWeakColor
    VaultHealth.Good -> StrengthGoodColor
    VaultHealth.Strong -> StrengthStrongColor
    VaultHealth.None -> null
}

private const val SHARED_SECTION = "Shared Vault"
private const val NEW_WINDOW_MS = 3L * 24 * 60 * 60 * 1000
private const val FEATURED_LIMIT = 6
private const val RECENT_WINDOW_MS = 7L * 24 * 60 * 60 * 1000
private const val RECENT_USE_WINDOW_MS = 30L * 24 * 60 * 60 * 1000

private fun isSharedEntry(e: PasswordVaultEntry) = e.section.equals(SHARED_SECTION, true) || e.section.equals("Shared", true)
private fun isNewEntry(e: PasswordVaultEntry, now: Long) = e.createdAt > 0L && now - e.createdAt < NEW_WINDOW_MS && !isUpdatedEntry(e, now)
private fun isRecentUsedEntry(e: PasswordVaultEntry, now: Long) = e.lastUsedAt > 0L && now - e.lastUsedAt < RECENT_WINDOW_MS
/** A password counts as recently used only after the password itself was copied or revealed. */
private fun isHistoryRecentUse(e: PasswordVaultEntry, now: Long) = e.lastUsedAt > 0L && now - e.lastUsedAt < RECENT_USE_WINDOW_MS
private fun isUpdatedEntry(e: PasswordVaultEntry, now: Long): Boolean {
    val hasPriorChange = e.previousPassword.isNotEmpty() || e.previousUsername.isNotEmpty() || e.previousTitle.isNotEmpty() ||
        (e.createdAt > 0L && e.updatedAt > e.createdAt + 1500L)
    return hasPriorChange && e.updatedAt > 0L && (now - e.updatedAt < RECENT_WINDOW_MS || e.previousPassword.isNotEmpty() || e.previousUsername.isNotEmpty() || e.previousTitle.isNotEmpty())
}

private val searchFiller = setOf(
    "password", "passwords", "pass", "login", "logins", "account", "accounts", "the", "my", "for", "a", "an", "of", "to", "and",
)
private val searchAliases = mapOf(
    "fb" to "facebook",
    "ig" to "instagram",
    "insta" to "instagram",
    "gh" to "github",
    "yt" to "youtube",
    "amz" to "amazon",
    "goog" to "google",
    "ms" to "microsoft",
    "wa" to "whatsapp",
)
private val siteNoise = setOf("com", "net", "org", "io", "co", "www", "html", "uk", "in")

private fun levenshteinAtMost1(a: String, b: String): Boolean {
    if (a == b) return true
    val la = a.length
    val lb = b.length
    if (kotlin.math.abs(la - lb) > 1) return false
    var i = 0
    var j = 0
    var edits = 0
    while (i < la && j < lb) {
        if (a[i] == b[j]) {
            i++; j++
        } else {
            edits++
            if (edits > 1) return false
            if (la > lb) i++ else if (lb > la) j++ else { i++; j++ }
        }
    }
    if (i < la || j < lb) edits++
    return edits <= 1
}

private fun searchTokenVariants(token: String): List<String> {
    val out = ArrayList<String>(3)
    out.add(token)
    searchAliases[token]?.let { out.add(it) }
    val host = token.removePrefix("www.").substringBefore('/').substringBefore('?')
    if ('.' in host) {
        val label = host.substringBefore('.')
        if (label.length >= 2) out.add(label)
    }
    return out.distinct()
}

private fun scoreSearchKey(
    key: String,
    title: String,
    titleWords: List<String>,
    username: String,
    userParts: List<String>,
    website: String,
    siteParts: List<String>,
    section: String,
    sectionWords: List<String>,
    note: String,
    password: String,
): Int {
    var score = 0
    val short = key.length < 3
    when {
        title == key -> score += 900
        !short && title.startsWith(key) -> score += 550
        titleWords.any { it == key } -> score += 480
        key.length >= 2 && titleWords.any { it.startsWith(key) } -> score += 380
        !short && key.length >= 4 && title.contains(key) -> score += 180
        key.length >= 5 && titleWords.any { it.length >= 5 && levenshteinAtMost1(it, key) } -> score += 160
    }
    when {
        username == key -> score += 600
        !short && username.startsWith(key) -> score += 340
        userParts.any { it == key } -> score += 320
        key.length >= 2 && userParts.any { it.startsWith(key) } -> score += 280
        !short && key.length >= 4 && username.contains(key) -> score += 140
    }
    when {
        siteParts.any { it == key } -> score += 360
        key.length >= 3 && website.startsWith(key) -> score += 300
        key.length >= 2 && siteParts.any { it.startsWith(key) } -> score += 260
        !short && key.length >= 4 && website.contains(key) -> score += 120
    }
    when {
        section == key || sectionWords.any { it == key } -> score += 200
        key.length >= 2 && (section.startsWith(key) || sectionWords.any { it.startsWith(key) }) -> score += 140
        !short && key.length >= 4 && section.contains(key) -> score += 80
    }
    if (!short && key.length >= 4 && note.contains(key)) score += 40
    if (password.isNotEmpty() && key.length >= 4) {
        when {
            password == key -> score += 700
            password.startsWith(key) -> score += 280
        }
    }
    return score
}

private fun scorePasswordSearchMatch(entry: PasswordVaultEntry, rawQuery: String): Int {
    val clean = rawQuery.trim().lowercase(java.util.Locale.ROOT)
    if (clean.isEmpty()) return 1
    val rawTokens = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (rawTokens.isEmpty()) return 1
    val meaningful = rawTokens.filter { it !in searchFiller }
    val tokens = if (meaningful.isEmpty()) rawTokens else meaningful

    val title = entry.title.trim().lowercase(java.util.Locale.ROOT)
    val username = entry.username.trim().lowercase(java.util.Locale.ROOT)
    val website = entry.effectiveWebsite.trim().lowercase(java.util.Locale.ROOT)
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .substringBefore('/')
        .substringBefore('?')
    val section = entry.section.trim().lowercase(java.util.Locale.ROOT)
    val note = entry.note.trim().lowercase(java.util.Locale.ROOT)
    val password = entry.password.lowercase(java.util.Locale.ROOT)
    val titleWords = title.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    val userParts = username.split(Regex("[@._\\-+]+")).filter { it.isNotEmpty() }
    val siteParts = website.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() && it !in siteNoise }
    val sectionWords = section.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

    var totalScore = 0
    if (title == clean) totalScore += 1200
    else if (title.startsWith(clean)) totalScore += 700
    else if (clean.length >= 4 && title.contains(clean)) totalScore += 350

    for (token in tokens) {
        var tokenScore = 0
        for (key in searchTokenVariants(token)) {
            val scored = scoreSearchKey(key, title, titleWords, username, userParts, website, siteParts, section, sectionWords, note, password)
            if (scored > tokenScore) tokenScore = scored
        }
        if (tokenScore == 0) return 0
        totalScore += tokenScore
    }
    return totalScore
}

/** Side bar in the card's strength colour, drawn on the left edge only (no background colour wash). */
private fun Modifier.vaultAccentGlow(accent: Color): Modifier = drawBehind {
    val inset = 14.dp.toPx()
    drawRoundRect(
        color = accent,
        topLeft = Offset(-2.dp.toPx(), inset),
        size = Size(6.dp.toPx(), size.height - 2 * inset),
        cornerRadius = CornerRadius(3.dp.toPx()),
    )
}

/** Heading plus cards for the Pinned, Search, and New/recent/shared groups at the top of the vault. */
@Composable
private fun VaultTopSection(title: String, count: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = vaultSectionStyle(), color = VaultMuted)
            Text(count.toString(), style = vaultSectionStyle().copy(fontWeight = FontWeight.SemiBold), color = VaultMuted)
        }
        Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

/** Small label shown on the right of a card (New, Shared, Duplicate, "2m ago"). */
@Composable
private fun VaultTag(text: String, tint: Color) {
    Box(
        Modifier.height(22.dp).clip(RoundedCornerShape(8.dp)).background(tint.copy(alpha = .16f)).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1) }
}

/** Trash icon for the vault header. The badge shows how many deleted passwords can still be restored. */
@Composable
private fun VaultTrashButton(count: Int, size: androidx.compose.ui.unit.Dp = 44.dp, onClick: () -> Unit) {
    Box {
        VaultTopButton(Icons.Outlined.DeleteOutline, if (count > 0) "Trash, $count deleted passwords" else "Trash", size = size, plain = true, onClick = onClick)
        if (count > 0) Box(
            Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 2.dp).defaultMinSize(minWidth = 16.dp).height(16.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.error).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) { Text(count.toString(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onError, maxLines = 1) }
    }
}

private val categoryPalette = listOf(Color(0xFFFF9F7A), Color(0xFFDDF56F), Color(0xFF7FE0C8), Color(0xFFE9A3BA), Color(0xFFB0A4FF))

private fun categoryColor(name: String): Color {
    val n = name.lowercase(java.util.Locale.ROOT)
    return when {
        "social" in n -> Color(0xFFFF8FB1)
        "work" in n -> Color(0xFF8AB4FF)
        "entertain" in n -> Color(0xFF5EE08A)
        "financ" in n || "bank" in n -> Color(0xFFFFC15C)
        "shop" in n -> Color(0xFFC4A5FF)
        "website" in n -> Color(0xFF6FD6E8)
        n == "uncategorized" || n == "other" -> Color(0xFF9A9AA6)
        else -> categoryPalette[(n.hashCode() and 0x7fffffff) % categoryPalette.size]
    }
}

private fun brandTint(title: String): Color {
    val t = title.lowercase(java.util.Locale.ROOT)
    return when {
        "google" in t -> Color(0xFF8AB4FF)
        "github" in t -> Color(0xFFE4E4E7)
        "instagram" in t -> Color(0xFFFF8FB1)
        "discord" in t -> Color(0xFFB5A4FF)
        else -> avatarTint(title.ifBlank { "?" })
    }
}

@Composable
private fun vaultSectionStyle() =
    MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun VaultTopButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, size: androidx.compose.ui.unit.Dp = 44.dp, plain: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .then(if (plain) Modifier else Modifier.background(VaultRoundBg).border(1.dp, VaultRoundBorder, CircleShape))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, Modifier.size(20.dp), tint = VaultText) }
}

/**
 * The three pills under the Pass Manager title: category picker, "New" filter and "History". Used both in the big
 * header and in the slim bar that stays pinned once the big header has scrolled away.
 */
@Composable
private fun VaultFilterBar(
    selectedCategory: String?,
    categories: List<String>,
    categoryCounts: Map<String, Int>,
    totalCount: Int,
    quickFilter: String?,
    onCategory: (String?) -> Unit,
    onQuickFilter: (String?) -> Unit,
    onHistory: () -> Unit,
    onNewCategory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            val chevron by animateFloatAsState(
                if (menuOpen) 180f else 0f,
                androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
                ),
                label = "categoryChevron",
            )
            Surface(
                onClick = { menuOpen = true },
                shape = RoundedCornerShape(19.dp),
                color = RecallGlass,
                border = BorderStroke(1.dp, if (selectedCategory != null) VaultAccent else RecallGlassEdge),
                modifier = Modifier.fillMaxWidth().height(34.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Outlined.Folder, "Select category", Modifier.size(16.dp), tint = VaultText)
                    Text(selectedCategory ?: "All categories", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = VaultText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.ExpandMore, null, Modifier.size(14.dp).graphicsLayer { rotationZ = chevron }, tint = VaultText)
                }
            }
            RecallDropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.heightIn(max = 380.dp).widthIn(min = 260.dp),
            ) {
                Text(
                    "Filter by category",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = VaultMuted,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 6.dp),
                )
                VaultFilterRow("All categories", totalCount, selectedCategory == null) { onCategory(null); menuOpen = false }
                categories.forEach { name ->
                    VaultFilterRow(name, categoryCounts[name] ?: 0, name.equals(selectedCategory, true)) {
                        onCategory(name); menuOpen = false
                    }
                }
                RecallMenuDivider()
                DropdownMenuItem(
                    text = { Text("New category", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = VaultText) },
                    leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = VaultText) },
                    onClick = { menuOpen = false; onNewCategory() },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        listOf("New").forEach { label ->
            val on = quickFilter == label
            Surface(
                onClick = { onQuickFilter(if (on) null else label) },
                shape = RoundedCornerShape(19.dp),
                color = if (on) VaultAccent.copy(alpha = 0.18f) else RecallGlass,
                border = BorderStroke(1.dp, if (on) VaultAccent else RecallGlassEdge),
                modifier = Modifier.height(34.dp),
            ) {
                Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = if (on) VaultAccent else VaultText, maxLines = 1)
                }
            }
        }
        Surface(
            onClick = { onHistory() },
            shape = RoundedCornerShape(19.dp),
            color = RecallGlass,
            border = BorderStroke(1.dp, RecallGlassEdge),
            modifier = Modifier.height(34.dp),
        ) {
            Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text("History", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = VaultText, maxLines = 1)
            }
        }
    }
}

@Composable
private fun VaultSearchBar(query: String, autoFocus: Boolean = false, onQuery: (String) -> Unit) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Opens with the cursor ready so typing can start straight away.
    if (autoFocus) LaunchedEffect(Unit) { delay(120); runCatching { focus.requestFocus() } }
    Surface(
        shape = RoundedCornerShape(21.dp),
        color = RecallGlass,
        border = BorderStroke(1.dp, RecallGlassEdge),
        modifier = Modifier.fillMaxWidth().height(42.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = VaultMuted)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text("Search passwords", style = MaterialTheme.typography.bodyMedium, color = VaultMuted, maxLines = 1)
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = VaultText),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(VaultText),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (query.isNotEmpty()) {
                Box(Modifier.size(24.dp).clip(CircleShape).clickable { onQuery("") }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, "Clear search", Modifier.size(14.dp), tint = VaultMuted)
                }
            }
        }
    }
}

@Composable
private fun VaultFilterChip(label: String, dot: Color?, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(19.dp),
        color = if (selected) VaultAccent else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) VaultAccent else VaultCardBorder),
        modifier = Modifier.height(38.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (dot != null) Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = if (selected) VaultOnAccent else VaultMuted, maxLines = 1)
        }
    }
}

@Composable
private fun VaultFilterRow(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = VaultText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
            Icon(
                if (label == "All categories") Icons.Outlined.GridView else Icons.Outlined.Folder,
                null,
                Modifier.size(18.dp),
                tint = if (selected) VaultAccent else VaultMuted,
            )
        },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = VaultMuted)
                if (selected) Icon(Icons.Outlined.Check, "Selected", Modifier.size(18.dp), tint = VaultAccent) else Spacer(Modifier.size(18.dp))
            }
        },
        onClick = onClick,
        modifier = Modifier.heightIn(min = 46.dp).background(if (selected) VaultTonal.copy(alpha = .6f) else Color.Transparent),
    )
}

@Composable
private fun VaultMenuSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
        color = VaultMuted,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun VaultMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    badge: String? = null,
    badgeTint: Color = VaultAccent,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                color = VaultText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(VaultTonal),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(17.dp), tint = VaultText)
            }
        },
        trailingIcon = if (badge != null) {
            {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeTint.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = badgeTint,
                        maxLines = 1,
                    )
                }
            }
        } else null,
        onClick = onClick,
        modifier = Modifier.heightIn(min = 46.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
    )
}

@Composable
private fun VaultOptionsMenu(
    expanded: Boolean, onDismiss: () -> Unit,
    onCreate: () -> Unit, onReorder: () -> Unit, onImport: () -> Unit,
    onScanDuplicates: () -> Unit,
    duplicateCount: Int,
    shrinkPinned: Boolean,
    onToggleShrink: () -> Unit,
    allCollapsed: Boolean,
    hasSections: Boolean,
    onToggleAllSections: () -> Unit,
) {
    RecallDropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.widthIn(min = 248.dp, max = 280.dp)) {
        VaultMenuSectionLabel("CATEGORIES")
        VaultMenuRow(Icons.Outlined.CreateNewFolder, "New category", onClick = onCreate)
        VaultMenuRow(Icons.Outlined.SwapVert, "Reorder categories", onClick = onReorder)

        RecallMenuDivider()
        VaultMenuSectionLabel("TOOLS")
        VaultMenuRow(
            icon = Icons.Outlined.ContentCopy,
            title = "Scan duplicate passwords",
            badge = if (duplicateCount > 0) duplicateCount.toString() else null,
            badgeTint = VaultDuplicateTint,
            onClick = onScanDuplicates,
        )
        VaultMenuRow(Icons.Outlined.FileDownload, "Import passwords", onClick = onImport)

        RecallMenuDivider()
        VaultMenuSectionLabel("VIEW")
        VaultMenuRow(
            icon = if (shrinkPinned) Icons.Outlined.UnfoldMore else Icons.Outlined.GridView,
            title = if (shrinkPinned) "Expand pinned cards" else "Compact pinned cards",
            onClick = onToggleShrink,
        )
        if (hasSections) {
            VaultMenuRow(
                icon = if (allCollapsed) Icons.Outlined.UnfoldMore else Icons.Outlined.UnfoldLess,
                title = if (allCollapsed) "Expand all categories" else "Collapse all categories",
                onClick = onToggleAllSections,
            )
        }
    }
}

@Composable
private fun VaultRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, primary: Boolean,
    enabled: Boolean = true, iconTint: Color? = null, onClick: () -> Unit,
) {
    val fg = iconTint ?: if (primary) VaultOnAccent else VaultText
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .background(if (primary) VaultAccent else Color.Transparent)
            .then(if (primary) Modifier else Modifier.border(1.dp, VaultCardBorder, CircleShape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, Modifier.size(18.dp), tint = if (enabled) fg else fg.copy(alpha = .35f)) }
}

/** Key button; after a copy it turns into a check with a ring that counts down the 30 s until the clipboard is cleared. */
@Composable
private fun CopyKeyButton(description: String, copied: Boolean, copiedAt: Long, enabled: Boolean, onClick: () -> Unit) {
    val progress = remember(copiedAt) { Animatable(1f) }
    LaunchedEffect(copied, copiedAt) {
        if (copied) { progress.snapTo(1f); progress.animateTo(0f, tween(30_000, easing = LinearEasing)) }
    }
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        VaultRoundButton(
            if (copied) Icons.Outlined.Check else Icons.Outlined.VpnKey, description,
            primary = !copied, enabled = enabled, iconTint = if (copied) HealthGood else null, onClick = onClick,
        )
        if (copied) Canvas(Modifier.size(40.dp)) {
            val stroke = 2.5.dp.toPx()
            drawArc(
                color = HealthGood, startAngle = -90f, sweepAngle = 360f * progress.value, useCenter = false,
                topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun VaultChip(text: String, bg: Color, fg: Color, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold), color = fg, maxLines = 1) }
}

@Composable
private fun VaultActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, border: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, border), modifier = modifier.height(44.dp)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(17.dp), tint = tint)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint)
        }
    }
}

/** Swipe right to copy the username / email, left to copy the password. The card always springs back; the copy happens via the callbacks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeVaultRow(
    enabled: Boolean = true,
    onCopyUsername: () -> Unit,
    onCopyPassword: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    content: @Composable () -> Unit,
) {
    val copyUser by rememberUpdatedState(onCopyUsername)
    val copyPass by rememberUpdatedState(onCopyPassword)
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> copyUser()
            SwipeToDismissBoxValue.EndToStart -> copyPass()
            SwipeToDismissBoxValue.Settled -> Unit
        }
        false
    })
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        modifier = modifier.excludeFromPageSwipe(),
        backgroundContent = {
            val direction = state.dismissDirection
            if (direction != SwipeToDismissBoxValue.Settled) {
                val username = direction == SwipeToDismissBoxValue.StartToEnd
                val bg = MaterialTheme.colorScheme.primary
                val fg = MaterialTheme.colorScheme.onPrimary
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(if (compact) 14.dp else 16.dp)).background(bg).padding(horizontal = if (compact) 12.dp else 20.dp),
                    contentAlignment = if (username) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (username) Icon(Icons.Outlined.AlternateEmail, null, Modifier.size(18.dp), tint = fg)
                        Text(
                            // The small tiles are narrow, so they use short labels.
                            if (compact) (if (username) "Username" else "Password") else if (username) "Copy username / email" else "Copy password",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = fg,
                        )
                        if (!username) Icon(Icons.Outlined.VpnKey, null, Modifier.size(18.dp), tint = fg)
                    }
                }
            }
        },
    ) { content() }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun VaultCard(
    entry: PasswordVaultEntry, health: VaultHealth, duplicate: Boolean, nowMillis: Long, expanded: Boolean,
    selecting: Boolean, selected: Boolean,
    onToggle: () -> Unit, onLongPress: () -> Unit,
    onEdit: () -> Unit, onDelete: () -> Unit, onDetails: () -> Unit,
    onUse: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    var reveal by remember(entry.id, expanded) { mutableStateOf(false) }
    val hasMore = entry.note.isNotBlank() || entry.effectiveWebsite.isNotBlank() || entry.imageFile != null
    val hasPassword = entry.password.isNotEmpty()
    val name = entry.title.ifBlank { "Untitled password" }
    val shape = RoundedCornerShape(16.dp)
    val accent = health.accent()
    // Status tags shown on the normal password card: Shared, Updated, Recent (recently used), New, and Duplicate.
    val statusTags = remember(entry, nowMillis, duplicate) {
        buildList {
            if (isSharedEntry(entry)) add("Shared" to VaultSharedTint)
            if (isUpdatedEntry(entry, nowMillis)) add("Updated" to VaultUpdatedTint)
            else if (isNewEntry(entry, nowMillis)) add("New" to VaultNewTint)
            if (isRecentUsedEntry(entry, nowMillis)) add("Recent" to VaultRecentTint)
            if (duplicate) add("Duplicate" to VaultDuplicateTint)
        }.take(2)
    }
    Box(Modifier.fillMaxWidth()) {
        Surface(shape = shape, color = VaultCardBg, border = if (selected) BorderStroke(2.dp, VaultAccent) else null, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.animateContentSize()) {
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(onClick = onToggle, onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress() })
                        .padding(start = 20.dp, top = 9.dp, end = 14.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp), color = VaultText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (entry.imageFile != null) Icon(Icons.Outlined.Image, null, Modifier.size(12.dp), tint = VaultMuted)
                            Text(
                                entry.username.ifBlank { if (entry.imageFile != null) "Encrypted image" else "Saved credential" },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), color = VaultMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (statusTags.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            statusTags.forEach { (text, tint) -> VaultTag(text, tint) }
                        }
                    }
                    if (selecting) {
                        Icon(
                            if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            if (selected) "Selected" else "Not selected", Modifier.size(22.dp), tint = if (selected) VaultAccent else VaultMuted,
                        )
                    } else if (expanded) {
                        Icon(Icons.Outlined.KeyboardArrowUp, "Collapse $name", Modifier.size(22.dp), tint = VaultMuted)
                    }
                }
            if (expanded) {
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = VaultCardBorder)
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Password", style = MaterialTheme.typography.labelMedium, color = VaultMuted)
                            Text(
                                if (!hasPassword) "Not added" else if (reveal) entry.password else "••••••••••",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = if (reveal) 0.sp else 2.sp),
                                color = VaultText,
                                maxLines = if (reveal) Int.MAX_VALUE else 1,
                                softWrap = reveal,
                                overflow = if (reveal) TextOverflow.Clip else TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics { contentDescription = if (reveal) "Password shown" else "Password hidden" },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VaultRoundButton(
                                if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (reveal) "Hide password" else "Show password",
                                primary = false,
                                enabled = hasPassword,
                            ) {
                                val next = !reveal
                                reveal = next
                                if (next) onUse()
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (entry.updatedAt > 0L) {
                            val date = remember(entry.updatedAt) { java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(entry.updatedAt)) }
                            VaultChip("Updated $date", VaultTonal, VaultText)
                        }
                        if (hasMore) VaultChip("Notes & files", VaultTonal, VaultText, onClick = onDetails)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        VaultActionButton("Edit", Icons.Outlined.Edit, VaultText, VaultRoundBorder, Modifier.weight(1f), onEdit)
                        VaultActionButton("Trash", Icons.Outlined.Delete, HealthReused, HealthReused.copy(alpha = .35f), Modifier.weight(1f), onDelete)
                    }
                }
            }
        }
        }
        // Strength glow and side bar, drawn over the card like the reminder cards. Draw-only, so taps still reach the card.
        if (accent != null) Box(Modifier.matchParentSize().clip(shape).vaultAccentGlow(accent))
    }
}

/** One labelled action on the selection bar (Pin, Delete). */
@Composable
private fun VaultSelectionAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.height(40.dp).clip(CircleShape).background(tint.copy(alpha = .12f))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint)
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1)
    }
}

/**
 * The Pass Manager's own trash: deleted passwords wait here for [PasswordVaultRepository.TRASH_DAYS] days before they are removed
 * for good. It is separate from the Library bin and keeps the secure-window flag like the rest of the vault.
 */
@Composable
private fun PasswordTrashSheet(vm: PasswordVaultViewModel, onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val items by vm.trash.collectAsState()
    val scope = rememberCoroutineScope()
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmForever by remember { mutableStateOf<PasswordVaultEntry?>(null) }
    var working by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val now = remember(items) { System.currentTimeMillis() }
    fun runTrash(done: String, failed: String, block: suspend () -> Unit) {
        if (working) return
        working = true
        scope.launch {
            try { block(); onMessage(done) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { onMessage(failed) }
            finally { working = false }
        }
    }
    VaultSheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Trash", style = MaterialTheme.typography.headlineSmall)
                Text("Deleted passwords stay here for ${PasswordVaultRepository.TRASH_DAYS} days. This trash is separate from the Library bin.",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            IconButton(onClick = onDismiss, colors = IconButtonDefaults.iconButtonColors(containerColor = colors.surfaceVariant, contentColor = colors.onSurface)) {
                Icon(Icons.Outlined.Close, "Close trash")
            }
        }
        if (items.isEmpty()) {
            Text("Trash is empty.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth(), textAlign = TextAlign.Center)
        } else {
            items.forEach { item ->
                key(item.id) {
                    val daysLeft = (PasswordVaultRepository.TRASH_DAYS - (now - item.deletedAt) / (24L * 60 * 60 * 1000)).toInt().coerceIn(0, PasswordVaultRepository.TRASH_DAYS)
                    Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceVariant) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title.ifBlank { "Untitled password" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    (item.username.ifBlank { item.section.ifBlank { "Saved credential" } }) + " · " + (if (daysLeft == 1) "1 day left" else "$daysLeft days left"),
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            // Filled round button so Restore reads as the main action next to the red delete-forever.
                            Box(
                                Modifier.padding(horizontal = 4.dp).size(40.dp).clip(CircleShape).background(colors.primary.copy(alpha = if (working) .4f else 1f))
                                    .clickable(enabled = !working, role = Role.Button) { runTrash("Password restored", "Couldn't restore this password. Please try again.") { vm.restoreFromTrash(item.id) } },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Outlined.Restore, "Restore ${item.title.ifBlank { "password" }}", Modifier.size(20.dp), tint = colors.onPrimary) }
                            IconButton(enabled = !working, onClick = { confirmForever = item }) {
                                Icon(Icons.Outlined.DeleteForever, "Delete ${item.title.ifBlank { "password" }} forever", tint = colors.error)
                            }
                        }
                    }
                }
            }
            OutlinedButton(onClick = { confirmEmpty = true }, enabled = !working, modifier = Modifier.fillMaxWidth().height(48.dp), shape = CircleShape,
                border = BorderStroke(1.dp, colors.error.copy(alpha = .45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error, disabledContentColor = colors.onSurfaceVariant)) {
                Icon(Icons.Outlined.DeleteForever, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Empty trash")
            }
        }
    }
    confirmForever?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmForever = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Delete forever?") },
            text = { Text("“${target.title.ifBlank { "This password" }}” and its attached image will be removed for good. This can't be undone.") },
            confirmButton = {
                TextButton(colors = recallTextButtonColors(), onClick = {
                    confirmForever = null
                    runTrash("Password deleted", "Couldn't delete this password. Please try again.") { vm.deleteFromTrash(target.id) }
                }) { Text("Delete forever", color = colors.error) }
            },
            dismissButton = { TextButton(colors = recallTextButtonColors(), onClick = { confirmForever = null }) { Text("Cancel") } },
        )
    }
    if (confirmEmpty) AlertDialog(
        onDismissRequest = { confirmEmpty = false },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Empty trash?") },
        text = { Text("Every password in the trash and its attached image will be removed for good. This can't be undone.") },
        confirmButton = {
            TextButton(colors = recallTextButtonColors(), onClick = {
                confirmEmpty = false
                runTrash("Trash emptied", "Couldn't empty the trash. Please try again.") { vm.emptyTrash() }
            }) { Text("Empty trash", color = colors.error) }
        },
        dismissButton = { TextButton(colors = recallTextButtonColors(), onClick = { confirmEmpty = false }) { Text("Cancel") } },
    )
}

/** Bottom sheet that keeps the secure-window flag, so details and the editor stay hidden from screenshots and recents. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = Color.Black.copy(alpha = .6f),
        properties = ModalBottomSheetProperties(securePolicy = SecureFlagPolicy.SecureOn),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

private fun passwordStrength(value: String): Int {
    if (value.isEmpty()) return 0
    var classes = 0
    if (value.any { it.isLowerCase() }) classes++
    if (value.any { it.isUpperCase() }) classes++
    if (value.any { it.isDigit() }) classes++
    if (value.any { !it.isLetterOrDigit() }) classes++
    return when {
        value.length < 8 -> 1
        value.length < 12 -> if (classes >= 3) 3 else 2
        else -> if (classes >= 3) 4 else 3
    }
}

private fun generatePassword(length: Int = 16, useUpper: Boolean = true, useDigits: Boolean = true, useSymbols: Boolean = true): String {
    val lower = "abcdefghijkmnopqrstuvwxyz"
    val upper = if (useUpper) "ABCDEFGHJKLMNPQRSTUVWXYZ" else ""
    val digits = if (useDigits) "23456789" else ""
    val symbols = if (useSymbols) "!@#$%^&*-_=+?" else ""
    val all = lower + upper + digits + symbols
    val random = java.security.SecureRandom()
    val chars = mutableListOf(lower[random.nextInt(lower.length)])
    listOf(upper, digits, symbols).filter { it.isNotEmpty() }.forEach { chars.add(it[random.nextInt(it.length)]) }
    while (chars.size < length) chars.add(all[random.nextInt(all.length)])
    chars.shuffle(random)
    return chars.joinToString("")
}

@Composable
private fun StrengthMeter(value: String) {
    val score = passwordStrength(value)
    val (label, color) = when (score) {
        1 -> "Weak" to RecallError
        2 -> "Fair" to RecallWarning
        3 -> "Good" to RecallAccent
        else -> "Strong" to RecallSuccess
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp).semantics(mergeDescendants = true) { contentDescription = "Password strength: $label" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { index ->
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (index < score) color else MaterialTheme.colorScheme.outline))
            }
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
internal fun PasswordEditor(initial: PasswordVaultEntry, initialImage: Uri?, vm: PasswordVaultViewModel,
                           busy: Boolean, error: String?, onDismiss: () -> Unit, onSave: (PasswordVaultEntry, Uri?) -> Unit) {
    // Deliberately not rememberSaveable: passwords must not be serialized into saved-instance bundles.
    var draft by remember(initial.id) { mutableStateOf(initial) }
    var reveal by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf(initialImage) }
    val editorScope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            image = uris.first()
            if (uris.size > 1) {
                editorScope.launch {
                    uris.drop(1).forEach { extraUri ->
                        runCatching {
                            val entryId = UUID.randomUUID().toString()
                            val fileName = vm.attachImage(entryId, extraUri)
                            if (fileName != null) {
                                val rawName = vm.displayName(extraUri)?.substringBeforeLast('.')?.trim().orEmpty().ifBlank { "Saved image" }
                                vm.save(PasswordVaultEntry(id = entryId, title = rawName, section = draft.section, imageFile = fileName))
                            }
                        }
                    }
                }
            }
        }
    }
    val customSections by vm.customSections.collectAsState()
    val entries by vm.entries.collectAsState()
    val sections=(customSections+entries.map { it.section }+draft.section).distinctBy { it.lowercase(java.util.Locale.ROOT) }
    var sectionMenu by remember { mutableStateOf(false) }
    var createSection by remember { mutableStateOf(false) }
    val fieldShape = RoundedCornerShape(16.dp)
    VaultPopup(
        title = if (initial.title.isBlank()) "New password" else "Edit password",
        subtitle = "Encrypted and kept on this device",
        icon = Icons.Outlined.Key,
        onDismiss = onDismiss,
        dismissOnOutsideClick = false,
        compact = true,
    ) {
        // 1. Account / service
        OutlinedTextField(draft.title, { draft = draft.copy(title = it) }, colors = recallOutlinedTextFieldColors(), label = { Text("Account / Service") },
            leadingIcon = { Icon(Icons.Outlined.Language, null) },
            singleLine = true, enabled = !busy, shape = fieldShape, modifier = Modifier.fillMaxWidth())
        // 2. Username / email
        OutlinedTextField(draft.username, { draft = draft.copy(username = it) }, colors = recallOutlinedTextFieldColors(), label = { Text("Username or Email") },
            leadingIcon = { Icon(Icons.Outlined.Email, null) },
            singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false),
            shape = fieldShape, modifier = Modifier.fillMaxWidth())
        // 3. Password
        OutlinedTextField(draft.password, { draft = draft.copy(password = it) }, colors = recallOutlinedTextFieldColors(), label = { Text("Password") },
            leadingIcon = { Icon(Icons.Outlined.Lock, null) },
            singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(colors = recallIconButtonColors(), onClick = { reveal = !reveal }) {
                    Icon(if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (reveal) "Hide password" else "Show password")
                }
            }, shape = fieldShape, modifier = Modifier.fillMaxWidth().semantics { password() })
        if (draft.password.isNotEmpty()) StrengthMeter(draft.password)
        // Same password on another card? Say which one (checked in memory only).
        val sameAs = if (draft.password.isEmpty()) null else entries.firstOrNull { it.id != draft.id && it.password == draft.password }
        sameAs?.let {
            Text("This password is already used on “${it.title.ifBlank { "another card" }}”. Use a different one for each account.",
                style = MaterialTheme.typography.labelMedium, color = RecallWarning)
        }
        // 4. Category
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { sectionMenu = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp), shape = fieldShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface, disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text("Category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(draft.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Outlined.ExpandMore, "Choose password category")
            }
            RecallDropdownMenu(sectionMenu,{sectionMenu=false},modifier=Modifier.heightIn(max=320.dp)) {
                sections.forEach { section -> RecallMenuItem(section,{draft=draft.copy(section=section);sectionMenu=false},selected=section.equals(draft.section,true)) }
                RecallMenuDivider()
                RecallMenuItem("Create new category",{sectionMenu=false;createSection=true},Icons.Outlined.Add,MenuTone.Accent)
            }
        }
        // 5. Website / URL
        OutlinedTextField(draft.website, { draft = draft.copy(website = it) }, colors = recallOutlinedTextFieldColors(), label = { Text("Website / URL (optional)") },
            leadingIcon = { Icon(Icons.Outlined.Link, null) },
            singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            shape = fieldShape, modifier = Modifier.fillMaxWidth())
        // 6. Notes
        OutlinedTextField(draft.note, { draft = draft.copy(note = it) }, colors = recallOutlinedTextFieldColors(), label = { Text("Notes (optional)") },
            leadingIcon = { Icon(Icons.Outlined.Notes, null) },
            minLines = 2, maxLines = 3, enabled = !busy, shape = fieldShape, modifier = Modifier.fillMaxWidth())
        // 7. Attach image
        VaultAttachment(draft.imageFile, image, vm)
        OutlinedButton(onClick = { picker.launch("image/*") }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(46.dp), shape = fieldShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant, disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
            Icon(Icons.Outlined.Image, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
            Text(if (image != null || draft.imageFile != null) "Replace image" else "Attach image (optional)")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        PrimaryButton(if (busy) "Saving…" else "Save password", { onSave(draft.copy(title = draft.title.trim()), image) },
            enabled = !busy && draft.title.isNotBlank() && (draft.password.isNotBlank() || image != null || draft.imageFile != null))
    }
    if(createSection) CategoryNameDialog(vm, onDismiss = { createSection = false },
        onSaved = { name -> draft = draft.copy(section = name); createSection = false })

}

/** Generates a random password with uppercase, lowercase, digits, and symbols always enabled. */
@Composable
private fun PasswordGeneratorDialog(onDismiss: () -> Unit, onCopy: (String) -> Unit, onSave: (String) -> Unit) {
    var length by remember { mutableFloatStateOf(16f) }
    var tick by remember { mutableIntStateOf(0) }
    val password = remember(length.toInt(), tick) {
        generatePassword(length.toInt(), useUpper = true, useDigits = true, useSymbols = true)
    }
    VaultPopup(
        title = "Password generator",
        icon = Icons.Outlined.AutoAwesome,
        onDismiss = onDismiss,
        compact = true,
    ) {
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(password, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), maxLines = 2)
                IconButton(colors = recallIconButtonColors(), onClick = { tick++ }, modifier = Modifier.size(40.dp)) { Icon(Icons.Outlined.AutoAwesome, "Generate another") }
            }
        }
        StrengthMeter(password)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Length ${length.toInt()}", Modifier.widthIn(min = 76.dp), style = MaterialTheme.typography.labelLarge)
            Slider(value = length, onValueChange = { length = it }, valueRange = 8f..32f, steps = 23, modifier = Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { onCopy(password) }, modifier = Modifier.weight(1f).height(48.dp), shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Copy", maxLines = 1) }
            PrimaryButton("Save", { onSave(password) }, Modifier.weight(1f), leadingIcon = Icons.Outlined.Save)
        }
    }
}

@Composable
private fun CategoryNameDialog(vm: PasswordVaultViewModel, oldName: String? = null,
                               onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    var name by remember(oldName) { mutableStateOf(oldName.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val categories by vm.customSections.collectAsState()
    val clean = name.trim().replace(Regex("\\s+"), " ")
    val duplicate = categories.any { it.equals(clean, true) && (oldName == null || !it.equals(oldName, true)) }
    val scope = rememberCoroutineScope()
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { delay(200); runCatching { focus.requestFocus() } }
    fun save() {
        if (clean.isBlank() || duplicate || busy) return
        busy = true
        scope.launch {
            try {
                if (oldName == null) onSaved(vm.createSection(clean))
                else { vm.renameSection(oldName, clean); onSaved(clean) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Couldn't save this category. Please try again." }
            finally { busy = false }
        }
    }
    VaultPopup(
        title = if (oldName == null) "Create category" else "Rename category",
        subtitle = if (oldName == null) "Group your logins, like Work or Shopping." else null,
        icon = if (oldName == null) Icons.Outlined.CreateNewFolder else Icons.Outlined.Edit,
        onDismiss = { if (!busy) onDismiss() },
        dismissOnOutsideClick = !busy,
    ) {
        OutlinedTextField(
            name, { name = it.take(48); error = null }, colors = recallOutlinedTextFieldColors(), label = { Text("Category name") },
            leadingIcon = { Icon(Icons.Outlined.Folder, null) },
            singleLine = true, enabled = !busy, isError = duplicate || error != null, shape = RoundedCornerShape(14.dp),
            supportingText = { if (duplicate) Text("A category with this name already exists.") },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f).height(48.dp), shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) { Text("Cancel", maxLines = 1) }
            PrimaryButton(
                if (busy) "Saving…" else if (oldName == null) "Create" else "Save", ::save, Modifier.weight(1f),
                enabled = clean.isNotBlank() && !duplicate && !busy,
            )
        }
    }
}

private fun copyCredential(context: Context, value: String) {
    com.recall.app.util.SensitiveClipboardHelper.copySensitive(context, "Recall credential", value, 30_000L)
}

@Composable
private fun DetailField(label: String, value: String, valueModifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, valueModifier, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
private fun PasswordDetails(entry: PasswordVaultEntry, vm: PasswordVaultViewModel, busy: Boolean,
                            error: String?, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onMessage: (String) -> Unit) {
    var reveal by remember(entry.id) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val tint = avatarTint(entry.title.ifBlank { entry.id })
    fun recordUse() {
        scope.launch {
            try { vm.markUsed(entry.id) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { }
        }
    }
    VaultSheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(tint.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                Text(entry.title.trim().take(1).uppercase(java.util.Locale.ROOT).ifEmpty { "?" }, color = tint, style = MaterialTheme.typography.headlineSmall)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.title.ifBlank { "Password" }, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Surface(shape = RoundedCornerShape(10.dp), color = colors.surfaceVariant) {
                    Row(Modifier.padding(start = 8.dp, end = 10.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Folder, null, Modifier.size(13.dp), tint = colors.onSurfaceVariant)
                        Text(entry.section.ifBlank { "Uncategorized" }, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                }
            }
            IconButton(onClick = onDismiss, colors = IconButtonDefaults.iconButtonColors(containerColor = colors.surfaceVariant, contentColor = colors.onSurface)) {
                Icon(Icons.Outlined.Close, "Close password")
            }
        }
        Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceVariant) {
            Column(Modifier.fillMaxWidth()) {
                DetailField("Username or email", entry.username.ifBlank { "Not added" }) {
                    IconButton(onClick = { copyCredential(context, entry.username); haptics.performHapticFeedback(HapticFeedbackType.LongPress) }, enabled = entry.username.isNotEmpty(), modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.ContentCopy, "Copy username or email", tint = if (entry.username.isNotEmpty()) colors.onSurfaceVariant else colors.outline)
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outline)
                DetailField("Password",
                    if (entry.password.isEmpty()) "Not added" else if (reveal) entry.password else "••••••••••",
                    Modifier.clearAndSetSemantics { contentDescription = if (reveal) "Password shown" else "Password hidden" }) {
                    IconButton(onClick = { val next = !reveal; reveal = next; if (next) recordUse() }, enabled = entry.password.isNotEmpty(), modifier = Modifier.size(44.dp)) {
                        Icon(if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (reveal) "Hide password" else "Show password",
                            tint = if (entry.password.isNotEmpty()) colors.onSurfaceVariant else colors.outline)
                    }
                    IconButton(onClick = { copyCredential(context, entry.password); haptics.performHapticFeedback(HapticFeedbackType.LongPress); recordUse() }, enabled = entry.password.isNotEmpty(), modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.ContentCopy, "Copy password", tint = if (entry.password.isNotEmpty()) colors.primary else colors.outline)
                    }
                }
                if (entry.effectiveWebsite.isNotBlank()) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outline)
                    DetailField("Website", entry.effectiveWebsite) {
                        IconButton(onClick = { copyCredential(context, entry.effectiveWebsite); onMessage("Website copied") }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Outlined.ContentCopy, "Copy website", tint = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (entry.note.isNotBlank()) {
            Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Notes", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text(entry.note, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        VaultAttachment(entry.imageFile, null, vm)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onEdit, enabled = !busy, modifier = Modifier.weight(1f).height(48.dp), shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary,
                    disabledContainerColor = colors.surfaceVariant, disabledContentColor = colors.onSurfaceVariant)) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Edit")
            }
            OutlinedButton(onClick = { confirmDelete = true }, enabled = !busy, modifier = Modifier.height(48.dp), shape = CircleShape,
                border = BorderStroke(1.dp, colors.error.copy(alpha = .45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error, disabledContentColor = colors.onSurfaceVariant)) {
                Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Trash")
            }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Move to trash?") }, text = { Text("This credential goes to History for ${PasswordVaultRepository.TRASH_DAYS} days. You can restore it until then.") },
        confirmButton = { TextButton(colors = recallTextButtonColors(), onClick = { confirmDelete = false; onDelete() }) { Text("Move to trash", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(colors = recallTextButtonColors(), onClick = { confirmDelete = false }) { Text("Cancel") } })
}

@Composable
private fun VaultAttachment(fileName: String?, uri: Uri?, vm: PasswordVaultViewModel) {
    if (fileName == null && uri == null) return
    val context = LocalContext.current
    val imageState by produceState<Pair<Boolean, Bitmap?>>(false to null, fileName, uri) {
        value = false to null
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = if (uri != null) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = java.io.ByteArrayOutputStream()
                        val data = ByteArray(8192)
                        var total = 0
                        var n: Int
                        while (input.read(data).also { n = it } != -1) {
                            total += n
                            if (total > 15 * 1024 * 1024) return@use null
                            buffer.write(data, 0, n)
                        }
                        buffer.toByteArray()
                    }
                } else vm.readImage(fileName)
                bytes?.let { decodeBoundedByteArray(it, 1600) }
            }.getOrNull()
        }
        value = true to decoded
    }
    var preview by remember(fileName, uri) { mutableStateOf(false) }
    imageState.second?.let { image ->
        Image(image.asImageBitmap(), "View attached image", Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 180.dp)
            .clip(RoundedCornerShape(14.dp)).clickable { preview = true }, contentScale = ContentScale.Fit)
        if (preview) ImagePreviewDialog(
            model = ImageRequest.Builder(context).data(image).diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build(),
            title = "Attached password image", onDismiss = { preview = false }, secure = true)
    } ?: Text(if (imageState.first) "Couldn't open the attached image." else "Loading image…", style = MaterialTheme.typography.bodySmall)
}

private fun decodeBoundedByteArray(bytes: ByteArray, maxDimension: Int = 1600): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / (sampleSize * 2) >= maxDimension || bounds.outHeight / (sampleSize * 2) >= maxDimension) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}


/** Small pinned tile: just the name, with the strength bar and glow. Tap opens details, hold selects. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultCompactCard(
    entry: PasswordVaultEntry, health: VaultHealth, selecting: Boolean, selected: Boolean,
    onClick: () -> Unit, onLongPress: () -> Unit, modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)
    val accent = health.accent()
    Box(modifier) {
        Surface(shape = shape, color = VaultCardBg, border = if (selected) BorderStroke(2.dp, VaultAccent) else null, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .combinedClickable(onClick = onClick, onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress() })
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(entry.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = VaultText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (selecting) Icon(if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, Modifier.size(18.dp), tint = if (selected) VaultAccent else VaultMuted)
            }
        }
        if (accent != null) Box(Modifier.matchParentSize().clip(shape).vaultAccentGlow(accent))
    }
}

private data class DuplicatePasswordGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val entries: List<PasswordVaultEntry>,
    val recommendedKeepId: String,
)

private fun duplicateKeepScore(entry: PasswordVaultEntry): Long {
    var score = 0L
    if (entry.favorite) score += 1_000_000_000_000L
    if (entry.password.isNotEmpty()) score += 100_000_000_000L
    if (entry.username.isNotBlank()) score += 50_000_000_000L
    if (entry.effectiveWebsite.isNotBlank()) score += 20_000_000_000L
    if (entry.note.isNotBlank()) score += 20_000_000_000L
    if (entry.imageFile != null) score += 20_000_000_000L
    score += passwordStrength(entry.password) * 5_000_000_000L
    val recency = maxOf(entry.updatedAt, entry.createdAt, entry.lastUsedAt).coerceAtLeast(0L)
    score += (recency / 1000L)
    return score
}

private fun buildDuplicatePasswordGroups(entries: List<PasswordVaultEntry>): List<DuplicatePasswordGroup> {
    val result = mutableListOf<DuplicatePasswordGroup>()
    val seenIdSets = mutableSetOf<Set<String>>()

    // 1. Exact same account (same title + username) saved more than once.
    entries
        .filter { it.title.isNotBlank() }
        .groupBy {
            it.title.trim().lowercase(java.util.Locale.ROOT) + "|" + it.username.trim().lowercase(java.util.Locale.ROOT)
        }
        .values
        .filter { it.size > 1 }
        .forEach { group ->
            val sorted = group.sortedByDescending(::duplicateKeepScore)
            val idSet = sorted.map { it.id }.toSet()
            if (seenIdSets.add(idSet)) {
                val best = sorted.first()
                val samePassword = sorted.map { it.password }.distinct().size == 1
                result.add(
                    DuplicatePasswordGroup(
                        key = "acct-${best.id}",
                        title = best.title.ifBlank { "Duplicate login" },
                        subtitle = if (samePassword) "${sorted.size} identical logins · keep 1 and move extras to trash" else "${sorted.size} logins for the same account · keep the newest one",
                        entries = sorted,
                        recommendedKeepId = best.id,
                    )
                )
            }
        }

    // 2. Entries sharing the exact same non-empty password.
    entries
        .filter { it.password.isNotEmpty() }
        .groupBy { it.password }
        .values
        .filter { it.size > 1 }
        .forEach { group ->
            val sorted = group.sortedByDescending(::duplicateKeepScore)
            val idSet = sorted.map { it.id }.toSet()
            if (seenIdSets.add(idSet)) {
                val best = sorted.first()
                val distinctTitles = sorted.map { it.title.trim().ifBlank { "Untitled" } }.distinct()
                val groupTitle = if (distinctTitles.size == 1) distinctTitles.first() else "Shared password (${sorted.size} accounts)"
                val groupSub = if (distinctTitles.size == 1) {
                    "${sorted.size} duplicate cards for ${distinctTitles.first()}"
                } else {
                    "Used on ${distinctTitles.take(3).joinToString(", ")}${if (distinctTitles.size > 3) "…" else ""}"
                }
                result.add(
                    DuplicatePasswordGroup(
                        key = "pw-${best.id}",
                        title = groupTitle,
                        subtitle = groupSub,
                        entries = sorted,
                        recommendedKeepId = best.id,
                    )
                )
            }
        }

    return result
}

private fun duplicateComparisonReason(
    entry: PasswordVaultEntry,
    group: DuplicatePasswordGroup,
    isKeep: Boolean,
): String {
    val reasons = mutableListOf<String>()
    if (isKeep) {
        if (entry.favorite) reasons.add("Pinned")
        val newestId = group.entries.maxByOrNull { maxOf(it.updatedAt, it.createdAt) }?.id
        if (newestId == entry.id) reasons.add("Most recent")
        if (entry.note.isNotBlank() || entry.effectiveWebsite.isNotBlank() || entry.imageFile != null) {
            reasons.add("Most complete")
        }
        if (reasons.isEmpty()) reasons.add("Best match to keep")
        return "Recommended to keep · " + reasons.joinToString(" · ")
    } else {
        val best = group.entries.firstOrNull { it.id == group.recommendedKeepId }
        val sameAccount = best != null &&
            best.title.trim().equals(entry.title.trim(), ignoreCase = true) &&
            best.username.trim().equals(entry.username.trim(), ignoreCase = true)
        if (sameAccount) {
            reasons.add("Duplicate card")
        } else {
            reasons.add("Reuses password")
        }
        val bestTime = best?.let { maxOf(it.updatedAt, it.createdAt) } ?: 0L
        val thisTime = maxOf(entry.updatedAt, entry.createdAt)
        if (bestTime > thisTime && thisTime > 0L) {
            reasons.add("Older entry")
        }
        if (entry.username.isBlank() && best?.username?.isNotBlank() == true) {
            reasons.add("Missing username")
        }
        return reasons.joinToString(" · ") + " · Safe to trash or edit"
    }
}

/**
 * Full-screen page opened from Pass Manager 3-dot menu ("Scan duplicate passwords").
 * Groups duplicate logins and reused passwords side-by-side and highlights which entry to keep vs remove.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DuplicatePasswordsPage(
    groups: List<DuplicatePasswordGroup>,
    busy: Boolean,
    onBack: () -> Unit,
    onCopyPassword: (PasswordVaultEntry) -> Unit,
    onCopyUsername: (PasswordVaultEntry) -> Unit,
    onEdit: (PasswordVaultEntry) -> Unit,
    onTrashSingle: (PasswordVaultEntry) -> Unit,
    onKeepOnly: (PasswordVaultEntry, List<PasswordVaultEntry>) -> Unit,
    onKeepAllRecommended: () -> Unit,
) {
    val totalDuplicatesToRemove = remember(groups) {
        groups.sumOf { (it.entries.size - 1).coerceAtLeast(0) }
    }
    var confirmKeepAll by remember { mutableStateOf(false) }
    var revealedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp, 20.dp, 18.dp, 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ScreenHeader(
                title = "Duplicate Passwords",
                subtitle = if (groups.isEmpty()) "No duplicates found" else "${groups.size} group${if (groups.size == 1) "" else "s"} · $totalDuplicatesToRemove extra${if (totalDuplicatesToRemove == 1) "" else "s"} to review",
                onBack = onBack,
                inlineWithBackTitle = true,
            )
        }

        if (groups.isEmpty()) {
            recallEmptyStateItem(
                tint = RecallCategory.Passwords.tint,
                art = EmptyStateArt.Passwords,
                title = "No duplicate passwords",
                message = "Every saved login in your vault has a unique password and account.",
            )
        } else {
            item(key = "duplicate-summary-banner") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = VaultCardBg,
                    border = BorderStroke(1.dp, VaultCardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(VaultDuplicateTint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = VaultDuplicateTint,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "${groups.size} duplicate group${if (groups.size == 1) "" else "s"} detected",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = VaultText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Best match is marked Keep · extras can be trashed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VaultMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (totalDuplicatesToRemove > 0) {
                            Button(
                                onClick = { confirmKeepAll = true },
                                enabled = !busy,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = VaultAccent,
                                    contentColor = VaultOnAccent,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = VaultMuted,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                            ) {
                                Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (totalDuplicatesToRemove == 1) "Keep best & trash 1 duplicate" else "Keep best & trash $totalDuplicatesToRemove duplicates",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            groups.forEachIndexed { index, group ->
                item(key = "dup-group-${group.key}") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(VaultDuplicateTint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = VaultDuplicateTint,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = VaultText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = group.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VaultMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        group.entries.forEach { entry ->
                            val isKeep = entry.id == group.recommendedKeepId
                            val isRevealed = entry.id in revealedIds
                            val reason = remember(entry, group, isKeep) {
                                duplicateComparisonReason(entry, group, isKeep)
                            }
                            val dateText = remember(entry.updatedAt, entry.createdAt) {
                                val ts = if (entry.updatedAt > 0L) entry.updatedAt else entry.createdAt
                                if (ts > 0L) java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(ts)) else ""
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = VaultCardBg,
                                border = BorderStroke(
                                    width = if (isKeep) 1.5.dp else 1.dp,
                                    color = if (isKeep) HealthGood.copy(alpha = 0.65f) else VaultCardBorder,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    // Recommendation status badge row
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(
                                                    if (isKeep) HealthGood.copy(alpha = 0.16f)
                                                    else VaultDuplicateTint.copy(alpha = 0.16f)
                                                )
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (isKeep) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                                                    contentDescription = null,
                                                    tint = if (isKeep) HealthGood else VaultDuplicateTint,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(
                                                    text = if (isKeep) "KEEP THIS" else "DUPLICATE",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (isKeep) HealthGood else VaultDuplicateTint,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        if (dateText.isNotBlank()) {
                                            Text(
                                                text = "Updated $dateText",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VaultMuted,
                                                maxLines = 1,
                                            )
                                        }
                                    }

                                    Text(
                                        text = reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isKeep) HealthGood else VaultMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    // Title, Username & Category
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title.ifBlank { "Untitled password" },
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = VaultText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = entry.username.ifBlank { "No username saved" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = VaultMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, VaultCardBorder),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = entry.section.ifBlank { "Uncategorized" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = VaultText,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }

                                    // Password inspect & copy bar
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, VaultCardBorder),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = if (entry.password.isEmpty()) "No password" else if (isRevealed) entry.password else "••••••••••",
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = if (isRevealed) 0.sp else 2.sp,
                                                ),
                                                color = VaultText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (entry.username.isNotBlank()) {
                                                IconButton(
                                                    onClick = { onCopyUsername(entry) },
                                                    modifier = Modifier.size(36.dp),
                                                ) {
                                                    Icon(Icons.Outlined.AlternateEmail, "Copy username", tint = VaultMuted, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            if (entry.password.isNotEmpty()) {
                                                IconButton(
                                                    onClick = {
                                                        revealedIds = if (isRevealed) revealedIds - entry.id else revealedIds + entry.id
                                                    },
                                                    modifier = Modifier.size(36.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                        contentDescription = if (isRevealed) "Hide password" else "Show password",
                                                        tint = VaultMuted,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onCopyPassword(entry) },
                                                    modifier = Modifier.size(36.dp),
                                                ) {
                                                    Icon(Icons.Outlined.ContentCopy, "Copy password", tint = VaultText, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }

                                    // Extra details indicators (Pinned, Notes, Website, Image)
                                    if (entry.favorite || entry.note.isNotBlank() || entry.effectiveWebsite.isNotBlank() || entry.imageFile != null) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (entry.favorite) VaultChip("Pinned", VaultPinTint.copy(alpha = 0.18f), VaultPinTint)
                                            if (entry.effectiveWebsite.isNotBlank()) VaultChip("Has website", VaultTonal, VaultText)
                                            if (entry.note.isNotBlank()) VaultChip("Has notes", VaultTonal, VaultText)
                                            if (entry.imageFile != null) VaultChip("Has image", VaultTonal, VaultText)
                                        }
                                    }

                                    // Actions: Keep this | Edit | Trash
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            onClick = { if (!busy) onKeepOnly(entry, group.entries) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isKeep) HealthGood.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, if (isKeep) HealthGood.copy(alpha = 0.6f) else VaultCardBorder),
                                            modifier = Modifier.weight(1.15f).height(40.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = null,
                                                    tint = if (isKeep) HealthGood else VaultText,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = "Keep this",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = if (isKeep) HealthGood else VaultText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = { if (!busy) onEdit(entry) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, VaultCardBorder),
                                            modifier = Modifier.weight(0.92f).height(40.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(Icons.Outlined.Edit, null, tint = VaultText, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "Edit",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = VaultText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = { if (!busy) onTrashSingle(entry) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, HealthReused.copy(alpha = 0.4f)),
                                            modifier = Modifier.weight(0.92f).height(40.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(Icons.Outlined.Delete, null, tint = HealthReused, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "Trash",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = HealthReused,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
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
    }

    if (confirmKeepAll) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmKeepAll = false },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Keep recommended passwords?") },
            text = {
                Text(
                    "This keeps the recommended password in each duplicate group and moves the other $totalDuplicatesToRemove duplicate card${if (totalDuplicatesToRemove == 1) "" else "s"} to Pass Manager Trash for ${PasswordVaultRepository.TRASH_DAYS} days."
                )
            },
            confirmButton = {
                TextButton(
                    colors = recallTextButtonColors(),
                    enabled = !busy,
                    onClick = {
                        confirmKeepAll = false
                        onKeepAllRecommended()
                    },
                ) {
                    Text("Move duplicates to trash", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(
                    colors = recallTextButtonColors(),
                    enabled = !busy,
                    onClick = { confirmKeepAll = false },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun VaultCollapsibleSection(
    title: String,
    count: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (collapsed) -90f else 0f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
        ),
        label = "timelineExpandChevron",
    )
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 2.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = vaultSectionStyle(), color = VaultMuted)
            Text(count.toString(), style = vaultSectionStyle().copy(fontWeight = FontWeight.SemiBold), color = VaultMuted)
            Spacer(Modifier.weight(1f))
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = if (collapsed) "Expand $title" else "Collapse $title",
                tint = VaultMuted,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation },
            )
        }
        AnimatedVisibility(
            visible = !collapsed,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun PasswordHistoryPage(
    tag: String,
    onTag: (String) -> Unit,
    onBack: () -> Unit,
    recentlyUsed: List<PasswordVaultEntry>,
    updated: List<PasswordVaultEntry>,
    deleted: List<PasswordVaultEntry>,
    recentRow: @Composable (PasswordVaultEntry) -> Unit,
    updatedCard: @Composable (PasswordVaultEntry) -> Unit,
    deletedCard: @Composable (PasswordVaultEntry) -> Unit,
) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val count = when (tag) {
        "Updated" -> updated.size
        "Deleted" -> deleted.size
        else -> recentlyUsed.size
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp, 20.dp, 18.dp, 48.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            ScreenHeader(
                title = "History",
                subtitle = if (count == 1) "1 password" else "$count passwords",
                onBack = onBack,
                inlineWithBackTitle = true,
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Recently used", "Updated", "Deleted").forEach { label ->
                    val on = tag == label
                    Surface(
                        onClick = { onTag(label) },
                        shape = RoundedCornerShape(19.dp),
                        color = if (on) VaultAccent.copy(alpha = 0.18f) else VaultRoundBg,
                        border = BorderStroke(1.dp, if (on) VaultAccent else VaultCardBorder),
                        modifier = Modifier.weight(1f).height(34.dp),
                    ) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
                                color = if (on) VaultAccent else VaultText,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        when (tag) {
            "Updated" -> {
                if (updated.isEmpty()) item {
                    RecallCard {
                        Text("No updated passwords")
                        Text("Passwords you change will show the old and new versions here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else item {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        updated.forEach { entry -> key("hist-updated-${entry.id}") { updatedCard(entry) } }
                    }
                }
            }
            "Deleted" -> {
                if (deleted.isEmpty()) item {
                    RecallCard {
                        Text("No deleted passwords")
                        Text("Deleted passwords stay here for ${PasswordVaultRepository.TRASH_DAYS} days. You can restore them until then.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else item {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        deleted.forEach { entry -> key("hist-deleted-${entry.id}") { deletedCard(entry) } }
                    }
                }
            }
            else -> {
                if (recentlyUsed.isEmpty()) item {
                    RecallCard {
                        Text("No recently used passwords")
                        Text("Passwords you copy or reveal in the last 30 days show up here, newest first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else item {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        recentlyUsed.forEach { entry -> key("hist-recent-${entry.id}") { recentRow(entry) } }
                    }
                }
            }
        }
    }
}

private fun formatVaultDate(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return runCatching {
        java.text.SimpleDateFormat("d MMM yyyy, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
    }.getOrDefault("")
}

@Composable
private fun TimelineUpdatedPasswordCard(
    entry: PasswordVaultEntry,
    health: VaultHealth,
    nowMillis: Long,
    expanded: Boolean,
    onToggle: () -> Unit,
    onCopyOldPassword: () -> Unit,
    onCopyNewPassword: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onUse: () -> Unit,
) {
    var revealOld by remember(entry.id) { mutableStateOf(false) }
    var revealNew by remember(entry.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val accent = health.accent()
    val updatedDate = remember(entry.updatedAt) { formatVaultDate(entry.updatedAt) }
    val oldDate = remember(entry.previousUpdatedAt, entry.createdAt) {
        val ts = if (entry.previousUpdatedAt > 0L) entry.previousUpdatedAt else entry.createdAt
        formatVaultDate(ts)
    }
    val hasOldPassword = entry.previousPassword.isNotEmpty()
    val hasOldUsername = entry.previousUsername.isNotBlank() && entry.previousUsername != entry.username
    val hasOldTitle = entry.previousTitle.isNotBlank() && entry.previousTitle != entry.title

    Box(Modifier.fillMaxWidth()) {
        Surface(
            shape = shape,
            color = VaultCardBg,
            border = BorderStroke(1.dp, VaultCardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(start = 18.dp, top = 12.dp, end = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggle),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = entry.title.ifBlank { "Untitled password" },
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                            color = VaultText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = (entry.username.ifBlank { "Saved credential" }) + " · " + entry.section.ifBlank { "Uncategorized" },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = VaultMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    VaultTag("Updated", VaultUpdatedTint)
                    if (expanded) {
                        Icon(Icons.Outlined.KeyboardArrowUp, "Collapse", Modifier.size(22.dp), tint = VaultMuted)
                    }
                }

                // Old vs Updated comparison container
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // OLD box
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, VaultCardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "OLD",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
                                    color = VaultMuted,
                                )
                                if (oldDate.isNotBlank()) {
                                    Text(
                                        text = oldDate,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = VaultMuted,
                                    )
                                }
                            }
                            if (hasOldTitle) {
                                Text(
                                    text = "Account: ${entry.previousTitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VaultMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (hasOldUsername) {
                                Text(
                                    text = "Username: ${entry.previousUsername}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VaultMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = when {
                                        hasOldPassword -> if (revealOld) entry.previousPassword else "••••••••••"
                                        else -> "Previous version saved"
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = if (hasOldPassword && revealOld) androidx.compose.ui.text.font.FontFamily.Monospace else androidx.compose.ui.text.font.FontFamily.Default,
                                    ),
                                    color = VaultMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (hasOldPassword) {
                                    IconButton(
                                        onClick = { revealOld = !revealOld },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (revealOld) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (revealOld) "Hide old password" else "Show old password",
                                            tint = VaultMuted,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = onCopyOldPassword,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "Copy old password",
                                            tint = VaultMuted,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // UPDATED box
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = VaultUpdatedTint.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, VaultUpdatedTint.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "UPDATED",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
                                    color = VaultUpdatedTint,
                                )
                                if (updatedDate.isNotBlank()) {
                                    Text(
                                        text = updatedDate,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = VaultUpdatedTint,
                                    )
                                }
                            }
                            if (hasOldTitle) {
                                Text(
                                    text = "Account: ${entry.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VaultText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (hasOldUsername) {
                                Text(
                                    text = "Username: ${entry.username}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VaultText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (entry.password.isEmpty()) "No password" else if (revealNew) entry.password else "••••••••••",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = if (revealNew) androidx.compose.ui.text.font.FontFamily.Monospace else androidx.compose.ui.text.font.FontFamily.Default,
                                    ),
                                    color = VaultText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (entry.password.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            val next = !revealNew
                                            revealNew = next
                                            if (next) onUse()
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (revealNew) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (revealNew) "Hide updated password" else "Show updated password",
                                            tint = VaultText,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = onCopyNewPassword,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "Copy updated password",
                                            tint = VaultUpdatedTint,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (expanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VaultActionButton("Edit", Icons.Outlined.Edit, VaultText, VaultRoundBorder, Modifier.weight(1f), onEdit)
                        VaultActionButton("Trash", Icons.Outlined.Delete, HealthReused, HealthReused.copy(alpha = .35f), Modifier.weight(1f), onDelete)
                    }
                }
            }
        }
        if (accent != null) Box(Modifier.matchParentSize().clip(shape).vaultAccentGlow(accent))
    }
}

@Composable
private fun TimelineDeletedPasswordCard(
    entry: PasswordVaultEntry,
    nowMillis: Long,
    busy: Boolean,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val daysLeft = remember(entry.deletedAt, nowMillis) {
        (PasswordVaultRepository.TRASH_DAYS - (nowMillis - entry.deletedAt) / (24L * 60 * 60 * 1000))
            .toInt()
            .coerceIn(0, PasswordVaultRepository.TRASH_DAYS)
    }
    val deletedDate = remember(entry.deletedAt) { formatVaultDate(entry.deletedAt) }
    var reveal by remember(entry.id) { mutableStateOf(false) }
    val hasPassword = entry.password.isNotEmpty()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VaultCardBg,
        border = BorderStroke(1.dp, VaultCardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = entry.title.ifBlank { "Untitled password" },
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                        color = VaultText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = (entry.username.ifBlank { "Saved credential" }) + " · " + entry.section.ifBlank { "Uncategorized" },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = VaultMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (deletedDate.isNotBlank()) {
                        Text(
                            text = "Deleted $deletedDate · ${if (daysLeft == 1) "1 day left" else "$daysLeft days left"}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = VaultMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                VaultTag("Deleted", HealthReused)
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, VaultCardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text("Password", style = MaterialTheme.typography.labelSmall, color = VaultMuted)
                        Text(
                            if (!hasPassword) "Not saved" else if (reveal) entry.password else "••••••••••",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = if (reveal && hasPassword) androidx.compose.ui.text.font.FontFamily.Monospace else androidx.compose.ui.text.font.FontFamily.Default,
                            ),
                            color = VaultText,
                            maxLines = if (reveal) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (hasPassword) {
                        IconButton(onClick = { reveal = !reveal }, modifier = Modifier.size(40.dp)) {
                            Icon(
                                if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (reveal) "Hide deleted password" else "Show deleted password",
                                tint = VaultText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onRestore,
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = VaultAccent,
                        contentColor = VaultOnAccent,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(40.dp),
                ) {
                    Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Restore",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = onDeleteForever,
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HealthReused.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HealthReused),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(Icons.Outlined.DeleteForever, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Delete",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}


