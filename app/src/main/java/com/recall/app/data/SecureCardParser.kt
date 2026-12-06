package com.recall.app.data

import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.util.Locale

/** The cards Recall can read from a photo. Each one is saved inside "Your Cards". */
enum class SecureCardKind(val label: String, val authority: String) {
    Pan("PAN", "Income Tax Department · Govt of India"),
    Licence("Licence", "Ministry of Road Transport · IN"),
    Passport("Passport", "Republic of India · Regular"),
    Aadhaar("Aadhaar", "UIDAI · Government of India"),
    BankCard("Debit / Credit card", "Bank card"),
}

/** What was read from a photo, before the user checks it. Nothing is saved until they confirm. */
data class SecureCardDraft(
    val kind: SecureCardKind?,
    val number: String = "",
    val holder: String = "",
    val expires: String = "",
    val detail: String = "",
    val address: String = "",
    /** Main colour of the card photo (ARGB), 0 when it could not be read. Kept so the saved card wears the same colours. */
    val accent: Int = 0,
    val cvv: String = "",
)

/** What was read from the back of a card (e.g. address for Aadhaar/Licence). */
data class SecureCardBack(val address: String = "")

/** Reads the common Indian and bank cards from OCR text. Pure Kotlin so it can be unit-tested. */
object SecureCardParser {
    private val panRe = Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b")
    private val passportRe = Regex("\\b[A-Z][0-9]{7}\\b")
    private val licenceRe = Regex("\\b[A-Z]{2}[ -]?[0-9]{2}[ -]?[0-9]{4}[ -]?[0-9]{7}\\b")
    // 12 digits, optionally grouped 4-4-4. The lookarounds skip the 16-digit Virtual ID printed on the card.
    private val aadhaarRe = Regex("(?<![0-9])(?<![0-9][ -])[0-9]{4}[ -]?[0-9]{4}[ -]?[0-9]{4}(?![ -]?[0-9])")
    private val cardRe = Regex("(?<![0-9])(?:[0-9]{4}[ -]?){3}[0-9]{4}(?![0-9])")
    private val monthYearRe = Regex("\\b(0[1-9]|1[0-2])\\s?/\\s?(\\d{2}|\\d{4})\\b")
    private val dateRe = Regex("\\b(\\d{1,2})[/\\-. ]([A-Z]{3}|\\d{1,2})[/\\-. ](\\d{4})\\b")
    private val holderRe = Regex("^[A-Z][A-Z .'-]{2,29}$")
    private val notOwnerLabel = listOf("FATHER", "MOTHER", "HUSBAND", "SPOUSE", "GUARDIAN", "S/D/W", "SON OF", "WIFE")
    // Whole words that appear on cards but are never part of a person's name.
    private val notNameWords = setOf("BANK", "VISA", "MASTERCARD", "RUPAY", "AMEX", "DEBIT", "CREDIT", "CARD", "VALID", "THRU",
        "FROM", "UPTO", "TILL", "GOOD", "PLATINUM", "GOLD", "CLASSIC", "PREMIUM", "TITANIUM", "REWARDS", "WORLD", "BUSINESS",
        "SIGNATURE", "INFINITE", "CONTACTLESS", "MEMBER", "SINCE", "CUSTOMER", "CARE", "WWW", "INDIA", "INDIAN", "GOVERNMENT",
        "GOVT", "OF", "TRANSPORT", "DEPARTMENT", "INCOME", "TAX", "PERMANENT", "ACCOUNT", "NUMBER", "DRIVING", "LICENCE",
        "LICENSE", "PASSPORT", "REPUBLIC", "AADHAAR", "AADHAR", "UIDAI", "DATE", "BIRTH", "DOB", "YEAR", "MALE", "FEMALE",
        "SIGNATURE", "NAME", "ADDRESS", "ISSUED", "EXPIRY", "EXPIRES", "AUTHORITY", "UNIQUE", "IDENTIFICATION", "ENROLMENT",
        "MINISTRY", "STATE", "UNION", "TERRITORY", "BLOOD", "GROUP", "VID", "VIRTUAL", "MY", "PLUS", "MONTH", "END", "VALIDITY")

    private val pinRe = Regex("\\b\\d{6}\\b")
    private val careOfRe = Regex("^(S/O|D/O|W/O|C/O)\\b")

