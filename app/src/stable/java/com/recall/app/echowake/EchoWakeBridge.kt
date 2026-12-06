package com.recall.app.echowake

import androidx.compose.runtime.Composable

/**
 * Recall Stable stub for Echo Wake.
 *
 * Echo Wake is an exclusive feature of Recall X (experimental).
 * In Recall Stable, this bridge provides a static false flag and an empty
 * no-op composable so that Stable contains zero Echo Wake overhead, logic,
 * permissions, or background services.
 */
object EchoWakeBridge {
    val isAvailable: Boolean = false

    @Composable
    fun SettingsSection(onMessage: (String) -> Unit) {
        // No-op for Recall Stable
    }
}
