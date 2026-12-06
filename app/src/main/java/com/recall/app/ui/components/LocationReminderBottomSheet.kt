package com.recall.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.recall.app.RecallApplication
import com.recall.app.ui.screens.ReminderDatePickerDialog
import com.recall.app.ui.screens.ReminderTimePickerDialog
import com.recall.app.ui.screens.ensureCallScreenAccess
import com.recall.app.ui.theme.*
import com.recall.app.ui.util.formatPickedTime
import kotlinx.coroutines.launch
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class LocationPreset(val label: String, val minutes: Long?) {
    M15("15m", 15L),
    M30("30m", 30L),
    H1("1h", 60L),
    H2("2h", 120L),
    H4("4h", 240L),
    Tomorrow("Tomorrow", null),
    Custom("Custom", null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationReminderBottomSheet(
    onDismiss: () -> Unit,
    onSaved: (item: String, location: String, scheduledAt: Long) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication
    val reminderRepo = app.reminderRepository
    val thingRepo = app.thingRepository
    val is24Hour = android.text.format.DateFormat.is24HourFormat(context)
    val coroutineScope = rememberCoroutineScope()

    var itemName by remember { mutableStateOf("") }
    var locationName by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(LocationPreset.M30) }
    var customDate by remember { mutableStateOf(LocalDate.now()) }
    var customTime by remember { mutableStateOf(LocalTime.now().plusHours(1).withMinute(0)) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var tempCameraFile by remember { mutableStateOf<File?>(null) }
    var showPhotoOptions by remember { mutableStateOf(false) }

    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) photoUri = uri
        showPhotoOptions = false
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempCameraFile != null) {
            photoUri = Uri.fromFile(tempCameraFile)
        }
        showPhotoOptions = false
    }

    fun launchCamera() {
        try {
            val dir = File(context.cacheDir, "where_i_put_it").apply { mkdirs() }
            val file = File(dir, "placement_${System.currentTimeMillis()}.jpg")
            tempCameraFile = file
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            errorMessage = "Couldn't open camera"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    // Calculate target date & time
    val now = LocalDateTime.now()
    val targetDateTime = remember(selectedPreset, customDate, customTime, now) {
        when (selectedPreset) {
            LocationPreset.M15 -> now.plusMinutes(15)
            LocationPreset.M30 -> now.plusMinutes(30)
            LocationPreset.H1 -> now.plusHours(1)
            LocationPreset.H2 -> now.plusHours(2)
            LocationPreset.H4 -> now.plusHours(4)
            LocationPreset.Tomorrow -> now.toLocalDate().plusDays(1).atTime(9, 0)
            LocationPreset.Custom -> customDate.atTime(customTime)
        }
    }

    val zone = ZoneId.systemDefault()
    val targetEpochMs = remember(targetDateTime) {
        targetDateTime.atZone(zone).toInstant().toEpochMilli()
    }

    val relativeText = remember(targetDateTime, now) {
        val diffMinutes = Duration.between(now, targetDateTime).toMinutes()
        when {
            diffMinutes <= 0 -> "Immediately"
            diffMinutes < 60 -> "In $diffMinutes mins"
            diffMinutes == 60L -> "In 1 hour"
            diffMinutes < 1440 -> "In ${diffMinutes / 60}h ${diffMinutes % 60}m"
            else -> "Tomorrow at ${targetDateTime.format(DateTimeFormatter.ofPattern("h:mm a"))}"
        }
    }

    fun executeSave() {
        val cleanItem = itemName.trim()
        val cleanLocation = locationName.trim()
        if (cleanItem.isBlank()) {
            errorMessage = "Please enter what item you put away"
            return
        }
        if (cleanLocation.isBlank()) {
            errorMessage = "Please enter where you put it"
            return
        }
        if (targetEpochMs <= System.currentTimeMillis()) {
            errorMessage = "Alarm time must be in the future"
            return
        }

        if (isSaving) return
        isSaving = true
        errorMessage = null

        coroutineScope.launch {
            try {
                // Check notification permission on Android 13+
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }

                // Check full-screen wake up alarm permissions
                ensureCallScreenAccess(context)

                // 1. Save photo to Thing repository if attached
                val photoPath = photoUri?.let { uri ->
                    runCatching { thingRepo.importPhoto(uri) }.getOrNull()
                }

                // 2. Save Where I Put It record
                runCatching {
                    thingRepo.create(
                        name = cleanItem,
                        location = cleanLocation,
                        note = "Where I Put It alarm reminder set",
                        photoPath = photoPath
                    )
                }

                // 3. Create high-priority wake-up alarm reminder
                reminderRepo.create(
                    title = "Where I Put It: $cleanItem",
                    note = "[ALARM] [LOCATION] Stored at: $cleanLocation",
                    scheduledAt = targetEpochMs,
                    enabled = true,
                    highPriority = true
                )

                onSaved(cleanItem, cleanLocation, targetEpochMs)
                onDismiss()
            } catch (e: Exception) {
                isSaving = false
                errorMessage = "Couldn't save reminder: ${e.message}"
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
                            Icons.Outlined.Place,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column {
                    Text(
                        "Where I Put It",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = RecallTextPrimary,
                    )
                    Text(
                        "Save placement & get an alarm reminder after time",
                        style = MaterialTheme.typography.bodySmall,
                        color = RecallTextSecondary,
                    )
                }
            }

            // Item Name Field
            OutlinedTextField(
                value = itemName,
                onValueChange = {
                    itemName = it
                    errorMessage = null
                },
                label = { Text("What item did you put away?") },
                placeholder = { Text("e.g. Car keys, Passport, Glasses, Bag") },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Location Name Field
            OutlinedTextField(
                value = locationName,
                onValueChange = {
                    locationName = it
                    errorMessage = null
                },
                label = { Text("Where did you put it?") },
                placeholder = { Text("e.g. Kitchen counter, Top drawer, Backpack") },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Outlined.Place, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Optional Photo preview or attach button
            if (photoUri != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RecallSurfaceHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = photoUri,
                            contentDescription = "Placement photo",
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Photo attached", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            Text("Where it was placed", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
                        }
                        IconButton(onClick = { photoUri = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove photo", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            } else {
                Surface(
                    onClick = { showPhotoOptions = true },
                    shape = RoundedCornerShape(12.dp),
                    color = RecallSurfaceHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.AddAPhoto, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            "Add placement photo (optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = RecallTextPrimary
                        )
                    }
                }
            }

            // Duration Presets Section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Remind me after",
                    style = MaterialTheme.typography.labelMedium,
                    color = RecallTextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LocationPreset.entries.take(4).forEach { preset ->
                        val isSelected = selectedPreset == preset
                        Surface(
                            onClick = { selectedPreset = preset },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else RecallSurfaceHigh,
                            border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.weight(1f).height(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    preset.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else RecallTextPrimary,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LocationPreset.entries.drop(4).forEach { preset ->
                        val isSelected = selectedPreset == preset
                        Surface(
                            onClick = {
                                selectedPreset = preset
                                if (preset == LocationPreset.Custom) {
                                    showTimePicker = true
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else RecallSurfaceHigh,
                            border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.weight(1f).height(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    preset.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else RecallTextPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // Custom Date & Time Editor (When Custom is selected)
            if (selectedPreset == LocationPreset.Custom) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RecallSurfaceHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Alarm Date & Time", style = MaterialTheme.typography.labelSmall, color = RecallTextSecondary)
                            Text(
                                "${customDate.format(DateTimeFormatter.ofPattern("MMM d"))} at ${formatPickedTime(customTime, is24Hour)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(onClick = { showDatePicker = true }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.CalendarToday, contentDescription = "Pick date", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { showTimePicker = true }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.AccessTime, contentDescription = "Pick time", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Live Countdown / Alarm Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Alarm at ${formatPickedTime(targetDateTime.toLocalTime(), is24Hour)} · $relativeText",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "Full-screen wake-up alert with ringer like an alarm",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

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

                Button(
                    onClick = ::executeSave,
                    modifier = Modifier.weight(1.4f).height(48.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    enabled = !isSaving,
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Save & Set Alarm", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }

    // Pick Photo Sheet
    if (showPhotoOptions) {
        AlertDialog(
            onDismissRequest = { showPhotoOptions = false },
            title = { Text("Add Placement Photo") },
            text = { Text("Take a quick photo or choose one from your gallery to remember where it was placed.") },
            confirmButton = {
                TextButton(onClick = ::launchCamera) {
                    Text("Take Photo")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Text("Choose Gallery")
                }
            }
        )
    }

    if (showDatePicker) {
        ReminderDatePickerDialog(
            initial = customDate,
            onPick = {
                customDate = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showTimePicker) {
        ReminderTimePickerDialog(
            initial = customTime,
            is24Hour = is24Hour,
            onPick = {
                customTime = it
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false }
        )
    }
}
