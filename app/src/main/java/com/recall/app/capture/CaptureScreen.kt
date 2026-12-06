package com.recall.app.capture

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.RecallTextField
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallBackground
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.R

@Composable
fun CaptureScreen(
    capture: ParsedCapture,
    isSaving: Boolean,
    errorMessage: String?,
    onSave: (destination: CaptureDestination, title: String, note: String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedDestination by remember(capture) { mutableStateOf(capture.defaultDestination) }
    var title by remember(capture) { mutableStateOf(capture.suggestedTitle) }
    var noteBody by remember(capture) {
        val initialText = if (capture.isUrl) {
            capture.text.orEmpty()
        } else if (capture.hasText) {
            val lines = capture.text.orEmpty().lines()
            if (lines.size > 1) {
                capture.text.orEmpty().substringAfter('\n').trim()
            } else {
                capture.text.orEmpty()
            }
        } else {
            ""
        }
        mutableStateOf(initialText)
    }

    val cs = MaterialTheme.colorScheme

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = cs.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Drag handle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(cs.onSurfaceVariant.copy(alpha = 0.35f))
                )
            }

            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Save to Documents",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Stored privately, organized on-device",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Scrollable Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (capture.availableDestinations.size > 1) {
                    DestinationSelector(
                        destinations = capture.availableDestinations,
                        selected = selectedDestination,
                        onSelect = { selectedDestination = it }
                    )
                }

                CapturePreviewCard(
                    capture = capture,
                    destination = selectedDestination
                )

                RecallTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Title",
                    placeholder = "Give this a title…",
                    singleLine = true
                )

                val noteLabel = when (selectedDestination) {
                    CaptureDestination.SHARED_VAULT -> "Notes (optional)"
                    CaptureDestination.NOTE -> if (capture.isUrl) "Link / Notes" else "Notes"
                    CaptureDestination.FILES -> "Description (optional)"
                    CaptureDestination.SNAP_TEXT -> "Additional Notes (optional)"
                }
                val notePlaceholder = when (selectedDestination) {
                    CaptureDestination.SHARED_VAULT -> "Add a note to help you recognize it later…"
                    CaptureDestination.NOTE -> if (capture.isUrl) "Add comments about this link…" else "Add note details…"
                    CaptureDestination.FILES -> "Add tags or notes about this document…"
                    CaptureDestination.SNAP_TEXT -> "Notes or context…"
                }

                RecallTextField(
                    value = noteBody,
                    onValueChange = { noteBody = it },
                    label = noteLabel,
                    placeholder = notePlaceholder,
                    minLines = if (selectedDestination == CaptureDestination.NOTE) 3 else 2
                )

                AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = cs.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val buttonText = when {
                isSaving -> "Saving…"
                selectedDestination == CaptureDestination.SHARED_VAULT -> "Save to Documents"
                selectedDestination == CaptureDestination.NOTE -> "Save Note"
                selectedDestination == CaptureDestination.SNAP_TEXT -> "Save to Screen Snap"
                selectedDestination == CaptureDestination.FILES -> "Save to Documents"
                else -> "Save"
            }

            PrimaryButton(
                text = buttonText,
                onClick = {
                    val finalTitle = title.trim().ifBlank { capture.suggestedTitle }
                    val finalNote = noteBody.trim().ifBlank { null }
                    onSave(selectedDestination, finalTitle, finalNote)
                },
                enabled = !isSaving && title.isNotBlank()
            )
        }
    }
}

@Composable
private fun DestinationSelector(
    destinations: List<CaptureDestination>,
    selected: CaptureDestination,
    onSelect: (CaptureDestination) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            destinations.forEach { dest ->
                val isSelected = dest == selected
                val icon = when (dest) {
                    CaptureDestination.SHARED_VAULT -> Icons.Outlined.Folder
                    CaptureDestination.NOTE -> Icons.Outlined.BookmarkBorder
                    CaptureDestination.SNAP_TEXT -> Icons.Outlined.CropFree
                    CaptureDestination.FILES -> Icons.Outlined.Folder
                }

                Surface(
                    onClick = { onSelect(dest) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) cs.secondaryContainer else Color.Transparent,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) cs.onSecondaryContainer else cs.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) cs.onSecondaryContainer else cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturePreviewCard(
    capture: ParsedCapture,
    destination: CaptureDestination,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            when {
                capture.isSingleImage -> {
                    val item = capture.mediaItems.first()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cs.surfaceContainerHighest),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.uri != null) {
                                AsyncImage(
                                    model = item.uri,
                                    contentDescription = null,
                                    modifier = Modifier.matchParentSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            val metaText = listOfNotNull(
                                item.mimeType ?: "Image",
                                item.sizeBytes?.let { Formatter.formatShortFileSize(context, it) }
                            ).joinToString(" • ")
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            if (destination == CaptureDestination.SNAP_TEXT) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "On-device OCR text extraction enabled",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.primary
                                )
                            }
                        }
                    }
                }

                capture.isMultipleImages -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${capture.mediaItems.size} Images Shared",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(capture.mediaItems) { item ->
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(cs.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.uri != null) {
                                        AsyncImage(
                                            model = item.uri,
                                            contentDescription = null,
                                            modifier = Modifier.matchParentSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Image,
                                            contentDescription = null,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                capture.isDocument -> {
                    val item = capture.mediaItems.firstOrNull()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cs.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = cs.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item?.displayName ?: "Document",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            val metaText = listOfNotNull(
                                item?.mimeType ?: "Document",
                                item?.sizeBytes?.let { Formatter.formatShortFileSize(context, it) }
                            ).joinToString(" • ")
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }

                capture.isUrl -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cs.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = cs.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = capture.text.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            ParsedCapture.extractDomain(capture.text.orEmpty())?.let { domain ->
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = domain,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                capture.hasText -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = capture.text.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${capture.text.orEmpty().length} characters",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

