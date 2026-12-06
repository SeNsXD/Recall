package com.recall.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.RecallApplication
import com.recall.app.data.ClaudeAccount
import com.recall.app.data.ClaudeAccountPreferences
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt


/**
 * Four numbered slim tiles (Quick Reminders), shown on Today between the top card and Pinned. Draws nothing unless
 * Quick Reminders is switched on (the switch at the top right of Reminders). Tap the title to fold the tiles away
 * for now; the switch in Reminders is the only thing that turns the feature off completely (names and timers are kept).
 */
@Composable
fun ClaudeAccountsSection(now: Long, onMessage: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as RecallApplication
    val prefs = app.claudeAccountPreferences
    val unlocked by prefs.unlocked.collectAsState()
    val minimized by prefs.minimized.collectAsState()
    val accounts by prefs.accounts.collectAsState()
    val scope = rememberCoroutineScope()
    var openSlot by remember { mutableStateOf<Int?>(null) }
    if (!unlocked) return

    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Tap the title to drop the tiles down or fold them away (temporary; they come back next time you open it).
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { prefs.setMinimized(!minimized) }
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Quick Reminder", style = MaterialTheme.typography.labelLarge, color = RecallTextSecondary)
            // Points right when the tiles are folded away, and turns to point down when they are open.
            val arrowTurn by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (minimized) 180f else 270f,
                animationSpec = tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                label = "quickReminderArrow",
            )
            Icon(
                imageVector = Icons.Outlined.ChevronLeft,
                contentDescription = if (minimized) "Show quick reminders" else "Hide quick reminders for now",
                tint = RecallTextSecondary,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = arrowTurn },
            )
        }
        AnimatedVisibility(visible = !minimized) {
            // One line: every tile shares the width equally, so they never wrap.
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { account ->
                    AccountTile(
                        account = account,
                        now = now,
                        onClick = { scope.launch { startTimer(app, account.slot, onMessage) } },
                        onLongClick = { openSlot = account.slot },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    openSlot?.let { slot ->
        val account = accounts.getOrNull(slot - 1) ?: return@let
        AccountTimerDialog(
            account = account,
            now = now,
            onDismiss = { openSlot = null },
            onSave = { name, minutes ->
                if (name.isNotBlank() && name != account.name) prefs.rename(slot, name)
                if (minutes != account.durationMinutes) prefs.setDuration(slot, minutes)
            },
            onClear = { scope.launch { clearTimer(app, slot, onMessage) } },
        )
    }
}

/** A slim tile with curved corners: the number, the name and where the timer stands, all on single lines. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountTile(
    account: ClaudeAccount,
    now: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val endsAt = account.resetsAt
    val running = endsAt != null && endsAt > now
    val ring = if (running) RecallAccent else RecallOutline
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .height(64.dp)
            .clip(shape)
            .background(RecallSurface)
            .border(1.5.dp, ring, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = "Manage ${account.name}",
            )
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            account.name,
            style = MaterialTheme.typography.titleSmall,
            color = RecallTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            when {
                running && endsAt != null -> leftText(endsAt, now)
                endsAt != null -> "Ready"
                else -> "Not started"
            },
            style = MaterialTheme.typography.labelSmall,
            color = RecallTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One-tap timer lengths (minutes). */
private val PRESET_MINUTES = listOf(60, 180, 300)

@Composable
private fun AccountTimerDialog(
    account: ClaudeAccount,
    now: Long,
    onDismiss: () -> Unit,
    onSave: (name: String, minutes: Int) -> Unit,
    onClear: () -> Unit,
) {
    var name by remember(account.slot) { mutableStateOf(account.name) }
    var hoursText by remember(account.slot) { mutableStateOf(formatHours(account.durationMinutes)) }
    val minutes = parseHoursToMinutes(hoursText)
    val minutesOk = minutes != null && minutes in 1..ClaudeAccountPreferences.MAX_MINUTES
    val endsAt = account.resetsAt
    val running = endsAt != null && endsAt > now
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp)) {
                // Header: the number, the name, and where the timer stands.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(RecallAccent.copy(alpha = .16f)),
                        contentAlignment = Alignment.Center,
                    ) { Text(account.slot.toString(), style = MaterialTheme.typography.titleLarge, color = RecallAccent) }
                    Column(Modifier.weight(1f)) {
                        Text(account.name, style = MaterialTheme.typography.titleLarge, color = RecallTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                running && endsAt != null -> "Resets at ${clockText(endsAt)} · ${leftText(endsAt, now)}"
                                endsAt != null -> "Last timer finished at ${clockText(endsAt)}"
                                else -> "No timer running"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (running) RecallAccent else RecallTextSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    singleLine = true,
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))
                Text("Timer length", style = MaterialTheme.typography.labelLarge, color = RecallTextSecondary)
                Spacer(Modifier.height(10.dp))
                // Curved rectangles, one tap each.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PRESET_MINUTES.forEach { m ->
                        val on = minutes == m
                        val shape = RoundedCornerShape(16.dp)
                        Box(
                            Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(shape)
                                .background(if (on) RecallAccent.copy(alpha = .18f) else RecallSurfaceHigh)
                                .border(if (on) 1.5.dp else 1.dp, if (on) RecallAccent else RecallOutline, shape)
                                .clickable { hoursText = formatHours(m) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(durationLabel(m), style = MaterialTheme.typography.titleMedium, color = if (on) RecallAccent else RecallTextPrimary)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() || it == '.' }
                        if (cleaned.count { it == '.' } <= 1) hoursText = cleaned.take(5)
                    },
                    singleLine = true,
                    isError = !minutesOk,
                    label = { Text("Custom length (hours)") },
                    trailingIcon = { Text("hr", color = RecallTextSecondary, modifier = Modifier.padding(end = 16.dp)) },
                    supportingText = { if (!minutesOk) Text("Enter 0.1 to 24 hours") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Tap a number to start its timer. Hold it to edit or clear. A new length applies from the next start.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RecallTextSecondary,
                )
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (running) TextButton(onClick = { onClear(); onDismiss() }) { Text("Clear timer", color = RecallError) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = { onSave(name, minutes ?: account.durationMinutes); onDismiss() },
                        enabled = minutesOk,
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Save") }
                }
            }
        }
    }
}

