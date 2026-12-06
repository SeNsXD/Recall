package com.recall.app.util

import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom

class SensitiveClipboardHelperTest {

    @Test
    fun `computeHash is deterministic for same text and salt`() {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val text = "super-secret-password-1234"
        val hash1 = SensitiveClipboardHelper.computeHash(text, salt)
        val hash2 = SensitiveClipboardHelper.computeHash(text, salt)

        assertArrayEquals(hash1, hash2)
        assertEquals(32, hash1.size) // SHA-256 output is 32 bytes (256 bits)
    }

    @Test
    fun `computeHash differs when salt differs`() {
        val salt1 = ByteArray(16) { 1 }
        val salt2 = ByteArray(16) { 2 }
        val text = "credit-card-number-4111222233334444"
        val hash1 = SensitiveClipboardHelper.computeHash(text, salt1)
        val hash2 = SensitiveClipboardHelper.computeHash(text, salt2)

        assertFalse(hash1.contentEquals(hash2))
    }

    @Test
    fun `computeHash differs when text differs`() {
        val salt = ByteArray(16) { 5 }
        val text1 = "passphrase-one"
        val text2 = "passphrase-two"
        val hash1 = SensitiveClipboardHelper.computeHash(text1, salt)
        val hash2 = SensitiveClipboardHelper.computeHash(text2, salt)

        assertFalse(hash1.contentEquals(hash2))
    }

    @Test
    fun `matchesHash succeeds on exact match`() {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val secret = "correct-horse-battery-staple"
        val expectedHash = SensitiveClipboardHelper.computeHash(secret, salt)

        assertTrue(SensitiveClipboardHelper.matchesHash(secret, expectedHash, salt))
    }

    @Test
    fun `matchesHash fails on modified text`() {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val secret = "correct-horse-battery-staple"
        val expectedHash = SensitiveClipboardHelper.computeHash(secret, salt)

        assertFalse(SensitiveClipboardHelper.matchesHash("wrong-horse-battery-staple", expectedHash, salt))
        assertFalse(SensitiveClipboardHelper.matchesHash("correct-horse-battery-staple ", expectedHash, salt))
    }

    @Test
    fun `matchesHash returns false for null candidate`() {
        val salt = ByteArray(16)
        val expectedHash = SensitiveClipboardHelper.computeHash("test", salt)

        assertFalse(SensitiveClipboardHelper.matchesHash(null, expectedHash, salt))
    }

    @Test
    fun `computeHash handles empty text`() {
        val salt = ByteArray(16) { 9 }
        val hash = SensitiveClipboardHelper.computeHash("", salt)
        assertEquals(32, hash.size)
        assertTrue(SensitiveClipboardHelper.matchesHash("", hash, salt))
        assertFalse(SensitiveClipboardHelper.matchesHash("non-empty", hash, salt))
    }
}
