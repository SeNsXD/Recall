package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureCardParserTest {
    @Test fun readsPanCard() {
        val draft = SecureCardParser.parse("INCOME TAX DEPARTMENT\nPERMANENT ACCOUNT NUMBER\nABCPE1234K\nNAME\nRISHABH KUMAR\n")
        assertEquals(SecureCardKind.Pan, draft.kind)
        assertEquals("ABCPE1234K", draft.number)
        assertEquals("RISHABH KUMAR", draft.holder)
    }

    @Test fun readsAadhaarAndMasksAllButLastFour() {
        val draft = SecureCardParser.parse("GOVERNMENT OF INDIA\nRISHABH KUMAR\n1234 5678 9012\nAadhaar")
        assertEquals(SecureCardKind.Aadhaar, draft.kind)
        assertEquals("1234 5678 9012", draft.number)
        assertEquals("•••• •••• 9012", SecureCardParser.maskedNumber(SecureCardKind.Aadhaar, draft.number))
        assertEquals("1234 5678 9012", SecureCardParser.formattedNumber(SecureCardKind.Aadhaar, draft.number))
    }

    @Test fun readsBankCardWithValidLuhnNumberAndExpiry() {
        val draft = SecureCardParser.parse("4111 1111 1111 1111\nVALID THRU 12/29\nRISHABH KUMAR\nVISA")
        assertEquals(SecureCardKind.BankCard, draft.kind)
        assertEquals("4111 1111 1111 1111", draft.number)
        assertEquals("2029-12-31", draft.expires)
        assertEquals("RISHABH KUMAR", draft.holder)
        assertEquals("Visa · Bank card", draft.detail)
    }

    @Test fun readsDrivingLicenceExpiry() {
        val draft = SecureCardParser.parse("DRIVING LICENCE\nMINISTRY OF ROAD TRANSPORT\nDL-14 2021 1234567\nNAME\nA S KAPOOR\nVALID TILL 14/11/2035")
        assertEquals(SecureCardKind.Licence, draft.kind)
        assertEquals("DL-14 2021 1234567", draft.number)
        assertEquals("2035-11-14", draft.expires)
        assertEquals("A S KAPOOR", draft.holder)
    }

    @Test fun readsAadhaarWithoutTheWordAadhaar() {
        val draft = SecureCardParser.parse("Government of India\nRishabh Kumar\nDOB: 01/01/2000\nMale\n2345 6789 0124\nVID: 9123 4567 8901 2345")
        assertEquals(SecureCardKind.Aadhaar, draft.kind)
        assertEquals("2345 6789 0124", draft.number)
        assertEquals("RISHABH KUMAR", draft.holder)
    }

    @Test fun readsHolderOnSameLineAsLabel() {
        val draft = SecureCardParser.parse("DRIVING LICENCE\nDL-14 2021 1234567\nName : A S KAPOOR\nS/D/W of RAM KAPOOR")
        assertEquals("A S KAPOOR", draft.holder)
    }

    @Test fun readsBilingualPanLabelAndSkipsFathersName() {
        val draft = SecureCardParser.parse("INCOME TAX DEPARTMENT\nABCPE1234K\nनाम / Name\nRISHABH KUMAR\nपिता का नाम / Father's Name\nRAJ KUMAR")
        assertEquals("RISHABH KUMAR", draft.holder)
    }

    @Test fun bankCardHolderIsTheNameBelowTheNumber() {
        val draft = SecureCardParser.parse("HDFC BANK\nPLATINUM DEBIT\n4111 1111 1111 1111\nVALID THRU 12/29\nRISHABH KUMAR\nVISA")
        assertEquals("RISHABH KUMAR", draft.holder)
    }

    @Test fun unknownTextIsNotGuessed() {
        val draft = SecureCardParser.parse("hello world 12345")
        assertEquals(null, draft.kind)
        assertEquals("", draft.number)
    }

    @Test fun luhnRejectsBadNumbers() {
        assertTrue(SecureCardParser.luhn("4111111111111111"))
        assertFalse(SecureCardParser.luhn("4111111111111112"))
    }

    @Test fun maskedCardShowsOnlyLastFour() {
        assertEquals("•••• •••• •••• 1111", SecureCardParser.maskedNumber(SecureCardKind.BankCard, "4111111111111111"))
    }

    @Test fun keepsSpacesAsPrintedAndMasksAroundThem() {
        assertEquals("•••• •••• •••• 1111", SecureCardParser.maskedNumber(SecureCardKind.BankCard, "4111 1111 1111 1111"))
        assertEquals("4111 1111 1111 1111", SecureCardParser.formattedNumber(SecureCardKind.BankCard, "4111 1111 1111 1111"))
        assertEquals("4111 1111 1111 1111", SecureCardParser.formattedNumber(SecureCardKind.BankCard, "4111111111111111"))
    }

    @Test fun sameCardWithDifferentSpacingIsTheSameCard() {
        assertEquals(SecureCardParser.compact("4111 1111 1111 1111"), SecureCardParser.compact("4111111111111111"))
        assertEquals(SecureCardParser.compact("DL-14 2021 1234567"), SecureCardParser.compact("dl14 2021 1234567"))
    }


    @Test fun readsAddressFromBackOfAadhaar() {
        val back = SecureCardParser.parseBack("Unique Identification Authority\nAddress:\nS/O: Ram Kumar,\n12 Main Road, Pune,\nMaharashtra - 411001\n1234 5678 9012", SecureCardKind.Aadhaar)
        assertEquals("S/O: Ram Kumar, 12 Main Road, Pune, Maharashtra - 411001", back.address)
    }
}
