package com.recall.app.ask

import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The structured payload behind the Echo spending card, and the status tags on list rows. */
class EchoSpendComparisonTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 10, 13)
    private val now = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
    private fun day(offset: Long) = today.plusDays(offset).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun item(id: Long, type: KnowledgeType, title: String, amount: Double? = null, expiresAt: Long? = null, createdAt: Long = now) =
        KnowledgeEntity(id, type.name, title, amount = amount, expiresAt = expiresAt, createdAt = createdAt, updatedAt = createdAt)

    private fun compare(knowledge: List<KnowledgeEntity>, locked: Set<String> = emptySet()) =
        AskRecallInsights.answer(InsightQuery(InsightKind.CompareSpend), knowledge, emptyList(), now, zone, locked)

    private val twoMonths = listOf(
        item(1, KnowledgeType.RECEIPT, "Groceries", amount = 10000.0),
        item(2, KnowledgeType.RECEIPT, "Dinner", amount = 8420.0),
        item(3, KnowledgeType.RECEIPT, "Phone bill", amount = 15960.0, createdAt = day(-20)),
    )

    @Test fun buildsTheComparisonPayload() {
        val c = compare(twoMonths).comparison
        assertNotNull(c)
        c!!
        assertEquals(18420.0, c.thisTotal, 0.001)
        assertEquals(15960.0, c.lastTotal!!, 0.001)
        assertEquals(3, c.receiptCount)
        assertEquals(2460.0, c.difference!!, 0.001)
        assertEquals(15L, c.percent)
        assertEquals("15% more", c.differenceText)
        assertTrue(c.headline.contains("more"))
        assertEquals("October 18,420 rupees, September 15,960 rupees", c.chartDescription)
        assertEquals(3, c.receipts.size)
    }

    @Test fun payloadNeverCarriesLockedReceipts() {
        val answer = compare(twoMonths, setOf("category-Receipts"))
        val c = answer.comparison
        assertTrue(c == null || c.receipts.isEmpty())
        assertFalse(answer.text.contains("18,420"))
    }

    @Test fun noLastMonthTotalMeansNoDifference() {
        val c = compare(listOf(item(1, KnowledgeType.RECEIPT, "Groceries", amount = 500.0))).comparison
        assertNotNull(c)
        assertNull(c!!.difference)
        assertNull(c.percent)
        assertNull(c.differenceText)
        assertFalse(c.chartDescription.contains("September"))
    }

    @Test fun listRowsCarryADaysLeftTag() {
        val knowledge = listOf(item(1, KnowledgeType.WARRANTY, "Laptop", expiresAt = day(2)))
        val row = AskRecallInsights.answer(InsightQuery(InsightKind.Expiring, InsightRange.Week), knowledge, emptyList(), now, zone).items.first()
        assertEquals("2 days left", row.tag)
        assertTrue(row.tagUrgent)
        assertNotNull(row.dateLabel)
    }
}
