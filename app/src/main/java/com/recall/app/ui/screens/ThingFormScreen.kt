package com.recall.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.time.LocalDate
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.theme.cardTitle
import com.recall.app.ui.components.VoiceInputButton
import com.recall.app.ui.util.formatReminderWhen
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import com.recall.app.ui.components.EmptyState
import com.recall.app.ui.components.PhotoPlaceholder
import com.recall.app.ui.components.PhotoSourceSheet
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.RecallTextField
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.components.SecondaryButton

/** Add a Thing, or edit one when [thingId] is set. */
@Composable
fun ThingFormScreen(
    thingId: Long?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    vm: ThingFormViewModel = viewModel(),
    initialInput: String = "",
    onSaved: (Boolean) -> Unit = { onBack() },
) {
    LaunchedEffect(thingId) { vm.load(thingId, initialInput) }
    val isEdit = thingId != null
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.save(onSaved) }
    fun save() {
        if (!vm.editingDetails && vm.input.isNotBlank() && (vm.name.isBlank() || vm.location.isBlank())) {
            vm.fallbackRawInput(vm.input)
        }
        if (!vm.validate()) return
        if (vm.reminderInput.isNotBlank() && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else vm.save(onSaved)
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // System Photo Picker: no storage permission needed. Recall copies the image privately.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onPhotoPicked(uri)
    }
    // External camera app writes into a temp file in Recall's private cache; no CAMERA permission is
    // needed because Recall never touches the camera itself. The path survives process death.
    var showSource by rememberSaveable { mutableStateOf(false) }
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
    ) {
        ScreenHeader(
            title = "Where I Put It",
            subtitle = "Remember where you kept your things.",
            onBack = onBack,
        )
        Spacer(Modifier.height(20.dp))

        if (vm.notFound) {
            EmptyState(
                icon = Icons.Outlined.Inventory2,
                title = "This saved item is gone.",
                message = "It may have been deleted.",
            )
            return@Column
        }

        if (vm.itemSaved) {
            Text("Your item is saved.", style = MaterialTheme.typography.titleMedium)
            RecallTextField(vm.reminderInput, vm::onReminderInputChanged, "Reminder", "Remind me tomorrow at 8pm", minLines = 2)
            vm.error?.let { Text(it, color = colors.error) }
            PrimaryButton("Retry reminder", { save() }, enabled = vm.canSave)
            TextButton(onClick = { vm.onReminderInputChanged(""); vm.save(onSaved) }, enabled = !vm.isBusy) {
                Text("Keep item without reminder")
            }
            return@Column
        }

        if (!isEdit && !vm.editingDetails) {
            RecallTextField(vm.input, vm::onInputChanged, "Where did you put it?",
                "I kept my passport in the blue suitcase today", minLines = 3)
            if (!vm.isBusy) VoiceInputButton({ spoken ->
                vm.onInputChanged(spoken)
                vm.fallbackRawInput(spoken)
                save()
            }, animated = true)
            vm.parsed?.takeIf { vm.input.isNotBlank() }?.let { parsed ->
                RecallCard {
                    Text("UNDERSTOOD", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                    Text(parsed.item ?: "Item needed", style = MaterialTheme.typography.cardTitle)
                    Text(parsed.location ?: "Location needed", color = colors.onSurfaceVariant)
                    val storedLabel = when (parsed.storedOn) {
                        LocalDate.now() -> "Stored today"
                        LocalDate.now().minusDays(1) -> "Stored yesterday"
                        else -> "Stored ${parsed.storedOn}"
                    }
                    Text(storedLabel + (parsed.storedTimeText?.let { " at $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                    parsed.problem?.let { Text(it, color = colors.error) }
                    parsed.reminder?.let { reminder ->
                        Text("Reminder · " + (reminder.scheduledAt?.let { formatReminderWhen(it, context) }
                            ?: listOf(if (reminder.missingDate) "Date needed" else reminder.date.toString(),
                                if (reminder.missingTime) "Time needed" else reminder.time.toString()).joinToString(" · ")))
                        reminder.problem?.let { Text(it, color = colors.error) }
                        reminder.explanation?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            vm.error?.let { Text(it, color = colors.error) }
            TextButton(onClick = vm::editDetails, enabled = !vm.isBusy) { Text("Edit details") }
            PrimaryButton("Save", { save() }, enabled = !vm.isBusy && (vm.canSave || vm.input.isNotBlank()))
            Spacer(Modifier.height(8.dp))
            Text("Nothing is saved until you confirm.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            return@Column
        }

        // The mic lives inside the Item name box instead of on its own row below it.
        RecallTextField(vm.name, { vm.name = it }, label = "Item name", placeholder = "e.g. Passport",
            inlineTrailing = if (isEdit) null else ({
                VoiceInputButton({ spoken ->
                    vm.onInputChanged(spoken)
                    vm.fallbackRawInput(spoken)
                    save()
                }, animated = true)
            }))
        Spacer(Modifier.height(14.dp))
        RecallTextField(vm.location, { vm.location = it }, label = "Where did you put it?", placeholder = "e.g. Bedroom · Second drawer")
        Spacer(Modifier.height(14.dp))
        RecallTextField(vm.note, { vm.note = it }, label = "Note (optional)", placeholder = "Anything that will help you find it", minLines = 3)
        if (!isEdit) {
            Spacer(Modifier.height(14.dp))
            RecallTextField(vm.storedOnText, { vm.storedOnText = it }, "Stored date", "YYYY-MM-DD")
            Spacer(Modifier.height(14.dp))
            RecallTextField(vm.reminderInput, vm::onReminderInputChanged, "Reminder (optional)", "Remind me tomorrow at 8pm", minLines = 2)
            vm.reminder?.let { reminder ->
                Text(reminder.scheduledAt?.let { "Reminder · ${formatReminderWhen(it, context)}" }
                    ?: reminder.problem ?: "Add a clear reminder date and time.", color = colors.onSurfaceVariant)
                TextButton(onClick = { vm.onReminderInputChanged("") }) { Text("Remove reminder") }
            }
        }
        Spacer(Modifier.height(14.dp))
        val photoPath = vm.displayedPhoto
        val photoFile = remember(photoPath) { photoPath?.let(vm::photoFile) }
        PhotoPlaceholder(
            photo = photoFile,
            onAdd = { if (!vm.isBusy) showSource = true },
            onRemove = vm::removePhoto,
        )
        vm.error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error)
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Save", onClick = { save() }, enabled = vm.canSave)
        if (isEdit) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Delete saved item", onClick = { if (!vm.isBusy) confirmDelete = true }, destructive = true)
        }
    }

    if (showSource) {
        PhotoSourceSheet(
            onDismiss = { showSource = false },
            onTakePhoto = ::launchCamera,
            onChooseGallery = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Move this item to Bin?") },
            text = { Text("This item and its photo will be kept in the Bin for 30 days.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(onBack)
                }) { Text("Move to Bin", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = colors.onSurface) }
            },
        )
    }
}
