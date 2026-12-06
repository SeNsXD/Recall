package com.recall.app.ui.components

import com.recall.app.ui.theme.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.view.WindowCompat

/** Rows shown in the viewer's Details sheet, e.g. "Type" to "JPEG image". */
internal class PreviewDetails(val rows: List<Pair<String, String>>)

/**
 * Recall's full-screen viewer.
 *
 * The content fills the screen and the controls float over it: a close button with the file name on top, and
 * (with [bottomBar]) a floating Open in app / Details bar at the bottom. Share is always a round button in the top bar.
 * Nothing here is a refresh button; zoom reset
 * is offered by the image viewer only while zoomed in.
 *
 * - [fullBleed]: the content runs under the controls (images). Otherwise it sits between them (PDF, text, video).
 * - [chromeVisible]: lets the content hide the controls (tap to hide, zoomed in).
 * - [secure]: private items. Sharing and opening elsewhere are removed and a short note replaces them.
 * - Without [bottomBar], open also stays as a round button in the top bar (used by Snap Text).
 */
@Composable
internal fun FullScreenPreviewShell(title: String, onDismiss: () -> Unit, subtitle: String = "Preview",
    secure: Boolean = false, onOpenExternally: (() -> Unit)? = null, onShare: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}, bottomBar: Boolean = false, fullBleed: Boolean = false,
    chromeVisible: Boolean = true, details: PreviewDetails? = null, content: @Composable BoxScope.() -> Unit) {
    var showDetails by remember { mutableStateOf(false) }
    val canShare = !secure && onShare != null
    val canOpen = !secure && onOpenExternally != null
    val barVisible = bottomBar && (secure || canOpen || details != null)
    Dialog(
        onDismissRequest = { if (showDetails) showDetails = false else onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = if (secure) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit
        )
    ) {
        val view = LocalView.current
        FullScreenDialogWindow()
        SideEffect {
            val window = ((view as? DialogWindowProvider) ?: (view.parent as? DialogWindowProvider))?.window ?: return@SideEffect
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        Box(Modifier.fillMaxSize().background(RecallBackground)) {
            // Content: under the controls for images, between them for everything else.
            val contentModifier = if (fullBleed) Modifier.fillMaxSize() else
                Modifier.fillMaxSize().dialogStatusBarsPadding().padding(top = 68.dp)
                    .then(if (barVisible) Modifier.dialogNavigationBarsPadding().padding(bottom = if (secure) 96.dp else 84.dp) else Modifier)
            Box(contentModifier, content = content)

            AnimatedVisibility(
                chromeVisible,
                Modifier.align(Alignment.TopCenter),
                enter = fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
                exit = fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(RecallBackground.copy(alpha = .94f), RecallBackground.copy(alpha = .6f), Color.Transparent)))
                        .dialogStatusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassButton(Icons.Outlined.Close, "Close preview", onDismiss)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = RecallTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = RecallTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    CompositionLocalProvider(LocalContentColor provides RecallTextPrimary) { Row(verticalAlignment = Alignment.CenterVertically, content = actions) }
                    if (canShare) GlassButton(Icons.Outlined.Share, "Share", onShare!!)
                    if (!bottomBar && canOpen) GlassButton(Icons.Outlined.OpenInNew, "Open in another app", onOpenExternally!!)
                }
            }

            AnimatedVisibility(
                barVisible && chromeVisible, Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) +
                    slideInVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it / 2 },
                exit = fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) +
                    slideOutVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it / 2 },
            ) {
                Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, RecallBackground.copy(alpha = .95f)))).dialogNavigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 20.dp)) {
                    if (secure) SecureNote() else ActionBar(onOpenExternally.takeIf { canOpen }, if (details != null) ({ showDetails = true }) else null)
                }
            }

            if (details != null) DetailsSheet(showDetails, title, details) { showDetails = false }
        }
    }
}

@Composable
private fun GlassButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(RecallSurfaceHigh.copy(alpha = .78f)).border(1.dp, Color.White.copy(alpha = .09f), CircleShape)
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, Modifier.size(20.dp), tint = RecallTextPrimary) }
}

@Composable
private fun ActionBar(onOpen: (() -> Unit)?, onDetails: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(RecallSurface.copy(alpha = .94f)).border(1.dp, RecallOutline, RoundedCornerShape(32.dp)).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (onOpen != null) PillButton("Open in app", Icons.Outlined.OpenInNew, true, Modifier.weight(1f), onOpen)
        if (onDetails != null) {
            if (onOpen == null) PillButton("Details", Icons.Outlined.Info, true, Modifier.weight(1f), onDetails)
            else Box(
                Modifier.size(44.dp).clip(CircleShape).background(RecallSurfaceHigh).clickable(onClickLabel = "Details", onClick = onDetails),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Info, "Details", Modifier.size(20.dp), tint = RecallTextPrimary) }
        }
    }
}

@Composable
private fun PillButton(label: String, icon: ImageVector?, filled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(44.dp).clip(CircleShape).background(if (filled) RecallAccent else RecallSurfaceHigh).clickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val tint = if (filled) RecallOnAccent else RecallTextPrimary
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = tint)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium), color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Shown instead of the action bar for private items. */
@Composable
private fun SecureNote() {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(RecallSurface.copy(alpha = .94f)).border(1.dp, RecallOutline, RoundedCornerShape(24.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(RecallSuccess.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp), tint = RecallSuccess)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Private to this app", style = MaterialTheme.typography.titleSmall, color = RecallTextPrimary)
            Text("Screenshots, sharing and opening in other apps are turned off.", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
        }
    }
}

@Composable
private fun DetailsSheet(visible: Boolean, title: String, details: PreviewDetails, onClose: () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
        exit = fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)).clickable(onClick = onClose))
    }
    AnimatedVisibility(
        visible, Modifier.fillMaxSize(),
        enter = slideInVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it },
        exit = slideOutVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(RecallSurface)
                    .border(BorderStroke(1.dp, RecallOutline), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .clickable(enabled = false) {}
                    .dialogNavigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(CircleShape).background(RecallOutline))
                Spacer(Modifier.height(16.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, color = RecallTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                details.rows.forEach { (label, value) ->
                    HorizontalDivider(color = RecallOutline)
                    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = RecallTextSecondary)
                        Spacer(Modifier.width(16.dp))
                        Text(value, style = MaterialTheme.typography.bodyMedium, color = RecallTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(12.dp))
                PillButton("Done", null, false, Modifier.fillMaxWidth(), onClose)
            }
        }
    }
}
