package com.recall.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.recall.app.R
import com.recall.app.ui.navigation.TopLevelDestination
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallSharedVaultTint
import kotlinx.coroutines.launch
import kotlin.math.max

private val TipGreen = Color(0xFF58D68D)

@Composable
fun UpdateTipsScreen(onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pages = 2
    val pagerState = rememberPagerState { pages }
    val scope = rememberCoroutineScope()

    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "What's new",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onSurface,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { page ->
                val active = pagerState.currentPage == page
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (page) {
                        0 -> NavBarTipPage(colors, active)
                        1 -> SharedVaultTipPage(colors, active)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pages) { i ->
                    val active = pagerState.currentPage == i
                    Box(
                        Modifier.padding(horizontal = 3.dp).height(5.dp).width(if (active) 20.dp else 5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.3f)),
                    )
                }
            }
            if (pagerState.currentPage < pages - 1) {
                Button(
                    onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Next") }
            } else {
                Button(
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Got it") }
            }
            if (pagerState.currentPage < pages - 1) {
                TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Skip") }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Animation helpers. Every scene is driven by one looping progress value p (0..1).
// ---------------------------------------------------------------------------------------------

private fun seg(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)
private fun ease(t: Float) = t * t * (3f - 2f * t)
private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

@Composable
private fun TipPageTemplate(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    content: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(iconTint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(32.dp), tint = iconTint)
    }
    Text(title, style = MaterialTheme.typography.headlineSmall, color = colors.onSurface, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(body, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    content()
}

/** Plays [scene] in a loop while [active], with a one-line caption that follows the animation. */
@Composable
private fun AnimatedGuide(
    durationMs: Int,
    active: Boolean,
    caption: (Float) -> String,
    scene: @Composable (Float) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            while (true) {
                progress.snapTo(0f)
                progress.animateTo(1f, tween(durationMs, easing = LinearEasing))
            }
        }
    }
    val p = progress.value
    scene(p)
    Crossfade(targetState = caption(p), label = "tipCaption") { text ->
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        )
    }
}

/** A touch dot with an optional expanding ring. Place inside a Box; x and y are dp from its top-left. */
@Composable
private fun Finger(x: Float, y: Float, press: Float, ring: Float, alpha: Float, colors: ColorScheme) {
    if (alpha <= 0.01f) return
    val ringSize = 36f + 46f * ring
    Box(
        Modifier.offset((x - ringSize / 2f).dp, (y - ringSize / 2f).dp).size(ringSize.dp)
            .graphicsLayer { this.alpha = alpha * (if (ring > 0f) 1f - ring else 0f) * 0.8f }
            .border(2.dp, colors.primary, CircleShape),
    )
    Box(
        Modifier.offset((x - 18f).dp, (y - 18f).dp).size(36.dp)
            .graphicsLayer {
                this.alpha = alpha
                val sc = 1f - 0.18f * press
                scaleX = sc
                scaleY = sc
            }
            .background(Color.White.copy(alpha = 0.38f), CircleShape)
            .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
    )
}

// ---------------------------------------------------------------------------------------------
// Page 1: change a nav bar button
// ---------------------------------------------------------------------------------------------

@Composable
private fun NavBarTipPage(colors: ColorScheme, active: Boolean) {
    TipPageTemplate(
        icon = Icons.Outlined.Navigation,
        iconTint = colors.primary,
        title = "Change a nav bar button",
        body = "Put any Library card on your bottom bar.",
    ) {
        AnimatedGuide(
            durationMs = 6800,
            active = active,
            caption = { p ->
                when {
                    p < 0.18f -> "Find the 4th button"
                    p < 0.44f -> "Touch and hold it"
                    p < 0.70f -> "Pick any Library card"
                    else -> "Shared Vault is now on your bar"
                }
            },
        ) { p -> NavBarScene(p, colors) }
    }
}

@Composable
private fun NavBarScene(p: Float, colors: ColorScheme) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(210.dp)) {
        val w = maxWidth.value
        val swap = ease(seg(p, 0.68f, 0.74f))
        val press = max(
            seg(p, 0.16f, 0.20f) * (1f - seg(p, 0.40f, 0.44f)),
            seg(p, 0.62f, 0.65f) * (1f - seg(p, 0.65f, 0.68f)),
        )
        val pickerA = ease(seg(p, 0.34f, 0.44f)) * (1f - ease(seg(p, 0.66f, 0.76f)))
        val chipHot = seg(p, 0.58f, 0.62f)

        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(76.dp),
            shape = RoundedCornerShape(22.dp),
            color = colors.surfaceVariant.copy(alpha = 0.7f),
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TopLevelDestination.entries.forEach { d ->
                    val target = d == TopLevelDestination.Reminders
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (target) colors.primary.copy(alpha = 0.08f + 0.14f * press + 0.10f * swap) else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (target) {
                                Icon(d.icon, null, Modifier.size(22.dp).graphicsLayer { alpha = 1f - swap }, tint = colors.onSurfaceVariant)
                                Icon(Icons.Outlined.Share, null, Modifier.size(22.dp).graphicsLayer { alpha = swap }, tint = colors.primary)
                            } else {
                                Icon(d.icon, null, Modifier.size(22.dp), tint = colors.onSurfaceVariant)
                            }
                        }
                        Text(
                            if (target && swap > 0.5f) "Vault" else d.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (target && swap > 0.5f) colors.primary else colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Surface(
            Modifier.align(Alignment.TopCenter).fillMaxWidth(0.92f).height(100.dp)
                .graphicsLayer {
                    alpha = pickerA
                    val sc = 0.9f + 0.1f * pickerA
                    scaleX = sc
                    scaleY = sc
                },
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceVariant,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Swap navigation card", style = MaterialTheme.typography.labelLarge, color = colors.onSurface, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Receipts", "Passwords", "Shared Vault").forEachIndexed { i, label ->
                        val hot = i == 2
                        Surface(
                            Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = if (hot) colors.primary.copy(alpha = 0.10f + 0.20f * chipHot) else colors.surface.copy(alpha = 0.6f),
                        ) {
                            Box(Modifier.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        val barTop = 134f
        val tabX = 6f + (w - 12f) / 5f * 3.5f
        val tabY = barTop + 29f
        val chipW = (w * 0.92f - 24f - 16f) / 3f
        val chipX = w * 0.04f + 12f + 2f * (chipW + 8f) + chipW / 2f
        val chipY = 66f
        val toTab = ease(seg(p, 0f, 0.18f))
        val toChip = ease(seg(p, 0.44f, 0.62f))
        val fx = mix(mix(w * 0.95f, tabX, toTab), chipX, toChip)
        val fy = mix(mix(205f, tabY, toTab), chipY, toChip)
        val ring = if (p < 0.5f) seg(p, 0.18f, 0.40f) else seg(p, 0.62f, 0.70f)
        Finger(fx, fy, press, ring, seg(p, 0f, 0.05f) * (1f - seg(p, 0.78f, 0.84f)), colors)
    }
}

// ---------------------------------------------------------------------------------------------
// Page 2: Shared Vault
// ---------------------------------------------------------------------------------------------

@Composable
private fun SharedVaultTipPage(colors: ColorScheme, active: Boolean) {
    TipPageTemplate(
        icon = Icons.Outlined.Share,
        iconTint = RecallSharedVaultTint,
        title = "Shared Vault",
        body = "A private inbox for everything you share to Recall.",
    ) {
        AnimatedGuide(
            durationMs = 8400,
            active = active,
            caption = { p ->
                when {
                    p < 0.20f -> "Share from any app"
                    p < 0.50f -> "Choose Recall (Shared Vault)"
                    p < 0.66f -> "It lands in your private inbox"
                    p < 0.86f -> "Recall suggests a category. Tap Organize"
                    else -> "Moved to Receipts"
                }
            },
        ) { p -> VaultScene(p, colors) }
    }
}

@Composable
private fun VaultScene(p: Float, colors: ColorScheme) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(22.dp)).background(colors.surfaceVariant.copy(alpha = 0.4f)),
    ) {
        val w = maxWidth.value
        val vaultA = ease(seg(p, 0.50f, 0.58f))
        val sheetY = (1f - ease(seg(p, 0.20f, 0.30f)) + ease(seg(p, 0.42f, 0.50f))).coerceIn(0f, 1f) * 110f
        val itemA = ease(seg(p, 0.56f, 0.66f))
        val moved = ease(seg(p, 0.86f, 0.92f))
        val sharePress = seg(p, 0.12f, 0.15f) * (1f - seg(p, 0.15f, 0.20f))
        val vaultPress = seg(p, 0.42f, 0.45f) * (1f - seg(p, 0.45f, 0.50f))
        val orgPress = seg(p, 0.78f, 0.81f) * (1f - seg(p, 0.81f, 0.85f))

        // Another app, with a photo and a Share button
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - vaultA }) {
            Box(
                Modifier.offset((w * 0.2f).dp, 18.dp).size((w * 0.6f).dp, 110.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.5f), RecallSharedVaultTint.copy(alpha = 0.5f)))),
            )
            Box(
                Modifier.offset((w * 0.8f - 36f).dp, 132.dp).size(36.dp)
                    .background(colors.primary.copy(alpha = 0.12f + 0.2f * sharePress), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Share, null, Modifier.size(18.dp), tint = colors.onSurface) }
            Surface(
                Modifier.offset(0.dp, (130f + sheetY).dp).fillMaxWidth().height(100.dp),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = colors.surfaceVariant,
            ) {
                Row(Modifier.fillMaxSize().padding(top = 16.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(colors.surface.copy(alpha = 0.7f + 0.3f * vaultPress)),
                            contentAlignment = Alignment.Center,
                        ) { Image(painterResource(R.drawable.ic_recall_shared_vault), null, Modifier.size(28.dp)) }
                    }
                    repeat(2) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(colors.onSurfaceVariant.copy(alpha = 0.14f)))
                        }
                    }
                }
            }
        }

        // Shared Vault, with the item waiting and the Organize button
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = vaultA }) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(painterResource(R.drawable.ic_recall_shared_vault), null, Modifier.size(22.dp))
                    Column {
                        Text("Shared Vault", style = MaterialTheme.typography.titleSmall, color = colors.onSurface, fontWeight = FontWeight.Bold)
                        Text("Private share inbox", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
                Surface(
                    Modifier.fillMaxWidth().graphicsLayer { alpha = itemA; translationY = (1f - itemA) * -24f },
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface.copy(alpha = 0.7f),
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.5f), RecallSharedVaultTint.copy(alpha = 0.5f)))),
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Receipt.jpg", style = MaterialTheme.typography.labelLarge, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (moved > 0.5f) "Moved to Receipts" else "Suggested: Receipts",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (moved > 0.5f) TipGreen else colors.onSurfaceVariant,
                            )
                        }
                        if (moved > 0.5f) Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = TipGreen)
                    }
                }
            }
            Surface(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).width(140.dp).height(40.dp)
                    .graphicsLayer { val sc = 1f - 0.08f * orgPress; scaleX = sc; scaleY = sc },
                shape = CircleShape,
                color = colors.primary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Organize", style = MaterialTheme.typography.labelLarge, color = colors.onPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }

        val shareX = w * 0.8f - 18f
        val a = ease(seg(p, 0f, 0.12f))
        val b = ease(seg(p, 0.30f, 0.42f))
        val c = ease(seg(p, 0.62f, 0.76f))
        val fx = mix(mix(mix(w * 0.9f, shareX, a), w / 6f, b), w / 2f, c)
        val fy = mix(mix(mix(205f, 150f, a), 170f, b), 192f, c)
        val ring = when {
            p < 0.25f -> seg(p, 0.12f, 0.22f)
            p < 0.60f -> seg(p, 0.42f, 0.52f)
            else -> seg(p, 0.78f, 0.88f)
        }
        Finger(fx, fy, max(sharePress, max(vaultPress, orgPress)), ring, seg(p, 0f, 0.05f) * (1f - seg(p, 0.86f, 0.90f)), colors)
    }
}
