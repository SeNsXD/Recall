package com.recall.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.PasswordVaultEntry
import com.recall.app.data.WarrantyMeta
import com.recall.app.data.local.CustomLibraryEntryEntity
import com.recall.app.data.local.FileItemEntity
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import com.recall.app.data.local.MemoryEntity
import com.recall.app.data.local.ReminderEntity
import com.recall.app.data.local.SmartNoteEntity
import com.recall.app.data.secureFields
import com.recall.app.ui.navigation.excludeFromPageSwipe
import com.recall.app.ui.theme.recallSuccessColor
import java.util.Locale

data class QuickSearchItem(
    val id: String,
    val categoryLabel: String,
    val title: String,
    val subtitle: String,
    val copyText: String,
    val copyLabel: String,
    val icon: ImageVector,
    val accentColor: Color,
)

fun searchRecallStoredItems(
    query: String,
    passwords: List<PasswordVaultEntry>,
    memories: List<MemoryEntity>,
    customEntries: List<CustomLibraryEntryEntity>,
    files: List<FileItemEntity>,
    reminders: List<ReminderEntity>,
    smartNotes: List<SmartNoteEntity> = emptyList(),
    knowledgeItems: List<KnowledgeEntity> = emptyList(),
): List<QuickSearchItem> {
    val q = query.trim().lowercase(Locale.ROOT)
    if (q.isBlank()) return emptyList()

    val results = mutableListOf<QuickSearchItem>()
    val defunctCategories = setOf("spendings", "things", "savesomething", "save something")

    // 1. Passwords (search title, username, website, note) - only non-deleted entries
    passwords.filter { it.deletedAt == 0L }
        .filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.username.lowercase(Locale.ROOT).contains(q) ||
                it.website.lowercase(Locale.ROOT).contains(q) ||
                it.note.lowercase(Locale.ROOT).contains(q)
        }
        .forEach { entry ->
            val copyVal = entry.password.ifBlank { entry.username }
            val copyType = if (entry.password.isNotBlank()) "Password" else "Username"
            val sub = entry.username.ifBlank { entry.effectiveWebsite }.ifBlank { "Saved credential" }
            results.add(
                QuickSearchItem(
                    id = "pass_${entry.id}",
                    categoryLabel = "Password",
                    title = entry.title.ifBlank { "Password" },
                    subtitle = sub,
                    copyText = copyVal,
                    copyLabel = copyType,
                    icon = Icons.Outlined.Key,
                    accentColor = Color(0xFF4F78D8),
                )
            )
        }

    // 2. Cards in Custom Library (Your Cards: Pan, Aadhaar, Licence, Bank card, etc.)
    customEntries.filter { it.id > 0 }.forEach { entry ->
        val secure = entry.secureFields()
        val num = secure?.number.orEmpty()
        val holder = secure?.holder.orEmpty()
        val kindLabel = secure?.kind?.label ?: "Card"
        val searchable = "${entry.title} $num $holder ${entry.note.orEmpty()} $kindLabel".lowercase(Locale.ROOT)
        if (searchable.contains(q)) {
            val copyVal = num.ifBlank { entry.title }
            val sub = if (num.isNotBlank()) {
                val last4 = if (num.length >= 4) num.takeLast(4) else num
                "•••• $last4 · $holder".trim(' ', '·')
            } else entry.note.orEmpty()
            results.add(
                QuickSearchItem(
                    id = "card_${entry.id}",
                    categoryLabel = kindLabel,
                    title = entry.title.ifBlank { kindLabel },
                    subtitle = sub.ifBlank { "Stored card" },
                    copyText = copyVal,
                    copyLabel = "Card details",
                    icon = Icons.Outlined.CreditCard,
                    accentColor = Color(0xFF1E9E76),
                )
            )
        }
    }

    // 3. Smart Notes (Active on-device notes)
    smartNotes.filter { it.id > 0 && !it.isLocked }
        .filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.content.lowercase(Locale.ROOT).contains(q)
        }
        .forEach { note ->
            results.add(
                QuickSearchItem(
                    id = "smart_note_${note.id}",
                    categoryLabel = "Smart Note",
                    title = note.title.ifBlank { "Untitled Note" },
                    subtitle = note.content.lines().firstOrNull { it.isNotBlank() } ?: "Empty note",
                    copyText = note.content.ifBlank { note.title },
                    copyLabel = "Note",
                    icon = Icons.Outlined.EditNote,
                    accentColor = Color(0xFF3E7BFA),
                )
            )
        }

    // 4. Sticky Notes (Only real user-created notes, ignore demo IDs and defunct categories)
    memories.filter { it.id > 0 && !it.locked }
        .filter { mem ->
            val cat = mem.category?.trim()?.lowercase(Locale.ROOT).orEmpty()
            cat !in defunctCategories
        }
        .filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.note.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                it.category.orEmpty().lowercase(Locale.ROOT).contains(q)
        }
        .forEach { mem ->
            val isCardCategory = mem.category?.equals("Cards", ignoreCase = true) == true
            val copyVal = mem.note?.ifBlank { mem.title } ?: mem.title
            val catLabel = if (isCardCategory) "Card" else if (mem.category.isNullOrBlank()) "Sticky Note" else mem.category
            results.add(
                QuickSearchItem(
                    id = "mem_${mem.id}",
                    categoryLabel = catLabel,
                    title = mem.title.ifBlank { "Sticky Note" },
                    subtitle = mem.note.orEmpty().lines().firstOrNull { it.isNotBlank() } ?: "No content",
                    copyText = copyVal,
                    copyLabel = catLabel,
                    icon = if (isCardCategory) Icons.Outlined.CreditCard else Icons.Outlined.Description,
                    accentColor = if (isCardCategory) Color(0xFF1E9E76) else Color(0xFF7E57C2),
                )
            )
        }

    // 5. Documents & Files (Only real files)
    files.filter { it.id > 0 }
        .filter {
            it.displayName.lowercase(Locale.ROOT).contains(q) ||
                it.title.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                it.description.orEmpty().lowercase(Locale.ROOT).contains(q)
        }.forEach { file ->
            results.add(
                QuickSearchItem(
                    id = "file_${file.id}",
                    categoryLabel = "Document",
                    title = file.title?.ifBlank { file.displayName } ?: file.displayName,
                    subtitle = file.displayName,
                    copyText = file.displayName,
                    copyLabel = "Document name",
                    icon = Icons.Outlined.Description,
                    accentColor = Color(0xFFD97706),
                )
            )
        }

    // 6. Reminders (Only real reminders)
    reminders.filter { it.id > 0 }
        .filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.note.orEmpty().lowercase(Locale.ROOT).contains(q)
        }.forEach { rem ->
            results.add(
                QuickSearchItem(
                    id = "rem_${rem.id}",
                    categoryLabel = "Reminder",
                    title = rem.title,
                    subtitle = rem.note.orEmpty().ifBlank { "Scheduled reminder" },
                    copyText = rem.title,
                    copyLabel = "Reminder",
                    icon = Icons.Outlined.Notifications,
                    accentColor = Color(0xFF0D9488),
                )
            )
        }

    // 7. Subscriptions, Warranties & Receipts (Only real user items)
    knowledgeItems.filter {
        it.id > 0 && it.type in setOf(
            KnowledgeType.SUBSCRIPTION.name,
            KnowledgeType.WARRANTY.name,
            KnowledgeType.RECEIPT.name,
        )
    }.forEach { item ->
        val displayNote = if (item.type == KnowledgeType.WARRANTY.name) {
            WarrantyMeta.display(item.note)
        } else {
            item.note.orEmpty()
        }
        val searchable = "${item.title} $displayNote ${item.extractedText.orEmpty()}".lowercase(Locale.ROOT)
        if (searchable.contains(q)) {
            val (label, icon, tint) = when (item.type) {
                KnowledgeType.SUBSCRIPTION.name -> Triple("Subscription", Icons.Outlined.Autorenew, Color(0xFFEA580C))
                KnowledgeType.WARRANTY.name -> Triple("Warranty", Icons.Outlined.VerifiedUser, Color(0xFF16A34A))
                else -> Triple("Receipt", Icons.Outlined.ReceiptLong, Color(0xFF6366F1))
            }
            val sub = displayNote.lines().firstOrNull { it.isNotBlank() } ?: label
            results.add(
                QuickSearchItem(
                    id = "know_${item.id}",
                    categoryLabel = label,
                    title = item.title.ifBlank { label },
                    subtitle = sub,
                    copyText = displayNote.ifBlank { item.title },
                    copyLabel = label,
                    icon = icon,
                    accentColor = tint,
                )
            )
        }
    }

    return results
}

