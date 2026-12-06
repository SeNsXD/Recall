package com.recall.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.ColorUtils
import com.recall.app.ui.theme.RecallTheme

/**
 * Opened by the launcher when the Sticky Note widget is long-pressed and "Customize" is chosen.
 * Lets you pick the widget's colours: the app's midnight blue, or the phone's wallpaper (device) colours.
 * It holds no Recall data, so it needs no unlock.
 */
class StickyNoteConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }
        // Any way out keeps the widget on the home screen.
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        setContent {
            RecallTheme {
                StickyColorDialog(widgetId = id, onDismiss = { finish() })
            }
        }
    }
}

@Composable
private fun StickyColorDialog(widgetId: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var mode by remember { mutableStateOf(StickyNoteConfig.themeMode(context, widgetId)) }
    fun choose(next: WidgetThemeMode) {
        mode = next
        StickyNoteConfig.setThemeMode(context, widgetId, next)
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerLow,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text("Customize sticky note", style = MaterialTheme.typography.headlineSmall, color = colors.onSurface, fontWeight = FontWeight.Bold)
                    Text("Choose the dark tonal colours for this widget.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
                ColorChoiceRow(
                    title = "App color",
                    subtitle = "Deep cobalt blue matching Recall's sticky notes.",
                    swatchMode = WidgetThemeMode.App,
                    selected = mode == WidgetThemeMode.App,
                    onClick = { choose(WidgetThemeMode.App) },
                )
                ColorChoiceRow(
                    title = "Device color",
                    subtitle = "Follows your Material You dark wallpaper colours.",
                    swatchMode = WidgetThemeMode.Device,
                    selected = mode == WidgetThemeMode.Device,
                    onClick = { choose(WidgetThemeMode.Device) },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Done", color = colors.primary, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun ColorChoiceRow(title: String, subtitle: String, swatchMode: WidgetThemeMode, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val swatch = remember(swatchMode) {
        if (swatchMode == WidgetThemeMode.App) {
            Color(StickyNoteConfig.MIDNIGHT_PAPER) to Color(StickyNoteConfig.MIDNIGHT_ACCENT)
        } else {
            val c = WidgetPalette.resolve(context, swatchMode).active(context)
            Color(ColorUtils.blendARGB(c.card, c.icon, 0.16f)) to Color(c.icon)
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(swatch.first), contentAlignment = Alignment.Center) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(swatch.second))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) colors.onPrimaryContainer.copy(alpha = 0.8f) else colors.onSurfaceVariant,
            )
        }
        Box(
            Modifier.size(20.dp).clip(CircleShape).background(if (selected) colors.primary else colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(colors.onPrimary))
        }
    }
}
