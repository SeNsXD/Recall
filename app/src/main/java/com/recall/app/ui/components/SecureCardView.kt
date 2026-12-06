package com.recall.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.remember
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurfaceHigh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.SecureCardDraft
import com.recall.app.data.SecureCardFields
import com.recall.app.data.SecureCardKind
import com.recall.app.data.SecureCardParser
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun kindIcon(kind: SecureCardKind?): ImageVector = when (kind) {
    SecureCardKind.Pan -> Icons.Outlined.AccountBalance
    SecureCardKind.Licence -> Icons.Outlined.DirectionsCar
    SecureCardKind.Passport -> Icons.Outlined.Public
    SecureCardKind.Aadhaar -> Icons.Outlined.Fingerprint
    SecureCardKind.BankCard, null -> Icons.Outlined.CreditCard
}

/** Colour a card wears when its photo gave none (typed in by hand, or saved before colours were kept). One per card type. */
private fun kindDefaultAccent(kind: SecureCardKind?): Color = when (kind) {
    SecureCardKind.Pan -> Color(0xFF3F6FD9)
    SecureCardKind.Licence -> Color(0xFF2FA37A)
    SecureCardKind.Passport -> Color(0xFF4A5BA8)
    SecureCardKind.Aadhaar -> Color(0xFFE08A3C)
    SecureCardKind.BankCard, null -> Color(0xFF7A5AD6)
}

/**
 * Gradient for a card: the colour captured from its photo (or the card type's colour), toned so the light text on top
 * stays readable. Lighter at the top left, deeper at the bottom right.
 */
private fun secureCardGradient(fields: SecureCardFields): Brush {
    val seed = fields.accent.takeIf { it != 0 }?.let { Color(it) } ?: kindDefaultAccent(fields.kind)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seed.toArgb(), hsv)
    // Black and silver cards stay grey instead of being forced into a colour.
    val sat = if (hsv[1] < 0.15f) hsv[1] else hsv[1].coerceIn(0.45f, 0.85f)
    val top = Color.hsv(hsv[0], sat, hsv[2].coerceIn(0.40f, 0.60f))
    val bottom = Color.hsv(hsv[0], sat, (hsv[2] * 0.40f).coerceIn(0.14f, 0.26f))
    return Brush.linearGradient(listOf(top, bottom))
}

private fun prettyDate(iso: String): String =
    runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)) }
        .getOrDefault(iso.ifBlank { "—" })

/** Debit / credit cards print their expiry as MM/YY (11/27); every other card keeps the full date. */
internal fun expiryText(kind: SecureCardKind, iso: String): String {
    if (kind != SecureCardKind.BankCard) return prettyDate(iso)
    val month = DateTimeFormatter.ofPattern("MM/yy", Locale.ENGLISH)
    val text = iso.trim()
    return runCatching { LocalDate.parse(text).format(month) }
        .recoverCatching { YearMonth.parse(text).format(month) }
        .getOrDefault(text.ifBlank { "—" })
}

/** Copies the number without spaces, marked sensitive so Android hides it from the clipboard preview, and auto-clears after 30s. */
private fun copyCardNumber(context: Context, number: String) {
    val clean = number.filter { !it.isWhitespace() }
    com.recall.app.util.SensitiveClipboardHelper.copySensitive(context, "Card number", clean, 30_000L)
    // Android 13+ shows its own "Copied" confirmation.
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Card number copied", Toast.LENGTH_SHORT).show()
}

/**
 * A scanned card. The number stays masked until the eye icon is tapped. Tapping the card opens its details.
 * [collapsible] folds the card to one line with a drop-down arrow; the body slides open and closed smoothly.
 */
