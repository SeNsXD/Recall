package com.recall.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Layout for any action area with more than two buttons: one full-width primary button on top
 * (use [PrimaryButton] with a leading icon), then the remaining actions side by side in this row.
 * Give each [SecondaryActionButton] Modifier.weight(1f) so they share the width equally.
 */
@Composable
fun SecondaryActionRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Compact borderless, fill-free button used under a primary button in a [SecondaryActionRow]. */
@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    /** Theme-coloured fill with blue text instead of the plain outline. */
    tinted: Boolean = false,
    /** Keep the label on one line (smaller type and padding so three buttons fit side by side). */
    singleLine: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = androidx.compose.foundation.shape.CircleShape,
        // Plain: thin pill outline, no fill. Tinted: clearly visible theme fill, no outline.
        border = if (tinted) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = if (singleLine) 8.dp else 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (tinted) colors.primary.copy(alpha = 0.28f).compositeOver(colors.background) else androidx.compose.ui.graphics.Color.Transparent,
            contentColor = if (tinted) colors.primary else colors.onSurface,
            disabledContainerColor = if (tinted) colors.primary.copy(alpha = 0.12f).compositeOver(colors.background) else androidx.compose.ui.graphics.Color.Transparent,
            disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.6f),
        ),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(if (singleLine) 16.dp else 17.dp))
            Spacer(Modifier.width(if (singleLine) 4.dp else 6.dp))
        }
        Text(
            text,
            style = if (singleLine) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = if (singleLine) 1 else 2,
            softWrap = !singleLine,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Circular icon-only pill for secondary companion actions: translucent fill, thin outline and icon in the app's theme (primary) colour.
 * Sized at 48.dp to sit seamlessly alongside a 48.dp [PrimaryButton].
 * [description] is read by screen readers since there is no visible text.
 */
@Composable
fun IconPillButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.size(48.dp),
        shape = androidx.compose.foundation.shape.CircleShape,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = if (enabled && !loading) 0.65f else 0.25f)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            // Mostly solid tint of the theme colour behind the icon.
            containerColor = colors.primary.copy(alpha = if (loading) 0.28f else 0.34f).compositeOver(colors.background),
            contentColor = colors.primary,
            disabledContainerColor = colors.primary.copy(alpha = 0.12f).compositeOver(colors.background),
            disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = colors.primary,
            )
        } else {
            Icon(icon, contentDescription = description, modifier = Modifier.size(22.dp))
        }
    }
}
