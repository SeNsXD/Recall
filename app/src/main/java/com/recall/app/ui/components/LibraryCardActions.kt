package com.recall.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.RecallWarning

@Composable
fun LibraryCardActions(
    isPinned: Boolean,
    isLocked: Boolean,
    onPinClick: () -> Unit,
    onLockClick: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CardUtilityButton(
            onPinClick,
            if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
            if (isPinned) "Unpin from Home" else "Pin to Home",
            Color.Transparent, Color.Transparent,
            if (isPinned) RecallAccent else Color.Unspecified,
            size = 36.dp,
        )
        CardUtilityButton(
            onLockClick,
            if (isLocked) Icons.Filled.Lock else Icons.Outlined.LockOpen,
            if (isLocked) "Unlock card" else "Lock card",
            Color.Transparent, Color.Transparent,
            if (isLocked) RecallWarning else Color.Unspecified,
            size = 36.dp,
        )
    }
}
