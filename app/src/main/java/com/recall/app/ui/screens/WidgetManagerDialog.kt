package com.recall.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.ui.components.RecallBackButton
import com.recall.app.ui.theme.RecallBackground
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.widget.QuickAction
import com.recall.app.widget.WidgetColors
import com.recall.app.widget.WidgetPalette
import com.recall.app.widget.WidgetThemeMode
import com.recall.app.widget.monoIcon
import com.recall.app.widget.QuickActionsConfig

/**
 * Dedicated, full-screen configuration page for customizing the home screen widget.
 */
@Composable
fun WidgetManagerScreen(onBack: () -> Unit, onMessage: (String) -> Unit) {
    Scaffold(
        topBar = {
            Surface(
                color = RecallBackground,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RecallBackButton(onClick = onBack)
                    Column {
                        Text(
                            text = "Manage widget",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = RecallTextPrimary
                        )
                        Text(
                            text = "Transparency, theme & quick action buttons",
                            style = MaterialTheme.typography.bodySmall,
                            color = RecallTextSecondary
                        )
                    }
                }
            }
        },
        containerColor = RecallBackground,
        modifier = Modifier.fillMaxSize()
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
        ) {
            WidgetManagerContent(
                onDismiss = onBack,
                onMessage = onMessage,
                isDialog = false
            )
        }
    }
}

/** Settings > Manage widget: compatibility dialog for external callers. */
@Composable
fun WidgetManagerDialog(onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerLow,
        ) {
            WidgetManagerContent(onDismiss = onDismiss, onMessage = onMessage, isDialog = true)
        }
    }
}

