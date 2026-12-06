package com.recall.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NoteAlt
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.data.BinRepository
import com.recall.app.data.local.BinEntity
import com.recall.app.ui.components.RecallBackButton
import com.recall.app.ui.util.rememberUiTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class BinSourceStyle(
    val label: String,
    val icon: ImageVector,
    val badgeBg: Color,
    val badgeInk: Color,
    val tileBg: Color,
    val tileInk: Color,
)

@Composable
fun BinScreen(onBack: () -> Unit, onMessage: (String) -> Unit, vm: BinViewModel = viewModel()) {
    val rows by vm.items.collectAsState()
    val lockedKeys by vm.lockedKeys.collectAsState()
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

    val lockedRows = rows.filter { row -> binLockKeys(row).any { it in lockedKeys } }
    val folderGroups = rows.filter { it.itemType == "FILE_FOLDER" }
        .mapNotNull { runCatching { JSONObject(it.payload).optString("folderDeletionGroup").takeIf { group -> group.isNotBlank() } }.getOrNull() }
        .toSet()
    val protectedFolderGroups = rows.filter { it.itemType == "FILE" && binLockKeys(it).any { key -> key in lockedKeys } }
        .mapNotNull { runCatching { JSONObject(it.payload).optString("folderDeletionGroup").takeIf { group -> group.isNotBlank() } }.getOrNull() }
        .toSet()
    val visibleRows = rows.filterNot { row -> binLockKeys(row).any { it in lockedKeys } }
        .filterNot { row ->
            val group = runCatching { JSONObject(row.payload).optString("folderDeletionGroup") }.getOrDefault("")
            (row.itemType == "FILE" && group in folderGroups) || (row.itemType == "FILE_FOLDER" && group in protectedFolderGroups)
        }
    val hiddenLocked = lockedRows.size
    val visibleItemCount = visibleRows.sumOf { row ->
        if (row.itemType == "FILE_FOLDER") 1 + runCatching { JSONObject(row.payload).optInt("childCount") }.getOrDefault(0)
        else 1
    }

    val now = rememberUiTime()
    val context = LocalContext.current
    val act = context as? androidx.fragment.app.FragmentActivity
    var clearConfirm by remember { mutableStateOf(false) }
    var permanentTarget by remember { mutableStateOf<BinEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Expressive header with pill Empty Bin action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 18.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RecallBackButton(onClick = onBack)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Bin",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = cs.onBackground,
                    maxLines = 1,
                )
                Text(
                    text = if (visibleRows.isEmpty()) {
                        "Deleted items stay recoverable for 30 days"
                    } else {
                        "$visibleItemCount item${if (visibleItemCount == 1) "" else "s"} \u00B7 auto-removed after 30 days"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (visibleRows.isNotEmpty()) {
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        clearConfirm = true
                    },
                    shape = CircleShape,
                    color = cs.errorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = null,
                            tint = cs.onErrorContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Empty Bin",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onErrorContainer,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (hiddenLocked > 0) {
                item(key = "bin-locked-notice") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cs.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = cs.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "$hiddenLocked protected item${if (hiddenLocked == 1) "" else "s"} hidden. Unlock the section to manage them.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = cs.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            if (rows.isEmpty()) {
                item(key = "bin-empty-state") {
                    BinEmptyState(
                        title = "Your Bin is empty",
                        message = "Deleted receipts, documents, sticky notes, and captures stay here for 30 days so you can easily restore them.",
                    )
                }
            } else if (visibleRows.isEmpty()) {
                item(key = "bin-protected-only") {
                    BinEmptyState(
                        title = "Protected items are hidden",
                        message = "Unlock the protected vault section to review, restore, or permanently delete its items in the Bin.",
                    )
                }
            } else {
                items(visibleRows, key = { it.id }) { row ->
                    val isNoteIndividuallyLocked = remember(row.id, row.payload) {
                        (row.itemType == "MEMORY" && runCatching { JSONObject(row.payload).optBoolean("locked", false) }.getOrDefault(false)) ||
                            (row.itemType == "SMART_NOTE" && runCatching { JSONObject(row.payload).optBoolean("isLocked", false) }.getOrDefault(false))
                    }
                    BinItemCard(
                        row = row,
                        now = now,
                        onRestore = {
                            if (isNoteIndividuallyLocked && act != null) {
                                com.recall.app.ui.components.AuthHelper.authenticate(act, "Unlock Note", "Authenticate to restore this locked note") { ok ->
                                    if (ok) vm.restore(row) { res -> onMessage(if (res) "Item restored" else "Couldn't restore this item") }
                                }
                            } else {
                                vm.restore(row) { ok -> onMessage(if (ok) "Item restored" else "Couldn't restore this item") }
                            }
                        },
                        onDelete = {
                            if (isNoteIndividuallyLocked && act != null) {
                                com.recall.app.ui.components.AuthHelper.authenticate(act, "Unlock Note", "Authenticate to delete this locked note") { ok ->
                                    if (ok) permanentTarget = row
                                }
                            } else {
                                permanentTarget = row
                            }
                        },
                    )
                }
            }
        }
    }

    permanentTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { permanentTarget = null },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(cs.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteForever,
                        contentDescription = null,
                        tint = cs.onErrorContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
            title = {
                Text(
                    text = "Delete permanently?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface,
                )
            },
            text = {
                Text(
                    text = if (row.itemType == "FILE_FOLDER") {
                        val count = runCatching { JSONObject(row.payload).optInt("childCount") }.getOrDefault(0)
                        "\"${row.title.ifBlank { "Untitled" }}\" and its $count file${if (count == 1) "" else "s"} and attachments will be removed for good. This can't be undone."
                    } else {
                        "\"${row.title.ifBlank { "Untitled" }}\" and its saved attachment will be removed for good. This can't be undone."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        permanentTarget = null
                        vm.deletePermanently(row) { ok ->
                            onMessage(if (ok) "Permanently deleted" else "Couldn't delete this item")
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.error,
                        contentColor = cs.onError,
                    ),
                ) {
                    Text("Delete", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { permanentTarget = null }) {
                    Text("Cancel", color = cs.onSurfaceVariant, fontWeight = FontWeight.Medium)
                }
            },
        )
    }

    if (clearConfirm) {
        AlertDialog(
            onDismissRequest = { clearConfirm = false },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(cs.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        tint = cs.onErrorContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
            title = {
                Text(
                    text = "Empty Bin?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface,
                )
            },
            text = {
                Text(
                    text = if (hiddenLocked > 0) {
                        "Permanently delete $visibleItemCount visible item${if (visibleItemCount == 1) "" else "s"} in the Bin? Protected items will remain locked."
                    } else {
                        "Permanently delete all $visibleItemCount item${if (visibleItemCount == 1) "" else "s"} in the Bin? Active reminders and saved data won't be affected."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        clearConfirm = false
                        val targetIds = if (hiddenLocked > 0) visibleRows.map { it.id } else null
                        vm.clear(targetIds) { count ->
                            onMessage(
                                when {
                                    count == null -> "Couldn't clear the Bin"
                                    count > 0 -> "$count item${if (count == 1) "" else "s"} permanently deleted"
                                    else -> "Bin cleared"
                                }
                            )
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.error,
                        contentColor = cs.onError,
                    ),
                ) {
                    Text("Empty Bin", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearConfirm = false }) {
                    Text("Cancel", color = cs.onSurfaceVariant, fontWeight = FontWeight.Medium)
                }
            },
        )
    }
}

@Composable
private fun BinEmptyState(title: String, message: String) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = cs.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 38.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(cs.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoDelete,
                    contentDescription = null,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(38.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = cs.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Surface(
                shape = CircleShape,
                color = cs.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "30-day automatic recovery",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.onSurface,
                    )
                }
            }
        }
    }
}

