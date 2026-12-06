package com.recall.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoMemoryRulesTest {
    @Test
    fun normalizesWhitespaceAndPunctuationForMatching() {
        val memory = EchoMemory("1", "I prefer short answers.", 1L, 1L)

        assertTrue(EchoMemoryRules.matches(memory, "SHORT, answers"))
        assertFalse(EchoMemoryRules.matches(memory, "reminder timing"))
    }

    @Test
    fun rejectsCredentialAndAuthenticationSecrets() {
        assertTrue(EchoMemoryRules.isSensitive("My email password is abc123"))
        assertTrue(EchoMemoryRules.isSensitive("Remember my verification code"))
        assertTrue(EchoMemoryRules.isSensitive("My contact is person@example.com"))
        assertTrue(EchoMemoryRules.isSensitive("Call me at +1 415 555 0123"))
        assertFalse(EchoMemoryRules.isSensitive("I prefer reminders 10 minutes early"))
    }

    @Test
    fun limitsAndCleansMemoryText() {
        assertNull(EchoMemoryRules.clean("   "))
        assertNull(EchoMemoryRules.clean("x".repeat(EchoMemoryRules.MAX_LENGTH + 1)))
        assertTrue(EchoMemoryRules.clean("  I   prefer concise answers.  ") == "I prefer concise answers.")
    }
}