/** "5", "1.5", "0.25": the length in hours, as typed in the editor. */
private fun formatHours(minutes: Int): String =
    if (minutes % 60 == 0) (minutes / 60).toString()
    else String.format(Locale.US, "%.2f", minutes / 60f).trimEnd('0').trimEnd('.')

private fun parseHoursToMinutes(text: String): Int? = text.toFloatOrNull()?.let { (it * 60f).roundToInt() }

/**
 * The switch at the top right of Reminders. On: the four circles appear on Today and a short animation shows how
 * to use them. Off: they go away completely (names and timers are kept for next time).
 */
@Composable
fun QuickReminderToggle(onMessage: (String) -> Unit, modifier: Modifier = Modifier) {
    val prefs = (LocalContext.current.applicationContext as RecallApplication).claudeAccountPreferences
    val on by prefs.unlocked.collectAsState()
    var guide by remember { mutableStateOf(false) }
    fun set(value: Boolean) {
        if (value) {
            prefs.setMinimized(false)
            prefs.setUnlocked(true)
            guide = true
        } else {
            prefs.setUnlocked(false)
            onMessage("Quick Reminders turned off")
        }
    }
    Row(
        modifier.clip(RoundedCornerShape(50)).clickable { set(!on) }.padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Quick Reminders", style = MaterialTheme.typography.labelLarge, color = if (on) RecallAccent else RecallTextSecondary)
        RecallSwitch(checked = on, onCheckedChange = { set(it) })
    }
    if (guide) QuickReminderGuideDialog(onDismiss = { guide = false })
}

private val GUIDE_STEPS = listOf(
    "Tap a circle to add a reminder",
    "Hold a circle to edit its name and time, or clear the reminder",
    "Tap the arrow to hide the circles for now",
    "Tap Reminders in the bottom bar 5 times to remove them completely",
)

/** Small looping animation: one step at a time, with the matching line highlighted underneath. */
@Composable
private fun QuickReminderGuideDialog(onDismiss: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            for (s in GUIDE_STEPS.indices) {
                step = s
                t.snapTo(0f)
                t.animateTo(1f, tween(3200, easing = LinearEasing))
            }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Quick Reminders are on", style = MaterialTheme.typography.titleLarge, color = RecallTextPrimary)
                GuideDemo(step, t.value)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GUIDE_STEPS.forEachIndexed { i, text ->
                        val active = i == step
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape).background(if (active) RecallAccent else RecallSurfaceHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text((i + 1).toString(), style = MaterialTheme.typography.labelSmall, color = if (active) Color.Black else RecallTextSecondary)
                            }
                            Text(text, style = MaterialTheme.typography.bodyMedium, color = if (active) RecallTextPrimary else RecallTextSecondary)
                        }
                    }
                }
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("Got it") }
            }
        }
    }
}

