package com.recall.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

/** Password box with an eye button to show or hide what is being typed. */
@Composable
internal fun LegacyPasswordField(
    value: String, onValueChange: (String) -> Unit, label: String,
    visible: Boolean, isError: Boolean = false, onToggleVisible: () -> Unit,
) {
    OutlinedTextField(
        value, onValueChange, label = { Text(label) }, singleLine = true, isError = isError,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password",
                )
            }
        },
    )
}

internal class OnboardingLegacyImport(val start: () -> Unit, val working: Boolean)

/**
 * "Import backup file" for onboarding: pick a Legacy Backup file, enter its password, restore.
 * Reuses the Settings Legacy Backup logic, so it can't run alongside a Google Drive backup or restore.
 * Emits its own dialogs; [onRestored] runs on the main thread after a successful restore.
 */
@Composable
internal fun rememberOnboardingLegacyImport(onRestored: () -> Unit): OnboardingLegacyImport {
    val vm: LegacyBackupViewModel = viewModel(key = "onboarding-legacy-import")
    var picked by remember { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val message by vm.progress.collectAsState()
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { picked = uri; password = ""; showPassword = false }
    }

    if (picked != null) {
        AlertDialog(
            onDismissRequest = { picked = null; password = "" },
            title = { Text("Import backup file") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter the password you chose when you saved this file. Recall will restore your data from it.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LegacyPasswordField(password, { password = it }, "File password", showPassword) { showPassword = !showPassword }
                }
            },
            confirmButton = {
                TextButton(enabled = password.isNotEmpty(), onClick = {
                    val uri = picked; val secret = password.toCharArray()
                    password = ""; picked = null
                    if (uri != null) vm.importFrom(uri, secret) { onRestored() } else secret.fill('\u0000')
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { picked = null; password = "" }) { Text("Cancel") } },
        )
    }

    if (vm.working) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Importing backup") },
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
            title = { Text("Import backup") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { vm.error = null }) { Text("OK") } },
        )
    }

    return OnboardingLegacyImport(start = { if (!vm.working) openFile.launch(arrayOf("*/*")) }, working = vm.working)
}
