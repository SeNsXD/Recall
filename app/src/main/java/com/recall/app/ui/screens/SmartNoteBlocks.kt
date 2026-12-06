package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.util.SmartNoteRich
import kotlin.math.roundToInt

/**
 * A note text field that
 *  - keeps the caret on screen while the note grows (auto scroll, no manual scrolling to the bottom),
 *  - shows tappable checkboxes for checklist lines.
 * [markdown] = true hides the Markdown symbols (rich mode); false shows the text exactly as typed (plain mode).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RichNoteTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    textStyle: TextStyle,
    transformation: VisualTransformation,
    markdown: Boolean,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    placeholderStyle: TextStyle = textStyle,
    onFocused: () -> Unit = {},
    onToggleChecklist: (lineIndex: Int) -> Unit = {},
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var focused by remember { mutableStateOf(false) }
    val bringIntoView = remember { BringIntoViewRequester() }
    val density = LocalDensity.current

    val mapping = remember(value.text, markdown) {
        if (markdown) SmartNoteRich.analyze(value.text).let { SmartNoteRich.buildMapping(value.text, it.edits) } else null
    }

    // Auto scroll: whenever the text or caret moves, make sure the caret line is visible above the keyboard.
    LaunchedEffect(value.text, value.selection, layout, focused) {
        val l = layout ?: return@LaunchedEffect
        if (!focused) return@LaunchedEffect
        val raw = value.selection.end.coerceIn(0, value.text.length)
        val display = (mapping?.o2t?.getOrNull(raw) ?: raw).coerceIn(0, l.layoutInput.text.length)
        val rect = runCatching { l.getCursorRect(display) }.getOrNull() ?: return@LaunchedEffect
        bringIntoView.bringIntoView(rect.copy(bottom = rect.bottom + 40f))
    }

    Box(modifier) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = textStyle,
            visualTransformation = transformation,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            onTextLayout = { layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoView)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            decorationBox = { inner ->
                if (value.text.isEmpty() && placeholder != null) {
                    Text(placeholder, style = placeholderStyle)
                }
                inner()
            }
        )

        // Tappable checkboxes drawn over the checklist glyphs.
        val l = layout
        if (markdown && mapping != null && l != null) {
            var offset = 0
            value.text.split("\n").forEachIndexed { idx, line ->
                val lineStart = offset
                offset += line.length + 1
                val indent = line.length - line.trimStart().length
                if (SmartNoteRich.prefixOf(line.trimStart()).contains('[')) {
                    val display = mapping.o2t[(lineStart + indent).coerceAtMost(mapping.o2t.size - 1)]
                    if (display <= l.layoutInput.text.length) {
                        val rect = runCatching { l.getCursorRect(display) }.getOrNull()
                        if (rect != null) {
                            Box(
                                Modifier
                                    .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                                    .size(width = 32.dp, height = with(density) { rect.height.toDp() })
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onToggleChecklist(idx) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A real table: edit cells directly, drag the column handles to resize, add rows/columns with the buttons.
 * No Markdown symbols are ever shown. Column widths are remembered in the note.
 */
