package com.recall.app.data

import java.util.Locale

/** What Recall could read from a receipt image: shop name, final amount, currency, date, category, and payment method. */
data class ReceiptGuess(
    val name: String?,
    val total: Double?,
    val currency: String? = null,
    val purchaseDateMillis: Long? = null,
    val category: String? = null,
    val paymentMethod: String? = null,
    val extractedText: String? = null,
)

/** Best-effort, on-device reading of receipt OCR text. Never throws; returns nulls when it is not sure. */
object ReceiptParser {
    // A number that is not part of a date (12/10/2025), a time (12:30) or a phone / id (98-7654).
    private val amount = Regex("""(?<![\d.,/:\-])(\d{1,3}(?:,\d{2,3})+|\d+)(?:\.(\d{1,2}))?(?![\d/:\-])""")
    // Labels that name the final figure outright.
    private val strongTotal = Regex(
        """(?i)\b(grand\s*total|net\s*(?:amount|payable|total|amt|val|value)|amount\s*(?:payable|due)|total\s*[\$₹€£¥]|total\s*(?:payable|amount|amt|due|bill|value|val|price|cost|charge|inr|rs\.?|usd|eur|gbp|jpy|\(inr\)|\(rs\.?\)|\(₹\)|\(\$\)|\(€\)|\(£\)|\(¥\))|tot\.?\s*(?:amount|amt|payable|total)|bill\s*(?:amount|total|value|amt)|balance\s*due|invoice\s*(?:total|value|amount|amt)|inv\.?\s*(?:total|amt|amount)|final\s*(?:amount|total|payable|amt)|order\s*total|total\s*to\s*pay|total\s*[:=])\b""",
    )
    // "Amount paid" / "you pay": usually the total, but on a cash bill it can be the cash handed over, so it ranks last.
    private val paidTotal = Regex("""(?i)\b(amount\s*paid|total\s*paid|payment\s*(?:amount|total|due)?|paid\s*amount|to\s*pay|you\s*pay|paid\s*by\b|cash\s*paid)\b""")
    private val weakTotal = Regex("""(?i)\btotal\b""")
    private val percent = Regex("""\d+(?:\.\d+)?\s*%""")
    private val qtyMark = Regex("""(?i)\b\d+\s*(?:x|pcs?|items?|nos?|qty)\b|\b(?:x|qty|items?)\s*:?\s*\d+\b|@\s*\d+""")
    private val notTheTotal = Regex(
        """(?i)\b(sub\s*-?\s*total|total\s*(?:before\s*tax|before\s*discount|tax|gst|vat|qty|quantity|items?|item|discount|discounts|savings?|saved|cgst|sgst|igst|points?|rewards?|tendered|cash|change|pieces?|pcs?|units?|weight|lines?|excl|excluding|taxable)|(?:taxable|tax|gst|vat|cgst|sgst|igst|cess|points?|rewards?|food|drink|drinks|bar|liquor|item|items|savings?|saved|discount|discounts|coupon|offer|cashback)\s*(?:total|amount|amt|value|val)|taxable\s*(?:amount|total|amt|value|val)|round\s*off|items?\s*total|change\s*(?:due|returned|tendered)?|cash\s*tendered|tendered\s*amount|previous\s*balance|old\s*balance)\b""",
    )
    private val moneyOnly = Regex("""(?i)[\s₹$€£¥]*(?:rs\.?|usd|eur|gbp|jpy)?[\s₹$€£¥]*[\d.,]+\s*(?:/-)?""")
    private val moneyMark = Regex("""(?i)[₹$€£¥]|\brs\b\.?|\binr\b|\busd\b|\beur\b|\bgbp\b|\bjpy\b|\d\.\d{2}\b""")
    private val tendered = Regex("""(?i)\b(cash|change|tendered|received|tendr|balance|card|upi|mrp|rate|price|qty|discount|saving|savings|tax|gst|vat|cgst|sgst|igst|cess|pin|tel|phone|mob|fssai|cin|gstin)\b""")
    private val notAName = Regex(
        """(?i)\b(invoice|receipt|tax|bill|cash\s*memo|gstin|gst|tin|vat|tel|phone|ph|mob|mobile|date|time|www|http|order|table|token|thank|welcome|original|duplicate|customer|copy|address|road|street|floor|pin|cin|fssai|email|e-mail|counter|cashier|server|pos|no)\b|@|\.com""",
    )

