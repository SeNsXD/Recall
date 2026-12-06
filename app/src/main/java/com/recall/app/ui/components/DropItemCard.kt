package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File

fun dropIconFor(mimeType: String?): ImageVector {
    val m = mimeType?.lowercase().orEmpty()
    return when {
        m.startsWith("image/") -> Icons.Outlined.Image
        m.startsWith("video/") -> Icons.Outlined.Movie
        m.startsWith("audio/") -> Icons.Outlined.MusicNote
        m == "application/pdf" || m.startsWith("text/") || "word" in m || "document" in m || "sheet" in m || "presentation" in m || "excel" in m || "powerpoint" in m -> Icons.Outlined.Description
        "zip" in m || "rar" in m || "7z" in m || "tar" in m || "gzip" in m -> Icons.Outlined.FolderZip
        else -> Icons.Outlined.InsertDriveFile
    }
}

@Composable
fun DropItemCard(
    name: String,
    meta: String,
    mimeType: String?,
    available: Boolean,
    onOpen: () -> Unit,
    onSave: (() -> Unit)? = null,
    previewFile: File? = null,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    isPinned: Boolean = false,
    isLocked: Boolean = false,
    onPinClick: (() -> Unit)? = null,
    onLockClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    borderColor: androidx.compose.ui.graphics.Color? = null,
    borderless: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val isImage = !isLocked && mimeType?.startsWith("image/", ignoreCase = true) == true && previewFile?.isFile == true
    val lockTint = colors.primary
    RecallCard(modifier = modifier.fillMaxWidth(), onClick = onOpen, onLongClick = onLongClick, contentPadding = if (compact) 9.dp else 12.dp, selected = selected, borderColor = borderColor, borderless = borderless) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (isImage) {
                AsyncImage(
                    model = previewFile,
                    contentDescription = "Preview of $name",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(if (compact) 42.dp else 58.dp).clip(RoundedCornerShape(13.dp)),
                )
            } else {
                Box(Modifier.size(if (compact) 42.dp else 58.dp).background(colors.surfaceVariant, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    Icon(if (isLocked) Icons.Outlined.Lock else dropIconFor(mimeType), null, tint = if (isLocked) lockTint else colors.primary, modifier = Modifier.size(if (compact) 20.dp else 24.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(if (isLocked) "Locked file" else name, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (isLocked) "Unlock to view" else if (available) meta else "File unavailable", style = MaterialTheme.typography.bodySmall, color = if (available || isLocked) colors.onSurfaceVariant else colors.error)
            }
            if (onPinClick != null && onLockClick != null) {
                LibraryCardActions(isPinned, isLocked, onPinClick, onLockClick)
            } else if (onLockClick != null) {
                IconButton(onClick = onLockClick, modifier = Modifier.size(if (compact) 36.dp else 40.dp)) {
                    Icon(
                        if (isLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                        if (isLocked) "Unlock file" else "Lock file",
                        tint = lockTint,
                    )
                }
            }

        }
        if(onSave!=null)Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(if (compact) 36.dp else 48.dp)) { Icon(Icons.Outlined.MoreVert, "More options for $name", tint = colors.onSurfaceVariant) }
                RecallDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    RecallMenuItem("Save", { menuOpen = false; onSave() }, Icons.Outlined.SaveAlt)
                }
            }
        }
    }
}
