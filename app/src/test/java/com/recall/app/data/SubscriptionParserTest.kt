package com.recall.app.data

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionParserTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = Clock.fixed(Instant.parse("2026-10-12T06:00:00Z"), zone)
    private fun day(epoch: Long?) = epoch?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }

    @Test fun readsSpotifyPlanScreenshot() {
        val c = SubscriptionParser.parse("Your plan\nPremium\nStudent\nYour next bill is for ₹69.00 on 22/10/2026.\nUPI", clock, ocr = true)
        assertEquals("Spotify", c.name)
        assertEquals(69.0, c.amount)
        assertEquals(LocalDate.of(2026, 10, 22), day(c.renewsAt))
        assertEquals("UPI", c.paymentMode)
    }

    @Test fun stillReadsAmountWhenOcrGarblesTheRupeeSign() {
        val c = SubscriptionParser.parse("Your plan\nPremium\nStudent\nYour next bill is for ?69.00 on 22/10/2026.\nUPI", clock, ocr = true)
        assertEquals("Spotify", c.name)
        assertEquals(69.0, c.amount)
        assertEquals(LocalDate.of(2026, 10, 22), day(c.renewsAt))
    }

    @Test fun namedServiceStillWins() {
        val c = SubscriptionParser.parse("Netflix\nYour next bill is for ₹199.00 on 05/11/2026", clock, ocr = true)
        assertEquals("Netflix", c.name)
        assertEquals(199.0, c.amount)
    }

    @Test fun unknownServiceGetsADraftNameInsteadOfBlank() {
        val c = SubscriptionParser.parse("Premium\nStudent\nYour next bill is for ₹99.00 on 05/11/2026", clock, ocr = true)
        assertNotNull(c.name)
        assertEquals("Premium Student", c.name)
    }

    @Test fun spotifyScreenshotIsASubscription() {
        assertTrue(SubscriptionParser.looksLikeSubscription("Your plan\nPremium\nStudent\nYour next bill is for T69.00 on 22/10/2026.\nUPI"))
    }

    @Test fun unrelatedImagesAreNotSubscriptions() {
        assertFalse(SubscriptionParser.looksLikeSubscription("Sunset at Marine Drive\nMumbai 2026"))
        assertFalse(SubscriptionParser.looksLikeSubscription("Grocery Mart\nMilk 2 x 30.00\nBread 45.00\nTotal 105.00"))
        assertFalse(SubscriptionParser.looksLikeSubscription("   "))
    }

    @Test fun imageScanKeepsOnlyThePlanAsANote() {
        val c = SubscriptionParser.parse("Your plan\nPremium\nStudent\nYour next bill is for T69.00 on 22/10/2026.\nUPI", clock, ocr = true)
        assertEquals("Plan: Student", c.details)
    }

    @Test fun readsYouTubePremiumReceipt() {
        val text = "YouTube Premium\nOct 26, 2026, 5:48 PM\n₹149.00\nCompleted"
        assertTrue(SubscriptionParser.looksLikeSubscription(text))
        val c = SubscriptionParser.parse(text, clock, ocr = true)
        assertEquals("YouTube Premium", c.name)
        assertEquals(149.0, c.amount)
        assertEquals("₹", c.currency)
        assertEquals(LocalDate.of(2026, 10, 26), day(c.renewsAt))
        assertFalse(c.isFreeTrial)
    }

    @Test fun readsStandalonePriceOnReceiptWithoutSymbol() {
        val text = "YouTube Premium\nOct 26, 2026\n149.00"
        val c = SubscriptionParser.parse(text, clock, ocr = true)
        assertEquals("YouTube Premium", c.name)
        assertEquals(149.0, c.amount)
        assertEquals(LocalDate.of(2026, 10, 26), day(c.renewsAt))
    }

    @Test fun readsFreeTrialSubscription() {
        val text = "YouTube Premium\nFree trial ends on Nov 26, 2026\n₹149.00"
        val c = SubscriptionParser.parse(text, clock, ocr = true)
        assertEquals("YouTube Premium", c.name)
        assertTrue(c.isFreeTrial)
        assertEquals(LocalDate.of(2026, 11, 26), day(c.expiresAt))
    }

    @Test fun subscriptionMetaComposesAndParsesFreeTrial() {
        val composed = com.recall.app.ui.components.SubscriptionMeta.compose(
            com.recall.app.ui.components.BillingPeriod.Monthly, "₹", "UPI", "Purchase date: 2026-10-26", isFreeTrial = true
        )
        val parsed = com.recall.app.ui.components.SubscriptionMeta.parse(composed)
        assertTrue(parsed.isFreeTrial)
        assertEquals(com.recall.app.ui.components.BillingPeriod.Monthly, parsed.period)
        assertEquals("₹", parsed.currency)
        assertEquals("UPI", parsed.paymentMode)
    }

    @Test fun subscriptionDetailsShowsFreeTrialEndsOn() {
        val targetEpoch = LocalDate.of(2026, 11, 26).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val sub = com.recall.app.data.local.KnowledgeEntity(
            id = 1L,
            type = com.recall.app.data.local.KnowledgeType.SUBSCRIPTION.name,
            title = "YouTube Premium",
            amount = 149.0,
            expiresAt = targetEpoch,
            note = "Billed monthly in ₹\nFree trial: true\nPurchase date: 2026-10-26",
            createdAt = 0L,
            updatedAt = 0L,
        )
        val details = com.recall.app.ui.components.SubscriptionDetails.of(sub, today = LocalDate.of(2026, 10, 26))
        assertEquals("Free trial ends on 26 Nov 2026", details.dateLine)
        assertEquals("Trial ends 26 Nov", details.dateLineShort)
    }
}
