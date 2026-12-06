package com.recall.app.reminders

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.recall.app.ui.theme.RecallTheme
import com.recall.app.ui.util.formatReminderFull

/**
 * The full-screen, alarm-like screen for a High priority reminder. It opens over the lock screen and wakes the display.
 * The sound belongs to the notification (see [ReminderNotifications]); Dismiss and Snooze both cancel it.
 */
class HighPriorityReminderActivity : ComponentActivity() {
    private var reminderId = -1L
    private var reminderTitle by mutableStateOf("")
    private var reminderNote by mutableStateOf<String?>(null)
    private var scheduledAt by mutableStateOf(0L)

    private val autoStopRunnable = Runnable { ReminderRinger.stop() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        updateFromIntent(intent)

        // Back means "I've seen it": stop the alarm instead of leaving it ringing behind the screen.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = dismiss()
        })

        setContent {
            RecallTheme {
                HighPriorityAlarmContent(
                    title = reminderTitle,
                    scheduledAt = scheduledAt,
                    note = reminderNote,
                    onDismiss = { dismiss() },
                    onSnooze = { snooze() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A second priority reminder arrived while this one is open: update to show the new one
        updateFromIntent(intent)
    }

    private fun updateFromIntent(intent: Intent) {
        reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        ReminderRinger.showingId = reminderId
        ReminderRinger.lastShownAt = System.currentTimeMillis()
        window.decorView.removeCallbacks(autoStopRunnable)
        ReminderRinger.stop()
        // No notification was posted for this alarm, so this screen provides the sound (stopped after five minutes at most).
        if (intent.getBooleanExtra(ReminderNotifications.EXTRA_SELF_RING, false)) {
            ReminderRinger.start(this, call = false)
            window.decorView.postDelayed(autoStopRunnable, 5L * 60L * 1000L)
        }
        reminderTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Reminder" }
        reminderNote = intent.getStringExtra(EXTRA_NOTE)?.takeIf { it.isNotBlank() }
        scheduledAt = intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L)
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(autoStopRunnable)
        ReminderRinger.stop()
        ReminderRinger.showingId = -1L
        super.onDestroy()
    }

    private fun stopAlarm() {
        window.decorView.removeCallbacks(autoStopRunnable)
        ReminderRinger.stop()
        if (reminderId >= 0L) NotificationManagerCompat.from(this).cancel(ReminderScheduler.requestCode(reminderId))
    }

    private fun dismiss() {
        stopAlarm()
        finishAndRemoveTask()
    }

    private fun snooze() {
        // ReminderSnooze.schedule also clears the notification, which stops the sound.
        if (reminderId >= 0L) runCatching { ReminderSnooze.schedule(this, reminderId) }.onFailure { stopAlarm() }
        finishAndRemoveTask()
    }

    companion object {
        const val EXTRA_TITLE = "com.recall.app.extra.ALARM_TITLE"
        const val EXTRA_NOTE = "com.recall.app.extra.ALARM_NOTE"
        const val EXTRA_SCHEDULED_AT = "com.recall.app.extra.ALARM_SCHEDULED_AT"
    }
}

/**
 * Animated body of the screen: pulsing rings and a shaking alarm icon, with the text and buttons rising in.
 * Presentation only: Dismiss / Snooze behaviour stays in [HighPriorityReminderActivity].
 */
@Composable
private fun HighPriorityAlarmContent(
    title: String,
    scheduledAt: Long,
    note: String?,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val infinite = rememberInfiniteTransition(label = "alarm")
    // Three rings share one 2.4 s cycle, each offset by a third of it.
    val ringPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "ringPhase",
    )
    // Quick shake, then a rest, repeating every 1.8 s.
    val shakeAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1800
                0f at 0
                -16f at 144
                16f at 288
                -12f at 432
                12f at 576
                -6f at 720
                6f at 864
                0f at 990
                0f at 1800
            },
            RepeatMode.Restart,
        ),
        label = "shake",
    )
    // Staggered entry: title, time, note, then the two buttons.
    val titleIn = remember { Animatable(0f) }
    val timeIn = remember { Animatable(0f) }
    val noteIn = remember { Animatable(0f) }
    val dismissIn = remember { Animatable(0f) }
    val snoozeIn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { delay(150); titleIn.animateTo(1f, tween(600)) }
        launch { delay(300); timeIn.animateTo(1f, tween(600)) }
        launch { delay(450); noteIn.animateTo(1f, tween(600)) }
        launch { delay(600); dismissIn.animateTo(1f, tween(550)) }
        launch { delay(720); snoozeIn.animateTo(1f, tween(550)) }
    }
    fun Modifier.rise(progress: Animatable<Float, *>): Modifier = this
        .graphicsLayer { translationY = (1f - progress.value) * 22.dp.toPx() }
        .alpha(progress.value)

    Box(Modifier.fillMaxSize().background(colors.background).systemBarsPadding()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("HIGH PRIORITY REMINDER", color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                    for (k in 0..2) {
                        val phase = (ringPhase + k / 3f) % 1f
                        Box(
                            Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    val scale = 1f + 1.4f * phase
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = 0.55f * (1f - phase)
                                }
                                .border(2.dp, colors.primary, CircleShape),
                        )
                    }
                    Box(Modifier.matchParentSize().clip(CircleShape).background(colors.primary.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.Alarm, null, tint = colors.primary,
                            modifier = Modifier.size(52.dp).graphicsLayer {
                                rotationZ = shakeAngle
                                transformOrigin = TransformOrigin(0.5f, 0.12f)
                            },
                        )
                    }
                }
                Spacer(Modifier.height(34.dp))
                Text(
                    title, color = colors.onBackground, fontSize = 32.sp, lineHeight = 38.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.rise(titleIn),
                )
                if (scheduledAt > 0L) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        formatReminderFull(scheduledAt), color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                        modifier = Modifier.rise(timeIn),
                    )
                }
                val cleanNote = note?.replace("[ALARM]", "")?.replace("[LOCATION]", "")?.trim()?.takeIf { it.isNotBlank() }
                if (cleanNote != null) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        cleanNote, color = colors.onSurface, style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center, modifier = Modifier.rise(noteIn),
                    )
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(60.dp).rise(dismissIn),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
            ) { Text("Dismiss", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onSnooze,
                modifier = Modifier.fillMaxWidth().height(56.dp).rise(snoozeIn),
                shape = RoundedCornerShape(18.dp),
            ) { Text("Snooze 10 min", fontSize = 16.sp) }
        }
    }
}