    fun parse(text: String): ReceiptGuess {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return ReceiptGuess(null, null, null)
        val currency = detectCurrency(lines)
        val fixed = fixRupeeMisreads(lines)
        val name = guessName(fixed)
        val total = guessTotal(fixed)
        val purchaseDate = detectPurchaseDate(lines)
        val paymentMethod = detectPaymentMethod(lines)
        val category = detectCategory(lines, name)
        return ReceiptGuess(
            name = name,
            total = total,
            currency = currency,
            purchaseDateMillis = purchaseDate,
            category = category,
            paymentMethod = paymentMethod,
            extractedText = text.trim().take(4000).ifBlank { null },
        )
    }

    /**
     * Auto-detects receipt currency from OCR text.
     * Prioritizes currency markers near the total/amount line, then frequency across the receipt.
     */
    fun detectCurrency(lines: List<String>): String? {
        // 1. Direct match on total lines
        for (line in lines) {
            if (strongTotal.containsMatchIn(line) || weakTotal.containsMatchIn(line) || paidTotal.containsMatchIn(line)) {
                findCurrencyIn(line)?.let { return it }
            }
        }

        // 2. Aggregate counts across lines
        var rupeeCount = 0
        var dollarCount = 0
        var euroCount = 0
        var poundCount = 0
        var yenCount = 0

        val rupeeRegex = Regex("""(?i)₹|\brs\b\.?|\binr\b""")
        val dollarRegex = Regex("""(?i)\$|\busd\b|\bus\$|\bcad\b|\baud\b|\bsgd\b""")
        val euroRegex = Regex("""(?i)€|\beur\b""")
        val poundRegex = Regex("""(?i)£|\bgbp\b""")
        val yenRegex = Regex("""(?i)¥|\bjpy\b""")

        for (line in lines) {
            rupeeCount += rupeeRegex.findAll(line).count()
            dollarCount += dollarRegex.findAll(line).count()
            euroCount += euroRegex.findAll(line).count()
            poundCount += poundRegex.findAll(line).count()
            yenCount += yenRegex.findAll(line).count()
            if (line.contains("/-")) rupeeCount++
        }

        val max = maxOf(rupeeCount, dollarCount, euroCount, poundCount, yenCount)
        if (max == 0) return null
        return when (max) {
            dollarCount -> "$"
            euroCount -> "€"
            poundCount -> "£"
            yenCount -> "¥"
            else -> "₹"
        }
    }

    private fun findCurrencyIn(line: String): String? {
        if (line.contains('$') || Regex("""(?i)\b(usd|cad|aud|sgd)\b""").containsMatchIn(line)) return "$"
        if (line.contains('€') || Regex("""(?i)\beur\b""").containsMatchIn(line)) return "€"
        if (line.contains('£') || Regex("""(?i)\bgbp\b""").containsMatchIn(line)) return "£"
        if (line.contains('¥') || Regex("""(?i)\bjpy\b""").containsMatchIn(line)) return "¥"
        if (line.contains('₹') || Regex("""(?i)\b(rs\.?|inr)\b""").containsMatchIn(line) || line.contains("/-")) return "₹"
        return null
    }

    private val decimalAmount = Regex("""(?<![\d.,/:\-])(\d{1,3}(?:,\d{2,3})+|\d+)\.(\d{2})(?!\d)""")
    private val sevenPrefixed = Regex("""(?<![\d.,/:\-])7(\d{2,5}\.\d{2})(?!\d)""")

