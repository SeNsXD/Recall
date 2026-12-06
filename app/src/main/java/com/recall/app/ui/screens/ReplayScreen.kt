package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.model.ReplayEvent
import com.recall.app.model.ReplayFilter
import com.recall.app.model.ReplayKind
import com.recall.app.ui.components.EmptyState

private val TlCard = Color(0xFF14161B)
private val TlLine = Color(0xFF262A33)
private val TlMuted = Color(0xFF9AA0AE)
private val TlText = Color(0xFFF2F3F7)
private val TlAccent = Color(0xFF9DB4FF)

private data class TlStyle(val label: String, val icon: ImageVector, val tint: Color, val tile: Color)

private fun styleOf(kind: ReplayKind) = when (kind) {
    ReplayKind.Memory -> TlStyle("NOTE", Icons.Outlined.Description, Color(0xFFA78BFA), Color(0xFF2A1D4D))
    ReplayKind.Thing -> TlStyle("WHERE I PUT IT", Icons.Outlined.Place, Color(0xFFFF8FB1), Color(0xFF3A1A28))
    ReplayKind.Reminder -> TlStyle("REMINDER", Icons.Outlined.Alarm, Color(0xFFF5A04C), Color(0xFF3A2A17))
    ReplayKind.Receipt -> TlStyle("RECEIPT", Icons.Outlined.Receipt, Color(0xFF38D9A9), Color(0xFF123228))
    ReplayKind.Warranty -> TlStyle("WARRANTY", Icons.Outlined.VerifiedUser, Color(0xFF6F9CF5), Color(0xFF182645))
    ReplayKind.Subscription -> TlStyle("SUBSCRIPTION", Icons.Outlined.Autorenew, TlAccent, Color(0xFF1B2243))
    ReplayKind.File -> TlStyle("FILE", Icons.Outlined.InsertDriveFile, Color(0xFF7DD3FC), Color(0xFF10303E))
    ReplayKind.Snap -> TlStyle("SNAP", Icons.Outlined.PhotoCamera, Color(0xFFF0ABFC), Color(0xFF35193D))
}

@Composable
fun ReplayScreen(
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    vm: ReplayViewModel = viewModel(),
) {
    val state by vm.state.collectAsState()
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 32.dp),
    ) {
        item {
            if (header != null) header() else Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                com.recall.app.ui.components.RecallBackButton(onClick = onBack)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Timeline", style = MaterialTheme.typography.headlineMedium)
                    Text("Your life, remembered.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            WeekSummary(state.weekTotal, state.weekBars, state.todayIndex)
            Spacer(Modifier.height(14.dp))
            FilterDropdown(state.filter, vm::onFilter)
            Spacer(Modifier.height(6.dp))
        }

        if (state.loaded && state.groups.isEmpty()) {
            item {
                if (state.hasAnyEvents) {
                    EmptyState(icon = Icons.Outlined.History, title = "Nothing matches that filter.", message = "Try a different filter.")
                } else {
                    EmptyState(icon = Icons.Outlined.History, title = "Nothing in your timeline yet.", message = "Your Recall activity will appear here.")
                }
            }
        }

        state.groups.forEach { (day, events) ->
            item(key = "h_$day") { DayHeader(day, events.size) }
            items(events, key = { it.id }) { e -> TimelineCard(e, onClick = e.targetRoute?.let { route -> { onOpen(route) } }) }
        }
    }
}

/** "14 things this week" with one bar per day, Monday to Sunday; today's bar is highlighted. */
@Composable
private fun WeekSummary(total: Int, bars: List<Int>, todayIndex: Int) {
    val max = (bars.maxOrNull() ?: 0).coerceAtLeast(1)
    val letters = listOf("M", "T", "W", "T", "F", "S", "S")
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = TlCard, border = BorderStroke(1.dp, TlLine)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column {
                Text("$total", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp, fontWeight = FontWeight.SemiBold), color = TlText)
                Text(if (total == 1) "thing this week" else "things this week", style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = TlMuted)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bars.forEachIndexed { i, n ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(
                                Modifier.fillMaxWidth().fillMaxHeight((n.toFloat() / max).coerceIn(0.08f, 1f))
                                    .clip(RoundedCornerShape(5.dp)).background(if (i == todayIndex) TlAccent else Color(0xFF2B3350)),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(letters[i], style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TlMuted)
                    }
                }
            }
        }
    }
}

/** One drop-down to pick the card type, instead of a row of chips to scroll through. */
@Composable
private fun FilterDropdown(selected: ReplayFilter, onSelect: (ReplayFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun tintOf(f: ReplayFilter) = f.kind?.let { styleOf(it).tint } ?: TlAccent
    Box {
        Surface(onClick = { open = true }, shape = RoundedCornerShape(20.dp), color = TlCard, border = BorderStroke(1.dp, TlLine)) {
            Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(tintOf(selected)))
                Text(selected.label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = TlText, maxLines = 1)
                Icon(Icons.Outlined.ExpandMore, contentDescription = "Choose card type", tint = TlMuted, modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(TlCard)) {
            ReplayFilter.values().forEach { f ->
                DropdownMenuItem(
                    text = { Text(f.label, color = if (f == selected) TlText else Color(0xFFB4BBCB), fontWeight = if (f == selected) FontWeight.SemiBold else FontWeight.Normal) },
                    leadingIcon = { Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(tintOf(f))) },
                    onClick = { open = false; onSelect(f) },
                )
            }
        }
    }
}

@Composable
private fun DayHeader(day: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(day, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = TlText, modifier = Modifier.weight(1f))
        Text(
            "$count",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = TlAccent,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B2243)).padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** One event as a card: a tinted icon tile, "KIND · Saved", the title and detail, and the time (plus an amount) on the right. Deleted items are dimmed. */
@Composable
private fun TimelineCard(e: ReplayEvent, onClick: (() -> Unit)?) {
    val style = styleOf(e.kind)
    val body: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(style.tile), contentAlignment = Alignment.Center) {
                Icon(style.icon, contentDescription = null, tint = style.tint, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    buildAnnotatedString {
                        append(style.label)
                        append("  ·  ")
                        withStyle(SpanStyle(color = if (e.deleted) Color(0xFFFF8A8A) else TlMuted)) { append(e.tag) }
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .8.sp),
                    color = style.tint,
                    maxLines = 1,
                )
                Text(e.detail, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = TlText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                e.secondary?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp), color = TlMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(e.time, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp), color = Color(0xFF8D96A8), textAlign = TextAlign.End)
                e.badge?.let { Text(it, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = style.tint, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
    }
    val modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).then(if (e.deleted) Modifier.alpha(0.62f) else Modifier)
    if (onClick != null) Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(18.dp), color = TlCard, border = BorderStroke(1.dp, TlLine), content = body)
    else Surface(modifier = modifier, shape = RoundedCornerShape(18.dp), color = TlCard, border = BorderStroke(1.dp, TlLine), content = body)
}