@Composable
fun SmartNoteTableBlock(
    rows: List<List<String>>,
    weights: List<Float>,
    onChange: (rows: List<List<String>>, weights: List<Float>) -> Unit,
    onRemoveTable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val currentRows by rememberUpdatedState(rows)
    val currentWeights by rememberUpdatedState(weights)
    val currentOnChange by rememberUpdatedState(onChange)
    var tableWidthPx by remember { mutableStateOf(1) }
    var focusedRow by remember { mutableStateOf<Int?>(null) }
    var focusedCol by remember { mutableStateOf<Int?>(null) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val cols = weights.size
    val totalWeight = weights.sum().coerceAtLeast(0.1f)

    Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        // Above the table: add buttons on the left, remove-table X on the right.
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TableAction("Add row", Icons.Outlined.Add) {
                onChange(rows + listOf(List(cols) { "" }), weights)
            }
            TableAction("Add column", Icons.Outlined.Add) {
                onChange(rows.map { it + "" }, weights + 1f)
            }
            Box(Modifier.weight(1f))
            Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = RecallSurfaceHigh,
                border = BorderStroke(1.dp, RecallOutline),
                modifier = Modifier
                    .size(32.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable {
                        // Ask first when the table has any text; otherwise remove right away.
                        if (rows.any { r -> r.any { it.isNotBlank() } }) showRemoveConfirm = true
                        else onRemoveTable()
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, contentDescription = "Remove table", tint = RecallError, modifier = Modifier.size(16.dp))
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RecallSurfaceHigh,
            border = BorderStroke(1.dp, RecallOutline),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        ) {
            Box(Modifier.fillMaxWidth().onSizeChanged { tableWidthPx = it.width.coerceAtLeast(1) }) {
                Column(Modifier.fillMaxWidth()) {
                    rows.forEachIndexed { r, row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEachIndexed { c, cell ->
                                Box(
                                    Modifier
                                        .weight(weights.getOrElse(c) { 1f })
                                        .background(if (r == 0) accent.copy(alpha = 0.10f) else RecallSurfaceHigh)
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    BasicTextField(
                                        value = cell,
                                        onValueChange = { text ->
                                            val clean = text.replace("\n", " ")
                                            currentOnChange(
                                                currentRows.mapIndexed { ri, rr ->
                                                    if (ri == r) rr.mapIndexed { ci, v -> if (ci == c) clean else v } else rr
                                                },
                                                currentWeights
                                            )
                                        },
                                        textStyle = TextStyle(
                                            color = RecallTextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = if (r == 0) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        cursorBrush = SolidColor(accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged {
                                                if (it.isFocused) {
                                                    focusedRow = r
                                                    focusedCol = c
                                                }
                                            },
                                        decorationBox = { inner ->
                                            if (cell.isEmpty()) {
                                                Text(
                                                    if (r == 0) "Heading" else "Text",
                                                    style = TextStyle(fontSize = 15.sp, color = RecallTextSecondary.copy(alpha = 0.5f))
                                                )
                                            }
                                            inner()
                                        }
                                    )
                                }
                            }
                        }
                        if (r < rows.size - 1) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(RecallOutline))
                        }
                    }
                }

                // Column dividers + drag handles
                Box(Modifier.matchParentSize()) {
                    var acc = 0f
                    for (c in 0 until cols - 1) {
                        acc += weights[c]
                        val x = (acc / totalWeight * tableWidthPx).roundToInt()
                        val handleHalfPx = with(density) { 14.dp.roundToPx() }
                        Box(
                            Modifier
                                .offset { IntOffset(x - handleHalfPx, 0) }
                                .width(28.dp)
                                .fillMaxHeight()
                                .pointerInput(c) {
                                    detectHorizontalDragGestures { change, dragAmount ->
                                        change.consume()
                                        val w = currentWeights.toMutableList()
                                        val delta = dragAmount / tableWidthPx * w.sum()
                                        val minW = 0.4f
                                        val pair = w[c] + w[c + 1]
                                        val newLeft = (w[c] + delta).coerceIn(minW, (pair - minW).coerceAtLeast(minW))
                                        w[c] = newLeft
                                        w[c + 1] = pair - newLeft
                                        currentOnChange(currentRows, w)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.width(1.dp).fillMaxHeight().background(RecallOutline))
                            Box(
                                Modifier
                                    .width(5.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(accent.copy(alpha = 0.55f))
                            )
                        }
                    }
                }
            }
        }

        // Below the table: delete the focused row / column.
        if (rows.size > 1 || cols > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (rows.size > 1) {
                    TableAction("Delete row", Icons.Outlined.Delete, danger = true) {
                        val r = (focusedRow ?: rows.size - 1).coerceIn(0, rows.size - 1)
                        onChange(rows.filterIndexed { i, _ -> i != r }, weights)
                        focusedRow = null
                    }
                }
                if (cols > 1) {
                    TableAction("Delete column", Icons.Outlined.Delete, danger = true) {
                        val c = (focusedCol ?: cols - 1).coerceIn(0, cols - 1)
                        onChange(rows.map { it.filterIndexed { i, _ -> i != c } }, weights.filterIndexed { i, _ -> i != c })
                        focusedCol = null
                    }
                }
            }
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            containerColor = RecallSurface,
            title = { Text("Remove table?", color = RecallTextPrimary) },
            text = { Text("This will delete the table and everything in it.", color = RecallTextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showRemoveConfirm = false
                    onRemoveTable()
                }) { Text("Remove", color = RecallError) }
            },
            dismissButton = { TextButton(onClick = { showRemoveConfirm = false }) { Text("Cancel", color = RecallTextSecondary) } },
        )
    }
}

@Composable
private fun TableAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (danger) RecallError else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = RecallSurfaceHigh,
        border = BorderStroke(1.dp, RecallOutline),
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium), color = RecallTextPrimary)
        }
    }
}

