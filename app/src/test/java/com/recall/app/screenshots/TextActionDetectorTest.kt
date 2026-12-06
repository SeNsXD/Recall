package com.recall.app.screenshots

import org.junit.Assert.*
import org.junit.Test

class TextActionDetectorTest {

    @Test
    fun detectsOtpFromText() {
        val sample1 = "Your Recall security verification code is 849201. Do not share this with anyone."
        val actions1 = TextActionDetector.detectActions(sample1)
        val otp1 = actions1.firstOrNull { it.kind == ActionKind.OTP }
        assertNotNull(otp1)
        assertEquals("849201", otp1?.value)

        val sample2 = "Use OTP 4920 to complete your login"
        val actions2 = TextActionDetector.detectActions(sample2)
        val otp2 = actions2.firstOrNull { it.kind == ActionKind.OTP }
        assertNotNull(otp2)
        assertEquals("4920", otp2?.value)
    }

    @Test
    fun detectsUrlsAndAddsHttpsPrefix() {
        val sample = "Check out the repo at https://github.com/SeNsXD/Recall or visit www.example.com for docs."
        val actions = TextActionDetector.detectActions(sample)
        val urls = actions.filter { it.kind == ActionKind.URL }.map { it.value }

        assertTrue(urls.any { it.contains("github.com/SeNsXD/Recall") })
        assertTrue(urls.any { it == "https://www.example.com" })
    }

    @Test
    fun detectsPhoneNumbers() {
        val sample = "Call customer support at (555) 123-4567 or reach our mobile 9876543210."
        val actions = TextActionDetector.detectActions(sample)
        val phones = actions.filter { it.kind == ActionKind.PHONE }.map { it.value }

        assertTrue(phones.isNotEmpty())
    }

    @Test
    fun detectsEmailAddresses() {
        val sample = "Send your feedback to support@recallapp.org anytime."
        val actions = TextActionDetector.detectActions(sample)
        val email = actions.firstOrNull { it.kind == ActionKind.EMAIL }

        assertNotNull(email)
        assertEquals("support@recallapp.org", email?.value)
    }

    @Test
    fun detectsAddresses() {
        val sample = "The conference will take place at 1200 Market Street, San Francisco."
        val actions = TextActionDetector.detectActions(sample)
        val address = actions.firstOrNull { it.kind == ActionKind.ADDRESS }

        assertNotNull(address)
        assertTrue(address?.value?.contains("Market Street") == true)
    }
}
