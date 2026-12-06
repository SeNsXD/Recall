package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartTextClassifierTest {
    @Test fun groupsLabeledPersonalValuesAndLeavesOrdinaryText() {
        val groups = SmartTextClassifier.classify("""Name: Maya Patel
Address: 12 King Street, Mumbai 400001
Email: maya@example.com
Phone: +91 98765 43210
Appointment: 10:30 AM
Your verification code is 482913
Bring the blue folder""")
            .associate { it.label to it.values }
        assertEquals(listOf("Maya Patel"), groups["Names"])
        assertEquals(listOf("12 King Street, Mumbai 400001"), groups["Addresses"])
        assertEquals(listOf("maya@example.com"), groups["Email addresses"])
        assertEquals(listOf("+91 98765 43210"), groups["Phone numbers"])
        assertEquals(listOf("10:30 AM"), groups["Times"])
        assertEquals(listOf("482913"), groups["OTPs / verification codes"])
        assertTrue(groups["Other extracted text"].orEmpty().contains("Bring the blue folder"))
    }

    @Test fun doesNotPromoteUnlabeledShortNumbersToOtpsAndDeduplicates() {
        val groups = SmartTextClassifier.classify("Order 1234\nOrder 1234\nVerification code: 1234")
        assertEquals(listOf("1234"), groups.single { it.label == "OTPs / verification codes" }.values)
        assertTrue(groups.single { it.label == "Other extracted text" }.values.contains("Order 1234"))
    }
}
