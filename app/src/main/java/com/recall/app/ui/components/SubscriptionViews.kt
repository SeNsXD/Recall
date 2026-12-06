package com.recall.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.ui.navigation.excludeFromPageSwipe
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Cards piled on top of each other, like the Home deck and Your Cards. Swipe the top card left or right to send it
 * to the back and bring up the next one; tap the top card to open it. [content] draws one card; [interactive] is
 * true only for the top card.
 */
@Composable
fun <T> SwipeCardStack(
    items: List<T>,
    itemKey: (T) -> Any,
    cornerRadius: Dp = 18.dp,
    content: @Composable (item: T, interactive: Boolean) -> Unit,
) {
    val n = items.size
    if (n == 0) return
    @Composable fun render(item: T, interactive: Boolean) {
        key(itemKey(item)) { content(item, interactive) }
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
                        Modifier.matchParentSize().clip(RoundedCornerShape(cornerRadius))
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

/** Subscriptions, first view: all of them piled up as one swipeable stack. */
@Composable
fun SubscriptionStack(subs: List<KnowledgeEntity>, onOpen: (KnowledgeEntity) -> Unit) {
    key(subs.map { it.id }) {
        SwipeCardStack(subs, itemKey = { it.id }) { sub, interactive ->
            SubscriptionCard(sub, onOpen = { if (interactive) onOpen(sub) }, modifier = Modifier.height(184.dp))
        }
    }
}

/**
 * Subscriptions, second view: one line with the name and the days left, and an arrow that drops the price,
 * plan and date down. Tap the opened part for the full details.
 */
@Composable
fun SubscriptionFoldedCard(sub: KnowledgeEntity, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val details = remember(sub.id, sub.title, sub.note, sub.amount, sub.renewsAt, sub.expiresAt) { SubscriptionDetails.of(sub) }
    val brand = remember(sub.title) { brandFor(sub.title) }
    var expanded by rememberSaveable(sub.id) { mutableStateOf(false) }
    val arrow by animateFloatAsState(
        if (expanded) 180f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "subArrow",
    )
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(brand?.top ?: Color(0xFF5B4BD6), brand?.bottom ?: Color(0xFF2E2A7A)))),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubscriptionIcon(brand, 34.dp)
            Text(
                sub.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(
                (if (details.ended) "Expired" else details.daysLine) ?: "No date", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                modifier = Modifier.background(Color.White.copy(alpha = .2f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Icon(
                Icons.Outlined.KeyboardArrowDown, if (expanded) "Collapse ${sub.title}" else "Expand ${sub.title}",
                tint = Color.White, modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = arrow },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) +
                fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
            exit = shrinkVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) +
                fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
        ) {
            Column(
                Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (details.price != null) Text(
                    buildAnnotatedString {
                        append(details.price)
                        details.perUnit?.let {
                            withStyle(SpanStyle(fontSize = 13.sp, color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.Normal)) { append(" / $it") }
                        }
                    },
                    color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                ) else Text("No amount saved", color = Color.White.copy(alpha = .7f), fontSize = 14.sp)
                val planLine = listOfNotNull(details.plan?.let { "$it plan" }, details.payment?.let { "Paid via $it" }).joinToString(" · ")
                if (planLine.isNotEmpty()) Text(planLine, color = Color.White.copy(alpha = .8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(details.dateLine ?: "No date set", color = Color.White.copy(alpha = .85f), fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
