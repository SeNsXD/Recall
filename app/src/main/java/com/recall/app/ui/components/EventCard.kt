package com.recall.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.R

/** Every kind of event the Home Life Feed can show that is not a festival. */
enum class EventKind { Birthday, Anniversary, Custom, Reminder, Alarm, Subscription, Warranty, WhereIPutIt, Movie, Travel, Tip }

/** Colours, tag and artwork of one event card. Artwork lives in res/drawable-nodpi/event_<name>.png */
data class EventCardSpec(
    val kind: EventKind,
    @DrawableRes val art: Int,
    val tag: String,
    /** Only used by the preview in You > Home card previews. */
    val sampleTitle: String,
    val gradient: List<Color>,
    val glow: Color,
    /** Title, tag text and the pill at the bottom (white on these deeper backgrounds). */
    val content: Color,
    /** Text colour inside the bottom pill; the deep end of the card's gradient. */
    val pillText: Color = Color(0xFF1B1B1F),
    val artWidth: Float = 0.44f,
    val artScale: Float = 1f,
)

object EventCards {
    // Deeper, richer backgrounds so the pastel artwork stands out instead of blending in.
    // Every light end keeps white text above 4.5:1 contrast.
    val all: List<EventCardSpec> = listOf(
        EventCardSpec(EventKind.Birthday, R.drawable.event_birthday, "🎂 Birthday", "Mom's Birthday",
            listOf(Color(0xFFB0305C), Color(0xFF7A1F4A)), Color(0xFFFFB3C6), Color.White, Color(0xFF7A1F4A)),
        EventCardSpec(EventKind.Anniversary, R.drawable.event_anniversary, "💍 Anniversary", "Our Anniversary",
            listOf(Color(0xFFB5384A), Color(0xFF6F1D35)), Color(0xFFFFB3B8), Color.White, Color(0xFF6F1D35)),
        EventCardSpec(EventKind.Custom, R.drawable.event_custom_event, "📅 Special day", "Team Offsite",
            listOf(Color(0xFF1F7A6B), Color(0xFF0F4A44)), Color(0xFF9FE8D6), Color.White, Color(0xFF0F4A44)),
        EventCardSpec(EventKind.Reminder, R.drawable.event_reminder, "⏰ Reminder", "Call the plumber",
            listOf(Color(0xFF9A650C), Color(0xFF634008)), Color(0xFFFFD98A), Color.White, Color(0xFF634008), artWidth = 0.54f, artScale = 1.25f),
        EventCardSpec(EventKind.Alarm, R.drawable.event_alarm, "⏰ Alarm", "Wake up",
            listOf(Color(0xFF9A650C), Color(0xFF634008)), Color(0xFFFFD98A), Color.White, Color(0xFF634008)),
        EventCardSpec(EventKind.Subscription, R.drawable.event_subscription, "💳 Subscription", "Netflix",
            listOf(Color(0xFF3F4AB8), Color(0xFF232C78)), Color(0xFFB3BCFF), Color.White, Color(0xFF232C78)),
        EventCardSpec(EventKind.Warranty, R.drawable.event_warranty, "🛡️ Warranty", "Washing machine",
            listOf(Color(0xFF5B3FB0), Color(0xFF37236F)), Color(0xFFCFC3FF), Color.White, Color(0xFF37236F)),
        EventCardSpec(EventKind.WhereIPutIt, R.drawable.event_where_i_put_it, "📦 Where I put it", "Passport",
            listOf(Color(0xFF9C4A2B), Color(0xFF5A2616)), Color(0xFFFFC9A8), Color.White, Color(0xFF5A2616)),
        EventCardSpec(EventKind.Movie, R.drawable.event_movie, "🎬 Upcoming movie", "Movie night",
            listOf(Color(0xFFA8322E), Color(0xFF5E1A1C)), Color(0xFFFFB0A6), Color.White, Color(0xFF5E1A1C)),
        EventCardSpec(EventKind.Travel, R.drawable.event_travel, "✈️ Travel plan", "Trip to Goa",
            listOf(Color(0xFF2A6FB0), Color(0xFF164070)), Color(0xFFA8D8FF), Color.White, Color(0xFF164070)),
        EventCardSpec(EventKind.Tip, R.drawable.event_tip, "💡 Tip of the day", "Try reminders",
            listOf(Color(0xFF4A3FB0), Color(0xFF281F78)), Color(0xFFFFD98A), Color.White, Color(0xFF281F78), artWidth = 0.38f, artScale = 1f),
    )

