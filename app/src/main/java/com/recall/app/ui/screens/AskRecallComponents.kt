package com.recall.app.ui.screens

import com.recall.app.ui.navigation.excludeFromPageSwipe

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.recall.app.ask.AttachmentDestination
import com.recall.app.ask.EchoQuickChip
import com.recall.app.data.customCardKey
import com.recall.app.data.local.CustomLibraryCardEntity
import com.recall.app.ui.components.VoiceInputButton
import com.recall.app.ui.components.recallPrimaryButtonColors
import com.recall.app.ui.components.recallTonalButtonColors
import com.recall.app.ui.theme.*
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.recall.app.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Echo uses the bundled Manrope variable font (closest to the Plus Jakarta Sans look in the design). */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun echoFont(weight: Int) = androidx.compose.ui.text.font.Font(
    R.font.manrope, FontWeight(weight),
    variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(weight)),
)
internal val EchoFontFamily = FontFamily(echoFont(400), echoFont(500), echoFont(600), echoFont(700), echoFont(800))

internal fun androidx.compose.material3.Typography.withEchoFont(): androidx.compose.material3.Typography {
    fun TextStyle.e() = copy(fontFamily = EchoFontFamily)
    return copy(
        displayLarge = displayLarge.e(), displayMedium = displayMedium.e(), displaySmall = displaySmall.e(),
        headlineLarge = headlineLarge.e(), headlineMedium = headlineMedium.e(), headlineSmall = headlineSmall.e(),
        titleLarge = titleLarge.e(), titleMedium = titleMedium.e(), titleSmall = titleSmall.e(),
        bodyLarge = bodyLarge.e(), bodyMedium = bodyMedium.e(), bodySmall = bodySmall.e(),
        labelLarge = labelLarge.e(), labelMedium = labelMedium.e(), labelSmall = labelSmall.e(),
    )
}

/** Soft background + icon color for each Library card (from the Echo redesign). */
internal fun echoCardTint(name: String): Pair<Color, Color> = when (name) {
    "Sticky Notes", "Sticky Note", "Notes" -> Color(0xFF1D2745) to Color(0xFF8FB0FF)
    "Reminders", "Reminder" -> Color(0xFF332211) to Color(0xFFFFB84D)
    "Where I Put It" -> Color(0xFF3A1A26) to Color(0xFFFF8FB1)
    "Screen Snap", "Quick Snap", "Snap Text" -> Color(0xFF2A2040) to Color(0xFFC7A6FF)
    "Subscriptions" -> Color(0xFF3A2415) to Color(0xFFFFA45C)
    "Warranties" -> Color(0xFF12302E) to Color(0xFF5EE0D0)
    "Receipts", "Notes" -> Color(0xFF1D2745) to Color(0xFF8FB0FF)
    "Temporary Click" -> Color(0xFF12303A) to Color(0xFF7FD6FF)
    else -> Color(0xFF232732) to Color(0xFFC4C8D4)
}

private data class EchoMention(val name: String, val id: Long?, val count: String, val locked: Boolean)

private fun echoMentionEntries(content: AskContent?, locks: Set<String>, cards: List<CustomLibraryCardEntity>): List<EchoMention> {
    if (content == null) {
        return listOf("Sticky Notes", "Reminders", "Where I Put It", "Screen Snap", "Subscriptions", "Warranties", "Receipts", "Temporary Click", "Files")
            .map { EchoMention(it, null, "", false) } + cards.map { EchoMention(it.name, it.id, "", false) }
    }
    fun items(n: Int) = "$n ${if (n == 1) "item" else "items"}"
    fun count(category: String) = items(content.documents.count { it.category == category })
    val yourCards = content.cards.firstOrNull { it.name.equals("Your Cards", ignoreCase = true) }
    val list = mutableListOf<EchoMention>()
    list += EchoMention("Sticky Notes", null, count("Notes"), "category-Notes" in locks)
    list += EchoMention("Reminders", null, count("Reminders"), false)
    list += EchoMention("Where I Put It", null, count("Things"), "category-Things" in locks)
    list += EchoMention("Screen Snap", null, count("Screenshots"), "category-Screenshots" in locks)
    list += EchoMention("Your Cards", yourCards?.id, items(yourCards?.let { c -> content.documents.count { it.cardId == c.id } } ?: 0), yourCards?.let { customCardKey(it.id) in locks } == true)
    list += EchoMention("Subscriptions", null, count("Subscriptions"), "category-Subscriptions" in locks)
    list += EchoMention("Warranties", null, count("Warranties"), "category-Warranties" in locks)
    list += EchoMention("Receipts", null, count("Receipts"), "category-Receipts" in locks)
    list += EchoMention("Temporary Click", null, "", false)
    list += EchoMention("Files", null, count("Files"), "category-Files" in locks)
    content.cards.filter { it.id != yourCards?.id }.forEach { card ->
        list += EchoMention(card.name, card.id, items(content.documents.count { it.cardId == card.id }), customCardKey(card.id) in locks)
    }
    list += EchoMention("Passwords", null, "", true)
    return list.map { if (it.locked && it.count.isNotEmpty()) it.copy(count = "Locked") else it }
}

@Composable
private fun EchoMentionRow(e: EchoMention, onPick: (EchoMention) -> Unit) {
    val (bg, fg) = if (e.locked) AskRecallPalette.surfaceHigh to AskRecallPalette.muted else echoCardTint(e.name)
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !e.locked) { onPick(e) }.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(34.dp).background(bg, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            Icon(cardCategoryIcon(e.name), null, tint = fg, modifier = Modifier.size(19.dp))
        }
        Text(e.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
            color = if (e.locked) AskRecallPalette.muted else AskRecallPalette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (e.locked) {
            Text("Locked", style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = AskRecallPalette.muted)
            Icon(Icons.Outlined.Lock, null, tint = AskRecallPalette.muted, modifier = Modifier.size(16.dp))
        } else if (e.count.isNotBlank()) {
            Text(e.count, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = AskRecallPalette.muted)
        }
    }
}

