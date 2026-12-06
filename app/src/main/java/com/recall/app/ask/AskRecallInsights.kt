package com.recall.app.ask

import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import com.recall.app.data.local.ReminderEntity
import com.recall.app.data.local.ReplayEventEntity
import com.recall.app.data.IndianFestivals
import com.recall.app.data.SpecialDay
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

import com.recall.app.ui.navigation.Routes

/** What a question about the person's own saved items is asking for. */
enum class InsightKind {
    Expiring, Renewing, Spend, SubscriptionCost, Count, WhenDue, Reminders, Priciest, DueBefore, ItemCost,
    CompareSpend, CompareSubscriptions, Timeline, Briefing,
    /** Everything due in the next 7 days: reminders, renewals, warranty expiries, festivals. */
    ComingUp,
    /** How much space Recall's own data takes. Measured by the chat itself, not by [AskRecallInsights.answer]. */
    Storage
}

/** The time span a question mentions. Null on a query means none was said. */
enum class InsightRange { Today, Tomorrow, Week, Month, LastMonth, Year, All }

/**
 * [subject] depends on the kind: "warranty" / "subscription" to narrow Expiring and Renewing, a Library category
 * ("Receipts", "Warranties", "Subscriptions", "Reminders") for Count, and the words of an item name for WhenDue.
 */
data class InsightQuery(val kind: InsightKind, val range: InsightRange? = null, val subject: String? = null)

data class InsightItem(
    val title: String,
    val subtitle: String,
    val badge: String,
    val isAccent: Boolean = false,
    val category: String = "Library",
    val route: String? = null,
    val itemId: Long? = null,
    /** Short date for the result row, such as "Tue 27 Oct". Null when [subtitle] already says it. */
    val dateLabel: String? = null,
    /** Status tag for the result row, such as "2 days left". Null falls back to [badge]. */
    val tag: String? = null,
    /** True when the tag should read as a warning (the date is close). */
    val tagUrgent: Boolean = false,
    /** The calendar day, for the "Next 7 days" card's date tile. Null on rows that do not need it. */
    val date: java.time.LocalDate? = null,
    /** Whole days from today to [date] (0 = today). Null when [date] is null. */
    val daysAway: Int? = null,
)

/**
 * One receipt that went into a spending comparison. Only a title, a short date and an amount: it lives in memory for
 * the chat card and is never written to the saved chat history.
 */
data class SpendReceipt(
    val id: Long,
    val title: String,
    val dateLabel: String,
    val amountText: String,
    val thisMonth: Boolean,
    val route: String,
)

/**
 * The numbers behind "did I spend more this month than last month?", so the chat can draw a card instead of reading
 * a sentence. [lastTotal] is null when last month has no receipt with an amount.
 */
data class SpendComparison(
    val thisMonthName: String,
    val lastMonthName: String,
    val thisTotal: Double,
    val lastTotal: Double?,
    val thisCount: Int,
    val lastCount: Int,
    val receipts: List<SpendReceipt>,
    val explanation: String,
) {
    val receiptCount: Int get() = thisCount + lastCount
    val difference: Double? get() = lastTotal?.let { thisTotal - it }
    /** Whole-number percent, same rounding as the sentence Echo says. Null with no last-month total. */
    val percent: Long? get() = lastTotal?.takeIf { it > 0.0 }?.let { Math.round(Math.abs((thisTotal - it) / it * 100.0)) }

    /** One short line for the chat. The full sentence Echo speaks stays in [InsightAnswer.text]. */
    val headline: String
        get() {
            val diff = difference
                ?: return "You spent ${AskRecallInsights.money(thisTotal)} in $thisMonthName. $lastMonthName has no receipt with an amount to compare."
            val amount = AskRecallInsights.money(Math.abs(diff))
            return when {
                diff > 0.0 -> "You spent $amount more than in $lastMonthName."
                diff < 0.0 -> "You spent $amount less than in $lastMonthName."
                else -> "You spent the same as in $lastMonthName."
            }
        }

    /** "15% more", "15% less", "About the same" or "No change". Null with no last-month total. */
    val differenceText: String?
        get() {
            val diff = difference ?: return null
            val pct = percent ?: return null
            return when {
                diff == 0.0 -> "No change"
                pct == 0L -> "About the same"
                diff > 0.0 -> "$pct% more"
                else -> "$pct% less"
            }
        }

    /** Spoken description of the two-bar chart, for screen readers. */
    val chartDescription: String
        get() {
            val now = "$thisMonthName ${AskRecallInsights.money(thisTotal, "")} rupees"
            val before = lastTotal?.let { "$lastMonthName ${AskRecallInsights.money(it, "")} rupees" }
            return if (before == null) now else "$now, $before"
        }
}

/** [openCategory] is a Library category name the chat can offer to open (see [AskRecallSearch.categoryRoute]). */
data class InsightAnswer(
    val text: String,
    val openCategory: String? = null,
    val items: List<InsightItem> = emptyList(),
    val provenanceText: String? = null,
    /** Set only for spending comparisons. */
    val comparison: SpendComparison? = null,
    /** Set only for the Storage shortcut: where the space goes and what is safe to clear. */
    val storage: StorageReport? = null,
)

/**
 * Answers questions about saved receipts, warranties, subscriptions and reminders straight from the data, on the
 * device: "when does Netflix renew", "what expires this week", "how much did I spend this month".
 * No Android dependencies. A question is only treated as an insight when every word in it is understood, so a
 * request such as "how much did I spend on dinner" still goes to normal search instead of getting a wrong total.
 */
