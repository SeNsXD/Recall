package com.recall.app.reminders

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Rings and vibrates from the full-screen reminder screen itself, for when that screen opens while the phone is in use.
 * In that case no notification is posted (it would only add a banner on top of the screen), so the screen owns the sound.
 * On a locked or sleeping phone the notification still does the ringing. Also tracks which reminder screen is on show.
 */
internal object ReminderRinger {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    /** Id of the reminder whose full-screen screen is currently open, or -1. */
    @Volatile var showingId: Long = -1L

    /** When a full-screen reminder screen last opened; lets the notification fallback tell whether it came up. */
    @Volatile var lastShownAt: Long = 0L

    @Synchronized
    fun start(context: Context, call: Boolean) {
        stop()
        val app = context.applicationContext
        runCatching {
            val uri = RingtoneManager.getDefaultUri(if (call) RingtoneManager.TYPE_RINGTONE else RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            RingtoneManager.getRingtone(app, uri)?.let {
                it.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.isLooping = true
                it.play()
                ringtone = it
            }
        }
        runCatching {
            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                app.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION") app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            val pattern = if (call) longArrayOf(0, 900, 700) else longArrayOf(0, 600, 400)
            v?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            vibrator = v
        }
    }

    @Synchronized
    fun stop() {
        runCatching { ringtone?.stop() }
        runCatching { vibrator?.cancel() }
        ringtone = null
        vibrator = null
    }
}
