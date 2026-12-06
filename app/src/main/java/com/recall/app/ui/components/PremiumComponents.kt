package com.recall.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.DropExpiry
import com.recall.app.R
import com.recall.app.ui.theme.*

fun RecallCategory.icon(): ImageVector = when (this) {
    RecallCategory.Reminders -> Icons.Outlined.NotificationsActive
    RecallCategory.Passwords -> Icons.Outlined.Lock
    RecallCategory.Receipts -> Icons.Outlined.ReceiptLong
    RecallCategory.Warranties -> Icons.Outlined.VerifiedUser
    RecallCategory.Subscriptions -> Icons.Outlined.Autorenew
    RecallCategory.Files -> Icons.Outlined.Description
    RecallCategory.Screenshots -> Icons.Outlined.Image
    RecallCategory.TemporaryClick -> Icons.Outlined.PhotoCamera
}

fun RecallCategory.artworkRes(): Int? = when (this) {
    RecallCategory.Reminders -> R.drawable.ic_recall_reminders
    RecallCategory.Passwords -> R.drawable.ic_recall_passwords
    RecallCategory.Receipts -> R.drawable.ic_recall_receipts
    RecallCategory.Warranties -> R.drawable.ic_recall_warranties
    RecallCategory.Subscriptions -> R.drawable.ic_recall_subscriptions_blue
    RecallCategory.Files -> R.drawable.ic_recall_files
    RecallCategory.Screenshots -> R.drawable.ic_recall_snap_text_blue
    RecallCategory.TemporaryClick -> R.drawable.ic_recall_temporary_click
}

/** Tap opens the card; press-and-hold opens its options (pin, lock, archive). Replaces the old three-dot button. */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.cardPress(shape: Shape, onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier =
    this.clip(shape).combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Card options")

@Composable
fun CategoryTile(
    category: RecallCategory,
    count: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isPinned: Boolean = false,
    isLocked: Boolean = false,
    onPinClick: (() -> Unit)? = null,
    onLockClick: (() -> Unit)? = null,
    onArchiveClick: (() -> Unit)? = null,
    compact: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) = LibraryCardTile(
    label = category.label,
    icon = category.icon(),
    tint = category.tint,
    surface = category.surface,
    border = category.border,
    count = count,
    onClick = onClick,
    modifier = modifier,
    subtitle = subtitle,
    isPinned = isPinned,
    isLocked = isLocked,
    onPinClick = onPinClick,
    onLockClick = onLockClick,
    onArchiveClick = onArchiveClick,
    compact = compact,
    iconPainter = category.artworkRes()?.let { painterResource(it) },
    iconTint = category.tint,
    outlineTint = if (category == RecallCategory.TemporaryClick) category.tint else RecallAccent,
    trailingContent = trailingContent,
    onLongClick = onLongClick,
)

/** Built-in and custom Library cards share bottom-right status; Pin/Unpin lives in the three-dot menu. */
@Composable
fun LibraryCardTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    surface: Color,
    border: Color,
    count: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isPinned: Boolean = false,
    isLocked: Boolean = false,
    onPinClick: (() -> Unit)? = null,
    onLockClick: (() -> Unit)? = null,
    onArchiveClick: (() -> Unit)? = null,
    compact: Boolean = false,
    iconPainter: Painter? = null,
    iconTint: Color = RecallAccent,
    outlineTint: Color = RecallAccent,
    subtitleStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall,
    tintArtwork: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val statusAccent = tint
    val statusInk = readableAccentColor(surface, statusAccent)
    if (compact) {
        LibraryCardCompactTile(label, icon, tint, surface, count, onClick, modifier, isPinned, isLocked, onPinClick, onLockClick, onArchiveClick, iconPainter, statusAccent, iconTint, outlineTint, tintArtwork, trailingContent, onLongClick)
        return
    }
    Surface(modifier=modifier.fillMaxWidth().cardPress(RoundedCornerShape(22.dp), onClick, onLongClick), shape=RoundedCornerShape(22.dp), color=surface) {
        Column(Modifier.height(IntrinsicSize.Min).heightIn(min=174.dp).padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(44.dp),contentAlignment=Alignment.Center){
                    if (iconPainter != null) Image(iconPainter, null, Modifier.size(34.dp).alpha(0.92f), contentScale = ContentScale.Fit,
                        colorFilter = if (tintArtwork) androidx.compose.ui.graphics.ColorFilter.tint(iconTint) else null)
                    else Icon(icon,null,tint=iconTint,modifier=Modifier.size(27.dp).alpha(0.84f))
                }
                Spacer(Modifier.weight(1f))
                if (trailingContent != null) trailingContent()
            }
            Text(label,style=MaterialTheme.typography.titleSmall,color=readableContentColor(surface, RecallTextPrimary),maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(subtitle.orEmpty(),style=subtitleStyle,color=readableContentColor(surface, RecallTextSecondary),maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd) {
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                        if(isLocked) Icon(Icons.Outlined.Lock,"Locked",modifier=Modifier.size(14.dp),tint=statusInk)
                        Text(if(isLocked) "Protected" else count?.let{"$it saved"} ?: "Collection",
                            modifier=Modifier.weight(1f,fill=false),maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style=MaterialTheme.typography.labelSmall,color=statusInk)
                    }
                }
            }
        }
    }
}