object AskRecallInsights {
    private fun re(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private val wordPattern = Regex("[\\p{L}\\p{N}\\p{M}]+")
    private fun words(text: String) = wordPattern.findAll(text.lowercase(Locale.ROOT)).map { it.value }.toList()

    private val itemNameStops = setOf(
        "my", "the", "a", "an", "our", "of", "for", "on", "in", "to", "is", "are", "and",
        "subscription", "subscriptions", "warranty", "warranties", "plan", "reminder", "reminders",
    )
    private val common = setOf("what", "which", "whats", "s", "is", "are", "was", "there", "any", "anything", "show", "list", "me", "do", "did", "i", "have", "my", "the", "all", "a", "an", "of", "to", "be", "now")
    private val rangeWords = setOf("today", "tomorrow", "this", "next", "last", "week", "weeks", "month", "months", "year", "years", "days", "day", "7", "30", "soon", "coming", "up", "in", "within", "upcoming", "so", "far", "overall", "altogether", "ever", "total", "time")
    private val expiryVocab = common + rangeWords + setOf("expire", "expires", "expiring", "ends", "ending", "end", "running", "runs", "out", "due", "warranty", "warranties", "subscription", "subscriptions", "items", "things", "stuff", "for")
    private val renewVocab = common + rangeWords + setOf("renew", "renews", "renewing", "renewal", "renewals", "due", "subscription", "subscriptions", "items", "things", "stuff", "for", "up")
    private val spendVocab = common + rangeWords + setOf("how", "much", "spend", "spent", "spending", "on", "sum", "receipt", "receipts", "have", "i", "much")
    private val countVocab = common + setOf("how", "many", "receipt", "receipts", "warranty", "warranties", "subscription", "subscriptions", "reminder", "reminders", "saved", "stored", "total", "active", "upcoming", "in", "got", "kept")
    private val costVocab = common + rangeWords + setOf("how", "much", "pay", "paying", "spend", "spent", "spending", "for", "on", "per", "monthly", "month", "a", "every", "yearly", "annual", "annually", "cost", "costs", "subscription", "subscriptions", "combined", "total", "all", "my")

    private val whenDue = re(
        "^when(?:'s| is| are| does| do| will| did)?\\s+(?:my |the |our )?(.+?)\\s+" +
            "(?:renews?|renewing|renewal|renewal date|expires?|expiring|expiry|expiry date|expiration|ends?|ending|due|due date|runs? out|running out)(?:\\s+next)?$",
    )

    /** Null means "not a question I answer from data": the caller carries on with normal routing. */
    fun parse(input: String): InsightQuery? {
        val text = input.trim().trimEnd('.', '!', '?').lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        if (text.isEmpty() || text.length > 140) return null
        val range = rangeOf(text)
        val all = words(text)

        // Briefing questions
        val briefingPatterns = re("^(?:(?:mujhe\\s+batao|batao)\\s+)?(?:what did i miss|what did we miss|morning briefing|daily briefing|catch me up|brief me|today'?s briefing|todays briefing|daily update|aaj ka update|aaj kya hai|kya miss kiya|kya miss hua)$")
        if (briefingPatterns.containsMatchIn(text)) return InsightQuery(InsightKind.Briefing)

        // "What's coming up": the next 7 days in one list (the chip on the Echo start screen asks exactly this)
        if (re("^(?:(?:what['’]?s|what is|whats|show(?: me)?|my)\\s+)?(?:coming up|upcoming)(?:\\s+(?:this week|next 7 days|in the next 7 days|soon))?$").containsMatchIn(text))
            return InsightQuery(InsightKind.ComingUp)

        // "How much storage am I using": the size of Recall's own data
        if (re("^(?:(?:show|check|what['’]?s|whats|what is)\\s+(?:my\\s+|the\\s+)?)?(?:recall\\s+)?(?:storage|storage used|storage usage|space used)$").containsMatchIn(text) ||
            re("^how much (?:storage|space)(?: (?:am i using|is used|is recall using|does recall use))?$").containsMatchIn(text))
            return InsightQuery(InsightKind.Storage)

        // Compare / Trend questions
        val isCompareWord = re("\\b(?:compare|compared|comparing|comparison|trend|trends)\\b").containsMatchIn(text) ||
            re("\\b(?:more|less|higher|lower)\\b.*\\b(?:this month|last month)\\b").containsMatchIn(text) ||
            re("\\bhow does this month compare\\b").containsMatchIn(text) ||
            re("\\b(?:did i spend more|am i spending more|kya pichle mahine se zyada kharcha|zyada kharcha)\\b").containsMatchIn(text)
        if (isCompareWord) {
            val isSub = re("\\b(?:subscriptions?|plans?|memberships?)\\b").containsMatchIn(text)
            if (isSub) return InsightQuery(InsightKind.CompareSubscriptions)
            val isSpend = re("\\b(?:spen[dt]|spending|receipts?|expenses?|bills?|costs?|kharcha)\\b").containsMatchIn(text) ||
                re("\\b(?:this month|last month|is mahine|pichle mahine)\\b").containsMatchIn(text)
            if (isSpend) return InsightQuery(InsightKind.CompareSpend)
        }

        // Timeline questions
        val hindiDayMap = mapOf(
            "somwar" to "monday", "mangalwar" to "tuesday", "budhwar" to "wednesday",
            "guruwar" to "thursday", "shukrawar" to "friday", "shaniwar" to "saturday", "ravivar" to "sunday"
        )
        val timelineAsk = re("^(?:what did (?:i|we)|what have i|what'd i)\\s+(?:save|add|do|record|put|store)\\s+(?:on\\s+|last\\s+)?(yesterday|today|this week|last week|monday|tuesday|wednesday|thursday|friday|saturday|sunday)(?:\\s+last)?$")
        timelineAsk.matchEntire(text)?.let { m ->
            val raw = m.groupValues[1]
            val span = when (raw) {
                "this week" -> "week"
                "last week" -> "last_week"
                else -> raw
            }
            return InsightQuery(InsightKind.Timeline, subject = span)
        }
        val hinglishAsk = re("^(kal|aaj|is hafte|is week|pichle hafte|last week)\\s+(?:maine\\s+)?(?:kya\\s+)?(?:save|add|store)?\\s*(?:kiya)?(?:\\s+tha)?$")
        hinglishAsk.matchEntire(text)?.let { m ->
            val rawSpan = m.groupValues[1]
            val span = when (rawSpan) {
                "kal" -> "yesterday"
                "aaj" -> "today"
                "is hafte", "is week" -> "week"
                "pichle hafte", "last week" -> "last_week"
                else -> rawSpan
            }
            return InsightQuery(InsightKind.Timeline, subject = span)
        }
        val hinglishDayAsk = re("^pichle\\s+(somwar|mangalwar|budhwar|guruwar|shukrawar|shaniwar|ravivar)\\s+(?:maine\\s+)?kya\\s+(?:save|add|store)?\\s*(?:kiya)?(?:\\s+tha)?$")
        hinglishDayAsk.matchEntire(text)?.let { m ->
            val day = hindiDayMap[m.groupValues[1]] ?: m.groupValues[1]
            return InsightQuery(InsightKind.Timeline, subject = day)
        }

        whenDue.matchEntire(text)?.let { match ->
            val tokens = words(match.groupValues[1]).filter { it !in itemNameStops && it.length > 1 }
            if (tokens.isNotEmpty()) return InsightQuery(InsightKind.WhenDue, subject = tokens.joinToString(" "))
        }

        val subscriptionWord = re("\\b(?:subscriptions?|renewals?)\\b").containsMatchIn(text)
        val moneyWord = re("\\b(?:how much|cost|costs|spend|spent|spending|pay|paying|monthly|per month|a month|total)\\b").containsMatchIn(text)
        if (subscriptionWord && moneyWord && !re("\\bexpir").containsMatchIn(text) && all.all { it in costVocab })
            return InsightQuery(InsightKind.SubscriptionCost)

        if (re("^how many\\b").containsMatchIn(text) && all.all { it in countVocab }) {
            val subject = when {
                re("\\breceipts?\\b").containsMatchIn(text) -> "Receipts"
                re("\\bwarrant(?:y|ies)\\b").containsMatchIn(text) -> "Warranties"
                re("\\bsubscriptions?\\b").containsMatchIn(text) -> "Subscriptions"
                re("\\breminders?\\b").containsMatchIn(text) -> "Reminders"
                else -> null
            }
            if (subject != null) return InsightQuery(InsightKind.Count, subject = subject)
        }

        val spendAsk = re("^how much\\b.*\\b(?:spen[dt]|spending)\\b|^(?:total|sum)\\b.*\\breceipts?\\b|^(?:my )?receipts? (?:total|sum)\\b|^(?:what(?:'s| is| was) )?(?:my |the )?(?:total )?spending\\b")
        val hinglishSpend = re("\\b(?:kitna\\s+kharcha(?:\\s+hua)?|ka\\s+kharcha|kharcha\\s+kitna|kul\\s+kharcha)\\b").containsMatchIn(text)
        if ((spendAsk.containsMatchIn(text) && all.all { it in spendVocab }) || hinglishSpend) return InsightQuery(InsightKind.Spend, range ?: InsightRange.Month)

        val asks = re("^(?:what|which|anything|any|show|list|do i have|are there|is there|whats)\\b")
        val hinglishExpiring = re("\\b(?:kya\\s+expire\\s+hone\\s+wala\\s+hai|kya\\s+khatam\\s+hone\\s+wala\\s+hai)\\b").containsMatchIn(text)
        if (hinglishExpiring || (asks.containsMatchIn(text) && re("\\b(?:expir(?:e|es|ing)|ends?|ending|running out|runs out)\\b").containsMatchIn(text) && all.all { it in expiryVocab }))
            return InsightQuery(InsightKind.Expiring, range ?: InsightRange.Month, narrow(text))
        if ((asks.containsMatchIn(text) || re("^(?:my )?(?:upcoming|next|coming up)\\b").containsMatchIn(text)) &&
            re("\\b(?:renew(?:s|ing|al|als)?)\\b").containsMatchIn(text) && all.all { it in renewVocab })
            return InsightQuery(InsightKind.Renewing, range ?: InsightRange.Month, narrow(text))

        // "which subscription costs the most", "what's my cheapest plan"
        val rankVocab = common + setOf("subscription", "subscriptions", "plan", "plans", "membership", "memberships", "cost", "costs", "costing",
            "most", "least", "expensive", "cheapest", "priciest", "costliest", "highest", "lowest", "biggest", "smallest", "one", "pay", "paying",
            "for", "per", "month", "monthly", "am", "i", "am")
        if (re("^(?:which|what|whats|show|tell)\\b").containsMatchIn(text) &&
            re("\\b(?:subscriptions?|plans?|memberships?)\\b").containsMatchIn(text) && all.all { it in rankVocab }) {
            val least = re("\\b(?:least|lowest|cheapest|smallest)\\b").containsMatchIn(text)
            val most = re("\\b(?:most|highest|costliest|priciest|biggest|expensive)\\b").containsMatchIn(text)
            if (least || most) return InsightQuery(InsightKind.Priciest, subject = if (least) "least" else "most")
        }

        // "what's due before friday"
        re("^(?:what(?:'s| is| are)?|whats|which|anything|any|show(?: me)?|list)\\s+(?:things\\s+|items\\s+|stuff\\s+)?(?:is\\s+|are\\s+)?" +
            "(?:coming\\s+up|due|expiring|renewing|ending|happening)\\s+(?:before|by|until|till)\\s+(?:this\\s+|next\\s+|the\\s+)?" +
            "(monday|tuesday|wednesday|thursday|friday|saturday|sunday|weekend)$").matchEntire(text)?.let { m ->
            val day = m.groupValues[1]
            return InsightQuery(InsightKind.DueBefore, subject = if (day == "weekend") "saturday" else day)
        }

        // "how much is my netflix"
        re("^how much (?:is|does)\\s+(?:my |the |our )?(.+)$").matchEntire(text)?.let { m ->
            val noise = setOf("cost", "costs", "it", "this", "that", "a", "month", "per", "monthly", "yearly", "year", "me", "every", "annual")
            val banned = setOf("spend", "spent", "pay", "total", "all", "everything", "money")
            val tokens = words(m.groupValues[1]).filter { it !in itemNameStops && it !in noise && it.length > 1 }
            if (tokens.size in 1..3 && tokens.none { it in banned })
                return InsightQuery(InsightKind.ItemCost, subject = tokens.joinToString(" "))
        }
        return null
    }

    private fun narrow(text: String): String? {
        val warranty = re("\\bwarrant(?:y|ies)\\b").containsMatchIn(text)
        val subscription = re("\\bsubscriptions?\\b").containsMatchIn(text)
        return when { warranty && !subscription -> "warranty"; subscription && !warranty -> "subscription"; else -> null }
    }

    private fun rangeOf(text: String): InsightRange? = when {
        re("\\b(?:last month|pichle mahine)\\b").containsMatchIn(text) -> InsightRange.LastMonth
        re("\\b(?:today|aaj)\\b").containsMatchIn(text) -> InsightRange.Today
        re("\\b(?:tomorrow|kal)\\b").containsMatchIn(text) -> InsightRange.Tomorrow
        re("\\b(?:this week|next 7 days|next week|7 days|week|is hafte)\\b").containsMatchIn(text) -> InsightRange.Week
        re("\\b(?:this month|next 30 days|30 days|next month|month|soon|upcoming|is mahine)\\b").containsMatchIn(text) -> InsightRange.Month
        re("\\b(?:this year|year|is saal)\\b").containsMatchIn(text) -> InsightRange.Year
        re("\\b(?:all time|ever|in total|so far|overall|altogether)\\b").containsMatchIn(text) -> InsightRange.All
        else -> null
    }

    // ---------------------------------------------------------------- answers

    private val dayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val dayYearFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    /** "today", "tomorrow", "15 Oct (in 5 days)", "3 Oct (12 days ago)". */
    internal fun dayText(date: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, date)
        val label = date.format(if (date.year == today.year) dayFormat else dayYearFormat)
        return when {
            days == 0L -> "today"
            days == 1L -> "tomorrow"
            days == -1L -> "yesterday"
            days in 2L..60L -> "$label (in $days days)"
            days < 0L && days >= -60L -> "$label (${-days} days ago)"
            else -> label
        }
    }

