package com.recall.app.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ui.navigation.excludeFromPageSwipe
import com.recall.app.ui.theme.RecallDefaultAccent
import com.recall.app.ui.theme.RecallNavBlueAccent
import com.recall.app.ui.theme.RecallNavBlueBorderBottom
import com.recall.app.ui.theme.RecallNavBlueBorderTop
import com.recall.app.ui.theme.RecallNavBlueSurfaceBottom
import com.recall.app.ui.theme.RecallNavBlueSurfaceTop
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.cardTitle
import java.time.Instant
import kotlin.math.cos
import kotlin.math.sin
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Height of one Home card, including the small gap kept above and below it by the stack. */
val HomeCardHeight = 152.dp

/** Colours of one Home card. Cards cycle through [HomeCardPalettes] by their position in the stack. */
class HomeCardPalette(
    val col: Color,    // accent: dot, am/pm, ring, active timeline point
    val glow: Color,   // soft light in the top-right corner and behind the time
    val g1: Color,     // gradient start
    val g2: Color,     // gradient end (also the solid colour behind everything)
    val border: Color,
    val tint: Color,   // halo around the active timeline point
)

val HomeCardPalettes = listOf(
    HomeCardPalette(Color(0xFF7FADFF), Color(0xFF3E6BE0), Color(0xFF22346B), Color(0xFF101A38), Color(0xFF4568C4), Color(0xFF2A3C78)), // blue
    HomeCardPalette(Color(0xFFFFC35C), Color(0xFFE8870E), Color(0xFF5C4112), Color(0xFF251A08), Color(0xFF9A6F24), Color(0xFF5C4414)), // amber
    HomeCardPalette(Color(0xFFC4B0FA), Color(0xFF7B58E0), Color(0xFF43307D), Color(0xFF1B1433), Color(0xFF7A62C4), Color(0xFF4A3787)), // violet
    HomeCardPalette(Color(0xFF6FE0CF), Color(0xFF1FA390), Color(0xFF175A52), Color(0xFF0A2724), Color(0xFF2F8F82), Color(0xFF1B5A52)), // teal
    HomeCardPalette(Color(0xFFFF9DB8), Color(0xFFE0426E), Color(0xFF6B2038), Color(0xFF2A0E18), Color(0xFFB04A6A), Color(0xFF6E2A40)), // rose
    HomeCardPalette(Color(0xFFA4E08A), Color(0xFF4CAF2C), Color(0xFF2F5A1E), Color(0xFF12220B), Color(0xFF5E9A44), Color(0xFF2F5A22)), // green
    HomeCardPalette(Color(0xFFFFB07A), Color(0xFFFF6B3D), Color(0xFF6B2A14), Color(0xFF260E08), Color(0xFFB5603A), Color(0xFF5C2A16)), // sunset
    HomeCardPalette(Color(0xFF7FD6F2), Color(0xFF1FA8E0), Color(0xFF0F4A6B), Color(0xFF06202E), Color(0xFF2F86B0), Color(0xFF15506E)), // ocean
    HomeCardPalette(Color(0xFFF0A0F5), Color(0xFFC13DE0), Color(0xFF5A1E6B), Color(0xFF220A2A), Color(0xFFA04AB5), Color(0xFF56256B)), // fuchsia
    HomeCardPalette(Color(0xFFE8D8A0), Color(0xFFB89B4A), Color(0xFF3A3426), Color(0xFF14120C), Color(0xFF8A7A48), Color(0xFF40381F)), // graphite gold
)

/** Number of line-art patterns [drawDecor] can draw in a card's bottom-right corner. */
private const val HomeCardDecorCount = 8

fun homeCardPalette(index: Int): HomeCardPalette = HomeCardPalettes[index.mod(HomeCardPalettes.size)]

/** "3:00" + "am" (12-hour devices) or "15:00" + "" (24-hour devices). */
fun clockParts(millis: Long, context: Context?): Pair<String, String> {
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val is24 = context?.let { android.text.format.DateFormat.is24HourFormat(it) } ?: false
    return if (is24) time.format(DateTimeFormatter.ofPattern("HH:mm")) to ""
    else time.format(DateTimeFormatter.ofPattern("h:mm")) to (if (time.hour < 12) "am" else "pm")
}

/** Pure single-line formatter for Home's slim upcoming event ticker. */
fun formatUpcomingEventText(
    title: String?,
    scheduledAt: Long?,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    is24Hour: Boolean = false,
): String {
    val cleanTitle = title?.trim().orEmpty()
    if (cleanTitle.isEmpty() || scheduledAt == null) return "No upcoming events today"
    val eventTime = Instant.ofEpochMilli(scheduledAt).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val eventDate = eventTime.toLocalDate()
    val dayLabel = when (eventDate) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> eventDate.format(DateTimeFormatter.ofPattern("d MMM"))
    }
    val clockLabel = if (is24Hour) {
        eventTime.format(DateTimeFormatter.ofPattern("HH:mm"))
    } else {
        eventTime.format(DateTimeFormatter.ofPattern("h:mm a"))
    }
    return "Next: $cleanTitle \u00B7 $dayLabel at $clockLabel"
}

enum class HomeAlertKind {
    NEEDS_ATTENTION,
    ALARM,
    REMINDER,
    WARRANTY,
    SUBSCRIPTION,
}

data class HomeAlertItem(
    val kind: HomeAlertKind,
    val tag: String,
    val title: String,
    val timeLabel: String,
    val dueAt: Long,
    val accent: Color,
    val onClick: () -> Unit,
)