    /**
     * OCR often reads the ₹ sign as a "7", so ₹350.00 becomes 7350.00. When the receipt shows ₹ / Rs anywhere
     * or nearly every priced figure starts with 7, the 7 is the rupee sign: drop it.
     */
    private fun fixRupeeMisreads(lines: List<String>): List<String> {
        val rs = Regex("""(?i)\brs\b""")
        val hasRupee = lines.any { it.contains('₹') || rs.containsMatchIn(it) }
        val hasOtherCurrency = lines.any {
            it.contains('$') || it.contains('€') || it.contains('£') || it.contains('¥') ||
            Regex("""(?i)\b(usd|eur|gbp|jpy|cad|aud)\b""").containsMatchIn(it)
        }
        if (hasOtherCurrency && !hasRupee) return lines

        val bare = lines.filter { l -> decimalAmount.containsMatchIn(l) && !l.contains('₹') && !rs.containsMatchIn(l) }
        val sevens = bare.count { l -> decimalAmount.findAll(l).any { m -> m.groupValues[1].let { w -> w.startsWith("7") && !w.contains(',') && w.length in 3..6 } } }
        val shouldFix = (sevens >= 1 && hasRupee) || (sevens >= 2 && sevens * 4 >= bare.size * 3)
        if (!shouldFix) return lines
        return lines.map { line ->
            if (line.contains('₹') || rs.containsMatchIn(line)) line else sevenPrefixed.replace(line) { it.groupValues[1] }
        }
    }

    /** OCR often splits or mangles the decimals: "525 .00", "525,00", or uses "525/-" notation. Put them back before reading numbers. */
    private fun tidy(line: String): String = line
        .replace(Regex("""(?<=\d\.\d{2})\s*/[-=]"""), "")
        .replace(Regex("""(?<=\d)\s*/[-=]"""), ".00")
        .replace(Regex("""(\d)\s+([.,])\s*(\d{2})(?![\d,])"""), "$1.$3")
        .replace(Regex("""(?<![\d,])(\d{1,6}),(\d{2})(?![\d,])"""), "$1.$2")

    private fun amountsIn(raw: String): List<Double> {
        val line = tidy(raw).replace(percent, " ").replace(qtyMark, " ")
        return amount.findAll(line).mapNotNull { m ->
            val whole = m.groupValues[1].replace(",", "")
            val cents = m.groupValues[2]
            // 7+ digits with no decimals is a phone, GST or invoice number, not money.
            if (cents.isEmpty() && !m.groupValues[1].contains(',') && whole.length >= 7) return@mapNotNull null
            // 5-6 digit integer with no decimals or commas on a line with address / phone / order / code is not a price
            if (cents.isEmpty() && !m.groupValues[1].contains(',') && whole.length in 5..6 &&
                Regex("""(?i)\b(pin|zip|postal|code|order|tel|phone|ph|mob|mobile|inv|fssai|cin|gstin)\b""").containsMatchIn(raw)) {
                return@mapNotNull null
            }
            val value = (if (cents.isEmpty()) whole else "$whole.$cents").toDoubleOrNull() ?: return@mapNotNull null
            value.takeIf { it > 0 && it < 10_000_000 }
        }.toList()
    }

    /** The figure a "total" line is about: when there are several numbers, prefer ones written like money, then the last. */
    private fun figureOf(line: String): Double? {
        val tidy = tidy(line).replace(percent, " ").replace(qtyMark, " ")
        // If line contains both Total/Amount and trailing payment/tender words (e.g. "Total 500.00 Paid 1000.00 Change 500.00"),
        // cut off before the payment part so the total figure is read instead of cash/change.
        val totalMatch = Regex("""(?i)\b(total|amount|payable|due|bill|balance)\b""").find(tidy)
        val searchLine = if (totalMatch != null) {
            val afterTotal = tidy.substring(totalMatch.range.first)
            val paymentWord = Regex("""(?i)\b(cash|change|tendered|received|tendr)\b""").find(afterTotal)
            if (paymentWord != null && paymentWord.range.first > 0) {
                tidy.substring(0, totalMatch.range.first + paymentWord.range.first)
            } else tidy
        } else tidy

        val money = amount.findAll(searchLine).filter {
            it.groupValues[2].isNotEmpty() || searchLine.substring(0, it.range.first).trimEnd().let { h ->
                h.endsWith("₹") || h.endsWith("$") || h.endsWith("€") || h.endsWith("£") || h.endsWith("¥") ||
                h.lowercase().endsWith("rs") || h.lowercase().endsWith("rs.") || h.lowercase().endsWith("inr") ||
                h.lowercase().endsWith("usd") || h.lowercase().endsWith("eur") || h.lowercase().endsWith("gbp") ||
                h.lowercase().endsWith("jpy")
            }
        }.mapNotNull { amountsIn(it.value).firstOrNull() }.toList()

        return money.lastOrNull() ?: amountsIn(searchLine).lastOrNull() ?: amountsIn(line).lastOrNull()
    }