    /** "Today", "Tomorrow" or "5 days left" for the status tag on a result row. */
    internal fun daysLeftTag(days: Long): String = when {
        days <= 0L -> "Today"
        days == 1L -> "Tomorrow"
        else -> "$days days left"
    }

    /** Warning tone when the date is three days away or less. */
    internal fun isUrgent(days: Long): Boolean = days <= 3L

    internal fun money(amount: Double, symbol: String = "₹"): String {
        val rounded = Math.round(amount * 100.0) / 100.0
        val text = if (rounded % 1.0 == 0.0) String.format(Locale.ENGLISH, "%,d", rounded.toLong()) else String.format(Locale.ENGLISH, "%,.2f", rounded)
        return symbol + text
    }

    private fun plural(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "$n $many"

    private fun dueMillis(item: KnowledgeEntity): Long? =
        if (item.type == KnowledgeType.SUBSCRIPTION.name) item.renewsAt ?: item.expiresAt else item.expiresAt

    private fun dateOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** The items of one kind that may be read: null when its whole card is locked. Individually locked items are left out. */
    private fun visible(knowledge: List<KnowledgeEntity>, type: KnowledgeType, category: String, locked: Set<String>): List<KnowledgeEntity>? =
        if ("category-$category" in locked) null
        else knowledge.filter { it.type == type.name && "knowledge-${it.id}" !in locked }

    private fun lockedNote(names: List<String>) =
        if (names.isEmpty()) "" else " " + names.joinToString(" and ") + (if (names.size == 1) " is" else " are") + " locked, so I left " + (if (names.size == 1) "it" else "them") + " out."

    fun answer(
        query: InsightQuery,
        knowledge: List<KnowledgeEntity>,
        reminders: List<ReminderEntity>,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        lockedKeys: Set<String> = emptySet(),
        replayEvents: List<ReplayEventEntity> = emptyList(),
        specialDays: List<SpecialDay> = emptyList(),
        briefingEnabled: Boolean = true,
    ): InsightAnswer {
        val today = dateOf(now, zone)
        return when (query.kind) {
            InsightKind.Expiring -> due(query, knowledge, today, zone, lockedKeys, renewals = false)
            InsightKind.Renewing -> due(query, knowledge, today, zone, lockedKeys, renewals = true)
            InsightKind.Spend -> spend(query, knowledge, today, zone, lockedKeys)
            InsightKind.SubscriptionCost -> subscriptionCost(knowledge, now, lockedKeys)
            InsightKind.Count -> count(query, knowledge, reminders, now, lockedKeys)
            InsightKind.WhenDue -> whenDue(query, knowledge, reminders, now, today, zone, lockedKeys)
            InsightKind.Reminders -> upcoming(reminders, now, today, zone)
            InsightKind.Priciest -> priciest(query, knowledge, now, lockedKeys)
            InsightKind.DueBefore -> dueBefore(query, knowledge, reminders, now, today, zone, lockedKeys)
            InsightKind.ItemCost -> itemCost(query, knowledge, now, today, zone, lockedKeys)
            InsightKind.CompareSpend -> compareSpend(knowledge, today, zone, lockedKeys)
            InsightKind.CompareSubscriptions -> compareSubscriptions(knowledge, now, today, zone, lockedKeys)
            InsightKind.Timeline -> timeline(query.subject ?: "yesterday", replayEvents, today, zone, lockedKeys)
            InsightKind.Briefing -> briefing(knowledge, reminders, specialDays, now, today, zone, lockedKeys, briefingEnabled)
            InsightKind.ComingUp -> comingUp(knowledge, reminders, specialDays, now, today, zone, lockedKeys)
            // Storage needs the phone's files, so the chat measures it itself and never reaches this branch.
            InsightKind.Storage -> InsightAnswer("I couldn't measure your storage just now. Try again in a moment.")
        }
    }

    private class Due(val id: Long, val title: String, val date: LocalDate, val what: String)

    private fun due(query: InsightQuery, knowledge: List<KnowledgeEntity>, today: LocalDate, zone: ZoneId, locked: Set<String>, renewals: Boolean): InsightAnswer {
        val windowDays = when (query.range) { InsightRange.Today -> 0L; InsightRange.Tomorrow -> 1L; InsightRange.Week -> 7L; else -> 30L }
        val span = when (query.range) { InsightRange.Today -> "today"; InsightRange.Tomorrow -> "by tomorrow"; InsightRange.Week -> "in the next 7 days"; else -> "in the next 30 days" }
        val skipped = mutableListOf<String>()
        val list = mutableListOf<Due>()
        if (!renewals && query.subject != "subscription") {
            val warranties = visible(knowledge, KnowledgeType.WARRANTY, "Warranties", locked)
            if (warranties == null) skipped += "Warranties"
            else warranties.forEach { item -> item.expiresAt?.let { list += Due(item.id, item.title, dateOf(it, zone), "warranty expires") } }
        }
        if (query.subject != "warranty") {
            val subs = visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked)
            if (subs == null) skipped += "Subscriptions"
            else subs.forEach { item ->
                if (renewals) item.renewsAt?.let { list += Due(item.id, item.title, dateOf(it, zone), "renews") }
                else if (item.renewsAt == null) item.expiresAt?.let { list += Due(item.id, item.title, dateOf(it, zone), "ends") }
            }
        }
        val inWindow = list.filter { !it.date.isBefore(today) && ChronoUnit.DAYS.between(today, it.date) <= windowDays }.sortedBy { it.date }
        val verb = if (renewals) "renews" else "expires"
        val text = if (inWindow.isEmpty()) "Nothing $verb $span.${lockedNote(skipped)}"
        else buildString {
            append("Here's what $verb $span:")
            inWindow.take(6).forEach { append("\n• ${it.title} — ${it.what} ${dayText(it.date, today)}") }
            if (inWindow.size > 6) append("\n…and ${inWindow.size - 6} more.")
            append(lockedNote(skipped))
        }
        val category = when {
            inWindow.isEmpty() -> null
            inWindow.all { it.what == "warranty expires" } -> "Warranties"
            inWindow.none { it.what == "warranty expires" } -> "Subscriptions"
            else -> null
        }
        val items = inWindow.take(5).mapIndexed { idx, item ->
            val dayBadge = "${item.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}\n${item.date.dayOfMonth} ${item.date.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}"
            InsightItem(
                title = item.title,
                subtitle = "Library · ${item.what.replaceFirstChar { c -> c.uppercase() }}",
                badge = dayBadge,
                isAccent = (idx == 0),
                category = if (item.what.contains("warranty")) "Warranties" else "Subscriptions",
                route = Routes.expiryDetail(item.id),
                itemId = item.id,
                dateLabel = "${item.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)} ${item.date.format(dayFormat)}",
                tag = daysLeftTag(ChronoUnit.DAYS.between(today, item.date)),
                tagUrgent = isUrgent(ChronoUnit.DAYS.between(today, item.date)),
            )
        }
        val provNoun = if (renewals) "subscription" else (if (inWindow.all { it.what == "warranty expires" }) "warranty" else "item")
        val provPlural = if (renewals) "subscriptions" else (if (inWindow.all { it.what == "warranty expires" }) "warranties" else "items")
        val prov = if (inWindow.isEmpty()) null else "from ${plural(inWindow.size, provNoun, provPlural)}"
        return InsightAnswer(text, category, items, prov)
    }

