package com.recall.app.floating

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.recall.app.R
import java.io.File
import java.io.FileOutputStream

/**
 * Takes ONE screenshot with MediaProjection and stops right away.
 *
 * Started by [CasperCaptureActivity] after the user approved Android's screen-share prompt.
 * Nothing keeps running afterwards: the projection, virtual display and this service are all
 * released as soon as the frame is saved (or after a short timeout). The image goes to the app's
 * private cache and is handed to Recall's capture sheet; it is never uploaded anywhere.
 */
class CasperCaptureService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var finished = false
    private var crop: IntArray? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        // Optional area to keep (left, top, right, bottom in screen pixels) for "select an area" screenshots
        crop = intent?.getIntArrayExtra(EXTRA_CROP)?.takeIf { it.size == 4 }
        if (data == null || resultCode == 0) {
            finish(null)
            return START_NOT_STICKY
        }

        // Must be a foreground service of type mediaProjection before the projection is created (Android 14+)
        startForeground(
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )

        // Give the system prompt a moment to fade so it isn't in the picture
        handler.postDelayed({ startCapture(resultCode, data) }, CAPTURE_DELAY_MS)
        // Safety net: never stay alive
        handler.postDelayed({ finish(null) }, TIMEOUT_MS)
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        if (finished) return
        try {
            val manager = getSystemService(MediaProjectionManager::class.java)
            val mp = manager.getMediaProjection(resultCode, data)
            projection = mp
            // Required on Android 14+ before creating a virtual display
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    if (!finished) finish(null)
                }
            }, handler)

            val bounds = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
            val width = bounds.width()
            val height = bounds.height()
            val dpi = resources.displayMetrics.densityDpi

            val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            reader = imageReader
            imageReader.setOnImageAvailableListener({ r ->
                if (finished) return@setOnImageAvailableListener
                val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                try {
                    val plane = image.planes[0]
                    val pixelStride = plane.pixelStride
                    val rowPadding = plane.rowStride - pixelStride * width
                    val padded = Bitmap.createBitmap(
                        width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888
                    )
                    padded.copyPixelsFromBuffer(plane.buffer)
                    var bitmap = Bitmap.createBitmap(padded, 0, 0, width, height)
                    if (bitmap !== padded) padded.recycle()
                    crop?.let { r ->
                        val l = r[0].coerceIn(0, width - 1)
                        val tp = r[1].coerceIn(0, height - 1)
                        val rw = (r[2].coerceIn(l + 1, width)) - l
                        val rh = (r[3].coerceIn(tp + 1, height)) - tp
                        if (rw >= 8 && rh >= 8 && (rw < width || rh < height)) {
                            val cropped = Bitmap.createBitmap(bitmap, l, tp, rw, rh)
                            bitmap.recycle()
                            bitmap = cropped
                        }
                    }
                    val uri = save(bitmap)
                    bitmap.recycle()
                    finish(uri)
                } catch (t: Throwable) {
                    android.util.Log.e("CasperCapture", "Failed to save screenshot", t)
                    finish(null)
                } finally {
                    image.close()
                }
            }, handler)

            display = mp.createVirtualDisplay(
                "CasperScreenshot", width, height, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface, null, handler
            )
        } catch (t: Throwable) {
            android.util.Log.e("CasperCapture", "Failed to start screen capture", t)
            finish(null)
        }
    }

    private fun save(bitmap: Bitmap): Uri {
        val dir = File(cacheDir, "shared").apply { mkdirs() }
        // Old captures are cleaned up so the cache never grows. The newest few are kept: the previous screenshot may
        // still be on the clipboard, and deleting it made a later paste fail.
        dir.listFiles { f -> f.name.startsWith("casper_screenshot_") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(KEEP_RECENT_SCREENSHOTS)
            ?.forEach { it.delete() }
        val file = File(dir, "casper_screenshot_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
    }

    /** Releases everything, reports the result, and stops the service. Safe to call more than once. */
    private fun finish(uri: Uri?) {
        if (finished) return
        finished = true
        handler.removeCallbacksAndMessages(null)
        runCatching { display?.release() }
        runCatching { reader?.setOnImageAvailableListener(null, null) }
        runCatching { reader?.close() }
        runCatching { projection?.stop() }
        display = null
        reader = null
        projection = null

        val callback = listener
        listener = null
        if (callback != null) callback(uri)

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager?.getNotificationChannel(CHANNEL_ID) == null) {
            runCatching { manager?.deleteNotificationChannel("casper_screenshot") }
            manager?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Echo screenshot", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown briefly while Echo takes a screenshot"
                    setShowBadge(false)
                }
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_echo_sparkle)
            .setContentTitle("Echo")
            .setContentText("Taking a screenshot…")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!finished) finish(null)
    }

    companion object {
        const val EXTRA_RESULT_CODE = "casper_capture_result_code"
        const val EXTRA_RESULT_DATA = "casper_capture_result_data"
        const val EXTRA_CROP = "casper_capture_crop"
        private const val CHANNEL_ID = "echo_screenshot"
        private const val NOTIFICATION_ID = 4002
        private const val CAPTURE_DELAY_MS = 600L
        private const val TIMEOUT_MS = 8_000L
        private const val KEEP_RECENT_SCREENSHOTS = 4

        /** Set by [CasperCaptureActivity]; called once with the saved image, or null if it failed. */
        @Volatile
        var listener: ((Uri?) -> Unit)? = null
    }
}
