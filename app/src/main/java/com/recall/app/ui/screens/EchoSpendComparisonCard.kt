package com.recall.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ask.AskRecallInsights
import com.recall.app.ask.SpendComparison
import com.recall.app.ask.SpendReceipt
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary

/**
 * Answer card for "did I spend more this month than last month?" (mockup frames 2a and 2b): this month, last month
 * and the difference, a small two-bar chart, and a "from N receipts" row that opens the receipts that were used.
 */
@Composable
internal fun EchoSpendComparisonCard(
    comparison: SpendComparison,
    onOpenReceipt: (SpendReceipt) -> Unit,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
) {
    val reduceMotion = rememberEchoReduceMotion()
    var expanded by rememberSaveable(resetKey) { mutableStateOf(false) }
    val animatedChevron by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "Receipts chevron",
    )
    val chevron = if (reduceMotion) (if (expanded) 180f else 0f) else animatedChevron
    val meta = comparison.thisMonthName.take(3) + (comparison.lastTotal?.let { " vs " + comparison.lastMonthName.take(3) } ?: "")

    EchoCard(title = "Spending", icon = Icons.Outlined.ReceiptLong, meta = meta, modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                comparison.difference?.let { diff ->
                    val sign = if (diff > 0.0) "+" else if (diff < 0.0) "-" else ""
                    Text(
                        sign + AskRecallInsights.money(Math.abs(diff)),
                        color = RecallTextPrimary,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
                        maxLines = 1,
                    )
                }
                EchoFigureRow("This month", AskRecallInsights.money(comparison.thisTotal))
                EchoFigureRow("Last month", comparison.lastTotal?.let { AskRecallInsights.money(it) } ?: "No receipts")
                comparison.differenceText?.let { EchoFigureRow("Difference", it) }
            }
            comparison.lastTotal?.let { last ->
                EchoTwoBars(
                    current = comparison.thisTotal,
                    previous = last,
                    currentLabel = comparison.thisMonthName.take(3),
                    previousLabel = comparison.lastMonthName.take(3),
                    description = comparison.chartDescription,
                )
            }
        }

        EchoCardDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide the receipts" else "Show the receipts") { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Receipt, contentDescription = null, tint = RecallTextSecondary, modifier = Modifier.size(18.dp))
            Text(
                "from ${comparison.receiptCount} ${if (comparison.receiptCount == 1) "receipt" else "receipts"}",
                Modifier.weight(1f),
                color = RecallTextPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
            )
            Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = RecallTextSecondary, modifier = Modifier.size(20.dp).rotate(chevron))
        }
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
            exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut(),
        ) {
            Column {
                comparison.receipts.forEachIndexed { index, receipt ->
                    if (index > 0) EchoCardDivider()
                    EchoReceiptRow(receipt) { onOpenReceipt(receipt) }
                }
            }
        }
    }
}

@Composable
private fun EchoFigureRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
        Text(value, color = RecallTextPrimary, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1)
    }
}

@Composable
private fun EchoReceiptRow(receipt: SpendReceipt, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EchoIconTile(Icons.Outlined.Receipt, 36.dp)
        Column(Modifier.weight(1f)) {
            Text(
                receipt.title,
                color = RecallTextPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(receipt.dateLabel, color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), maxLines = 1)
        }
        Text(
            receipt.amountText,
            color = RecallTextPrimary,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold),
            maxLines = 1,
        )
    }
}

/** Two bars on one scale: the current month in the accent colour, the month before it quieter. */
@Composable
private fun EchoTwoBars(current: Double, previous: Double, currentLabel: String, previousLabel: String, description: String) {
    val accent = MaterialTheme.colorScheme.primary
    val quiet = RecallTextSecondary.copy(alpha = .5f)
    val top = maxOf(current, previous).coerceAtLeast(1.0)
    Column(
        Modifier.width(92.dp).clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().height(76.dp)) {
            val barWidth = 30.dp.toPx()
            val gap = 12.dp.toPx()
            val left = (size.width - (barWidth * 2 + gap)) / 2f
            val radius = CornerRadius(7.dp.toPx())
            listOf(current to accent, previous to quiet).forEachIndexed { i, (value, color) ->
                val h = (size.height * (value / top).toFloat()).coerceAtLeast(6.dp.toPx())
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left + i * (barWidth + gap), size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = radius,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
            Text(currentLabel, Modifier.width(30.dp), color = RecallTextSecondary, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), textAlign = TextAlign.Center, maxLines = 1)
            Text(previousLabel, Modifier.width(30.dp), color = RecallTextSecondary, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}
