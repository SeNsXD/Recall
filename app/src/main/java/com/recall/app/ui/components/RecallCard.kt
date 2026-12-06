package com.recall.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallShapeTokens

/**
 * Material 3 Expressive tonal container card:
 * Elevated through [MaterialTheme.colorScheme.surfaceContainer] with generous 24dp corners
 * and no outline border unless explicitly selected or overridden.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecallCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    borderColor: Color? = null,
    borderless: Boolean = true,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RecallShapeTokens.CardLarge
    val color = containerColor ?: if (selected) cs.primaryContainer else cs.surfaceContainer
    val border = when {
        selected -> BorderStroke(2.dp, cs.primary)
        borderColor != null -> BorderStroke(1.dp, borderColor)
        !borderless -> BorderStroke(1.dp, cs.outlineVariant)
        else -> null
    }
    if (onClick != null && onLongClick != null) {
        Surface(
            modifier = modifier
                .clip(shape)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            shape = shape,
            color = color,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = contentPadding, vertical = contentPadding),
                content = content,
            )
        }
    } else if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color, border = border) {
            Column(
                modifier = Modifier.padding(horizontal = contentPadding, vertical = contentPadding),
                content = content,
            )
        }
    } else {
        Surface(modifier = modifier, shape = shape, color = color, border = border) {
            Column(
                modifier = Modifier.padding(horizontal = contentPadding, vertical = contentPadding),
                content = content,
            )
        }
    }
}
