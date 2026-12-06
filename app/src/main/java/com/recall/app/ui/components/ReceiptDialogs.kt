package com.recall.app.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.recall.app.data.ReceiptDetails
import com.recall.app.data.ReceiptGuess
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.ui.theme.RecallCategory
import java.io.File
import java.util.Locale
import kotlin.math.roundToLong

private fun amountField(amount: Double?): String = when {
    amount == null -> ""
    amount % 1.0 == 0.0 -> amount.toLong().toString()
    else -> String.format(Locale.ENGLISH, "%.2f", amount)
}

/** Keeps digits and a single dot, with at most two decimals. */
private fun cleanAmount(raw: String): String {
    var dot = false
    val out = StringBuilder()
    for (c in raw) {
        if (c.isDigit()) out.append(c)
        else if (c == '.' && !dot) {
            dot = true
            out.append(c)
        }
    }
    val s = out.toString()
    val i = s.indexOf('.')
    return if (i >= 0 && s.length - i > 3) s.substring(0, i + 3) else s.take(10)
}

private fun paise(text: String): Long? = text.toDoubleOrNull()?.takeIf { it > 0 }?.let { (it * 100).roundToLong() }

private fun money(paise: Long, currency: String = "₹"): String = receiptAmountText(paise / 100.0, currency)

@Composable
internal fun CurrencySelectorPrefix(
    currency: String,
    onCurrencyChange: (String) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { menuOpen = true }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            Text(
                currency,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = RecallCategory.Receipts.tint,
            )
            Icon(
                Icons.Outlined.ArrowDropDown,
                contentDescription = "Select currency",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RecallDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            ReceiptCurrencies.forEach { (sym, label) ->
                RecallMenuItem(
                    label,
                    {
                        onCurrencyChange(sym)
                        menuOpen = false
                    },
                    selected = currency == sym,
                )
            }
        }
    }
}