private fun sourceStyle(item: BinEntity): BinSourceStyle = when (item.itemType) {
    "MEMORY" -> BinSourceStyle(
        label = "Sticky Note",
        icon = Icons.Outlined.NoteAlt,
        badgeBg = Color(0xFF1A2840),
        badgeInk = Color(0xFF93C5FD),
        tileBg = Color(0xFF172338),
        tileInk = Color(0xFF93C5FD),
    )
    "SMART_NOTE" -> BinSourceStyle(
        label = "Note",
        icon = Icons.Outlined.EditNote,
        badgeBg = Color(0xFF1F2342),
        badgeInk = Color(0xFFA5B4FC),
        tileBg = Color(0xFF1B1E38),
        tileInk = Color(0xFFA5B4FC),
    )
    "THING" -> BinSourceStyle(
        label = "Where I Put It",
        icon = Icons.Outlined.Place,
        badgeBg = Color(0xFF331B26),
        badgeInk = Color(0xFFFDA4AF),
        tileBg = Color(0xFF2B1620),
        tileInk = Color(0xFFFDA4AF),
    )
    "FILE" -> BinSourceStyle(
        label = "Document",
        icon = Icons.Outlined.InsertDriveFile,
        badgeBg = Color(0xFF142740),
        badgeInk = Color(0xFF7DD3FC),
        tileBg = Color(0xFF122339),
        tileInk = Color(0xFF7DD3FC),
    )
    "FILE_FOLDER" -> BinSourceStyle(
        label = "Folder",
        icon = Icons.Outlined.Folder,
        badgeBg = Color(0xFF162944),
        badgeInk = Color(0xFF60A5FA),
        tileBg = Color(0xFF13243B),
        tileInk = Color(0xFF60A5FA),
    )
    "KNOWLEDGE" -> when (runCatching { JSONObject(item.payload).optString("type") }.getOrDefault("")) {
        "SCREENSHOT" -> BinSourceStyle(
            label = "Captures",
            icon = Icons.Outlined.Image,
            badgeBg = Color(0xFF112C2B),
            badgeInk = Color(0xFF5EEAD4),
            tileBg = Color(0xFF0E2525),
            tileInk = Color(0xFF5EEAD4),
        )
        "RECEIPT" -> BinSourceStyle(
            label = "Receipt",
            icon = Icons.Outlined.ReceiptLong,
            badgeBg = Color(0xFF322411),
            badgeInk = Color(0xFFFCD34D),
            tileBg = Color(0xFF2A1E0E),
            tileInk = Color(0xFFFCD34D),
        )
        "WARRANTY" -> BinSourceStyle(
            label = "Warranty",
            icon = Icons.Outlined.VerifiedUser,
            badgeBg = Color(0xFF122C22),
            badgeInk = Color(0xFF6EE7B7),
            tileBg = Color(0xFF0F251D),
            tileInk = Color(0xFF6EE7B7),
        )
        "SUBSCRIPTION" -> BinSourceStyle(
            label = "Subscription",
            icon = Icons.Outlined.Subscriptions,
            badgeBg = Color(0xFF2A1B3D),
            badgeInk = Color(0xFFD8B4FE),
            tileBg = Color(0xFF231633),
            tileInk = Color(0xFFD8B4FE),
        )
        "VOICE_NOTE" -> BinSourceStyle(
            label = "Voice Note",
            icon = Icons.Outlined.Mic,
            badgeBg = Color(0xFF331D22),
            badgeInk = Color(0xFFFCA5A5),
            tileBg = Color(0xFF2B181D),
            tileInk = Color(0xFFFCA5A5),
        )
        else -> BinSourceStyle(
            label = "Saved Item",
            icon = Icons.Outlined.Description,
            badgeBg = Color(0xFF1E2638),
            badgeInk = Color(0xFFCBD5E1),
            tileBg = Color(0xFF192030),
            tileInk = Color(0xFFCBD5E1),
        )
    }
    else -> BinSourceStyle(
        label = "Item",
        icon = Icons.Outlined.Description,
        badgeBg = Color(0xFF1E2638),
        badgeInk = Color(0xFFCBD5E1),
        tileBg = Color(0xFF192030),
        tileInk = Color(0xFFCBD5E1),
    )
}

