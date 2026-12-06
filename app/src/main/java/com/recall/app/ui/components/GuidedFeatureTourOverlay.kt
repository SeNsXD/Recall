package com.recall.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ui.screens.TranslucentPillButton
import com.recall.app.ui.theme.RecallBackground
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import kotlinx.coroutines.delay

/**
 * The order of the "Explore Recall" tutorial. Each step waits for the person to do the real gesture,
 * then moves on by itself.
 */
object TourSteps {
    const val HOLD_REMINDERS = 0       // Today: hold the Reminders button in the nav bar
    const val SWAP_INFO = 1            // Swap navigation card dialog, with a short explanation
    const val TAP_LIBRARY = 2          // Tap Library in the nav bar
    const val HOLD_CARD = 3            // Hold a Library card: pin / lock / archive appear
    const val TAP_THREE_DOT = 4        // Tap the 3 dots
    const val THREE_DOT_INFO = 5       // What the 3 options do
    const val SWIPE_DIALOG = 6         // Swipe to delete and share, not the legacy buttons
    const val FINISH = 7               // Blank screen: RECALL IS ALL YOURS
}

/** Current step of the guided tour (-1 if inactive). */
val LocalTourStep = compositionLocalOf { -1 }

/** Whether the 3-dot menu in Library should pulse. */
val LocalTourBlinkThreeDot = compositionLocalOf { false }

/** Whether the Reminders bottom nav item should be highlighted with a "Hold" label. */
val LocalTourHighlightNavReminders = compositionLocalOf { false }

/** Whether the top-right Library button on Home should be highlighted with a "Tap" badge. */
val LocalTourHighlightNavLibrary = compositionLocalOf { false }

/** Kept for compatibility with Library; no longer used by the tour. */
val LocalTourHighlightEditCards = compositionLocalOf { false }

/** Whether a Library card should be highlighted with a "Hold" label. */
val LocalTourHighlightLibraryCard = compositionLocalOf { false }

/** Kept for compatibility with Library; no longer used by the tour. */
val LocalTourOnEditCardsDone = compositionLocalOf<() -> Unit> { {} }

/** Called when the person taps "Got it" (or picks Pin / Lock / Archive) on the card options bar. */
val LocalTourOnCardOptionsGotIt = compositionLocalOf<() -> Unit> { {} }

/** Called when the person opens the Library 3-dot menu during the tour. */
val LocalTourOnThreeDotOpened = compositionLocalOf<() -> Unit> { {} }

private val TourSurface = Color(0xF2121624)

/** Small non-clickable hint pill (touches pass straight through to the real screen). */
@Composable
private fun TourHintPill(text: String, accentColor: Color, modifier: Modifier = Modifier) {
    val appear = rememberAppear()
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = TourSurface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
        shadowElevation = 12.dp,
        modifier = modifier.graphicsLayer { alpha = appear; translationY = (1f - appear) * 12f },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.TouchApp, null, tint = accentColor, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
        }
    }
}

/** 0 -> 1 shortly after the composable enters, for a soft fade-in. */
@Composable
private fun rememberAppear(): Float {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val value by animateFloatAsState(if (shown) 1f else 0f, tween(320), label = "tourAppear")
    return value
}

/**
 * Guided "Explore Recall" tutorial. It sits over the real app and only draws hints, so every gesture
 * the person makes (swipe, hold, tap) is the real one.
 */
