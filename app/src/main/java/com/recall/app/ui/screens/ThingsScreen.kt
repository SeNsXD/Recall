package com.recall.app.ui.screens

import androidx.compose.foundation.layout.*
import com.recall.app.ui.components.CardConfirmationMessage
import com.recall.app.ui.components.CollectionCard
import com.recall.app.ui.components.EmptyState
import com.recall.app.ui.components.EmptyStateArt
import com.recall.app.ui.components.recallEmptyStateItem
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.components.RecallSearchBar
import com.recall.app.ui.components.SavedThingItem
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.components.ShareAction
import com.recall.app.ui.components.SwipeActionCard
import com.recall.app.ui.components.ViewMode
import com.recall.app.ui.components.ViewModeSelector
import com.recall.app.ui.components.rememberSectionViewMode
import com.recall.app.ui.components.viewModeItems
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.recall.app.RecallApplication
import com.recall.app.data.local.KnowledgeType
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun ThingsScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    vm: ThingsViewModel = viewModel(),
) {
    val query by vm.query.collectAsState()
    val things by vm.things.collectAsState()
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication
    val voiceNotes by app.knowledgeRepository.observe(KnowledgeType.VOICE_NOTE).collectAsState(initial = emptyList())
    var adding by remember { mutableStateOf(false) }
    var snapOnOpen by remember { mutableStateOf(false) }
    var voiceOpen by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    val (thingsMode, setThingsMode) = rememberSectionViewMode("Things")
    if(voiceOpen) com.recall.app.ui.components.VoiceDropSheet(onDismiss={voiceOpen=false},onMessage=onMessage)
    if(adding)AddLocationComposer(startWithCamera=snapOnOpen,onDismiss={adding=false;snapOnOpen=false},onSaved={armed ->
        adding=false;snapOnOpen=false
        confirmation = if(armed) "Item and reminder saved" else "Item saved to Where I Put It"
    })
    // The list fills the whole screen and scrolls behind the floating Add Location button, so there is no hard cut-off edge above it.
    Box(modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            ScreenHeader("Where I Put It", subtitle = "Remember where you kept your things.", onBack = onBack,
                trailing = { ViewModeSelector(thingsMode, setThingsMode) })
            confirmation?.let { CardConfirmationMessage(it) }
            Spacer(Modifier.height(10.dp))
            RecallSearchBar(
                placeholder = "Find something...",
                value = query,
                onValueChange = vm::onQueryChange,
            )
            Spacer(Modifier.height(10.dp))
            com.recall.app.ui.components.VoiceDropNotesSection(onMessage)
        }
        val list = things
        if (list != null) {
            if (list.isEmpty() && voiceNotes.isEmpty()) {
                if (query.isBlank()) {
                    recallEmptyStateItem(
                        tint = androidx.compose.ui.graphics.Color(0xFFE83A2E),
                        art = EmptyStateArt.Things,
                        title = "Nothing stored yet",
                        message = "Note where you put your passport, keys or documents, and find it in seconds.",
                    )
                } else item {
                    EmptyState(
                        icon = Icons.Outlined.Inventory2,
                        title = "No match for \"${query.trim()}\".",
                        message = "Try a different name or place.",
                    )
                }
            } else if (thingsMode == ViewMode.List) {
                items(list, key = { it.id }) { t ->
                    SwipeActionCard(shareKeys = setOf("category-Things", "thing-${t.id}"), onMessage = onMessage,
                        onShare = { com.recall.app.ui.util.RecallShare.thing(context, t, t.photoPath?.let(vm::photoFile)) },
                        onDelete = { vm.deleteThing(t.id, onMessage) }, deleteTitle = t.name) {
                        SavedThingItem(
                            thing = t,
                            thumbnail = t.photoPath?.let(vm::photoFile),
                            onClick = { onOpen(t.id) },
                        )
                    }
                }
            } else {
                viewModeItems(list, grid = thingsMode == ViewMode.Grid, key = { it.id }) { t ->
                    val photo = t.photoPath?.let(vm::photoFile)
                    SwipeActionCard(shareKeys = setOf("category-Things", "thing-${t.id}"), onMessage = onMessage,
                        onShare = { com.recall.app.ui.util.RecallShare.thing(context, t, photo) },
                        onDelete = { vm.deleteThing(t.id, onMessage) }, deleteTitle = t.name) {
                        CollectionCard(
                            mode = thingsMode,
                            title = t.name,
                            meta = t.location,
                            preview = photo,
                            image = photo?.isFile == true,
                            icon = Icons.Outlined.Inventory2,
                            onClick = { onOpen(t.id) },
                        )
                    }
                }
            }
        }
    }
    Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal=18.dp,vertical=8.dp)) {
        com.recall.app.ui.components.ThingsAddActions(onAdd={snapOnOpen=false;adding=true},onSnap={snapOnOpen=true;adding=true},onVoice={voiceOpen=true})
    }
    }

}
