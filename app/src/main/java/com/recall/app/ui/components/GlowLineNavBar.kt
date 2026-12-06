package com.recall.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ui.theme.LocalRecallDarkTheme
import com.recall.app.ui.theme.RecallMotion
import com.recall.app.ui.theme.RecallShapeTokens
import com.recall.app.ui.theme.RecallTheme
import com.recall.app.ui.theme.ThemeMode
import kotlin.math.roundToInt

/** One destination in Recall's floating Material You Expressive bottom navigation dock. */
@Immutable
data class GlowNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val iconRes: Int? = null,
)

/** Theme-derived Material You Expressive colors for the floating bottom navigation dock. */
@Immutable
data class GlowNavColors(
    val container: Color,
    val border: Color,
    val indicatorStart: Color,
    val indicatorEnd: Color,
    val glow: Color,
    val glowAlpha: Float,
    val selectedIcon: Color,
    val selectedLabel: Color,
    val unselected: Color,
    val urgentIndicator: Color,
)

object GlowNavDefaults {
    @Composable
    fun colors(
        container: Color = lerp(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.primaryContainer,
            0.14f,
        ),
        border: Color = Color.Transparent,
        indicatorStart: Color = MaterialTheme.colorScheme.primaryContainer,
        indicatorEnd: Color = MaterialTheme.colorScheme.primaryContainer,
        glow: Color = MaterialTheme.colorScheme.primary,
        selectedIcon: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLabel: Color = MaterialTheme.colorScheme.onPrimaryContainer,
        unselected: Color = MaterialTheme.colorScheme.onSurfaceVariant,
        urgentIndicator: Color = MaterialTheme.colorScheme.error,
    ): GlowNavColors = GlowNavColors(
        container = container,
        border = border,
        indicatorStart = indicatorStart,
        indicatorEnd = indicatorEnd,
        glow = glow,
        glowAlpha = 0f,
        selectedIcon = selectedIcon,
        selectedLabel = selectedLabel,
        unselected = unselected,
        urgentIndicator = urgentIndicator,
    )
}

/**
 * Material You Expressive Floating Dock Navigation Bar.
 * Features a vibrant tonal floating pill container, a bright spring-gliding primaryContainer active pill,
 * tactile filled/outlined icon transitions, and zero muddy gray styling.
 */
@Composable
fun GlowLineNavBar(
    items: List<GlowNavItem>,
    selectedRoute: String?,
    onSelect: (GlowNavItem) -> Unit,
    modifier: Modifier = Modifier,
    colors: GlowNavColors = GlowNavDefaults.colors(),
    urgent: Boolean = false,
    onLongPress: (String) -> Unit = {},
    indicatorPosition: Float? = null,
) {
    if (items.isEmpty()) return
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    val animatedFallbackIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = RecallMotion.SpatialBouncyFloat,
        label = "navIndicatorFallback",
    )
    val resolvedPosition = (indicatorPosition ?: animatedFallbackIndex)
        .coerceIn(0f, (items.size - 1).coerceAtLeast(0).toFloat())

    val dockShape = RecallShapeTokens.FloatingDock
    val pillShape = RecallShapeTokens.NavPill

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = dockShape,
            color = colors.container,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                val density = LocalDensity.current
                val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                val slotWidth = maxWidth / items.size
                val slotWidthPx = with(density) { slotWidth.toPx() }
                val effectivePos = if (isRtl) (items.size - 1) - resolvedPosition else resolvedPosition

                // Bright Material You Expressive active pill gliding smoothly behind the selected tab
                Box(
                    modifier = Modifier
                        .offset { IntOffset((effectivePos * slotWidthPx).roundToInt(), 0) }
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(pillShape)
                        .background(colors.indicatorStart),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        GlowNavTab(
                            item = item,
                            selected = index == selectedIndex,
                            urgent = urgent,
                            colors = colors,
                            onClick = { onSelect(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.GlowNavTab(
    item: GlowNavItem,
    selected: Boolean,
    urgent: Boolean,
    colors: GlowNavColors,
    onClick: () -> Unit,
) {
    val iconColor by animateColorAsState(
        targetValue = if (selected) colors.selectedIcon else colors.unselected,
        animationSpec = RecallMotion.EffectsColor,
        label = "navIconColor",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) colors.selectedLabel else colors.unselected,
        animationSpec = RecallMotion.EffectsColor,
        label = "navLabelColor",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 0.95f,
        animationSpec = RecallMotion.SpatialBouncyFloat,
        label = "navIconScale",
    )
    val interaction = remember(item.route) { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RecallShapeTokens.NavPill)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                contentDescription = item.label
                this.selected = selected
                if (item.label == "Inbox" && urgent) stateDescription = "Items expire within six hours"
            }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale },
            ) {
                if (item.iconRes != null) {
                    Image(
                        painter = painterResource(item.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        colorFilter = ColorFilter.tint(iconColor),
                    )
                } else {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                if (item.label == "Inbox" && urgent) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(7.dp)
                            .background(colors.urgentIndicator, CircleShape),
                    )
                }
            }

            Spacer(Modifier.height(3.dp))
            Text(
                text = item.label,
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    lineHeight = 12.sp,
                    letterSpacing = 0.1.sp,
                ),
            )
        }
    }
}

private val previewItems = listOf(
    GlowNavItem("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    GlowNavItem("passwords_tab", "Passwords", Icons.Outlined.Key, Icons.Filled.Key),
    GlowNavItem("reminders", "Reminders", Icons.Outlined.NotificationsActive, Icons.Filled.NotificationsActive),
    GlowNavItem("you", "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
)

@Preview(name = "M3 Expressive Dock · Dark", showBackground = true)
@Composable
private fun GlowLineNavBarDarkPreview() {
    RecallTheme(dynamicColor = false) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            verticalArrangement = Arrangement.Bottom,
        ) {
            GlowLineNavBar(previewItems, "passwords_tab", {}, urgent = true)
        }
    }
}