/** The list that opens above the input bar when the person types "@". */
@Composable
private fun EchoMentionPopup(query: String, entries: List<EchoMention>, onPick: (EchoMention) -> Unit) {
    val open = entries.filter { !it.locked && it.name.contains(query, ignoreCase = true) }
    val locked = entries.filter { it.locked && it.name.contains(query, ignoreCase = true) }
    if (open.isEmpty() && locked.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(26.dp), color = AskRecallPalette.surface,
        border = BorderStroke(1.dp, Color(0xFF2A2E3A)), shadowElevation = 12.dp, modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(top = 10.dp, bottom = 8.dp)
        ) {
            Column(Modifier.padding(horizontal = 10.dp).padding(top = 4.dp, bottom = 8.dp)) {
                Text("Search in a card", style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold), color = AskRecallPalette.text)
                Text("Tap a card to tag it. Echo will only look, and add info, inside that card.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = AskRecallPalette.muted, modifier = Modifier.padding(top = 2.dp))
            }
            open.forEach { EchoMentionRow(it, onPick) }
            if (locked.isNotEmpty()) {
                Text("LOCKED · UNLOCK IN LIBRARY",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp),
                    color = AskRecallPalette.muted, modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 4.dp))
                locked.forEach { EchoMentionRow(it, onPick) }
            }
        }
    }
}

internal object AskRecallPalette {
    val canvas: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.background

    val surfaceLow: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerLow

    val surface: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainer

    val surfaceHigh: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerHigh

    val surfaceHighest: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerHighest

    val text: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onSurface

    val muted: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onSurfaceVariant

    val outline: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.outlineVariant

    val primary: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.primary

    val onPrimary: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onPrimary

    val userBubble: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.primaryContainer

    val userBubbleText: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onPrimaryContainer

    val assistantBubble: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerLow

    val assistantBorder: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
}

private data class AskHomeAction(val title: String, val detail: String, val icon: ImageVector, val draft: String)

internal fun askDay(date: LocalDate?): String = when(date) {
    null -> "Date needed"
    LocalDate.now() -> "Today"
    LocalDate.now().plusDays(1) -> "Tomorrow"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy"))
}

internal fun attachmentIcon(mime: String?, name: String): ImageVector = when {
    mime?.startsWith("image/") == true -> Icons.Outlined.Image
    mime == "application/pdf" || name.endsWith(".pdf", true) -> Icons.Outlined.PictureAsPdf
    mime?.startsWith("audio/") == true -> Icons.Outlined.AudioFile
    mime?.startsWith("video/") == true -> Icons.Outlined.VideoFile
    else -> Icons.Outlined.Description
}

@Composable
internal fun EchoSparkleIcon(
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Icon(
        painter = painterResource(R.drawable.ic_echo_sparkle),
        contentDescription = null,
        tint = tint,
        modifier = modifier,
    )
}

internal fun cardCategoryIcon(category: String): ImageVector = when (category) {
    "All of Library" -> Icons.Outlined.GridView
    "Sticky Notes", "Sticky Note", "Notes" -> Icons.Outlined.Description
    "Reminders", "Reminder" -> Icons.Outlined.Notifications
    "Where I Put It", "Things" -> Icons.Outlined.LocationOn
    "Screen Snap", "Quick Snap", "Snap Text", "Screenshots" -> Icons.Outlined.CropFree
    "Your Cards" -> Icons.Outlined.CreditCard
    "Subscriptions" -> Icons.Outlined.Autorenew
    "Warranties" -> Icons.Outlined.VerifiedUser
    "Receipts" -> Icons.Outlined.ReceiptLong
    "Temporary Click" -> Icons.Outlined.PhotoCamera
    "Passwords" -> Icons.Outlined.Key
    "Files" -> Icons.Outlined.Folder
    else -> Icons.Outlined.Folder
}

