package com.recall.app.ui.screens

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallDefaultAccent
import com.recall.app.ui.theme.RecallBackground
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.theme.RecallOnAccent
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallWarning
import com.recall.app.ui.theme.RecallTextSecondary
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Swipeable feature introduction, shown only to people who chose Start Fresh during onboarding.
 * Everything on screen is drawn natively (no images, no WebView) in Recall's own graphite theme.
 */
private enum class TourKind { Places, Reminders, Ask, Paperwork, ShareDelete, Pin, Privacy }
private class TourPage(val kind: TourKind, val title: String, val body: String, val defaultTint: Color) {
    val tint: Color
        @Composable
        get() = if (defaultTint == RecallDefaultAccent) MaterialTheme.colorScheme.primary else defaultTint
}

private val TOUR_PAGES = listOf(
    TourPage(
        TourKind.Places,
        "Never lose track of things",
        "Save where you put your passport, keys or documents, and find them in seconds.",
        Color(0xFFE83A2E),
    ),
    TourPage(
        TourKind.Reminders,
        "Reminders you can't miss",
        "Say it in your own words. Mark it priority and Recall rings like a phone call and reads it out to you.",
        RecallCategory.Subscriptions.tint,
    ),
    TourPage(
        TourKind.Ask,
        "Ask Recall anything",
        "\"Where is my passport?\" Ask in plain words and get the answer from what you saved.",
        RecallDefaultAccent,
    ),
    TourPage(
        TourKind.Paperwork,
        "Receipts, warranties, renewals",
        "Keep the paperwork that matters together, with reminders before it expires or renews.",
        RecallCategory.Receipts.tint,
    ),
    TourPage(
        TourKind.ShareDelete,
        "Swipe to share or delete",
        "Swipe a card right to share it, or left to delete it. Delete always asks you first.",
        RecallDefaultAccent,
    ),
    TourPage(
        TourKind.Pin,
        "Pin what matters",
        "Keep your favourite Library cards one tap from Home. Pin up to 4, and Temporary Click has its own shortcut.",
        RecallCategory.Receipts.tint,
    ),
    TourPage(
        TourKind.Privacy,
        "Private by design",
        "Your data lives on your phone and works offline. Cloud backup is optional and encrypted.",
        RecallCategory.Files.tint,
    ),
)

/** The swipe and pin tips on their own, for people who restored a backup and skipped the full tour. */
private val TIP_PAGES = TOUR_PAGES.filter { it.kind == TourKind.ShareDelete || it.kind == TourKind.Pin }

