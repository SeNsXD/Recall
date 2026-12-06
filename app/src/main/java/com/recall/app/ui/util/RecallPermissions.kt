package com.recall.app.ui.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.recall.app.reminders.CallScreenLauncher
import com.recall.app.screenshots.ScreenshotSyncWorker

/** One permission Recall needs for a feature that is switched on, but that Android has not granted. */
data class MissingPermission(
    val id: String,
    val title: String,
    val detail: String,
    val action: String,
    val open: (Context) -> Unit,
    /**
     * Normal Android permissions Recall can ask for with the system pop-up, right where the person taps.
     * Empty for special access (alarms, full-screen alerts, display over apps): Android only lets those
     * be switched on from its own settings page, so [open] is used.
     */
    val runtime: List<String> = emptyList(),
)

/**
 * Every permission Recall asks the person for, in the order At a Glance lists them. Install-time permissions
 * (internet, vibrate, boot, foreground services) need no action, so they are not here. Screen capture for Casper
 * is a one-time system prompt each time it is used, so it cannot be granted ahead.
 */
object RecallPermissions {
    const val NOTIFICATIONS = "notifications"
    const val EXACT_ALARMS = "exact_alarms"
    const val FULL_SCREEN = "full_screen"
    const val OVERLAY = "overlay"
    const val PHOTOS = "photos"
    const val CAMERA = "camera"
    const val MICROPHONE = "microphone"
    const val CALENDAR = "calendar"
    const val INSTALL = "install"

    private fun denied(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED

    private fun markTransientFlow(ctx: Context) {
        (ctx.applicationContext as? com.recall.app.RecallApplication)
            ?.protectedSessionManager
            ?.markTransientSystemFlow()
    }

    private fun settingsPage(ctx: Context, action: String) {
        markTransientFlow(ctx)
        runCatching {
            ctx.startActivity(Intent(action, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { openAppSettings(ctx) }
    }

    fun missing(context: Context): List<MissingPermission> = buildList {
        if (!recallNotificationsOn(context)) add(
            MissingPermission(
                id = NOTIFICATIONS,
                title = "Notifications are off",
                detail = "Reminders and expiry alerts can't reach you.",
                action = "Turn on",
                open = {
                    markTransientFlow(it)
                    openNotificationSettings(it)
                },
                runtime = if (Build.VERSION.SDK_INT >= 33 && denied(context, Manifest.permission.POST_NOTIFICATIONS))
                    listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList(),
            ),
        )
        // Android 12 and 12L only. On 13+ Recall holds USE_EXACT_ALARM, so this is always allowed there.
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.S..Build.VERSION_CODES.S_V2) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            if (alarms != null && !alarms.canScheduleExactAlarms()) add(
                MissingPermission(
                    id = EXACT_ALARMS,
                    title = "Alarms & reminders access needed",
                    detail = "Without it, reminders can arrive late.",
                    action = "Allow",
                    open = { settingsPage(it, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) },
                ),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm != null && !nm.canUseFullScreenIntent()) add(
                MissingPermission(
                    id = FULL_SCREEN,
                    title = "Full-screen alerts are blocked",
                    detail = "High priority reminders can't open as an alarm screen.",
                    action = "Allow",
                    open = { settingsPage(it, Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) },
                ),
            )
        }
        if (!Settings.canDrawOverlays(context)) add(
            MissingPermission(
                id = OVERLAY,
                title = "Display over other apps",
                detail = "Lets Casper show and priority reminders open on their own.",
                action = "Allow",
                open = { ctx ->
                    markTransientFlow(ctx)
                    if (!CallScreenLauncher.openOverlaySettings(ctx)) openAppSettings(ctx)
                },
            ),
        )
        val partialPhotos = ScreenshotSyncWorker.isPartialPhotoAccess(context)
        if (!ScreenshotSyncWorker.hasPermission(context) || partialPhotos) add(
            MissingPermission(
                id = PHOTOS,
                title = if (partialPhotos) "Full photo access needed" else "Photo access needed",
                detail = "Allow all photos so Recall can import new screenshots.",
                action = "Allow",
                open = {
                    markTransientFlow(it)
                    openAppSettings(it)
                },
                runtime = when {
                    Build.VERSION.SDK_INT >= 34 -> listOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
                    )
                    Build.VERSION.SDK_INT >= 33 -> listOf(Manifest.permission.READ_MEDIA_IMAGES)
                    else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                },
            ),
        )
        if (denied(context, Manifest.permission.CAMERA)) add(
            MissingPermission(
                id = CAMERA,
                title = "Camera access needed",
                detail = "For Scan doc, card scanning and taking photos.",
                action = "Allow",
                open = {
                    markTransientFlow(it)
                    openAppSettings(it)
                },
                runtime = listOf(Manifest.permission.CAMERA),
            ),
        )
        if (denied(context, Manifest.permission.RECORD_AUDIO)) add(
            MissingPermission(
                id = MICROPHONE,
                title = "Microphone access needed",
                detail = "For voice notes and talking to Echo.",
                action = "Allow",
                open = {
                    markTransientFlow(it)
                    openAppSettings(it)
                },
                runtime = listOf(Manifest.permission.RECORD_AUDIO),
            ),
        )
        if (denied(context, Manifest.permission.READ_CALENDAR)) add(
            MissingPermission(
                id = CALENDAR,
                title = "Calendar access needed",
                detail = "Allow calendar access to see festivals, birthdays and plans.",
                action = "Allow",
                open = {
                    markTransientFlow(it)
                    openAppSettings(it)
                },
                runtime = listOf(Manifest.permission.READ_CALENDAR),
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) add(
            MissingPermission(
                id = INSTALL,
                title = "Install updates",
                detail = "Allow installs so Recall can update itself.",
                action = "Allow",
                open = { settingsPage(it, Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) },
            ),
        )
    }
}