@Composable
internal fun EchoResultCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeText: String? = null,
    isBadgeAccent: Boolean = false,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        color = cs.surfaceContainerLow,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(40.dp).background(cs.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(19.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    color = if (isBadgeAccent) cs.primary else cs.secondaryContainer,
                    shape = CircleShape,
                ) {
                    Text(
                        badgeText,
                        color = if (isBadgeAccent) cs.onPrimary else cs.onSecondaryContainer,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun EchoSearchFooter(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.Outlined.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun EchoActionPill(
    label: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = cs.surfaceContainerHigh,
        modifier = modifier.height(44.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            if (icon != null) {
                Icon(icon, null, tint = cs.primary, modifier = Modifier.size(17.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun AskAttachmentTile(attachment: AskAttachment, onPreview: () -> Unit, onRemove: (() -> Unit)? = null, enabled: Boolean = true) {
    val context = LocalContext.current
    val type = when {
        attachment.mime?.startsWith("image/") == true -> "Image"
        attachment.mime == "application/pdf" -> "PDF"
        else -> attachment.name.substringAfterLast('.', "").uppercase().takeIf { it.length in 1..8 } ?: "File"
    }
    val metadata = listOfNotNull(type, attachment.sizeBytes?.let { Formatter.formatShortFileSize(context, it) },
        "Preparing…".takeIf { attachment.stagedPath == null }).joinToString(" · ")
    Surface(onClick = onPreview, enabled = attachment.stagedPath != null, shape = RoundedCornerShape(14.dp), color = AskRecallPalette.surface,
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (attachment.mime?.startsWith("image/") == true) AsyncImage(
                    model = ImageRequest.Builder(context).data(attachment.uri).memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build(),
                    contentDescription = "Attached image", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp)))
                else Icon(attachmentIcon(attachment.mime, attachment.name), null, tint = RecallTextSecondary, modifier = Modifier.size(28.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(attachment.name, style = MaterialTheme.typography.labelLarge, color = RecallTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(metadata, style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onRemove != null) IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Close, "Remove attachment", tint = RecallTextSecondary, modifier = Modifier.size(19.dp))
            } else Icon(Icons.Outlined.OpenInFull, "Preview attachment", tint = RecallTextSecondary, modifier = Modifier.padding(end = 10.dp).size(16.dp))
        }
    }
}

@Composable
internal fun AskStagedImagePreview(attachment: AskAttachment, onPreview: () -> Unit, onRemove: () -> Unit, enabled: Boolean) {
    val context = LocalContext.current
    var failed by remember(attachment.id) { mutableStateOf(false) }
    Surface(color = AskRecallPalette.surfaceLow, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, AskRecallPalette.outline),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Image, null, tint = AskRecallPalette.primary, modifier = Modifier.size(18.dp))
                Text(attachment.name, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = AskRecallPalette.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                attachment.sizeBytes?.let { Text(Formatter.formatShortFileSize(context, it), style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.muted) }
                IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Outlined.Close, "Remove image", tint = AskRecallPalette.muted, modifier = Modifier.size(18.dp))
                }
            }
            Surface(onClick = onPreview, enabled = attachment.stagedPath != null && !failed,
                color = AskRecallPalette.canvas, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (failed) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 110.dp), contentAlignment = Alignment.Center) {
                        Text("Image preview unavailable", color = AskRecallPalette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(attachment.uri).memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build(),
                        contentDescription = "Attached image: ${attachment.name}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 220.dp).clip(RoundedCornerShape(10.dp)),
                        onError = { failed = true },
                    )
                }
            }
        }
    }
}

@Composable
internal fun AskPrimary(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(onClick, enabled = enabled, shape = CircleShape, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        modifier = Modifier.heightIn(min = 48.dp), colors = ButtonDefaults.buttonColors(
            containerColor = AskRecallPalette.primary, contentColor = AskRecallPalette.onPrimary,
            disabledContainerColor = AskRecallPalette.surfaceHighest, disabledContentColor = AskRecallPalette.muted,
        )) { Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
}

@Composable
internal fun AskSecondary(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalButton(onClick, enabled = enabled, shape = CircleShape, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = Modifier.heightIn(min = 48.dp), colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            disabledContainerColor = AskRecallPalette.surfaceHigh, disabledContentColor = AskRecallPalette.muted,
        )) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
    }
}

/**
 * Quick-tap chips for clarifying questions, follow-up suggestions, and graceful fallback options.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EchoQuickChipRow(chips: List<EchoQuickChip>, enabled: Boolean = true, onChipClick: (EchoQuickChip) -> Unit) {
    if (chips.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { chip ->
            Surface(
                onClick = { onChipClick(chip) },
                enabled = enabled,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        chip.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Compact search result card in Echo chat showing item name, type badge, date, and optional "Remind me on <date>" action.
 */
@Composable
internal fun AskSearchResultCard(
    typeLabel: String,
    title: String,
    dateText: String,
    detail: String = "",
    matchReason: String? = null,
    remindOnDateLabel: String? = null,
    onRemindOnDate: (() -> Unit)? = null,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = AskRecallPalette.surfaceLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, AskRecallPalette.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(color = AskRecallPalette.surfaceHighest, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        typeLabel.uppercase(),
                        Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        color = AskRecallPalette.primary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (dateText.isNotBlank()) {
                    Text(
                        dateText,
                        color = AskRecallPalette.muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            Text(
                title,
                color = AskRecallPalette.text,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    color = AskRecallPalette.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            matchReason?.let {
                Text(it, color = RecallAccent, style = MaterialTheme.typography.labelSmall)
            }
            actions()
            if (remindOnDateLabel != null && onRemindOnDate != null) {
                Surface(
                    onClick = onRemindOnDate,
                    color = AskRecallPalette.surface,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, AskRecallPalette.outline),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.Alarm, null, tint = AskRecallPalette.primary, modifier = Modifier.size(14.dp))
                        Text(remindOnDateLabel, style = MaterialTheme.typography.labelMedium, color = AskRecallPalette.text)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AskActionCard(label: String, title: String, detail: String = "", actions: @Composable ColumnScope.() -> Unit) {
    Surface(color = AskRecallPalette.surface, shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (label.isNotBlank()) Text(label.uppercase(), color = AskRecallPalette.primary, style = MaterialTheme.typography.labelSmall)
            Text(title, color = AskRecallPalette.text, style = MaterialTheme.typography.titleMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, color = AskRecallPalette.muted, style = MaterialTheme.typography.bodyMedium)
            actions()
        }
    }
}

@Composable
internal fun AskReminderPreviewCard(
    title: String,
    date: String,
    time: String,
    problem: String?,
    onEditDate: (() -> Unit)? = null,
    onEditTime: (() -> Unit)? = null,
    onEditTitle: (() -> Unit)? = null,
    repeat: com.recall.app.reminders.ReminderRepeat? = null,
    onRepeat: ((com.recall.app.reminders.ReminderRepeat?) -> Unit)? = null,
    highPriority: Boolean = false,
    onHighPriority: ((Boolean) -> Unit)? = null,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Surface(color = AskRecallPalette.surfaceHigh, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AskRecallPalette.outline),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(38.dp).background(AskRecallPalette.surfaceHighest, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Alarm, null, tint = AskRecallPalette.primary, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Reminder Preview", style = MaterialTheme.typography.labelLarge, color = AskRecallPalette.primary)
                    Text("Draft · on this device", style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.muted)
                }
                Surface(color = AskRecallPalette.surface, shape = RoundedCornerShape(50)) {
                    Text("DRAFT", Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.muted)
                }
            }
            HorizontalDivider(color = AskRecallPalette.outline)
            val titleContent: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.width(4.dp).height(38.dp).background(AskRecallPalette.primary, RoundedCornerShape(2.dp)))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("TITLE", style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.muted)
                        Text(title, style = MaterialTheme.typography.titleMedium, color = AskRecallPalette.text)
                    }
                    // Tap the title to rename it right here.
                    if (onEditTitle != null) Icon(Icons.Outlined.Edit, "Edit title", tint = AskRecallPalette.muted, modifier = Modifier.size(16.dp))
                }
            }
            if (onEditTitle != null) Surface(onClick = onEditTitle, color = AskRecallPalette.surface, shape = RoundedCornerShape(13.dp), content = titleContent)
            else Surface(color = AskRecallPalette.surface, shape = RoundedCornerShape(13.dp), content = titleContent)
            AskReminderDetailRow(Icons.Outlined.CalendarToday, "Date", date, onEditDate)
            AskReminderDetailRow(Icons.Outlined.Schedule, "Time", time, onEditTime)
            Surface(shape = RoundedCornerShape(12.dp), color = AskRecallPalette.surface.copy(alpha = .72f), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(30.dp).background(AskRecallPalette.surfaceHighest, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Repeat, null, tint = AskRecallPalette.primary, modifier = Modifier.size(16.dp))
                        }
                        Text("Repeat", style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.muted)
                    }
                    ReminderRepeatChips(repeat, { onRepeat?.invoke(it) }, enabled = onRepeat != null)
                }
            }
            if (onHighPriority != null) {
                val context = LocalContext.current
                Surface(shape = RoundedCornerShape(12.dp), color = AskRecallPalette.surface.copy(alpha = .72f), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(30.dp).background(AskRecallPalette.surfaceHighest, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.NotificationsActive, null, tint = if (highPriority) AskRecallPalette.primary else AskRecallPalette.muted, modifier = Modifier.size(16.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Priority notification", style = MaterialTheme.typography.bodyMedium, color = AskRecallPalette.text)
                            Text("Full-screen alarm with sound, even on the lock screen", style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.muted)
                        }
                        com.recall.app.ui.components.RecallSwitch(checked = highPriority, onCheckedChange = { on ->
                            onHighPriority(on)
                            if (on) ensureFullScreenAlarmAccess(context)
                        })
                    }
                }
            }
            problem?.let { Text(it, color = RecallWarning, style = MaterialTheme.typography.bodySmall) }
            actions()
        }
    }
}

