package com.recall.app.screenshots

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.recall.app.RecallApplication
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Near-real-time screenshot detection while Recall's process is alive; WorkManager remains fallback. */
class ScreenshotObserver(private val app: RecallApplication) : ContentObserver(Handler(Looper.getMainLooper())) {
    private var pending: Job? = null
    private var registered = false

    fun startIfEnabled() {
        val prefs = app.getSharedPreferences("recall_screenshots", Context.MODE_PRIVATE)
        if (registered || !prefs.getBoolean("enabled", true) || !hasPermission()) return
        runCatching { app.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, this); registered = true }
    }

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        super.onChange(selfChange, uri)
        pending?.cancel()
        pending = app.appScope.launch {
            delay(500) // MediaStore row can arrive before all metadata is ready.
            ScreenshotSyncWorker.scanNow(app)
        }
    }

    fun stop() {
        if (registered) {
            runCatching { app.contentResolver.unregisterContentObserver(this) }
            registered = false
        }
    }

    private fun hasPermission(): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(app, p) == PackageManager.PERMISSION_GRANTED
    }
}
