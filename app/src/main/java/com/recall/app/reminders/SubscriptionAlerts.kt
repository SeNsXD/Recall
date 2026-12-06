package com.recall.app.reminders

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.recall.app.MainActivity
import com.recall.app.R
import com.recall.app.RecallApplication
import com.recall.app.data.AlertSettings
import com.recall.app.data.AlertSlot
import com.recall.app.data.SubscriptionAlertPreferences
import com.recall.app.data.WarrantyMeta
import com.recall.app.data.local.KnowledgeEntity
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId

/**
 * Renewal and expiry alerts for subscriptions, plus the end-of-warranty alert chosen on the Add warranty form. Each subscription can have up to four alarms, one per alert slot,
 * each set [AlertSlot.minutesBefore] before its date. Alarms are rebuilt from the saved subscriptions, so they survive
 * edits, reboots and restores. An alarm does nothing if its subscription was deleted, archived, or its date changed.
 */
object SubscriptionAlerts {
    const val CHANNEL_ID = "subscription_alerts"
    const val ACTION_FIRE = "com.recall.app.action.SUBSCRIPTION_ALERT"
    const val EXTRA_SUB_ID = "com.recall.app.extra.SUB_ID"
    const val EXTRA_SLOT = "com.recall.app.extra.SLOT"
    const val EXTRA_TARGET = "com.recall.app.extra.TARGET"

    /** Unique per subscription and slot. */
    private fun requestCode(subId: Long, slot: Int): Int = ((subId * 8 + slot) and 0x3fffffffL).toInt()

