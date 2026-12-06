package com.recall.app.ask

import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class EchoQuickChip(
    val label: String,
    val command: String,
    // Sentence starters such as "Search for " end with a space: they go into the message bar instead of being sent as they are.
    val submitImmediately: Boolean = !command.endsWith(" "),
)

object EchoReplies {

    private val timeWordRegex = Regex("(?i)\\b(?:tomorrow|today|tonight|yesterday|morning|afternoon|evening|night|am|pm|o'clock|monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|wed|thu|fri|sat|sun|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec|january|february|march|april|june|july|august|september|october|november|december|week|month|year|daily|weekly|hourly|at\\s+\\d|in\\s+\\d|next|every|later|soon|remind|alarm|alert|schedule|clock|baje|kal|parso)\\b")
    private val noteLeadRegex = Regex("(?i)\\b(?:note|idea|thought|list|recipe|quote|remember|draft|buy|groceries|todo|to-do)\\b")

    fun greeting(name: String, clock: Clock = Clock.systemDefaultZone()): String {
        val hour = LocalTime.now(clock).hour
        val timeOfDay = when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Hello"
        }
        val cleanName = name.trim()
        return if (cleanName.isNotBlank()) "$timeOfDay, $cleanName! How can I help you today?"
        else "$timeOfDay! How can I help you today?"
    }

    fun thanks(): String {
        return "You're welcome! Let me know if you need anything else."
    }

    fun capabilities(): String {
        return "I can help you search your Library, remember where you put things, save notes, receipts, warranties, and subscriptions, and keep track of your reminders."
    }

    fun echoName(): String {
        return "I'm Echo, your assistant in Recall."
    }

    fun maker(): String {
        return "I was built for Recall to help you remember and find things on your phone."
    }

    fun botIdentity(): String {
        return "I'm Echo, an assistant built into Recall—not a human, just here to help you remember and find your things."
    }

    fun userName(name: String): String {
        val cleanName = name.trim()
        return if (cleanName.isNotBlank()) "Your name is $cleanName."
        else "I don't know your name yet. You can set it in Settings."
    }

    fun changeUserName(): String {
        return "You can change your name in Settings."
    }

    fun politeFallback(input: String = ""): String {
        return if (input.isNotBlank()) "I didn't quite catch that for \"$input\". Did you mean to:"
        else "I'm not sure what you'd like to do. Try asking me to find something, save a note, or set a reminder."
    }

    fun fallbackChipsFor(input: String): List<EchoQuickChip> {
        val clean = input.trim()
        if (clean.isBlank()) return fallbackSuggestions()

        val searchChip = EchoQuickChip("Search for it", "Search for $clean")
        val reminderChip = EchoQuickChip("Set a reminder", "Remind me to $clean")
        val noteChip = EchoQuickChip("Save as a note", "Save note: $clean")

        val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        val hasTime = timeWordRegex.containsMatchIn(clean)
        val hasNoteCue = noteLeadRegex.containsMatchIn(clean)
        val isShortNounPhrase = words.size in 1..3 && !hasTime && !hasNoteCue

        return when {
            hasTime -> listOf(reminderChip, searchChip, noteChip)
            isShortNounPhrase -> listOf(searchChip, reminderChip, noteChip)
            hasNoteCue -> listOf(noteChip, reminderChip, searchChip)
            else -> listOf(searchChip, reminderChip, noteChip)
        }
    }

    fun searchHeader(count: Int, terms: String): String {
        val clean = terms.trim()
        return when {
            count == 0 -> "No results found for \"$clean\"."
            count == 1 -> "Found 1 result for \"$clean\":"
            else -> "Found $count results for \"$clean\":"
        }
    }

    fun reminderCreated(title: String, date: Any?, time: Any?): String {
        val cleanTitle = title.trim().ifBlank { "Reminder" }
        val dateStr = when (date) {
            is LocalDate -> formatDay(date)
            null -> ""
            else -> date.toString()
        }
        val timeStr = when (time) {
            is LocalTime -> time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
            null -> ""
            else -> time.toString()
        }
        val whenStr = listOf(dateStr, timeStr).filter { it.isNotBlank() }.joinToString(" at ")
        return if (whenStr.isNotBlank()) "Set reminder: \"$cleanTitle\" for $whenStr"
        else "Set reminder: \"$cleanTitle\""
    }

    fun locationSaved(item: String, location: String): String {
        val cleanItem = item.trim().ifBlank { "Item" }
        val cleanLoc = location.trim().ifBlank { "saved location" }
        return "Saved location: \"$cleanItem\" is in $cleanLoc"
    }

    fun noteSaved(title: String, category: String, amountText: String? = null): String {
        val cleanTitle = title.trim().ifBlank { "Note" }
        val cleanCat = category.trim().ifBlank { "Notes" }
        return if (!amountText.isNullOrBlank()) "Saved \"$cleanTitle\" ($amountText) to $cleanCat"
        else "Saved \"$cleanTitle\" to $cleanCat"
    }

    fun itemDeleted(title: String): String {
        val cleanTitle = title.trim().ifBlank { "Item" }
        return "Moved \"$cleanTitle\" to Bin"
    }

    fun reminderClarificationChips(intent: AskRecallIntent.CreateReminder): List<EchoQuickChip> {
        val p = intent.parsed
        return when {
            p.title.isBlank() -> listOf(
                EchoQuickChip("Groceries", "Remind me to buy groceries"),
                EchoQuickChip("Call Mom", "Remind me to call Mom"),
                EchoQuickChip("Pay bills", "Remind me to pay bills"),
            )
            p.missingDate && p.missingTime -> listOf(
                EchoQuickChip("Today at 5 PM", "today at 5pm"),
                EchoQuickChip("Tomorrow at 9 AM", "tomorrow at 9am"),
                EchoQuickChip("Tonight at 8 PM", "tonight at 8pm"),
            )
            p.missingTime -> listOf(
                EchoQuickChip("9:00 AM", "at 9am"),
                EchoQuickChip("12:00 PM", "at 12pm"),
                EchoQuickChip("6:00 PM", "at 6pm"),
            )
            p.missingDate -> listOf(
                EchoQuickChip("Today", "today"),
                EchoQuickChip("Tomorrow", "tomorrow"),
                EchoQuickChip("Next Monday", "next Monday"),
            )
            else -> listOf(
                EchoQuickChip("Tomorrow at 9 AM", "tomorrow at 9am"),
                EchoQuickChip("In 1 hour", "in 1 hour"),
            )
        }
    }

    fun fallbackSuggestions(): List<EchoQuickChip> {
        return listOf(
            EchoQuickChip("Where are my keys?", "Where are my keys?"),
            EchoQuickChip("Set a reminder", "Remind me to check mail tomorrow at 9am"),
            EchoQuickChip("Save a note", "Save note: Wi-Fi password is Secret123"),
        )
    }

    fun contextualChipsFor(
        intent: AskRecallIntent?,
        hasLastMonthData: Boolean = false,
        hasActiveReminders: Boolean = false,
        hasFiles: Boolean = false,
    ): List<EchoQuickChip> {
        if (intent == null) return emptyList()
        return when (intent) {
            is AskRecallIntent.Insight -> when (intent.query.kind) {
                InsightKind.Spend -> buildList {
                    add(EchoQuickChip("Show receipts", "open Receipts"))
                    if (hasLastMonthData) add(EchoQuickChip("Compare to last month", "did I spend more this month than last?"))
                    add(EchoQuickChip("Biggest spend", "which subscription costs the most"))
                }
                InsightKind.CompareSpend, InsightKind.CompareSubscriptions -> buildList {
                    add(EchoQuickChip("Show receipts", "open Receipts"))
                    add(EchoQuickChip("This month's spend", "how much did I spend this month"))
                }
                InsightKind.Expiring, InsightKind.Renewing -> buildList {
                    add(EchoQuickChip("Show warranties", "open Warranties"))
                    add(EchoQuickChip("Show subscriptions", "open Subscriptions"))
                }
                InsightKind.Briefing -> buildList {
                    if (hasActiveReminders) add(EchoQuickChip("Show today's reminders", "show active reminders"))
                    add(EchoQuickChip("What's expiring?", "what is expiring soon"))
                    add(EchoQuickChip("This month's spend", "how much did I spend this month"))
                }
                else -> followUpChipsFor(intent)
            }
            is AskRecallIntent.CreateReminder, is AskRecallIntent.ListActiveReminders, is AskRecallIntent.ReminderAction -> buildList {
                add(EchoQuickChip("Add reminder", "remind me "))
                add(EchoQuickChip("Show today's reminders", "show active reminders"))
                if (hasActiveReminders) add(EchoQuickChip("Snooze next by 1h", "snooze that by 1 hour"))
            }
            is AskRecallIntent.FileQuestion -> buildList {
                add(EchoQuickChip("Open file", "open file"))
                if (hasFiles) add(EchoQuickChip("Find another file", "search files for "))
            }
            else -> followUpChipsFor(intent)
        }
    }

    fun followUpChipsFor(intent: AskRecallIntent, hasResults: Boolean = true): List<EchoQuickChip> {
        return when (intent) {
            is AskRecallIntent.Search -> if (hasResults) listOf(
                EchoQuickChip("Search again", "Search for "),
                EchoQuickChip("Where I Put It", "Where is my "),
                EchoQuickChip("Active reminders", "Show active reminders"),
            ) else listOf(
                EchoQuickChip("Where is my passport?", "Where is my passport?"),
                EchoQuickChip("Show my notes", "Open Notes"),
                EchoQuickChip("Show reminders", "Show active reminders"),
            )
            is AskRecallIntent.CreateReminder -> listOf(
                EchoQuickChip("Show active reminders", "Show active reminders"),
                EchoQuickChip("Set another reminder", "Remind me to "),
            )
            is AskRecallIntent.SaveLocation -> listOf(
                EchoQuickChip("Where is my passport?", "Where is my passport?"),
                EchoQuickChip("Save another location", "I put my "),
            )
            is AskRecallIntent.SaveText -> listOf(
                EchoQuickChip("Show my notes", "Open Notes"),
                EchoQuickChip("Save another note", "Save note "),
            )
            is AskRecallIntent.ListActiveReminders -> listOf(
                EchoQuickChip("Set a reminder", "Remind me to "),
                EchoQuickChip("Search Library", "Search for "),
            )
            is AskRecallIntent.Conversation -> listOf(
                EchoQuickChip("Where are my keys?", "Where are my keys?"),
                EchoQuickChip("Set a reminder", "Remind me tomorrow at 9am"),
                EchoQuickChip("Show active reminders", "Show active reminders"),
            )
            else -> listOf(
                EchoQuickChip("Where are my keys?", "Where are my keys?"),
                EchoQuickChip("Set a reminder", "Remind me tomorrow at 9am"),
                EchoQuickChip("Show active reminders", "Show active reminders"),
            )
        }
    }

    private fun formatDay(date: LocalDate?): String = when (date) {
        null -> ""
        LocalDate.now() -> "today"
        LocalDate.now().plusDays(1) -> "tomorrow"
        LocalDate.now().minusDays(1) -> "yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
    }
}
