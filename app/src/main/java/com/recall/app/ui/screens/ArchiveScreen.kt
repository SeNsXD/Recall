package com.recall.app.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.RecallApplication
import com.recall.app.data.customCardKey
import com.recall.app.data.customEntryKey
import com.recall.app.ui.components.EmptyStateArt
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.components.recallEmptyStateItem
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.util.formatMemoryDate
import kotlinx.coroutines.flow.*

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.font.FontWeight
import com.recall.app.data.local.MemoryEntity
import com.recall.app.ui.components.StickyNoteCard
import com.recall.app.ui.components.stickyToneFor
import com.recall.app.ui.navigation.Routes

data class ArchivedRow(
    val key: String,
    val title: String,
    val type: String,
    val lockKeys: Set<String>,
    val at: Long,
    val snippet: String = "",
    val memory: MemoryEntity? = null,
)

/** Lists archived items and restores them. Items are never deleted here; Delete stays where it was. */
class ArchiveViewModel(app: Application) : AndroidViewModel(app) {
    private val a = app as RecallApplication
    val lockedKeys = a.libraryCardStateRepository.lockedKeys
    val rows: StateFlow<List<ArchivedRow>?> = combine(
        combine(a.memoryRepository.observeAll(), a.thingRepository.observeAll(), a.fileRepository.observeAll(), a.knowledgeRepository.observeAll()) { m, t, f, k -> listOf(m, t, f, k) },
        a.customLibraryRepository.cards, a.customLibraryRepository.allEntries, a.archiveRepository.keys,
    ) { core, cards, entries, hidden ->
        @Suppress("UNCHECKED_CAST")
        val m = core[0] as List<com.recall.app.data.local.MemoryEntity>
        @Suppress("UNCHECKED_CAST")
        val t = core[1] as List<com.recall.app.data.local.ThingEntity>
        @Suppress("UNCHECKED_CAST")
        val f = core[2] as List<com.recall.app.data.local.FileItemEntity>
        @Suppress("UNCHECKED_CAST")
        val k = core[3] as List<com.recall.app.data.local.KnowledgeEntity>
        buildList {
            RecallCategory.entries.forEach { cat ->
                val key = "category-${cat.name}"
                add(ArchivedRow(key, cat.label, "Library Card", setOf(key), 0L))
            }
            m.forEach {
                add(
                    ArchivedRow(
                        key = "memory-${it.id}",
                        title = it.title,
                        type = "Saved Note",
                        lockKeys = setOf("category-SaveSomething", "memory-${it.id}"),
                        at = it.updatedAt,
                        snippet = it.note.orEmpty(),
                        memory = it,
                    )
                )
            }
            t.forEach {
                add(
                    ArchivedRow(
                        key = "thing-${it.id}",
                        title = it.name,
                        type = "Where I Put It",
                        lockKeys = setOf("category-Things", "thing-${it.id}"),
                        at = it.updatedAt,
                        snippet = listOf(it.location, it.note.orEmpty()).filter { s -> s.isNotBlank() }.joinToString(" · "),
                    )
                )
            }
            f.forEach {
                add(
                    ArchivedRow(
                        key = "file-${it.id}",
                        title = it.title?.takeIf { s -> s.isNotBlank() } ?: it.displayName,
                        type = "File",
                        lockKeys = setOf("category-Files", "file-${it.id}") + listOfNotNull(it.folderId?.let { folderId -> "folder-$folderId" }),
                        at = it.createdAt,
                        snippet = it.description.orEmpty(),
                    )
                )
            }
            k.forEach {
                add(
                    ArchivedRow(
                        key = "knowledge-${it.id}",
                        title = it.title,
                        type = it.type.lowercase().replaceFirstChar { c -> c.uppercase() },
                        lockKeys = setOfNotNull(
                            when (it.type) {
                                "SCREENSHOT" -> "category-Screenshots"
                                "RECEIPT" -> "category-Receipts"
                                "WARRANTY" -> "category-Warranties"
                                "SUBSCRIPTION" -> "category-Subscriptions"
                                else -> null
                            }
                        ) + "knowledge-${it.id}",
                        at = it.updatedAt,
                        snippet = it.note.orEmpty(),
                    )
                )
            }
            cards.forEach { card ->
                add(ArchivedRow(customCardKey(card.id), card.name, "Library Card", setOf(customCardKey(card.id)), card.createdAt))
            }
            entries.forEach { e ->
                val card = cards.firstOrNull { it.id == e.cardId } ?: return@forEach
                add(ArchivedRow(customEntryKey(e.id), e.title, card.name, setOf(customCardKey(card.id)), e.updatedAt, e.note.orEmpty()))
            }
        }.filter { it.key in hidden }.sortedByDescending { it.at }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun restore(key: String) = a.archiveRepository.restore(key)
}

@Composable
fun ArchiveScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    onOpen: ((String) -> Unit)? = null,
    vm: ArchiveViewModel = viewModel(),
) {
    val rows by vm.rows.collectAsState()
    val locked by vm.lockedKeys.collectAsState()
    val visible = rows
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp, 16.dp, 20.dp, 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeader(
                title = "Archive",
                subtitle = if (visible.isNullOrEmpty()) "Hidden, not deleted. Restore anytime." else "${visible.size} item${if (visible.size == 1) "" else "s"} · tap any sticky note to open & edit",
                onBack = onBack,
                inlineWithBackTitle = true,
            )
        }
        if (visible == null) {
            item { Text("Loading…", color = RecallTextSecondary) }
        } else if (visible.isEmpty()) {
            recallEmptyStateItem(
                tint = colors.primary,
                art = EmptyStateArt.Cards,
                title = "Nothing archived",
                message = "Archived cards, notes and items stay hidden here until you restore them.",
            )
        } else {
            items(visible, key = { it.key }) { row ->
                val note = row.memory
                if (note != null) {
                    val tone = stickyToneFor(note.id)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StickyNoteCard(
                            memory = note,
                            onClick = if (onOpen != null) { { onOpen(Routes.editMemory(note.id)) } } else null,
                            longForm = true,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
                        )
                        Surface(
                            onClick = { vm.restore(row.key); onMessage("Restored") },
                            shape = CircleShape,
                            color = tone.paper,
                            border = BorderStroke(1.dp, tone.accent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().height(34.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Restore, contentDescription = "Restore note", tint = tone.accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = tone.ink)
                            }
                        }
                    }
                } else {
                    val masked = row.type != "Library Card" && row.lockKeys.any(locked::contains)
                    val dateLabel = remember(row.at) { if (row.at > 0L) formatMemoryDate(row.at) else "" }
                    RecallCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (masked) Icons.Outlined.Lock else archiveTypeIcon(row.type),
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (masked) "Locked item" else row.title.ifBlank { "Untitled" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!masked && row.snippet.isNotBlank()) {
                                    Text(
                                        text = row.snippet.replace(Regex("\\s+"), " ").trim(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = row.type,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.primary.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                    if (dateLabel.isNotBlank()) {
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { vm.restore(row.key); onMessage("Restored") },
                            modifier = Modifier.fillMaxWidth().height(34.dp),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

private fun archiveTypeIcon(type: String): ImageVector = when (type.lowercase()) {
    "saved note" -> Icons.Outlined.Description
    "where i put it" -> Icons.Outlined.Place
    "file" -> Icons.Outlined.InsertDriveFile
    "library card" -> Icons.Outlined.Folder
    "screenshot" -> Icons.Outlined.Image
    "receipt" -> Icons.Outlined.ReceiptLong
    "warranty" -> Icons.Outlined.VerifiedUser
    "subscription" -> Icons.Outlined.Subscriptions
    else -> Icons.Outlined.Description
}
