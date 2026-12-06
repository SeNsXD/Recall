package com.recall.app.data

import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class HomeExpiryAlert(val item: KnowledgeEntity, val dueAt: Long, val isWarranty: Boolean, val dateLabel: String, val millisLeft: Long = 0L,
    /** The date was picked without a time, so it runs to the end of that day. */
    val dateOnly: Boolean = false,
    /** A subscription that renews, as opposed to one that simply ends. */
    val renews: Boolean = !isWarranty)

/** A subscription or warranty only shows on Home within a 24-hour window. */
const val HOME_EXPIRY_WINDOW_MILLIS = 24L * 60L * 60L * 1000L

/**
 * Subscriptions and warranties that renew or expire within the next 24 hours, soonest first. Everything else stays off Home.
 * A subscription counts by its renewal date, or its end date when it does not renew. A date picked without a time is due
 * at the end of that local calendar day, so its card stays visible through the selected date.
 */
fun homeExpiryAlerts(items: List<KnowledgeEntity>, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<HomeExpiryAlert> {
    return upcomingExpiryAlerts(items, now, HOME_EXPIRY_WINDOW_MILLIS, zone)
}

/** Wider upcoming window used by At a glance; Home itself keeps the original 24-hour window. */
fun upcomingExpiryAlerts(
    items: List<KnowledgeEntity>,
    now: Long,
    horizonMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<HomeExpiryAlert> {
    val formatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    return items.mapNotNull { item ->
        val isWarranty = item.type == KnowledgeType.WARRANTY.name
        val due = when (item.type) {
            KnowledgeType.WARRANTY.name -> item.expiresAt
            KnowledgeType.SUBSCRIPTION.name -> {
                if (item.renewsAt != null) {
                    com.recall.app.reminders.SubscriptionAlerts.rollRenewalForwardIfNeeded(item, now, zone) ?: item.renewsAt
                } else {
                    item.expiresAt
                }
            }
            else -> null
        } ?: return@mapNotNull null
        val selectedDate = Instant.ofEpochMilli(due).atZone(zone)
        val dateOnly = selectedDate.toLocalTime() == LocalTime.MIDNIGHT
        val deadline = if (dateOnly) {
            selectedDate.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        } else due
        if (deadline <= now || due - now > horizonMillis) return@mapNotNull null
        HomeExpiryAlert(item, due, isWarranty, selectedDate.toLocalDate().format(formatter), deadline - now, dateOnly, renews = !isWarranty && item.renewsAt != null)
    }.distinctBy { it.item.type to it.item.id }
        .sortedWith(compareBy<HomeExpiryAlert> { it.dueAt }.thenBy { it.item.title.lowercase(Locale.ROOT) }.thenBy { it.item.id })
}
