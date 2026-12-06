package com.recall.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.data.WarrantyInfo
import com.recall.app.data.WarrantyMeta
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurfaceHigh
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Card colours. Every warranty gets one at random, picked from its id so it stays the same each time the list is drawn. */
internal object WarrantyPalette {
    private val colors = listOf(
        Color(0xFF62281F), // brick red
        Color(0xFF1C4129), // forest green
        Color(0xFF1F315F), // navy
        Color(0xFF45295F), // plum
        Color(0xFF0F4249), // teal
        Color(0xFF53361F), // umber
        Color(0xFF5A2342), // berry
        Color(0xFF2C3A4F), // slate
    )

    fun forId(id: Long): Color = colors[Random(id * 7919L + 17L).nextInt(colors.size)]
}

internal fun warrantyCategoryIcon(category: String?): ImageVector = when (category) {
    "Phone" -> Icons.Outlined.PhoneAndroid
    "Appliance" -> Icons.Outlined.Kitchen
    "Laptop" -> Icons.Outlined.Laptop
    "Audio" -> Icons.Outlined.Headphones
    "TV" -> Icons.Outlined.Tv
    "Watch" -> Icons.Outlined.Watch
    else -> Icons.Outlined.VerifiedUser
}

/** Everything a warranty card prints, worked out from the saved item (older warranties just have fewer parts). */
internal class WarrantyView(
    val id: Long,
    val title: String,
    val info: WarrantyInfo,
    val category: String?,
    val end: LocalDate?,
    val price: String?,
    val color: Color,
    val attachments: List<String>,
) {
    val periodText: String? get() = info.months?.let { WarrantyMeta.periodText(it) }
    val boughtLine: String?
        get() = listOfNotNull(info.purchaseDate?.let { "Bought ${it.format(WarrantyMeta.dateFormat)}" }, info.store?.takeIf { it.isNotBlank() })
            .joinToString(" • ").ifEmpty { null }
    val endsLine: String? get() = end?.let { "Ends ${it.format(WarrantyMeta.dateFormat)}" }
    val leftText: String? get() = end?.let { WarrantyMeta.leftText(it) }
    /** True once the end date is in the past (a warranty ending today is still valid). */
    val expired: Boolean get() = end?.isBefore(LocalDate.now()) == true

    companion object {
        fun of(w: KnowledgeEntity): WarrantyView {
            val info = WarrantyMeta.parse(w.note)
            val end = w.expiresAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } ?: info.endDate
            return WarrantyView(
                id = w.id, title = w.title, info = info,
                category = info.category ?: WarrantyMeta.guessCategory(w.title),
                end = end,
                price = w.amount?.let { (WarrantyMeta.parseCurrency(w.note)) + subscriptionPriceText(it) },
                color = WarrantyPalette.forId(w.id),
                attachments = listOfNotNull(w.filePath) + info.extraFiles,
            )
        }
    }
}

/**
 * A warranty drawn as a coloured card: product, how long it covers, when it was bought and when it ends.
 * Tapping it opens the details, where the bill and warranty card attachments are.
 */
@Composable
fun WarrantyCard(w: KnowledgeEntity, onOpen: () -> Unit, modifier: Modifier = Modifier, locked: Boolean = false) {
    val v = remember(w.id, w.title, w.note, w.amount, w.expiresAt) { WarrantyView.of(w) }
    // Same size, spacing and type as the Subscription card, so both cards look alike side by side.
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(v.color, lerp(v.color, Color.Black, .35f))))
            .clickable(onClick = onOpen)
            .heightIn(min = 150.dp)
            .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WarrantyIconTile(v, locked, 36.dp)
            Text(
                if (locked) "Locked warranty" else v.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.size(12.dp))

        Box(Modifier.fillMaxWidth()) {
        Column {
            if (locked) {
                Text("Unlock to view", color = Color.White.copy(alpha = .8f), fontSize = 15.sp)
            } else {
                Text(
                    buildAnnotatedString {
                        append(v.periodText ?: "Warranty")
                        if (v.periodText != null) withStyle(SpanStyle(fontSize = 14.sp, color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.Normal)) { append(" warranty") }
                    },
                    color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium, letterSpacing = .5.sp, maxLines = 1,
                )
                Spacer(Modifier.size(2.dp))
                Text(
                    v.boughtLine ?: if (v.attachments.isNotEmpty()) "Proof of purchase saved" else "No purchase details",
                    color = Color.White.copy(alpha = .8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        v.endsLine ?: "No end date", color = Color.White.copy(alpha = .85f), fontSize = 12.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    // An expired warranty shows the stamp instead of an "Expired" pill.
                    v.leftText?.takeIf { !v.expired }?.let {
                        Spacer(Modifier.size(8.dp))
                        WarrantyPill(it, small = true)
                    }
                }
            }
        }
        if (!locked && v.expired) ExpiredStamp(Modifier.align(Alignment.TopEnd).padding(top = 2.dp))
        }
    }
}

