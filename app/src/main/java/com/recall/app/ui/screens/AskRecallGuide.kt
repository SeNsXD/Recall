package com.recall.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private data class GuideScene(val question: String, val result: String, val title: String, val detail: String,
    val caption: String, val explanation: String, val icon: ImageVector)

/** Native, illustrative demo only: it never submits messages, writes records, or starts the microphone. */
@Composable
fun AskRecallGuide(onFinished: () -> Unit, onBack: (() -> Unit)? = null) {
    val scenes = remember { listOf(
        GuideScene("I kept my passport in the blue suitcase", "Saved to Where I Put It", "Passport", "Blue suitcase",
            "Tell Recall, don't memorise", "Say it or type it. Recall remembers where things are.", Icons.Outlined.LocationOn),
        GuideScene("Where is my passport?", "Found it", "Blue suitcase", "Saved yesterday · Passport",
            "Ask when you need it", "No searching through notes. Just ask.", Icons.Outlined.Search),
        GuideScene("Remind me tomorrow at 8 PM to call Rahul", "Reminder set", "Call Rahul", "Tomorrow · 8:00 PM",
            "Reminders in plain words", "Say when, review the suggestion, and Recall does the rest.", Icons.Outlined.Schedule)
    ) }
    var sceneIndex by remember { mutableIntStateOf(0) }
    var phase by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    val scene = scenes[sceneIndex]
    val motion = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }
    var caret by remember { mutableStateOf(true) }
    LaunchedEffect(phase) {
        caret=true
        while(phase == 2 && motion) { delay(500); caret=!caret }
    }
    LaunchedEffect(Unit) {
        while (isActive) {
            val current = scenes[sceneIndex]
            phase = 0; typed = ""; delay(700)
            if (motion) {
                if (sceneIndex == 0) {
                    phase = 1; delay(1000)
                    current.question.split(" ").forEach { word -> typed = if (typed.isEmpty()) word else "$typed $word"; delay(220) }
                } else {
                    phase = 2
                    current.question.indices.forEach { index -> typed = current.question.take(index + 1); delay(36) }
                }
                delay(450)
            }
            phase = 3; delay(if (motion) 500 else 0)
            phase = 4; delay(if (motion) 900 else 0)
            phase = 5; delay(2900)
            phase = 0; delay(300)
            sceneIndex = (sceneIndex + 1) % scenes.size
        }
    }
    Surface(Modifier.fillMaxSize(), color = RecallBackground) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (onBack != null) com.recall.app.ui.components.RecallBackButton(onClick = onBack)
                Text("Meet Your Assistant", style = MaterialTheme.typography.headlineMedium)
                Text("Remember anything. Find it in seconds.", color = RecallTextSecondary)
                Surface(shape = RoundedCornerShape(24.dp), color = RecallSurface, border = androidx.compose.foundation.BorderStroke(1.dp, RecallOutline)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.AutoAwesome, null, tint = RecallAccent)
                            Text("Ask Recall", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text("Demo", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary)
                        }
                        Column(Modifier.fillMaxWidth().heightIn(min = 220.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AnimatedVisibility(phase >= 3, enter = fadeIn() + slideInVertically { it / 8 }, exit = fadeOut()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Surface(shape = RoundedCornerShape(16.dp), color = RecallAccent.copy(alpha = .16f), modifier = Modifier.fillMaxWidth(.9f)) {
                                        Text(scene.question, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = RecallTextPrimary)
                                    }
                                }
                            }
                            if (phase == 4) GuideSignals(listening = false, motion = motion)
                            AnimatedVisibility(phase == 5, enter = fadeIn() + slideInVertically { it / 8 }, exit = fadeOut()) {
                                Surface(shape = RoundedCornerShape(16.dp), color = RecallBackground) {
                                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(scene.icon, null, tint = RecallAccent, modifier = Modifier.size(18.dp))
                                            Text(scene.result, color = RecallAccent, style = MaterialTheme.typography.labelMedium)
                                        }
                                        Text(scene.title, style = MaterialTheme.typography.titleMedium)
                                        Text(scene.detail, color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        Surface(shape = RoundedCornerShape(16.dp), color = RecallBackground) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f)) {
                                    if (phase == 1) GuideSignals(listening = true, motion = motion)
                                    if (phase != 1 || typed.isNotEmpty()) Text(if (phase == 1 || phase == 2) typed + if (phase == 2 && caret) "│" else "" else "Ask anything or tell Recall something…",
                                        style = MaterialTheme.typography.bodySmall, color = if (phase == 1 || phase == 2) RecallTextPrimary else RecallTextSecondary)
                                }
                                Box(Modifier.size(36.dp).background(RecallAccent.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(if (phase == 1) Icons.Outlined.Mic else Icons.Outlined.Send, null, tint = RecallAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Text(scene.caption, style = MaterialTheme.typography.titleMedium)
                Text(scene.explanation, color = RecallTextSecondary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    scenes.indices.forEach { index ->
                        val width by animateDpAsState(if (sceneIndex == index) 24.dp else 8.dp, label = "guide progress")
                        Box(Modifier.padding(horizontal = 4.dp).width(width).height(6.dp).background(if (sceneIndex == index) RecallAccent else RecallOutline, CircleShape))
                    }
                }
                Text("Illustrative examples. In Ask Recall, review and confirm suggested locations and reminders before saving.",
                    style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
            }
            Button(onFinished, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Get started") }
        }
    }
}

@Composable
private fun GuideSignals(listening: Boolean, motion: Boolean) {
    val transition = rememberInfiniteTransition(label = "guide signals")
    Row(Modifier.height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(if (listening) 5 else 3) { index ->
            val pulse by transition.animateFloat(.3f, 1f, infiniteRepeatable(tween(450, delayMillis = index * 90), RepeatMode.Reverse), label = "signal $index")
            Box(Modifier.width(if (listening) 4.dp else 6.dp).height(if (listening) (8 + 18 * if(motion)pulse else .5f).dp else 6.dp)
                .alpha(if(motion)pulse else 1f).background(RecallAccent, CircleShape))
        }
    }
}
