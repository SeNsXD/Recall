package com.recall.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.app.ui.screens.SyncMode
import com.recall.app.ui.screens.SyncStatusState
import com.recall.app.ui.theme.LocalRecallDarkTheme
import com.recall.app.ui.theme.recallSuccessColor
import com.recall.app.ui.theme.recallWarningColor

private const val SYNC_NUDGE_AFTER_ITEMS = 3

@Composable
private fun nudgePulse(active: Boolean): Float {
    if (!active) return 1f
    val transition = rememberInfiniteTransition(label = "syncNudge")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "syncNudgeScale",
    ).value
}

/**
 * Material 3 Expressive tonal Synced status pill for the Home top app bar.
 */
@Composable
fun SyncStatusChip(state: SyncStatusState?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (state == null) return
    val cs = MaterialTheme.colorScheme
    val isDark = LocalRecallDarkTheme.current
    val successInk = recallSuccessColor()
    val warningInk = recallWarningColor()

    val (container, content) = when (state.mode) {
        SyncMode.Synced -> Pair(
            if (isDark) successInk.copy(alpha = 0.16f) else successInk.copy(alpha = 0.13f),
            successInk,
        )
        SyncMode.Syncing -> Pair(cs.primaryContainer, cs.onPrimaryContainer)
        SyncMode.Failed -> Pair(cs.errorContainer, cs.onErrorContainer)
        SyncMode.NotSynced, SyncMode.NotConnected -> Pair(
            if (isDark) warningInk.copy(alpha = 0.16f) else warningInk.copy(alpha = 0.14f),
            warningInk,
        )
    }

    val nudge = state.mode == SyncMode.NotSynced && state.pendingItems > SYNC_NUDGE_AFTER_ITEMS
    val pulse = nudgePulse(nudge)
    val label = when (state.mode) {
        SyncMode.Synced -> "Synced"
        SyncMode.NotSynced -> if (nudge) "Tap to sync" else "Not synced"
        SyncMode.NotConnected -> "Not synced"
        SyncMode.Failed -> "Retry sync"
        SyncMode.Syncing -> when {
            state.waiting -> "Waiting…"
            state.fraction != null -> "${(state.fraction * 100).toInt().coerceIn(0, 100)}%"
            else -> "Syncing…"
        }
    }
    val description = when (state.mode) {
        SyncMode.Synced -> "Everything is synced to Google Drive"
        SyncMode.NotSynced -> if (nudge) "${state.pendingItems} items not backed up to Google Drive. Tap to sync now" else "Not synced to Google Drive. Tap to sync now"
        SyncMode.NotConnected -> "Google Drive is not connected"
        SyncMode.Failed -> "Last sync failed. Tap to retry"
        SyncMode.Syncing -> "Syncing to Google Drive"
    }
    val clickable = state.mode == SyncMode.NotSynced || state.mode == SyncMode.Failed || state.mode == SyncMode.NotConnected

    Surface(
        onClick = onClick,
        enabled = clickable,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = modifier
            .graphicsLayer { scaleX = pulse; scaleY = pulse }
            .semantics { contentDescription = description },
    ) {
        Row(
            Modifier
                .heightIn(min = 34.dp)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when (state.mode) {
                SyncMode.Syncing -> CircularProgressIndicator(Modifier.size(13.dp), color = content, strokeWidth = 2.dp)
                else -> Icon(
                    when (state.mode) {
                        SyncMode.Synced -> Icons.Outlined.CloudDone
                        SyncMode.NotSynced -> Icons.Outlined.CloudUpload
                        SyncMode.NotConnected -> Icons.Outlined.CloudOff
                        else -> Icons.Outlined.ErrorOutline
                    },
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = content,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
