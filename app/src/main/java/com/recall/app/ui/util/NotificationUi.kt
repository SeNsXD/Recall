package com.recall.app.ui.util

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.recall.app.reminders.ReminderNotifications

/** Whether Recall can currently post notifications; re-checked each time the screen resumes (e.g. back from Settings). */
@Composable
fun rememberNotificationsEnabled(
    check: (Context) -> Boolean = { context -> recallNotificationsOn(context, ReminderNotifications.CHANNEL_ID) },
): Boolean {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(check(context)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = check(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return enabled
}

/** Opens Recall's notification settings so the user can turn notifications back on. Never throws. */
fun openNotificationSettings(context: Context, channelId: String? = null) {
    try {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !channelId.isNullOrBlank()) {
            intent.putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}

/**
 * Stricter than [ReminderNotifications.canPost]: also false when the user switched off the given
 * notification channel in Android settings. Used for reminder and subscription phone-alert status.
 */
fun recallNotificationsOn(context: Context, channelId: String = ReminderNotifications.CHANNEL_ID): Boolean {
    if (!ReminderNotifications.canPost(context)) return false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
    val nm = context.getSystemService(NotificationManager::class.java) ?: return true
    val channel = nm.getNotificationChannel(channelId)
    return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
}