@Composable
fun FeatureTour(tips: Boolean = false, onFinished: () -> Unit) {
    val pages = remember(tips) { if (tips) TIP_PAGES else TOUR_PAGES }
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = pages.lastIndex
    val onLast = pager.currentPage == last
    val reduceMotion = rememberReduceMotion()
    // Back steps through the slides; on the first slide it is swallowed like the rest of onboarding.
    BackHandler(enabled = pager.currentPage > 0) {
        scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
    }

    Surface(Modifier.fillMaxSize(), color = RecallBackground) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp)) {
                    if (pager.currentPage > 0) {
                        com.recall.app.ui.components.RecallBackButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } })
                    }
                }
                Spacer(Modifier.weight(1f))
                // Skip fades out on the final slide, where Get Started takes over.
                val skipAlpha by animateFloatState(if (onLast) 0f else 1f)
                TextButton(onClick = onFinished, enabled = !onLast, modifier = Modifier.alpha(skipAlpha)) {
                    Text("Skip", color = RecallTextSecondary)
                }
            }

            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { index ->
                val page = pages[index]
                // 0 when centred, ±1 when fully off screen. Drives the parallax and fades.
                val offset = (pager.currentPage - index) + pager.currentPageOffsetFraction
                val distance = min(abs(offset), 1f)
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(280.dp).graphicsLayer {
                            // The artwork drifts slower than the page for a sense of depth.
                            translationX = offset * size.width * 0.35f
                            alpha = 1f - distance
                            val s = 1f - 0.12f * distance
                            scaleX = s; scaleY = s
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Only the visible slide runs its animation clock.
                        val active = pager.currentPage == index
                        TourStage(page.tint) {
                            when (page.kind) {
                                TourKind.Places -> PlacesArt(active, reduceMotion, page.tint)
                                TourKind.Reminders -> ReminderArt(active, reduceMotion, page.tint)
                                TourKind.Ask -> AskArt(active, reduceMotion)
                                TourKind.Paperwork -> PaperworkArt(active, reduceMotion)
                                TourKind.ShareDelete -> ShareDeleteArt(active, reduceMotion)
                                TourKind.Pin -> PinArt(rememberPhase(active, reduceMotion, 6000))
                                TourKind.Privacy -> PrivacyArt(active, reduceMotion, page.tint)
                            }
                        }
                    }
                    Spacer(Modifier.height(36.dp))
                    Column(
                        Modifier.fillMaxWidth().graphicsLayer {
                            translationX = -offset * 56.dp.toPx()
                            alpha = 1f - distance * 1.4f
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(page.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, color = RecallTextPrimary)
                        Text(page.body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = RecallTextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp))
                    }
                }
            }

            // Page dots, then one long pill: Next on every slide, Get Started on the last.
            Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    pages.indices.forEach { i ->
                        val selected = pager.currentPage == i
                        val w by animateDpAsState(if (selected) 22.dp else 6.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "dot")
                        val c by animateColorAsState(if (selected) RecallAccent else RecallOutline, tween(250), label = "dotColor")
                        Box(Modifier.height(6.dp).width(w).clip(CircleShape).background(c))
                    }
                }
                Box(
                    Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(RecallAccent).clickable {
                        if (onLast) onFinished() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(onLast, transitionSpec = { fadeIn(tween(180, 90)) togetherWith fadeOut(tween(90)) }, label = "ctaContent") { finalPage ->
                        Text(if (finalPage) (if (tips) "Continue" else "Get Started") else "Next", color = RecallOnAccent, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun animateFloatState(target: Float) = androidx.compose.animation.core.animateFloatAsState(target, tween(200), label = "alpha")

@Composable
internal fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/** Soft circular stage with a slow halo, shared by every slide's artwork. */
@Composable
internal fun TourStage(tint: Color, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(tint.copy(alpha = 0.07f), radius = size.minDimension / 2f)
            drawCircle(RecallSurface, radius = size.minDimension / 2f - 14.dp.toPx())
            drawCircle(RecallOutline, radius = size.minDimension / 2f - 14.dp.toPx(), style = Stroke(1.dp.toPx()))
        }
        content()
    }
}

/** A looping 0..1 clock. Static when the slide is off screen or the person disabled animations. */
@Composable
internal fun rememberPhase(active: Boolean, reduceMotion: Boolean, millis: Int): Float {
    if (!active || reduceMotion) return 0.85f
    val transition = rememberInfiniteTransition(label = "phase")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    return phase
}

internal fun wave(phase: Float, shift: Float = 0f) = (1f - cos((phase + shift) * 2f * PI.toFloat())) / 2f // smooth 0..1..0
internal fun segment(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

@Composable
internal fun TourChip(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Int = 44) {
    Box(
        modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(RecallSurfaceHigh).border(1.dp, RecallOutline, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size((size * 0.5f).dp), tint = tint) }
}

// 1. Where I Put It: a pin lands, ripples out, and the things around it bob gently.
@Composable
private fun PlacesArt(active: Boolean, reduceMotion: Boolean, tint: Color) {
    val t = rememberPhase(active, reduceMotion, 3600)
    val drop = FastOutSlowInEasing.transform(segment(t, 0f, 0.3f))
    val ripple = segment(t, 0.28f, 0.9f)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.62f)
            for (i in 0..1) {
                val p = (ripple - i * 0.22f).coerceIn(0f, 1f)
                drawCircle(tint.copy(alpha = (1f - p) * 0.5f), radius = 16.dp.toPx() + p * 70.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
            }
            drawCircle(tint.copy(alpha = 0.9f), radius = 5.dp.toPx(), center = c)
        }
        // Pin falls from above and settles with a tiny overshoot.
        val settle = if (drop < 1f) 0f else sin(segment(t, 0.3f, 0.45f) * PI.toFloat()) * -6f
        Icon(Icons.Outlined.Place, null, Modifier.size(56.dp).offset(y = (-34).dp + ((1f - drop) * -70f).dp + settle.dp), tint = tint)
        TourChip(Icons.Outlined.VpnKey, RecallTextSecondary, Modifier.offset(x = (-78).dp, y = (-52 + 6 * wave(t)).dp))
        TourChip(Icons.Outlined.Description, RecallTextSecondary, Modifier.offset(x = 78.dp, y = (-40 + 6 * wave(t, 0.5f)).dp))
    }
}

// 2. Reminders: the alarm swings and a reminder card slides in and ticks off.
@Composable
private fun ReminderArt(active: Boolean, reduceMotion: Boolean, tint: Color) {
    val t = rememberPhase(active, reduceMotion, 4200)
    val swing = if (t in 0.05f..0.3f) sin(segment(t, 0.05f, 0.3f) * 6f * PI.toFloat()) * 14f * (1f - segment(t, 0.05f, 0.3f)) else 0f
    val ring = segment(t, 0.05f, 0.4f)
    val cardIn = FastOutSlowInEasing.transform(segment(t, 0.3f, 0.5f))
    val done = FastOutSlowInEasing.transform(segment(t, 0.65f, 0.75f))
    val out = segment(t, 0.92f, 1f)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.36f)
            drawCircle(tint.copy(alpha = (1f - ring) * 0.45f), radius = 26.dp.toPx() + ring * 44.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
        }
        Icon(Icons.Outlined.Alarm, null, Modifier.size(52.dp).offset(y = (-52).dp).rotate(swing), tint = tint)
        Row(
            Modifier.offset(y = (38 + (1f - cardIn) * 28).dp).alpha(cardIn * (1f - out)).fillMaxWidth(0.78f)
                .clip(RoundedCornerShape(16.dp)).background(RecallSurfaceHigh).border(1.dp, RecallOutline, RoundedCornerShape(16.dp)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(RecallSuccess.copy(alpha = 0.14f + 0.86f * done)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Check, null, Modifier.size(16.dp).scale(done), tint = RecallOnAccent)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Call Rahul", style = MaterialTheme.typography.titleMedium, color = RecallTextPrimary)
                Text("Today · 6:00 PM", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
            }
        }
    }
}

