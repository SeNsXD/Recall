package com.recall.app.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** File card used by the Files browser in both its compact list and visual grid layouts. */
@Composable
fun FilesBrowserCard(
    title: String,
    fileName: String,
    meta: String,
    mimeType: String?,
    icon: ImageVector,
    file: File,
    mode: ViewMode,
    available: Boolean,
    locked: Boolean,
    pinned: Boolean,
    selected: Boolean,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val grid = mode == ViewMode.Grid
    val isImage = !locked && available && mimeType?.startsWith("image/", ignoreCase = true) == true
    val isPdf = !locked && available && (mimeType.equals("application/pdf", true) || file.name.endsWith(".pdf", true))
    val isVideo = !locked && available && (mimeType?.startsWith("video/", ignoreCase = true) == true ||
        file.extension.lowercase() in setOf("mp4", "3gp", "webm", "mkv", "mov"))
    val typeLabel = fileName.substringAfterLast('.', "").take(4)
        .ifBlank { if (locked) "LOCK" else mimeType?.substringAfter('/')?.take(4) ?: "FILE" }
        .ifBlank { "FILE" }.uppercase()
    val displayTitle = if (locked) "Locked file" else title
    val displayMeta = if (locked) "Unlock to view" else if (available) meta else "File unavailable"
    var menuOpen by remember(file.path) { mutableStateOf(false) }
    var confirmDelete by remember(file.path) { mutableStateOf(false) }

    RecallCard(
        Modifier.fillMaxWidth(),
        onClick = onClick,
        onLongClick = onLongClick,
        contentPadding = if (grid) 10.dp else 8.dp,
        selected = selected,
        borderless = true,
    ) {
        if (grid) {
            Box(
                Modifier.fillMaxWidth().height(126.dp).clip(RoundedCornerShape(15.dp))
                    .background(colors.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                FileBrowserPreview(file, isImage, isPdf, isVideo, locked, icon, Modifier.fillMaxSize(), 34.dp)
                if (locked || pinned) {
                    Box(
                        Modifier.align(Alignment.TopStart).padding(8.dp).size(28.dp)
                            .clip(CircleShape).background(colors.surface.copy(alpha = 0.94f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            when {
                                locked -> Icons.Outlined.Lock
                                else -> Icons.Filled.PushPin
                            },
                            contentDescription = if (locked) "Locked" else "Pinned",
                            tint = if (locked) colors.onSurfaceVariant else colors.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                FileOptionsMenu(
                    expanded = menuOpen,
                    onOpen = { menuOpen = true },
                    onDismiss = { menuOpen = false },
                    pinned = pinned,
                    locked = locked,
                    onTogglePin = onTogglePin,
                    onToggleLock = onToggleLock,
                    onShare = onShare,
                    onDelete = { confirmDelete = true },
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                )
                Box(
                    Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(999.dp))
                        .background(colors.surface.copy(alpha = 0.92f)).padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(typeLabel, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(displayTitle, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (displayMeta.isNotBlank()) Text(
                displayMeta,
                style = MaterialTheme.typography.bodySmall,
                color = if (available || locked) colors.onSurfaceVariant else colors.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 76.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                        .background(colors.primary.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    FileBrowserPreview(file, isImage, isPdf, isVideo, locked, icon, Modifier.fillMaxSize(), 22.dp)
                    if (!locked && !isImage && !isPdf && !isVideo) Box(
                        Modifier.align(Alignment.BottomEnd).padding(3.dp).clip(RoundedCornerShape(5.dp))
                            .background(colors.surface.copy(alpha = 0.94f)).padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Text(typeLabel, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Clip)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(displayTitle, style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (displayMeta.isNotBlank()) Text(
                        displayMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (available || locked) colors.onSurfaceVariant else colors.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (locked || pinned) Icon(
                    if (locked) Icons.Outlined.Lock else Icons.Outlined.PushPin,
                    contentDescription = if (locked) "Locked" else "Pinned",
                    tint = if (locked) colors.onSurfaceVariant else colors.primary,
                    modifier = Modifier.size(17.dp),
                )
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Open file", tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp))
                FileOptionsMenu(
                    expanded = menuOpen,
                    onOpen = { menuOpen = true },
                    onDismiss = { menuOpen = false },
                    pinned = pinned,
                    locked = locked,
                    onTogglePin = onTogglePin,
                    onToggleLock = onToggleLock,
                    onShare = onShare,
                    onDelete = { confirmDelete = true },
                )
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Move to Bin?") },
        text = { Text("Move \"$displayTitle\" to the Bin? You can restore it for 30 days.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Move to Bin", color = colors.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun FileOptionsMenu(
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    pinned: Boolean,
    locked: Boolean,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        IconButton(onClick = onOpen, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Outlined.MoreVert, "More file options", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            DropdownMenuItem(
                text = { Text(if (pinned) "Remove from Pinned" else "Pin in Files") },
                leadingIcon = { Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, null) },
                onClick = { onDismiss(); onTogglePin() },
            )
            DropdownMenuItem(
                text = { Text(if (locked) "Unlock file" else "Lock file") },
                leadingIcon = { Icon(if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock, null) },
                onClick = { onDismiss(); onToggleLock() },
            )
            DropdownMenuItem(
                text = { Text("Share") },
                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                enabled = !locked,
                onClick = { onDismiss(); onShare() },
            )
            DropdownMenuItem(
                text = { Text("Move to Bin", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                enabled = !locked,
                onClick = { onDismiss(); onDelete() },
            )
        }
    }
}

@Composable
private fun FileBrowserPreview(
    file: File,
    isImage: Boolean,
    isPdf: Boolean,
    isVideo: Boolean,
    locked: Boolean,
    icon: ImageVector,
    modifier: Modifier,
    iconSize: androidx.compose.ui.unit.Dp,
) {
    when {
        locked -> Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(iconSize))
        isImage -> AsyncImage(
            model = file,
            contentDescription = "Preview of ${file.name}",
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
        isPdf -> PdfFileThumb(file, modifier)
        isVideo -> VideoFileThumb(file, modifier)
        else -> Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun VideoFileThumb(file: File, modifier: Modifier = Modifier) {
    val frame by produceState<Bitmap?>(initialValue = null, key1 = file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    retriever.release()
                }
            }.getOrNull()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (frame != null) Image(
            bitmap = frame!!.asImageBitmap(),
            contentDescription = "Video preview of ${file.name}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        ) else Icon(Icons.Filled.PlayArrow, contentDescription = "Video file", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(15.dp))
        }
    }
}