/** Formats a compact countdown/clock badge for the Coming Up Next strip on Home. */
fun formatAlertTimeBadge(
    dueAt: Long,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    is24Hour: Boolean = false,
): String {
    val diffMs = (dueAt - now).coerceAtLeast(0L)
    val diffMins = diffMs / 60_000L
    if (diffMins < 60L) {
        return if (diffMins <= 1L) "Soon" else "in ${diffMins}m"
    }
    val eventTime = Instant.ofEpochMilli(dueAt).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val eventDate = eventTime.toLocalDate()
    val clock = if (is24Hour) {
        eventTime.format(DateTimeFormatter.ofPattern("HH:mm"))
    } else {
        eventTime.format(DateTimeFormatter.ofPattern("h:mm a"))
    }
    return when (eventDate) {
        today -> "Today · $clock"
        today.plusDays(1) -> "Tomorrow · $clock"
        else -> {
            val days = ((dueAt - now) / 86_400_000L).coerceAtLeast(1L)
            if (days <= 7L) "In ${days}d" else eventDate.format(DateTimeFormatter.ofPattern("d MMM"))
        }
    }
}

/**
 * Compatibility overload accepting a single optional [HomeAlertItem].
 */
@Composable
fun HomeAlertStrip(
    alert: HomeAlertItem?,
    onEmptyClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HomeAlertStrip(
        alerts = listOfNotNull(alert),
        onEmptyClick = onEmptyClick,
        modifier = modifier,
    )
}

/**
 * Bright Material You Expressive "Notice" strip at the top of Home.
 * Supports swiping horizontally through multiple notices without hijacking the root page pager.
 */
@Composable
fun HomeAlertStrip(
    alerts: List<HomeAlertItem>,
    onEmptyClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val noticeSurface = androidx.compose.ui.graphics.lerp(cs.surfaceContainer, cs.primaryContainer, 0.34f)

    if (alerts.isEmpty()) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "NOTICE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                    ),
                    color = cs.primary,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Surface(
                onClick = onEmptyClick,
                shape = RoundedCornerShape(26.dp),
                color = noticeSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Notice: All clear, nothing urgent right now" },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "All clear",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Nothing urgent right now",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { alerts.size })
    val multi = alerts.size > 1
    val safePage = pagerState.currentPage.coerceIn(0, alerts.lastIndex)
    val currentAlert = alerts[safePage]
    val currentIsAttention = currentAlert.kind == HomeAlertKind.NEEDS_ATTENTION
    val stripContainer = if (currentIsAttention) cs.errorContainer else noticeSurface
    val headerLabel = if (currentIsAttention) "NOTICE \u00B7 ACTION" else "NOTICE"
    val headerRight = if (multi) "${safePage + 1}/${alerts.size} \u00B7 ${currentAlert.timeLabel}" else currentAlert.timeLabel

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.1.sp,
                ),
                color = if (currentIsAttention) cs.error else cs.primary,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = headerRight,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (currentIsAttention) cs.error else cs.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = stripContainer,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (multi) Modifier.excludeFromPageSwipe() else Modifier),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = multi,
                    modifier = Modifier.fillMaxWidth(),
                ) { page ->
                    val alert = alerts[page]
                    val isAttention = alert.kind == HomeAlertKind.NEEDS_ATTENTION
                    val iconBg = if (isAttention) cs.error else cs.primary
                    val iconTint = if (isAttention) cs.onError else cs.onPrimary
                    val titleColor = if (isAttention) cs.onErrorContainer else cs.onSurface
                    val mutedColor = if (isAttention) cs.onErrorContainer.copy(alpha = 0.80f) else cs.onSurfaceVariant
                    val icon = when (alert.kind) {
                        HomeAlertKind.NEEDS_ATTENTION -> Icons.Outlined.WarningAmber
                        HomeAlertKind.ALARM -> Icons.Outlined.Alarm
                        HomeAlertKind.REMINDER -> Icons.Outlined.NotificationsActive
                        HomeAlertKind.WARRANTY -> Icons.Outlined.VerifiedUser
                        HomeAlertKind.SUBSCRIPTION -> Icons.Outlined.Autorenew
                    }
                    val description = "Notice: ${alert.tag}, ${alert.title}, ${alert.timeLabel}"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = alert.onClick)
                            .padding(
                                start = 16.dp,
                                end = 14.dp,
                                top = 14.dp,
                                bottom = if (multi) 10.dp else 14.dp,
                            )
                            .semantics { contentDescription = description },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(iconBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(21.dp),
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = titleColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = alert.tag,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = mutedColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                if (multi) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val dotCount = alerts.size.coerceAtMost(7)
                        val activeDot = if (alerts.size <= 7) pagerState.currentPage else {
                            ((pagerState.currentPage.toFloat() / (alerts.size - 1)) * (dotCount - 1)).toInt()
                        }
                        repeat(dotCount) { i ->
                            val active = i == activeDot
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 2.5.dp)
                                    .height(4.dp)
                                    .width(if (active) 18.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) {
                                            if (currentIsAttention) cs.error else cs.primary
                                        } else {
                                            cs.onSurfaceVariant.copy(alpha = 0.30f)
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Slim single-line upcoming event ticker (retained for compatibility).
 * Tapping navigates directly to the Reminders screen.
 */
@Composable
fun UpcomingEventLine(
    nextReminderTitle: String?,
    nextReminderAt: Long?,
    now: Long,
    context: Context,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasEvent = !nextReminderTitle.isNullOrBlank() && nextReminderAt != null
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val lineText = formatUpcomingEventText(
        title = nextReminderTitle,
        scheduledAt = nextReminderAt,
        now = now,
        is24Hour = is24,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .semantics { contentDescription = lineText },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (hasEvent) Icons.Outlined.CalendarMonth else Icons.Outlined.NotificationsActive,
            contentDescription = null,
            tint = if (hasEvent) Color(0xFF4F8EF7) else RecallTextSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = lineText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (hasEvent) FontWeight.Medium else FontWeight.Normal,
                fontSize = 13.5.sp,
            ),
            color = if (hasEvent) RecallTextPrimary.copy(alpha = 0.92f) else RecallTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private val CardShape = RoundedCornerShape(26.dp)

/** Gradient, corner glow, line art and the thin highlight along the top edge. Content goes on top. */
@Composable
private fun HomeCardShell(
    palette: HomeCardPalette,
    artIndex: Int,
    modifier: Modifier = Modifier,
    /** Festival cards get a brighter, celebratory treatment while keeping the dark app surface. */
    festivalStyle: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .clip(CardShape)
            .background(palette.g2)
            .border(
                if (festivalStyle) 1.dp else .5.dp,
                if (festivalStyle) palette.col.copy(alpha = .58f) else palette.border,
                CardShape,
            )
            .drawBehind {
                drawRect(Brush.linearGradient(listOf(palette.g1, palette.g2), start = Offset.Zero, end = Offset(size.width, size.height)))
                if (festivalStyle) {
                    // Warm bloom behind the artwork, a soft color wash at the foot, and rays
                    // create a little more celebration without washing out the dark background.
                    drawRect(
                        Brush.radialGradient(
                            listOf(palette.glow.copy(alpha = .38f), palette.glow.copy(alpha = .12f), Color.Transparent),
                            center = Offset(size.width * .88f, size.height * .20f),
                            radius = size.width * .72f,
                        ),
                    )
                    drawRect(
                        Brush.radialGradient(
                            listOf(palette.col.copy(alpha = .13f), Color.Transparent),
                            center = Offset(size.width * .56f, size.height * 1.16f),
                            radius = size.width * .74f,
                        ),
                    )
                    drawDecor(6, palette.col)
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, palette.col.copy(alpha = .78f), Color.Transparent)),
                        size = Size(size.width, 1.5.dp.toPx()),
                    )
                } else {
                    drawRect(
                        Brush.radialGradient(
                            listOf(palette.glow.copy(alpha = .67f), Color.Transparent),
                            center = Offset(size.width * .88f, -size.height * .10f),
                            radius = size.width * .62f,
                        ),
                    )
                    drawDecor(artIndex.mod(HomeCardDecorCount), palette.col)
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .5f), Color.Transparent)),
                        size = Size(size.width, 1.dp.toPx()),
                    )
                }
            },
    ) { content() }
}

