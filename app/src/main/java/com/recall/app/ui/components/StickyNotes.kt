package com.recall.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import android.net.Uri
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import com.recall.app.ui.util.StickyListFormatter
import com.recall.app.ui.util.StickyTextFormatter
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.ViewCompat
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.recall.app.RecallApplication
import java.io.File
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.local.MemoryEntity
import com.recall.app.ui.theme.readableContentColor

/**
 * Dark sticky papers: a very dark tinted wash with one muted [accent] used for the border, pin, icons and time.
 * [ink] is near-white with a hint of the accent, checked against both ends of the wash.
 */
class StickyTone(val paper: Color, val accent: Color, end: Color? = null) {
    /** Far end of the paper's wash; defaults to a darker shade of [paper]. */
    val end: Color = end ?: paper.copy(red = paper.red * .80f, green = paper.green * .80f, blue = paper.blue * .80f)
    private val endpoints = listOf(paper, this.end)
    val ink = readableContentColor(endpoints, lerp(Color.White, accent, .14f))
    val wash = Brush.linearGradient(endpoints)
    fun foreground(preferred: Color, minimum: Float = 4.5f) = readableContentColor(endpoints, preferred, minimum)
}

/** Accent for selection badge and active chips on the notes screens, matching app theme. */
val StickyAccent: Color
    @Composable
    get() = com.recall.app.ui.theme.RecallAccent

/**
 * Remembers the colour the next note will get, so the note-entry box and the Home prompt draw in the right colour on
 * their very first frame instead of flashing a default and then animating to it. 0 means not known yet.
 */
object StickyToneCache {
    @Volatile var nextNoteId: Long = 0L
}

/** Vibrant Material You Expressive Dark sticky note palettes: luminous multi-hue tonal washes with crisp contrast. */
private val StickyTones = listOf(
    StickyTone(Color(0xFF34214A), Color(0xFFDDA8FF), Color(0xFF231634)), // electric plum
    StickyTone(Color(0xFF431E2E), Color(0xFFFF96B6), Color(0xFF2D1420)), // berry rose
    StickyTone(Color(0xFF143C3A), Color(0xFF69EBDB), Color(0xFF0E2A29)), // luminous teal
    StickyTone(Color(0xFF3E2D16), Color(0xFFFFCF70), Color(0xFF2A1F0F)), // warm amber
    StickyTone(Color(0xFF1D3058), Color(0xFF8EB8FF), Color(0xFF14213F)), // cobalt sky
    StickyTone(Color(0xFF24344D), Color(0xFF8CE0FF), Color(0xFF182438)), // glacier blue
    StickyTone(Color(0xFF163D2E), Color(0xFF64EBB5), Color(0xFF0F2A20)), // vivid emerald
    StickyTone(Color(0xFF452024), Color(0xFFFF928E), Color(0xFF2F1518)), // bright coral
    StickyTone(Color(0xFF272454), Color(0xFFA7AEFF), Color(0xFF1B193C)), // periwinkle indigo
    StickyTone(Color(0xFF2B3818), Color(0xFFC2F06B), Color(0xFF1E2711)), // fresh lime
)

fun stickyToneFor(id: Long): StickyTone = StickyTones[(id.mod(StickyTones.size.toLong())).toInt()]

/** The cobalt-sky sticky paper (luminous navy wash, electric blue accent). The widget and its pop-up always use this one. */
val StickyMidnightTone: StickyTone get() = StickyTones[4]
/** Fallback paper for the note-entry box and the Home prompt; the real composer wears the colour its next note will get. */
private val ComposerTone = StickyTone(Color(0xFF143C3A), Color(0xFF69EBDB), Color(0xFF0E2A29))
private val StickyShape = RoundedCornerShape(28.dp)
private val StickyCardShape = RoundedCornerShape(26.dp)

fun highlightMatches(
    text: String,
    query: String,
    normalColor: Color,
    highlightTextColor: Color,
    highlightBgColor: Color,
): AnnotatedString {
    if (query.isBlank() || text.isBlank()) {
        return AnnotatedString(text, spanStyles = listOf(AnnotatedString.Range(SpanStyle(color = normalColor), 0, text.length)))
    }
    val terms = query.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
    val builder = AnnotatedString.Builder(text)
    builder.addStyle(SpanStyle(color = normalColor), 0, text.length)

    for (term in terms) {
        var index = text.indexOf(term, ignoreCase = true)
        while (index >= 0) {
            builder.addStyle(
                SpanStyle(
                    color = highlightTextColor,
                    background = highlightBgColor.copy(alpha = 0.35f),
                    fontWeight = FontWeight.Bold
                ),
                index,
                index + term.length
            )
            index = text.indexOf(term, index + term.length, ignoreCase = true)
        }
    }
    return builder.toAnnotatedString()
}


