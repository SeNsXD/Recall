package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.local.KnowledgeEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

internal val CardTop = Color(0xFF5B4BD6)
internal val CardBottom = Color(0xFF2E2A7A)

/** How often a subscription bills. [unit] is what the price card prints after the amount ("₹499 / month"). */
internal enum class BillingPeriod(val label: String, val unit: String, val pattern: Regex) {
    Weekly("Weekly", "week", Regex("\\b(weekly|per week|every week)\\b|/\\s*(wk|week)\\b", RegexOption.IGNORE_CASE)),
    Monthly("Monthly", "month", Regex("\\b(monthly|per month|every month)\\b|/\\s*(mo|month)\\b", RegexOption.IGNORE_CASE)),
    Quarterly("Quarterly", "quarter", Regex("\\b(quarterly|every 3 months|3 months)\\b", RegexOption.IGNORE_CASE)),
    Yearly("Yearly", "year", Regex("\\b(yearly|annual|annually|per year|every year|12 months)\\b|/\\s*(yr|year)\\b", RegexOption.IGNORE_CASE)),
}

internal val SubscriptionCurrencies = listOf("₹", "$", "€", "£", "¥")

/**
 * Billing period and currency live in the subscription's notes, so no database change is needed.
 * The editor writes them as a first line such as "Billed monthly in ₹"; older notes are searched for the same words.
 */
internal object SubscriptionMeta {
    /** Payment methods offered in the editor. */
    val paymentModes = listOf("UPI", "Credit card", "Debit card", "Visa", "Mastercard", "American Express", "Net banking", "Google Pay", "Apple Pay", "Amazon Pay", "PhonePe", "Paytm", "PayPal", "Bank transfer", "Other")

    // "Billed monthly in ₹ · UPI" on the first line of the notes. Older notes have no " · mode" part.
    private val line = Regex("^Billed(?: (weekly|monthly|quarterly|yearly))? in ([₹$€£¥])(?: · (.+))?$", RegexOption.IGNORE_CASE)

    class Parsed(val period: BillingPeriod?, val currency: String, val paymentMode: String?, val notes: String, val isFreeTrial: Boolean = false)

    fun parse(note: String?): Parsed {
        val text = note.orEmpty().trim()
        val isFreeTrial = Regex("(?m)^(?:Free trial(: true)?|Type: Free trial)$", RegexOption.IGNORE_CASE).containsMatchIn(text) ||
            Regex("\\bfree trial\\b", RegexOption.IGNORE_CASE).containsMatchIn(text.lineSequence().firstOrNull().orEmpty())
        val first = text.lineSequence().firstOrNull()?.trim().orEmpty()
        val m = line.matchEntire(first)
        if (m != null) {
            val period = m.groupValues[1].takeIf { it.isNotEmpty() }?.let { w -> BillingPeriod.values().first { it.label.equals(w, ignoreCase = true) } }
            val mode = m.groupValues[3].trim().takeIf { it.isNotEmpty() }
            return Parsed(period, m.groupValues[2], mode, text.lines().drop(1).joinToString("\n").trim(), isFreeTrial)
        }
        val period = BillingPeriod.values().firstOrNull { it.pattern.containsMatchIn(text) }
        val currency = text.firstOrNull { it in "₹$€£¥" }?.toString() ?: "₹"
        return Parsed(period, currency, null, text, isFreeTrial)
    }

    fun compose(period: BillingPeriod?, currency: String, paymentMode: String?, notes: String, isFreeTrial: Boolean = false): String {
        val cleanNotes = notes.lines().filterNot { it.trim().equals("Free trial: true", ignoreCase = true) || it.trim().equals("Free trial", ignoreCase = true) }.joinToString("\n").trim()
        val body = if (isFreeTrial) {
            if (cleanNotes.isEmpty()) "Free trial: true" else "Free trial: true\n$cleanNotes"
        } else cleanNotes
        if (period == null && currency == "₹" && paymentMode == null && !isFreeTrial) return body
        val head = "Billed" + (period?.let { " " + it.label.lowercase(Locale.ENGLISH) } ?: "") +
            " in $currency" + (paymentMode?.let { " · $it" } ?: "")
        return if (body.isEmpty()) head else "$head\n$body"
    }
}

internal fun subscriptionPriceText(amount: Double): String =
    if (amount % 1.0 == 0.0) String.format(Locale.ENGLISH, "%,d", amount.toLong()) else String.format(Locale.ENGLISH, "%,.2f", amount)

private val DateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
private val ShortDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/**
 * A subscription drawn like a bank card, with only what matters: the title, the amount, the renewal or expiry date and
 * the days left, plus the plan and how it is paid. Tapping the card opens its details, where Edit lives. [compact] is the Grid version.
 */
