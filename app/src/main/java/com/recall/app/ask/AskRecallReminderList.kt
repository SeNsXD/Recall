package com.recall.app.ask

import com.recall.app.data.local.ReminderEntity

/** Active, one-time reminders are enabled rows whose scheduled moment is still in the future. */
fun activeAskReminders(reminders: List<ReminderEntity>, now: Long): List<ReminderEntity> =
    reminders.asSequence()
        .filter { it.enabled && it.scheduledAt > now }
        .sortedWith(compareBy<ReminderEntity> { it.scheduledAt }.thenBy { it.id })
        .toList()
