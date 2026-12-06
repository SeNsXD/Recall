package com.recall.app.ui.screens

import android.net.Uri
import android.graphics.BlurMaskFilter
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import android.os.Build
import com.recall.app.data.local.ReminderEntity
import com.recall.app.data.local.isAlarm
import com.recall.app.data.local.cleanNote
import com.recall.app.data.local.isLocationReminder
import com.recall.app.data.local.locationPlacement
import androidx.compose.material.icons.outlined.Place
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.util.formatClockTime
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import com.recall.app.reminders.FullScreenAlertHelper
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.ui.graphics.vector.ImageVector
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.components.CardConfirmationMessage
import com.recall.app.ui.components.CompactButton
import com.recall.app.ui.components.EmptyState
import com.recall.app.ui.components.EmptyStateArt
import com.recall.app.ui.components.recallEmptyStateItem
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.components.RecallSwitch
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.util.formatReminderWhen
import com.recall.app.ui.util.openNotificationSettings
import com.recall.app.ui.util.rememberNotificationsEnabled

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import com.recall.app.RecallApplication
import com.recall.app.reminders.ReminderRepeat
import com.recall.app.ui.components.RecallTextField
import com.recall.app.ui.theme.RecallNavBlueAccent
import com.recall.app.ui.theme.RecallNavBlueButtonSurface
import com.recall.app.ui.theme.RecallReminderAlarmAccent
import com.recall.app.ui.theme.RecallReminderHighPriorityAccent
import com.recall.app.ui.theme.RecallReminderLocationAccent
import com.recall.app.ui.theme.RecallReminderNormalAccent
import com.recall.app.ui.theme.RecallSurface
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class UnifiedCreateMode(val label: String) {
    Reminder("Reminder"),
    Alarm("Alarm"),
    Location("Location"),
}

