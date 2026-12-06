package com.recall.app.data

/**
 * The single place that defines how long a Drop item lives. Everything is derived from the persisted
 * createdAt, so the result never depends on when the app was last opened. All functions are pure and
 * take the lifetime as a parameter (default: the production 24 hours), so tests or a development
 * build can use a different value without touching the cleanup logic.
 */
object DropExpiry {
    const val HOUR_MS = 60L * 60_000L
    const val MINUTE_MS = 60_000L

    /** Production rule: exactly 24 hours. */
    const val LIFETIME_MS = 24L * HOUR_MS
    const val LIFETIME_HOURS = (LIFETIME_MS / HOUR_MS).toInt()

    /** Items with less than this left read "Expires soon". */
    private const val SOON_MS = 5L * MINUTE_MS

    fun expiresAt(createdAt: Long, lifetimeMs: Long = LIFETIME_MS): Long = createdAt + lifetimeMs

    /** Items with createdAt <= this cutoff are expired. */
    fun cutoff(now: Long, lifetimeMs: Long = LIFETIME_MS): Long = now - lifetimeMs

    fun isExpired(createdAt: Long, now: Long, lifetimeMs: Long = LIFETIME_MS): Boolean =
        createdAt <= cutoff(now, lifetimeMs)

    /** Time left, never negative and never more than the full lifetime (even if the clock moved back). */
    fun remainingMs(createdAt: Long, now: Long, lifetimeMs: Long = LIFETIME_MS): Long =
        (expiresAt(createdAt, lifetimeMs) - now).coerceIn(0L, lifetimeMs)

    /** "Expires in 23h", "Expires in 45m", or "Expires soon". No seconds, never negative. */
    fun remainingLabel(createdAt: Long, now: Long, lifetimeMs: Long = LIFETIME_MS): String {
        val left = remainingMs(createdAt, now, lifetimeMs)
        if (left < SOON_MS) return "Expires soon"
        val hours = left / HOUR_MS
        return if (hours >= 1) "Expires in ${hours}h" else "Expires in ${left / MINUTE_MS}m"
    }
}
