package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Unit an alert is counted in. [minutes] is how many minutes one unit is. */
enum class AlertUnit(val minutes: Int) { Minutes(1), Hours(60), Days(1440) }

/** One alert: [amount] of [unit] before a subscription renews or expires. */
data class AlertSlot(val on: Boolean, val amount: Int, val unit: AlertUnit) {
    val minutesBefore: Long get() = amount.toLong() * unit.minutes

    fun phrase(): String = when (unit) {
        AlertUnit.Minutes -> if (amount == 1) "1 minute" else "$amount minutes"
        AlertUnit.Hours -> if (amount == 1) "1 hour" else "$amount hours"
        AlertUnit.Days -> if (amount == 1) "1 day" else "$amount days"
    }
}

data class AlertSettings(val enabled: Boolean, val slots: List<AlertSlot>) {
    /** "30 minutes, 1 hour, 12 hours, 1 day" for the alerts that are switched on. */
    fun summary(): String = slots.filter { it.on }.joinToString(", ") { it.phrase() }
}

/** Subscription renewal and expiry alerts chosen in Settings. Stored on this device and included in backups. */
class SubscriptionAlertPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("recall_subscription_alerts", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AlertSettings> = _settings.asStateFlow()

    private fun read() = AlertSettings(
        enabled = prefs.getBoolean("enabled", true),
        slots = DEFAULTS.indices.map { i ->
            val d = DEFAULTS[i]
            AlertSlot(
                on = prefs.getBoolean("on_$i", d.on),
                amount = prefs.getInt("amount_$i", d.amount).coerceIn(1, 999),
                unit = runCatching { AlertUnit.valueOf(prefs.getString("unit_$i", "") ?: "") }.getOrDefault(d.unit),
            )
        },
    )

    /** Saves the whole set at once. */
    fun save(next: AlertSettings) {
        val editor = prefs.edit().putBoolean("enabled", next.enabled)
        next.slots.take(SLOTS).forEachIndexed { i, s ->
            editor.putBoolean("on_$i", s.on).putInt("amount_$i", s.amount).putString("unit_$i", s.unit.name)
        }
        editor.apply()
        _settings.value = read()
    }

    /** After a backup restore replaced the stored values. */
    internal fun reloadAfterRestore() { _settings.value = read() }

    companion object {
        const val SLOTS = 4
        /** 30 minutes, 1 hour, 12 hours and 1 day before, all on. */
        val DEFAULTS = listOf(
            AlertSlot(true, 30, AlertUnit.Minutes),
            AlertSlot(true, 1, AlertUnit.Hours),
            AlertSlot(true, 12, AlertUnit.Hours),
            AlertSlot(true, 1, AlertUnit.Days),
        )
    }
}