/** Line art in the bottom-right corner. Drawn on a 340 x 178 grid, scaled to fill and pinned bottom-right. */
private fun DrawScope.drawDecor(kind: Int, c: Color) {
    val s = maxOf(size.width / 340f, size.height / 178f)
    val ox = size.width - 340f * s
    val oy = size.height - 178f * s
    fun x(v: Float) = ox + v * s
    fun y(v: Float) = oy + v * s
    val line = Stroke(width = 1.5f * s)
    when (kind) {
        0 -> {
            listOf(30f, 56f, 84f, 114f, 146f, 180f).forEachIndexed { k, r ->
                drawCircle(c.copy(alpha = (.32f - k * .045f).coerceAtLeast(0f)), radius = r * s, center = Offset(x(292f), y(150f)), style = line)
            }
            drawCircle(c.copy(alpha = .25f), radius = 14f * s, center = Offset(x(292f), y(150f)))
        }
        1 -> {
            for (k in 0 until 7) {
                val yy = 70f + k * 17f
                val wave = Path().apply {
                    moveTo(x(120f), y(yy))
                    quadraticBezierTo(x(150f), y(yy - 22f), x(180f), y(yy))
                    quadraticBezierTo(x(210f), y(yy + 22f), x(240f), y(yy))
                    quadraticBezierTo(x(270f), y(yy - 22f), x(300f), y(yy))
                    quadraticBezierTo(x(330f), y(yy + 22f), x(360f), y(yy))
                }
                drawPath(wave, c.copy(alpha = (.36f - k * .04f).coerceAtLeast(0f)), style = line)
            }
            drawCircle(c.copy(alpha = .14f), radius = 22f * s, center = Offset(x(300f), y(40f)))
        }
        3 -> {
            // A fading grid of dots.
            for (row in 0 until 6) for (col in 0 until 9) {
                val a = (.10f + (col + row) * .028f).coerceAtMost(.42f)
                drawCircle(c.copy(alpha = a), radius = 2.2f * s, center = Offset(x(190f + col * 18f), y(40f + row * 20f)))
            }
            drawCircle(c.copy(alpha = .12f), radius = 30f * s, center = Offset(x(300f), y(36f)))
        }
        4 -> {
            // Diagonal lines rising to the right, with a ring.
            for (k in 0 until 9) {
                val x0 = 120f + k * 24f
                drawLine(c.copy(alpha = (.34f - k * .03f).coerceAtLeast(.05f)), Offset(x(x0), y(178f)), Offset(x(x0 + 110f), y(68f)), strokeWidth = 1.5f * s)
            }
            drawCircle(c.copy(alpha = .22f), radius = 26f * s, center = Offset(x(300f), y(46f)), style = line)
        }
        5 -> {
            // Contour lines: nested tilted ovals.
            for (k in 0 until 5) {
                withTransform({ rotate(-18f, Offset(x(280f), y(120f))) }) {
                    drawOval(
                        c.copy(alpha = (.34f - k * .055f).coerceAtLeast(.04f)),
                        topLeft = Offset(x(280f - (30f + k * 26f)), y(120f - (18f + k * 15f))),
                        size = Size((60f + k * 52f) * s, (36f + k * 30f) * s),
                        style = line,
                    )
                }
            }
        }
        6 -> {
            // Rays fanning out from the bottom-right corner.
            for (k in 0 until 7) {
                val angle = Math.toRadians((190 + k * 12).toDouble())
                drawLine(
                    c.copy(alpha = (.26f - k * .025f).coerceAtLeast(.05f)),
                    Offset(x(340f), y(178f)),
                    Offset(x(340f + cos(angle).toFloat() * 190f), y(178f + sin(angle).toFloat() * 190f)),
                    strokeWidth = 1.5f * s,
                )
            }
            drawCircle(c.copy(alpha = .20f), radius = 14f * s, center = Offset(x(340f), y(178f)))
        }
        7 -> {
            // Overlapping hexagons.
            fun hexagon(cx: Float, cy: Float, r: Float, alpha: Float) {
                val hex = Path()
                for (i in 0 until 6) {
                    val a = Math.toRadians((60 * i - 30).toDouble())
                    val px = x(cx + cos(a).toFloat() * r)
                    val py = y(cy + sin(a).toFloat() * r)
                    if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                }
                hex.close()
                drawPath(hex, c.copy(alpha = alpha), style = line)
            }
            hexagon(290f, 110f, 46f, .30f); hexagon(290f, 110f, 28f, .22f); hexagon(236f, 150f, 24f, .20f); hexagon(332f, 52f, 18f, .20f)
        }
        else -> {
            drawCircle(c.copy(alpha = .10f), radius = 70f * s, center = Offset(x(270f), y(110f)))
            drawCircle(c.copy(alpha = .30f), radius = 46f * s, center = Offset(x(318f), y(150f)), style = line)
            withTransform({ rotate(24f, Offset(x(246f), y(90f))) }) {
                drawRoundRect(
                    c.copy(alpha = .30f),
                    topLeft = Offset(x(214f), y(58f)),
                    size = Size(64f * s, 64f * s),
                    cornerRadius = CornerRadius(8f * s),
                    style = line,
                )
            }
            drawLine(c.copy(alpha = .20f), Offset(x(180f), y(178f)), Offset(x(340f), y(18f)), strokeWidth = 1.5f * s)
            drawLine(c.copy(alpha = .14f), Offset(x(210f), y(178f)), Offset(x(340f), y(48f)), strokeWidth = 1.5f * s)
            drawCircle(c.copy(alpha = .5f), radius = 5f * s, center = Offset(x(196f), y(48f)))
            drawCircle(c.copy(alpha = .5f), radius = 3.5f * s, center = Offset(x(326f), y(84f)))
        }
    }
}

