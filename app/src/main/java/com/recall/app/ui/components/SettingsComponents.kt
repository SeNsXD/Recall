package com.recall.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ui.theme.RecallMotion
import com.recall.app.ui.theme.RecallShapeTokens

/**
 * Material 3 Expressive rounded card group for Settings and structured panels.
 * Uses tonal [MaterialTheme.colorScheme.surfaceContainer] elevation without harsh outlines.
 */
@Composable
fun SettingsGroup(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            SectionHeader(title, modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RecallShapeTokens.CardLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                content = content,
            )
        }
    }
}

/**
 * Expressive Material 3 segmented settings group where each item renders as its own connected
 * tonal card (22dp outer corners, 6dp inner corners, 2.5dp deep dark canvas gap between rows).
 * Zero white glare, zero harsh outlines.
 */
@Composable
fun SegmentedSettingsGroup(
    title: String? = null,
    itemCount: Int,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    itemContent: @Composable (index: Int) -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            SectionHeader(
                title = title,
                color = accentColor,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
            repeat(itemCount) { index ->
                val shape = RecallShapeTokens.segmentedItem(
                    index = index,
                    count = itemCount,
                    outer = 22.dp,
                    inner = 6.dp,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    itemContent(index)
                }
            }
        }
    }
}

/** Convenience overload that accepts a dynamic list of row composables for segmented groups. */
@Composable
fun SegmentedSettingsList(
    title: String? = null,
    accentColor: Color? = null,
    modifier: Modifier = Modifier,
    rows: List<@Composable () -> Unit>,
) {
    SegmentedSettingsGroup(
        title = title,
        itemCount = rows.size,
        modifier = modifier,
        accentColor = accentColor,
    ) { index ->
        rows[index]()
    }
}

/** Subtle M3 outlineVariant divider inset past the leading expressive icon tile. */
@Composable
fun SettingsDivider(inset: Boolean = true) {
    HorizontalDivider(
        modifier = Modifier.padding(start = if (inset) 50.dp else 0.dp),
        thickness = 0.75.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}

/**
 * Material 3 Expressive settings row with colorful tonal squircle icon badge, crisp single-line
 * 14sp semi-bold title, 12sp subtitle hierarchy, optional colored status text, and trailing control.
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    iconContainerColor: Color? = null,
    subtitleColor: Color? = null,
    status: String? = null,
    statusColor: Color? = null,
    horizontalPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val cs = MaterialTheme.colorScheme
    val clickable = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else Modifier

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickable)
            .heightIn(min = 56.dp)
            .padding(horizontal = horizontalPadding, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            val resolvedTint = iconTint ?: cs.onSecondaryContainer
            val badgeBg = iconContainerColor
                ?: if (iconTint != null) iconTint.copy(alpha = 0.18f) else cs.secondaryContainer
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = resolvedTint, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.15).sp,
                ),
                color = titleColor ?: cs.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                    color = subtitleColor ?: cs.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (status != null) {
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = statusColor ?: cs.primary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun ChevronTrailing(tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(
        Icons.Outlined.ChevronRight,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(19.dp),
    )
}

/**
 * Material 3 Expressive Switch with checkmark icon inside the active thumb and crisp tonal colors.
 */
@Composable
fun RecallSwitch(
    checked: Boolean,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onAccentColor: Color = MaterialTheme.colorScheme.onPrimary,
    onCheckedChange: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            }
        } else null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = onAccentColor,
            checkedTrackColor = accentColor,
            checkedIconColor = accentColor,
            uncheckedThumbColor = cs.onSurfaceVariant,
            uncheckedTrackColor = cs.surfaceContainerHighest,
            uncheckedBorderColor = cs.outline.copy(alpha = 0.65f),
        ),
    )
}
