package com.recall.app.experimental.echowake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * BroadcastReceiver for Echo Wake actions and system events.
 *
 * Exclusively active in Recall X (experimental).
 * Handles:
 * - ACTION_STOP from the persistent foreground notification
 * - BOOT_COMPLETED to re-arm double-clap detection after reboot if previously enabled
 */
class EchoWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val preferences = EchoWakePreferences(context)

        when (action) {
            EchoWakeService.ACTION_STOP -> {
                preferences.setEnabled(false)
                EchoWakeService.stop(context)
            }
            Intent.ACTION_BOOT_COMPLETED -> {
                if (preferences.isEnabled()) {
                    EchoWakeService.start(context)
                }
            }
        }
    }
}
