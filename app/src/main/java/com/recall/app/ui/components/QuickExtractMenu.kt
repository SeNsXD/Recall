package com.recall.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.SmartTextClassifier
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurfaceHigh
import kotlinx.coroutines.delay

/** What can be copied from a Snap Text image. [group] is the SmartTextClassifier group it reads. */
enum class QuickExtractField(val label: String, val plural: String, val group: String, val icon: ImageVector) {
    Name("Name", "names", "Names", Icons.Outlined.Person),
    Address("Address", "addresses", "Addresses", Icons.Outlined.LocationOn),
    Phone("Phone number", "phone numbers", "Phone numbers", Icons.Outlined.Phone),
    Email("Email address", "email addresses", "Email addresses", Icons.Outlined.Email),
    Time("Date or time", "dates or times", "Times", Icons.Outlined.Schedule),
    Code("Verification code", "verification codes", "OTPs / verification codes", Icons.Outlined.VpnKey),
}

/** Only the things this particular image actually contains, in a fixed, familiar order. */
fun quickExtractOptions(text: String?): List<Pair<QuickExtractField, List<String>>> {
    if (text.isNullOrBlank()) return emptyList()
    val groups = SmartTextClassifier.classify(text)
    return QuickExtractField.values().mapNotNull { f ->
        groups.firstOrNull { it.label == f.group }?.values?.takeIf { it.isNotEmpty() }?.let { f to it }
    }
}

