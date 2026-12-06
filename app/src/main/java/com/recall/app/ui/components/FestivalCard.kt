package com.recall.app.ui.components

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Festival / public-holiday card for the Home Life Feed.
 * 170 dp tall, fills the width it is given (Home already applies the 20 dp side margins).
 * Layout: [tag pill] / [title] / [Today|Tomorrow pill] on the left, artwork on the right.
 * Text uses MaterialTheme.typography, so it picks up the app's Rubik font from your theme.
 */
@Composable
fun FestivalCard(
    spec: FestivalCardSpec,
    day: FestivalDay,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val artRes = remember(spec.key) {
        context.resources.getIdentifier("festival_${spec.key}", "drawable", context.packageName)
    }
    val shape = RoundedCornerShape(20.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(shape)
            .background(Brush.linearGradient(spec.gradient))
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(spec.glow.copy(alpha = 0.40f), Color.Transparent),
                        center = Offset(size.width * (1f - spec.artWidth / 2f), size.height / 2f),
                        radius = size.height * 1.05f,
                    )
                )
            }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = "${spec.title}, ${day.label}" },
    ) {
        val artWidth = maxWidth * spec.artWidth

        // Text column and artwork column never share space, so they cannot overlap.
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(maxWidth - artWidth)
                .fillMaxHeight()
                .padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Pill(
                text = spec.tag,
                background = spec.content.copy(alpha = 0.14f),
                foreground = spec.content,
            )
            Text(
                text = spec.title,
                color = spec.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = spec.titleSp.sp,
                    lineHeight = (spec.titleSp * 1.1f).sp,
                ),
            )
            Pill(
                text = day.label,
                background = spec.content,
                foreground = spec.dateText,
                semiBold = true,
            )
        }

        if (artRes != 0) {
            Image(
                painter = painterResource(artRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = if (spec.bleedBottom) Alignment.BottomCenter else Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(artWidth)
                    .fillMaxHeight()
                    .padding(
                        top = spec.artTopPad.dp,
                        end = if (spec.bleedBottom) 0.dp else 12.dp,
                        bottom = if (spec.bleedBottom) 0.dp else 14.dp,
                    ),
            )
        }
    }
}

/** Slim pill: ~18 dp tall, single line. */
@Composable
private fun Pill(
    text: String,
    background: Color,
    foreground: Color,
    semiBold: Boolean = false,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 9.dp, vertical = 2.dp),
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

@Preview(widthDp = 360)
@Composable
private fun FestivalCardPreviewHoliTomorrow() {
    MaterialTheme { FestivalCard(FestivalCards.get("holi")!!, FestivalDay.Tomorrow) }
}

@Preview(widthDp = 360)
@Composable
private fun FestivalCardPreviewRepublicDayToday() {
    MaterialTheme { FestivalCard(FestivalCards.get("republic_day")!!, FestivalDay.Today) }
}