    /** Reads the back of a card: the address on cards like Aadhaar or driving licence. Pure Kotlin so it can be unit-tested. */
    fun parseBack(raw: String, kind: SecureCardKind?): SecureCardBack {
        val original = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val upper = original.map { it.uppercase(Locale.ROOT) }
        val start = upper.indexOfFirst { "ADDRESS" in it }.takeIf { it >= 0 } ?: upper.indexOfFirst { careOfRe.containsMatchIn(it) }
        var address = ""
        if (start >= 0) {
            val first = original[start].let { l -> val i = l.uppercase(Locale.ROOT).indexOf("ADDRESS"); if (i >= 0) l.substring(i + 7) else l }
                .trimStart(':', ' ', '-', '/')
            val parts = mutableListOf<String>()
            if (first.isNotBlank()) parts += first
            for (j in start + 1 until minOf(original.size, start + 8)) {
                val u = upper[j]
                if (aadhaarRe.containsMatchIn(u) || "VID" in u || "WWW" in u || "@" in u) break
                parts += original[j]
                if (pinRe.containsMatchIn(u)) break
            }
            address = parts.joinToString(" ") { it.trim() }.replace(Regex("\\s+"), " ").trim().take(240)
        }
        return SecureCardBack(address)
    }

    fun parse(raw: String): SecureCardDraft {
        val lines = raw.uppercase(Locale.ROOT).lines().map { it.trim().trimEnd(':', '.') }.filter { it.isNotEmpty() }
        val joined = lines.joinToString("\n")
        val bankNumber = luhnNumber(joined)
        val aadhaarRaw = aadhaarRe.findAll(joined).map { m -> tidy(m.value) }.toList()
        val aadhaarNumbers = aadhaarRaw.map { r -> r.filter { it.isDigit() } }
        // Verified by the digits alone, but the number is kept exactly as printed (with its spaces).
        val aadhaarVerified = aadhaarRaw.firstOrNull { verhoeff(it.filter { c -> c.isDigit() }) }
        val aadhaarWords = listOf("AADHAAR", "AADHAR", "UIDAI", "UNIQUE IDENTIFICATION", "MY AADHAAR", "YEAR OF BIRTH")
            .any { it in joined } || ("GOVERNMENT OF INDIA" in joined && ("DOB" in joined || "MALE" in joined) && aadhaarNumbers.isNotEmpty())
        val kind = when {
            "INCOME TAX" in joined || "PERMANENT ACCOUNT" in joined || panRe.containsMatchIn(joined) -> SecureCardKind.Pan
            aadhaarWords || (aadhaarVerified != null && bankNumber == null) -> SecureCardKind.Aadhaar
            ("PASSPORT" in joined || "REPUBLIC OF INDIA" in joined) && passportRe.containsMatchIn(joined) -> SecureCardKind.Passport
            listOf("DRIVING", "LICEN", "ROAD TRANSPORT").any { it in joined } -> SecureCardKind.Licence
            bankNumber != null || listOf("VISA", "MASTERCARD", "RUPAY", "AMEX", "DEBIT CARD", "CREDIT CARD").any { it in joined } -> SecureCardKind.BankCard
            else -> null
        }
        val number = when (kind) {
            SecureCardKind.Pan -> panRe.find(joined)?.value.orEmpty()
            SecureCardKind.Passport -> passportRe.find(joined)?.value.orEmpty()
            SecureCardKind.Licence -> licenceRe.find(joined)?.value?.let { tidy(it) }.orEmpty()
            SecureCardKind.Aadhaar -> (aadhaarVerified ?: aadhaarRaw.firstOrNull()).orEmpty()
            SecureCardKind.BankCard -> bankNumber.orEmpty()
            null -> ""
        }
        val holder = when (kind) {
            SecureCardKind.BankCard -> bankHolder(lines, number)
            SecureCardKind.Aadhaar -> labelledName(lines).ifBlank { nameAboveBirthDate(lines) }
            SecureCardKind.Passport -> passportName(lines).ifBlank { labelledName(lines) }
            else -> labelledName(lines)
        }
        val expires: LocalDate? = if (kind == SecureCardKind.BankCard) {
            monthYearRe.find(joined)?.let { m ->
                val year = m.groupValues[2].toInt().let { if (m.groupValues[2].length == 2) 2000 + it else it }
                runCatching { YearMonth.of(year, m.groupValues[1].toInt()).atEndOfMonth() }.getOrNull()
            }
        } else {
            lines.indices
                .filter { i -> listOf("VALID", "EXPIR").any { lines[i].contains(it) } }
                .flatMap { i -> (i..i + 2).mapNotNull { lines.getOrNull(it) } }
                .firstNotNullOfOrNull { dateIn(it) }
        }
        val issuer = listOf("VISA", "MASTERCARD", "RUPAY", "AMEX").firstOrNull { it in joined }
        val detail = when {
            kind == SecureCardKind.BankCard && issuer != null -> issuer.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) } + " · Bank card"
            kind != null -> kind.authority
            else -> ""
        }
        val cvvRe = Regex("\\b(?:CVV|CVC|CVV2|CVC2)\\s*[:\\-]?\\s*([0-9]{3,4})\\b")
        val cvv = cvvRe.find(joined)?.groupValues?.get(1).orEmpty()
        return SecureCardDraft(kind, number, holder, expires?.toString().orEmpty(), detail, cvv = cvv)
    }

    /** One space between groups, no stray edges. Spaces and hyphens the card prints are kept. */
    private fun tidy(s: String): String = s.trim().replace(Regex("\\s+"), " ")

    /** Letters and digits only, upper case. Used to tell whether two scans are the same card. */
    fun compact(number: String): String = number.filter { it.isLetterOrDigit() }.uppercase(Locale.ROOT)

    /** Masked for display: only the last four characters show. Spaces the card prints stay where they are. */
    fun maskedNumber(kind: SecureCardKind?, number: String): String {
        if (number.any { !it.isLetterOrDigit() }) {
            val total = number.count { it.isLetterOrDigit() }
            var seen = 0
            return buildString {
                number.forEach { c ->
                    if (c.isLetterOrDigit()) { append(if (seen < total - 4) '•' else c); seen++ } else append(c)
                }
            }
        }
        val last4 = number.takeLast(4)
        return when (kind) {
            SecureCardKind.BankCard -> "•••• •••• •••• $last4"
            SecureCardKind.Aadhaar -> "•••• •••• $last4"
            else -> number.dropLast(4).take(5) + " •••• " + last4
        }
    }

    /** The number as printed on the card. Older saves without spaces are grouped in fours for cards and Aadhaar. */
    fun formattedNumber(kind: SecureCardKind?, number: String): String =
        if (number.any { !it.isLetterOrDigit() }) number
        else if (kind == SecureCardKind.BankCard || kind == SecureCardKind.Aadhaar) number.chunked(4).joinToString(" ")
        else number

    fun luhn(digits: String): Boolean {
        var sum = 0
        var double = false
        for (c in digits.reversed()) {
            var n = c - '0'
            if (double) { n *= 2; if (n > 9) n -= 9 }
            sum += n
            double = !double
        }
        return digits.isNotEmpty() && sum % 10 == 0
    }

    /** The first valid card number, kept exactly as printed (with its spaces). */
    private fun luhnNumber(text: String): String? =
        cardRe.findAll(text).map { m -> tidy(m.value) }
            .firstOrNull { v -> v.filter { it.isDigit() }.let { d -> d.length in 13..19 && luhn(d) } }

    /** Strips OCR noise (digits, symbols) and returns a person-like name, or null. */
    private fun asName(raw: String, allowSingleWord: Boolean): String? {
        val line = raw.replace(Regex("[^A-Z .'-]"), " ").replace(Regex("\\s+"), " ").trim()
        if (raw.count { it.isDigit() } > 0 || !holderRe.matches(line)) return null
        val words = line.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || (words.size < 2 && !allowSingleWord)) return null
        if (words.any { it.trim('.', '\'', '-') in notNameWords }) return null
        if (words.sumOf { w -> w.count { it.isLetter() } } < 3) return null
        return line
    }

    private fun isName(line: String): Boolean = asName(line, allowSingleWord = false) != null

    /** On a bank card the name sits below the number and expiry, so prefer the first name after the number. */
    private fun bankHolder(lines: List<String>, number: String): String {
        val digits = number.takeLast(4)
        val numberAt = lines.indexOfFirst { l -> digits.isNotEmpty() && l.filter { it.isDigit() }.endsWith(digits) && l.count { it.isDigit() } >= 12 }
        val after = if (numberAt >= 0) lines.drop(numberAt + 1) else lines
        return after.firstNotNullOfOrNull { asName(it, false) } ?: lines.firstNotNullOfOrNull { asName(it, false) }.orEmpty()
    }

    /** "NAME" / "नाम / NAME" / "NAME : A B" label: the name is on the same line or one of the next two lines. */
    private fun labelledName(lines: List<String>): String {
        for (i in lines.indices) {
            val line = lines[i]
            if (notOwnerLabel.any { it in line }) continue
            val label = Regex("(^|[ /])(CARD ?HOLDER|HOLDER'S NAME|NAME)\\s*[:\\-]?\\s*(.*)$").find(line) ?: continue
            if (line.contains("SURNAME") || line.contains("GIVEN")) continue
            label.groupValues[3].let { rest -> asName(rest, true)?.let { return it } }
            for (j in 1..2) {
                val next = lines.getOrNull(i + j) ?: break
                if (notOwnerLabel.any { it in next }) break
                asName(next, true)?.let { return it }
            }
        }
        return ""
    }

    private fun valueAfter(lines: List<String>, key: String): String? {
        val i = lines.indexOfFirst { key in it }
        if (i < 0) return null
        val same = lines[i].substringAfter(key).substringAfter(')', "").ifBlank { lines[i].substringAfter(key) }
        asName(same.trim(' ', ':', '/', ')', '('), true)?.let { return it }
        return (1..2).firstNotNullOfOrNull { j -> lines.getOrNull(i + j)?.let { asName(it, true) } }
    }

    private fun passportName(lines: List<String>): String {
        val surname = valueAfter(lines, "SURNAME")
        val given = valueAfter(lines, "GIVEN NAME")
        return listOfNotNull(given, surname).joinToString(" ")
    }

    /** Aadhaar has no name label: the name is the line just above the date of birth. */
    private fun nameAboveBirthDate(lines: List<String>): String {
        val i = lines.indexOfFirst { l -> listOf("DOB", "D.O.B", "YEAR OF BIRTH", "DATE OF BIRTH").any { it in l } }
        if (i <= 0) return ""
        return (1..3).firstNotNullOfOrNull { j -> lines.getOrNull(i - j)?.let { asName(it, false) } }.orEmpty()
    }

    // Verhoeff checksum: every real Aadhaar number passes, which lets us tell it from other 12-digit numbers.
    private val verhoeffD = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), intArrayOf(1, 2, 3, 4, 0, 6, 7, 8, 9, 5), intArrayOf(2, 3, 4, 0, 1, 7, 8, 9, 5, 6),
        intArrayOf(3, 4, 0, 1, 2, 8, 9, 5, 6, 7), intArrayOf(4, 0, 1, 2, 3, 9, 5, 6, 7, 8), intArrayOf(5, 9, 8, 7, 6, 0, 4, 3, 2, 1),
        intArrayOf(6, 5, 9, 8, 7, 1, 0, 4, 3, 2), intArrayOf(7, 6, 5, 9, 8, 2, 1, 0, 4, 3), intArrayOf(8, 7, 6, 5, 9, 3, 2, 1, 0, 4),
        intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0),
    )
    private val verhoeffP = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), intArrayOf(1, 5, 7, 6, 2, 8, 3, 0, 9, 4), intArrayOf(5, 8, 0, 3, 7, 9, 6, 1, 4, 2),
        intArrayOf(8, 9, 1, 6, 0, 4, 3, 5, 2, 7), intArrayOf(9, 4, 5, 3, 1, 2, 6, 8, 7, 0), intArrayOf(4, 2, 8, 6, 5, 7, 3, 9, 0, 1),
        intArrayOf(2, 7, 9, 3, 8, 0, 6, 4, 1, 5), intArrayOf(7, 0, 4, 6, 9, 1, 3, 2, 5, 8),
    )

    fun verhoeff(digits: String): Boolean {
        if (digits.length != 12 || digits.any { !it.isDigit() }) return false
        var c = 0
        digits.reversed().forEachIndexed { i, ch -> c = verhoeffD[c][verhoeffP[i % 8][ch - '0']] }
        return c == 0
    }

    private fun dateIn(line: String): LocalDate? {
        val m = dateRe.find(line) ?: return null
        val day = m.groupValues[1].toIntOrNull() ?: return null
        val mon = m.groupValues[2]
        val year = m.groupValues[3].toIntOrNull() ?: return null
        val month = mon.toIntOrNull() ?: Month.values().firstOrNull { it.name.take(3) == mon }?.value ?: return null
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }
}
