package com.recall.app.ui.screens

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import com.recall.app.data.FileRepository
import com.recall.app.data.SharedVaultCategory
import com.recall.app.data.SharedVaultOrganizeResult
import com.recall.app.data.SharedVaultRepository
import com.recall.app.data.SharedVaultRouteResult
import com.recall.app.data.SharedVaultSuggestion
import com.recall.app.data.local.FileItemEntity
import com.recall.app.R
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.components.BottomActionArea
import com.recall.app.ui.components.FilePreviewDialog
import com.recall.app.ui.components.RecallFilterChip
import com.recall.app.ui.components.EmptyStateArt
import com.recall.app.ui.components.recallEmptyStateItem
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.util.RecallShare
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallArtworkAccent
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary

@Composable
fun SharedVaultScreen(
    repository: SharedVaultRepository,
    files: FileRepository,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    onRoute: (Long, SharedVaultCategory, (SharedVaultRouteResult) -> Unit) -> Unit,
    onUndoMessage: (String, () -> Unit, () -> Unit) -> Unit,
    onOrganize: (List<Long>, Boolean, (SharedVaultOrganizeResult?) -> Unit) -> Unit,
    embedded: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val sharedItems by repository.items.collectAsState(initial = emptyList())
    val suggestions by repository.suggestions.collectAsState()
    val historyItems by repository.history.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Inbox, 1 = History
    var filter by remember { mutableStateOf<SharedVaultCategory?>(null) }
    var filterMenuOpen by remember { mutableStateOf(false) }
    var organizing by remember { mutableStateOf(false) }
    var organizeResult by remember { mutableStateOf<SharedVaultOrganizeResult?>(null) }
    LaunchedEffect(repository) { repository.ensureFolder() }
    // System back from History returns to the inbox first.
    BackHandler(enabled = selectedTab == 1) { selectedTab = 0 }

    val categoryCounts = remember(sharedItems, suggestions) {
        SharedVaultCategory.entries.associateWith { category ->
            sharedItems.count { (suggestions[it.id]?.category ?: repository.categoryFor(it)) == category }
        }
    }
    val sortedCategories = remember(categoryCounts) {
        SharedVaultCategory.entries.sortedWith(
            compareByDescending<SharedVaultCategory> { (categoryCounts[it] ?: 0) > 0 }
                .thenByDescending { categoryCounts[it] ?: 0 }
                .thenBy { it.ordinal }
        )
    }

    val visibleItems = sharedItems.filter { filter == null || (suggestions[it.id]?.category ?: repository.categoryFor(it)) == filter }

    fun showUndo(result: SharedVaultRouteResult) {
        onUndoMessage(
            result.message,
            {
                scope.launch {
                    runCatching { repository.undo(result.undoToken) }
                        .onFailure { onMessage(it.localizedMessage ?: "Couldn't undo this move") }
                }
            },
            {
                scope.launch {
                    runCatching { repository.commit(result.undoToken) }
                        .onFailure { onMessage(it.localizedMessage ?: "Couldn't finish this move") }
                }
            },
        )
    }

    val accent = RecallAccent
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, top = if (embedded) 8.dp else 18.dp, end = 18.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                if (embedded) {
                    val inHistory = selectedTab == 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (inHistory) "Routing history" else "Private share inbox",
                            style = MaterialTheme.typography.labelLarge,
                            color = RecallTextSecondary,
                        )
                        Surface(
                            onClick = { selectedTab = if (inHistory) 0 else 1 },
                            shape = CircleShape,
                            color = if (inHistory) RecallAccent.copy(alpha = 0.18f) else RecallSurfaceHigh,
                            border = BorderStroke(1.dp, if (inHistory) RecallAccent.copy(alpha = 0.5f) else RecallOutline),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.History,
                                    contentDescription = if (inHistory) "Back to inbox" else "History",
                                    tint = if (inHistory) RecallAccent else RecallTextPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (inHistory) "Inbox" else "History",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (inHistory) RecallAccent else RecallTextPrimary,
                                )
                            }
                        }
                    }
                } else {
                    ScreenHeader(
                        "Shared Vault",
                        subtitle = if (selectedTab == 1) "History" else "Private share inbox",
                        subtitleStyle = MaterialTheme.typography.labelSmall,
                        onBack = { if (selectedTab == 1) selectedTab = 0 else onBack() },
                        inlineWithBackTitle = true,
                        trailing = {
                            val inHistory = selectedTab == 1
                            Box(
                                Modifier.size(44.dp).clip(CircleShape)
                                    .background(if (inHistory) RecallAccent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(role = Role.Button) { selectedTab = if (inHistory) 0 else 1 },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.History,
                                    contentDescription = if (inHistory) "Back to inbox" else "History",
                                    tint = if (inHistory) RecallAccent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        },
                    )
                }
            }
            if (selectedTab == 0) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = RecallArtworkAccent.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, RecallArtworkAccent.copy(alpha = 0.24f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Image(painterResource(R.drawable.ic_recall_shared_vault), null, Modifier.size(20.dp), contentScale = ContentScale.Fit)
                            Text("Shared items stay here while Recall suggests a category. Choose where to move each item.",
                                style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary)
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                Modifier.heightIn(min = 48.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Surface(
                                    onClick = { filterMenuOpen = true },
                                    shape = CircleShape,
                                    color = RecallSurfaceHigh,
                                    border = BorderStroke(1.dp, RecallOutline),
                                    modifier = Modifier.align(Alignment.CenterStart),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text("Filter", style = MaterialTheme.typography.labelSmall, color = RecallTextPrimary)
                                        Icon(Icons.Outlined.ArrowDropDown, contentDescription = null, tint = RecallTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                DropdownMenu(expanded = filterMenuOpen, onDismissRequest = { filterMenuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("All categories") },
                                        onClick = { filter = null; filterMenuOpen = false },
                                        trailingIcon = { if (filter == null) Icon(Icons.Outlined.Check, contentDescription = null) },
                                    )
                                    sortedCategories.forEach { category ->
                                        val cnt = categoryCounts[category] ?: 0
                                        val labelText = if (cnt > 0) "${category.label} ($cnt)" else category.label
                                        DropdownMenuItem(
                                            text = { Text(labelText) },
                                            onClick = { filter = category; filterMenuOpen = false },
                                            trailingIcon = { if (filter == category) Icon(Icons.Outlined.Check, contentDescription = null) },
                                        )
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f, fill = false),
                                shape = CircleShape,
                                color = RecallAccent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.28f)),
                            ) {
                                Text(
                                    filter?.label ?: "All",
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RecallAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = 2.dp),
                        ) {
                            item { RecallFilterChip("All", filter == null, { filter = null }, slim = true) }
                            items(sortedCategories) { category ->
                                val cnt = categoryCounts[category] ?: 0
                                val labelText = if (cnt > 0) "${category.label} ($cnt)" else category.label
                                RecallFilterChip(labelText, filter == category, { filter = category }, slim = true)
                            }
                        }
                    }
                }
                if (visibleItems.isEmpty()) {
                    recallEmptyStateItem(
                        tint = accent,
                        art = EmptyStateArt.SharedVault,
                        title = if (sharedItems.isEmpty()) "You're all caught up" else "No items in this category",
                        message = "Shared items land here first. Review the suggestion and choose where to move them.",
                    )
                } else {
                    items(visibleItems, key = { it.id }) { item ->
                        SharedVaultSwipeCard(
                            onDelete = {
                                scope.launch {
                                    runCatching { repository.moveToBin(item.id) }
                                        .onSuccess(::showUndo)
                                        .onFailure { onMessage(it.localizedMessage ?: "Couldn't remove this item") }
                                }
                            },
                            onShare = {
                                val file = files.file(item.filePath)
                                val title = item.title?.ifBlank { null } ?: item.displayName
                                RecallShare.report(
                                    RecallShare.file(
                                        context,
                                        file,
                                        title,
                                        item.mimeType,
                                        setOf(SharedVaultRepository.CARD_KEY),
                                    ),
                                    onMessage,
                                )
                            },
                        ) {
                            SharedVaultItemCard(
                                item = item,
                                suggestion = suggestions[item.id] ?: repository.suggestionFor(item),
                                onRoute = { category -> onRoute(item.id, category, ::showUndo) },
                                file = files.file(item.filePath),
                            )
                        }
                    }
                }
            } else {
                // History Tab
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("History", style = MaterialTheme.typography.titleMedium, color = RecallTextPrimary, fontWeight = FontWeight.Bold)
                            Text("Last 30 days", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary)
                        }
                        if (historyItems.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    repository.clearHistory()
                                    onMessage("History cleared")
                                }
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear All", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                if (historyItems.isEmpty()) {
                    recallEmptyStateItem(
                        tint = accent,
                        art = EmptyStateArt.SharedVault,
                        title = "No recent history",
                        message = "Items you route or organize in Shared Vault over the last 30 days will show up here.",
                    )
                } else {
                    items(historyItems, key = { it.id }) { rec ->
                        RecallCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(rec.itemName, style = MaterialTheme.typography.titleSmall, color = RecallTextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(formatRelativeTime(rec.timestamp), style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary)
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = RecallArtworkAccent.copy(alpha = 0.12f),
                                    ) {
                                        Text("Moved to ${rec.destinationLabel}", modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = RecallArtworkAccent, fontWeight = FontWeight.SemiBold)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            onClick = {
                                                scope.launch {
                                                    val ok = repository.undoHistoryItem(rec.id)
                                                    if (ok) onMessage("Restored '${rec.itemName}' to Shared Vault")
                                                    else onMessage("Couldn't undo this action")
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = RecallSurfaceHigh,
                                            border = BorderStroke(1.dp, RecallOutline),
                                        ) {
                                            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Icon(Icons.Outlined.DeleteOutline, null, tint = RecallTextPrimary, modifier = Modifier.size(14.dp))
                                                Text("Undo", style = MaterialTheme.typography.labelSmall, color = RecallTextPrimary, fontWeight = FontWeight.Medium)
                                            }
                                        }

                                        Box {
                                            var changeOpen by remember { mutableStateOf(false) }
                                            Surface(
                                                onClick = { changeOpen = true },
                                                shape = RoundedCornerShape(12.dp),
                                                color = RecallAccent.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.3f)),
                                            ) {
                                                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text("Change card", style = MaterialTheme.typography.labelSmall, color = RecallAccent, fontWeight = FontWeight.SemiBold)
                                                    Icon(Icons.Outlined.ArrowDropDown, null, tint = RecallAccent, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                            DropdownMenu(expanded = changeOpen, onDismissRequest = { changeOpen = false }) {
                                                SharedVaultCategory.entries.forEach { cat ->
                                                    DropdownMenuItem(
                                                        text = { Text(cat.label) },
                                                        onClick = {
                                                            changeOpen = false
                                                            scope.launch {
                                                                val res = repository.reRouteHistoryItem(rec.id, cat)
                                                                if (res != null) onMessage("Changed card to ${cat.label}")
                                                                else onMessage("Couldn't change card")
                                                            }
                                                        },
                                                        trailingIcon = { if (cat == rec.category) Icon(Icons.Outlined.Check, contentDescription = null) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == 0) {
            BottomActionArea(Modifier.align(Alignment.BottomCenter)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = RecallSurface.copy(alpha = 0.97f),
                    border = BorderStroke(1.dp, RecallOutline),
                    shadowElevation = 8.dp,
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Button(
                            onClick = {
                                if (!organizing && visibleItems.isNotEmpty()) {
                                    organizing = true
                                    val containsPasswords = visibleItems.any {
                                        (suggestions[it.id]?.category ?: repository.categoryFor(it)) == SharedVaultCategory.PASSWORDS
                                    }
                                    onOrganize(visibleItems.map { it.id }, containsPasswords) { result ->
                                        organizing = false
                                        organizeResult = result?.takeIf { it.organized > 0 || it.remaining > 0 }
                                    }
                                }
                            },
                            enabled = visibleItems.isNotEmpty() && !organizing,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RecallAccent),
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(if (organizing) "Organizing…" else "Organize", fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "Moves visible items into their suggested Recall destinations.",
                            style = MaterialTheme.typography.labelSmall,
                            color = RecallTextSecondary,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
            }
        }
    }

    organizeResult?.let { result ->
        AlertDialog(
            onDismissRequest = {
                result.undoToken?.let { token -> scope.launch { repository.commit(token) } }
                organizeResult = null
            },
            shape = RoundedCornerShape(26.dp),
            containerColor = RecallSurface,
            tonalElevation = 6.dp,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = CircleShape, color = RecallAccent.copy(alpha = .14f)) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = RecallAccent, modifier = Modifier.padding(9.dp).size(20.dp))
                    }
                    Text("Organize complete")
                }
            },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = RecallAccent.copy(alpha = .10f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, RecallAccent.copy(alpha = .22f)),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(
                                if (result.remaining == 0) Icons.Outlined.Check else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = RecallAccent,
                            )
                            Column {
                                Text(
                                    "${result.organized} item${if (result.organized == 1) "" else "s"} organized",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RecallTextPrimary,
                                )
                                Text(
                                    if (result.remaining == 0) "Saved to the matching Recall cards."
                                    else "${result.remaining} item${if (result.remaining == 1) " needs" else "s need"} review.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RecallTextSecondary,
                                )
                            }
                        }
                    }
                    var movesList by remember(result) { mutableStateOf(result.moves) }
                    movesList.forEachIndexed { idx, move ->
                        val itemName = move.substringBefore(" → ")
                        val destination = move.substringAfter(" → ", "Saved")
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Icon(Icons.Outlined.Check, null, tint = RecallAccent, modifier = Modifier.size(18.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(itemName, style = MaterialTheme.typography.bodyMedium, color = RecallTextPrimary,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Moved to $destination", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Box {
                                    var changeMenuOpen by remember { mutableStateOf(false) }
                                    Surface(
                                        onClick = { changeMenuOpen = true },
                                        shape = CircleShape,
                                        color = RecallAccent.copy(alpha = 0.14f),
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text("Change card", style = MaterialTheme.typography.labelSmall, color = RecallAccent, fontWeight = FontWeight.SemiBold)
                                            Icon(Icons.Outlined.ArrowDropDown, null, tint = RecallAccent, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    DropdownMenu(expanded = changeMenuOpen, onDismissRequest = { changeMenuOpen = false }) {
                                        SharedVaultCategory.entries.forEach { newCat ->
                                            DropdownMenuItem(
                                                text = { Text(newCat.label) },
                                                onClick = {
                                                    changeMenuOpen = false
                                                    val rec = repository.history.value.firstOrNull { it.itemName == itemName }
                                                    if (rec != null) {
                                                        scope.launch {
                                                            val res = repository.reRouteHistoryItem(rec.id, newCat)
                                                            if (res != null) {
                                                                movesList = movesList.toMutableList().apply {
                                                                    set(idx, "$itemName → ${newCat.label}")
                                                                }
                                                                onMessage("Changed card to ${newCat.label}")
                                                            }
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    result.undoToken?.let { token -> scope.launch { repository.commit(token) } }
                    organizeResult = null
                }, colors = ButtonDefaults.buttonColors(containerColor = RecallAccent), shape = RoundedCornerShape(14.dp)) { Text("Done") }
            },
            dismissButton = {
                if (result.undoToken != null) TextButton(onClick = {
                    scope.launch {
                        runCatching { repository.undo(result.undoToken) }
                            .onFailure { onMessage(it.localizedMessage ?: "Couldn't undo organization") }
                    }
                    organizeResult = null
                }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = RecallAccent)) { Text("Undo") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharedVaultSwipeCard(
    onDelete: () -> Unit,
    onShare: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onShare()
                SwipeToDismissBoxValue.EndToStart -> onDelete()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
        positionalThreshold = { total -> total * .30f },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val direction = state.dismissDirection
            if (direction != SwipeToDismissBoxValue.Settled) {
                val toRight = direction == SwipeToDismissBoxValue.StartToEnd
                val foreground = if (toRight) RecallAccent else com.recall.app.ui.theme.RecallError
                Row(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                        .background(foreground)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (toRight) Arrangement.Start else Arrangement.End,
                ) {
                    Icon(
                        if (toRight) Icons.Outlined.Share else Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color.Black,
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(if (toRight) "Share" else "Move to Bin", color = androidx.compose.ui.graphics.Color.Black, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        content = { content() },
    )
}

@Composable
private fun SharedVaultItemCard(
    item: FileItemEntity,
    suggestion: SharedVaultSuggestion?,
    file: java.io.File,
    onRoute: (SharedVaultCategory) -> Unit,
) {
    val context = LocalContext.current
    var previewOpen by remember(item.id) { mutableStateOf(false) }
    val suggested = suggestion?.category ?: SharedVaultCategory.FILES
    var target by remember(item.id, suggested) { mutableStateOf(suggested) }
    var showTargetPicker by remember(item.id) { mutableStateOf(false) }
    val mime = item.mimeType.orEmpty()
    val targetLabel = if (target == SharedVaultCategory.TEXT) "Sticky note" else target.label
    RecallCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(
                enabled = file.isFile,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = { previewOpen = true },
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)).background(RecallSurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (mime.startsWith("image/")) {
                    AsyncImage(model = file, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Icon(
                        imageVector = when {
                            mime.startsWith("video/") -> Icons.Outlined.VideoFile
                            mime.startsWith("text/") -> Icons.Outlined.Description
                            else -> Icons.Outlined.Image
                        },
                        contentDescription = null,
                        tint = RecallCategory.Files.tint,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(item.title?.ifBlank { null } ?: item.displayName, style = MaterialTheme.typography.titleSmall,
                    color = RecallTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(mime.ifBlank { "Shared item" }, Formatter.formatShortFileSize(context, item.sizeBytes)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box {
                Surface(
                    onClick = { showTargetPicker = true },
                    shape = CircleShape,
                    color = RecallArtworkAccent.copy(alpha = 0.11f),
                ) {
                    Row(
                        Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "Suggested",
                            style = MaterialTheme.typography.labelMedium,
                            color = RecallArtworkAccent,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Icon(Icons.Outlined.ArrowDropDown, contentDescription = "Choose destination category",
                            tint = RecallArtworkAccent, modifier = Modifier.size(18.dp))
                    }
                }
                DropdownMenu(expanded = showTargetPicker, onDismissRequest = { showTargetPicker = false }) {
                    SharedVaultCategory.entries.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(category.label) },
                            onClick = { target = category; showTargetPicker = false },
                            trailingIcon = { if (category == target) Icon(Icons.Outlined.Check, contentDescription = null) },
                        )
                    }
                }
            }
            Text(
                targetLabel,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = RecallTextPrimary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Button(
                onClick = { onRoute(target) },
                modifier = Modifier.widthIn(min = 78.dp).heightIn(min = 40.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RecallAccent),
            ) {
                Text(if (target == SharedVaultCategory.TEXT) "Save" else "Move", maxLines = 1)
            }
        }
        if (target == SharedVaultCategory.PASSWORDS) {
            Text("Requires device authentication. Text and image shares are encrypted in Passwords.",
                style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary, modifier = Modifier.padding(top = 7.dp))
        }
    if (previewOpen) {
        FilePreviewDialog(
            file = file,
            title = item.title?.ifBlank { null } ?: item.displayName,
            mimeType = item.mimeType,
            onDismiss = { previewOpen = false },
        )
    }
    }
}

private fun formatRelativeTime(millis: Long): String {
    val diff = (System.currentTimeMillis() - millis).coerceAtLeast(0)
    val seconds = diff / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24
    return when {
        days > 0 -> if (days == 1L) "1 day ago" else "$days days ago"
        hours > 0 -> if (hours == 1L) "1 hour ago" else "$hours hours ago"
        minutes > 0 -> if (minutes == 1L) "1 min ago" else "$minutes mins ago"
        else -> "Just now"
    }
}
