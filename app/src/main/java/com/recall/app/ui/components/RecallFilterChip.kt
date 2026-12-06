package com.recall.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallMotion

/**
 * Material 3 Expressive filter chip with spring shape morphing (12dp squircle ↔ full pill)
 * and tonal secondaryContainer fill on selection.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun RecallFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    slim: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    val cs = MaterialTheme.colorScheme
    val background by animateColorAsState(
        targetValue = if (selected) cs.secondaryContainer else cs.surfaceContainerHigh,
        animationSpec = RecallMotion.EffectsColor,
        label = "chipBg",
    )
    val foreground by animateColorAsState(
        targetValue = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
        animationSpec = RecallMotion.EffectsColor,
        label = "chipFg",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 20.dp else 12.dp,
        animationSpec = RecallMotion.SpatialBouncyDp,
        label = "chipRadius",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(36.dp)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(cornerRadius),
        color = background,
        contentColor = foreground,
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (leadingIcon != null) 12.dp else 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            leadingIcon?.let {
                Icon(
                    it,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = foreground,
                maxLines = 1,
            )
        }
    }
}
