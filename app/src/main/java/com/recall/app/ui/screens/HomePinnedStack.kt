package com.recall.app.ui.screens

import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.LibraryCardStateRepository
import com.recall.app.data.SharedVaultRepository
import com.recall.app.reminders.ParsedReminder
import com.recall.app.reminders.ReminderParser
import com.recall.app.ui.navigation.LocalRootPageActive
import com.recall.app.ui.navigation.excludeFromPageSwipe
import com.recall.app.ui.theme.ExpressiveCardColors
import com.recall.app.ui.theme.LocalRecallDarkTheme
import com.recall.app.ui.theme.RecallCardCapturesBg
import com.recall.app.ui.theme.RecallCardCapturesBgBottom
import com.recall.app.ui.theme.RecallCardCapturesColor
import com.recall.app.ui.theme.RecallCardCommitmentsBg
import com.recall.app.ui.theme.RecallCardCommitmentsBgBottom
import com.recall.app.ui.theme.RecallCardCommitmentsColor
import com.recall.app.ui.theme.RecallCardDocumentsBg
import com.recall.app.ui.theme.RecallCardDocumentsBgBottom
import com.recall.app.ui.theme.RecallCardDocumentsColor
import com.recall.app.ui.theme.RecallCardReceiptsBg
import com.recall.app.ui.theme.RecallCardReceiptsBgBottom
import com.recall.app.ui.theme.RecallCardReceiptsColor
import com.recall.app.ui.theme.RecallCardSecurityBg
import com.recall.app.ui.theme.RecallCardSecurityBgBottom
import com.recall.app.ui.theme.RecallCardSecurityColor
import com.recall.app.ui.theme.RecallCardSocialsBg
import com.recall.app.ui.theme.RecallCardSocialsBgBottom
import com.recall.app.ui.theme.RecallCardSocialsColor
import com.recall.app.ui.theme.RecallCardStickyNotesBg
import com.recall.app.ui.theme.RecallCardStickyNotesBgBottom
import com.recall.app.ui.theme.RecallCardStickyNotesColor
import com.recall.app.ui.theme.RecallCardYourCardsBg
import com.recall.app.ui.theme.RecallCardYourCardsBgBottom
import com.recall.app.ui.theme.RecallCardYourCardsColor
import com.recall.app.ui.theme.RecallMotion
import com.recall.app.ui.theme.RecallNavBlueSurfaceBottom
import com.recall.app.ui.theme.RecallNavBlueSurfaceTop
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.expressiveCardColorsFor
import com.recall.app.ui.theme.recallWarningColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin

/** How the bottom quick-add pill adapts to the active stacked card type. */
enum class PinnedQuickAddMode {
    ActionOpenDirect,
    InlineCustomText,
    InlineReminder,
    ActionScanReceipt,
    ActionAddWarranty,
    ActionSnapPhoto,
    ActionTemporaryClick,
    ActionDropFileOrSnippet,
    ActionAddStructured,
}

data class PinnedQuickAddSpec(
    val mode: PinnedQuickAddMode,
    val placeholder: String,
    val supportsInlineText: Boolean,
    val supportsAttachment: Boolean,
    val actionRouteKey: String? = null,
)

data class PinnedCardPreview(
    val title: String,
    val meta: String? = null,
    val itemId: Long? = null,
)

data class PinnedStackCardData(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val itemCount: Int,
    val countLabel: String,
    val locked: Boolean,
    val pinned: Boolean = false,
    val progress: Float? = null,
    val artworkRes: Int? = null,
    val isYourCards: Boolean = false,
    val customCardId: Long? = null,
    val previews: List<PinnedCardPreview> = emptyList(),
    val backgroundColor: Color = homeCardBackgroundColor(key, isYourCards),
    val onOpen: () -> Unit,
)

/** Maps every Home stacked card to its fallback accent color identity. */
fun homeCardAccentColor(
    cardKey: String,
    fallbackTint: Color,
    isYourCards: Boolean = false,
): Color = when {
    cardKey == LibraryCardStateRepository.DOCUMENTS_KEY ||
        cardKey == LibraryCardStateRepository.VAULT_KEY ||
        cardKey == "category-Files" ||
        cardKey == SharedVaultRepository.CARD_KEY -> RecallCardDocumentsColor
    cardKey == "category-Receipts" -> RecallCardReceiptsColor
    cardKey == LibraryCardStateRepository.YOUR_CARDS_KEY || isYourCards -> RecallCardYourCardsColor
    cardKey == LibraryCardStateRepository.PASSWORDS_KEY ||
        cardKey == LibraryCardStateRepository.SECURITY_KEY ||
        cardKey == "category-Passwords" -> RecallCardSecurityColor
    cardKey == LibraryCardStateRepository.STICKY_NOTES_KEY ||
        cardKey == "category-SaveSomething" -> RecallCardStickyNotesColor
    cardKey == LibraryCardStateRepository.CAPTURES_KEY ||
        cardKey == "category-Screenshots" ||
        cardKey == "category-TemporaryClick" -> RecallCardCapturesColor
    cardKey == LibraryCardStateRepository.COMMITMENTS_KEY ||
        cardKey == "category-Subscriptions" ||
        cardKey == "category-Warranties" -> RecallCardCommitmentsColor
    cardKey == LibraryCardStateRepository.SOCIALS_KEY -> RecallCardSocialsColor
    else -> fallbackTint
}

/** Maps every Home stacked card to its fallback surface color. */
fun homeCardBackgroundColor(
    cardKey: String,
    isYourCards: Boolean = false,
): Color = when {
    cardKey == LibraryCardStateRepository.DOCUMENTS_KEY ||
        cardKey == LibraryCardStateRepository.VAULT_KEY ||
        cardKey == "category-Files" ||
        cardKey == SharedVaultRepository.CARD_KEY -> RecallCardDocumentsBg
    cardKey == "category-Receipts" -> RecallCardReceiptsBg
    cardKey == LibraryCardStateRepository.YOUR_CARDS_KEY || isYourCards -> RecallCardYourCardsBg
    cardKey == LibraryCardStateRepository.PASSWORDS_KEY ||
        cardKey == LibraryCardStateRepository.SECURITY_KEY ||
        cardKey == "category-Passwords" -> RecallCardSecurityBg
    cardKey == LibraryCardStateRepository.STICKY_NOTES_KEY ||
        cardKey == "category-SaveSomething" -> RecallCardStickyNotesBg
    cardKey == LibraryCardStateRepository.CAPTURES_KEY ||
        cardKey == "category-Screenshots" ||
        cardKey == "category-TemporaryClick" -> RecallCardCapturesBg
    cardKey == LibraryCardStateRepository.COMMITMENTS_KEY ||
        cardKey == "category-Subscriptions" ||
        cardKey == "category-Warranties" -> RecallCardCommitmentsBg
    cardKey == LibraryCardStateRepository.SOCIALS_KEY -> RecallCardSocialsBg
    else -> RecallSurface
}

/** Top-to-bottom fallback tonal surface pair for non-composable callers and tests. */
fun homeCardGradientColors(
    cardKey: String,
    fallbackTop: Color,
    isYourCards: Boolean = false,
): Pair<Color, Color> = when {
    cardKey == LibraryCardStateRepository.DOCUMENTS_KEY ||
        cardKey == LibraryCardStateRepository.VAULT_KEY ||
        cardKey == "category-Files" ||
        cardKey == SharedVaultRepository.CARD_KEY -> RecallCardDocumentsBg to RecallCardDocumentsBgBottom
    cardKey == "category-Receipts" -> RecallCardReceiptsBg to RecallCardReceiptsBgBottom
    cardKey == LibraryCardStateRepository.YOUR_CARDS_KEY || isYourCards ->
        RecallCardYourCardsBg to RecallCardYourCardsBgBottom
    cardKey == LibraryCardStateRepository.PASSWORDS_KEY ||
        cardKey == LibraryCardStateRepository.SECURITY_KEY ||
        cardKey == "category-Passwords" -> RecallCardSecurityBg to RecallCardSecurityBgBottom
    cardKey == LibraryCardStateRepository.STICKY_NOTES_KEY ||
        cardKey == "category-SaveSomething" -> RecallCardStickyNotesBg to RecallCardStickyNotesBgBottom
    cardKey == LibraryCardStateRepository.CAPTURES_KEY ||
        cardKey == "category-Screenshots" ||
        cardKey == "category-TemporaryClick" -> RecallCardCapturesBg to RecallCardCapturesBgBottom
    cardKey == LibraryCardStateRepository.COMMITMENTS_KEY ||
        cardKey == "category-Subscriptions" ||
        cardKey == "category-Warranties" -> RecallCardCommitmentsBg to RecallCardCommitmentsBgBottom
    cardKey == LibraryCardStateRepository.SOCIALS_KEY -> RecallCardSocialsBg to RecallCardSocialsBgBottom
    else -> RecallNavBlueSurfaceTop to RecallNavBlueSurfaceBottom
}

/** Filters stack cards using [hiddenKeys], always retaining at least one card so Home never goes empty. */
fun <T> filterVisibleStackCards(
    allCards: List<T>,
    hiddenKeys: Set<String>,
    keyOf: (T) -> String,
): List<T> {
    if (allCards.isEmpty() || hiddenKeys.isEmpty()) return allCards
    val visible = allCards.filterNot { keyOf(it) in hiddenKeys }
    return visible.ifEmpty { listOf(allCards.first()) }
}

