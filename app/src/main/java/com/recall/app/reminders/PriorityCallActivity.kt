package com.recall.app.reminders

import android.media.AudioAttributes
import android.media.AudioManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import com.recall.app.RecallApplication
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallOnAccent
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallTheme
import com.recall.app.ui.util.formatReminderFull
import kotlinx.coroutines.delay
import java.util.Locale

private enum class CallPhase { Ringing, Active }

/**
 * Priority reminder shown as a mock incoming call. Ringing: Answer / Decline over the lock screen. Answer: the ring stops,
 * the phone's own text-to-speech reads the reminder aloud, and the call ends itself a few seconds after it finishes.
 * Nothing here uses the phone network. The ring itself belongs to the notification (see [ReminderNotifications]),
 * so cancelling that notification is what silences it, exactly as for the plain alarm screen.
 */
class PriorityCallActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var reminderId = -1L
    private var callTitle by mutableStateOf("Reminder")
    private var callNote by mutableStateOf<String?>(null)
    private var callAt by mutableStateOf(0L)
    private var phase by mutableStateOf(CallPhase.Ringing)
    private var speaking by mutableStateOf(false)
    private var spokenDone by mutableStateOf(false)
    private var speechUnavailable by mutableStateOf(false)
    private var declineOpen by mutableStateOf(false)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speakWhenReady = false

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
        // Hardware volume keys change the alarm volume, which is the stream the ring and the spoken reminder use.
        volumeControlStream = AudioManager.STREAM_ALARM

        readCall(intent)

        // Back while ringing is a decline (which asks when to remind again); during the call it ends it.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = if (phase == CallPhase.Ringing) askDecline() else decline()
        })

        setContent {
            RecallTheme {
                CallContent(
                    title = callTitle,
                    note = callNote,
                    scheduledAt = callAt,
                    phase = phase,
                    speaking = speaking,
                    spokenDone = spokenDone,
                    speechUnavailable = speechUnavailable,
                    declineOpen = declineOpen,
                    onAnswer = { answer() },
                    onDecline = { if (phase == CallPhase.Ringing) askDecline() else decline() },
                    onRemindLater = { delay -> snooze(delay) },
                    onDeclineForGood = { decline() },
                    onMissed = { missed() },
                    onSpeechFinished = { complete() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A second priority reminder arrived while this one is open: show the new one from the start.
        stopSpeech()
        readCall(intent)
    }

    private fun readCall(intent: Intent) {
        reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        ReminderRinger.showingId = reminderId
        ReminderRinger.lastShownAt = System.currentTimeMillis()
        // No notification was posted for this call, so this screen provides the ring.
        if (intent.getBooleanExtra(ReminderNotifications.EXTRA_SELF_RING, false)) ReminderRinger.start(this, call = true) else ReminderRinger.stop()
        callTitle = intent.getStringExtra(HighPriorityReminderActivity.EXTRA_TITLE).orEmpty().ifBlank { "Reminder" }
        callNote = intent.getStringExtra(HighPriorityReminderActivity.EXTRA_NOTE)?.takeIf { it.isNotBlank() }
        callAt = intent.getLongExtra(HighPriorityReminderActivity.EXTRA_SCHEDULED_AT, 0L)
        phase = CallPhase.Ringing
        speaking = false
        spokenDone = false
        speechUnavailable = false
        declineOpen = false
        // The notification's Decline opens the same "remind me later" window.
        if (intent.getBooleanExtra(EXTRA_ASK_DECLINE, false)) askDecline()
        // The notification's Answer button opens this screen already answered.
        if (intent.getBooleanExtra(EXTRA_AUTO_ANSWER, false)) answer()
    }

    // ----- call actions -----

    private fun stopRinging() {
        ReminderRinger.stop()
        if (reminderId >= 0L) NotificationManagerCompat.from(this).cancel(ReminderScheduler.requestCode(reminderId))
    }

    private fun answer() {
        if (phase == CallPhase.Active) return
        phase = CallPhase.Active
        stopRinging() // silences the ring and the vibration
        startSpeech()
    }

    /** Decline was tapped: silence the ring and let the person choose when to be reminded again. */
    private fun askDecline() {
        if (phase != CallPhase.Ringing) return
        stopRinging()
        declineOpen = true
    }

    /** The reminder was read out: mark it complete, then hang up. */
    private fun complete() {
        val id = reminderId
        if (id >= 0L) {
            val app = applicationContext as? RecallApplication
            // appScope outlives this screen, which closes right away.
            app?.appScope?.launch { runCatching { app.reminderRepository.markCompleted(id) } }
        }
        decline()
    }

    /** Hang up or decline: stop everything. The reminder already fired and stays as it was. */
    private fun decline() {
        stopRinging()
        stopSpeech()
        finishAndRemoveTask()
    }

    private fun snooze(delayMillis: Long) {
        stopSpeech()
        // ReminderSnooze.schedule also clears the notification, which stops the ring.
        if (reminderId >= 0L) runCatching { ReminderSnooze.schedule(this, reminderId, delayMillis) }.onFailure { stopRinging() }
        finishAndRemoveTask()
    }

    /** Nobody answered: stop ringing and leave a quiet notification so the reminder is not lost. */
    private fun missed() {
        stopRinging()
        if (reminderId >= 0L) ReminderNotifications.showMissedCall(this, reminderId, callTitle, callNote)
        finishAndRemoveTask()
    }

    // ----- speech -----

    private fun startSpeech() {
        spokenDone = false
        val engine = tts
        if (engine == null) {
            speakWhenReady = true
            tts = TextToSpeech(applicationContext, this)
        } else if (ttsReady) speak(engine) else speakWhenReady = true
    }

    override fun onInit(status: Int) {
        val engine = tts
        if (status != TextToSpeech.SUCCESS || engine == null) {
            // No speech engine on this phone: the text stays on screen and the call still ends cleanly.
            runOnUiThread { speechUnavailable = true; spokenDone = true }
            return
        }
        ttsReady = true
        engine.setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
        )
        // Use the phone's language when its voice is installed; otherwise the engine keeps its own default voice.
        runCatching { engine.setLanguage(Locale.getDefault()) }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { runOnUiThread { speaking = true } }
            override fun onDone(utteranceId: String?) { if (utteranceId == LAST_UTTERANCE) finishSpeaking() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finishSpeaking() }
        })
        if (speakWhenReady) { speakWhenReady = false; speak(engine) }
    }

    private fun finishSpeaking() = runOnUiThread { speaking = false; spokenDone = true }

    private fun speak(engine: TextToSpeech) {
        val cleanNote = callNote?.replace("[ALARM]", "")?.replace("[LOCATION]", "")?.trim()?.takeIf { it.isNotBlank() }
        val lines = buildList {
            add("Reminder from Echo.")
            add(callTitle)
            cleanNote?.let { add(it) }
            add("Once more. $callTitle")
        }
        lines.forEachIndexed { index, text ->
            val id = if (index == lines.lastIndex) LAST_UTTERANCE else "line$index"
            engine.speak(text, TextToSpeech.QUEUE_ADD, null, id)
            if (index < lines.lastIndex) engine.playSilentUtterance(350L, TextToSpeech.QUEUE_ADD, "gap$index")
        }
    }

    private fun stopSpeech() {
        speakWhenReady = false
        runCatching { tts?.stop() }
        speaking = false
    }

    override fun onDestroy() {
        ReminderRinger.stop()
        ReminderRinger.showingId = -1L
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_AUTO_ANSWER = "com.recall.app.extra.CALL_AUTO_ANSWER"
        const val EXTRA_ASK_DECLINE = "com.recall.app.extra.CALL_ASK_DECLINE"
        private const val LAST_UTTERANCE = "last"
        /** How long the phone rings before the call counts as missed. */
        const val RING_MILLIS = 60_000L
    }
}

