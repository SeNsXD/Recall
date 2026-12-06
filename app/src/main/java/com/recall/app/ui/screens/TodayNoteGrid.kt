package com.recall.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.recall.app.RecallApplication
import com.recall.app.data.local.MemoryEntity
import com.recall.app.ui.components.SwipeToDeleteSticky
import com.recall.app.ui.components.stickyToneFor
import com.recall.app.ui.util.StickyListFormatter
import com.recall.app.ui.util.StickyTextFormatter
import java.io.File

/** Every note tile on the Today page has this height, whatever it holds. */
private val TodayNoteTileHeight = 148.dp
private val TodayNoteTileShape = RoundedCornerShape(20.dp)

/**
 * The latest notes on Today: two columns, every tile the same size. A tile is one of
 * - only photos: the first photo fills the tile, with "+N" when the note has more;
 * - only text: the text;
 * - text and photos: the text with a small first photo bottom right, with "+N" on it when there are more.
 * A locked note shows a lock and no content.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TodayNoteGrid(
    notes: List<MemoryEntity>,
    selected: Set<Long>,
    onOpen: (Long) -> Unit,
    onSelect: (Long) -> Unit,
    onLongClick: (Long) -> Unit,
    onDelete: (Long) -> Unit = {},
    onShare: (MemoryEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val selecting = selected.isNotEmpty()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        notes.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { memory ->
                    key(memory.id) {
                        SwipeToDeleteSticky(
                            onDelete = { onDelete(memory.id) },
                            onShare = { onShare(memory) },
                            enabled = !selecting,
                            modifier = Modifier.weight(1f),
                        ) {
                            TodayNoteTile(
                                memory = memory,
                                selected = memory.id in selected,
                                onClick = { if (selecting) onSelect(memory.id) else onOpen(memory.id) },
                                onLongClick = { onLongClick(memory.id) },
                                selectionMode = selecting,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TodayNoteTile(
    memory: MemoryEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selectionMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tone = stickyToneFor(memory.id)
    val app = LocalContext.current.applicationContext as RecallApplication
    val locked = memory.locked
    val files: List<File> = remember(memory.imagePaths, memory.imagePath, locked) {
        if (locked) emptyList() else memory.images().mapNotNull { app.memoryRepository.photoFile(it).takeIf { f -> f.isFile } }
    }
    val text = remember(memory.title, memory.note) {
        val title = memory.title.trim().takeUnless { it == "Photo note" }.orEmpty()
        joinStickyText(title, memory.note).trim()
    }
    val checklistProgress = remember(text) {
        StickyListFormatter.parseChecklistProgress(text)
    }
    val formattedText = remember(text, tone) {
        StickyTextFormatter.formatCardText(
            text = text,
            ink = tone.ink,
            paper = tone.paper,
            accent = tone.accent,
        )
    }
    val extra = files.size - 1
    // Hold a photo on its own to copy or share it (same bar as on the Sticky Notes page). While notes are being
    // selected, holding a photo still just selects the note.
    var heldImage by remember { mutableStateOf<File?>(null) }
    val photoHold = Modifier.combinedClickable(
        role = Role.Button,
        onClick = onClick,
        onLongClick = { if (selectionMode) onLongClick() else heldImage = files.firstOrNull() },
    )
    val description = when {
        locked -> "Locked note"
        else -> buildString {
            append(if (text.isBlank()) "Photo note" else "Note: " + text.take(80).replace('\n', ' '))
            if (files.isNotEmpty()) append(", ${files.size} ${if (files.size == 1) "photo" else "photos"}")
        }
    }
    Box(
        modifier
            .height(TodayNoteTileHeight)
            .clip(TodayNoteTileShape)
            .background(tone.wash)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick),
    ) {
        when {
            locked -> Column(
                Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = tone.ink, modifier = Modifier.size(22.dp))
                Text("Locked note", color = tone.ink, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            }
            files.isNotEmpty() && text.isBlank() -> {
                AsyncImage(model = files.first(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(photoHold))
                if (extra > 0) NoteCountBadge(extra, Modifier.align(Alignment.TopStart).padding(8.dp))
            }
            files.isNotEmpty() -> {
                if (checklistProgress.hasChecklist) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 10.dp),
                    ) {
                        Icon(
                            imageVector = if (checklistProgress.isAllDone) Icons.Filled.CheckCircle else Icons.Outlined.CheckBox,
                            contentDescription = null,
                            tint = if (checklistProgress.isAllDone) tone.accent else tone.ink.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = checklistProgress.displayText(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                            color = tone.ink.copy(alpha = 0.85f),
                        )
                    }
                }
                Text(
                    text = formattedText,
                    color = tone.ink,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopStart).padding(
                        start = 14.dp,
                        top = if (checklistProgress.hasChecklist) 32.dp else 12.dp,
                        end = 14.dp,
                        bottom = 74.dp,
                    ),
                )
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp).size(64.dp).clip(RoundedCornerShape(14.dp)).then(photoHold),
                ) {
                    AsyncImage(model = files.first(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (extra > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        Text("+$extra", color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
            else -> {
                if (checklistProgress.hasChecklist) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 10.dp),
                    ) {
                        Icon(
                            imageVector = if (checklistProgress.isAllDone) Icons.Filled.CheckCircle else Icons.Outlined.CheckBox,
                            contentDescription = null,
                            tint = if (checklistProgress.isAllDone) tone.accent else tone.ink.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = checklistProgress.displayText(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                            color = tone.ink.copy(alpha = 0.85f),
                        )
                    }
                }
                Text(
                    text = formattedText,
                    color = tone.ink,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
                    maxLines = if (checklistProgress.hasChecklist) 5 else 6,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopStart).padding(
                        start = 14.dp,
                        top = if (checklistProgress.hasChecklist) 32.dp else 14.dp,
                        end = 14.dp,
                        bottom = 14.dp,
                    ),
                )
            }
        }
        // The selection ring sits on top so it shows over photos too.
        if (selected) Box(
            Modifier.fillMaxSize().border(2.dp, tone.accent.copy(alpha = 0.95f), TodayNoteTileShape),
        )
    }
    heldImage?.let { file -> com.recall.app.ui.components.StickyImageActionDialog(file) { heldImage = null } }
}

@Composable
private fun NoteCountBadge(count: Int, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.60f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text("+$count", color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}
