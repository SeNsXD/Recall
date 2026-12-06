package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.data.AlertSettings
import com.recall.app.data.AlertSlot
import com.recall.app.data.AlertUnit
import com.recall.app.ui.theme.RecallBackground
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurfaceHigh

private data class DraftAlert(val on: Boolean, val text: String, val unit: AlertUnit)

private fun AlertUnit.short(): String = when (this) {
    AlertUnit.Minutes -> "min"
    AlertUnit.Hours -> "hr"
    AlertUnit.Days -> "day"
}

/** An alert may be at most 30 days before the date. */
private const val MAX_MINUTES = 30 * 24 * 60

/**
 * Alerts on or off, and when each one fires. Each alert is one rounded row: how many, a one-tap
 * min / hr / day selector, and its own switch. It scrolls on compact screens to avoid clipped controls.
 */
@Composable
fun SubscriptionAlertsDialog(
    current: AlertSettings,
    androidNotificationsOn: Boolean = true,
    onOpenAndroidSettings: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (AlertSettings) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var enabled by remember { mutableStateOf(current.enabled) }
    val drafts = remember {
        mutableStateListOf<DraftAlert>().apply { addAll(current.slots.map { DraftAlert(it.on, it.amount.toString(), it.unit) }) }
    }

    fun minutesOf(d: DraftAlert): Int? = d.text.toIntOrNull()
        ?.takeIf { it >= 1 }
        ?.let { it * d.unit.minutes }
        ?.takeIf { it <= MAX_MINUTES }
    val valid = drafts.all { minutesOf(it) != null }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = colors.surface,
        ) {
            Column(
                Modifier.imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(colors.primary.copy(alpha = .14f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.NotificationsActive, null, tint = colors.primary, modifier = Modifier.size(22.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text("Subscription phone alerts", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Send phone notifications before a subscription renews or expires. Home feed cards are controlled separately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                // Master switch.
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RecallSurfaceHigh)
                        .clickable { enabled = !enabled }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Phone notifications", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (enabled) "On" else "Off",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (enabled) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    RecallSwitch(checked = enabled, onCheckedChange = { enabled = it })
                }

                if (!androidNotificationsOn) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(colors.error.copy(alpha = .10f)).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("Android is blocking these notifications", style = MaterialTheme.typography.titleSmall, color = colors.error)
                        Text("Open Android notification settings to allow them.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        TextButton(onClick = onOpenAndroidSettings, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
                            Text("Open Android settings")
                        }
                    }
                }

                Text(
                    "REMIND ME BEFORE",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    drafts.forEachIndexed { i, d ->
                        val active = enabled && d.on
                        val bad = minutesOf(d) == null
                        val rowShape = RoundedCornerShape(16.dp)
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(rowShape)
                                .background(RecallSurfaceHigh)
                                .border(1.dp, if (active) colors.primary.copy(alpha = .35f) else RecallOutline, rowShape)
                                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // How many.
                            val numberShape = RoundedCornerShape(12.dp)
                            Box(
                                Modifier.alpha(if (active) 1f else .5f)
                                    .width(58.dp).height(44.dp)
                                    .clip(numberShape)
                                    .background(RecallBackground)
                                    .border(1.dp, if (bad && active) colors.error else RecallOutline, numberShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicTextField(
                                    value = d.text,
                                    onValueChange = { drafts[i] = d.copy(text = it.filter(Char::isDigit).take(4)) },
                                    enabled = active,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        color = colors.onSurface,
                                        textAlign = TextAlign.Center,
                                    ),
                                    cursorBrush = SolidColor(colors.primary),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                )
                            }
                            // Which unit: one tap, no dropdown.
                            val trackShape = RoundedCornerShape(12.dp)
                            Row(
                                Modifier.weight(1f).alpha(if (active) 1f else .5f)
                                    .height(44.dp)
                                    .clip(trackShape)
                                    .background(RecallBackground)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                AlertUnit.values().forEach { u ->
                                    val selected = d.unit == u
                                    Box(
                                        Modifier.weight(1f).height(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) colors.primary.copy(alpha = .20f) else RecallBackground)
                                            .clickable(enabled = active) { drafts[i] = d.copy(unit = u) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            u.short(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            RecallSwitch(checked = d.on, enabled = enabled, onCheckedChange = { drafts[i] = d.copy(on = it) })
                        }
                    }
                }

                if (!valid) Text(
                    "Each alert must be between 1 minute and 30 days.",
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 4.dp),
                )

                // Actions.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(
                        onClick = { onSave(AlertSettings(enabled, drafts.map { AlertSlot(it.on, it.text.toInt(), it.unit) })) },
                        enabled = valid,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.padding(start = 8.dp),
                    ) { Text("Save", fontWeight = FontWeight.Medium) }
                }
            }
        }
    }
}
