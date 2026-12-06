package com.recall.app.backup

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The app's own settings, backed up and restored with everything else:
 * library views (also the view chosen inside each library card), the order of scanned cards, Quick Reminders,
 * and the options on the Settings page (your name, Echo chat, Delete & Share style, Camera Click timer, home screen widget buttons and transparency).
 *
 * Every value is stored with its exact type, so a number that was saved as a Long comes back as a Long.
 * Backups made before this existed have no "settings" block; restoring one leaves the current settings alone.
 */
internal object BackupSettings {
    val stores = listOf(
        "recall_view_modes", "recall_card_order", "recall_claude_accounts",
        "recall_profile", "recall_card_actions", "recall_temporary_click", "recall_subscription_alerts",
        "recall_widget_quick_actions", "recall_widget_sticky_note", "recall_home_cards", "recall_custom_days",
        "recall_socials", "echo_memory", "recall_app_theme", "recall_casper",
        "recall_priority_call", "recall_reminder_preferences", "recall_shared_vault", "recall_screenshot_sources",
    )

    private val keyPattern = Regex("[A-Za-z0-9_.:\\-]{1,100}")
    private const val MAX_TEXT = 100_000

    fun snapshot(context: Context): JSONObject = JSONObject().apply {
        stores.forEach { name ->
            val values = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                val entry = when (value) {
                    is Boolean -> JSONObject().put("t", "B").put("v", value)
                    is Int -> JSONObject().put("t", "I").put("v", value)
                    is Long -> JSONObject().put("t", "L").put("v", value)
                    is Float -> JSONObject().put("t", "F").put("v", value.toDouble())
                    is String -> JSONObject().put("t", "S").put("v", value)
                    is Set<*> -> JSONObject().put("t", "SS").put("v", JSONArray(value.filterIsInstance<String>()))
                    else -> null
                }
                if (entry != null) values.put(key, entry)
            }
            put(name, values)
        }
    }

    fun validate(settings: JSONObject) {
        settings.keys().forEach { name ->
            if (name in stores) {
                val values = settings.getJSONObject(name)
                require(values.length() <= 10_000)
                values.keys().forEach { key ->
                    require(key.matches(keyPattern))
                    val entry = values.getJSONObject(key)
                    when (entry.getString("t")) {
                        "B" -> require(entry.get("v") is Boolean)
                        "I" -> require(entry.get("v") is Number)
                        "L" -> require(entry.get("v") is Number)
                        "F" -> require(entry.get("v") is Number && entry.getDouble("v").isFinite())
                        "S" -> require(entry.get("v") is String && entry.getString("v").length <= MAX_TEXT)
                        "SS" -> entry.getJSONArray("v").let { a ->
                            require(a.length() <= 10_000)
                            for (i in 0 until a.length()) require(a.get(i) is String && a.getString(i).length <= MAX_TEXT)
                        }
                        else -> error("Unsupported setting")
                    }
                }
            }
        }
    }

    /** Replaces each store that is in [settings]; stores the backup doesn't have are left untouched. */
    fun apply(context: Context, settings: JSONObject) {
        stores.filter { settings.has(it) }.forEach { name ->
            val values = settings.getJSONObject(name)
            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            values.keys().forEach { key ->
                val entry = values.getJSONObject(key)
                when (entry.getString("t")) {
                    "B" -> editor.putBoolean(key, entry.getBoolean("v"))
                    "I" -> editor.putInt(key, entry.getInt("v"))
                    "L" -> editor.putLong(key, entry.getLong("v"))
                    "F" -> editor.putFloat(key, entry.getDouble("v").toFloat())
                    "S" -> editor.putString(key, entry.getString("v"))
                    "SS" -> editor.putStringSet(key, entry.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
                }
            }
            check(editor.commit())
        }
    }

    /** Changes whenever any of these settings change; the backup tracker uses it to know a new backup is worth making. */
    fun fingerprint(context: Context): String = stores.joinToString("|") { name ->
        context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toSortedMap().toString().hashCode().toString()
    }
}