/**
 * Lets the keyboard (Gboard clipboard, stickers, GIFs, screenshots) insert images into the note.
 * The older BasicTextField(value, onValueChange) ignores Modifier.contentReceiver, so the keyboard saw no accepted
 * types and said "current application does not support image pasting here". This tells the keyboard that images are
 * accepted and hands the picked image to [onImages]. Wrap the text field with it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun KeyboardImageInput(onImages: ((List<Uri>) -> Unit)?, content: @Composable () -> Unit) {
    if (onImages == null) { content(); return }
    val latest = rememberUpdatedState(onImages)
    val lastDelivery = remember { longArrayOf(0L) }
    val lastUri = remember { arrayOfNulls<Uri>(1) }
    // Holds the last picked image so its temporary read permission is not released while the app copies it.
    val keepAlive = remember { arrayOfNulls<Any>(1) }
    val interceptor = remember {
        PlatformTextInputInterceptor { request, nextHandler ->
            nextHandler.startInputMethod(object : PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                    val base = request.createInputConnection(outAttributes)
                    EditorInfoCompat.setContentMimeTypes(
                        outAttributes,
                        arrayOf("image/png", "image/jpeg", "image/webp", "image/gif", "image/*"),
                    )
                    return InputConnectionCompat.createWrapper(base, outAttributes) { info, flags, _ ->
                        val needsPermission = android.os.Build.VERSION.SDK_INT >= 25 &&
                            (flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0
                        if (needsPermission) {
                            try { info.requestPermission() } catch (_: Exception) { return@createWrapper false }
                        }
                        val uri = info.contentUri
                        val now = System.currentTimeMillis()
                        // Ignore the same image arriving twice in a row (keyboard retry or a second paste path).
                        if (uri == lastUri[0] && now - lastDelivery[0] < 1500L) return@createWrapper true
                        lastUri[0] = uri
                        keepAlive[0] = info
                        lastDelivery[0] = now
                        latest.value(listOf(uri))
                        true
                    }
                }
            })
        }
    }
    InterceptPlatformTextInput(interceptor, content)
}

/** Type-and-save sticky note with TextFieldValue for selection-aware list formatting. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickyComposer(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Jot down an idea…",
    minHeight: Dp = 120.dp,
    focusRequester: FocusRequester? = null,
    trailing: @Composable (() -> Unit)? = null,
    canSave: Boolean = value.text.isNotBlank(),
    imageFile: File? = null,
    imageFiles: List<File> = listOfNotNull(imageFile),
    onImageClick: ((Int) -> Unit)? = null,
    onRemoveImage: (() -> Unit)? = null,
    onRemoveImageAt: ((Int) -> Unit)? = onRemoveImage?.let { cb -> { _ -> cb() } },
    onMoveImage: ((Int, Int) -> Unit)? = null,
    onAddImage: (() -> Unit)? = null,
    onPasteImage: (() -> Unit)? = null,
    onTakePhoto: (() -> Unit)? = null,
    onImagesReceived: ((List<Uri>) -> Unit)? = null,
    imageActionsEnabled: Boolean = true,
    tone: StickyTone = ComposerTone,
    animateTone: Boolean = true,
    compactUntilActive: Boolean = false,
    animateEntrance: Boolean = false,
    maxTextHeight: Dp = Dp.Unspecified,
    imagePreviewSize: Dp = 112.dp,
    onFocusChange: ((Boolean) -> Unit)? = null,
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val view = LocalView.current
    val currentOnImagesReceived by rememberUpdatedState(onImagesReceived)

    DisposableEffect(view, currentOnImagesReceived) {
        if (currentOnImagesReceived != null) {
            val mimeTypes = arrayOf("image/*", "image/png", "image/jpeg", "image/webp", "image/gif")
            ViewCompat.setOnReceiveContentListener(view, mimeTypes) { _, payload ->
                val split = payload.partition { item ->
                    item.uri != null && (
                        context.contentResolver.getType(item.uri)?.startsWith("image/") == true ||
                        payload.clip.description.hasMimeType("image/*")
                    )
                }
                val imagePayload = split.first
                val remaining = split.second
                val uris = mutableListOf<Uri>()
                if (imagePayload != null) {
                    val clip = imagePayload.clip
                    for (i in 0 until clip.itemCount) {
                        val itemUri = clip.getItemAt(i).uri
                        if (itemUri != null) uris.add(itemUri)
                    }
                }
                if (uris.isNotEmpty()) {
                    currentOnImagesReceived?.invoke(uris)
                }
                remaining
            }
        }
        onDispose {
            if (currentOnImagesReceived != null) {
                ViewCompat.setOnReceiveContentListener(view, null, null)
            }
        }
    }

    var showPhotoSheet by remember { mutableStateOf(false) }
    val toneSpec = if (animateTone) {
        spring<Color>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
    } else snap<Color>()
    val paper by animateColorAsState(tone.paper, toneSpec, label = "stickyPaper")
    val ink by animateColorAsState(tone.ink, toneSpec, label = "stickyInk")
    val accent by animateColorAsState(tone.accent, toneSpec, label = "stickyAccent")
    val end by animateColorAsState(tone.end, toneSpec, label = "stickyEnd")
    val wash = Brush.linearGradient(listOf(paper, end))
    val settle = remember { Animatable(0f) }
    val firstColour = remember { booleanArrayOf(true) }
    // Opening an existing note: the sheet rises and fades in, then its options pop in one after another (see StickyRevealItem).
    val entrance = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(Unit) { if (animateEntrance) entrance.animateTo(1f, spring(dampingRatio = .82f, stiffness = 320f)) }
    var focused by remember { mutableStateOf(false) }
    val active = !compactUntilActive || focused || value.text.isNotBlank() || imageFiles.isNotEmpty()
    LaunchedEffect(tone.paper) {
        if (firstColour[0]) { firstColour[0] = false; return@LaunchedEffect }
        if (!animateTone) return@LaunchedEffect
        settle.snapTo(1f)
        settle.animateTo(0f, spring(dampingRatio = .5f, stiffness = 260f))
    }

    val contentReceiverModifier = if (onImagesReceived != null) {
        Modifier.contentReceiver(object : ReceiveContentListener {
            override fun onReceive(transferableContent: TransferableContent): TransferableContent? {
                val clipData = transferableContent.clipEntry.clipData
                val uris = mutableListOf<Uri>()
                for (i in 0 until clipData.itemCount) {
                    val item = clipData.getItemAt(i)
                    val uri = item.uri
                    if (uri != null) {
                        val mime = context.contentResolver.getType(uri).orEmpty()
                        if (mime.startsWith("image/") || clipData.description.hasMimeType("image/*")) {
                            uris.add(uri)
                        }
                    }
                }
                if (uris.isNotEmpty()) {
                    onImagesReceived(uris)
                    return transferableContent.consume { item -> item.uri in uris }
                }
                return transferableContent
            }
        })
    } else Modifier

    val lines = remember(value.text) { value.text.split('\n') }
    val lineOffsets = remember(lines) { StickyListFormatter.computeLineOffsets(lines) }
    val currentLineIdx = remember(value.selection.min, lineOffsets, lines) {
        StickyListFormatter.findLineIndex(value.selection.min, lineOffsets, lines)
    }
    val currentLine = lines.getOrElse(currentLineIdx) { "" }

    val isCurrentLineChecklist = remember(currentLine) { StickyListFormatter.isChecklistLine(currentLine) }
    val isCurrentLineBullet = remember(currentLine) { StickyListFormatter.isBulletLine(currentLine) }
    val isCurrentLineNumbered = remember(currentLine) { StickyListFormatter.isNumberLine(currentLine) }
    val isCurrentLineHeading = remember(currentLine) { currentLine.startsWith("#") }

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cursorBringIntoView = remember { BringIntoViewRequester() }
    // Keep the caret visible while typing: as the note grows, scroll so the line being written is never hidden
    // behind the keyboard. Also re-checks while the keyboard slides up or changes height (imeBottom is a key).
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(value.text, value.selection, textLayoutResult, focused, imeBottom) {
        val layout = textLayoutResult ?: return@LaunchedEffect
        if (!focused) return@LaunchedEffect
        // Wait for the new text to be laid out and the parent to resize before asking it to scroll.
        androidx.compose.runtime.withFrameNanos { }
        val max = layout.layoutInput.text.length
        val rect = runCatching { layout.getCursorRect(value.selection.end.coerceIn(0, max)) }.getOrNull() ?: return@LaunchedEffect
        // Extra room below the caret (about one more line) so the line being typed is not flush with the keyboard.
        cursorBringIntoView.bringIntoView(rect.copy(top = rect.top - 8f, bottom = rect.bottom + 72f))
    }

    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                val rise = 1f - entrance.value
                alpha = entrance.value.coerceIn(0f, 1f)
                rotationZ = settle.value * -1.6f
                translationY = settle.value * 10.dp.toPx() + rise * 28.dp.toPx()
                val scale = (1f - settle.value * .03f) * (1f - rise * .04f)
                scaleX = scale
                scaleY = scale
            }
            .clip(StickyShape)
            .background(wash, StickyShape)
            .padding(
                start = if (active) 18.dp else 0.dp,
                end = if (active) 12.dp else 0.dp,
                top = if (active) 16.dp else 0.dp,
                bottom = if (active) 10.dp else 0.dp,
            ),
    ) {
        KeyboardImageInput(onImagesReceived) {
        Box(
            Modifier
                .fillMaxWidth()
                .animateContentSize()
                .heightIn(min = if (active) minHeight else 52.dp, max = if (active && maxTextHeight != Dp.Unspecified) maxTextHeight else Dp.Infinity)
                // With a height limit (floating window) a long note scrolls inside, so the images and the toolbar below stay in view.
                .then(if (maxTextHeight != Dp.Unspecified) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(if (active) androidx.compose.foundation.layout.PaddingValues(0.dp) else androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
            contentAlignment = if (active) Alignment.TopStart else Alignment.CenterStart,
        ) {
            if (value.text.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = readableContentColor(paper, ink.copy(alpha = .7f)))
            BasicTextField(
                value = value,
                onValueChange = { next ->
                    val handled = StickyListFormatter.handleTextChange(value, next)
                    onValueChange(handled)
                },
                onTextLayout = { textLayoutResult = it },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink, fontSize = 17.sp, lineHeight = 24.sp),
                cursorBrush = SolidColor(ink),
                visualTransformation = StickyTextFormatter.StickyRichTextVisualTransformation(ink = ink, accent = accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(cursorBringIntoView)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged {
                        focused = it.isFocused
                        onFocusChange?.invoke(it.isFocused)
                    }
                    .then(contentReceiverModifier)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                            val handled = StickyListFormatter.handleEnter(value)
                            if (handled != null) {
                                onValueChange(handled)
                                true
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    },
            )

            val layout = textLayoutResult
            if (layout != null) {
                val density = LocalDensity.current
                lines.forEachIndexed { lineIdx, line ->
                    if (StickyListFormatter.isChecklistLine(line)) {
                        val isChecked = StickyListFormatter.isChecklistChecked(line)
                        val lineStartOffset = lineOffsets[lineIdx]
                        val safeOffset = lineStartOffset.coerceIn(0, layout.layoutInput.text.length)
                        val visualLine = layout.getLineForOffset(safeOffset)
                        val lineTopPx = layout.getLineTop(visualLine)
                        val lineBottomPx = layout.getLineBottom(visualLine)
                        val lineHeightPx = lineBottomPx - lineTopPx

                        val topDp = with(density) { lineTopPx.toDp() }
                        val heightDp = with(density) { lineHeightPx.toDp() }

                        Box(
                            modifier = Modifier
                                .offset(x = 0.dp, y = topDp)
                                .size(width = 24.dp, height = heightDp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Checkbox,
                                ) {
                                    val toggled = StickyListFormatter.toggleCheckboxAtLine(value, lineIdx)
                                    onValueChange(toggled)
                                },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Icon(
                                imageVector = if (isChecked) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                contentDescription = if (isChecked) "Mark incomplete" else "Mark complete",
                                tint = if (isChecked) accent else ink.copy(alpha = 0.65f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
        }
        if (imageFiles.isNotEmpty()) {
            var draggingIndex by remember { mutableStateOf<Int?>(null) }
            var dragOffsetXPx by remember { mutableStateOf(0f) }
            var heldImage by remember { mutableStateOf<File?>(null) }
            val density = LocalDensity.current
            val itemWidthPx = remember(density, imagePreviewSize) { with(density) { (imagePreviewSize + 8.dp).toPx() } }

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(imageFiles, key = { _, file -> file.absolutePath }) { index, file ->
                    val isDragging = draggingIndex == index
                    val dragModifier = if (imageFiles.size > 1 && onMoveImage != null) {
                        Modifier.pointerInput(imageFiles.size, index) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingIndex = index
                                    dragOffsetXPx = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val currentIdx = draggingIndex ?: return@detectDragGesturesAfterLongPress
                                    dragOffsetXPx += dragAmount.x
                                    val threshold = itemWidthPx * 0.55f
                                    if (dragOffsetXPx > threshold && currentIdx < imageFiles.size - 1) {
                                        onMoveImage(currentIdx, currentIdx + 1)
                                        draggingIndex = currentIdx + 1
                                        dragOffsetXPx -= itemWidthPx
                                    } else if (dragOffsetXPx < -threshold && currentIdx > 0) {
                                        onMoveImage(currentIdx, currentIdx - 1)
                                        draggingIndex = currentIdx - 1
                                        dragOffsetXPx += itemWidthPx
                                    }
                                },
                                onDragEnd = {
                                    draggingIndex = null
                                    dragOffsetXPx = 0f
                                },
                                onDragCancel = {
                                    draggingIndex = null
                                    dragOffsetXPx = 0f
                                }
                            )
                        }
                    } else Modifier

                    Box(
                        Modifier
                            .size(imagePreviewSize)
                            .zIndex(if (isDragging) 10f else 1f)
                            .graphicsLayer {
                                translationX = if (isDragging) dragOffsetXPx else 0f
                                scaleX = if (isDragging) 1.08f else 1f
                                scaleY = if (isDragging) 1.08f else 1f
                                shadowElevation = if (isDragging) 12.dp.toPx() else 0f
                            }
                            .then(dragModifier)
                            .clip(RoundedCornerShape(12.dp))
                            .background(end.copy(alpha = 0.55f))
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onImageClick?.invoke(index) },
                                onLongClick = { heldImage = file },
                            )
                    ) {
                        AsyncImage(
                            model = file,
                            contentDescription = "Image ${index + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (imageFiles.size > 1 && onMoveImage != null) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = 2.dp, vertical = 1.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (index > 0) {
                                    IconButton(
                                        onClick = { onMoveImage(index, index - 1) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Move left", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    Spacer(Modifier.size(24.dp))
                                }
                                Text("${index + 1}/${imageFiles.size}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                if (index < imageFiles.size - 1) {
                                    IconButton(
                                        onClick = { onMoveImage(index, index + 1) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, "Move right", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    Spacer(Modifier.size(24.dp))
                                }
                            }
                        }
                        if (onRemoveImageAt != null) {
                            IconButton(
                                onClick = { onRemoveImageAt(index) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(26.dp)
                                    .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                            ) {
                                Icon(Icons.Outlined.Close, "Remove image", tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
            heldImage?.let { file -> StickyImageActionDialog(file) { heldImage = null } }
        }
        val optionsState = remember { MutableTransitionState(false) }
        optionsState.targetState = active
        AnimatedVisibility(
            visibleState = optionsState,
            enter = expandVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
            exit = shrinkVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) +
                fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
        ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StickyRevealItem(0) { StickyToolbarButton(
                    icon = Icons.Outlined.CheckBox,
                    contentDescription = "Checklist",
                    isActive = isCurrentLineChecklist,
                    accent = accent,
                    onClick = {
                        onValueChange(StickyListFormatter.toggleChecklist(value))
                    }
                ) }
                StickyRevealItem(1) { StickyToolbarButton(
                    icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                    contentDescription = "Bulleted list",
                    isActive = isCurrentLineBullet,
                    accent = accent,
                    onClick = {
                        onValueChange(StickyListFormatter.toggleBulletList(value))
                    }
                ) }
                StickyRevealItem(2) { StickyToolbarButton(
                    icon = Icons.Outlined.FormatListNumbered,
                    contentDescription = "Numbered list",
                    isActive = isCurrentLineNumbered,
                    accent = accent,
                    onClick = {
                        onValueChange(StickyListFormatter.toggleNumberedList(value))
                    }
                ) }
                StickyRevealItem(3) { StickyToolbarButton(
                    icon = Icons.Outlined.Title,
                    contentDescription = "Heading",
                    isActive = isCurrentLineHeading,
                    accent = accent,
                    onClick = {
                        val updated = StickyTextFormatter.applyHeading(value)
                        onValueChange(updated)
                    }
                ) }
                if (onAddImage != null || onTakePhoto != null) StickyRevealItem(4) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.22f))
                            .clickable(
                                enabled = imageActionsEnabled,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = {
                                    if (onTakePhoto != null) showPhotoSheet = true
                                    else onAddImage?.invoke()
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Image,
                            "Add image to note",
                            tint = accent.copy(alpha = if (imageActionsEnabled) .95f else .35f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                if (trailing != null) StickyRevealItem(5) { trailing() }
            }
            // Expressive tonal Save pill button
            Box(
                Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (canSave) accent else Color.Black.copy(alpha = 0.24f))
                    .clickable(
                        enabled = canSave,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClick = onSave,
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Save",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (canSave) Color(0xFF0A1018) else ink.copy(alpha = 0.42f),
                )
            }
        }
        }
    }
    if (showPhotoSheet) {
        PhotoSourceSheet(
            onDismiss = { showPhotoSheet = false },
            onTakePhoto = { onTakePhoto?.invoke() },
            onChooseGallery = { onAddImage?.invoke() }
        )
    }
}

/**
 * Pops [content] in with a small spring scale and fade, [index] steps after the first item. Used to bring a note's
 * options (list, heading, image, lock, pin ...) in one by one when a note opens, instead of all appearing at once.
 */
