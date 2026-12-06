package com.recall.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.recall.app.ui.components.*
import java.io.File

/** The existing form ViewModel owns parsing, validation, dates, optional reminder and saving. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddLocationComposer(onDismiss:()->Unit,onSaved:(Boolean)->Unit,startWithCamera:Boolean=false) {
    val vm:ThingFormViewModel=quickComposerViewModel()
    val focus=remember { FocusRequester() }
    val keyboard=LocalSoftwareKeyboardController.current
    var reviewing by remember { mutableStateOf(false) }
    LaunchedEffect(vm) { vm.load(null) }

    // Photo picker for quick add
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onPhotoPicked(uri)
    }
    var showSource by remember { mutableStateOf(false) }
    var pendingCapture by remember { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = pendingCapture
        pendingCapture = null
        if (path != null) vm.onPhotoCaptured(File(path), success)
    }
    fun launchCamera() {
        val target = vm.beginCapture() ?: return
        pendingCapture = target.file.path
        try {
            camera.launch(target.uri)
        } catch (e: Exception) {
            pendingCapture = null
            vm.onPhotoCaptured(target.file, false)
            vm.reportError("No camera app available on this device.")
        }
    }

    // "Snap Placement" opens straight into the same camera flow the Add Image button used.
    LaunchedEffect(startWithCamera) { if(startWithCamera) launchCamera() }

    ModalBottomSheet(onDismissRequest={if(!vm.isBusy)onDismiss()},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(if(reviewing) "Review location" else "Add Location",style=MaterialTheme.typography.titleLarge)
            if(!reviewing) {
                fun review() {
                    reviewing=true
                    if(vm.parsed?.problem!=null) { vm.location="";vm.storedOnText="" }
                    vm.editDetails();keyboard?.hide()
                }
                val photoAttached = vm.displayedPhoto != null
                val canCommit = !vm.isBusy && !vm.isImportingPhoto && (vm.input.isNotBlank() || photoAttached)
                NaturalLanguageQuickComposer(vm.input,vm::onInputChanged,
                    if(photoAttached) "Where did you put it? (optional)" else "Where did you put it?",
                    "I kept my passport in the blue suitcase",focus,vm.isBusy,vm.error ?: vm.parsed?.problem,
                    onReview=::review,onSave={
                        if(!vm.isImportingPhoto && !vm.isBusy) {
                            if(vm.input.isBlank()) {
                                if(photoAttached && vm.canSave && vm.validate()) vm.save(onSaved)
                            } else {
                                vm.onInputChanged(vm.input)
                                if (vm.name.isBlank() || vm.location.isBlank()) {
                                    vm.fallbackRawInput(vm.input)
                                }
                                if(vm.parsed?.problem==null && vm.canSave && vm.validate()) vm.save(onSaved) else review()
                            }
                        }
                    },saveEnabled=canCommit,
                    onVoiceInput={ spoken ->
                        if(!vm.isImportingPhoto && !vm.isBusy && spoken.isNotBlank()) {
                            vm.onInputChanged(spoken)
                            vm.fallbackRawInput(spoken)
                            if(vm.canSave && vm.validate()) vm.save(onSaved)
                        }
                    })
                val photoPath = vm.displayedPhoto
                val photoFile = remember(photoPath) { photoPath?.let(vm::photoFile) }
                if(photoFile != null) {
                    PhotoPlaceholder(photo=photoFile,onAdd={ launchCamera() },onRemove=vm::removePhoto)
                }
            } else {
                vm.parsed?.problem?.let { Text("$it Review and correct the details before saving.",color=MaterialTheme.colorScheme.error) }
                if(vm.displayedPhoto == null && (vm.name.isBlank() || vm.location.isBlank() || vm.storedOnText.isBlank()))Text("Complete the item, location and stored date before saving, or add a photo.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                RecallTextField(vm.name,{vm.name=it},if(vm.displayedPhoto!=null) "Item (optional)" else "Item","Passport")
                RecallTextField(vm.location,{vm.location=it},if(vm.displayedPhoto!=null) "Location (optional)" else "Location","Blue suitcase")
                RecallTextField(vm.storedOnText,{vm.storedOnText=it},"Stored date (YYYY-MM-DD)","2026-10-04")
                RecallTextField(vm.note,{vm.note=it},"Note (optional)","Additional details")
                if(vm.reminderInput.isNotBlank()) {
                    Text("Reminder: ${vm.reminderInput}",style=MaterialTheme.typography.bodyMedium)
                    RecallTextField(vm.reminderInput,vm::onReminderInputChanged,"Reminder","Remind me tomorrow at 9 am")
                }
                val photoPath = vm.displayedPhoto
                val photoFile = remember(photoPath) { photoPath?.let(vm::photoFile) }
                PhotoPlaceholder(photo=photoFile,onAdd={showSource=true},onRemove=vm::removePhoto)
                vm.error?.let { Text(it,color=MaterialTheme.colorScheme.error) }
                PrimaryButton(if(vm.isBusy) "Saving…" else "Confirm & Save",{vm.save(onSaved)},enabled=vm.canSave)
                TextButton(onClick={reviewing=false},enabled=!vm.isBusy) { Text("Change input") }
            }
            TextButton(onClick=onDismiss,enabled=!vm.isBusy) { Text("Cancel") }
        }
    }
    if(showSource) {
        PhotoSourceSheet(
            onDismiss = { showSource = false },
            onTakePhoto = ::launchCamera,
            onChooseGallery = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
    }
}
