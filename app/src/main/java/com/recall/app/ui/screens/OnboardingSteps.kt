package com.recall.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallOnAccent
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.RecallWarning
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/*
 * Redesigned onboarding pages, in the same visual language as [FeatureTour]: an animated illustration on a soft stage,
 * a centred title and description, then content that rises in one piece at a time. They only replace the old layout of
 * the "Your data, your choice" and "Pin what matters" steps; the flow and behaviour around them are unchanged.
 */

/** Fades and lifts its content into place after [delayMs]. */
@Composable
private fun Reveal(delayMs: Int, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); progress.animateTo(1f, tween(480, easing = FastOutSlowInEasing)) }
    Box(Modifier.graphicsLayer { alpha = progress.value; translationY = (1f - progress.value) * 14.dp.toPx() }) { content() }
}

/** The illustration is always drawn at 220dp and scaled down to [size], so it keeps its proportions on short screens. */
@Composable
private fun StepArt(tint: Color, size: Dp = 220.dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(220.dp).scale(size / 220.dp), contentAlignment = Alignment.Center) { TourStage(tint, content) }
    }
}

@Composable
private fun StepHeading(title: String, body: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = RecallTextPrimary, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = RecallTextSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun IconTile(icon: ImageVector, tint: Color, size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size((size * 0.5f).dp), tint = tint) }
}

// ---------------------------------------------------------------------------------------------------------------
// Your data, your choice
// ---------------------------------------------------------------------------------------------------------------

@Composable
fun PrivacyStep(
    acknowledged: Boolean,
    availableHeight: Dp = Dp.Unspecified,
    appLockEnabled: Boolean = false,
    appLockMessage: String? = null,
    onAppLockChange: ((Boolean) -> Unit)? = null,
    onAcknowledgedChange: (Boolean) -> Unit,
) {
    // Fits the screen without scrolling: the illustration takes whatever height the text and tick box leave over.
    val compact = availableHeight != Dp.Unspecified
    val artSize = if (compact) maxOf(minOf(availableHeight - (if (onAppLockChange != null) 650.dp else 520.dp), 200.dp), 72.dp) else 220.dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 20.dp)) {
        StepArt(RecallCategory.Files.tint, artSize) { DataArt(RecallCategory.Files.tint) }
        StepHeading("Your data, your choice", "Everything stays on this phone. Anything beyond that is up to you.")
        Reveal(150) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(RecallSurface).border(1.dp, RecallOutline, RoundedCornerShape(20.dp)).padding(if (compact) 14.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
            ) {
                InfoRow(Icons.Outlined.PhoneAndroid, RecallCategory.Files.tint, "Stored on this phone", "Recall keeps your data on your device.")
                InfoRow(Icons.Outlined.CloudQueue, RecallCategory.Receipts.tint, "Backup is your choice", "If you choose Google Drive Backup, an encrypted copy can be kept in your Google Drive app data.")
                InfoRow(Icons.Outlined.CheckCircle, RecallCategory.Receipts.tint, "No account needed", "Recall does not require Google Drive to work.")
            }
        }
        if (onAppLockChange != null) Reveal(250) { AppLockCard(appLockEnabled, appLockMessage, onAppLockChange) }
        Reveal(300) { AcknowledgeCard(acknowledged, onAcknowledgedChange) }
    }
}

/** Optional App Lock choice. The same switch lives in Settings, so skipping it here costs nothing. */
@Composable
private fun AppLockCard(enabled: Boolean, message: String?, onChange: (Boolean) -> Unit) {
    val border by animateColorAsState(if (enabled) RecallAccent else RecallOutline, tween(220), label = "lockBorder")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(RecallSurface).border(1.dp, border, RoundedCornerShape(20.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Outlined.Lock, RecallCategory.Passwords.tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("App Lock", style = MaterialTheme.typography.titleMedium, color = RecallTextPrimary)
                Text(
                    if (enabled) "Recall asks for your fingerprint or screen lock when it opens." else "Ask for your fingerprint or screen lock to open Recall.",
                    style = MaterialTheme.typography.bodyMedium, color = RecallTextSecondary,
                )
            }
            com.recall.app.ui.components.RecallSwitch(enabled) { onChange(it) }
        }
        Text("Optional. You can turn it on or off anytime in Settings.", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
        if (message != null) Text(message, style = MaterialTheme.typography.bodySmall, color = RecallWarning)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, tint: Color, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        IconTile(icon, tint)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RecallTextPrimary)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = RecallTextSecondary)
        }
    }
}

