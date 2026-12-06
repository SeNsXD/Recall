package com.recall.app.floating

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.R
import com.recall.app.ui.components.StickyComposer
import com.recall.app.ui.theme.*
import java.io.File
import kotlin.math.roundToInt

/**
 * Type of card inside Casper's multi-card deck.
 */
enum class CasperCardType {
    STICKY_NOTE,
    CUSTOM_LIBRARY,
    LIBRARY_CATEGORY,
    DOCUMENTS
}

/**
 * Single card entry inside Casper's multi-card deck.
 * Supports quick sticky notes as well as cards present in the Recall Library.
 */
data class CasperCard(
    val key: String = "sticky_${System.currentTimeMillis()}",
    val id: Long? = null,
    val type: CasperCardType = CasperCardType.STICKY_NOTE,
    val title: String = "Sticky Note",
    val text: TextFieldValue = TextFieldValue(""),
    val imageFiles: List<File> = emptyList(),
    val imagePaths: List<String> = emptyList(),
    val customCardId: Long? = null,
    val category: RecallCategory? = null,
    val iconId: String? = null,
    val accentId: String? = null
)

/** One of the latest saved sticky notes, shown as a small circle in the popup header. Holds only what the circle needs. */
data class CasperRecentNote(val id: Long, val letter: String)

/**
 * UI mode for Casper floating assistant.
 */
sealed interface CasperUiMode {
    object Active : CasperUiMode
    object Minimized : CasperUiMode
    object StickyNotes : CasperUiMode
}

/**
 * Top-level Compose view rendered inside the WindowManager overlay for Casper.
 */
@Composable
fun CasperOverlayView(
    mode: CasperUiMode,
    isNearCorner: Boolean,
    isNearLeftEdge: Boolean,
    cards: List<CasperCard> = listOf(CasperCard()),
    currentCardIndex: Int = 0,
    onSelectCard: (Int) -> Unit = {},
    onActiveTextChange: (TextFieldValue) -> Unit = {},
    onNewStickyNote: () -> Unit = {},
    recentNotes: List<CasperRecentNote> = emptyList(),
    onOpenRecentNote: (Long) -> Unit = {},
    onRemoveImageAt: (Int) -> Unit = {},
    onMoveImage: (Int, Int) -> Unit = { _, _ -> },
    onPasteImage: () -> Unit = {},
    onImagesReceived: (List<android.net.Uri>) -> Unit = {},
    onSaveStickyNote: () -> Unit = {},
    onOpenCard: (Int) -> Unit = {},
    isLockedCategory: Boolean = false,
    canSaveStickyNote: Boolean = true,
    onUnminimize: () -> Unit = {},
    onCloseStickyNotes: () -> Unit = {},
    onMinimizeToBubble: () -> Unit = {},
    bubbleYPx: Int = 0,
    closeSignal: Int = 0,
    onPopupBounds: (android.graphics.Rect?) -> Unit = {},
    onEditingChanged: (Boolean) -> Unit = {},
    blurSignal: Int = 0,
    arrowAlpha: Float = 0.70f,
    arrowWidthDp: Int = CasperPreferences.ARROW_WIDTH_DP,
    arrowHeightDp: Int = CasperPreferences.ARROW_HEIGHT_DP,
    bubbleSizeDp: Int = CasperPreferences.BUBBLE_SIZE_DP,
    isBubbleTranslucent: Boolean = false,
    modifier: Modifier = Modifier
) {
    RecallTheme {
        when (mode) {
            CasperUiMode.Active -> {
                CasperCompanionIcon(
                    isNearCorner = isNearCorner,
                    bubbleSizeDp = bubbleSizeDp,
                    isTranslucent = isBubbleTranslucent,
                    modifier = modifier
                )
            }
            CasperUiMode.Minimized -> {
                CasperMinimizedTab(
                    isNearLeftEdge = isNearLeftEdge,
                    arrowAlpha = arrowAlpha,
                    arrowWidthDp = arrowWidthDp,
                    arrowHeightDp = arrowHeightDp,
                    onClick = onUnminimize,
                    modifier = modifier
                )
            }
            CasperUiMode.StickyNotes -> {
                CasperMultiCardNotesDialog(
                    cards = cards,
                    currentCardIndex = currentCardIndex,
                    onSelectCard = onSelectCard,
                    onActiveTextChange = onActiveTextChange,
                    onNewStickyNote = onNewStickyNote,
                    recentNotes = recentNotes,
                    onOpenRecentNote = onOpenRecentNote,
                    onRemoveImageAt = onRemoveImageAt,
                    onMoveImage = onMoveImage,
                    onPasteImage = onPasteImage,
                    onImagesReceived = onImagesReceived,
                    onSave = onSaveStickyNote,
                    onOpenCard = onOpenCard,
                    onClose = onCloseStickyNotes,
                    onMinimizeToBubble = onMinimizeToBubble,
                    isLockedCategory = isLockedCategory,
                    canSave = canSaveStickyNote,
                    isNearLeftEdge = isNearLeftEdge,
                    bubbleYPx = bubbleYPx,
                    closeSignal = closeSignal,
                    onPopupBounds = onPopupBounds,
                    onEditingChanged = onEditingChanged,
                    blurSignal = blurSignal,
                )
            }
        }
    }
}

