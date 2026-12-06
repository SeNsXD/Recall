package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurfaceHigh

/**
 * What a saved subscription is, at a glance: a coloured header with the service, price and billing period,
 * then plain labelled rows (renewal date, plan, how it is paid). Edit changes it; Sources shows what it was read from.
 */
@Composable
fun SubscriptionDetailDialog(
    sub: KnowledgeEntity, onEdit: () -> Unit, onClose: () -> Unit,
    onShare: (() -> Unit)? = null, onDelete: (() -> Unit)? = null,
    /** Only given when the subscription has a saved source; without one there is no Sources button. */
    onSources: (() -> Unit)? = null,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
            SubscriptionDetailContent(sub, onEdit, onShare, onDelete, onSources, Modifier.padding(16.dp))
        }
    }
}

/** The details themselves, without a window around them: used by the pop-up above and by the page the Home card opens. */
@Composable
fun SubscriptionDetailContent(
    sub: KnowledgeEntity, onEdit: () -> Unit,
    onShare: (() -> Unit)? = null, onDelete: (() -> Unit)? = null,
    onSources: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val details = remember(sub.id, sub.title, sub.note, sub.amount, sub.renewsAt, sub.expiresAt) { SubscriptionDetails.of(sub) }
    val meta = remember(sub.note) { SubscriptionMeta.parse(sub.note) }
    val brand = remember(sub.title) { brandFor(sub.title) }
    val plan = remember(meta) { Regex("^Plan:\\s*(.+)$", RegexOption.MULTILINE).find(meta.notes)?.groupValues?.get(1)?.trim() }
    val renewing = sub.renewsAt != null

    // Only rows that have something to say.
    val rows = buildList {
        val isTrial = meta.isFreeTrial
        val dateLabel = when {
            isTrial -> "Free trial ends on"
            renewing -> "Renews on"
            else -> "Expires on"
        }
        val dateVal = details.dateLine?.let {
            when {
                isTrial -> it.removePrefix("Free trial ends on ")
                renewing -> it.removePrefix("Renews ")
                else -> it.removePrefix("Expires ")
            }
        }
        dateVal?.let { add(dateLabel to it) }
        meta.period?.let { add("Billing" to it.label) }
        plan?.takeIf { it.isNotBlank() }?.let { add("Plan" to it) }
        meta.paymentMode?.let { add("Paid via" to it) }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Header in the service's own colours.
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(brand?.top ?: Color(0xFF5B4BD6), brand?.bottom ?: Color(0xFF2E2A7A))))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SubscriptionIcon(brand, 44.dp)
                        Text(
                            sub.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                    }
                    if (details.price != null) Text(
                        buildAnnotatedString {
                            append(details.price)
                            details.perUnit?.let {
                                withStyle(SpanStyle(fontSize = 15.sp, color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.Normal)) { append(" / $it") }
                            }
                        },
                        color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    ) else Text("No amount saved", color = Color.White.copy(alpha = .75f), fontSize = 15.sp)
                    details.daysLine?.let {
                        Text(
                            it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            modifier = Modifier.background(Color.White.copy(alpha = .2f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                // Labelled rows.
                if (rows.isEmpty()) {
                    Text(
                        "Nothing else is saved yet. Tap Edit to add the date, billing period or payment mode.",
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                } else {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RecallSurfaceHigh)) {
                        rows.forEachIndexed { i, (label, value) ->
                            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(RecallOutline))
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                                Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, textAlign = TextAlign.End, maxLines = 1)
                            }
                        }
                    }
                }

                // Actions: Share, Edit, Delete (and Sources only when an actual source file was saved). Tap outside to close.
                val hasSourceFile = !sub.filePath.isNullOrBlank() && onSources != null
                SubscriptionActionRow(onShare = onShare, onEdit = onEdit, onDelete = onDelete, onSources = if (hasSourceFile) onSources else null)
    }
}

/** Share · Edit · Delete as equal buttons, shared by the details card and the source popup. */
@Composable
internal fun SubscriptionActionRow(onShare: (() -> Unit)?, onEdit: () -> Unit, onDelete: (() -> Unit)?, onSources: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            onShare?.let {
                FilledTonalButton(onClick = it, shape = shape, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Share", maxLines = 1)
                }
            }
            Button(onClick = onEdit, shape = shape, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Edit", fontWeight = FontWeight.Medium, maxLines = 1)
            }
            onDelete?.let {
                FilledTonalButton(
                    onClick = it, shape = shape, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.error.copy(alpha = .16f), contentColor = colors.error),
                ) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Delete", maxLines = 1)
                }
            }
        }
        onSources?.let { TextButton(onClick = it, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Sources") } }
    }
}

/**
 * Tapping a subscription that has its original image: the image in a pop-up window (not full screen),
 * with Share, Edit and Delete under it. Tap outside to close.
 */
@Composable
fun SubscriptionSourcePopup(
    title: String, image: Any, onShare: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = colors.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                coil.compose.AsyncImage(
                    model = image, contentDescription = "Source of $title", contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(16.dp)).background(RecallSurfaceHigh),
                )
                SubscriptionActionRow(onShare = onShare, onEdit = onEdit, onDelete = onDelete)
            }
        }
    }
}
