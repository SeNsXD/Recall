package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One row of the Replay timeline: time, dot + connector line, then action and detail. */
@Composable
fun TimelineItem(
    time: String,
    action: String,
    detail: String,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    dotColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    secondary: String? = null,
    onClick: (() -> Unit)? = null,
    bottomPadding: Dp = 20.dp,
) {
    val colors = MaterialTheme.colorScheme
    val tap = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .then(tap),
    ) {
        Text(
            time,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal),
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .width(64.dp)
                .padding(top = 2.dp),
        )
        Column(
            modifier = Modifier.width(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.size(8.dp).background(dotColor, CircleShape))
            if (!isLast) {
                Box(
                    Modifier
                        .padding(top = 4.dp)
                        .width(1.dp)
                        .weight(1f)
                        .background(colors.outline)
                )
            }
        }
        Column(modifier = Modifier.padding(start = 10.dp, bottom = bottomPadding)) {
            Text(action.uppercase(), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(detail, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            if (secondary != null) {
                Text(secondary, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

