package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DropExpiryTest {
    private val h = DropExpiry.HOUR_MS
    private val m = DropExpiry.MINUTE_MS

    @Test fun lifetimeIsTwentyFourHours() = assertEquals(24 * h, DropExpiry.LIFETIME_MS)

    @Test fun expiredExactlyAtLifetime() {
        assertFalse(DropExpiry.isExpired(1000, 1000 + 24 * h - 1))
        assertTrue(DropExpiry.isExpired(1000, 1000 + 24 * h))
    }

    @Test fun labels() {
        assertEquals("Expires in 23h", DropExpiry.remainingLabel(0, 1 * m))
        assertEquals("Expires in 8h", DropExpiry.remainingLabel(0, 16 * h))
        assertEquals("Expires in 45m", DropExpiry.remainingLabel(0, 24 * h - 45 * m))
        assertEquals("Expires soon", DropExpiry.remainingLabel(0, 24 * h - 2 * m))
    }

    @Test fun neverNegativeOrAboveLifetime() {
        assertEquals("Expires soon", DropExpiry.remainingLabel(0, 30 * h))
        assertEquals(0L, DropExpiry.remainingMs(0, 30 * h))
        assertEquals(DropExpiry.LIFETIME_MS, DropExpiry.remainingMs(10 * h, 0)) // clock moved back
    }
}
