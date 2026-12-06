package com.recall.app.ask

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ExtractedDetails(
    val itemName: String,
    val amount: Double? = null,
    val formattedAmount: String? = null,
    val date: LocalDate? = null,
)

data class ExtractedField(
    val fieldName: String,
    val value: String,
    val rawMatch: String = value,
)

object EchoDetailExtractor {

    private val amountRegex = Regex("(?:\\$|\u20B9|\\bRs\\.?\\s*|\\bINR\\s*|USD\\s*)?(\\d+(?:\\.\\d{1,2})?)(?:\\s*(?:USD|INR))?", RegexOption.IGNORE_CASE)
    private val dollarAmountRegex = Regex("(?:\\$|\u20B9|\\bRs\\.?|\\bINR)\\s*(\\d+(?:,\\d{2,3})*(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE)

    // Field-specific extraction patterns
    private val policyNumberRegex = Regex("(?i)(?:\\bpolicy\\s*(?:number|no\\.?|num\\.?|#)\\s*[:\\-]?\\s*([A-Z0-9\\-\\/]{4,30})|\\bpolicy\\s*[:\\-#]\\s*([A-Z0-9\\-\\/]{4,30}))\\b")
    private val accountNumberRegex = Regex("(?i)(?:\\b(?:account|acct)\\s*(?:number|no\\.?|num\\.?|#)\\s*[:\\-]?\\s*([A-Z0-9\\-]{4,30})|\\b(?:account|acct)\\s*[:\\-#]\\s*([A-Z0-9\\-]{4,30}))\\b")
    private val invoiceNumberRegex = Regex("(?i)(?:\\b(?:invoice|inv)\\s*(?:number|no\\.?|num\\.?|#)\\s*[:\\-]?\\s*([A-Z0-9\\-\\/]{3,30})|\\b(?:invoice|inv)\\s*[:\\-#]\\s*([A-Z0-9\\-\\/]{3,30}))\\b")
    private val orderNumberRegex = Regex("(?i)(?:\\border\\s*(?:number|no\\.?|num\\.?|#)\\s*[:\\-]?\\s*([A-Z0-9\\-\\/]{3,30})|\\border\\s*[:\\-#]\\s*([A-Z0-9\\-\\/]{3,30}))\\b")
    private val idNumberRegex = Regex("(?i)\\b(?:passport|licen[sc]e|driving\\s+licen[sc]e|permanent\\s+account|pan|aadhaar|ssn|national\\s+id|id)\\s*(?:number|no\\.?|num\\.?|#)?\\s*[:\\-]?\\s*([A-Z0-9\\-]{4,30})\\b")
    private val dateFieldRegex = Regex("(?i)\\b(?:due\\s+date|expiry\\s+date|expiration\\s+date|expires?|statement\\s+date|issue(?:d)?\\s+date)\\s*[:\\-]?\\s*([A-Za-z0-9\\s,\\/\\-\\.]+?)(?=\\n|\\r|\$|\\.|;)")

    fun extractPolicyNumber(text: String): String? {
        val m = policyNumberRegex.find(text) ?: return null
        val value = (m.groupValues[1].takeIf { it.isNotBlank() } ?: m.groupValues[2]).trim(' ', '.', '-', ':')
        val disallowed = setOf("document", "holder", "details", "schedule", "period", "coverage", "terms", "wording", "overview")
        return if (value.lowercase(Locale.ROOT) in disallowed) null else value
    }

    fun extractAccountNumber(text: String): String? {
        val m = accountNumberRegex.find(text) ?: return null
        val value = (m.groupValues[1].takeIf { it.isNotBlank() } ?: m.groupValues[2]).trim(' ', '.', '-', ':')
        val disallowed = setOf("holder", "statement", "details", "summary", "balance", "overview")
        return if (value.lowercase(Locale.ROOT) in disallowed) null else value
    }

    fun extractInvoiceNumber(text: String): String? {
        val m = invoiceNumberRegex.find(text) ?: return null
        val value = (m.groupValues[1].takeIf { it.isNotBlank() } ?: m.groupValues[2]).trim(' ', '.', '-', ':')
        val disallowed = setOf("date", "total", "amount", "summary", "details")
        return if (value.lowercase(Locale.ROOT) in disallowed) null else value
    }

    fun extractOrderNumber(text: String): String? {
        val m = orderNumberRegex.find(text) ?: return null
        val value = (m.groupValues[1].takeIf { it.isNotBlank() } ?: m.groupValues[2]).trim(' ', '.', '-', ':')
        val disallowed = setOf("date", "total", "summary", "details", "status", "confirmation")
        return if (value.lowercase(Locale.ROOT) in disallowed) null else value
    }

    fun extractIdNumber(text: String): String? {
        return idNumberRegex.find(text)?.groupValues?.get(1)?.trim(' ', '.', '-', ':')
    }

    fun extractDateValue(text: String): String? {
        val namedMatch = dateFieldRegex.find(text)?.groupValues?.get(1)?.trim(' ', '.', '-', ':')
        if (!namedMatch.isNullOrBlank()) return namedMatch
        return extractDateFromText(text)?.let { formatShortDate(it) }
    }

    /**
     * Extracts a requested field value from text given a field name hint or general query.
     */
    fun extractField(text: String, fieldNameOrQuery: String): ExtractedField? {
        val q = fieldNameOrQuery.lowercase(Locale.ROOT)
        when {
            q.contains("policy") -> {
                extractPolicyNumber(text)?.let { return ExtractedField("Policy number", it) }
            }
            q.contains("account") || q.contains("acct") -> {
                extractAccountNumber(text)?.let { return ExtractedField("Account number", it) }
            }
            q.contains("invoice") || q.contains("inv") -> {
                extractInvoiceNumber(text)?.let { return ExtractedField("Invoice number", it) }
            }
            q.contains("order") -> {
                extractOrderNumber(text)?.let { return ExtractedField("Order number", it) }
            }
            q.contains("passport") || q.contains("license") || q.contains("licence") ||
                q.contains("dl") || q.contains("pan") || q.contains("aadhaar") || q.contains("ssn") || q.contains("id") -> {
                extractIdNumber(text)?.let { return ExtractedField("ID number", it) }
            }
            q.contains("date") || q.contains("expiry") || q.contains("due") -> {
                extractDateValue(text)?.let { return ExtractedField("Date", it) }
            }
        }

        // General fallback if specific category was not matched in query:
        extractPolicyNumber(text)?.let { return ExtractedField("Policy number", it) }
        extractInvoiceNumber(text)?.let { return ExtractedField("Invoice number", it) }
        extractAccountNumber(text)?.let { return ExtractedField("Account number", it) }
        extractOrderNumber(text)?.let { return ExtractedField("Order number", it) }
        extractIdNumber(text)?.let { return ExtractedField("ID number", it) }
        extractDateValue(text)?.let { return ExtractedField("Date", it) }
        return null
    }

    fun extract(text: String): ExtractedDetails {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return ExtractedDetails(itemName = "")

        var amount: Double? = null
        var formattedAmount: String? = null

        dollarAmountRegex.find(trimmed)?.let { match ->
            amount = match.groupValues[1].replace(",", "").toDoubleOrNull()
            if (amount != null) {
                val symbol = if (match.value.trimStart().startsWith("$")) "$" else "\u20B9"
                formattedAmount = "$symbol${String.format(Locale.US, "%.2f", amount)}"
            }
        } ?: amountRegex.find(trimmed)?.let { match ->
            val valStr = match.groupValues[1]
            if (valStr.contains('.') || trimmed.contains("$") || trimmed.contains("USD", ignoreCase = true)) {
                amount = valStr.toDoubleOrNull()
                if (amount != null) {
                    formattedAmount = "$${String.format(Locale.US, "%.2f", amount)}"
                }
            }
        }

        val date = extractDateFromText(trimmed)

        var cleaned = trimmed
        dollarAmountRegex.findAll(trimmed).forEach { cleaned = cleaned.replace(it.value, "") }
        if (formattedAmount != null) {
            cleaned = cleaned.replace("(?i)\\bfor\\s+(?:\\$|\u20B9|rs\\.?)\\s*\\d+(?:\\.\\d{1,2})?".toRegex(), "")
        }
        cleaned = cleaned.replace("(?i)\\b(?:save|add|log|record|receipt|warranty|subscription|note)\\b".toRegex(), "")
            .replace("(?i)\\bfor\\b".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim(' ', ':', '-', ',')

        return ExtractedDetails(
            itemName = cleaned.ifBlank { trimmed },
            amount = amount,
            formattedAmount = formattedAmount,
            date = date,
        )
    }

    fun extractDateFromText(text: String): LocalDate? {
        if (text.isBlank()) return null
        val lower = text.lowercase(Locale.ROOT)

        val now = LocalDate.now()
        if (lower.contains("today")) return now
        if (lower.contains("tomorrow")) return now.plusDays(1)
        if (lower.contains("yesterday")) return now.minusDays(1)

        val isoMatch = Regex("\\b(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})\\b").find(text)
        if (isoMatch != null) {
            val (y, m, d) = isoMatch.destructured
            runCatching { return LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }
        }

        val slashMatch = Regex("\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})\\b").find(text)
        if (slashMatch != null) {
            val (a, b, y) = slashMatch.destructured
            // Day first (DD/MM/YYYY); fall back to month first only when day first is impossible.
            runCatching { return LocalDate.of(y.toInt(), b.toInt(), a.toInt()) }
            runCatching { return LocalDate.of(y.toInt(), a.toInt(), b.toInt()) }
        }

        Regex("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(\\d{4})\\b", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                val month = parseMonth(m.groupValues[2])
                if (month != null) runCatching { return LocalDate.of(m.groupValues[3].toInt(), month, m.groupValues[1].toInt()) }
            }

        val monthPattern = Regex("\\b(?:(\\d{1,2})(?:st|nd|rd|th)?\\s+)?(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?\\b", RegexOption.IGNORE_CASE)
        monthPattern.find(text)?.let { m ->
            val monthStr = m.groupValues[2]
            val dayStr = m.groupValues[3]
            val yearStr = m.groupValues[4].ifBlank { now.year.toString() }
            val month = parseMonth(monthStr)
            val day = dayStr.toIntOrNull()
            val year = yearStr.toIntOrNull()
            if (month != null && day != null && year != null) {
                runCatching { return LocalDate.of(year, month, day) }
            }
        }

        return null
    }

    fun extractResultDate(result: AskRecallResult): LocalDate? {
        return result.actionDate ?: extractDateFromText("${result.title} ${result.detail}")
    }

    fun formatShortDate(date: LocalDate): String {
        return date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
    }

    fun formatResultTimestamp(timestamp: Long): String {
        return Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
    }

    private fun parseMonth(monthStr: String): Int? = when (monthStr.lowercase(Locale.ROOT).take(3)) {
        "jan" -> 1
        "feb" -> 2
        "mar" -> 3
        "apr" -> 4
        "may" -> 5
        "jun" -> 6
        "jul" -> 7
        "aug" -> 8
        "sep" -> 9
        "oct" -> 10
        "nov" -> 11
        "dec" -> 12
        else -> null
    }
}
