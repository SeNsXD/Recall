package com.recall.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Cards piled on top of each other: a full card at the front with the edges of two more peeking out behind it. */
private val StackedCardsIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "StackedCards", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ) {
            // Front card.
            moveTo(6.5f, 10f); lineTo(17.5f, 10f)
            arcTo(2.5f, 2.5f, 0f, false, true, 20f, 12.5f); lineTo(20f, 18.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 17.5f, 21f); lineTo(6.5f, 21f)
            arcTo(2.5f, 2.5f, 0f, false, true, 4f, 18.5f); lineTo(4f, 12.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 6.5f, 10f); close()
            // Two cards behind it.
            moveTo(7f, 6.5f); lineTo(17f, 6.5f)
            moveTo(9.5f, 3f); lineTo(14.5f, 3f)
        }
    }.build()
}

enum class ViewMode {
    Grid,
    List,
    Gallery
}

/** Success text after an add. Failures and other status stay on the existing snackbar. */
fun isAddConfirmation(message: String): Boolean {
    val text = message.lowercase()
    if (text.startsWith("couldn't") || text.startsWith("could not")) return false
    return text.contains("saved") || text.contains("added")
}

/** Per-section choice, restored the next time that section opens. */
@Composable
fun rememberSectionViewMode(section: String): Pair<ViewMode, (ViewMode) -> Unit> {
    val context = LocalContext.current
    val prefs = remember(context) {
        (context.applicationContext as com.recall.app.RecallApplication).viewModePreferences
    }
    var modeName by rememberSaveable(section) { mutableStateOf(prefs.getMode(section).name) }
    val mode = remember(modeName) {
        runCatching { ViewMode.valueOf(modeName) }.getOrDefault(ViewMode.List)
    }
    val update: (ViewMode) -> Unit = { next ->
        modeName = next.name
        prefs.setMode(section, next)
    }
    return mode to update
}

/**
 * Grid / List / Gallery switch. One rounded track with a highlight that slides under the chosen view,
 * so the current mode is obvious at a glance. Same 40 dp height as before, so it still sits level with the back arrow.
 */
@Composable
fun ViewModeSelector(
    currentMode: ViewMode,
    onModeChanged: (ViewMode) -> Unit,
    modifier: Modifier = Modifier,
    /** First button shows stacked cards instead of a grid (Your Cards and Subscriptions, where it is a card stack). */
    stackedFirst: Boolean = false,
    /** Receipts only have Grid and List, so they hide the last (Gallery) button. */
    showGallery: Boolean = true,
    /** Snap Text only has List and Gallery, so it hides the first (Grid) button. */
    showGrid: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val modes = buildList {
        if (showGrid) add(ViewMode.Grid)
        add(ViewMode.List)
        if (showGallery) add(ViewMode.Gallery)
    }
    val selectedIndex = modes.indexOf(currentMode)
    val cellWidth = 42.dp
    val trackShape = RoundedCornerShape(14.dp)
    val indicatorX by animateDpAsState(
        targetValue = cellWidth * selectedIndex.coerceAtLeast(0),
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
        ),
        label = "viewModeIndicator",
    )
    Box(
        modifier = modifier
            .clip(trackShape)
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline.copy(alpha = 0.8f), trackShape)
            .padding(3.dp)
    ) {
        // The sliding highlight (hidden when the saved mode is not one of the buttons shown).
        if (selectedIndex >= 0) {
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .size(width = cellWidth, height = 32.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.primary)
            )
        }
        Row {
            modes.forEach { mode ->
                val (icon, description) = when (mode) {
                    ViewMode.Grid -> (if (stackedFirst) StackedCardsIcon else Icons.Outlined.GridView) to
                        (if (stackedFirst) "Stacked cards view" else "Grid view")
                    ViewMode.List -> Icons.Outlined.ViewList to "List view"
                    ViewMode.Gallery -> Icons.Outlined.ViewAgenda to "Gallery view"
                }
                ViewModeButton(
                    selected = currentMode == mode,
                    onClick = { onModeChanged(mode) },
                    icon = icon,
                    contentDescription = description,
                    width = cellWidth,
                )
            }
        }
    }
}

/** One cell of the switch: the icon only; the highlight behind it is drawn by [ViewModeSelector]. */
@Composable
private fun ViewModeButton(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    width: androidx.compose.ui.unit.Dp,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(width = width, height = 32.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
    }
}

/** Two-up tiles for Grid; full-width rows for List and Gallery. */
fun <T> LazyListScope.viewModeItems(
    entries: List<T>,
    grid: Boolean,
    key: (T) -> Any,
    itemContent: @Composable (T) -> Unit,
) {
    if (grid) {
        items(entries.chunked(2), key = { chunk -> "grid-${key(chunk.first())}" }) { chunk ->
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
            ) {
                chunk.forEach { entry ->
                    Box(Modifier.weight(1f)) { itemContent(entry) }
                }
                if (chunk.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        items(entries, key = key) { itemContent(it) }
    }
}