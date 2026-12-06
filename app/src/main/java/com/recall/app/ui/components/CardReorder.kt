package com.recall.app.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex

/**
 * Hold-and-drag reordering for rows of a LazyColumn.
 * [keyOf] / [idOf] translate between a row's id and the key it was given in the list.
 * [order] must be kept equal to the order the list is currently drawn in; [onOrderChange] fires on every swap and
 * [onFinished] once when the finger lifts.
 */
class DragReorderState(
    private val lazyState: LazyListState,
    private val keyOf: (Long) -> Any,
    private val idOf: (Any?) -> Long?,
    private val onOrderChange: (List<Long>) -> Unit,
    private val onFinished: (List<Long>) -> Unit,
) {
    var order: List<Long> = emptyList()
    var draggingId by mutableStateOf<Long?>(null)
        private set
    var dragDelta by mutableFloatStateOf(0f)
        private set
    private var clickBlockedUntil = 0L

    /** False while a row is being dragged and for a moment after, so lifting the finger doesn't also open the card. */
    fun clickAllowed() = draggingId == null && System.currentTimeMillis() > clickBlockedUntil

    fun start(id: Long) { draggingId = id; dragDelta = 0f; clickBlockedUntil = Long.MAX_VALUE }

    fun drag(dy: Float) {
        val id = draggingId ?: return
        dragDelta += dy
        val layout = lazyState.layoutInfo
        // Near the top or bottom edge: scroll the list, keeping the card under the finger.
        val me0 = layout.visibleItemsInfo.firstOrNull { it.key == keyOf(id) } ?: return
        val top0 = me0.offset + dragDelta
        val edge = 48f
        val scroll = when {
            top0 < layout.viewportStartOffset + edge -> -18f
            top0 + me0.size > layout.viewportEndOffset - edge -> 18f
            else -> 0f
        }
        if (scroll != 0f) dragDelta += lazyState.dispatchRawDelta(scroll)

        val infos = lazyState.layoutInfo.visibleItemsInfo
        val me = infos.firstOrNull { it.key == keyOf(id) } ?: return
        val top = me.offset + dragDelta
        val center = top + me.size / 2f
        val target = infos.firstOrNull { info ->
            val tid = idOf(info.key)
            tid != null && tid != id && center >= info.offset && center <= info.offset + info.size
        } ?: return
        val tid = idOf(target.key) ?: return
        val next = order.toMutableList()
        val from = next.indexOf(id)
        val to = next.indexOf(tid)
        if (from < 0 || to < 0) return
        next.add(to, next.removeAt(from))
        // Where the dragged row will sit once the swap is laid out; keep the card visually where the finger is.
        val newOffset = if (target.offset > me.offset) target.offset + target.size - me.size else target.offset
        dragDelta = top - newOffset
        order = next
        onOrderChange(next)
    }

    fun end() {
        draggingId = null; dragDelta = 0f
        clickBlockedUntil = System.currentTimeMillis() + 250
        onFinished(order)
    }
}

/** Long-press a row, then drag it up or down. The lifted row floats above the others. */
@Composable
fun Modifier.dragReorder(state: DragReorderState, id: Long): Modifier {
    val haptic = LocalHapticFeedback.current
    val dragging = state.draggingId == id
    return this
        .zIndex(if (dragging) 1f else 0f)
        .graphicsLayer {
            if (state.draggingId == id) {
                translationY = state.dragDelta
                scaleX = 1.03f; scaleY = 1.03f
                alpha = .95f
            }
        }
        .pointerInput(id) {
            detectDragGesturesAfterLongPress(
                onDragStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); state.start(id) },
                onDrag = { change, amount -> change.consume(); state.drag(amount.y) },
                onDragEnd = { state.end() },
                onDragCancel = { state.end() },
            )
        }
}
