package com.recall.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.recall.app.R

/** Folder row or grid tile. Tap to open; use the overflow menu or long press for folder actions. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileFolderCard(
    name: String,
    itemCount: Int,
    pinned: Boolean,
    locked: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    compact: Boolean = false,
) {
    var menuOpen by remember(name) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(modifier) {
        RecallCard(
            Modifier.fillMaxWidth().heightIn(min = if (compact) 108.dp else 76.dp),
            onClick = onOpen,
            onLongClick = { menuOpen = true },
            contentPadding = if (compact) 9.dp else 8.dp,
            borderColor = if (pinned) colors.primary.copy(alpha = 0.34f) else null,
        ) {
            if (compact) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FolderIcon(itemCount = itemCount, locked = locked, pinned = pinned, size = 42.dp)
                        Spacer(Modifier.weight(1f))
                        FolderActions(menuOpen = menuOpen, onMenuOpen = { menuOpen = true }, onMenuDismiss = { menuOpen = false },
                            pinned = pinned, locked = locked, onTogglePin = onTogglePin, onToggleLock = onToggleLock,
                            onRename = onRename, onDelete = onDelete)
                    }
                    Text(name, style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(if (locked) "Unlock to view" else "$itemCount ${if (itemCount == 1) "file" else "files"}",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FolderIcon(itemCount = itemCount, locked = false, pinned = false, size = 52.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(name, style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(if (locked) "Unlock to view" else "$itemCount ${if (itemCount == 1) "file" else "files"}",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                    }
                    if (locked || pinned) Icon(
                        if (locked) Icons.Outlined.Lock else Icons.Filled.PushPin,
                        contentDescription = if (locked) "Locked" else "Pinned",
                        tint = if (locked) colors.onSurfaceVariant else colors.primary,
                        modifier = Modifier.size(17.dp),
                    )
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Open folder", tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp))
                    FolderActions(menuOpen = menuOpen, onMenuOpen = { menuOpen = true }, onMenuDismiss = { menuOpen = false },
                        pinned = pinned, locked = locked, onTogglePin = onTogglePin, onToggleLock = onToggleLock,
                        onRename = onRename, onDelete = onDelete)
                }
            }
        }
    }
}

@Composable
private fun FolderIcon(itemCount: Int, locked: Boolean, pinned: Boolean, size: androidx.compose.ui.unit.Dp) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(colors.surfaceVariant.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(if (itemCount == 0) R.drawable.ic_recall_folder_empty else R.drawable.ic_recall_folder_populated),
            contentDescription = if (itemCount == 0) "Empty folder" else "Folder with files",
            modifier = Modifier.size(size * 0.86f).alpha(0.84f),
            contentScale = ContentScale.Fit,
        )
        if (locked) Box(
            Modifier.align(Alignment.BottomEnd).padding(2.dp).size(17.dp).clip(CircleShape).background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Lock, "Locked folder", tint = colors.onSurfaceVariant, modifier = Modifier.size(11.dp))
        } else if (pinned) Spacer(
            Modifier.align(Alignment.BottomEnd).padding(4.dp).size(7.dp).clip(CircleShape).background(colors.primary),
        )
    }
}

@Composable
private fun FolderActions(
    menuOpen: Boolean,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    pinned: Boolean,
    locked: Boolean,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Box {
        IconButton(onClick = onMenuOpen, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Outlined.MoreVert, "Folder options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = onMenuDismiss) {
            DropdownMenuItem(
                text = { Text(if (pinned) "Remove from Pinned" else "Pin to Files") },
                leadingIcon = { Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, null) },
                onClick = { onMenuDismiss(); onTogglePin() },
            )
            DropdownMenuItem(
                text = { Text(if (locked) "Unlock folder" else "Lock folder") },
                leadingIcon = { Icon(if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock, null) },
                onClick = { onMenuDismiss(); onToggleLock() },
            )
            DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                onClick = { onMenuDismiss(); onRename() })
            DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { onMenuDismiss(); onDelete() })
        }
    }
}
