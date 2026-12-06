package com.recall.app.floating

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat

/**
 * Lightweight, zero-polling screenshot detector using Android MediaStore ContentObserver.
 *
 * Observes [MediaStore.Images.Media.EXTERNAL_CONTENT_URI] only while Casper is enabled.
 * Validates that any new image is an authentic screenshot (path/display name, date added within ~15s,
 * not pending). Avoids duplicate events and uses zero CPU/battery when idle.
 */
class ScreenshotWatcher(
    private val context: Context,
    private val onScreenshotDetected: (uri: Uri, displayName: String, dateAdded: Long) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var isRegistered = false

    // Cache recently processed MediaStore IDs to prevent duplicate triggers
    private val processedIds = LinkedHashSet<Long>()
    private val maxCacheSize = 40

    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            checkForNewScreenshot(uri)
        }
    }

    fun start() {
        if (isRegistered) return
        try {
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            isRegistered = true
        } catch (t: Throwable) {
            android.util.Log.e("ScreenshotWatcher", "Failed to register screenshot content observer", t)
        }
    }

    fun stop() {
        if (!isRegistered) return
        try {
            context.contentResolver.unregisterContentObserver(observer)
        } catch (_: Throwable) {}
        isRegistered = false
    }

    private fun checkForNewScreenshot(eventUri: Uri?) {
        if (!hasStoragePermission(context)) return

        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.RELATIVE_PATH,
                MediaStore.Images.Media.IS_PENDING
            )
        } else {
            @Suppress("DEPRECATION")
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATA
            )
        }

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"

        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return

                val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateAddedIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

                val id = cursor.getLong(idIndex)
                val displayName = cursor.getString(nameIndex) ?: ""
                val dateAdded = cursor.getLong(dateAddedIndex)

                // Check pending state on Android 10+ (file still being written by screenshot daemon)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val pendingIndex = cursor.getColumnIndex(MediaStore.Images.Media.IS_PENDING)
                    if (pendingIndex >= 0 && cursor.getInt(pendingIndex) != 0) {
                        return // Wait for final completion event
                    }
                }

                // Deduplicate
                if (processedIds.contains(id)) return

                // Check timestamp: must be taken within the last 20 seconds
                val nowSec = System.currentTimeMillis() / 1000
                val ageSec = nowSec - dateAdded
                if (ageSec !in -5..20) return

                // Check relative path or legacy DATA path
                var relativePath = ""
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val pathIndex = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                    if (pathIndex >= 0) {
                        relativePath = cursor.getString(pathIndex) ?: ""
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val dataIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                    if (dataIndex >= 0) {
                        relativePath = cursor.getString(dataIndex) ?: ""
                    }
                }

                if (!isScreenshotPath(displayName, relativePath)) return

                // Mark processed
                processedIds.add(id)
                if (processedIds.size > maxCacheSize) {
                    val oldest = processedIds.first()
                    processedIds.remove(oldest)
                }

                val contentUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                onScreenshotDetected(contentUri, displayName, dateAdded)
            }
        } catch (t: Throwable) {
            android.util.Log.w("ScreenshotWatcher", "Error querying MediaStore for screenshot", t)
        }
    }

    companion object {
        fun isScreenshotPath(displayName: String, path: String? = null): Boolean {
            val nameLower = displayName.lowercase()
            val pathLower = path?.lowercase().orEmpty()

            val hasScreenshotName = nameLower.contains("screenshot") ||
                    nameLower.contains("screen_shot") ||
                    nameLower.contains("screen shot") ||
                    nameLower.contains("capture") ||
                    nameLower.startsWith("screencap")

            val hasScreenshotPath = pathLower.contains("screenshot") ||
                    pathLower.contains("screen_shot") ||
                    pathLower.contains("screenshots") ||
                    pathLower.contains("pictures/screenshots") ||
                    pathLower.contains("dcim/screenshots")

            return hasScreenshotName || hasScreenshotPath
        }

        fun hasStoragePermission(context: Context): Boolean {
            return when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_MEDIA_IMAGES
                    ) == PackageManager.PERMISSION_GRANTED
                }
                else -> {
                    @Suppress("DEPRECATION")
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                }
            }
        }

        fun isPartialStorageAccess(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val full = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
                val partial = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
                partial && !full
            } else {
                false
            }
        }

        fun getRequiredStoragePermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            } else {
                @Suppress("DEPRECATION")
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }
}
