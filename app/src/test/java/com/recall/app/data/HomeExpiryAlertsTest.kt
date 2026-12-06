package com.recall.app.data

import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HomeExpiryAlertsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val hour = 60L * 60L * 1000L

    @Test fun includesOnlyTheNext24HoursAndDeduplicates() {
        val now = LocalDate.of(2026, 12, 31).atTime(23, 30).atZone(zone).toInstant().toEpochMilli()
        val warranty = KnowledgeEntity(1, KnowledgeType.WARRANTY.name, "Laptop", expiresAt = now + hour / 2, createdAt = now, updatedAt = now)
        val subscription = KnowledgeEntity(2, KnowledgeType.SUBSCRIPTION.name, "Music", amount = 499.0, renewsAt = now + 18 * hour, createdAt = now, updatedAt = now)
        val atEdge = KnowledgeEntity(3, KnowledgeType.WARRANTY.name, "Edge", expiresAt = now + 24 * hour, createdAt = now, updatedAt = now)
        val later = KnowledgeEntity(4, KnowledgeType.WARRANTY.name, "Later", expiresAt = now + 24 * hour + 1, createdAt = now, updatedAt = now)
        val dayAfter = KnowledgeEntity(5, KnowledgeType.SUBSCRIPTION.name, "Day after", renewsAt = now + 40 * hour, createdAt = now, updatedAt = now)
        val overdue = KnowledgeEntity(6, KnowledgeType.SUBSCRIPTION.name, "Overdue", renewsAt = now - 1, createdAt = now, updatedAt = now)
        val missingDate = KnowledgeEntity(7, KnowledgeType.WARRANTY.name, "No date", createdAt = now, updatedAt = now)

        val alerts = homeExpiryAlerts(listOf(later, dayAfter, subscription, overdue, missingDate, atEdge, warranty, warranty), now, zone)
        assertEquals(listOf(1L, 2L, 3L), alerts.map { it.item.id })
        // 00:00 is a date with no time, so it stays on Home until the end of that day.
        assertEquals(hour / 2 + 24 * hour, alerts.first().millisLeft)
    }

    @Test fun ignoresOtherKindsOfItems() {
        val now = 1_000_000L
        val note = KnowledgeEntity(1, KnowledgeType.RECEIPT.name, "Receipt", expiresAt = now + hour, createdAt = now, updatedAt = now)
        assertEquals(0, homeExpiryAlerts(listOf(note), now, zone).size)
    }

    @Test fun subscriptionThatOnlyEndsIsIncluded() {
        val now = LocalDate.of(2026, 10, 13).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val ends = KnowledgeEntity(1, KnowledgeType.SUBSCRIPTION.name, "Trial", expiresAt = now + 5 * hour, createdAt = now, updatedAt = now)
        val alert = homeExpiryAlerts(listOf(ends), now, zone).single()
        assertEquals(false, alert.renews)
    }

    @Test fun dateWithoutTimeStaysThroughItsLastDay() {
        val due = LocalDate.of(2026, 10, 13).atStartOfDay(zone).toInstant().toEpochMilli()
        val warranty = KnowledgeEntity(1, KnowledgeType.WARRANTY.name, "Phone", expiresAt = due, createdAt = due, updatedAt = due)
        val morning = due + 9 * hour
        val night = due + 23 * hour
        val nextDay = due + 24 * hour
        assertEquals(1, homeExpiryAlerts(listOf(warranty), morning, zone).size)
        assertEquals(1, homeExpiryAlerts(listOf(warranty), night, zone).size)
        assertEquals(0, homeExpiryAlerts(listOf(warranty), nextDay, zone).size)
        assertEquals(1, homeExpiryAlerts(listOf(warranty), due - 24 * hour, zone).size)
        assertEquals(0, homeExpiryAlerts(listOf(warranty), due - 24 * hour - 1, zone).size)
    }
}
