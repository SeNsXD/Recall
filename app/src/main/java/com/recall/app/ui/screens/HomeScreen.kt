package com.recall.app.ui.screens

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.R
import com.recall.app.data.DropExpiry
import com.recall.app.data.LibraryCardStateRepository
import com.recall.app.data.RecallSearchResult
import com.recall.app.data.SharedVaultRepository
import com.recall.app.data.local.FileFolderEntity
import com.recall.app.data.local.FileItemEntity
import com.recall.app.data.local.KnowledgeType
import com.recall.app.ui.components.AuthHelper
import com.recall.app.ui.components.HomeAlertItem
import com.recall.app.ui.components.HomeAlertKind
import com.recall.app.ui.components.HomeAlertStrip
import com.recall.app.ui.components.QuickCapture
import com.recall.app.ui.components.SyncStatusChip
import com.recall.app.ui.components.formatAlertTimeBadge
import com.recall.app.ui.theme.RecallCardCapturesBg
import com.recall.app.ui.theme.RecallCardCapturesColor
import com.recall.app.ui.theme.RecallCardCommitmentsBg
import com.recall.app.ui.theme.RecallCardCommitmentsColor
import com.recall.app.ui.theme.RecallCardDocumentsBg
import com.recall.app.ui.theme.RecallCardDocumentsColor
import com.recall.app.ui.theme.RecallCardReceiptsBg
import com.recall.app.ui.theme.RecallCardReceiptsColor
import com.recall.app.ui.theme.RecallCardStickyNotesBg
import com.recall.app.ui.theme.RecallCardStickyNotesColor
import com.recall.app.ui.theme.RecallCardYourCardsBg
import com.recall.app.ui.theme.RecallCardYourCardsColor
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallMotion
import com.recall.app.ui.theme.RecallNavBlueAccent
import com.recall.app.ui.theme.RecallTheme
import com.recall.app.ui.theme.RecallWarning
import com.recall.app.ui.theme.expressiveCardColorsFor
import com.recall.app.ui.util.MissingPermission
import com.recall.app.ui.util.RecallPermissions
import com.recall.app.ui.util.rememberUiTime

private const val STICKY_NOTES_CARD_KEY = LibraryCardStateRepository.STICKY_NOTES_KEY