@Composable
fun WidgetManagerContent(
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
    isDialog: Boolean
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var opacity by remember { mutableFloatStateOf(QuickActionsConfig.opacity(context).toFloat()) }
    var selected by remember { mutableStateOf(QuickActionsConfig.selected(context)) }
    var themeMode by remember { mutableStateOf(QuickActionsConfig.themeMode(context)) }
    var pickedTheme by remember { mutableStateOf(QuickActionsConfig.pickedTheme(context)) }
    val previewColors = remember(themeMode, pickedTheme) {
        val palette = WidgetPalette.resolve(context, themeMode, pickedTheme)
        palette.active(context)
    }
    val valid = selected.size in QuickActionsConfig.MIN_COUNT..QuickActionsConfig.MAX_COUNT

    Column(modifier = if (!isDialog) Modifier.fillMaxSize() else Modifier) {
        if (isDialog) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp)) {
                Text("Manage widget", style = MaterialTheme.typography.headlineSmall, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                Text("Make your home screen widget yours.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Column(
            Modifier
                .weight(1f, fill = !isDialog)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isDialog) 24.dp else 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            WidgetPreview(selected, opacity / 100f, previewColors)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Theme", style = MaterialTheme.typography.titleSmall, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                ThemeModeRow(
                    title = "Material You dark",
                    subtitle = "Follows your wallpaper's dark dynamic colours.",
                    selected = themeMode == WidgetThemeMode.Device,
                    onClick = { themeMode = WidgetThemeMode.Device; QuickActionsConfig.setThemeMode(context, themeMode) },
                )
                ThemeModeRow(
                    title = "Recall dark accent",
                    subtitle = "Always matches Recall's expressive dark theme.",
                    selected = themeMode == WidgetThemeMode.App,
                    onClick = { themeMode = WidgetThemeMode.App; QuickActionsConfig.setThemeMode(context, themeMode) },
                )
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Transparency", style = MaterialTheme.typography.titleSmall, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.primaryContainer)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text("${opacity.toInt()}%", style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryContainer, fontWeight = FontWeight.Bold)
                        }
                    }
                    Slider(
                        value = opacity,
                        onValueChange = { opacity = it },
                        onValueChangeFinished = { QuickActionsConfig.setOpacity(context, opacity.toInt()) },
                        valueRange = 0f..100f,
                        steps = 19,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.primary,
                            activeTrackColor = colors.primary,
                            inactiveTrackColor = colors.surfaceContainerHighest
                        ),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Buttons", style = MaterialTheme.typography.titleSmall, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                        Text(if (valid) "Numbers show their order." else "Pick 4 or 5 to save.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (selected.isNotEmpty()) TextButton(onClick = { selected = emptyList() }) { Text("Clear all", color = colors.onSurfaceVariant) }
                    Text(
                        "${selected.size}/${QuickActionsConfig.MAX_COUNT}", style = MaterialTheme.typography.labelLarge,
                        color = if (valid) colors.onPrimaryContainer else colors.onErrorContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (valid) colors.primaryContainer else colors.errorContainer)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                QuickAction.entries.chunked(4).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { action ->
                            val index = selected.indexOf(action)
                            ActionChoice(
                                action = action, order = if (index >= 0) index + 1 else null, modifier = Modifier.weight(1f),
                                onClick = {
                                    if (index >= 0) selected = selected - action
                                    else if (selected.size < QuickActionsConfig.MAX_COUNT) selected = selected + action
                                    else onMessage("The widget shows up to 5 buttons. Turn one off first")
                                },
                            )
                        }
                        repeat(4 - pair.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) { Text("Cancel", color = colors.onSurfaceVariant) }
            Spacer(Modifier.size(8.dp))
            Button(
                onClick = {
                    if (valid) { QuickActionsConfig.setSelected(context, selected); onDismiss() }
                    else onMessage("Pick at least 4 buttons to save")
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary.copy(alpha = if (valid) 1f else 0.4f), contentColor = colors.onPrimary),
            ) { Text("Done", fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** A small stand-in for the real widget, so theme, transparency and button order can be judged without leaving the card. */
@Composable
private fun WidgetPreview(selected: List<QuickAction>, alpha: Float, c: WidgetColors) {
    Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF07090E))) {
        // Colourful shapes behind the widget so the see-through effect is visible.
        Box(Modifier.offset(x = 26.dp, y = (-18).dp).size(84.dp).clip(CircleShape).background(Color(0xFFE0B44A).copy(alpha = 0.85f)))
        Box(Modifier.align(Alignment.BottomEnd).offset(x = (-24).dp, y = 22.dp).size(96.dp).clip(CircleShape).background(Color(0xFF4F8FEF).copy(alpha = 0.85f)))
        Row(
            Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 14.dp).height(66.dp)
                .clip(RoundedCornerShape(26.dp)).background(Color(c.card).copy(alpha = alpha))
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            selected.forEach { action ->
                Box(
                    Modifier.weight(1f).height(50.dp).clip(CircleShape).background(Color(c.circle).copy(alpha = alpha)),
                    contentAlignment = Alignment.Center,
                ) { WidgetActionIcon(action, Color(c.icon), Modifier.size(22.dp)) }
            }
        }
    }
}

@Composable
private fun ThemeModeRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) colors.onPrimaryContainer.copy(alpha = 0.82f) else colors.onSurfaceVariant
            )
        }
        Box(
            Modifier.size(22.dp).clip(CircleShape)
                .background(if (selected) colors.primary else colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(colors.onPrimary))
        }
    }
}

@Composable
private fun ActionChoice(action: QuickAction, order: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val selected = order != null
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(68.dp)
            .clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(18.dp)
                .clip(CircleShape)
                .background(if (selected) colors.primary else colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (order != null) {
                Text(
                    order.toString(),
                    color = colors.onPrimary,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            WidgetActionIcon(
                action,
                if (selected) colors.onPrimaryContainer else colors.onSurface,
                Modifier.size(20.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                action.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WidgetActionIcon(action: QuickAction, tint: Color, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(action.monoIcon),
        contentDescription = null,
        modifier = modifier,
        colorFilter = ColorFilter.tint(tint)
    )
}