@Composable
fun GuidedFeatureTourOverlay(
    pagerState: PagerState,
    tourStep: Int,
    onStepChange: (Int) -> Unit,
    accentColor: Color,
    isOnLibrary: Boolean,
    onNavigateToPage: (Int) -> Unit,
    onContinueToToday: () -> Unit,
    onFinishTour: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Skip legacy Library hub tour steps now that all cards live directly on Home.
    LaunchedEffect(tourStep) {
        if (tourStep in TourSteps.TAP_LIBRARY..TourSteps.THREE_DOT_INFO) {
            onStepChange(TourSteps.SWIPE_DIALOG)
        }
    }

    // Final blank screen
    if (tourStep >= TourSteps.FINISH) {
        TourFinishScreen(
            accentColor = accentColor,
            onContinue = {
                onContinueToToday()
                onFinishTour()
            },
            modifier = modifier,
        )
        return
    }

    // Swipe to delete / share dialog over a dimmed app
    if (tourStep == TourSteps.SWIPE_DIALOG) {
        SwipeDeleteShareDialog(
            accentColor = accentColor,
            onGotIt = { onStepChange(TourSteps.FINISH) },
            modifier = modifier,
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        when (tourStep) {
            TourSteps.HOLD_REMINDERS -> TourHintPill(
                text = "Press and hold Reminders",
                accentColor = accentColor,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp),
            )
            TourSteps.TAP_LIBRARY -> TourHintPill(
                text = "Tap Library at the top right",
                accentColor = accentColor,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 16.dp),
            )
            TourSteps.TAP_THREE_DOT -> TourHintPill(
                text = "Tap the 3 dots at the top right",
                accentColor = accentColor,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp),
            )
            TourSteps.THREE_DOT_INFO -> ThreeDotInfoCard(
                accentColor = accentColor,
                onGotIt = { onStepChange(TourSteps.SWIPE_DIALOG) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Skip button, top-left (away from the top-right 3-dot and action buttons)
        Box(Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 8.dp)) {
            Surface(
                shape = CircleShape,
                color = Color(0x60000000),
                border = BorderStroke(1.dp, Color(0x35FFFFFF)),
            ) {
                IconButton(onClick = onFinishTour, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Skip tour",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThreeDotInfoCard(accentColor: Color, onGotIt: () -> Unit, modifier: Modifier = Modifier) {
    val appear = rememberAppear()
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = TourSurface,
        border = BorderStroke(1.5.dp, Brush.linearGradient(listOf(accentColor.copy(alpha = 0.6f), Color(0x35FFFFFF)))),
        shadowElevation = 20.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .graphicsLayer { alpha = appear; translationY = (1f - appear) * 40f },
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "What the 3 dots do",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = RecallTextPrimary,
            )
            InfoRow(Icons.Outlined.DragIndicator, "Edit cards", "Drag your Library cards into the order you like and switch between small tiles and wide cards.", accentColor)
            InfoRow(Icons.Outlined.Description, "Show descriptions", "Turn the small line of text under each card on or off.", accentColor)
            InfoRow(Icons.Outlined.Inventory2, "Archive", "Open the cards you archived. You can bring them back any time.", accentColor)
            Spacer(Modifier.height(2.dp))
            TranslucentPillButton(text = "Got it", onClick = onGotIt, accentColor = accentColor, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, body: String, tint: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x14FFFFFF))
            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(tint.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp)) }
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = RecallTextPrimary)
            Text(body, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp), color = RecallTextSecondary)
        }
    }
}

