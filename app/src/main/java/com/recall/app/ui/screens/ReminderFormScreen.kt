package com.recall.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.model.ReminderTrigger
import com.recall.app.reminders.ExtractedTimeCandidate
import com.recall.app.ui.components.AddFromImageButton
import com.recall.app.ui.components.EmptyState
import com.recall.app.ui.components.ImageReminderConfirmationDialog
import com.recall.app.ui.components.MultipleTimesSelectionDialog
import com.recall.app.ui.components.PickerField
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.components.RecallFilterChip
import com.recall.app.ui.components.RecallSwitch
import com.recall.app.ui.components.RecallTextField
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.components.SecondaryButton
import com.recall.app.ui.util.formatPickedDate
import com.recall.app.ui.util.formatPickedTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * New reminder, or edit one when [reminderId] is set. [onSaved] receives whether the saved
 * reminder is armed (enabled) so the caller can warn if notifications are currently blocked.
 */
@Composable
fun ReminderFormScreen(
    reminderId: Long?,
    onBack: () -> Unit,
    onSaved: (armed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    vm: ReminderFormViewModel = viewModel(),
    initialInput: String = "",
    /** The Trigger chips (Time / Location / App). The in-chat popup hides them. */
    showTriggers: Boolean = true,
) {
    LaunchedEffect(reminderId) { vm.load(reminderId, initialInput) }
    val isEdit = reminderId != null
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val is24Hour = remember { android.text.format.DateFormat.is24HourFormat(context) }
    var trigger by remember { mutableStateOf(ReminderTrigger.Time) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var extractedCandidates by remember { mutableStateOf<List<ExtractedTimeCandidate>?>(null) }
    var fullText by remember { mutableStateOf("") }
    var selectedCandidate by remember { mutableStateOf<ExtractedTimeCandidate?>(null) }
    var userMessage by remember { mutableStateOf<String?>(null) }

    // Android 13+ asks for notification permission here, in context, the first time an armed
    // reminder is saved. Denial never blocks saving; the caller warns afterwards.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.save(onSaved)
    }
    fun onSaveTapped() {
        if (!vm.validate()) return
        val needsPermission = vm.enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.save(onSaved)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
    ) {
        ScreenHeader(
            title = if (isEdit) "Edit reminder" else "New reminder",
            subtitle = "Not just when. When it matters.",
            onBack = onBack,
            // Delete lives in the top-right corner, opposite the back button.
            trailing = if (isEdit && !vm.notFound) ({
                androidx.compose.foundation.layout.Box(Modifier.offset(x = 12.dp)) {
                    com.recall.app.ui.components.DeleteAction({ if (!vm.isBusy) confirmDelete = true }, "Delete reminder", !vm.isBusy)
                }
            }) else null,
        )
        Spacer(Modifier.height(20.dp))

        if (vm.notFound) {
            EmptyState(
                icon = Icons.Outlined.Alarm,
                title = "This reminder is gone.",
                message = "It may have been deleted.",
            )
            return@Column
        }

        if (!isEdit && !vm.editingDetails) {
            NaturalReminderInput(
                input = vm.input,
                onInput = vm::onInputChanged,
                parsed = vm.parsed,
                is24Hour = is24Hour,
                busy = vm.isBusy,
                canSave = vm.canConfirm,
                error = vm.error ?: userMessage,
                onEdit = vm::editDetails,
                onChooseDate = { vm.editDetails(); showDate = true },
                onChooseTime = { vm.editDetails(); showTime = true },
                onSave = ::onSaveTapped,
                highPriority = vm.highPriority,
                onHighPriority = { vm.highPriority = it },
            )
            Spacer(Modifier.height(10.dp))
            HoursLaterQuickJumpButton(
                onClick = { vm.setScheduleMode(true) },
                enabled = !vm.isBusy,
            )
            Spacer(Modifier.height(10.dp))
            AddFromImageButton(
                onCandidatesExtracted = { candidates, text ->
                    fullText = text
                    if (candidates.size > 1) {
                        extractedCandidates = candidates
                    } else if (candidates.isNotEmpty()) {
                        selectedCandidate = candidates.first()
                    }
                },
                onMessage = { userMessage = it }
            )
            return@Column
        }

        // The mic sits inside the title box instead of on its own row below it.
        RecallTextField(vm.title, { vm.title = it }, label = "What should I remind you about?", placeholder = "e.g. Buy protein",
            inlineTrailing = if (isEdit) null else ({ com.recall.app.ui.components.RecordVoiceNoteButton() }))
        Spacer(Modifier.height(14.dp))
        RecallTextField(vm.note, { vm.note = it }, label = "Note (optional)", placeholder = "Add some detail", minLines = 3)
        Spacer(Modifier.height(18.dp))

        if (trigger == ReminderTrigger.Time) {
            ReminderScheduleSection(
                useHoursLater = vm.useHoursLater,
                onModeChange = vm::setScheduleMode,
                date = vm.date,
                time = vm.time,
                is24Hour = is24Hour,
                onPickDate = { if (!vm.isBusy) showDate = true },
                onPickTime = { if (!vm.isBusy) showTime = true },
                hoursLaterInput = vm.hoursLaterInput,
                onHoursLaterInputChange = vm::onHoursLaterInputChanged,
                enabled = !vm.isBusy,
            )
        } else {
            RecallCard(modifier = Modifier.fillMaxWidth()) {
                Text("Coming later", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(
                    "${trigger.label} triggers aren't available yet. For now, reminders use a date and time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        if (trigger == ReminderTrigger.Time) {
            Spacer(Modifier.height(14.dp))
            Text("Repeat", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            ReminderRepeatChips(vm.repeat, vm::onRepeatPicked, enabled = !vm.isBusy)
        }

        Spacer(Modifier.height(18.dp))
        HighPriorityRow(vm.highPriority) { vm.highPriority = it }

        Spacer(Modifier.height(10.dp))
        RecallCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reminder on", style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                    Text("Turn off to keep it without being notified.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                RecallSwitch(checked = vm.enabled, onCheckedChange = { vm.enabled = it })
            }
        }

        vm.error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error)
        }

        Spacer(Modifier.height(24.dp))
        PrimaryButton("Save reminder", onClick = ::onSaveTapped, enabled = vm.canSave && trigger == ReminderTrigger.Time)
    }

    if (showDate) {
        ReminderDatePickerDialog(
            initial = vm.date,
            onPick = vm::onDatePicked,
            onDismiss = { showDate = false },
        )
    }
    if (showTime) {
        ReminderTimePickerDialog(
            initial = vm.time,
            is24Hour = is24Hour,
            onPick = vm::onTimePicked,
            onDismiss = { showTime = false },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Delete reminder?") },
            text = { Text("Recall will stop reminding you about this.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(onBack)
                }) { Text("Delete", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = colors.onSurface) }
            },
        )
    }

    extractedCandidates?.let { candidates ->
        MultipleTimesSelectionDialog(
            candidates = candidates,
            onSelect = { selected ->
                selectedCandidate = selected
                extractedCandidates = null
            },
            onDismiss = { extractedCandidates = null }
        )
    }

    selectedCandidate?.let { candidate ->
        ImageReminderConfirmationDialog(
            candidate = candidate,
            fullText = fullText,
            onConfirm = { title, note, date, time ->
                vm.title = title
                vm.note = note
                vm.onDatePicked(date)
                vm.onTimePicked(time)
                vm.editDetails()
                selectedCandidate = null
            },
            onDismiss = { selectedCandidate = null }
        )
    }
}

