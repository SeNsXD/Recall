package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.app.RecallApplication
import com.recall.app.data.SwipeCardAction
import com.recall.app.ui.util.OpenResult
import com.recall.app.ui.util.RecallShare

/**
 * Wraps one Library card and lets the person swipe it to Delete or Share, using the left/right actions chosen on the
 * You page. Cards have no Delete or Share buttons of their own.
 * The card always springs back; Delete asks for confirmation first (unless [confirmDelete] is false because the caller
 * already shows its own dialog).
 */
@Composable
fun SwipeActionCard(
    shareKeys: Set<String>,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    onShare: (() -> OpenResult)? = null,
    onDelete: (() -> Unit)? = null,
    deleteTitle: String = "this item",
    confirmDelete: Boolean = true,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { (context.applicationContext as RecallApplication).cardActionPreferences }
    val settings by prefs.settings.collectAsState()
    SwipeActionCardBody(settings.swipeLeft, settings.swipeRight, shareKeys, onMessage, modifier, onShare, onDelete, deleteTitle, confirmDelete, enabled, content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeActionCardBody(
    swipeLeft: SwipeCardAction,
    swipeRight: SwipeCardAction,
    shareKeys: Set<String>,
    onMessage: (String) -> Unit,
    modifier: Modifier,
    onShare: (() -> OpenResult)?,
    onDelete: (() -> Unit)?,
    deleteTitle: String,
    confirmDelete: Boolean,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val recoverable = shareKeys.any { key -> key.startsWith("memory-") || key.startsWith("thing-") || key.startsWith("knowledge-") || key.startsWith("file-") }
    var confirming by remember { mutableStateOf(false) }
    // Read at swipe time (not composition time) so a card locked or unlocked mid-session is respected.
    fun canRun(action: SwipeCardAction): Boolean = enabled && when (action) {
        SwipeCardAction.Delete -> onDelete != null
        SwipeCardAction.Share -> onShare != null && RecallShare.allowed(context, shareKeys)
    }
    fun perform(action: SwipeCardAction) {
        if (!canRun(action)) return
        when (action) {
            SwipeCardAction.Delete -> if (confirmDelete) confirming = true else onDelete?.invoke()
            SwipeCardAction.Share -> onShare?.let { RecallShare.report(it(), onMessage) }
        }
    }
    val handler by rememberUpdatedState { value: SwipeToDismissBoxValue ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> perform(swipeRight)
            SwipeToDismissBoxValue.EndToStart -> perform(swipeLeft)
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value -> handler(value); false }, // always snap back; the action has been triggered
        positionalThreshold = { total -> total * 0.35f },
    )
    // TalkBack users cannot swipe cards, so offer the same two actions as accessibility actions.
    val a11y = listOf(SwipeCardAction.Delete, SwipeCardAction.Share).map { action ->
        CustomAccessibilityAction(if (action == SwipeCardAction.Delete) "Delete" else "Share") { perform(action); true }
    }
    SwipeToDismissBox(
        state = state,
        modifier = modifier.semantics { customActions = a11y },
        enableDismissFromStartToEnd = canRun(swipeRight),
        enableDismissFromEndToStart = canRun(swipeLeft),
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val toLeft = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            if (toRight || toLeft) {
                val action = if (toRight) swipeRight else swipeLeft
                val delete = action == SwipeCardAction.Delete
                val container = if (delete) colors.error else colors.primary
                val onContainer = if (delete) colors.onError else colors.onPrimary
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(container).padding(horizontal = 20.dp),
                    contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (delete) Icons.Outlined.Delete else Icons.Outlined.Share, null, tint = onContainer, modifier = Modifier.size(22.dp))
                        Text(if (delete) "Delete" else "Share", color = onContainer, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium))
                    }
                }
            }
        },
        content = { content() },
    )
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(if (recoverable) "Move to Bin?" else "Delete this item?") },
        text = { Text(if (recoverable) "This moves \"$deleteTitle\" to the Bin. You can restore it for 30 days." else "This removes \"$deleteTitle\" from Recall. This can't be undone.") },
        confirmButton = { TextButton(onClick = { confirming = false; onDelete?.invoke() }) { Text(if (recoverable) "Move to Bin" else "Delete", color = colors.error) } },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
    )
}
