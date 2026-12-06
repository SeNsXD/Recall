package com.recall.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.recall.app.data.local.ThingEntity
import com.recall.app.model.MemoryType
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallTextSecondary
import java.io.File

/** A Thing shown with the standard Recall row: photo thumbnail if it has one, otherwise the Thing icon. */
@Composable
fun SavedThingItem(
    thing: ThingEntity,
    thumbnail: File?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    typeLabel: String? = null,
    isPinned: Boolean = false,
    onPinClick: (() -> Unit)? = null,
    compact: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    MemoryItem(
        title = thing.name,
        subtitle = thing.location,
        extra = thing.note?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() },
        type = MemoryType.Thing,
        thumbnail = thumbnail,
        typeLabel = typeLabel,
        onClick = onClick,
        modifier = modifier,
        trailing = trailingContent ?: onPinClick?.let { pinAction ->
            {
                IconButton(onClick = pinAction) {
                    Icon(
                        imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Unpin from Home" else "Pin to Home",
                        tint = if (isPinned) RecallAccent else RecallTextSecondary,
                    )
                }
            }
        },
        compact = compact,
    )
}
