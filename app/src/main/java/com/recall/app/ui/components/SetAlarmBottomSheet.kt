package com.recall.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.recall.app.RecallApplication
import com.recall.app.reminders.ReminderRepeat
import com.recall.app.ui.screens.ReminderTimePickerDialog
import com.recall.app.ui.screens.ensureCallScreenAccess
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.util.formatPickedTime
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** How frequently the alarm should ring. */
enum class AlarmFrequency(val label: String) {
    Once("Once"),
    Daily("Daily"),
    DayOfWeek("Day of week")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetAlarmBottomSheet(
    onDismiss: () -> Unit,
    onAlarmSaved: (count: Int) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication
    val reminderRepo = app.reminderRepository
    val is24Hour = android.text.format.DateFormat.is24HourFormat(context)
    val coroutineScope = rememberCoroutineScope()

    var selectedTime by remember {
        mutableStateOf(LocalTime.of(7, 0))
    }
    var showTimePicker by remember { mutableStateOf(false) }
    var frequency by remember { mutableStateOf(AlarmFrequency.Daily) }
    var selectedDays by remember {
        val today = LocalDate.now().dayOfWeek
        mutableStateOf(setOf(today))
    }
    var label by remember { mutableStateOf("Alarm") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Live countdown calculation
    val now = LocalDateTime.now()
    val scheduleSummary = remember(selectedTime, frequency, selectedDays, now) {
        calculateScheduleSummary(selectedTime, frequency, selectedDays, is24Hour, now)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Permission result handled
    }

    fun executeSave() {
        if (isSaving) return
        isSaving = true
        errorMessage = null

        coroutineScope.launch {
            try {
                // Ensure notification permission
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }

                // Ensure full screen wake-up alarm permission
                ensureCallScreenAccess(context)

                val zone = ZoneId.systemDefault()
                val currentDateTime = LocalDateTime.now(zone)
                val cleanLabel = label.trim().ifBlank { "Alarm" }

                val alarmsToCreate = calculateAlarmTargets(
                    selectedTime = selectedTime,
                    frequency = frequency,
                    selectedDays = selectedDays,
                    cleanLabel = cleanLabel,
                    currentDateTime = currentDateTime,
                    zone = zone,
                )

                for ((scheduledAt, repeat, title) in alarmsToCreate) {
                    reminderRepo.create(
                        title = title,
                        note = "[ALARM]",
                        scheduledAt = scheduledAt,
                        enabled = true,
                        repeat = repeat,
                        highPriority = true
                    )
                }

                onAlarmSaved(alarmsToCreate.size)
                onDismiss()
            } catch (e: Exception) {
                isSaving = false
                errorMessage = "Couldn't save alarm: ${e.message}"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = RecallSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column {
                    Text(
                        "Set Alarm",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = RecallTextPrimary,
                    )
                    Text(
                        "Wakes you up with a high-priority ringing alert",
                        style = MaterialTheme.typography.bodySmall,
                        color = RecallTextSecondary,
                    )
                }
            }

            // Big Interactive Time Card
            Surface(
                onClick = { showTimePicker = true },
                shape = RoundedCornerShape(20.dp),
                color = RecallSurfaceHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            "Alarm Time (Tap to edit)",
                            style = MaterialTheme.typography.labelMedium,
                            color = RecallTextSecondary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            formatPickedTime(selectedTime, is24Hour),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            scheduleSummary.second,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.AccessTime,
                                contentDescription = "Edit alarm time",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Frequency Selector (Once / Daily / Day of week)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Repeat",
                    style = MaterialTheme.typography.labelMedium,
                    color = RecallTextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlarmFrequency.entries.forEach { freq ->
                        val isSelected = frequency == freq
                        Surface(
                            onClick = { frequency = freq },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else RecallSurfaceHigh,
                            border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.weight(1f).height(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    freq.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else RecallTextPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // Day of week chips (visible when DayOfWeek selected)
            AnimatedVisibility(
                visible = frequency == AlarmFrequency.DayOfWeek,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Which day in a week",
                        style = MaterialTheme.typography.labelMedium,
                        color = RecallTextSecondary,
                    )
                    val daysOfWeek = listOf(
                        DayOfWeek.MONDAY,
                        DayOfWeek.TUESDAY,
                        DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY,
                        DayOfWeek.FRIDAY,
                        DayOfWeek.SATURDAY,
                        DayOfWeek.SUNDAY,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        daysOfWeek.forEach { day ->
                            val isDaySelected = day in selectedDays
                            val shortName = day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3)
                            Surface(
                                onClick = {
                                    selectedDays = if (isDaySelected) {
                                        if (selectedDays.size > 1) selectedDays - day else selectedDays
                                    } else {
                                        selectedDays + day
                                    }
                                },
                                shape = CircleShape,
                                color = if (isDaySelected) MaterialTheme.colorScheme.primary else RecallSurfaceHigh,
                                border = if (isDaySelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        shortName,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isDaySelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 10.sp,
                                        ),
                                        color = if (isDaySelected) MaterialTheme.colorScheme.onPrimary else RecallTextPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Summary Pill
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        "${scheduleSummary.first} · High Priority Wake-Up",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Label Field (Default "Alarm", editable)
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Alarm label") },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            errorMessage?.let { err ->
                Text(
                    err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(4.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = CircleShape,
                    enabled = !isSaving,
                ) {
                    Text("Cancel")
                }
                PrimaryButton(
                    if (isSaving) "Setting…" else "Set Alarm",
                    onClick = { executeSave() },
                    modifier = Modifier.weight(1.5f),
                    leadingIcon = Icons.Outlined.Alarm,
                    enabled = !isSaving,
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    if (showTimePicker) {
        ReminderTimePickerDialog(
            initial = selectedTime,
            is24Hour = is24Hour,
            onPick = {
                selectedTime = it
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }
}

/** Computes a pair of (Readable Schedule, Ring Countdown). */
internal fun calculateScheduleSummary(
    time: LocalTime,
    frequency: AlarmFrequency,
    selectedDays: Set<DayOfWeek>,
    is24Hour: Boolean,
    now: LocalDateTime,
): Pair<String, String> {
    val formattedTime = formatPickedTime(time, is24Hour)
    return when (frequency) {
        AlarmFrequency.Once -> {
            val ringDateTime = if (time.isAfter(now.toLocalTime())) {
                now.toLocalDate().atTime(time)
            } else {
                now.toLocalDate().plusDays(1).atTime(time)
            }
            val duration = Duration.between(now, ringDateTime)
            val dayWord = if (ringDateTime.toLocalDate() == now.toLocalDate()) "today" else "tomorrow"
            val summary = "Rings once $dayWord at $formattedTime"
            val countdown = formatDurationCountdown(duration)
            summary to countdown
        }
        AlarmFrequency.Daily -> {
            val ringDateTime = if (time.isAfter(now.toLocalTime())) {
                now.toLocalDate().atTime(time)
            } else {
                now.toLocalDate().plusDays(1).atTime(time)
            }
            val duration = Duration.between(now, ringDateTime)
            val summary = "Rings every day at $formattedTime"
            val countdown = formatDurationCountdown(duration)
            summary to countdown
        }
        AlarmFrequency.DayOfWeek -> {
            val days = if (selectedDays.isEmpty()) setOf(now.dayOfWeek) else selectedDays
            val upcomingOccurrences = days.map { day ->
                var d = now.toLocalDate()
                if (d.dayOfWeek == day && time.isAfter(now.toLocalTime())) {
                    d.atTime(time)
                } else {
                    d = d.plusDays(1)
                    while (d.dayOfWeek != day) {
                        d = d.plusDays(1)
                    }
                    d.atTime(time)
                }
            }.sorted()
            val earliest = upcomingOccurrences.firstOrNull() ?: now.toLocalDate().plusDays(1).atTime(time)
            val duration = Duration.between(now, earliest)
            val dayNames = days.sortedBy { it.value }.joinToString(", ") {
                it.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            }
            val summary = "Rings every $dayNames at $formattedTime"
            val countdown = formatDurationCountdown(duration)
            summary to countdown
        }
    }
}

private fun formatDurationCountdown(duration: Duration): String {
    val totalMinutes = duration.toMinutes().coerceAtLeast(0)
    val days = duration.toDays()
    val hours = (totalMinutes / 60) % 24
    val minutes = totalMinutes % 60
    return when {
        days > 0 && hours > 0 -> "Rings in ${days}d ${hours}h"
        days > 0 -> "Rings in ${days}d"
        hours > 0 && minutes > 0 -> "Rings in ${hours}h ${minutes}m"
        hours > 0 -> "Rings in ${hours}h"
        minutes > 0 -> "Rings in ${minutes}m"
        else -> "Rings in less than a minute"
    }
}

internal fun calculateAlarmTargets(
    selectedTime: LocalTime,
    frequency: AlarmFrequency,
    selectedDays: Set<DayOfWeek>,
    cleanLabel: String,
    currentDateTime: LocalDateTime,
    zone: ZoneId = ZoneId.systemDefault(),
): List<Triple<Long, ReminderRepeat?, String>> {
    return when (frequency) {
        AlarmFrequency.Once -> {
            val targetDate = if (selectedTime.isAfter(currentDateTime.toLocalTime())) {
                currentDateTime.toLocalDate()
            } else {
                currentDateTime.toLocalDate().plusDays(1)
            }
            val epoch = targetDate.atTime(selectedTime).atZone(zone).toInstant().toEpochMilli()
            listOf(Triple(epoch, null, cleanLabel))
        }
        AlarmFrequency.Daily -> {
            val targetDate = if (selectedTime.isAfter(currentDateTime.toLocalTime())) {
                currentDateTime.toLocalDate()
            } else {
                currentDateTime.toLocalDate().plusDays(1)
            }
            val epoch = targetDate.atTime(selectedTime).atZone(zone).toInstant().toEpochMilli()
            listOf(Triple(epoch, ReminderRepeat.Daily, cleanLabel))
        }
        AlarmFrequency.DayOfWeek -> {
            val days = if (selectedDays.isEmpty()) setOf(currentDateTime.dayOfWeek) else selectedDays
            days.map { day ->
                var d = currentDateTime.toLocalDate()
                if (d.dayOfWeek == day && selectedTime.isAfter(currentDateTime.toLocalTime())) {
                    // Rings today
                } else {
                    d = d.plusDays(1)
                    while (d.dayOfWeek != day) {
                        d = d.plusDays(1)
                    }
                }
                val epoch = d.atTime(selectedTime).atZone(zone).toInstant().toEpochMilli()
                val title = if (days.size > 1) {
                    val shortDay = day.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    "$cleanLabel ($shortDay)"
                } else {
                    cleanLabel
                }
                Triple(epoch, ReminderRepeat.Weekly, title)
            }
        }
    }
}