// 3. Ask Recall: a question types itself out, then the answer rises beneath it.
@Composable
private fun AskArt(active: Boolean, reduceMotion: Boolean) {
    val t = rememberPhase(active, reduceMotion, 6000)
    val question = "Where is my passport?"
    val typed = if (reduceMotion || !active) question.length else (segment(t, 0.05f, 0.4f) * question.length).toInt()
    val showCaret = !reduceMotion && active && t < 0.45f && ((t * 40).toInt() % 2 == 0 || typed < question.length)
    val answerIn = FastOutSlowInEasing.transform(segment(t, 0.5f, 0.62f))
    val out = segment(t, 0.93f, 1f)
    Column(Modifier.fillMaxWidth(0.82f).alpha(1f - out), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(RecallSurfaceHigh).border(1.dp, RecallOutline, RoundedCornerShape(24.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = RecallTextSecondary)
            Text(question.take(typed) + if (showCaret) "|" else "", style = MaterialTheme.typography.bodyMedium, color = RecallTextPrimary, maxLines = 1)
        }
        Column(
            Modifier.offset(y = ((1f - answerIn) * 16).dp).alpha(answerIn).fillMaxWidth()
                .clip(RoundedCornerShape(18.dp)).background(RecallSurface).border(BorderStroke(1.dp, Color(0xFFE83A2E).copy(alpha = 0.5f)), RoundedCornerShape(18.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Place, null, Modifier.size(16.dp), tint = Color(0xFFE83A2E))
                Text("Where I Put It", style = MaterialTheme.typography.labelMedium, color = Color(0xFFE83A2E))
            }
            Text("Blue suitcase, bedroom shelf", style = MaterialTheme.typography.titleMedium, color = RecallTextPrimary)
        }
    }
}

