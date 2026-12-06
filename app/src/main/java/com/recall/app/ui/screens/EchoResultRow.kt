package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ask.InsightItem
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary

/**
 * One tappable row in a list answer (mockup frame 3): a card-type icon, the title, a date line and a status tag such
 * as "2 days left". Rows that carry no tag fall back to their old badge text, flattened onto one line.
 */
@Composable
internal fun EchoResultRow(item: InsightItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dateText = item.dateLabel ?: item.subtitle
    val tagText = item.tag ?: item.badge.replace('\n', ' ').trim()
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        color = RecallSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, RecallOutline),
    ) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EchoIconTile(cardCategoryIcon(item.category), 40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    item.title,
                    color = RecallTextPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dateText.isNotBlank()) {
                        Text(
                            dateText,
                            Modifier.weight(1f, fill = false),
                            color = RecallTextSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (tagText.isNotBlank()) {
                        EchoStatusTag(tagText, if (item.tagUrgent) EchoTagTone.Warning else EchoTagTone.Neutral)
                    }
                }
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = RecallTextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}
