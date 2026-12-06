package com.recall.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.data.RecallSearchResult
import com.recall.app.model.RecallFilter
import com.recall.app.ui.components.EmptyState
import com.recall.app.ui.components.SavedMemoryItem
import com.recall.app.ui.components.SavedThingItem
import com.recall.app.ui.components.RecallFilterChip
import com.recall.app.ui.components.RecallSearchBar

@Composable
fun RecallScreen(
    onOpenMemory: (Long) -> Unit,
    onOpenThing: (Long) -> Unit,
    onOpenReminder: (Long) -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenFile: (Long?) -> Unit = { onOpenLibrary() },
    modifier: Modifier = Modifier,
    vm: RecallViewModel = viewModel(),
) {
    val state by vm.state.collectAsState()
    val query by vm.query.collectAsState()
    val results = state.results

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Recall", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(
                "Find anything you've saved.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            RecallSearchBar(
                placeholder = "Search your memory...",
                value = query,
                onValueChange = vm::onQueryChange,
            )
            Spacer(Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RecallFilter.values().toList()) { f ->
                    RecallFilterChip(
                        label = f.label,
                        selected = f == state.filter,
                        onClick = { vm.onFilterChange(f) },
                    )
                }
            }
        }

        if (results != null) {
            if (results.isEmpty()) {
                item { RecallEmptyState(state.empty, state.filter) }
            } else {
                items(results, key = { it.key }) { result ->
                    when (result) {
                        is RecallSearchResult.MemoryResult -> SavedMemoryItem(
                            memory = result.memory,
                            typeLabel = "Memory",
                            onClick = { onOpenMemory(result.memory.id) },
                        )
                        is RecallSearchResult.ThingResult -> SavedThingItem(
                            thing = result.thing,
                            thumbnail = result.thing.photoPath?.let(vm::photoFile),
                            typeLabel = "Where I Put It",
                            onClick = { onOpenThing(result.thing.id) },
                        )
                        is RecallSearchResult.ReminderResult -> com.recall.app.ui.components.RecallCard(Modifier.fillMaxWidth(), onClick={onOpenReminder(result.reminder.id)}) { Text(result.reminder.title); Text("Reminder", color=MaterialTheme.colorScheme.onSurfaceVariant) }
                        is RecallSearchResult.FileResult -> com.recall.app.ui.components.RecallCard(Modifier.fillMaxWidth(), onClick={onOpenFile(result.file.folderId)}) { Text(result.file.displayName); Text("File", color=MaterialTheme.colorScheme.onSurfaceVariant) }
                        is RecallSearchResult.KnowledgeResult -> com.recall.app.ui.components.RecallCard(Modifier.fillMaxWidth(), onClick=onOpenLibrary) { Text(result.item.title); Text(result.item.type.lowercase().replaceFirstChar{it.uppercase()}, color=MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecallEmptyState(empty: RecallEmpty?, filter: RecallFilter) {
    when (empty) {
        RecallEmpty.NothingRemembered -> EmptyState(
            icon = Icons.Outlined.Search,
            title = "Nothing remembered yet.",
            message = "Saved locations will appear here.",
        )
        RecallEmpty.NoMemories -> EmptyState(
            icon = Icons.Outlined.BookmarkBorder,
            title = "No Memories yet.",
            message = "Use Sticky Notes and your Memories will appear here.",
        )
        RecallEmpty.NoThings -> EmptyState(
            icon = Icons.Outlined.Inventory2,
            title = "Nothing in Where I Put It yet.",
            message = "Tell Recall where you put something and it will appear here.",
        )
        RecallEmpty.NotSupportedYet -> EmptyState(
            icon = Icons.Outlined.Search,
            title = "Nothing here yet.",
            message = "${filter.label} will show up here once Recall can save them.",
        )
        RecallEmpty.NoMatches, null -> EmptyState(
            icon = Icons.Outlined.Search,
            title = "Nothing matches that yet.",
            message = "Try a different word or filter.",
        )
    }
}