/** Pure threshold helper for opening the pull-down card switcher. */
fun shouldOpenCardSwitcher(pullDistancePx: Float, thresholdPx: Float): Boolean =
    thresholdPx > 0f && pullDistancePx >= thresholdPx

/** Pure mapping from card identity to its safe bottom quick-add behavior. */
fun quickAddSpecFor(
    cardKey: String,
    label: String,
    isYourCards: Boolean = false,
): PinnedQuickAddSpec = when {
    cardKey == "category-SaveSomething" || cardKey == LibraryCardStateRepository.STICKY_NOTES_KEY -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionOpenDirect,
        placeholder = "Write Note",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "write-note",
    )
    cardKey == LibraryCardStateRepository.SOCIALS_KEY -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionOpenDirect,
        placeholder = "Open Your Socials",
        supportsInlineText = false,
        supportsAttachment = false,
    )
    cardKey == "category-Reminders" -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.InlineReminder,
        placeholder = "e.g. Pay rent tomorrow 9am",
        supportsInlineText = true,
        supportsAttachment = false,
    )
    cardKey == LibraryCardStateRepository.CAPTURES_KEY || cardKey == "category-TemporaryClick" -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionTemporaryClick,
        placeholder = "Quick Capture",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "capture-temp",
    )
    cardKey == "category-Receipts" -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionScanReceipt,
        placeholder = "Write Receipt",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "write-receipt",
    )
    cardKey == "category-Warranties" -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionAddWarranty,
        placeholder = "Add Warranty",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "add-warranty",
    )
    cardKey == "category-Screenshots" -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionSnapPhoto,
        placeholder = "Snap Photo",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "snap",
    )
    cardKey == LibraryCardStateRepository.DOCUMENTS_KEY ||
        cardKey == LibraryCardStateRepository.VAULT_KEY ||
        cardKey == "category-Files" ||
        cardKey == SharedVaultRepository.CARD_KEY -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionDropFileOrSnippet,
        placeholder = "Upload Document",
        supportsInlineText = false,
        supportsAttachment = true,
        actionRouteKey = "import",
    )
    cardKey == LibraryCardStateRepository.YOUR_CARDS_KEY || isYourCards -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionAddStructured,
        placeholder = "Add Card",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "add-card",
    )
    cardKey == LibraryCardStateRepository.PASSWORDS_KEY ||
        cardKey == LibraryCardStateRepository.SECURITY_KEY ||
        cardKey == "category-Passwords" -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionAddStructured,
        placeholder = "Add Login",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "add-pass",
    )
    cardKey == LibraryCardStateRepository.COMMITMENTS_KEY -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionAddStructured,
        placeholder = "Add Commitment",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "add",
    )
    cardKey == "category-Subscriptions" -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionAddStructured,
        placeholder = "Add Subscription",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "add-subscription",
    )
    cardKey.startsWith("category-custom-") -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.InlineCustomText,
        placeholder = "Quick add to $label…",
        supportsInlineText = true,
        supportsAttachment = true,
    )
    else -> PinnedQuickAddSpec(
        mode = PinnedQuickAddMode.ActionAddStructured,
        placeholder = "Add $label",
        supportsInlineText = false,
        supportsAttachment = false,
        actionRouteKey = "add",
    )
}

/** Circular card index step (positive = next, negative = previous). */
fun cycleStackIndex(current: Int, delta: Int, count: Int): Int {
    if (count <= 0) return 0
    return (current + delta).mod(count)
}

/** Orders cards according to [pinnedOrder] with no cap on card count. */
fun <T> orderPinnedItems(
    items: List<T>,
    pinnedOrder: List<String>,
    keyOf: (T) -> String,
    maxPinned: Int = Int.MAX_VALUE,
): List<T> {
    if (items.isEmpty() || maxPinned <= 0) return emptyList()
    val byKey = items.associateBy(keyOf)
    val ordered = buildList {
        pinnedOrder.forEach { key -> byKey[key]?.let(::add) }
        val added = map(keyOf).toSet()
        items.forEach { item -> if (keyOf(item) !in added) add(item) }
    }
    return if (maxPinned == Int.MAX_VALUE) ordered else ordered.take(maxPinned)
}

/** Places pinned cards first (in [pinnedOrder]) followed by all remaining cards with zero limit. */
fun <T> orderStackCards(
    items: List<T>,
    pinnedKeys: Set<String>,
    pinnedOrder: List<String>,
    keyOf: (T) -> String,
): List<T> {
    if (items.isEmpty()) return emptyList()
    val pinnedItems = items.filter { keyOf(it) in pinnedKeys }
    val unpinnedItems = items.filterNot { keyOf(it) in pinnedKeys }
    val orderedPinned = orderPinnedItems(pinnedItems, pinnedOrder, keyOf, maxPinned = Int.MAX_VALUE)
    return orderedPinned + unpinnedItems
}

/** Masks preview lines for locked collections so protected content never leaks on Home. */
fun visiblePreviewsForCard(
    locked: Boolean,
    previews: List<PinnedCardPreview>,
    limit: Int = 3,
): List<PinnedCardPreview> = if (locked) emptyList() else previews.take(limit.coerceAtLeast(0))

/** Human-readable preview of a parsed natural-language reminder while typing inline. */
fun formatQuickReminderPreview(parsed: ParsedReminder): String? {
    parsed.problem?.let { return it }
    val date = parsed.date ?: return null
    val time = parsed.time ?: return null
    val dateStr = date.format(DateTimeFormatter.ofPattern("EEE, d MMM"))
    val timeStr = time.format(DateTimeFormatter.ofPattern("h:mm a"))
    val repeat = parsed.repeat?.let { " · ${it.label}" }.orEmpty()
    return "$dateStr at $timeStr$repeat"
}

/** Pure visual pose of a single card at [depth] (0 = front) for pull progress [progress] in 0..1. */
data class StackCardPose(
    val translationYPx: Float,
    val scale: Float,
    val brightness: Float,
    val alpha: Float,
)

/**
 * Computes each card's graphicsLayer transform from one continuous pull progress [progress] (0..1).
 * - Collapsed (p = 0): front card at peekLayers * 20dp; depths 1 & 2 peek 20dp each above it at
 *   95.5% / 91% width and 88% / 76% brightness; depths >= 3 are hidden.
 * - Expanded (p = 1): front card at (N - 1) * 70dp; depth d at (N - 1 - d) * 70dp, full scale & brightness,
 *   with the last card at y = 0.
 */
fun computeStackCardPose(
    depth: Int,
    totalCards: Int,
    progress: Float,
    peekStepPx: Float,
    fanStepPx: Float,
    fanScrollPx: Float = 0f,
    collapsedBaseOffsetPx: Float = 0f,
): StackCardPose {
    val p = progress.coerceIn(0f, 1f)
    val n = totalCards.coerceAtLeast(1)
    val peekLayers = minOf(n - 1, 2)
    val collapsedY = collapsedBaseOffsetPx + when (depth) {
        0 -> peekLayers * peekStepPx
        1 -> (peekLayers - 1).coerceAtLeast(0) * peekStepPx
        else -> 0f
    }
    val expandedY = (n - 1 - depth).coerceAtLeast(0) * fanStepPx - fanScrollPx
    val y = collapsedY + (expandedY - collapsedY) * p

    val collapsedScale = when (depth) {
        0 -> 1f
        1 -> 0.955f
        2 -> 0.91f
        else -> 0.87f
    }
    val scale = collapsedScale + (1f - collapsedScale) * p

    val collapsedBrightness = when (depth) {
        0 -> 1f
        1 -> 0.88f
        2 -> 0.76f
        else -> 0.68f
    }
    val brightness = collapsedBrightness + (1f - collapsedBrightness) * p

    val alpha = if (depth <= 2) 1f else (p / 0.22f).coerceIn(0f, 1f)

    return StackCardPose(
        translationYPx = y,
        scale = scale,
        brightness = brightness,
        alpha = alpha,
    )
}

/** Snap target on release: open when progress > 0.5, closed otherwise. */
fun snapTargetForPullProgress(progress: Float): Float = if (progress > 0.5f) 1f else 0f

/** Hint line copy shown above the Home stacked cards. */
fun stackHintText(expanded: Boolean, cardCount: Int): String =
    if (expanded) "\u2191 Tap a card to pick \u00B7 $cardCount cards"
    else "Pull down to switch \u00B7 $cardCount cards"