/** The tick box that unlocks Continue. The whole card is tappable, and the border lights up once it is ticked. */
@Composable
private fun AcknowledgeCard(checked: Boolean, onChange: (Boolean) -> Unit) {
    val border by animateColorAsState(if (checked) RecallAccent else RecallOutline, tween(220), label = "ackBorder")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RecallSurface).border(1.dp, border, RoundedCornerShape(16.dp))
            .clickable { onChange(!checked) }.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = onChange)
        Text("I understand", style = MaterialTheme.typography.bodyLarge, color = RecallTextPrimary)
    }
}

/** A phone at the centre, locked and turning slowly inside a dashed ring, with the optional cloud faintly pulsing beside it. */
@Composable
private fun DataArt(tint: Color) {
    val reduce = rememberReduceMotion()
    val t = rememberPhase(true, reduce, 6000)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 8.dp.toPx()), phase = -t * 14.dp.toPx() * 8)
            drawCircle(tint.copy(alpha = 0.5f), radius = 72.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx(), pathEffect = dash))
        }
        Box(
            Modifier.size(84.dp).clip(RoundedCornerShape(26.dp)).background(RecallSurfaceHigh).border(1.dp, RecallOutline, RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.PhoneAndroid, null, Modifier.size(38.dp), tint = tint) }
        Box(Modifier.offset(x = 36.dp, y = 36.dp).scale(1f + 0.06f * wave(t))) { TourChip(Icons.Outlined.Lock, tint, size = 34) }
        // The cloud is optional, so it stays dim and only breathes.
        Box(Modifier.offset(x = 70.dp, y = (-58).dp).graphicsLayer { alpha = 0.35f + 0.35f * wave(t, 0.5f) }) {
            TourChip(Icons.Outlined.CloudQueue, RecallTextSecondary, size = 38)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Pin what matters
// ---------------------------------------------------------------------------------------------------------------

private class PinExample(val icon: ImageVector, val category: RecallCategory)

private val PIN_EXAMPLES = listOf(
    PinExample(Icons.Outlined.Lock, RecallCategory.Passwords),
    PinExample(Icons.Outlined.Description, RecallCategory.Receipts),
    PinExample(Icons.Outlined.Inventory2, RecallCategory.Files),
)

@Composable
fun PinStep() {
    val reduce = rememberReduceMotion()
    val t = rememberPhase(true, reduce, 6000)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        StepArt(RecallCategory.Receipts.tint) { PinArt(t) }
        StepHeading(
            "Pin what matters",
            "Keep your favourite Library cards one tap from Home. Pin up to 4, and Temporary Click has its own shortcut.",
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PIN_EXAMPLES.forEachIndexed { index, example ->
                Reveal(150 + index * 110) { PinRow(example, pinned = pinProgress(t, index)) }
            }
        }
        Reveal(520) {
            Text("Choose your pins from Library whenever you're ready.", style = MaterialTheme.typography.bodyMedium, color = RecallTextSecondary, textAlign = TextAlign.Center)
        }
    }
}

/** 0 until it is this item's turn, then eases to 1 and holds, then everything lets go together before the loop repeats. */
private fun pinProgress(t: Float, index: Int): Float {
    val start = 0.08f + 0.16f * index
    val landed = FastOutSlowInEasing.transform(segment(t, start, start + 0.12f))
    return landed * (1f - segment(t, 0.93f, 1f))
}

@Composable
private fun PinRow(example: PinExample, pinned: Float) {
    val tint = example.category.tint
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RecallSurface)
            .border(1.dp, lerp(RecallOutline, tint.copy(alpha = 0.6f), pinned), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(example.icon, tint)
        Spacer(Modifier.width(14.dp))
        Text(example.category.label, style = MaterialTheme.typography.titleMedium, color = RecallTextPrimary, modifier = Modifier.weight(1f))
        Icon(
            Icons.Outlined.PushPin, null,
            Modifier.size(22.dp).scale(1f + 0.25f * sin(pinned * PI.toFloat())),
            tint = lerp(RecallTextSecondary, tint, pinned),
        )
    }
}

