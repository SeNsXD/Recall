package com.recall.app.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

/** Child-owned gestures and text inputs can opt out without intercepting any pointer events. */
class PageSwipeRegions {
    val exclusions = mutableMapOf<Any, Rect>()
    var hostOrigin = Offset.Zero
    var gestureAllowed by mutableStateOf(true)
}

/**
 * Tapping a tab no longer slides across the pages in between: it jumps to the page and the page rises in
 * (from below, fading in, growing to full size). The glow line under the tabs still glides to the new tab.
 * Swiping with a finger is unchanged. This carries the tap from the tab bar to the pager and the glow line.
 */
class TabRise {
    var tick by mutableIntStateOf(0)
    var gliding by mutableStateOf(false)
}

/** The glow line position: follows the pager while swiping, and glides smoothly with spring physics when a tab was tapped. */
@Composable
fun rememberGlideIndicator(target: Float?, rise: TabRise): Float? {
    val shown = remember { Animatable(target ?: 0f) }
    LaunchedEffect(target, rise.gliding) {
        if (target == null) return@LaunchedEffect
        if (rise.gliding) {
            shown.animateTo(
                target,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            )
        } else {
            shown.snapTo(target)
        }
    }
    return when {
        target == null -> null
        rise.gliding || shown.isRunning -> shown.value
        else -> target
    }
}

val LocalPageSwipeRegions = staticCompositionLocalOf<PageSwipeRegions?> { null }
val LocalRootPageActive = compositionLocalOf { true }

fun Modifier.excludeFromPageSwipe(): Modifier = composed {
    val regions = LocalPageSwipeRegions.current
    val key = remember { Any() }
    DisposableEffect(regions) { onDispose { regions?.exclusions?.remove(key) } }
    onGloballyPositioned { regions?.exclusions?.set(key, it.boundsInRoot()) }
}

/** Gate at DOWN without consuming child events; the pager handles dragging and settling. */
fun Modifier.pagerGestureEligibility(regions: PageSwipeRegions): Modifier = onGloballyPositioned { regions.hostOrigin = it.boundsInRoot().topLeft }
    .pointerInput(regions) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
            val start = down.position
            regions.gestureAllowed=start.y>=size.height*.30f && start.x>=24.dp.toPx() && start.x<=size.width-24.dp.toPx() &&
                regions.exclusions.values.none { it.contains(start+regions.hostOrigin) }
            do {
                val event=awaitPointerEvent(PointerEventPass.Initial)
                if(event.changes.count { it.pressed }>1)regions.gestureAllowed=false
            } while(event.changes.any { it.pressed })
            // Keep eligibility through UP/fling; the next DOWN chooses its own eligibility.
        }
    }

/**
 * Root page pager. All motion is applied inside graphicsLayer blocks (draw phase), so swiping never recomposes a screen.
 * Swipe: pages move normally; the page leaving and the page arriving fade slightly and scale 95% to 100%.
 * Reading gestureAllowed here keeps that state read local to the pager instead of recomposing the whole app on every touch.
 */
@Composable
fun RootPager(
    pagerState: PagerState,
    swipeEnabled: () -> Boolean,
    regions: PageSwipeRegions,
    stateHolder: SaveableStateHolder,
    pageKey: (Int) -> Any = { it },
    rise: TabRise = remember { TabRise() },
    // False while the opening animation is still on screen: composing the other tabs then froze the fade for ~1 second.
    preloadTabs: Boolean = true,
    pageContent: @Composable (page: Int, active: Boolean) -> Unit,
) {
    val riseProgress = remember { Animatable(1f) }
    LaunchedEffect(rise) {
        snapshotFlow { rise.tick }.drop(1).collectLatest {
            riseProgress.snapTo(0f)
            riseProgress.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            )
        }
    }
    val latestSwipeEnabled by rememberUpdatedState(swipeEnabled)
    // derivedStateOf: only a real true/false change recomposes the pager, not every page change or touch.
    val userScroll by remember { derivedStateOf { latestSwipeEnabled() && regions.gestureAllowed } }
    // Quicker, non-bouncy settle and a shorter drag to commit (defaults feel sluggish).
    val fling = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        snapPositionalThreshold = .3f,
    )
    // Only the first page is composed up front, so Today appears quickly. The other pages are added one at a time once
    // the opening animation is gone (see [preloadTabs]) and the screen is drawing smoothly, so a tab's first
    // composition never lands on the opening fade or on a swipe that is already under way.
    var preload by remember { mutableIntStateOf(0) }
    LaunchedEffect(pagerState.pageCount, preloadTabs) {
        if (!preloadTabs) return@LaunchedEffect
        delay(400)
        for (n in 1 until pagerState.pageCount) {
            // Wait for a calm moment: a few quick frames in a row, and no finger swiping the pager.
            withTimeoutOrNull(1500) { awaitSmoothFrames() }
            if (pagerState.isScrollInProgress) {
                snapshotFlow { pagerState.isScrollInProgress }.first { !it }
                withTimeoutOrNull(1500) { awaitSmoothFrames() }
            }
            preload = n
            delay(200)
        }
    }
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = preload,
        flingBehavior = fling,
        userScrollEnabled = userScroll,
        key = { it },
    ) { page ->
        stateHolder.SaveableStateProvider(pageKey(page)) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val a = abs(offset).coerceIn(0f, 1f)
                alpha = 1f - .35f * a
                // Pages stay side by side (never overlap, so nothing ghosts through); the outgoing/incoming page just softens.
                var sc = 1f - .05f * a
                // A tapped tab: the page rises in from below. It starts at 12% so there is never a dark blank flash.
                val r = riseProgress.value
                if (r < 1f && page == pagerState.currentPage) {
                    translationY = (1f - r) * 28.dp.toPx()
                    alpha *= .12f + .88f * r
                    sc *= .965f + .035f * r
                }
                scaleX = sc
                scaleY = sc
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }) { pageContent(page, pagerState.settledPage == page) }
        }
    }
}

/** Suspends until [frames] frames in a row were drawn within [maxFrameMs] of each other (the main thread is idle). */
private suspend fun awaitSmoothFrames(frames: Int = 6, maxFrameMs: Long = 24L) {
    var last = withFrameNanos { it }
    var smooth = 0
    while (smooth < frames) {
        val now = withFrameNanos { it }
        smooth = if ((now - last) / 1_000_000L <= maxFrameMs) smooth + 1 else 0
        last = now
    }
}
