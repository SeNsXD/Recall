package com.recall.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Structured metadata stored cleanly inside a Receipt [com.recall.app.data.local.KnowledgeEntity.note].
 *
 * Uses human-readable key-value header lines at the top of `note`, followed by a blank line and
 * free-form user notes. Backward-compatible with legacy receipts that only had `Currency: $` or
 * plain text notes, requires zero Room schema migrations, and stays fully compatible with
 * BackupArchive, BinRepository, and on-device search.
 */
data class ReceiptDetails(
    val merchant: String = "",
    val currency: String = "₹",
    val category: String? = null,
    val paymentMethod: String? = null,
    val purchaseDateMillis: Long? = null,
    val returnUntilMillis: Long? = null,
    val userNote: String = "",
)

object ReceiptMeta {
    val categories: List<String> = listOf(
        "Food & Dining",
        "Groceries",
        "Shopping",
        "Travel",
        "Bills & Utilities",
        "Health",
        "Tech",
        "Other",
    )

    val paymentMethods: List<String> = listOf(
        "UPI",
        "Card",
        "Cash",
        "Net Banking",
        "Wallet",
        "Other",
    )

    val currencies: List<Pair<String, String>> = listOf(
        "₹" to "₹  Rupee (INR)",
        "$" to "$  Dollar (USD)",
        "€" to "€  Euro (EUR)",
        "£" to "£  Pound (GBP)",
        "¥" to "¥  Yen (JPY)",
    )

    private val isoDate = DateTimeFormatter.ISO_LOCAL_DATE
    private val currencyHeader = Regex("""(?i)^Currency:\s*([₹$€£¥])$""")
    private val storeHeader = Regex("""(?i)^Store:\s*(.+)$""")
    private val categoryHeader = Regex("""(?i)^Category:\s*(.+)$""")
    private val paymentHeader = Regex("""(?i)^Payment:\s*(.+)$""")
    private val purchasedHeader = Regex("""(?i)^Purchased:\s*(\d{4}-\d{2}-\d{2})$""")
    private val returnHeader = Regex("""(?i)^ReturnBy:\s*(\d{4}-\d{2}-\d{2})$""")

    fun parse(
        note: String?,
        fallbackTitle: String = "",
        fallbackCreatedAt: Long? = null,
        fallbackExpiresAt: Long? = null,
    ): ReceiptDetails {
        val raw = note.orEmpty().trim()
        if (raw.isEmpty()) {
            return ReceiptDetails(
                merchant = fallbackTitle.trim(),
                currency = "₹",
                purchaseDateMillis = fallbackCreatedAt,
                returnUntilMillis = fallbackExpiresAt,
            )
        }

        val lines = raw.lines()
        var currency: String? = null
        var merchant: String? = null
        var category: String? = null
        var paymentMethod: String? = null
        var purchaseDateMillis: Long? = null
        var returnUntilMillis: Long? = null

        var bodyStart = 0
        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.isEmpty()) {
                if (i == bodyStart) {
                    bodyStart = i + 1
                    continue
                }
                bodyStart = i + 1
                break
            }
            val matched = when {
                currencyHeader.matches(line) -> {
                    currency = currencyHeader.find(line)?.groupValues?.get(1)
                    true
                }
                storeHeader.matches(line) -> {
                    merchant = storeHeader.find(line)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
                    true
                }
                categoryHeader.matches(line) -> {
                    category = categoryHeader.find(line)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
                    true
                }
                paymentHeader.matches(line) -> {
                    paymentMethod = paymentHeader.find(line)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
                    true
                }
                purchasedHeader.matches(line) -> {
                    purchaseDateMillis = purchasedHeader.find(line)?.groupValues?.get(1)?.let(::parseIsoDateMillis)
                    true
                }
                returnHeader.matches(line) -> {
                    returnUntilMillis = returnHeader.find(line)?.groupValues?.get(1)?.let(::parseIsoDateMillis)
                    true
                }
                else -> false
            }
            if (matched) {
                bodyStart = i + 1
            } else {
                break
            }
        }

        val userNote = lines.drop(bodyStart).joinToString("\n").trim()
        val resolvedCurrency = currency ?: inferCurrencyFromText(raw)
        return ReceiptDetails(
            merchant = merchant ?: fallbackTitle.trim(),
            currency = resolvedCurrency,
            category = category,
            paymentMethod = paymentMethod,
            purchaseDateMillis = purchaseDateMillis ?: fallbackCreatedAt,
            returnUntilMillis = returnUntilMillis ?: fallbackExpiresAt,
            userNote = userNote,
        )
    }

    fun compose(details: ReceiptDetails): String? {
        val headers = buildList {
            val cur = details.currency.ifBlank { "₹" }
            if (cur != "₹") add("Currency: $cur")
            details.merchant.trim().takeIf { it.isNotEmpty() }?.let { add("Store: ${it.replace('\n', ' ').take(80)}") }
            details.category?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Category: ${it.replace('\n', ' ').take(40)}") }
            details.paymentMethod?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Payment: ${it.replace('\n', ' ').take(40)}") }
            details.purchaseDateMillis?.let { add("Purchased: ${formatIsoDate(it)}") }
            details.returnUntilMillis?.let { add("ReturnBy: ${formatIsoDate(it)}") }
        }
        val body = details.userNote.trim()
        return when {
            headers.isEmpty() && body.isEmpty() -> null
            headers.isEmpty() -> body
            body.isEmpty() -> headers.joinToString("\n")
            else -> headers.joinToString("\n") + "\n\n" + body
        }
    }

    fun parseCurrency(note: String?): String = parse(note).currency

    fun cleanUserNote(note: String?): String = parse(note).userNote

    /**
     * Backward-compatible helper that updates currency and/or user note while preserving any
     * existing structured headers if [existingNote] is supplied.
     */
    fun composeNote(currency: String, rawNote: String?, existingNote: String? = null): String? {
        val base = if (existingNote != null) parse(existingNote) else ReceiptDetails()
        val cleaned = cleanUserNote(rawNote)
        return compose(base.copy(currency = currency.ifBlank { "₹" }, userNote = cleaned))
    }

    fun withCurrency(existingNote: String?, newCurrency: String): String? {
        val parsed = parse(existingNote)
        return compose(parsed.copy(currency = newCurrency.ifBlank { "₹" }))
    }

    fun parseIsoDateMillis(iso: String): Long? = runCatching {
        LocalDate.parse(iso.trim(), isoDate)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    }.getOrNull()

    fun formatIsoDate(millis: Long): String = Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(isoDate)

    private fun inferCurrencyFromText(text: String): String {
        for (ch in text) {
            if (ch in "$€£¥") return ch.toString()
        }
        return "₹"
    }
}