@Composable
fun StickyRevealItem(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(90L + index * 55L)
        progress.animateTo(1f, spring(dampingRatio = .6f, stiffness = 420f))
    }
    Box(
        modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            val scale = .55f + .45f * p
            scaleX = scale
            scaleY = scale
            translationY = (1f - p) * 8.dp.toPx()
        },
    ) { content() }
}

@Composable
private fun StickyToolbarButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) accent else Color.Black.copy(alpha = 0.22f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) Color(0xFF0A1018) else accent.copy(alpha = 0.88f),
            modifier = Modifier.size(19.dp),
        )
    }
}

/** String-based overload for backwards compatibility. */
@Composable
fun StickyComposer(
    text: String,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Jot down an idea…",
    minHeight: Dp = 120.dp,
    focusRequester: FocusRequester? = null,
    trailing: @Composable (() -> Unit)? = null,
    canSave: Boolean = text.isNotBlank(),
    imageFile: File? = null,
    imageFiles: List<File> = listOfNotNull(imageFile),
    onImageClick: ((Int) -> Unit)? = null,
    onRemoveImage: (() -> Unit)? = null,
    onRemoveImageAt: ((Int) -> Unit)? = onRemoveImage?.let { cb -> { _ -> cb() } },
    onMoveImage: ((Int, Int) -> Unit)? = null,
    onAddImage: (() -> Unit)? = null,
    onPasteImage: (() -> Unit)? = null,
    onTakePhoto: (() -> Unit)? = null,
    onImagesReceived: ((List<Uri>) -> Unit)? = null,
    imageActionsEnabled: Boolean = true,
    tone: StickyTone = ComposerTone,
    animateTone: Boolean = true,
    compactUntilActive: Boolean = false,
    animateEntrance: Boolean = false,
) {
    var textFieldValue by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    if (textFieldValue.text != text) {
        textFieldValue = textFieldValue.copy(text = text, selection = TextRange(text.length))
    }
    StickyComposer(
        value = textFieldValue,
        onValueChange = { next ->
            textFieldValue = next
            onTextChange(next.text)
        },
        onSave = onSave,
        modifier = modifier,
        placeholder = placeholder,
        minHeight = minHeight,
        focusRequester = focusRequester,
        trailing = trailing,
        canSave = canSave,
        imageFile = imageFile,
        imageFiles = imageFiles,
        onImageClick = onImageClick,
        onRemoveImage = onRemoveImage,
        onRemoveImageAt = onRemoveImageAt,
        onMoveImage = onMoveImage,
        onAddImage = onAddImage,
        onPasteImage = onPasteImage,
        onTakePhoto = onTakePhoto,
        onImagesReceived = onImagesReceived,
        imageActionsEnabled = imageActionsEnabled,
        tone = tone,
        animateTone = animateTone,
        compactUntilActive = compactUntilActive,
        animateEntrance = animateEntrance,
    )
}

