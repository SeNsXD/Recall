package com.recall.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameMillis
import com.recall.app.ask.BulkActionKind
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import kotlinx.coroutines.delay

/** One item in the checklist of a bulk action. [label] is the text Echo already builds, "Title — ₹1234". */
internal data class EchoBulkItem(val id: Long, val label: String)

private const val ECHO_BULK_COLLAPSED_ROWS = 8

/**
 * Confirm state of a bulk action (mockup frame 4a): a checklist the person can untick, then "Move N to Bin" and
 * "Cancel". [onConfirm] gets the ids that are still ticked.
 */
@Composable
internal fun EchoBulkConfirmCard(
    title: String,
    icon: ImageVector,
    items: List<EchoBulkItem>,
    selectable: Boolean,
    note: String?,
    confirmLabel: (Int) -> String,
    enabled: Boolean,
    onConfirm: (Set<Long>) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
) {
    var unticked by remember(resetKey) { mutableStateOf(emptySet<Long>()) }
    var showAll by remember(resetKey) { mutableStateOf(false) }
    val selected = if (selectable) items.filter { it.id !in unticked } else items
    val shown = if (showAll) items else items.take(ECHO_BULK_COLLAPSED_ROWS)

    EchoCard(
        title = title,
        icon = icon,
        meta = if (selectable) "${selected.size} of ${items.size}" else "${items.size} ${if (items.size == 1) "item" else "items"}",
        modifier = modifier,
    ) {
        Column {
            shown.forEachIndexed { index, item ->
                if (index > 0) EchoCardDivider()
                val (name, amount) = splitBulkLabel(item.label)
                EchoCheckRow(
                    label = name,
                    detail = null,
                    amount = amount,
                    checked = item.id !in unticked,
                    selectable = selectable,
                    enabled = enabled,
                    onCheckedChange = { on -> unticked = if (on) unticked - item.id else unticked + item.id },
                )
            }
            if (items.size > ECHO_BULK_COLLAPSED_ROWS && !showAll) {
                Box(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clickable(role = Role.Button, onClickLabel = "Show every item") { showAll = true },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        "Show ${items.size - ECHO_BULK_COLLAPSED_ROWS} more",
                        color = RecallTextSecondary,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
        if (!note.isNullOrBlank()) {
            Text(note, color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EchoPillButton(
                label = confirmLabel(selected.size),
                onClick = { onConfirm(selected.mapTo(HashSet()) { it.id }) },
                modifier = Modifier.weight(1.5f),
                enabled = enabled && selected.isNotEmpty(),
            )
            EchoPillButton("Cancel", onCancel, Modifier.weight(1f), EchoButtonStyle.Ghost, enabled)
        }
    }
}

/**
 * The finished states of a "Move to Bin" card (mockup frames 4b and 4c): done with an Undo countdown, undone,
 * cancelled, and the read-only expired state. [remainingMs] only matters for [EchoBulkOutcome.Done].
 */
@Composable
internal fun EchoBulkResultCard(
    outcome: EchoBulkOutcome,
    count: Int,
    remainingMs: Long,
    enabled: Boolean,
    onUndo: () -> Unit,
    onOpenBin: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
    title: String = "Move to Bin",
) {
    val receipts = if (count == 1) "receipt" else "receipts"
    EchoCard(
        title = title,
        icon = Icons.Outlined.DeleteOutline,
        meta = meta ?: if (outcome == EchoBulkOutcome.Cancelled) null else "$count $receipts",
        modifier = modifier,
    ) {
        when (outcome) {
            EchoBulkOutcome.Done, EchoBulkOutcome.Confirm -> {
                EchoStatusRow(Icons.Outlined.Check, success = true, title = "Done. Moved $count to Bin", detail = "You can still undo this.")
                EchoPillButton(
                    label = "Undo",
                    onClick = onUndo,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    leading = { EchoUndoRing(remainingMs) },
                )
            }
            EchoBulkOutcome.Expired -> {
                EchoStatusRow(Icons.Outlined.Check, success = true, title = "Done. Moved $count to Bin", detail = "Undo time is over. Open Bin to restore items.")
                EchoPillButton("Open Bin", onOpenBin, Modifier.fillMaxWidth(), EchoButtonStyle.Tonal)
            }
            EchoBulkOutcome.Undone ->
                EchoStatusRow(Icons.Outlined.Restore, success = false, title = "Undone. $count $receipts are back", detail = "Nothing was moved.")
            EchoBulkOutcome.Cancelled ->
                EchoStatusRow(Icons.Outlined.Close, success = false, title = "Cancelled", detail = "Nothing was moved.")
        }
    }
}

/**
 * The card for the move that just happened in this chat. It counts down from the real undo time and turns itself
 * into the read-only expired state when that time is over. [undone] is true once the items were restored.
 */
@Composable
internal fun EchoLiveBulkCard(
    count: Int,
    appliedAt: Long,
    undone: Boolean,
    enabled: Boolean,
    onUndo: () -> Unit,
    onOpenBin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberEchoReduceMotion()
    var now by remember(appliedAt) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(appliedAt, undone, reduceMotion) {
        while (!undone && System.currentTimeMillis() - appliedAt < ECHO_UNDO_WINDOW_MS) {
            if (reduceMotion) {
                // No smooth animation: wake only when the whole-second number changes.
                val left = undoRemainingMs(appliedAt, System.currentTimeMillis())
                delay(if (left % 1000L == 0L) 1000L else left % 1000L)
            } else {
                withFrameMillis { }
            }
            now = System.currentTimeMillis()
        }
        now = System.currentTimeMillis()
    }
    EchoBulkResultCard(
        outcome = liveBulkOutcome(undone, appliedAt, now),
        count = count,
        remainingMs = undoRemainingMs(appliedAt, now),
        enabled = enabled,
        onUndo = onUndo,
        onOpenBin = onOpenBin,
        modifier = modifier,
    )
}

@Composable
private fun EchoStatusRow(icon: ImageVector, success: Boolean, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (success) RecallSuccess.copy(alpha = .18f) else RecallSurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (success) RecallSuccess else RecallTextSecondary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = RecallTextPrimary, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Text(detail, color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp))
        }
    }
}

/** The countdown ring inside the Undo button: the arc shrinks and the number is the whole seconds left. */
@Composable
private fun EchoUndoRing(remainingMs: Long) {
    val color = LocalContentColor.current
    val progress = remainingMs.toFloat() / ECHO_UNDO_WINDOW_MS
    // The button already says "Undo"; the ring is decoration, so it stays out of the screen-reader tree.
    Box(Modifier.size(28.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(color = color.copy(alpha = .25f), startAngle = -90f, sweepAngle = 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            drawArc(color = color, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(undoSecondsLeft(remainingMs).toString(), color = color, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold))
    }
}

/** Header icon for the confirm card of each kind of bulk action. */
internal fun echoBulkIcon(kind: BulkActionKind): ImageVector = when (kind) {
    is BulkActionKind.MoveReceiptsToBin -> Icons.Outlined.DeleteOutline
    is BulkActionKind.SnoozeTodayReminders -> Icons.Outlined.Notifications
    is BulkActionKind.UntickChecklist -> Icons.Outlined.Check
}

/**
 * Confirm card for moving one saved item to the Bin: the item, then the main button and a way out. Same card, same
 * buttons as the bulk checklist, just without the list.
 */
@Composable
internal fun EchoConfirmCard(
    title: String,
    icon: ImageVector,
    itemTitle: String,
    itemDetail: String,
    confirmLabel: String,
    cancelLabel: String,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EchoCard(title = title, icon = icon, modifier = modifier) {
        Column {
            Text(
                itemTitle,
                color = RecallTextPrimary,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 3,
            )
            if (itemDetail.isNotBlank()) {
                Text(itemDetail, color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EchoPillButton(confirmLabel, onConfirm, Modifier.weight(1.5f), EchoButtonStyle.Primary, enabled)
            EchoPillButton(cancelLabel, onCancel, Modifier.weight(1f), EchoButtonStyle.Ghost, enabled)
        }
    }
}