/** The card shown for a reminder. [contentAlpha] lets cards stacked behind fade their content in. */
@Composable
fun ReminderHeroCard(
    paletteIndex: Int,
    label: String,
    clock: Pair<String, String>,
    title: String,
    countdown: String,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
    highPriority: Boolean = false,
) {
    val time = if (clock.second.isEmpty()) clock.first else clock.first + " " + clock.second
    val isAlarm = label.equals("Alarm", ignoreCase = true) || title.startsWith("Alarm", ignoreCase = true)
    EventCard(
        kind = if (isAlarm) EventKind.Alarm else EventKind.Reminder,
        title = title,
        pill = "$time \u00B7 $countdown",
        modifier = modifier,
        tag = if (isAlarm) "\u23F0 Alarm" else "\u23F0 $label",
        contentAlpha = contentAlpha,
        styleSeed = paletteIndex,
    )
}

/** The card shown for a "Where I put it" location in the same stack. */
@Composable
fun LocationHeroCard(
    paletteIndex: Int,
    name: String,
    location: String,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
) {
    EventCard(
        kind = EventKind.WhereIPutIt,
        title = name,
        pill = "\uD83D\uDCCD $location",
        pillMaxLines = 2,
        modifier = modifier,
        contentAlpha = contentAlpha,
        styleSeed = paletteIndex,
    )
}

/** The card shown for a "Where I put it" voice note in the same stack. */
@Composable
fun VoiceHeroCard(
    paletteIndex: Int,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
) {
    EventCard(
        kind = EventKind.WhereIPutIt,
        title = title,
        pill = "\uD83C\uDF99\uFE0F $detail",
        pillMaxLines = 2,
        modifier = modifier,
        contentAlpha = contentAlpha,
        styleSeed = paletteIndex,
    )
}

/** The card shown for a subscription or warranty that ends (or renews) within a day, in the same stack as reminders. */
@Composable
fun ExpiryHeroCard(
    warranty: Boolean,
    label: String,
    title: String,
    detail: String,
    pill: String,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
    /** The colours the item's card has in the library (see [homeExpiryPalette]), so the Home card matches it. */
    palette: HomeCardPalette? = null,
) {
    EventCard(
        kind = if (warranty) EventKind.Warranty else EventKind.Subscription,
        title = title,
        pill = pill,
        modifier = modifier,
        tag = (if (warranty) "\uD83D\uDEE1\uFE0F " else "\uD83D\uDCB3 ") + label,
        subtitle = detail,
        contentAlpha = contentAlpha,
        palette = palette,
    )
}

/** A movie or travel item read from a visible calendar, styled like the other event cards. */
@Composable
fun CalendarPlanHeroCard(
    plan: com.recall.app.data.CalendarPlan,
    artIndex: Int,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
) {
    val context = LocalContext.current
    val isMovie = plan.kind == com.recall.app.data.CalendarPlanKind.Movie
    val tag = if (isMovie) "\uD83C\uDFAC Upcoming movie"
    else "\u2708\uFE0F " + (plan.travelType?.lowercase(java.util.Locale.ROOT)?.replaceFirstChar { it.uppercase() } ?: "Travel") + " plan"
    val detail = when (plan.kind) {
        com.recall.app.data.CalendarPlanKind.Movie -> plan.venue?.let { "At $it" }
        com.recall.app.data.CalendarPlanKind.Travel -> when {
            plan.origin != null && plan.destination != null -> "${plan.origin} \u2192 ${plan.destination}"
            plan.destination != null -> "To ${plan.destination}"
            plan.origin != null -> "From ${plan.origin}"
            else -> plan.venue
        }
    }
    EventCard(
        kind = if (isMovie) EventKind.Movie else EventKind.Travel,
        title = plan.title,
        pill = calendarPlanWhen(plan, context),
        modifier = modifier,
        tag = tag,
        subtitle = detail,
        contentAlpha = contentAlpha,
        styleSeed = artIndex,
    )
}

/** The tip of the day, styled like the other event cards. */
@Composable
fun TipHeroCard(
    title: String,
    detail: String,
    action: String,
    artIndex: Int,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
) {
    EventCard(
        kind = EventKind.Tip,
        title = title,
        pill = "$action  \u203A",
        modifier = modifier,
        subtitle = detail,
        subtitleMaxLines = 2,
        contentAlpha = contentAlpha,
        styleSeed = artIndex,
    )
}

/**
 * Dedicated "Needs attention" card for missing permissions.
 * Uses the custom alert mark (R.drawable.event_need_attention) on a high-contrast,
 * dark crimson alert gradient with subtle concentric beacon rings and clean typography.
 */
