package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.SocialLink
import java.time.LocalDate

data class SocialsDailyTheme(
    val gradient: List<Color>,
    val glow: Color,
    val linkCircle: Color,
    val linkIcon: Color,
    val countPillText: Color,
    val dotColor: Color,
    val decorType: Int,
)

private val SocialsThemes = listOf(
    // 0: Electric Indigo (Classic Cobalt)
    SocialsDailyTheme(
        gradient = listOf(Color(0xFF2F6BE8), Color(0xFF2A4FD6), Color(0xFF4338CA)),
        glow = Color(0xFF93C5FD),
        linkCircle = Color(0xFFE6EEFF),
        linkIcon = Color(0xFF2A4FD6),
        countPillText = Color(0xFF1E3A8A),
        dotColor = Color(0xFF2F6BE8),
        decorType = 0,
    ),
    // 1: Cyber Violet (Purple Dream)
    SocialsDailyTheme(
        gradient = listOf(Color(0xFF7C3AED), Color(0xFF6D28D9), Color(0xFF4C1D95)),
        glow = Color(0xFFC4B5FD),
        linkCircle = Color(0xFFF3E8FF),
        linkIcon = Color(0xFF7C3AED),
        countPillText = Color(0xFF4C1D95),
        dotColor = Color(0xFF8B5CF6),
        decorType = 1,
    ),
    // 2: Deep Caribbean (Turquoise Cyan)
    SocialsDailyTheme(
        gradient = listOf(Color(0xFF0284C7), Color(0xFF0369A1), Color(0xFF0C4A6E)),
        glow = Color(0xFF7DD3FC),
        linkCircle = Color(0xFFE0F2FE),
        linkIcon = Color(0xFF0284C7),
        countPillText = Color(0xFF0C4A6E),
        dotColor = Color(0xFF0284C7),
        decorType = 2,
    ),
    // 3: Neon Magenta (Sunset Bloom)
    SocialsDailyTheme(
        gradient = listOf(Color(0xFFDB2777), Color(0xFFBE185D), Color(0xFF831843)),
        glow = Color(0xFFF472B6),
        linkCircle = Color(0xFFFCE7F3),
        linkIcon = Color(0xFFDB2777),
        countPillText = Color(0xFF831843),
        dotColor = Color(0xFFEC4899),
        decorType = 3,
    ),
    // 4: Emerald Mint (Aurora Teal)
    SocialsDailyTheme(
        gradient = listOf(Color(0xFF059669), Color(0xFF047857), Color(0xFF064E3B)),
        glow = Color(0xFF6EE7B7),
        linkCircle = Color(0xFFD1FAE5),
        linkIcon = Color(0xFF059669),
        countPillText = Color(0xFF064E3B),
        dotColor = Color(0xFF10B981),
        decorType = 1,
    ),
    // 5: Solar Amber (Golden Ember)
    SocialsDailyTheme(
        gradient = listOf(Color(0xFFD97706), Color(0xFFB45309), Color(0xFF78350F)),
        glow = Color(0xFFFCD34D),
        linkCircle = Color(0xFFFEF3C7),
        linkIcon = Color(0xFFD97706),
        countPillText = Color(0xFF78350F),
        dotColor = Color(0xFFF59E0B),
        decorType = 0,
    ),
    // 6: Midnight Stellar (Cosmic Slate)
    SocialsDailyTheme(
        gradient = listOf(Color(0xFF334155), Color(0xFF1E293B), Color(0xFF0F172A)),
        glow = Color(0xFF93C5FD),
        linkCircle = Color(0xFFE2E8F0),
        linkIcon = Color(0xFF3B82F6),
        countPillText = Color(0xFF0F172A),
        dotColor = Color(0xFF3B82F6),
        decorType = 2,
    ),
)

fun currentSocialsTheme(today: LocalDate = LocalDate.now()): SocialsDailyTheme {
    val dayIndex = Math.floorMod(today.toEpochDay(), SocialsThemes.size.toLong()).toInt()
    return SocialsThemes[dayIndex]
}

