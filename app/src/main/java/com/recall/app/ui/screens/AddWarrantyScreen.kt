package com.recall.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.data.WarrantyDraft
import com.recall.app.data.WarrantyMeta
import com.recall.app.ui.components.RecallDropdownMenu
import com.recall.app.ui.components.RecallMenuItem
import com.recall.app.ui.components.parseFlexibleDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BannerBg = Color(0xFF1B3B2A)
private val BannerText = Color(0xFF7BE0A5)
private val WarrantyCurrencies = listOf("₹", "$", "€", "£", "AED", "¥", "A$", "C$")
private val ShownWarrantyDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/**
 * Compact rounded "Add warranty" dialog styled to match SubscriptionReviewDialog.
 * [prefill] fills the fields from a pasted email or existing warranty and [initialAttachments] are files already picked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddWarrantyScreen(
    prefill: WarrantyMeta.Prefill?,
    initialAttachments: List<Uri>,
    onSave: (WarrantyDraft, List<Uri>) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Add warranty",
    saveLabel: String = "Save warranty",
    /** Edit mode: the saved reminder setting (null = off) and how many files are already saved. */
    editing: Boolean = false,
    initialRemindDays: Int? = null,
    savedFiles: Int = 0,
) {
    val colors = MaterialTheme.colorScheme
    var name by rememberSaveable { mutableStateOf(prefill?.name.orEmpty()) }
    var brand by rememberSaveable { mutableStateOf(prefill?.brand.orEmpty()) }
    var store by rememberSaveable { mutableStateOf(prefill?.store.orEmpty()) }
    var purchaseText by rememberSaveable {
        mutableStateOf((prefill?.purchaseDate ?: LocalDate.now()).format(ShownWarrantyDate))
    }
    var price by rememberSaveable {
        mutableStateOf(prefill?.price?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty())
    }
    var currency by rememberSaveable { mutableStateOf(prefill?.currency ?: "₹") }
    var currencyMenu by remember { mutableStateOf(false) }
    var months by rememberSaveable { mutableStateOf(prefill?.months ?: 12) }
    var serial by rememberSaveable { mutableStateOf(prefill?.serial.orEmpty()) }
    var remind by rememberSaveable { mutableStateOf(if (editing) initialRemindDays != null else true) }
    var remindDays by rememberSaveable { mutableStateOf(initialRemindDays ?: WarrantyMeta.DEFAULT_REMIND_DAYS) }
    var pickingDate by remember { mutableStateOf(false) }
    var customMonths by remember { mutableStateOf(false) }
    val attachments = remember { mutableStateListOf<Uri>().also { it.addAll(initialAttachments) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        attachments.addAll(uris.filter { it !in attachments })
    }

    val parsedPurchaseDate = remember(purchaseText) {
        parseFlexibleDate(purchaseText) ?: runCatching { LocalDate.parse(purchaseText) }.getOrNull()
    }
    val effectivePurchaseDate = parsedPurchaseDate ?: LocalDate.now()
    val dateOk = parsedPurchaseDate != null
    val end = effectivePurchaseDate.plusMonths(months.toLong())
    val isPreset = months in WarrantyMeta.periodPresets
    val priceOk = price.isBlank() || price.toDoubleOrNull()?.let { it.isFinite() && it >= 0 } == true
    val valid = name.isNotBlank() && priceOk && dateOk
    val shape = RoundedCornerShape(14.dp)

    // Period choices laid out in a neat 2-column grid matching SubscriptionReviewDialog.
    val periodItems: List<Pair<String, Int?>> = remember(months, isPreset) {
        WarrantyMeta.periodPresets.map { "$it months" to it } +
            listOf((if (isPreset) "Custom" else WarrantyMeta.periodText(months)) to null)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
        ) {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header matching SubscriptionReviewDialog
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(colors.primary.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.VerifiedUser, null, tint = colors.primary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(title, style = MaterialTheme.typography.titleLarge)
                }

                // Product name
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Product name, e.g. MacBook Air") },
                    singleLine = true,
                    shape = shape,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Brand & Store compact side-by-side
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        placeholder = { Text("Brand") },
                        singleLine = true,
                        shape = shape,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = store,
                        onValueChange = { store = it },
                        placeholder = { Text("Store") },
                        singleLine = true,
                        shape = shape,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Currency + Price row matching SubscriptionReviewDialog
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        OutlinedButton(
                            onClick = { currencyMenu = true },
                            shape = shape,
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.height(56.dp),
                        ) {
                            Text(currency, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        }
                        RecallDropdownMenu(expanded = currencyMenu, onDismissRequest = { currencyMenu = false }) {
                            WarrantyCurrencies.forEach { c ->
                                RecallMenuItem(c, { currency = c; currencyMenu = false }, selected = currency == c)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        placeholder = { Text("Price (optional)") },
                        singleLine = true,
                        isError = !priceOk,
                        shape = shape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Warranty period 2-column FilterChip grid
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    periodItems.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (label, presetMonths) ->
                                val selected = if (presetMonths != null) months == presetMonths else !isPreset
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (presetMonths != null) months = presetMonths else customMonths = true
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // Purchase date with calendar icon
                OutlinedTextField(
                    value = purchaseText,
                    onValueChange = { purchaseText = it },
                    placeholder = { Text("Purchase date, e.g. 12 Oct 2026") },
                    singleLine = true,
                    isError = !dateOk,
                    shape = shape,
                    trailingIcon = {
                        IconButton(onClick = { pickingDate = true }) {
                            Icon(Icons.Outlined.CalendarMonth, "Pick purchase date")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                // Live warranty end banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(BannerBg)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.EventAvailable, null, tint = BannerText, modifier = Modifier.size(18.dp))
                    val left = WarrantyMeta.leftText(end)
                    Text(
                        text = if (left.startsWith("Ends")) "Ends today"
                        else (if (end.isBefore(LocalDate.now())) "Ended " else "Ends on: ") +
                            end.format(ShownWarrantyDate) + " \u00B7 " + left,
                        color = BannerText,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Compact optional serial + bill attachment
                OutlinedTextField(
                    value = serial,
                    onValueChange = { serial = it },
                    placeholder = { Text("Serial or IMEI (optional)") },
                    singleLine = true,
                    shape = shape,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                )

                Surface(
                    onClick = { picker.launch(arrayOf("application/pdf", "image/*")) },
                    shape = shape,
                    color = colors.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.AttachFile, null, tint = colors.primary, modifier = Modifier.size(19.dp))
                        Text(
                            text = "Bill & warranty card",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = when {
                                attachments.isNotEmpty() -> if (savedFiles > 0) "+${attachments.size} new" else "${attachments.size} attached"
                                savedFiles > 0 -> "$savedFiles saved"
                                else -> "Attach"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                        )
                    }
                }

                attachments.toList().forEachIndexed { i, uri ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Attachment ${i + 1}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { attachments.remove(uri) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Outlined.Close, "Remove attachment ${i + 1}", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Compact reminder row
                Surface(
                    shape = shape,
                    color = colors.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.NotificationsActive, null, tint = colors.primary, modifier = Modifier.size(19.dp))
                        Text(
                            text = "Remind $remindDays days before",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    val list = WarrantyMeta.reminderChoices
                                    remindDays = list[(list.indexOf(remindDays) + 1).mod(list.size)]
                                },
                        )
                        Switch(checked = remind, onCheckedChange = { remind = it })
                    }
                }

                // Bottom-right Cancel + Save warranty actions matching SubscriptionReviewDialog
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                WarrantyDraft(
                                    name = name.trim(),
                                    brand = brand,
                                    store = store,
                                    category = WarrantyMeta.guessCategory(name.trim()),
                                    purchaseDate = effectivePurchaseDate,
                                    price = price.toDoubleOrNull(),
                                    months = months,
                                    serial = serial,
                                    support = "",
                                    remindDays = if (remind) remindDays else null,
                                    currency = currency,
                                ),
                                attachments.toList(),
                            )
                        },
                        enabled = valid,
                        shape = shape,
                    ) {
                        Text(saveLabel, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (pickingDate) {
        PastDatePickerDialog(
            initial = effectivePurchaseDate,
            onPick = { purchaseText = it.format(ShownWarrantyDate) },
            onDismiss = { pickingDate = false },
        )
    }
    if (customMonths) {
        CustomMonthsDialog(
            current = months,
            onPick = { months = it },
            onDismiss = { customMonths = false },
        )
    }
}

/** Purchase dates are in the past, so unlike the reminder picker this one only allows today and earlier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDatePickerDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    fun utcMillis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = utcMillis(initial),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= utcMillis(today)
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK", color = c.primary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.onSurface) } },
    ) { DatePicker(state = state) }
}

@Composable
private fun CustomMonthsDialog(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in 1..120 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Warranty period") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(3) },
                singleLine = true,
                label = { Text("Months (1 to 120)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { value?.let(onPick); onDismiss() }, enabled = value != null) { Text("Set") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
