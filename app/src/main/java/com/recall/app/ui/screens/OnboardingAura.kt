package com.recall.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deeper-dark Material You Expressive animated backdrop for Onboarding.
 * Uses layered organic morphing tonal shapes & deep color blooms with ZERO white glare.
 */
@Composable
fun OnboardingAura(
    accentColor: Color,
    secondaryColor: Color = Color(0xFF8C3DA1),
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val animatedAccent by animateColorAsState(accentColor, tween(650), label = "auraAccent")
    val animatedSecondary by animateColorAsState(secondaryColor, tween(650), label = "auraSecondary")

    val infiniteTransition = rememberInfiniteTransition(label = "auraMotion")
    val phase1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(15000, easing = LinearEasing), RepeatMode.Restart),
        label = "phase1",
    )
    val phase2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(21000, easing = LinearEasing), RepeatMode.Restart),
        label = "phase2",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF07090E))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Pure deeper-dark obsidian canvas (zero white wash)
            drawRect(Color(0xFF07090E))

            // Primary organic bloom (upper-left drifting smoothly)
            val ox1 = w * 0.28f + cos(phase1) * w * 0.16f
            val oy1 = h * 0.18f + sin(phase1) * h * 0.08f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedAccent.copy(alpha = 0.28f),
                        animatedAccent.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = Offset(ox1, oy1),
                    radius = w * 0.85f,
                ),
                center = Offset(ox1, oy1),
                radius = w * 0.85f,
            )

            // Secondary expressive bloom (lower-right drifting counter-phase)
            val ox2 = w * 0.78f + sin(phase2) * w * 0.14f
            val oy2 = h * 0.78f + cos(phase2) * h * 0.10f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedSecondary.copy(alpha = 0.25f),
                        animatedSecondary.copy(alpha = 0.07f),
                        Color.Transparent,
                    ),
                    center = Offset(ox2, oy2),
                    radius = w * 0.82f,
                ),
                center = Offset(ox2, oy2),
                radius = w * 0.82f,
            )

            // Organic sweeping ribbon curve across bottom third
            val waveShift = sin(phase1) * h * 0.025f
            val wave = Path().apply {
                moveTo(0f, h * 0.72f + waveShift)
                cubicTo(
                    w * 0.30f, h * 0.62f - waveShift,
                    w * 0.70f, h * 0.82f + waveShift,
                    w, h * 0.69f - waveShift,
                )
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = wave,
                color = Color(0xFF0D1220).copy(alpha = 0.65f),
            )
        }

        content()
    }
}

/**
 * Pure Material You Expressive tonal card (zero white glare, zero translucent glass borders).
 */
@Composable
fun ExpressiveTonalCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = Color(0xFF141B2D),
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        content()
    }
}

/** Compatibility wrapper mapped to pure Material You tonal surface with zero white glare. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    @Suppress("UNUSED_PARAMETER") borderColor: Color = Color.Transparent,
    backgroundColor: Color = Color(0xFF141B2D),
    content: @Composable () -> Unit,
) {
    ExpressiveTonalCard(
        modifier = modifier,
        shape = shape,
        containerColor = backgroundColor,
        content = content,
    )
}

/**
 * Spring-animated staggered entrance for onboarding headlines, cards, and CTAs.
 */
@Composable
fun StaggeredEntrance(
    index: Int,
    key: Any = Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val alpha = remember(key, index) { Animatable(0f) }
    val offsetY = remember(key, index) { Animatable(24f) }

    LaunchedEffect(key, index) {
        delay(index * 60L)
        launch {
            alpha.animateTo(1f, tween(320))
        }
        launch {
            offsetY.animateTo(
                0f,
                spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha.value
            this.translationY = offsetY.value
        }
    ) {
        content()
    }
}

/**
 * Top navigation bar featuring spring-animated pill step indicators.
 */
@Composable
fun OnboardingTopBar(
    currentStep: Int,
    totalSteps: Int,
    accentColor: Color,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onSkip: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.CenterStart) {
            if (onBack != null) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                    modifier = Modifier.size(40.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Fluid Capsule Step Indicator
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (step in 0 until totalSteps) {
                val isSelected = step == currentStep
                val isCompleted = step < currentStep
                val pillWidth: Dp by animateDpAsState(
                    targetValue = if (isSelected) 30.dp else 9.dp,
                    animationSpec = spring(stiffness = 460f, dampingRatio = 0.72f),
                    label = "pillW_$step",
                )
                val pillColor by animateColorAsState(
                    targetValue = when {
                        isSelected -> accentColor
                        isCompleted -> accentColor.copy(alpha = 0.55f)
                        else -> colors.surfaceContainerHighest
                    },
                    animationSpec = tween(300),
                    label = "pillC_$step",
                )

                Box(
                    modifier = Modifier
                        .size(width = pillWidth, height = 9.dp)
                        .clip(CircleShape)
                        .background(pillColor)
                )
            }
        }

        Box(
            modifier = Modifier
                .widthIn(min = 44.dp)
                .height(44.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (onSkip != null) {
                TextButton(
                    onClick = onSkip,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        "Skip",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Tactile Material You Expressive filled primary pill button with spring press bounce.
 */
@Composable
fun TranslucentPillButton(
    text: String,
    onClick: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
    contentColor: Color = Color(0xFF06234F),
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "primaryPillScale",
    )
    val animatedAccent by animateColorAsState(accentColor, tween(300), label = "pillAccent")
    val bgColor = if (enabled) animatedAccent else Color(0xFF1C2336)
    val fgColor = if (enabled) contentColor else Color(0xFF6B7796)

    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = CircleShape,
        color = bgColor,
        modifier = modifier
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(9.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.1.sp,
                ),
                color = fgColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * Pure Material You tonal secondary pill button (zero white glare or borders).
 */
@Composable
fun SecondaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    containerColor: Color = Color(0xFF171F33),
    contentColor: Color = Color(0xFFDCE5FA),
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "secondaryPillScale",
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = CircleShape,
        color = if (enabled) containerColor else Color(0xFF111624),
        modifier = modifier
            .height(50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) contentColor else Color(0xFF64708C),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (enabled) contentColor else Color(0xFF64708C),
                maxLines = 1,
            )
        }
    }
}