/** Dialog saying delete and share are swipes now, with a looping demo card. */
@Composable
private fun SwipeDeleteShareDialog(accentColor: Color, onGotIt: () -> Unit, modifier: Modifier = Modifier) {
    val appear = rememberAppear()
    val noRipple = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear }
            .background(Color(0xB3000000))
            // Swallow touches so nothing behind the dialog is pressed by accident.
            .clickable(interactionSource = noRipple, indication = null, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF141722),
            border = BorderStroke(1.5.dp, Brush.linearGradient(listOf(accentColor.copy(alpha = 0.6f), Color(0x35FFFFFF)))),
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .graphicsLayer { scaleX = 0.92f + 0.08f * appear; scaleY = 0.92f + 0.08f * appear },
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "Swipe to delete and share",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = RecallTextPrimary,
                )
                Text(
                    "Recall doesn't use the old delete and share buttons any more. Swipe a card left to delete it, or right to share it.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    color = RecallTextSecondary,
                )
                SwipeDemo(accentColor)
                TranslucentPillButton(text = "Got it", onClick = onGotIt, accentColor = accentColor, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private fun smooth(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** -1 = fully left, 0 = centre, 1 = fully right, looping: left, back, right, back. */
private fun swipePosition(p: Float): Float = when {
    p < 0.10f -> 0f
    p < 0.30f -> -smooth((p - 0.10f) / 0.20f)
    p < 0.45f -> -1f
    p < 0.60f -> -1f + smooth((p - 0.45f) / 0.15f)
    p < 0.66f -> 0f
    p < 0.86f -> smooth((p - 0.66f) / 0.20f)
    p < 0.95f -> 1f
    else -> 1f - smooth((p - 0.95f) / 0.05f)
}

@Composable
private fun SwipeDemo(accentColor: Color) {
    val infinite = rememberInfiniteTransition(label = "swipeDemo")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "swipePhase",
    )
    val pos = swipePosition(phase)
    val deleteRed = Color(0xFFEF4444)
    val travel = 70f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1B1F2D)),
        contentAlignment = Alignment.Center,
    ) {
        // Colour that grows behind the card as it moves
        Box(
            Modifier.fillMaxSize().background(
                when {
                    pos < 0f -> deleteRed.copy(alpha = 0.30f * (-pos))
                    else -> accentColor.copy(alpha = 0.30f * pos)
                }
            )
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.graphicsLayer { alpha = pos.coerceIn(0f, 1f) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Share, null, tint = accentColor, modifier = Modifier.size(20.dp))
                Text("Share", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = accentColor)
            }
            Row(
                Modifier.graphicsLayer { alpha = (-pos).coerceIn(0f, 1f) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Delete", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = deleteRed)
                Icon(Icons.Outlined.Delete, null, tint = deleteRed, modifier = Modifier.size(20.dp))
            }
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF262B3D),
            border = BorderStroke(1.dp, Color(0x44FFFFFF)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(46.dp)
                .offset(x = (pos * travel).dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = when {
                        pos < -0.2f -> "Swipe left to delete"
                        pos > 0.2f -> "Swipe right to share"
                        else -> "Any card"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RecallTextPrimary,
                )
            }
        }
    }
}

/** Plain screen after the tutorial: the closing message and one button back to Today. */
@Composable
private fun TourFinishScreen(accentColor: Color, onContinue: () -> Unit, modifier: Modifier = Modifier) {
    val noRipple = remember { MutableInteractionSource() }
    var step by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        delay(150L); step = 1
        delay(450L); step = 2
        delay(450L); step = 3
    }
    val titleAlpha by animateFloatAsState(if (step >= 1) 1f else 0f, tween(600), label = "finishTitle")
    val tagAlpha by animateFloatAsState(if (step >= 2) 1f else 0f, tween(600), label = "finishTag")
    val buttonAlpha by animateFloatAsState(if (step >= 3) 1f else 0f, tween(500), label = "finishButton")

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RecallBackground)
            .clickable(interactionSource = noRipple, indication = null, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Icon(
                Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(34.dp).graphicsLayer { alpha = titleAlpha },
            )
            Text(
                text = "RECALL IS ALL YOURS",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 30.sp,
                    letterSpacing = 1.5.sp,
                    lineHeight = 38.sp,
                ),
                color = RecallTextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = titleAlpha; translationY = (1f - titleAlpha) * 16f },
            )
            Text(
                text = "YOUR MOBILE\nYOUR DATA\nYOUR CONTROL",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 3.sp,
                    lineHeight = 26.sp,
                ),
                color = accentColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = tagAlpha; translationY = (1f - tagAlpha) * 12f },
            )
        }
        TranslucentPillButton(
            text = "Continue to Recall",
            onClick = onContinue,
            accentColor = accentColor,
            enabled = step >= 3,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 28.dp)
                .graphicsLayer { alpha = buttonAlpha },
        )
    }
}
