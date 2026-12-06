package com.recall.app.ui.echo

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

// ---- Palette (matches Ask Recall's dark theme) ----
private val Bg = Color(0xFF0B0D12)
private val Blue = Color(0xFF4C7DF0)
private val BlueSoft = Color(0xFF8FB0FF)
private val UserBubble = Color(0xFF1E2A44)
private val BotBubble = Color(0xFF161B24)
private val BubbleBorder = Color(0xFF252C3A)
private val TextPrimary = Color(0xFFF2F4F8)
private val TextSecondary = Color(0xFF9AA6BD)

// ---- Timeline (ms) ----
private const val TOTAL = 5000
private const val S1_END = 1400          // old assistant visible
private const val S2_START = 1400        // transformation begins
private const val S3_START = 2900        // Echo reveal begins

private fun seg(nowMs: Float, from: Int, to: Int): Float {
    val x = ((nowMs - from) / (to - from)).coerceIn(0f, 1f)
    return FastOutSlowInEasing.transform(x)
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * "Meet Echo" intro. ~5s, then "What should Echo call you?". A name is required: there is no Skip,
 * and Get Started stays off until a name is typed.
 * Honors the system "remove animations" setting by showing the final scene directly.
 */
@Composable
fun MeetEchoIntro(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) == 0f
    }
    val progress = remember { Animatable(0f) }
    // "What should Echo call you?" Required. Saved when Get Started is tapped.
    val profile = remember { (context.applicationContext as com.recall.app.RecallApplication).profilePreferences }
    var name by remember { mutableStateOf(profile.name.value) }
    var finishing by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    LaunchedEffect(Unit) {
        if (reduceMotion) progress.snapTo(1f)
        else progress.animateTo(1f, tween(TOTAL, easing = LinearEasing))
    }

    // Always read time inside lambdas so only layers/draws update, not composition.
    fun now() = progress.value * TOTAL

    Box(
        modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // ---- Orb + echo ripples (shared between all scenes) ----
            Canvas(Modifier.size(220.dp)) {
                val t = now()
                val c = center
                val grow = seg(t, S2_START + 100, S3_START)
                val orbR = lerp(26.dp.toPx(), 52.dp.toPx(), grow)

                // soft glow
                val glowA = 0.18f + 0.22f * grow
                drawCircle(
                    Brush.radialGradient(
                        listOf(Blue.copy(alpha = glowA), Color.Transparent),
                        center = c, radius = orbR * 2.6f
                    ),
                    radius = orbR * 2.6f, center = c
                )

                // ripples (the "echo")
                for (k in 0..2) {
                    val start = S2_START + 250 + k * 380
                    val p = seg(t, start, start + 1500)
                    if (p > 0f && p < 1f) {
                        drawCircle(
                            color = Blue.copy(alpha = (1f - p) * 0.55f),
                            radius = lerp(orbR, 104.dp.toPx(), p),
                            center = c,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                }

                // orb body
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFF2A3E70), Color(0xFF16213C)),
                        center = c, radius = orbR
                    ),
                    radius = orbR, center = c
                )
                drawCircle(accent.copy(alpha = 0.35f + 0.4f * grow), orbR, c, style = Stroke(1.5.dp.toPx()))

                // sparkle (same glyph family as Ask Recall's icon)
                rotate(degrees = 90f * grow, pivot = c) {
                    drawSparkle(c, orbR * 0.52f, accent)
                    drawSparkle(Offset(c.x + orbR * 0.42f, c.y - orbR * 0.42f), orbR * 0.2f, accent)
                }
            }

            // ---- Title area: "Ask Recall" -> new block ----
            Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.TopCenter) {
                // Old identity
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        val t = now()
                        val out = seg(t, S2_START, S2_START + 700)
                        alpha = (if (reduceMotion) 0f else seg(t, 100, 500)) * (1f - out)
                        scaleX = 1f - 0.08f * out; scaleY = scaleX
                        translationY = -12.dp.toPx() * out
                    }
                ) {
                    Text("Ask Recall", color = TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Your memory, within reach.", color = TextSecondary, fontSize = 15.sp)
                }

                // New identity
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Meet your brand-new Recall Assistant.",
                        color = TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.graphicsLayer {
                            val p = if (reduceMotion) 1f else seg(now(), S3_START, S3_START + 600)
                            alpha = p; translationY = (1f - p) * 10.dp.toPx()
                        }
                    )
                    Text(
                        "Echo",
                        fontSize = 56.sp, fontWeight = FontWeight.Bold,
                        style = androidx.compose.ui.text.TextStyle(
                            brush = Brush.horizontalGradient(listOf(Color.White, accent)),
                            fontSize = 56.sp, fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.graphicsLayer {
                            val p = if (reduceMotion) 1f else seg(now(), S3_START + 250, S3_START + 900)
                            alpha = p; translationY = (1f - p) * 14.dp.toPx()
                            scaleX = 0.94f + 0.06f * p; scaleY = scaleX
                        }
                    )
                    Text(
                        "Your saved world, easier to find.",
                        color = TextSecondary, fontSize = 16.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.graphicsLayer {
                            val p = if (reduceMotion) 1f else seg(now(), S3_START + 700, S3_START + 1300)
                            alpha = p; translationY = (1f - p) * 10.dp.toPx()
                        }
                    )
                }
            }

            // ---- Bottom slot: old chat bubbles -> Get Started ----
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.TopCenter) {
                if (!reduceMotion) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val t = now()
                                alpha = seg(t, 400, 800) * (1f - seg(t, S2_START, S2_START + 600))
                                translationY = 8.dp.toPx() * seg(t, S2_START, S2_START + 600)
                            },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = UserBubble, shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.align(Alignment.End)
                        ) { Text("hi", color = TextPrimary, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) }
                        Surface(
                            color = BotBubble, shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, BubbleBorder),
                            modifier = Modifier.align(Alignment.Start)
                        ) {
                            Text(
                                "Hi! What would you like to remember or find?",
                                color = TextPrimary, fontSize = 15.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = if (reduceMotion) 1f else seg(now(), S3_START + 1100, S3_START + 1700)
                            alpha = p; translationY = (1f - p) * 16.dp.toPx()
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = { Text("What should Echo call you?") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                            focusedBorderColor = accent, unfocusedBorderColor = BubbleBorder,
                            focusedLabelColor = accent, unfocusedLabelColor = TextSecondary,
                            cursorColor = accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Required. Echo uses this name to talk to you.",
                        color = TextSecondary, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                    )
                    Button(
                        onClick = {
                            if (!finishing && name.isNotBlank()) {
                                finishing = true
                                profile.setName(name)
                                onFinished()
                            }
                        },
                        enabled = name.isNotBlank() && !finishing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent, contentColor = onAccent,
                            disabledContainerColor = accent.copy(alpha = 0.35f), disabledContentColor = onAccent.copy(alpha = 0.6f)
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(0.85f).height(56.dp)
                    ) { Text("Get Started", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

/** 4-point concave sparkle. */
private fun DrawScope.drawSparkle(c: Offset, r: Float, color: Color) {
    val tips = List(4) { i ->
        val a = Math.toRadians(-90.0 + 90.0 * i)
        Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
    }
    val path = Path().apply {
        moveTo(tips[0].x, tips[0].y)
        for (i in 1..4) {
            val next = tips[i % 4]
            val mid = Offset(
                c.x + (tips[i - 1].x + next.x - 2 * c.x) * 0.12f,
                c.y + (tips[i - 1].y + next.y - 2 * c.y) * 0.12f
            )
            quadraticBezierTo(mid.x, mid.y, next.x, next.y)
        }
        close()
    }
    drawPath(path, color)
}
