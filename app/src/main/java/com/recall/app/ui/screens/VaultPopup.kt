package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.recall.app.ui.components.recallIconButtonColors

/**
 * Centred popup window used by the password manager (create / rename / reorder categories, import passwords).
 * It floats over the vault instead of taking over the whole screen, follows the selected app theme and keeps the
 * secure-window flag so nothing inside it shows up in screenshots or recents.
 */
@Composable
internal fun VaultPopup(
    title: String,
    icon: ImageVector,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    dismissOnOutsideClick: Boolean = true,
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * (if (compact) 0.8f else 0.86f)
    val scroll = rememberScrollState()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnClickOutside = dismissOnOutsideClick,
            usePlatformDefaultWidth = false,
            securePolicy = SecureFlagPolicy.SecureOn,
        ),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.padding(horizontal = if (compact) 28.dp else 20.dp).widthIn(max = if (compact) 340.dp else 420.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(if (compact) 24.dp else 28.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outline),
                shadowElevation = 16.dp,
            ) {
                Column(
                    if (compact) Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 14.dp)
                    else Modifier.padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.size(if (compact) 34.dp else 40.dp).clip(RoundedCornerShape(if (compact) 11.dp else 13.dp)).background(colors.primary.copy(alpha = .14f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(icon, null, Modifier.size(if (compact) 18.dp else 20.dp), tint = colors.primary) }
                        Column(Modifier.weight(1f)) {
                            Text(title, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = if (compact) 1 else 2)
                        }
                        IconButton(colors = recallIconButtonColors(), onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
                    }
                    // Content gets the same right inset as the left one (the header's close button sits in the 14 dp).
                    // Compact popups (generator, password editor) scroll inside themselves when the keyboard or a small screen cuts the height.
                    Column(
                        (if (compact) Modifier.weight(1f, fill = false).verticalScroll(scroll) else Modifier.weight(1f, fill = false)).padding(end = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp), content = content,
                    )
                }
            }
        }
    }
}
