package com.recall.app.floating

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.recall.app.R
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallTheme
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs

/**
 * Records the screen (or a cropped area) to a private MP4 video cache file with MediaProjection.
 * While recording, shows a floating corner widget with a pulsing red indicator, running timer,
 * and "Done" button.
 */
class CasperRecordService : Service() {

    private var projection: MediaProjection? = null
    private var recorder: MediaRecorder? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var cropRenderer: VideoAreaCropRenderer? = null
    private var outputFile: File? = null

    private var windowManager: WindowManager? = null
    private var timerOverlayView: FrameLayout? = null
    private var areaHighlightView: View? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null

    private val handler = Handler(Looper.getMainLooper())
    private var stopping = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val cropArray = intent.getIntArrayExtra(EXTRA_CROP)?.takeIf { it.size == 4 }

                if (resultCode == Activity.RESULT_CANCELED || data == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startRecording(resultCode, data, cropArray)
            }
            ACTION_STOP -> stopRecordingAndShowResult()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(resultCode: Int, data: Intent, cropArray: IntArray?) {
        startForegroundSafely()

        val manager = getSystemService(MediaProjectionManager::class.java)
        val mediaProjection = manager.getMediaProjection(resultCode, data)
        if (mediaProjection == null) {
            Toast.makeText(this, "Screen capture permission not granted", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }
        projection = mediaProjection

        mediaProjection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    handler.post { stopRecordingAndShowResult() }
                }
            },
            handler
        )

        val wm = getSystemService(WindowManager::class.java)
        windowManager = wm
        val bounds = wm.currentWindowMetrics.bounds
        val screenWidth = bounds.width()
        val screenHeight = bounds.height()
        val density = resources.displayMetrics.densityDpi

        val cropRect = cropArray?.let {
            val l = it[0].coerceIn(0, screenWidth - 1)
            val t = it[1].coerceIn(0, screenHeight - 1)
            val r = it[2].coerceIn(l + 1, screenWidth)
            val b = it[3].coerceIn(t + 1, screenHeight)
            Rect(l, t, r, b)
        }

        val videoWidth: Int
        val videoHeight: Int

        if (cropRect != null) {
            videoWidth = (((cropRect.width() / 16) * 16).coerceAtLeast(160))
            videoHeight = (((cropRect.height() / 16) * 16).coerceAtLeast(160))
        } else {
            videoWidth = (screenWidth / 2) * 2
            videoHeight = (screenHeight / 2) * 2
        }

        val dir = File(cacheDir, "recordings").apply { mkdirs() }
        val target = File(dir, "casper_rec_${System.currentTimeMillis()}.mp4")
        outputFile = target

        val mediaRecorder = if (Build.VERSION.SDK_INT >= 31) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            mediaRecorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            mediaRecorder.setVideoSize(videoWidth, videoHeight)
            mediaRecorder.setVideoFrameRate(30)
            mediaRecorder.setVideoEncodingBitRate(8_000_000)
            mediaRecorder.setOutputFile(target.absolutePath)
            mediaRecorder.prepare()

            val display: VirtualDisplay
            if (cropRect != null) {
                val renderer = VideoAreaCropRenderer.createOrNull(
                    screenWidth,
                    screenHeight,
                    cropRect,
                    mediaRecorder.surface
                )
                if (renderer != null) {
                    cropRenderer = renderer
                    display = mediaProjection.createVirtualDisplay(
                        "CasperRecordArea",
                        screenWidth,
                        screenHeight,
                        density,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        renderer.inputSurface,
                        null,
                        handler
                    )
                } else {
                    display = mediaProjection.createVirtualDisplay(
                        "CasperRecordFull",
                        videoWidth,
                        videoHeight,
                        density,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        mediaRecorder.surface,
                        null,
                        handler
                    )
                }
            } else {
                display = mediaProjection.createVirtualDisplay(
                    "CasperRecordFull",
                    videoWidth,
                    videoHeight,
                    density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    mediaRecorder.surface,
                    null,
                    handler
                )
            }

            mediaRecorder.start()
            recorder = mediaRecorder
            virtualDisplay = display

            if (cropRect != null) {
                showAreaHighlightOverlay(cropRect)
            }
            showFloatingTimerOverlay()
        } catch (t: Throwable) {
            android.util.Log.e("CasperRecordService", "Failed to start recording", t)
            Toast.makeText(this, "Couldn't start screen recording", Toast.LENGTH_SHORT).show()
            runCatching { mediaRecorder.release() }
            runCatching { target.delete() }
            runCatching { mediaProjection.stop() }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun showFloatingTimerOverlay() {
        val wm = windowManager ?: return
        val density = resources.displayMetrics.density

        val owner = OverlayLifecycleOwner()
        owner.onCreate()
        owner.onStart()
        owner.onResume()
        lifecycleOwner = owner

        val frame = FrameLayout(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (resources.displayMetrics.widthPixels - (150 * density).toInt()).coerceAtLeast(0)
            y = (48 * density).toInt()
        }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                RecallTheme {
                    RecordingTimerWidget(
                        onDone = { stopRecordingAndShowResult() },
                        onDrag = { dx, dy ->
                            params.x = (params.x + dx.toInt()).coerceAtLeast(0)
                            params.y = (params.y + dy.toInt()).coerceAtLeast(0)
                            runCatching { wm.updateViewLayout(frame, params) }
                        }
                    )
                }
            }
        }
        frame.addView(composeView)

        runCatching { wm.addView(frame, params) }
        timerOverlayView = frame
    }

    private fun showAreaHighlightOverlay(cropRect: Rect) {
        val wm = windowManager ?: return
        val highlight = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(android.graphics.Color.TRANSPARENT)
                setStroke(
                    (3 * resources.displayMetrics.density).toInt(),
                    0xFFFF453A.toInt() // Pulsing red recording highlight
                )
                cornerRadius = 8 * resources.displayMetrics.density
            }
        }
        val params = WindowManager.LayoutParams(
            cropRect.width(),
            cropRect.height(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cropRect.left
            y = cropRect.top
        }
        runCatching { wm.addView(highlight, params) }
        areaHighlightView = highlight
    }

    private fun removeAreaHighlightOverlay() {
        areaHighlightView?.let { v ->
            runCatching { windowManager?.removeViewImmediate(v) }
            areaHighlightView = null
        }
    }

    private fun removeFloatingTimerOverlay() {
        removeAreaHighlightOverlay()
        timerOverlayView?.let { frame ->
            runCatching { windowManager?.removeViewImmediate(frame) }
            timerOverlayView = null
        }
        lifecycleOwner?.let { owner ->
            owner.onPause()
            owner.onStop()
            owner.onDestroy()
            lifecycleOwner = null
        }
    }

    private fun stopRecordingAndShowResult() {
        if (stopping) return
        stopping = true

        removeFloatingTimerOverlay()

        runCatching { recorder?.stop() }
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { cropRenderer?.release() }
        cropRenderer = null

        runCatching { projection?.stop() }
        projection = null

        stopForeground(STOP_FOREGROUND_REMOVE)

        CasperService.setHiddenForCapture(false)
        sendBroadcast(Intent(CasperCaptureActivity.ACTION_CAPTURE_FINISHED).setPackage(packageName))

        val file = outputFile
        if (file != null && file.isFile && file.length() > 0L) {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                file
            )
            val resultIntent = Intent(this, CasperRecordResultActivity::class.java).apply {
                data = uri
                putExtra("video_path", file.absolutePath)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(resultIntent)
        } else {
            Toast.makeText(this, "Recording was empty", Toast.LENGTH_SHORT).show()
        }

        stopSelf()
    }

    private fun startForegroundSafely() {
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, CasperRecordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wq_repeat)
            .setContentTitle("Recording screen")
            .setContentText("Tap Stop or Done to save or share")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Stop", stopIntent)
            .build()

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Echo screen recording", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onDestroy() {
        if (!stopping) {
            stopRecordingAndShowResult()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.recall.app.casper.RECORD_START"
        const val ACTION_STOP = "com.recall.app.casper.RECORD_STOP"
        const val EXTRA_RESULT_CODE = "casper_record_result_code"
        const val EXTRA_RESULT_DATA = "casper_record_result_data"
        const val EXTRA_CROP = "casper_record_crop"

        private const val CHANNEL_ID = "echo_screen_recording"
        private const val NOTIFICATION_ID = 5124
    }
}

/**
 * Floating timer widget displayed in the corner during recording.
 * Features:
 * - Pulsing recording dot
 * - Running mm:ss timer
 * - "Done" button to complete recording
 */
@Composable
private fun RecordingTimerWidget(
    onDone: () -> Unit,
    onDrag: (Float, Float) -> Unit,
) {
    var secondsElapsed by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            secondsElapsed++
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "recDot")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotAlpha"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xF2181A22),
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .padding(4.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Pulsing Red Recording Indicator
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF453A).copy(alpha = dotAlpha))
            )

            // Running Timer (mm:ss)
            val minutes = secondsElapsed / 60
            val seconds = secondsElapsed % 60
            Text(
                text = "%02d:%02d".format(minutes, seconds),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                color = Color.White
            )

            // Divider
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(14.dp)
                    .background(Color(0x33FFFFFF))
            )

            // Stop Symbol Button
            Surface(
                shape = CircleShape,
                color = Color(0xFFFF453A),
                modifier = Modifier
                    .size(26.dp)
                    .clickable(onClick = onDone)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(Color.White, RoundedCornerShape(2.dp))
                    )
                }
            }
        }
    }
}