/**
 * Casper's active floating bubble. Supports holding and dragging anywhere on screen.
 */
@Composable
fun CasperCompanionIcon(
    isNearCorner: Boolean,
    bubbleSizeDp: Int = CasperPreferences.BUBBLE_SIZE_DP,
    isTranslucent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val sizeDp = bubbleSizeDp.dp
    val cornerColor = if (isNearCorner) Color(0xFFFF453A) else Color.Transparent
    val targetAlpha = if (isTranslucent) 0.42f else 1f
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 350),
        label = "casperBubbleAlpha"
    )

    Box(
        modifier = modifier
            .size(sizeDp)
            .graphicsLayer {
                alpha = animatedAlpha
            }
            .then(
                if (!isTranslucent) {
                    Modifier.shadow(
                        elevation = 8.dp,
                        shape = CircleShape,
                        spotColor = Color.Black.copy(alpha = 0.55f)
                    )
                } else Modifier
            )
            .clip(CircleShape)
            .background(
                if (isNearCorner) Color(0xFF3A1216)
                else cs.surfaceContainerHigh.copy(alpha = if (isTranslucent) 0.55f else 1f)
            )
            .then(
                if (isNearCorner) {
                    Modifier.border(width = 2.dp, color = cornerColor, shape = CircleShape)
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_echo_sparkle),
            contentDescription = "Echo",
            modifier = Modifier.size((bubbleSizeDp * 0.65f).dp)
        )
    }
}

/**
 * Casper's resting edge tab (sleeping arrow). Docks against the nearest bezel.
 */
@Composable
fun CasperMinimizedTab(
    isNearLeftEdge: Boolean,
    arrowAlpha: Float = 0.70f,
    arrowWidthDp: Int = CasperPreferences.ARROW_WIDTH_DP,
    arrowHeightDp: Int = CasperPreferences.ARROW_HEIGHT_DP,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val cornerShape = if (isNearLeftEdge) {
        RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
    }

    // Outer box = the touch area (visible tab + invisible margin); the tab itself hugs the screen edge.
    Box(
        modifier = modifier.size(
            width = (arrowWidthDp + CasperPreferences.ARROW_TOUCH_EXTRA_W_DP).dp,
            height = (arrowHeightDp + CasperPreferences.ARROW_TOUCH_EXTRA_H_DP).dp
        ),
        contentAlignment = if (isNearLeftEdge) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .size(width = arrowWidthDp.dp, height = arrowHeightDp.dp)
                // No drop shadow here: on this see-through overlay window it painted a grey box behind the tab.
                .clip(cornerShape)
                .background(cs.surfaceContainerHigh.copy(alpha = arrowAlpha.coerceIn(0.18f, 1f))),
            // No clickable here: CasperService's touch listener handles both tap (open) and hold-and-drag (move edge)
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isNearLeftEdge) Icons.Outlined.ChevronRight else Icons.Outlined.ChevronLeft,
                contentDescription = "Open Echo Edge tab",
                tint = cs.primary.copy(alpha = (arrowAlpha + 0.25f).coerceAtMost(1f)),
                modifier = Modifier.size((arrowWidthDp * 0.7f).dp.coerceIn(14.dp, 22.dp))
            )
        }
    }
}