/** Material 3 calendar. Past days can't be selected. Dates come back as a plain local date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderDatePickerDialog(initial: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    // The Material date picker works in UTC midnights; these helpers convert to and from LocalDate.
    fun utcMillis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = utcMillis(initial?.takeIf { !it.isBefore(today) } ?: today),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= utcMillis(today)
            override fun isSelectableYear(year: Int) = year >= today.year
        },
    )
    val colors = DatePickerDefaults.colors(
        containerColor = c.surface,
        titleContentColor = c.onSurfaceVariant,
        headlineContentColor = c.onSurface,
        weekdayContentColor = c.onSurfaceVariant,
        subheadContentColor = c.onSurfaceVariant,
        navigationContentColor = c.onSurface,
        yearContentColor = c.onSurface,
        currentYearContentColor = c.primary,
        selectedYearContentColor = c.onPrimary,
        selectedYearContainerColor = c.primary,
        dayContentColor = c.onSurface,
        selectedDayContentColor = c.onPrimary,
        selectedDayContainerColor = c.primary,
        todayContentColor = c.primary,
        todayDateBorderColor = c.primary,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = colors,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK", color = c.primary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.onSurface) } },
    ) {
        DatePicker(state = state, colors = colors)
    }
}

/** Material 3 clock in a dialog. Follows the device's 12/24-hour setting. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderTimePickerDialog(initial: LocalTime?, is24Hour: Boolean, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val start = remember { initial ?: LocalTime.now().plusHours(1).withMinute(0) }
    val state = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute, is24Hour = is24Hour)
    val colors = TimePickerDefaults.colors(
        clockDialColor = c.surfaceVariant,
        clockDialSelectedContentColor = c.onPrimary,
        clockDialUnselectedContentColor = c.onSurface,
        selectorColor = c.primary,
        periodSelectorBorderColor = c.outline,
        periodSelectorSelectedContainerColor = c.primary,
        periodSelectorUnselectedContainerColor = c.surface,
        periodSelectorSelectedContentColor = c.onPrimary,
        periodSelectorUnselectedContentColor = c.onSurfaceVariant,
        timeSelectorSelectedContainerColor = c.primary,
        timeSelectorUnselectedContainerColor = c.surfaceVariant,
        timeSelectorSelectedContentColor = c.onPrimary,
        timeSelectorUnselectedContentColor = c.onSurface,
    )
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            modifier = Modifier.width(IntrinsicSize.Min),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    "Select time",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 20.dp),
                )
                TimePicker(state = state, colors = colors)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel", color = c.onSurface) }
                    TextButton(onClick = {
                        onPick(LocalTime.of(state.hour, state.minute))
                        onDismiss()
                    }) { Text("OK", color = c.primary) }
                }
            }
        }
    }
}

/**
 * One-line segmented control: Once · Daily · Weekly · Monthly · Yearly. Shared by the reminder form
 * and the chat preview card. The selected segment is filled; the rest stay quiet.
 */