/** Hold an image on a sticky note: share it or copy it. Looks like the bar shown when a note is held. */
@Composable
fun StickyImageActionDialog(file: File, onDismiss: () -> Unit) {
    val context = LocalContext.current
    StickyImageActionDialog(
        onDismiss = onDismiss,
        onShare = {
            com.recall.app.ui.util.RecallShare.report(
                com.recall.app.ui.util.RecallShare.file(context, file, file.name, null, emptySet()),
                {},
            )
        },
        onCopy = { com.recall.app.ui.util.ClipboardImage.copyFile(context, file) },
    )
}

/** The same bar for a picture that is not a plain file the app can hand out directly (Smart Note pictures). */
@Composable
fun StickyImageActionDialog(onDismiss: () -> Unit, onShare: () -> Unit, onCopy: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        // The dialog window must be edge-to-edge, otherwise it reports no system-bar insets and the bar below sits
        // under the navigation bar (off the bottom of the screen).
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Same as the bar shown when a note is held: no dimming of the page behind it.
        (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setDimAmount(0f)
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            StickyActionBarSurface(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Close, "Close", tint = colors.onSurface)
                    }
                    Text(
                        "Image",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.IconButton(
                        onClick = {
                            onDismiss()
                            onShare()
                        },
                        modifier = Modifier.size(40.dp),
                    ) { Icon(Icons.Outlined.Share, "Share image", tint = colors.onSurface) }
                    androidx.compose.material3.IconButton(
                        onClick = {
                            onCopy()
                            onDismiss()
                        },
                        modifier = Modifier.size(40.dp),
                    ) { Icon(Icons.Outlined.ContentCopy, "Copy image", tint = colors.onSurface) }
                }
            }
        }
    }
}

