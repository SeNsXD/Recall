package com.recall.app.shortcut

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.recall.app.MainActivity
import com.recall.app.R

/** A launcher shortcut requests capture only; existing shortcuts keep the same stable ID/action. */
object TemporaryClickShortcut {
    const val ACTION_OPEN = "com.recall.app.action.OPEN_TEMPORARY_CLICK"
    private const val ID = "temporary-click-page"

    fun requestPin(context: Context): String {
        return try {
            val manager = context.getSystemService(ShortcutManager::class.java)
            if (manager == null || !manager.isRequestPinShortcutSupported) {
                context.getString(R.string.temporary_click_shortcut_unsupported)
            } else {
                val shortcut = ShortcutInfo.Builder(context, ID)
                    .setShortLabel(context.getString(R.string.temporary_click_widget_title))
                    .setLongLabel(context.getString(R.string.temporary_click_widget_title))
                    .setIcon(Icon.createWithResource(context, R.mipmap.ic_temporary_click_shortcut))
                    .setIntent(Intent(context, MainActivity::class.java).apply {
                        action = ACTION_OPEN
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    })
                    .build()
                // Acceptance means the launcher received the request, not that the user confirmed it.
                context.getString(if (manager.requestPinShortcut(shortcut, null))
                    R.string.temporary_click_shortcut_requested else R.string.temporary_click_shortcut_failed)
            }
        } catch (_: RuntimeException) {
            context.getString(R.string.temporary_click_shortcut_failed)
        }
    }
}
