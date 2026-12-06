package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ask.InsightItem
import java.time.format.TextStyle
import java.util.Locale

private val NextDaysSpelled = listOf("Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine")

/** "Three things need you in the next 7 days. The first one is in 2 days." Null when there is nothing to say. */
internal fun echoNextDaysHeadline(items: List<InsightItem>): String? {
    if (items.isEmpty()) return null
    val n = items.size
    val count = NextDaysSpelled.getOrNull(n) ?: n.toString()
    val lead = if (n == 1) "One thing needs you in the next 7 days." else "$count things need you in the next 7 days."
    val first = items.first().daysAway ?: return lead
    val whenText = when {
        first <= 0 -> "today"
        first == 1 -> "tomorrow"
        else -> "in $first days"
    }
    return "$lead ${if (n == 1) "It is" else "The first one is"} $whenText."
}

/** "in 2 days", "tomorrow", "today". */
internal fun echoInDaysLabel(daysAway: Int): String = when {
    daysAway <= 0 -> "today"
    daysAway == 1 -> "tomorrow"
    else -> "in $daysAway days"
}

private data class NextDaysTone(val tileBg: Color, val tint: Color)

/** Amber when it is two days away or less, blue up to five, green after that. */
private fun nextDaysTone(daysAway: Int): NextDaysTone = when {
    daysAway <= 2 -> NextDaysTone(Color(0xFF3A2A17), Color(0xFFF5A04C))
    daysAway <= 5 -> NextDaysTone(Color(0xFF182645), Color(0xFF6F9CF5))
    else -> NextDaysTone(Color(0xFF123228), Color(0xFF38D9A9))
}

/**
 * The answer to "What's coming up": a "NEXT 7 DAYS" card with one row per item (a month/day tile, the title, what it is
 * and how far away it is).
 */
@Composable
internal fun EchoNextDaysCard(
    items: List<InsightItem>,
    onOpenItem: (InsightItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val line = Color(0xFF232732)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF14161B),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, Color(0xFF262A33)),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "NEXT 7 DAYS",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (items.size == 1) "1 item" else "${items.size} items",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = AskRecallPalette.muted,
                )
            }
            items.forEach { item ->
                HorizontalDivider(color = line)
                NextDaysRow(item, onClick = { onOpenItem(item) })
            }
        }
    }
}

/** A full-width "View all in Timeline" style link under a list of results. */
@Composable
internal fun EchoViewAllLink(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        color = Color(0xFF14161B),
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, Color(0xFF262A33)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun NextDaysRow(item: InsightItem, onClick: () -> Unit) {
    val days = item.daysAway ?: 0
    val tone = nextDaysTone(days)
    val month = item.date?.month?.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)?.uppercase(Locale.ENGLISH)
    val day = item.date?.dayOfMonth?.toString()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = item.route != null, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier.size(width = 56.dp, height = 56.dp).background(tone.tileBg, RoundedCornerShape(16.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (month != null && day != null) {
                Text(month, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .6.sp), color = tone.tint)
                Text(day, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold), color = tone.tint)
            } else {
                Text(item.badge.replace('\n', ' '), style = MaterialTheme.typography.labelSmall, color = tone.tint, textAlign = TextAlign.Center)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
                color = AskRecallPalette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = AskRecallPalette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            echoInDaysLabel(days),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = tone.tint,
            maxLines = 1,
        )
    }
}
