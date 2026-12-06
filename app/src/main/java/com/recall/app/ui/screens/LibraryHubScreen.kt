package com.recall.app.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.data.PinResult
import com.recall.app.data.RecallSearchResult
import com.recall.app.data.customCardKey
import com.recall.app.data.local.CustomLibraryCardEntity
import com.recall.app.R
import com.recall.app.ui.components.*
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.theme.*

private fun categoryCardKey(category: RecallCategory) = "category-${category.name}"
private enum class LibraryCardEditMode { Reorder, Resize }

/** How much a card grows while it is lifted; the drag handle compensates so the card stays under the finger. */
private const val EDIT_LIFT_SCALE = 0.04f

/**
 * Live drag-to-reorder for the Edit cards grid.
 *
 * The dragged card is drawn at [pos] (its top-left in the grid viewport, following the finger) no matter where the
 * grid currently lays it out, so reordering while dragging never makes the card jump: other cards animate out of the
 * way and the dragged card keeps tracking the finger. When the finger lifts the card eases into its final slot.
 */
@Stable
private class HubDragState(
    private val grid: LazyGridState,
    private val canSwap: (dragged: String, target: String) -> Boolean,
    private val swap: (dragged: String, target: String) -> Unit,
) {
    var key by mutableStateOf<String?>(null)
        private set
    var settlingKey by mutableStateOf<String?>(null)
        private set
    var pos by mutableStateOf(Offset.Zero)
        private set
    private var settleFrom by mutableStateOf(Offset.Zero)
    private var settleProgress by mutableFloatStateOf(0f)
    private var swapIndex = -1
    private var swapAt = 0L

    private fun info(k: String) = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k }

    /** Offset to draw [k] at, relative to where the grid laid it out; null when [k] isn't being moved. */
    fun translation(k: String): Offset? = when {
        k == key -> info(k)?.let { Offset(pos.x - it.offset.x, pos.y - it.offset.y) }
        k == settlingKey -> settleFrom * settleProgress
        else -> null
    }

    fun start(k: String) {
        val item = info(k) ?: return
        settlingKey = null
        key = k
        pos = Offset(item.offset.x.toFloat(), item.offset.y.toFloat())
        swapIndex = -1
    }

    fun dragBy(delta: Offset) {
        if (key == null) return
        pos += delta
        trySwap()
    }

    /** Moves the dragged card into the slot of the card its centre is over (only the middle of a card counts, which avoids flip-flopping). */
    fun trySwap() {
        val k = key ?: return
        val items = grid.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.key == k } ?: return
        val now = System.currentTimeMillis()
        if (swapIndex >= 0) {
            // Wait until the grid has actually re-laid out after the last swap before swapping again.
            if (me.index == swapIndex && now - swapAt < 300) return
            swapIndex = -1
        }
        val cx = pos.x + me.size.width / 2f
        val cy = pos.y + me.size.height / 2f
        val target = items.firstOrNull { t ->
            val tk = t.key as? String ?: return@firstOrNull false
            if (tk == k || !canSwap(k, tk)) return@firstOrNull false
            val w = t.size.width
            val h = t.size.height
            cx >= t.offset.x + w * 0.2f && cx <= t.offset.x + w * 0.8f &&
                cy >= t.offset.y + h * 0.2f && cy <= t.offset.y + h * 0.8f
        }?.key as? String ?: return
        swapIndex = me.index
        swapAt = now
        swap(k, target)
    }

    /** Pixels to scroll this frame while the dragged card is near the top or bottom edge. */
    fun autoScrollDelta(edgePx: Float, maxPx: Float): Float {
        val k = key ?: return 0f
        val me = info(k) ?: return 0f
        val viewport = grid.layoutInfo.viewportSize.height.toFloat()
        val top = pos.y
        val bottom = pos.y + me.size.height
        return when {
            top < edgePx -> -maxPx * ((edgePx - top) / edgePx).coerceIn(0f, 1f)
            bottom > viewport - edgePx -> maxPx * ((bottom - (viewport - edgePx)) / edgePx).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    fun end(scope: CoroutineScope) {
        val k = key ?: return
        val item = info(k)
        settleFrom = if (item != null) Offset(pos.x - item.offset.x, pos.y - item.offset.y) else Offset.Zero
        settleProgress = 1f
        settlingKey = k
        key = null
        scope.launch {
            animate(1f, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { v, _ -> settleProgress = v }
            if (settlingKey == k) settlingKey = null
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
@Composable
fun LibraryHubScreen(
    onOpen: (String) -> Unit,
    onMessage: (String) -> Unit,
    onUndoMessage: (String, () -> Unit, () -> Unit) -> Unit = { text, _, commit -> onMessage(text); commit() },
    initialTab: String = "",
    initialAction: String = "",
    initialCustomCardId: Long? = null,
    directDestination: Boolean = false,
    onDestinationBack: () -> Unit = {},
    onHubBack: (() -> Unit)? = null,
    onRootSwipeEnabled: (Boolean) -> Unit = {},
    vm: LibraryBrowserViewModel = viewModel(),
    passwordVm: PasswordVaultViewModel = viewModel(),
    customVm: CustomLibraryViewModel = viewModel(),
    dropVm: DropViewModel = viewModel(),
) {
    val customCards by customVm.cards.collectAsState()
    val lockedKeys by vm.lockedKeys.collectAsState()
    // Authorization is intentionally not saved across screen recreation.
    var customId by remember { mutableStateOf<Long?>(null) }
    var customLinkHandled by remember(initialCustomCardId) { mutableStateOf(initialCustomCardId == null) }
    var customEditor by remember { mutableStateOf(false) }
    var editingCustom by remember { mutableStateOf<CustomLibraryCardEntity?>(null) }
    var deletingCustom by remember { mutableStateOf<CustomLibraryCardEntity?>(null) }
    val initialCategory = remember(initialTab) {
        RecallCategory.entries.firstOrNull { it.name.equals(initialTab, true) || it.label.equals(initialTab, true) }
    }
    val opensSaveSomething = initialTab.equals("SaveSomething", true)
    val opensSharedVault = initialTab.equals("SharedVault", true)
    // Start on the requested unlocked card immediately. Waiting for the visibility effect below
    // made the nav-bar destination show a spinner (and occasionally the previous card) first.
    // Locked destinations remain gated until the existing authentication flow succeeds.
    var category by remember(initialTab) {
        mutableStateOf(initialCategory?.takeUnless { categoryCardKey(it) in lockedKeys })
    }
    var sharedVaultOpen by remember(initialTab) {
        mutableStateOf(opensSharedVault && com.recall.app.data.SharedVaultRepository.CARD_KEY !in lockedKeys)
    }
    // The widget's "Your Cards" button opens the built-in Your Cards card (a custom card, found by name once cards load).
    val opensYourCards = initialTab.equals("YourCards", true)
    var initialCategoryHandled by remember(initialTab) {
        mutableStateOf(category != null || (initialCategory == null && !opensSaveSomething && !opensYourCards))
    }
    var pendingAction by rememberSaveable(initialAction) { mutableStateOf(initialAction) }
    val all by vm.all.collectAsState()
    val passwordEntries by passwordVm.entries.collectAsState()
    val temporaryItems by dropVm.items.collectAsState()
    val pinnedKeys by vm.pinnedKeys.collectAsState()
    val navigationLibraryCardKey by vm.navigationLibraryCardKey.collectAsState()
    val archivedKeys by vm.archivedKeys.collectAsState()
    val storedOrder by vm.orderedKeys.collectAsState()
    // Temporary Click is opened from Home, so it is not a Library card.
    val defaultKeys = listOf(com.recall.app.data.SharedVaultRepository.CARD_KEY) + RecallCategory.entries
        .filter { it != RecallCategory.TemporaryClick && (it != RecallCategory.Reminders || navigationLibraryCardKey != null) }
        .map(::categoryCardKey) + customCards.orEmpty().map { customCardKey(it.id) }
    var rearranging by remember { mutableStateOf(false) }
    // True for a moment after Done so the grid keeps showing the new order until the saved order catches up (no flicker).
    var committing by remember { mutableStateOf(false) }
    // The card whose options (pin / lock / archive) are showing in the bar at the bottom; set by pressing and holding a card.
    var optionsKey by remember { mutableStateOf<String?>(null) }
    var lastOptionsKey by remember { mutableStateOf("") }
    var editCardMode by remember { mutableStateOf(LibraryCardEditMode.Reorder) }
    val storedPinnedOrder by vm.pinnedOrder.collectAsState()
    // Pinned and regular cards are arranged separately; a card can never be dragged into the other section.
    var arrangedPinned by remember { mutableStateOf(emptyList<String>()) }
    var arrangedOther by remember { mutableStateOf(emptyList<String>()) }
    var hubMenu by remember { mutableStateOf(false) }
    val layoutPrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("recall_view_modes", Context.MODE_PRIVATE)
    var showLibraryDescriptions by remember {
        mutableStateOf(layoutPrefs.getBoolean("library_hub_descriptions", true))
    }
    // One grid is used for browsing AND editing, so entering Edit cards never swaps containers or jumps.
    val hubGrid = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    var resizingCard by remember { mutableStateOf(false) }
    var expandedCardKeys by remember {
        mutableStateOf(layoutPrefs.getStringSet("library_hub_wide_cards", emptySet()).orEmpty().toSet())
    }
    val cardExpandThresholdPx = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
    fun setCardExpanded(key: String, expanded: Boolean) {
        val next = if (expanded) expandedCardKeys + key else expandedCardKeys - key
        expandedCardKeys = next
        layoutPrefs.edit().putStringSet("library_hub_wide_cards", next.toMutableSet()).apply()
    }
    // Dragging a card's side handle outward makes it full width, inward makes it half width. It applies live, as soon
    // as the drag passes the threshold, so the card resizes under the finger instead of after release.
    fun resizeEdgeGesture(key: String, isStartEdge: Boolean): Modifier =
        Modifier.pointerInput(key, cardExpandThresholdPx, isStartEdge) {
            var travelled = 0f
            detectHorizontalDragGestures(
                onDragStart = { travelled = 0f; resizingCard = true },
                onDragEnd = { resizingCard = false },
                onDragCancel = { resizingCard = false },
            ) { change, dragAmount ->
                change.consume()
                travelled += dragAmount
                val outward = if (isStartEdge) -travelled else travelled
                val isWide = key in expandedCardKeys
                if (!isWide && outward >= cardExpandThresholdPx) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    setCardExpanded(key, true)
                    travelled = 0f
                } else if (isWide && outward <= -cardExpandThresholdPx) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    setCardExpanded(key, false)
                    travelled = 0f
                }
            }
        }
    val resizeHandles: @Composable BoxScope.(String) -> Unit = { key ->
        if (rearranging && editCardMode == LibraryCardEditMode.Resize) {
            // matchParentSize: the handles span the card's real height (the grid gives items unbounded height).
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.align(Alignment.CenterStart).width(24.dp).fillMaxHeight()
                        .then(resizeEdgeGesture(key, isStartEdge = true)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.width(5.dp).height(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(RecallAccent))
                }
                Box(
                    Modifier.align(Alignment.CenterEnd).width(24.dp).fillMaxHeight()
                        .then(resizeEdgeGesture(key, isStartEdge = false)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.width(5.dp).height(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(RecallAccent))
                }
            }
        }
    }
    var addLocation by remember { mutableStateOf(false) }
    var snapOnOpen by remember { mutableStateOf(false) }
    var voiceOpen by remember { mutableStateOf(false) }
    var locationConfirmation by remember { mutableStateOf<String?>(null) }
    val hubScope = rememberCoroutineScope()
    val dragState = remember(hubGrid) {
        HubDragState(
            grid = hubGrid,
            canSwap = { dragged, target -> (dragged in arrangedPinned && target in arrangedPinned) || (dragged in arrangedOther && target in arrangedOther) },
            swap = { dragged, target ->
                val inPinned = dragged in arrangedPinned
                val list = (if (inPinned) arrangedPinned else arrangedOther).toMutableList()
                val from = list.indexOf(dragged)
                val to = list.indexOf(target)
                if (from >= 0 && to >= 0 && from != to) {
                    list.add(to, list.removeAt(from))
                    if (inPinned) arrangedPinned = list else arrangedOther = list
                }
            },
        )
    }
    val visibleKeys = (storedOrder.filter { it in defaultKeys } + defaultKeys.filter { it !in storedOrder })
        .filter { it !in archivedKeys && it != navigationLibraryCardKey }
    val pinnedDisplay = storedPinnedOrder.filter { it in pinnedKeys && it in visibleKeys } +
            visibleKeys.filter { it in pinnedKeys && it !in storedPinnedOrder }
    val otherDisplay = visibleKeys.filter { it !in pinnedKeys }
    LaunchedEffect(defaultKeys, storedOrder) {
        if(customCards != null) vm.reconcileOrder(defaultKeys)
    }
    val rootPageActive = com.recall.app.ui.navigation.LocalRootPageActive.current
    SideEffect {
        if (directDestination || rootPageActive) {
            onRootSwipeEnabled(!directDestination && category == null && customId == null && !sharedVaultOpen && !rearranging && !resizingCard && !customEditor && deletingCustom == null)
        }
    }
    val currentCustomId = customId
    val currentCategory = category
    val currentCardKey: String? = when {
        sharedVaultOpen -> com.recall.app.data.SharedVaultRepository.CARD_KEY
        currentCustomId != null -> customCardKey(currentCustomId)
        currentCategory != null -> categoryCardKey(currentCategory)
        else -> null
    }
    // Non-null while a locked Library card (Pass Manager, Your Cards, Receipts, Warranties, etc.) is waiting for device authentication.
    var lockedScreenKey by remember { mutableStateOf<String?>(null) }
    var lockedScreenAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val isViewingLockedCard = (directDestination || rootPageActive) && (
        (currentCardKey != null && currentCardKey in lockedKeys) ||
        currentCategory == RecallCategory.Passwords ||
        lockedScreenKey != null
    )
    com.recall.app.ui.util.SecureFlagEffect(isViewingLockedCard)
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as com.recall.app.RecallApplication
    val sharedVaultItems by app.sharedVaultRepository.items.collectAsState(initial = emptyList())
    val reminderItems by app.reminderRepository.observeAll().collectAsState(initial = emptyList())
    if(voiceOpen) com.recall.app.ui.components.VoiceDropSheet(onDismiss={voiceOpen=false},onMessage=onMessage)
    if(addLocation) AddLocationComposer(startWithCamera=snapOnOpen,onDismiss={addLocation=false;snapOnOpen=false},onSaved={armed ->
        addLocation=false;snapOnOpen=false
        locationConfirmation = if(armed) "Item and reminder saved" else "Item saved to Where I Put It"
    })
    fun destinationBack() {
        lockedScreenKey = null
        lockedScreenAction = null
        if (directDestination) onDestinationBack() else { category = null; customId = null; sharedVaultOpen = false }
    }
    var pendingUnlockKey by remember { mutableStateOf<String?>(null) }
    var pendingRemoveLock by remember { mutableStateOf(false) }
    var afterUnlock by remember { mutableStateOf<(() -> Unit)?>(null) }
    var afterAuthFailure by remember { mutableStateOf<(() -> Unit)?>(null) }

    val unlockLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val key = pendingUnlockKey
        val removeLock = pendingRemoveLock
        val action = afterUnlock
        val failure = afterAuthFailure
        pendingUnlockKey = null
        pendingRemoveLock = false
        afterUnlock = null
        afterAuthFailure = null
        if (result.resultCode == Activity.RESULT_OK && key != null) {
            if (removeLock) {
                vm.toggleLock(key)
                onMessage("Card unlocked")
            }
            action?.invoke()
        } else failure?.invoke()
    }

    fun authenticate(key: String, removeLock: Boolean = false, requireDeviceLock: Boolean = false, rejected: (() -> Unit)? = null, then: (() -> Unit)? = null) {
        val manager = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val intent = manager.createConfirmDeviceCredentialIntent(
            if (removeLock) "Remove Recall card lock" else "Open locked Recall card",
            "Confirm your device lock to continue",
        )
        if (intent == null) {
            if (requireDeviceLock || key in lockedKeys || removeLock) { onMessage("Set a device screen lock to protect this collection."); rejected?.invoke(); return }
            if (removeLock) {
                vm.toggleLock(key)
                onMessage("Card unlocked")
            }
            then?.invoke()
        } else {
            pendingUnlockKey = key
            pendingRemoveLock = removeLock
            afterUnlock = then
            afterAuthFailure = rejected
            try { unlockLauncher.launch(intent) }
            catch (_: Exception) {
                pendingUnlockKey = null; pendingRemoveLock = false; afterUnlock = null; afterAuthFailure = null
                onMessage("Device authentication couldn't start. Please try again.")
                rejected?.invoke()
            }
        }
    }

    fun pinCard(key: String) {
        when (vm.togglePin(key)) {
            PinResult.Pinned -> onMessage("Pinned to Home")
            PinResult.Unpinned -> onMessage("Removed from Home")
            PinResult.LimitReached -> onMessage("You can pin up to ${com.recall.app.data.LibraryCardStateRepository.MAX_PINNED} Library cards to Home")
        }
    }
    fun lockCard(key: String) {
        if (key in lockedKeys) authenticate(key, removeLock = true)
        else if (key == "category-TemporaryClick" && !(context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure) {
            onMessage("Set a device screen lock before locking Temporary Click")
        } else { vm.toggleLock(key); onMessage("Card locked") }
    }
    fun archiveCard(key: String) {
        vm.archiveCard(key)
        if (key in pinnedKeys) vm.togglePin(key)
        onMessage("Card archived")
    }
    fun cardLabel(key: String): String = when {
        key == com.recall.app.data.SharedVaultRepository.CARD_KEY -> com.recall.app.data.SharedVaultRepository.CARD_TITLE
        else -> RecallCategory.entries.firstOrNull { categoryCardKey(it) == key }?.label
            ?: customCards.orEmpty().firstOrNull { customCardKey(it.id) == key }?.name.orEmpty()
    }
    fun showLockScreenFor(key: String, requireDeviceLock: Boolean = false, onUnlocked: () -> Unit) {
        lockedScreenKey = key
        val complete: () -> Unit = {
            lockedScreenKey = null
            lockedScreenAction = null
            onUnlocked()
        }
        lockedScreenAction = complete
        authenticate(key, requireDeviceLock = requireDeviceLock, rejected = {}) { complete() }
    }
    LaunchedEffect(optionsKey) { if (optionsKey != null) { delay(7000); optionsKey = null } }
    LaunchedEffect(rearranging) { if (rearranging) optionsKey = null }

    LaunchedEffect(initialCategory, lockedKeys, initialCategoryHandled, rootPageActive, directDestination) {
        if (!rootPageActive && !directDestination) return@LaunchedEffect
        if (initialCategoryHandled) return@LaunchedEffect
        if (opensSaveSomething) {
            initialCategoryHandled = true
            onOpen(Routes.SAVED_NOTES)
            return@LaunchedEffect
        }
        val cat = initialCategory ?: return@LaunchedEffect
        initialCategoryHandled = true
        val key = categoryCardKey(cat)
        if (key in lockedKeys) {
            showLockScreenFor(key, requireDeviceLock = cat == RecallCategory.TemporaryClick) { category = cat }
        } else {
            category = cat
        }
    }

    LaunchedEffect(opensSharedVault, lockedKeys, rootPageActive, directDestination) {
        if (!rootPageActive && !directDestination) return@LaunchedEffect
        if (!opensSharedVault) return@LaunchedEffect
        val key = com.recall.app.data.SharedVaultRepository.CARD_KEY
        if (key in lockedKeys) {
            showLockScreenFor(key) { sharedVaultOpen = true }
        } else {
            sharedVaultOpen = true
        }
    }

    fun selectCategory(cat: RecallCategory) { onOpen(Routes.library(cat.name)) }

    fun openCustom(id: Long) {
        val key = customCardKey(id)
        if (key in lockedKeys) {
            showLockScreenFor(key) { customId = id }
        } else {
            customId = id
        }
    }

    LaunchedEffect(opensYourCards, customCards, initialCategoryHandled, rootPageActive, directDestination) {
        if (!rootPageActive && !directDestination) return@LaunchedEffect
        if (!opensYourCards || initialCategoryHandled) return@LaunchedEffect
        val cards = customCards ?: return@LaunchedEffect
        initialCategoryHandled = true
        val yours = cards.firstOrNull { it.normalizedName == com.recall.app.data.CustomLibraryRepository.YOUR_CARDS_NAME.lowercase() }
        if (yours != null) openCustom(yours.id)
        else { onMessage("Your Cards isn't set up yet."); if (directDestination) onDestinationBack() }
    }

    LaunchedEffect(initialCustomCardId, customCards, customLinkHandled) {
        if (customLinkHandled || customCards == null) return@LaunchedEffect
        customLinkHandled = true
        val id = initialCustomCardId ?: return@LaunchedEffect
        if (customCards!!.any { it.id == id }) openCustom(id)
        else { onMessage("This Library card no longer exists."); if(directDestination) onDestinationBack() }
    }

    // Root pages now stay composed behind sub-screens, so only react to Back while this page is the visible one.
    BackHandler(!directDestination && com.recall.app.ui.navigation.LocalRootPageActive.current && (rearranging || lockedScreenKey != null || category != null || customId != null || sharedVaultOpen)) {
        if (rearranging) {
            arrangedPinned = pinnedDisplay
            arrangedOther = otherDisplay
            rearranging = false
        } else destinationBack()
    }

    if (customEditor) CustomCardEditor(editingCustom, customVm,
        onDismiss = { customEditor = false; customVm.clearError() },
        onSaved = { customEditor = false; onMessage(if (editingCustom == null) "Library card created" else "Card updated") })
    deletingCustom?.let { card -> DeleteCustomCardDialog(card, customVm,
        onDismiss = { deletingCustom = null; customVm.clearError() },
        onDeleted = { complete ->
            deletingCustom = null; customId = null
            if(directDestination) onDestinationBack()
            onMessage(if (complete) "Library card deleted" else "Card deleted; file cleanup will retry at next launch")
        }) }

    val waitingForInitialDestination = !initialCategoryHandled ||
        (opensSharedVault && !sharedVaultOpen && lockedScreenKey == null) ||
        (category == null && customId == null && !sharedVaultOpen && lockedScreenKey == null && pendingUnlockKey != null)
    val selected = category
    when {
        lockedScreenKey != null && category == null && customId == null && !sharedVaultOpen -> {
            val activeLockedKey = lockedScreenKey!!
            val title = cardLabel(activeLockedKey).ifBlank {
                if (activeLockedKey == "category-TemporaryClick") "Temporary Click" else "Pass Manager"
            }
            PasswordLockScreen(
                title = title,
                onUnlock = {
                    authenticate(
                        activeLockedKey,
                        requireDeviceLock = activeLockedKey == "category-TemporaryClick",
                        rejected = {},
                    ) {
                        lockedScreenAction?.invoke()
                    }
                },
                onBack = { destinationBack() },
            )
        }
        waitingForInitialDestination -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        sharedVaultOpen -> SharedVaultScreen(
            repository = app.sharedVaultRepository,
            files = app.fileRepository,
            onBack = ::destinationBack,
            onMessage = onMessage,
            onUndoMessage = onUndoMessage,
            onRoute = { id, target, onRouted ->
                val routeItem: () -> Unit = {
                    hubScope.launch {
                        try { onRouted(app.sharedVaultRepository.route(id, target)) }
                        catch (t: Throwable) { onMessage(t.localizedMessage ?: "Couldn't organize this item") }
                    }
                }
                if (target == com.recall.app.data.SharedVaultCategory.PASSWORDS) {
                    authenticate("category-Passwords", requireDeviceLock = true,
                        rejected = { onMessage("Unlock your device before saving this to Passwords") }, then = routeItem)
                } else routeItem()
            },
            onOrganize = { ids, containsPasswords, complete ->
                val organizeItems: () -> Unit = {
                    hubScope.launch {
                        try {
                            val result = app.sharedVaultRepository.organize(ids)
                            complete(result)
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            onMessage(failure.localizedMessage ?: "Couldn't organize Shared Vault")
                            complete(null)
                        }
                    }
                }
                if (containsPasswords) {
                    authenticate(
                        "category-Passwords",
                        requireDeviceLock = true,
                        rejected = {
                            onMessage("Unlock your device before organizing password items")
                            complete(null)
                        },
                        then = organizeItems,
                    )
                } else organizeItems()
            },
        )
        customId != null -> {
            val card = customCards?.firstOrNull { it.id == customId }
            if (card != null) key(card.id) {
                CustomLibraryScreen(
                    card = card,
                    vm = customVm,
                    onBack = ::destinationBack,
                    onEditCard = { editingCustom = card; customEditor = true },
                    onDeleteCard = { deletingCustom = card },
                    onMessage = onMessage,
                    initialAction = pendingAction,
                    onInitialActionHandled = { pendingAction = "" },
                )
            } else Column(Modifier.padding(20.dp)) {
                Text(if (customCards == null) "Loading…" else "This Library card no longer exists.")
                TextButton(onClick = ::destinationBack) { Text("Back") }
            }
        }
        selected == RecallCategory.TemporaryClick -> {
            DropScreen(vm = dropVm, onDropFile = {}, onMessage = onMessage, initialTrashClick = true, onBack = ::destinationBack)
        }

        selected == RecallCategory.Reminders -> {
            RemindersScreen(
                onBack = ::destinationBack,
                onNew = { onOpen(Routes.reminderForm(Routes.NEW)) },
                onOpen = { onOpen(Routes.reminderForm(it.toString())) },
                onMessage = onMessage,
            )
        }

        selected != null && selected != RecallCategory.Passwords -> {
            LibraryScreen(
                onBack = ::destinationBack,
                onMessage = onMessage,
                initialTab = selected.name,
                initialAction = pendingAction,
                onInitialActionHandled = { pendingAction = "" },
                header = { title, subtitle, trailing, headerBack ->
                    if (title == null) {
                        ScreenHeader(
                            selected.label,
                            subtitle = subtitle ?: categorySubtitle(selected),
                            onBack = headerBack ?: ::destinationBack,
                            trailing = trailing,
                            inlineWithBackTitle = true,
                        )
                    } else {
                        ScreenHeader(
                            title = title,
                            subtitle = subtitle,
                            eyebrow = { Text("${selected.label} /", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onBack = headerBack ?: ::destinationBack,
                            trailing = trailing,
                            inlineWithBackTitle = true,
                        )
                    }
                },
            )
        }

        selected == RecallCategory.Passwords -> {
            PasswordVaultContent(
                vm = passwordVm,
                authenticateImport = { granted, rejected -> authenticate("category-Passwords", requireDeviceLock = true, rejected = rejected, then = granted) },
                onBack = ::destinationBack,
                onMessage = onMessage,
                initialAction = pendingAction,
                onInitialActionHandled = { pendingAction = "" },
            )
        }

        directDestination -> {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                ScreenHeader(initialCategory?.label ?: "Library card", onBack = ::destinationBack, inlineWithBackTitle = true)
                Text("Opening your protected collection…", color = RecallTextSecondary, modifier = Modifier.padding(top = 16.dp))
            }
        }
        else -> {
            val tourPulseTransition = rememberInfiniteTransition(label = "tourPulseAnim")
            val tourPulseAlpha by tourPulseTransition.animateFloat(
                initialValue = 0.20f,
                targetValue = 0.85f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
                ),
                label = "tourPulseAlpha"
            )
            val tourOnEditCardsDone = com.recall.app.ui.components.LocalTourOnEditCardsDone.current
            val tourOnCardOptionsGotIt = com.recall.app.ui.components.LocalTourOnCardOptionsGotIt.current
            val tourStep = com.recall.app.ui.components.LocalTourStep.current
            val tourBlinkThreeDot = com.recall.app.ui.components.LocalTourBlinkThreeDot.current
            val tourHighlightEdit = com.recall.app.ui.components.LocalTourHighlightEditCards.current
            val tourHighlightCard = com.recall.app.ui.components.LocalTourHighlightLibraryCard.current
            val tourOnThreeDotOpened = com.recall.app.ui.components.LocalTourOnThreeDotOpened.current

            val hubHeader:@Composable (Boolean)->Unit = { editing ->
                if (editing) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(15.dp),
                                color = RecallAccent.copy(alpha = 0.14f),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.DragIndicator, null, tint = RecallAccent, modifier = Modifier.size(23.dp))
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Edit cards", style = MaterialTheme.typography.titleLarge, color = RecallTextPrimary, fontWeight = FontWeight.SemiBold)
                                Text("Make your Library fit you", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
                            }
                            Button(
                                onClick = {
                                    vm.setSectionOrder(true, arrangedPinned)
                                    vm.setSectionOrder(false, arrangedOther)
                                    committing = true
                                    rearranging = false
                                    tourOnEditCardsDone()
                                },
                                modifier = Modifier.height(42.dp),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 17.dp),
                            ) { Text("Done", fontWeight = FontWeight.SemiBold) }
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(RecallSurfaceHigh)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf(
                                Triple(LibraryCardEditMode.Reorder, "Reorder", Icons.Outlined.DragHandle),
                                Triple(LibraryCardEditMode.Resize, "Resize", Icons.Outlined.SwapHoriz),
                            ).forEach { (mode, label, icon) ->
                                val selected = editCardMode == mode
                                Surface(
                                    onClick = { editCardMode = mode },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) RecallAccent else RecallSurfaceHigh,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            icon,
                                            null,
                                            modifier = Modifier.size(18.dp),
                                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else RecallTextSecondary,
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else RecallTextSecondary,
                                        )
                                    }
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = RecallSurfaceHigh.copy(alpha = 0.72f),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(
                                    if (editCardMode == LibraryCardEditMode.Reorder) Icons.Outlined.DragHandle else Icons.Outlined.SwapHoriz,
                                    null,
                                    tint = RecallAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    if (editCardMode == LibraryCardEditMode.Reorder) "Drag the card grip to change its order."
                                    else "Drag either side of a card to make it wider or narrower.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RecallTextSecondary,
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    arrangedPinned = defaultKeys.filter { it in arrangedPinned }
                                    arrangedOther = defaultKeys.filter { it in arrangedOther }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Icon(Icons.Outlined.RestartAlt, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Reset order")
                            }
                            Spacer(Modifier.weight(1f))
                            Surface(shape = RoundedCornerShape(50), color = RecallSurfaceHigh) {
                                Text(
                                    "${arrangedPinned.size + arrangedOther.size} cards",
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RecallTextSecondary,
                                )
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onHubBack != null) {
                            IconButton(
                                onClick = onHubBack,
                                modifier = Modifier.padding(end = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    tint = RecallTextPrimary,
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Library", style = MaterialTheme.typography.headlineMedium, color = RecallTextPrimary)
                            Text("Your personal collection", style = MaterialTheme.typography.bodyMedium, color = RecallTextSecondary)
                        }
                        val shouldBlinkMenu = tourBlinkThreeDot
                        Box(contentAlignment = Alignment.Center) {
                            if (shouldBlinkMenu) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = tourPulseAlpha))
                                )
                            }
                            IconButton(onClick={hubMenu=true; if (tourBlinkThreeDot) tourOnThreeDotOpened()}){
                                Icon(
                                    Icons.Outlined.MoreVert,
                                    "Library options",
                                    tint = if (shouldBlinkMenu) MaterialTheme.colorScheme.primary else RecallTextPrimary
                                )
                            }
                            RecallDropdownMenu(hubMenu,{hubMenu=false}) {
                            RecallMenuItem(
                                "Edit cards",
                                icon = Icons.Outlined.DragIndicator,
                                tone = MenuTone.Accent,
                                modifier = if (tourHighlightEdit) {
                                    Modifier
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f + tourPulseAlpha * 0.25f))
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = tourPulseAlpha), RoundedCornerShape(10.dp))
                                } else Modifier,
                                onClick = {
                                    hubMenu = false
                                    optionsKey = null
                                    arrangedPinned = pinnedDisplay
                                    arrangedOther = otherDisplay
                                    editCardMode = LibraryCardEditMode.Reorder
                                    rearranging = true
                                }
                            )
                            RecallMenuItem(
                                text = "Show descriptions",
                                onClick = {
                                    showLibraryDescriptions = !showLibraryDescriptions
                                    layoutPrefs.edit().putBoolean("library_hub_descriptions", showLibraryDescriptions).apply()
                                    hubMenu = false
                                },
                                icon = Icons.Outlined.Description,
                                selected = showLibraryDescriptions,
                            )
                            RecallMenuDivider()
                            RecallMenuItem("Archive",icon=Icons.Outlined.Inventory2,onClick={hubMenu=false;onOpen(com.recall.app.ui.navigation.Routes.ARCHIVE)})
                        }
                    }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            val editDragHandle: @Composable (String, Boolean) -> Unit = { key, asList ->
                val itemLabel = when {
                    key == com.recall.app.data.SharedVaultRepository.CARD_KEY -> com.recall.app.data.SharedVaultRepository.CARD_TITLE
                    else -> RecallCategory.entries.firstOrNull { categoryCardKey(it) == key }?.label
                        ?: customCards.orEmpty().firstOrNull { customCardKey(it.id) == key }?.name.orEmpty()
                }
                // Same footprint as the three-dot button it replaces, so the card doesn't re-wrap or change height.
                Box(
                    Modifier.size(if (asList) 40.dp else 32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(RecallSurfaceHigh)
                        .pointerInput(key) {
                            detectDragGestures(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragState.start(key)
                                },
                                onDragEnd = { dragState.end(hubScope) },
                                onDragCancel = { dragState.end(hubScope) },
                            ) { change, amount ->
                                change.consume()
                                // The lifted card is scaled up, so pointer deltas arrive slightly shrunk.
                                dragState.dragBy(Offset(amount.x, amount.y) * (1f + EDIT_LIFT_SCALE))
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.DragHandle, "Drag $itemLabel to rearrange", tint = RecallAccent, modifier = Modifier.size(if (asList) 24.dp else 20.dp))
                }
            }
            val hubCard:@Composable (String,Boolean,Modifier,Boolean)->Unit = { key,asList,mod,compactTile ->
                val cat=RecallCategory.entries.firstOrNull{categoryCardKey(it)==key}
                val card=customCards.orEmpty().firstOrNull{customCardKey(it.id)==key}
                val sharedVault = key == com.recall.app.data.SharedVaultRepository.CARD_KEY
                val artwork = when {
                    sharedVault -> painterResource(R.drawable.ic_recall_shared_vault_library)
                    cat != null -> cat.artworkRes()?.let { painterResource(it) }
                    card?.normalizedName == com.recall.app.data.CustomLibraryRepository.YOUR_CARDS_NAME.lowercase() -> painterResource(R.drawable.ic_recall_cards)
                    else -> null
                }
                val pin: () -> Unit = { pinCard(key) }
                val lock: () -> Unit = { lockCard(key) }
                val archive: () -> Unit = { archiveCard(key) }
                val longPress: (() -> Unit)? = if (rearranging) null else ({
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    optionsKey = key
                })
                val isCardTourHighlighted = tourHighlightCard && (key == pinnedDisplay.firstOrNull() || key == otherDisplay.firstOrNull())
                val cardMod = if (isCardTourHighlighted) mod.border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = tourPulseAlpha), RoundedCornerShape(16.dp)) else mod
                Box(Modifier.fillMaxWidth()) {
                    if (sharedVault) {
                        val subtitle = "Private share inbox".takeIf { showLibraryDescriptions }
                        val openSharedVault = { if (!rearranging) onOpen(Routes.library(com.recall.app.data.SharedVaultRepository.ROUTE_TAB)) }
                        if(asList) LibraryCardRow(com.recall.app.data.SharedVaultRepository.CARD_TITLE, Icons.Outlined.Share, RecallSharedVaultTint,
                            RecallSurface, RecallOutline, sharedVaultItems.size, openSharedVault,
                            cardMod, subtitle, key in pinnedKeys, key in lockedKeys, pin.takeUnless { rearranging }, lock.takeUnless { rearranging }, archive.takeUnless { rearranging }, artwork,
                            iconTint = RecallSharedVaultTint, subtitleStyle = MaterialTheme.typography.labelSmall, tintArtwork = false,
                            onLongClick = longPress,
                            trailingContent = if (rearranging && editCardMode == LibraryCardEditMode.Reorder) ({ editDragHandle(key, asList) }) else null)
                        else LibraryCardTile(com.recall.app.data.SharedVaultRepository.CARD_TITLE, Icons.Outlined.Share, RecallSharedVaultTint,
                            RecallSurface, RecallOutline, sharedVaultItems.size, openSharedVault,
                            cardMod, subtitle, key in pinnedKeys, key in lockedKeys, pin.takeUnless { rearranging }, lock.takeUnless { rearranging }, archive.takeUnless { rearranging }, compactTile, artwork,
                            iconTint = RecallSharedVaultTint, subtitleStyle = MaterialTheme.typography.labelSmall, tintArtwork = false,
                            onLongClick = longPress,
                            trailingContent = if (rearranging && editCardMode == LibraryCardEditMode.Reorder) ({ editDragHandle(key, asList) }) else null)
                    } else if(cat != null) {
                        val count = when (cat) {
                            RecallCategory.Passwords -> passwordEntries.size
                            RecallCategory.Reminders -> reminderItems.size
                            RecallCategory.TemporaryClick -> temporaryItems?.count { it.item.trashClick }
                            else -> all?.count { it.category() == cat }
                        }
                        val subtitle = categorySubtitle(cat).takeIf { showLibraryDescriptions }
                        if(asList) LibraryCardRow(cat.label,cat.icon(),cat.tint,cat.surface,cat.border,count,{if(!rearranging) selectCategory(cat)},cardMod,subtitle,key in pinnedKeys,key in lockedKeys,pin.takeUnless { rearranging },lock.takeUnless { rearranging },archive.takeUnless { rearranging },artwork,
                            iconTint = cat.tint,
                            outlineTint = if (cat == RecallCategory.TemporaryClick) cat.tint else RecallAccent,
                            onLongClick = longPress,
                            trailingContent = if (rearranging && editCardMode == LibraryCardEditMode.Reorder) ({ editDragHandle(key, asList) }) else null)
                        else CategoryTile(cat,count,{if(!rearranging) selectCategory(cat)},cardMod,subtitle,key in pinnedKeys,key in lockedKeys,
                            pin.takeUnless { rearranging },lock.takeUnless { rearranging },archive.takeUnless { rearranging },compactTile,
                            onLongClick = longPress,
                            trailingContent = if (rearranging && editCardMode == LibraryCardEditMode.Reorder) ({ editDragHandle(key, asList) }) else null)
                    } else if(card != null) {
                        val isYourCards = card.normalizedName == com.recall.app.data.CustomLibraryRepository.YOUR_CARDS_NAME.lowercase()
                        val desc = if (isYourCards) com.recall.app.data.CustomLibraryRepository.YOUR_CARDS_DESCRIPTION else card.description ?: "Your own collection"
                        val subtitle = desc.takeIf { showLibraryDescriptions }
                        val cardAccent = if (isYourCards) RecallArtworkAccent else customCardAccent(card.accentId).ink
                        if(asList) LibraryCardRow(card.name,customCardIcon(card.iconId),cardAccent,RecallSurface,RecallOutline,null,{if(!rearranging) onOpen(Routes.customLibrary(card.id))},cardMod,subtitle,key in pinnedKeys,key in lockedKeys,pin.takeUnless { rearranging },lock.takeUnless { rearranging },archive.takeUnless { rearranging },artwork,
                            onLongClick = longPress,
                            trailingContent = if (rearranging && editCardMode == LibraryCardEditMode.Reorder) ({ editDragHandle(key, asList) }) else null)
                        else LibraryCardTile(card.name,customCardIcon(card.iconId),cardAccent,RecallSurface,RecallOutline,null,{if(!rearranging) onOpen(Routes.customLibrary(card.id))},cardMod,subtitle,key in pinnedKeys,key in lockedKeys,pin.takeUnless { rearranging },lock.takeUnless { rearranging },archive.takeUnless { rearranging },compactTile,artwork,
                            onLongClick = longPress,
                            trailingContent = if (rearranging && editCardMode == LibraryCardEditMode.Reorder) ({ editDragHandle(key, asList) }) else null)
                    }

                    if (isCardTourHighlighted) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                                .zIndex(3f),
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary,
                            border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.5f)),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.TouchApp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Hold",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
            val sectionHeading:@Composable (String)->Unit = { title ->
                Text(title,style=MaterialTheme.typography.titleSmall,color=RecallTextPrimary,modifier=Modifier.padding(top=4.dp))
            }
            val density = androidx.compose.ui.platform.LocalDensity.current
            val autoScrollEdgePx = with(density) { 72.dp.toPx() }
            val autoScrollMaxPx = with(density) { 10.dp.toPx() }
            // Scroll the grid while a card is held near the top or bottom edge, so it can be dragged anywhere.
            LaunchedEffect(dragState.key) {
                if (dragState.key == null) return@LaunchedEffect
                while (isActive) {
                    val step = dragState.autoScrollDelta(autoScrollEdgePx, autoScrollMaxPx)
                    if (step != 0f) {
                        hubGrid.scrollBy(step)
                        dragState.trySwap()
                    }
                    withFrameNanos { }
                }
            }
            val shownPinned = if (rearranging || committing) arrangedPinned else pinnedDisplay
            val shownOther = if (rearranging || committing) arrangedOther else otherDisplay
            LaunchedEffect(committing, pinnedDisplay, otherDisplay) {
                if (!committing) return@LaunchedEffect
                if (pinnedDisplay == arrangedPinned && otherDisplay == arrangedOther) committing = false
                else { delay(700); committing = false }
            }
            val editableCard: @Composable LazyGridItemScope.(String) -> Unit = { key ->
                val expanded = key in expandedCardKeys
                val dragging = dragState.key == key
                val settling = dragState.settlingKey == key
                val lift by animateFloatAsState(
                    targetValue = if (dragging) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
                    label = "edit-card-lift",
                )
                Box(
                    Modifier.fillMaxWidth()
                        // The moving card is placed by the drag itself; every other card glides to its new slot.
                        .then(if (dragging || settling) Modifier.zIndex(1f) else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                        .graphicsLayer {
                            val moved = dragState.translation(key)
                            translationX = moved?.x ?: 0f
                            translationY = moved?.y ?: 0f
                            val s = 1f + EDIT_LIFT_SCALE * lift
                            scaleX = s
                            scaleY = s
                            shadowElevation = 18.dp.toPx() * lift
                            shape = RoundedCornerShape(22.dp)
                            clip = false
                        }
                        .animateContentSize(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)),
                ) {
                    hubCard(key, expanded, Modifier.fillMaxWidth(), !expanded)
                    resizeHandles(key)
                }
            }
            // Read the wide-card set out here, not inside the span lambdas: the grid caches spans, so the lambdas must be
            // recreated (new captured value) whenever a card is resized, or the cached layout goes stale and crashes.
            val wideKeys = expandedCardKeys
            // Pinned and Library cards live in one two-column grid: half-width cards take one cell, wide cards a whole row.
            // Every card has its own stable key, so reordering and resizing animate instead of rebuilding rows.
            Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = hubGrid,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                userScrollEnabled = dragState.key == null,
            ) {
                item(key = "hub-header", span = { GridItemSpan(maxLineSpan) }) {
                    AnimatedContent(
                        targetState = rearranging,
                        modifier = Modifier.fillMaxWidth(),
                        transitionSpec = {
                            (fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) togetherWith
                                fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium))) using SizeTransform(clip = false)
                        },
                        label = "hub-header",
                    ) { editing -> hubHeader(editing) }
                }
                if (shownPinned.isNotEmpty()) item(key = "pinned-heading", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.animateItem()) { sectionHeading("Pinned") }
                }
                gridItems(
                    shownPinned,
                    key = { it },
                    span = { GridItemSpan(if (it in wideKeys) maxLineSpan else 1) },
                ) { key -> editableCard(key) }
                if (shownOther.isNotEmpty() && (shownPinned.isNotEmpty() || rearranging || committing)) {
                    item(key = "library-heading", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.animateItem()) { sectionHeading("Library") }
                    }
                }
                gridItems(
                    shownOther,
                    key = { it },
                    span = { GridItemSpan(if (it in wideKeys) maxLineSpan else 1) },
                ) { key -> editableCard(key) }
                item(key = "library-bottom-actions", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().animateItem(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onOpen(com.recall.app.ui.navigation.Routes.BIN) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Image(painterResource(R.drawable.ic_recall_bin), null, Modifier.size(22.dp).alpha(0.84f), contentScale = ContentScale.Fit)
                            Spacer(Modifier.width(8.dp))
                            Text("Bin", color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
            }
            optionsKey?.let { lastOptionsKey = it }
            AnimatedVisibility(
                visible = optionsKey != null && !rearranging,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it } +
                    fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
                exit = slideOutVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it } +
                    fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
            ) {
                val barKey = lastOptionsKey
                val barPinned = barKey in pinnedKeys
                val barLocked = barKey in lockedKeys
                val isTourStep4 = tourStep == com.recall.app.ui.components.TourSteps.HOLD_CARD
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shadowElevation = 8.dp,
                ) {
                    Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                cardLabel(barKey),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { optionsKey = null }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.Close, "Close card options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            }
                        }
                        if (isTourStep4) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Pin: keep up to ${com.recall.app.data.LibraryCardStateRepository.MAX_PINNED} cards on your Home page.\nLock: protect a card with your fingerprint or PIN.\nArchive: tuck a card away without deleting it.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Row(Modifier.padding(end = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple(if (barPinned) "Unpin" else "Pin", Icons.Outlined.PushPin) { pinCard(barKey) },
                                Triple(if (barLocked) "Remove lock" else "Lock", if (barLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock) { lockCard(barKey) },
                                Triple("Archive", Icons.Outlined.Inventory2) { archiveCard(barKey) },
                            ).forEach { (label, icon, action) ->
                                Surface(
                                    onClick = {
                                        optionsKey = null
                                        action()
                                        if (isTourStep4) tourOnCardOptionsGotIt()
                                    },
                                    modifier = Modifier.weight(1f).height(52.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = RecallSurfaceHigh,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Icon(icon, null, tint = RecallAccent, modifier = Modifier.size(19.dp))
                                        Text(label, style = MaterialTheme.typography.labelSmall, color = RecallTextPrimary, maxLines = 1)
                                    }
                                }
                            }
                        }
                        if (isTourStep4) {
                            Button(
                                onClick = {
                                    optionsKey = null
                                    tourOnCardOptionsGotIt()
                                },
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text("Got it", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
            }

        }
    }
}

private fun categorySubtitle(category: RecallCategory): String = when (category) {
    RecallCategory.Reminders -> "Things you don't want to forget"
    RecallCategory.Passwords -> "Your protected logins"
    RecallCategory.Receipts -> "Keep receipts easy to find"
    RecallCategory.Warranties -> "Coverage and proof of purchase"
    RecallCategory.Subscriptions -> "Services and renewals"
    RecallCategory.Files -> "Keep important files close"
    RecallCategory.Screenshots -> "Snap a photo, copy the text"
    RecallCategory.TemporaryClick -> "Keep a photo for now"
}

@Preview(showBackground = true, backgroundColor = 0xFF07080C, widthDp = 360)
@Composable
private fun LibraryPreview() = RecallTheme {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Library", subtitle = "Everything you've kept, in one place.")
        CategoryTile(RecallCategory.Receipts, null, {}, Modifier.fillMaxWidth(), subtitle = "Keep receipts easy to find")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryTile(RecallCategory.Passwords, null, {}, Modifier.weight(1f))
            CategoryTile(RecallCategory.Files, null, {}, Modifier.weight(1f))
        }
    }
}
