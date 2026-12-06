package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptParserTest {
    @Test fun readsShopAndGrandTotal() {
        val g = ReceiptParser.parse("STARBUCKS COFFEE\nTax Invoice\nCappuccino 2 x 250.00 500.00\nSubtotal 500.00\nGST 5% 25.00\nGrand Total ₹525.00\nCash 600.00\nChange 75.00")
        assertEquals("Starbucks Coffee", g.name)
        assertEquals(525.0, g.total)
    }

    @Test fun totalOnTheNextLine() {
        val g = ReceiptParser.parse("Big Bazaar\nTOTAL\n1,248.50\nThank you")
        assertEquals("Big Bazaar", g.name)
        assertEquals(1248.5, g.total)
    }

    @Test fun ignoresPhoneNumbersAndDates() {
        val g = ReceiptParser.parse("Cafe Mocha\nPh 9876543210\n12/10/2026 18:45\nTotal 340")
        assertEquals("Cafe Mocha", g.name)
        assertEquals(340.0, g.total)
    }

    @Test fun fallsBackToTheBiggestAmount() {
        val g = ReceiptParser.parse("Green Grocers\nApples 120.00\nMilk 56.00\n176.00")
        assertEquals(176.0, g.total)
    }

    @Test fun emptyTextGivesNothing() {
        val g = ReceiptParser.parse("   \n")
        assertNull(g.name)
        assertNull(g.total)
    }

    @Test fun cashPaidDoesNotBeatTheTotal() {
        val g = ReceiptParser.parse("Fresh Mart\nTotal 525.00\nAmount Paid 600.00\nChange 75.00")
        assertEquals(525.0, g.total)
    }

    @Test fun ignoresPercentAndItemCounts() {
        val g = ReceiptParser.parse("Cafe One\nTotal 3 items 450.00\nGrand Total (incl GST 5%) 472.50")
        assertEquals(472.5, g.total)
    }

    @Test fun grandTotalBeatsEarlierTotals() {
        val g = ReceiptParser.parse("Dine In\nFood Total 800.00\nDrinks Total 200.00\nTotal 1000.00\nService Charge 50.00\nGrand Total 1,050.00\nAmount Paid 1050.00")
        assertEquals(1050.0, g.total)
    }

    @Test fun mangledDecimals() {
        val g = ReceiptParser.parse("Kirana Store\nTotal 525 .00")
        assertEquals(525.0, g.total)
    }

    @Test fun amountOnLineAfterBlankish() {
        val g = ReceiptParser.parse("Shop\nGrand Total\n₹ 2,340.00\nThanks")
        assertEquals(2340.0, g.total)
    }

    @Test fun rupeeSignReadAsSevenAndMissingTotalFigure() {
        val g = ReceiptParser.parse("FreshMart Grocery\nTax invoice · 14 Oct 2026 · 08:42 PM\nBasmati rice 5kg 7350.00\nMilk 1L x2 7120.00\nEggs 12 pack 7130.00\nTOTAL\nPaid by Debit card\nThank you for shopping!")
        assertEquals(600.0, g.total)
    }

    @Test fun realPricesStartingWithSevenAreLeftAlone() {
        val g = ReceiptParser.parse("Shop\nShirt 799.00\nShoes 749.00\nTotal 1548.00")
        assertEquals(1548.0, g.total)
    }

    @Test fun rupeeMisreadOnItemsButRealSignOnTotal() {
        val g = ReceiptParser.parse("FreshMart Grocery\nBasmati rice 5kg 7350.00\nMilk 1L x2 7120.00\nEggs 12 pack 7130.00\nTOTAL ₹600.00\nPaid by Debit card")
        assertEquals(600.0, g.total)
    }

    @Test fun handlesSlashNotation() {
        val g = ReceiptParser.parse("Local Store\nItem 1 200/-\nItem 2 250/-\nTotal 450/-")
        assertEquals(450.0, g.total)
    }

    @Test fun ignoresTaxableTotalAndSavingsBelowTotal() {
        val g = ReceiptParser.parse("HyperMarket\nSub Total 1200.00\nDiscount 100.00\nGrand Total 1100.00\nTaxable Total 990.00\nCGST 55.00\nSGST 55.00\nTotal Savings 100.00\nCash Tendered 2000.00\nChange 900.00")
        assertEquals(1100.0, g.total)
    }

    @Test fun skipsIntermediateNonTotalOnLookahead() {
        val g = ReceiptParser.parse("Dine Out\nTOTAL\n(Inclusive of all taxes)\n₹ 850.00\nPayment: Cash")
        assertEquals(850.0, g.total)
    }

    @Test fun netPayableAndTotalAmt() {
        val g = ReceiptParser.parse("Medical Store\nItems 5\nTOTAL AMT: 640.00\nAmount Paid: 1000.00")
        assertEquals(640.0, g.total)
    }

    @Test fun freshMartGroceryWithSpatialRowReconstruction() {
        val text = "FreshMart Grocery\nTax invoice · 14 Oct 2026 · 08:42 PM\nBasmati rice 5kg ₹350.00\nMilk 1L x2 ₹120.00\nEggs 12 pack ₹130.00\nTOTAL ₹600.00\nPaid by Debit card\nThank you for shopping!"
        val g = ReceiptParser.parse(text)
        assertEquals("FreshMart Grocery", g.name)
        assertEquals(600.0, g.total)
    }

    @Test fun freshMartGroceryWithMisread7350OnFirstItem() {
        val text = "FreshMart Grocery\nTax invoice · 14 Oct 2026 · 08:42 PM\nBasmati rice 5kg 7350.00\nMilk 1L x2 ₹120.00\nEggs 12 pack ₹130.00\nTOTAL ₹600.00\nPaid by Debit card\nThank you for shopping!"
        val g = ReceiptParser.parse(text)
        assertEquals("FreshMart Grocery", g.name)
        assertEquals(600.0, g.total)
    }

    @Test fun twoColumnReceiptWithDetachedPrices() {
        val text = "FreshMart Grocery\nTax invoice · 14 Oct 2026 · 08:42 PM\nBasmati rice 5kg\nMilk 1L x2\nEggs 12 pack\nTOTAL\nPaid by Debit card\nThank you for shopping!\n7350.00\n₹120.00\n₹130.00\n₹600.00"
        val g = ReceiptParser.parse(text)
        assertEquals("FreshMart Grocery", g.name)
        assertEquals(600.0, g.total)
    }

    @Test fun readsDollarCurrencyAndAmount() {
        val text = "Walmart Supercenter\n10/12/2026\nApples $3.99\nMilk $2.50\nTOTAL $6.49\nVisa Card"
        val g = ReceiptParser.parse(text)
        assertEquals("Walmart Supercenter", g.name)
        assertEquals(6.49, g.total)
        assertEquals("$", g.currency)
    }

    @Test fun readsEuroCurrencyAndAmount() {
        val text = "Boulangerie Paul\nCroissant 2.50 €\nBaguette 1.80 €\nTotal 4.30 €\nMerci"
        val g = ReceiptParser.parse(text)
        assertEquals("Boulangerie Paul", g.name)
        assertEquals(4.30, g.total)
        assertEquals("€", g.currency)
    }

    @Test fun readsPoundCurrencyAndAmount() {
        val text = "Sainsbury's\nSandwich £3.50\nDrink £1.50\nGrand Total £5.00\nCard"
        val g = ReceiptParser.parse(text)
        assertEquals("Sainsbury's", g.name)
        assertEquals(5.00, g.total)
        assertEquals("£", g.currency)
    }

    @Test fun readsYenCurrencyAndAmount() {
        val text = "FamilyMart\nOnigiri ¥150\nGreen Tea ¥130\nTOTAL ¥280\nCash"
        val g = ReceiptParser.parse(text)
        assertEquals("FamilyMart", g.name)
        assertEquals(280.0, g.total)
        assertEquals("¥", g.currency)
    }

    @Test fun readsRupeeCurrencyAndAmount() {
        val text = "FreshMart Grocery\nBasmati rice 5kg ₹350.00\nMilk 1L x2 ₹120.00\nTOTAL ₹600.00"
        val g = ReceiptParser.parse(text)
        assertEquals(600.0, g.total)
        assertEquals("₹", g.currency)
    }
}