/** A picture inside a note. [onRemove] shows a small X in the corner (editing); leave it null for reading. */
@Composable
fun SmartNoteImageBlock(
    file: String,
    onRemove: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** How much of the note's width the picture takes (20 to 100). */
    widthPercent: Int = 100,
    /** Shows a corner handle (editing only). Dragging it resizes the picture; this is called once, with the final percent. */
    onResize: ((Int) -> Unit)? = null,
) {
    var liveFraction by remember(widthPercent) { mutableStateOf(widthPercent.coerceIn(20, 100) / 100f) }
    var containerWidthPx by remember { mutableStateOf(1f) }
    val latestResize by androidx.compose.runtime.rememberUpdatedState(onResize)
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var viewing by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var fullImage by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    // Tap opens the picture full screen. It is decoded larger than the note shows it, so zooming stays sharp.
    LaunchedEffect(viewing) {
        if (viewing) {
            val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.recall.app.data.SmartNoteImageStore.loadBitmap(context, file, 2560)
            }
            if (bitmap == null) {
                viewing = false
                android.widget.Toast.makeText(context, "Couldn't open this picture", android.widget.Toast.LENGTH_SHORT).show()
            } else fullImage = bitmap
        } else fullImage = null
    }
    // Pictures in locked notes are stored encrypted, so they are decoded through the picture store, not read as plain files.
    val loaded by androidx.compose.runtime.produceState<Pair<Boolean, androidx.compose.ui.graphics.ImageBitmap?>>(false to null, file) {
        value = true to kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.recall.app.data.SmartNoteImageStore.loadBitmap(context, file)?.asImageBitmap()
        }
    }
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .onSizeChanged { containerWidthPx = it.width.toFloat().coerceAtLeast(1f) }
    ) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxWidth(liveFraction)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .then(if (loaded.second != null) Modifier.clickable(onClickLabel = "View picture") { viewing = true } else Modifier)
    ) {
        val image = loaded.second
        if (image != null) {
            androidx.compose.foundation.Image(
                bitmap = image,
                contentDescription = "Note picture",
                contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (loaded.first) {
            Text(
                "Picture not found",
                color = androidx.compose.ui.graphics.Color(0xFF9AA3B2),
                modifier = Modifier.padding(16.dp)
            )
        } else {
            androidx.compose.foundation.layout.Spacer(Modifier.height(96.dp))
        }
        if (onRemove != null) {
            androidx.compose.material3.IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.TopEnd)
                    .padding(6.dp)
                    .size(30.dp)
                    .background(androidx.compose.ui.graphics.Color(0xB0000000), androidx.compose.foundation.shape.CircleShape)
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Outlined.Close,
                    contentDescription = "Remove picture",
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (onResize != null && image != null) {
            // Drag this corner to make the picture smaller or bigger.
            androidx.compose.foundation.layout.Box(
                contentAlignment = androidx.compose.ui.Alignment.Center,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(30.dp)
                    .background(androidx.compose.ui.graphics.Color(0xB0000000), androidx.compose.foundation.shape.CircleShape)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                val percent = ((liveFraction * 100f) / 5f).roundToInt() * 5
                                latestResize?.invoke(percent.coerceIn(20, 100))
                            },
                            onDragCancel = { liveFraction = widthPercent.coerceIn(20, 100) / 100f },
                        ) { change, drag ->
                            change.consume()
                            liveFraction = (liveFraction + drag.x / containerWidthPx).coerceIn(0.2f, 1f)
                        }
                    }
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Outlined.OpenInFull,
                    contentDescription = "Drag to resize picture",
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
    }

    fullImage?.let { bitmap ->
        if (viewing) com.recall.app.ui.components.ImagePreviewDialog(
            model = bitmap,
            title = "Note picture",
            onDismiss = { viewing = false },
            onLongPress = { held = true },
        )
    }
    // Hold the picture: the same share / copy bar the sticky notes use.
    if (held) com.recall.app.ui.components.StickyImageActionDialog(
        onDismiss = { held = false },
        onShare = { scope.launch { com.recall.app.ui.util.SmartNoteShare.sharePicture(context, file) } },
        onCopy = {
            scope.launch {
                if (!com.recall.app.ui.util.SmartNoteShare.copyPicture(context, file)) {
                    android.widget.Toast.makeText(context, "Couldn't copy this picture", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
    )
}
