package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.data.SubscriptionCandidate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale

// "u" (year), not "y" (year of era): with a default YEAR set below, "y" makes any year other than the current one
// fail with a field conflict, so 26 Aug 2027 or 26/08/27 were rejected while this year's dates worked.
private val dateInputPatterns = listOf(
    "d MMM uuuu", "d MMMM uuuu", "MMM d, uuuu", "MMMM d, uuuu", "MMM d uuuu", "MMMM d uuuu",
    "d/M/uuuu", "d-M-uuuu", "d.M.uuuu", "uuuu-M-d", "uuuu/M/d", "d/M/uu", "d-M-uu", "d MMM uu",
    "d MMM", "d MMMM", "MMM d", "MMMM d",
)

/**
 * Reads a date typed in almost any common way: 12 Oct 2026, 12/10/2026, 12-10-26, 2026-10-12, Oct 12, 12th October.
 * Day comes before month in numeric dates. A date without a year means its next occurrence.
 */
internal fun parseFlexibleDate(raw: String, today: LocalDate = LocalDate.now()): LocalDate? {
    val text = raw.trim().replace(Regex("(?<=\\d)(st|nd|rd|th)\\b", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s+"), " ").replace(" ,", ",").trim()
    if (text.isEmpty()) return null
    for (p in dateInputPatterns) {
        val formatter = DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p)
            .parseDefaulting(ChronoField.YEAR, today.year.toLong()).toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.SMART)
        val date = runCatching { LocalDate.parse(text, formatter) }.getOrNull() ?: continue
        return if (!p.contains('u') && date.isBefore(today)) date.plusYears(1) else date
    }
    return null
}

private val shownDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private fun epochOf(date: LocalDate): Long = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Calculate the first upcoming billing date from the original purchase date, without month-end drift. */
private fun calculateSubscriptionDate(purchaseDate: LocalDate, period: BillingPeriod, autoRenews: Boolean, today: LocalDate = LocalDate.now()): LocalDate {
    fun at(index: Long): LocalDate = when (period) {
        BillingPeriod.Weekly -> purchaseDate.plusWeeks(index)
        BillingPeriod.Monthly -> purchaseDate.plusMonths(index)
        BillingPeriod.Quarterly -> purchaseDate.plusMonths(3L * index)
        BillingPeriod.Yearly -> purchaseDate.plusYears(index)
    }
    if (!autoRenews) return at(1)
    var index = 1L
    var next = at(index)
    while (next.isBefore(today) && index < 5000L) {
        index++
        next = at(index)
    }
    return next
}

/**
 * Add or edit a subscription, on one screen with no scrolling: name, amount and currency, billing period,
 * and one date (auto-renews on it, or expires on it). Notes already saved are kept as they are.
 */
