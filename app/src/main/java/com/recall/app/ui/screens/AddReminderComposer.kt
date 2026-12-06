package com.recall.app.ui.screens

import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.recall.app.reminders.ExtractedTimeCandidate
import com.recall.app.ui.components.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddReminderComposer(manual:Boolean=false,onDismiss:()->Unit,onSaved:(Boolean)->Unit) {
    val vm:ReminderFormViewModel=quickComposerViewModel()
    val context=LocalContext.current
    val focus=remember { FocusRequester() }
    val keyboard=LocalSoftwareKeyboardController.current
    // Write Yourself opens straight on the details form; Smart Add starts with the type-or-speak box.
    var reviewing by remember { mutableStateOf(manual) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var extractedCandidates by remember { mutableStateOf<List<ExtractedTimeCandidate>?>(null) }
    var fullText by remember { mutableStateOf("") }
    var selectedCandidate by remember { mutableStateOf<ExtractedTimeCandidate?>(null) }
    var userMessage by remember { mutableStateOf<String?>(null) }
    val is24Hour=android.text.format.DateFormat.is24HourFormat(context)
    LaunchedEffect(vm) { vm.load(null); if(manual) vm.editDetails() }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.save(onSaved) }
    fun save() {
        if(!vm.validate())return
        if(vm.enabled && Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else vm.save(onSaved)
    }
    fun review() {
        reviewing=true
        // Conflicting or ambiguous schedules must be chosen explicitly in review.
        if(vm.parsed?.problem!=null) { vm.date=null;vm.time=null }
        vm.editDetails();keyboard?.hide()
    }
    fun openHoursLater() {
        reviewing = true
        vm.setScheduleMode(true)
        keyboard?.hide()
    }
    ModalBottomSheet(onDismissRequest={if(!vm.isBusy)onDismiss()},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(
                when {
                    manual -> "Write reminder"
                    reviewing && vm.useHoursLater -> "Remind in hours"
                    reviewing -> "Review reminder"
                    else -> "Smart Add"
                },
                style=MaterialTheme.typography.titleLarge,
            )
            if(!reviewing) {
                NaturalLanguageQuickComposer(vm.input,vm::onInputChanged,"What should I remember?",
                    "Remind me tomorrow at 8 PM to call Rahul",focus,vm.isBusy,vm.error ?: vm.parsed?.problem ?: userMessage,
                    onReview=::review,onSave={
                        vm.onInputChanged(vm.input)
                        val parsed=vm.parsed
                        if(parsed!=null && parsed.problem==null && parsed.explanation==null && parsed.title.isNotBlank() && parsed.scheduledAt!=null && parsed.scheduledAt!!>System.currentTimeMillis() && vm.validate())save()
                        else review()
                    })
                HoursLaterQuickJumpButton(onClick = ::openHoursLater, enabled = !vm.isBusy)
                HighPriorityRow(vm.highPriority) { vm.highPriority = it }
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
            }
            else {
                if (!vm.useHoursLater) {
                    vm.parsed?.problem?.let { Text(it,color=MaterialTheme.colorScheme.error) }
                    vm.parsed?.explanation?.let { Text(it,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall) }
                }
                val needsScheduleHint = if (vm.useHoursLater) {
                    vm.title.isBlank() || parseHoursLaterInput(vm.hoursLaterInput) == null
                } else {
                    vm.title.isBlank() || vm.date == null || vm.time == null
                }
                if (needsScheduleHint) {
                    Text(
                        if (vm.useHoursLater) "Enter a reminder title and how many hours from now."
                        else "Complete the reminder title, date and time before saving.",
                        color = if (vm.useHoursLater) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                RecallTextField(vm.title,{vm.title=it},"Reminder","Call Rahul")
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
                RecallTextField(vm.note,{vm.note=it},"Note (optional)","Additional details")
                Text("Repeat",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                ReminderRepeatChips(vm.repeat,vm::onRepeatPicked,enabled=!vm.isBusy)
                HighPriorityRow(vm.highPriority) { vm.highPriority = it }
                vm.error?.let { Text(it,color=MaterialTheme.colorScheme.error) }
                PrimaryButton(if(vm.isBusy) "Saving…" else "Save reminder",::save,enabled=vm.canConfirm&&!vm.isBusy)
                if(!manual)TextButton(onClick={reviewing=false},enabled=!vm.isBusy) { Text("Change input") }
            }
            TextButton(onClick=onDismiss,enabled=!vm.isBusy) { Text("Cancel") }
        }
    }
    if(showDate)ReminderDatePickerDialog(vm.date,vm::onDatePicked,{showDate=false})
    if(showTime)ReminderTimePickerDialog(vm.time,is24Hour,vm::onTimePicked,{showTime=false})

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
                reviewing = true
                vm.editDetails()
                selectedCandidate = null
            },
            onDismiss = { selectedCandidate = null }
        )
    }
}
