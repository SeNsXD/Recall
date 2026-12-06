package com.recall.app.ui.components

import android.content.Context
import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.recall.app.data.OcrEngine
import com.recall.app.reminders.ExtractedTimeCandidate
import com.recall.app.reminders.ImageTimeExtractor
import com.recall.app.ui.screens.ReminderDatePickerDialog
import com.recall.app.ui.screens.ReminderTimePickerDialog
import com.recall.app.ui.theme.*
import com.recall.app.ui.util.formatPickedDate
import com.recall.app.ui.util.formatPickedTime
import com.recall.app.ui.util.rememberClipboardImagePaster
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun AddFromImageButton(
    onCandidatesExtracted: (List<ExtractedTimeCandidate>, String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ocrEngine = remember { OcrEngine(context) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var pendingCapturePath by rememberSaveable { mutableStateOf<String?>(null) }

    fun processImageUri(uri: Uri) {
        scope.launch {
            try {
                val fullText = ocrEngine.readStrict(uri)
                if (fullText.isBlank()) {
                    onMessage("Couldn't read text from this image.")
                    return@launch
                }
                val candidates = ImageTimeExtractor.extractCandidates(fullText)
                if (candidates.isEmpty()) {
                    onMessage("No time found in image. You can enter the time manually.")
                    return@launch
                }
                onCandidatesExtracted(candidates, fullText)
            } catch (_: Exception) {
                onMessage("Couldn't read this image. Try a clearer image.")
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) processImageUri(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val path = pendingCapturePath
        pendingCapturePath = null
        if (success && path != null) {
            val file = File(path)
            if (file.isFile) {
                try {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    processImageUri(uri)
                } catch (_: Exception) {
                    onMessage("Couldn't read captured photo.")
                }
            }
        }
    }

    val clipboardPaster = rememberClipboardImagePaster(onMessage) { uri ->
        processImageUri(uri)
    }

    fun launchCamera() {
        try {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "reminder_scan_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCapturePath = file.absolutePath
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            pendingCapturePath = null
            onMessage("Couldn't open camera. Please try again.")
        }
    }

    OutlinedButton(
        onClick = { showSourceSheet = true },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RecallAccent)
    ) {
        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = RecallAccent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Add from image", color = RecallAccent)
    }

    if (showSourceSheet) {
        ImageReminderSourceSheet(
            onDismiss = { showSourceSheet = false },
            onTakePhoto = { launchCamera() },
            onPasteClipboard = { clipboardPaster() },
            onChooseGallery = { galleryLauncher.launch("image/*") }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageReminderSourceSheet(
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit,
    onPasteClipboard: () -> Unit,
    onChooseGallery: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = RecallSurface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Create Reminder from Image", style = MaterialTheme.typography.titleLarge, color = RecallTextPrimary)
            Text("Extract time and details directly from an image:", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ImageSourceOptionRow(Icons.Outlined.ContentPaste, "Paste from Clipboard") { onDismiss(); onPasteClipboard() }
                ImageSourceOptionRow(Icons.Outlined.PhotoCamera, "Take Photo with Camera") { onDismiss(); onTakePhoto() }
                ImageSourceOptionRow(Icons.Outlined.PhotoLibrary, "Choose from Gallery") { onDismiss(); onChooseGallery() }
            }
        }
    }
}

@Composable
private fun ImageSourceOptionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = RecallAccent, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = RecallTextPrimary)
    }
}

@Composable
fun MultipleTimesSelectionDialog(
    candidates: List<ExtractedTimeCandidate>,
    onSelect: (ExtractedTimeCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RecallSurface,
        title = { Text("Multiple times found", color = RecallTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select the correct time for your reminder:", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
                candidates.forEach { candidate ->
                    val timeStr = formatPickedTime(candidate.time, is24Hour)
                    val dateStr = formatPickedDate(candidate.date)
                    Surface(
                        onClick = { onSelect(candidate) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = RecallSurfaceHigh,
                        border = BorderStroke(1.dp, RecallOutline)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("$timeStr — $dateStr", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = RecallAccent)
                            Text(candidate.textSnippet, style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary, maxLines = 2)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = RecallTextSecondary) }
        }
    )
}

@Composable
fun ImageReminderConfirmationDialog(
    candidate: ExtractedTimeCandidate,
    fullText: String,
    onConfirm: (title: String, note: String, date: LocalDate, time: LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    var date by remember { mutableStateOf(candidate.date) }
    var time by remember { mutableStateOf(candidate.time) }
    var title by remember { mutableStateOf(candidate.originalMatch.ifBlank { candidate.textSnippet.take(40) }) }
    var note by remember { mutableStateOf(candidate.textSnippet) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RecallSurface,
        title = { Text("Create reminder from image", color = RecallTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Detected Time Header
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = RecallAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.3f))
                ) {
                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Detected Time", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary)
                        Text(
                            "${formatPickedTime(time, is24Hour)} — ${formatPickedDate(date)}",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = RecallAccent
                        )
                    }
                }

                // Source text
                if (candidate.textSnippet.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Source text", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary)
                        Text("\"${candidate.textSnippet}\"", style = MaterialTheme.typography.bodySmall, color = RecallTextPrimary)
                    }
                }

                RecallTextField(title, { title = it }, "Reminder Title", "What to remember")

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickerField("Date", formatPickedDate(date), "Date", Icons.Outlined.CalendarToday, { showDatePicker = true }, Modifier.weight(1f))
                    PickerField("Time", formatPickedTime(time, is24Hour), "Time", Icons.Outlined.AccessTime, { showTimePicker = true }, Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                "Create reminder",
                onClick = { onConfirm(title.ifBlank { "Reminder" }, note, date, time) },
                enabled = title.isNotBlank()
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = RecallTextSecondary) }
        }
    )

    if (showDatePicker) {
        ReminderDatePickerDialog(date, { date = it; showDatePicker = false }, { showDatePicker = false })
    }
    if (showTimePicker) {
        ReminderTimePickerDialog(time, is24Hour, { time = it; showTimePicker = false }, { showTimePicker = false })
    }
}
