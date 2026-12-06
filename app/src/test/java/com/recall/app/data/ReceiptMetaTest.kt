package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptMetaTest {

    @Test
    fun composeAndParseRoundTripsAllStructuredReceiptFields() {
        val purchaseMillis = ReceiptMeta.parseIsoDateMillis("2026-11-18")!!
        val original = ReceiptDetails(
            currency = "₹",
            category = "Tech",
            paymentMethod = "UPI",
            purchaseDateMillis = purchaseMillis,
            userNote = "Includes 1-year extended adapter warranty\nBought at Mall outlet",
        )

        val serialized = ReceiptMeta.compose(original)
        assertNotNull(serialized)
        val parsed = ReceiptMeta.parse(serialized)

        assertEquals("₹", parsed.currency)
        assertEquals("Tech", parsed.category)
        assertEquals("UPI", parsed.paymentMethod)
        assertEquals(purchaseMillis, parsed.purchaseDateMillis)
        assertEquals("Includes 1-year extended adapter warranty\nBought at Mall outlet", parsed.userNote)
    }

    @Test
    fun parseMaintainsBackwardCompatibilityWithLegacyCurrencyAndPlainNotes() {
        val legacyWithCurrency = "Currency: $\nWork lunch with client"
        val parsedLegacy = ReceiptMeta.parse(legacyWithCurrency)
        assertEquals("$", parsedLegacy.currency)
        assertNull(parsedLegacy.category)
        assertNull(parsedLegacy.paymentMethod)
        assertNull(parsedLegacy.purchaseDateMillis)
        assertEquals("Work lunch with client", parsedLegacy.userNote)

        val plainOnly = "Bought charger at airport"
        val parsedPlain = ReceiptMeta.parse(plainOnly)
        assertEquals("₹", parsedPlain.currency)
        assertNull(parsedPlain.category)
        assertEquals("Bought charger at airport", parsedPlain.userNote)
    }

    @Test
    fun withCurrencyUpdatesCurrencyWithoutLosingStructuredMetadata() {
        val purchaseMillis = ReceiptMeta.parseIsoDateMillis("2026-10-12")!!
        val initial = ReceiptMeta.compose(
            ReceiptDetails(
                currency = "$",
                category = "Food & Dining",
                paymentMethod = "Card",
                purchaseDateMillis = purchaseMillis,
                userNote = "Team dinner",
            ),
        )
        val updated = ReceiptMeta.withCurrency(initial, "€")
        val parsed = ReceiptMeta.parse(updated)

        assertEquals("€", parsed.currency)
        assertEquals("Food & Dining", parsed.category)
        assertEquals("Card", parsed.paymentMethod)
        assertEquals(purchaseMillis, parsed.purchaseDateMillis)
        assertEquals("Team dinner", parsed.userNote)
    }

    @Test
    fun receiptParserDetectsMerchantAmountCurrencyPaymentCategoryAndDate() {
        val ocrSample = """
            STARBUCKS COFFEE #412
            Date: 2026-11-18
            Latte Grande       $5.75
            Croissant          $4.25
            Grand Total        $10.00
            Paid via Apple Pay
        """.trimIndent()

        val guess = ReceiptParser.parse(ocrSample)
        assertTrue(guess.name?.contains("STARBUCKS", ignoreCase = true) == true)
        assertEquals(10.0, guess.total ?: 0.0, 0.001)
        assertEquals("$", guess.currency)
        assertEquals("Food & Dining", guess.category)
        assertEquals("Wallet", guess.paymentMethod)
        assertNotNull(guess.purchaseDateMillis)
        assertEquals(ocrSample, guess.extractedText)
    }
}