// 4. Paperwork: three category cards fan out and float, each with its own status chip.
@Composable
private fun PaperworkArt(active: Boolean, reduceMotion: Boolean) {
    val t = rememberPhase(active, reduceMotion, 4800)
    val cards = listOf(
        Triple(RecallCategory.Receipts, Icons.Outlined.Description, "Receipt"),
        Triple(RecallCategory.Warranties, Icons.Outlined.VerifiedUser, "Warranty"),
        Triple(RecallCategory.Subscriptions, Icons.Outlined.Autorenew, "Renews soon"),
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        cards.forEachIndexed { i, (category, icon, label) ->
            val bob = 6f * wave(t, i / 3f)
            val angle = (i - 1) * 7f
            Row(
                Modifier.offset(x = ((i - 1) * 10).dp, y = ((i - 1) * 62 + bob - 4).dp).rotate(angle).fillMaxWidth(0.66f)
                    .clip(RoundedCornerShape(16.dp)).background(RecallSurfaceHigh).border(1.dp, category.tint.copy(alpha = 0.45f), RoundedCornerShape(16.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(category.tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(18.dp), tint = category.tint)
                }
                Text(label, style = MaterialTheme.typography.titleSmall, color = RecallTextPrimary)
            }
        }
    }
}

// 5. Privacy: a lock sits inside a slowly turning dashed ring, on a phone that never leaves your hands.
@Composable
private fun PrivacyArt(active: Boolean, reduceMotion: Boolean, tint: Color) {
    val t = rememberPhase(active, reduceMotion, 9000)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = 78.dp.toPx()
            val dash = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 9.dp.toPx()), phase = -t * 16.dp.toPx() * 10)
            drawCircle(tint.copy(alpha = 0.55f), radius = r, center = c, style = Stroke(1.5.dp.toPx(), pathEffect = dash))
            val a = t * 2f * PI.toFloat()
            drawCircle(tint, radius = 4.dp.toPx(), center = Offset(c.x + r * cos(a), c.y + r * sin(a)))
        }
        Box(
            Modifier.size(92.dp).scale(1f + 0.03f * wave(t, 0f)).clip(RoundedCornerShape(28.dp)).background(RecallSurfaceHigh).border(1.dp, RecallOutline, RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Lock, null, Modifier.size(40.dp), tint = tint) }
        TourChip(Icons.Outlined.PhoneAndroid, RecallTextSecondary, Modifier.offset(x = (-86).dp, y = (74).dp), size = 40)
        TourChip(Icons.Outlined.CreditCard, RecallTextSecondary, Modifier.offset(x = 88.dp, y = (-70).dp), size = 40)
    }
}

// 6. Share and delete: a card is swiped right (Share) and then left (Delete), exactly as it works on every Library card.
@Composable
private fun ShareDeleteArt(active: Boolean, reduceMotion: Boolean) {
    val t = rememberPhase(active, reduceMotion, 5600)
    val right = FastOutSlowInEasing.transform(segment(t, 0.06f, 0.26f)) * (1f - FastOutSlowInEasing.transform(segment(t, 0.40f, 0.50f)))
    val left = FastOutSlowInEasing.transform(segment(t, 0.56f, 0.76f)) * (1f - FastOutSlowInEasing.transform(segment(t, 0.90f, 1f)))
    val dx = right - left
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(0.72f).height(76.dp)) {
        if (dx != 0f) {
            val sharing = dx > 0f
            val content = if (sharing) colors.onPrimary else colors.onError
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(if (sharing) colors.primary else colors.error).padding(horizontal = 18.dp),
                contentAlignment = if (sharing) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(if (sharing) Icons.Outlined.Share else Icons.Outlined.Delete, null, Modifier.size(22.dp), tint = content)
                    Text(if (sharing) "Share" else "Delete", color = content, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium))
                }
            }
        }
        Row(
            Modifier.offset(x = (dx * 56f).dp).fillMaxSize().clip(RoundedCornerShape(16.dp)).background(RecallSurfaceHigh)
                .border(1.dp, RecallOutline, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TourChip(Icons.Outlined.Description, RecallCategory.Receipts.tint, size = 40)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Electricity bill", style = MaterialTheme.typography.titleMedium, color = RecallTextPrimary)
                Text("Receipt", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
            }
        }
        // A fingertip that follows the card, so it reads as a gesture.
        Box(
            Modifier.align(Alignment.Center).offset(x = (dx * 56f).dp, y = 24.dp).size(26.dp).clip(CircleShape)
                .background(RecallTextPrimary.copy(alpha = 0.16f)).border(1.dp, RecallTextPrimary.copy(alpha = 0.4f), CircleShape),
        )
    }
}
