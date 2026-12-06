package com.recall.app.ui.components

import com.recall.app.ui.theme.readableContentColor
import com.recall.app.ui.theme.cardTitle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun QuickAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    subtitle: String = when (label) {
        "Save something" -> "Thoughts, ideas, links"
        "Remind me" -> "Date & time"
        "Where I Put It" -> "Remember where you kept your things."
        "Drop a file" -> "24h temporary shelf"
        else -> ""
    },
) {
    val foreground = readableContentColor(containerColor, contentColor)
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 120.dp), shape = RoundedCornerShape(24.dp), color = containerColor, border = androidx.compose.foundation.BorderStroke(1.dp, contentColor.copy(alpha = .20f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Icon(icon, null, tint = foreground, modifier = Modifier.size(28.dp))
                Icon(Icons.Outlined.ArrowOutward, null, tint = readableContentColor(containerColor, foreground.copy(alpha = .48f), 3f), modifier = Modifier.size(22.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.cardTitle, color = foreground)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = readableContentColor(containerColor, MaterialTheme.colorScheme.onSurfaceVariant))
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, backgroundColor = 0xFF07080C)
@Composable
private fun CaptureTilePreview() = com.recall.app.ui.theme.RecallTheme {
    QuickAction("Password", Icons.Outlined.ArrowOutward, {}, Modifier.width(170.dp), com.recall.app.ui.theme.RecallVioletTile, com.recall.app.ui.theme.RecallVioletText)
}
