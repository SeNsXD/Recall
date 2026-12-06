package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ask.StorageCleanup
import com.recall.app.ask.StorageCleanupKind
import com.recall.app.ask.StorageReport
import com.recall.app.ask.StorageSafety
import com.recall.app.ask.formatStorageBytes

private val StorageColors = listOf(
    Color(0xFF38D9A9), Color(0xFF6F9CF5), Color(0xFFA78BFA), Color(0xFFF5A04C), Color(0xFFFF8FB1), Color(0xFF9AA0AE),
)
private val StorageDanger = Color(0xFFFF6B6B)
private val StorageLine = Color(0xFF232732)

/**
 * The answer to the Storage shortcut: the total, a bar and one row per kind of data (what it is, how big, whether to
 * keep it), then "Safe to clean up" with a button each for temporary screenshots and the Bin.
 * Emptying the Bin cannot be undone, so its button asks a second time.
 */
@Composable
internal fun EchoStorageCard(
    report: StorageReport,
    busy: Boolean,
    notice: String?,
    onClearScreenshots: () -> Unit,
    onEmptyBin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirming by remember { mutableStateOf<StorageCleanupKind?>(null) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF14161B),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, Color(0xFF262A33)),
    ) {
        Column(Modifier.padding(vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "STORAGE",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text("${formatStorageBytes(report.totalBytes)} used", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = AskRecallPalette.muted)
            }
            if (report.totalBytes > 0L && report.rows.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp).height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    report.rows.forEachIndexed { i, row ->
                        Box(Modifier.weight(row.bytes.toFloat().coerceAtLeast(1f)).height(10.dp).background(StorageColors[i % StorageColors.size], RoundedCornerShape(5.dp)))
                    }
                }
            }
            SectionLabel("WHERE IT IS")
            report.rows.forEachIndexed { i, row ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(10.dp).background(StorageColors[i % StorageColors.size], CircleShape))
                    Column(Modifier.weight(1f)) {
                        Text(row.label, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = AskRecallPalette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(row.detail, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp), color = AskRecallPalette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(formatStorageBytes(row.bytes), style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = AskRecallPalette.text)
                        Text(
                            if (row.safety == StorageSafety.Keep) "Keep" else "Review",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                            color = if (row.safety == StorageSafety.Keep) StorageColors[0] else StorageColors[3],
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(top = 10.dp), color = StorageLine)
            SectionLabel("SAFE TO CLEAN UP")
            if (report.cleanup.isEmpty()) {
                Text(
                    "Nothing to clean up right now.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = AskRecallPalette.muted,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                )
            }
            report.cleanup.forEach { item ->
                CleanupRow(
                    item = item,
                    busy = busy,
                    confirming = confirming == item.kind,
                    onClick = {
                        when {
                            item.permanent && confirming != item.kind -> confirming = item.kind
                            else -> {
                                confirming = null
                                if (item.kind == StorageCleanupKind.EmptyBin) onEmptyBin() else onClearScreenshots()
                            }
                        }
                    },
                    onCancel = { confirming = null },
                )
            }
            if (notice != null) {
                Text(
                    notice,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                )
            }
            Text(
                "Notes, reminders, photos and files are your saved data, so they are marked Keep. Locked items are never touched.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = AskRecallPalette.muted,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp),
        color = AskRecallPalette.muted,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun CleanupRow(item: StorageCleanup, busy: Boolean, confirming: Boolean, onClick: () -> Unit, onCancel: () -> Unit) {
    val tint = if (item.permanent) StorageDanger else StorageColors[3]
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).background(tint.copy(alpha = .16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(if (item.permanent) Icons.Outlined.DeleteOutline else Icons.Outlined.Image, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = AskRecallPalette.text)
                Text(item.detail, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 16.sp), color = AskRecallPalette.muted)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (confirming) {
                TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel", color = AskRecallPalette.muted) }
                Spacer(Modifier.width(6.dp))
            }
            Surface(
                onClick = onClick,
                enabled = !busy,
                shape = RoundedCornerShape(20.dp),
                color = tint.copy(alpha = if (confirming) .30f else .16f),
                border = BorderStroke(1.dp, tint.copy(alpha = .7f)),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            busy -> "Working…"
                            confirming -> "Tap again to empty"
                            else -> item.actionLabel
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        color = tint,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