@Composable
fun SecureCardView(
    fields: SecureCardFields?,
    onClick: () -> Unit,
    collapsible: Boolean = false,
    modifier: Modifier = Modifier,
    showExtras: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var revealed by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val showBody = !collapsible || expanded
    val arrow by animateFloatAsState(
        if (expanded) 180f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "cardArrow",
    )
    // A readable card wears its own gradient; text on it is white, so it stays legible on any card colour.
    val themed = fields != null
    val cardShape = RoundedCornerShape(18.dp)
    val ink = if (themed) Color.White else colors.onSurface
    val inkSoft = if (themed) Color.White.copy(alpha = .74f) else colors.onSurfaceVariant
    val accentInk = if (themed) Color.White else colors.primary
    Surface(
        onClick = if (collapsible && !expanded) ({ expanded = true }) else onClick,
        shape = cardShape,
        color = if (themed) Color.Transparent else colors.surface,
        border = BorderStroke(1.dp, if (themed) Color.White.copy(alpha = .16f) else colors.outline),
        modifier = modifier.fillMaxWidth().let { if (fields != null) it.background(secureCardGradient(fields), cardShape) else it },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(if (themed) Color.White.copy(alpha = .18f) else colors.primary.copy(alpha = .14f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(kindIcon(fields?.kind), null, tint = accentInk, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(fields?.kind?.label ?: "Card", style = MaterialTheme.typography.titleSmall, color = ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(fields?.let { it.detail.ifBlank { it.kind.authority } } ?: "Couldn't open this card",
                        style = MaterialTheme.typography.bodySmall, color = inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Outlined.Lock, "Encrypted", tint = accentInk, modifier = Modifier.size(16.dp))
                if (collapsible) {
                    IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.KeyboardArrowDown, if (expanded) "Collapse card" else "Expand card",
                            tint = inkSoft, modifier = Modifier.graphicsLayer { rotationZ = arrow })
                    }
                }
            }
            AnimatedVisibility(
                visible = fields != null && showBody,
                enter = expandVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                    fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
                exit = shrinkVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) +
                    fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
            ) {
                if (fields != null) Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .26f), RoundedCornerShape(12.dp))
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (revealed) SecureCardParser.formattedNumber(fields.kind, fields.number)
                            else SecureCardParser.maskedNumber(fields.kind, fields.number),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { copyCardNumber(context, fields.number) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Outlined.ContentCopy, "Copy card number", tint = inkSoft, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { revealed = !revealed }, modifier = Modifier.size(40.dp)) {
                            Icon(if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (revealed) "Hide number" else "Show number", tint = inkSoft, modifier = Modifier.size(22.dp))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("EXPIRES", style = MaterialTheme.typography.labelSmall, color = inkSoft)
                            Text(expiryText(fields.kind, fields.expires), style = MaterialTheme.typography.bodySmall, color = ink)
                        }
                        if (fields.cvv.isNotBlank()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("CVV", style = MaterialTheme.typography.labelSmall, color = inkSoft)
                                Text(if (revealed) fields.cvv else "•••", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = ink)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("CARDHOLDER", style = MaterialTheme.typography.labelSmall, color = inkSoft)
                            Text(fields.holder.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall, color = ink,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                        }
                    }
                    if (showExtras && fields.address.isNotBlank()) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("ADDRESS", style = MaterialTheme.typography.labelSmall, color = inkSoft)
                        Text(fields.address, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun pickerLabel(k: SecureCardKind) = when (k) {
    SecureCardKind.Pan -> "PAN"
    SecureCardKind.Licence -> "Licence"
    SecureCardKind.Passport -> "Passport"
    SecureCardKind.Aadhaar -> "Aadhaar"
    SecureCardKind.BankCard -> "Debit / Credit"
}

/** Card-type picker: two tidy rows (3 + 2) of equal rounded rectangles, every label on one line. */
@Composable
private fun CardKindPicker(selected: SecureCardKind?, enabled: Boolean, onPick: (SecureCardKind) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SecureCardKind.values().toList().chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    val on = selected == k
                    Box(
                        Modifier.weight(1f).height(44.dp)
                            .clip(shape)
                            .background(if (on) colors.primary.copy(alpha = .18f) else colors.surfaceVariant.copy(alpha = .35f))
                            .border(if (on) 1.5.dp else 1.dp, if (on) colors.primary else colors.outline, shape)
                            .clickable(enabled = enabled) { onPick(k) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(pickerLabel(k), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (on) colors.primary else colors.onSurfaceVariant,
                            maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
        }
    }
}

/**
 * Full details of one saved card, laid out like the subscription and warranty details:
 * a themed gradient header with the card name, authority, lock icon, and monospace card number
 * with Copy and Hide/Show actions; followed by plain labelled rows in RecallSurfaceHigh,
 * and Share / Edit / Delete action buttons at the bottom.
 */
@Composable
fun SecureCardDetailDialog(
    fields: SecureCardFields,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onShare: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var revealed by rememberSaveable { mutableStateOf(false) }

    val rows = buildList {
        if (fields.holder.isNotBlank()) add("Cardholder" to fields.holder)
        if (fields.expires.isNotBlank()) add("Expires" to expiryText(fields.kind, fields.expires))
        if (fields.cvv.isNotBlank()) add("CVV" to fields.cvv)
        if (fields.detail.isNotBlank()) add("Issued by" to fields.detail)
        if (fields.address.isNotBlank()) add("Address" to fields.address)
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = colors.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Header in the card's gradient
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(secureCardGradient(fields))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.size(44.dp).background(Color.White.copy(alpha = .18f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(kindIcon(fields.kind), null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                fields.kind.label,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                fields.detail.ifBlank { fields.kind.authority },
                                color = Color.White.copy(alpha = .74f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Outlined.Lock, "Encrypted", tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(18.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .26f), RoundedCornerShape(12.dp))
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (revealed) SecureCardParser.formattedNumber(fields.kind, fields.number)
                            else SecureCardParser.maskedNumber(fields.kind, fields.number),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { copyCardNumber(context, fields.number) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Outlined.ContentCopy, "Copy card number", tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { revealed = !revealed }, modifier = Modifier.size(40.dp)) {
                            Icon(if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (revealed) "Hide number" else "Show number", tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(22.dp))
                        }
                    }
                }

                // Labelled rows
                if (rows.isEmpty()) {
                    Text(
                        "Nothing else is saved yet. Tap Edit to add details.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                } else {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RecallSurfaceHigh)) {
                            rows.forEachIndexed { i, (label, value) ->
                                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(RecallOutline))
                                if (label == "Address") {
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.onSurface)
                                    }
                                } else {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(.4f))
                                        Text(
                                            value,
                                            style = if (label == "CVV") MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(.6f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Actions: Share, Edit, Delete
                val shape = RoundedCornerShape(14.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    onShare?.let {
                        FilledTonalButton(onClick = it, shape = shape, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Share", maxLines = 1)
                        }
                    }
                    Button(onClick = onEdit, shape = shape, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Edit", fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onDelete, shape = shape, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.error.copy(alpha = .16f), contentColor = colors.error),
                    ) {
                        Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Delete", maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Review step after a scan, or when editing a card.
 * Uses a compact Dialog with grouped side-by-side inputs (like SubscriptionReviewDialog).
 */
@Composable
fun SecureCardReviewDialog(
    draft: SecureCardDraft,
    isEdit: Boolean,
    busy: Boolean,
    error: String?,
    onChange: (SecureCardDraft) -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onScanBack: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val trimmedExpiry = draft.expires.trim()
    val mmYyMatch = Regex("^(0[1-9]|1[0-2])\\s*/\\s*(\\d{2}|\\d{4})$").matchEntire(trimmedExpiry)
    val expiresOk = trimmedExpiry.isBlank() ||
        runCatching { LocalDate.parse(trimmedExpiry) }.isSuccess ||
        runCatching { YearMonth.parse(trimmedExpiry) }.isSuccess ||
        mmYyMatch != null
    val canSave = !busy && draft.kind != null && draft.number.isNotBlank() && expiresOk
    val shape = RoundedCornerShape(14.dp)
    val previewKind = draft.kind ?: SecureCardKind.BankCard
    val previewFields = SecureCardFields(
        kind = previewKind,
        number = draft.number.ifBlank { "0000 0000 0000 0000" },
        holder = draft.holder,
        expires = trimmedExpiry,
        detail = draft.detail,
        address = draft.address,
        accent = draft.accent,
        cvv = draft.cvv,
    )

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
        ) {
            Column(
                modifier = Modifier.imePadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).background(colors.primary.copy(alpha = .14f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (isEdit) Icons.Outlined.Edit else kindIcon(draft.kind),
                            null,
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            if (isEdit) "Edit card" else if (draft.number.isBlank()) "Add card" else "Review card",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            "Stored encrypted on this device",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                // Live mini card preview banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(secureCardGradient(previewFields))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(kindIcon(draft.kind), null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text(
                                    text = draft.kind?.label ?: "Select card type",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                            }
                            Text(
                                text = draft.detail.ifBlank { previewKind.authority }.take(24),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (draft.number.isBlank()) "••••  ••••  ••••  ••••"
                            else SecureCardParser.formattedNumber(previewKind, draft.number),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = draft.holder.ifBlank { "CARDHOLDER" }.uppercase(Locale.ENGLISH),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.80f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (trimmedExpiry.isBlank()) "EXP —" else "EXP ${expiryText(previewKind, trimmedExpiry)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.80f),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CardKindPicker(draft.kind, !busy) { onChange(draft.copy(kind = it)) }

                    OutlinedTextField(
                        value = draft.number,
                        onValueChange = { onChange(draft.copy(number = it)) },
                        label = { Text("Card number") },
                        placeholder = { Text(if (draft.kind == SecureCardKind.BankCard) "1234 5678 9012 3456" else "Enter number") },
                        singleLine = true,
                        enabled = !busy,
                        shape = shape,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft.holder,
                            onValueChange = { onChange(draft.copy(holder = it)) },
                            label = { Text("Cardholder") },
                            singleLine = true,
                            enabled = !busy,
                            shape = shape,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = draft.detail,
                            onValueChange = { onChange(draft.copy(detail = it)) },
                            label = { Text("Bank / Issuer") },
                            singleLine = true,
                            enabled = !busy,
                            shape = shape,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft.expires,
                            onValueChange = { onChange(draft.copy(expires = it)) },
                            label = { Text(if (draft.kind == SecureCardKind.BankCard) "Expiry (MM/YY)" else "Expires (YYYY-MM-DD)") },
                            placeholder = { Text(if (draft.kind == SecureCardKind.BankCard) "08/29" else "2029-08-31") },
                            singleLine = true,
                            enabled = !busy,
                            isError = !expiresOk,
                            shape = shape,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = draft.cvv,
                            onValueChange = { onChange(draft.copy(cvv = it.filter(Char::isDigit).take(4))) },
                            label = { Text("CVV / CVC") },
                            singleLine = true,
                            enabled = !busy,
                            shape = shape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    OutlinedTextField(
                        value = draft.address,
                        onValueChange = { onChange(draft.copy(address = it)) },
                        label = { Text("Address / Notes (optional)") },
                        minLines = 1,
                        maxLines = 3,
                        enabled = !busy,
                        shape = shape,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (onScanBack != null && draft.kind != null) {
                        OutlinedButton(
                            onClick = onScanBack,
                            enabled = !busy,
                            shape = shape,
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                        ) {
                            Icon(Icons.Outlined.DocumentScanner, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Scan back of card")
                        }
                    }

                    if (!expiresOk) Text(
                        "Use MM/YY (e.g. 08/29) or YYYY-MM-DD.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                    error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                }

                // Action buttons: Delete (if editing) on left, Cancel & Save on right
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isEdit && onDelete != null) {
                        TextButton(onClick = onDelete, enabled = !busy) {
                            Text("Delete", color = colors.error)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
                        Button(
                            onClick = {
                                if (mmYyMatch != null) {
                                    val m = mmYyMatch.groupValues[1].toInt()
                                    val rawY = mmYyMatch.groupValues[2].toInt()
                                    val y = if (rawY < 100) 2000 + rawY else rawY
                                    val normalized = runCatching { YearMonth.of(y, m).atEndOfMonth().toString() }
                                        .getOrDefault(trimmedExpiry)
                                    onChange(draft.copy(expires = normalized))
                                }
                                onSave()
                            },
                            enabled = canSave,
                            shape = shape,
                        ) {
                            Text(if (busy) "Saving…" else "Save")
                        }
                    }
                }
            }
        }
    }
}
