package com.recall.app.ask

import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import com.recall.app.data.local.ReminderEntity
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskRecallInsightsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 10, 13)
    private val now = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
    private fun day(offset: Long) = today.plusDays(offset).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun item(id: Long, type: KnowledgeType, title: String, amount: Double? = null, renewsAt: Long? = null,
                     expiresAt: Long? = null, note: String? = null, createdAt: Long = now) =
        KnowledgeEntity(id, type.name, title, note = note, amount = amount, renewsAt = renewsAt, expiresAt = expiresAt, createdAt = createdAt, updatedAt = createdAt)

    @Test fun recognisesQuestionsAboutOwnData() {
        assertEquals(InsightQuery(InsightKind.WhenDue, subject = "netflix"), AskRecallInsights.parse("when does my netflix subscription renew?"))
        assertEquals(InsightKind.Expiring, AskRecallInsights.parse("what's expiring this week")?.kind)
        assertEquals(InsightRange.Week, AskRecallInsights.parse("what's expiring this week")?.range)
        assertEquals(InsightQuery(InsightKind.Spend, InsightRange.Month), AskRecallInsights.parse("how much did I spend this month"))
        assertEquals(InsightQuery(InsightKind.Count, subject = "Receipts"), AskRecallInsights.parse("how many receipts do i have"))
        assertEquals(InsightKind.SubscriptionCost, AskRecallInsights.parse("how much do i pay for subscriptions per month")?.kind)
    }

    @Test fun leavesOtherQuestionsToSearch() {
        assertNull(AskRecallInsights.parse("how much did I spend on dinner"))
        assertNull(AskRecallInsights.parse("what is the expiry date of my passport"))
        assertNull(AskRecallInsights.parse("where did I put my charger"))
    }

    @Test fun listsWhatExpiresSoonAndSkipsFarAwayItems() {
        val knowledge = listOf(
            item(1, KnowledgeType.WARRANTY, "Laptop", expiresAt = day(2)),
            item(2, KnowledgeType.WARRANTY, "Phone", expiresAt = day(90)),
            item(3, KnowledgeType.SUBSCRIPTION, "Netflix", renewsAt = day(3), amount = 499.0),
        )
        val answer = AskRecallInsights.answer(InsightQuery(InsightKind.Expiring, InsightRange.Week), knowledge, emptyList(), now, zone)
        assertTrue(answer.text.contains("Laptop"))
        assertFalse(answer.text.contains("Phone"))
        assertFalse(answer.text.contains("Netflix")) // a renewal is not an expiry
        assertEquals("Warranties", answer.openCategory)
    }

    @Test fun answersWhenASubscriptionRenews() {
        val knowledge = listOf(item(1, KnowledgeType.SUBSCRIPTION, "Netflix", renewsAt = day(1), amount = 499.0))
        val answer = AskRecallInsights.answer(InsightQuery(InsightKind.WhenDue, subject = "netflix"), knowledge, emptyList(), now, zone)
        assertEquals("Netflix renews tomorrow for ₹499.", answer.text)
    }

    @Test fun addsUpReceiptsAndShowsShareAfterSplitting() {
        val knowledge = listOf(
            item(1, KnowledgeType.RECEIPT, "Dinner", amount = 900.0, note = "Split between 3 people · ₹300 each"),
            item(2, KnowledgeType.RECEIPT, "Groceries", amount = 600.0),
            item(3, KnowledgeType.RECEIPT, "Old bill", amount = 5000.0, createdAt = day(-60)),
        )
        val answer = AskRecallInsights.answer(InsightQuery(InsightKind.Spend, InsightRange.Month), knowledge, emptyList(), now, zone)
        assertTrue(answer.text.contains("₹1,500"))
        assertTrue(answer.text.contains("₹900")) // 300 + 600
    }

    @Test fun lockedCardsAreNeverAddedUp() {
        val knowledge = listOf(item(1, KnowledgeType.RECEIPT, "Dinner", amount = 900.0))
        val answer = AskRecallInsights.answer(InsightQuery(InsightKind.Spend, InsightRange.Month), knowledge, emptyList(), now, zone, setOf("category-Receipts"))
        assertTrue(answer.text.contains("locked"))
        assertFalse(answer.text.contains("900"))
    }

    @Test fun turnsSubscriptionsIntoAMonthlyFigure() {
        val knowledge = listOf(
            item(1, KnowledgeType.SUBSCRIPTION, "Netflix", amount = 500.0, renewsAt = day(5), note = "Billed monthly in ₹"),
            item(2, KnowledgeType.SUBSCRIPTION, "iCloud", amount = 1200.0, renewsAt = day(40), note = "Billed yearly in ₹"),
        )
        val answer = AskRecallInsights.answer(InsightQuery(InsightKind.SubscriptionCost), knowledge, emptyList(), now, zone)
        assertTrue(answer.text.contains("₹600 a month"))
    }

    @Test fun listsUpcomingReminders() {
        val reminders = listOf(ReminderEntity(1, "Call mom", null, now + 3_600_000L, true, now, now))
        val answer = AskRecallInsights.answer(InsightQuery(InsightKind.Reminders), emptyList(), reminders, now, zone)
        assertTrue(answer.text.contains("Call mom"))
        assertNotNull(answer.openCategory)
    }

    @Test fun recognisesComingUpAndStorageQuestions() {
        assertEquals(InsightQuery(InsightKind.ComingUp), AskRecallInsights.parse("What's coming up"))
        assertEquals(InsightQuery(InsightKind.ComingUp), AskRecallInsights.parse("coming up this week?"))
        assertEquals(InsightQuery(InsightKind.Storage), AskRecallInsights.parse("How much storage am I using"))
        assertEquals(InsightQuery(InsightKind.Storage), AskRecallInsights.parse("storage"))
        // The "Recently added" chip asks this, and it already had an answer.
        assertEquals(InsightQuery(InsightKind.Timeline, subject = "week"), AskRecallInsights.parse("What did I add this week"))
    }

    @Test fun comingUpListsTheNextSevenDaysSoonestFirst() {
        val knowledge = listOf(
            item(1, KnowledgeType.SUBSCRIPTION, "Netflix", renewsAt = day(2)),
            item(2, KnowledgeType.WARRANTY, "Old fridge", expiresAt = day(30)),
        )
        val reminders = listOf(ReminderEntity(1, "Call mom", null, now + 3_600_000L, true, now, now))
        val answer = AskRecallInsights.answer(InsightQuery(InsightKind.ComingUp), knowledge, reminders, now, zone)
        assertEquals("Call mom", answer.items.first().title)
        assertTrue(answer.items.any { it.title == "Netflix" })
        assertFalse(answer.items.any { it.title == "Old fridge" })
    }
}