/** Small Pinned grid tile: icon, name and status in one slim row so all pinned cards fit above the Library cards. */
@Composable
private fun LibraryCardCompactTile(
    label: String, icon: ImageVector, tint: Color, surface: Color, count: Int?, onClick: () -> Unit, modifier: Modifier,
    isPinned: Boolean, isLocked: Boolean, onPinClick: (() -> Unit)?, onLockClick: (() -> Unit)?, onArchiveClick: (() -> Unit)?,
    iconPainter: Painter?, statusAccent: Color, iconTint: Color, outlineTint: Color, tintArtwork: Boolean,
    trailingContent: (@Composable () -> Unit)?,
    onLongClick: (() -> Unit)?,
) {
    val statusInk = readableAccentColor(surface, statusAccent)
    Surface(modifier = modifier.fillMaxWidth().cardPress(RoundedCornerShape(18.dp), onClick, onLongClick), shape = RoundedCornerShape(18.dp), color = surface) {
        Row(Modifier.heightIn(min = 60.dp).padding(start = 10.dp, end = if (trailingContent != null) 2.dp else 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                if (iconPainter != null) Image(iconPainter, null, Modifier.size(30.dp).alpha(0.92f), contentScale = ContentScale.Fit,
                    colorFilter = if (tintArtwork) androidx.compose.ui.graphics.ColorFilter.tint(iconTint) else null)
                else Icon(icon, null, tint = iconTint, modifier = Modifier.size(25.dp).alpha(0.84f))
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp), color = readableContentColor(surface, RecallTextPrimary),
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isLocked) Icon(Icons.Outlined.Lock, "Locked", modifier = Modifier.size(12.dp), tint = statusInk)
                    Text(if (isLocked) "Protected" else count?.let { "$it saved" } ?: "Collection",
                        style = MaterialTheme.typography.labelSmall, color = statusInk, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            if (trailingContent != null) trailingContent()
        }
    }
}

/** List-view counterpart of [LibraryCardTile]: identical pin, lock and archive menu actions in a compact row. */
@Composable
fun LibraryCardRow(
    label: String,
    icon: ImageVector,
    tint: Color,
    surface: Color,
    border: Color,
    count: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isPinned: Boolean = false,
    isLocked: Boolean = false,
    onPinClick: (() -> Unit)? = null,
    onLockClick: (() -> Unit)? = null,
    onArchiveClick: (() -> Unit)? = null,
    iconPainter: Painter? = null,
    iconTint: Color = RecallAccent,
    outlineTint: Color = RecallAccent,
    subtitleStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall,
    tintArtwork: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val statusAccent = tint
    val statusInk = readableAccentColor(surface, statusAccent)
    val compactRow = subtitle.isNullOrBlank()
    Surface(
        modifier = modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
            .cardPress(RoundedCornerShape(18.dp), onClick, onLongClick),
        shape = RoundedCornerShape(18.dp),
        color = surface,
    ) {
        Row(Modifier.heightIn(min = if (compactRow) 64.dp else 76.dp).padding(
            start = 14.dp,
            end = if (trailingContent != null) 4.dp else 14.dp,
            top = if (compactRow) 6.dp else 8.dp,
            bottom = if (compactRow) 6.dp else 8.dp,
        ),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                if (iconPainter != null) Image(iconPainter, null, Modifier.size(34.dp).alpha(0.92f), contentScale = ContentScale.Fit,
                    colorFilter = if (tintArtwork) androidx.compose.ui.graphics.ColorFilter.tint(iconTint) else null)
                else Icon(icon, null, tint = iconTint, modifier = Modifier.size(27.dp).alpha(0.84f))
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = readableContentColor(surface, RecallTextPrimary),
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = subtitleStyle, color = readableContentColor(surface, RecallTextSecondary),
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isLocked) Icon(Icons.Outlined.Lock, "Locked", modifier = Modifier.size(13.dp), tint = statusInk)
                    Text(if (isLocked) "Protected" else count?.let { "$it saved" } ?: "Collection",
                        style = MaterialTheme.typography.labelSmall, color = statusInk, maxLines = 1)
                }
            }
            if (trailingContent != null) trailingContent()
        }
    }
}

