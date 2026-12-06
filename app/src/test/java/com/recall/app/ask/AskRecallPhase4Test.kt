package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class AskRecallPhase4Test {
    private val clock = Clock.fixed(Instant.parse("2026-10-25T10:00:00Z"), ZoneId.of("UTC"))

    // 4.1 Typo tolerance and close matches
    @Test
    fun typoTolerance_handlesCommonTyposOnSecondPass() {
        // "remind me tomorow to call doctor" -> CreateReminder
        val r1 = AskRecallIntentRouter.route("remind me tomorow to call doctor", emptyList(), clock)
        assertTrue(r1 is AskRecallIntent.CreateReminder)
        assertEquals("Call doctor", (r1 as AskRecallIntent.CreateReminder).parsed.title)

        // "reseipts" -> OpenCategory("Receipts")
        val r2 = AskRecallIntentRouter.route("reseipts", emptyList(), clock)
        assertTrue(r2 is AskRecallIntent.OpenCategory)
        assertEquals("Receipts", (r2 as AskRecallIntent.OpenCategory).category)

        // "subscrption" -> OpenCategory("Subscriptions")
        val r3 = AskRecallIntentRouter.route("subscrption", emptyList(), clock)
        assertTrue(r3 is AskRecallIntent.OpenCategory)
        assertEquals("Subscriptions", (r3 as AskRecallIntent.OpenCategory).category)

        // "pakcing list" -> Search with corrected "packing"
        val r4 = AskRecallIntentRouter.route("search pakcing list", emptyList(), clock)
        assertTrue(r4 is AskRecallIntent.Search)
        assertTrue((r4 as AskRecallIntent.Search).terms.contains("packing"))
    }

    @Test
    fun typoTolerance_neverTriggersDestructiveOrBulkActionFuzzily() {
        // "move all reseipts to bin" should NOT execute BulkAction on fuzzy match!
        val intent = AskRecallIntentRouter.route("move all reseipts to bin", emptyList(), clock)
        assertFalse(intent is AskRecallIntent.BulkAction)
        assertTrue(intent is AskRecallIntent.Unknown)
        assertTrue((intent as AskRecallIntent.Unknown).prompt.contains("Did you mean"))
    }

    // 4.2 Conversational follow-ups
    @Test
    fun conversationalFollowUps_parseCorrectly() {
        // "the second one"
        val f1 = AskRecallIntentRouter.route("the second one", emptyList(), clock)
        assertTrue(f1 is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.OpenSearchResult, (f1 as AskRecallIntent.FollowUp).kind)
        assertEquals("1", f1.text)

        // "open that"
        val f2 = AskRecallIntentRouter.route("open that", emptyList(), clock)
        assertTrue(f2 is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.OpenSearchResult, (f2 as AskRecallIntent.FollowUp).kind)
        assertEquals("0", f2.text)

        // "also add milk"
        val f3 = AskRecallIntentRouter.route("also add milk", emptyList(), clock)
        assertTrue(f3 is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.AppendToLastNote, (f3 as AskRecallIntent.FollowUp).kind)
        assertEquals("milk", f3.text)

        // "make it 5pm instead"
        val f4 = AskRecallIntentRouter.route("make it 5pm instead", emptyList(), clock)
        assertTrue(f4 is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.RescheduleLastReminder, (f4 as AskRecallIntent.FollowUp).kind)
        assertEquals("5pm", f4.text)

        // "snooze that"
        val f5 = AskRecallIntentRouter.route("snooze that by 30 mins", emptyList(), clock)
        assertTrue(f5 is AskRecallIntent.ReminderAction)
        assertEquals(ReminderActionKind.Snooze, (f5 as AskRecallIntent.ReminderAction).request.kind)
        assertNull(f5.request.query)
        assertEquals(30L, f5.request.deltaMinutes)
    }

    // 4.3 Disambiguation
    @Test
    fun disambiguation_returnsAmbiguousWithCandidates() {
        val docs = listOf(
            AskRecallResult(
                key = "memory-1",
                title = "flight to delhi",
                detail = "flight ticket",
                category = "Notes",
                route = "notes/1",
                lockKeys = emptySet(),
                updatedAt = 1000L,
                searchable = "flight to delhi ticket"
            ),
            AskRecallResult(
                key = "memory-2",
                title = "flight to mumbai",
                detail = "flight hotel",
                category = "Notes",
                route = "notes/2",
                lockKeys = emptySet(),
                updatedAt = 2000L,
                searchable = "flight to mumbai hotel"
            ),
        )
        val action = AskRecallIntent.ItemAction(ItemActionKind.Delete, query = "flight")
        val resolution = AskRecallContext.resolveItemTarget(action, null, emptyList(), docs)
        assertTrue(resolution is ContextualItemResolution.Ambiguous)
        val ambiguous = resolution as ContextualItemResolution.Ambiguous
        assertEquals(2, ambiguous.candidates.size)
    }

    // 4.4 Contextual chips
    @Test
    fun contextualChips_adaptsToAvailableData() {
        val spendIntent = AskRecallIntent.Insight(InsightQuery(InsightKind.Spend, InsightRange.Month))

        // Without last month spend
        val chipsNoLastMonth = EchoReplies.contextualChipsFor(spendIntent, hasLastMonthData = false)
        assertTrue(chipsNoLastMonth.any { it.label == "Show receipts" })
        assertFalse(chipsNoLastMonth.any { it.label == "Compare to last month" })

        // With last month spend
        val chipsWithLastMonth = EchoReplies.contextualChipsFor(spendIntent, hasLastMonthData = true)
        assertTrue(chipsWithLastMonth.any { it.label == "Compare to last month" })

        // Reminders
        val remIntent = AskRecallIntent.ListActiveReminders
        val remNoActive = EchoReplies.contextualChipsFor(remIntent, hasActiveReminders = false)
        assertFalse(remNoActive.any { it.label.startsWith("Snooze") })

        val remWithActive = EchoReplies.contextualChipsFor(remIntent, hasActiveReminders = true)
        assertTrue(remWithActive.any { it.label.startsWith("Snooze") })
    }

    // 4.5 Hindi & Hinglish table verification
    @Test
    fun hindiAndHinglish_tableCoverage() {
        // 1. "is mahine kitna kharcha hua?", "is mahine ka kharcha"
        val s1 = AskRecallInsights.parse("is mahine kitna kharcha hua")
        assertNotNull(s1)
        assertEquals(InsightKind.Spend, s1!!.kind)
        assertEquals(InsightRange.Month, s1.range)

        val s2 = AskRecallInsights.parse("is mahine ka kharcha")
        assertNotNull(s2)
        assertEquals(InsightKind.Spend, s2!!.kind)
        assertEquals(InsightRange.Month, s2.range)

        // 2. "kya expire hone wala hai?"
        val e1 = AskRecallInsights.parse("kya expire hone wala hai")
        assertNotNull(e1)
        assertEquals(InsightKind.Expiring, e1!!.kind)

        // 3. "kal maine kya save kiya?", "kal kya add kiya?"
        val t1 = AskRecallInsights.parse("kal maine kya save kiya")
        assertNotNull(t1)
        assertEquals(InsightKind.Timeline, t1!!.kind)
        assertEquals("yesterday", t1.subject)

        val t2 = AskRecallInsights.parse("kal kya add kiya")
        assertNotNull(t2)
        assertEquals(InsightKind.Timeline, t2!!.kind)
        assertEquals("yesterday", t2.subject)

        // 4. "what did I miss?" / briefing -> "aaj ka update", "kya miss hua?"
        val b1 = AskRecallInsights.parse("aaj ka update")
        assertNotNull(b1)
        assertEquals(InsightKind.Briefing, b1!!.kind)

        val b2 = AskRecallInsights.parse("kya miss hua")
        assertNotNull(b2)
        assertEquals(InsightKind.Briefing, b2!!.kind)

        // 5. "add a 2-year warranty for my TV" -> "TV ki 2 saal ki warranty add karo"
        val w1 = EchoInAppActions.parseCreateWarranty("TV ki 2 saal ki warranty add karo")
        assertNotNull(w1)
        assertEquals("Tv", w1!!.prefill.name)
        assertEquals(24, w1.prefill.months)

        // 6. "snooze all today's reminders" -> "aaj ke saare reminders snooze karo"
        val bk1 = EchoInAppActions.parseBulkAction("aaj ke saare reminders snooze karo")
        assertNotNull(bk1)
        assertTrue(bk1!!.kind is BulkActionKind.SnoozeTodayReminders)

        // 7. "untick all items on my packing list" -> "packing list ke saare items untick karo"
        val bk2 = EchoInAppActions.parseBulkAction("packing list ke saare items untick karo")
        assertNotNull(bk2)
        assertTrue(bk2!!.kind is BulkActionKind.UntickChecklist)
        assertEquals("packing", (bk2.kind as BulkActionKind.UntickChecklist).targetName)

        // 8. "which warranty goes with this receipt?" -> "is receipt ki warranty kaunsi hai?"
        val l1 = EchoInAppActions.parseLinkQuery("is receipt ki warranty kaunsi hai")
        assertNotNull(l1)
        assertEquals(com.recall.app.data.local.LinkedRecordType.KNOWLEDGE, l1!!.targetType)

        // 9. "share my WiFi note" -> "WiFi note share karo"
        val sh1 = EchoInAppActions.parseShareItem("WiFi note share karo")
        assertNotNull(sh1)
        assertEquals("wifi note", sh1!!.query)

        // 10. "did I spend more this month than last?" -> "kya pichle mahine se zyada kharcha hua?"
        val c1 = AskRecallInsights.parse("kya pichle mahine se zyada kharcha hua")
        assertNotNull(c1)
        assertEquals(InsightKind.CompareSpend, c1!!.kind)
    }
}