@Composable
fun HomeScreen(
    onAsk: (String) -> Unit,
    onBin: () -> Unit = {},
    onLibraryAction: (String, String) -> Unit = { _, _ -> },
    onCustomCardAction: (Long, String) -> Unit = { _, _ -> },
    onNewReminderWithInput: (String) -> Unit = {},
    onReminderNotificationsOff: () -> Unit = {},
    onCaptureTemporaryClick: () -> Unit = {},
    onDocuments: () -> Unit = {},
    onPasswords: () -> Unit = {},
    onYourCards: () -> Unit = {},
    onCaptures: () -> Unit = {},
    onCommitments: () -> Unit = {},
    onCategory: (RecallCategory) -> Unit,
    onCustomCard: (Long) -> Unit,
    onSaveSomething: () -> Unit,
    onInbox: () -> Unit,
    onWriteNote: () -> Unit = onSaveSomething,
    onQuickCapture: (QuickCapture) -> Unit,
    onSeeAllReminders: () -> Unit,
    onOpenMemory: (Long) -> Unit,
    onOpenThing: (Long) -> Unit,
    onOpenReminder: (Long) -> Unit,
    dropVm: DropViewModel,
    onMessage: (String) -> Unit = {},
    onUndoMessage: ((String, () -> Unit, () -> Unit) -> Unit)? = null,
    onOpenRecent: (String) -> Unit = {},
    onOpenHomeLifeFeed: () -> Unit = {},
    onOpenSocials: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    onDriveBackup: () -> Unit = {},
    vm: LibraryBrowserViewModel = viewModel(),
    syncVm: BackupSyncViewModel = viewModel(key = "home-sync"),
    legacyBackupVm: LegacyBackupReminderViewModel = viewModel(key = "home-legacy-backup"),
    passwordVm: PasswordVaultViewModel = viewModel(key = "home-passwords"),
) {
    // Retain legacy callback parameters so existing callers stay source-compatible.
    @Suppress("UNUSED_VARIABLE")
    val retainedCallbacks = listOf(
        onAsk, onLibraryAction, onCustomCardAction, onNewReminderWithInput,
        onReminderNotificationsOff, onCaptureTemporaryClick, onPasswords,
        onCustomCard, onInbox, onWriteNote, onQuickCapture, onOpenMemory,
        onOpenThing, onUndoMessage, onOpenRecent, onOpenHomeLifeFeed,
        onOpenSocials, passwordVm,
    )

    val all by vm.all.collectAsState()
    val syncState by syncVm.state.collectAsState()
    val legacyWarning by legacyBackupVm.state.collectAsState()
    var legacyDialogOpen by remember { mutableStateOf(false) }

    val customCards by vm.customCards.collectAsState()
    val lockedKeys by vm.lockedKeys.collectAsState()
    val vaultFiles by vm.files.collectAsState()
    val vaultFolders by vm.folders.collectAsState()
    val now = rememberUiTime()
    val context = LocalContext.current
    val homeApp = context.applicationContext as com.recall.app.RecallApplication
    val claudeUnlocked by homeApp.claudeAccountPreferences.unlocked.collectAsState()
    val dropRows by dropVm.items.collectAsState()
    val customEntries by homeApp.customLibraryRepository.allEntries.collectAsState(initial = emptyList())
    val homePrefs = homeApp.homeCardPreferences
    val needsAttentionEnabled by homePrefs.needsAttention.collectAsState()
    val alarmsEnabled by homePrefs.alarms.collectAsState()
    val remindersEnabled by homePrefs.reminders.collectAsState()
    val warrantyAlertsEnabled by homePrefs.warrantyAlerts.collectAsState()
    val subscriptionAlertsEnabled by homePrefs.subscriptionAlerts.collectAsState()
    val sectionOrder by homePrefs.sectionOrder.collectAsState()
    var optionsCard by remember { mutableStateOf<PinnedStackCardData?>(null) }
    var reorderMode by remember { mutableStateOf(false) }

    // Re-check Android permissions whenever Home resumes so Notice alerts stay accurate.
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }
    val missingPermissions = remember(context, resumeTick) { RecallPermissions.missing(context) }

    var pendingRuntimePermission by remember { mutableStateOf<MissingPermission?>(null) }
    val directPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        val target = pendingRuntimePermission
        pendingRuntimePermission = null
        resumeTick++
        if (target != null) {
            val stillMissing = RecallPermissions.missing(context).any { it.id == target.id }
            if (stillMissing) {
                homeApp.protectedSessionManager.markTransientSystemFlow()
                target.open(context)
            }
        }
    }
    val openMissingPermissionDirectly: (MissingPermission) -> Unit = { perm ->
        homeApp.protectedSessionManager.markTransientSystemFlow()
        if (perm.runtime.isNotEmpty()) {
            pendingRuntimePermission = perm
            directPermissionLauncher.launch(perm.runtime.toTypedArray())
        } else {
            perm.open(context)
        }
    }

    fun authenticateAction(title: String, subtitle: String, onSuccess: () -> Unit) {
        val activity = context.findFragmentActivity()
        if (activity == null) {
            onSuccess()
        } else {
            homeApp.protectedSessionManager.beginAuthPrompt()
            AuthHelper.authenticate(
                activity = activity,
                title = title,
                subtitle = subtitle,
            ) { ok ->
                homeApp.protectedSessionManager.endAuthPrompt()
                if (ok) onSuccess()
            }
        }
    }

    val allItems = all.orEmpty()
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }

    val homeAlerts: List<HomeAlertItem> = remember(
        allItems, now, is24Hour, missingPermissions,
        needsAttentionEnabled, alarmsEnabled, remindersEnabled, warrantyAlertsEnabled, subscriptionAlertsEnabled,
    ) {
        buildHomeAlerts(
            allItems = allItems,
            missingPermissions = missingPermissions,
            now = now,
            is24Hour = is24Hour,
            needsAttentionEnabled = needsAttentionEnabled,
            alarmsEnabled = alarmsEnabled,
            remindersEnabled = remindersEnabled,
            warrantyAlertsEnabled = warrantyAlertsEnabled,
            subscriptionAlertsEnabled = subscriptionAlertsEnabled,
            onOpenPermissions = onOpenPermissions,
            onOpenPermission = openMissingPermissionDirectly,
            onOpenReminder = onOpenReminder,
            onOpenCommitments = onCommitments,
        )
    }

    val allMemories = remember(allItems) {
        allItems.filterIsInstance<RecallSearchResult.MemoryResult>()
            .sortedWith(
                compareByDescending<RecallSearchResult.MemoryResult> { it.memory.pinned }
                    .thenBy { if (it.memory.pinned) it.memory.pinnedOrder else Int.MAX_VALUE }
                    .thenByDescending { it.memory.updatedAt }
                    .thenByDescending { it.memory.createdAt },
            )
    }

    // 6 Material You Expressive Home sections (ordered by persisted user preference)
    val unorderedHomeSections = remember(
        allItems, allMemories, lockedKeys,
        vaultFiles, vaultFolders,
        customCards, customEntries, dropRows, now,
    ) {
        val yourCardsEntity = customCards.firstOrNull {
            it.normalizedName == com.recall.app.data.CustomLibraryRepository.YOUR_CARDS_NAME.lowercase()
        }
        val yourCardsEntries = yourCardsEntity?.let { entity ->
            customEntries.filter { it.cardId == entity.id }
        }.orEmpty()

        buildList {
            // 1. Receipts
            run {
                val c = RecallCategory.Receipts
                val key = "category-${c.name}"
                val locked = key in lockedKeys
                val items = allItems.filter { it.category() == c }.sortedByDescending { it.updatedAt }
                val previews = if (locked) emptyList() else items.take(3).map(::previewForSearchResult)
                add(
                    PinnedStackCardData(
                        key = key,
                        label = "Receipts",
                        icon = Icons.Outlined.ReceiptLong,
                        tint = RecallCardReceiptsColor,
                        backgroundColor = RecallCardReceiptsBg,
                        itemCount = items.size,
                        countLabel = pinnedCountLabel(c, items.size),
                        locked = locked,
                        artworkRes = null,
                        previews = previews,
                        onOpen = { onCategory(c) },
                    ),
                )
            }

            // 2. Documents
            run {
                val key = LibraryCardStateRepository.DOCUMENTS_KEY
                val locked = key in lockedKeys ||
                    LibraryCardStateRepository.VAULT_KEY in lockedKeys ||
                    "category-Files" in lockedKeys ||
                    SharedVaultRepository.CARD_KEY in lockedKeys
                val docSummary = splitVaultHomeItems(vaultFiles, vaultFolders, lockedKeys)
                val combinedPreviews = if (locked) emptyList() else docSummary.previews.take(3)
                add(
                    PinnedStackCardData(
                        key = key,
                        label = "Documents",
                        icon = Icons.Outlined.FolderOpen,
                        tint = RecallCardDocumentsColor,
                        backgroundColor = RecallCardDocumentsBg,
                        itemCount = docSummary.totalCount,
                        countLabel = docSummary.subtitle,
                        locked = locked,
                        artworkRes = null,
                        previews = combinedPreviews,
                        onOpen = onDocuments,
                    ),
                )
            }

            // 3. Commitments (Subscriptions + Warranties)
            run {
                val key = LibraryCardStateRepository.COMMITMENTS_KEY
                val locked = key in lockedKeys ||
                    "category-Subscriptions" in lockedKeys ||
                    "category-Warranties" in lockedKeys
                val subs = allItems.filter { it.category() == RecallCategory.Subscriptions }
                val warranties = allItems.filter { it.category() == RecallCategory.Warranties }
                val totalCount = subs.size + warranties.size
                val subtitle = "${subs.size} ${if (subs.size == 1) "sub" else "subs"} \u00B7 ${warranties.size} ${if (warranties.size == 1) "warranty" else "warranties"}"
                val previews = if (locked) emptyList() else (subs + warranties)
                    .filterIsInstance<RecallSearchResult.KnowledgeResult>()
                    .sortedBy { it.item.renewsAt ?: it.item.expiresAt ?: Long.MAX_VALUE }
                    .take(3)
                    .map { result ->
                        val dueAt = result.item.renewsAt ?: result.item.expiresAt
                        PinnedCardPreview(
                            title = result.item.title.ifBlank {
                                if (result.item.type == KnowledgeType.SUBSCRIPTION.name) "Subscription" else "Warranty"
                            },
                            meta = formatCommitmentDaysRemaining(dueAt, now),
                            itemId = result.item.id,
                        )
                    }
                add(
                    PinnedStackCardData(
                        key = key,
                        label = "Commitments",
                        icon = Icons.Outlined.EventRepeat,
                        tint = RecallCardCommitmentsColor,
                        backgroundColor = RecallCardCommitmentsBg,
                        itemCount = totalCount,
                        countLabel = subtitle,
                        locked = locked,
                        artworkRes = null,
                        previews = previews,
                        onOpen = onCommitments,
                    ),
                )
            }

            // 4. Captures (Screen Snaps + Temporary Click)
            run {
                val key = LibraryCardStateRepository.CAPTURES_KEY
                val locked = key in lockedKeys ||
                    "category-Screenshots" in lockedKeys ||
                    "category-TemporaryClick" in lockedKeys
                val snaps = allItems.filter { it.category() == RecallCategory.Screenshots }
                val tempRows = dropRows.orEmpty().filter { it.item.trashClick }
                val foreverMs = Long.MAX_VALUE / 2
                val expiring = tempRows.filter { (it.item.expiresAt ?: DropExpiry.expiresAt(it.item.createdAt)) < foreverMs }
                val oldest = expiring.minByOrNull { it.item.createdAt }?.item
                val oldestEnds = oldest?.let { it.expiresAt ?: DropExpiry.expiresAt(it.createdAt) }
                val tempProgress = if (oldest == null || oldestEnds == null) null
                else ((now - oldest.createdAt).toFloat() / (oldestEnds - oldest.createdAt).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val subtitle = when {
                    expiring.isNotEmpty() && oldestEnds != null ->
                        "${snaps.size} snaps \u00B7 ${expiring.size} temp (${shortTimeLeft(oldestEnds - now)})"
                    tempRows.isNotEmpty() ->
                        "${snaps.size} snaps \u00B7 ${tempRows.size} temp"
                    else -> "${snaps.size} ${if (snaps.size == 1) "capture" else "captures"}"
                }
                val previews = if (locked) emptyList() else (
                    snaps.map { it.updatedAt to previewForSearchResult(it) } +
                        tempRows.map { row ->
                            val endsAt = row.item.expiresAt ?: DropExpiry.expiresAt(row.item.createdAt)
                            val meta = if (endsAt >= foreverMs) "Temp" else shortTimeLeft(endsAt - now)
                            row.item.createdAt to PinnedCardPreview(
                                title = row.item.displayName.ifBlank { "Temporary photo" },
                                meta = meta,
                            )
                        }
                    ).sortedByDescending { it.first }.take(3).map { it.second }
                add(
                    PinnedStackCardData(
                        key = key,
                        label = "Captures",
                        icon = Icons.Outlined.PhotoCamera,
                        tint = RecallCardCapturesColor,
                        backgroundColor = RecallCardCapturesBg,
                        itemCount = snaps.size + tempRows.size,
                        countLabel = subtitle,
                        locked = locked,
                        progress = tempProgress,
                        artworkRes = null,
                        previews = previews,
                        onOpen = onCaptures,
                    ),
                )
            }

            // 5. Sticky Notes
            run {
                val key = STICKY_NOTES_CARD_KEY
                val locked = key in lockedKeys
                val count = allMemories.size
                val previews = if (locked) emptyList() else allMemories.take(3).map { result ->
                    val m = result.memory
                    val title = m.title.ifBlank {
                        m.note.orEmpty().lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "Sticky note" }
                    }
                    PinnedCardPreview(
                        title = title,
                        meta = if (m.pinned) "Pinned" else null,
                        itemId = m.id,
                    )
                }
                add(
                    PinnedStackCardData(
                        key = key,
                        label = "Sticky Notes",
                        icon = Icons.Outlined.StickyNote2,
                        tint = RecallCardStickyNotesColor,
                        backgroundColor = RecallCardStickyNotesBg,
                        itemCount = count,
                        countLabel = "$count ${if (count == 1) "note" else "notes"}",
                        locked = locked,
                        artworkRes = null,
                        previews = previews,
                        onOpen = onSaveSomething,
                    ),
                )
            }

            // 6. Your Cards (biometric-locked wallet & ID cards)
            run {
                val key = LibraryCardStateRepository.YOUR_CARDS_KEY
                val cardsCount = yourCardsEntries.size
                add(
                    PinnedStackCardData(
                        key = key,
                        label = "Your Cards",
                        icon = Icons.Outlined.CreditCard,
                        tint = RecallCardYourCardsColor,
                        backgroundColor = RecallCardYourCardsBg,
                        itemCount = cardsCount,
                        countLabel = "$cardsCount ${if (cardsCount == 1) "card" else "cards"}",
                        locked = true,
                        isYourCards = true,
                        artworkRes = null,
                        previews = emptyList(),
                        onOpen = onYourCards,
                    ),
                )
            }
        }
    }

    val homeSections = remember(unorderedHomeSections, sectionOrder) {
        val byKey = unorderedHomeSections.associateBy { it.key }
        val ordered = sectionOrder.mapNotNull { byKey[it] }
        val remaining = unorderedHomeSections.filter { s -> ordered.none { it.key == s.key } }
        ordered + remaining
    }

    Box(Modifier.fillMaxSize()) {
        // Long-press sheet for Lock/Unlock and Rearranging sections.
        optionsCard?.let { heldCard ->
            HomeCardOptionsSheet(
                card = heldCard,
                canToggleLock = heldCard.key != LibraryCardStateRepository.YOUR_CARDS_KEY,
                onToggleLock = {
                    val toggleWork = {
                        if (heldCard.locked) {
                            val keysToClear = when (heldCard.key) {
                                LibraryCardStateRepository.DOCUMENTS_KEY -> listOf(
                                    LibraryCardStateRepository.DOCUMENTS_KEY,
                                    LibraryCardStateRepository.VAULT_KEY,
                                    "category-Files",
                                    SharedVaultRepository.CARD_KEY,
                                )
                                LibraryCardStateRepository.CAPTURES_KEY -> listOf(
                                    LibraryCardStateRepository.CAPTURES_KEY,
                                    "category-Screenshots",
                                    "category-TemporaryClick",
                                )
                                LibraryCardStateRepository.COMMITMENTS_KEY -> listOf(
                                    LibraryCardStateRepository.COMMITMENTS_KEY,
                                    "category-Subscriptions",
                                    "category-Warranties",
                                )
                                else -> listOf(heldCard.key)
                            }
                            keysToClear.forEach { k ->
                                if (k in lockedKeys) vm.toggleLock(k)
                            }
                            onMessage("${heldCard.label} unlocked")
                        } else {
                            vm.toggleLock(heldCard.key)
                            onMessage("${heldCard.label} locked")
                        }
                    }
                    if (heldCard.locked) {
                        authenticateAction(
                            title = "Unlock ${heldCard.label}",
                            subtitle = "Confirm your identity to unlock this section",
                            onSuccess = toggleWork,
                        )
                    } else {
                        toggleWork()
                    }
                },
                onReorderCards = { reorderMode = true },
                onDismiss = { optionsCard = null },
            )
        }

        LegacyBackupReminderDialogs(
            open = legacyDialogOpen,
            warning = legacyWarning,
            onClose = { legacyDialogOpen = false },
            onMessage = onMessage,
            reminderVm = legacyBackupVm,
        )

        val listState = rememberLazyListState()
        val haptics = LocalHapticFeedback.current
        var draggingKey by remember { mutableStateOf<String?>(null) }
        var dragOffsetY by remember { mutableFloatStateOf(0f) }
        val latestSections by rememberUpdatedState(homeSections)

        LazyColumn(
            state = listState,
            userScrollEnabled = draggingKey == null,
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "home-header") {
                TodayHeading(
                    sync = syncState,
                    legacyBackupWarning = legacyWarning != null,
                    onLegacyBackupWarning = { legacyDialogOpen = true },
                    onBinClick = onBin,
                ) {
                    when (syncState?.mode) {
                        SyncMode.NotSynced, SyncMode.Failed -> {
                            if (!syncVm.startBackup()) onDriveBackup()
                        }
                        SyncMode.NotConnected -> onDriveBackup()
                        else -> Unit
                    }
                }
            }

            item(key = "home-notice") {
                HomeAlertStrip(
                    alerts = homeAlerts,
                    onEmptyClick = onSeeAllReminders,
                )
            }

            if (claudeUnlocked) {
                item(key = "home-claude") {
                    com.recall.app.ui.components.ClaudeAccountsSection(now, onMessage)
                }
            }

            item(key = "home-sections-label") {
                val cs = MaterialTheme.colorScheme
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 4.dp, end = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "YOUR VAULT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.1.sp,
                        ),
                        color = cs.primary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (reorderMode) {
                            if (sectionOrder != com.recall.app.data.HomeCardPreferences.DEFAULT_SECTION_ORDER) {
                                Surface(
                                    onClick = { homePrefs.resetSectionOrder() },
                                    shape = CircleShape,
                                    color = cs.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    draggingKey = null
                                    dragOffsetY = 0f
                                    reorderMode = false
                                },
                                shape = CircleShape,
                                color = cs.primaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = cs.onPrimaryContainer,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "Done",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cs.onPrimaryContainer,
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = { reorderMode = true },
                                shape = CircleShape,
                                color = cs.surfaceContainerHigh,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.SwapVert,
                                        contentDescription = "Reorder sections",
                                        tint = cs.primary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "Reorder",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cs.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (all == null) {
                item(key = "home-loading") {
                    Text(
                        text = "Loading your vault…",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                    )
                }
            } else {
                itemsIndexed(homeSections, key = { _, item -> item.key }) { _, section ->
                    val isDragging = draggingKey == section.key
                    val dragModifier = if (reorderMode) {
                        Modifier.pointerInput(section.key, reorderMode) {
                            detectDragGestures(
                                onDragStart = {
                                    draggingKey = section.key
                                    dragOffsetY = 0f
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = {
                                    draggingKey = null
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingKey = null
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val orderedKeys = latestSections.map { it.key }
                                    val currentIndex = orderedKeys.indexOf(section.key)
                                    if (currentIndex < 0) return@detectDragGestures
                                    val infoByKey = listState.layoutInfo.visibleItemsInfo.associateBy { it.key }
                                    val currentInfo = infoByKey[section.key] ?: return@detectDragGestures
                                    val bounds = orderedKeys.map { key ->
                                        val info = infoByKey[key]
                                        if (info != null) info.offset to (info.offset + info.size) else null
                                    }
                                    val draggedCenterY = currentInfo.offset + currentInfo.size / 2f + dragOffsetY
                                    val targetIndex = com.recall.app.data.HomeCardPreferences.computeDragSwapTarget(
                                        currentIndex = currentIndex,
                                        draggedCenterY = draggedCenterY,
                                        itemBounds = bounds,
                                    )
                                    if (targetIndex != currentIndex && targetIndex in orderedKeys.indices) {
                                        val targetInfo = infoByKey[orderedKeys[targetIndex]]
                                        if (targetInfo != null) {
                                            val updatedOrder = com.recall.app.data.HomeCardPreferences.reorderSectionKeys(
                                                current = orderedKeys,
                                                fromIndex = currentIndex,
                                                toIndex = targetIndex,
                                            )
                                            homePrefs.setSectionOrder(updatedOrder)
                                            dragOffsetY -= (targetInfo.offset - currentInfo.offset).toFloat()
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    }

                    HomeExpressiveSectionRow(
                        card = section,
                        onClick = { if (!reorderMode) section.onOpen() },
                        onLongClick = { if (!reorderMode) optionsCard = section },
                        reorderMode = reorderMode,
                        isDragging = isDragging,
                        dragOffsetY = if (isDragging) dragOffsetY else 0f,
                        dragModifier = dragModifier,
                        modifier = if (isDragging) {
                            Modifier.zIndex(10f)
                        } else {
                            Modifier.animateItem(
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeExpressiveSectionRow(
    card: PinnedStackCardData,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    reorderMode: Boolean = false,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    dragModifier: Modifier = Modifier,
    modifier: Modifier = Modifier,
) {
    val palette = expressiveCardColorsFor(card.key, card.isYourCards)
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.035f
            pressed && !reorderMode -> 0.975f
            else -> 1f
        },
        animationSpec = RecallMotion.SpatialBouncyFloat,
        label = "homeSectionScale",
    )
    val elevation by animateDpAsState(
        targetValue = if (isDragging) 14.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "homeSectionElevation",
    )
    val shape = RoundedCornerShape(26.dp)

    Surface(
        shape = shape,
        color = palette.container,
        shadowElevation = elevation,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = dragOffsetY
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(dragModifier)
            .then(
                if (reorderMode) Modifier else Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(color = palette.iconContainer),
                    onClick = onClick,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    },
                ),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(palette.iconContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = card.icon,
                    contentDescription = null,
                    tint = palette.onIconContainer,
                    modifier = Modifier.size(24.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = card.label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = palette.onContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (reorderMode) "Hold & drag to move" else card.countLabel,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                    ),
                    color = palette.onContainerMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (reorderMode) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDragging) palette.iconContainer else palette.pillContainer,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DragHandle,
                            contentDescription = "Drag to reorder ${card.label}",
                            tint = if (isDragging) palette.onIconContainer else palette.onPillContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            } else {
                if (card.locked) {
                    Surface(
                        shape = CircleShape,
                        color = palette.pillContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "Locked",
                                tint = palette.onPillContainer,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Locked",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.onPillContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                } else if (card.itemCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = palette.pillContainer,
                    ) {
                        Text(
                            text = card.itemCount.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.onPillContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = palette.onContainerMuted,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

private fun previewForSearchResult(item: RecallSearchResult): PinnedCardPreview = when (item) {
    is RecallSearchResult.MemoryResult -> PinnedCardPreview(
        title = item.memory.title.ifBlank { item.memory.note.orEmpty().lineSequence().firstOrNull().orEmpty().ifBlank { "Sticky note" } },
        itemId = item.memory.id,
    )
    is RecallSearchResult.ThingResult -> PinnedCardPreview(
        title = item.thing.name,
        meta = item.thing.location.takeIf { it.isNotBlank() },
        itemId = item.thing.id,
    )
    is RecallSearchResult.ReminderResult -> PinnedCardPreview(
        title = item.reminder.title,
        itemId = item.reminder.id,
    )
    is RecallSearchResult.FileResult -> PinnedCardPreview(
        title = item.file.title.orEmpty().ifBlank { item.file.displayName },
        meta = item.file.mimeType?.substringAfter('/')?.uppercase()?.take(6),
        itemId = item.file.id,
    )
    is RecallSearchResult.KnowledgeResult -> PinnedCardPreview(
        title = item.item.title.ifBlank { item.item.type.lowercase().replaceFirstChar { ch -> ch.uppercase() } },
        meta = item.item.amount?.let { amt -> if (amt % 1.0 == 0.0) "₹${amt.toLong()}" else "₹${"%.2f".format(amt)}" }
            ?: item.item.note?.lineSequence()?.firstOrNull()?.take(18),
        itemId = item.item.id,
    )
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/** Returns true when a reminder has a daily or repeating routine rule and should not clutter the top Notice card. */
internal fun isRoutineRepeatingReminder(repeatRule: String?): Boolean {
    if (repeatRule.isNullOrBlank()) return false
    return com.recall.app.reminders.ReminderRepeat.fromStored(repeatRule) != null
}

/**
 * Pure builder for the Notice strip combining Needs Attention alerts (missing permissions
 * and important one-off overdue reminders) ahead of upcoming non-repeating Alarms, Reminders,
 * Warranties, and Subscriptions. Daily/repeating routine reminders are intentionally excluded.
 */
internal fun buildHomeAlerts(
    allItems: List<RecallSearchResult>,
    missingPermissions: List<MissingPermission>,
    now: Long,
    is24Hour: Boolean,
    needsAttentionEnabled: Boolean,
    alarmsEnabled: Boolean,
    remindersEnabled: Boolean,
    warrantyAlertsEnabled: Boolean,
    subscriptionAlertsEnabled: Boolean,
    onOpenPermissions: () -> Unit,
    onOpenReminder: (Long) -> Unit,
    onOpenCommitments: () -> Unit,
    onOpenPermission: (MissingPermission) -> Unit = { onOpenPermissions() },
): List<HomeAlertItem> {
    val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
    val attentionAlerts = buildList {
        if (needsAttentionEnabled) {
            missingPermissions.forEach { perm ->
                add(
                    HomeAlertItem(
                        kind = HomeAlertKind.NEEDS_ATTENTION,
                        tag = "Needs attention",
                        title = perm.title,
                        timeLabel = perm.action,
                        dueAt = Long.MIN_VALUE,
                        accent = RecallWarning,
                        onClick = { onOpenPermission(perm) },
                    ),
                )
            }
            allItems.filterIsInstance<RecallSearchResult.ReminderResult>()
                .map { it.reminder }
                .filter { it.enabled && it.scheduledAt <= now && !isRoutineRepeatingReminder(it.repeatRule) }
                .sortedBy { it.scheduledAt }
                .forEach { overdue ->
                    add(
                        HomeAlertItem(
                            kind = HomeAlertKind.NEEDS_ATTENTION,
                            tag = "Overdue",
                            title = overdue.title.ifBlank { "Reminder" },
                            timeLabel = "Overdue",
                            dueAt = overdue.scheduledAt,
                            accent = RecallError,
                            onClick = { onOpenReminder(overdue.id) },
                        ),
                    )
                }
        }
    }

    val upcomingAlerts = buildList {
        allItems.filterIsInstance<RecallSearchResult.ReminderResult>()
            .map { it.reminder }
            .filter { it.enabled && it.scheduledAt > now && !isRoutineRepeatingReminder(it.repeatRule) }
            .forEach { reminder ->
                if (reminder.highPriority && alarmsEnabled) {
                    add(
                        HomeAlertItem(
                            kind = HomeAlertKind.ALARM,
                            tag = "Alarm",
                            title = reminder.title.ifBlank { "Alarm" },
                            timeLabel = formatAlertTimeBadge(reminder.scheduledAt, now, is24Hour = is24Hour),
                            dueAt = reminder.scheduledAt,
                            accent = RecallNavBlueAccent,
                            onClick = { onOpenReminder(reminder.id) },
                        ),
                    )
                } else if (!reminder.highPriority && remindersEnabled) {
                    add(
                        HomeAlertItem(
                            kind = HomeAlertKind.REMINDER,
                            tag = "Reminder",
                            title = reminder.title.ifBlank { "Reminder" },
                            timeLabel = formatAlertTimeBadge(reminder.scheduledAt, now, is24Hour = is24Hour),
                            dueAt = reminder.scheduledAt,
                            accent = RecallNavBlueAccent,
                            onClick = { onOpenReminder(reminder.id) },
                        ),
                    )
                }
            }

        if (warrantyAlertsEnabled) {
            allItems.filterIsInstance<RecallSearchResult.KnowledgeResult>()
                .map { it.item }
                .filter { it.type == KnowledgeType.WARRANTY.name }
                .forEach { warranty ->
                    val due = warranty.expiresAt ?: return@forEach
                    if (due > now && due - now <= sevenDaysMs) {
                        add(
                            HomeAlertItem(
                                kind = HomeAlertKind.WARRANTY,
                                tag = "Warranty",
                                title = warranty.title.ifBlank { "Warranty expiring" },
                                timeLabel = formatAlertTimeBadge(due, now, is24Hour = is24Hour),
                                dueAt = due,
                                accent = RecallWarning,
                                onClick = onOpenCommitments,
                            ),
                        )
                    }
                }
        }

        if (subscriptionAlertsEnabled) {
            allItems.filterIsInstance<RecallSearchResult.KnowledgeResult>()
                .map { it.item }
                .filter { it.type == KnowledgeType.SUBSCRIPTION.name }
                .forEach { sub ->
                    val due = sub.renewsAt ?: sub.expiresAt ?: return@forEach
                    if (due > now && due - now <= sevenDaysMs) {
                        add(
                            HomeAlertItem(
                                kind = HomeAlertKind.SUBSCRIPTION,
                                tag = "Subscription",
                                title = sub.title.ifBlank { "Subscription renewal" },
                                timeLabel = formatAlertTimeBadge(due, now, is24Hour = is24Hour),
                                dueAt = due,
                                accent = RecallNavBlueAccent,
                                onClick = onOpenCommitments,
                            ),
                        )
                    }
                }
        }
    }.sortedBy { it.dueAt }

    return attentionAlerts + upcomingAlerts
}

/** Pure days-remaining label for Commitments previews on Home ("Today", "3d left", "Overdue 2d"). */
internal fun formatCommitmentDaysRemaining(dueAt: Long?, now: Long): String? {
    if (dueAt == null) return null
    val dayMs = 86_400_000L
    val diffMs = dueAt - now
    return when {
        diffMs < 0L -> {
            val daysOver = ((-diffMs) / dayMs).coerceAtLeast(1L)
            "Overdue ${daysOver}d"
        }
        diffMs < dayMs -> "Today"
        else -> {
            val daysLeft = ((diffMs + dayMs - 1L) / dayMs).coerceAtLeast(1L)
            "${daysLeft}d left"
        }
    }
}

private fun pinnedCountLabel(category: RecallCategory, n: Int): String {
    val (one, many) = when (category) {
        RecallCategory.Reminders -> "reminder" to "reminders"
        RecallCategory.Passwords -> "saved" to "saved"
        RecallCategory.Receipts -> "receipt" to "receipts"
        RecallCategory.Warranties -> "warranty" to "warranties"
        RecallCategory.Subscriptions -> "subscription" to "subscriptions"
        RecallCategory.Files -> "file" to "files"
        RecallCategory.Screenshots -> "snap" to "snaps"
        RecallCategory.TemporaryClick -> "photo" to "photos"
    }
    return "$n ${if (n == 1) one else many}"
}

private fun shortTimeLeft(ms: Long): String {
    val minutes = (ms.coerceAtLeast(0L) / 60_000L)
    return if (minutes >= 48 * 60) "${minutes / (24 * 60)}d" else if (minutes >= 60) "${minutes / 60}h" else if (minutes >= 1) "${minutes}m" else "under 1m"
}

/** Pure split of Vault files vs Shared Vault files, including files inside unlocked folders and excluding locked folders. */
internal data class VaultHomeSummary(
    val regularFiles: List<FileItemEntity>,
    val sharedFiles: List<FileItemEntity>,
    val visibleFolderCount: Int,
    val totalCount: Int,
    val subtitle: String,
    val previews: List<PinnedCardPreview>,
)

internal fun splitVaultHomeItems(
    files: List<FileItemEntity>,
    folders: List<FileFolderEntity>,
    lockedKeys: Set<String> = emptySet(),
): VaultHomeSummary {
    val folderById = folders.associateBy { it.id }
    val sharedFolderIds = folders.filter { SharedVaultRepository.isSharedFolderName(it.name) }.map { it.id }.toSet()
    val visibleFolders = folders.filterNot { SharedVaultRepository.isSharedFolderName(it.name) }

    val unlockedFiles = files.filter { file ->
        val fid = file.folderId
        fid == null || "folder-$fid" !in lockedKeys
    }

    val regularFiles = unlockedFiles.filter { it.folderId == null || it.folderId !in sharedFolderIds }
    val sharedFiles = unlockedFiles.filter { it.folderId != null && it.folderId in sharedFolderIds }

    val previews = (
        regularFiles.map { file ->
            val folderName = file.folderId?.let { folderById[it]?.name }
            file.createdAt to PinnedCardPreview(
                title = file.title.orEmpty().ifBlank { file.displayName },
                meta = folderName ?: file.mimeType?.substringAfter('/')?.uppercase()?.take(6),
                itemId = file.id,
            )
        } + sharedFiles.map { file ->
            val folderName = file.folderId?.let { folderById[it]?.name }
            val label = if (folderName != null && !folderName.equals(SharedVaultRepository.INTERNAL_FOLDER_NAME, ignoreCase = true)) {
                folderName
            } else {
                "Shared"
            }
            file.createdAt to PinnedCardPreview(
                title = file.title.orEmpty().ifBlank { file.displayName },
                meta = label,
                itemId = file.id,
            )
        }
        ).sortedByDescending { it.first }.take(5).map { it.second }

    val subtitle = when {
        regularFiles.isNotEmpty() && sharedFiles.isNotEmpty() ->
            "${regularFiles.size} ${if (regularFiles.size == 1) "file" else "files"} \u00B7 ${sharedFiles.size} shared"
        sharedFiles.isNotEmpty() -> "${sharedFiles.size} shared"
        regularFiles.isNotEmpty() && visibleFolders.isNotEmpty() ->
            "${regularFiles.size} ${if (regularFiles.size == 1) "file" else "files"} \u00B7 ${visibleFolders.size} ${if (visibleFolders.size == 1) "folder" else "folders"}"
        visibleFolders.isNotEmpty() ->
            "${visibleFolders.size} ${if (visibleFolders.size == 1) "folder" else "folders"}"
        else -> "${regularFiles.size} ${if (regularFiles.size == 1) "file" else "files"}"
    }
    return VaultHomeSummary(
        regularFiles = regularFiles,
        sharedFiles = sharedFiles,
        visibleFolderCount = visibleFolders.size,
        totalCount = regularFiles.size + sharedFiles.size,
        subtitle = subtitle,
        previews = previews,
    )
}

@Composable
private fun TodayHeading(
    sync: SyncStatusState? = null,
    legacyBackupWarning: Boolean = false,
    onLegacyBackupWarning: () -> Unit = {},
    onBinClick: () -> Unit = {},
    onSync: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.recall_logo_transparent),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.size(30.dp),
            )
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = cs.onBackground,
                modifier = Modifier.weight(1f, fill = false).padding(start = 8.dp),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        if (legacyBackupWarning) LegacyBackupWarningChip(onLegacyBackupWarning) else SyncStatusChip(sync, onSync)
        Spacer(Modifier.width(8.dp))
        Surface(
            onClick = onBinClick,
            shape = CircleShape,
            color = cs.surfaceContainerHigh,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Bin",
                    tint = cs.onSurface,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun TodayPreview() = RecallTheme {
    Column(Modifier.padding(18.dp)) {
        TodayHeading()
        Spacer(Modifier.height(16.dp))
        Text("All clear · Nothing urgent right now", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}