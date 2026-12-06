package com.recall.app.reminders

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager

/**
 * Opens a reminder's full-screen screen while the phone is awake and in use.
 *
 * Android only launches a notification's full-screen intent on a locked or sleeping phone. On an unlocked phone it shows a
 * small heads-up and blocks apps from opening screens on their own. The person's "Display over other apps" permission lifts
 * that block, so this helper uses it when it is granted. Without it, nothing is lost: the heads-up still appears and
 * tapping it opens the same screen.
 */
internal object CallScreenLauncher {
    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** Opens Android's "Display over other apps" page for Recall. Returns false if the phone has no such page. */
    fun openOverlaySettings(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    /** Safe to call from a receiver or a background thread. Never throws. */
    fun launch(context: Context, intent: Intent) {
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        main.post {
            var anchor: View? = null
            val windows = app.getSystemService(WindowManager::class.java)
            if (windows != null && canDrawOverlays(app)) {
                // Newer Android versions only lift the block while the app has an overlay on screen, so a 1 px,
                // invisible, untouchable one is shown for the moment it takes to open the screen.
                anchor = runCatching {
                    val view = View(app)
                    val params = WindowManager.LayoutParams(
                        1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        PixelFormat.TRANSLUCENT,
                    )
                    windows.addView(view, params)
                    view
                }.getOrNull()
            }
            runCatching { app.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            val view = anchor
            if (view != null && windows != null) main.postDelayed({ runCatching { windows.removeView(view) } }, 3000L)
        }
    }
}