@Composable
fun NeedsAttentionHeroCard(
    title: String,
    detail: String,
    action: String,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
) {
    val shape = RoundedCornerShape(26.dp)
    // Dynamically sized title so long permission titles fit cleanly without getting cut off
    val titleSp = when {
        title.length <= 14 -> 19
        title.length <= 22 -> 16
        title.length <= 32 -> 14
        else -> 13
    }

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(HomeCardHeight)
            .clip(shape)
            .drawBehind {
                val w = size.width
                val h = size.height

                // Deep crimson to dark ruby alert gradient
                drawRect(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF8A1A1A), Color(0xFF561113), Color(0xFF2B080A)),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                )

                // Warm radial glow centered on the alert icon
                val artCx = w * 0.79f
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFFFF3B30).copy(alpha = 0.40f), Color.Transparent),
                        center = Offset(artCx, h / 2f),
                        radius = h * 1.15f,
                    )
                )

                // Concentric alert ripples / radar rings behind the artwork
                val ringColor = Color(0xFFFF453A).copy(alpha = 0.16f)
                val ringStroke = Stroke(width = 1.dp.toPx())
                drawCircle(ringColor, radius = h * 0.48f, center = Offset(artCx, h / 2f), style = ringStroke)
                drawCircle(ringColor.copy(alpha = 0.10f), radius = h * 0.76f, center = Offset(artCx, h / 2f), style = ringStroke)
                drawCircle(ringColor.copy(alpha = 0.05f), radius = h * 1.05f, center = Offset(artCx, h / 2f), style = ringStroke)

                // Subtle beacon dots
                val dotColor = Color(0xFFFFB3B8).copy(alpha = 0.35f)
                drawCircle(dotColor, radius = 2.5.dp.toPx(), center = Offset(w * 0.44f, h * 0.18f))
                drawCircle(dotColor, radius = 2.dp.toPx(), center = Offset(w * 0.54f, h * 0.82f))
            }
            .semantics(mergeDescendants = true) {
                contentDescription = "$title, $action"
            },
    ) {
        val artWidth = maxWidth * 0.38f

        // Text column
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(maxWidth - artWidth)
                .fillMaxHeight()
                .padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp)
                .graphicsLayer { alpha = contentAlpha },
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Tag pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .background(Color.White.copy(alpha = 0.15f))
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "⚠️ Needs attention",
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = titleSp.sp,
                        lineHeight = (titleSp * 1.2f).sp,
                    ),
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 14.5.sp),
                    )
                }
            }

            // Action button pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .background(Color.White)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "$action  \u203A",
                    color = Color(0xFF6B1212),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }

        // Alert icon artwork - increased size
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(artWidth)
                .fillMaxHeight()
                .padding(end = 8.dp)
                .graphicsLayer { alpha = contentAlpha },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(com.recall.app.R.drawable.event_need_attention),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(136.dp),
            )
        }
    }
}

private fun calendarPlanWhen(plan: com.recall.app.data.CalendarPlan, context: Context): String {
    val zone = plan.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone)
    val dateText = when (plan.date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> plan.date.format(DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale.getDefault()))
    }
    if (plan.isAllDay) return dateText
    val timePattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    val timeText = Instant.ofEpochMilli(plan.startAt).atZone(zone)
        .format(DateTimeFormatter.ofPattern(timePattern, java.util.Locale.getDefault()))
    return "$dateText · $timeText"
}

/**
 * Shown when nothing is coming up. [days] are upcoming Indian festivals / public holidays (empty when that is off).
 * While one is listed, the whole card wears the nearest festival's colours and mark instead of the usual blue.
 * [onAllowCalendar] is set when the feature is on but calendar access has not been given yet, which only costs the
 * festivals that move with the lunar calendar (Diwali, Holi, Eid and so on).
 */
