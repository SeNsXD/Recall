package com.recall.app.ui.screens

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.RecallApplication
import com.recall.app.backup.NotLegacyBackupFile
import com.recall.app.backup.WrongBackupPassphrase
import com.recall.app.backup.LegacyBackupReminderStore
import com.recall.app.ui.components.BackupFlowPicture
import com.recall.app.ui.components.BackupHeroCard
import com.recall.app.ui.components.BackupInfoStrip
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallOnAccent
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.RecallWarning
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal const val MIN_PASSWORD = 8

/**
 * Drives the Legacy Backup system: export everything to one password-protected file, import it back later.
 * It only calls the shared backup coordinator, so it never runs alongside a Google Drive backup or restore.
 */
internal class LegacyBackupViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).backupRepository
    val progress = repo.maintenance
    var working by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var done by mutableStateOf<String?>(null)
    private var job: Job? = null

    private fun start(password: CharArray, block: suspend () -> Unit) {
        if (job?.isActive == true) { password.fill('\u0000'); return }
        error = null; working = true
        job = viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { android.util.Log.e("LegacyBackup", "Backup file operation failed", e); error = describe(e) }
            finally { working = false }
        }
    }

    fun exportTo(uri: Uri, password: CharArray) = start(password) {
        repo.exportLegacyFile(uri, password)
        // Starts the wait before the Home "Not backed up" warning comes back.
        com.recall.app.backup.LegacyBackupReminderStore(getApplication<Application>()).recordExport()
        done = "Legacy backup saved"
    }

    fun importFrom(uri: Uri, password: CharArray, finished: () -> Unit) = start(password) {
        repo.importLegacyFile(uri, password)
        withContext(Dispatchers.Main) { finished() }
    }

    fun cancel() { job?.cancel() }

    private fun describe(e: Exception): String = when (e) {
        is WrongBackupPassphrase -> "Wrong password. Check it and try again. Your data on this phone was not changed."
        is NotLegacyBackupFile -> "This isn't a Legacy Backup file. Google Drive backups are restored from Google Drive Backup."
        is java.io.IOException -> "Couldn't read or write the file. Check storage and try again. Your data on this phone was not changed."
        is IllegalStateException -> if (e.message?.contains("already running") == true) "Another backup is running. Try again in a moment." else GENERIC
        else -> GENERIC
    }

    private companion object {
        const val GENERIC = "Couldn't complete this. The file may be damaged or not a Recall backup. Recall data on this phone was preserved."
    }
}

/** When the user last exported a Legacy Backup file (epoch millis, 0 = never). Updates as soon as an export finishes. */
@Composable
internal fun rememberLegacyLastExportAt(): Long {
    val context = LocalContext.current
    val store = remember(context) { LegacyBackupReminderStore(context) }
    val snapshot by remember(store) { store.snapshots() }.collectAsState(initial = store.read())
    return snapshot.lastExportAt
}