/** A tiny Home screen: four pinned Library cards and Temporary Click's own shortcut. Pins land on the cards one by one. */
@Composable
internal fun PinArt(t: Float) {
    val tiles = listOf(
        PinExample(Icons.Outlined.Lock, RecallCategory.Passwords),
        PinExample(Icons.Outlined.Description, RecallCategory.Receipts),
        PinExample(Icons.Outlined.Inventory2, RecallCategory.Files),
        PinExample(Icons.Outlined.VerifiedUser, RecallCategory.Warranties),
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { col, tile ->
                    val p = pinProgress(t, row * 2 + col)
                    val tint = tile.category.tint
                    Box(
                        Modifier.size(width = 56.dp, height = 44.dp).scale(1f + 0.08f * sin(p * PI.toFloat()))
                            .clip(RoundedCornerShape(12.dp)).background(RecallSurfaceHigh)
                            .border(1.dp, lerp(RecallOutline, tint.copy(alpha = 0.7f), p), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(tile.icon, null, Modifier.size(22.dp), tint = lerp(RecallTextSecondary, tint, p))
                        Icon(
                            Icons.Outlined.PushPin, null,
                            Modifier.align(Alignment.TopEnd).padding(3.dp).size(12.dp).graphicsLayer { alpha = p; scaleX = p; scaleY = p },
                            tint = tint,
                        )
                    }
                }
            }
        }
        val temp = RecallCategory.TemporaryClick.tint
        Row(
            Modifier.size(width = 120.dp, height = 36.dp).clip(RoundedCornerShape(12.dp)).background(RecallSurfaceHigh).border(1.dp, RecallOutline, RoundedCornerShape(12.dp)),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Schedule, null, Modifier.size(16.dp), tint = temp)
            Spacer(Modifier.width(6.dp))
            Text("Temporary Click", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Two ways to back up
// ---------------------------------------------------------------------------------------------------------------

@Composable
fun BackupOptionsStep(availableHeight: Dp = Dp.Unspecified) {
    val reduce = rememberReduceMotion()
    val t = rememberPhase(true, reduce, 8000)
    val compact = availableHeight != Dp.Unspecified
    val artSize = if (compact) maxOf(minOf(availableHeight - 500.dp, 200.dp), 72.dp) else 220.dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 20.dp)) {
        StepArt(RecallCategory.Receipts.tint, artSize) { BackupArt(t) }
        StepHeading("Two ways to back up", "Use either one, or both. You can set them up later in Settings.")
        Reveal(150) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(RecallSurface).border(1.dp, RecallOutline, RoundedCornerShape(20.dp)).padding(if (compact) 14.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
            ) {
                InfoRow(
                    Icons.Outlined.CloudQueue, RecallCategory.Receipts.tint, "Encrypted Cloud Backup",
                    "Recall saves an encrypted backup to your own Google Drive. Turn on automatic backups and restore on any phone with the same Google account.",
                )
                InfoRow(
                    Icons.Outlined.SaveAlt, RecallCategory.Files.tint, "Legacy Backup",
                    "Export everything to one file locked with your own password. Keep it on your phone, an SD card or any folder.",
                )
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RecallWarning.copy(alpha = 0.14f)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(20.dp), tint = RecallWarning)
                    Text("If you forget the password, we can't recover it for you.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = RecallWarning)
                }
            }
        }
    }
}

/** Your data is locked on the phone, travels, and lands in Google Drive, then the same again for a single password-locked file. */
@Composable
private fun BackupArt(t: Float) {
    val first = t < 0.5f
    val q = if (first) t * 2f else (t - 0.5f) * 2f
    val travel = FastOutSlowInEasing.transform(segment(q, 0.12f, 0.8f))
    val locked = q > 0.3f
    val arrived = q > 0.82f
    val caption = when {
        !locked -> "Your data"
        first && !arrived -> "Encrypted before it leaves your phone"
        first -> "Saved to your Google Drive"
        !arrived -> "Locked with your password"
        else -> "Saved as one file"
    }
    val span = 62.dp
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TourChip(Icons.Outlined.PhoneAndroid, RecallTextPrimary, Modifier.offset(x = -span, y = (-14).dp), size = 44)
        TourChip(
            if (first) Icons.Outlined.CloudQueue else Icons.Outlined.SaveAlt,
            if (arrived) RecallSuccess else RecallTextSecondary,
            Modifier.offset(x = span, y = (-14).dp).scale(if (arrived) 1.12f else 1f), size = 44,
        )
        Box(
            Modifier.offset(x = -span + (span * 2) * travel, y = (-14).dp).size(26.dp).alpha(if (arrived) 0f else 1f)
                .clip(CircleShape).background(if (locked) RecallAccent else RecallSurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (locked) Icons.Outlined.Lock else Icons.Outlined.Description, null, Modifier.size(14.dp), tint = if (locked) RecallOnAccent else RecallTextPrimary)
        }
        Text(caption, style = MaterialTheme.typography.labelMedium, color = RecallTextSecondary, textAlign = TextAlign.Center, modifier = Modifier.offset(y = 38.dp).width(150.dp))
    }
}