/** A tiny copy of the Today section. [t] runs 0..1 inside each [step]. */
@Composable
private fun GuideDemo(step: Int, t: Float) {
    // Step 3 folds the circles away and brings them back; step 4 flips the switch off.
    val fold = if (step == 2) when {
        t < .30f -> 0f
        t < .45f -> (t - .30f) / .15f
        t < .80f -> 1f
        t < .95f -> 1f - (t - .80f) / .15f
        else -> 0f
    } else 0f
    val switchOn = if (step == 3) when {
        t < .35f -> 1f
        t < .55f -> 1f - (t - .35f) / .20f
        else -> 0f
    } else 1f
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(RecallSurfaceHigh).padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Quick Reminder", style = MaterialTheme.typography.titleSmall, color = RecallTextPrimary)
                    Icon(Icons.Outlined.ChevronLeft, null, tint = RecallTextSecondary,
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 270f * fold })
                }
                if (step == 2 && t in .10f..0.55f) Finger(Modifier.offset(x = 112.dp, y = 8.dp))
            }
            Box {
                MiniSwitch(switchOn)
                if (step == 3 && t in .10f..0.60f) Finger(Modifier.offset(x = 10.dp, y = 8.dp))
            }
        }
        Box(
            Modifier.fillMaxWidth().height((92f * (1f - fold)).dp).graphicsLayer { alpha = 1f - fold; clip = true },
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (n in 1..4) {
                    // Step 1: circle 1 is tapped and starts. Step 2: circle 2 is held until the editor options show.
                    val tap = step == 0 && n == 1
                    val hold = step == 1 && n == 2
                    val press = if (tap && t in .25f..0.45f) 1f else 0f
                    val ripple = if (tap) ((t - .30f) / .45f).coerceIn(0f, 1f) else 0f
                    val holdProgress = if (hold) ((t - .20f) / .45f).coerceIn(0f, 1f) else 0f
                    val running = tap && t > .45f
                    val finger = (tap && t in .10f..0.70f) || (hold && t in .10f..0.85f)
                    MiniCircle(n, press, ripple, holdProgress, running, finger,
                        if (running) "5h 0m left" else "Not started")
                }
            }
            if (step == 1 && t > .70f) {
                Text(
                    "Name · Time · Clear",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = ((t - .70f) / .12f).coerceIn(0f, 1f) }
                        .clip(RoundedCornerShape(10.dp)).background(RecallAccent).padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun MiniCircle(n: Int, press: Float, ripple: Float, holdProgress: Float, running: Boolean, finger: Boolean, caption: String) {
    val circleAccent = RecallAccent
    Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(42.dp)
                    .graphicsLayer { val k = 1f - .1f * press; scaleX = k; scaleY = k }
                    .drawBehind {
                        if (ripple > 0f && ripple < 1f) drawCircle(circleAccent.copy(alpha = .5f * (1f - ripple)), radius = size.minDimension / 2f * (1f + .35f * ripple))
                        if (holdProgress > 0f) drawArc(circleAccent, -90f, 360f * holdProgress, false, style = Stroke(width = 3.dp.toPx()))
                    }
                    .clip(CircleShape)
                    .background(RecallSurfaceHigh.copy(alpha = 1f))
                    .border(2.dp, if (running || holdProgress > 0f) RecallAccent else RecallOutline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(n.toString(), style = MaterialTheme.typography.titleMedium, color = if (running) RecallAccent else RecallTextPrimary)
            }
            if (finger) Finger(Modifier.offset(x = 10.dp, y = 14.dp))
        }
        Text(caption, style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Finger(modifier: Modifier = Modifier) {
    Icon(Icons.Outlined.TouchApp, null, tint = Color.White.copy(alpha = .92f), modifier = modifier.size(26.dp))
}

@Composable
private fun MiniSwitch(on: Float) {
    Box(
        Modifier.width(38.dp).height(22.dp).clip(RoundedCornerShape(50))
            .background(lerpColor(MaterialTheme.colorScheme.surfaceVariant, RecallAccent, on)),
    ) {
        Box(
            Modifier.offset(x = (3f + 16f * on).dp, y = 3.dp).size(16.dp).clip(CircleShape)
                .background(lerpColor(RecallTextSecondary, Color.Black, on)),
        )
    }
}

private suspend fun startTimer(app: RecallApplication, slot: Int, onMessage: (String) -> Unit) {
    val prefs = app.claudeAccountPreferences
    val account = prefs.accounts.value.getOrNull(slot - 1) ?: return
    val now = System.currentTimeMillis()
    if (account.resetsAt != null && account.resetsAt > now) {
        onMessage("${account.name} is already running (${leftText(account.resetsAt, now)}).")
        return
    }
    val resetAt = now + account.durationMinutes * 60_000L
    try {
        // A normal reminder, so it rings through the existing alarm code and syncs with the rest.
        val id = app.reminderRepository.create(
            title = "${account.name}: timer finished",
            note = "The ${durationLabel(account.durationMinutes)} timer for ${account.name} has finished.",
            scheduledAt = resetAt,
        )
        prefs.setTimer(slot, resetAt, id)
        onMessage("${durationLabel(account.durationMinutes)} timer started for ${account.name}")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onMessage("Couldn't start the timer. Please try again.")
    }
}

private suspend fun clearTimer(app: RecallApplication, slot: Int, onMessage: (String) -> Unit) {
    val prefs = app.claudeAccountPreferences
    val account = prefs.accounts.value.getOrNull(slot - 1) ?: return
    account.reminderId?.let { id ->
        try {
            app.reminderRepository.delete(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The reminder is already gone (fired or deleted), so only the timer needs clearing.
        }
    }
    prefs.setTimer(slot, null, null)
    onMessage("Timer cleared for ${account.name}")
}

private fun clockText(millis: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))

private fun leftText(endsAt: Long, now: Long): String {
    val minutes = ((endsAt - now) / 60_000L).coerceAtLeast(0L)
    val hours = minutes / 60
    val mins = minutes % 60
    return if (hours > 0) "${hours}h ${mins}m left" else "${mins}m left"
}

private fun durationLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} hr"
    else -> "${minutes / 60} hr ${minutes % 60} min"
}