    private fun guessTotal(lines: List<String>): Double? {
        // Rank 3: grand total / net payable. 2: plain "Total". 1: "Amount paid" (may be cash handed over).
        val best = HashMap<Int, Double>()
        var labelSeen = false
        val items = ArrayList<Double>()
        for ((i, line) in lines.withIndex()) {
            if (notTheTotal.containsMatchIn(line)) continue
            val rank = when {
                strongTotal.containsMatchIn(line) -> 3
                weakTotal.containsMatchIn(line) -> 2
                paidTotal.containsMatchIn(line) -> 1
                else -> {
                    // A priced line of the bill, e.g. "Milk 1L x2 120.00". Used to add the bill up when the total itself was not read.
                    if (!tendered.containsMatchIn(line)) {
                        val tidyLine = tidy(line).replace(percent, " ")
                        val moneyMatch = decimalAmount.findAll(tidyLine).lastOrNull()
                        if (moneyMatch != null) {
                            amountsIn(moneyMatch.value).firstOrNull()?.let(items::add)
                        } else if (moneyMark.containsMatchIn(line)) {
                            amountsIn(tidyLine).lastOrNull()?.let(items::add)
                        }
                    }
                    continue
                }
            }
            if (rank >= 2) labelSeen = true
            var found = figureOf(line)
            // The figure can sit on one of the next lines when OCR reads the label and the amount as separate blocks.
            if (found == null) {
                for (j in i + 1..minOf(i + 4, lines.size - 1)) {
                    val next = lines[j]
                    if (strongTotal.containsMatchIn(next) || weakTotal.containsMatchIn(next)) break
                    // Footer lines: do not continue past thank you, payment confirmation, or card details to grab item prices from column 2
                    if (Regex("""(?i)\b(thank|welcome|visit\s*again|card\b|debit|credit|upi\b|cashier)\b""").containsMatchIn(next)) break
                    if (notTheTotal.containsMatchIn(next) || tendered.containsMatchIn(next)) continue
                    val nextAmounts = amountsIn(next)
                    if (nextAmounts.isNotEmpty()) {
                        found = figureOf(next) ?: nextAmounts.lastOrNull()
                        break
                    }
                }
            }
            if (found != null) {
                // Later lines of the same or higher rank supersede earlier lines (e.g. final net payable after discount / taxes)
                best[rank] = found
            }
        }
        // The total should equal the bill's lines added up. When a labelled figure does, trust it over anything else.
        if (items.size >= 2) {
            val sum = Math.round(items.sum() * 100) / 100.0
            if (best.values.any { Math.abs(it - sum) < 0.01 }) return sum

            // When prices appear in a column where the last number is the sum of previous items (common in multi-column OCR),
            // the last number is the total bill amount.
            val withoutLast = items.dropLast(1)
            val subSum = Math.round(withoutLast.sum() * 100) / 100.0
            if (Math.abs(subSum - items.last()) < 0.05) return items.last()

            // Also check if any item in withoutLast had a misread leading 7 (e.g. ₹350 read as 7350)
            for (idx in withoutLast.indices) {
                val valStr = withoutLast[idx].toLong().toString()
                if (valStr.startsWith("7") && valStr.length in 3..6) {
                    val fixedVal = valStr.substring(1).toDoubleOrNull()
                    if (fixedVal != null) {
                        val fixedSubSum = Math.round((withoutLast.sum() - withoutLast[idx] + fixedVal) * 100) / 100.0
                        if (Math.abs(fixedSubSum - items.last()) < 0.05) return items.last()
                    }
                }
            }
            // What if one of the items had a misread leading 7 (e.g. 7350 instead of 350)?
            for (idx in items.indices) {
                val valStr = items[idx].toLong().toString()
                if (valStr.startsWith("7") && valStr.length in 3..6) {
                    val fixedVal = valStr.substring(1).toDoubleOrNull()
                    if (fixedVal != null) {
                        val fixedSum = Math.round((items.sum() - items[idx] + fixedVal) * 100) / 100.0
                        if (best.values.any { Math.abs(it - fixedSum) < 0.01 }) return fixedSum
                        if (labelSeen && best.isEmpty()) return fixedSum
                    }
                }
            }
        }
        for (rank in 3 downTo 1) best[rank]?.let { return it }
        // A "Total" label whose figure OCR missed (big bold print often is): the bill is the sum of its lines.
        if (labelSeen && items.size >= 2) return Math.round(items.sum() * 100) / 100.0
        // No "total" label: the biggest figure that is not cash handed over or a tax line. Figures that look like money win.
        val usable = lines.filterNot { tendered.containsMatchIn(it) || notTheTotal.containsMatchIn(it) || notAName.containsMatchIn(it) }
        val marked = usable.filter { moneyMark.containsMatchIn(it) }.flatMap(::amountsIn)
        if (marked.isNotEmpty()) return marked.maxOrNull()
        // If no currency mark, prefer decimal numbers over plain integers (which may be order/table/pin codes)
        val decimalFigures = usable.flatMap { l ->
            amount.findAll(tidy(l).replace(percent, " ")).flatMap { m -> amountsIn(m.value) }
        }
        return decimalFigures.ifEmpty { usable.flatMap(::amountsIn) }.maxOrNull()
    }

