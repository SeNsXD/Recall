package com.recall.app.screenshots

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.recall.app.R
import com.recall.app.RecallApplication
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ScreenshotSyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        scanNow(applicationContext as RecallApplication)
        Result.success()
    } catch(e: kotlinx.coroutines.CancellationException) { throw e }
    catch (e: Exception) {
        android.util.Log.e("ScreenshotSyncWorker", "Error scanning screenshots", e)
        Result.retry()
    }

    companion object {
        private val scanMutex = Mutex()

        suspend fun scanNow(app: RecallApplication) = scanMutex.withLock {
            val prefs = app.getSharedPreferences("recall_screenshots", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("enabled", true)) return@withLock
            val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
            if (ContextCompat.checkSelfPermission(app, permission) != PackageManager.PERMISSION_GRANTED) return@withLock

            // DATE_ADDED is seconds. Re-read a tiny overlap to avoid missing rows created in the same second.
            val lastSeen = prefs.getLong("last_seen", (System.currentTimeMillis() / 1000L) - 2L)
            val since = (lastSeen - 1L).coerceAtLeast(0L)
            var newest = lastSeen
            val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.RELATIVE_PATH, MediaStore.Images.Media.DATE_ADDED)

            app.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Images.Media.DATE_ADDED} >= ?",
                arrayOf(since.toString()),
                "${MediaStore.Images.Media.DATE_ADDED} ASC"
            )?.use { c ->
                val idI = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameI = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val pathI = c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                val dateI = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                while (c.moveToNext()) {
                    val date = c.getLong(dateI)
                    newest = maxOf(newest, date)
                    if (date <= lastSeen) continue
                    val name = c.getString(nameI).orEmpty()
                    val path = if (pathI != -1) c.getString(pathI).orEmpty() else ""
                    if (name.contains("screenshot", true) || path.contains("screenshot", true)) {
                        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(idI))
                        try {
                            val knowledgeId = app.knowledgeRepository.importScreenshot(uri, name.ifBlank { "Screenshot" })
                            ScreenshotSources.record(app, knowledgeId, uri)
                        } catch (e: Exception) {
                            android.util.Log.e("ScreenshotSyncWorker", "Failed to auto-import screenshot $uri", e)
                        }
                    }
                }
            }
            prefs.edit().putLong("last_seen", newest).apply()
            app.knowledgeRepository.cleanupExpired()
        }

        fun isPartialPhotoAccess(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= 34) {
                val hasPartial = ContextCompat.checkSelfPermission(
                    context,
                    "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
                ) == PackageManager.PERMISSION_GRANTED
                val hasFull = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
                return hasPartial && !hasFull
            }
            return false
        }

        fun hasPermission(context: Context): Boolean {
            val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
            return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }

        fun isEnabled(context: Context): Boolean =
            context.getSharedPreferences("recall_screenshots", Context.MODE_PRIVATE).getBoolean("enabled", true)

        /** Only enables on first run; respects user toggle afterwards. */
        fun ensureEnabled(context: Context) {
            runCatching {
                val prefs = context.getSharedPreferences("recall_screenshots", Context.MODE_PRIVATE)
                if (!prefs.contains("enabled")) {
                    setEnabled(context, true)
                } else if (prefs.getBoolean("enabled", true)) {
                    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                        "screenshot_sync",
                        ExistingPeriodicWorkPolicy.KEEP,
                        PeriodicWorkRequestBuilder<ScreenshotSyncWorker>(15, TimeUnit.MINUTES).build()
                    )
                }
            }
        }

        fun setEnabled(context: Context, enabled: Boolean) {
            val p = context.getSharedPreferences("recall_screenshots", Context.MODE_PRIVATE)
            p.edit().putBoolean("enabled", enabled).putLong("last_seen", (System.currentTimeMillis() / 1000L) - 1L).apply()
            val app = context.applicationContext as? RecallApplication
            runCatching {
                val wm = WorkManager.getInstance(context)
                if (enabled) {
                    wm.enqueueUniquePeriodicWork("screenshot_sync", ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<ScreenshotSyncWorker>(15, TimeUnit.MINUTES).build())
                    if (app != null) {
                        app.ensureScreenshotObserver()
                        app.appScope.launch { runCatching { scanNow(app) } }
                    }
                } else {
                    wm.cancelUniqueWork("screenshot_sync")
                    app?.stopScreenshotObserver()
                }
                Unit
            }
        }
    }
}
