package com.recall.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.recall.app.RecallApplication
import com.recall.app.ui.util.OpenResult

/** Hidden for currently locked destinations/items; the utility also rechecks at click time. */
@Composable
fun ShareAction(lockKeys:Set<String>, onMessage:(String)->Unit = {}, plain: Boolean = false, share:()->OpenResult) {
    val context=LocalContext.current
    val locks by (context.applicationContext as RecallApplication).libraryCardStateRepository.lockedKeys.collectAsState()
    if(lockKeys.none { it in locks }) {
        if (plain) {
            IconButton(onClick = { com.recall.app.ui.util.RecallShare.report(share(), onMessage) }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.Share, "Share", tint = MaterialTheme.colorScheme.onSurface)
            }
        } else CompactShareButton(onClick={
            com.recall.app.ui.util.RecallShare.report(share(),onMessage)
        })
    }
}

/** Icon-only sharing with a full 48 dp touch target. */
@Composable
fun CompactShareButton(onClick:()->Unit) {
    val colors=androidx.compose.material3.MaterialTheme.colorScheme
    CardUtilityButton(onClick,Icons.Outlined.Share,"Share",colors.surfaceVariant,colors.outline.copy(alpha=.35f),androidx.compose.ui.graphics.Color.Unspecified)
}
