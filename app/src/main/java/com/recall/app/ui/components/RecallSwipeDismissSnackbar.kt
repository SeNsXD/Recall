package com.recall.app.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs

import androidx.compose.foundation.shape.RoundedCornerShape

/** Snackbar content that can be dismissed with a horizontal swipe anywhere on the bar. */
@Composable
fun RecallSwipeDismissSnackbar(
    data: SnackbarData,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    actionColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = RoundedCornerShape(14.dp),
) {
    val dismissDistance = with(LocalDensity.current) { 64.dp.toPx() }
    val swipeModifier = modifier.pointerInput(data, dismissDistance) {
        var horizontalDrag = 0f
        detectHorizontalDragGestures(
            onHorizontalDrag = { change, dragAmount ->
                horizontalDrag += dragAmount
                change.consume()
            },
            onDragEnd = {
                if (abs(horizontalDrag) >= dismissDistance) data.dismiss()
                horizontalDrag = 0f
            },
            onDragCancel = { horizontalDrag = 0f },
        )
    }
    Snackbar(
        snackbarData = data,
        modifier = swipeModifier,
        containerColor = containerColor,
        contentColor = contentColor,
        actionColor = actionColor,
        shape = shape,
    )
}
