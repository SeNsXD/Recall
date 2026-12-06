package com.recall.app.ui.util

import android.app.Activity
import android.content.Intent

/**
 * Reopens Recall on a brand-new screen after a backup has been restored.
 *
 * The old approach cleared the live screen's ViewModels and called recreate(), which left screens still reading
 * data that had just been replaced and could take the whole app down. Starting a fresh task instead gives the restored data
 * a clean start (new ViewModels, no saved screen state from before the restore), and the old screen is closed only
 * after the new one has been requested. Safe to call more than once.
 */
fun restartRecall(activity: Activity) {
    if (activity.isFinishing || activity.isDestroyed) return
    val launch = runCatching {
        activity.packageManager.getLaunchIntentForPackage(activity.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }.getOrNull()
    if (launch == null) { runCatching { activity.recreate() }; return }
    val started = runCatching { activity.startActivity(launch) }.isSuccess
    if (started) activity.finishAffinity() else runCatching { activity.recreate() }
}
