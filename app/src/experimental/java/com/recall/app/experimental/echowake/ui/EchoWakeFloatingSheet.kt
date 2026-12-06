package com.recall.app.experimental.echowake.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.R
import kotlin.math.PI
import kotlin.math.sin

/**
 * State machine for the hands-free Echo Wake floating interface.
 */
enum class EchoWakeUiState {
    LISTENING,
    PROCESSING,
    RESPONDING,
    RETRY_OR_ERROR
}

/**
 * Native, compact floating sheet for Echo Wake in Recall X.
 *
 * Visual Identity:
 * - Deep dark slate surface (0xFF0E121B) with glassmorphic transparency.
 * - Subtle Recall X blue border accents (0xFF3B82F6).
 * - Compact height (anchored at bottom, leaves top screen visible).
 * - Smooth animated acoustic orb responding to voice RMS dB levels.
 * - Clear close button and full-screen dismissal on background tap.
 */
@Composable
fun EchoWakeFloatingSheet(
    uiState: EchoWakeUiState,
    rmsLevel: Float,
    userQuery: String,
    partialText: String,
    answerText: String,
    isSpeaking: Boolean,
    errorMessage: String?,
    onClose: () -> Unit,
    onMicToggle: () -> Unit,
    onStopSpeaking: () -> Unit,
    onOpenFullApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* Consume */ },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
        color = Color(0xF00D111A), // Translucent deep charcoal
        border = BorderStroke(1.dp, Color(0xFF2E3B52).copy(alpha = 0.6f)),
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Drag handle / top accent pill
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF334155))
            )

            Spacer(Modifier.height(12.dp))

            // Header: Echo icon, title, hands-free badge, close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_echo_sparkle),
                        contentDescription = "Echo",
                        tint = Color(0xFF60A5FA),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Echo",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF1F5F9)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF1E3A8A).copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Hands-Free",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF93C5FD),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "On-device assistant",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close Echo",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Central Dynamic Visualizer & State Area
            when (uiState) {
                EchoWakeUiState.LISTENING -> {
                    ListeningVisualizer(rmsLevel = rmsLevel)

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = if (partialText.isNotBlank()) "\"$partialText\"" else "Listening… Speak naturally",
                        fontSize = if (partialText.isNotBlank()) 16.sp else 14.sp,
                        fontWeight = if (partialText.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
                        color = if (partialText.isNotBlank()) Color(0xFFE2E8F0) else Color(0xFF94A3B8),
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                EchoWakeUiState.PROCESSING -> {
                    ProcessingIndicator()

                    Spacer(Modifier.height(16.dp))

                    if (userQuery.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1E293B),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = "\"$userQuery\"",
                                fontSize = 14.sp,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    Text(
                        text = "Thinking on-device…",
                        fontSize = 14.sp,
                        color = Color(0xFF60A5FA),
                        textAlign = TextAlign.Center
                    )
                }

                EchoWakeUiState.RESPONDING -> {
                    // Response Card with scroll if text is long
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.Start
                    ) {
                        if (userQuery.isNotBlank()) {
                            Text(
                                text = userQuery,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF161F2E),
                            border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = answerText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = Color(0xFFF8FAFC),
                                    lineHeight = 22.sp
                                )

                                if (isSpeaking) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { onStopSpeaking() }
                                    ) {
                                        SpeakingSoundwave()
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Speaking (tap to stop)",
                                            fontSize = 12.sp,
                                            color = Color(0xFF60A5FA)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                EchoWakeUiState.RETRY_OR_ERROR -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MicOff,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = errorMessage ?: "Didn't catch that. Tap below to try again.",
                            fontSize = 14.sp,
                            color = Color(0xFFE2E8F0),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Bottom Action Bar: Mic control, Open in Recall, Continue
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Mic button / Speaking toggle
                FilledTonalIconButton(
                    onClick = onMicToggle,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (uiState == EchoWakeUiState.LISTENING) Color(0xFF1D4ED8) else Color(0xFF1E293B),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = if (uiState == EchoWakeUiState.LISTENING) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                        contentDescription = "Microphone"
                    )
                }

                if (isSpeaking) {
                    TextButton(onClick = onStopSpeaking) {
                        Icon(Icons.Outlined.VolumeOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop voice", fontSize = 13.sp, color = Color(0xFF94A3B8))
                    }
                } else if (uiState == EchoWakeUiState.RESPONDING) {
                    TextButton(onClick = onMicToggle) {
                        Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ask another question", fontSize = 13.sp, color = Color(0xFF60A5FA))
                    }
                }

                TextButton(
                    onClick = onOpenFullApp,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF94A3B8))
                ) {
                    Text("Open Chat", fontSize = 13.sp)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/**
 * Animated listening visualizer orb that pulses and reacts smoothly to speech RMS dB.
 */
@Composable
private fun ListeningVisualizer(rmsLevel: Float) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val animatedRms by animateFloatAsState(
        targetValue = rmsLevel.coerceIn(0f, 1f),
        animationSpec = tween(80),
        label = "rms"
    )

    Box(
        modifier = Modifier
            .size(80.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2.6f

            // Outer reactive glow ring
            val outerRadius = (baseRadius * (pulseScale + animatedRms * 0.45f)).coerceAtMost(size.minDimension / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF3B82F6).copy(alpha = 0.35f + animatedRms * 0.35f),
                        Color(0xFF1D4ED8).copy(alpha = 0.15f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerRadius
                ),
                radius = outerRadius,
                center = center
            )

            // Inner core orb
            val innerRadius = baseRadius * 0.75f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF93C5FD),
                        Color(0xFF3B82F6),
                        Color(0xFF1E3A8A)
                    ),
                    center = center,
                    radius = innerRadius
                ),
                radius = innerRadius,
                center = center
            )
        }
    }
}

/**
 * Subtle rotating dots / pulse indicator while Echo processes the intent.
 */
@Composable
private fun ProcessingIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "processing")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    Box(
        modifier = Modifier.size(56.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = 22.dp.toPx()

            for (i in 0 until 6) {
                val angleRad = (rotation + (i * 60f)) * (PI.toFloat() / 180f)
                val dotX = center.x + radius * kotlin.math.cos(angleRad)
                val dotY = center.y + radius * sin(angleRad)
                val alpha = (i + 1) / 6f

                drawCircle(
                    color = Color(0xFF60A5FA).copy(alpha = alpha),
                    radius = 3.5.dp.toPx(),
                    center = Offset(dotX, dotY)
                )
            }
        }
    }
}

/**
 * Animated sound wave bars shown while Echo is reading aloud.
 */
@Composable
private fun SpeakingSoundwave() {
    val infiniteTransition = rememberInfiniteTransition(label = "speaking")
    val wave1 by infiniteTransition.animateFloat(
        initialValue = 4f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "w1"
    )
    val wave2 by infiniteTransition.animateFloat(
        initialValue = 12f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(350, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "w2"
    )
    val wave3 by infiniteTransition.animateFloat(
        initialValue = 6f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(tween(450, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "w3"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.height(18.dp)
    ) {
        Box(Modifier.width(2.5.dp).height(wave1.dp).clip(CircleShape).background(Color(0xFF60A5FA)))
        Box(Modifier.width(2.5.dp).height(wave2.dp).clip(CircleShape).background(Color(0xFF60A5FA)))
        Box(Modifier.width(2.5.dp).height(wave3.dp).clip(CircleShape).background(Color(0xFF60A5FA)))
    }
}