/** Sets or clears the amount shown on a receipt. [onSave] gets null when the amount is cleared. */
@Composable
fun ReceiptAmountDialog(
    title: String,
    current: Double?,
    initialCurrency: String = "₹",
    onSave: (Double?, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var currency by rememberSaveable { mutableStateOf(initialCurrency) }
    var text by rememberSaveable { mutableStateOf(amountField(current)) }
    val value = text.toDoubleOrNull()?.takeIf { it > 0 }
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLow,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Receipt amount", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = cleanAmount(it) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    prefix = { CurrencySelectorPrefix(currency) { currency = it } },
                    label = { Text("Total paid") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = value != null,
                onClick = { onSave(value, currency) },
                shape = RoundedCornerShape(50),
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (current != null) TextButton(onClick = { onSave(null, currency) }) { Text("Remove", color = colors.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun ReceiptAmountDialog(title: String, current: Double?, onSave: (Double?) -> Unit, onDismiss: () -> Unit) {
    ReceiptAmountDialog(title, current, "₹", { amt, _ -> onSave(amt) }, onDismiss)
}

/**
 * Splits a receipt's total equally between people. Uneven totals are shared out to the paisa/cent,
 * so the amounts always add up.
 */
@Composable
fun SplitBillDialog(
    title: String,
    savedAmount: Double?,
    currency: String = "₹",
    onSaveAmount: (Double, String) -> Unit,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedCurrency by rememberSaveable { mutableStateOf(currency) }
    var totalText by rememberSaveable { mutableStateOf(amountField(savedAmount)) }
    var peopleText by rememberSaveable { mutableStateOf("2") }
    val people = peopleText.toIntOrNull()?.takeIf { it in 2..999 }
    val colors = MaterialTheme.colorScheme
    val tint = RecallCategory.Receipts.tint
    val total = paise(totalText)
    val breakdown: String? = if (total == null || people == null) null else splitAmountText(total, people, selectedCurrency)
    val edited = total != null && (savedAmount == null || paise(amountField(savedAmount)) != total || selectedCurrency != currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLow,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Split bill", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = cleanAmount(it) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    prefix = { CurrencySelectorPrefix(selectedCurrency) { selectedCurrency = it } },
                    label = { Text("Total") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = peopleText,
                    onValueChange = { peopleText = it.filter(Char::isDigit).take(3) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Number of people") },
                    isError = peopleText.isNotEmpty() && people == null,
                    supportingText = { if (peopleText.isNotEmpty() && people == null) Text("Enter 2 or more") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceContainerHigh,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        breakdown ?: "Enter the total and number of people to see each share",
                        style = if (breakdown != null) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall,
                        color = if (breakdown != null) tint else colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
                if (edited && total != null) {
                    TextButton(onClick = { onSaveAmount(total / 100.0, selectedCurrency) }) {
                        Text("Save ${money(total, selectedCurrency)} on this receipt", color = tint)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = total != null && breakdown != null && people != null,
                onClick = {
                    onShare("Split bill: $title\nTotal ${money(total ?: 0, selectedCurrency)} between ${people ?: 0} people\n$breakdown")
                },
                shape = RoundedCornerShape(50),
            ) { Text("Share split") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
fun SplitBillDialog(
    title: String,
    savedAmount: Double?,
    onSaveAmount: (Double) -> Unit,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    SplitBillDialog(title, savedAmount, "₹", { amt, _ -> onSaveAmount(amt) }, onShare, onDismiss)
}

/** "₹500 each", or "₹333.34 × 2 · ₹333.33 × 1" when the total does not divide evenly. */
private fun splitAmountText(totalPaise: Long?, people: Int, currency: String = "₹"): String? {
    if (totalPaise == null) return null
    val base = totalPaise / people
    val extra = (totalPaise % people).toInt()
    return if (extra == 0) "${money(base, currency)} each" else "${money(base + 1, currency)} × $extra · ${money(base, currency)} × ${people - extra}"
}

/**
 * Redesigned Material You Expressive Add / Edit Receipt dialog.
 * Supports camera/gallery/PDF attachment, smart on-device OCR extraction (merchant, total,
 * currency, date, category, payment method), structured fields, return/warranty date,
 * and optional bill split.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddReceiptDialog(
    imageUri: Uri?,
    onSave: (title: String, amount: Double?, note: String?) -> Unit,
    onCancel: () -> Unit,
    detect: (suspend (Uri) -> ReceiptGuess?)? = null,
    onPickGallery: (() -> Unit)? = null,
    onPickFile: (() -> Unit)? = null,
    onClickImage: (() -> Unit)? = null,
    onRemoveImage: (() -> Unit)? = null,
    editingReceipt: KnowledgeEntity? = null,
    onSaveStructured: ((title: String, amount: Double?, note: String?, extractedText: String?, returnUntilMillis: Long?) -> Unit)? = null,
) {
    val isEdit = editingReceipt != null
    val initialDetails = remember(editingReceipt?.id) {
        editingReceipt?.let { ReceiptMeta.parse(it.note, it.title, it.createdAt, it.expiresAt) }
    }
    val written = imageUri == null && !isEdit

    var title by rememberSaveable(editingReceipt?.id) { mutableStateOf(editingReceipt?.title.orEmpty()) }
    var totalText by rememberSaveable(editingReceipt?.id) { mutableStateOf(amountField(editingReceipt?.amount)) }
    var currency by rememberSaveable(editingReceipt?.id) { mutableStateOf(initialDetails?.currency ?: "₹") }
    var category by rememberSaveable(editingReceipt?.id) { mutableStateOf(initialDetails?.category) }
    var paymentMethod by rememberSaveable(editingReceipt?.id) { mutableStateOf(initialDetails?.paymentMethod) }
    var purchaseDateMillis by rememberSaveable(editingReceipt?.id) {
        mutableStateOf(initialDetails?.purchaseDateMillis ?: System.currentTimeMillis())
    }
    var returnUntilMillis by rememberSaveable(editingReceipt?.id) { mutableStateOf(initialDetails?.returnUntilMillis) }
    var details by rememberSaveable(editingReceipt?.id) { mutableStateOf(initialDetails?.userNote.orEmpty()) }
    var extractedText by rememberSaveable(editingReceipt?.id) { mutableStateOf(editingReceipt?.extractedText) }

    var split by rememberSaveable { mutableStateOf(false) }
    var peopleText by rememberSaveable { mutableStateOf("2") }
    var reading by remember { mutableStateOf(false) }
    var autoFilledSummary by rememberSaveable { mutableStateOf<String?>(null) }

    var showPurchaseDatePicker by remember { mutableStateOf(false) }
    var showReturnDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(imageUri) {
        if (imageUri != null && detect != null && !isEdit) {
            reading = true
            val guess = runCatching { detect(imageUri) }.getOrNull()
            if (guess != null) {
                val detectedFields = mutableListOf<String>()
                if (title.isBlank() && !guess.name.isNullOrBlank()) {
                    title = guess.name.take(80)
                    detectedFields += "store"
                }
                if (totalText.isBlank() && guess.total != null) {
                    totalText = amountField(guess.total)
                    detectedFields += "total"
                }
                if (guess.currency != null) {
                    currency = guess.currency
                }
                if (guess.purchaseDateMillis != null) {
                    purchaseDateMillis = guess.purchaseDateMillis
                    detectedFields += "date"
                }
                if (category == null && guess.category != null) {
                    category = guess.category
                    detectedFields += "category"
                }
                if (paymentMethod == null && guess.paymentMethod != null) {
                    paymentMethod = guess.paymentMethod
                    detectedFields += "payment"
                }
                if (!guess.extractedText.isNullOrBlank()) {
                    extractedText = guess.extractedText
                }
                if (detectedFields.isNotEmpty()) {
                    autoFilledSummary = "Auto-filled ${detectedFields.joinToString(", ")} from scan"
                }
            }
            reading = false
        } else {
            reading = false
        }
    }

    val colors = MaterialTheme.colorScheme
    val tint = RecallCategory.Receipts.tint
    val total = paise(totalText)
    val people = peopleText.toIntOrNull()?.takeIf { it in 2..999 }
    val each = if (people != null) splitAmountText(total, people, currency) else null
    val fieldShape = RoundedCornerShape(16.dp)
    val canSave = !written || title.isNotBlank() || total != null || details.isNotBlank()
    val hasAttachmentActions = !isEdit && (onPickGallery != null || onPickFile != null || onClickImage != null)

    if (showPurchaseDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = purchaseDateMillis)
        DatePickerDialog(
            onDismissRequest = { showPurchaseDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { purchaseDateMillis = it }
                    showPurchaseDatePicker = false
                }) { Text("Set date") }
            },
            dismissButton = { TextButton(onClick = { showPurchaseDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    if (showReturnDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = returnUntilMillis ?: (purchaseDateMillis + 30L * 86_400_000L))
        DatePickerDialog(
            onDismissRequest = { showReturnDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    returnUntilMillis = state.selectedDateMillis
                    showReturnDatePicker = false
                }) { Text("Set deadline") }
            },
            dismissButton = {
                Row {
                    if (returnUntilMillis != null) {
                        TextButton(onClick = {
                            returnUntilMillis = null
                            showReturnDatePicker = false
                        }) { Text("Clear", color = colors.error) }
                    }
                    TextButton(onClick = { showReturnDatePicker = false }) { Text("Cancel") }
                }
            },
        ) { DatePicker(state = state) }
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(max = 740.dp),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerLow,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF102822)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.ReceiptLong, null, tint = tint, modifier = Modifier.size(22.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isEdit -> "Edit receipt"
                                written -> "New receipt"
                                else -> "Save receipt"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = when {
                                isEdit -> "Update store, amount, category, or return date"
                                written -> "Enter details or attach a bill photo / PDF"
                                else -> "Review auto-detected details before saving"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .clickable(onClick = onCancel),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Close, "Close", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }

                if (imageUri != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = "Receipt image preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (onRemoveImage != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xCC070B11))
                                    .clickable(onClick = onRemoveImage),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.Close, "Remove attachment", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (reading) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceContainer)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = tint)
                            Text("Scanning bill on-device…", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    } else if (autoFilledSummary != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF102822))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, null, tint = tint, modifier = Modifier.size(16.dp))
                            Text(autoFilledSummary!!, style = MaterialTheme.typography.bodySmall, color = tint)
                        }
                    }
                } else if (hasAttachmentActions) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Attach receipt (optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            onClickImage?.let { click ->
                                ReceiptAttachmentActionPill(
                                    icon = Icons.Outlined.PhotoCamera,
                                    label = "Scan",
                                    accent = tint,
                                    onClick = click,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            onPickGallery?.let { pick ->
                                ReceiptAttachmentActionPill(
                                    icon = Icons.Outlined.PhotoLibrary,
                                    label = "Gallery",
                                    accent = Color(0xFF9BB8FF),
                                    onClick = pick,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            onPickFile?.let { pick ->
                                ReceiptAttachmentActionPill(
                                    icon = Icons.Outlined.FolderOpen,
                                    label = "PDF / File",
                                    accent = Color(0xFFE7A8FF),
                                    onClick = pick,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    singleLine = true,
                    shape = fieldShape,
                    leadingIcon = { Icon(Icons.Outlined.Storefront, null, tint = colors.onSurfaceVariant) },
                    label = { Text("Merchant / Store") },
                    placeholder = { Text("e.g. Starbucks, Apple Store") },
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = cleanAmount(it) },
                    singleLine = true,
                    shape = fieldShape,
                    prefix = { CurrencySelectorPrefix(currency) { currency = it } },
                    label = { Text("Total amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )

                // Category selector chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.recall.app.data.ReceiptMeta.categories.forEach { cat ->
                            val selected = category == cat
                            val catStyle = receiptCategoryStyle(cat)
                            Surface(
                                onClick = { category = if (selected) null else cat },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) catStyle.accent else colors.surfaceContainerHigh,
                                contentColor = if (selected) Color(0xFF071115) else colors.onSurfaceVariant,
                                tonalElevation = 0.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(catStyle.icon, null, modifier = Modifier.size(15.dp))
                                    Text(
                                        cat.substringBefore(" &"),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                // Payment method selector chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Paid with", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.recall.app.data.ReceiptMeta.paymentMethods.forEach { method ->
                            val selected = paymentMethod == method
                            Surface(
                                onClick = { paymentMethod = if (selected) null else method },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                                contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                tonalElevation = 0.dp,
                            ) {
                                Text(
                                    method,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                // Purchase Date & Optional Return/Warranty Date
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = { showPurchaseDatePicker = true },
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceContainerHigh,
                        tonalElevation = 0.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.CalendarToday, null, tint = tint, modifier = Modifier.size(16.dp))
                            Column {
                                Text("Purchased", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                Text(
                                    receiptDateText(purchaseDateMillis),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = { showReturnDatePicker = true },
                        shape = RoundedCornerShape(16.dp),
                        color = if (returnUntilMillis != null) Color(0xFF231F10) else colors.surfaceContainerHigh,
                        tonalElevation = 0.dp,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Outlined.VerifiedUser,
                                null,
                                tint = if (returnUntilMillis != null) Color(0xFFFFD670) else colors.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Column {
                                Text("Return / Warranty", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                Text(
                                    returnUntilMillis?.let(::receiptDateText) ?: "Optional",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (returnUntilMillis != null) Color(0xFFFFD670) else colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(2000) },
                    shape = fieldShape,
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("Items bought, order ID, warranty notes…") },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!isEdit) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.surfaceContainerHigh)
                            .clickable { split = !split }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF102822)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Groups, null, tint = tint, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Split this bill", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            Text("Include per-person share in notes", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Switch(checked = split, onCheckedChange = { split = it })
                    }
                    if (split) {
                        OutlinedTextField(
                            value = peopleText,
                            onValueChange = { peopleText = it.filter(Char::isDigit).take(3) },
                            singleLine = true,
                            shape = fieldShape,
                            label = { Text("How many people?") },
                            isError = peopleText.isNotEmpty() && people == null,
                            supportingText = { if (peopleText.isNotEmpty() && people == null) Text("Enter 2 or more") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            each ?: "Enter the total to see each share.",
                            style = if (each != null) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall,
                            color = if (each != null) tint else colors.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = onCancel,
                        shape = RoundedCornerShape(50),
                        color = colors.surfaceContainerHigh,
                        contentColor = colors.onSurface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.weight(1f).height(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Cancel", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                    Button(
                        enabled = canSave,
                        onClick = {
                            val splitLine = if (!isEdit && split && total != null && people != null) {
                                "Split between $people people · ${splitAmountText(total, people, currency)}"
                            } else null
                            val mergedUserNote = listOfNotNull(details.trim().ifBlank { null }, splitLine).joinToString("\n")
                            val cleanTitle = title.trim().ifBlank { "Receipt" }
                            val composedNote = ReceiptMeta.compose(
                                ReceiptDetails(
                                    merchant = cleanTitle,
                                    currency = currency,
                                    category = category,
                                    paymentMethod = paymentMethod,
                                    purchaseDateMillis = purchaseDateMillis,
                                    returnUntilMillis = returnUntilMillis,
                                    userNote = mergedUserNote,
                                ),
                            )
                            val finalAmount = total?.let { it / 100.0 }
                            if (onSaveStructured != null) {
                                onSaveStructured(cleanTitle, finalAmount, composedNote, extractedText, returnUntilMillis)
                            } else {
                                onSave(cleanTitle, finalAmount, composedNote)
                            }
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = tint, contentColor = Color(0xFF052019)),
                        modifier = Modifier.weight(1f).height(46.dp),
                    ) {
                        Text(if (isEdit) "Save changes" else "Save receipt", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptAttachmentActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(19.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Full Material You Expressive receipt detail sheet/dialog showing attachment preview
 * (image zoom or PDF/file launcher), structured metadata tiles, notes, OCR text, and actions.
 */
@Composable
fun ReceiptDetailDialog(
    receipt: KnowledgeEntity,
    file: File?,
    isImage: Boolean,
    onOpenAttachment: () -> Unit,
    onEdit: () -> Unit,
    onSplit: () -> Unit,
    onShare: () -> Unit,
    onCopy: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val details = remember(receipt.id, receipt.note, receipt.title, receipt.createdAt, receipt.expiresAt) {
        ReceiptMeta.parse(receipt.note, receipt.title, receipt.createdAt, receipt.expiresAt)
    }
    val style = remember(details.category) { receiptCategoryStyle(details.category) }
    val returnBadge = remember(details.returnUntilMillis) { receiptReturnBadge(details.returnUntilMillis) }
    var showOcr by remember { mutableStateOf(false) }

    val copySummary = remember(receipt, details) {
        buildList {
            add(receipt.title.ifBlank { "Receipt" })
            receipt.amount?.let { add("Total: ${receiptAmountText(it, details.currency)}") }
            details.purchaseDateMillis?.let { add("Date: ${receiptDateText(it)}") }
            details.category?.let { add("Category: $it") }
            details.paymentMethod?.let { add("Paid with: $it") }
            details.returnUntilMillis?.let { add("Return / Warranty by: ${receiptDateText(it)}") }
            details.userNote.takeIf { it.isNotBlank() }?.let { add("\n$it") }
        }.joinToString("\n")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true, usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(max = 740.dp),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerLow,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(style.container),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(style.icon, null, tint = style.accent, modifier = Modifier.size(24.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = receipt.title.ifBlank { "Receipt" },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = listOfNotNull(
                            details.category,
                            details.purchaseDateMillis?.let(::receiptDateText),
                        ).joinToString(" · ")
                        if (subtitle.isNotBlank()) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Close, "Close", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }

                // Amount hero card
                if (receipt.amount != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(style.container, colors.surfaceContainer)))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("TOTAL PAID", style = MaterialTheme.typography.labelSmall, color = style.accent)
                                Text(
                                    text = receiptAmountText(receipt.amount, details.currency),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFF3F8F6),
                                )
                            }
                            if (details.paymentMethod != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF0A1118),
                                    tonalElevation = 0.dp,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(Icons.Outlined.Payments, null, tint = style.accent, modifier = Modifier.size(15.dp))
                                        Text(
                                            details.paymentMethod,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Attachment preview (Image or PDF/File)
                if (file?.isFile == true) {
                    if (isImage) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(colors.surfaceContainerHigh)
                                .clickable(onClick = onOpenAttachment),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = file,
                                contentDescription = "Receipt attachment",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xCC070B11),
                                tonalElevation = 0.dp,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Outlined.OpenInFull, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Text("View full", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                    } else {
                        Surface(
                            onClick = onOpenAttachment,
                            shape = RoundedCornerShape(18.dp),
                            color = colors.surfaceContainerHigh,
                            tonalElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(style.container),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.Description, null, tint = style.accent, modifier = Modifier.size(20.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${file.extension.uppercase().ifBlank { "Document" }} Receipt File",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text("Tap to open in Recall viewer", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                                Icon(Icons.Outlined.OpenInFull, null, tint = style.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Return / Warranty window banner
                if (returnBadge != null) {
                    val (badgeText, active) = returnBadge
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) Color(0xFF231F10) else colors.surfaceContainerHigh)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Outlined.VerifiedUser,
                            null,
                            tint = if (active) Color(0xFFFFD670) else colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Column {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) Color(0xFFFFD670) else colors.onSurfaceVariant,
                            )
                            details.returnUntilMillis?.let {
                                Text(
                                    "Deadline: ${receiptDateText(it)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // User notes
                if (details.userNote.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surfaceContainer,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Notes", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            SelectionContainer {
                                Text(details.userNote, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                            }
                        }
                    }
                }

                // Collapsible OCR text preview when available
                if (!receipt.extractedText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surfaceContainer,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showOcr = !showOcr },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "Scanned receipt text",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurface,
                                )
                                Icon(
                                    if (showOcr) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                )
                            }
                            AnimatedVisibility(visible = showOcr) {
                                Column(
                                    modifier = Modifier.padding(top = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SelectionContainer {
                                        Text(
                                            receipt.extractedText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = { onCopy(receipt.extractedText) }) {
                                        Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy scanned text")
                                    }
                                }
                            }
                        }
                    }
                }

                // Action grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReceiptDetailActionButton(
                        icon = Icons.Outlined.Edit,
                        label = "Edit",
                        accent = style.accent,
                        onClick = onEdit,
                        modifier = Modifier.weight(1f),
                    )
                    ReceiptDetailActionButton(
                        icon = Icons.Outlined.Groups,
                        label = "Split",
                        accent = Color(0xFF9BB8FF),
                        onClick = onSplit,
                        modifier = Modifier.weight(1f),
                    )
                    ReceiptDetailActionButton(
                        icon = Icons.Outlined.Share,
                        label = "Share",
                        accent = Color(0xFFE7A8FF),
                        onClick = onShare,
                        modifier = Modifier.weight(1f),
                    )
                    ReceiptDetailActionButton(
                        icon = Icons.Outlined.ContentCopy,
                        label = "Copy",
                        accent = Color(0xFFFFD670),
                        onClick = { onCopy(copySummary) },
                        modifier = Modifier.weight(1f),
                    )
                }

                Surface(
                    onClick = onDelete,
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF281216),
                    contentColor = Color(0xFFFF8E9E),
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Delete, null, modifier = Modifier.size(17.dp))
                        Text("Move to Bin", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptDetailActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(19.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
        }
    }
}

/** Opens a receipt that has no image (kept for backward compatibility with existing callers). */
@Composable
fun ReceiptTextDialog(title: String, amount: Double?, note: String?, onSplit: () -> Unit, onCopy: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val details = remember(note, title) { ReceiptMeta.parse(note, title) }
    val body = listOfNotNull(
        title.ifBlank { null },
        amount?.let { "Total ${receiptAmountText(it, details.currency)}" },
        details.userNote.ifBlank { null },
    ).joinToString("\n")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerLow,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title.ifBlank { "Receipt" }, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (amount != null) {
                    Text(
                        receiptAmountText(amount, details.currency),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = RecallCategory.Receipts.tint,
                    )
                }
                if (details.userNote.isNotBlank()) {
                    SelectionContainer { Text(details.userNote, style = MaterialTheme.typography.bodyLarge) }
                } else {
                    Text("No details were added.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Button(onClick = onSplit, shape = RoundedCornerShape(50)) { Text("Split bill") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onCopy(body) }) { Text("Copy") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}