/**
 * A saved note drawn as a sticky note. [longForm] gives the full-width, untilted version used on Home.
 * Long-press starts selection ([onLongClick]); while [selectionMode] is on, taps should toggle selection.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickyNoteCard(
    memory: MemoryEntity,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    longForm: Boolean = false,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    searchQuery: String = "",
    onTogglePin: (() -> Unit)? = null,
) {
    val tone = stickyToneFor(memory.id)
    val context = LocalContext.current
    val isLocked = memory.locked
    val images = remember(memory.imagePaths, memory.imagePath) { memory.images() }
    val imageFiles = remember(images, isLocked) {
        if (isLocked) emptyList() else images.mapNotNull { path ->
            (context.applicationContext as RecallApplication).memoryRepository.photoFile(path).takeIf { it.isFile }
        }
    }
    val imageFile = imageFiles.firstOrNull()
    var previewIndex by remember { mutableStateOf<Int?>(null) }
    var heldImage by remember { mutableStateOf<File?>(null) }
    // No ripple: the default press overlay washed over the note and tinted it for a moment before the editor opened.
    val pressSource = remember { MutableInteractionSource() }
    val pressed by pressSource.collectIsPressedAsState()
    val pop by animateFloatAsState(
        if (selected) .96f else if (pressed) .98f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "stickySelected",
    )
    val clickModifier = if (onClick != null) {
        Modifier.combinedClickable(interactionSource = pressSource, indication = null, onClick = onClick, onLongClick = onLongClick)
    } else Modifier
    val whenText = remember(memory.updatedAt) {
        android.text.format.DateUtils.getRelativeTimeSpanString(
            memory.updatedAt, System.currentTimeMillis(),
            android.text.format.DateUtils.MINUTE_IN_MILLIS,
            android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }
    // With a photo, the time sits at the bottom of the text column beside it, so there is no empty strip under the note.
    val timeInRow = !isLocked && imageFile != null
    // Notes-grid photo notes follow the sketch: image only, a little text above the photo, or lots of text beside it.
    val imageLayout = remember(memory) { stickyImageLayout(memory) }
    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = pop; scaleY = pop }
            .clip(StickyCardShape)
            .background(tone.wash)
            .then(if (selected) Modifier.border(2.5.dp, tone.accent, StickyCardShape) else Modifier)
            .then(clickModifier),
    ) {
        if (imageLayout != null && imageFile != null) StickyImageNoteBody(
            layout = imageLayout,
            memory = memory,
            tone = tone,
            imageFile = imageFile,
            extraCount = imageFiles.size - 1,
            whenText = whenText,
            searchQuery = searchQuery,
            onTogglePin = onTogglePin,
            onImageClick = { if (selectionMode) onClick?.invoke() else previewIndex = 0 },
            onImageLongClick = { if (selectionMode) onLongClick?.invoke() else heldImage = imageFile },
        ) else Column(
            Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (isLocked) {
                Row(verticalAlignment = Alignment.Top) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(tone.accent.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Locked note",
                                tint = tone.ink,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "Locked note",
                            style = MaterialTheme.typography.titleSmall.copy(lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
                            color = tone.ink
                        )
                    }
                    if (onTogglePin != null || memory.pinned) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .then(if (onTogglePin != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onTogglePin) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (memory.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (memory.pinned) "Unpin note" else "Pin note",
                                tint = if (memory.pinned) tone.accent.copy(alpha = 0.95f) else tone.accent.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(if (memory.pinned) 25f else 0f)
                            )
                        }
                    }
                }
                Text(
                    text = "Tap to authenticate and view",
                    style = MaterialTheme.typography.bodySmall,
                    color = tone.foreground(tone.ink.copy(alpha = .7f))
                )
            } else {
                val body = memory.note?.takeIf { it.isNotBlank() && !memory.title.endsWith("…") }
                val fullNoteText = remember(memory.title, memory.note) {
                    buildString {
                        append(memory.title)
                        if (!memory.note.isNullOrBlank()) {
                            append("\n")
                            append(memory.note)
                        }
                    }
                }
                val checklistProgress = remember(fullNoteText) {
                    StickyListFormatter.parseChecklistProgress(fullNoteText)
                }
                // A photo with only a few words: title, time and photo share one row, so the note is only as tall as
                // the photo instead of leaving an empty band. With real text it keeps the title / text + photo layout.
                val littleText = memory.title.trim().length + (body?.trim()?.length ?: 0) <= LittleTextChars &&
                    body?.contains('\n') != true && !checklistProgress.hasChecklist
                val compactPhoto = imageFile != null && littleText
                val photoWell: @Composable (Dp) -> Unit = { size ->
                    StickyPhotoWell(
                        imageFile = imageFile,
                        extraCount = imageFiles.size - 1,
                        tone = tone,
                        size = size,
                        longForm = longForm,
                        onClick = { if (selectionMode) onClick?.invoke() else previewIndex = 0 },
                        onLongClick = { if (selectionMode) onLongClick?.invoke() else heldImage = imageFile },
                    )
                }
                val titleText = StickyTextFormatter.formatCardText(
                    text = memory.title,
                    searchQuery = searchQuery,
                    ink = tone.ink,
                    paper = tone.paper,
                    accent = tone.accent
                )
                if (compactPhoto) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        // Little text: a small thumbnail, so the note is only a little taller than its title and time.
                        val well = if (maxWidth >= 260.dp) 64.dp else (maxWidth * 0.30f).coerceIn(44.dp, 56.dp)
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                Modifier.weight(1f).heightIn(min = well),
                                verticalArrangement = if (timeInRow) Arrangement.SpaceBetween else Arrangement.Top,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                        Text(
                                            text = titleText,
                                            style = MaterialTheme.typography.titleSmall.copy(lineHeight = 21.sp),
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StickyPinButton(memory.pinned, tone, onTogglePin)
                                    }
                                    if (body != null) {
                                        Text(
                                            text = remember(body, searchQuery, tone) {
                                                StickyTextFormatter.formatCardText(
                                                    text = body,
                                                    searchQuery = searchQuery,
                                                    ink = tone.foreground(tone.ink.copy(alpha = .82f)),
                                                    paper = tone.paper,
                                                    accent = tone.accent
                                                )
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (timeInRow) {
                                    Text(whenText, style = MaterialTheme.typography.labelSmall, color = tone.foreground(tone.accent.copy(alpha = .85f), 3f))
                                }
                            }
                            photoWell(well)
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleSmall.copy(lineHeight = 21.sp),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StickyPinButton(memory.pinned, tone, onTogglePin)
                    }
                    if (checklistProgress.hasChecklist) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (checklistProgress.isAllDone) tone.accent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (checklistProgress.isAllDone) Icons.Filled.CheckCircle else Icons.Outlined.CheckBox,
                                    contentDescription = null,
                                    tint = if (checklistProgress.isAllDone) tone.accent else tone.ink.copy(alpha = 0.85f),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = checklistProgress.displayText(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tone.ink.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                    if (body != null || imageFile != null) {
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val well = when {
                                imageFile == null -> 0.dp
                                longForm -> 128.dp
                                maxWidth >= 260.dp -> 112.dp
                                else -> (maxWidth * 0.36f).coerceIn(52.dp, 72.dp)
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(
                                    Modifier.weight(1f).then(if (timeInRow) Modifier.heightIn(min = well) else Modifier),
                                    verticalArrangement = if (timeInRow) Arrangement.SpaceBetween else Arrangement.Top,
                                ) {
                                    if (body != null) {
                                        val formattedBody = remember(body, searchQuery, tone) {
                                            StickyTextFormatter.formatCardText(
                                                text = body,
                                                searchQuery = searchQuery,
                                                ink = tone.foreground(tone.ink.copy(alpha = .82f)),
                                                paper = tone.paper,
                                                accent = tone.accent
                                            )
                                        }
                                        Text(
                                            text = formattedBody,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = if (longForm) 6 else 5,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    } else if (timeInRow) {
                                        Spacer(Modifier.height(0.dp))
                                    }
                                    if (timeInRow) {
                                        Text(whenText, style = MaterialTheme.typography.labelSmall, color = tone.foreground(tone.accent.copy(alpha = .85f), 3f))
                                    }
                                }
                                if (imageFile != null) photoWell(well)
                            }
                        }
                    }
                }
            }
            if (!timeInRow) {
                Text(whenText, style = MaterialTheme.typography.labelSmall, color = tone.foreground(tone.accent.copy(alpha = .85f), 3f))
            }
        }
        if (selected) Box(
            Modifier.align(Alignment.BottomEnd).padding(10.dp).size(24.dp).background(StickyAccent, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Check, "Selected", tint = com.recall.app.ui.theme.RecallOnAccent, modifier = Modifier.size(16.dp)) }
    }
    val openAt = previewIndex
    if (openAt != null && openAt in imageFiles.indices) {
        MultiImagePreviewDialog(
            images = imageFiles,
            initialIndex = openAt,
            title = "Note image",
            onDismiss = { previewIndex = null },
        )
    }
    heldImage?.let { file -> StickyImageActionDialog(file) { heldImage = null } }
}

/** How a note with photos is drawn on the notes grid. */
enum class StickyImageLayout {
    /** No text: a square card that is all photo. One grid column. */
    ImageOnly,

