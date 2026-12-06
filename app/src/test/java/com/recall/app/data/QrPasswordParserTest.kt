package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class QrPasswordParserTest {
    @Test fun wifiCodeFillsNetworkAndPassword() {
        val draft = QrPasswordParser.parse("WIFI:T:WPA;S:Home Net;P:pa\\;ss;;")
        assertEquals("Home Net", draft.title)
        assertEquals("pa;ss", draft.password)
        assertEquals("Other", draft.section)
    }

    @Test fun authenticatorLinkUsesIssuerAndAccount() {
        val draft = QrPasswordParser.parse("otpauth://totp/GitHub:rishabh?secret=ABC123&issuer=GitHub")
        assertEquals("GitHub", draft.title)
        assertEquals("rishabh", draft.username)
        assertEquals(true, draft.note.contains("secret=ABC123"))
    }

    @Test fun websiteLinkBecomesWebsiteField() {
        val draft = QrPasswordParser.parse("https://www.example.com/login?x=1")
        assertEquals("example.com", draft.title)
        assertEquals("https://www.example.com/login?x=1", draft.website)
    }

    @Test fun plainTextGoesIntoNote() {
        val draft = QrPasswordParser.parse("hello")
        assertEquals("Scanned QR code", draft.title)
        assertEquals("hello", draft.note)
    }
}
