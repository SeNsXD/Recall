package com.recall.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.recall.app.data.local.MemoryEntity
import com.recall.app.model.MemoryType
import com.recall.app.ui.util.formatMemoryDate

/** A saved Memory shown with the standard Recall row. Used by Home and Recall. */
@Composable
fun SavedMemoryItem(
    memory: MemoryEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    typeLabel: String? = null,
) {
    val preview = memory.note?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }
    val saved = formatMemoryDate(memory.createdAt)
    MemoryItem(
        title = memory.title,
        subtitle = preview ?: saved,
        extra = if (preview != null) saved else null,
        type = MemoryType.Note,
        tag = memory.category,
        typeLabel = typeLabel,
        onClick = onClick,
        modifier = modifier,
    )
}
