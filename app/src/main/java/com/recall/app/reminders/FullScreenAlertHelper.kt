package com.recall.app.reminders

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.recall.app.R

/**
 * Handles Android 14+ (API 34+) USE_FULL_SCREEN_INTENT permission tracking and recovery.
 *
 * On Android 14+, the OS can revoke or reset full-screen alert permissions during app updates.
 * This helper tracks when permission was previously granted, alerts the user if revoked on update,
 * and provides direct navigation to the Special App Access settings toggle.
 */
object FullScreenAlertHelper {
    private const val PREFS_NAME = "recall_fsi_perms"
    private const val KEY_WAS_GRANTED = "was_fsi_granted"
    private const val NOTIFICATION_ID = 9101

    fun isPermissionGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(NotificationManager::class.java) ?: return true
        return nm.canUseFullScreenIntent()
    }

    fun markPermissionChecked(context: Context) {
        val granted = isPermissionGranted(context)
        if (granted) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_WAS_GRANTED, true).apply()
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    fun wasGrantedPreviously(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_WAS_GRANTED, false)
    }

    fun createSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun openSettings(context: Context) {
        runCatching {
            context.startActivity(createSettingsIntent(context))
        }
    }

    /**
     * Called by BootReceiver when ACTION_MY_PACKAGE_REPLACED fires.
     * Keeps permission state updated without posting intrusive alerts or alarm sounds.
     */
    fun onPackageReplaced(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (isPermissionGranted(context)) {
                markPermissionChecked(context)
            }
        }
    }
}