    private fun alarmIntent(context: Context, subId: Long, slot: Int, target: Long, flag: Int): PendingIntent? {
        val intent = Intent(context, SubscriptionAlertReceiver::class.java).apply {
            action = ACTION_FIRE
            data = Uri.parse("recall://subscription/$subId/$slot")
            putExtra(EXTRA_SUB_ID, subId)
            putExtra(EXTRA_SLOT, slot)
            putExtra(EXTRA_TARGET, target)
        }
        return PendingIntent.getBroadcast(context, requestCode(subId, slot), intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Subscriptions", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Subscription renewal and expiry alerts"
        })
    }

    /** Removes every alarm for one subscription. Safe when none exist. */
    fun cancel(context: Context, subId: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        for (slot in 0 until SubscriptionAlertPreferences.SLOTS) {
            val pi = alarmIntent(context, subId, slot, 0L, PendingIntent.FLAG_NO_CREATE) ?: continue
            am.cancel(pi)
            pi.cancel()
        }
    }

    /** Re-arms one subscription from its saved date and the current settings. */
    fun arm(
        context: Context,
        sub: KnowledgeEntity,
        settings: AlertSettings,
        dateInterpretationZone: ZoneId = ZoneId.systemDefault(),
    ) {
        cancel(context, sub.id)
        if (sub.type == "WARRANTY") { armWarranty(context, sub, dateInterpretationZone); return }
        if (!settings.enabled || sub.type != "SUBSCRIPTION") return
        val target = sub.renewsAt ?: sub.expiresAt ?: return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val currentZone = ZoneId.systemDefault()
        val targetForSchedule = if (dateInterpretationZone == currentZone) target else {
            Instant.ofEpochMilli(target).atZone(dateInterpretationZone).toLocalDate()
                .atStartOfDay(currentZone).toInstant().toEpochMilli()
        }
        settings.slots.forEachIndexed { slot, s ->
            if (!s.on) return@forEachIndexed
            val at = targetForSchedule - s.minutesBefore * 60_000L
            if (at <= now) return@forEachIndexed
            val pi = alarmIntent(context, sub.id, slot, target, PendingIntent.FLAG_UPDATE_CURRENT) ?: return@forEachIndexed
            setAlarm(context, am, at, pi)
        }
    }

    /** The day-before alert chosen in the Add warranty form: [remindDays] days ahead of the end date, at 9:00 local time. */
    private fun armWarranty(context: Context, w: KnowledgeEntity, dateInterpretationZone: ZoneId) {
        val days = WarrantyMeta.parse(w.note).remindDays ?: return
        val end = w.expiresAt ?: return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val currentZone = ZoneId.systemDefault()
        val endDate = Instant.ofEpochMilli(end).atZone(dateInterpretationZone).toLocalDate()
        val at = endDate.minusDays(days.toLong()).atTime(9, 0).atZone(currentZone).toInstant().toEpochMilli()
        if (at <= System.currentTimeMillis()) return
        val pi = alarmIntent(context, w.id, 0, end, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        setAlarm(context, am, at, pi)
    }

    /** Exact when allowed. Otherwise an alarm clock, which is also exact and needs no permission. Never a late inexact alarm. */
    private fun setAlarm(context: Context, am: AlarmManager, at: Long, pi: PendingIntent) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                return
            } catch (_: SecurityException) {
                // Permission revoked between the check and the call: fall through.
            }
        }
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
    }

    /** Rolls a past subscription renewal timestamp forward to the next upcoming cycle based on its billing period. */
    fun rollRenewalForwardIfNeeded(
        sub: KnowledgeEntity,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val renews = sub.renewsAt ?: return null
        val period = com.recall.app.data.SubscriptionParser.billingPeriod(sub.note.orEmpty()) ?: "monthly"
        var zdt = Instant.ofEpochMilli(renews).atZone(zone)
        val dateOnly = zdt.toLocalTime() == java.time.LocalTime.MIDNIGHT
        fun deadlineOf(dt: java.time.ZonedDateTime): Long =
            if (dateOnly) dt.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            else dt.toInstant().toEpochMilli()
        if (deadlineOf(zdt) > now) return renews
        var guard = 0
        while (deadlineOf(zdt) <= now && guard < 240) {
            zdt = when (period) {
                "weekly" -> zdt.plusWeeks(1)
                "quarterly" -> zdt.plusMonths(3)
                "yearly" -> zdt.plusYears(1)
                else -> zdt.plusMonths(1)
            }
            guard++
        }
        return zdt.toInstant().toEpochMilli()
    }

    /** Re-arms every subscription. Used after a settings change, a restore, a reboot or an app update. */
    suspend fun rescheduleAll(
        app: RecallApplication,
        dateInterpretationZone: ZoneId = ZoneId.systemDefault(),
    ) {
        val settings = app.subscriptionAlertPreferences.settings.value
        val now = System.currentTimeMillis()
        app.database.knowledgeDao().observeType("SUBSCRIPTION").first().forEach { sub ->
            val rolled = rollRenewalForwardIfNeeded(sub, now, dateInterpretationZone)
            val current = if (rolled != null && rolled != sub.renewsAt) {
                val updated = sub.copy(renewsAt = rolled)
                runCatching { app.database.knowledgeDao().insert(updated) }
                updated
            } else sub
            arm(app, current, settings, dateInterpretationZone)
        }
        app.database.knowledgeDao().observeType("WARRANTY").first().forEach { arm(app, it, settings, dateInterpretationZone) }
    }

    /** Re-arms one subscription after it was added or edited. */
    suspend fun refresh(app: RecallApplication, id: Long) {
        val sub = app.knowledgeRepository.get(id) ?: return
        arm(app, sub, app.subscriptionAlertPreferences.settings.value)
    }

    /** Saves new alert settings and re-arms everything with them. */
    fun update(app: RecallApplication, next: AlertSettings) {
        app.subscriptionAlertPreferences.save(next)
        app.appScope.launch { try { rescheduleAll(app) } catch (_: Exception) {} }
    }

    /** Called when an alarm fires. Posts the notification only if the subscription and its date are still current. */
    suspend fun fire(app: RecallApplication, subId: Long, slot: Int, target: Long) {
        val item = app.knowledgeRepository.get(subId) ?: return
        if (item.type == "WARRANTY") {
            val days = WarrantyMeta.parse(item.note).remindDays ?: return
            if (item.expiresAt != target || "knowledge-$subId" in app.archiveRepository.keys.value) return
            showWarranty(app, item, subId, days)
            return
        }
        val settings = app.subscriptionAlertPreferences.settings.value
        if (!settings.enabled) return
        val alert = settings.slots.getOrNull(slot)?.takeIf { it.on } ?: return
        val sub = item
        if (sub.type != "SUBSCRIPTION" || (sub.renewsAt ?: sub.expiresAt) != target) return
        if ("knowledge-$subId" in app.archiveRepository.keys.value) return
        show(app, sub, subId, slot, alert)
    }

    @SuppressLint("MissingPermission") // guarded by areNotificationsEnabled()
    private fun showWarranty(app: RecallApplication, w: KnowledgeEntity, id: Long, days: Int) {
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return
        try {
            ensureChannel(app)
            val open = Intent(app, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val tap = PendingIntent.getActivity(app, requestCode(id, 0), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_recall)
                .setContentTitle(w.title)
                .setContentText("Warranty ends in $days ${if (days == 1) "day" else "days"}")
                .setSubText("Warranty")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(tap)
                .build()
            NotificationManagerCompat.from(app).notify(-(requestCode(id, 0) + 1), notification)
        } catch (_: Exception) {
            // Never crash from a background alarm.
        }
    }

    @SuppressLint("MissingPermission") // guarded by areNotificationsEnabled()
    private fun show(app: RecallApplication, sub: KnowledgeEntity, subId: Long, slot: Int, alert: AlertSlot) {
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return
        try {
            ensureChannel(app)
            val verb = if (sub.renewsAt != null) "Renews" else "Expires"
            val open = Intent(app, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val tap = PendingIntent.getActivity(
                app, requestCode(subId, slot), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_recall)
                .setContentTitle(sub.title)
                .setContentText("$verb in ${alert.phrase()}")
                .setSubText("Subscription")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(tap)
                .build()
            // Negative ids keep these apart from reminder notifications, which use positive ids.
            NotificationManagerCompat.from(app).notify(-(requestCode(subId, slot) + 1), notification)
        } catch (_: Exception) {
            // Never crash from a background alarm.
        }
    }
}

/** Fires one subscription alert. Not exported: only Recall schedules it. */
class SubscriptionAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SubscriptionAlerts.ACTION_FIRE) return
        val subId = intent.getLongExtra(SubscriptionAlerts.EXTRA_SUB_ID, -1L)
        val slot = intent.getIntExtra(SubscriptionAlerts.EXTRA_SLOT, -1)
        val target = intent.getLongExtra(SubscriptionAlerts.EXTRA_TARGET, -1L)
        if (subId < 0 || slot < 0 || target < 0) return
        val app = context.applicationContext as? RecallApplication ?: return
        val pending = goAsync()
        app.appScope.launch {
            try { SubscriptionAlerts.fire(app, subId, slot, target) }
            catch (e: Exception) { android.util.Log.e("SubscriptionAlertReceiver", "Failed to fire alert for subscription $subId", e) }
            finally { pending.finish() }
        }
    }
}
