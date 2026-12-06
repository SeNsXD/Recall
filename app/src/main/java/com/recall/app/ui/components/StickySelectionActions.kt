package com.recall.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.screens.joinStickyText
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.app.data.local.MemoryEntity
import com.recall.app.ui.util.RecallShare

/**
 * The floating bar shown while notes are selected (and when an image on a note is held). It is clearly lighter than the
 * page, with a thin accent outline, so it never melts into the dark background; icons on it use the full-strength text colour.
 */
@Composable
fun StickyActionBarSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = StickyBarColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 20.dp,
        border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.45f)),
        modifier = modifier,
        content = content,
    )
}

private val StickyBarColor = Color(0xFF2B2D33)

/** Both Home and Saved Notes use their existing ViewModel.deleteNotes operation. The bar no longer shows delete. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun StickySelectionActions(
    selected: Set<Long>,
    notes: List<MemoryEntity>,
    onSelection: (Set<Long>) -> Unit,
    deleteNotes: (Set<Long>, (Boolean) -> Unit) -> Unit,
    onMessage: (String) -> Unit,
    onSelectAll: (() -> Unit)? = null,
    onArchive: ((Set<Long>) -> Unit)? = null,
    onTogglePin: ((Set<Long>) -> Unit)? = null,
    onToggleLock: ((Set<Long>) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onSelection(emptySet()) }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.Close, "Cancel selection", tint = MaterialTheme.colorScheme.onSurface)
        }
        Text(
            "${selected.size} selected",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onSelectAll != null) {
            TextButton(
                onClick = onSelectAll,
                contentPadding = PaddingValues(horizontal = 8.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            ) {
                Text("All", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            }
        }
        val selectedInOrder = notes.filter { it.id in selected }
        if (selectedInOrder.isNotEmpty() && selectedInOrder.none { it.locked }) {
            IconButton(
                onClick = {
                    val text = selectedInOrder.joinToString("\n\n") { joinStickyText(it.title, it.note) }
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Notes", text))
                    onSelection(emptySet())
                    onMessage(if (selectedInOrder.size == 1) "Note copied" else "${selectedInOrder.size} notes copied")
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(Icons.Outlined.ContentCopy, "Copy selected notes", tint = MaterialTheme.colorScheme.onSurface)
            }
        }
        if (onTogglePin != null && selectedInOrder.isNotEmpty()) {
            val allPinned = selectedInOrder.all { it.pinned }
            IconButton(
                onClick = {
                    onTogglePin(selected.toSet())
                    onSelection(emptySet())
                    onMessage(if (allPinned) "Unpinned" else "Pinned")
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (allPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (allPinned) "Unpin selected notes" else "Pin selected notes",
                    modifier = Modifier.rotate(if (allPinned) 25f else 0f),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (onToggleLock != null && selectedInOrder.isNotEmpty()) {
            val allLocked = selectedInOrder.all { it.locked }
            IconButton(
                onClick = {
                    onToggleLock(selected.toSet())
                    onSelection(emptySet())
                    onMessage(if (allLocked) "Note unlocked" else "Note locked")
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = if (allLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    contentDescription = if (allLocked) "Unlock selected notes" else "Lock selected notes",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (onArchive != null && selectedInOrder.isNotEmpty()) {
            IconButton(
                onClick = {
                    val ids = selected.toSet()
                    onSelection(emptySet())
                    onArchive(ids)
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Inventory2,
                    contentDescription = "Archive selected notes",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** File selection bar: pin, lock, and select all. No share and no delete. */
@Composable
fun FileSelectionActions(
    count: Int,
    allPinned: Boolean,
    allLocked: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onMove: () -> Unit,
    canMove: Boolean = true,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    modifier: Modifier = Modifier,
    /** Copies the selected images to the clipboard. The button only shows when this is set. */
    onCopy: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClear, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.Close, "Cancel selection", tint = MaterialTheme.colorScheme.onSurface)
        }
        Text(
            "$count selected",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onMove,
            enabled = canMove,
            contentPadding = PaddingValues(horizontal = 8.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        ) {
            Text("Move", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        }
        TextButton(
            onClick = onSelectAll,
            contentPadding = PaddingValues(horizontal = 8.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        ) {
            Text("All", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        }
        if (onCopy != null) {
            IconButton(onClick = onCopy, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.ContentCopy, "Copy selected images", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton(onClick = onTogglePin, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = if (allPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                contentDescription = if (allPinned) "Unpin selected files" else "Pin selected files",
                modifier = Modifier.rotate(if (allPinned) 25f else 0f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onToggleLock, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = if (allLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                contentDescription = if (allLocked) "Unlock selected files" else "Lock selected files",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