internal fun binLockKeys(item: BinEntity): Set<String> = buildSet {
    when (item.itemType) {
        "MEMORY" -> {
            add("memory-${item.originalId}")
            add("category-Notes")
            add("Notes")
        }
        "THING" -> add("thing-${item.originalId}")
        "SMART_NOTE" -> {
            add("smartnote-${item.originalId}")
            add("category-SmartNotes")
        }
        "FILE" -> {
            add("file-${item.originalId}")
            runCatching { JSONObject(item.payload).optLong("folderId", -1L).takeIf { it > 0 }?.let { add("folder-$it") } }
        }
        "FILE_FOLDER" -> {
            add("folder-${item.originalId}")
            add("category-Files")
            add(com.recall.app.data.LibraryCardStateRepository.DOCUMENTS_KEY)
        }
        "KNOWLEDGE" -> add("knowledge-${item.originalId}")
    }
    when (item.itemType) {
        "THING" -> add("category-Things")
        "FILE" -> {
            add("category-Files")
            add(com.recall.app.data.LibraryCardStateRepository.DOCUMENTS_KEY)
        }
        "FILE_FOLDER" -> {
            add("category-Files")
            add(com.recall.app.data.LibraryCardStateRepository.DOCUMENTS_KEY)
        }
        "KNOWLEDGE" -> {
            val type = runCatching { JSONObject(item.payload).optString("type") }.getOrDefault("")
            when (type) {
                "SCREENSHOT" -> add("category-Screenshots")
                "RECEIPT" -> add("category-Receipts")
                "WARRANTY" -> add("category-Warranties")
                "SUBSCRIPTION" -> add("category-Subscriptions")
            }
        }
    }
}

