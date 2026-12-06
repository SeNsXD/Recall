package com.recall.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.recall.app.data.*
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.theme.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

/** Not a ViewModel or saved-state object: leaving review disposes its plaintext buffers. */
private class ImportReviewRow(val row: Int, val title: String, val username: String, val url: String, val category: String)

private class ImportSession {
    val revoked = AtomicBoolean(false)
    var document: PasswordImportDocument? = null
    fun clear() { revoked.set(true); document?.clear(); document = null }
}

@Composable
internal fun PasswordImportDialog(
    vm: PasswordVaultViewModel,
    authenticate: (granted: () -> Unit, rejected: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val session = remember { ImportSession() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var stage by remember { mutableStateOf("warning") }
    var busy by remember { mutableStateOf(false) }
    var external by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf<List<ImportReviewRow>>(emptyList()) }
    var duplicateRows by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var invalid by remember { mutableIntStateOf(0) }
    var revision by remember { mutableLongStateOf(0L) }
    var progress by remember { mutableStateOf(0 to 0) }
    var result by remember { mutableStateOf<PasswordImportSaveResult?>(null) }
    var notSelected by remember { mutableIntStateOf(0) }

    fun finish() { session.clear(); job?.cancel(); rows = emptyList(); selected = emptySet(); onDismiss() }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            // SAF/auth screens are expected external transitions. Ordinary backgrounding discards review.
            if (event == Lifecycle.Event.ON_STOP && !external) finish()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); session.clear(); job?.cancel() }
    }

    fun parse(uri: Uri) {
        if (session.revoked.get()) return
        busy = true; stage = "reading"; error = null
        job = scope.launch {
            var parsed: PasswordImportDocument? = null
            var adopted = false
            try {
                val capturedRevision = vm.importRevision()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        parsed = PasswordCsvImport.read(stream, { session.revoked.get() || !isActive }, vm.customSections.value)
                    } ?: throw PasswordImportException("Couldn't read this export. Choose the CSV again.")
                }
                if (session.revoked.get()) return@launch
                if (capturedRevision != vm.importRevision()) throw PasswordImportException("Your vault changed. Choose the CSV again to review current duplicates.")
                val document = parsed!!
                val duplicates = withContext(Dispatchers.Default) { PasswordCsvImport.duplicates(document, vm.entries.value) }
                session.document = document; adopted = true
                rows = document.candidates.map { ImportReviewRow(it.row, it.title, it.username, it.url, it.suggestedCategory) }
                invalid = document.invalid; revision = capturedRevision
                duplicateRows = duplicates
                selected = rows.map { it.row }.filterNot(duplicates::contains).toSet()
                stage = "review"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                error = (e as? PasswordImportException)?.displayMessage
                    ?: if (e is java.nio.charset.CharacterCodingException) "This export isn't valid UTF-8. Export it again from Google Password Manager."
                    else "Couldn't read this export. Export it again or choose another CSV."
                stage = "error"
            } finally { if (!adopted) parsed?.clear(); busy = false }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        external = false
        if (uri == null) finish() else parse(uri)
    }

    fun chooseFile() {
        external = true
        authenticate({
            if (!session.revoked.get()) {
                try {
                    picker.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain"))
                } catch (_: Exception) { external = false; finish() }
            }
        }, { external = false; finish() })
    }

    fun confirm() {
        if (busy || selected.isEmpty() || session.revoked.get()) return
        external = true; busy = true
        authenticate({
            external = false
            if (!session.revoked.get()) {
                job = scope.launch {
                    try {
                        val chosen = session.document?.candidates?.filter { it.row in selected } ?: error("Import unavailable")
                        notSelected = rows.size - chosen.size
                        progress = 0 to chosen.size
                        stage = "importing"
                        result = vm.importPasswords(chosen, selected.intersect(duplicateRows), revision,
                            authorized = { !session.revoked.get() && isActive }, progress = { done, total ->
                                // Counts only. No credential object is posted to the UI.
                                if (done == total || done % 32 == 0) scope.launch { progress = done to total }
                            })
                        delay(350)
                        stage = "summary"
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        error = "Import couldn't be completed. Reopen import to review your vault and try again."
                        stage = "error"
                    } finally {
                        session.clear(); rows = emptyList(); selected = emptySet(); busy = false
                    }
                }
            }
        }, { external = false; finish() })
    }

    // Popup window over the vault (not a full page). Tapping outside only closes it when nothing is in progress.
    VaultPopup(
        title = "Import passwords",
        subtitle = if (stage == "warning") "From Chrome or Google Password Manager" else null,
        icon = Icons.Outlined.FileDownload,
        onDismiss = { finish() },
        dismissOnOutsideClick = stage == "warning" || stage == "summary" || stage == "error",
    ) {
        run {
            run {
                when (stage) {
                    "warning" -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Password export files contain unencrypted credentials. Recall processes the file only on this device.", style = MaterialTheme.typography.bodyMedium)
                        Text("Choose a Chrome or Google Password Manager CSV export.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        PrimaryButton("Choose CSV", ::chooseFile, enabled = !external, leadingIcon = Icons.Outlined.UploadFile)
                    }
                    "reading", "importing" -> {
                        val isImporting = stage == "importing"
                        val progressFraction = if (progress.second > 0) progress.first.toFloat() / progress.second else 0f
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(68.dp).clip(CircleShape).background(RecallAccent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (isImporting) Icons.Outlined.Lock else Icons.Outlined.FileDownload,
                                    contentDescription = null,
                                    tint = RecallAccent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(Modifier.height(20.dp))
                            Text(
                                if (stage == "reading") "Reading export on device…" else "Encrypting & importing…",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (stage == "reading") "Credentials stay strictly local and encrypted."
                                else "${progress.first} of ${progress.second} passwords saved",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(20.dp))
                            if (isImporting && progress.second > 0) {
                                LinearProgressIndicator(
                                    progress = { progressFraction },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = RecallAccent,
                                    trackColor = RecallSurfaceHigh
                                )
                            } else {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp), color = RecallAccent, strokeWidth = 3.dp)
                            }
                        }
                    }
                    "review" -> {
                        Spacer(Modifier.height(8.dp))
                        Text("${rows.size} passwords found in export", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                        Spacer(Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = RecallAccent.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                                Text("${rows.size - duplicateRows.size} ready", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = RecallAccent)
                            }
                            if (duplicateRows.isNotEmpty()) {
                                Surface(color = RecallSurfaceHigh, shape = RoundedCornerShape(6.dp)) {
                                    Text("${duplicateRows.size} duplicates", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (invalid > 0) {
                                Surface(color = RecallError.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp)) {
                                    Text("$invalid invalid", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = RecallError)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Duplicates start skipped. Selecting a duplicate will import it anyway.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { selected = rows.map { it.row }.toSet() }, enabled = !busy) { Text("Select all") }
                            TextButton(onClick = { selected = emptySet() }, enabled = !busy) { Text("Deselect all") }
                        }
                        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(rows, key = { it.row }) { row ->
                                val checked = row.row in selected
                                val duplicate = row.row in duplicateRows
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (checked) RecallAccent.copy(alpha = 0.3f) else RecallOutline)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().toggleable(
                                            value = checked,
                                            enabled = !busy,
                                            role = Role.Checkbox,
                                            onValueChange = { on -> selected = if (on) selected + row.row else selected - row.row }
                                        ).padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = null,
                                            modifier = Modifier.semantics {
                                                contentDescription = if (duplicate) "Import duplicate anyway" else "Import credential"
                                            }
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(row.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 2)
                                            Text(row.username.ifEmpty { "No username" }, style = MaterialTheme.typography.bodySmall, maxLines = 2, color = MaterialTheme.colorScheme.onSurface)
                                            if (row.url.isNotEmpty()) {
                                                Text(row.url, style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(
                                                    color = if (row.category == "Uncategorized") MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f) else RecallSurfaceHigh,
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        if (row.category == "Uncategorized") "Needs review · Uncategorized" else "Category · ${row.category}",
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (row.category == "Uncategorized") MaterialTheme.colorScheme.tertiary else RecallAccent
                                                    )
                                                }
                                                if (duplicate) {
                                                    Surface(color = RecallSurfaceHigh, shape = RoundedCornerShape(4.dp)) {
                                                        Text(
                                                            if (checked) "Duplicate · Import anyway" else "Duplicate · Skipped",
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        PrimaryButton(if (busy) "Authenticating…" else "Import ${selected.size} selected", ::confirm, enabled = selected.isNotEmpty() && !busy)
                    }
                    "summary" -> {
                        var animateIn by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) {
                            animateIn = true
                        }
                        val checkScale by animateFloatAsState(
                            targetValue = if (animateIn) 1f else 0.2f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessLow
                            ),
                            label = "checkScale"
                        )
                        val contentAlpha by animateFloatAsState(
                            targetValue = if (animateIn) 1f else 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "contentAlpha"
                        )

                        Column(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                Modifier
                                    .size(76.dp)
                                    .scale(checkScale)
                                    .clip(CircleShape)
                                    .background(RecallAccent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = RecallAccent,
                                    modifier = Modifier.size(44.dp)
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.alpha(contentAlpha)
                            ) {
                                Text(
                                    "Import complete",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                                val importedCount = result?.imported ?: 0
                                Text(
                                    "$importedCount password${if (importedCount != 1) "s" else ""} encrypted & stored safely",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            result?.let { counts ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(contentAlpha),
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, RecallOutline)
                                ) {
                                    Column(
                                        Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Text(
                                            "Import summary",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        HorizontalDivider(color = RecallOutline)

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(RecallAccent.copy(alpha = 0.12f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Outlined.Lock, contentDescription = null, tint = RecallAccent, modifier = Modifier.size(18.dp))
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Imported & encrypted", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                                                Text("Stored offline with hardware-backed encryption", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text("${counts.imported}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = RecallAccent)
                                        }

                                        if (counts.needsReview > 0) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Needs category review", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                                                    Text("Assigned default category; can be reassigned in vault", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Text("${counts.needsReview}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.tertiary)
                                            }
                                        }

                                        val totalSkipped = counts.skipped + notSelected
                                        if (totalSkipped > 0) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(RecallSurfaceHigh),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Outlined.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Skipped / duplicates", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                                                    Text("Already in vault or unselected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Text("$totalSkipped", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }

                                        val issues = invalid + counts.failed
                                        if (issues > 0) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(RecallError.copy(alpha = 0.15f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Outlined.Close, contentDescription = null, tint = RecallError, modifier = Modifier.size(18.dp))
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Invalid or failed", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                                                    Text("Malformed rows or invalid fields", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Text("$issues", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = RecallError)
                                            }
                                        }
                                    }
                                }
                            }

                            PrimaryButton("Done", ::finish, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(error ?: "Couldn't import this export.", style = MaterialTheme.typography.bodyMedium)
                        PrimaryButton("Back to passwords", ::finish)
                    }
                }
            }
        }
    }
}