    private val byKind = all.associateBy { it.kind }

    fun spec(kind: EventKind): EventCardSpec = byKind.getValue(kind)
}

/**
 * Event card for the Home Life Feed: birthdays, anniversaries, your own days, reminders, subscriptions,
 * warranties, "Where I put it", movies and travel. Same template as [FestivalCard]:
 * [tag pill] / [title] / [dark pill] on the left, the event's artwork on the right.
 * [subtitle] is one optional small line under the title. [contentAlpha] lets cards stacked behind fade their content in.
 */
@Composable
fun EventCard(
    kind: EventKind,
    title: String,
    pill: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    subtitle: String? = null,
    subtitleMaxLines: Int = 1,
    pillMaxLines: Int = 1,
    contentAlpha: Float = 1f,
    onClick: (() -> Unit)? = null,
    /**
     * Picks the card's random colour and background design. The same seed always gives the same look; the Home stack
     * passes one per card so neighbours differ. Without one the title is used, so two items never look the same.
     */
    styleSeed: Int? = null,
    /** Exact colours to wear instead of a random one: subscriptions and warranties pass the colour their library card has. */
    palette: HomeCardPalette? = null,
) {
    val spec = remember(kind) { EventCards.spec(kind) }
    val seed = remember(kind, title, styleSeed) { styleSeed ?: mixSeed(kind.ordinal, title.hashCode()) }
    val look = remember(kind, seed, palette, title) { eventLook(kind, seed, palette, title) }
    val shape = RoundedCornerShape(26.dp)
    val titleSp = if (kind == EventKind.Tip) when {
        // Tips carry a title, a sentence and a button, so the title stays smaller to leave them room.
        title.length <= 18 -> 20
        else -> 18
    } else when {
        title.length <= 14 -> 26
        title.length <= 22 -> 23
        else -> 20
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(shape)
            .drawBehind {
                val w = size.width
                val h = size.height
                val (from, to) = when (look.orientation) {
                    1 -> Offset(0f, h) to Offset(w, 0f)
                    2 -> Offset(w, 0f) to Offset(0f, h)
                    3 -> Offset(w * .3f, 0f) to Offset(w * .7f, h)
                    else -> Offset.Zero to Offset(w, h)
                }
                drawRect(Brush.linearGradient(listOf(look.g1, look.g2), start = from, end = to))
                val artCx = w * (1f - spec.artWidth / 2f)
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(look.glow.copy(alpha = 0.38f), Color.Transparent),
                        center = Offset(artCx, h / 2f),
                        radius = h * 1.05f,
                    ),
                )
                drawEventDecor(kind, look.design, seed, look.glow, artCx)
            }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $pill" },
    ) {
        val artWidth = maxWidth * spec.artWidth

        // Text column and artwork column never share space, so they cannot overlap.
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(maxWidth - artWidth)
                .fillMaxHeight()
                .padding(start = 16.dp, top = if (kind == EventKind.Tip) 12.dp else 14.dp, end = 6.dp, bottom = if (kind == EventKind.Tip) 12.dp else 14.dp)
                .graphicsLayer { alpha = contentAlpha },
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            EventPill(
                text = tag ?: spec.tag,
                background = spec.content.copy(alpha = 0.14f),
                foreground = spec.content,
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    color = spec.content,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = titleSp.sp,
                        lineHeight = (titleSp * 1.1f).sp,
                    ),
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = spec.content.copy(alpha = 0.72f),
                        maxLines = subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
                    )
                }
            }
            EventPill(
                text = pill,
                background = spec.content,
                foreground = look.g2,
                semiBold = true,
                maxLines = pillMaxLines,
            )
        }

        Image(
            painter = painterResource(spec.art),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            alignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(artWidth)
                .fillMaxHeight()
                .padding(top = if (spec.artScale > 1f) 4.dp else 12.dp, bottom = if (spec.artScale > 1f) 4.dp else 12.dp, end = 8.dp)
                .graphicsLayer {
                    alpha = contentAlpha
                    scaleX = spec.artScale
                    scaleY = spec.artScale
                },
        )
    }
}