    private fun guessName(lines: List<String>): String? {
        for (raw in lines.take(10)) {
            val line = raw.trim(' ', '*', '-', '_', '=', '#', '|', '.', ',', ':')
            val letters = line.count { it.isLetter() }
            if (letters < 3 || line.length > 40) continue
            if (letters < line.count { !it.isWhitespace() } * 0.6) continue
            if (notAName.containsMatchIn(line)) continue
            return prettify(line)
        }
        return null
    }

    private fun prettify(line: String): String {
        val letters = line.filter { it.isLetter() }
        if (letters.any { it.isLowerCase() }) return line
        return line.lowercase(Locale.getDefault()).split(' ').filter { it.isNotEmpty() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.getDefault()) } }
    }

    private val isoDateRx = Regex("""\b(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})\b""")
    private val dmyDateRx = Regex("""\b(\d{1,2})[-/.](\d{1,2})[-/.](20\d{2}|\d{2})\b""")
    private val textDateRx = Regex(
        """(?i)\b(\d{1,2})\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*[.,]?\s+(20\d{2}|\d{2})\b""",
    )
    private val monthFirstDateRx = Regex(
        """(?i)\b(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*[.,]?\s+(\d{1,2})[.,]?\s+(20\d{2})\b""",
    )

    private fun monthNumber(abbr: String): Int = when (abbr.lowercase(Locale.ENGLISH).take(3)) {
        "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "may" -> 5; "jun" -> 6
        "jul" -> 7; "aug" -> 8; "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
        else -> 0
    }

    private fun toLocalMillis(year: Int, month: Int, day: Int): Long? {
        val y = if (year < 100) 2000 + year else year
        if (y !in 2005..2035 || month !in 1..12 || day !in 1..31) return null
        return runCatching {
            java.time.LocalDate.of(y, month, day)
                .atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    internal fun detectPurchaseDate(lines: List<String>): Long? {
        val ordered = lines.sortedByDescending {
            Regex("""(?i)\b(date|dt|dated|bill\s*date|invoice\s*date|purchased|txn)\b""").containsMatchIn(it)
        }
        for (line in ordered) {
            isoDateRx.find(line)?.let { m ->
                toLocalMillis(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { return it }
            }
            textDateRx.find(line)?.let { m ->
                val mon = monthNumber(m.groupValues[2])
                toLocalMillis(m.groupValues[3].toInt(), mon, m.groupValues[1].toInt())?.let { return it }
            }
            monthFirstDateRx.find(line)?.let { m ->
                val mon = monthNumber(m.groupValues[1])
                toLocalMillis(m.groupValues[3].toInt(), mon, m.groupValues[2].toInt())?.let { return it }
            }
            dmyDateRx.find(line)?.let { m ->
                val first = m.groupValues[1].toInt()
                val second = m.groupValues[2].toInt()
                val year = m.groupValues[3].toInt()
                val candidate = if (second > 12 && first in 1..12) {
                    toLocalMillis(year, first, second)
                } else {
                    toLocalMillis(year, second, first)
                }
                if (candidate != null) return candidate
            }
        }
        return null
    }

    internal fun detectPaymentMethod(lines: List<String>): String? {
        val joined = lines.joinToString("\n")
        return when {
            Regex("""(?i)\b(upi|gpay|google\s*pay|phonepe|paytm|bhim|vpa)\b""").containsMatchIn(joined) -> "UPI"
            Regex("""(?i)\b(visa|mastercard|master\s*card|rupay|amex|debit\s*card|credit\s*card|pos\s*card|card\s*ending|xxxx\s*\d{4})\b""").containsMatchIn(joined) -> "Card"
            Regex("""(?i)\b(net\s*banking|neft|imps|rtgs|bank\s*transfer)\b""").containsMatchIn(joined) -> "Net Banking"
            Regex("""(?i)\b(apple\s*pay|amazon\s*pay|wallet|paypal)\b""").containsMatchIn(joined) -> "Wallet"
            Regex("""(?i)\b(cash\s*paid|paid\s*by\s*cash|cash\s*tendered|cash\s*memo)\b""").containsMatchIn(joined) -> "Cash"
            else -> null
        }
    }

    internal fun detectCategory(lines: List<String>, merchantName: String?): String? {
        val sample = (merchantName.orEmpty() + "\n" + lines.joinToString("\n")).lowercase(Locale.ENGLISH)
        return when {
            Regex("""\b(cafe|coffee|starbucks|restaurant|bistro|kitchen|pizza|burger|bakery|diner|swiggy|zomato|domino|mcdonald|kfc|subway|bar|grill|biryani|tea|latte|espresso)\b""").containsMatchIn(sample) -> "Food & Dining"
            Regex("""\b(supermarket|mart|grocery|groceries|fresh|organic|produce|milk|bread|veggies|dmart|bigbasket|blinkit|zepto|instamart|walmart|costco|whole\s*foods|trader\s*joe|target)\b""").containsMatchIn(sample) -> "Groceries"
            Regex("""\b(uber|ola|lyft|rapido|metro|airlines|indigo|air\s*india|flight|hotel|resort|booking|makemytrip|irctc|railway|fuel|petrol|diesel|shell|bpcl|hpcl|parking|toll)\b""").containsMatchIn(sample) -> "Travel"
            Regex("""\b(pharmacy|medical|hospital|clinic|doctor|apollo|medplus|1mg|pharmeasy|diagnostic|lab|dental|health|medicine|tablet|capsule)\b""").containsMatchIn(sample) -> "Health"
            Regex("""\b(electricity|water\s*bill|broadband|fiber|airtel|jio|vi\b|postpaid|prepaid|gas\s*bill|utility|internet|telecom|recharge|rent)\b""").containsMatchIn(sample) -> "Bills & Utilities"
            Regex("""\b(apple\s*store|samsung|croma|reliance\s*digital|best\s*buy|electronics|laptop|iphone|charger|cable|ssd|keyboard|mouse|headphones|earbuds|tech)\b""").containsMatchIn(sample) -> "Tech"
            Regex("""\b(amazon|flipkart|myntra|ajio|zara|h&m|uniqlo|nike|adidas|apparel|fashion|clothing|footwear|mall|store|boutique|ikea|decathlon)\b""").containsMatchIn(sample) -> "Shopping"
            else -> null
        }
    }
}
