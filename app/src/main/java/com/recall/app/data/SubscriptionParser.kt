package com.recall.app.data

import com.recall.app.reminders.ReminderParser
import java.time.Clock
import java.time.LocalDate

/** Only explicit values are proposed. Billing period, plan and payment mode are read from the text when they are printed. */
object SubscriptionParser {
    private fun re(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    /** The printed billing cadence, when the document states one explicitly. */
    fun billingPeriod(text: String): String? = when {
        re("\\b(weekly|per week|every week)\\b|/\\s*(wk|week)\\b").containsMatchIn(text) -> "weekly"
        re("\\b(quarterly|every 3 months|every three months|3 months|per quarter)\\b|/\\s*(qtr|quarter)\\b").containsMatchIn(text) -> "quarterly"
        re("\\b(yearly|annual|annually|per year|every year|12 months)\\b|/\\s*(yr|year)\\b").containsMatchIn(text) -> "yearly"
        re("\\b(monthly|per month|every month)\\b|/\\s*(mo|month)\\b").containsMatchIn(text) -> "monthly"
        else -> null
    }

    /** Payment methods printed on receipts and billing screens, in the order they are checked. */
    private val paymentModes = listOf(
        "UPI" to re("\\bUPI\\b"),
        "Google Pay" to re("google\\s?pay|\\bgpay\\b"),
        "Apple Pay" to re("apple\\s?pay"),
        "Amazon Pay" to re("amazon\\s?pay"),
        "PhonePe" to re("phonepe"),
        "Paytm" to re("paytm"),
        "American Express" to re("american\\s?express|\\bamex\\b"),
        "Visa" to re("\\bvisa\\b"),
        "Mastercard" to re("master\\s?card"),
        "Credit card" to re("credit\\s?card"),
        "Debit card" to re("debit\\s?card"),
        "Net banking" to re("net\\s?banking"),
        "Bank transfer" to re("bank\\s?transfer|wire\\s?transfer"),
        "PayPal" to re("paypal"),
    )

    /** Service names that can appear as text. A logo can't be read, so the title is typed by hand in that case. */
    private val knownServices = listOf(
        "Spotify", "Netflix", "Amazon Prime", "Prime Video", "JioHotstar", "Disney+ Hotstar", "Hotstar", "YouTube Premium",
        "YouTube", "Apple Music", "iCloud", "Google One", "ChatGPT", "Claude", "Notion", "LinkedIn", "Zee5", "SonyLIV", "Canva",
    )

    /** Words that announce when a subscription bills or renews. */
    private val billingWords = re("next bill|next payment|next billing|next charge|renews?|renewal|billed on|charged on|due on|due date")

    /** Lines that are screen labels, not the service name. */
    private val genericLine = re("your plan|plan|premium|student|family|individual|payment|paid|upi|manage|billing|subscription|cancel|account|welcome|email|status|next bill|renew|expir|₹|\\$|monthly|yearly|\\d{4}-\\d{2}-\\d{2}")

    fun parse(text: String, clock: Clock = Clock.systemDefaultZone(), ocr: Boolean = false): SubscriptionCandidate {
        val raw = text.trim()
        val lines = raw.lines().map(String::trim).filter { it.isNotEmpty() }
        val moneyPattern = re("(?:₹|rs\\.?|inr|\\$|€|£|¥|\\busd\\b|\\beur\\b|\\bgbp\\b|\\bjpy\\b)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)|([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:₹|rs\\.?|inr|\\$|€|£|¥|\\busd\\b|\\beur\\b|\\bgbp\\b|\\bjpy\\b)")
        val money = moneyPattern.findAll(raw).toList()
        val labeledMoney = lines.asSequence()
            .filter { re("next bill|next payment|next billing|next charge|amount due|billed for|price|monthly|per month|per year|per week|renew").containsMatchIn(it) }
            .flatMap { moneyPattern.findAll(it) }
            .toList()
        val selectedMoney = labeledMoney.singleOrNull() ?: money.singleOrNull()
        val plainLabeledAmount = re("(?:amount(?: due| paid)?|total paid|price|cost)\\s*(?:is|of|for|:|=)?\\s*(?:₹|rs\\.?|inr|\\$|€|£|¥)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)").find(raw)
            ?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
        val amount = selectedMoney?.let { m ->
            (m.groupValues[1].ifEmpty { m.groupValues[2] }).replace(",", "").toDoubleOrNull()
        } ?: plainLabeledAmount ?: if (money.isEmpty() && ocr) ocrAmount(raw) else null

        val detectedCurrency: String? = when {
            re("\\$|\\busd\\b|\\bus\\$").containsMatchIn(raw) -> "$"
            re("€|\\beur\\b").containsMatchIn(raw) -> "€"
            re("£|\\bgbp\\b").containsMatchIn(raw) -> "£"
            re("¥|\\bjpy\\b").containsMatchIn(raw) -> "¥"
            re("₹|\\brs\\.?\\b|\\binr\\b").containsMatchIn(raw) -> "₹"
            else -> null
        }

        // Dates: ISO (2026-10-22), day-first numeric (22/10/2026, common in India), or a month name with a relative word.
        val parsed = ReminderParser.parse(raw, clock)
        val isoDates = re("\\b\\d{4}-\\d{2}-\\d{2}\\b").findAll(raw).toList()
        val numericDates = re("\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d{2})\\b").findAll(raw).toList()
        val explicitDay = re("\\b(?:today|tomorrow|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday|Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\b").containsMatchIn(raw)
        val date: LocalDate? = when {
            isoDates.isEmpty() && numericDates.size == 1 -> dayFirst(numericDates.single())
            isoDates.size == 1 && !explicitDay -> runCatching { LocalDate.parse(isoDates.single().value) }.getOrNull()
            isoDates.isNotEmpty() || parsed.problem?.contains("more than one date") == true -> null
            explicitDay -> parsed.date
            else -> null
        }

        val renewal = billingWords.containsMatchIn(raw)
        val expiry = re("\\b(?:expir(?:e|es|ing|ation)|ends?)\\b").containsMatchIn(raw)
        val freeTrial = re("\\b(?:free\\s*trial|trial(?:\\s*period)?)\\b").containsMatchIn(raw)
        val epoch = date?.atStartOfDay(clock.zone)?.toInstant()?.toEpochMilli()

        val plan = planOf(lines)
        val paymentMode = paymentModes.firstOrNull { it.second.containsMatchIn(raw) }?.first
        // From an image only the plan is kept as a note (the picture stays as the source); typed or pasted text is kept whole.
        val details = if (ocr) (if (plan != null) "Plan: $plan" else "") else (if (plan != null) "Plan: $plan\n" else "") + raw

        val service = knownServices.firstOrNull { name -> re(Regex.escape(name)).containsMatchIn(raw) }
            ?: "Spotify".takeIf { ocr && looksLikeSpotifyPlan(raw) }
        val title = service ?: if (ocr) {
            lines.firstOrNull { line -> line.length in 2..60 && line.any(Char::isLetter) && !genericLine.containsMatchIn(line) }
                .orEmpty().ifBlank { fallbackTitle(lines, plan) }
        } else {
            re("\\b(?:expir(?:e|es|ing|ation)|renews?|renewal|ends?|tomorrow|today|on|at|monthly|yearly)\\b").split(raw).first()
                .replace(re("(?:₹|rs\\.?|inr|\\$|€|£|¥|usd|eur|gbp|jpy)\\s*[0-9][0-9,]*(?:\\.[0-9]{1,2})?|[0-9][0-9,]*(?:\\.[0-9]{1,2})?\\s*(?:₹|rs\\.?|inr|\\$|€|£|¥|usd|eur|gbp|jpy)"), "").trim(' ', ':', ',', '.')
        }

        return SubscriptionCandidate(
            title, details.take(6000), amount,
            renewsAt = epoch.takeIf { !freeTrial && (renewal || !expiry) },
            expiresAt = epoch.takeIf { freeTrial || (expiry && !renewal) },
            paymentMode = paymentMode,
            currency = detectedCurrency,
            isFreeTrial = freeTrial,
        )
    }

    /** Words that only a subscription, plan or renewal screen uses. A shop receipt or a photo of a poster has none of them. */
    private val subscriptionSignals = re("next bill|next payment|next billing|next charge|renews?\\b|renewal|auto[- ]?renew|subscription|membership|free trial|your plan|billing cycle|recurring|billed monthly|monthly plan|weekly plan")

    /** False for an image or text that has nothing to do with a subscription, so nothing is made up from it. */
    fun looksLikeSubscription(text: String): Boolean {
        val raw = text.trim()
        if (raw.isEmpty()) return false
        return knownServices.any { re(Regex.escape(it)).containsMatchIn(raw) } || looksLikeSpotifyPlan(raw) || subscriptionSignals.containsMatchIn(raw)
    }

    /**
     * OCR often drops or garbles the rupee sign, so "Your next bill is for ₹69.00" can come back as "for ?69.00".
     * When no currency symbol was found, a single two-decimal number after "for / of / amount / total / price" is the amount.
     */
    private val billedFor = re("\\b(?:for|of|amount|total|price|paid)\\s*[^\\d\\s]?\\s*([0-9][0-9,]*\\.[0-9]{2})\\b")
    private val standaloneAmount = re("^[^0-9a-zA-Z\\s]?\\s*([0-9][0-9,]*\\.[0-9]{2})\\s*$")

    private fun ocrAmount(raw: String): Double? {
        val labeled = billedFor.findAll(raw).map { it.groupValues[1].replace(",", "") }.distinct().toList()
        if (labeled.size == 1) return labeled.single().toDoubleOrNull()
        val standalone = raw.lines().mapNotNull { line ->
            standaloneAmount.find(line.trim())?.groupValues?.get(1)?.replace(",", "")
        }.distinct()
        if (standalone.size == 1) return standalone.single().toDoubleOrNull()
        return null
    }

    /**
     * Spotify's account page shows only its logo (which OCR can't read) above "Your plan / Premium / Student",
     * so the layout itself is the clue: "Your plan", "Premium" and one of Spotify's plan names.
     */
    private fun looksLikeSpotifyPlan(raw: String): Boolean =
        re("\\byour plan\\b").containsMatchIn(raw) && re("\\bpremium\\b").containsMatchIn(raw) &&
            re("\\b(?:individual|student|duo|family|mini)\\b").containsMatchIn(raw)

    /** When nothing in the image names the service, "Premium Student" beats an empty name the user must type. */
    private fun fallbackTitle(lines: List<String>, plan: String?): String {
        if (plan == null) return ""
        val i = lines.indexOfFirst { billingWords.containsMatchIn(it) }
        val head = lines.getOrNull(i - 2)?.takeIf {
            it.length in 2..20 && it.none(Char::isDigit) && !re("your plan|payment|method").containsMatchIn(it)
        }
        return listOfNotNull(head, plan).joinToString(" ")
    }

    /** "22/10/2026" is read as 22 October 2026. Two-digit years are taken as 20xx. */
    private fun dayFirst(m: MatchResult): LocalDate? = runCatching {
        val day = m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        var year = m.groupValues[3].toInt()
        if (year < 100) year += 2000
        LocalDate.of(year, month, day)
    }.getOrNull()

    /**
     * The plan is the line printed just above the billing sentence, e.g. "Student" in
     * "Premium / Student / Your next bill is for ₹69 on 22/10/2026".
     */
    private fun planOf(lines: List<String>): String? {
        val i = lines.indexOfFirst { billingWords.containsMatchIn(it) }
        if (i <= 0) return null
        val above = lines[i - 1]
        return above.takeIf {
            it.length in 2..30 && it.any(Char::isLetter) && !it.any(Char::isDigit) &&
                !re("your plan|^plan$|payment|method").containsMatchIn(it)
        }
    }
}
