package com.recall.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallOnAccent
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallWarning
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary

/** Onboarding explainer pages: 0 = Encrypted Cloud Backup, 1 = Legacy Backup. Next skips ahead. */
internal const val BACKUP_INTRO_PAGES = 2
internal const val BACKUP_INTRO_AUTO_MS = 7000L

@Composable
internal fun BackupOptionsIntro(page: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) },
            label = "backup-intro-page",
        ) { current ->
            if (current == 0) {
                BackupOptionPage(
                    title = "Encrypted Cloud Backup",
                    body = "Recall saves an encrypted backup to your own Google Drive. Turn on automatic backups and restore on any phone with the same Google account.",
                    targetIcon = Icons.Outlined.CloudQueue,
                    lockedCaption = "Encrypted before it leaves your phone",
                    doneCaption = "Saved to your Google Drive",
                )
            } else {
                BackupOptionPage(
                    title = "Legacy Backup",
                    body = "Export everything to one file locked with your own password. Keep it on your phone, an SD card or any folder.",
                    warning = "If you forget the password, we can't recover it for you.",
                    targetIcon = Icons.Outlined.SaveAlt,
                    lockedCaption = "Locked with your password",
                    doneCaption = "Saved as one file",
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            repeat(BACKUP_INTRO_PAGES) { index ->
                val color by animateColorAsState(if (index == page) RecallAccent else RecallOutline, label = "dot")
                Box(Modifier.padding(horizontal = 4.dp).size(8.dp).background(color, CircleShape))
            }
        }
    }
}

@Composable
private fun BackupOptionPage(title: String, body: String, targetIcon: ImageVector, lockedCaption: String, doneCaption: String, warning: String? = null) {
    Surface(shape = RoundedCornerShape(24.dp), color = RecallSurface) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BackupFlowAnimation(targetIcon, lockedCaption, doneCaption)
            Text(title, style = MaterialTheme.typography.titleLarge, color = RecallTextPrimary)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = RecallTextSecondary)
            if (warning != null) {
                Surface(shape = RoundedCornerShape(12.dp), color = RecallWarning.copy(alpha = 0.14f)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(20.dp), tint = RecallWarning)
                        Text(warning, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = RecallWarning)
                    }
                }
            }
        }
    }
}

/** Phone → (file gets locked) → destination, looping: your data is locked, travels, and is saved. */
@Composable
private fun BackupFlowAnimation(targetIcon: ImageVector, lockedCaption: String, doneCaption: String) {
    val transition = rememberInfiniteTransition(label = "backup-flow")
    val p by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "progress",
    )
    val travel = ((p - 0.1f) / 0.75f).coerceIn(0f, 1f)
    val locked = p > 0.28f
    val arrived = p > 0.85f
    val pulse by animateFloatAsState(if (arrived) 1.15f else 1f, tween(250), label = "pulse")
    val packetAlpha by animateFloatAsState(if (arrived) 0f else 1f, tween(200), label = "packet-alpha")
    val targetTint by animateColorAsState(if (arrived) RecallSuccess else RecallAccent, label = "target-tint")
    val iconBox = 60.dp
    val packet = 34.dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(70.dp)) {
            val span = maxWidth - iconBox
            Box(
                Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = iconBox)
                    .height(2.dp).background(RecallOutline, RoundedCornerShape(1.dp)),
            )
            Surface(Modifier.align(Alignment.CenterStart).size(iconBox), shape = RoundedCornerShape(18.dp), color = RecallSurfaceHigh) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.PhoneAndroid, null, Modifier.size(28.dp), tint = RecallAccent)
                }
            }
            Surface(Modifier.align(Alignment.CenterEnd).size(iconBox).scale(pulse), shape = RoundedCornerShape(18.dp), color = RecallSurfaceHigh) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(targetIcon, null, Modifier.size(28.dp), tint = targetTint)
                }
            }
            Surface(
                Modifier.align(Alignment.CenterStart).offset(x = (iconBox - packet) / 2 + span * travel).size(packet).alpha(packetAlpha),
                shape = CircleShape, color = if (locked) RecallAccent else RecallSurfaceHigh,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (locked) Icons.Outlined.Lock else Icons.Outlined.Description, null, Modifier.size(18.dp),
                        tint = if (locked) RecallOnAccent else RecallTextPrimary,
                    )
                }
            }
        }
        Text(
            when { !locked -> "Your data"; !arrived -> lockedCaption; else -> doneCaption },
            style = MaterialTheme.typography.labelLarge, color = RecallTextSecondary,
        )
    }
}
