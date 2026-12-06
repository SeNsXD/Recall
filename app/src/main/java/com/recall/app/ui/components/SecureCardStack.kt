package com.recall.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.recall.app.data.SecureCardFields
import com.recall.app.ui.navigation.excludeFromPageSwipe
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** One saved card in the stack. */
data class SecureStackItem(val id: Long, val fields: SecureCardFields?)

/**
 * "Your Cards" grid view: every card piled on top of each other, like the Home screen deck.
 * Swipe the top card left or right to send it to the back and bring up the next one. Tap the top card to open it.
 */
@Composable
fun SecureCardStack(items: List<SecureStackItem>, onOpen: (SecureStackItem) -> Unit) {
    val n = items.size
    if (n == 0) return
    val hasAddress = items.any { !it.fields?.address.isNullOrBlank() }
    val cardHeight = if (hasAddress) 228.dp else 188.dp
    @Composable fun render(item: SecureStackItem, interactive: Boolean) {
        // Keyed by card id so a card's "show number" state never jumps to a different card.
        key(item.id) {
            SecureCardView(item.fields, onClick = { if (interactive) onOpen(item) }, modifier = Modifier.height(cardHeight), showExtras = true)
        }
    }
    if (n == 1) {
        render(items[0], true)
        return
    }
    var top by remember { mutableIntStateOf(0) }
    if (top >= n) top = 0
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thresholdPx = with(density) { 90.dp.toPx() }
    val screenPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val peek = 12.dp
    val depth = minOf(n, 3)
    val progress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
    val exit = (abs(offsetX.value) / screenPx).coerceIn(0f, 1f)

    Column(Modifier.fillMaxWidth().excludeFromPageSwipe()) {
        Box(Modifier.fillMaxWidth().padding(bottom = peek * (depth - 1))) {
            // Cards behind the top one, drawn back to front. They grow toward the front as the top card is dragged away.
            for (layer in depth - 1 downTo 1) {
                val eff = layer - progress
                val item = items[(top + layer) % n]
                Box(
                    Modifier.fillMaxWidth().graphicsLayer {
                        transformOrigin = TransformOrigin(.5f, 1f)
                        scaleX = 1f - .06f * eff
                        scaleY = 1f - .02f * eff
                        translationY = peek.toPx() * eff
                    },
                ) {
                    render(item, false)
                    Box(
                        Modifier.matchParentSize().clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = .30f * eff.coerceIn(0f, 2f) / 2f)),
                    )
                }
            }
            // Top card.
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = offsetX.value
                        translationY = -abs(offsetX.value) * .03f
                        rotationZ = offsetX.value / screenPx * 7f
                        alpha = 1f - .55f * exit
                    }
                    .pointerInput(n) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    if (abs(offsetX.value) > thresholdPx) {
                                        val dir = sign(offsetX.value)
                                        offsetX.animateTo(
                                            dir * screenPx * 1.1f,
                                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                                        )
                                        top = (top + 1) % n
                                        offsetX.snapTo(0f)
                                    } else {
                                        offsetX.animateTo(0f, spring(dampingRatio = .65f, stiffness = 400f))
                                    }
                                }
                            },
                            onDragCancel = { scope.launch { offsetX.animateTo(0f, spring()) } },
                            onHorizontalDrag = { change, dx ->
                                change.consume()
                                scope.launch { offsetX.snapTo(offsetX.value + dx) }
                            },
                        )
                    },
            ) { render(items[top], true) }
        }
        // Page dots: the current card is a wider pill.
        val colors = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            repeat(n) { i ->
                val active = i == top
                Box(
                    Modifier.padding(horizontal = 3.dp).height(5.dp).width(if (active) 16.dp else 5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) colors.primary else colors.onSurfaceVariant.copy(alpha = .30f)),
                )
            }
        }
    }
}
