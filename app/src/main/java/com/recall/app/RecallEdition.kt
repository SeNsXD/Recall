package com.recall.app

/**
 * Configuration and identity helper for the active application edition.
 *
 * - Recall (Stable): Production edition, com.recall.app
 * - Recall X: Advanced edition, com.recall.app.experimental
 */
object RecallEdition {
    /** True if running as Recall X (Advanced edition). */
    val isExperimental: Boolean get() = BuildConfig.IS_EXPERIMENTAL

    /** Display edition name ("Recall" or "Recall X"). */
    val editionName: String get() = BuildConfig.EDITION_NAME

    /** Installed application ID at runtime. */
    val applicationId: String get() = BuildConfig.APPLICATION_ID
}
