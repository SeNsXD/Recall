package com.recall.app.reminders

import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import com.recall.app.RecallApplication
import com.recall.app.ui.theme.RecallTheme
import com.recall.app.ui.util.formatClockTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The card that slides up from the bottom when a NORMAL reminder fires (not alarms, not High priority ones).
 * It sits over whatever app is open. "Thanks" marks the reminder done; "Remind me later" offers 10 min, 30 min or 1 hr.
 * Closing it any other way (back, tapping outside) leaves the reminder as it was; a quiet notification stays in the shade.
 * Colours come from [RecallTheme], so the card follows the app theme the person picked.
 */
class ReminderCardActivity : ComponentActivity() {
    private val queue = mutableStateListOf<ReminderCardItem>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enqueue(intent)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finishAndRemoveTask()
        })
        setContent {
            RecallTheme {
                if (queue.isNotEmpty()) {
                    CardHost(
                        item = queue.first(),
                        moreCount = queue.size - 1,
                        onThanks = { thanks() },
                        onLater = { delayMillis -> later(delayMillis) },
                        onClose = { finishAndRemoveTask() },
                        onConfirmDone = { next() },
                        confirmText = { delayMillis -> "Okay, I'll remind you at " + formatClockTime(System.currentTimeMillis() + delayMillis, this@ReminderCardActivity) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        enqueue(intent)
    }

    /** A second reminder that fires while this card is open waits behind the first instead of replacing it. */
    private fun enqueue(intent: Intent) {
        val id = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        if (id < 0L || queue.any { it.id == id }) return
        queue.add(
            ReminderCardItem(
                id = id,
                title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Reminder" },
                note = intent.getStringExtra(EXTRA_NOTE)?.takeIf { it.isNotBlank() },
                shownAt = intent.getLongExtra(EXTRA_SHOWN_AT, System.currentTimeMillis()),
            ),
        )
        lastShownAt = System.currentTimeMillis()
        chime()
    }

    /** One short, normal notification sound. It follows the phone's silent / do-not-disturb settings. */
    private fun chime() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
            RingtoneManager.getRingtone(applicationContext, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                play()
            }
        }
    }

    /** "Thanks": the reminder is done. A repeating one keeps its next occurrence. */
    private fun thanks() {
        val item = queue.firstOrNull() ?: return
        NotificationManagerCompat.from(this).cancel(ReminderScheduler.requestCode(item.id))
        val app = applicationContext as? RecallApplication
        // appScope outlives this screen, which closes right away.
        app?.appScope?.launch { runCatching { app.reminderRepository.markCompleted(item.id) } }
        next()
    }

    /**
     * "Remind me later": moves the reminder to the new time so the Reminders page shows it coming up again, not completed.
     * Returns false if it couldn't be set, so the card can say so.
     */
    private suspend fun later(delayMillis: Long): Boolean {
        val item = queue.firstOrNull() ?: return false
        val app = applicationContext as? RecallApplication ?: return false
        val ok = runCatching { app.reminderRepository.snoozeFromCard(item.id, delayMillis) }.getOrDefault(false)
        if (ok) NotificationManagerCompat.from(this).cancel(ReminderScheduler.requestCode(item.id))
        return ok
    }

    /** Moves on to the next waiting reminder, or closes when there is none. */
    private fun next() {
        if (queue.isNotEmpty()) queue.removeAt(0)
        if (queue.isEmpty()) finishAndRemoveTask()
    }

    companion object {
        const val EXTRA_TITLE = "com.recall.app.extra.CARD_TITLE"
        const val EXTRA_NOTE = "com.recall.app.extra.CARD_NOTE"
        const val EXTRA_SHOWN_AT = "com.recall.app.extra.CARD_SHOWN_AT"

        /** When a card last came up; lets the notification fallback tell whether it showed. */
        @Volatile var lastShownAt: Long = 0L
    }
}

/** One reminder waiting on the card. */
internal data class ReminderCardItem(val id: Long, val title: String, val note: String?, val shownAt: Long)

private enum class CardPhase { Card, Later, Confirm }

/** Number, unit, delay in milliseconds. */
private val LaterChoices = listOf(
    Triple("10", "min", 10L * 60_000L),
    Triple("30", "min", 30L * 60_000L),
    Triple("1", "hr", 60L * 60_000L),
)

/** A rounded button that shrinks slightly while pressed. */
@Composable
private fun PressablePill(
    onClick: () -> Unit,
    modifier: Modifier,
    container: Color,
    border: Color? = null,
    shape: Shape = CircleShape,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pillScale",
    )
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(container)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun CardHost(
    item: ReminderCardItem,
    moreCount: Int,
    onThanks: () -> Unit,
    onLater: suspend (Long) -> Boolean,
    onClose: () -> Unit,
    onConfirmDone: () -> Unit,
    confirmText: (Long) -> String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    var phase by remember(item.id) { mutableStateOf(CardPhase.Card) }
    var cardVisible by remember(item.id) { mutableStateOf(false) }
    var message by remember(item.id) { mutableStateOf("") }
    var busy by remember(item.id) { mutableStateOf(false) }
    var confirmFinished by remember(item.id) { mutableStateOf(false) }
    // Guards against closing twice (swipe away, then the timer).
    val finishConfirm = {
        if (!confirmFinished) {
            confirmFinished = true
            onConfirmDone()
        }
    }

    LaunchedEffect(item.id) { cardVisible = true }
    LaunchedEffect(phase, item.id) {
        if (phase == CardPhase.Confirm) {
            cardVisible = false
            delay(2600)
            finishConfirm()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.scrim.copy(alpha = if (phase == CardPhase.Confirm) 0.12f else 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (phase != CardPhase.Confirm) onClose()
            },
    ) {
        AnimatedVisibility(
            visible = cardVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(160)),
        ) {
            val cardShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outline, cardShape)
                    // Swallows taps so touching the card itself never closes it.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp)
                    .padding(top = 12.dp, bottom = 22.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(colors.onSurfaceVariant.copy(alpha = 0.35f)),
                )
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(colors.primary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Alarm, null, tint = colors.primary, modifier = Modifier.size(26.dp)) }
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("REMINDER", color = colors.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                        Text("Now \u00B7 " + formatClockTime(item.shownAt, context), color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                    if (moreCount > 0) Text("+$moreCount more", color = colors.onSurfaceVariant, fontSize = 13.sp)
                }
                Spacer(Modifier.height(14.dp))
                Text(item.title, color = colors.onSurface, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
                if (item.note != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(item.note, color = colors.onSurfaceVariant, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(22.dp))

                // Once "Remind me later" is chosen the card keeps showing the time choices while it slides away.
                val shown = if (phase == CardPhase.Card) CardPhase.Card else CardPhase.Later
                AnimatedContent(
                    targetState = shown,
                    modifier = Modifier.fillMaxWidth(),
                    transitionSpec = {
                        val forward = targetState == CardPhase.Later
                        (fadeIn(tween(240, delayMillis = 110)) + slideInHorizontally(tween(300)) { if (forward) it / 6 else -it / 6 }) togetherWith
                            (fadeOut(tween(100)) + slideOutHorizontally(tween(220)) { if (forward) -it / 6 else it / 6 }) using
                            SizeTransform(clip = false) { _, _ -> tween(300) }
                    },
                    label = "cardPhase",
                ) { p ->
                    if (p == CardPhase.Later) {
                        Column(Modifier.fillMaxWidth()) {
                            Text("Remind me again in", color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(14.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                for ((number, unit, millis) in LaterChoices) {
                                    PressablePill(
                                        onClick = {
                                            if (!busy) {
                                                busy = true
                                                scope.launch {
                                                    val ok = onLater(millis)
                                                    message = if (ok) confirmText(millis) else "Couldn't set that. It's still in your notifications."
                                                    phase = CardPhase.Confirm
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(72.dp),
                                        container = colors.primary.copy(alpha = 0.12f),
                                        border = colors.primary.copy(alpha = 0.40f),
                                        shape = RoundedCornerShape(22.dp),
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(number, color = colors.onSurface, fontSize = 26.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
                                            Text(unit, color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = { if (!busy) phase = CardPhase.Card }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Back", color = colors.onSurfaceVariant, fontSize = 14.sp)
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PressablePill(
                                onClick = { phase = CardPhase.Later },
                                modifier = Modifier.weight(1.2f).height(56.dp),
                                container = colors.surfaceContainerHighest,
                                border = colors.outline,
                            ) {
                                Text("Remind me later", color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                            PressablePill(
                                onClick = onThanks,
                                modifier = Modifier.weight(1f).height(56.dp),
                                container = colors.primary,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Check, null, tint = colors.onPrimary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Thanks", color = colors.onPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // The confirmation: swipe it sideways to dismiss, or it goes by itself.
        AnimatedVisibility(
            visible = phase == CardPhase.Confirm,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(280)) { it / 2 } + fadeIn(tween(220)),
            exit = fadeOut(tween(200)),
        ) {
            val offsetX = remember { Animatable(0f) }
            val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .graphicsLayer { alpha = (1f - abs(offsetX.value) / widthPx * 1.4f).coerceIn(0f, 1f) }
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta -> scope.launch { offsetX.snapTo(offsetX.value + delta) } },
                        onDragStopped = { velocity ->
                            if (abs(offsetX.value) > widthPx * 0.25f || abs(velocity) > 1500f) {
                                val toRight = if (abs(velocity) > 1500f) velocity > 0f else offsetX.value > 0f
                                offsetX.animateTo(if (toRight) widthPx else -widthPx, tween(180))
                                finishConfirm()
                            } else {
                                offsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                            }
                        },
                    )
                    .clip(RoundedCornerShape(26.dp))
                    .background(colors.surfaceContainerHigh)
                    .border(1.dp, colors.outline, RoundedCornerShape(26.dp))
                    .padding(vertical = 16.dp, horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) { Text(message, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
        }
    }
}