    /** A little text: the text on top, the photo below it. One grid column. */
    TextAbove,

    /** A lot of text: a wide card with the text on the left and the photo on the right. Spans both grid columns. */
    TextBeside,
}

/** Photo notes with this many characters of text (or fewer) count as "a little text". */
private const val LessTextChars = 90

/** The title an image-only note is saved with when nothing was typed. It is not shown on the card. */
private const val PhotoNoteTitle = "Photo note"

/** Which layout a note with photos gets, or null for a note without photos or a locked note. */
fun stickyImageLayout(memory: MemoryEntity): StickyImageLayout? {
    if (memory.locked || memory.images().isEmpty()) return null
    val title = memory.title.trim()
    val body = memory.note?.trim().orEmpty()
    if (body.isEmpty() && (title.isEmpty() || title == PhotoNoteTitle)) return StickyImageLayout.ImageOnly
    val full = when {
        body.isEmpty() -> title
        title.endsWith("…") -> body // a long first line was cut for the title; the note holds the whole text
        else -> "$title\n$body"
    }
    val little = full.length <= LessTextChars &&
        full.count { it == '\n' } <= 2 &&
        !StickyListFormatter.parseChecklistProgress(full).hasChecklist
    return if (little) StickyImageLayout.TextAbove else StickyImageLayout.TextBeside
}

