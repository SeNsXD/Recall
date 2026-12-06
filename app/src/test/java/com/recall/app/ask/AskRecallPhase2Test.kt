package com.recall.app.ask

import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import com.recall.app.data.local.ReminderEntity
import com.recall.app.data.local.ReplayEventEntity
import com.recall.app.data.local.ReplayEventType
import com.recall.app.data.SpecialDay
import com.recall.app.data.Festival
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import org.junit.Assert.*
import org.junit.Test

class AskRecallPhase2Test {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 10, 13) // Tuesday
    private val now = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

    private fun day(offset: Long) = today.plusDays(offset).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun item(
        id: Long,
        type: KnowledgeType,
        title: String,
        amount: Double? = null,
        renewsAt: Long? = null,
        expiresAt: Long? = null,
        note: String? = null,
        createdAt: Long = now
    ) = KnowledgeEntity(
        id = id,
        type = type.name,
        title = title,
        note = note,
        amount = amount,
        renewsAt = renewsAt,
        expiresAt = expiresAt,
        createdAt = createdAt,
        updatedAt = createdAt
    )

    private fun replayEvent(
        id: Long,
        type: ReplayEventType,
        entityId: Long,
        title: String,
        timestamp: Long,
        details: String? = null
    ) = ReplayEventEntity(
        id = id,
        eventType = type.name,
        entityType = type.entityType.name,
        entityId = entityId,
        title = title,
        details = details,
        timestamp = timestamp
    )

    // ----------------- 2.1 Provenance -----------------

    @Test
    fun insightAnswers_includeProvenanceLineMatchingData() {
        val knowledge = listOf(
            item(1, KnowledgeType.RECEIPT, "Groceries", amount = 850.0, createdAt = now),
            item(2, KnowledgeType.RECEIPT, "Pharmacy", amount = 350.0, createdAt = now),
            item(3, KnowledgeType.WARRANTY, "Microwave", expiresAt = day(3)),
            item(4, KnowledgeType.SUBSCRIPTION, "Netflix", renewsAt = day(4), amount = 499.0)
        )

        // Spend provenance
        val spendQuery = AskRecallInsights.parse("how much did I spend this month")
        assertNotNull(spendQuery)
        val spendAnswer = AskRecallInsights.answer(spendQuery!!, knowledge, emptyList(), now, zone)
        assertEquals("from 2 receipts", spendAnswer.provenanceText)
        assertEquals(2, spendAnswer.items.size)
        assertTrue(spendAnswer.text.contains("1,200"))

        // Expiring provenance
        val expQuery = AskRecallInsights.parse("what's expiring this week")
        assertNotNull(expQuery)
        val expAnswer = AskRecallInsights.answer(expQuery!!, knowledge, emptyList(), now, zone)
        assertEquals("from 1 warranty", expAnswer.provenanceText)
        assertEquals(1, expAnswer.items.size)

        // Renewing provenance
        val renQuery = AskRecallInsights.parse("what's renewing this week")
        assertNotNull(renQuery)
        val renAnswer = AskRecallInsights.answer(renQuery!!, knowledge, emptyList(), now, zone)
        assertEquals("from 1 subscription", renAnswer.provenanceText)
        assertEquals(1, renAnswer.items.size)

        // Subscriptions cost provenance
        val subCostQuery = AskRecallInsights.parse("how much do I pay for subscriptions per month")
        assertNotNull(subCostQuery)
        val subCostAnswer = AskRecallInsights.answer(subCostQuery!!, knowledge, emptyList(), now, zone)
        assertEquals("from 1 subscription", subCostAnswer.provenanceText)
    }

    @Test
    fun lockedItems_areStrictlyExcludedFromTotalsAndProvenance() {
        val knowledge = listOf(
            item(1, KnowledgeType.RECEIPT, "Public Coffee", amount = 200.0, createdAt = now),
            item(2, KnowledgeType.RECEIPT, "Secret Dinner", amount = 1500.0, createdAt = now)
        )
        val locked = setOf("knowledge-2")
        val answer = AskRecallInsights.answer(
            InsightQuery(InsightKind.Spend, InsightRange.Month),
            knowledge,
            emptyList(),
            now,
            zone,
            lockedKeys = locked
        )
        assertEquals("from 1 receipt", answer.provenanceText)
        assertEquals(1, answer.items.size)
        assertTrue(answer.text.contains("200"))
        assertFalse(answer.text.contains("1,500"))
        assertFalse(answer.text.contains("1,700"))
    }

    // ----------------- 2.2 Compare and Trend Questions -----------------

    @Test
    fun compareSpend_parsesNaturalPhrasings() {
        assertEquals(InsightKind.CompareSpend, AskRecallInsights.parse("did I spend more this month than last")?.kind)
        assertEquals(InsightKind.CompareSpend, AskRecallInsights.parse("did I spend more this month than last month?")?.kind)
        assertEquals(InsightKind.CompareSpend, AskRecallInsights.parse("how does this month compare to last month?")?.kind)
        assertEquals(InsightKind.CompareSpend, AskRecallInsights.parse("compare spending this month to last month")?.kind)
        assertEquals(InsightKind.CompareSpend, AskRecallInsights.parse("spending comparison")?.kind)
        assertEquals(InsightKind.CompareSubscriptions, AskRecallInsights.parse("compare subscriptions this month to last month")?.kind)
        assertEquals(InsightKind.CompareSubscriptions, AskRecallInsights.parse("are my subscriptions more this month than last?")?.kind)
    }

    @Test
    fun compareSpend_calculatesDiffAndPercentageWithProvenance() {
        val lastMonthDay = today.minusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val knowledge = listOf(
            item(1, KnowledgeType.RECEIPT, "Store A", amount = 1000.0, createdAt = lastMonthDay),
            item(2, KnowledgeType.RECEIPT, "Store B", amount = 1500.0, createdAt = now)
        )

        val answer = AskRecallInsights.answer(
            InsightQuery(InsightKind.CompareSpend),
            knowledge,
            emptyList(),
            now,
            zone
        )

        // 1500 vs 1000 = +500 (+50%)
        assertTrue(answer.text.contains("spent ₹1,500 this month compared to ₹1,000 last month"))
        assertTrue(answer.text.contains("+₹500"))
        assertTrue(answer.text.contains("+50%"))
        assertTrue(answer.text.contains("more this month"))
        assertEquals("from 1 receipts this month and 1 receipts last month", answer.provenanceText)
    }

    @Test
    fun compareSpend_whenLastMonthHasNoData_reportsPlainly() {
        val knowledge = listOf(
            item(1, KnowledgeType.RECEIPT, "Store A", amount = 800.0, createdAt = now)
        )

        val answer = AskRecallInsights.answer(
            InsightQuery(InsightKind.CompareSpend),
            knowledge,
            emptyList(),
            now,
            zone
        )

        assertTrue(answer.text.contains("Last month has no saved receipt data to compare"))
        assertTrue(answer.text.contains("₹800"))
    }

    // ----------------- 2.3 Timeline Questions -----------------

    @Test
    fun timelineQuestions_parseEnglishAndHinglish() {
        assertEquals("yesterday", AskRecallInsights.parse("what did I save yesterday?")?.subject)
        assertEquals("yesterday", AskRecallInsights.parse("what did I add yesterday")?.subject)
        assertEquals("week", AskRecallInsights.parse("what did I do this week")?.subject)
        assertEquals("tuesday", AskRecallInsights.parse("what did I save last Tuesday")?.subject)

        // Hinglish
        assertEquals("yesterday", AskRecallInsights.parse("kal maine kya save kiya")?.subject)
        assertEquals("yesterday", AskRecallInsights.parse("kal kya save kiya tha")?.subject)
        assertEquals("yesterday", AskRecallInsights.parse("kal kya add kiya")?.subject)
        assertEquals("today", AskRecallInsights.parse("aaj kya save kiya")?.subject)
        assertEquals("week", AskRecallInsights.parse("is hafte kya save kiya")?.subject)
        assertEquals("last_week", AskRecallInsights.parse("pichle hafte kya save kiya")?.subject)
        assertEquals("monday", AskRecallInsights.parse("pichle somwar kya save kiya")?.subject)
    }

    @Test
    fun timeline_groupsByEntityAndSkipsLockedItems() {
        val yesterdayMillis = today.minusDays(1).atTime(14, 30).atZone(zone).toInstant().toEpochMilli()
        val events = listOf(
            replayEvent(1, ReplayEventType.MEMORY_CREATED, 101, "Secret Diary", yesterdayMillis),
            replayEvent(2, ReplayEventType.MEMORY_CREATED, 102, "Shopping List", yesterdayMillis),
            replayEvent(3, ReplayEventType.KNOWLEDGE_CREATED, 201, "Coffee Receipt", yesterdayMillis, "Receipt: 150"),
            replayEvent(4, ReplayEventType.REMINDER_CREATED, 301, "Doctor Appointment", yesterdayMillis)
        )

        val locked = setOf("memory-101") // Secret Diary locked
        val answer = AskRecallInsights.answer(
            InsightQuery(InsightKind.Timeline, subject = "yesterday"),
            emptyList(),
            emptyList(),
            now,
            zone,
            lockedKeys = locked,
            replayEvents = events
        )

        assertTrue(answer.text.contains("Shopping List"))
        assertFalse(answer.text.contains("Secret Diary"))
        assertTrue(answer.text.contains("Notes (1)"))
        assertTrue(answer.text.contains("Receipts (1)"))
        assertTrue(answer.text.contains("Reminders (1)"))
        assertEquals("from 3 saved items", answer.provenanceText)
        assertEquals(3, answer.items.size)
    }

    // ----------------- 2.4 "What Did I Miss?" Briefing -----------------

    @Test
    fun briefing_parsesNaturalPhrasings() {
        assertEquals(InsightKind.Briefing, AskRecallInsights.parse("what did I miss?")?.kind)
        assertEquals(InsightKind.Briefing, AskRecallInsights.parse("morning briefing")?.kind)
        assertEquals(InsightKind.Briefing, AskRecallInsights.parse("daily briefing")?.kind)
        assertEquals(InsightKind.Briefing, AskRecallInsights.parse("catch me up")?.kind)
        assertEquals(InsightKind.Briefing, AskRecallInsights.parse("brief me")?.kind)
        assertEquals(InsightKind.Briefing, AskRecallInsights.parse("aaj ka update")?.kind)
        assertEquals(InsightKind.Briefing, AskRecallInsights.parse("kya miss kiya")?.kind)
    }

    @Test
    fun briefing_consolidatesOverdueTodayRenewalsAndFestivals() {
        val knowledge = listOf(
            item(1, KnowledgeType.SUBSCRIPTION, "Spotify", amount = 119.0, renewsAt = day(2)),
            item(2, KnowledgeType.WARRANTY, "Headphones", expiresAt = day(4))
        )
        val reminders = listOf(
            ReminderEntity(id = 1, title = "Overdue bill", scheduledAt = now - 3600000, enabled = true, createdAt = now, updatedAt = now),
            ReminderEntity(id = 2, title = "Evening call", scheduledAt = now + 7200000, enabled = true, createdAt = now, updatedAt = now)
        )
        val festivals = listOf(
            SpecialDay("Diwali", date = today.plusDays(1), daysAway = 1, festival = Festival.Diwali)
        )

        // Full structured briefing when enabled
        val fullAnswer = AskRecallInsights.answer(
            InsightQuery(InsightKind.Briefing),
            knowledge,
            reminders,
            now,
            zone,
            specialDays = festivals,
            briefingEnabled = true
        )

        assertTrue(fullAnswer.text.contains("Good morning! Here is your daily briefing"))
        assertTrue(fullAnswer.text.contains("Diwali"))
        assertTrue(fullAnswer.text.contains("Overdue bill"))
        assertTrue(fullAnswer.text.contains("Evening call"))
        assertTrue(fullAnswer.text.contains("Spotify"))
        assertTrue(fullAnswer.text.contains("Headphones"))
        assertTrue(fullAnswer.items.isNotEmpty())

        // 1-line summary when briefingEnabled = false
        val summaryAnswer = AskRecallInsights.answer(
            InsightQuery(InsightKind.Briefing),
            knowledge,
            reminders,
            now,
            zone,
            specialDays = festivals,
            briefingEnabled = false
        )

        assertTrue(summaryAnswer.text.startsWith("Daily summary:"))
        assertTrue(summaryAnswer.text.contains("1 overdue reminder"))
        assertTrue(summaryAnswer.text.contains("1 reminder due today"))
        assertTrue(summaryAnswer.text.contains("1 subscription renewing this week"))
        assertTrue(summaryAnswer.text.contains("1 warranty expiring"))
    }
}