@Composable
fun CategoryIcon(category: RecallCategory) {
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        val artwork = category.artworkRes()
        if (artwork != null) Image(painterResource(artwork), null, Modifier.size(34.dp).alpha(0.84f), contentScale = ContentScale.Fit)
        else Icon(category.icon(), null, tint = category.tint, modifier = Modifier.size(27.dp).alpha(0.84f))
    }
}

@Composable
fun CategoryChips(selected: RecallCategory?, onSelect: (RecallCategory?) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { RecallFilterChip("All", selected == null, { onSelect(null) }) }
        items(RecallCategory.entries) { category ->
            RecallFilterChip(
                label = category.label,
                selected = selected == category,
                onClick = { onSelect(category) }
            )
        }
    }
}

@Composable
fun AskInput(value: String, onValueChange: (String) -> Unit, onSubmit: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp), color = RecallSurface, border = BorderStroke(1.dp, RecallAccent.copy(alpha = .35f))) {
        Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = RecallAccent)
            BasicTextField(value, onValueChange, modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Ask Recall" },
                singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = RecallTextPrimary), cursorBrush = SolidColor(RecallAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { if (value.isNotBlank()) onSubmit() }),
                decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (value.isEmpty()) Text("Ask Recall anything", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium); inner() } })
            FilledIconButton(onClick = onSubmit, enabled = value.isNotBlank(), modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Submit question")
            }
        }
    }
}

@Composable
fun AskSuggestions(onAsk: (String) -> Unit) {
    // Query suggestions, not invented saved content. These work with the existing local text lookup.
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf("Passport", "Subscriptions", "Warranty")) { q -> RecallFilterChip(q, false, { onAsk(q) }) }
    }
}

/** Home Quick Capture entries. Each maps to an existing capture flow; none invents new data behaviour. */
enum class QuickCapture(val label: String, val icon: ImageVector, val defaultTint: Color) {
    Text("Text", Icons.Outlined.Edit, RecallDefaultAccent),
    Photo("Photo", Icons.Outlined.PhotoCamera, RecallArtworkAccent),
    Location("Location", Icons.Outlined.LocationOn, RecallCategory.Receipts.tint),
    File("File", Icons.Outlined.UploadFile, RecallCategory.Files.tint);

    val tint: Color
        @Composable
        get() = if (this == Text) MaterialTheme.colorScheme.primary else defaultTint
}

@Composable
fun QuickCaptureRow(onCapture: (QuickCapture) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickCapture.entries.forEach { item ->
            Surface(onClick = { onCapture(item) }, modifier = Modifier.weight(1f).heightIn(min = 76.dp),
                shape = RoundedCornerShape(20.dp), color = RecallSurface, border = BorderStroke(1.dp, RecallOutline)) {
                Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(36.dp).background(item.tint.copy(alpha = .15f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Icon(item.icon, null, tint = item.tint, modifier = Modifier.size(20.dp))
                    }
                    Text(item.label, style = MaterialTheme.typography.labelSmall, color = RecallTextPrimary, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun ExpiryRing(expiresAt: Long, now: Long, tint: Color, modifier: Modifier = Modifier) {
    val remaining = (expiresAt - now).coerceAtLeast(0L)
    val label = if (remaining == 0L) "Expired" else if (remaining < 5 * DropExpiry.MINUTE_MS) "Expires soon" else if (remaining >= DropExpiry.HOUR_MS) "Expires in ${remaining / DropExpiry.HOUR_MS}h" else "Expires in ${remaining / DropExpiry.MINUTE_MS}m"
    val short = if (remaining <= 0L) "0m" else if (remaining < DropExpiry.HOUR_MS) "${(remaining / DropExpiry.MINUTE_MS).coerceAtLeast(1L)}m" else "${remaining / DropExpiry.HOUR_MS}h"
    Box(
        modifier
            .size(32.dp)
            .aspectRatio(1f)
            .background(RecallSurface.copy(alpha = 0.88f), CircleShape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
            val d = size.minDimension
            val stroke = 2.dp.toPx()
            val arcSize = androidx.compose.ui.geometry.Size(d, d)
            val topLeft = androidx.compose.ui.geometry.Offset((size.width - d) / 2f, (size.height - d) / 2f)
            drawCircle(RecallSurfaceHigh, radius = d / 2f, style = Stroke(stroke))
            drawArc(
                color = tint,
                startAngle = -90f,
                sweepAngle = 360f * (remaining.toFloat() / DropExpiry.LIFETIME_MS).coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Text(short, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = tint, modifier = Modifier.clearAndSetSemantics {})
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF090C12)
@Composable
private fun PremiumComponentsPreview() = RecallTheme {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CategoryTile(RecallCategory.Passwords, null, {})
        AskInput("", {}, {})
        CategoryChips(RecallCategory.Passwords, {})
        QuickCaptureRow({})
        ExpiryRing(DropExpiry.LIFETIME_MS, 0L, RecallCategory.Files.tint)
    }
}