/** Body of a note card that has a photo, drawn per [StickyImageLayout]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickyImageNoteBody(
    layout: StickyImageLayout,
    memory: MemoryEntity,
    tone: StickyTone,
    imageFile: File,
    extraCount: Int,
    whenText: String,
    searchQuery: String,
    onTogglePin: (() -> Unit)?,
    onImageClick: () -> Unit,
    onImageLongClick: () -> Unit,
) {
    val photoShape = RoundedCornerShape(12.dp)
    val body = memory.note?.takeIf { it.isNotBlank() && !memory.title.endsWith("…") }
    val titleText = remember(memory.title, searchQuery, tone) {
        StickyTextFormatter.formatCardText(
            text = memory.title,
            searchQuery = searchQuery,
            ink = tone.ink,
            paper = tone.paper,
            accent = tone.accent,
        )
    }
    val bodyText = remember(body, searchQuery, tone) {
        body?.let {
            StickyTextFormatter.formatCardText(
                text = it,
                searchQuery = searchQuery,
                ink = tone.foreground(tone.ink.copy(alpha = .82f)),
                paper = tone.paper,
                accent = tone.accent,
            )
        }
    }
    when (layout) {
        StickyImageLayout.ImageOnly -> Box(Modifier.fillMaxWidth().padding(10.dp)) {
            StickyImageTile(
                imageFile = imageFile,
                extraCount = extraCount,
                shape = photoShape,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                onClick = onImageClick,
                onLongClick = onImageLongClick,
                timeLabel = whenText,
                showPin = onTogglePin != null || memory.pinned,
                pinned = memory.pinned,
                onTogglePin = onTogglePin,
            )
        }

        StickyImageLayout.TextAbove -> Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleSmall.copy(lineHeight = 21.sp),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    StickyPinButton(memory.pinned, tone, onTogglePin)
                }
                if (bodyText != null) {
                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            StickyImageTile(
                imageFile = imageFile,
                extraCount = extraCount,
                shape = photoShape,
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                onClick = onImageClick,
                onLongClick = onImageLongClick,
                timeLabel = whenText,
            )
        }

        StickyImageLayout.TextBeside -> {
            val checklist = remember(memory.title, memory.note) {
                StickyListFormatter.parseChecklistProgress(
                    if (memory.note.isNullOrBlank()) memory.title else memory.title + "\n" + memory.note,
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                val photoWidth = (maxWidth * 0.36f).coerceIn(104.dp, 168.dp)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        Modifier.weight(1f).heightIn(min = photoWidth * 0.75f),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                Text(
                                    text = titleText,
                                    style = MaterialTheme.typography.titleSmall.copy(lineHeight = 21.sp),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                StickyPinButton(memory.pinned, tone, onTogglePin)
                            }
                            if (checklist.hasChecklist) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (checklist.isAllDone) tone.accent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(
                                            imageVector = if (checklist.isAllDone) Icons.Filled.CheckCircle else Icons.Outlined.CheckBox,
                                            contentDescription = null,
                                            tint = if (checklist.isAllDone) tone.accent else tone.ink.copy(alpha = 0.85f),
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = checklist.displayText(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = tone.ink.copy(alpha = 0.85f),
                                        )
                                    }
                                }
                            }
                            if (bodyText != null) {
                                Text(
                                    text = bodyText,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 8,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(whenText, style = MaterialTheme.typography.labelSmall, color = tone.foreground(tone.accent.copy(alpha = .85f), 3f))
                    }
                    StickyImageTile(
                        imageFile = imageFile,
                        extraCount = extraCount,
                        shape = photoShape,
                        modifier = Modifier.width(photoWidth).aspectRatio(4f / 3f),
                        onClick = onImageClick,
                        onLongClick = onImageLongClick,
                    )
                }
            }
        }
    }
}

/**
 * A rounded photo on a note. Optional overlays sit on the photo itself: [timeLabel] bottom-left, a pin top-right
 * ([showPin]) and "+N" top-left when the note has more photos ([extraCount]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickyImageTile(
    imageFile: File,
    extraCount: Int,
    shape: RoundedCornerShape,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    timeLabel: String? = null,
    showPin: Boolean = false,
    pinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
) {
    Box(
        modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.25f))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        AsyncImage(
            model = imageFile,
            contentDescription = "Image on note",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (extraCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.60f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(text = "+$extraCount", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (timeLabel != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(text = timeLabel, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
        if (showPin) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.50f))
                    .then(if (onTogglePin != null) Modifier.clickable(role = Role.Button, onClick = onTogglePin) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (pinned) "Unpin note" else "Pin note",
                    tint = Color.White.copy(alpha = if (pinned) 1f else 0.85f),
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(if (pinned) 25f else 0f),
                )
            }
        }
    }
}

/** A photo note with this many characters of text or fewer (title + body) is laid out compactly around its photo. */
private const val LittleTextChars = 60