    private val splitNote = Regex("Split between (\\d+) people", RegexOption.IGNORE_CASE)

    private fun inRange(range: InsightRange, date: LocalDate, today: LocalDate): Boolean = when (range) {
        InsightRange.Today, InsightRange.Tomorrow -> date == today
        InsightRange.Week -> !date.isBefore(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) && !date.isAfter(today)
        InsightRange.Month -> date.year == today.year && date.month == today.month
        InsightRange.LastMonth -> { val last = today.minusMonths(1); date.year == last.year && date.month == last.month }
        InsightRange.Year -> date.year == today.year
        InsightRange.All -> true
    }

    private fun spend(query: InsightQuery, knowledge: List<KnowledgeEntity>, today: LocalDate, zone: ZoneId, locked: Set<String>): InsightAnswer {
        val receipts = visible(knowledge, KnowledgeType.RECEIPT, "Receipts", locked)
            ?: return InsightAnswer("Receipts is locked. Unlock it in Library and ask again.")
        val range = query.range ?: InsightRange.Month
        val label = when (range) {
            InsightRange.Today, InsightRange.Tomorrow -> "today"; InsightRange.Week -> "this week"; InsightRange.Month -> "this month"
            InsightRange.LastMonth -> "last month"; InsightRange.Year -> "this year"; InsightRange.All -> "in total"
        }
        val inside = receipts.filter { inRange(range, dateOf(it.createdAt, zone), today) }
        val amounts = inside.mapNotNull { r -> r.amount?.takeIf { it > 0.0 }?.let { r to it } }
        if (amounts.isEmpty()) {
            val extra = if (inside.isEmpty()) "I don't see any receipts $label." else "${plural(inside.size, "receipt")} $label, but none has an amount saved."
            return InsightAnswer("$extra Add the total when you save a receipt and I can add them up.", "Receipts")
        }
        val total = amounts.sumOf { it.second }
        val share = amounts.sumOf { (receipt, amount) ->
            val people = receipt.note?.let { splitNote.find(it)?.groupValues?.get(1)?.toIntOrNull() }?.takeIf { it >= 2 } ?: 1
            amount / people
        }
        val missing = inside.size - amounts.size
        val text = buildString {
            append("You've spent ${money(total)} across ${plural(amounts.size, "receipt")} $label.")
            if (Math.round(share * 100.0) != Math.round(total * 100.0)) append(" Your share after splitting bills is ${money(share)}.")
            if (missing > 0) append(" ${plural(missing, "receipt")} ${if (missing == 1) "has" else "have"} no amount saved.")
        }
        val maxAmt = amounts.maxOfOrNull { it.second } ?: 0.0
        val items = amounts.take(5).map { (receipt, amt) ->
            val created = dateOf(receipt.createdAt, zone)
            val dateStr = "${created.dayOfMonth} ${created.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}"
            val noteDesc = receipt.note?.takeIf { it.isNotBlank() } ?: "Receipt"
            InsightItem(
                title = receipt.title,
                subtitle = "$noteDesc · $dateStr",
                badge = money(amt),
                isAccent = (amt == maxAmt),
                category = "Receipts",
                route = Routes.library("Receipts"),
                itemId = receipt.id
            )
        }
        val prov = "from ${plural(amounts.size, "receipt")}"
        return InsightAnswer(text, "Receipts", items, prov)
    }

    private val billedLine = Regex("^Billed(?: (weekly|monthly|quarterly|yearly))? in ([₹$€£])", RegexOption.IGNORE_CASE)

    /** The billing period and currency kept in a subscription's notes. The period is null when none is written. */
    private fun subscriptionMeta(note: String?): Pair<String?, String> {
        val first = note?.lineSequence()?.firstOrNull()?.trim().orEmpty()
        billedLine.find(first)?.let { m -> return m.groupValues[1].lowercase(Locale.ROOT).ifEmpty { null } to m.groupValues[2] }
        val period = when {
            note != null && re("\\b(?:yearly|annual|annually|per year)\\b").containsMatchIn(note) -> "yearly"
            note != null && re("\\b(?:monthly|per month)\\b").containsMatchIn(note) -> "monthly"
            else -> null
        }
        return period to (note?.firstOrNull { it in "₹$€£" }?.toString() ?: "₹")
    }