@Composable
internal fun AskActiveReminderCard(title: String, date: String, time: String) {
    Surface(color = AskRecallPalette.surfaceLow, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AskRecallPalette.outline),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("ACTIVE REMINDER", style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, color = AskRecallPalette.text)
            Text(listOf(date, time).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = AskRecallPalette.muted)
        }
    }
}

@Composable
internal fun AskExtractedTextCard(text: String, onCopy: () -> Unit) {
    Surface(color = AskRecallPalette.surfaceLow, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AskRecallPalette.outline),
        modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth().background(AskRecallPalette.surface).padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.DocumentScanner, null, tint = AskRecallPalette.primary, modifier = Modifier.size(18.dp))
                Text("Extracted Text", style = MaterialTheme.typography.labelLarge, color = AskRecallPalette.text, modifier = Modifier.weight(1f))
                AskSecondary("Copy Text", onCopy)
            }
            SelectionContainer {
                Text(text, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    color = AskRecallPalette.text)
            }
        }
    }
}

@Composable
private fun AskReminderDetailRow(icon: ImageVector, label: String, value: String, onClick: (() -> Unit)? = null) {
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(30.dp).background(AskRecallPalette.surfaceHighest, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = AskRecallPalette.primary, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.muted)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = AskRecallPalette.text)
            }
            if (onClick != null) Icon(Icons.Outlined.Edit, "Change ${label.lowercase()}", tint = AskRecallPalette.muted, modifier = Modifier.size(16.dp))
        }
    }
    val shape = RoundedCornerShape(12.dp)
    // Tap the row to change it right here, without leaving Echo.
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = AskRecallPalette.surface.copy(alpha = .72f), modifier = Modifier.fillMaxWidth(), content = content)
    else Surface(shape = shape, color = AskRecallPalette.surface.copy(alpha = .72f), modifier = Modifier.fillMaxWidth(), content = content)
}

