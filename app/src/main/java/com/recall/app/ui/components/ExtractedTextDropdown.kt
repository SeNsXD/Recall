package com.recall.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Card icon button that pulls the text out of an image. Shows a small spinner while it is reading. */
@Composable
fun ExtractTextAction(onClick: () -> Unit, loading: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    if (loading) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.primary)
        }
    } else {
        CardUtilityButton(onClick, Icons.Outlined.TextSnippet, "Extract text", androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Transparent, colors.onSurface)
    }
}

/** "Extracted text" row that opens a panel with the text underneath, used below an image's card actions. */
@Composable
fun ExtractedTextDropdown(text: String?, loading: Boolean, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onToggle).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.TextSnippet, null, tint = colors.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Extracted text", style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, if (expanded) "Hide extracted text" else "Show extracted text",
                tint = colors.primary, modifier = Modifier.size(22.dp).rotate(if (expanded) 180f else 0f))
        }
        AnimatedVisibility(expanded) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surfaceVariant.copy(alpha = .5f)).padding(12.dp)) {
                if (loading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("Reading text…", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                } else SelectionContainer {
                    Text(text.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                }
            }
        }
    }
}
