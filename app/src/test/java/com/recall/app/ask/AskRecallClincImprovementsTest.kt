package com.recall.app.ask

import com.recall.app.data.local.CustomLibraryCardEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class AskRecallClincImprovementsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock: Clock = Clock.fixed(Instant.parse("2026-10-14T04:30:00Z"), zone) // 10:00 IST

    private val gymCard = CustomLibraryCardEntity(
        id = 5,
        name = "Gym Notes",
        normalizedName = "gym notes",
        description = null,
        iconId = "i",
        accentId = "a",
        createdAt = 0,
    )

    private fun route(text: String, cards: List<CustomLibraryCardEntity> = emptyList()) =
        AskRecallIntentRouter.route(text, cards, clock)

    @Test
    fun regression_existingWorkingMessagesKeepExactRouting() {
        // 1-6: Reminders (create, list, cancel, snooze, wake)
        val r1 = route("remind me to call mom tomorrow at 6pm")
        assertTrue(r1 is AskRecallIntent.CreateReminder)
        assertEquals("Call mom", (r1 as AskRecallIntent.CreateReminder).parsed.title)

        val r2 = route("set a reminder to pay rent on the 1st")
        assertTrue(r2 is AskRecallIntent.CreateReminder)

        val r3 = route("show my reminders")
        assertEquals(AskRecallIntent.ListActiveReminders, r3)

        val r4 = route("cancel my dentist reminder")
        assertTrue(r4 is AskRecallIntent.ReminderAction)
        assertEquals(ReminderActionKind.Delete, (r4 as AskRecallIntent.ReminderAction).request.kind)
        assertEquals("dentist", r4.request.query)

        val r5 = route("snooze my reminder by 30 minutes")
        assertTrue(r5 is AskRecallIntent.ReminderAction)
        assertEquals(ReminderActionKind.Snooze, (r5 as AskRecallIntent.ReminderAction).request.kind)
        assertEquals(30L, r5.request.deltaMinutes)

        val r6 = route("wake me up at 6am")
        assertTrue(r6 is AskRecallIntent.CreateReminder)

        // 7-12: Searches
        val s1 = route("find my passport")
        assertEquals(AskRecallIntent.Search(listOf("passport")), s1)

        val s2 = route("where did I put my charger")
        assertEquals(AskRecallIntent.Search(listOf("charger"), "Things"), s2)

        val s3 = route("search receipts for laptop")
        assertEquals(AskRecallIntent.Search(listOf("laptop"), "Receipts"), s3)

        val s4 = route("Find the screenshot containing an OTP")
        assertEquals(AskRecallIntent.Search(listOf("otp"), "Screenshots"), s4)

        val s5 = route("where is my passport")
        assertEquals(AskRecallIntent.Search(listOf("passport"), "Things"), s5)

        val s6 = route("show gym plan")
        assertEquals(AskRecallIntent.Search(listOf("gym", "plan")), s6)

        // 13-14: Saving locations
        val l1 = route("I put my passport in the blue drawer")
        assertTrue(l1 is AskRecallIntent.SaveLocation)
        assertEquals("passport", (l1 as AskRecallIntent.SaveLocation).parsed.item?.lowercase())

        val l2 = route("my charger is in the bedroom drawer")
        assertTrue(l2 is AskRecallIntent.SaveLocation)

        // 15-20: Saving notes & custom card items
        val n1 = route("take a note buy groceries")
        assertEquals(AskRecallIntent.SaveText("buy groceries", "Notes"), n1)

        val n2 = route("add note buy milk")
        assertEquals(AskRecallIntent.SaveText("buy milk", "Notes"), n2)

        val n3 = route("note down: call plumber")
        assertEquals(AskRecallIntent.SaveText("call plumber", "Notes"), n3)

        val n4 = route("save a receipt for headphones 2499")
        assertEquals(AskRecallIntent.SaveText("headphones 2499", "Receipts"), n4)

        val n5 = route("Meeting with Alex at 4pm discuss design - save this to sticky note")
        assertEquals(AskRecallIntent.SaveText("Meeting with Alex at 4pm discuss design", "Notes"), n5)

        val n6 = route("add leg day to gym notes", listOf(gymCard))
        assertEquals(AskRecallIntent.SaveText("leg day", "Gym Notes", 5L), n6)

        // 21-26: Greetings, thanks, small talk, goodbye
        assertTrue(route("hi") is AskRecallIntent.Conversation)
        assertTrue(route("good morning") is AskRecallIntent.Conversation)
        assertTrue(route("thanks") is AskRecallIntent.Conversation)
        assertTrue(route("thank you echo") is AskRecallIntent.Conversation)
        assertTrue(route("what can you do") is AskRecallIntent.Conversation)
        assertTrue(route("bye") is AskRecallIntent.Conversation)

        // 27-29: Math
        val m1 = route("25 * 4")
        assertTrue(m1 is AskRecallIntent.MathResult)
        assertEquals("100", (m1 as AskRecallIntent.MathResult).result)

        val m2 = route("what is 15% of 250")
        assertTrue(m2 is AskRecallIntent.MathResult)
        assertEquals("37.5", (m2 as AskRecallIntent.MathResult).result)

        val m3 = route("what is 450 * 12")
        assertTrue(m3 is AskRecallIntent.MathResult)
        assertEquals("5400", (m3 as AskRecallIntent.MathResult).result)

        // 30-32: Deleting & item actions
        val d1 = route("delete that")
        assertEquals(AskRecallIntent.ItemAction(ItemActionKind.Delete), d1)

        val d2 = route("delete my passport note")
        assertEquals(AskRecallIntent.ItemAction(ItemActionKind.Delete, query = "passport", category = "Notes"), d2)

        val d3 = route("edit my gym plan note")
        assertEquals(AskRecallIntent.ItemAction(ItemActionKind.Edit, query = "gym plan", category = "Notes"), d3)

        // 33-38: Spending & insights
        val i1 = route("how much did I spend this month")
        assertEquals(AskRecallIntent.Insight(InsightQuery(InsightKind.Spend, InsightRange.Month)), i1)

        val i2 = route("did I spend more this month than last?")
        assertEquals(AskRecallIntent.Insight(InsightQuery(InsightKind.CompareSpend)), i2)

        val i3 = route("when does my netflix subscription renew")
        assertEquals(AskRecallIntent.Insight(InsightQuery(InsightKind.WhenDue, subject = "netflix")), i3)

        val i4 = route("what's expiring this week")
        assertEquals(AskRecallIntent.Insight(InsightQuery(InsightKind.Expiring, InsightRange.Week)), i4)

        val i5 = route("how much do I pay for subscriptions per month")
        assertEquals(AskRecallIntent.Insight(InsightQuery(InsightKind.SubscriptionCost)), i5)

        val i6 = route("what did I miss?")
        assertEquals(AskRecallIntent.Insight(InsightQuery(InsightKind.Briefing)), i6)
    }

    @Test
    fun task1_tolerantGreetingsThanksGoodbyesCapabilitiesAndSmallTalk() {
        val conversationalPhrases = listOf(
            "hello, how's your day",
            "hey there, how are you today",
            "hi there, how are you doing",
            "are you okay",
            "many thanks",
            "i appreciate the help",
            "thank you for your help",
            "what can you help with",
            "what kind of things can you help with",
            "catch you later",
            "see you later",
            "have a good day, bye",
        )
        for (phrase in conversationalPhrases) {
            val intent = route(phrase)
            assertTrue("Expected Conversation for \"$phrase\" but got $intent", intent is AskRecallIntent.Conversation)
        }
    }

    @Test
    fun task1_identityAndUserNameReplies() {
        val nameReply = route("what's your name")
        assertTrue(nameReply is AskRecallIntent.Conversation)
        assertTrue((nameReply as AskRecallIntent.Conversation).response.contains("Echo"))

        val makerReply = route("who made you")
        assertTrue(makerReply is AskRecallIntent.Conversation)
        assertTrue((makerReply as AskRecallIntent.Conversation).response.contains("Recall"))

        val botReply = route("are you a bot")
        assertTrue(botReply is AskRecallIntent.Conversation)
        assertTrue((botReply as AskRecallIntent.Conversation).response.contains("Echo"))

        val prevName = AskRecallIntentRouter.greetingName
        try {
            AskRecallIntentRouter.greetingName = ""
            val blankUserReply = route("what's my name")
            assertTrue(blankUserReply is AskRecallIntent.Conversation)
            val blankText = (blankUserReply as AskRecallIntent.Conversation).response
            assertTrue(blankText.contains("don't know", ignoreCase = true))
            assertTrue(blankText.contains("Settings", ignoreCase = true))

            AskRecallIntentRouter.greetingName = "Asha"
            val setUserReply = route("what's my name")
            assertTrue(setUserReply is AskRecallIntent.Conversation)
            assertTrue((setUserReply as AskRecallIntent.Conversation).response.contains("Asha"))
        } finally {
            AskRecallIntentRouter.greetingName = prevName
        }
    }

    @Test
    fun task1_nounSearchesWithConversationalWordsStillSearch() {
        val searchPhrases = listOf(
            "find my thank you card",
            "hello kitty receipt",
            "where is my greeting card",
        )
        for (phrase in searchPhrases) {
            val intent = route(phrase)
            assertTrue("Expected Search for \"$phrase\" but got $intent", intent is AskRecallIntent.Search)
        }
    }

    @Test
    fun task2_libraryCardErrorOnlyOnActualCardSaveCommands() {
        val falsePositives = listOf(
            "what can you do to make yourself useful",
            "i need to make a transfer of my money",
            "walk me through how to make a vacation request",
            "how long does it take to make mashed potatoes",
            "what ingredients do you need to make lasagna",
            "can you add an event to my calendar",
            "add this song to my rock playlist",
            "add funds to the retirement account from the pnc account only",
            "i don't remember the pin number to my card",
        )
        for (phrase in falsePositives) {
            val intent = route(phrase)
            if (intent is AskRecallIntent.Unknown) {
                assertFalse(
                    "Should not return Library card error for \"$phrase\"",
                    intent.prompt.contains("couldn't identify that Library card")
                )
            }
        }

        val missingCardCommands = listOf(
            "add milk to my groceries card",
            "please add milk to my groceries card",
            "can you save passport number to my travel card",
            "i want to put bread into my groceries card",
        )
        for (command in missingCardCommands) {
            val intent = route(command)
            assertTrue("Expected Unknown Library card error for \"$command\" but got $intent", intent is AskRecallIntent.Unknown)
            assertTrue((intent as AskRecallIntent.Unknown).prompt.contains("couldn't identify that Library card"))
        }

        // Existing custom card still saves properly
        val existingSave = route("add leg day to gym notes", listOf(gymCard))
        assertEquals(AskRecallIntent.SaveText("leg day", "Gym Notes", 5L), existingSave)
    }

    @Test
    fun task3_contractionsDoNotSplitIntoStraySearchFragments() {
        val lostCellphone = route("help, i've lost my cellphone!")
        assertEquals(AskRecallIntent.Search(listOf("help", "lost", "cellphone")), lostCellphone)

        // Straight and curly apostrophes
        val curlyCellphone = route("help, i’ve lost my cellphone!")
        assertEquals(AskRecallIntent.Search(listOf("help", "lost", "cellphone")), curlyCellphone)

        val phoneLeft = route("my phone isn't where i left it")
        assertTrue(phoneLeft is AskRecallIntent.Search)
        val phoneTerms = (phoneLeft as AskRecallIntent.Search).terms
        assertTrue(phoneTerms.contains("phone"))
        assertFalse(phoneTerms.any { it in setOf("isn", "t", "ve", "m", "d", "ll", "re") })

        val fragmentsCheck = listOf(
            "i'm looking for my chase account",
            "i’d like to check my credit score",
            "why didn't my card work",
            "i can’t find my luggage",
        )
        val strayFragments = setOf("ve", "isn", "aren", "wasn", "weren", "don", "doesn", "didn", "couldn", "won", "wouldn", "shouldn", "t", "m", "d", "ll", "re")
        for (query in fragmentsCheck) {
            val words = AskRecallIntentRouter.words(query)
            assertTrue("Stray fragment found in $words for \"$query\"", words.none { it in strayFragments })
        }
    }
}