@Composable
internal fun AskComposer(
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    canSend: Boolean,
    attachment: AskAttachment?,
    onPreview: () -> Unit,
    onRemove: () -> Unit,
    onAttach: () -> Unit,
    onSend: () -> Unit,
    onVoice: (String) -> Unit,
    onVoiceStart: () -> Unit = {},
    taggedCard: String? = null,
    onClearTag: (() -> Unit)? = null,
    cards: List<CustomLibraryCardEntity> = emptyList(),
    onTagCard: ((String, Long?) -> Unit)? = null,
    pickerContent: AskContent? = null,
    pickerLocks: Set<String> = emptySet(),
    voiceController: com.recall.app.ui.components.VoiceInputController? = null,
    onVoiceDismiss: (() -> Unit)? = null,
    onComingUp: (() -> Unit)? = null,
    onScanDocs: (() -> Unit)? = null,
    onExtractText: (() -> Unit)? = null,
    onTempClick: (() -> Unit)? = null,
    onTempRecording: (() -> Unit)? = null,
    mode: EchoComposerMode = EchoComposerMode.Ask,
    onModeChange: ((EchoComposerMode) -> Unit)? = null,
    hint: String? = null,
    showModes: Boolean = false,
) {
    val addMode = false
    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
    if (field.text != value) field = androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
    var lastTyped by remember { mutableStateOf(value) }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(value) { if (value.isNotEmpty() && value != lastTyped && enabled) runCatching { focusRequester.requestFocus() } }

    val allCardOptions = remember(cards) {
        listOf(
            "Sticky Notes" to null,
            "Smart Notes" to null,
            "Reminders" to null,
            "Where I Put It" to null,
            "Screen Snap" to null,
            "Your Cards" to null,
            "Subscriptions" to null,
            "Warranties" to null,
            "Receipts" to null,
            "Temporary Click" to null,
            "Files" to null
        ) + cards.map { it.name to it.id }
    }

    val atSuggestionQuery = remember(field.text, field.selection) {
        val cursor = field.selection.end
        if (cursor in 0..field.text.length) {
            val textBeforeCursor = field.text.substring(0, cursor)
            val atIdx = textBeforeCursor.lastIndexOf('@')
            if (atIdx >= 0 && (atIdx == 0 || textBeforeCursor[atIdx - 1].isWhitespace())) {
                val query = textBeforeCursor.substring(atIdx + 1)
                if (!query.contains(' ') && !query.contains('\n')) query else null
            } else null
        } else null
    }

    val suggestedCards = remember(atSuggestionQuery, allCardOptions) {
        if (atSuggestionQuery != null) {
            allCardOptions.filter { (name, _) ->
                name.contains(atSuggestionQuery, ignoreCase = true)
            }.take(6)
        } else emptyList()
    }

    val mentionEntries = remember(pickerContent, pickerLocks, cards) { echoMentionEntries(pickerContent, pickerLocks, cards) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .excludeFromPageSwipe()
            .imePadding()
            .padding(horizontal = 12.dp)
            .padding(top = 2.dp, bottom = 8.dp),
    ) {
        // The card list rises out of the input bar when "@" is typed and sinks back into it when it goes away.
        // The last query is remembered so the list keeps its content while it animates out.
        val lastAtQuery = remember { arrayOf("") }
        SideEffect { atSuggestionQuery?.let { lastAtQuery[0] = it } }
        AnimatedVisibility(
            visible = atSuggestionQuery != null && onTagCard != null,
            enter = fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) +
                expandVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium), expandFrom = Alignment.Bottom) +
                slideInVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it / 5 },
            exit = fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) +
                shrinkVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium), shrinkTowards = Alignment.Bottom) +
                slideOutVertically(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) { it / 5 },
        ) {
            Box(Modifier.padding(bottom = 8.dp)) {
                EchoMentionPopup(atSuggestionQuery ?: lastAtQuery[0], mentionEntries) { e ->
                    onTagCard?.invoke(e.name, e.id)
                    val cursor = field.selection.end
                    val textBeforeCursor = if (cursor in 0..field.text.length) field.text.substring(0, cursor) else field.text
                    val atIdx = textBeforeCursor.lastIndexOf('@')
                    if (atIdx >= 0) {
                        val newText = (field.text.substring(0, atIdx) + field.text.substring(cursor)).trimStart()
                        field = androidx.compose.ui.text.input.TextFieldValue(newText, androidx.compose.ui.text.TextRange(newText.length))
                        onChange(newText)
                    }
                }
            }
        }
        // Slim input bar: [+] [text field ........] [mic] [send] on one row. Tag chip / attachment sit above it when present.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = AskRecallPalette.surface,
            border = BorderStroke(1.dp, if (focused) MaterialTheme.colorScheme.primary.copy(alpha = .55f) else Color(0xFF2A2E3A))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (attachment != null) {
                    Box(Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp)) {
                        AskAttachmentTile(attachment, onPreview, onRemove, enabled)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        onClick = onAttach,
                        enabled = enabled,
                        shape = CircleShape,
                        color = AskRecallPalette.surfaceHigh,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Add, "Attach or scan", tint = Color(0xFFE3E2E6), modifier = Modifier.size(21.dp))
                        }
                    }

                    BasicTextField(
                        value = field,
                        onValueChange = { incoming ->
                            // A quick-action starter ("Remind me to ", ...) that hasn't been edited goes away with one backspace.
                            val prev = field.text
                            val it = if (isQuickPrefill(prev) && incoming.text.length < prev.length && prev.startsWith(incoming.text))
                                androidx.compose.ui.text.input.TextFieldValue("") else incoming
                            field = it
                            lastTyped = it.text
                            if (it.text != value) onChange(it.text)
                        },
                        enabled = enabled,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp, max = 110.dp)
                            .focusRequester(focusRequester)
                            .onFocusChanged { focused = it.isFocused }
                            .padding(horizontal = 8.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = AskRecallPalette.text),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                        decorationBox = { inner ->
                            Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
                                if (field.text.isEmpty()) {
                                    val placeholder = if (taggedCard != null) "Search or ask in $taggedCard…" else "Ask or search anything…"
                                    Text(
                                        placeholder,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                                        color = AskRecallPalette.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                inner()
                            }
                        }
                    )

                    Box(
                        Modifier.size(40.dp).clip(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        VoiceInputButton(
                            onText = onVoice,
                            animated = true,
                            modifier = Modifier.size(40.dp),
                            iconSize = 21.dp,
                            onDeviceOnly = false,
                            onStart = onVoiceStart,
                            controller = voiceController,
                            onDismiss = onVoiceDismiss
                        )
                    }

                    // The mic stands alone while the box is empty; the send button appears once there is something to send.
                    if (canSend) FilledIconButton(
                        onClick = onSend,
                        enabled = canSend,
                        modifier = Modifier.size(40.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = AskRecallPalette.onPrimary,
                            disabledContainerColor = AskRecallPalette.surfaceHigh,
                            disabledContentColor = AskRecallPalette.muted
                        )
                    ) {
                        Icon(Icons.Outlined.ArrowUpward, "Send", modifier = Modifier.size(21.dp))
                    }
                }

                val hasTools = onComingUp != null || onScanDocs != null || onExtractText != null || onTempClick != null || onTempRecording != null
                if (hasTools || taggedCard != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 4.dp, end = 4.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (taggedCard != null) {
                            // The picked card sits first in the row.
                            val (tagBg, tagFg) = echoCardTint(taggedCard)
                            Surface(shape = RoundedCornerShape(16.dp), color = tagBg, modifier = Modifier.height(32.dp)) {
                                Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "@$taggedCard",
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold),
                                        color = tagFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (onClearTag != null) {
                                        IconButton(onClick = onClearTag, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Outlined.Close, "Remove $taggedCard tag", tint = tagFg, modifier = Modifier.size(15.dp))
                                        }
                                    } else Spacer(Modifier.width(8.dp))
                                }
                            }
                        }
                        if (onComingUp != null) {
                            EchoModeChip("Coming up", Icons.Outlined.CalendarMonth, false, Color(0xFF38D9A9), enabled, onClick = onComingUp)
                        }
                        if (onScanDocs != null) {
                            EchoModeChip("Scan docs", Icons.Outlined.DocumentScanner, false, Color(0xFF6F9CF5), enabled, onClick = onScanDocs)
                        }
                        if (onExtractText != null) {
                            EchoModeChip("Extract text", Icons.Outlined.CropFree, false, Color(0xFFF5A04C), enabled, onClick = onExtractText)
                        }
                        if (onTempClick != null) {
                            EchoModeChip("Tempclick", Icons.Outlined.PhotoCamera, false, Color(0xFFA78BFA), enabled, onClick = onTempClick)
                        }
                        if (onTempRecording != null) {
                            EchoModeChip("Temp recording", Icons.Outlined.Videocam, false, Color(0xFF6F9CF5), enabled, onClick = onTempRecording)
                        }
                    }
                }
            }
        }
    }
}

