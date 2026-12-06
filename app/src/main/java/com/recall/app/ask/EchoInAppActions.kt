package com.recall.app.ask

import com.recall.app.data.SubscriptionCandidate
import com.recall.app.data.WarrantyMeta
import com.recall.app.data.local.LinkedRecordType
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

sealed interface BulkActionKind {
    data class MoveReceiptsToBin(val range: InsightRange = InsightRange.LastMonth) : BulkActionKind
    data class SnoozeTodayReminders(val durationMinutes: Int = 60) : BulkActionKind
    data class UntickChecklist(val targetName: String) : BulkActionKind
}

object EchoInAppActions {
    private fun re(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private val warrantyKeywords = re(
        "\\b(phone|iphone|samsung|pixel|oneplus|laptop|macbook|dell|hp|lenovo|asus|acer|monitor|" +
        "display|tv|television|smart tv|fridge|refrigerator|washing machine|ac|air conditioner|" +
        "microwave|oven|tablet|ipad|camera|sony|dslr|headphone|headphones|earphones|airpods|" +
        "speaker|audio|printer|console|playstation|xbox|nintendo|gadget|appliance|electronic|" +
        "croma|reliance digital|vijay sales|apple)\\b"
    )

    fun isWarrantyEligible(title: String, note: String? = null): Boolean {
        val combined = "$title ${note.orEmpty()}"
        return warrantyKeywords.containsMatchIn(combined)
    }

    /**
     * Parses commands like:
     * "add a 2-year warranty for my Dell monitor from yesterday's receipt"
     * "add 1 year warranty for iPhone 15"
     * "Dell monitor ki 2 saal ki warranty add karo"
     */
    fun parseCreateWarranty(input: String, today: LocalDate = LocalDate.now()): AskRecallIntent.CreateWarranty? {
        if (input.length > 500) return null
        val text = input.trim().trimEnd('.', '!', '?').lowercase(Locale.ROOT)
        val hasWarrantyWord = re("\\b(warranty|guarantee|coverage|saal ki warranty)\\b").containsMatchIn(text)
        val isAdd = re("\\b(add|create|track|save|karo|banao)\\b").containsMatchIn(text)
        if (!hasWarrantyWord || !isAdd) return null

        // Duration in months
        var months: Int? = null
        re("(\\d+)\\s*(?:-| )?(?:years?|yrs?|saal)\\b").find(text)?.let {
            months = it.groupValues[1].toIntOrNull()?.times(12)
        }
        if (months == null) {
            re("(\\d+)\\s*(?:-| )?(?:months?|mahine)\\b").find(text)?.let {
                months = it.groupValues[1].toIntOrNull()
            }
        }
        if (months == null) months = 12 // Default 1 year

        // Receipt hint
        val hasReceipt = re("\\b(?:from|using)?\\s*(?:yesterday(?:'s)?|last|the)?\\s*receipt\\b").containsMatchIn(text)
        val receiptHint = if (hasReceipt) "yesterday's receipt" else null

        // Extract product name
        var clean = text
            .replace(re("^add(?: a| an)?\\s+"), "")
            .replace(re("^track(?: a| an)?\\s+"), "")
            .replace(re("^save(?: a| an)?\\s+"), "")
            .replace(re("\\b\\d+\\s*(?:-| )?(?:years?|yrs?|saal|months?|mahine)(?:'s)?\\b"), "")
            .replace(re("\\bwarrant(?:y|ies)?\\b"), "")
            .replace(re("\\bfor(?: my| the)?\\b"), "")
            .replace(re("\\bfrom (?:yesterday(?:'s)?|last|the)?\\s*receipt\\b"), "")
            .replace(re("\\bki\\b"), "")
            .replace(re("\\badd karo\\b"), "")
            .replace(re("\\bbanao\\b"), "")
            .trim()

        if (clean.isBlank()) clean = "Warranty Item"
        val prefill = WarrantyMeta.Prefill(
            name = clean.split(" ").filter { it.isNotBlank() }.joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } },
            months = months
        )
        return AskRecallIntent.CreateWarranty(prefill, receiptHint)
    }

    /**
     * Parses commands like:
     * "add Netflix 649 per month renewing on the 15th"
     * "track my gym membership 2000 quarterly"
     * "Netflix subscription add karo 649 per month"
     */
    fun parseCreateSubscription(input: String, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): AskRecallIntent.CreateSubscription? {
        if (input.length > 500) return null
        val text = input.trim().trimEnd('.', '!', '?').lowercase(Locale.ROOT)
        if (re("\\b(?:track\\s+(?:my\\s+|an?\\s+|the\\s+)?(?:order|orders|package|packages|shipment|delivery|flight|spending)|add\\s+[^.!?;]{1,40}\\s+to\\s+(?:my|the|our)\\s+(?:phone|family|mobile|data|calling)\\s+plan)\\b").containsMatchIn(text)) return null
        val hasSubWord = re("\\b(subscription|subscriptions|membership|renewing)\\b").containsMatchIn(text)
        val hasPeriod = re("\\b(per month|monthly|quarterly|yearly|annual|annually|per year|weekly|a month)\\b").containsMatchIn(text)
        val isAdd = re("\\b(add|track|create|save|karo)\\b").containsMatchIn(text)
        if (!isAdd || (!hasSubWord && !hasPeriod)) return null

        // Amount
        val amountMatch = re("(?:₹|\\$|€|£|rs\\.?|inr)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:per month|monthly|quarterly|yearly|a month|inr|rs)?").find(text)
        val amount = amountMatch?.groupValues?.get(1)?.toDoubleOrNull()

        // Period
        val period = when {
            re("\\b(?:weekly|a week|per week)\\b").containsMatchIn(text) -> "weekly"
            re("\\b(?:quarterly|every 3 months)\\b").containsMatchIn(text) -> "quarterly"
            re("\\b(?:yearly|annual|annually|per year|a year)\\b").containsMatchIn(text) -> "yearly"
            else -> "monthly"
        }

        // Renewing day of month
        val dayMatch = re("renewing(?: on)?(?: the)?\\s*(\\d{1,2})(?:st|nd|rd|th)?").find(text)
        val renewingDay = dayMatch?.groupValues?.get(1)?.toIntOrNull()

        val renewsDate = if (renewingDay != null && renewingDay in 1..31) {
            val targetDay = Math.min(renewingDay, today.lengthOfMonth())
            val candidateThisMonth = today.withDayOfMonth(targetDay)
            if (candidateThisMonth.isAfter(today)) candidateThisMonth else today.plusMonths(1).withDayOfMonth(Math.min(renewingDay, today.plusMonths(1).lengthOfMonth()))
        } else {
            when (period) {
                "weekly" -> today.plusWeeks(1)
                "quarterly" -> today.plusMonths(3)
                "yearly" -> today.plusYears(1)
                else -> today.plusMonths(1)
            }
        }
        val renewsAtMillis = renewsDate.atStartOfDay(zone).toInstant().toEpochMilli()

        // Extract title
        var title = text
            .replace(re("^add(?: my| a| an)?\\s+"), "")
            .replace(re("^track(?: my| a| an)?\\s+"), "")
            .replace(re("\\b(?:subscription|plan|membership)\\b"), "")
            .replace(re("\\b\\d+(?:\\.\\d+)?\\b"), "")
            .replace(re("\\b(per month|monthly|quarterly|yearly|annual|annually|per year|weekly|a month)\\b"), "")
            .replace(re("renewing(?: on)?(?: the)?\\s*\\d{1,2}(?:st|nd|rd|th)?"), "")
            .replace(re("\\b(?:add karo|track karo)\\b"), "")
            .replace(re("\\b(?:₹|\\$|€|£|rs\\.?|inr)\\b"), "")
            .trim()

        if (title.isBlank()) title = "Subscription"
        val candidate = SubscriptionCandidate(
            name = title.split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } },
            details = "Billed $period in ₹",
            amount = amount,
            renewsAt = renewsAtMillis
        )
        return AskRecallIntent.CreateSubscription(candidate)
    }

    /**
     * Parses commands like:
     * "move all receipts from last month to Bin"
     * "snooze all today's reminders by 1 hour"
     * "untick all items on my packing list"
     */
    fun parseBulkAction(input: String): AskRecallIntent.BulkAction? {
        if (input.length > 500) return null
        val text = input.trim().trimEnd('.', '!', '?').lowercase(Locale.ROOT)

        // 1. Move receipts to Bin
        if (re("\\b(?:move|delete|clear)\\b.*\\breceipts?\\b.*\\b(?:bin|trash)\\b").containsMatchIn(text) ||
            re("\\b(?:move|delete)\\b.*\\blast month\\b.*\\breceipts?\\b").containsMatchIn(text) ||
            re("\\bpichle mahine ke saare receipts bin\\b").containsMatchIn(text)) {
            return AskRecallIntent.BulkAction(BulkActionKind.MoveReceiptsToBin(InsightRange.LastMonth), "Move all receipts from last month to Bin")
        }

        // 2. Snooze all today's reminders
        if (re("\\bsnooze\\b.*\\b(?:today(?:'s)?|all)\\b.*\\breminders?\\b").containsMatchIn(text) ||
            re("\\baaj ke saare reminders\\b.*\\bsnooze\\b").containsMatchIn(text)) {
            val mins = when {
                re("\\b(?:30|thirty)\\s*min").containsMatchIn(text) -> 30
                re("\\b(?:2|two)\\s*hours?").containsMatchIn(text) -> 120
                else -> 60
            }
            return AskRecallIntent.BulkAction(BulkActionKind.SnoozeTodayReminders(mins), "Snooze today's reminders by $mins minutes")
        }

        // 3. Untick checklist items
        val untickMatch = re("^(?:untick|uncheck|clear ticks? on)\\s+(?:all(?: items?)?\\s+(?:on|in)\\s+)?(?:my\\s+)?(.+)$").find(text)
            ?: re("^(.+?)\\s+ke saare items untick karo$").find(text)
        if (untickMatch != null) {
            val target = untickMatch.groupValues[1]
                .replace(re("\\b(?:list|note|checklist)\\b"), "")
                .trim()
            if (target.isNotBlank()) {
                return AskRecallIntent.BulkAction(BulkActionKind.UntickChecklist(target), "Untick all items on “$target”")
            }
        }

        return null
    }

    /**
     * Parses commands like:
     * "which warranty goes with this receipt?"
     * "show the notes linked to my dentist reminder"
     * "what's linked to my passport?"
     */
    fun parseLinkQuery(input: String): AskRecallIntent.LinkQuery? {
        if (input.length > 500) return null
        val text = input.trim().trimEnd('.', '!', '?').lowercase(Locale.ROOT)
        val isLinkWord = re("\\b(linked|link|goes with|related to|attached to|warranty kaunsi hai|ki warranty)\\b").containsMatchIn(text)
        if (!isLinkWord) return null

        val warrantyReceipt = re("\\bwhich warranty goes with (?:this|the|my)?\\s*receipt\\b").containsMatchIn(text) ||
            re("\\b(?:is receipt ki warranty|receipt ki warranty kaunsi hai|receipt ki warranty)\\b").containsMatchIn(text)
        if (warrantyReceipt) {
            return AskRecallIntent.LinkQuery(input, LinkedRecordType.KNOWLEDGE, "receipt")
        }

        re("^(?:link|connect|attach)\\s+(?:this |the |my )?(.+?)\\s+to\\s+(?:my |the )?(.+)$").matchEntire(text)?.let { m ->
            return AskRecallIntent.LinkQuery(input, null, m.groupValues[2].trim())
        }

        re("\\b(?:show|what|whats|any)\\s+(?:the\\s+)?(?:notes|items|things)?\\s*linked to (?:my |the )?(.+)$").matchEntire(text)?.let { m ->
            val target = m.groupValues[1].trim()
            val type = when {
                target.contains("reminder") -> LinkedRecordType.REMINDER
                target.contains("receipt") || target.contains("warranty") -> LinkedRecordType.KNOWLEDGE
                else -> null
            }
            return AskRecallIntent.LinkQuery(input, type, target)
        }

        re("^what(?:'s| is) linked to (?:my |the )?(.+)$").matchEntire(text)?.let { m ->
            return AskRecallIntent.LinkQuery(input, null, m.groupValues[1].trim())
        }

        return null
    }

    /**
     * Parses commands like:
     * "share my WiFi note"
     * "share this receipt"
     * "share passport"
     * "WiFi note share karo"
     */
    private val shareDisallowedPattern = re(
        "^me\\b|\\b(?:current\\s+)?location\\b(?!\\s+(?:note|notes|receipt|file|document|card))|" +
            "\\b(?:a\\s+text|text\\s+(?:message|saying|that|to)|sms|dollars?|money|funds|cash|checkbooks?|" +
            "between\\s+[^.!?;]{1,60}\\s+accounts?|notification\\s+to|live\\s+feed|videos?\\s+of|motivational\\s+quote|to\\s+my\\s+phone)\\b"
    )
    private val shareRecallItemCue = re(
        "\\b(?:note|notes|receipt|receipts|invoice|invoices|bill|bills|warranty|warranties|guarantee|" +
            "subscription|subscriptions|membership|file|files|pdf|pdfs|document|documents|screenshot|screenshots|" +
            "reminder|reminders|card|cards|entry|item|thing|passport|keys|charger|wallet|license|licence|policy|" +
            "ticket|booking|certificate|id|pan|aadhaar|wifi)\\b"
    )

    fun parseShareItem(input: String): AskRecallIntent.ShareItem? {
        if (input.length > 500) return null
        val text = input.trim().trimEnd('.', '!', '?').lowercase(Locale.ROOT)
        var query: String? = null
        val matchEnglish = re("^(?:share|send)\\s+(?:my |this |the )?(.+)$").find(text)
        if (matchEnglish != null) {
            query = matchEnglish.groupValues[1].trim()
        } else {
            val matchHinglish = re("^(.+?)\\s+(?:ko\\s+)?share\\s+karo$").find(text)
                ?: re("^share\\s+karo\\s+(.+)$").find(text)
            if (matchHinglish != null) {
                query = matchHinglish.groupValues[1].trim()
            }
        }
        if (query.isNullOrBlank() || query in setOf("screen", "location", "app", "recall", "it", "this")) return null
        if (shareDisallowedPattern.containsMatchIn(query)) return null
        if (matchEnglish != null && !shareRecallItemCue.containsMatchIn(query)) return null
        return AskRecallIntent.ShareItem(query)
    }
}