private val TipPalettes = listOf(
    EventRandomPalette(Color(0xFF4A3FB0), Color(0xFF281F78), Color(0xFFFFD98A)), // indigo
    EventRandomPalette(Color(0xFF5B3FB0), Color(0xFF37236F), Color(0xFFFFD98A)), // violet
    EventRandomPalette(Color(0xFF1F6F8A), Color(0xFF0E3F55), Color(0xFFFFD98A)), // lagoon
    EventRandomPalette(Color(0xFF1F7A6B), Color(0xFF0F4A44), Color(0xFFFFD98A)), // teal
)

/** What one card wears: its two gradient colours, the pastel used for glow and pattern, which design and which gradient angle. */
private class EventLook(val g1: Color, val g2: Color, val glow: Color, val design: Int, val orientation: Int)

private fun eventLook(kind: EventKind, seed: Int, palette: HomeCardPalette?, title: String): EventLook {
    val design = Math.floorMod(mixSeed(seed, kind.ordinal + 101), EVENT_DECOR_DESIGNS)
    // Same colours as the item's card in the library (see homeExpiryPalette).
    if (palette != null) return EventLook(palette.g1, palette.g2, palette.col, design, 0)
    when (kind) {
        EventKind.Subscription -> {
            val brand = brandFor(title)
            val accent = brand?.accent ?: CardTop
            return EventLook(brand?.top ?: CardTop, brand?.bottom ?: CardBottom, lerp(accent, Color.White, .6f), design, 0)
        }
        EventKind.Warranty -> {
            val base = WarrantyPalette.forId(seed.toLong())
            return EventLook(base, lerp(base, Color.Black, .35f), lerp(base, Color.White, .6f), design, 0)
        }
        // Deep cool colours only, so the warm lightbulb always stands out.
        EventKind.Tip -> {
            val p = TipPalettes[Math.floorMod(seed, TipPalettes.size)]
            return EventLook(p.g1, p.g2, Color(0xFFFFD98A), design, Math.floorMod(mixSeed(seed, 7), 4))
        }
        else -> Unit
    }
    val p = EventRandomPalettes[Math.floorMod(seed, EventRandomPalettes.size)]
    return EventLook(p.g1, p.g2, p.glow, design, Math.floorMod(mixSeed(seed, 7), 4))
}

/** Slim pill: ~18 dp tall for one line. */
@Composable
private fun EventPill(
    text: String,
    background: Color,
    foreground: Color,
    semiBold: Boolean = false,
    maxLines: Int = 1,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(if (maxLines > 1) 14.dp else 50.dp))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = foreground,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = if (semiBold) FontWeight.SemiBold else FontWeight.Medium,
            ),
        )
    }
}

@Preview(widthDp = 360)
@Composable
private fun EventCardPreviewBirthday() {
    MaterialTheme { EventCard(EventKind.Birthday, "Mom's Birthday", "Tomorrow") }
}

@Preview(widthDp = 360)
@Composable
private fun EventCardPreviewTravel() {
    MaterialTheme { EventCard(EventKind.Travel, "Trip to Goa", "Today · 6:30 am", subtitle = "Mumbai → Goa") }
}
