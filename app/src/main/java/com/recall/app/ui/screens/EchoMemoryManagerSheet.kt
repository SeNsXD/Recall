package com.recall.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.recall.app.data.EchoMemory
import com.recall.app.data.EchoMemoryRejection
import com.recall.app.data.EchoMemoryStore
import com.recall.app.data.EchoMemoryWriteResult
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallTextSecondary
import kotlinx.coroutines.launch

/** User-managed, on-device Echo preferences. It is covered by Recall's root App Lock overlay. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun EchoMemoryManagerSheet(store: EchoMemoryStore, onDismiss: () -> Unit) {
    val memories by store.memories.collectAsState()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<EchoMemory?>(null) }
    var editText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var clearConfirmation by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = RecallSurface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Echo memory", style = MaterialTheme.typography.headlineSmall)
            Text("Only preferences you choose to save are kept on this device. Recall notes and saved items remain separate.",
                style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
            if (error != null) Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = RecallError)
            if (memories.isEmpty()) {
                Text("No Echo memories saved.", Modifier.padding(vertical = 20.dp), style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(memories, key = { it.id }) { memory ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(memory.text, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { editing = memory; editText = memory.text; error = null }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit memory")
                            }
                            IconButton(onClick = { scope.launch { if (!store.delete(memory.id)) error = "Couldn't remove this memory." else error = null } }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Forget memory", tint = RecallError)
                            }
                        }
                    }
                }
                TextButton(onClick = { clearConfirmation = true }) { Text("Clear all Echo memories", color = RecallError) }
            }
        }
    }

    val selected = editing
    if (selected != null) AlertDialog(
        onDismissRequest = { editing = null },
        title = { Text("Edit memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = editText, onValueChange = { editText = it.take(300); error = null },
                    modifier = Modifier.fillMaxWidth(), label = { Text("Preference") }, supportingText = { Text("Up to 240 characters") },
                    shape = RoundedCornerShape(14.dp), maxLines = 4)
                error?.let { Text(it, color = RecallError, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    when (val result = store.update(selected.id, editText)) {
                        is EchoMemoryWriteResult.Saved -> { editing = null; error = null }
                        is EchoMemoryWriteResult.Rejected -> error = when (result.reason) {
                            EchoMemoryRejection.Empty -> "Enter a preference."
                            EchoMemoryRejection.TooLong -> "Keep it within 240 characters."
                            EchoMemoryRejection.Sensitive -> "Echo won't keep passwords, codes, keys, or other secrets."
                            EchoMemoryRejection.Full -> "Remove a memory before adding another."
                            EchoMemoryRejection.Storage -> "Couldn't update this memory."
                        }
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
    )

    if (clearConfirmation) AlertDialog(
        onDismissRequest = { clearConfirmation = false },
        title = { Text("Clear all Echo memories?") },
        text = { Text("This permanently removes ${memories.size} saved ${if (memories.size == 1) "memory" else "memories"} from this device. It does not delete notes or other Recall items.") },
        confirmButton = { TextButton(onClick = { clearConfirmation = false; scope.launch { if (!store.clear()) error = "Couldn't clear Echo memories." else error = null } }) { Text("Clear all", color = RecallError) } },
        dismissButton = { TextButton(onClick = { clearConfirmation = false }) { Text("Cancel") } },
    )
}