private fun formatElapsed(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

private val DeclineChoices = listOf("In 10 minutes" to 10L * 60_000L, "In 30 minutes" to 30L * 60_000L, "In 1 hour" to 60L * 60_000L)

@Composable
private fun CallContent(
    title: String,
    note: String?,
    scheduledAt: Long,
    phase: CallPhase,
    speaking: Boolean,
    spokenDone: Boolean,
    speechUnavailable: Boolean,
    declineOpen: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onRemindLater: (Long) -> Unit,
    onDeclineForGood: () -> Unit,
    onMissed: () -> Unit,
    onSpeechFinished: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ringing = phase == CallPhase.Ringing
    val scope = rememberCoroutineScope()

    // Leaving: the whole screen eases down and fades before the call really ends, so nothing snaps shut.
    val exit = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    fun leave(action: () -> Unit) {
        if (leaving) return
        leaving = true
        scope.launch { exit.animateTo(1f, tween(320, easing = FastOutSlowInEasing)); action() }
    }

    // Unanswered for a minute: counts as missed. Paused while the decline window is open; restarts if a new reminder replaces this one.
    LaunchedEffect(phase, title, declineOpen) { if (ringing && !declineOpen) { delay(PriorityCallActivity.RING_MILLIS); onMissed() } }
    // After the message has been read, hold the call for a moment and then hang up on its own.
    LaunchedEffect(spokenDone) { if (spokenDone && !ringing) { delay(if (speechUnavailable) 6000 else 4000); leave(onSpeechFinished) } }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(phase) { seconds = 0; if (!ringing) while (true) { delay(1000); seconds += 1 } }

    val infinite = rememberInfiniteTransition(label = "call")
    val ringPhase by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "ring")
    val pulse by infinite.animateFloat(1f, 1.08f, infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val breathe by infinite.animateFloat(0.55f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val shake by infinite.animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = 1800
                0f at 0; -14f at 120; 14f at 240; -10f at 360; 10f at 480; -5f at 600; 5f at 720; 0f at 840; 0f at 1800
            },
            RepeatMode.Restart,
        ),
        label = "shake",
    )
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    // The avatar settles with a small spring when the call is answered; the ripples fade out as it connects.
    val avatarScale by animateFloatAsState(if (ringing) 1f else 0.94f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "avatar")
    val rippleAlpha by animateFloatAsState(if (ringing) 1f else 0f, tween(500), label = "ripples")
    val glow by animateFloatAsState(if (ringing) 0.16f else 0.10f, tween(700), label = "glow")

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.background, colors.surface.copy(alpha = .55f).compositeOver(colors.background), colors.background)))
            .graphicsLayer { alpha = 1f - exit.value; translationY = exit.value * 56.dp.toPx() }
            .systemBarsPadding(),
    ) {
        // Soft glow behind the avatar that breathes while ringing.
        Box(
            Modifier.align(Alignment.Center).offset(y = (-90).dp).size(340.dp)
                .graphicsLayer { alpha = glow * (if (ringing) breathe else 1f) / 0.16f }
                .background(Brush.radialGradient(listOf(colors.primary.copy(alpha = .22f), Color.Transparent)), CircleShape),
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Crossfade(targetState = ringing, animationSpec = tween(400), label = "status") { r ->
                Text(
                    if (r) "ECHO  ·  INCOMING REMINDER" else "ECHO  ·  " + formatElapsed(seconds),
                    color = colors.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp,
                )
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .graphicsLayer { translationY = (1f - enter.value) * 24.dp.toPx(); alpha = enter.value },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(128.dp).scale(avatarScale), contentAlignment = Alignment.Center) {
                    for (k in 0..2) {
                        val p = (ringPhase + k / 3f) % 1f
                        Box(
                            Modifier.matchParentSize()
                                .graphicsLayer { val sc = 1f + 1.0f * p; scaleX = sc; scaleY = sc; alpha = 0.5f * (1f - p) * rippleAlpha }
                                .border(2.dp, colors.primary, CircleShape),
                        )
                    }
                    Box(
                        Modifier.matchParentSize().clip(CircleShape)
                            .background(Brush.linearGradient(listOf(colors.primary.copy(alpha = .26f), colors.primary.copy(alpha = .10f))))
                            .border(1.dp, colors.primary.copy(alpha = .35f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Crossfade(targetState = ringing, animationSpec = tween(450), label = "avatar-content") { r ->
                            if (r) {
                                Icon(
                                    Icons.Outlined.Alarm, null, tint = colors.primary,
                                    modifier = Modifier.size(58.dp).graphicsLayer { rotationZ = shake; transformOrigin = TransformOrigin(0.5f, 0.12f) },
                                )
                            } else SpeakingBars(active = speaking, color = colors.primary)
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text("Echo", color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleMedium, letterSpacing = 1.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    title, color = colors.onBackground, fontSize = 30.sp, lineHeight = 36.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                )
                if (scheduledAt > 0L) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        formatReminderFull(scheduledAt), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.onSurface.copy(alpha = .07f)).padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                if (note != null) {
                    Spacer(Modifier.height(16.dp))
                    Text(note, color = colors.onSurface, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
                Crossfade(targetState = if (ringing) 0 else if (speechUnavailable) 1 else if (spokenDone) 2 else 3, animationSpec = tween(350), label = "caption") { c ->
                    Text(
                        when (c) {
                            0 -> ""
                            1 -> "Voice isn't available on this phone"
                            2 -> "Reminder read  ✓"
                            else -> "Reading your reminder…"
                        },
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 18.dp),
                    )
                }
            }

            Crossfade(targetState = ringing, animationSpec = tween(380), label = "buttons") { r ->
                if (r) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        CallButton("Decline", RecallError, Icons.Filled.CallEnd, onDecline)
                        CallButton("Answer", RecallSuccess, Icons.Filled.Call, onAnswer, modifier = Modifier.scale(pulse))
                    }
                } else {
                    CallButton("End", RecallError, Icons.Filled.CallEnd, { leave(onDecline) })
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (declineOpen && !leaving) {
            DeclineSheet(
                onChoose = { millis -> leave { onRemindLater(millis) } },
                onNever = { leave(onDeclineForGood) },
            )
        }
    }
}

/** "Remind me again?" window: scales and fades in, one tap on a delay closes the call and re-rings after that time. */
@Composable
private fun DeclineSheet(onChoose: (Long) -> Unit, onNever: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }
    Dialog(onDismissRequest = onNever, properties = DialogProperties(dismissOnClickOutside = false)) {
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer { val sc = 0.9f + 0.1f * appear.value; scaleX = sc; scaleY = sc; alpha = appear.value.coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(28.dp)).background(colors.surface).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Remind me again?", color = colors.onSurface, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Echo will call you back.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            DeclineChoices.forEachIndexed { index, (label, millis) ->
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                val press by animateFloatAsState(if (pressed) 0.97f else 1f, tween(100), label = "press")
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).scale(press)
                        .graphicsLayer { alpha = ((appear.value * 1.4f) - index * 0.15f).coerceIn(0f, 1f) }
                        .clip(RoundedCornerShape(16.dp)).background(colors.onSurface.copy(alpha = .07f))
                        .clickable(interactionSource = source, indication = null) { onChoose(millis) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Schedule, null, tint = colors.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(label, color = colors.onSurface, style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onNever) { Text("Don't remind me", color = colors.onSurfaceVariant) }
        }
    }
}

@Composable
private fun CallButton(label: String, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.88f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier.size(76.dp).scale(press)
                .graphicsLayer { shadowElevation = 12.dp.toPx(); shape = CircleShape; clip = false; ambientShadowColor = color; spotShadowColor = color }
                .clip(CircleShape).background(color)
                .clickable(interactionSource = source, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, Modifier.size(34.dp), tint = RecallOnAccent) }
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
    }
}

/** Five bars that bounce while the phone is speaking and sit low while it is not. */
@Composable
private fun SpeakingBars(active: Boolean, color: Color) {
    val infinite = rememberInfiniteTransition(label = "bars")
    Row(Modifier.height(52.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(520, 700, 600, 820, 560).forEach { millis ->
            val level by infinite.animateFloat(0.2f, 1f, infiniteRepeatable(tween(millis, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bar")
            val target by animateFloatAsState(if (active) level else 0.2f, tween(250), label = "bar-target")
            Box(Modifier.width(6.dp).height((52 * target).dp).clip(CircleShape).background(color))
        }
    }
}
