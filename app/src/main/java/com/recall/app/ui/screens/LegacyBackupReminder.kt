package com.recall.app.ui.screens

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.RecallApplication
import com.recall.app.backup.LegacyBackupReminderPolicy
import com.recall.app.backup.LegacyBackupReminderStore
import com.recall.app.backup.RemindAfter
import com.recall.app.ui.theme.RecallBackground
import com.recall.app.ui.theme.RecallWarning
import com.recall.app.ui.theme.readableContentColor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the warning needs to say. A null state means "don't warn": Drive is connected, little data, or a reminder is snoozed. */
data class LegacyBackupWarning(
    /** Items saved only on this phone: everything if no file was ever exported, otherwise what is new since the last export. */
    val items: Int,
    val exportedBefore: Boolean,
)

/**
 * Drives the "Not backed up" warning on Home for people who don't use Google Drive backup.
 * It only reads data and the user's reminder choice; the export itself is [LegacyBackupViewModel].
 */
class LegacyBackupReminderViewModel(app: Application) : AndroidViewModel(app) {
    private val application = app as RecallApplication
    private val repo = application.backupRepository
    private val store = LegacyBackupReminderStore(app)

    @OptIn(kotlinx.coroutines.FlowPreview::class, ExperimentalCoroutinesApi::class)
    val state: StateFlow<LegacyBackupWarning?> = merge(
        repo.tracker.changes().debounce(300),
        store.snapshots().map { },
        repo.status.map { },
        // Re-checks every minute so the warning returns on its own when a snooze runs out.
        flow { while (true) { emit(Unit); delay(60_000) } },
    ).conflate().mapLatest<Unit, LegacyBackupWarning?> {
        // Google Drive connected: the sync chip owns this spot, not this warning.
        if (repo.status.value.account != null) return@mapLatest null
        val saved = store.read()
        val now = System.currentTimeMillis()
        if (now < saved.snoozeUntil) return@mapLatest null
        val pending = repo.tracker.measureItemsSince(saved.lastExportAt)
        if (LegacyBackupReminderPolicy.shouldWarn(pending, saved.lastExportAt, saved.snoozeUntil, now)) {
            LegacyBackupWarning(pending.items, exportedBefore = saved.lastExportAt > 0)
        } else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The wait the user picked last time, so the picker can show it as selected. */
    internal fun preferred(): RemindAfter? = store.read().preferred

    internal fun remind(option: RemindAfter) = store.snooze(option)
}

/** The warning-coloured chip that takes the sync chip's place on Home when Google Drive backup isn't used. */
@Composable
internal fun LegacyBackupWarningChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = RecallWarning
    val background = tint.copy(alpha = .12f).compositeOver(RecallBackground)
    val ink = readableContentColor(background, tint, 3f)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = background,
        border = BorderStroke(1.5.dp, tint.copy(alpha = .85f)),
        modifier = modifier
            .semantics { contentDescription = "Your data is not backed up. Tap for options" }

    ) {
        Row(
            Modifier.heightIn(min = 36.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.WarningAmber, null, tint = ink, modifier = Modifier.size(16.dp))
            Text("Not backed up", style = MaterialTheme.typography.labelLarge, color = readableContentColor(background, tint), maxLines = 1)
        }
    }
}

private enum class ReminderStep { Warning, Remind, ExportPassword }

/**
 * Everything that opens from the warning chip: the warning message with an Export option, the "remind me
 * again in…" choices, and the same password-protected export Settings uses. Draw it while Home is on screen;
 * [open] decides whether the first dialog is showing.
 */
@Composable
internal fun LegacyBackupReminderDialogs(
    open: Boolean,
    warning: LegacyBackupWarning?,
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    reminderVm: LegacyBackupReminderViewModel,
    exportVm: LegacyBackupViewModel = viewModel(key = "home-legacy-export"),
) {
    var step by remember { mutableStateOf(ReminderStep.Warning) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var pendingPassword by remember { mutableStateOf<CharArray?>(null) }
    val message by exportVm.progress.collectAsState()

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val secret = pendingPassword; pendingPassword = null
        if (uri != null && secret != null) exportVm.exportTo(uri, secret) else secret?.fill('\u0000')
    }
    androidx.compose.runtime.LaunchedEffect(exportVm.done) { exportVm.done?.let { onMessage(it); exportVm.done = null } }

    fun finish() { step = ReminderStep.Warning; password = ""; confirm = ""; showPassword = false; onClose() }

    if (open && step == ReminderStep.Warning) {
        val count = warning?.items ?: 0
        val headline = when {
            warning == null -> "Your Recall data is saved only on this phone."
            warning.exportedBefore -> "$count new or changed ${if (count == 1) "item isn't" else "items aren't"} in your last backup file."
            else -> "$count ${if (count == 1) "item is" else "items are"} saved only on this phone, with no second copy."
        }
        AlertDialog(
            onDismissRequest = { finish() },
            icon = { Icon(Icons.Outlined.WarningAmber, null, tint = RecallWarning) },
            title = { Text("Back up your data") },
            text = {
                Text(
                    "Google Drive backup is off. $headline If you lose or reset this phone, you won't be able to get your data back.\n\n" +
                        "Export an encrypted backup file to keep a safe copy. Only your password can open it.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = { TextButton(onClick = { password = ""; confirm = ""; showPassword = false; step = ReminderStep.ExportPassword }) { Text("Export backup") } },
            dismissButton = { TextButton(onClick = { step = ReminderStep.Remind }) { Text("Reminder interval") } },
        )
    }

    if (open && step == ReminderStep.Remind) {
        val preferred = remember { reminderVm.preferred() }
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Reminder interval") },
            text = {
                Column {
                    Text(
                        "The warning comes back after the time you choose.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    RemindAfter.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().clickable(role = Role.RadioButton) {
                                reminderVm.remind(option)
                                finish()
                                onMessage("Okay, we'll remind you in ${option.phrase}.")
                            }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // The button only shows the last choice; tapping anywhere on the row picks this wait.
                            RadioButton(selected = option == preferred, onClick = null, modifier = Modifier.padding(end = 12.dp))
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { step = ReminderStep.Warning }) { Text("Back") } },
        )
    }

    if (open && step == ReminderStep.ExportPassword) {
        val valid = password.length >= MIN_PASSWORD && password == confirm
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Protect your backup file") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Choose a password for this file. Only it can open the backup, and Recall can't recover a lost password. " +
                            "Everything in Recall is included, except Echo chats and Temporary Click items.",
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
                    finish()
                    createFile.launch("Recall-Legacy-Backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".rcb")
                }) { Text("Choose location") }
            },
            dismissButton = { TextButton(onClick = { step = ReminderStep.Warning }) { Text("Back") } },
        )
    }

    if (exportVm.working) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Legacy Backup") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(message ?: "Working…")
                }
            },
            confirmButton = { TextButton(onClick = exportVm::cancel) { Text("Cancel") } },
        )
    }

    exportVm.error?.let { text ->
        AlertDialog(
            onDismissRequest = { exportVm.error = null },
            title = { Text("Legacy Backup") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { exportVm.error = null }) { Text("OK") } },
        )
    }
}
