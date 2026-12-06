package com.recall.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WarrantyMetaTest {
    private val today = LocalDate.of(2026, 10, 12)

    @Test fun detailsSurviveSavingAndReading() {
        val info = WarrantyInfo(
            brand = "Samsung", store = "Flipkart", category = "Phone", purchaseDate = LocalDate.of(2026, 5, 14), months = 12,
            serial = "35 4821 09 123456 7", support = "1800 40 7267864", remindDays = 30,
            extraFiles = listOf("warranties/a.jpg", "warranties/b.pdf"), notes = "Box kept in the loft",
        )
        val read = WarrantyMeta.parse(WarrantyMeta.compose(info))
        assertEquals(info, read)
        assertEquals(LocalDate.of(2027, 5, 14), read.endDate)
    }

    @Test fun olderNotesAreKeptAsNotes() {
        val read = WarrantyMeta.parse("Expires 12 Oct 2028")
        assertEquals("Expires 12 Oct 2028", read.notes)
        assertNull(read.months)
        assertNull(read.endDate)
        assertEquals("Expires 12 Oct 2028", WarrantyMeta.display("Expires 12 Oct 2028"))
    }

    @Test fun windowsLineEndingsAreFine() {
        val note = WarrantyMeta.compose(WarrantyInfo(brand = "boAt", months = 12, notes = "hello")).replace("\n", "\r\n")
        val read = WarrantyMeta.parse(note)
        assertEquals("boAt", read.brand)
        assertEquals(12, read.months)
        assertEquals("hello", read.notes)
    }

    @Test fun timeLeftReadsLikeTheMockup() {
        assertEquals("18 days left", WarrantyMeta.leftText(LocalDate.of(2026, 10, 30), today))
        assertEquals("1 day left", WarrantyMeta.leftText(LocalDate.of(2026, 10, 13), today))
        assertEquals("Ends today", WarrantyMeta.leftText(today, today))
        assertEquals("Expired", WarrantyMeta.leftText(LocalDate.of(2026, 10, 11), today))
        assertEquals("7 months left", WarrantyMeta.leftText(LocalDate.of(2027, 5, 14), today))
        assertEquals("1 year 3 months left", WarrantyMeta.leftText(LocalDate.of(2028, 1, 12), today))
        assertEquals("2 years left", WarrantyMeta.leftText(LocalDate.of(2028, 10, 12), today))
    }

    @Test fun guessesCategoryFromTheName() {
        assertEquals("Audio", WarrantyMeta.guessCategory("boAt Airdopes 141"))
        assertEquals("Phone", WarrantyMeta.guessCategory("Samsung Galaxy M53"))
        assertEquals("Laptop", WarrantyMeta.guessCategory("Lenovo IdeaPad Slim 3"))
        assertNull(WarrantyMeta.guessCategory("Umbrella"))
    }

    @Test fun readsAnOrderEmail() {
        val p = WarrantyMeta.parseEmail(
            "Flipkart Order Confirmation\nOrder date: 14 May 2026\nProduct: Samsung Galaxy M53\nTotal: ₹24,999\n" +
                "1 year warranty\nIMEI: 354821091234567\nCustomer care 1800 40 7267864",
        )
        assertEquals("Samsung Galaxy M53", p.name)
        assertEquals("Samsung", p.brand)
        assertEquals("Flipkart", p.store)
        assertEquals(LocalDate.of(2026, 5, 14), p.purchaseDate)
        assertEquals(24999.0, p.price)
        assertEquals(12, p.months)
        assertEquals("354821091234567", p.serial)
        assertEquals("1800 40 7267864", p.support)
    }
}
