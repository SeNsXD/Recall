package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AskRecallRound2Test {
    private val clock = Clock.fixed(Instant.parse("2026-10-13T04:30:00Z"), ZoneId.of("Asia/Kolkata"))

    private fun route(text: String): AskRecallIntent =
        AskRecallIntentRouter.route(text, emptyList(), clock)

    // =========================================================================
    // PRE-TASK REGRESSION SUITE (52 tests capturing existing working behavior)
    // =========================================================================

    @Test
    fun regression_corePromptExamples() {
        // 1. "delete my last note"
        val r1 = route("delete my last note")
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Delete, query = "last", category = "Notes", resultIndex = null),
            r1
        )

        // 2. "save a note: pick up dry cleaning"
        val r2 = route("save a note: pick up dry cleaning")
        assertEquals(
            AskRecallIntent.SaveText(
                text = "a note: pick up dry cleaning",
                category = "Notes"
            ),
            r2
        )

        // 3. "I kept my passport in the top drawer"
        val r3 = route("I kept my passport in the top drawer")
        assertTrue("Expected SaveLocation but got $r3", r3 is AskRecallIntent.SaveLocation)
        val loc3 = (r3 as AskRecallIntent.SaveLocation).parsed
        assertEquals("Passport", loc3.item)
        assertEquals("Top drawer", loc3.location)
        assertNull(loc3.problem)

        // 4. "remind me to call mom tomorrow at 5pm"
        val r4 = route("remind me to call mom tomorrow at 5pm")
        assertTrue("Expected CreateReminder but got $r4", r4 is AskRecallIntent.CreateReminder)
        val rem4 = (r4 as AskRecallIntent.CreateReminder).parsed
        assertEquals("Call mom", rem4.title)
        assertEquals(LocalDate.of(2026, 10, 14), rem4.date)
        assertEquals(LocalTime.of(17, 0), rem4.time)
        assertNull(rem4.problem)

        // 5. "find my car insurance policy"
        val r5 = route("find my car insurance policy")
        assertEquals(
            AskRecallIntent.Search(listOf("car", "insurance", "policy"), category = null),
            r5
        )

        // 6. "when does my netflix renew"
        val r6 = route("when does my netflix renew")
        assertTrue("Expected Insight but got $r6", r6 is AskRecallIntent.Insight)
        assertEquals(InsightKind.WhenDue, (r6 as AskRecallIntent.Insight).query.kind)
        assertEquals("netflix", r6.query.subject)

        // 7. "show my reminders"
        val r7 = route("show my reminders")
        assertEquals(AskRecallIntent.ListActiveReminders, r7)

        // 8. "what is 12 times 8"
        val r8 = route("what is 12 times 8")
        assertTrue("Expected MathResult but got $r8", r8 is AskRecallIntent.MathResult)
        assertEquals("96", (r8 as AskRecallIntent.MathResult).result)

        // 9. "share my passport receipt"
        val r9 = route("share my passport receipt")
        assertEquals(AskRecallIntent.ShareItem("passport receipt"), r9)
    }

    @Test
    fun regression_itemActionsAndShareWorkingPhrases() {
        // 10. "share my WiFi note"
        assertEquals(AskRecallIntent.ShareItem("wifi note"), route("share my WiFi note"))

        // 11. "send my rent receipt"
        assertEquals(AskRecallIntent.ShareItem("rent receipt"), route("send my rent receipt"))

        // 12. "WiFi note share karo"
        assertEquals(AskRecallIntent.ShareItem("wifi note"), route("WiFi note share karo"))

        // 13. "delete that"
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Delete, query = null, category = null, resultIndex = null),
            route("delete that")
        )

        // 14. "delete the second one"
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Delete, query = null, category = null, resultIndex = 1),
            route("delete the second one")
        )

        // 15. "edit my packing list note"
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Edit, query = "packing", category = "Notes", resultIndex = null),
            route("edit my packing list note")
        )

        // 16. "update that receipt"
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Edit, query = null, category = "Receipts", resultIndex = null),
            route("update that receipt")
        )

        // 17. "remove that warranty"
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Delete, query = null, category = "Warranties", resultIndex = null),
            route("remove that warranty")
        )

        // 18. "delete my gym membership subscription"
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Delete, query = "gym", category = "Subscriptions", resultIndex = null),
            route("delete my gym membership subscription")
        )
    }

    @Test
    fun regression_subscriptionsWarrantiesAndBulkActions() {
        // 19. "add Netflix subscription ₹649 monthly on the 15th"
        val s1 = route("add Netflix subscription ₹649 monthly on the 15th")
        assertTrue(s1 is AskRecallIntent.CreateSubscription)
        assertTrue((s1 as AskRecallIntent.CreateSubscription).candidate.name.contains("Netflix"))
        assertEquals(649.0, s1.candidate.amount!!, 0.01)

        // 20. "track my gym membership 2000 quarterly"
        val s2 = route("track my gym membership 2000 quarterly")
        assertTrue(s2 is AskRecallIntent.CreateSubscription)
        assertEquals("Gym", (s2 as AskRecallIntent.CreateSubscription).candidate.name)
        assertEquals(2000.0, s2.candidate.amount!!, 0.01)

        // 21. "Netflix subscription add karo 649 per month"
        val s3 = route("Netflix subscription add karo 649 per month")
        assertTrue(s3 is AskRecallIntent.CreateSubscription)
        assertEquals("Netflix", (s3 as AskRecallIntent.CreateSubscription).candidate.name)
        assertEquals(649.0, s3.candidate.amount!!, 0.01)

        // 22. "add a 2-year warranty for my Sony TV"
        val w1 = route("add a 2-year warranty for my Sony TV")
        assertTrue(w1 is AskRecallIntent.CreateWarranty)
        assertEquals("Sony Tv", (w1 as AskRecallIntent.CreateWarranty).prefill.name)
        assertEquals(24, w1.prefill.months)

        // 23. "TV ki 2 saal ki warranty add karo"
        val w2 = route("TV ki 2 saal ki warranty add karo")
        assertTrue(w2 is AskRecallIntent.CreateWarranty)
        assertEquals("Tv", (w2 as AskRecallIntent.CreateWarranty).prefill.name)
        assertEquals(24, w2.prefill.months)

        // 24. "move all receipts from last month to bin"
        val b1 = route("move all receipts from last month to bin")
        assertTrue(b1 is AskRecallIntent.BulkAction)
        assertEquals(BulkActionKind.MoveReceiptsToBin(InsightRange.LastMonth), (b1 as AskRecallIntent.BulkAction).kind)

        // 25. "aaj ke saare reminders snooze karo"
        val b2 = route("aaj ke saare reminders snooze karo")
        assertTrue(b2 is AskRecallIntent.BulkAction)
        assertEquals(BulkActionKind.SnoozeTodayReminders(60), (b2 as AskRecallIntent.BulkAction).kind)

        // 26. "untick all items on my packing list"
        val b3 = route("untick all items on my packing list")
        assertTrue(b3 is AskRecallIntent.BulkAction)
        assertEquals(BulkActionKind.UntickChecklist("packing"), (b3 as AskRecallIntent.BulkAction).kind)
    }

    @Test
    fun regression_remindersLocationsAndSearch() {
        // 27. "cancel my dentist reminder"
        val ra1 = route("cancel my dentist reminder")
        assertTrue(ra1 is AskRecallIntent.ReminderAction)
        assertEquals(ReminderActionKind.Delete, (ra1 as AskRecallIntent.ReminderAction).request.kind)
        assertEquals("dentist", ra1.request.query)

        // 28. "snooze my reminder by 30 minutes"
        val ra2 = route("snooze my reminder by 30 minutes")
        assertTrue(ra2 is AskRecallIntent.ReminderAction)
        assertEquals(ReminderActionKind.Snooze, (ra2 as AskRecallIntent.ReminderAction).request.kind)
        assertEquals(30L, ra2.request.deltaMinutes)

        // 29. "kal subah 9 baje dawai yaad dilana" (Hinglish reminder)
        val hr1 = route("kal subah 9 baje dawai yaad dilana")
        assertTrue(hr1 is AskRecallIntent.CreateReminder)
        assertEquals("Dawai", (hr1 as AskRecallIntent.CreateReminder).parsed.title)

        // 30. "my spare keys are in the kitchen drawer"
        val loc1 = route("my spare keys are in the kitchen drawer")
        assertTrue(loc1 is AskRecallIntent.SaveLocation)
        assertEquals("Spare keys", (loc1 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Kitchen drawer", loc1.parsed.location)

        // 31. "put my headphones in the blue bag"
        val loc2 = route("put my headphones in the blue bag")
        assertTrue(loc2 is AskRecallIntent.SaveLocation)
        assertEquals("Headphones", (loc2 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Blue bag", loc2.parsed.location)

        // 32. "maine apna passport almari mein rakha hai" (Hinglish location save)
        val loc3 = route("maine apna passport almari mein rakha hai")
        assertTrue(loc3 is AskRecallIntent.SaveLocation)
        assertEquals("Passport", (loc3 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Almari", loc3.parsed.location)

        // 33. "where did I put my spare keys?"
        assertEquals(
            AskRecallIntent.Search(listOf("spare", "keys"), category = "Things"),
            route("where did I put my spare keys?")
        )

        // 34. "where is my passport"
        assertEquals(
            AskRecallIntent.Search(listOf("passport"), category = "Things"),
            route("where is my passport")
        )
    }

    @Test
    fun regression_insightsFieldQuestionsAndMemory() {
        // 35. "how much did I spend this month"
        val i1 = route("how much did I spend this month")
        assertTrue(i1 is AskRecallIntent.Insight)
        assertEquals(InsightKind.Spend, (i1 as AskRecallIntent.Insight).query.kind)
        assertEquals(InsightRange.Month, i1.query.range)

        // 36. "did I spend more this month than last"
        val i2 = route("did I spend more this month than last")
        assertTrue(i2 is AskRecallIntent.Insight)
        assertEquals(InsightKind.CompareSpend, (i2 as AskRecallIntent.Insight).query.kind)

        // 37. "what's expiring this week"
        val i3 = route("what's expiring this week")
        assertTrue(i3 is AskRecallIntent.Insight)
        assertEquals(InsightKind.Expiring, (i3 as AskRecallIntent.Insight).query.kind)

        // 38. "what did I save yesterday"
        val i4 = route("what did I save yesterday")
        assertTrue(i4 is AskRecallIntent.Insight)
        assertEquals(InsightKind.Timeline, (i4 as AskRecallIntent.Insight).query.kind)
        assertEquals("yesterday", i4.query.subject)

        // 39. "what did I miss?"
        val i5 = route("what did I miss?")
        assertTrue(i5 is AskRecallIntent.Insight)
        assertEquals(InsightKind.Briefing, (i5 as AskRecallIntent.Insight).query.kind)

        // 40. "when does my warranty for Sony TV expire"
        val i6 = route("when does my warranty for Sony TV expire")
        assertTrue(i6 is AskRecallIntent.Insight)
        assertEquals(InsightKind.WhenDue, (i6 as AskRecallIntent.Insight).query.kind)

        // 41. "what is the invoice number in my tax pdf"
        val fq1 = route("what is the invoice number in my tax pdf")
        assertTrue(fq1 is AskRecallIntent.FileQuestion)
        assertEquals("invoice number", (fq1 as AskRecallIntent.FileQuestion).field)

        // 42. "remember that I prefer short answers"
        assertEquals(
            AskRecallIntent.RememberPreference("I prefer short answers"),
            route("remember that I prefer short answers")
        )

        // 43. "what do you remember about my preferences?"
        assertEquals(AskRecallIntent.ListEchoMemories, route("what do you remember about my preferences?"))

        // 44. "forget the memory about reminder timing"
        assertEquals(
            AskRecallIntent.ForgetEchoMemory("reminder timing"),
            route("forget the memory about reminder timing")
        )

        // 45. "clear all my Echo memories"
        assertEquals(AskRecallIntent.ClearEchoMemories, route("clear all my Echo memories"))
    }

    @Test
    fun regression_settingsUtilitiesAndConversation() {
        // 46. "turn on dark mode"
        assertEquals(AskRecallIntent.InAppSetting(InAppSettingKind.DarkTheme, true), route("turn on dark mode"))

        // 47. "backup my data"
        assertEquals(AskRecallIntent.InAppUtility(InAppUtilityKind.CreateBackup), route("backup my data"))

        // 48. "open my receipts"
        assertEquals(AskRecallIntent.OpenCategory("Receipts"), route("open my receipts"))

        // 49. "thank you so much"
        assertEquals(AskRecallIntent.Conversation(EchoReplies.thanks()), route("thank you so much"))

        // 50. "who are you"
        assertEquals(AskRecallIntent.Conversation(EchoReplies.capabilities()), route("who are you"))

        // 51. "scan a document"
        assertEquals(AskRecallIntent.InAppUtility(InAppUtilityKind.ScanDocument), route("scan a document"))

        // 52. "also add milk"
        assertEquals(AskRecallIntent.FollowUp(FollowUpKind.AppendToLastNote, "milk"), route("also add milk"))
    }

    @Test
    fun regression_round2_5_workingMessagesBeforeAndAfter() {
        // Greetings (1..4)
        assertEquals(AskRecallIntent.Conversation(EchoReplies.greeting("", clock)), route("good morning"))
        assertEquals(AskRecallIntent.Conversation(EchoReplies.greeting("", clock)), route("hello echo"))
        assertEquals(AskRecallIntent.Conversation(EchoReplies.greeting("", clock)), route("namaste"))
        assertEquals(AskRecallIntent.Conversation(EchoReplies.greeting("", clock)), route("hey there"))

        // Thanks & small talk & identity (5..10)
        assertEquals(AskRecallIntent.Conversation(EchoReplies.thanks()), route("thank you"))
        assertEquals(AskRecallIntent.Conversation(EchoReplies.thanks()), route("thanks a lot"))
        assertEquals(AskRecallIntent.Conversation(EchoReplies.thanks()), route("thank you so much"))
        assertEquals(AskRecallIntent.Conversation(EchoReplies.capabilities()), route("what can you do"))
        assertEquals(AskRecallIntent.Conversation(EchoReplies.echoName()), route("what is your name"))
        assertEquals(AskRecallIntent.Conversation(EchoReplies.changeUserName()), route("change my name to bob"))

        // Search (11..15)
        assertEquals(AskRecallIntent.Search(listOf("car", "insurance", "policy"), null), route("find my car insurance policy"))
        assertEquals(AskRecallIntent.Search(listOf("passport"), "Things"), route("where is my passport"))
        assertEquals(AskRecallIntent.Search(listOf("wallet"), "Things"), route("where did i put my wallet"))
        assertEquals(AskRecallIntent.Search(listOf("pasta", "recipe"), "Notes"), route("search for pasta recipe note"))
        assertEquals(AskRecallIntent.Search(listOf("flight", "ticket"), null), route("find my flight ticket"))

        // Reminders (16..20)
        val rem1 = route("remind me to call mom tomorrow at 5pm")
        assertTrue(rem1 is AskRecallIntent.CreateReminder)
        assertEquals(AskRecallIntent.ListActiveReminders, route("show my reminders"))
        val remDel = route("cancel my dentist reminder")
        assertTrue(remDel is AskRecallIntent.ReminderAction && remDel.request.kind == ReminderActionKind.Delete)
        val remSnooze = route("snooze my reminder by 30 minutes")
        assertTrue(remSnooze is AskRecallIntent.ReminderAction && remSnooze.request.kind == ReminderActionKind.Snooze)
        val remHinglish = route("kal subah 9 baje dawai yaad dilana")
        assertTrue(remHinglish is AskRecallIntent.CreateReminder)

        // Math (21..23)
        val m1 = route("what is 12 times 8")
        assertTrue(m1 is AskRecallIntent.MathResult && m1.result == "96")
        val m2 = route("what is 25 plus 75")
        assertTrue(m2 is AskRecallIntent.MathResult && m2.result == "100")
        val m3 = route("15% of 200")
        assertTrue(m3 is AskRecallIntent.MathResult && m3.result == "30")

        // Save note & Save location (24..28)
        assertEquals(AskRecallIntent.SaveText("a note: pick up dry cleaning", "Notes"), route("save a note: pick up dry cleaning"))
        assertEquals(AskRecallIntent.SaveText("buy milk", "Notes"), route("add a note to buy milk"))
        assertTrue(route("i put my passport in the top drawer") is AskRecallIntent.SaveLocation)
        assertTrue(route("i left my charger in the car") is AskRecallIntent.SaveLocation)
        assertTrue(route("my spare keys are in the kitchen drawer") is AskRecallIntent.SaveLocation)

        // Delete with confirm card, Edit, Share, Bulk, Memory, Settings (29..36)
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Delete, query = "last", category = "Notes", resultIndex = null),
            route("delete my last note")
        )
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Delete, query = null, category = null, resultIndex = null),
            route("delete that")
        )
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Delete, query = null, category = "Warranties", resultIndex = null),
            route("remove that warranty")
        )
        assertEquals(
            AskRecallIntent.ItemAction(ItemActionKind.Edit, query = "packing", category = "Notes", resultIndex = null),
            route("edit my packing list note")
        )
        assertEquals(AskRecallIntent.ShareItem("passport receipt"), route("share my passport receipt"))
        assertTrue(route("move all receipts from last month to bin") is AskRecallIntent.BulkAction)
        assertEquals(AskRecallIntent.RememberPreference("I prefer short answers"), route("remember that I prefer short answers"))
        assertEquals(AskRecallIntent.InAppSetting(InAppSettingKind.DarkTheme, true), route("turn on dark mode"))
    }

    // =========================================================================
    // TASK 2: Stop routes firing on unrelated text
    // =========================================================================

    @Test
    fun task2_changeMyNameRepliesSettingsInConversationStyle() {
        val intent = route("change my name to bob")
        assertEquals(AskRecallIntent.Conversation(EchoReplies.changeUserName()), intent)
        assertTrue((intent as AskRecallIntent.Conversation).response.contains("Settings"))
    }

    @Test
    fun task2_deleteAndEditDoNotFireOnUnrelatedText() {
        val unrelatedDeleteEdit = listOf(
            "delete dentist from my calendar",
            "remove laundry from my to do list",
            "remove all items from my to do list",
            "remove the connection to my phone",
            "change voice speed",
            "change this song please",
            "change the pin on my savings account to 1234",
        )
        for (phrase in unrelatedDeleteEdit) {
            val intent = route(phrase)
            assertTrue(
                "Expected '$phrase' to be treated as unsupported (Unknown), but got $intent",
                intent is AskRecallIntent.Unknown
            )
            assertEquals(EchoReplies.politeFallback(phrase), (intent as AskRecallIntent.Unknown).prompt)
        }
    }

    @Test
    fun task2_shareDoesNotFireOnUnrelatedText() {
        val unrelatedShare = listOf(
            "send davis a text i'll be there in a few",
            "send me more checkbooks please",
            "send twelve dollars between cabelas and bank of london accounts",
            "share my location with this person",
        )
        for (phrase in unrelatedShare) {
            val intent = route(phrase)
            assertTrue(
                "Expected '$phrase' to be treated as unsupported (Unknown), but got $intent",
                intent is AskRecallIntent.Unknown
            )
            assertEquals(EchoReplies.politeFallback(phrase), (intent as AskRecallIntent.Unknown).prompt)
        }
    }

    @Test
    fun task2_subscriptionDoesNotFireOnUnrelatedText() {
        val unrelatedSubscription = listOf(
            "track my order",
            "add mary to my phone plan, please",
        )
        for (phrase in unrelatedSubscription) {
            val intent = route(phrase)
            assertTrue(
                "Expected '$phrase' to be treated as unsupported (Unknown), but got $intent",
                intent is AskRecallIntent.Unknown
            )
            assertEquals(EchoReplies.politeFallback(phrase), (intent as AskRecallIntent.Unknown).prompt)
        }
    }

    @Test
    fun task2_saveLocationDoesNotFireOnUnrelatedText() {
        val unrelatedLocation = listOf(
            "please put my account on hold",
            "put volume setting on number 4",
            "i placed an order and i need it tracked",
            "put 100 dollars from the checking into the savings account",
        )
        for (phrase in unrelatedLocation) {
            val intent = route(phrase)
            assertTrue(
                "Expected '$phrase' to be treated as unsupported (Unknown), but got $intent",
                intent is AskRecallIntent.Unknown
            )
            assertEquals(EchoReplies.politeFallback(phrase), (intent as AskRecallIntent.Unknown).prompt)
        }
    }

    // =========================================================================
    // TASK 3: Don't let "thank you" hijack a request
    // =========================================================================

    @Test
    fun task3_thankYouDoesNotHijackRequests() {
        val stopBankPhrase = "i need you to place a stop on my bank account, thank you"
        val stopBank = route(stopBankPhrase)
        assertTrue(
            "Request with trailing 'thank you' must not get the thanks Conversation reply: $stopBank",
            stopBank !is AskRecallIntent.Conversation
        )
        assertEquals(
            AskRecallIntent.Unknown(EchoReplies.politeFallback(stopBankPhrase), EchoReplies.fallbackChipsFor(stopBankPhrase)),
            stopBank
        )

        val reminderWithThanks = route("remind me to call mom tomorrow at 5pm, thank you")
        assertTrue(
            "Reminder with trailing 'thank you' must route to CreateReminder: $reminderWithThanks",
            reminderWithThanks is AskRecallIntent.CreateReminder
        )

        // Pure thank-yous must still get the thanks reply
        for (pureThanks in listOf("thank you", "thanks a lot", "thank you so much", "that was great, thank you", "many thanks")) {
            assertEquals(
                "Expected pure thanks for '$pureThanks'",
                AskRecallIntent.Conversation(EchoReplies.thanks()),
                route(pureThanks)
            )
        }
    }

    // =========================================================================
    // TASK 4: Polite fallback for off-topic questions
    // =========================================================================

    @Test
    fun task4_offTopicQuestionsGetPoliteFallbackAndChips() {
        val offTopicExamples = listOf(
            "how would you say fly in italian",
            "what's the weather like",
            "what time is it in adelaide, australia",
            "what is the status of my flight",
            "play some music",
            "give me a recipe for pasta",
            "how do i get to the airport",
        )
        for (phrase in offTopicExamples) {
            val intent = route(phrase)
            assertEquals(
                "Expected polite fallback Unknown for '$phrase'",
                AskRecallIntent.Unknown(EchoReplies.politeFallback(phrase), EchoReplies.fallbackChipsFor(phrase)),
                intent
            )
            assertEquals(3, (intent as AskRecallIntent.Unknown).chips.size)
        }
    }

    @Test
    fun task4_recallItemsAndSearchVerbsStillSearchAsToday() {
        assertEquals(
            AskRecallIntent.Search(listOf("flight", "ticket"), category = null),
            route("find my flight ticket")
        )
        assertEquals(
            AskRecallIntent.Search(listOf("weather", "station", "receipt"), category = "Things"),
            route("where is my weather station receipt")
        )
        assertEquals(
            AskRecallIntent.Search(listOf("pasta", "recipe"), category = "Notes"),
            route("search for pasta recipe note")
        )

        // Additional Recall item / search verb variations that must keep searching
        for (phrase in listOf(
            "show my flight booking",
            "open my pasta recipe file",
            "find airport parking receipt",
            "my hotel booking",
            "flight ticket",
        )) {
            val intent = route(phrase)
            assertTrue("Expected Search for '$phrase', but got $intent", intent is AskRecallIntent.Search)
        }
    }

    @Test
    fun task4_ifSearchWouldReturnResultsNeverReplaceWithFallback() {
        val savedNote = AskRecallResult(
            key = "memory-1",
            title = "Pasta recipe",
            detail = "Boil water, add pasta and olive oil",
            category = "Notes",
            route = "saved_notes",
            lockKeys = emptySet(),
            updatedAt = 100L,
            searchable = "Pasta recipe Boil water, add pasta and olive oil"
        )
        // Without matching saved documents -> fallback
        assertTrue(route("give me a recipe for pasta") is AskRecallIntent.Unknown)

        // With matching saved document -> never replaced by fallback; returns Search with matching results
        val withMatchingDoc = AskRecallIntentRouter.route(
            raw = "give me a recipe for pasta",
            cards = emptyList(),
            clock = clock,
            documents = listOf(savedNote)
        )
        assertTrue("Expected Search when saved document matches, got $withMatchingDoc", withMatchingDoc is AskRecallIntent.Search)
        val matches = AskRecallSearch.match(withMatchingDoc as AskRecallIntent.Search, listOf(savedNote))
        assertEquals(1, matches.size)
        assertEquals("memory-1", matches.first().key)
    }

    // =========================================================================
    // ROUND 2.5 TASK 1: "thank you" sentences vs real requests with thanks
    // =========================================================================

    @Test
    fun round2_5_task1_thankYouSentencesAndRequests() {
        val friendlyThanks = listOf(
            "you have been a big help, thank you so much",
            "i want to thank you for helping",
            "thanks please",
            "that’s all i need, thanks!",
            "i would like to thank you",
            "i need to thank you",
            "thank you so much",
            "thanks a lot",
        )
        for (phrase in friendlyThanks) {
            assertEquals(
                "Expected thanks Conversation for '$phrase'",
                AskRecallIntent.Conversation(EchoReplies.thanks()),
                route(phrase)
            )
        }

        val realRequestsWithThanks = listOf(
            "i need you to place a stop on my bank account, thank you",
            "send sal a text and tell them thanks",
            "call mom, thanks",
            "remind me to pay rent tomorrow, thank you",
        )
        for (phrase in realRequestsWithThanks) {
            val intent = route(phrase)
            assertTrue(
                "Expected '$phrase' NOT to get 'You're welcome', but got $intent",
                intent != AskRecallIntent.Conversation(EchoReplies.thanks())
            )
        }
        assertTrue(route("remind me to pay rent tomorrow, thank you") is AskRecallIntent.CreateReminder)
    }

    // =========================================================================
    // ROUND 2.5 TASK 2: Remaining false SaveLocation routes
    // =========================================================================

    @Test
    fun round2_5_task2_falseSaveLocationRoutesBlocked() {
        val mustNotSaveLocation = listOf(
            "put appointment on my calendar for tomorrow",
            "put this song on my edm playlist",
            "put smooth operator by sade on my playlist",
            "put clean stovetop on my list of reminders",
            "put wash the counters down on my list of pending tasks",
            "please put my acupuncture appointment on my to list",
            "leave the date of june 4 open on my calendar",
            "put a hault on my savings account",
            "put a tire inspection on my schedule please",
            "put my music on, please",
            "put the lights on low",
            "the 21st, what is on my calendar",
            "i left my phone somewhere",
        )
        for (phrase in mustNotSaveLocation) {
            val intent = route(phrase)
            assertTrue(
                "Expected '$phrase' NOT to route to SaveLocation or save anything, but got $intent",
                intent !is AskRecallIntent.SaveLocation &&
                    intent !is AskRecallIntent.SaveText &&
                    intent !is AskRecallIntent.CreateReminder &&
                    intent !is AskRecallIntent.CreateSubscription &&
                    intent !is AskRecallIntent.CreateWarranty &&
                    intent !is AskRecallIntent.SaveAttachment
            )
        }

        // Must STILL save a location:
        val loc1 = route("i put my passport in the top drawer")
        assertTrue("Expected SaveLocation for passport, got $loc1", loc1 is AskRecallIntent.SaveLocation)
        assertEquals("Passport", (loc1 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Top drawer", loc1.parsed.location)

        val loc2 = route("keys are on the kitchen shelf")
        assertTrue("Expected SaveLocation for keys, got $loc2", loc2 is AskRecallIntent.SaveLocation)
        assertEquals("Keys", (loc2 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Kitchen shelf", loc2.parsed.location)

        val loc3 = route("i left my charger in the car")
        assertTrue("Expected SaveLocation for charger, got $loc3", loc3 is AskRecallIntent.SaveLocation)
        assertEquals("Charger", (loc3 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Car", loc3.parsed.location)

        // Must still search:
        assertEquals(
            AskRecallIntent.Search(listOf("wallet"), category = "Things"),
            route("where did i put my wallet")
        )
    }

    // =========================================================================
    // ROUND 2.5 TASK 3: Don't let polite fallback hide real searches of notes
    // =========================================================================

    @Test
    fun round2_5_task3_searchCuesNotHiddenByFallback() {
        val mustSearch = listOf(
            "did i jot down a time to see my accountant",
            "did i write down the wifi password",
            "do i have a note about the plumber",
            "did i save my insurance number",
            "have i saved anything about the trip",
        )
        for (phrase in mustSearch) {
            val intent = route(phrase)
            assertTrue(
                "Expected '$phrase' to route to Search, but got $intent",
                intent is AskRecallIntent.Search
            )
        }

        val mustFallback = listOf(
            "what is the weather in tallahassee",
            "how do you say please in arabic",
            "what is this song",
            "take bread off my shopping list and add milk",
        )
        for (phrase in mustFallback) {
            val intent = route(phrase)
            assertEquals(
                "Expected '$phrase' to get polite fallback Unknown, but got $intent",
                AskRecallIntent.Unknown(EchoReplies.politeFallback(phrase), EchoReplies.fallbackChipsFor(phrase)),
                intent
            )
        }
    }

    // =========================================================================
    // ROUND 2.5b: Guard "<item> is/are in/on/at <place>" against questions
    // =========================================================================

    @Test
    fun round2_5b_questionsWithIsAreInOnAtDoNotSaveLocation() {
        val mustNotSave = listOf(
            "tell me what the time is in dallas",
            "i wanna know how many pounds are in 10 kilos",
            "italy is in what timezone",
            "check how much air is in my tires",
            "tell me what the gas mileage is on my car",
            "ac temperature is at what",
        )
        for (phrase in mustNotSave) {
            val intent = route(phrase)
            assertTrue(
                "Expected '$phrase' NOT to route to SaveLocation or save anything, but got $intent",
                intent !is AskRecallIntent.SaveLocation &&
                    intent !is AskRecallIntent.SaveText &&
                    intent !is AskRecallIntent.CreateReminder &&
                    intent !is AskRecallIntent.CreateSubscription &&
                    intent !is AskRecallIntent.CreateWarranty &&
                    intent !is AskRecallIntent.SaveAttachment
            )
        }

        // Must STILL save:
        val loc1 = route("keys are on the kitchen shelf")
        assertTrue("Expected SaveLocation for 'keys are on the kitchen shelf', got $loc1", loc1 is AskRecallIntent.SaveLocation)
        assertEquals("Keys", (loc1 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Kitchen shelf", loc1.parsed.location)

        val loc2 = route("my passport is in the top drawer")
        assertTrue("Expected SaveLocation for 'my passport is in the top drawer', got $loc2", loc2 is AskRecallIntent.SaveLocation)
        assertEquals("Passport", (loc2 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Top drawer", loc2.parsed.location)

        val loc3 = route("i left my charger in the car")
        assertTrue("Expected SaveLocation for 'i left my charger in the car', got $loc3", loc3 is AskRecallIntent.SaveLocation)
        assertEquals("Charger", (loc3 as AskRecallIntent.SaveLocation).parsed.item)
        assertEquals("Car", loc3.parsed.location)
    }
}

