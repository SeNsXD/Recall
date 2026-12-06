package com.recall.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import com.recall.app.ui.components.FilePreviewDialog
import com.recall.app.ui.components.ImagePreviewDialog
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.components.SubscriptionDetailContent
import com.recall.app.ui.components.WarrantyDetailContent
import com.recall.app.ui.util.RecallShare
import com.recall.app.ui.util.openDropFile
import java.io.File

/**
 * The page a Home expiry card opens: the same details as the Library pop-up (service or product, dates, rows,
 * attachments) but on a page of its own, with Share / Edit / Delete underneath.
 * Edit hands over to the Library's usual edit form; Delete asks first and then moves the item to the Bin.
 */
@Composable
fun ExpiryDetailScreen(
    itemId: Long,
    onBack: () -> Unit,
    onOpenInLibrary: (tab: String, action: String) -> Unit,
    onMessage: (String) -> Unit,
    vm: LibraryViewModel = viewModel(),
) {
    val context = LocalContext.current
    val lockedKeys by vm.lockedKeys.collectAsState()
    var item by remember(itemId) { mutableStateOf<KnowledgeEntity?>(null) }
    var loaded by remember(itemId) { mutableStateOf(false) }
    LaunchedEffect(itemId) {
        item = vm.getKnowledgeItem(itemId)
        loaded = true
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var imagePreview by remember { mutableStateOf<Pair<File, String>?>(null) }
    var filePreview by remember { mutableStateOf<Triple<File, String, String?>?>(null) }

    val current = item
    val isSubscription = current?.type == KnowledgeType.SUBSCRIPTION.name
    val isWarranty = current?.type == KnowledgeType.WARRANTY.name
    val tab = if (isWarranty) "Warranties" else "Subscriptions"
    val pageTitle = when {
        isWarranty -> "Warranty"
        isSubscription -> "Subscription"
        else -> "Details"
    }

    /** Shares the saved file when there is one (with [fileCaption]), otherwise [fallbackText]. */
    fun shareKnowledge(k: KnowledgeEntity, category: String, fileCaption: String?, fallbackText: String) {
        val keys = setOf("knowledge-${k.id}", "category-$category")
        val source = k.filePath?.let(vm::knowledgeFile)?.takeIf { it.isFile }
        val result = if (source != null) RecallShare.file(context, source, k.title, k.mimeType, keys, fileCaption)
        else RecallShare.text(context, fallbackText, keys)
        RecallShare.report(result, onMessage)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(pageTitle, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp), onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                !loaded -> Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                current == null -> Text(
                    "This item is no longer available.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                "knowledge-${current.id}" in lockedKeys -> Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                        Text(current.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "This card is locked. Unlock it in the Library to see the details.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = { onOpenInLibrary(tab, "open-knowledge-${current.id}") }) { Text("Unlock in Library") }
                    }
                }
                isSubscription -> {
                    val source = current.filePath?.takeIf { it.isNotBlank() }?.let(vm::knowledgeFile)?.takeIf { it.isFile && it.length() > 0L }
                    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        SubscriptionDetailContent(
                            sub = current,
                            onEdit = { onOpenInLibrary("Subscriptions", "edit-knowledge-${current.id}") },
                            onShare = {
                                shareKnowledge(
                                    current, "Subscriptions",
                                    fileCaption = listOfNotNull(current.title, current.note?.takeIf { it.isNotBlank() }).joinToString("\n\n"),
                                    fallbackText = listOfNotNull(current.title, current.note?.takeIf { it.isNotBlank() }).joinToString("\n\n"),
                                )
                            },
                            onDelete = { confirmDelete = true },
                            onSources = source?.let { f -> { filePreview = Triple(f, current.title, current.mimeType) } },
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                isWarranty -> Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    WarrantyDetailContent(
                        w = current,
                        onOpenAttachment = { path ->
                            val file = vm.knowledgeFile(path)
                            val ext = path.substringAfterLast('.', "").lowercase()
                            val mime = if (path == current.filePath) current.mimeType else when (ext) {
                                "pdf" -> "application/pdf"
                                "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp" -> "image/*"
                                else -> null
                            }
                            if (!file.isFile) onMessage("This file is no longer available")
                            else if (mime?.startsWith("image/") == true) imagePreview = file to current.title
                            else filePreview = Triple(file, current.title, mime)
                        },
                        onEdit = { onOpenInLibrary("Warranties", "edit-knowledge-${current.id}") },
                        onDelete = { confirmDelete = true },
                        onClose = onBack,
                        onShare = {
                            shareKnowledge(
                                current, "Warranties",
                                fileCaption = null,
                                fallbackText = listOfNotNull(current.title, com.recall.app.data.WarrantyMeta.display(current.note).ifBlank { null }).joinToString("\n\n"),
                            )
                        },
                        modifier = Modifier.padding(16.dp),
                        scrollBody = false,
                    )
                }
                else -> Text(current.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            if (current != null && (isSubscription || isWarranty) && "knowledge-${current.id}" !in lockedKeys) {
                TextButton(
                    onClick = { onOpenInLibrary(tab, "") },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) { Text(if (isWarranty) "See all warranties" else "See all subscriptions") }
            }
        }
    }

    imagePreview?.let { (file, label) ->
        ImagePreviewDialog(model = file, title = label, onDismiss = { imagePreview = null })
    }
    filePreview?.let { (file, label, mime) ->
        FilePreviewDialog(
            file = file,
            title = label,
            mimeType = mime,
            onDismiss = { filePreview = null },
            onOpenExternally = { openDropFile(context, file, label, mime) },
            onShare = { RecallShare.report(RecallShare.file(context, file, label, mime, emptySet()), onMessage) },
        )
    }
    if (confirmDelete && current != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Move to Bin?") },
            text = { Text("This item and its saved attachment will be kept in the Bin for 30 days.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteKnowledge(current.id)
                    onBack()
                }) { Text("Move to Bin", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