@Composable
private fun BinItemCard(row: BinEntity, now: Long, onRestore: () -> Unit, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val style = remember(row.id, row.itemType, row.payload) { sourceStyle(row) }
    val payload = remember(row.id) { runCatching { JSONObject(row.payload) }.getOrDefault(JSONObject()) }
    val noteLocked = remember(row.id) {
        (row.itemType == "MEMORY" && payload.optBoolean("locked", false)) ||
            (row.itemType == "SMART_NOTE" && payload.optBoolean("isLocked", false))
    }
    val daysLeft = daysLeft(row.deletedAt, now)
    val urgent = daysLeft <= 3
    val snippet = remember(row.id, noteLocked) { if (noteLocked) "Locked note" else previewText(row, payload) }
    val imagePath = remember(row.id, noteLocked) {
        if (noteLocked) null
        else listOf("imagePath", "photoPath", "filePath").firstNotNullOfOrNull { k ->
            payload.optString(k).takeIf { it.isNotBlank() && payload.has(k) && !payload.isNull(k) }
        }
    }
    val isImage = imagePath != null && (row.itemType != "FILE" && row.itemType != "KNOWLEDGE" || payload.optString("mimeType").startsWith("image/"))

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cs.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                BinThumb(style = style, imagePath = imagePath.takeIf { isImage })
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BinBadgePill(
                            text = style.label,
                            icon = style.icon,
                            containerColor = style.badgeBg,
                            contentColor = style.badgeInk,
                        )
                        BinBadgePill(
                            text = if (daysLeft == 1L) "1 day left" else "$daysLeft days left",
                            icon = Icons.Outlined.Schedule,
                            containerColor = if (urgent) cs.errorContainer else cs.surfaceContainerHigh,
                            contentColor = if (urgent) cs.onErrorContainer else cs.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = row.title.ifBlank { "Untitled" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val folderCount = if (row.itemType == "FILE_FOLDER") runCatching { payload.optInt("childCount") }.getOrDefault(0) else null
                    val detail = if (folderCount != null) {
                        "$folderCount file${if (folderCount == 1) "" else "s"} will be restored with this folder"
                    } else {
                        snippet
                    }
                    if (detail.isNotBlank()) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = deletedLabel(row.deletedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onRestore,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = cs.primaryContainer,
                        contentColor = cs.onPrimaryContainer,
                    ),
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                }
                FilledTonalButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = cs.errorContainer,
                        contentColor = cs.onErrorContainer,
                    ),
                ) {
                    Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                }
            }
        }
    }
}

@Composable
private fun BinThumb(style: BinSourceStyle, imagePath: String?) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, imagePath) {
        value = if (imagePath == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val base = context.filesDir.canonicalFile
                val file = File(base, imagePath).canonicalFile
                if (!file.path.startsWith(base.path + File.separator) || !file.isFile) return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 256 && bounds.outHeight / (sample * 2) >= 256) sample *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(style.tileBg),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = style.icon,
                contentDescription = null,
                tint = style.tileInk,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun BinBadgePill(
    text: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** A short, human-readable glimpse of what was deleted. */
private fun previewText(item: BinEntity, p: JSONObject): String {
    fun s(k: String) = if (p.has(k) && !p.isNull(k)) p.optString(k).trim() else ""
    val text = when (item.itemType) {
        "MEMORY" -> s("note")
        "SMART_NOTE" -> if (p.optBoolean("isLocked", false)) "" else s("content")
        "THING" -> listOf(s("location"), s("note")).filter { it.isNotEmpty() }.joinToString(" \u00B7 ")
        "FILE" -> listOf(s("description"), s("displayName").takeIf { it != item.title }.orEmpty()).firstOrNull { it.isNotEmpty() }.orEmpty()
        else -> listOf(s("note"), s("extractedText")).firstOrNull { it.isNotEmpty() }.orEmpty()
    }
    return text.replace(Regex("\\s+"), " ")
}

private fun daysLeft(deletedAt: Long, now: Long): Long {
    val day = 24L * 60L * 60L * 1000L
    return (((deletedAt + BinRepository.RETENTION_MS - now).coerceAtLeast(0L) + day - 1L) / day).coerceAtLeast(1L)
}

private fun deletedLabel(deletedAt: Long): String =
    "Deleted " + DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(deletedAt))