/**
 * Multi-card floating dialog.
 * Features:
 * - Completely transparent background (zero screen darkening/dimming).
 * - Hold and drag to move the popup anywhere across the screen.
 * - Casper logo in the header.
 * - Shows the 1 to 4 cards picked on the Casper page (cards are added/removed there, not here).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CasperMultiCardNotesDialog(
    cards: List<CasperCard>,
    currentCardIndex: Int,
    onSelectCard: (Int) -> Unit,
    onActiveTextChange: (TextFieldValue) -> Unit,
    onNewStickyNote: () -> Unit,
    recentNotes: List<CasperRecentNote> = emptyList(),
    onOpenRecentNote: (Long) -> Unit = {},
    onRemoveImageAt: (Int) -> Unit,
    onMoveImage: (Int, Int) -> Unit,
    onPasteImage: () -> Unit,
    onImagesReceived: (List<android.net.Uri>) -> Unit,
    onSave: () -> Unit,
    onOpenCard: (Int) -> Unit,
    onClose: () -> Unit,
    onMinimizeToBubble: () -> Unit = {},
    isLockedCategory: Boolean,
    canSave: Boolean,
    isNearLeftEdge: Boolean = false,
    bubbleYPx: Int = 0,
    closeSignal: Int = 0,
    onPopupBounds: (android.graphics.Rect?) -> Unit = {},
    onEditingChanged: (Boolean) -> Unit = {},
    blurSignal: Int = 0,
) {
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val safeIndex = currentCardIndex.coerceIn(0, (cards.size - 1).coerceAtLeast(0))
    val activeCard = cards.getOrNull(safeIndex) ?: CasperCard()

    // Smooth drag offsets for moving the popup anywhere on screen
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    // With more than one card the popup opens on a list; tapping a card opens it.
    // With a single card it opens that card directly.
    var openedFromList by remember { mutableStateOf(false) }
    val showList = cards.size > 1 && !openedFromList

    // Small popup on the card list; wider, proper-size preview once a card is open
    val popupWidthFraction by animateFloatAsState(
        targetValue = if (showList) 0.38f else 0.94f,
        label = "casperPopupWidth"
    )

    // The list opens in the corner next to the bubble / edge tab; an opened card sits in the middle
    // of the screen (and can be dragged). Dragging starts from zero each time the view changes.
    LaunchedEffect(showList) {
        offsetX = 0f
        offsetY = 0f
    }
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val listPanelHeightDp = 64 + cards.size * 44
    val listTopPad = with(density) { bubbleYPx.toDp() }
        .coerceIn(24.dp, (screenHeightDp - listPanelHeightDp - 24).dp.coerceAtLeast(24.dp))

    // Resizing from the bottom corners scales the WHOLE window (content included), so nothing is cropped.
    // The card is always laid out at its natural size; windowScale only shrinks or enlarges how it is drawn.
    var windowScale by remember { mutableStateOf(1f) }
    var cardSize by remember { mutableStateOf(IntSize.Zero) } // natural (unscaled) layout size
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val minWpx = with(density) { 250.dp.toPx() }
    val maxWpx = with(density) { (screenWidthDp * 0.98f).dp.toPx() }
    val maxHpx = with(density) { (screenHeightDp - 40).dp.toPx() }
    val minWindowScale = 0.45f

    // growLeft = true for the bottom-left corner, false for the bottom-right one.
    // The card is centred, so moving one edge also moves the centre by half of the change.
    // Drag amounts arrive in the card's own (already scaled) coordinates, so they are converted to screen pixels first.
    fun resizeBy(dxLocal: Float, dyLocal: Float, growLeft: Boolean) {
        val nw = cardSize.width.toFloat()
        val nh = cardSize.height.toFloat()
        if (nw <= 0f || nh <= 0f) return
        val dx = dxLocal * windowScale
        val dy = dyLocal * windowScale
        val w0 = nw * windowScale
        val h0 = nh * windowScale
        val maxScale = minOf(maxWpx / nw, maxHpx / nh).coerceIn(minWindowScale, 1.3f)
        val scaleFromW = (if (growLeft) w0 - dx else w0 + dx) / nw
        val scaleFromH = (h0 + dy) / nh
        val s1 = ((scaleFromW + scaleFromH) / 2f).coerceIn(minWindowScale, maxScale)
        val w1 = nw * s1
        val h1 = nh * s1
        offsetX += if (growLeft) -(w1 - w0) / 2f else (w1 - w0) / 2f
        offsetY += (h1 - h0) / 2f
        windowScale = s1
    }
    val appliedScale = if (showList) 1f else windowScale
    var entered by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var seenClose by remember { mutableIntStateOf(closeSignal) }
    LaunchedEffect(Unit) { entered = true }
    LaunchedEffect(closeSignal) {
        if (closeSignal != seenClose) {
            seenClose = closeSignal
            closing = true
        }
    }
    LaunchedEffect(closing) {
        if (closing) {
            // Snap back to the edge tab promptly; 320 ms felt like the tab was late to return.
            kotlinx.coroutines.delay(200)
            onClose()
        }
    }
    fun beginClose() { closing = true }
    val enterSlide by animateFloatAsState(
        targetValue = if (!entered || closing) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "casperEnter",
    )
    val slidePx = with(density) { screenWidthDp.dp.toPx() }

    // Tells the service where the open note is, so its window can shrink to just the note. Everything outside the note
    // then belongs to the app underneath, which lets you scroll the page behind the popup.
    var editing by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(editing) { onEditingChanged(editing) }
    LaunchedEffect(blurSignal) { if (blurSignal > 0) focusManager.clearFocus(force = true) }
    val noteSettled = !showList && entered && !closing && enterSlide == 0f
    LaunchedEffect(noteSettled, editing, cardSize, boxSize, offsetX, offsetY, appliedScale) {
        if (noteSettled && !editing && cardSize != IntSize.Zero && boxSize != IntSize.Zero) {
            val halfW = cardSize.width * appliedScale / 2f
            val halfH = cardSize.height * appliedScale / 2f
            val cx = boxSize.width / 2f + offsetX
            val cy = boxSize.height / 2f + offsetY
            onPopupBounds(
                android.graphics.Rect(
                    (cx - halfW).roundToInt(), (cy - halfH).roundToInt(),
                    (cx + halfW).roundToInt(), (cy + halfH).roundToInt(),
                ),
            )
        } else {
            onPopupBounds(null)
        }
    }

    // Outer container: COMPLETELY TRANSPARENT (no darkening)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .background(Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                // The small list closes when you tap outside it. An open note stays until X is pressed;
                // while typing, a tap outside only puts the keyboard away so the page behind can be used again.
                onClick = { if (showList) beginClose() else if (editing) focusManager.clearFocus(force = true) }
            ),
        contentAlignment = Alignment.Center
    ) {
        val cs = MaterialTheme.colorScheme
        Card(
            modifier = Modifier
                .align(
                    if (showList) {
                        if (isNearLeftEdge) Alignment.TopStart else Alignment.TopEnd
                    } else Alignment.Center
                )
                .then(
                    if (showList) {
                        Modifier.padding(
                            top = listTopPad,
                            start = if (isNearLeftEdge) 10.dp else 0.dp,
                            end = if (isNearLeftEdge) 0.dp else 10.dp
                        )
                    } else Modifier
                )
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .graphicsLayer {
                    scaleX = appliedScale
                    scaleY = appliedScale
                    translationX = enterSlide * if (isNearLeftEdge) -slidePx else slidePx
                    alpha = 1f - enterSlide * 0.2f
                }
                .fillMaxWidth(popupWidthFraction)
                .heightIn(max = 580.dp)
                .wrapContentHeight()
                .animateContentSize()
                .onSizeChanged { cardSize = it }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp)
        ) {
            Box {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            ) {
                // Drag handle pill at the top (detects drag gestures)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                offsetX = (offsetX + dragAmount.x * appliedScale).coerceIn(-450f, 450f)
                                offsetY = (offsetY + dragAmount.y * appliedScale).coerceIn(-850f, 850f)
                            }
                        }
                        .padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(cs.onSurfaceVariant.copy(alpha = 0.35f))
                    )
                }

                // Top Header Row: Casper Logo + Card Title + Card Nav + Actions (shown when viewing a card)
                if (!showList) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    offsetX = (offsetX + dragAmount.x * appliedScale).coerceIn(-450f, 450f)
                                    offsetY = (offsetY + dragAmount.y * appliedScale).coerceIn(-850f, 850f)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Back to the card list (only when there is a list to go back to)
                            if (cards.size > 1) {
                                com.recall.app.ui.components.RecallBackButton(onClick = { openedFromList = false })
                            }

                            // Casper Logo in header
                            Image(
                                painter = painterResource(R.drawable.ic_echo_sparkle),
                                contentDescription = "Echo",
                                modifier = Modifier.size(20.dp)
                            )

                            Text(
                                text = activeCard.title.ifBlank { "Echo" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Card switcher & quick action buttons
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // The latest saved notes as small circles; tapping one opens that note here
                            if (activeCard.type == CasperCardType.STICKY_NOTE) {
                                recentNotes.forEach { note ->
                                    val current = note.id == activeCard.id
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { onOpenRecentNote(note.id) }
                                            .semantics { contentDescription = "Open saved note ${note.letter}" },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(if (current) cs.primary else cs.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                note.letter,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (current) cs.onPrimary else cs.onPrimaryContainer,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            // New sticky note: saves the current note and opens a blank one
                            if (activeCard.type == CasperCardType.STICKY_NOTE) {
                                IconButton(
                                    onClick = onNewStickyNote,
                                    enabled = canSave,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(if (canSave) cs.primaryContainer else cs.surfaceContainer)
                                ) {
                                    Icon(
                                        Icons.Outlined.Add,
                                        contentDescription = "New sticky note",
                                        tint = if (canSave) cs.onPrimaryContainer else cs.onSurfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Minimize to floating ball (preserves in-progress draft)
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus(force = true)
                                    onMinimizeToBubble()
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(cs.surfaceContainerHigh)
                            ) {
                                Icon(
                                    Icons.Outlined.BubbleChart,
                                    contentDescription = "Minimize to floating ball",
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Close Dialog Button
                            IconButton(
                                onClick = { beginClose() },
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(cs.surfaceContainerHigh)
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Close",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                if (showList) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        cards.forEachIndexed { idx, card ->
                            val tint = card.category?.tint ?: cs.primary
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cs.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (card.type == CasperCardType.STICKY_NOTE) {
                                            // The sticky note opens right here
                                            onSelectCard(idx)
                                            openedFromList = true
                                        } else {
                                            // Everything else opens as the normal in-app screen in a floating window
                                            onOpenCard(idx)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(tint.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(getCardIcon(card), contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
                                    }
                                    Text(
                                        text = card.title,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Main Body: StickyComposer OR Library Card View
                    val bodyMinHeight = 120.dp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                    ) {
                        if (activeCard.type == CasperCardType.STICKY_NOTE) {
                            // Sticky Note Composer
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                StickyComposer(
                                    value = activeCard.text,
                                    onValueChange = onActiveTextChange,
                                    onSave = onSave,
                                    canSave = canSave,
                                    imageFiles = activeCard.imageFiles,
                                    onRemoveImageAt = onRemoveImageAt,
                                    onMoveImage = onMoveImage,
                                    onPasteImage = onPasteImage,
                                    onImagesReceived = onImagesReceived,
                                    placeholder = "Jot down a note…",
                                    minHeight = bodyMinHeight,
                                    // A long note scrolls inside its box, so added images and Save never get pushed out of the window.
                                    maxTextHeight = if (activeCard.imageFiles.isEmpty()) 300.dp else 200.dp,
                                    // Smaller image previews in the floating window so they take less room.
                                    imagePreviewSize = 72.dp,
                                    onFocusChange = { editing = it },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Copy button (only when there is text)
                                if (activeCard.text.text.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = {
                                                clipboardManager.setText(AnnotatedString(activeCard.text.text))
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Resize grips on the two bottom corners (open card only)
            if (!showList) {
                CasperResizeGrip(
                    onDrag = { dx, dy -> resizeBy(dx, dy, growLeft = true) },
                    mirrored = true,
                    windowScale = windowScale,
                    modifier = Modifier.align(Alignment.BottomStart)
                )
                CasperResizeGrip(
                    onDrag = { dx, dy -> resizeBy(dx, dy, growLeft = false) },
                    mirrored = false,
                    windowScale = windowScale,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
            }
        }

    }
}

/** Small diagonal grip in a bottom corner of the popup; drag it to resize the window. */
@Composable
private fun CasperResizeGrip(
    onDrag: (dx: Float, dy: Float) -> Unit,
    mirrored: Boolean,
    windowScale: Float,
    modifier: Modifier = Modifier
) {
    val gripColor = RecallTextSecondary.copy(alpha = 0.55f)
    // The window is drawn scaled, so the grip is made larger in its own units to keep the same touch size on screen
    val gripSize = (32f / windowScale).coerceIn(32f, 72f)
    Canvas(
        modifier = modifier
            .size(gripSize.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        val pad = 8.dp.toPx()
        for (i in 0..1) {
            val d = pad + i * 5.dp.toPx()
            if (mirrored) {
                drawLine(gripColor, Offset(d, h - pad), Offset(pad, h - d), stroke, StrokeCap.Round)
            } else {
                drawLine(gripColor, Offset(w - d, h - pad), Offset(w - pad, h - d), stroke, StrokeCap.Round)
            }
        }
    }
}

/**
 * Returns the corresponding icon for a card based on its type and attributes.
 */
fun getCardIcon(card: CasperCard): ImageVector {
    return when {
        card.key == CasperPreferences.DOCUMENTS_KEY -> Icons.Outlined.FolderOpen
        card.key == CasperPreferences.COMMITMENTS_KEY -> Icons.Outlined.EventRepeat
        card.key == CasperPreferences.CAPTURES_KEY -> Icons.Outlined.PhotoLibrary
        card.key == CasperPreferences.YOUR_CARDS_KEY -> Icons.Outlined.CreditCard
        card.type == CasperCardType.STICKY_NOTE -> Icons.Outlined.NoteAlt
        card.type == CasperCardType.CUSTOM_LIBRARY -> customCardIcon(card.iconId.orEmpty())
        card.type == CasperCardType.LIBRARY_CATEGORY -> getCategoryIcon(card.category)
        card.type == CasperCardType.DOCUMENTS -> Icons.Outlined.FolderOpen
        else -> Icons.Outlined.FolderOpen
    }
}

/**
 * Maps a RecallCategory to its primary outlined icon.
 */
fun getCategoryIcon(category: RecallCategory?): ImageVector {
    return when (category) {
        RecallCategory.Passwords -> Icons.Outlined.Key
        RecallCategory.Receipts -> Icons.Outlined.Receipt
        RecallCategory.Warranties -> Icons.Outlined.VerifiedUser
        RecallCategory.Subscriptions -> Icons.Outlined.Autorenew
        RecallCategory.Files -> Icons.Outlined.Folder
        RecallCategory.Screenshots -> Icons.Outlined.PhotoCamera
        RecallCategory.TemporaryClick -> Icons.Outlined.TouchApp
        RecallCategory.Reminders -> Icons.Outlined.NotificationsActive
        null -> Icons.Outlined.Category
    }
}

/**
 * Backward compatibility wrapper for single-card callers.
 */
@Composable
fun CasperStickyNotesDialog(
    activeText: TextFieldValue,
    onActiveTextChange: (TextFieldValue) -> Unit,
    imageFiles: List<File>,
    onRemoveImageAt: (Int) -> Unit,
    onMoveImage: (Int, Int) -> Unit,
    onPasteImage: () -> Unit,
    onImagesReceived: (List<android.net.Uri>) -> Unit,
    onSave: () -> Unit,
    onNewNote: () -> Unit,
    onClose: () -> Unit,
    isLockedCategory: Boolean,
    canSave: Boolean
) {
    val singleCard = remember(activeText, imageFiles) {
        listOf(CasperCard(id = null, text = activeText, imageFiles = imageFiles))
    }
    CasperMultiCardNotesDialog(
        cards = singleCard,
        currentCardIndex = 0,
        onSelectCard = {},
        onActiveTextChange = onActiveTextChange,
        onNewStickyNote = onNewNote,
        onRemoveImageAt = onRemoveImageAt,
        onMoveImage = onMoveImage,
        onPasteImage = onPasteImage,
        onImagesReceived = onImagesReceived,
        onSave = onSave,
        onOpenCard = {},
        onClose = onClose,
        isLockedCategory = isLockedCategory,
        canSave = canSave
    )
}
