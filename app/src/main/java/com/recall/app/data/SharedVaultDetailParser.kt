package com.recall.app.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

/** Local-only best-effort fields extracted from a shared warranty document. Missing values stay empty. */
data class SharedVaultWarrantyDetails(
    val name: String,
    val brand: String? = null,
    val store: String? = null,
    val purchaseDate: LocalDate? = null,
    val expiresAt: LocalDate? = null,
    val price: Double? = null,
    val months: Int? = null,
    val serial: String? = null,
    val support: String? = null,
    val currency: String? = null,
    val sourceText: String = "",
)

/** Conservative field parsing for documents already stored in Shared Vault; no network or cloud processing. */
internal object SharedVaultDetailParser {
    private val labels = mapOf(
        "name" to Regex("(?im)^\\s*(?:product\\s*name|item\\s*name|product|item|model\\s*name|model)\\s*[:#-]?\\s*(.+?)\\s*$"),
        "brand" to Regex("(?im)^\\s*(?:brand|manufacturer|make)\\s*[:#-]?\\s*(.+?)\\s*$"),
        "store" to Regex("(?im)^\\s*(?:store|seller|sold\\s+by|purchased\\s+from|retailer)\\s*[:#-]?\\s*(.+?)\\s*$"),
        "purchaseDate" to Regex("(?im)^\\s*(?:purchase\\s*date|date\\s+of\\s+purchase|purchased(?:\\s+on)?|ordered\\s+on|order\\s+date|invoice\\s+date|delivered\\s+on)\\s*[:#-]?\\s*(.+?)\\s*$"),
    )
    private val knownStores = listOf("Amazon", "Flipkart", "Croma", "Reliance Digital", "Vijay Sales", "Myntra", "Tata Cliq", "Apple", "Samsung", "Mi Store", "JioMart", "Meesho")
    private val dateFormatters = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMMM uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, uuuu").toFormatter(Locale.ENGLISH),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMMM d, uuuu").toFormatter(Locale.ENGLISH),
    )

    fun warranty(text: String, fallbackName: String): SharedVaultWarrantyDetails {
        val product = labelValue("name", text)?.trim()?.takeIf(String::isNotBlank)
        val name = product ?: fallbackName.substringBeforeLast('.', fallbackName).ifBlank { fallbackName }
        val explicitBrand = labelValue("brand", text)?.trim()?.takeIf(String::isNotBlank)
        val brand = explicitBrand ?: product?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.length > 1 }
        val store = labelValue("store", text)?.trim()?.takeIf(String::isNotBlank)
            ?: knownStores.firstOrNull { storeName ->
                text.lineSequence().filterNot { line -> Regex("(?i)^\\s*(?:brand|manufacturer|make|product|product name|model)\\b").containsMatchIn(line) }
                    .any { it.contains(storeName, ignoreCase = true) }
            }
        val purchaseDate = labelValue("purchaseDate", text)?.let(::parseDate)
        val expiryText = Regex("(?im)^\\s*(?:warranty\\s+)?(?:expires?|expiry\\s+date|coverage\\s+until|valid\\s+until|ends\\s+on)\\s*[:#-]?\\s*(.+?)\\s*$")
            .find(text)?.groupValues?.get(1)
        val expiresAt = expiryText?.let(::parseDate)
        val months = parseWarrantyMonths(text)
        val (price, currency) = parsePrice(text)
        val serial = Regex("(?im)\\b(?:imei|serial(?:\\s*(?:no|number))?)\\s*[:#-]?\\s*([A-Za-z0-9-]{6,24})")
            .find(text)?.groupValues?.get(1)
        val supportLine = Regex("(?im)^.*(?:support|customer\\s+care|helpline|service\\s+center).*?(1800[\\s-]?\\d{2,3}[\\s-]?\\d{4,7}|\\+?91[\\s-]?\\d{5}[\\s-]?\\d{5}|\\b\\d{10}\\b).*$")
            .find(text)?.groupValues?.get(1)
        return SharedVaultWarrantyDetails(
            name = name.take(120), brand = brand, store = store, purchaseDate = purchaseDate, expiresAt = expiresAt,
            price = price, months = months, serial = serial, support = supportLine,
            currency = currency, sourceText = text.take(MAX_SOURCE_TEXT),
        )
    }

    fun subscription(text: String, fallbackName: String): SubscriptionCandidate {
        val parsed = SubscriptionParser.parse(text, ocr = true)
        val name = parsed.name.trim().ifBlank {
            fallbackName.substringBeforeLast('.', fallbackName).ifBlank { fallbackName }
        }
        val period = SubscriptionParser.billingPeriod(text)
        val currency = parsed.currency ?: currencyIn(text)
        val details = buildString {
            if (period != null || parsed.paymentMode != null || currency != null) {
                append("Billed")
                period?.let { append(' ').append(it) }
                append(" in ").append(currency ?: "₹")
                parsed.paymentMode?.let { append(" · ").append(it) }
            }
            parsed.details.trim().takeIf(String::isNotBlank)?.let { note ->
                if (isNotEmpty()) append('\n')
                append(note.take(2_000))
            }
        }
        return parsed.copy(name = name.take(120), details = details, currency = currency)
    }

    private fun labelValue(key: String, text: String): String? = labels[key]?.find(text)?.groupValues?.getOrNull(1)

    private fun parseDate(raw: String): LocalDate? {
        val candidate = raw.trim().trimEnd('.', ',', ';')
        Regex("\\b\\d{4}-\\d{1,2}-\\d{1,2}\\b|\\b\\d{1,2}\\s+[A-Za-z]{3,9}\\s+\\d{2,4}\\b|\\b[A-Za-z]{3,9}\\s+\\d{1,2},?\\s+\\d{2,4}\\b")
            .find(candidate)?.value?.let { dateText ->
                dateFormatters.forEach { formatter ->
                    runCatching { LocalDate.parse(dateText.replace(Regex(",(?=\\s)"), ""), formatter.withResolverStyle(ResolverStyle.SMART)) }
                        .getOrNull()?.let { return it }
                }
            }
        dateFormatters.forEach { formatter ->
            runCatching { LocalDate.parse(candidate, formatter.withResolverStyle(ResolverStyle.SMART)) }
                .getOrNull()?.let { return it }
        }
        Regex("\\b(\\d{1,2})[/. -](\\d{1,2})[/. -](\\d{2,4})\\b").find(candidate)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return@let
            val month = m.groupValues[2].toIntOrNull() ?: return@let
            var year = m.groupValues[3].toIntOrNull() ?: return@let
            if (year < 100) year += 2000
            runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it }
        }
        Regex("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b").find(candidate)?.let { m ->
            val year = m.groupValues[1].toIntOrNull() ?: return@let
            val month = m.groupValues[2].toIntOrNull() ?: return@let
            val day = m.groupValues[3].toIntOrNull() ?: return@let
            runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun parseWarrantyMonths(text: String): Int? {
        val patterns = listOf(
            Regex("(?i)(?:warranty|guarantee)(?:\\s+period|\\s+coverage)?\\s*(?:of|for|:|-)?\\s*(\\d{1,2})[- ]*(years?|yrs?|months?|mos?)\\b"),
            Regex("(?i)\\b(\\d{1,2})[- ]*(years?|yrs?|months?|mos?)(?:\\s+of)?\\s*(?:manufacturer'?s?\\s*)?(?:warranty|guarantee)\\b"),
        )
        val match = patterns.firstNotNullOfOrNull { it.find(text) } ?: return null
        val count = match.groupValues[1].toIntOrNull()?.takeIf { it in 1..120 } ?: return null
        return if (match.groupValues[2].startsWith("y", true) || match.groupValues[2].startsWith("yr", true)) count * 12 else count
    }

    private fun parsePrice(text: String): Pair<Double?, String?> {
        val moneyPattern = Regex("(?i)(₹|\\bINR\\b|\\bRs\\.?\\s*|\\$|\\bUSD\\b|€|\\bEUR\\b|£|\\bGBP\\b|¥|\\bJPY\\b)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)|([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(₹|\\bINR\\b|\\bRs\\.?\\b|\\$|\\bUSD\\b|€|\\bEUR\\b|£|\\bGBP\\b|¥|\\bJPY\\b)")
        val matches = moneyPattern.findAll(text).toList()
        val labeledLine = Regex("(?im)^\\s*(?:purchase\\s*)?(?:price|amount\\s+paid|total\\s+paid|invoice\\s+total|price\\s+paid|cost)\\s*[:#-]?\\s*(.+?)\\s*$")
            .find(text)?.groupValues?.get(1)
        val selected = labeledLine?.let { moneyPattern.find(it) } ?: matches.singleOrNull()
        if (selected == null) {
            val plainAmount = labeledLine?.let { Regex("\\b([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\b").find(it)?.groupValues?.get(1) }
                ?.replace(",", "")?.toDoubleOrNull()
            val knownCurrency = matches.singleOrNull()?.let { currencyOf(it.groupValues[1].ifBlank { it.groupValues[4] }) }
            return plainAmount to knownCurrency
        }
        val amount = (selected.groupValues[2].ifBlank { selected.groupValues[3] }).replace(",", "").toDoubleOrNull()
        val symbol = selected.groupValues[1].ifBlank { selected.groupValues[4] }
        return amount to currencyOf(symbol)
    }

    private fun currencyIn(text: String): String? = when {
        '₹' in text || Regex("(?i)\\b(inr|rs\\.?)\\b").containsMatchIn(text) -> "₹"
        '$' in text || Regex("(?i)\\busd\\b").containsMatchIn(text) -> "$"
        '€' in text || Regex("(?i)\\beur\\b").containsMatchIn(text) -> "€"
        '£' in text || Regex("(?i)\\bgbp\\b").containsMatchIn(text) -> "£"
        '¥' in text || Regex("(?i)\\bjpy\\b").containsMatchIn(text) -> "¥"
        else -> null
    }

    private fun currencyOf(raw: String): String? = when {
        raw.contains('₹') || raw.contains("INR", true) || raw.contains("Rs", true) -> "₹"
        raw.contains('$') || raw.contains("USD", true) -> "$"
        raw.contains('€') || raw.contains("EUR", true) -> "€"
        raw.contains('£') || raw.contains("GBP", true) -> "£"
        raw.contains('¥') || raw.contains("JPY", true) -> "¥"
        else -> null
    }

    private const val MAX_SOURCE_TEXT = 6_000
}
