package com.recall.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.recall.app.RecallApplication
import kotlinx.coroutines.launch

/**
 * Re-arms alarms after reboot, app updates, clock/timezone changes, or exact-alarm permission changes.
 * Disabled, deleted and already-past one-time reminders are not re-armed.
 */
class BootReceiver : BroadcastReceiver() {
    private companion object {
        // AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED: Android clears exact alarms when the permission is revoked.
        const val ACTION_EXACT_ALARM_PERMISSION_CHANGED = "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        const val ACTION_TIME_CHANGED = "android.intent.action.TIME_SET"
        const val ACTION_TIMEZONE_CHANGED = "android.intent.action.TIMEZONE_CHANGED"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != ACTION_EXACT_ALARM_PERMISSION_CHANGED && action != ACTION_TIME_CHANGED &&
            action != ACTION_TIMEZONE_CHANGED) return
        val shouldRestoreCasper = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED || action == ACTION_EXACT_ALARM_PERMISSION_CHANGED
        val app = context.applicationContext as? RecallApplication ?: return
        val pending = goAsync()
        app.appScope.launch {
            try {
                AlarmReconciler.rescheduleAll(app)
                if (shouldRestoreCasper && com.recall.app.floating.CasperPreferences(app).isEnabled() &&
                    android.provider.Settings.canDrawOverlays(app)) {
                    com.recall.app.floating.CasperService.start(app)
                }
            } catch (e: Exception) {
                android.util.Log.e("BootReceiver", "Failed to reschedule reminders/subscriptions after system time change", e)
            } finally {
                pending.finish()
            }
        }
    }
}