/** Legacy Backup screen (opened from Settings): export all Recall data to one password-protected file and import it again later. */
@Composable
internal fun LegacyBackupScreen(onBack: () -> Unit, onMessage: (String) -> Unit, vm: LegacyBackupViewModel = viewModel()) {
    val context = LocalContext.current
    val activity = remember(context) {
        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
    }
    var current by remember { mutableStateOf(Step.None) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var pickedFile by remember { mutableStateOf<Uri?>(null) }
    var pendingPassword by remember { mutableStateOf<CharArray?>(null) }
    val message by vm.progress.collectAsState()

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val secret = pendingPassword; pendingPassword = null
        if (uri != null && secret != null) vm.exportTo(uri, secret) else secret?.fill('\u0000')
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { pickedFile = uri; password = ""; showPassword = false; current = Step.ImportPassword }
    }

    LaunchedEffect(vm.done) { vm.done?.let { onMessage(it); vm.done = null } }

    val lastExportAt = rememberLegacyLastExportAt()
    val exported = lastExportAt > 0L
    val lastRelative = if (exported) {
        android.text.format.DateUtils.getRelativeTimeSpanString(
            lastExportAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    } else "Never"
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    LazyColumn(contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            ScreenHeader(
                title = "Legacy Backup",
                subtitle = "Save everything to one password-protected file",
                onBack = onBack,
                inlineWithBackTitle = true,
            )
        }

        // 1 ── Hero: same look as the Google Drive Backup hero, with a file instead of the cloud
        item {
            BackupHeroCard(
                pillText = if (exported) "Last export · $lastRelative" else "Not exported yet",
                pillColor = if (exported) RecallSuccess else Color(0xFF9AA8D0),
                title = "Legacy\nBackup\nFile",
                picture = { BackupFlowPicture(Icons.Outlined.Description, Modifier.size(width = 132.dp, height = 118.dp)) },
            ) {
                BackupInfoStrip(Icons.Outlined.Description, "One password-protected file", trailing = "Offline")
            }
        }

        // 2 ── Details
        item {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    LegacyInfoRow(
                        Icons.Outlined.AccessTime, RecallWarning, "Last export",
                        if (exported) dateFormat.format(Date(lastExportAt)) else "You haven't saved a backup file yet",
                    ) { Text(lastRelative, style = MaterialTheme.typography.titleSmall, maxLines = 1) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
                    LegacyInfoRow(Icons.Outlined.Storage, Color(0xFFB07CFF), "Included", "Notes, receipts, files, cards, passwords, reminders and settings")
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
                    LegacyInfoRow(Icons.Outlined.RemoveCircleOutline, Color(0xFF8FA3FF), "Not included", "Echo chats and Temporary Click items")
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
                    LegacyInfoRow(Icons.Outlined.Key, RecallAccent, "Your password", "Needed to open the file. Recall can't recover a lost password.")
                }
            }
        }

        // 3 ── Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { if (!vm.working) { password = ""; confirm = ""; showPassword = false; current = Step.ExportPassword } },
                    enabled = !vm.working,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecallAccent, contentColor = RecallOnAccent,
                        disabledContainerColor = RecallAccent.copy(alpha = .35f), disabledContentColor = RecallOnAccent.copy(alpha = .5f),
                    ),
                ) {
                    Icon(Icons.Outlined.FileUpload, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Export backup file", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                }
                FilledTonalButton(
                    onClick = { if (!vm.working) openFile.launch(arrayOf("*/*")) },
                    enabled = !vm.working,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = RecallAccent,
                    ),
                ) {
                    Icon(Icons.Outlined.FileDownload, null, Modifier.size(20.dp), tint = RecallAccent)
                    Spacer(Modifier.width(10.dp))
                    Text("Import backup file", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = RecallAccent)
                }
            }
        }

        // 4 ── Note
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Lock, null, tint = RecallSuccess, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Text(
                    "Your file is locked with your password on this phone. Keep the file and the password somewhere safe: " +
                        "together they can restore all of your Recall data.",
                    style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary,
                )
            }
        }
    }

    if (current == Step.ExportPassword) {
        val valid = password.length >= MIN_PASSWORD && password == confirm
        AlertDialog(
            onDismissRequest = { current = Step.None; password = ""; confirm = "" },
            title = { Text("Protect your backup file") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Choose a password for this file. Without it the file can't be opened, and Recall can't recover a lost password. " +
                            "Includes notes, files, cards, passwords, reminders and settings. Echo chats and Temporary Click items aren't included.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LegacyPasswordField(password, { password = it }, "Password (min $MIN_PASSWORD characters)", showPassword) { showPassword = !showPassword }
                    LegacyPasswordField(confirm, { confirm = it }, "Confirm password", showPassword,
                        isError = confirm.isNotEmpty() && confirm != password) { showPassword = !showPassword }
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    pendingPassword = password.toCharArray()
                    password = ""; confirm = ""; current = Step.None
                    createFile.launch("Recall-Legacy-Backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".rcb")
                }) { Text("Choose location") }
            },
            dismissButton = { TextButton(onClick = { current = Step.None; password = ""; confirm = "" }) { Text("Cancel") } },
        )
    }

    if (current == Step.ImportPassword) {
        AlertDialog(
            onDismissRequest = { current = Step.None; password = ""; pickedFile = null },
            title = { Text("Restore from file?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Everything in Recall on this phone will be replaced with the contents of this file. Recall will reopen when it's done.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LegacyPasswordField(password, { password = it }, "File password", showPassword) { showPassword = !showPassword }
                }
            },
            confirmButton = {
                TextButton(enabled = password.isNotEmpty() && pickedFile != null, onClick = {
                    val uri = pickedFile; val secret = password.toCharArray()
                    password = ""; pickedFile = null; current = Step.None
                    if (uri != null) vm.importFrom(uri, secret) {
                        activity?.let { a -> com.recall.app.ui.util.restartRecall(a) }
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { current = Step.None; password = ""; pickedFile = null }) { Text("Cancel") } },
        )
    }

    if (vm.working) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Legacy Backup") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(message ?: "Working…")
                }
            },
            confirmButton = {
                // Once the restore itself has started it must finish; only the preparation steps can be cancelled.
                if (message != "Restoring…") TextButton(onClick = vm::cancel) { Text("Cancel") }
            },
        )
    }

    vm.error?.let { text ->
        AlertDialog(
            onDismissRequest = { vm.error = null },
            title = { Text("Legacy Backup") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { vm.error = null }) { Text("OK") } },
        )
    }
}

private enum class Step { None, ExportPassword, ImportPassword }

/** One row of the Legacy Backup details card: tinted icon tile, title, subtitle and an optional trailing value. */
@Composable
private fun LegacyInfoRow(icon: ImageVector, tint: Color, title: String, subtitle: String?, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(16.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).background(tint.copy(alpha = .14f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}