@Composable
fun RemindersScreen(
    onBack: () -> Unit,
    onNew: () -> Unit,
    onOpen: (Long) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    vm: RemindersViewModel = viewModel(),
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedNew = onNew
    val context = LocalContext.current
    var createMode by remember { mutableStateOf<UnifiedCreateMode?>(null) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var completedOpen by rememberSaveable { mutableStateOf(true) }
    var confirmClearCompleted by remember { mutableStateOf(false) }
    var reminderToDelete by remember { mutableStateOf<com.recall.app.data.local.ReminderEntity?>(null) }
    var clearingCompleted by remember { mutableStateOf(false) }

    createMode?.let { initialMode ->
        UnifiedReminderCreateSheet(
            initialMode = initialMode,
            onDismiss = { createMode = null },
            onSaved = { msg ->
                createMode = null
                confirmation = msg
            },
        )
    }

    val state by vm.state.collectAsState()
    val notificationsOn = rememberNotificationsEnabled()
    val now = System.currentTimeMillis()
    val anyArmed = state.items.any { it.enabled && it.scheduledAt > now }
    val alarms = remember(state.items) { state.items.filter { it.isAlarm && !it.isLocationReminder } }
    val locationReminders = remember(state.items) { state.items.filter { it.isLocationReminder } }
    val highPriorityReminders = remember(state.items) { state.items.filter { !it.isAlarm && !it.isLocationReminder && it.highPriority } }
    val regularReminders = remember(state.items) { state.items.filter { !it.isAlarm && !it.isLocationReminder && !it.highPriority } }

    Column(modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            ScreenHeader("Reminders", subtitle = "Not just when. When it matters.", onBack = onBack, inlineWithBackTitle = true)
            confirmation?.let { CardConfirmationMessage(it) }
            Spacer(Modifier.height(14.dp))
            Spacer(Modifier.height(8.dp))
        }

        // Recovery path if the user denied notifications: shown only while it actually matters.
        if (!notificationsOn && anyArmed) {
            item {
                RecallCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notifications are off", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Recall can't remind you until you turn them on.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        CompactButton("Turn on", onClick = { openNotificationSettings(context) }, filled = true)
                    }
                }
            }
        }

        if (state.loaded && state.items.isEmpty() && state.completed.isEmpty()) {
            recallEmptyStateItem(
                tint = RecallCategory.Reminders.tint,
                art = EmptyStateArt.Reminders,
                title = "No reminders",
                message = "Anything you ask Echo to remind you about, or add yourself, shows up here.",
            )
        } else {
            val fsiMissing = Build.VERSION.SDK_INT >= 34 &&
                !FullScreenAlertHelper.isPermissionGranted(context) &&
                (alarms.isNotEmpty() || highPriorityReminders.isNotEmpty())
            if (fsiMissing) {
                item(key = "fsi-permission-warning") {
                    Surface(
                        onClick = { FullScreenAlertHelper.openSettings(context) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Full-screen alarm alerts are off",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    "Tap to allow alarms and urgent reminders over your lock screen.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                )
                            }
                            Text(
                                "Fix",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
            if (locationReminders.isNotEmpty()) {
                item(key = "section-location-reminders") {
                    ReminderSectionHeader("Location Reminders", locationReminders.size, RecallReminderLocationAccent)
                }
                items(locationReminders, key = { it.id }) { r ->
                    ActiveReminderRow(
                        r = r,
                        context = context,
                        now = now,
                        onOpen = onOpen,
                        onDeleteRequest = { reminderToDelete = it },
                        onToggleHighPriority = { target ->
                            vm.toggleHighPriority(
                                reminder = target,
                                onToggled = { isUrgent ->
                                    if (isUrgent) ensureCallScreenAccess(context)
                                    onMessage(if (isUrgent) "Set to high priority" else "Removed from high priority")
                                },
                                onError = onMessage,
                            )
                        },
                        onToggleEnabled = { target, on ->
                            vm.setEnabled(
                                reminder = target,
                                enabled = on,
                                onNeedsNewTime = {
                                    onMessage("That time has passed. Choose a new time to turn it on.")
                                    onOpen(target.id)
                                },
                                onError = onMessage,
                            )
                        }
                    )
                }
            }
            if (alarms.isNotEmpty()) {
                item(key = "section-alarms") {
                    ReminderSectionHeader("Alarms", alarms.size, RecallReminderAlarmAccent)
                }
                items(alarms, key = { it.id }) { r ->
                    ActiveReminderRow(
                        r = r,
                        context = context,
                        now = now,
                        onOpen = onOpen,
                        onDeleteRequest = { reminderToDelete = it },
                        onToggleHighPriority = { target ->
                            vm.toggleHighPriority(
                                reminder = target,
                                onToggled = { isUrgent ->
                                    if (isUrgent) ensureCallScreenAccess(context)
                                    onMessage(if (isUrgent) "Set to high priority" else "Removed from high priority")
                                },
                                onError = onMessage,
                            )
                        },
                        onToggleEnabled = { target, on ->
                            vm.setEnabled(
                                reminder = target,
                                enabled = on,
                                onNeedsNewTime = {
                                    onMessage("That time has passed. Choose a new time to turn it on.")
                                    onOpen(target.id)
                                },
                                onError = onMessage,
                            )
                        }
                    )
                }
            }

            if (highPriorityReminders.isNotEmpty()) {
                item(key = "section-high-priority") {
                    ReminderSectionHeader("High Priority", highPriorityReminders.size, RecallReminderHighPriorityAccent)
                }
                items(highPriorityReminders, key = { it.id }) { r ->
                    ActiveReminderRow(
                        r = r,
                        context = context,
                        now = now,
                        onOpen = onOpen,
                        onDeleteRequest = { reminderToDelete = it },
                        onToggleHighPriority = { target ->
                            vm.toggleHighPriority(
                                reminder = target,
                                onToggled = { isUrgent ->
                                    if (isUrgent) ensureCallScreenAccess(context)
                                    onMessage(if (isUrgent) "Set to high priority" else "Removed from high priority")
                                },
                                onError = onMessage,
                            )
                        },
                        onToggleEnabled = { target, on ->
                            vm.setEnabled(
                                reminder = target,
                                enabled = on,
                                onNeedsNewTime = {
                                    onMessage("That time has passed. Choose a new time to turn it on.")
                                    onOpen(target.id)
                                },
                                onError = onMessage,
                            )
                        }
                    )
                }
            }

            if (regularReminders.isNotEmpty()) {
                if (alarms.isNotEmpty() || highPriorityReminders.isNotEmpty() || locationReminders.isNotEmpty()) {
                    item(key = "section-regular-reminders") {
                        ReminderSectionHeader("Reminders", regularReminders.size, RecallReminderNormalAccent)
                    }
                }
                items(regularReminders, key = { it.id }) { r ->
                    ActiveReminderRow(
                        r = r,
                        context = context,
                        now = now,
                        onOpen = onOpen,
                        onDeleteRequest = { reminderToDelete = it },
                        onToggleHighPriority = { target ->
                            vm.toggleHighPriority(
                                reminder = target,
                                onToggled = { isUrgent ->
                                    if (isUrgent) ensureCallScreenAccess(context)
                                    onMessage(if (isUrgent) "Set to high priority" else "Removed from high priority")
                                },
                                onError = onMessage,
                            )
                        },
                        onToggleEnabled = { target, on ->
                            vm.setEnabled(
                                reminder = target,
                                enabled = on,
                                onNeedsNewTime = {
                                    onMessage("That time has passed. Choose a new time to turn it on.")
                                    onOpen(target.id)
                                },
                                onError = onMessage,
                            )
                        }
                    )
                }
            }
        }
        if (state.completed.isNotEmpty()) {
            item(key = "completed-header") {
                Row(
                    Modifier.fillMaxWidth().clickable { completedOpen = !completedOpen }.padding(top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "COMPLETED RECENTLY (${state.completed.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.completed.isNotEmpty()) TextButton(
                        enabled = !clearingCompleted,
                        onClick = { confirmClearCompleted = true },
                    ) { Text("Clear all") }
                    Icon(
                        if (completedOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (completedOpen) "Collapse completed reminders" else "Expand completed reminders",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (completedOpen) items(state.completed, key = { "done-${it.id}" }) { r ->
                CompletedReminderRow(
                    r,
                    context = context,
                    now = now,
                    onRestore = {
                        vm.setEnabled(
                            reminder = r,
                            enabled = true,
                            onNeedsNewTime = {
                                onMessage("That time has passed. Choose a new time to turn it on.")
                                onOpen(r.id)
                            },
                            onError = onMessage,
                        )
                    },
                    onRemove = { vm.remove(r, onMessage) },
                )
            }
        }
    }
    if (confirmClearCompleted) AlertDialog(
        onDismissRequest = { if (!clearingCompleted) confirmClearCompleted = false },
        title = { Text("Clear completed reminders?") },
        text = { Text("Delete the ${state.completed.size} completed reminder${if(state.completed.size == 1) "" else "s"}? Active reminders will be kept.") },
        confirmButton = { TextButton(enabled = !clearingCompleted, onClick = {
            if (!clearingCompleted) {
                clearingCompleted = true
                vm.clearCompleted(state.completed.map { it.id }.toSet()) { ok, removed ->
                    clearingCompleted = false
                    confirmClearCompleted = false
                    if (ok) onMessage("$removed completed reminder${if(removed == 1) "" else "s"} deleted")
                    else onMessage("Couldn't clear completed reminders. Please try again.")
                }
            }
        }) { Text(if(clearingCompleted) "Clearing…" else "Clear all", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(enabled = !clearingCompleted, onClick = { confirmClearCompleted = false }) { Text("Cancel") } },
    )
    reminderToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { reminderToDelete = null },
            icon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete reminder?") },
            text = { Text("Delete \"${target.title}\"? This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    val entity = target
                    reminderToDelete = null
                    vm.remove(entity) { err -> onMessage(err) }
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { reminderToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
    com.recall.app.ui.components.BottomActionArea {
        com.recall.app.ui.components.SecondaryActionRow {
            PrimaryButton(
                text = "Add Reminder",
                onClick = { createMode = UnifiedCreateMode.Reminder },
                modifier = Modifier.weight(1f),
                leadingIcon = Icons.Outlined.Schedule,
            )
            com.recall.app.ui.components.IconPillButton(
                icon = Icons.Outlined.Alarm,
                description = "Set Alarm",
                onClick = { createMode = UnifiedCreateMode.Alarm },
            )
            com.recall.app.ui.components.IconPillButton(
                icon = Icons.Outlined.Place,
                description = "Location Reminder",
                onClick = { createMode = UnifiedCreateMode.Location },
            )
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveReminderRow(
    r: com.recall.app.data.local.ReminderEntity,
    context: android.content.Context,
    now: Long,
    onOpen: (Long) -> Unit,
    onDeleteRequest: (com.recall.app.data.local.ReminderEntity) -> Unit,
    onToggleHighPriority: (com.recall.app.data.local.ReminderEntity) -> Unit,
    onToggleEnabled: (com.recall.app.data.local.ReminderEntity, Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    onDeleteRequest(r)
                    false
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    onToggleHighPriority(r)
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            val isDelete = dir == SwipeToDismissBoxValue.EndToStart
            val isPriority = dir == SwipeToDismissBoxValue.StartToEnd
            val bgColor = when {
                isDelete -> colors.error.copy(alpha = 0.22f)
                isPriority -> if (r.highPriority) colors.surfaceVariant else colors.primary.copy(alpha = 0.24f)
                else -> androidx.compose.ui.graphics.Color.Transparent
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isPriority) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (isDelete) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Delete", color = colors.error, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = colors.error)
                    }
                } else if (isPriority) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (r.highPriority) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = if (r.highPriority) colors.onSurfaceVariant else colors.primary
                        )
                        Text(
                            if (r.highPriority) "Remove Priority" else "High Priority",
                            color = if (r.highPriority) colors.onSurfaceVariant else colors.primary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    ) {
        val past = r.scheduledAt <= now
        val whenText = formatReminderWhen(r.scheduledAt, context, now)
        val repeatLabel = com.recall.app.reminders.ReminderRepeat.fromStored(r.repeatRule)?.let { " · ${it.label}" }.orEmpty()
        val dateLabel = whenText.substringBeforeLast(" · ")
        val detail = when {
            past && r.enabled -> "Missed · $dateLabel"
            past -> "Passed · $dateLabel"
            else -> dateLabel
        } + repeatLabel
        val isLocation = r.isLocationReminder
        val locationPlacement = r.locationPlacement
        val noteText = r.cleanNote
        val accent = when {
            isLocation -> RecallReminderLocationAccent
            r.isAlarm -> RecallReminderAlarmAccent
            r.highPriority -> RecallReminderHighPriorityAccent
            else -> RecallReminderNormalAccent
        }
        val (clockMain, clockSuffix) = splitClockTime(formatClockTime(r.scheduledAt, context))
        val activeState = r.enabled && !past
        val badgeBg = when {
            !activeState -> colors.surfaceContainerHighest
            isLocation -> colors.tertiaryContainer
            r.isAlarm -> colors.errorContainer
            r.highPriority -> colors.primaryContainer
            else -> colors.secondaryContainer
        }
        val badgeFg = when {
            !activeState -> colors.onSurfaceVariant
            isLocation -> colors.onTertiaryContainer
            r.isAlarm -> colors.onErrorContainer
            r.highPriority -> colors.onPrimaryContainer
            else -> colors.onSecondaryContainer
        }
        RecallCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = { onOpen(r.id) },
            containerColor = colors.surfaceContainerLow,
            borderless = true,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = badgeBg,
                    modifier = Modifier.width(88.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            clockMain,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = badgeFg,
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (clockSuffix != null) {
                            Text(
                                clockSuffix.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = badgeFg.copy(alpha = 0.85f),
                                maxLines = 1,
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        r.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (r.enabled) colors.onSurface else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isLocation && !locationPlacement.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Place,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                locationPlacement,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (noteText.isNotEmpty() && (!isLocation || (locationPlacement != null && !noteText.equals("Stored at: $locationPlacement", ignoreCase = true)))) {
                        Text(
                            noteText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                RecallSwitch(
                    checked = r.enabled,
                    onCheckedChange = { on -> onToggleEnabled(r, on) },
                )
            }
        }
    }
}

/** One completed reminder; swipe either way to remove it. Restore re-arms it (or asks for a new time if it has passed). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompletedReminderRow(
    r: com.recall.app.data.local.ReminderEntity,
    context: android.content.Context,
    now: Long,
    onRestore: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val successColor = com.recall.app.ui.theme.recallSuccessColor()
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) { onRemove(); true } else false
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(colors.errorContainer).padding(horizontal = 20.dp),
                contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = "Remove", tint = colors.onErrorContainer)
            }
        },
    ) {
        RecallCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(successColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = successColor, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        r.title,
                        style = MaterialTheme.typography.titleMedium.copy(textDecoration = TextDecoration.LineThrough),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(formatReminderWhen(r.scheduledAt, context, now), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                TextButton(onClick = onRestore) { Text("Restore", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

private val clockSuffixRegex = Regex("^(.*?)[\\s\\u00A0\\u202F]*([AaPp]\\.?[Mm]\\.?)$")

/** "5:00 PM" -> ("5:00", "pm"). 24-hour or unrecognised formats come back whole with a null suffix. */
private fun splitClockTime(text: String): Pair<String, String?> {
    val m = clockSuffixRegex.find(text.trim()) ?: return text to null
    val main = m.groupValues[1]
    if (main.isBlank()) return text to null
    return main to m.groupValues[2].lowercase()
}

@Composable
private fun ReminderSectionHeader(title: String, count: Int, accent: Color = RecallReminderNormalAccent) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Text(
            title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = cs.onSurface,
        )
        Surface(shape = CircleShape, color = cs.surfaceContainerHigh) {
            Text(
                "$count",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
    }
}

/**
 * Unified simplified creation sheet for Reminders, Alarms, and Location reminders
 * with consistent controls and a built-in Hours Later quick picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnifiedReminderCreateSheet(
    initialMode: UnifiedCreateMode,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication
    val scope = rememberCoroutineScope()
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }

    var mode by remember { mutableStateOf(initialMode) }
    var title by remember { mutableStateOf("") }
    var locationWhere by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var useHoursLater by remember { mutableStateOf(false) }
    var hoursInput by remember { mutableStateOf("2") }
    var pickedDate by remember { mutableStateOf(LocalDate.now()) }
    var pickedTime by remember { mutableStateOf(LocalTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0)) }
    var repeat by remember { mutableStateOf<ReminderRepeat?>(null) }
    var highPriority by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val modeAccent = when (mode) {
        UnifiedCreateMode.Reminder -> if (highPriority) RecallReminderHighPriorityAccent else RecallReminderNormalAccent
        UnifiedCreateMode.Alarm -> RecallReminderAlarmAccent
        UnifiedCreateMode.Location -> RecallReminderLocationAccent
    }

    fun computeScheduledAt(): Long? {
        val nowMs = System.currentTimeMillis()
        return if (useHoursLater) {
            val hours = parseHoursLaterInput(hoursInput) ?: return null
            nowMs + (hours * 3_600_000.0).toLong().coerceAtLeast(60_000L)
        } else {
            val zone = ZoneId.systemDefault()
            var candidate = pickedDate.atTime(pickedTime).atZone(zone).toInstant().toEpochMilli()
            if (candidate <= nowMs && pickedDate == LocalDate.now()) {
                candidate = pickedDate.plusDays(1).atTime(pickedTime).atZone(zone).toInstant().toEpochMilli()
            }
            if (candidate <= nowMs) null else candidate
        }
    }

    fun performSave() {
        val scheduledAt = computeScheduledAt()
        if (scheduledAt == null) {
            error = if (useHoursLater) "Enter valid hours from now (e.g. 1, 2, 0.5)" else "Choose a time in the future"
            return
        }
        val cleanTitle = title.trim()
        val cleanWhere = locationWhere.trim()
        val finalTitle = when (mode) {
            UnifiedCreateMode.Alarm -> cleanTitle.ifBlank { "Alarm" }
            UnifiedCreateMode.Location -> {
                if (cleanTitle.isBlank()) {
                    error = "Enter what you put down"
                    return
                }
                cleanTitle
            }
            UnifiedCreateMode.Reminder -> {
                if (cleanTitle.isBlank()) {
                    error = "Enter a reminder title"
                    return
                }
                cleanTitle
            }
        }
        if (mode == UnifiedCreateMode.Location && cleanWhere.isBlank()) {
            error = "Enter where you put it"
            return
        }

        val finalNote = when (mode) {
            UnifiedCreateMode.Alarm -> "[ALARM]" + note.trim().takeIf { it.isNotEmpty() }?.let { " $it" }.orEmpty()
            UnifiedCreateMode.Location -> buildString {
                append("[LOCATION] Stored at: ")
                append(cleanWhere)
                if (note.isNotBlank()) {
                    append('\n')
                    append(note.trim())
                }
            }
            UnifiedCreateMode.Reminder -> note.trim().ifBlank { null }
        }
        val isUrgent = mode == UnifiedCreateMode.Alarm || mode == UnifiedCreateMode.Location || highPriority

        busy = true
        error = null
        scope.launch {
            val ok = runCatching {
                app.reminderRepository.create(
                    title = finalTitle,
                    note = finalNote,
                    scheduledAt = scheduledAt,
                    enabled = true,
                    repeat = repeat,
                    highPriority = isUrgent,
                )
            }.isSuccess
            busy = false
            if (ok) {
                if (isUrgent) ensureCallScreenAccess(context)
                val timeStr = formatClockTime(scheduledAt, context)
                val baseMsg = when (mode) {
                    UnifiedCreateMode.Alarm -> "Alarm set for $timeStr"
                    UnifiedCreateMode.Location -> "Saved where you put $finalTitle · $timeStr"
                    UnifiedCreateMode.Reminder -> "Reminder saved for $timeStr"
                }
                val finalMsg = if (!com.recall.app.reminders.ReminderNotifications.canPost(context)) {
                    "$baseMsg, but notifications are off"
                } else baseMsg
                onSaved(finalMsg)
            } else {
                error = "Couldn't save. Please try again."
            }
        }
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        performSave()
    }

    fun triggerSave() {
        if (busy) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            performSave()
        }
    }

    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UnifiedCreateMode.entries.forEach { m ->
                    val selected = mode == m
                    val chipContainer = when {
                        !selected -> cs.surfaceContainerHigh
                        m == UnifiedCreateMode.Alarm -> cs.errorContainer
                        m == UnifiedCreateMode.Location -> cs.tertiaryContainer
                        else -> cs.primaryContainer
                    }
                    val chipContent = when {
                        !selected -> cs.onSurfaceVariant
                        m == UnifiedCreateMode.Alarm -> cs.onErrorContainer
                        m == UnifiedCreateMode.Location -> cs.onTertiaryContainer
                        else -> cs.onPrimaryContainer
                    }
                    Surface(
                        onClick = { mode = m; error = null },
                        shape = CircleShape,
                        color = chipContainer,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = m.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = chipContent,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            RecallTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = when (mode) {
                    UnifiedCreateMode.Alarm -> "Alarm label (optional)"
                    UnifiedCreateMode.Location -> "Item name"
                    UnifiedCreateMode.Reminder -> "What to remember"
                },
                placeholder = when (mode) {
                    UnifiedCreateMode.Alarm -> "Wake up, Medicine…"
                    UnifiedCreateMode.Location -> "Passport, Spare keys…"
                    UnifiedCreateMode.Reminder -> "Call Rahul, Pay electricity bill…"
                },
            )

            if (mode == UnifiedCreateMode.Location) {
                RecallTextField(
                    value = locationWhere,
                    onValueChange = { locationWhere = it; error = null },
                    label = "Where did you put it?",
                    placeholder = "Top desk drawer, Blue backpack…",
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = { useHoursLater = false; error = null },
                    shape = CircleShape,
                    color = if (!useHoursLater) cs.secondaryContainer else cs.surfaceContainerHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Date & Time",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (!useHoursLater) cs.onSecondaryContainer else cs.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    onClick = { useHoursLater = true; error = null },
                    shape = CircleShape,
                    color = if (useHoursLater) cs.secondaryContainer else cs.surfaceContainerHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Hours Later",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (useHoursLater) cs.onSecondaryContainer else cs.onSurfaceVariant,
                        )
                    }
                }
            }

            if (useHoursLater) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("1", "2", "4", "6", "12").forEach { preset ->
                        val active = hoursInput.trim() == preset
                        Surface(
                            onClick = { hoursInput = preset; error = null },
                            shape = CircleShape,
                            color = if (active) cs.primaryContainer else cs.surfaceContainerHigh,
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${preset}h",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) cs.onPrimaryContainer else cs.onSurface,
                                )
                            }
                        }
                    }
                }
                RecallTextField(
                    value = hoursInput,
                    onValueChange = { hoursInput = it; error = null },
                    label = "Hours from now",
                    placeholder = "e.g. 2 or 1.5",
                )
                computeScheduledAt()?.let { targetMs ->
                    Text(
                        text = "Fires at ${formatClockTime(targetMs, context)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.primary,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val dateLabel = remember(pickedDate) {
                        pickedDate.format(DateTimeFormatter.ofPattern("EEE, d MMM"))
                    }
                    val timeLabel = remember(pickedTime, is24Hour) {
                        pickedTime.format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a"))
                    }
                    Surface(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                            Text("Date", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text(dateLabel, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = cs.onSurface)
                        }
                    }
                    Surface(
                        onClick = { showTimePicker = true },
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                            Text("Time", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text(timeLabel, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = cs.onSurface)
                        }
                    }
                }
            }

            Text("Repeat", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            ReminderRepeatChips(repeat, { repeat = it }, enabled = !busy)

            if (mode == UnifiedCreateMode.Reminder) {
                HighPriorityRow(highPriority) { highPriority = it }
            }

            RecallTextField(
                value = note,
                onValueChange = { note = it },
                label = "Note (optional)",
                placeholder = "Extra details…",
            )

            error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !busy,
                ) {
                    Text("Cancel")
                }
                PrimaryButton(
                    text = when {
                        busy -> "Saving…"
                        mode == UnifiedCreateMode.Alarm -> "Set Alarm"
                        mode == UnifiedCreateMode.Location -> "Save Location"
                        else -> "Save Reminder"
                    },
                    onClick = ::triggerSave,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showDatePicker) ReminderDatePickerDialog(pickedDate, { pickedDate = it }, { showDatePicker = false })
    if (showTimePicker) ReminderTimePickerDialog(pickedTime, is24Hour, { pickedTime = it }, { showTimePicker = false })
}