enum class SubscriptionScheduleType { AutoRenews, FreeTrial, Expires }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionReviewDialog(
    candidate: SubscriptionCandidate,
    busy: Boolean,
    error: String?,
    onSave: (SubscriptionCandidate) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Review subscription",
    confirmLabel: String = "Save subscription",
) {
    val colors = MaterialTheme.colorScheme
    val meta = remember(candidate) { SubscriptionMeta.parse(candidate.details) }
    var name by remember(candidate) { mutableStateOf(candidate.name) }
    var amount by remember(candidate) {
        mutableStateOf(candidate.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty())
    }
    var currency by remember(candidate) { mutableStateOf(candidate.currency ?: meta.currency) }
    var currencyMenu by remember { mutableStateOf(false) }
    var paymentMode by remember(candidate) { mutableStateOf(candidate.paymentMode ?: meta.paymentMode) }
    var modeMenu by remember { mutableStateOf(false) }
    var period by remember(candidate) { mutableStateOf(meta.period ?: BillingPeriod.Monthly) }
    var scheduleType by remember(candidate) {
        mutableStateOf(
            when {
                candidate.isFreeTrial || meta.isFreeTrial -> SubscriptionScheduleType.FreeTrial
                candidate.expiresAt != null && candidate.renewsAt == null -> SubscriptionScheduleType.Expires
                else -> SubscriptionScheduleType.AutoRenews
            }
        )
    }
    val savedPurchaseDate = remember(candidate) {
        Regex("(?m)^Purchase date: (\\d{4}-\\d{2}-\\d{2})$")
            .find(meta.notes)?.groupValues?.get(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    var dateText by remember(candidate) {
        mutableStateOf((savedPurchaseDate ?: (candidate.renewsAt ?: candidate.expiresAt)?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
        } ?: LocalDate.now()).format(shownDate))
    }
    var pickerOpen by remember { mutableStateOf(false) }

    val purchaseDate = parseFlexibleDate(dateText)
    val dateOk = purchaseDate != null
    val calculatedDate = purchaseDate?.let { calculateSubscriptionDate(it, period ?: BillingPeriod.Monthly, scheduleType == SubscriptionScheduleType.AutoRenews) }
    val amountOk = amount.isBlank() || amount.toDoubleOrNull()?.let { it.isFinite() && it >= 0 } == true
    val valid = name.isNotBlank() && amountOk && dateOk
    val shape = RoundedCornerShape(14.dp)

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(24.dp), color = colors.surface) {
            Column(
                Modifier.imePadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).background(colors.primary.copy(alpha = .14f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Autorenew, null, tint = colors.primary, modifier = Modifier.size(22.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Text(title, style = MaterialTheme.typography.titleLarge)
                }

                // Name.
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Service name, e.g. Netflix") },
                    singleLine = true,
                    enabled = !busy,
                    shape = shape,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Amount with currency.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        OutlinedButton(
                            onClick = { currencyMenu = true },
                            enabled = !busy,
                            shape = shape,
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.height(56.dp),
                        ) { Text(currency, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
                        RecallDropdownMenu(expanded = currencyMenu, onDismissRequest = { currencyMenu = false }) {
                            SubscriptionCurrencies.forEach { c ->
                                RecallMenuItem(c, { currency = c; currencyMenu = false }, selected = currency == c)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        placeholder = { Text("Amount") },
                        singleLine = true,
                        enabled = !busy,
                        isError = !amountOk,
                        shape = shape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }

                // How it is paid. Optional.
                Box(Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { modeMenu = true },
                        enabled = !busy,
                        shape = shape,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Text(
                            paymentMode?.let { "Paid via $it" } ?: "Payment mode (optional)",
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Start,
                        )
                    }
                    RecallDropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                        RecallMenuItem("Not set", { paymentMode = null; modeMenu = false }, selected = paymentMode == null)
                        SubscriptionMeta.paymentModes.forEach { m ->
                            RecallMenuItem(m, { paymentMode = m; modeMenu = false }, selected = paymentMode == m)
                        }
                    }
                }

                // Billing period, two per row so every label fits.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BillingPeriod.values().toList().chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { p ->
                                FilterChip(
                                    selected = period == p,
                                    onClick = { period = p },
                                    enabled = !busy,
                                    label = { Text(p.label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // The purchase date is the anchor; Recall calculates the renewal/expiry from the billing period.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = scheduleType == SubscriptionScheduleType.AutoRenews,
                        onClick = { scheduleType = SubscriptionScheduleType.AutoRenews },
                        enabled = !busy,
                        label = { Text("Auto-renews", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = scheduleType == SubscriptionScheduleType.FreeTrial,
                        onClick = { scheduleType = SubscriptionScheduleType.FreeTrial },
                        enabled = !busy,
                        label = { Text("Free trial", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = scheduleType == SubscriptionScheduleType.Expires,
                        onClick = { scheduleType = SubscriptionScheduleType.Expires },
                        enabled = !busy,
                        label = { Text("Expires", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    placeholder = { Text("Purchase date, e.g. 12 Oct 2026") },
                    singleLine = true,
                    enabled = !busy,
                    isError = !dateOk,
                    shape = shape,
                    trailingIcon = {
                        IconButton(onClick = { pickerOpen = true }, enabled = !busy) {
                            Icon(Icons.Outlined.CalendarMonth, "Pick a date")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                calculatedDate?.let { calculated ->
                    val dateLabel = when (scheduleType) {
                        SubscriptionScheduleType.AutoRenews -> "Next renewal"
                        SubscriptionScheduleType.FreeTrial -> "Free trial ends on"
                        SubscriptionScheduleType.Expires -> "Expires on"
                    }
                    Text(
                        "$dateLabel: ${calculated.format(shownDate)}",
                        color = colors.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }

                error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }

                // Actions.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val isTrial = scheduleType == SubscriptionScheduleType.FreeTrial
                            val isAuto = scheduleType == SubscriptionScheduleType.AutoRenews
                            onSave(
                                candidate.copy(
                                    name = name.trim(),
                                    details = SubscriptionMeta.compose(
                                        period, currency, paymentMode,
                                        buildList {
                                            addAll(meta.notes.lines().filterNot { it.startsWith("Purchase date:") || it.startsWith("Free trial:") })
                                            purchaseDate?.let { add("Purchase date: ${it}") }
                                        }.filter { it.isNotBlank() }.joinToString("\n"),
                                        isFreeTrial = isTrial,
                                    ),
                                    amount = amount.toDoubleOrNull(),
                                    renewsAt = calculatedDate?.takeIf { isAuto }?.let(::epochOf),
                                    expiresAt = calculatedDate?.takeIf { !isAuto }?.let(::epochOf),
                                    isFreeTrial = isTrial,
                                ),
                            )
                        },
                        enabled = valid && calculatedDate != null && !busy,
                        shape = shape,
                    ) { Text(if (busy) "Saving…" else confirmLabel, fontWeight = FontWeight.Medium) }
                }
            }
        }
    }

    if (pickerOpen) {
        // The calendar works in UTC midnight; convert both ways so the picked day is the day shown.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (purchaseDate ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        dateText = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().format(shownDate)
                    }
                    pickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickerOpen = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}