@Composable
internal fun ReminderRepeatChips(selected: com.recall.app.reminders.ReminderRepeat?, onSelect: (com.recall.app.reminders.ReminderRepeat?) -> Unit, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val options = listOf<com.recall.app.reminders.ReminderRepeat?>(null) + com.recall.app.reminders.ReminderRepeat.values().toList()
    Surface(
        shape = androidx.compose.foundation.shape.CircleShape,
        color = colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            options.forEach { option ->
                val isSelected = if (option == null) selected == null else selected?.choiceKey() == option.choiceKey()
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (isSelected) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable(enabled = enabled) { onSelect(option) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option?.label ?: "Once",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Compact one-tap action shown on the initial Smart Add sheet so users can jump straight to
 * setting a reminder in X hours without typing Smart Add text first.
 */
@Composable
internal fun HoursLaterQuickJumpButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = androidx.compose.foundation.shape.CircleShape,
        color = colors.secondaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Timer,
                contentDescription = null,
                tint = colors.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Or set in X hours",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private val HoursLaterPresets = listOf("1", "2", "3", "6", "12")

/**
 * Shared reminder schedule selector offering both exact "Date & Time" pickers and a relative
 * "Hours Later" numeric input with quick preset chips and a live trigger timestamp preview.
 */
@Composable
internal fun ReminderScheduleSection(
    useHoursLater: Boolean,
    onModeChange: (Boolean) -> Unit,
    date: LocalDate?,
    time: LocalTime?,
    is24Hour: Boolean,
    onPickDate: () -> Unit,
    onPickTime: () -> Unit,
    hoursLaterInput: String,
    onHoursLaterInputChange: (String) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Two-option pill segmented control: Date & Time | Hours Later
        Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = colors.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val modes = listOf(false to "Date & Time", true to "Hours Later")
                modes.forEach { (isHoursMode, label) ->
                    val selected = useHoursLater == isHoursMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (selected) colors.primaryContainer else Color.Transparent)
                            .clickable(enabled = enabled) { onModeChange(isHoursMode) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (isHoursMode) Icons.Outlined.Timer else Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        if (!useHoursLater) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PickerField(
                    label = "Date",
                    value = date?.let(::formatPickedDate),
                    placeholder = "Select date",
                    icon = Icons.Outlined.CalendarToday,
                    onClick = onPickDate,
                    modifier = Modifier.weight(1f),
                )
                PickerField(
                    label = "Time",
                    value = time?.let { formatPickedTime(it, is24Hour) },
                    placeholder = "Select time",
                    icon = Icons.Outlined.AccessTime,
                    onClick = onPickTime,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            val parsedHours = parseHoursLaterInput(hoursLaterInput)
            val previewTarget = remember(parsedHours, date, time) {
                parsedHours?.let { computeHoursLaterTarget(it) }
            }
            val showInvalidHint = hoursLaterInput.isNotBlank() && parsedHours == null

            OutlinedTextField(
                value = hoursLaterInput,
                onValueChange = onHoursLaterInputChange,
                enabled = enabled,
                singleLine = true,
                isError = showInvalidHint,
                label = { Text("Hours from now") },
                placeholder = { Text("e.g. 2 or 1.5") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = null,
                        tint = if (showInvalidHint) colors.error else colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                suffix = {
                    Text(
                        text = "hrs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.outline,
                    errorBorderColor = colors.error,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedTextColor = colors.onSurface,
                    unfocusedTextColor = colors.onSurface,
                    focusedLabelColor = colors.primary,
                    unfocusedLabelColor = colors.onSurfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HoursLaterPresets) { preset ->
                    val isSelected = hoursLaterInput.trim().replace(',', '.') == preset
                    Surface(
                        onClick = { if (enabled) onHoursLaterInputChange(preset) },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "+${preset}h",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            if (previewTarget != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessTime,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = formatHoursLaterPreview(previewTarget, is24Hour),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else if (showInvalidHint) {
                Text(
                    text = "Enter a number greater than 0 (e.g. 2 or 1.5).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
    }
}

/**
 * The "High priority" switch: opens a full-screen, alarm-like alert when the reminder fires. Shared by every place a
 * reminder is created or edited. On Android 14+ it also sends the person to the full-screen alerts permission if it is off.
 */
@Composable
internal fun HighPriorityRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    RecallCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Alarm, null, tint = if (checked) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("High priority", style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                Text(
                    if (com.recall.app.data.PriorityCallPreferences.isEnabled(context)) "Rings like an incoming call, even on the lock screen. Answer it to hear your reminder read out."
                    else "Opens a full-screen alarm with sound, even on the lock screen.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            RecallSwitch(checked = checked, onCheckedChange = { on ->
                onChange(on)
                if (on) {
                    if (com.recall.app.data.PriorityCallPreferences.isEnabled(context)) ensureCallScreenAccess(context)
                    else ensureFullScreenAlarmAccess(context)
                }
            })
        }
    }
}

/**
 * A call-style reminder opens by itself on an unlocked phone only with "Display over other apps". Opens that page when it is
 * missing; otherwise checks the full-screen permission. Without either, the reminder still rings and a tap opens it.
 */
internal fun ensureCallScreenAccess(context: android.content.Context) {
    if (Build.VERSION.SDK_INT >= 34) {
        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        if (nm != null && !nm.canUseFullScreenIntent()) {
            ensureFullScreenAlarmAccess(context)
            return
        }
    }
    if (!com.recall.app.reminders.CallScreenLauncher.canDrawOverlays(context)) {
        if (com.recall.app.reminders.CallScreenLauncher.openOverlaySettings(context)) return
    }
    ensureFullScreenAlarmAccess(context)
}

/** On Android 14+ a full-screen alarm needs the person's permission; open that settings page when it is missing. */
internal fun ensureFullScreenAlarmAccess(context: android.content.Context) {
    if (Build.VERSION.SDK_INT < 34) return
    val nm = context.getSystemService(android.app.NotificationManager::class.java) ?: return
    if (nm.canUseFullScreenIntent()) return
    runCatching {
        context.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                .setData(android.net.Uri.parse("package:" + context.packageName))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