private val StackCardShape = RoundedCornerShape(28.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomePinnedStack(
    cards: List<PinnedStackCardData>,
    onSubmitInlineText: (card: PinnedStackCardData, text: String, attachment: Uri?, onDone: (Boolean) -> Unit) -> Unit,
    onTriggerQuickAction: (card: PinnedStackCardData, action: String) -> Unit,
    onPickFileForCard: (card: PinnedStackCardData) -> Unit,
    onPickAttachmentForInline: (card: PinnedStackCardData, onPicked: (Uri, String?) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    onExpandedChange: (Boolean) -> Unit = {},
    onCardLongPress: (PinnedStackCardData) -> Unit = {},
    onPreviewClick: (PinnedStackCardData, PinnedCardPreview) -> Unit = { card, _ -> card.onOpen() },
) {
    if (cards.isEmpty()) return

    var activeCardKey by rememberSaveable { mutableStateOf(cards.first().key) }
    val resolvedIndex = cards.indexOfFirst { it.key == activeCardKey }.let { if (it >= 0) it else 0 }
    if (activeCardKey != cards[resolvedIndex].key) {
        activeCardKey = cards[resolvedIndex].key
    }

    val n = cards.size
    val deckOrder = remember(cards, resolvedIndex) {
        List(n) { depth -> cards[cycleStackIndex(resolvedIndex, depth, n)] }
    }
    val activeCard = deckOrder.first()
    val activeSpec = remember(activeCard.key, activeCard.label, activeCard.isYourCards) {
        quickAddSpecFor(activeCard.key, activeCard.label, activeCard.isYourCards)
    }

    var inlineExpanded by rememberSaveable { mutableStateOf(false) }
    var draftText by rememberSaveable { mutableStateOf("") }
    var stagedAttachmentUri by remember { mutableStateOf<Uri?>(null) }
    var stagedAttachmentName by remember { mutableStateOf<String?>(null) }
    var savingInline by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    // Single progress value p (0 = collapsed, 1 = expanded) driving the entire pull-down fan.
    val expandProgress = remember { Animatable(0f) }
    val fanScrollPx = remember { Animatable(0f) }
    val offsetX = remember { Animatable(0f) }
    val openScale = remember { Animatable(1f) }
    var openingCard by remember { mutableStateOf(false) }

    val p = expandProgress.value
    val isExpanded = p > 0.5f

    LaunchedEffect(isExpanded) {
        onExpandedChange(isExpanded)
    }

    fun collapseInline() {
        inlineExpanded = false
        draftText = ""
        stagedAttachmentUri = null
        stagedAttachmentName = null
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun animateExpandTo(target: Float) {
        val clamped = target.coerceIn(0f, 1f)
        if (clamped > 0.5f && inlineExpanded) collapseInline()
        scope.launch {
            if (clamped < 0.5f) {
                if (reduceMotion) {
                    fanScrollPx.snapTo(0f)
                } else {
                    launch {
                        fanScrollPx.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        )
                    }
                }
            }
            if (reduceMotion) {
                expandProgress.snapTo(clamped)
            } else {
                expandProgress.animateTo(
                    targetValue = clamped,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
        }
    }

    LaunchedEffect(activeCard.key) {
        if (inlineExpanded) collapseInline()
    }

    BackHandler(enabled = LocalRootPageActive.current && (inlineExpanded || isExpanded)) {
        if (inlineExpanded) collapseInline() else animateExpandTo(0f)
    }

    LaunchedEffect(inlineExpanded) {
        if (inlineExpanded) {
            delay(80)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
            delay(180)
            runCatching { bringIntoViewRequester.bringIntoView() }
        }
    }

    val density = LocalDensity.current
    val horizontalThresholdPx = with(density) { 82.dp.toPx() }
    val peekStepDp = 20.dp
    val fanStepDp = 70.dp
    val peekStepPx = with(density) { peekStepDp.toPx() }
    val fanStepPx = with(density) { fanStepDp.toPx() }
    val minDragDistancePx = with(density) { 140.dp.toPx() }
    val maxDragDistancePx = with(density) { 360.dp.toPx() }
    val screenPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .excludeFromPageSwipe(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Hint line above the stacked cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .clickable { animateExpandTo(if (isExpanded) 0f else 1f) }
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (!isExpanded) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Switch cards",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            rotationZ = 180f * p
                            alpha = (1f - p * 1.6f).coerceIn(0f, 1f)
                        },
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = stackHintText(expanded = isExpanded, cardCount = n),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isExpanded) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        // Clipped stack area so the front card runs cleanly off the bottom edge when expanded
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds(),
        ) {
            val peekLayers = minOf(n - 1, 2)
            val fullCardHeight = (maxHeight - peekStepDp * peekLayers).coerceAtLeast(240.dp)
            // +10% taller Home stack card (0.80f -> 0.88f) clamped cleanly to available stack height.
            val cardHeight = (fullCardHeight * 0.88f).coerceAtLeast(264.dp).coerceAtMost(fullCardHeight)
            val collapsedDownShiftPx = with(density) { ((fullCardHeight - cardHeight) * 0.50f).coerceAtLeast(0.dp).toPx() }
            val stackHeightPx = with(density) { maxHeight.toPx() }
            val minHeaderVisiblePx = with(density) { 88.dp.toPx() }
            val maxFanScrollPx = (((n - 1) * fanStepPx + minHeaderVisiblePx) - stackHeightPx).coerceAtLeast(0f)
            val frontTravelPx = ((n - 1) * fanStepPx - peekLayers * peekStepPx).coerceAtLeast(1f)
            val dragDistancePx = frontTravelPx.coerceIn(minDragDistancePx, maxDragDistancePx)

            val dragModifier = if (!inlineExpanded) {
                Modifier.pointerInput(n, resolvedIndex, maxFanScrollPx, dragDistancePx, reduceMotion) {
                    var axisLock = 0 // 0 = undecided, 1 = horizontal swipe, 2 = vertical pull/fan
                    var scrollingFan = false
                    var dragP = 0f
                    var dragScroll = 0f
                    var dragX = 0f
                    detectDragGestures(
                        onDragStart = {
                            axisLock = 0
                            scrollingFan = false
                            dragP = expandProgress.value
                            dragScroll = fanScrollPx.value
                            dragX = offsetX.value
                        },
                        onDragEnd = {
                            val finalAxis = axisLock
                            val wasScrollingFan = scrollingFan
                            val finalP = dragP
                            val finalX = dragX
                            axisLock = 0
                            scrollingFan = false
                            scope.launch {
                                when (finalAxis) {
                                    2 -> {
                                        if (!wasScrollingFan) {
                                            animateExpandTo(snapTargetForPullProgress(finalP))
                                        }
                                    }
                                    1 -> if (n > 1) {
                                        if (abs(finalX) > horizontalThresholdPx) {
                                            val dir = sign(finalX)
                                            if (reduceMotion) {
                                                val step = if (dir < 0f) 1 else -1
                                                activeCardKey = cards[cycleStackIndex(resolvedIndex, step, n)].key
                                                offsetX.snapTo(0f)
                                            } else {
                                                offsetX.animateTo(
                                                    targetValue = dir * screenPx * 1.05f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                                        stiffness = Spring.StiffnessMedium,
                                                    ),
                                                )
                                                val step = if (dir < 0f) 1 else -1
                                                activeCardKey = cards[cycleStackIndex(resolvedIndex, step, n)].key
                                                offsetX.snapTo(0f)
                                            }
                                        } else {
                                            if (reduceMotion) offsetX.snapTo(0f)
                                            else offsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium,
                                                ),
                                            )
                                        }
                                    }
                                    else -> {
                                        if (offsetX.value != 0f) {
                                            if (reduceMotion) offsetX.snapTo(0f) else offsetX.animateTo(0f, spring())
                                        }
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            val finalP = dragP
                            axisLock = 0
                            scrollingFan = false
                            scope.launch {
                                if (reduceMotion) offsetX.snapTo(0f) else offsetX.animateTo(0f, spring())
                                animateExpandTo(snapTargetForPullProgress(finalP))
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (axisLock == 0) {
                                val ax = abs(dragAmount.x)
                                val ay = abs(dragAmount.y)
                                if (ax > 4f || ay > 4f) {
                                    val canHoriz = n > 1 && dragP < 0.05f && ax > ay
                                    val canVert = ay >= ax && (dragAmount.y > 0f || dragP > 0f || dragScroll > 0f)
                                    axisLock = when {
                                        canVert -> 2
                                        canHoriz -> 1
                                        else -> 0
                                    }
                                }
                            }
                            when (axisLock) {
                                2 -> {
                                    change.consume()
                                    val atFullyExpanded = dragP >= 0.999f
                                    val shouldScrollFan = atFullyExpanded && maxFanScrollPx > 0f && (
                                        (dragAmount.y < 0f && dragScroll < maxFanScrollPx) ||
                                            (dragAmount.y > 0f && dragScroll > 0f)
                                        )
                                    if (shouldScrollFan || (scrollingFan && atFullyExpanded && dragScroll > 0f)) {
                                        scrollingFan = true
                                        dragScroll = (dragScroll - dragAmount.y).coerceIn(0f, maxFanScrollPx)
                                        val targetScroll = dragScroll
                                        scope.launch { fanScrollPx.snapTo(targetScroll) }
                                    } else {
                                        scrollingFan = false
                                        dragP = (dragP + dragAmount.y / dragDistancePx).coerceIn(0f, 1f)
                                        val targetP = dragP
                                        scope.launch { expandProgress.snapTo(targetP) }
                                    }
                                }
                                1 -> {
                                    change.consume()
                                    dragX += dragAmount.x
                                    val targetX = dragX
                                    scope.launch { offsetX.snapTo(targetX) }
                                }
                            }
                        },
                    )
                }
            } else Modifier

            val exit = (abs(offsetX.value) / screenPx).coerceIn(0f, 1f)
            val frontCollapsedPose = computeStackCardPose(
                depth = 0,
                totalCards = n,
                progress = p,
                peekStepPx = peekStepPx,
                fanStepPx = fanStepPx,
                fanScrollPx = fanScrollPx.value,
                collapsedBaseOffsetPx = collapsedDownShiftPx,
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(dragModifier),
            ) {
                // Draw strictly back-to-front (depth N-1 down to 0) so Z-order never changes:
                // front card (depth 0) always stays on top, depth 1 directly under it, and so on.
                for (depth in n - 1 downTo 0) {
                    val card = deckOrder[depth]
                    val pose = computeStackCardPose(
                        depth = depth,
                        totalCards = n,
                        progress = p,
                        peekStepPx = peekStepPx,
                        fanStepPx = fanStepPx,
                        fanScrollPx = fanScrollPx.value,
                        collapsedBaseOffsetPx = collapsedDownShiftPx,
                    )
                    if (depth > 2 && pose.alpha <= 0.001f) continue

                    // During horizontal swipe (depth 1 rising into front position), smoothly interpolate
                    // position, scale, and brightness toward the front card's exact pose so there is zero
                    // visual jump when the swipe finishes.
                    val revealT = if (depth == 1 && !isExpanded) (exit * 1.45f).coerceIn(0f, 1f) else 0f
                    val effectiveY = pose.translationYPx + (frontCollapsedPose.translationYPx - pose.translationYPx) * revealT
                    val effectiveScale = pose.scale + (1f - pose.scale) * revealT
                    val effectiveBrightness = pose.brightness + (1f - pose.brightness) * revealT

                    val cardModifier = Modifier
                        .fillMaxWidth()
                        .height(cardHeight)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, if (depth == 0 && openScale.value != 1f) 0.5f else 0f)
                            translationX = if (depth == 0) offsetX.value else 0f
                            translationY = effectiveY - if (depth == 0) abs(offsetX.value) * 0.02f else 0f
                            rotationZ = if (depth == 0) offsetX.value / screenPx * 4.5f else 0f
                            val frontOpen = if (depth == 0) openScale.value else 1f
                            scaleX = effectiveScale * frontOpen
                            scaleY = effectiveScale * frontOpen
                            alpha = pose.alpha * if (depth == 0) (1f - 0.45f * exit) else 1f
                        }

                    if (depth == 0) {
                        Box(modifier = cardModifier) {
                            ActivePinnedStackCard(
                                card = card,
                                spec = activeSpec,
                                isSwitcherExpanded = isExpanded,
                                inlineExpanded = inlineExpanded,
                                draftText = draftText,
                                stagedAttachmentName = stagedAttachmentName,
                                savingInline = savingInline,
                                focusRequester = focusRequester,
                                bringIntoViewRequester = bringIntoViewRequester,
                                onDraftChange = { draftText = it },
                                onExpandInline = { inlineExpanded = true },
                                onCancelInline = ::collapseInline,
                                onClearAttachment = {
                                    stagedAttachmentUri = null
                                    stagedAttachmentName = null
                                },
                                onAttachFile = {
                                    if (activeSpec.mode == PinnedQuickAddMode.ActionDropFileOrSnippet && !inlineExpanded) {
                                        onPickFileForCard(card)
                                    } else {
                                        onPickAttachmentForInline(card) { uri, name ->
                                            stagedAttachmentUri = uri
                                            stagedAttachmentName = name ?: "Attachment"
                                        }
                                    }
                                },
                                onSubmitInline = {
                                    val trimmed = draftText.trim()
                                    if ((trimmed.isNotEmpty() || stagedAttachmentUri != null) && !savingInline) {
                                        savingInline = true
                                        val uriSnapshot = stagedAttachmentUri
                                        onSubmitInlineText(card, trimmed, uriSnapshot) { ok ->
                                            savingInline = false
                                            if (ok) collapseInline()
                                        }
                                    }
                                },
                                onQuickAction = { action ->
                                    onTriggerQuickAction(card, action)
                                },
                                onCardTap = {
                                    if (isExpanded) {
                                        animateExpandTo(0f)
                                    } else if (!openingCard) {
                                        if (reduceMotion) {
                                            card.onOpen()
                                        } else {
                                            openingCard = true
                                            scope.launch {
                                                openScale.animateTo(
                                                    targetValue = 1.032f,
                                                    animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
                                                )
                                                card.onOpen()
                                                delay(180)
                                                openScale.snapTo(1f)
                                                openingCard = false
                                            }
                                        }
                                    }
                                },
                                onCardLongPress = {
                                    if (!isExpanded && !inlineExpanded) {
                                        onCardLongPress(card)
                                    }
                                },
                                onPreviewClick = { preview ->
                                    if (isExpanded) animateExpandTo(0f) else onPreviewClick(card, preview)
                                },
                                onHandleTap = {
                                    animateExpandTo(if (isExpanded) 0f else 1f)
                                },
                            )
                        }
                    } else if (depth == 1) {
                        val nextSpec = remember(card.key, card.label, card.isYourCards) {
                            quickAddSpecFor(card.key, card.label, card.isYourCards)
                        }
                        Box(modifier = cardModifier) {
                            StackedNextCardPreview(
                                card = card,
                                spec = nextSpec,
                                brightness = effectiveBrightness,
                                onTap = {
                                    if (isExpanded) {
                                        activeCardKey = card.key
                                        animateExpandTo(0f)
                                    } else {
                                        animateExpandTo(1f)
                                    }
                                },
                            )
                        }
                    } else {
                        Box(modifier = cardModifier) {
                            StackedBackCardShell(
                                card = card,
                                brightness = pose.brightness,
                                onTap = {
                                    if (isExpanded) {
                                        activeCardKey = card.key
                                        animateExpandTo(0f)
                                    } else {
                                        animateExpandTo(1f)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Material 3 Expressive tonal surface for each Home stack card.
 * Uses distinct M3 dynamic tonal container roles without glowing/glassmorphic borders,
 * layered with each card's geometric vector motif.
 */
private fun Modifier.expressiveStackCardSurface(
    card: PinnedStackCardData,
    colors: ExpressiveCardColors,
    isPressed: Boolean = false,
): Modifier = this
    .clip(StackCardShape)
    .background(colors.container)
    .drawBehind {
        // Gentle tonal depth wash from top-right to bottom-left
        drawRect(
            Brush.radialGradient(
                colors = listOf(colors.iconContainer.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.12f),
                radius = size.width * 0.85f,
            ),
        )
        drawCardMotif(
            cardKey = card.key,
            motifAccent = colors.iconContainer,
            motifInk = colors.onContainer,
            isYourCards = card.isYourCards,
        )
        if (isPressed) {
            drawRect(colors.onContainer.copy(alpha = 0.06f))
        }
    }

/**
 * Depth-1 card preview rendered with the exact same header, body, and footer as the active front
 * card so horizontal swiping reveals the finished card seamlessly without any visual shift.
 */
@Composable
private fun StackedNextCardPreview(
    card: PinnedStackCardData,
    spec: PinnedQuickAddSpec,
    brightness: Float,
    onTap: () -> Unit,
) {
    val colors = expressiveCardColorsFor(card.key, card.isYourCards)
    val isDark = LocalRecallDarkTheme.current
    val scrimFactor = if (isDark) 0.70f else 0.18f
    val scrimAlpha = ((1f - brightness).coerceIn(0f, 1f)) * scrimFactor
    val scrimColor = MaterialTheme.colorScheme.scrim

    Box(
        modifier = Modifier
            .fillMaxSize()
            .expressiveStackCardSurface(card = card, colors = colors)
            .drawWithContent {
                drawContent()
                if (scrimAlpha > 0.001f) {
                    drawRect(scrimColor.copy(alpha = scrimAlpha))
                }
            }
            .clickable(onClick = onTap)
            .semantics { contentDescription = "${card.label}, ${card.countLabel}" },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.onContainer.copy(alpha = 0.24f)),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StackCardHeaderRow(card = card, colors = colors)

                if (card.progress != null) {
                    StackCardProgressBar(progress = card.progress, colors = colors)
                }

                StackCardBodyContent(
                    card = card,
                    colors = colors,
                    interactive = false,
                    onPreviewClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }

            Spacer(Modifier.height(12.dp))

            StackCardStaticFooterPreview(card = card, spec = spec, colors = colors)
        }
    }
}

/**
 * Deeper back card shell (depth >= 2) in the Z-ordered stack showing the matching M3 tonal
 * surface, handle bar, icon container, title, subtitle, and lock badge (when locked).
 */
@Composable
private fun StackedBackCardShell(
    card: PinnedStackCardData,
    brightness: Float,
    onTap: () -> Unit,
) {
    val colors = expressiveCardColorsFor(card.key, card.isYourCards)
    val isDark = LocalRecallDarkTheme.current
    val scrimFactor = if (isDark) 0.72f else 0.20f
    val scrimAlpha = ((1f - brightness).coerceIn(0f, 1f)) * scrimFactor
    val scrimColor = MaterialTheme.colorScheme.scrim

    Box(
        modifier = Modifier
            .fillMaxSize()
            .expressiveStackCardSurface(card = card, colors = colors)
            .drawWithContent {
                drawContent()
                if (scrimAlpha > 0.001f) {
                    drawRect(scrimColor.copy(alpha = scrimAlpha))
                }
            }
            .clickable(onClick = onTap)
            .semantics { contentDescription = "${card.label}, ${card.countLabel}" },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.onContainer.copy(alpha = 0.22f)),
                )
            }

            StackCardHeaderRow(card = card, colors = colors)
        }
    }
}

@Composable
private fun StackCardHeaderRow(
    card: PinnedStackCardData,
    colors: ExpressiveCardColors,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.iconContainer),
            contentAlignment = Alignment.Center,
        ) {
            val painter = card.artworkRes?.let { painterResource(it) }
            if (painter != null) {
                Image(
                    painter = painter,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Icon(
                    imageVector = card.icon,
                    contentDescription = null,
                    tint = colors.onIconContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = card.label,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.25).sp,
                ),
                color = colors.onContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = card.countLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.onContainerMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (card.locked) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.pillContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "Locked",
                    tint = colors.onPillContainer,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun StackCardProgressBar(
    progress: Float,
    colors: ExpressiveCardColors,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.previewSurface),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(colors.iconContainer),
        )
    }
}

@Composable
private fun StackCardBodyContent(
    card: PinnedStackCardData,
    colors: ExpressiveCardColors,
    interactive: Boolean,
    onPreviewClick: (PinnedCardPreview) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isStickyNotes = card.key == LibraryCardStateRepository.STICKY_NOTES_KEY ||
        card.key == "category-SaveSomething"
    val previewLimit = if (isStickyNotes) 6 else 3
    val previews = remember(card.locked, card.previews, previewLimit) {
        visiblePreviewsForCard(card.locked, card.previews, limit = previewLimit)
    }
    val canTapRow = interactive && (card.key == "category-Receipts" || isStickyNotes)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        when {
            // Locked cards stay clean and private: never leak item previews on Home.
            card.locked -> {
                Spacer(Modifier.weight(1f))
            }
            isStickyNotes && previews.isNotEmpty() -> {
                val rows = remember(previews) { previews.chunked(2) }
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { note ->
                                MiniStickyNoteTile(
                                    preview = note,
                                    colors = colors,
                                    interactive = canTapRow,
                                    onClick = { onPreviewClick(note) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    repeat((3 - rows.size).coerceAtLeast(0)) {
                        Spacer(Modifier.weight(0.65f))
                    }
                }
            }
            previews.isNotEmpty() -> {
                previews.forEach { preview ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.previewSurface)
                            .then(
                                if (canTapRow) Modifier.clickable { onPreviewClick(preview) } else Modifier,
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.iconContainer),
                        )
                        Text(
                            text = preview.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.onContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        preview.meta?.takeIf { it.isNotBlank() }?.let { meta ->
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onContainerMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 104.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.previewSurface)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = "Tap to open or add below",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onContainerMuted,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniStickyNoteTile(
    preview: PinnedCardPreview,
    colors: ExpressiveCardColors,
    interactive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileShape = RoundedCornerShape(16.dp)
    val isPinned = preview.meta.equals("Pinned", ignoreCase = true)
    Box(
        modifier = modifier
            .clip(tileShape)
            .background(colors.previewSurface)
            .drawBehind {
                val fold = 12.dp.toPx()
                val foldPath = Path().apply {
                    moveTo(size.width - fold, size.height)
                    lineTo(size.width - fold, size.height - fold)
                    lineTo(size.width, size.height - fold)
                    close()
                }
                drawPath(foldPath, color = colors.iconContainer.copy(alpha = 0.45f))
            }
            .then(if (interactive) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isPinned) colors.onIconContainer else colors.onContainerMuted.copy(alpha = 0.55f)),
                )
                if (isPinned) {
                    Text(
                        text = "PINNED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = colors.onContainerMuted,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = preview.title,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                ),
                color = colors.onContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ExpressiveCardButton(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.height(48.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StackCardStaticFooterPreview(
    card: PinnedStackCardData,
    spec: PinnedQuickAddSpec,
    colors: ExpressiveCardColors,
) {
    val isDocuments = card.key == LibraryCardStateRepository.DOCUMENTS_KEY ||
        card.key == LibraryCardStateRepository.VAULT_KEY ||
        card.key == "category-Files"
    val isPasswords = card.key == LibraryCardStateRepository.PASSWORDS_KEY ||
        card.key == LibraryCardStateRepository.SECURITY_KEY
    val isYourCards = card.key == LibraryCardStateRepository.YOUR_CARDS_KEY || card.isYourCards
    val isStickyNotes = card.key == LibraryCardStateRepository.STICKY_NOTES_KEY ||
        card.key == "category-SaveSomething"

    when {
        isDocuments -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExpressiveCardButton(
                    label = "Upload",
                    icon = Icons.Outlined.UploadFile,
                    containerColor = colors.pillContainer,
                    contentColor = colors.onPillContainer,
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.weight(1f),
                )
                ExpressiveCardButton(
                    label = "Scan Doc",
                    icon = Icons.Outlined.DocumentScanner,
                    containerColor = colors.iconContainer,
                    contentColor = colors.onIconContainer,
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        isPasswords -> {
            ExpressiveCardButton(
                label = "Add Login",
                icon = Icons.Outlined.Key,
                containerColor = colors.pillContainer,
                contentColor = colors.onPillContainer,
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        isYourCards -> {
            ExpressiveCardButton(
                label = "Add Card",
                icon = Icons.Outlined.CreditCard,
                containerColor = colors.pillContainer,
                contentColor = colors.onPillContainer,
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        card.key == "category-Receipts" -> {
            ExpressiveCardButton(
                label = "Write Receipt",
                icon = Icons.Outlined.ReceiptLong,
                containerColor = colors.pillContainer,
                contentColor = colors.onPillContainer,
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        isStickyNotes -> {
            ExpressiveCardButton(
                label = "Write Note",
                icon = Icons.Outlined.StickyNote2,
                containerColor = colors.pillContainer,
                contentColor = colors.onPillContainer,
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        else -> {
            ExpressiveCardButton(
                label = if (card.locked && spec.supportsInlineText) "Unlock to quick add" else spec.placeholder,
                icon = quickAddTrailingIcon(spec.mode),
                containerColor = colors.pillContainer,
                contentColor = colors.onPillContainer,
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActivePinnedStackCard(
    card: PinnedStackCardData,
    spec: PinnedQuickAddSpec,
    isSwitcherExpanded: Boolean,
    inlineExpanded: Boolean,
    draftText: String,
    stagedAttachmentName: String?,
    savingInline: Boolean,
    focusRequester: FocusRequester,
    bringIntoViewRequester: BringIntoViewRequester,
    onDraftChange: (String) -> Unit,
    onExpandInline: () -> Unit,
    onCancelInline: () -> Unit,
    onClearAttachment: () -> Unit,
    onAttachFile: () -> Unit,
    onSubmitInline: () -> Unit,
    onQuickAction: (String) -> Unit,
    onCardTap: () -> Unit,
    onCardLongPress: () -> Unit,
    onPreviewClick: (PinnedCardPreview) -> Unit,
    onHandleTap: () -> Unit,
) {
    val colors = expressiveCardColorsFor(card.key, card.isYourCards)
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val holdScale by animateFloatAsState(
        targetValue = if (isPressed && !isSwitcherExpanded && !inlineExpanded) 0.968f else 1f,
        animationSpec = RecallMotion.SpatialBouncyFloat,
        label = "homeCardHoldScale",
    )

    val isDocuments = card.key == LibraryCardStateRepository.DOCUMENTS_KEY ||
        card.key == LibraryCardStateRepository.VAULT_KEY ||
        card.key == "category-Files"
    val isPasswords = card.key == LibraryCardStateRepository.PASSWORDS_KEY ||
        card.key == LibraryCardStateRepository.SECURITY_KEY
    val isYourCards = card.key == LibraryCardStateRepository.YOUR_CARDS_KEY || card.isYourCards
    val isStickyNotes = card.key == LibraryCardStateRepository.STICKY_NOTES_KEY ||
        card.key == "category-SaveSomething"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = holdScale
                scaleY = holdScale
            }
            .expressiveStackCardSurface(
                card = card,
                colors = colors,
                isPressed = isPressed && !isSwitcherExpanded && !inlineExpanded,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .animateContentSize(animationSpec = RecallMotion.spatialDefault())
                .padding(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top pull handle bar: tapping expands/collapses the card deck
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onHandleTap)
                    .padding(top = 10.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.onContainer.copy(alpha = 0.28f)),
                )
            }

            // Card Header + Tappable/Holdable Body (tap opens card; hold opens Lock/Hide sheet)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onCardTap,
                        onLongClick = {
                            if (!isSwitcherExpanded && !inlineExpanded) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onCardLongPress()
                            }
                        },
                    )
                    .padding(bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StackCardHeaderRow(card = card, colors = colors)

                if (card.progress != null) {
                    StackCardProgressBar(progress = card.progress, colors = colors)
                }

                StackCardBodyContent(
                    card = card,
                    colors = colors,
                    interactive = !isSwitcherExpanded,
                    onPreviewClick = onPreviewClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }

            Spacer(Modifier.height(12.dp))

            // Expressive Pill Footer Actions
            when {
                isDocuments -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ExpressiveCardButton(
                            label = "Upload",
                            icon = Icons.Outlined.UploadFile,
                            containerColor = colors.pillContainer,
                            contentColor = colors.onPillContainer,
                            onClick = {
                                if (isSwitcherExpanded) onCardTap() else onAttachFile()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        ExpressiveCardButton(
                            label = "Scan Doc",
                            icon = Icons.Outlined.DocumentScanner,
                            containerColor = colors.iconContainer,
                            contentColor = colors.onIconContainer,
                            onClick = {
                                if (isSwitcherExpanded) onCardTap() else onQuickAction("scan-doc")
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                isPasswords -> {
                    ExpressiveCardButton(
                        label = "Add Login",
                        icon = Icons.Outlined.Key,
                        containerColor = colors.pillContainer,
                        contentColor = colors.onPillContainer,
                        onClick = {
                            if (isSwitcherExpanded) onCardTap() else onQuickAction("add-pass")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                isYourCards -> {
                    ExpressiveCardButton(
                        label = "Add Card",
                        icon = Icons.Outlined.CreditCard,
                        containerColor = colors.pillContainer,
                        contentColor = colors.onPillContainer,
                        onClick = {
                            if (isSwitcherExpanded) onCardTap() else onQuickAction("add-card")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                card.key == "category-Receipts" -> {
                    ExpressiveCardButton(
                        label = "Write Receipt",
                        icon = Icons.Outlined.ReceiptLong,
                        containerColor = colors.pillContainer,
                        contentColor = colors.onPillContainer,
                        onClick = {
                            if (isSwitcherExpanded) onCardTap() else onQuickAction("write-receipt")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                isStickyNotes -> {
                    ExpressiveCardButton(
                        label = "Write Note",
                        icon = Icons.Outlined.StickyNote2,
                        containerColor = colors.pillContainer,
                        contentColor = colors.onPillContainer,
                        onClick = {
                            if (isSwitcherExpanded) onCardTap() else onQuickAction("write-note")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    SmartQuickAddPill(
                        card = card,
                        spec = spec,
                        colors = colors,
                        isSwitcherExpanded = isSwitcherExpanded,
                        inlineExpanded = inlineExpanded,
                        draftText = draftText,
                        stagedAttachmentName = stagedAttachmentName,
                        savingInline = savingInline,
                        focusRequester = focusRequester,
                        bringIntoViewRequester = bringIntoViewRequester,
                        onDraftChange = onDraftChange,
                        onExpandInline = onExpandInline,
                        onCancelInline = onCancelInline,
                        onClearAttachment = onClearAttachment,
                        onAttachFile = onAttachFile,
                        onSubmitInline = onSubmitInline,
                        onQuickAction = onQuickAction,
                        onCollapseSwitcher = onCardTap,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartQuickAddPill(
    card: PinnedStackCardData,
    spec: PinnedQuickAddSpec,
    colors: ExpressiveCardColors,
    isSwitcherExpanded: Boolean,
    inlineExpanded: Boolean,
    draftText: String,
    stagedAttachmentName: String?,
    savingInline: Boolean,
    focusRequester: FocusRequester,
    bringIntoViewRequester: BringIntoViewRequester,
    onDraftChange: (String) -> Unit,
    onExpandInline: () -> Unit,
    onCancelInline: () -> Unit,
    onClearAttachment: () -> Unit,
    onAttachFile: () -> Unit,
    onSubmitInline: () -> Unit,
    onQuickAction: (String) -> Unit,
    onCollapseSwitcher: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val parsedReminder = remember(draftText, spec.mode) {
        if (spec.mode == PinnedQuickAddMode.InlineReminder && draftText.isNotBlank()) {
            ReminderParser.parse(draftText)
        } else null
    }
    val reminderPreview = remember(parsedReminder) { parsedReminder?.let(::formatQuickReminderPreview) }
    val reminderHasProblem = parsedReminder?.problem != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = RecallMotion.spatialDefault())
            .excludeFromPageSwipe()
            .bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AnimatedVisibility(
            visible = inlineExpanded && reminderPreview != null,
            enter = fadeIn(RecallMotion.effects()) +
                slideInVertically(RecallMotion.spatialDefault()) { it / 3 } +
                expandVertically(RecallMotion.spatialDefault()),
            exit = fadeOut(RecallMotion.effects()) +
                slideOutVertically(RecallMotion.effects()) { it / 3 } +
                shrinkVertically(RecallMotion.effects()),
        ) {
            reminderPreview?.let { hint ->
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (reminderHasProblem) recallWarningColor() else colors.onContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = inlineExpanded && stagedAttachmentName != null,
            enter = fadeIn(RecallMotion.effects()) +
                slideInVertically(RecallMotion.spatialDefault()) { it / 3 } +
                expandVertically(RecallMotion.spatialDefault()),
            exit = fadeOut(RecallMotion.effects()) +
                slideOutVertically(RecallMotion.effects()) { it / 3 } +
                shrinkVertically(RecallMotion.effects()),
        ) {
            stagedAttachmentName?.let { fileName ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.previewSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.AttachFile, null, tint = colors.onContainer, modifier = Modifier.size(14.dp))
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        IconButton(onClick = onClearAttachment, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Outlined.Close, "Remove attachment", tint = colors.onContainerMuted, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }

        val pillShape = RoundedCornerShape(if (inlineExpanded) 22.dp else 999.dp)

        Surface(
            shape = pillShape,
            color = if (inlineExpanded) colors.previewSurface else colors.pillContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (inlineExpanded && spec.supportsInlineText) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (draftText.isEmpty()) {
                            Text(
                                text = spec.placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onContainerMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = draftText,
                            onValueChange = onDraftChange,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onContainer),
                            cursorBrush = SolidColor(colors.iconContainer),
                            maxLines = 3,
                            enabled = !savingInline,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { onSubmitInline() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        scope.launch {
                                            delay(200)
                                            runCatching { bringIntoViewRequester.bringIntoView() }
                                        }
                                    }
                                },
                        )
                    }

                    if (spec.supportsAttachment) {
                        IconButton(
                            onClick = onAttachFile,
                            enabled = !savingInline,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = "Attach file",
                                tint = colors.onContainerMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = onCancelInline,
                        enabled = !savingInline,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cancel quick add",
                            tint = colors.onContainerMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }

                    val canSubmit = (draftText.isNotBlank() || stagedAttachmentName != null) && !savingInline
                    Surface(
                        onClick = { if (canSubmit) onSubmitInline() },
                        shape = CircleShape,
                        color = if (canSubmit) colors.iconContainer else colors.iconContainer.copy(alpha = 0.30f),
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (savingInline) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.onIconContainer,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = "Save to ${card.label}",
                                    tint = if (canSubmit) colors.onIconContainer else colors.onContainerMuted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                val trailingIcon = quickAddTrailingIcon(spec.mode)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable {
                            when {
                                isSwitcherExpanded -> onCollapseSwitcher()
                                card.locked && spec.supportsInlineText -> card.onOpen()
                                spec.supportsInlineText -> onExpandInline()
                                spec.mode == PinnedQuickAddMode.ActionDropFileOrSnippet -> onAttachFile()
                                spec.actionRouteKey != null -> onQuickAction(spec.actionRouteKey)
                                else -> card.onOpen()
                            }
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = null,
                        tint = colors.onPillContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (card.locked && spec.supportsInlineText) "Unlock to quick add" else spec.placeholder,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.onPillContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun quickAddTrailingIcon(mode: PinnedQuickAddMode): ImageVector = when (mode) {
    PinnedQuickAddMode.ActionOpenDirect -> Icons.Outlined.StickyNote2
    PinnedQuickAddMode.InlineCustomText -> Icons.Outlined.Edit
    PinnedQuickAddMode.InlineReminder -> Icons.Outlined.NotificationsActive
    PinnedQuickAddMode.ActionScanReceipt -> Icons.Outlined.ReceiptLong
    PinnedQuickAddMode.ActionAddWarranty -> Icons.Outlined.VerifiedUser
    PinnedQuickAddMode.ActionSnapPhoto,
    PinnedQuickAddMode.ActionTemporaryClick -> Icons.Outlined.PhotoCamera
    PinnedQuickAddMode.ActionDropFileOrSnippet -> Icons.Outlined.UploadFile
    PinnedQuickAddMode.ActionAddStructured -> Icons.Outlined.Add
}

/**
 * Draws subtle Material 3 Expressive geometric artwork on each Home card matching its
 * identity and purpose. Anchored cleanly on the right/lower-right to preserve text legibility.
 */
private fun DrawScope.drawCardMotif(
    cardKey: String,
    motifAccent: Color,
    motifInk: Color,
    isYourCards: Boolean = false,
) {
    val fillPrimary = motifAccent.copy(alpha = 0.14f)
    val fillSecondary = motifAccent.copy(alpha = 0.08f)
    val fillHighlight = motifInk.copy(alpha = 0.06f)
    val lineColor = motifAccent.copy(alpha = 0.24f)
    val faintLine = motifInk.copy(alpha = 0.10f)
    val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
    val thinStroke = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)
    val w = size.width
    val h = size.height

    when {
        // Documents: crisp layered document pages + folder tab silhouette
        cardKey == LibraryCardStateRepository.DOCUMENTS_KEY ||
            cardKey == LibraryCardStateRepository.VAULT_KEY ||
            cardKey == "category-Files" ||
            cardKey == SharedVaultRepository.CARD_KEY -> {
            val docLeft = w * 0.64f
            val docRight = w * 0.94f
            val docTop = h * 0.24f
            val docBottom = h * 0.84f
            val dogEar = 20.dp.toPx()

            // Back document sheet
            withTransform({ rotate(-7f, pivot = Offset((docLeft + docRight) / 2f, (docTop + docBottom) / 2f)) }) {
                drawRoundRect(
                    color = fillSecondary,
                    topLeft = Offset(docLeft - 10.dp.toPx(), docTop + 6.dp.toPx()),
                    size = Size(docRight - docLeft, docBottom - docTop),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                )
            }
            // Front document page with folded corner
            val pagePath = Path().apply {
                moveTo(docLeft, docTop)
                lineTo(docRight - dogEar, docTop)
                lineTo(docRight, docTop + dogEar)
                lineTo(docRight, docBottom)
                lineTo(docLeft, docBottom)
                close()
            }
            drawPath(pagePath, color = fillPrimary)
            drawPath(pagePath, color = lineColor, style = stroke)
            val cornerFold = Path().apply {
                moveTo(docRight - dogEar, docTop)
                lineTo(docRight - dogEar, docTop + dogEar)
                lineTo(docRight, docTop + dogEar)
                close()
            }
            drawPath(cornerFold, color = fillHighlight)
            drawPath(cornerFold, color = lineColor, style = thinStroke)
            for (i in 0..3) {
                val y = docTop + 28.dp.toPx() + i * 16.dp.toPx()
                if (y < docBottom - 16.dp.toPx()) {
                    drawLine(
                        color = if (i == 0) lineColor else faintLine,
                        start = Offset(docLeft + 14.dp.toPx(), y),
                        end = Offset(docRight - (if (i == 3) 28.dp.toPx() else 14.dp.toPx()), y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            // Layered folder tab silhouette at bottom-left
            val folderPath = Path().apply {
                moveTo(w * 0.04f, h * 0.98f)
                lineTo(w * 0.04f, h * 0.78f)
                lineTo(w * 0.20f, h * 0.78f)
                lineTo(w * 0.26f, h * 0.83f)
                lineTo(w * 0.46f, h * 0.83f)
                lineTo(w * 0.46f, h * 0.98f)
                close()
            }
            drawPath(folderPath, color = fillSecondary)
            drawPath(folderPath, color = faintLine, style = thinStroke)
        }

        // Your Cards: rounded wallet card silhouette + EMV chip + contactless waves
        cardKey == LibraryCardStateRepository.YOUR_CARDS_KEY || isYourCards -> {
            val cw = w * 0.46f
            val ch = cw * 0.64f
            val cx = w * 0.56f
            val cy = h * 0.34f
            withTransform({ rotate(-10f, pivot = Offset(cx + cw * 0.5f, cy + ch * 0.5f)) }) {
                drawRoundRect(
                    color = fillSecondary,
                    topLeft = Offset(cx - 12.dp.toPx(), cy - 10.dp.toPx()),
                    size = Size(cw, ch),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                )
            }
            drawRoundRect(
                color = fillPrimary,
                topLeft = Offset(cx, cy),
                size = Size(cw, ch),
                cornerRadius = CornerRadius(14.dp.toPx()),
            )
            drawRoundRect(
                color = lineColor,
                topLeft = Offset(cx, cy),
                size = Size(cw, ch),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = stroke,
            )
            // EMV chip
            drawRoundRect(
                color = fillHighlight,
                topLeft = Offset(cx + 16.dp.toPx(), cy + 18.dp.toPx()),
                size = Size(26.dp.toPx(), 18.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx()),
            )
            drawRoundRect(
                color = lineColor,
                topLeft = Offset(cx + 16.dp.toPx(), cy + 18.dp.toPx()),
                size = Size(26.dp.toPx(), 18.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx()),
                style = thinStroke,
            )
            // Contactless wave arcs
            val waveCenter = Offset(cx + cw - 24.dp.toPx(), cy + 27.dp.toPx())
            for (r in 1..3) {
                val radius = (5 + r * 5).dp.toPx()
                drawArc(
                    color = lineColor,
                    startAngle = -42f,
                    sweepAngle = 84f,
                    useCenter = false,
                    topLeft = Offset(waveCenter.x - radius, waveCenter.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = thinStroke,
                )
            }
            // Masked card number bar
            drawLine(
                color = faintLine,
                start = Offset(cx + 16.dp.toPx(), cy + ch - 18.dp.toPx()),
                end = Offset(cx + cw - 20.dp.toPx(), cy + ch - 18.dp.toPx()),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Passwords: faceted shield crest & keyhole
        cardKey == LibraryCardStateRepository.PASSWORDS_KEY ||
            cardKey == LibraryCardStateRepository.SECURITY_KEY ||
            cardKey == "category-Passwords" -> {
            val sx = w * 0.82f
            val sy = h * 0.56f
            val sw = minOf(w, h) * 0.32f
            val sh = sw * 1.24f
            val shield = Path().apply {
                moveTo(sx, sy - sh * 0.54f)
                lineTo(sx + sw * 0.54f, sy - sh * 0.30f)
                lineTo(sx + sw * 0.46f, sy + sh * 0.16f)
                quadraticTo(sx + sw * 0.25f, sy + sh * 0.46f, sx, sy + sh * 0.58f)
                quadraticTo(sx - sw * 0.25f, sy + sh * 0.46f, sx - sw * 0.46f, sy + sh * 0.16f)
                lineTo(sx - sw * 0.54f, sy - sh * 0.30f)
                close()
            }
            val rightFacet = Path().apply {
                moveTo(sx, sy - sh * 0.54f)
                lineTo(sx + sw * 0.54f, sy - sh * 0.30f)
                lineTo(sx + sw * 0.46f, sy + sh * 0.16f)
                quadraticTo(sx + sw * 0.25f, sy + sh * 0.46f, sx, sy + sh * 0.58f)
                close()
            }
            drawPath(shield, color = fillPrimary)
            drawPath(rightFacet, color = fillHighlight)
            drawPath(shield, color = lineColor, style = stroke)
            drawCircle(color = lineColor, radius = sw * 0.12f, center = Offset(sx, sy - sh * 0.04f))
            drawLine(
                color = lineColor,
                start = Offset(sx, sy + sh * 0.05f),
                end = Offset(sx, sy + sh * 0.22f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Receipts: serrated receipt slip + ledger rows + circular stamp
        cardKey == "category-Receipts" -> {
            val left = w * 0.65f
            val right = w * 0.96f
            val top = h * 0.24f
            val bottom = h * 0.88f
            val zigPath = Path().apply {
                moveTo(left, bottom)
                lineTo(left, top)
                val teeth = 6
                val step = (right - left) / teeth
                for (i in 0 until teeth) {
                    lineTo(left + i * step + step * 0.5f, top + 7.dp.toPx())
                    lineTo(left + (i + 1) * step, top)
                }
                lineTo(right, bottom)
                close()
            }
            drawPath(zigPath, color = fillPrimary)
            drawPath(zigPath, color = lineColor, style = stroke)
            for (i in 0..3) {
                val ly = top + 24.dp.toPx() + i * 16.dp.toPx()
                if (ly < bottom - 22.dp.toPx()) {
                    drawLine(
                        color = if (i == 0) lineColor else faintLine,
                        start = Offset(left + 12.dp.toPx(), ly),
                        end = Offset(right - (if (i == 3) 26.dp.toPx() else 12.dp.toPx()), ly),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            drawCircle(
                color = fillHighlight,
                radius = 12.dp.toPx(),
                center = Offset(right - 20.dp.toPx(), bottom - 20.dp.toPx()),
            )
            drawCircle(
                color = lineColor,
                radius = 12.dp.toPx(),
                center = Offset(right - 20.dp.toPx(), bottom - 20.dp.toPx()),
                style = thinStroke,
            )
        }

        // Captures: camera aperture blades + shutter ring + viewfinder brackets
        cardKey == LibraryCardStateRepository.CAPTURES_KEY ||
            cardKey == "category-Screenshots" ||
            cardKey == "category-TemporaryClick" -> {
            val padX = w * 0.62f
            val right = w * 0.94f
            val top = h * 0.24f
            val bottom = h * 0.80f
            val arm = 18.dp.toPx()
            val cx = (padX + right) / 2f
            val cy = (top + bottom) / 2f
            val lensR = minOf(right - padX, bottom - top) * 0.42f

            drawCircle(color = fillSecondary, radius = lensR * 1.15f, center = Offset(cx, cy))
            drawCircle(color = fillPrimary, radius = lensR * 0.72f, center = Offset(cx, cy))
            drawCircle(color = lineColor, radius = lensR, center = Offset(cx, cy), style = stroke)
            for (i in 0 until 6) {
                val a1 = Math.toRadians(i * 60.0)
                val a2 = Math.toRadians(i * 60.0 + 75.0)
                val p1 = Offset(cx + (lensR * 0.36f * cos(a1)).toFloat(), cy + (lensR * 0.36f * sin(a1)).toFloat())
                val p2 = Offset(cx + (lensR * 0.96f * cos(a2)).toFloat(), cy + (lensR * 0.96f * sin(a2)).toFloat())
                drawLine(color = faintLine, start = p1, end = p2, strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
            }
            drawCircle(color = fillHighlight, radius = lensR * 0.26f, center = Offset(cx, cy))

            val bw = 2.dp.toPx()
            drawLine(lineColor, Offset(padX, top), Offset(padX + arm, top), bw, StrokeCap.Round)
            drawLine(lineColor, Offset(padX, top), Offset(padX, top + arm), bw, StrokeCap.Round)
            drawLine(lineColor, Offset(right, top), Offset(right - arm, top), bw, StrokeCap.Round)
            drawLine(lineColor, Offset(right, top), Offset(right, top + arm), bw, StrokeCap.Round)
            drawLine(lineColor, Offset(padX, bottom), Offset(padX + arm, bottom), bw, StrokeCap.Round)
            drawLine(lineColor, Offset(padX, bottom), Offset(padX, bottom - arm), bw, StrokeCap.Round)
            drawLine(lineColor, Offset(right, bottom), Offset(right - arm, bottom), bw, StrokeCap.Round)
            drawLine(lineColor, Offset(right, bottom), Offset(right, bottom - arm), bw, StrokeCap.Round)
        }

        // Commitments: orbital renewal arcs + directional nodes
        cardKey == LibraryCardStateRepository.COMMITMENTS_KEY ||
            cardKey == "category-Subscriptions" ||
            cardKey == "category-Warranties" -> {
            val cx = w * 0.86f
            val cy = h * 0.64f
            val r1 = minOf(w, h) * 0.24f
            val r2 = r1 * 1.48f
            drawCircle(color = fillSecondary, radius = r2, center = Offset(cx, cy))
            drawCircle(color = fillPrimary, radius = r1 * 0.82f, center = Offset(cx, cy))
            drawArc(
                color = lineColor,
                startAngle = 135f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(cx - r1, cy - r1),
                size = Size(r1 * 2f, r1 * 2f),
                style = stroke,
            )
            drawArc(
                color = faintLine,
                startAngle = 155f,
                sweepAngle = 220f,
                useCenter = false,
                topLeft = Offset(cx - r2, cy - r2),
                size = Size(r2 * 2f, r2 * 2f),
                style = thinStroke,
            )
            drawCircle(color = motifAccent.copy(alpha = 0.42f), radius = 5.dp.toPx(), center = Offset(cx - r1 * 0.72f, cy - r1 * 0.68f))
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(cx - r2 * 0.88f, cy + r2 * 0.30f))
            drawCircle(color = fillHighlight, radius = r1 * 0.36f, center = Offset(cx, cy))
            drawCircle(color = lineColor, radius = r1 * 0.36f, center = Offset(cx, cy), style = thinStroke)
        }

        // Sticky Notes: overlapping tilted note sheets + dog-ear fold
        cardKey == LibraryCardStateRepository.STICKY_NOTES_KEY ||
            cardKey == "category-SaveSomething" -> {
            val left = w * 0.65f
            val right = w * 0.94f
            val top = h * 0.26f
            val bottom = h * 0.82f
            val fold = 22.dp.toPx()

            withTransform({ rotate(-8f, pivot = Offset((left + right) / 2f, (top + bottom) / 2f)) }) {
                drawRoundRect(
                    color = fillSecondary,
                    topLeft = Offset(left - 10.dp.toPx(), top + 6.dp.toPx()),
                    size = Size(right - left, bottom - top),
                    cornerRadius = CornerRadius(10.dp.toPx()),
                )
            }
            val noteOutline = Path().apply {
                moveTo(left, top)
                lineTo(right, top)
                lineTo(right, bottom - fold)
                lineTo(right - fold, bottom)
                lineTo(left, bottom)
                close()
            }
            drawPath(noteOutline, color = fillPrimary)
            drawPath(noteOutline, color = lineColor, style = stroke)
            val foldTriangle = Path().apply {
                moveTo(right - fold, bottom)
                lineTo(right - fold, bottom - fold)
                lineTo(right, bottom - fold)
                close()
            }
            drawPath(foldTriangle, color = fillHighlight)
            drawPath(foldTriangle, color = lineColor, style = thinStroke)
            drawCircle(color = motifAccent.copy(alpha = 0.45f), radius = 4.dp.toPx(), center = Offset((left + right) / 2f, top + 10.dp.toPx()))
            for (i in 0..2) {
                val y = top + 24.dp.toPx() + i * 16.dp.toPx()
                if (y < bottom - fold) {
                    drawLine(faintLine, Offset(left + 12.dp.toPx(), y), Offset(right - 14.dp.toPx(), y), 1.6.dp.toPx(), StrokeCap.Round)
                }
            }
        }

        // Your Socials: constellation nodes + interlocking link capsule
        cardKey == LibraryCardStateRepository.SOCIALS_KEY -> {
            val p1 = Offset(w * 0.72f, h * 0.38f)
            val p2 = Offset(w * 0.89f, h * 0.48f)
            val p3 = Offset(w * 0.75f, h * 0.70f)
            val p4 = Offset(w * 0.91f, h * 0.78f)
            drawLine(faintLine, p1, p2, 1.5.dp.toPx())
            drawLine(faintLine, p1, p3, 1.5.dp.toPx())
            drawLine(faintLine, p2, p3, 1.5.dp.toPx())
            drawLine(faintLine, p2, p4, 1.5.dp.toPx())
            drawLine(faintLine, p3, p4, 1.5.dp.toPx())
            drawCircle(fillPrimary, radius = 14.dp.toPx(), center = p2)
            drawCircle(fillPrimary, radius = 10.dp.toPx(), center = p1)
            drawCircle(fillSecondary, radius = 10.dp.toPx(), center = p3)
            drawCircle(lineColor, radius = 6.dp.toPx(), center = p1, style = stroke)
            drawCircle(lineColor, radius = 8.dp.toPx(), center = p2, style = stroke)
            drawCircle(lineColor, radius = 5.5.dp.toPx(), center = p3, style = stroke)
            drawCircle(motifAccent.copy(alpha = 0.45f), radius = 4.dp.toPx(), center = p4)
        }
    }
}

/** One toggleable Home stack card option shown in [ChooseStackCardsSheet]. */
data class StackCardOption(
    val key: String,
    val label: String,
    val subtitle: String,
    val accent: Color,
)

/** Standard catalog of Recall's 6 Home sections (Passwords now has its own bottom navigation tab). */
fun defaultHomeStackCardOptions(@Suppress("UNUSED_PARAMETER") includeSocials: Boolean = false): List<StackCardOption> = listOf(
    StackCardOption("category-Receipts", "Receipts", "Scanned receipts & expense slips", RecallCardReceiptsColor),
    StackCardOption(LibraryCardStateRepository.DOCUMENTS_KEY, "Documents", "Folders, files, scanned & shared docs", RecallCardDocumentsColor),
    StackCardOption(LibraryCardStateRepository.COMMITMENTS_KEY, "Commitments", "Subscriptions & warranties", RecallCardCommitmentsColor),
    StackCardOption(LibraryCardStateRepository.CAPTURES_KEY, "Captures", "Screen snaps & temporary clicks", RecallCardCapturesColor),
    StackCardOption(LibraryCardStateRepository.STICKY_NOTES_KEY, "Sticky Notes", "Quick notes & pinned thoughts", RecallCardStickyNotesColor),
    StackCardOption(LibraryCardStateRepository.YOUR_CARDS_KEY, "Your Cards", "Saved payment & ID cards", RecallCardYourCardsColor),
)

/**
 * Long-press options sheet for a Home stack card: Lock/Unlock the card or turn it off from Home.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeCardOptionsSheet(
    card: PinnedStackCardData,
    canToggleLock: Boolean,
    canHide: Boolean = false,
    onToggleLock: () -> Unit,
    onHideCard: () -> Unit = {},
    onReorderCards: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    @Suppress("UNUSED_VARIABLE")
    val retainedLegacy = Pair(canHide, onHideCard)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = expressiveCardColorsFor(card.key, card.isYourCards)
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
        contentColor = cs.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.iconContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = card.icon,
                        contentDescription = null,
                        tint = colors.onIconContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = card.label,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface,
                    )
                    Text(
                        text = card.countLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))

            if (canToggleLock) {
                Surface(
                    onClick = {
                        onDismiss()
                        onToggleLock()
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (card.locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = cs.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (card.locked) "Unlock card" else "Lock card",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurface,
                            )
                            Text(
                                text = if (card.locked) "Open without device authentication" else "Require device lock before opening",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Always locked",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurface,
                            )
                            Text(
                                text = "${card.label} is always protected by device authentication",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (onReorderCards != null) {
                Surface(
                    onClick = {
                        onDismiss()
                        onReorderCards()
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapVert,
                                contentDescription = null,
                                tint = cs.onSecondaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Rearrange sections",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurface,
                            )
                            Text(
                                text = "Change the order of your Home vault cards",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared bottom sheet letting the user choose which cards appear in the Home stack.
 * Enforces keeping at least 1 card enabled so Home never displays an empty stack.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChooseStackCardsSheet(
    options: List<StackCardOption>,
    hiddenKeys: Set<String>,
    onToggleCard: (key: String, visible: Boolean) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val visibleCount = options.count { it.key !in hiddenKeys }.coerceAtLeast(if (options.isNotEmpty()) 1 else 0)
    val hasHidden = options.any { it.key in hiddenKeys }
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
        contentColor = cs.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Home Stack Cards",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface,
                    )
                    Text(
                        text = "$visibleCount of ${options.size} shown on Home",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                if (hasHidden) {
                    TextButton(onClick = onResetAll) {
                        Text("Reset all", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { option ->
                    val isVisible = option.key !in hiddenKeys
                    val isLastVisible = isVisible && visibleCount <= 1
                    val cardColors = expressiveCardColorsFor(option.key)
                    Surface(
                        onClick = {
                            if (!isLastVisible) onToggleCard(option.key, !isVisible)
                        },
                        enabled = !isLastVisible,
                        shape = RoundedCornerShape(20.dp),
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(cardColors.iconContainer),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = cs.onSurface,
                                )
                                Text(
                                    text = if (isLastVisible) "Keep at least 1 card visible on Home" else option.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Switch(
                                checked = isVisible,
                                enabled = !isLastVisible,
                                onCheckedChange = { checked ->
                                    if (checked || visibleCount > 1) {
                                        onToggleCard(option.key, checked)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = cs.onPrimary,
                                    checkedTrackColor = cs.primary,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
