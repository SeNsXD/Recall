package com.recall.app.experimental.echowake

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.recall.app.MainActivity
import com.recall.app.R
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground microphone monitoring service for Echo Wake.
 *
 * Runs exclusively in Recall X (experimental).
 * Captures audio via AudioRecord at 16 kHz mono and streams it into [ClapDetector].
 * When a double-clap is detected, the service temporarily turns on the display and
 * launches [EchoWakeActivity] (or posts a full-screen heads-up intent fallback).
 *
 * Privacy and Resource Safeguards:
 * - Audio is never persisted to disk or streamed to any network.
 * - Audio capture pauses immediately when Echo opens, allowing SpeechRecognizer
 *   exclusive microphone access.
 * - Immediately terminates and releases microphone resources when disabled or when
 *   permissions are revoked.
 */
class EchoWakeService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var audioRecord: AudioRecord? = null
    private val isRecording = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)

    private lateinit var preferences: EchoWakePreferences
    private lateinit var clapDetector: ClapDetector

    override fun onCreate() {
        super.onCreate()
        preferences = EchoWakePreferences(this)

        clapDetector = ClapDetector(
            sensitivity = preferences.sensitivity.value,
            detectionWindowMs = preferences.detectionWindowMs.value,
            cooldownMs = preferences.cooldownMs.value,
            onDoubleClapDetected = { handleDoubleClap() }
        )

        // Observe preference changes while running
        serviceScope.launch {
            preferences.sensitivity.collect { sens ->
                clapDetector.sensitivity = sens
            }
        }
        serviceScope.launch {
            preferences.detectionWindowMs.collect { windowMs ->
                clapDetector.detectionWindowMs = windowMs
            }
        }
        serviceScope.launch {
            preferences.cooldownMs.collect { cooldown ->
                clapDetector.cooldownMs = cooldown
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        if (action == ACTION_STOP) {
            preferences.setEnabled(false)
            stopForegroundService()
            return START_NOT_STICKY
        } else if (action == ACTION_PAUSE) {
            pauseAudioCapture()
            return START_STICKY
        } else if (action == ACTION_RESUME) {
            resumeAudioCapture()
            return START_STICKY
        }

        if (!preferences.isEnabled()) {
            stopForegroundService()
            return START_NOT_STICKY
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopForegroundService()
            return START_NOT_STICKY
        }

        startInForeground()
        startAudioCapture()

        return START_STICKY
    }

    private fun startInForeground() {
        createNotificationChannels()

        val stopIntent = Intent(this, EchoWakeReceiver::class.java).apply {
            this.action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            102,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_echo_sparkle)
            .setContentTitle("Echo Wake active")
            .setContentText("Listening for double clap to wake Echo")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID_MONITORING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID_MONITORING, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudioCapture() {
        if (isRecording.getAndSet(true)) return

        serviceScope.launch {
            val minBufSize = AudioRecord.getMinBufferSize(
                ClapDetector.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(minBufSize, 1024)

            try {
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    ClapDetector.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )

                if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                    stopForegroundService()
                    return@launch
                }

                audioRecord?.startRecording()
                val audioBuffer = ShortArray(ClapDetector.FRAME_SIZE)

                while (isRecording.get() && isActive) {
                    if (isPaused.get()) {
                        delay(100L)
                        continue
                    }

                    val record = audioRecord ?: break
                    val readCount = record.read(audioBuffer, 0, audioBuffer.size)
                    if (readCount > 0 && !isPaused.get()) {
                        clapDetector.processSamples(audioBuffer, readCount)
                    } else if (readCount < 0) {
                        delay(50L)
                    }
                }
            } catch (_: Exception) {
                // If microphone access is interrupted or revoked, exit safely
            } finally {
                releaseAudioRecord()
            }
        }
    }

    private fun pauseAudioCapture() {
        isPaused.set(true)
        isRecording.set(false)
        releaseAudioRecord()
    }

    private fun resumeAudioCapture() {
        isPaused.set(false)
        clapDetector.reset()
        startAudioCapture()
    }

    private fun handleDoubleClap() {
        // 1. Fully release microphone hardware so EchoWakeActivity can immediately capture speech
        pauseAudioCapture()

        // 2. Wake the display using supported PowerManager API
        wakeDisplay()

        // 3. Launch Echo Wake floating activity
        val wakeIntent = Intent(this, EchoWakeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        try {
            startActivity(wakeIntent)
        } catch (_: Exception) {
            // If background activity launch is restricted by OS, fallback to full-screen intent
        }

        // 4. Always post a high-priority heads-up notification with FullScreenIntent as compliant fallback
        postWakeNotification(wakeIntent)
    }

    @Suppress("DEPRECATION")
    private fun wakeDisplay() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val wakeLock = powerManager.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "recall:echowake_display"
        )
        wakeLock.acquire(3000L) // Auto-releases after 3 seconds
    }

    private fun postWakeNotification(wakeIntent: Intent) {
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            103,
            wakeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_WAKE)
            .setSmallIcon(R.drawable.ic_echo_sparkle)
            .setContentTitle("Echo Wake")
            .setContentText("Double clap recognized. Tap to speak to Echo.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.notify(NOTIFICATION_ID_WAKE, notification)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val monitoringChannel = NotificationChannel(
                CHANNEL_MONITORING,
                "Echo Wake Background Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows an ongoing status while Echo Wake listens for hands-free double claps."
                setShowBadge(false)
            }

            val wakeChannel = NotificationChannel(
                CHANNEL_WAKE,
                "Echo Wake Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies and displays the floating Echo hands-free interface upon double-clap."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            nm.createNotificationChannel(monitoringChannel)
            nm.createNotificationChannel(wakeChannel)
        }
    }

    private fun releaseAudioRecord() {
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
        try {
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
    }

    private fun stopForegroundService() {
        isRecording.set(false)
        releaseAudioRecord()
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopForegroundService()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_MONITORING = "echo_wake_monitoring_channel"
        const val CHANNEL_WAKE = "echo_wake_alert_channel"
        const val NOTIFICATION_ID_MONITORING = 4001
        const val NOTIFICATION_ID_WAKE = 4002

        const val ACTION_STOP = "com.recall.app.experimental.echowake.ACTION_STOP"
        const val ACTION_PAUSE = "com.recall.app.experimental.echowake.ACTION_PAUSE"
        const val ACTION_RESUME = "com.recall.app.experimental.echowake.ACTION_RESUME"

        fun start(context: Context) {
            val intent = Intent(context, EchoWakeService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, EchoWakeService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun pauseMonitoring(context: Context) {
            val intent = Intent(context, EchoWakeService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun resumeMonitoring(context: Context) {
            val intent = Intent(context, EchoWakeService::class.java).apply {
                action = ACTION_RESUME
            }
            context.startService(intent)
        }
    }
}
