package com.recall.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How a menu row is coloured: plain, highlighted (blue) or a destructive action (red). */
enum class MenuTone { Normal, Accent, Destructive }

/**
 * The one popup menu used everywhere in Recall: solid (never see-through) rounded surface with a thin outline,
 * so rows stay readable over any screen content. Use with [RecallMenuItem] and [RecallMenuDivider].
 */
@Composable
fun RecallDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = 200.dp),
        offset = offset,
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        content = content,
    )
}

/** One row of a [RecallDropdownMenu]: optional leading icon, a check mark when [selected], 48 dp tall. */
@Composable
fun RecallMenuItem(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    tone: MenuTone = MenuTone.Normal,
    selected: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val textColor = when (tone) {
        MenuTone.Normal -> colors.onSurface
        MenuTone.Accent -> colors.primary
        MenuTone.Destructive -> colors.error
    }
    val iconColor = if (tone == MenuTone.Normal) colors.onSurfaceVariant else textColor
    val leading: (@Composable () -> Unit)? = if (icon != null) {
        { Icon(icon, null, Modifier.size(20.dp), tint = iconColor) }
    } else null
    val trailing: (@Composable () -> Unit)? = if (selected) {
        { Icon(Icons.Outlined.Check, "Selected", Modifier.size(18.dp), tint = colors.primary) }
    } else null
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = textColor) },
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        leadingIcon = leading,
        trailingIcon = trailing,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 16.dp),
    )
}

/** Thin separator between groups of rows in a [RecallDropdownMenu]. */
@Composable
fun RecallMenuDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outline)
}
