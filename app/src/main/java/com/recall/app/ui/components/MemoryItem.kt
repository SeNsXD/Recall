package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import java.io.File
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.app.model.MemoryType
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallWarning

@Composable
private fun MemoryType.tint() = when (this) {
    MemoryType.Note -> RecallAccent
    MemoryType.Thing -> RecallWarning
    MemoryType.Screenshot -> RecallCategory.Screenshots.tint
    MemoryType.Receipt -> RecallCategory.Receipts.tint
    MemoryType.Reminder -> RecallWarning
    MemoryType.File -> RecallCategory.Files.tint
}

fun MemoryType.icon(): ImageVector = when (this) {
    MemoryType.Note -> Icons.Outlined.BookmarkBorder
    MemoryType.Thing -> Icons.Outlined.Inventory2
    MemoryType.Screenshot -> Icons.Outlined.Image
    MemoryType.Receipt -> Icons.Outlined.ReceiptLong
    MemoryType.Reminder -> Icons.Outlined.NotificationsNone
    MemoryType.File -> Icons.Outlined.Description
}

/** Compact row used on Home (recent) and Recall (results). */
@Composable
fun MemoryItem(
    title: String,
    subtitle: String,
    type: MemoryType,
    modifier: Modifier = Modifier,
    extra: String? = null,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
    thumbnail: File? = null,
    /** Small caps label above the title (e.g. "Memory", "Thing"). Null keeps the row as it was. */
    typeLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    compact: Boolean = false,
) {
    var thumbFailed by remember(thumbnail?.path) { mutableStateOf(false) }
    RecallCard(modifier = modifier.fillMaxWidth(), onClick = onClick, contentPadding = if (compact) 9.dp else 12.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 32.dp else 36.dp)
                    .background(type.tint().copy(alpha = .15f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnail != null && !thumbFailed) {
                    ThingPhotoImage(
                        file = thumbnail,
                        onFailed = { thumbFailed = true },
                        modifier = Modifier
                            .size(if (compact) 32.dp else 36.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                } else {
                    Icon(
                        type.icon(),
                        contentDescription = null,
                        tint = type.tint(),
                        modifier = Modifier.size(if (compact) 16.dp else 18.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                if (typeLabel != null) {
                    Text(
                        typeLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = type.tint(),
                        maxLines = 2,
                    )
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (extra != null) {
                    Text(
                        extra,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (tag != null) {
                Text(
                    tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            trailing?.invoke()
        }
    }
}