private val EchoAddGreen = Color(0xFF38D9A9)

/** The small Ask / Add switch under the message text. Selected is tinted with its colour; Add is green. */
@Composable
private fun EchoModeChip(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    tint: Color,
    enabled: Boolean,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) tint.copy(alpha = .16f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) tint else if (outlined) tint.copy(alpha = .6f) else Color(0xFF2B3142)),
        modifier = Modifier.height(32.dp),
    ) {
        Row(
            Modifier.padding(start = if (icon != null) 10.dp else 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) Icon(icon, null, tint = if (selected) tint else AskRecallPalette.muted, modifier = Modifier.size(16.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = if (selected || outlined) tint else AskRecallPalette.muted,
                maxLines = 1,
            )
        }
    }
}

/** Attach chooser for Echo: take a photo, record a video, or pick any file. Dismiss (swipe / tap outside / back) cancels. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AskAttachSheet(onDismiss: () -> Unit, onTakePhoto: () -> Unit, onRecordVideo: () -> Unit, onChooseFile: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(),
        containerColor = AskRecallPalette.surfaceLow, contentColor = AskRecallPalette.text) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text("Attach", style = MaterialTheme.typography.headlineSmall, color = AskRecallPalette.text)
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AskAttachOption(Icons.Outlined.PhotoCamera, "Take photo") { onDismiss(); onTakePhoto() }
                AskAttachOption(Icons.Outlined.Videocam, "Record video") { onDismiss(); onRecordVideo() }
                AskAttachOption(Icons.Outlined.AttachFile, "Choose file") { onDismiss(); onChooseFile() }
            }
        }
    }
}

@Composable
private fun AskAttachOption(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(40.dp).background(AskRecallPalette.primary.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = AskRecallPalette.primary, modifier = Modifier.size(21.dp))
            }
            Text(label, style = MaterialTheme.typography.bodyLarge, color = AskRecallPalette.text)
        }
    }
}

/** The text the quick-action pills put in the input bar. */
private val QuickPrefills = setOf("Search my notes for ", "Remind me to ", "Where did I put ")

private fun isQuickPrefill(text: String) = text in QuickPrefills

/**
 * The four quick starts under the chat. They share the row equally, so all four are always on screen together
 * (no sideways scrolling): icon on top, short label underneath.
 */
@Composable
internal fun AskQuickActions(
    onPick: (String) -> Unit,
    onScanClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val actions = listOf(
        Triple("Find note", Icons.Outlined.Description, "Search my notes for "),
        Triple("Reminder", Icons.Outlined.NotificationsNone, "Remind me to "),
        Triple("Places", Icons.Outlined.LocationOn, "Where did I put "),
        Triple("Scan text", Icons.Outlined.CropFree, "__SCAN__"),
    )
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        actions.forEach { (label, icon, draft) ->
            AskQuickTile(
                label = label,
                icon = icon,
                modifier = Modifier.weight(1f),
                onClick = { if (draft == "__SCAN__") onScanClick() else onPick(draft) }
            )
        }
    }
}