@Composable
private fun WarrantyPill(text: String, small: Boolean = false) {
    Text(
        text, color = Color.White, fontSize = if (small) 12.sp else 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
        modifier = Modifier.background(Color.White.copy(alpha = .2f), RoundedCornerShape(50))
            .padding(horizontal = if (small) 8.dp else 14.dp, vertical = if (small) 3.dp else 8.dp),
    )
}

/** White rounded tile with the category icon in the card's own colour. */
@Composable
private fun WarrantyIconTile(v: WarrantyView, locked: Boolean, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .3f)).background(Color.White), contentAlignment = Alignment.Center) {
        Icon(
            if (locked) Icons.Outlined.Lock else warrantyCategoryIcon(v.category), null,
            tint = v.color.copy(alpha = .85f), modifier = Modifier.size(size * .5f),
        )
    }
}

/** Warranties, stacked view: every warranty piled up as one swipeable stack with page dots. */
@Composable
fun WarrantyStack(items: List<KnowledgeEntity>, isLocked: (KnowledgeEntity) -> Boolean, onOpen: (KnowledgeEntity) -> Unit) {
    key(items.map { it.id }) {
        SwipeCardStack(items, itemKey = { it.id }) { w, interactive ->
            WarrantyCard(w, onOpen = { if (interactive) onOpen(w) }, modifier = Modifier.height(184.dp), locked = isLocked(w))
        }
    }
}

