package com.recall.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.app.data.LinkedRecordSummary
import com.recall.app.data.local.LinkedRecordType
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.RecallWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkedRecordsSection(
    links: List<LinkedRecordSummary>,
    onAddLinkClick: () -> Unit,
    onUnlinkClick: (LinkedRecordSummary) -> Unit,
    onOpenRecordClick: (LinkedRecordSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Link,
                    contentDescription = null,
                    tint = RecallAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Connected Memories",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = RecallTextPrimary
                )
                if (links.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "(${links.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = RecallTextSecondary
                    )
                }
            }

            TextButton(
                onClick = onAddLinkClick,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Link", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(Modifier.height(6.dp))

        if (links.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RecallSurfaceHigh,
                border = BorderStroke(1.dp, RecallOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No connected records. Link related receipts, locations, notes, or documents.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RecallTextSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                links.forEach { item ->
                    LinkedRecordChip(
                        item = item,
                        onClick = { onOpenRecordClick(item) },
                        onUnlink = { onUnlinkClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkedRecordChip(
    item: LinkedRecordSummary,
    onClick: () -> Unit,
    onUnlink: () -> Unit,
) {
    val icon: ImageVector = when (item.type) {
        LinkedRecordType.NOTE -> Icons.Outlined.EditNote
        LinkedRecordType.THING -> Icons.Outlined.Place
        LinkedRecordType.FILE -> Icons.Outlined.Description
        LinkedRecordType.KNOWLEDGE -> Icons.Outlined.ReceiptLong
        else -> Icons.Outlined.Link
    }
    val tint = when (item.type) {
        LinkedRecordType.NOTE -> RecallAccent
        LinkedRecordType.THING -> RecallWarning
        LinkedRecordType.FILE -> RecallCategory.Files.tint
        LinkedRecordType.KNOWLEDGE -> RecallCategory.Receipts.tint
        else -> RecallAccent
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = RecallSurfaceHigh,
        border = BorderStroke(1.dp, RecallOutline),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = RecallTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(130.dp)
            )
            IconButton(
                onClick = onUnlink,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remove Link",
                    tint = RecallTextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun LinkRecordDialog(
    candidates: List<LinkedRecordSummary>,
    onLinkSelected: (LinkedRecordSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(candidates, searchQuery) {
        if (searchQuery.isBlank()) candidates
        else candidates.filter { it.title.contains(searchQuery, ignoreCase = true) || it.subtitle?.contains(searchQuery, ignoreCase = true) == true }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Link a Record",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = RecallTextPrimary
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                RecallTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search records",
                    placeholder = "Filter by title or keyword…",
                    singleLine = true,
                    trailing = {
                        Icon(Icons.Outlined.Search, null, tint = RecallTextSecondary, modifier = Modifier.size(18.dp))
                    }
                )

                Spacer(Modifier.height(12.dp))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) "No records available to link" else "No matching records found",
                            style = MaterialTheme.typography.bodySmall,
                            color = RecallTextSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered) { candidate ->
                            Surface(
                                onClick = {
                                    onLinkSelected(candidate)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = RecallSurfaceHigh,
                                border = BorderStroke(1.dp, RecallOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = RecallTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        candidate.subtitle?.let { sub ->
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "${candidate.type.name} • $sub",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RecallTextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RecallTextSecondary)
            }
        },
        containerColor = RecallSurface,
        shape = RoundedCornerShape(20.dp)
    )
}
