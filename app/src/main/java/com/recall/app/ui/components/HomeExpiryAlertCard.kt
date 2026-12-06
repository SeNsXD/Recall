package com.recall.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.recall.app.data.HomeExpiryAlert

// Text for a subscription / warranty alert. The alert itself is drawn as a card in the Home stack
// (see ExpiryHeroCard in HomeReminderCard.kt), the same deck the reminders use.

/** "Subscription expires", "Subscription renews" or "Warranty expires". */
internal fun homeExpiryLabel(alert: HomeExpiryAlert): String =
    if (alert.isWarranty) "Warranty expires" else if (alert.renews) "Subscription renews" else "Subscription expires"

/** "Expires 14 Oct 2026 · ₹89" (the price is only shown for subscriptions that have one). */
internal fun homeExpiryDetail(alert: HomeExpiryAlert): String {
    val amount = alert.item.amount?.let { value ->
        val currency = alert.item.note?.firstOrNull { it in "₹$€£" }?.toString().orEmpty()
        currency + subscriptionPriceText(value)
    }
    return (if (alert.renews) "Renews " else "Expires ") + alert.dateLabel + (if (amount != null && !alert.isWarranty) " · $amount" else "")
}

/** "Today" / "Tomorrow" for a date with no time, otherwise "5h left" or "40 min left". */
internal fun homeExpiryLeftText(alert: HomeExpiryAlert): String {
    if (alert.dateOnly) return if (alert.millisLeft > 24L * 60L * 60L * 1000L) "Tomorrow" else "Today"
    val minutes = (alert.millisLeft / 60_000L).coerceAtLeast(1L)
    return if (minutes >= 60L) "${minutes / 60L}h left" else "$minutes min left"
}

/**
 * Colours of the Home card for an alert: the same ones its card has on its own page, so a YouTube subscription is red,
 * Spotify green, a service Recall doesn't know purple, and a warranty keeps the colour it has on the Warranties page.
 */
fun homeExpiryPalette(alert: HomeExpiryAlert): HomeCardPalette {
    if (alert.isWarranty) {
        val base = WarrantyPalette.forId(alert.item.id)
        return expiryPalette(top = base, bottom = lerp(base, Color.Black, .35f), accent = base, glow = lerp(base, Color.White, .25f))
    }
    val brand = brandFor(alert.item.title)
    val accent = brand?.accent ?: CardTop
    return expiryPalette(top = brand?.top ?: CardTop, bottom = brand?.bottom ?: CardBottom, accent = accent, glow = accent)
}

private fun expiryPalette(top: Color, bottom: Color, accent: Color, glow: Color) = HomeCardPalette(
    col = lerp(accent, Color.White, .6f),      // dot, pill and the date line: a light shade of the card colour so it reads on the dark gradient
    glow = glow,
    g1 = top,
    g2 = bottom,
    border = lerp(top, Color.White, .3f),
    tint = top,
)