@Composable
fun SubscriptionCard(
    sub: KnowledgeEntity,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val shape = RoundedCornerShape(if (compact) 16.dp else 18.dp)
    val pad = if (compact) 14.dp else 18.dp
    val details = remember(sub.id, sub.title, sub.note, sub.amount, sub.renewsAt, sub.expiresAt) { SubscriptionDetails.of(sub) }
    val brand = remember(sub.title) { brandFor(sub.title) }

    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(brand?.top ?: CardTop, brand?.bottom ?: CardBottom)))
            .clickable(onClick = onOpen)
            .heightIn(min = if (compact) 130.dp else 150.dp)
            .padding(pad),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Brand icon and title.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
            SubscriptionIcon(brand, if (compact) 30.dp else 36.dp)
            Text(
                sub.title, color = Color.White, fontSize = if (compact) 14.sp else 17.sp, fontWeight = FontWeight.Medium,
                maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.size(if (compact) 8.dp else 12.dp))

        Box(Modifier.fillMaxWidth()) {
        Column {
            // Amount.
            if (details.price != null) Text(
                buildAnnotatedString {
                    append(details.price)
                    details.perUnit?.let { withStyle(SpanStyle(fontSize = if (compact) 11.sp else 14.sp, color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.Normal)) { append(" / $it") } }
                },
                color = Color.White, fontSize = if (compact) 20.sp else 28.sp, fontWeight = FontWeight.Medium, letterSpacing = .5.sp, maxLines = 1,
            ) else Text("No amount", color = Color.White.copy(alpha = .7f), fontSize = if (compact) 13.sp else 15.sp)
            // Plan and how it is paid, e.g. "Student plan · Paid via UPI".
            val planLine = listOfNotNull(
                details.plan?.let { if (compact) it else "$it plan" },
                details.payment?.let { if (compact) it else "Paid via $it" },
            ).joinToString(" · ")
            if (planLine.isNotEmpty()) {
                Spacer(Modifier.size(2.dp))
                Text(planLine, color = Color.White.copy(alpha = .8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.size(if (compact) 6.dp else 8.dp))
            // Renews / Expires date and days left.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (compact) details.dateLineShort else details.dateLine) ?: "No date set",
                    color = Color.White.copy(alpha = .85f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // An ended subscription shows the Expired stamp instead of "N days ago".
                details.daysLine?.takeIf { !details.ended }?.let {
                    Spacer(Modifier.size(8.dp))
                    Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                        modifier = Modifier.background(Color.White.copy(alpha = .2f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
        }
        if (details.ended) ExpiredStamp(Modifier.align(Alignment.TopEnd).offset(y = if (compact) (-6).dp else (-10).dp), compact = compact)
        }
    }
}

/** Everything the card prints, worked out from the saved item. */
/**
 * The next renewal on or after [today] for a subscription that renews every [period] (monthly when the plan names none):
 * 22 Oct monthly seen on 23 Oct is 22 Nov. Counted from the saved date each time, so a 31st never drifts to the 28th.
 */
internal fun nextRenewalDate(from: LocalDate, period: BillingPeriod?, today: LocalDate): LocalDate {
    if (!from.isBefore(today)) return from
    fun at(n: Long): LocalDate = when (period ?: BillingPeriod.Monthly) {
        BillingPeriod.Weekly -> from.plusWeeks(n)
        BillingPeriod.Monthly -> from.plusMonths(n)
        BillingPeriod.Quarterly -> from.plusMonths(3 * n)
        BillingPeriod.Yearly -> from.plusYears(n)
    }
    var n = 1L
    var next = at(n)
    while (next.isBefore(today) && n < 5000) { n++; next = at(n) }
    return next
}

internal class SubscriptionDetails(
    val price: String?,
    val perUnit: String?,
    val dateLine: String?,
    val dateLineShort: String?,
    val daysLine: String?,
    val plan: String? = null,
    val payment: String? = null,
    /** A subscription that does not auto-renew and whose end date has passed. Auto-renewing ones are left alone. */
    val ended: Boolean = false,
) {
    companion object {
        fun of(sub: KnowledgeEntity, today: LocalDate = LocalDate.now()): SubscriptionDetails {
            val meta = SubscriptionMeta.parse(sub.note)
            val price = sub.amount?.let { meta.currency + subscriptionPriceText(it) }
            val renewing = sub.renewsAt != null
            val whenMs = sub.renewsAt ?: sub.expiresAt
            val savedDate = whenMs?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
            // Keep recurring billing anchored to the purchase date so month-end dates do not drift (31st -> 28th -> 28th).
            val purchaseDate = Regex("(?m)^Purchase date: (\\d{4}-\\d{2}-\\d{2})$")
                .find(meta.notes)?.groupValues?.get(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val storedDate = if (renewing) purchaseDate ?: savedDate else savedDate
            // An auto-renewing subscription whose date has passed has renewed: show the next renewal instead of "1 day ago".
            val date = if (renewing && storedDate != null) nextRenewalDate(storedDate, meta.period, today) else storedDate
            val left = date?.let { ChronoUnit.DAYS.between(today, it) }
            val isFreeTrial = meta.isFreeTrial
            val verb = when {
                isFreeTrial -> "Free trial ends"
                renewing -> "Renews"
                else -> "Expires"
            }
            val daysLine = left?.let {
                when {
                    it > 1 -> "$it days left"
                    it == 1L -> "1 day left"
                    it == 0L -> "Today"
                    it == -1L -> "1 day ago"
                    else -> "${-it} days ago"
                }
            }
            return SubscriptionDetails(
                price = price, perUnit = meta.period?.unit.takeIf { price != null },
                dateLine = date?.let { if (isFreeTrial) "Free trial ends on ${it.format(DateFormat)}" else "$verb ${it.format(DateFormat)}" },
                dateLineShort = date?.let { if (isFreeTrial) "Trial ends ${it.format(ShortDateFormat)}" else "$verb ${it.format(ShortDateFormat)}" },
                daysLine = daysLine,
                plan = Regex("^Plan:\\s*(.+)$", RegexOption.MULTILINE).find(meta.notes)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() },
                payment = meta.paymentMode,
                ended = !renewing && left != null && left < 0,
            )
        }
    }
}