/** Warranties, list view: one line with the name and what is left, and an arrow that drops the details down. */
@Composable
fun WarrantyFoldedCard(w: KnowledgeEntity, onOpen: () -> Unit, modifier: Modifier = Modifier, locked: Boolean = false) {
    val v = remember(w.id, w.title, w.note, w.amount, w.expiresAt) { WarrantyView.of(w) }
    var expanded by rememberSaveable(w.id) { mutableStateOf(false) }
    val arrow by animateFloatAsState(
        if (expanded) 180f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "warrantyArrow",
    )
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(v.color)) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WarrantyIconTile(v, locked, 38.dp)
            Text(
                if (locked) "Locked warranty" else v.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (!locked) v.leftText?.let { WarrantyPill(it, small = true) }
            Icon(
                Icons.Outlined.KeyboardArrowDown, if (expanded) "Collapse ${v.title}" else "Expand ${v.title}",
                tint = Color.White, modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = arrow },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
            exit = shrinkVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) +
                fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
        ) {
            Column(
                Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (locked) Text("Unlock to view", color = Color.White.copy(alpha = .85f), fontSize = 13.sp) else {
                    Text(v.periodText?.let { "$it warranty" } ?: "Warranty", color = Color.White, fontSize = 20.sp, maxLines = 1)
                    v.boughtLine?.let { Text(it, color = Color.White.copy(alpha = .85f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(v.endsLine ?: "No end date", color = Color.White.copy(alpha = .85f), fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Full details of one warranty, laid out like the subscription details: a coloured header with the product and how long
 * it covers, then plain labelled rows, then the bill and warranty card attachments. [onOpenAttachment] gets the saved
 * file's path; Delete asks the caller to run its usual delete flow.
 */
@Composable
fun WarrantyDetailDialog(
    w: KnowledgeEntity,
    onOpenAttachment: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onShare: (() -> Unit)? = null,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
            WarrantyDetailContent(w, onOpenAttachment, onEdit, onDelete, onClose, onShare, Modifier.padding(16.dp))
        }
    }
}

/**
 * The warranty details without a window around them: used by the pop-up above and by the page the Home card opens.
 * [scrollBody] is off on that page, because the page itself scrolls.
 */
@Composable
fun WarrantyDetailContent(
    w: KnowledgeEntity,
    onOpenAttachment: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onShare: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    scrollBody: Boolean = true,
) {
    val v = remember(w.id, w.title, w.note, w.amount, w.expiresAt) { WarrantyView.of(w) }
    val colors = MaterialTheme.colorScheme
    // Only rows that have something to say.
    val rows = buildList {
        v.info.brand?.let { add("Brand" to it) }
        v.info.store?.let { add("Store" to it) }
        v.category?.takeIf { v.info.category != null }?.let { add("Category" to it) }
        v.info.purchaseDate?.let { add("Purchased" to it.format(WarrantyMeta.dateFormat)) }
        v.end?.let { add("Ends" to it.format(WarrantyMeta.dateFormat)) }
        v.price?.let { add("Price" to it) }
        v.info.serial?.let { add("Serial or IMEI" to it) }
        v.info.support?.let { add("Support number" to it) }
        v.info.remindDays?.let { add("Reminder" to "$it days before") }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Header in the card's own colour, same shape as the subscription header.
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(v.color, lerp(v.color, Color.Black, .35f))))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WarrantyIconTile(v, false, 44.dp)
                        Text(
                            v.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        buildAnnotatedString {
                            append(v.periodText ?: "Warranty")
                            if (v.periodText != null) withStyle(SpanStyle(fontSize = 15.sp, color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.Normal)) { append(" warranty") }
                        },
                        color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    )
                    v.leftText?.let {
                        Text(
                            it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            modifier = Modifier.background(Color.White.copy(alpha = .2f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                val bodyScroll = rememberScrollState()
                Column(if (scrollBody) Modifier.heightIn(max = 340.dp).verticalScroll(bodyScroll) else Modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Labelled rows.
                    if (rows.isEmpty() && v.info.notes.isBlank() && v.attachments.isEmpty()) {
                        Text(
                            "Nothing else is saved yet. Tap Edit to add the purchase date, store or price.",
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    if (rows.isNotEmpty() || v.info.notes.isNotBlank()) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RecallSurfaceHigh)) {
                            rows.forEachIndexed { i, (label, value) ->
                                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(RecallOutline))
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(.4f))
                                    Text(
                                        value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, textAlign = TextAlign.End,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(.6f),
                                    )
                                }
                            }
                            if (v.info.notes.isNotBlank()) {
                                if (rows.isNotEmpty()) Box(Modifier.fillMaxWidth().height(1.dp).background(RecallOutline))
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Notes", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                    Text(v.info.notes, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                    // Bill and warranty card, in the same grouped style.
                    if (v.attachments.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RecallSurfaceHigh)) {
                            v.attachments.forEachIndexed { i, path ->
                                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(RecallOutline))
                                Row(
                                    Modifier.fillMaxWidth().clickable { onOpenAttachment(path) }.padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Outlined.Description, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                                    Text(
                                        if (v.attachments.size == 1) "Bill and warranty card" else "Bill and warranty card ${i + 1}",
                                        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f),
                                    )
                                    Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }

                // Actions: Share, Edit, Delete (same arrangement as subscription details). Tap outside to close.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onShare != null) {
                        FilledTonalButton(onClick = onShare, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Share", maxLines = 1)
                        }
                    } else {
                        TextButton(onClick = onClose, modifier = Modifier.weight(1f)) { Text("Close") }
                    }
                    Button(onClick = onEdit, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Edit", fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onDelete, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.error.copy(alpha = .16f), contentColor = colors.error),
                    ) {
                        Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Delete", maxLines = 1)
                    }
                }
    }
}