/** Today's dynamic color that the Your Socials card wears; Home's page dots use it too. */
val SocialsCardColor: Color get() = currentSocialsTheme().dotColor

/**
 * The "Your Socials" card for the Home Life Feed. Same template as the event cards: [tag pill] / [title] /
 * [white pill] on the left, artwork on the right (a link in a pale circle with the first few platforms around it).
 * Automatically changes themes and decorative motifs daily so it feels fresh every day.
 * Clicks are added by the caller through [modifier], like [EventCard].
 */
@Composable
fun SocialsHeroCard(
    links: List<SocialLink>,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
    today: LocalDate = androidx.compose.runtime.remember { LocalDate.now() },
) {
    val theme = androidx.compose.runtime.remember(today) { currentSocialsTheme(today) }
    val shape = RoundedCornerShape(26.dp)
    val count = links.size
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(shape)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(Brush.linearGradient(theme.gradient, start = Offset.Zero, end = Offset(w, h)))
                val artCx = w * 0.78f
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(theme.glow.copy(alpha = 0.25f), Color.Transparent),
                        center = Offset(artCx, h / 2f),
                        radius = h * 1.05f,
                    ),
                )

                // Distinct daily background decoration
                val decoColor = Color.White.copy(alpha = 0.14f)
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                when (theme.decorType) {
                    0 -> {
                        // Orbital rings & sparkle dots
                        drawCircle(decoColor, radius = h * 0.80f, center = Offset(artCx, h / 2f), style = stroke)
                        drawCircle(decoColor.copy(alpha = 0.08f), radius = h * 1.12f, center = Offset(artCx, h / 2f), style = stroke)
                        val dot = Color.White.copy(alpha = 0.28f)
                        drawCircle(dot, radius = 3.dp.toPx(), center = Offset(w * 0.46f, h * 0.12f))
                        drawCircle(dot, radius = 2.5.dp.toPx(), center = Offset(w * 0.56f, h * 0.88f))
                        drawCircle(dot, radius = 2.dp.toPx(), center = Offset(w * 0.36f, h * 0.70f))
                    }
                    1 -> {
                        // Network connectivity nodes & lines
                        val p1 = Offset(w * 0.35f, h * 0.25f)
                        val p2 = Offset(w * 0.50f, h * 0.45f)
                        val p3 = Offset(w * 0.40f, h * 0.78f)
                        val p4 = Offset(w * 0.60f, h * 0.82f)
                        val lineStroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                        drawLine(decoColor.copy(alpha = 0.18f), p1, p2, strokeWidth = lineStroke.width)
                        drawLine(decoColor.copy(alpha = 0.18f), p2, p3, strokeWidth = lineStroke.width)
                        drawLine(decoColor.copy(alpha = 0.18f), p3, p4, strokeWidth = lineStroke.width)
                        val nodeColor = Color.White.copy(alpha = 0.32f)
                        drawCircle(nodeColor, radius = 3.dp.toPx(), center = p1)
                        drawCircle(nodeColor, radius = 3.5.dp.toPx(), center = p2)
                        drawCircle(nodeColor, radius = 2.5.dp.toPx(), center = p3)
                        drawCircle(nodeColor, radius = 3.dp.toPx(), center = p4)
                    }
                    2 -> {
                        // Concentric radar & acoustic pulse waves
                        drawCircle(decoColor, radius = h * 0.52f, center = Offset(artCx, h / 2f), style = stroke)
                        drawCircle(decoColor.copy(alpha = 0.10f), radius = h * 0.85f, center = Offset(artCx, h / 2f), style = stroke)
                        drawCircle(decoColor.copy(alpha = 0.05f), radius = h * 1.20f, center = Offset(artCx, h / 2f), style = stroke)
                        val dot = Color.White.copy(alpha = 0.25f)
                        drawCircle(dot, radius = 2.5.dp.toPx(), center = Offset(w * 0.42f, h * 0.20f))
                        drawCircle(dot, radius = 2.dp.toPx(), center = Offset(w * 0.52f, h * 0.80f))
                    }
                    else -> {
                        // Constellation star grid
                        val starColor = Color.White.copy(alpha = 0.26f)
                        val points = listOf(
                            Offset(w * 0.38f, h * 0.18f),
                            Offset(w * 0.52f, h * 0.28f),
                            Offset(w * 0.44f, h * 0.62f),
                            Offset(w * 0.58f, h * 0.74f),
                            Offset(w * 0.34f, h * 0.84f),
                        )
                        points.forEach { pt ->
                            drawCircle(starColor, radius = 2.dp.toPx(), center = pt)
                            drawLine(starColor.copy(alpha = 0.15f), Offset(pt.x - 4.dp.toPx(), pt.y), Offset(pt.x + 4.dp.toPx(), pt.y), strokeWidth = 1.dp.toPx())
                            drawLine(starColor.copy(alpha = 0.15f), Offset(pt.x, pt.y - 4.dp.toPx()), Offset(pt.x, pt.y + 4.dp.toPx()), strokeWidth = 1.dp.toPx())
                        }
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = "Your Socials, $count ${if (count == 1) "link" else "links"}"
            },
    ) {
        val artWidth = maxWidth * 0.46f

        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(maxWidth - artWidth)
                .fillMaxHeight()
                .padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp)
                .graphicsLayer { alpha = contentAlpha },
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            SocialsPill("Your link", Color.White.copy(alpha = 0.18f), Color.White, semiBold = false)
            Text(
                text = "Your\nSocials",
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 27.sp,
                    lineHeight = 30.sp,
                ),
            )
            SocialsPill("$count ${if (count == 1) "link" else "links"}", Color.White, theme.countPillText, semiBold = true)
        }

        // Artwork: pale circle, a link in the middle, platform badges around it.
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(artWidth)
                .fillMaxHeight()
                .graphicsLayer { alpha = contentAlpha },
        ) {
            Box(
                Modifier.align(Alignment.Center).size(112.dp).clip(CircleShape).background(theme.linkCircle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Link, contentDescription = null, tint = theme.linkIcon, modifier = Modifier.size(58.dp).rotate(-24f))
            }
            val shown = links.take(4)
            val corners = listOf(
                Alignment.TopStart to Pair(6.dp, 16.dp),
                Alignment.TopEnd to Pair((-2).dp, 12.dp),
                Alignment.BottomStart to Pair(10.dp, (-16).dp),
                Alignment.BottomEnd to Pair((-4).dp, (-18).dp),
            )
            shown.forEachIndexed { i, link ->
                val (alignment, pos) = corners[i]
                SocialBadge(link, 32.dp, Modifier.align(alignment).offset(pos.first, pos.second))
            }
            if (count > 4) {
                Box(
                    Modifier.align(Alignment.CenterEnd).offset((-2).dp, 0.dp).size(24.dp)
                        .clip(CircleShape).background(Color(0xFF10B981)).border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+${count - 4}", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** A round tile for one link: its platform's letters on the platform colour, or a globe for other sites. */
@Composable
fun SocialBadge(link: SocialLink, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, ring: Boolean = true) {
    val platform = link.platform
    val base = modifier.size(size).clip(CircleShape).background(Color(platform.color))
    Box(
        modifier = if (ring) base.border(2.dp, Color.White, CircleShape) else base,
        contentAlignment = Alignment.Center,
    ) {
        if (platform.iconRes != null) {
            Icon(painterResource(platform.iconRes), contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.54f))
        } else if (platform.badge.isEmpty()) {
            Icon(Icons.Outlined.Public, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.58f))
        } else {
            Text(platform.badge, color = Color.White, fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** Slim pill used on the card: same look as the event cards' pills. */
@Composable
private fun SocialsPill(text: String, background: Color, foreground: Color, semiBold: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50.dp))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = if (semiBold) FontWeight.SemiBold else FontWeight.Medium,
            ),
        )
    }
}
