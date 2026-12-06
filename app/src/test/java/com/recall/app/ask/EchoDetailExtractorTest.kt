package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EchoDetailExtractorTest {

    @Test
    fun extractsPolicyNumber() {
        val text1 = "Your Car Insurance document. Policy No: POL-984723-A. Coverage valid nationwide."
        assertEquals("POL-984723-A", EchoDetailExtractor.extractPolicyNumber(text1))

        val text2 = "Health care plan details: Policy # 99887766. Please present this card."
        assertEquals("99887766", EchoDetailExtractor.extractPolicyNumber(text2))

        val text3 = "policy number: ABC12345 issued on 1st Jan 2025"
        assertEquals("ABC12345", EchoDetailExtractor.extractPolicyNumber(text3))
    }

    @Test
    fun extractsAccountNumber() {
        val text1 = "Bank Statement for checking account. Account Number: 9876543210. Closing balance: $1,200."
        assertEquals("9876543210", EchoDetailExtractor.extractAccountNumber(text1))

        val text2 = "Utility bill statement. Acct # 1234-5678-9012. Amount due by end of month."
        assertEquals("1234-5678-9012", EchoDetailExtractor.extractAccountNumber(text2))
    }

    @Test
    fun extractsInvoiceNumber() {
        val text1 = "Receipt of payment. Invoice #: INV-2026-001. Thank you for your business."
        assertEquals("INV-2026-001", EchoDetailExtractor.extractInvoiceNumber(text1))

        val text2 = "Tax invoice no. 8839201. Due in 30 days."
        assertEquals("8839201", EchoDetailExtractor.extractInvoiceNumber(text2))
    }

    @Test
    fun extractsOrderNumber() {
        val text1 = "Amazon delivery confirmation. Order Number: ORD-99214. Arriving tomorrow."
        assertEquals("ORD-99214", EchoDetailExtractor.extractOrderNumber(text1))

        val text2 = "Order # 112-984721 confirmed. Tracking details inside."
        assertEquals("112-984721", EchoDetailExtractor.extractOrderNumber(text2))
    }

    @Test
    fun extractsIdNumbers() {
        val passport = "Passport Number: Z1234567. Nationality: Indian."
        assertEquals("Z1234567", EchoDetailExtractor.extractIdNumber(passport))

        val license = "State Driving License: DL-987654321. Expiry: 2030."
        assertEquals("DL-987654321", EchoDetailExtractor.extractIdNumber(license))

        val pan = "Permanent Account Number: ABCDE1234F."
        assertEquals("ABCDE1234F", EchoDetailExtractor.extractIdNumber(pan))

        val ssn = "Social Security ID: SSN: 123-45-6789."
        assertEquals("123-45-6789", EchoDetailExtractor.extractIdNumber(ssn))
    }

    @Test
    fun extractsDates() {
        val text = "Electricity Bill. Due date: 15 Dec 2026. Please pay on time."
        assertNotNull(EchoDetailExtractor.extractDateValue(text))

        val expiry = "Warranty Certificate. Expiry date: 30/11/2027. Covers replacement parts."
        assertNotNull(EchoDetailExtractor.extractDateValue(expiry))
    }

    @Test
    fun extractsFieldBasedOnQuery() {
        val insuranceDoc = "Health Insurance Policy Document. Policy No: POL-2026-XYZ. Due date: 2026-10-30."

        val policyResult = EchoDetailExtractor.extractField(insuranceDoc, "what is my policy number")
        assertNotNull(policyResult)
        assertEquals("Policy number", policyResult?.fieldName)
        assertEquals("POL-2026-XYZ", policyResult?.value)

        val dateResult = EchoDetailExtractor.extractField(insuranceDoc, "what is the due date on insurance")
        assertNotNull(dateResult)
        assertEquals("Date", dateResult?.fieldName)
    }

    @Test
    fun returnsNullWhenFieldNotFoundWithoutGuessing() {
        val plainNote = "Meeting notes from today. Discussed project roadmap and Q3 targets."
        assertNull(EchoDetailExtractor.extractPolicyNumber(plainNote))
        assertNull(EchoDetailExtractor.extractAccountNumber(plainNote))
        assertNull(EchoDetailExtractor.extractInvoiceNumber(plainNote))
        assertNull(EchoDetailExtractor.extractOrderNumber(plainNote))
    }
}
