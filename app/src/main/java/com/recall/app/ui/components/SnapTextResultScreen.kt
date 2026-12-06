package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.recall.app.data.SmartTextClassifier
import com.recall.app.screenshots.ActionKind
import com.recall.app.screenshots.TextActionDetector
import com.recall.app.ui.theme.RecallAccent
import java.io.File

/**
 * Full-screen result of "Snap Text": the photo on top and every piece of text found in it below.
 * Tapping the photo zooms it; lines can be ticked and copied together or one by one.
 */
@Composable
fun SnapTextResultScreen(
    title: String,
    image: File?,
    text: String?,
    loading: Boolean,
    failed: Boolean,
    saved: Boolean,
    onExtract: () -> Unit,
    onSave: () -> Unit,
    onShare: (() -> Unit)?,
    onZoomImage: () -> Unit,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val clipboard = LocalClipboardManager.current
    val detectedActions = remember(text) {
        text?.takeIf { it.isNotBlank() }?.let { TextActionDetector.detectActions(it) }.orEmpty()
    }
    var activeUrlConfirmation by remember { mutableStateOf<String?>(null) }
    val groups = remember(text) { text?.takeIf { it.isNotBlank() }?.let(SmartTextClassifier::classify).orEmpty().filter { it.values.isNotEmpty() } }
    // Every found value as (group label, value). Unticked values are remembered, so a new extraction starts fully ticked.
    val entries = remember(groups) { groups.flatMap { g -> g.values.map { g.label to it } } }
    var unticked by remember(entries) { mutableStateOf(setOf<String>()) }
    var copied by remember(entries, unticked) { mutableStateOf(false) }
    val chosen = entries.map { it.second }.filter { it !in unticked }
    val allChosen = chosen.size == entries.size

    FullScreenPreviewShell(
        title = title.ifBlank { "Screen Snap" },
        onDismiss = onDismiss,
        subtitle = when {
            loading -> "Reading the image…"
            failed -> "Couldn't read this image"
            text == null -> "Not extracted yet"
            entries.isEmpty() -> "No text found"
            else -> "${entries.size} item${if (entries.size == 1) "" else "s"} found"
        },
        onShare = onShare,
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Photo
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 220.dp).clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceVariant).border(1.dp, colors.outline, RoundedCornerShape(20.dp))
                        .clickable(enabled = image != null, onClickLabel = "Zoom image") { onZoomImage() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (image != null) AsyncImage(model = image, contentDescription = "Photo for $title", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Icon(Icons.Outlined.Image, null, tint = accent, modifier = Modifier.size(32.dp))
                    if (image != null) Row(
                        Modifier.align(Alignment.BottomStart).padding(10.dp).clip(CircleShape).background(colors.background.copy(alpha = .78f)).padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.ZoomOutMap, null, tint = accent, modifier = Modifier.size(14.dp))
                        Text("Tap to zoom", style = MaterialTheme.typography.labelSmall, color = colors.onSurface)
                    }
                }

                when {
                    loading -> Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Reading this image on your device…", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    failed || text == null -> Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (failed) "Couldn't read this image. Try again." else "Text hasn't been extracted from this image yet.",
                            style = MaterialTheme.typography.bodyMedium, color = if (failed) colors.error else colors.onSurfaceVariant)
                        Button(onClick = onExtract, shape = RoundedCornerShape(20.dp)) {
                            Icon(Icons.Outlined.TextSnippet, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                            Text(if (failed) "Retry extraction" else "Extract text")
                        }
                    }
                    entries.isEmpty() -> Text("No readable text found in this image.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                    else -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${chosen.size} of ${entries.size} selected", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                            TextButton(onClick = { unticked = if (allChosen) entries.map { it.second }.toSet() else emptySet() }) {
                                Text(if (allChosen) "Clear" else "Select all", color = accent)
                            }
                        }
                        groups.forEach { group ->
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).border(1.dp, colors.outline, RoundedCornerShape(18.dp)).padding(vertical = 6.dp),
                            ) {
                                Text(group.label, style = MaterialTheme.typography.labelMedium, color = accent, modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 2.dp))
                                group.values.forEach { value ->
                                    val on = value !in unticked
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                            .clickable(onClickLabel = if (on) "Deselect" else "Select") { unticked = if (on) unticked + value else unticked - value }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            Modifier.size(20.dp).clip(CircleShape).background(if (on) accent else androidx.compose.ui.graphics.Color.Transparent)
                                                .border(2.dp, if (on) accent else colors.outline, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) { if (on) Icon(Icons.Outlined.Check, null, tint = colors.background, modifier = Modifier.size(13.dp)) }
                                        Text(value, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { clipboard.setText(AnnotatedString(value)) }) {
                                            Icon(Icons.Outlined.ContentCopy, "Copy $value", Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                        if (detectedActions.isNotEmpty()) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(colors.surface)
                                    .border(1.dp, colors.outline, RoundedCornerShape(18.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Quick Actions", style = MaterialTheme.typography.labelMedium, color = accent)
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(detectedActions) { action ->
                                        AssistChip(
                                            onClick = {
                                                TextActionDetector.executeAction(
                                                    context,
                                                    action,
                                                    onConfirmUrl = { activeUrlConfirmation = it },
                                                    onMessage = onMessage
                                                )
                                            },
                                            label = { Text(action.label, style = MaterialTheme.typography.labelSmall) },
                                            leadingIcon = {
                                                val icon = when (action.kind) {
                                                    ActionKind.PHONE -> Icons.Outlined.Call
                                                    ActionKind.ADDRESS -> Icons.Outlined.Place
                                                    ActionKind.DATE_EVENT -> Icons.Outlined.CalendarToday
                                                    ActionKind.URL -> Icons.Outlined.Link
                                                    ActionKind.EMAIL -> Icons.Outlined.Email
                                                    ActionKind.OTP -> Icons.Outlined.ContentCopy
                                                }
                                                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                                            },
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = colors.surfaceVariant,
                                                labelColor = colors.onSurface,
                                            ),
                                            border = AssistChipDefaults.assistChipBorder(
                                                enabled = true,
                                                borderColor = colors.outline
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom action bar
            Surface(
                color = colors.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .dialogNavigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { clipboard.setText(AnnotatedString(chosen.joinToString("\n"))); copied = true },
                        enabled = chosen.isNotEmpty(), modifier = Modifier.weight(1f).height(48.dp), shape = CircleShape,
                    ) {
                        Icon(if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(
                            when { copied -> "Copied"; allChosen -> "Copy all text"; else -> "Copy ${chosen.size} item${if (chosen.size == 1) "" else "s"}" },
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(onClick = onSave, enabled = !saved, modifier = Modifier.height(48.dp), shape = CircleShape) {
                        Icon(if (saved) Icons.Outlined.Check else Icons.Outlined.BookmarkBorder, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (saved) "Saved" else "Save")
                    }
                }
            }
        }
    }

    activeUrlConfirmation?.let { url ->
        AlertDialog(
            onDismissRequest = { activeUrlConfirmation = null },
            containerColor = colors.surface,
            title = { Text("Open Web Link?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This will open the following link in your web browser:")
                    Text(url, style = MaterialTheme.typography.bodySmall, color = RecallAccent)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        activeUrlConfirmation = null
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            onMessage("No browser available to open this link.")
                        }
                    }
                ) {
                    Text("Open", color = RecallAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { activeUrlConfirmation = null }) {
                    Text("Cancel", color = colors.onSurfaceVariant)
                }
            }
        )
    }
}

