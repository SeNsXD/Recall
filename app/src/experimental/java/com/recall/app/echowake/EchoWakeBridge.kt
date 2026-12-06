package com.recall.app.echowake

import androidx.compose.runtime.Composable
import com.recall.app.experimental.echowake.ui.EchoWakeSettingsSection

/**
 * Recall X (experimental) bridge for Echo Wake.
 *
 * Exposes Echo Wake settings and feature logic exclusively in Recall X.
 */
object EchoWakeBridge {
    val isAvailable: Boolean = true

    @Composable
    fun SettingsSection(onMessage: (String) -> Unit) {
        EchoWakeSettingsSection(onMessage = onMessage)
    }
}