@Composable
private fun AskQuickTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = AskRecallPalette.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, AskRecallPalette.outline),
        modifier = modifier.heightIn(min = 58.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Icon(icon, null, tint = AskRecallPalette.primary, modifier = Modifier.size(20.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                color = AskRecallPalette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AskRecallHome(
    onPick: (String) -> Unit,
    lockedScopes: List<Pair<String, String>> = emptyList(),
    onOpenLocked: (() -> Unit)? = null,
    onScanClick: () -> Unit = {},
    selectedTag: String? = null,
    onSelectScope: (String?) -> Unit = {},
    /** When set (the Echo screen), the glance panel replaces the four shortcut tiles under the greeting. */
    panel: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary

    Column(modifier.fillMaxWidth()) {
        if (panel != null) {
            Box(Modifier.fillMaxWidth()) { panel() }
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EchoHomeTile("Find a note", "Search my notes for…", Icons.Outlined.Description, accent.copy(alpha = .18f), accent, Modifier.weight(1f)) { onPick("Search my notes for ") }
                    EchoHomeTile("Set a reminder", "Remind me to…", Icons.Outlined.NotificationsNone, Color(0xFF12302E), Color(0xFF5EE0D0), Modifier.weight(1f)) { onPick("Remind me to ") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EchoHomeTile("Saved places", "Where did I put…", Icons.Outlined.LocationOn, Color(0xFF3A1A26), Color(0xFFFF8FB1), Modifier.weight(1f)) { onPick("Where did I put ") }
                    EchoHomeTile("Scan & read", "Read text from an image", Icons.Outlined.CropFree, Color(0xFF3A2415), Color(0xFFFFA45C), Modifier.weight(1f)) { onScanClick() }
                }
            }
        }

        if (lockedScopes.isNotEmpty()) {
            Surface(
                onClick = { onOpenLocked?.invoke() },
                color = AskRecallPalette.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, AskRecallPalette.outline),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(36.dp).background(AskRecallPalette.surfaceHigh, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Lock, null, tint = AskRecallPalette.muted, modifier = Modifier.size(18.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Locked cards aren't searched", style = MaterialTheme.typography.bodyMedium, color = AskRecallPalette.text)
                        Text("${lockedScopes.size} locked card${if (lockedScopes.size == 1) "" else "s"} · Tap to unlock in Library", style = MaterialTheme.typography.labelSmall, color = AskRecallPalette.muted)
                    }
                    Text("View", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun EchoHomeTile(title: String, hint: String, icon: ImageVector, iconBg: Color, iconTint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, color = AskRecallPalette.surface, shape = RoundedCornerShape(24.dp), modifier = modifier.height(112.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).background(iconBg, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(19.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = AskRecallPalette.text, maxLines = 1)
                Text(hint, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = AskRecallPalette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

private data class EchoPickerEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tag: String,
    val cardId: Long?,
    val locked: Boolean,
)

@Composable
private fun EchoCardPickerRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    isLocked: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) Color(0xFF1F1F23) else Color.Transparent,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent),
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(34.dp).background(Color(0xFF292A2D), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (isLocked) Color(0xFF8D9199) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp),
                    color = if (isLocked) Color(0xFF8D9199) else Color(0xFFE3E2E6),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                    color = Color(0xFF8D9199),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSelected) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            } else if (isLocked) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = "Locked",
                    tint = Color(0xFF8D9199),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun EchoCardPickerDrawer(
    show: Boolean,
    onDismiss: () -> Unit,
    selectedTag: String?,
    onSelectTag: (String?, Long?) -> Unit,
    onNewChat: () -> Unit,
    content: AskContent,
    locks: Set<String>,
    dropCount: Int = 0,
    conversations: List<String> = emptyList(),
    onSelectConversation: (String) -> Unit = {},
    onDeleteHistory: () -> Unit = {},
) {
    AnimatedVisibility(
        visible = show,
        enter = fadeIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
        exit = fadeOut(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .excludeFromPageSwipe()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
        ) {
            AnimatedVisibility(
                visible = show,
                enter = slideInHorizontally(
                    initialOffsetX = { -it },
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
                    ),
                ),
                exit = slideOutHorizontally(
                    targetOffsetX = { -it },
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
                    ),
                ),
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Surface(
                    modifier = Modifier
                        .width(324.dp)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* consume */ },
                    shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                    color = RecallSurface,
                    border = BorderStroke(1.dp, Color(0xFF23262C))
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(top = 16.dp, bottom = 16.dp, start = 12.dp, end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Header: Echo sparkle icon + "Echo" (app Rubik font, 24sp)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 14.dp)
                        ) {
                            EchoSparkleIcon(modifier = Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Echo",
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 30.sp),
                                color = Color(0xFFE3E2E6)
                            )
                        }

                        // "New chat" button
                        Surface(
                            onClick = onNewChat,
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF1F1F23),
                            border = BorderStroke(1.dp, Color(0xFF313134)),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Text("New chat", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp), color = Color(0xFFE3E2E6))
                            }
                        }

                        // "SEARCH IN A CARD" section
                        Text(
                            "SEARCH IN A CARD",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.sp),
                            color = Color(0xFF8D9199),
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 2.dp)
                        )
                        Text(
                            "Tap a card to tag it in the chat. Echo will only look inside that card.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = Color(0xFF8D9199),
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
                        )

                        // "Your Cards" is itself a Library card, so it is shown once (below) and left out of the custom list.
                        val yourCardsCard = remember(content) { content.cards.firstOrNull { it.name.equals("Your Cards", ignoreCase = true) } }
                        val entries = remember(content, locks, dropCount) {
                            fun count(category: String) = content.documents.count { it.category == category }
                            val list = mutableListOf<EchoPickerEntry>()
                            list += EchoPickerEntry("Sticky Notes", "${count("Notes")} items", Icons.Outlined.Description, "Sticky Notes", null, "category-Notes" in locks)
                            list += EchoPickerEntry("Reminders", "${count("Reminders")} items", Icons.Outlined.Notifications, "Reminders", null, false)
                            list += EchoPickerEntry("Where I Put It", "${content.documents.count { it.category == "Things" }} items", Icons.Outlined.LocationOn, "Where I Put It", null, "category-Things" in locks)
                            list += EchoPickerEntry("Screen Snap", "${count("Screenshots")} items", Icons.Outlined.CropFree, "Screen Snap", null, "category-Screenshots" in locks)
                            val yourCardsLocked = yourCardsCard?.let { customCardKey(it.id) in locks } == true
                            list += EchoPickerEntry(
                                "Your Cards",
                                "${yourCardsCard?.let { c -> content.documents.count { it.cardId == c.id } } ?: 0} items",
                                Icons.Outlined.CreditCard, "Your Cards", null, yourCardsLocked,
                            )
                            list += EchoPickerEntry("Subscriptions", "${count("Subscriptions")} items", Icons.Outlined.Autorenew, "Subscriptions", null, "category-Subscriptions" in locks)
                            list += EchoPickerEntry("Warranties", "${count("Warranties")} items", Icons.Outlined.VerifiedUser, "Warranties", null, "category-Warranties" in locks)
                            list += EchoPickerEntry("Receipts", "${count("Receipts")} items", Icons.Outlined.ReceiptLong, "Receipts", null, "category-Receipts" in locks)
                            list += EchoPickerEntry("Temporary Click", "$dropCount photos", Icons.Outlined.PhotoCamera, "Temporary Click", null, false)
                            list += EchoPickerEntry("Files", "${count("Files")} items", Icons.Outlined.Folder, "Files", null, "category-Files" in locks)
                            content.cards.filter { it.id != yourCardsCard?.id }.forEach { card ->
                                list += EchoPickerEntry(
                                    card.name,
                                    "${content.documents.count { it.cardId == card.id }} items",
                                    Icons.Outlined.Folder, card.name, card.id, customCardKey(card.id) in locks,
                                )
                            }
                            // Passwords are always locked and never searched.
                            list += EchoPickerEntry("Passwords", "", Icons.Outlined.Key, "Passwords", null, true)
                            list
                        }
                        val openEntries = entries.filter { !it.locked }
                        val lockedEntries = entries.filter { it.locked }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            item {
                                EchoCardPickerRow(
                                    title = "All of Library",
                                    subtitle = "Search everything unlocked",
                                    icon = Icons.Outlined.GridView,
                                    isSelected = selectedTag == null,
                                    onClick = { onSelectTag(null, null) }
                                )
                            }
                            items(openEntries, key = { "open-" + (it.cardId ?: it.tag) }) { e ->
                                EchoCardPickerRow(
                                    title = e.title,
                                    subtitle = e.subtitle,
                                    icon = e.icon,
                                    isSelected = selectedTag == e.tag,
                                    onClick = { onSelectTag(e.tag, e.cardId) }
                                )
                            }
                            if (lockedEntries.isNotEmpty()) {
                                item(key = "locked-header") {
                                    Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        HorizontalDivider(color = Color(0xFF23262C), modifier = Modifier.padding(bottom = 10.dp))
                                        Text(
                                            "LOCKED",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.sp),
                                            color = Color(0xFF8D9199),
                                        )
                                        Text(
                                            "Not searched. Unlock in Library to use.",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                            color = Color(0xFF8D9199),
                                        )
                                    }
                                }
                                items(lockedEntries, key = { "locked-" + (it.cardId ?: it.tag) }) { e ->
                                    EchoCardPickerRow(
                                        title = e.title,
                                        subtitle = "Locked",
                                        icon = e.icon,
                                        isSelected = false,
                                        isLocked = true,
                                        onClick = { onSelectTag(e.tag, e.cardId) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AskDestinationSheet(attachment: AskAttachment, cards: List<CustomLibraryCardEntity>, locks: Set<String>,
    selected: AttachmentDestination?, onSelect: (AttachmentDestination) -> Unit, onLocked: (Long) -> Unit, onDismiss: () -> Unit) {
    val builtIns = listOf("Files", "Receipts", "Warranties", "Subscriptions") + if (attachment.mime?.startsWith("image/") == true) listOf("Screenshots") else emptyList()
    ModalBottomSheet(modifier = Modifier.excludeFromPageSwipe(), onDismissRequest = onDismiss, containerColor = RecallSurface, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).navigationBarsPadding(), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { Text("Save to", style = MaterialTheme.typography.cardTitle, modifier = Modifier.padding(bottom = 8.dp)) }
            items(builtIns) { label ->
                Surface(onClick = { onSelect(AttachmentDestination(label)) }, color = RecallSurface, shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                            if (label == "Screenshots") Text("Expires in 24h", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
                        }
                        Icon(if (selected?.label == label && selected.customId == null) Icons.Outlined.Check else Icons.Outlined.ChevronRight, null, tint = RecallTextSecondary)
                    }
                }
            }
            if (cards.isNotEmpty()) item { Text("YOUR LIBRARY", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp)) }
            items(cards, key = { it.id }) { card ->
                val locked = customCardKey(card.id) in locks
                Surface(onClick = { if (locked) onLocked(card.id) else onSelect(AttachmentDestination(card.name, card.id)) }, color = RecallSurface, shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(card.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Icon(if (locked) Icons.Outlined.Lock else if (selected?.customId == card.id) Icons.Outlined.Check else Icons.Outlined.ChevronRight,
                            if (locked) "Open locked card" else null, tint = RecallTextSecondary)
                    }
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, backgroundColor = 0xFF07080C)
@Composable
private fun AskComposerPreview() = RecallTheme { AskComposer("", {}, true, false, null, {}, {}, {}, {}, {}) }


/** Small popup to rename the pending reminder from the chat preview. */
@Composable
internal fun AskEditTitleDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AskRecallPalette.surfaceHigh,
        title = { Text("Edit title") },
        text = {
            com.recall.app.ui.components.RecallTextField(text, { text = it }, label = "What should I remind you about?", placeholder = "e.g. Buy protein")
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()); onDismiss() }, enabled = text.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A popup over the chat that hosts a full edit form, so editing never leaves the conversation. */
@Composable
internal fun AskEditPopup(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(
            color = AskRecallPalette.canvas, shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, AskRecallPalette.outline),
            modifier = Modifier.fillMaxWidth(.95f).fillMaxHeight(.9f),
        ) { content() }
    }
}


