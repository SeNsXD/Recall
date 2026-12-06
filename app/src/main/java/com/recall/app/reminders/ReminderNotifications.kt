package com.recall.app.reminders

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.recall.app.MainActivity
import com.recall.app.R
import com.recall.app.data.local.ReminderEntity
import com.recall.app.data.local.isAlarm

/** Channel + notification for fired reminders. */
object ReminderNotifications {
    const val CHANNEL_ID = "reminders"
    /** Separate channel so alarm sound and vibration never change how ordinary reminders behave. */
    const val ALARM_CHANNEL_ID = "reminders_high_priority"
    /** Tells the full-screen screen to ring by itself because no notification was posted. */
    const val EXTRA_SELF_RING = "com.recall.app.extra.SELF_RING"
    private const val ALARM_TIMEOUT_MS = 5L * 60L * 1000L

    /** Creates the channel once. Re-calling is harmless; an existing channel (and the user's settings for it) is left alone. */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Recall reminders"
        }
        nm.createNotificationChannel(channel)
    }

    internal fun ensureAlarmChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(ALARM_CHANNEL_ID) != null) return
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val channel = NotificationChannel(ALARM_CHANNEL_ID, "High priority reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Full-screen, alarm-like reminders"
            setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    /** Ringtone-style channel for call-style priority reminders. Separate id because a channel's sound can't change once created. */
    const val CALL_CHANNEL_ID = "reminders_priority_call"
    /** The ring is cut off by [PriorityCallActivity] after a minute; this is only a backstop if that screen never opened. */
    private const val CALL_TIMEOUT_MS = 90L * 1000L

    private fun ensureCallChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CALL_CHANNEL_ID) != null) return
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val channel = NotificationChannel(CALL_CHANNEL_ID, "Priority reminder calls", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Priority reminders that ring like an incoming call"
            // The alarm stream keeps it audible in silent mode, like the plain alarm reminder.
            setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 900, 700, 900, 700, 900)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    /** Quiet notification left behind when a reminder call rang out unanswered, so the reminder is not lost. */
    @SuppressLint("MissingPermission") // guarded by canPost()
    fun showMissedCall(context: Context, reminderId: Long, title: String, note: String?) {
        if (!canPost(context)) return
        runCatching {
            ensureChannel(context)
            val open = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                data = Uri.parse("recall://reminder/$reminderId")
                putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminderId)
            }
            val tap = PendingIntent.getActivity(
                context, ReminderScheduler.requestCode(reminderId), open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val text = note?.takeIf { it.isNotBlank() } ?: "Missed reminder call"
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_recall)
                .setContentTitle(title)
                .setContentText(text)
                .setSubText("Missed reminder call")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(tap)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .build()
            NotificationManagerCompat.from(context).notify(ReminderScheduler.requestCode(reminderId), notification)
        }
    }

    /**
     * Alarm-style version: the notification carries a full-screen intent, so a locked or sleeping phone wakes up on
     * [HighPriorityReminderActivity]. The sound repeats until the reminder is dismissed, snoozed or five minutes pass.
     * If Android won't allow a full-screen screen (the person switched it off), this still shows as a loud heads-up alert.
     */
    @SuppressLint("MissingPermission") // guarded by canPost()
    private fun showHighPriority(context: Context, reminder: ReminderEntity): Boolean {
        // Call style (the default) rings like an incoming call and reads the reminder aloud; otherwise the plain alarm screen.
        val callStyle = com.recall.app.data.PriorityCallPreferences.isEnabled(context)
        if (callStyle) ensureCallChannel(context) else ensureAlarmChannel(context)
        val screen = if (callStyle) PriorityCallActivity::class.java else HighPriorityReminderActivity::class.java
        val alarm = Intent(context, screen).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("recall://reminder-alarm/${reminder.id}")
            putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminder.id)
            putExtra(HighPriorityReminderActivity.EXTRA_TITLE, reminder.title)
            putExtra(HighPriorityReminderActivity.EXTRA_NOTE, reminder.note)
            putExtra(HighPriorityReminderActivity.EXTRA_SCHEDULED_AT, reminder.scheduledAt)
        }
        // Phone in use and Recall may open screens: the full-screen reminder appears by itself and rings itself, so no
        // notification is posted on top of it. If the screen doesn't come up within a few seconds, the notification is posted after all.
        val awake = context.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true
        if (awake && CallScreenLauncher.canDrawOverlays(context)) {
            alarm.putExtra(EXTRA_SELF_RING, true)
            val launchedAt = System.currentTimeMillis()
            CallScreenLauncher.launch(context, alarm)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (ReminderRinger.lastShownAt < launchedAt) postHighPriority(context, reminder, callStyle, alarm.apply { removeExtra(EXTRA_SELF_RING) })
            }, 4000L)
            return true
        }
        return postHighPriority(context, reminder, callStyle, alarm)
    }

    @SuppressLint("MissingPermission")
    private fun postHighPriority(context: Context, reminder: ReminderEntity, callStyle: Boolean, alarm: Intent): Boolean {
        val code = ReminderScheduler.requestCode(reminder.id)
        val alarmPi = PendingIntent.getActivity(context, code, alarm, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun action(act: String, path: String) = PendingIntent.getBroadcast(
            context, code,
            Intent(context, ReminderSnoozeReceiver::class.java).apply {
                action = act
                data = Uri.parse("recall://$path/${reminder.id}")
                putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminder.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val note = reminder.note?.takeIf { it.isNotBlank() }
        val builder = NotificationCompat.Builder(context, if (callStyle) CALL_CHANNEL_ID else ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_recall)
            .setContentTitle(reminder.title)
            .setContentText(note ?: if (callStyle) "Incoming reminder call" else "High priority reminder")
            .setSubText(if (callStyle) "Echo" else "Recall")
            .setCategory(if (callStyle) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setTimeoutAfter(if (callStyle) CALL_TIMEOUT_MS else ALARM_TIMEOUT_MS)
            .setContentIntent(alarmPi)
            .setFullScreenIntent(alarmPi, true)
        if (callStyle) {
            // Answer opens the call screen already answered; Decline opens the screen at its "remind me again" window.
            val answer = Intent(alarm).apply {
                data = Uri.parse("recall://reminder-call-answer/${reminder.id}")
                putExtra(PriorityCallActivity.EXTRA_AUTO_ANSWER, true)
            }
            val answerPi = PendingIntent.getActivity(context, code, answer, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val decline = Intent(alarm).apply {
                data = Uri.parse("recall://reminder-call-decline/${reminder.id}")
                putExtra(PriorityCallActivity.EXTRA_ASK_DECLINE, true)
            }
            val declinePi = PendingIntent.getActivity(context, code, decline, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(0, "Decline", declinePi)
            builder.addAction(0, "Answer", answerPi)
        } else {
            builder.addAction(0, "Snooze 10 min", action(ReminderSnoozeReceiver.ACTION_SNOOZE, "reminder-snooze-action"))
            builder.addAction(0, "Dismiss", action(ReminderSnoozeReceiver.ACTION_DISMISS, "reminder-dismiss-action"))
        }
        val notification = builder
            .apply { if (note != null) setStyle(NotificationCompat.BigTextStyle().bigText(note)) }
            .build()
            .also { it.flags = it.flags or Notification.FLAG_INSISTENT } // keeps the alarm sound repeating
        NotificationManagerCompat.from(context).notify(code, notification)
        return true
    }

    /** False if the user (or Android 13+'s missing permission) has notifications switched off for Recall. */
    fun canPost(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Posts the notification. Returns false (and does nothing else) if notifications are blocked. Never throws. */
    @SuppressLint("MissingPermission") // guarded by canPost(); permission is requested in the form
    fun show(context: Context, reminder: ReminderEntity): Boolean {
        if (!canPost(context)) return false
        return try {
            if (reminder.highPriority) return showHighPriority(context, reminder)
            // Normal reminders (not alarms, not High priority) come up as a card over the current app when that is possible.
            if (!reminder.isAlarm && canShowCard(context) && showAsCard(context, reminder)) return true
            postNormal(context, reminder)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** The ordinary heads-up notification. Used when the card can't come up (phone locked or asleep, or "Display over other apps" is off). */
    @SuppressLint("MissingPermission") // guarded by canPost()
    private fun postNormal(context: Context, reminder: ReminderEntity) {
        ensureChannel(context)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("recall://reminder/${reminder.id}")
            putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminder.id)
        }
        val tap = PendingIntent.getActivity(
            context,
            ReminderScheduler.requestCode(reminder.id),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val note = reminder.note?.takeIf { it.isNotBlank() }
        val snooze = Intent(context, ReminderSnoozeReceiver::class.java).apply {
            action = ReminderSnoozeReceiver.ACTION_SNOOZE
            data = Uri.parse("recall://reminder-snooze-action/${reminder.id}")
            putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminder.id)
        }
        val snoozeAction = PendingIntent.getBroadcast(
            context, ReminderScheduler.requestCode(reminder.id), snooze,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_recall)
            .setContentTitle(reminder.title)
            .setContentText(note ?: "Reminder")
            .setSubText("Recall")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .addAction(0, "Snooze 10 min", snoozeAction)
        if (note != null) builder.setStyle(NotificationCompat.BigTextStyle().bigText(note))
        NotificationManagerCompat.from(context).notify(ReminderScheduler.requestCode(reminder.id), builder.build())
    }

    /** Silent channel for the notification that sits in the shade behind the reminder card. No sound, no pop-up. */
    const val QUIET_CHANNEL_ID = "reminders_quiet"

    private fun ensureQuietChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(QUIET_CHANNEL_ID) != null) return
        val channel = NotificationChannel(QUIET_CHANNEL_ID, "Reminder backup", NotificationManager.IMPORTANCE_LOW).apply {
            description = "A quiet copy of a reminder that stays in the notification shade after its card appears"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    /** The card needs an unlocked, awake phone and the "Display over other apps" permission; otherwise the normal notification is used. */
    private fun canShowCard(context: Context): Boolean {
        val awake = context.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true
        val locked = context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        return awake && !locked && CallScreenLauncher.canDrawOverlays(context)
    }

    /** Posts the quiet backup notification and opens the card. If the card doesn't come up within a few seconds, the normal notification is posted instead. */
    @SuppressLint("MissingPermission") // guarded by canPost()
    private fun showAsCard(context: Context, reminder: ReminderEntity): Boolean {
        return try {
            ensureQuietChannel(context)
            val open = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                data = Uri.parse("recall://reminder/${reminder.id}")
                putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminder.id)
            }
            val tap = PendingIntent.getActivity(
                context, ReminderScheduler.requestCode(reminder.id), open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val note = reminder.note?.takeIf { it.isNotBlank() }
            val builder = NotificationCompat.Builder(context, QUIET_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_recall)
                .setContentTitle(reminder.title)
                .setContentText(note ?: "Reminder")
                .setSubText("Recall")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .setContentIntent(tap)
            if (note != null) builder.setStyle(NotificationCompat.BigTextStyle().bigText(note))
            NotificationManagerCompat.from(context).notify(ReminderScheduler.requestCode(reminder.id), builder.build())

            val card = Intent(context, ReminderCardActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                data = Uri.parse("recall://reminder-card/${reminder.id}")
                putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminder.id)
                putExtra(ReminderCardActivity.EXTRA_TITLE, reminder.title)
                putExtra(ReminderCardActivity.EXTRA_NOTE, reminder.note)
                putExtra(ReminderCardActivity.EXTRA_SHOWN_AT, System.currentTimeMillis())
            }
            val launchedAt = System.currentTimeMillis()
            CallScreenLauncher.launch(context, card)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (ReminderCardActivity.lastShownAt < launchedAt) runCatching { postNormal(context, reminder) }
            }, 4000L)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * For reminders that expired in the past while the device was powered off or updating.
     * Posts a quiet, non-insistent reminder notification on the standard channel.
     * Never triggers full-screen alarms, call screens, or ringing sounds.
     */
    fun showMissedPastReminder(context: Context, reminder: ReminderEntity): Boolean {
        if (!canPost(context)) return false
        return try {
            ensureChannel(context)
            val open = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                data = Uri.parse("recall://reminder/${reminder.id}")
                putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminder.id)
            }
            val tap = PendingIntent.getActivity(
                context,
                ReminderScheduler.requestCode(reminder.id),
                open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val note = reminder.note?.takeIf { it.isNotBlank() }
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_recall)
                .setContentTitle(reminder.title)
                .setContentText(note ?: "Missed reminder")
                .setSubText("Missed")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(tap)
            if (note != null) builder.setStyle(NotificationCompat.BigTextStyle().bigText(note))
            NotificationManagerCompat.from(context).notify(ReminderScheduler.requestCode(reminder.id), builder.build())
            true
        } catch (_: Exception) {
            false
        }
    }
}
