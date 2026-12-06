package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.recall.app.data.SmartNoteMarkdownUtils
import com.recall.app.data.SmartNoteMarkdownUtils.ChecklistGroup
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary

/** A checklist item in the arrange panel. The id stays the same while the item is dragged to a new place. */
private data class ArrangeItem(val id: Int, val group: ChecklistGroup)

private val ArrangeRowHeight = 48.dp

/**
 * "Arrange checklist": drag the handle of an item to move it, or send every ticked item to the bottom.
 * [onApply] gets the new order of every checklist in the note and whether "keep finished at the bottom" is on.
 */
@Composable
fun ChecklistArrangeDialog(
    runs: List<List<ChecklistGroup>>,
    keepDoneAtBottom: Boolean,
    onApply: (runs: List<List<ChecklistGroup>>, keepDoneAtBottom: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var lists by remember { mutableStateOf(runs.map { run -> run.mapIndexed { index, group -> ArrangeItem(index, group) } }) }
    var keep by remember { mutableStateOf(keepDoneAtBottom) }
    fun finishedLast(items: List<ArrangeItem>) = items.filterNot { it.group.checked } + items.filter { it.group.checked }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = RecallSurface,
            border = BorderStroke(1.dp, RecallOutline),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(max = 640.dp),
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("Arrange checklist", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = RecallTextPrimary)
                Text("Hold the handle on the right and drag an item to a new place.", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Keep finished items at the bottom", style = MaterialTheme.typography.bodyMedium, color = RecallTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = keep, onCheckedChange = { on ->
                        keep = on
                        if (on) lists = lists.map(::finishedLast)
                    })
                }
                TextButton(onClick = { lists = lists.map(::finishedLast) }) { Text("Move finished items to the bottom now") }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    lists.forEachIndexed { runIndex, items ->
                        if (lists.size > 1) {
                            Text("List ${runIndex + 1}", style = MaterialTheme.typography.labelMedium, color = RecallTextSecondary, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                        }
                        ArrangeList(items) { moved -> lists = lists.toMutableList().also { it[runIndex] = moved } }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = { onApply(lists.map { items -> items.map { it.group } }, keep) }) { Text("Done") }
                }
            }
        }
    }
}

@Composable
private fun ArrangeList(items: List<ArrangeItem>, onChange: (List<ArrangeItem>) -> Unit) {
    val rowPx = with(LocalDensity.current) { ArrangeRowHeight.toPx() }
    val latestItems by rememberUpdatedState(items)
    val latestChange by rememberUpdatedState(onChange)
    var draggingId by remember { mutableStateOf(-1) }
    var dragOffset by remember { mutableStateOf(0f) }

    Column {
        items.forEach { item ->
            // Keyed by id so a row keeps its drag gesture while it moves to a new place in the list.
            androidx.compose.runtime.key(item.id) {
                val dragging = draggingId == item.id
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(ArrangeRowHeight)
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (dragging) RecallSurfaceHigh else RecallSurface),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (item.group.checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (item.group.checked) RecallTextSecondary else RecallTextPrimary,
                        modifier = Modifier.padding(start = 8.dp).size(20.dp),
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(
                            item.group.label.ifBlank { "(empty item)" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (item.group.checked) RecallTextSecondary else RecallTextPrimary,
                        )
                        if (item.group.subItems > 0) {
                            Text("+${item.group.subItems} indented", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary)
                        }
                    }
                    Box(
                        Modifier
                            .size(width = 52.dp, height = ArrangeRowHeight)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { draggingId = item.id; dragOffset = 0f },
                                    onDragEnd = { draggingId = -1; dragOffset = 0f },
                                    onDragCancel = { draggingId = -1; dragOffset = 0f },
                                ) { change, drag ->
                                    change.consume()
                                    dragOffset += drag.y
                                    val current = latestItems
                                    val at = current.indexOfFirst { it.id == item.id }
                                    if (at >= 0) {
                                        // Past half a row: swap with the neighbour and carry on from there.
                                        val to = when {
                                            dragOffset > rowPx / 2f && at < current.lastIndex -> at + 1
                                            dragOffset < -rowPx / 2f && at > 0 -> at - 1
                                            else -> at
                                        }
                                        if (to != at) {
                                            val moved = current.toMutableList()
                                            moved.add(to, moved.removeAt(at))
                                            dragOffset -= (to - at) * rowPx
                                            latestChange(moved)
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.DragHandle, contentDescription = "Drag to move", tint = RecallTextSecondary)
                    }
                }
            }
        }
    }
}
