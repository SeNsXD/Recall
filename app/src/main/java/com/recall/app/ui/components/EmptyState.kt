package com.recall.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallMotion
import com.recall.app.ui.theme.RecallShapeTokens

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 16.dp),
        shape = RecallShapeTokens.CardHero,
        color = cs.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(cs.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(26.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = cs.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val EmptyStateHeightFraction = 0.60f

@Composable
fun RecallEmptyState(
    tint: Color,
    illustration: @Composable () -> Unit,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val animationsOff = rememberAnimationsOff()
    val visible = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(140)
        if (animationsOff) visible.snapTo(1f)
        else visible.animateTo(1f, RecallMotion.EffectsFloat)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 24.dp)
            .graphicsLayer { alpha = visible.value }
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier
                .size(204.dp, 180.dp)
                .clearAndSetSemantics {},
            shape = RecallShapeTokens.CardHero,
            color = cs.surfaceContainerLow,
        ) {
            Box(contentAlignment = Alignment.Center) {
                FloatingLayer(enabled = !animationsOff, content = illustration)
            }
        }
        Text(
            title,
            modifier = Modifier.padding(top = 18.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = cs.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            message,
            modifier = Modifier.padding(top = 8.dp).widthIn(max = 280.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun RecallEmptyState(
    tint: Color,
    art: EmptyStateArt,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    RecallEmptyState(
        tint = tint,
        illustration = { EmptyStateIllustration(art, tint) },
        title = title,
        message = message,
        modifier = modifier,
    )
}

fun LazyListScope.recallEmptyStateItem(
    tint: Color,
    art: EmptyStateArt,
    title: String,
    message: String,
    key: Any = "recall-empty-state",
) {
    item(key = key) {
        RecallEmptyState(tint, art, title, message, Modifier.fillParentMaxHeight(EmptyStateHeightFraction))
    }
}

@Composable
private fun FloatingLayer(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val transition = rememberInfiniteTransition(label = "emptyStateFloat")
    val offset by transition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2000, easing = EaseInOut), RepeatMode.Reverse),
        label = "emptyStateFloatOffset",
    )
    val density = LocalDensity.current.density
    Box(Modifier.graphicsLayer { translationY = offset * density }) { content() }
}

@Composable
private fun rememberAnimationsOff(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}
