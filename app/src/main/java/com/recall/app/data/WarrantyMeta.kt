package com.recall.app.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Everything the Add warranty form collects except the price (stored in the item's amount) and the files. */
data class WarrantyInfo(
    val brand: String? = null,
    val store: String? = null,
    val category: String? = null,
    val purchaseDate: LocalDate? = null,
    val months: Int? = null,
    val serial: String? = null,
    val support: String? = null,
    /** Days before the end to remind, or null for no reminder. */
    val remindDays: Int? = null,
    /** Attachments after the first one; the first lives in the item's filePath so open/share/bin keep working. */
    val extraFiles: List<String> = emptyList(),
    /** Free text that is not part of the structured block (older warranties are all notes). */
    val notes: String = "",
    val currency: String? = null,
) {
    val endDate: LocalDate? get() = if (purchaseDate != null && months != null) purchaseDate.plusMonths(months.toLong()) else null
}

/**
 * Warranty details live in the item's note, like Subscriptions, so no database change is needed:
 *
 *     [warranty]
 *     Brand: Samsung
 *     Purchased: 2026-05-14
 *     [/warranty]
 *     free notes...
 *
 * Older warranties (plain notes, or just a file) have no block and parse to an empty [WarrantyInfo] with the text as notes.
 */
object WarrantyMeta {
    val categories = listOf("Phone", "Appliance", "Laptop", "Audio", "TV", "Watch", "Other")
    val periodPresets = listOf(12, 24)
    val reminderChoices = listOf(7, 14, 30, 60)
    const val DEFAULT_REMIND_DAYS = 30

    private const val OPEN = "[warranty]"
    private const val CLOSE = "[/warranty]"
    private val line = Regex("^([A-Za-z]+):\\s?(.*)$")

    fun parse(note: String?): WarrantyInfo {
        val text = note.orEmpty().replace("\r\n", "\n").trim()
        val lines = text.lines()
        if (lines.firstOrNull()?.trim() != OPEN) return WarrantyInfo(notes = text)
        val end = lines.indexOfFirst { it.trim() == CLOSE }
        if (end < 0) return WarrantyInfo(notes = text)
        val map = HashMap<String, String>()
        lines.subList(1, end).forEach { l -> line.matchEntire(l.trim())?.let { map[it.groupValues[1].lowercase(Locale.ENGLISH)] = it.groupValues[2].trim() } }
        fun v(k: String) = map[k]?.takeIf { it.isNotEmpty() }
        return WarrantyInfo(
            brand = v("brand"), store = v("store"), category = v("category"),
            purchaseDate = v("purchased")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            months = v("months")?.toIntOrNull()?.takeIf { it > 0 },
            serial = v("serial"), support = v("support"),
            remindDays = v("remind")?.toIntOrNull()?.takeIf { it > 0 },
            extraFiles = v("files")?.split('|')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
            notes = lines.drop(end + 1).joinToString("\n").trim(),
            currency = v("currency") ?: v("curr"),
        )
    }

    fun compose(info: WarrantyInfo): String {
        val rows = buildList {
            info.brand?.takeIf { it.isNotBlank() }?.let { add("Brand: ${it.trim()}") }
            info.store?.takeIf { it.isNotBlank() }?.let { add("Store: ${it.trim()}") }
            info.category?.takeIf { it.isNotBlank() }?.let { add("Category: ${it.trim()}") }
            info.purchaseDate?.let { add("Purchased: $it") }
            info.months?.let { add("Months: $it") }
            info.serial?.takeIf { it.isNotBlank() }?.let { add("Serial: ${it.trim()}") }
            info.support?.takeIf { it.isNotBlank() }?.let { add("Support: ${it.trim()}") }
            info.remindDays?.let { add("Remind: $it") }
            info.currency?.takeIf { it.isNotBlank() && it != "₹" }?.let { add("Currency: ${it.trim()}") }
            if (info.extraFiles.isNotEmpty()) add("Files: " + info.extraFiles.joinToString("|"))
        }
        if (rows.isEmpty()) return info.notes.trim()
        val head = (listOf(OPEN) + rows + CLOSE).joinToString("\n")
        return if (info.notes.isBlank()) head else head + "\n" + info.notes.trim()
    }

    /** The note as plain readable lines (no [warranty] tags, no file paths), for sharing and for Ask Recall. */
    fun display(note: String?): String {
        val raw = note.orEmpty()
        if (!raw.trimStart().startsWith(OPEN)) return raw
        val info = parse(raw)
        return listOfNotNull(
            info.brand?.let { "Brand: $it" }, info.store?.let { "Store: $it" }, info.category?.let { "Category: $it" },
            info.purchaseDate?.let { "Purchased: ${it.format(dateFormat)}" }, info.months?.let { "Warranty: ${periodText(it)}" },
            info.serial?.let { "Serial: $it" }, info.support?.let { "Support: $it" }, info.notes.ifBlank { null },
        ).joinToString("\n")
    }

    /** "12 months", "1 month". */
    fun periodText(months: Int): String = if (months == 1) "1 month" else "$months months"

    /** Closest category from the product name, for older warranties that were saved without one. */
    fun guessCategory(title: String): String? {
        val t = title.lowercase(Locale.ENGLISH)
        fun has(vararg k: String) = k.any { it in t }
        return when {
            has("airdope", "airpod", "earbud", "headphone", "earphone", "speaker", "soundbar", "buds", "neckband") -> "Audio"
            has("laptop", "macbook", "notebook", "thinkpad", "ideapad", "vivobook", "pavilion", "inspiron") -> "Laptop"
            has("watch", "band") -> "Watch"
            has("phone", "galaxy", "iphone", "pixel", "redmi", "oneplus", "realme", "vivo", "oppo", "poco", "nothing phone") -> "Phone"
            has("tv", "television", "oled", "qled") -> "TV"
            has("fridge", "refrigerator", "washing", "microwave", "oven", "mixer", "grinder", "cooker", "ac ", "air conditioner", "fan", "geyser", "purifier", "cleaner", "iron") -> "Appliance"
            else -> null
        }
    }

    // -- Days / months left ------------------------------------------------------------------------------------

    /** "18 days left" up to two months out, then "7 months left" / "1 year 2 months left". Past dates read "Expired". */
    fun leftText(end: LocalDate, today: LocalDate = LocalDate.now()): String {
        val days = ChronoUnit.DAYS.between(today, end)
        if (days < 0) return "Expired"
        if (days == 0L) return "Ends today"
        if (days == 1L) return "1 day left"
        if (days <= 60) return "$days days left"
        val total = ChronoUnit.MONTHS.between(today, end).toInt()
        val years = total / 12
        val months = total % 12
        return when {
            years == 0 -> "$months months left"
            months == 0 -> "$years ${if (years == 1) "year" else "years"} left"
            else -> "$years ${if (years == 1) "year" else "years"} $months ${if (months == 1) "month" else "months"} left"
        }
    }

    val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    // -- Paste email -------------------------------------------------------------------------------------------

    /** Best-effort guesses from a pasted order or warranty email. Anything not found stays null / blank for the user to fill. */
    data class Prefill(
        val name: String = "", val brand: String = "", val store: String = "", val purchaseDate: LocalDate? = null,
        val price: Double? = null, val months: Int? = null, val serial: String = "", val support: String = "",
        val currency: String = "₹",
    )

    private val stores = listOf("Amazon", "Flipkart", "Croma", "Reliance Digital", "Vijay Sales", "Myntra", "Tata Cliq", "Apple", "Samsung", "Mi Store", "JioMart", "Meesho")
    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    fun parseCurrency(note: String?): String {
        val text = note.orEmpty().trim()
        val parsed = parse(text)
        if (!parsed.currency.isNullOrBlank()) return parsed.currency
        for (ch in text) {
            if (ch in "$€£¥") return ch.toString()
        }
        return "₹"
    }

    fun detectCurrency(text: String): String {
        if (text.contains('$') || Regex("""(?i)\b(usd|cad|aud|sgd)\b""").containsMatchIn(text)) return "$"
        if (text.contains('€') || Regex("""(?i)\beur\b""").containsMatchIn(text)) return "€"
        if (text.contains('£') || Regex("""(?i)\bgbp\b""").containsMatchIn(text)) return "£"
        if (text.contains('¥') || Regex("""(?i)\bjpy\b""").containsMatchIn(text)) return "¥"
        return "₹"
    }

    fun parseEmail(raw: String): Prefill {
        val text = raw.replace("\r\n", "\n")
        val lower = text.lowercase(Locale.ENGLISH)
        val store = stores.firstOrNull { it.lowercase(Locale.ENGLISH) in lower }.orEmpty()
        val priceMatch = Regex("(?:₹|\\brs\\.?|\\binr|\\$|€|£|¥|\\busd\\b|\\beur\\b|\\bgbp\\b|\\bjpy\\b)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", RegexOption.IGNORE_CASE).find(text)
        val priceTrailingMatch = if (priceMatch == null) {
            Regex("([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:₹|\\brs\\.?|\\binr|\\$|€|£|¥|\\busd\\b|\\beur\\b|\\bgbp\\b|\\bjpy\\b)", RegexOption.IGNORE_CASE).find(text)
        } else null
        val price = (priceMatch?.groupValues?.get(1) ?: priceTrailingMatch?.groupValues?.get(1))?.replace(",", "")?.toDoubleOrNull()
        val currency = detectCurrency(text)
        val months = Regex("(\\d{1,2})\\s*(?:-|\\s)?(year|yr|month)s?\\s*(?:\\w+\\s){0,2}warranty|warranty\\s*(?:period)?\\s*(?:of|:)?\\s*(\\d{1,2})\\s*(year|yr|month)s?", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val n = (m.groupValues[1].ifEmpty { m.groupValues[3] }).toIntOrNull()
            val unit = (m.groupValues[2].ifEmpty { m.groupValues[4] }).lowercase(Locale.ENGLISH)
            n?.let { if (unit.startsWith("y")) it * 12 else it }
        }
        val serial = Regex("(?:imei|serial(?:\\s*(?:no|number))?)\\s*[:#-]?\\s*([A-Za-z0-9 ]{8,24})", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim().orEmpty()
        val support = Regex("(1800[\\s-]?\\d{2,3}[\\s-]?\\d{4,7}|\\+?91[\\s-]?\\d{5}[\\s-]?\\d{5}|\\b\\d{10}\\b)").find(text)?.groupValues?.get(1)?.trim().orEmpty()
        val date = Regex("(?:ordered on|order date|purchase date|purchased on|invoice date|delivered on|date)\\s*[:\\-]?\\s*(\\d{1,2})[\\s/-]([A-Za-z]{3,9}|\\d{1,2})[\\s/,-]*(\\d{2,4})", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let null
            val monthToken = m.groupValues[2]
            val mo = monthToken.toIntOrNull() ?: (monthNames.indexOf(monthToken.take(3).lowercase(Locale.ENGLISH)) + 1).takeIf { it > 0 } ?: return@let null
            var y = m.groupValues[3].toIntOrNull() ?: return@let null
            if (y < 100) y += 2000
            runCatching { LocalDate.of(y, mo, d) }.getOrNull()
        }
        val name = Regex("(?:product|item|model)\\s*(?:name)?\\s*[:\\-]\\s*(.+)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim()?.take(80).orEmpty()
        val brand = name.substringBefore(' ', "").trim()
        return Prefill(name = name, brand = brand, store = store, purchaseDate = date, price = price, months = months, serial = serial, support = support, currency = currency)
    }
}
