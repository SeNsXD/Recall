package com.recall.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.recall.app.data.SmartTextClassifier

@Composable
fun SmartExtractedText(
    text: String?, loading: Boolean, failed: Boolean, expanded: Boolean,
    onExtract: () -> Unit, onToggle: () -> Unit, modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    val groups = text?.takeIf { it.isNotBlank() }?.let(SmartTextClassifier::classify).orEmpty()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (!loading && (text == null || failed)) onExtract() else onToggle() }, enabled = !loading) {
                if (loading) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.TextSnippet, null)
                Spacer(Modifier.width(7.dp))
                Text(when { loading -> "Extracting…"; failed -> "Retry extraction"; text == null -> "Extract text"; else -> "Extracted information" })
            }
            if (text != null) TextButton(onClick = onToggle) {
                Text(if (expanded) "Hide" else "Show")
                Icon(Icons.Outlined.ExpandMore, null, Modifier.rotate(if (expanded) 180f else 0f))
            }
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                when {
                    loading -> Text("Reading this image on your device…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    failed -> Text("Couldn't read this image. Try again.", color = colors.error, style = MaterialTheme.typography.bodySmall)
                    text == null -> Text("Tap Extract text to read this screenshot.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    groups.none { it.values.isNotEmpty() } -> Text("No readable text found in this image.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    else -> {
                        val all = groups.flatMap { it.values }
                        TextButton(onClick = { clipboard.setText(AnnotatedString(all.joinToString("\n"))) }) {
                            Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Copy all")
                        }
                        groups.filter { it.values.isNotEmpty() }.forEach { group ->
                            Text(group.label, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                            group.values.forEach { value ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(value, Modifier.weight(1f).padding(vertical = 3.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                                    TextButton(onClick = { clipboard.setText(AnnotatedString(value)) }) {
                                        Icon(Icons.Outlined.ContentCopy, "Copy", Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