    private fun subscriptionCost(knowledge: List<KnowledgeEntity>, now: Long, locked: Set<String>): InsightAnswer {
        val subs = visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked)
            ?: return InsightAnswer("Subscriptions is locked. Unlock it in Library and ask again.")
        val active = subs.filter { it.renewsAt != null || it.expiresAt == null || it.expiresAt >= now }
        if (active.isEmpty()) return InsightAnswer("You don't have any active subscriptions saved.", "Subscriptions")
        val priced = active.filter { (it.amount ?: 0.0) > 0.0 }
        if (priced.isEmpty()) return InsightAnswer("${plural(active.size, "subscription")} saved, but none has an amount yet.", "Subscriptions")
        val perMonth = linkedMapOf<String, Double>()
        var assumed = 0
        priced.forEach { sub ->
            val (period, currency) = subscriptionMeta(sub.note)
            val amount = sub.amount ?: 0.0
            if (period == null) assumed++
            val monthly = when (period) { "weekly" -> amount * 52.0 / 12.0; "quarterly" -> amount / 3.0; "yearly" -> amount / 12.0; else -> amount }
            perMonth[currency] = (perMonth[currency] ?: 0.0) + monthly
        }
        val parts = perMonth.entries.joinToString(" and ") { (symbol, monthly) -> "${money(monthly, symbol)} a month (${money(monthly * 12.0, symbol)} a year)" }
        val text = buildString {
            append("Your ${plural(priced.size, "subscription")} come to about $parts.")
            if (assumed > 0) append(" ${plural(assumed, "subscription")} had no billing period saved, so I counted ${if (assumed == 1) "it" else "them"} as monthly.")
            if (active.size > priced.size) append(" ${plural(active.size - priced.size, "subscription")} without an amount ${if (active.size - priced.size == 1) "isn't" else "aren't"} included.")
        }
        val items = priced.take(6).map { sub ->
            val (period, sym) = subscriptionMeta(sub.note)
            val amt = sub.amount ?: 0.0
            InsightItem(
                title = sub.title,
                subtitle = "Subscriptions · ${period?.replaceFirstChar { it.uppercase() } ?: "Monthly"}",
                badge = money(amt, sym),
                category = "Subscriptions",
                route = Routes.expiryDetail(sub.id),
                itemId = sub.id
            )
        }
        val prov = "from ${plural(priced.size, "subscription")}"
        return InsightAnswer(text, "Subscriptions", items, prov)
    }

    private fun count(query: InsightQuery, knowledge: List<KnowledgeEntity>, reminders: List<ReminderEntity>, now: Long, locked: Set<String>): InsightAnswer {
        val category = query.subject ?: return InsightAnswer("What should I count? Try receipts, warranties, subscriptions or reminders.")
        if (category == "Reminders") {
            val active = activeAskReminders(reminders, now)
            val n = active.size
            val items = active.take(6).map { r ->
                InsightItem(
                    title = r.title,
                    subtitle = "Reminders",
                    badge = "Active",
                    category = "Reminders",
                    route = Routes.reminderForm(r.id.toString()),
                    itemId = r.id
                )
            }
            val prov = if (n > 0) "from ${plural(n, "reminder")}" else null
            return InsightAnswer(if (n == 0) "You have no upcoming reminders." else "You have ${plural(n, "upcoming reminder")}.", "Reminders", items, prov)
        }
        val type = when (category) { "Receipts" -> KnowledgeType.RECEIPT; "Warranties" -> KnowledgeType.WARRANTY; else -> KnowledgeType.SUBSCRIPTION }
        val items = visible(knowledge, type, category, locked) ?: return InsightAnswer("$category is locked. Unlock it in Library and ask again.")
        val noun = when (category) { "Receipts" -> "receipt" to "receipts"; "Warranties" -> "warranty" to "warranties"; else -> "subscription" to "subscriptions" }
        val mappedItems = items.take(6).map { k ->
            val route = if (category == "Receipts") Routes.library("Receipts") else Routes.expiryDetail(k.id)
            InsightItem(
                title = k.title,
                subtitle = category,
                badge = k.amount?.let { money(it) } ?: category,
                category = category,
                route = route,
                itemId = k.id
            )
        }
        val prov = if (items.isNotEmpty()) "from ${plural(items.size, noun.first, noun.second)}" else null
        return InsightAnswer(if (items.isEmpty()) "You don't have any ${noun.second} saved." else "You have ${plural(items.size, noun.first, noun.second)} saved.", category, mappedItems, prov)
    }

    private fun whenDue(query: InsightQuery, knowledge: List<KnowledgeEntity>, reminders: List<ReminderEntity>, now: Long, today: LocalDate, zone: ZoneId, locked: Set<String>): InsightAnswer {
        val tokens = query.subject.orEmpty().split(" ").filter { it.isNotBlank() }
        val pool = (visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked).orEmpty() +
            visible(knowledge, KnowledgeType.WARRANTY, "Warranties", locked).orEmpty())
        val hits = pool.filter { item ->
            dueMillis(item) != null && tokens.all { it in item.title.lowercase(Locale.ROOT) }
        }.sortedBy { dueMillis(it) }
        if (hits.isNotEmpty()) {
            val lines = hits.take(4).map { item ->
                val date = dateOf(dueMillis(item) ?: now, zone)
                val past = date.isBefore(today)
                val isSub = item.type == KnowledgeType.SUBSCRIPTION.name
                val verb = when {
                    isSub && item.renewsAt != null -> if (past) "was due to renew" else "renews"
                    isSub -> if (past) "ended" else "ends"
                    else -> if (past) "expired" else "expires"
                }
                val price = item.amount?.takeIf { isSub && item.renewsAt != null && !past && it > 0.0 }?.let { " for ${money(it, subscriptionMeta(item.note).second)}" }.orEmpty()
                "${item.title} $verb ${dayText(date, today)}$price."
            }
            val category = if (hits.all { it.type == KnowledgeType.SUBSCRIPTION.name }) "Subscriptions" else if (hits.all { it.type == KnowledgeType.WARRANTY.name }) "Warranties" else null
            val items = hits.take(4).map { item ->
                val date = dateOf(dueMillis(item) ?: now, zone)
                InsightItem(
                    title = item.title,
                    subtitle = dayText(date, today),
                    badge = if (item.type == KnowledgeType.SUBSCRIPTION.name) "Subscription" else "Warranty",
                    category = if (item.type == KnowledgeType.SUBSCRIPTION.name) "Subscriptions" else "Warranties",
                    route = Routes.expiryDetail(item.id),
                    itemId = item.id
                )
            }
            val prov = "from ${plural(hits.size, "item")}"
            return InsightAnswer(if (lines.size == 1) lines.single() else "I found ${hits.size} matches:\n" + lines.joinToString("\n") { "• $it" }, category, items, prov)
        }
        val reminder = activeAskReminders(reminders, now).firstOrNull { r -> tokens.all { it in r.title.lowercase(Locale.ROOT) } }
        if (reminder != null) {
            val at = Instant.ofEpochMilli(reminder.scheduledAt).atZone(zone)
            val item = InsightItem(
                title = reminder.title,
                subtitle = "${dayText(at.toLocalDate(), today)}, ${at.format(timeFormat)}",
                badge = "Reminder",
                category = "Reminders",
                route = Routes.reminderForm(reminder.id.toString()),
                itemId = reminder.id
            )
            return InsightAnswer("Your reminder “${reminder.title}” is set for ${dayText(at.toLocalDate(), today)}, ${at.format(timeFormat)}.", "Reminders", listOf(item), "from 1 reminder")
        }
        return InsightAnswer("I couldn't find a subscription, warranty or reminder matching “${tokens.joinToString(" ")}”.")
    }

    private fun periodPhrase(period: String?) = when (period) {
        "weekly" -> " a week"; "monthly" -> " a month"; "quarterly" -> " every 3 months"; "yearly" -> " a year"; else -> ""
    }

    private fun priciest(query: InsightQuery, knowledge: List<KnowledgeEntity>, now: Long, locked: Set<String>): InsightAnswer {
        val subs = visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked)
            ?: return InsightAnswer("Subscriptions is locked. Unlock it in Library and ask again.")
        val active = subs.filter { it.renewsAt != null || it.expiresAt == null || it.expiresAt >= now }
        if (active.isEmpty()) return InsightAnswer("You don't have any active subscriptions saved.", "Subscriptions")
        val priced = active.filter { (it.amount ?: 0.0) > 0.0 }
        if (priced.isEmpty()) return InsightAnswer("${plural(active.size, "subscription")} saved, but none has an amount yet.", "Subscriptions")
        val ranked = priced.map { sub ->
            val (period, currency) = subscriptionMeta(sub.note)
            val amount = sub.amount ?: 0.0
            val monthly = when (period) { "weekly" -> amount * 52.0 / 12.0; "quarterly" -> amount / 3.0; "yearly" -> amount / 12.0; else -> amount }
            Triple(sub, monthly, currency)
        }
        val cheapest = query.subject == "least"
        val sorted = if (cheapest) ranked.sortedBy { it.second } else ranked.sortedByDescending { it.second }
        val top = sorted.first()
        val text = buildString {
            append("Your ${if (cheapest) "cheapest" else "most expensive"} subscription is ${top.first.title} at about ${money(top.second, top.third)} a month.")
            val others = sorted.drop(1).take(2)
            if (others.isNotEmpty()) append(" Next: " + others.joinToString(", ") { "${it.first.title} (${money(it.second, it.third)})" } + ".")
            if (active.size > priced.size) append(" ${plural(active.size - priced.size, "subscription")} without an amount ${if (active.size - priced.size == 1) "isn't" else "aren't"} included.")
        }
        val items = sorted.take(4).map {
            InsightItem(
                title = it.first.title,
                subtitle = "Subscriptions · ${money(it.second, it.third)}/mo",
                badge = money(it.second, it.third),
                category = "Subscriptions",
                route = Routes.expiryDetail(it.first.id),
                itemId = it.first.id
            )
        }
        val prov = "from ${plural(ranked.size, "subscription")}"
        return InsightAnswer(text, "Subscriptions", items, prov)
    }

    private fun dueBefore(query: InsightQuery, knowledge: List<KnowledgeEntity>, reminders: List<ReminderEntity>, now: Long, today: LocalDate, zone: ZoneId, locked: Set<String>): InsightAnswer {
        val day = runCatching { DayOfWeek.valueOf(query.subject.orEmpty().uppercase(Locale.ENGLISH)) }.getOrNull()
            ?: return InsightAnswer("Tell me which day, for example “what's due before friday”.")
        val limit = today.with(TemporalAdjusters.next(day))
        val dayName = day.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
        val skipped = mutableListOf<String>()
        val rows = mutableListOf<Triple<Long, String, InsightItem>>()
        activeAskReminders(reminders, now).forEach { r ->
            val at = Instant.ofEpochMilli(r.scheduledAt).atZone(zone)
            if (at.toLocalDate().isBefore(limit)) {
                val item = InsightItem(r.title, "Reminder · ${at.format(timeFormat)}", dayText(at.toLocalDate(), today), category = "Reminders", route = Routes.reminderForm(r.id.toString()), itemId = r.id)
                rows += Triple(r.scheduledAt, "${r.title} — reminder, ${dayText(at.toLocalDate(), today)}, ${at.format(timeFormat)}", item)
            }
        }
        val warranties = visible(knowledge, KnowledgeType.WARRANTY, "Warranties", locked)
        if (warranties == null) skipped += "Warranties"
        else warranties.forEach { item ->
            item.expiresAt?.let { millis ->
                val date = dateOf(millis, zone)
                if (!date.isBefore(today) && date.isBefore(limit)) {
                    val insItem = InsightItem(item.title, "Warranty expires ${dayText(date, today)}", dayText(date, today), category = "Warranties", route = Routes.expiryDetail(item.id), itemId = item.id)
                    rows += Triple(millis, "${item.title} — warranty expires ${dayText(date, today)}", insItem)
                }
            }
        }
        val subs = visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked)
        if (subs == null) skipped += "Subscriptions"
        else subs.forEach { item ->
            dueMillis(item)?.let { millis ->
                val date = dateOf(millis, zone)
                if (!date.isBefore(today) && date.isBefore(limit)) {
                    val insItem = InsightItem(item.title, "${if (item.renewsAt != null) "Renews" else "Ends"} ${dayText(date, today)}", dayText(date, today), category = "Subscriptions", route = Routes.expiryDetail(item.id), itemId = item.id)
                    rows += Triple(millis, "${item.title} — ${if (item.renewsAt != null) "renews" else "ends"} ${dayText(date, today)}", insItem)
                }
            }
        }
        val sorted = rows.sortedBy { it.first }
        val text = if (sorted.isEmpty()) "Nothing is due before $dayName (${limit.format(dayFormat)}).${lockedNote(skipped)}"
        else buildString {
            append("Here's what's due before $dayName (${limit.format(dayFormat)}):")
            sorted.take(6).forEach { append("\n• ${it.second}") }
            if (sorted.size > 6) append("\n…and ${sorted.size - 6} more.")
            append(lockedNote(skipped))
        }
        val prov = if (sorted.isNotEmpty()) "from ${plural(sorted.size, "item")}" else null
        return InsightAnswer(text, items = sorted.take(6).map { it.third }, provenanceText = prov)
    }

    private fun itemCost(query: InsightQuery, knowledge: List<KnowledgeEntity>, now: Long, today: LocalDate, zone: ZoneId, locked: Set<String>): InsightAnswer {
        val tokens = query.subject.orEmpty().split(" ").filter { it.isNotBlank() }
        val subs = visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked).orEmpty()
            .filter { item -> tokens.all { it in item.title.lowercase(Locale.ROOT) } }
        val receipts = visible(knowledge, KnowledgeType.RECEIPT, "Receipts", locked).orEmpty()
            .filter { item -> tokens.all { it in item.title.lowercase(Locale.ROOT) } }
        val lines = mutableListOf<String>()
        val items = mutableListOf<InsightItem>()
        subs.take(3).forEach { item ->
            val (period, currency) = subscriptionMeta(item.note)
            val amount = item.amount?.takeIf { it > 0.0 }
            val renews = item.renewsAt?.let { " (renews ${dayText(dateOf(it, zone), today)})" }.orEmpty()
            lines += if (amount != null) "${item.title} costs ${money(amount, currency)}${periodPhrase(period)}$renews."
            else "${item.title} is saved, but it has no amount yet."
            items += InsightItem(item.title, "Subscription", amount?.let { money(it, currency) } ?: "No amount", category = "Subscriptions", route = Routes.expiryDetail(item.id), itemId = item.id)
        }
        receipts.take(2).forEach { item ->
            val amount = item.amount?.takeIf { it > 0.0 }
            lines += if (amount != null) "Your ${item.title} receipt is ${money(amount)}." else "Your ${item.title} receipt has no amount saved."
            items += InsightItem(item.title, "Receipt", amount?.let { money(it) } ?: "Receipt", category = "Receipts", route = Routes.library("Receipts"), itemId = item.id)
        }
        if (lines.isEmpty()) return InsightAnswer("I couldn't find a subscription or receipt matching “${tokens.joinToString(" ")}”. Try searching for it instead.")
        val category = if (receipts.isEmpty()) "Subscriptions" else if (subs.isEmpty()) "Receipts" else null
        val prov = "from ${plural(items.size, "item")}"
        return InsightAnswer(if (lines.size == 1) lines.single() else lines.joinToString("\n") { "• $it" }, category, items, prov)
    }

    private fun upcoming(reminders: List<ReminderEntity>, now: Long, today: LocalDate, zone: ZoneId): InsightAnswer {
        val active = activeAskReminders(reminders, now)
        if (active.isEmpty()) return InsightAnswer("You have no upcoming reminders.", "Reminders")
        val text = buildString {
            append("You have ${plural(active.size, "upcoming reminder")}. ")
            append(if (active.size == 1) "It's:" else "Next up:")
            active.take(5).forEach { r ->
                val at = Instant.ofEpochMilli(r.scheduledAt).atZone(zone)
                append("\n• ${r.title} — ${dayText(at.toLocalDate(), today)}, ${at.format(timeFormat)}")
            }
            if (active.size > 5) append("\n…and ${active.size - 5} more.")
        }
        val items = active.take(5).mapIndexed { idx, r ->
            val at = Instant.ofEpochMilli(r.scheduledAt).atZone(zone)
            val badge = "${at.toLocalDate().dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}\n${at.toLocalDate().dayOfMonth} ${at.toLocalDate().month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}"
            InsightItem(
                title = r.title,
                subtitle = "Reminder · ${at.format(timeFormat)}",
                badge = badge,
                isAccent = (idx == 0),
                category = "Reminders",
                route = Routes.reminderForm(r.id.toString()),
                itemId = r.id
            )
        }
        val prov = "from ${plural(active.size, "reminder")}"
        return InsightAnswer(text, "Reminders", items, prov)
    }

    private fun compareSpend(knowledge: List<KnowledgeEntity>, today: LocalDate, zone: ZoneId, locked: Set<String>): InsightAnswer {
        val receipts = visible(knowledge, KnowledgeType.RECEIPT, "Receipts", locked)
            ?: return InsightAnswer("Receipts is locked. Unlock it in Library and ask again.")
        val thisMonth = receipts.filter { inRange(InsightRange.Month, dateOf(it.createdAt, zone), today) }
        val lastMonth = receipts.filter { inRange(InsightRange.LastMonth, dateOf(it.createdAt, zone), today) }
        val thisAmounts = thisMonth.mapNotNull { r -> r.amount?.takeIf { it > 0.0 }?.let { r to it } }
        val lastAmounts = lastMonth.mapNotNull { r -> r.amount?.takeIf { it > 0.0 }?.let { r to it } }

        if (thisAmounts.isEmpty() && lastAmounts.isEmpty()) {
            return InsightAnswer("I don't see any receipts with amounts for this month or last month.", "Receipts")
        }

        val thisTotal = thisAmounts.sumOf { it.second }
        val lastTotal = lastAmounts.sumOf { it.second }

        val text = if (lastAmounts.isEmpty()) {
            "You spent ${money(thisTotal)} this month across ${plural(thisAmounts.size, "receipt")}. Last month has no saved receipt data to compare."
        } else {
            val diff = thisTotal - lastTotal
            val pct = Math.round(Math.abs(diff / lastTotal * 100.0))
            val compWord = when {
                diff > 0 -> "more"
                diff < 0 -> "less"
                else -> "the same"
            }
            val sign = if (diff >= 0) "+" else "-"
            "You spent ${money(thisTotal)} this month compared to ${money(lastTotal)} last month ($sign${money(Math.abs(diff))}, $sign$pct%). You spent $compWord this month."
        }

        val items = mutableListOf<InsightItem>()
        thisAmounts.take(3).forEach { (r, amt) ->
            items += InsightItem(
                title = r.title,
                subtitle = "This month · ${r.note?.takeIf { it.isNotBlank() } ?: "Receipt"}",
                badge = money(amt),
                category = "Receipts",
                route = Routes.library("Receipts"),
                itemId = r.id
            )
        }
        lastAmounts.take(3).forEach { (r, amt) ->
            items += InsightItem(
                title = r.title,
                subtitle = "Last month · ${r.note?.takeIf { it.isNotBlank() } ?: "Receipt"}",
                badge = money(amt),
                category = "Receipts",
                route = Routes.library("Receipts"),
                itemId = r.id
            )
        }

        val prov = "from ${thisAmounts.size} receipts this month and ${lastAmounts.size} receipts last month"
        val thisName = today.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
        val lastName = today.minusMonths(1).month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
        val used = thisAmounts.sortedByDescending { it.first.createdAt }.map { (r, amt) -> spendReceipt(r, amt, true, zone) } +
            lastAmounts.sortedByDescending { it.first.createdAt }.map { (r, amt) -> spendReceipt(r, amt, false, zone) }
        val leftOut = "Receipts with no amount and locked items are left out."
        val explanation = if (lastAmounts.isEmpty()) {
            "Added up ${plural(thisAmounts.size, "receipt")} from $thisName. $lastName has no receipt with an amount to compare. $leftOut"
        } else {
            "Added up ${plural(thisAmounts.size, "receipt")} from $thisName and ${plural(lastAmounts.size, "receipt")} from $lastName, then compared the two totals. $leftOut"
        }
        val comparison = SpendComparison(
            thisMonthName = thisName,
            lastMonthName = lastName,
            thisTotal = thisTotal,
            lastTotal = if (lastAmounts.isEmpty()) null else lastTotal,
            thisCount = thisAmounts.size,
            lastCount = lastAmounts.size,
            receipts = used,
            explanation = explanation,
        )
        return InsightAnswer(text, "Receipts", items, prov, comparison)
    }

    private fun spendReceipt(r: KnowledgeEntity, amount: Double, thisMonth: Boolean, zone: ZoneId) = SpendReceipt(
        id = r.id,
        title = r.title,
        dateLabel = dateOf(r.createdAt, zone).format(dayFormat),
        amountText = money(amount),
        thisMonth = thisMonth,
        route = Routes.library("Receipts"),
    )

    private fun compareSubscriptions(knowledge: List<KnowledgeEntity>, now: Long, today: LocalDate, zone: ZoneId, locked: Set<String>): InsightAnswer {
        val subs = visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked)
            ?: return InsightAnswer("Subscriptions is locked. Unlock it in Library and ask again.")
        val active = subs.filter { it.renewsAt != null || it.expiresAt == null || it.expiresAt >= now }
        val priced = active.filter { (it.amount ?: 0.0) > 0.0 }
        if (priced.isEmpty()) {
            return InsightAnswer("You don't have any subscriptions with pricing saved.", "Subscriptions")
        }

        val thisMonthTotal = priced.sumOf { sub ->
            val (period, _) = subscriptionMeta(sub.note)
            val amount = sub.amount ?: 0.0
            when (period) { "weekly" -> amount * 52.0 / 12.0; "quarterly" -> amount / 3.0; "yearly" -> amount / 12.0; else -> amount }
        }
        val lastMonthDate = today.minusMonths(1)
        val lastMonthMillis = lastMonthDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val subsLastMonth = priced.filter { it.createdAt <= lastMonthMillis }
        val lastMonthTotal = subsLastMonth.sumOf { sub ->
            val (period, _) = subscriptionMeta(sub.note)
            val amount = sub.amount ?: 0.0
            when (period) { "weekly" -> amount * 52.0 / 12.0; "quarterly" -> amount / 3.0; "yearly" -> amount / 12.0; else -> amount }
        }

        val text = if (subsLastMonth.isEmpty()) {
            "Your subscriptions come to about ${money(thisMonthTotal)} a month across ${plural(priced.size, "subscription")}. There was no subscription data from last month to compare."
        } else {
            val diff = thisMonthTotal - lastMonthTotal
            val pct = Math.round(Math.abs(diff / lastMonthTotal * 100.0))
            val sign = if (diff >= 0) "+" else "-"
            val compWord = when {
                diff > 0 -> "more"
                diff < 0 -> "less"
                else -> "the same"
            }
            "Your monthly subscription cost is about ${money(thisMonthTotal)} compared to ${money(lastMonthTotal)} last month ($sign${money(Math.abs(diff))}, $sign$pct%). You are paying $compWord this month."
        }

        val items = priced.take(6).map { sub ->
            val (period, sym) = subscriptionMeta(sub.note)
            val amt = sub.amount ?: 0.0
            InsightItem(
                title = sub.title,
                subtitle = "Subscriptions · ${period?.replaceFirstChar { it.uppercase() } ?: "Monthly"}",
                badge = money(amt, sym),
                category = "Subscriptions",
                route = Routes.expiryDetail(sub.id),
                itemId = sub.id
            )
        }

        val prov = "from ${priced.size} subscriptions"
        return InsightAnswer(text, "Subscriptions", items, prov)
    }

    private fun timeline(
        target: String,
        events: List<ReplayEventEntity>,
        today: LocalDate,
        zone: ZoneId,
        locked: Set<String>
    ): InsightAnswer {
        val targetDateRange = when (target.lowercase(Locale.ROOT)) {
            "yesterday" -> today.minusDays(1) to today.minusDays(1)
            "today" -> today to today
            "week", "this week" -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) to today
            "last week", "last_week" -> {
                val lastMon = today.minusWeeks(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                lastMon to lastMon.plusDays(6)
            }
            else -> {
                val cleanDay = target.lowercase(Locale.ROOT).removePrefix("last_").removePrefix("on_").trim()
                val dow = runCatching { DayOfWeek.valueOf(cleanDay.uppercase(Locale.ENGLISH)) }.getOrNull()
                if (dow != null) {
                    val targetDay = today.with(TemporalAdjusters.previous(dow))
                    targetDay to targetDay
                } else {
                    today.minusDays(1) to today.minusDays(1)
                }
            }
        }

        val startMillis = targetDateRange.first.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = targetDateRange.second.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

        val rangeEvents = events.filter { ev ->
            ev.timestamp in startMillis..endMillis && !ev.eventType.endsWith("_DELETED") && ev.eventType != "DROP_EXPIRED"
        }

        val filtered = rangeEvents.filter { ev ->
            when (ev.entityType) {
                "MEMORY" -> "Notes" !in locked && "category-Notes" !in locked && "memory-${ev.entityId}" !in locked
                "THING" -> "Things" !in locked && "category-Things" !in locked && "thing-${ev.entityId}" !in locked
                "KNOWLEDGE" -> "knowledge-${ev.entityId}" !in locked
                else -> true
            }
        }

        val timeLabel = when (target.lowercase(Locale.ROOT)) {
            "yesterday" -> "yesterday"
            "today" -> "today"
            "week", "this week" -> "this week"
            "last week", "last_week" -> "last week"
            else -> {
                if (targetDateRange.first == targetDateRange.second) {
                    targetDateRange.first.format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH))
                } else {
                    "${targetDateRange.first.format(dayFormat)} - ${targetDateRange.second.format(dayFormat)}"
                }
            }
        }

        if (filtered.isEmpty()) {
            return InsightAnswer("You didn't save or add anything $timeLabel.", "Timeline")
        }

        val grouped = linkedMapOf<String, MutableList<ReplayEventEntity>>()
        filtered.forEach { ev ->
            val cat = when (ev.entityType) {
                "MEMORY" -> "Notes"
                "THING" -> "Things"
                "REMINDER" -> "Reminders"
                "DROP" -> "Drop"
                "FILE" -> "Files"
                "KNOWLEDGE" -> {
                    when {
                        ev.eventType.contains("RECEIPT", ignoreCase = true) || ev.details?.contains("Receipt", ignoreCase = true) == true -> "Receipts"
                        ev.eventType.contains("WARRANTY", ignoreCase = true) || ev.details?.contains("Warranty", ignoreCase = true) == true -> "Warranties"
                        ev.eventType.contains("SUBSCRIPTION", ignoreCase = true) || ev.details?.contains("Subscription", ignoreCase = true) == true -> "Subscriptions"
                        else -> "Library"
                    }
                }
                else -> "Items"
            }
            grouped.getOrPut(cat) { mutableListOf() }.add(ev)
        }

        val text = buildString {
            append("Here is what you saved $timeLabel (${plural(filtered.size, "item")}):")
            grouped.forEach { (cat, list) ->
                val titles = list.take(3).joinToString(", ") { "“${it.title}”" }
                val extra = if (list.size > 3) " and ${list.size - 3} more" else ""
                append("\n• $cat (${list.size}): $titles$extra")
            }
        }

        val items = filtered.take(8).map { ev ->
            val cat = when (ev.entityType) {
                "MEMORY" -> "Notes"
                "THING" -> "Things"
                "REMINDER" -> "Reminders"
                "DROP" -> "Drop"
                "FILE" -> "Files"
                else -> "Library"
            }
            val route = when (ev.entityType) {
                "MEMORY" -> Routes.editMemory(ev.entityId)
                "THING" -> Routes.editThing(ev.entityId)
                "REMINDER" -> Routes.reminderForm(ev.entityId.toString())
                "KNOWLEDGE" -> Routes.expiryDetail(ev.entityId)
                "DROP" -> Routes.DROP
                "FILE" -> Routes.library("Files")
                else -> "home"
            }
            val dateStr = Instant.ofEpochMilli(ev.timestamp).atZone(zone).format(timeFormat)
            InsightItem(
                title = ev.title,
                subtitle = "$cat · $dateStr",
                badge = cat,
                category = cat,
                route = route,
                itemId = ev.entityId
            )
        }

        val prov = "from ${filtered.size} saved items"
        return InsightAnswer(text, "Timeline", items, prov)
    }

    /** The next 7 days in one list, soonest first: reminders, subscription renewals, warranty expiries and festivals. */
    private fun comingUp(
        knowledge: List<KnowledgeEntity>,
        reminders: List<ReminderEntity>,
        specialDays: List<SpecialDay>,
        now: Long,
        today: LocalDate,
        zone: ZoneId,
        locked: Set<String>,
    ): InsightAnswer {
        val horizon = 7L
        val rows = mutableListOf<Pair<Long, InsightItem>>()
        val skipped = mutableListOf<String>()
        fun badgeOf(d: LocalDate) = "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}\n${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}"
        fun dateText(d: LocalDate) = "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)} ${d.format(dayFormat)}"

        activeAskReminders(reminders, now).forEach { r ->
            val at = Instant.ofEpochMilli(r.scheduledAt).atZone(zone)
            val day = at.toLocalDate()
            val days = ChronoUnit.DAYS.between(today, day)
            if (days in 0L..horizon) rows += r.scheduledAt to InsightItem(
                title = r.title,
                subtitle = "Reminder · ${at.format(timeFormat)}",
                badge = badgeOf(day),
                category = "Reminders",
                route = Routes.reminderForm(r.id.toString()),
                itemId = r.id,
                dateLabel = dateText(day),
                tag = daysLeftTag(days),
                tagUrgent = isUrgent(days),
                date = day,
                daysAway = days.toInt(),
            )
        }

        fun addDue(items: List<KnowledgeEntity>?, lockedName: String, category: String, subtitle: String, at: (KnowledgeEntity) -> Long?) {
            if (items == null) { skipped += lockedName; return }
            items.forEach { item ->
                val millis = at(item) ?: return@forEach
                val day = dateOf(millis, zone)
                val days = ChronoUnit.DAYS.between(today, day)
                if (days in 0L..horizon) rows += day.atStartOfDay(zone).toInstant().toEpochMilli() to InsightItem(
                    title = item.title,
                    subtitle = subtitle,
                    badge = badgeOf(day),
                    category = category,
                    route = Routes.expiryDetail(item.id),
                    itemId = item.id,
                    dateLabel = dateText(day),
                    tag = daysLeftTag(days),
                    tagUrgent = isUrgent(days),
                    date = day,
                    daysAway = days.toInt(),
                )
            }
        }
        addDue(visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked), "Subscriptions", "Subscriptions", "Subscription · renews") { it.renewsAt }
        addDue(visible(knowledge, KnowledgeType.WARRANTY, "Warranties", locked), "Warranties", "Warranties", "Warranty · expires") { it.expiresAt }

        val within = horizon.toInt()
        val festivals = IndianFestivals.builtIn(today, within).filter { it.daysAway in 0..within }
        val personal = specialDays.filter { it.daysAway in 0..within }
        IndianFestivals.withPersonal(festivals, personal, limit = 4).forEach { s ->
            rows += s.date.atStartOfDay(zone).toInstant().toEpochMilli() to InsightItem(
                title = s.title,
                subtitle = if (s.festival.isOwn) "Special day" else "Festival",
                badge = badgeOf(s.date),
                category = "Library",
                dateLabel = dateText(s.date),
                tag = daysLeftTag(s.daysAway.toLong()),
                tagUrgent = isUrgent(s.daysAway.toLong()),
                date = s.date,
                daysAway = s.daysAway,
            )
        }

        val sorted = rows.sortedBy { it.first }.map { it.second }
        if (sorted.isEmpty()) return InsightAnswer("Nothing is coming up in the next 7 days.${lockedNote(skipped)}")
        val shown = sorted.take(8).mapIndexed { index, item -> item.copy(isAccent = index == 0) }
        val text = buildString {
            append("Here's what's coming up in the next 7 days:")
            shown.take(6).forEach { append("\n• ${it.title} — ${it.dateLabel}") }
            if (sorted.size > 6) append("\n…and ${sorted.size - 6} more.")
            append(lockedNote(skipped))
        }
        return InsightAnswer(text, null, shown, "from your reminders, Library and calendar")
    }

    private fun briefing(
        knowledge: List<KnowledgeEntity>,
        reminders: List<ReminderEntity>,
        specialDays: List<SpecialDay>,
        now: Long,
        today: LocalDate,
        zone: ZoneId,
        locked: Set<String>,
        briefingEnabled: Boolean,
    ): InsightAnswer {
        val builtInFestivals = IndianFestivals.builtIn(today, 2).filter { it.daysAway in 0..1 }
        val allSpecial = if (specialDays.isNotEmpty()) {
            IndianFestivals.withPersonal(builtInFestivals, specialDays.filter { it.daysAway in 0..1 }, limit = 5)
        } else {
            builtInFestivals
        }

        val overdueReminders = reminders.filter { it.enabled && it.scheduledAt < now }
        val activeRem = activeAskReminders(reminders, now)
        val todayReminders = activeRem.filter {
            val d = dateOf(it.scheduledAt, zone)
            d == today && it.scheduledAt >= now
        }

        val subs = visible(knowledge, KnowledgeType.SUBSCRIPTION, "Subscriptions", locked).orEmpty()
        val renewingSubs = subs.filter { s ->
            s.renewsAt?.let { r ->
                val d = dateOf(r, zone)
                !d.isBefore(today) && ChronoUnit.DAYS.between(today, d) <= 7L
            } ?: false
        }

        val warranties = visible(knowledge, KnowledgeType.WARRANTY, "Warranties", locked).orEmpty()
        val expiringItems = warranties.filter { w ->
            w.expiresAt?.let { exp ->
                val d = dateOf(exp, zone)
                !d.isBefore(today) && ChronoUnit.DAYS.between(today, d) <= 7L
            } ?: false
        }

        val totalItems = allSpecial.size + overdueReminders.size + todayReminders.size + renewingSubs.size + expiringItems.size

        if (totalItems == 0) {
            return InsightAnswer("You're all caught up! No overdue reminders, upcoming renewals, or expiries in the next 7 days.")
        }

        if (!briefingEnabled) {
            val parts = mutableListOf<String>()
            if (overdueReminders.isNotEmpty()) parts += "${plural(overdueReminders.size, "overdue reminder")}"
            if (todayReminders.isNotEmpty()) parts += "${plural(todayReminders.size, "reminder")} due today"
            if (renewingSubs.isNotEmpty()) parts += "${plural(renewingSubs.size, "subscription")} renewing this week"
            if (expiringItems.isNotEmpty()) parts += "${plural(expiringItems.size, "warranty")} expiring"
            if (allSpecial.isNotEmpty()) parts += "${allSpecial.first().title} ${if (allSpecial.first().daysAway == 0) "today" else "tomorrow"}"
            val summaryText = "Daily summary: " + parts.joinToString(", ") + "."
            return InsightAnswer(summaryText, items = emptyList(), provenanceText = "from $totalItems items across your schedule and Library")
        }

        val items = mutableListOf<InsightItem>()
        val text = buildString {
            append("Good morning! Here is your daily briefing:")

            if (allSpecial.isNotEmpty()) {
                append("\n\n🎉 Festivals & Special Days:")
                allSpecial.forEach { s ->
                    val whenText = if (s.daysAway == 0) "Today" else "Tomorrow"
                    append("\n• ${s.title} ($whenText)")
                }
            }

            if (overdueReminders.isNotEmpty() || todayReminders.isNotEmpty()) {
                append("\n\n⏰ Reminders:")
                if (overdueReminders.isNotEmpty()) {
                    append("\n• ${plural(overdueReminders.size, "overdue reminder")}: ")
                    append(overdueReminders.take(3).joinToString(", ") { "“${it.title}”" })
                }
                if (todayReminders.isNotEmpty()) {
                    append("\n• ${plural(todayReminders.size, "reminder")} due today:")
                    todayReminders.take(3).forEach { r ->
                        val at = Instant.ofEpochMilli(r.scheduledAt).atZone(zone)
                        append("\n  - ${r.title} at ${at.format(timeFormat)}")
                    }
                }
            }

            if (renewingSubs.isNotEmpty()) {
                append("\n\n💳 Subscriptions renewing this week:")
                renewingSubs.take(4).forEach { s ->
                    val (_, sym) = subscriptionMeta(s.note)
                    val price = s.amount?.let { " — ${money(it, sym)}" }.orEmpty()
                    val d = dateOf(s.renewsAt!!, zone)
                    append("\n• ${s.title}$price (${dayText(d, today)})")
                }
            }

            if (expiringItems.isNotEmpty()) {
                append("\n\n🛡️ Warranties expiring in the next 7 days:")
                expiringItems.take(4).forEach { w ->
                    val d = dateOf(w.expiresAt!!, zone)
                    append("\n• ${w.title} (${dayText(d, today)})")
                }
            }
        }

        overdueReminders.forEach { r ->
            items += InsightItem(r.title, "Overdue reminder", "Overdue", isAccent = true, category = "Reminders", route = Routes.reminderForm(r.id.toString()), itemId = r.id)
        }
        todayReminders.forEach { r ->
            val at = Instant.ofEpochMilli(r.scheduledAt).atZone(zone)
            items += InsightItem(r.title, "Reminder today · ${at.format(timeFormat)}", at.format(timeFormat), category = "Reminders", route = Routes.reminderForm(r.id.toString()), itemId = r.id)
        }
        renewingSubs.forEach { s ->
            val (_, sym) = subscriptionMeta(s.note)
            items += InsightItem(s.title, "Subscription renewing", s.amount?.let { money(it, sym) } ?: "Due", category = "Subscriptions", route = Routes.expiryDetail(s.id), itemId = s.id)
        }
        expiringItems.forEach { w ->
            val d = dateOf(w.expiresAt!!, zone)
            items += InsightItem(w.title, "Warranty expiring", dayText(d, today), category = "Warranties", route = Routes.expiryDetail(w.id), itemId = w.id)
        }

        val prov = "from $totalItems items across your schedule, Library and calendar"
        return InsightAnswer(text, "Today", items, prov)
    }
}