/** A small result pill shown at the bottom of the Library after a copy. */
class QuickExtractToast(
    val title: String,
    val detail: String?,
    val success: Boolean = true,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

/**
 * Snap Text card: one row "Extract text" that opens a list built from THIS image: only the things it contains
 * (a name, a phone number, an email…) plus "Extract all". Extract all swaps the list, with a little sparkle, for the full text
 * in small type where any single line can be tapped to copy. [onCopy] gets a title, the copied value and the text to copy.
 */
@Composable
fun QuickExtractMenu(
    expanded: Boolean,
    text: String?,
    loading: Boolean,
    failed: Boolean,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    onCopy: (title: String, detail: String?, value: String) -> Unit,
    modifier: Modifier = Modifier,
    /** A control (e.g. a slim Save button) shown to the left of "Extract text" on the same row. */
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    var showAll by remember { mutableStateOf(false) }
    val options = remember(text) { quickExtractOptions(text) }
    // An image that has not been read yet is read as soon as its options open (also after taking a photo).
    LaunchedEffect(expanded, text == null) { if (expanded && text == null && !loading && !failed) onRetry() }

    Column(modifier.fillMaxWidth()) {
        val toggle = Modifier.clickable(role = Role.Button, onClick = { showAll = false; onToggle() })
            .semantics { contentDescription = if (expanded) "Hide extract text options" else "Show extract text options" }
        if (leading != null) {
            // Slim Save on the left, Extract text filling the rest of the same row.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                leading()
                Row(
                    Modifier.weight(1f).padding(vertical = 3.dp).height(36.dp).clip(RoundedCornerShape(18.dp))
                        .background(colors.primary.copy(alpha = 0.16f))
                        .border(1.dp, colors.primary.copy(alpha = 0.40f), RoundedCornerShape(18.dp))
                        .then(toggle).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.DocumentScanner, null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Text("Extract text", color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                }
            }
        } else Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .then(toggle)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.DocumentScanner, null, tint = accent, modifier = Modifier.size(18.dp))
            Text("Extract text", color = accent, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = accent, modifier = Modifier.size(20.dp))
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(160)),
        ) {
            Surface(
                Modifier.fillMaxWidth().padding(top = 4.dp), shape = RoundedCornerShape(16.dp),
                color = RecallSurfaceHigh, border = BorderStroke(1.dp, RecallOutline),
            ) {
                AnimatedContent(
                    targetState = showAll && !text.isNullOrBlank(),
                    transitionSpec = {
                        (fadeIn(tween(320)) + scaleIn(tween(320), initialScale = .9f)) togetherWith
                            (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .96f))
                    },
                    label = "quickExtractPanel",
                ) { all ->
                    if (all) AllTextPanel(text.orEmpty(), accent, onBack = { showAll = false }, onCopy = onCopy)
                    else Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)) {
                        when {
                            loading -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                                Text("Reading this image…", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            text == null && failed -> OptionRow("Couldn't read this image. Tap to try again.", "Try reading this image again", Icons.Outlined.Refresh, accent, true, onClick = onRetry)
                            text == null -> Unit
                            text.isBlank() -> Text("No text found in this image.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp))
                            else -> {
                                if (options.isNotEmpty()) {
                                    Text(
                                        "What do you want to copy?", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.5.sp,
                                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
                                    )
                                    options.forEach { (field, values) ->
                                        OptionRow(
                                            label = field.label, description = "Copy ${field.label.lowercase()}", icon = field.icon, accent = accent, enabled = true,
                                            hint = if (values.size > 1) "${values.size} found" else values.first().take(22),
                                        ) {
                                            val title = if (values.size == 1) "${field.label} copied" else "${values.size} ${field.plural} copied"
                                            onCopy(title, values.joinToString("\n"), values.joinToString("\n"))
                                        }
                                    }
                                    Box(Modifier.padding(vertical = 4.dp, horizontal = 6.dp).fillMaxWidth().height(1.dp).background(RecallOutline))
                                }
                                OptionRow(
                                    label = "Extract all", description = "Show and copy the full text", icon = Icons.Outlined.AutoAwesome, accent = accent,
                                    enabled = true, hint = if (options.isEmpty()) "Full text" else null, bold = true,
                                ) { showAll = true }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The full text in small type, one tappable line at a time, behind a little sparkle. */
@Composable
private fun AllTextPanel(text: String, accent: Color, onBack: () -> Unit, onCopy: (String, String?, String) -> Unit) {
    val lines = remember(text) { text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList() }
    val spin = remember { Animatable(0f) }
    val pulse = remember { Animatable(.6f) }
    LaunchedEffect(Unit) {
        launch { spin.animateTo(360f, tween(700)) }
        pulse.animateTo(1.25f, tween(260)); pulse.animateTo(1f, tween(240))
    }
    Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.AutoAwesome, null, tint = accent,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = spin.value; scaleX = pulse.value; scaleY = pulse.value },
            )
            Text("Extracted text", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp).weight(1f))
            TextButton(onClick = { onCopy("Full text copied", lines.firstOrNull(), text) }, modifier = Modifier.heightIn(min = 44.dp)) {
                Icon(Icons.Outlined.ContentCopy, null, Modifier.size(14.dp)); Spacer(Modifier.width(6.dp)); Text("Copy all", fontSize = 12.5.sp, color = accent)
            }
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Outlined.Close, "Back to options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        Text("Tap a line to copy it", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            lines.forEachIndexed { i, line ->
                var shown by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { delay(minOf(i, 14) * 40L); shown = true }
                AnimatedVisibility(
                    shown,
                    enter = fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) +
                        slideInVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it / 3 },
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 36.dp).clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { onCopy("Line copied", line, line) }
                            .semantics { contentDescription = "Copy line: $line" }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(line, fontSize = 12.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ContentCopy, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .7f), modifier = Modifier.padding(start = 8.dp).size(13.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(
    label: String, description: String, icon: ImageVector, accent: Color, enabled: Boolean,
    hint: String? = null, bold: Boolean = false, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(accent.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
        }
        Text(label, fontSize = 15.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        hint?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp)) }
        Icon(Icons.Outlined.ContentCopy, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
    }
}

/** Bottom pill for a [QuickExtractToast]: a green check for a copy, an amber note for a miss. Hides itself after a few seconds. */
@Composable
fun QuickExtractToastView(toast: QuickExtractToast?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    if (toast == null) return
    LaunchedEffect(toast) { delay(if (toast.actionLabel != null) 6000 else 3500); onDismiss() }
    val tone = if (toast.success) Color(0xFF34D399) else Color(0xFFF5A623)
    Surface(
        modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(18.dp),
        color = RecallSurfaceHigh, border = BorderStroke(1.dp, Color(0xFF2C3340)), shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = if (toast.actionLabel != null) 8.dp else 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(tone.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                Icon(if (toast.success) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = tone, modifier = Modifier.size(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(toast.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                toast.detail?.let {
                    Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (toast.actionLabel != null && toast.onAction != null) {
                TextButton(onClick = { toast.onAction.invoke() }, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text(toast.actionLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
