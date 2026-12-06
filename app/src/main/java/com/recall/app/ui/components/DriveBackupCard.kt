package com.recall.app.ui.components

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.backup.BackupStatus
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallWarning

private val DriveCardTop = Color(0xFF1B2D6B)
private val DriveCardMid = Color(0xFF1A2350)
private val DriveCardBottom = Color(0xFF14183A)
private val DriveCardEdge = Color(0xFF2A3A7A)
private val DriveCardMuted = Color(0xFF9AA8D0)

/**
 * Hero card for the Google Drive Backup screen: status pill, "Encrypted Google Drive Backups" headline, the
 * phone → lock → cloud picture and the connected account (plus last backup / size / mode when [showStats]).
 * It is only tappable when [onClick] is given. Everything shown comes from [status].
 */
@Composable
fun DriveBackupCard(
    status: BackupStatus,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    showStats: Boolean = true,
    needsReconnect: Boolean = false,
    /** When set, the "Connected" label on the account strip becomes a tappable "Disconnect". */
    onDisconnect: (() -> Unit)? = null,
    disconnectEnabled: Boolean = true,
) {
    val context = LocalContext.current
    val connected = status.account != null

    val stateColor = when {
        !connected -> DriveCardMuted
        status.isFailed || needsReconnect -> RecallWarning
        else -> RecallSuccess
    }
    val stateText = when {
        !connected -> "Not connected"
        needsReconnect -> "Reconnect needed"
        status.isFailed -> "Needs attention"
        status.busy -> "Backing up…"
        else -> "Connected · Synced"
    }

    BackupHeroCard(
        pillText = stateText,
        pillColor = stateColor,
        title = "Encrypted\nGoogle Drive\nBackups",
        picture = { BackupFlowPicture(Icons.Outlined.Cloud, Modifier.size(width = 132.dp, height = 118.dp)) },
        modifier = modifier,
        onClick = onClick,
    ) {
        DriveAccountStrip(account = status.account, onDisconnect = onDisconnect, disconnectEnabled = disconnectEnabled)

        if (connected && showStats) {
            if (status.isFailed) {
                Text(
                    status.message,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = RecallWarning,
                    modifier = Modifier.padding(top = 10.dp, start = 2.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            val lastText = if (status.lastAt > 0L) {
                DateUtils.getRelativeTimeSpanString(
                    status.lastAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                ).toString()
            } else {
                "Never"
            }
            val sizeText = if (status.size > 0L) Formatter.formatShortFileSize(context, status.size) else "—"
            val modeText = when {
                !status.automatic -> "Manual"
                status.unmetered -> "Auto · Wi-Fi"
                else -> "Auto"
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DriveStat("Last backup", lastText, Modifier.weight(1.25f))
                DriveStat("Size", sizeText, Modifier.weight(0.8f))
                DriveStat("Mode", modeText, Modifier.weight(1f))
            }
        }
    }
}

/**
 * Shared hero shell used by the Google Drive and Legacy backup screens: gradient card with a status pill and
 * headline on the left, a [picture] on the right and [content] underneath. Tappable only when [onClick] is set.
 */
@Composable
fun BackupHeroCard(
    pillText: String,
    pillColor: Color,
    title: String,
    picture: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(DriveCardTop, DriveCardMid, DriveCardBottom)))
            .border(1.dp, DriveCardEdge, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
    ) {
        // Two faint rings behind the picture, top right.
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width * 0.86f, size.height * 0.1f)
            drawCircle(Color.White.copy(alpha = 0.07f), radius = size.width * 0.34f, center = center, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.52f, center = center, style = Stroke(1.dp.toPx()))
        }

        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    DriveStatusPill(pillText, pillColor)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        title,
                        style = androidx.compose.material3.MaterialTheme.typography.titleLarge.copy(
                            fontSize = 22.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                        ),
                        color = Color.White,
                    )
                }
                picture()
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

/** A rounded strip under the headline: [icon], a line of [text] and an optional [trailing] label on the right. */
@Composable
fun BackupInfoStrip(icon: ImageVector, text: String, trailing: String? = null, trailingColor: Color = RecallSuccess) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF9DB4FF), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            modifier = Modifier.weight(1f),
            fontSize = 13.sp,
            color = Color(0xFFDFE6FB),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(trailing, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = trailingColor, maxLines = 1)
        }
    }
}

@Composable
private fun DriveStatusPill(text: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

@Composable
private fun DriveAccountStrip(account: String?, onDisconnect: (() -> Unit)? = null, disconnectEnabled: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (account != null) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF6FA3E8), Color(0xFF9DB4FF)))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    account.firstOrNull()?.uppercaseChar()?.toString() ?: "G",
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D1530),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                account,
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                color = Color(0xFFDFE6FB),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            if (onDisconnect != null) {
                Text(
                    "Disconnect",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = RecallError.copy(alpha = if (disconnectEnabled) 1f else 0.45f),
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = disconnectEnabled, role = Role.Button, onClick = onDisconnect)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            } else {
                Text("Connected", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RecallSuccess, maxLines = 1)
            }
        } else {
            Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = Color(0xFF9DB4FF), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                "Connect your Google account",
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFDFE6FB),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = DriveCardMuted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun DriveStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 10.sp, color = DriveCardMuted, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Phone → lock → [endIcon]: your data is locked on the phone, then saved to your own Drive (or to a file). */
@Composable
fun BackupFlowPicture(endIcon: ImageVector, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
            val stroke = Stroke(width = 1.5.dp.toPx(), pathEffect = dash)
            val line = Color(0xFF6F8CFF).copy(alpha = 0.5f)
            val w = size.width
            val h = size.height
            val toLock = Path().apply {
                moveTo(w * 0.34f, h * 0.2f)
                cubicTo(w * 0.60f, h * 0.18f, w * 0.72f, h * 0.28f, w * 0.80f, h * 0.38f)
            }
            val toCloud = Path().apply {
                moveTo(w * 0.80f, h * 0.76f)
                cubicTo(w * 0.72f, h * 0.88f, w * 0.64f, h * 0.90f, w * 0.58f, h * 0.88f)
            }
            drawPath(toLock, line, style = stroke)
            drawPath(toCloud, line, style = stroke)
        }
        DriveFlowTile(Icons.Outlined.PhoneAndroid, Color(0xFF9DB4FF), Color(0xFF1D2A5C), Color(0xFF2E3F86), Modifier.align(Alignment.TopStart))
        DriveFlowTile(Icons.Outlined.Lock, Color(0xFF34D399), Color(0xFF14301F), Color(0xFF1F5A3B), Modifier.align(Alignment.CenterEnd))
        DriveFlowTile(endIcon, Color(0xFF3B82F6), Color(0xFFE4E9F3), Color.Transparent, Modifier.align(Alignment.BottomStart).padding(start = 28.dp))
    }
}

@Composable
private fun DriveFlowTile(icon: ImageVector, tint: Color, bg: Color, edge: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier.size(40.dp).clip(shape).background(bg).border(1.dp, edge, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
    }
}