@Composable
fun QuickToolsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = cs.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = "Search",
                tint = cs.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(cs.primary),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            "Search passwords, cards, docs, notes…",
                            style = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurfaceVariant, fontSize = 14.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickToolsSearchResults(
    items: List<QuickSearchItem>,
    onCopy: (QuickSearchItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    if (items.isEmpty()) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(cs.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.SearchOff, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
                Text(
                    "No stored items found",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface,
                )
                Text(
                    "Try searching by note title, document, password, or card details",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${items.size} results · Swipe or tap to copy",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = cs.primary,
                )
            }
            items.forEach { item ->
                key(item.id) {
                    QuickSearchSwipeCard(item = item, onCopy = { onCopy(item) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSearchSwipeCard(
    item: QuickSearchItem,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val successColor = recallSuccessColor()
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onCopy()
                false
            } else true
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        modifier = modifier.fillMaxWidth().excludeFromPageSwipe(),
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val isStart = direction == SwipeToDismissBoxValue.StartToEnd
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(22.dp))
                    .background(successColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isStart) Icon(Icons.Outlined.ContentCopy, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Text(
                        "Copy ${item.copyLabel}",
                        style = MaterialTheme.typography.labelLarge.copy(color = Color.White, fontWeight = FontWeight.Bold),
                    )
                    if (!isStart) Icon(Icons.Outlined.ContentCopy, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = cs.surfaceContainerLow,
            onClick = onCopy,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(item.accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(item.icon, contentDescription = null, tint = item.accentColor, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = CircleShape,
                            color = cs.secondaryContainer,
                        ) {
                            Text(
                                item.categoryLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
                                color = cs.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalIconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = "Copy ${item.copyLabel}",
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}