@Composable
fun AllClearHeroCard(
    modifier: Modifier = Modifier,
    days: List<com.recall.app.data.SpecialDay> = emptyList(),
    onAllowCalendar: (() -> Unit)? = null,
    /** True when the card sits in the stack among reminders: no "All clear" wording. */
    festivalOnly: Boolean = false,
    /** Which random colour and background design a birthday / anniversary / own-day card wears; null picks one from its name. */
    styleSeed: Int? = null,
) {
    val next = days.firstOrNull()
    if (festivalOnly && next != null) {
        val spec = FestivalCards.get(next.festival)
        if (spec != null) {
            FestivalCard(
                spec = spec,
                day = if (next.daysAway <= 0) FestivalDay.Today else FestivalDay.Tomorrow,
                modifier = modifier,
            )
            return
        }
    }
    // Birthdays, anniversaries and your own days wear the event card.
    if (next != null && next.festival.isOwn) {
        val todayWish = next.takeIf { it.daysAway <= 0 }?.let { specialDayWish(it, days) }
        EventCard(
            kind = when (next.festival) {
                com.recall.app.data.Festival.Birthday -> EventKind.Birthday
                com.recall.app.data.Festival.Anniversary -> EventKind.Anniversary
                else -> EventKind.Custom
            },
            title = todayWish ?: specialDayHeadline(next),
            pill = eventWhen(next),
            modifier = modifier,
            // Seeded by the person's name when the stack gives no seed, so "Today" and "Tomorrow" keep one look.
            styleSeed = styleSeed ?: mixSeed(next.festival.ordinal, next.title.hashCode()),
        )
        return
    }
    val variant = next?.let { specialDayVariant(it) } ?: 0
    val palette = if (next != null) festivalPalette(next.festival, variant) else homeCardPalette(0)
    val wish = next?.takeIf { it.daysAway <= 0 }?.let { specialDayWish(it, days) }
    // Festivals with an illustration show it on the right and keep the text clear of it; the rest keep the faint emoji.
    val hasArt = next != null && festivalHasArt(next.festival)
    // Festival cards keep their own palette and illustration, with extra light and depth.
    HomeCardShell(palette, 0, modifier, festivalStyle = festivalOnly && next != null) {
        // Festival cards in the swipe stack get their own editorial layout; the normal All clear card stays unchanged.
        if (festivalOnly && next != null) {
            FestivalHeroContent(next, wish ?: specialDayHeadline(next), palette, variant)
        } else {
            if (next != null) {
                if (hasArt) {
                    FestivalArt(next.festival, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(104.dp, (104f / FestivalArtRatio).dp), variant)
                } else {
                    // The festival's mark, large and faint in the corner.
                    Text(
                        next.festival.emoji,
                        fontSize = 64.sp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 14.dp).graphicsLayer { alpha = .28f },
                    )
                }
            }
            Column(Modifier.fillMaxSize().padding(start = 16.dp, end = if (hasArt) 116.dp else 16.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.Center) {
            Text(
                wish ?: if (festivalOnly && next != null) specialDayHeadline(next) else "All clear",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium).let { if (hasArt) it.copy(fontSize = 26.sp, lineHeight = 30.sp) else it },
                color = RecallTextPrimary,
                maxLines = if (hasArt) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!festivalOnly) Text("Nothing is waiting on you today.", style = MaterialTheme.typography.bodyMedium, color = RecallTextSecondary)
            if (days.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                days.take(2).forEach { day ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (day.festival.isPersonal) {
                            Box(Modifier.size(24.dp).clip(CircleShape).background(palette.col.copy(alpha = .20f)), contentAlignment = Alignment.Center) {
                                Text(day.title.take(1).uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = palette.col)
                            }
                        } else Text(day.festival.emoji, fontSize = 14.sp)
                        Text(if (day.festival.isPersonal) day.title + " \u00B7 " + day.festival.displayName else day.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = RecallTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(specialDayWhen(day), style = MaterialTheme.typography.labelMedium, color = palette.col, maxLines = 1)
                    }
                }
            }
            if (onAllowCalendar != null && days.size < 2) {
                Spacer(Modifier.height(if (days.isEmpty()) 10.dp else 4.dp))
                Row(Modifier.clickable(onClick = onAllowCalendar).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.CalendarMonth, null, tint = palette.col, modifier = Modifier.size(16.dp))
                    Text("Show all festivals · allow calendar", style = MaterialTheme.typography.labelLarge, color = palette.col, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            }
        }
    }
}

/**
 * Cinematic festival hero. Durga Puja uses a full-bleed portrait that fades into the card
 * background; other festivals keep their locally drawn illustration without a framed tile.
 */
@Composable
private fun BoxScope.FestivalHeroContent(
    day: com.recall.app.data.SpecialDay,
    headline: String,
    palette: HomeCardPalette,
    variant: Int = 0,
) {
    val isDurga = day.festival == com.recall.app.data.Festival.DurgaPuja
    val suppliedBackdrop = when (day.festival) {
        com.recall.app.data.Festival.Diwali -> com.recall.app.R.drawable.diwali_festival_art
        com.recall.app.data.Festival.Dussehra -> com.recall.app.R.drawable.dussehra_festival_art
        else -> null
    }

    if (isDurga || suppliedBackdrop != null) {
        // Full-bleed festival art. For Diwali and Dussehra, fade the supplied image under the live
        // title and date so the artwork's sample copy never conflicts with the actual event date.
        Box(
            Modifier.align(Alignment.CenterEnd).fillMaxSize(),
        ) {
            Image(
                painter = painterResource(suppliedBackdrop ?: com.recall.app.R.drawable.durga_goddess_portrait),
                contentDescription = when (day.festival) {
                    com.recall.app.data.Festival.Diwali -> "Diwali lamps and fireworks"
                    com.recall.app.data.Festival.Dussehra -> "Lord Rama at Dussehra"
                    else -> "Goddess Durga"
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        if (isDurga) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    .62f to Color.White,
                                    1f to Color.White,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        } else {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to palette.g1,
                                    .34f to palette.g1,
                                    .54f to Color.Transparent,
                                    startX = 0f,
                                    endX = size.width,
                                ),
                            )
                        }
                    },
                contentScale = ContentScale.Crop,
                alignment = if (day.festival == com.recall.app.data.Festival.Dussehra) Alignment.Center else Alignment.CenterEnd,
            )
        }
        // Durga fades into the crimson shell; Diwali and Dussehra scenes sit beneath live copy.
    } else {
        Box(
            Modifier.align(Alignment.CenterEnd)
                .padding(end = 2.dp)
                .size(if (day.festival.isOwn) 158.dp else 142.dp)
                .background(
                    Brush.radialGradient(
                        listOf(palette.col.copy(alpha = .38f), palette.glow.copy(alpha = .18f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )
        // Special days get larger artwork, like the mockups.
        val artWidth = if (day.festival.isOwn) 124f else 110f
        FestivalArt(
            day.festival,
            Modifier.align(Alignment.CenterEnd)
                .padding(end = if (day.festival.isOwn) 6.dp else 8.dp)
                .size(artWidth.dp, (artWidth / FestivalArtRatio).dp),
            variant,
        )
    }

    // Copy on the left, clear of the portrait: tag pill, balanced headline and a high-contrast date chip.
    val pillColor = if (isDurga) Color(0xFFFFB0B6) else palette.col
    Column(
        modifier = Modifier.align(Alignment.TopStart)
            .fillMaxWidth(if (isDurga || suppliedBackdrop != null) .60f else if (day.festival.isOwn) .66f else .72f)
            .padding(start = 15.dp, top = 10.dp, end = 2.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(50))
                .background(pillColor.copy(alpha = .22f))
                .border(1.dp, pillColor.copy(alpha = .48f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(day.festival.emoji, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1)
            Text(
                if (day.festival.isOwn) "SPECIAL DAY" else "FESTIVAL",
                color = pillColor,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                letterSpacing = 1.0.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            balancedHeadline(headline),
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = if (isDurga) 24.sp else 22.sp,
                lineHeight = if (isDurga) 26.sp else 25.sp,
                fontWeight = FontWeight.ExtraBold,
                shadow = Shadow(Color(0x66000000), Offset(0f, 1f), 3f),
            ),
            color = Color(0xFFFFF5F2),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        // Date chip: brighter fill, border and text than before so it reads at a glance.
        Row(
            Modifier.clip(RoundedCornerShape(50))
                .background(palette.col.copy(alpha = .17f))
                .border(1.dp, palette.col.copy(alpha = .44f), RoundedCornerShape(50))
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(Icons.Outlined.CalendarMonth, null, tint = palette.col, modifier = Modifier.size(15.dp))
            Box(Modifier.width(1.dp).height(13.dp).background(palette.col.copy(alpha = .50f)))
            Text(
                festivalDateChip(day),
                color = Color(0xFFFFF5F2),
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
    if (suppliedBackdrop != null) {
        Box(
            Modifier.fillMaxSize()
                .border(1.dp, palette.border.copy(alpha = .86f), RoundedCornerShape(26.dp)),
        )
    }

}

/** Splits a headline of three or more words over two lines of similar length ("Shubho / Durga Puja"), so no word is left alone. */
internal fun balancedHeadline(text: String): String {
    if (text.contains('\n')) return text
    val words = text.split(' ').filter { it.isNotEmpty() }
    if (words.size < 3) return text
    var best = 1
    var bestDiff = Int.MAX_VALUE
    for (i in 1 until words.size) {
        val diff = kotlin.math.abs(words.take(i).joinToString(" ").length - words.drop(i).joinToString(" ").length)
        if (diff < bestDiff) { bestDiff = diff; best = i }
    }
    return words.take(best).joinToString(" ") + "\n" + words.drop(best).joinToString(" ")
}

/** Which of its two designs a birthday, anniversary or own day wears today: it swaps from day to day, and differs between people. Other festivals have one design. */
internal fun specialDayVariant(day: com.recall.app.data.SpecialDay, today: java.time.LocalDate = java.time.LocalDate.now()): Int =
    if (!day.festival.isOwn) 0 else Math.floorMod(today.toEpochDay() + day.title.hashCode().toLong(), 2L).toInt()

/** Text of the date chip: "Ends 21 Oct" while it is under way, "16 Oct \u2013 21 Oct" ahead of a multi-day festival, else the date. */
internal fun festivalDateChip(day: com.recall.app.data.SpecialDay): String {
    val f = DateTimeFormatter.ofPattern("d MMM")
    val end = day.endDate
    return when {
        day.daysAway <= 0 && end != null -> "Ends " + end.format(f)
        end != null && end != day.date -> day.date.format(f) + " \u2013 " + end.format(f)
        day.festival.isOwn && day.daysAway == 0 -> "Today, " + day.date.format(f)
        day.festival.isOwn && day.daysAway == 1 -> "Tomorrow, " + day.date.format(f)
        day.festival.isOwn && day.daysAway in 2..7 -> "In ${day.daysAway} days, " + day.date.format(f)
        day.daysAway == 0 -> "Today \u00B7 " + day.date.format(f)
        day.daysAway == 1 -> "Tomorrow \u00B7 " + day.date.format(f)
        else -> day.date.format(f)
    }
}

internal fun festivalPalette(festival: com.recall.app.data.Festival, variant: Int = 0): HomeCardPalette {
    fun p(col: Long, glow: Long, g1: Long, g2: Long, border: Long, tint: Long) =
        HomeCardPalette(Color(col), Color(glow), Color(g1), Color(g2), Color(border), Color(tint))
    val tricolour = p(0xFFFFA64D, 0xFFFF8A1F, 0xFF7A3F0C, 0xFF0F2A14, 0xFF5E9A44, 0xFF3F3A12)
    val harvest = p(0xFFFFD36B, 0xFFF5A623, 0xFF6B4A10, 0xFF2A1B05, 0xFFA8802A, 0xFF5C4414)
    val saffron = p(0xFFFFB070, 0xFFFF7A1A, 0xFF6B3010, 0xFF261008, 0xFFB5642E, 0xFF5C3010)
    val emerald = p(0xFF7FE3B0, 0xFF1FBF7A, 0xFF125A45, 0xFF06241B, 0xFF2F9A74, 0xFF17583F)
    val red = p(0xFFFF9A9A, 0xFFD92B3A, 0xFF62101F, 0xFF3D0812, 0xFFB04A58, 0xFF5C1522)
    if (variant == 1) when (festival) {
        com.recall.app.data.Festival.Birthday -> return p(0xFFFFD9B8, 0xFFFF9A6B, 0xFFD9534F, 0xFF4A1038, 0xFFC27A66, 0xFF6B2A3A)
        com.recall.app.data.Festival.Anniversary -> return p(0xFFFFE2A6, 0xFFF0C878, 0xFF17305E, 0xFF0A1530, 0xFFA8905A, 0xFF1F3A6E)
        com.recall.app.data.Festival.Custom -> return p(0xFFFFDFAE, 0xFFFFBE64, 0xFFB45309, 0xFF3B1A06, 0xFFB5834A, 0xFF5C3010)
        else -> Unit
    }
    return when (festival) {
        com.recall.app.data.Festival.RepublicDay, com.recall.app.data.Festival.IndependenceDay -> tricolour
        com.recall.app.data.Festival.MakarSankranti, com.recall.app.data.Festival.Pongal, com.recall.app.data.Festival.Baisakhi -> harvest
        com.recall.app.data.Festival.MahaShivratri -> p(0xFFB8C7FF, 0xFF5B6CFF, 0xFF2A2F6B, 0xFF0E1030, 0xFF5560B8, 0xFF2C3278)
        com.recall.app.data.Festival.Holi -> p(0xFFFF7AD9, 0xFFFF3DB5, 0xFF7A1E6E, 0xFF13286B, 0xFFC04AB0, 0xFF5A2A78)
        com.recall.app.data.Festival.EidUlFitr, com.recall.app.data.Festival.EidUlAdha, com.recall.app.data.Festival.EidEMilad -> emerald
        com.recall.app.data.Festival.Muharram -> p(0xFFB7D9C8, 0xFF3C8F6E, 0xFF1D3B33, 0xFF0A1512, 0xFF3E6B5C, 0xFF1C3A30)
        com.recall.app.data.Festival.RamNavami, com.recall.app.data.Festival.RathYatra -> saffron
        com.recall.app.data.Festival.MahavirJayanti -> p(0xFFFFE9A8, 0xFFF2C75C, 0xFF5C4A1A, 0xFF211A08, 0xFFA8913F, 0xFF4F3F14)
        com.recall.app.data.Festival.BuddhaPurnima -> p(0xFFFFC857, 0xFFE8A317, 0xFF5E3C0C, 0xFF221505, 0xFFA7782A, 0xFF5C3F10)
        com.recall.app.data.Festival.GoodFriday -> p(0xFFD3C8F0, 0xFF7A66C2, 0xFF2E2748, 0xFF0F0D1C, 0xFF6A5FA0, 0xFF2A2447)
        com.recall.app.data.Festival.RakshaBandhan -> p(0xFFFFB3C7, 0xFFE85D8A, 0xFF6B2442, 0xFF260C18, 0xFFB44F75, 0xFF5E2640)
        com.recall.app.data.Festival.KrishnaJanmashtami -> p(0xFF7FD6E8, 0xFF2BA3C9, 0xFF17476B, 0xFF071A2B, 0xFF3A86B0, 0xFF1B4668)
        com.recall.app.data.Festival.GaneshChaturthi -> p(0xFFFFA05C, 0xFFF0641E, 0xFF6B2A10, 0xFF260E05, 0xFFB5572E, 0xFF5C2810)
        com.recall.app.data.Festival.GandhiJayanti -> p(0xFFE8D9B8, 0xFFB89B66, 0xFF4A4130, 0xFF1A170F, 0xFF8F7F5A, 0xFF453C28)
        com.recall.app.data.Festival.DurgaPuja -> red
        com.recall.app.data.Festival.Dussehra -> p(0xFFFF9A6B, 0xFFFF4D1A, 0xFF4A1014, 0xFF1C070D, 0xFFB5472E, 0xFF5C1C10)
        com.recall.app.data.Festival.Diwali -> p(0xFFFFC35C, 0xFFFF9F1A, 0xFF300C36, 0xFF15071C, 0xFFB8782C, 0xFF5C3410)
        com.recall.app.data.Festival.ChhathPuja -> p(0xFFFFB066, 0xFFFF8A3D, 0xFF7A3A10, 0xFF2A1020, 0xFFB66A38, 0xFF5C2E24)
        com.recall.app.data.Festival.GuruNanakJayanti -> p(0xFFFFC247, 0xFF2F5FD0, 0xFF1F3A6B, 0xFF0B1530, 0xFF4568C4, 0xFF2A3C78)
        com.recall.app.data.Festival.Christmas -> p(0xFFFFD27A, 0xFF2BAE6A, 0xFF14513A, 0xFF072A1D, 0xFF3D8F6C, 0xFF17583F)
        com.recall.app.data.Festival.NewYear -> p(0xFFFFC88A, 0xFF9C64FF, 0xFF2B174E, 0xFF10091F, 0xFF7954B7, 0xFF402667)
        com.recall.app.data.Festival.Birthday -> p(0xFFD9C2FF, 0xFF8E5BFF, 0xFF5B2F9E, 0xFF1F1048, 0xFF8E6BD0, 0xFF3F2A80)
        com.recall.app.data.Festival.Anniversary -> p(0xFFFFB3D1, 0xFFE85D8A, 0xFF7A1F4B, 0xFF2E0B1F, 0xFFB5517F, 0xFF5E2640)
        com.recall.app.data.Festival.Custom -> p(0xFF8FF0E0, 0xFF1FBFA8, 0xFF0F5A58, 0xFF04201F, 0xFF2F9A94, 0xFF14504C)
    }
}

/** The card headline on the day itself: the festival's wish, or "Happy Birthday, Riya" (several people share it with "&"). */
internal fun specialDayWish(day: com.recall.app.data.SpecialDay, days: List<com.recall.app.data.SpecialDay>): String? {
    if (day.festival == com.recall.app.data.Festival.Custom) return day.title
    val greeting = day.festival.greeting ?: return null
    if (day.festival != com.recall.app.data.Festival.Birthday) return greeting
    val names = days.filter { it.festival == day.festival && it.date == day.date }.map { it.title }.distinct()
    return greeting + ", " + when (names.size) {
        0, 1 -> day.title
        2 -> names[0] + " & " + names[1]
        else -> names[0] + " & " + (names.size - 1) + " others"
    }
}

/** The headline for a day that is not today yet: the festival's name, or "Riya's birthday". */
internal fun specialDayHeadline(day: com.recall.app.data.SpecialDay): String = when (day.festival) {
    com.recall.app.data.Festival.Birthday -> day.title + "\u2019s birthday"
    com.recall.app.data.Festival.Anniversary -> day.title + "\u2019s anniversary"
    else -> day.title
}

/** Text of the pill on an event card: "Today", "Tomorrow", "In 5 days", or the date once it is more than a week away ("12 Nov"). */
internal fun eventWhen(day: com.recall.app.data.SpecialDay): String = when {
    day.daysAway <= 0 -> "Today"
    day.daysAway == 1 -> "Tomorrow"
    day.daysAway <= 7 -> "In ${day.daysAway} days"
    else -> day.date.format(DateTimeFormatter.ofPattern("d MMM"))
}

/** "Today", "Tomorrow", "in 5 days", or the date once it is more than a week away ("12 Nov"). */
internal fun specialDayWhen(day: com.recall.app.data.SpecialDay): String = when {
    day.daysAway <= 0 && day.endDate != null -> "Till " + day.endDate.format(DateTimeFormatter.ofPattern("d MMM"))
    day.daysAway <= 0 -> "Today"
    day.daysAway == 1 -> "Tomorrow"
    day.daysAway <= 7 -> "in ${day.daysAway} days"
    else -> day.date.format(DateTimeFormatter.ofPattern("d MMM"))
}