/** Pin toggle at the top-right of a note. Shown when the note is pinned or can be pinned. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickyPinButton(pinned: Boolean, tone: StickyTone, onTogglePin: (() -> Unit)?) {
    if (onTogglePin == null && !pinned) return
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .then(if (onTogglePin != null) Modifier.clickable(role = Role.Button, onClick = onTogglePin) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
            contentDescription = if (pinned) "Unpin note" else "Pin note",
            tint = if (pinned) tone.accent.copy(alpha = 0.95f) else tone.accent.copy(alpha = 0.55f),
            modifier = Modifier
                .size(16.dp)
                .rotate(if (pinned) 25f else 0f)
        )
    }
}

/** The framed photo on a note card. [extraCount] is how many more photos the note has. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickyPhotoWell(
    imageFile: File?,
    extraCount: Int,
    tone: StickyTone,
    size: Dp,
    longForm: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    if (imageFile == null) return
    val inner = RoundedCornerShape(if (longForm) 18.dp else 15.dp)
    Box(
        Modifier
            .size(size)
            .clip(inner)
            .background(Color.Black.copy(alpha = 0.25f))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        AsyncImage(
            model = imageFile,
            contentDescription = "Image on note",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (extraCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(text = "+$extraCount", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/**
 * A slim, empty-looking sticky that opens straight into writing. It wears [tone], the colour the next saved note
 * will get, so it matches the note-entry box inside Save Something and changes colour after each save.
 */
@Composable
fun StickyBlankCard(tone: StickyTone, onClick: () -> Unit, modifier: Modifier = Modifier, placeholder: String = "Jot down an idea…", animateTone: Boolean = true) {
    val toneSpec = if (animateTone) {
        spring<Color>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
    } else snap<Color>()
    val paper by animateColorAsState(tone.paper, toneSpec, label = "blankStickyPaper")
    val ink by animateColorAsState(tone.ink, toneSpec, label = "blankStickyInk")
    val accent by animateColorAsState(tone.accent, toneSpec, label = "blankStickyAccent")
    val end by animateColorAsState(tone.end, toneSpec, label = "blankStickyEnd")
    val wash = Brush.linearGradient(listOf(paper, end))
    Row(
        modifier
            .heightIn(min = 60.dp)
            .clip(StickyCardShape)
            .background(wash, StickyCardShape)
            .semantics { contentDescription = "Write a new sticky note" }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.EditNote, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Text(
            placeholder,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = readableContentColor(paper, ink.copy(alpha = .78f)),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.18f))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                "New",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
        }
    }
}

/**
 * Swipe a sticky note either way to delete it. The note springs back and a confirmation appears first, like the
 * other swipe-to-delete cards. Turn [enabled] off while notes are being selected.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDeleteSticky(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onShare: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var confirming by remember { mutableStateOf(false) }
    val state = androidx.compose.material3.rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when {
                value == androidx.compose.material3.SwipeToDismissBoxValue.Settled -> Unit
                // Swipe right to share, swipe left to delete. Without a share action, both directions delete.
                value == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd && onShare != null -> onShare()
                else -> confirming = true
            }
            false // always snap back; the dialog decides
        },
        positionalThreshold = { total -> total * 0.35f },
    )
    androidx.compose.material3.SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        backgroundContent = {
            val direction = state.dismissDirection
            val sharing = onShare != null && direction == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd
            if (direction != androidx.compose.material3.SwipeToDismissBoxValue.Settled) Box(
                Modifier.fillMaxSize().clip(StickyCardShape).background(if (sharing) colors.primary else colors.error).padding(horizontal = 20.dp),
                contentAlignment = if (direction == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tint = if (sharing) colors.onPrimary else colors.onError
                    Icon(if (sharing) Icons.Outlined.Share else Icons.Outlined.Delete, null, tint = tint, modifier = Modifier.size(22.dp))
                    Text(if (sharing) "Share" else "Delete", color = tint, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        content = { content() },
    )
    if (confirming) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirming = false },
        containerColor = colors.surfaceContainerLow,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Move note to Bin?", fontWeight = FontWeight.SemiBold) },
        text = { Text("This moves the note to the Bin. You can restore it for 30 days.") },
        confirmButton = { TextButton(onClick = { confirming = false; onDelete() }) { Text("Move to Bin", color = colors.error) } },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
    )
}

/** Long sticky prompt used on Home when there are no notes yet, or when the Save Something card is locked. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickyPromptCard(title: String, subtitle: String, locked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tone = ComposerTone
    Row(
        modifier
            .fillMaxWidth()
            .clip(StickyCardShape)
            .background(tone.wash, StickyCardShape)
            .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (locked) Icon(Icons.Outlined.Lock, null, tint = tone.ink)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(lineHeight = 21.sp, fontWeight = FontWeight.SemiBold), color = tone.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tone.foreground(tone.ink.copy(alpha = .76f)))
        }
    }
}
