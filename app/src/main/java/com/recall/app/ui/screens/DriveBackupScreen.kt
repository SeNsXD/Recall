package com.recall.app.ui.screens

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import com.recall.app.ui.components.AuthHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.auth.api.identity.Identity
import com.recall.app.RecallApplication
import com.recall.app.backup.*
import com.recall.app.ui.components.*
import com.recall.app.ui.theme.*
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

internal class DriveBackupViewModel(app:Application):AndroidViewModel(app) {
    val repository=(app as RecallApplication).backupRepository
    var backups by mutableStateOf<List<CloudBackup>>(emptyList());private set
    var discovered by mutableStateOf(false);private set
    var error by mutableStateOf<String?>(null)
    var authenticationNeeded by mutableStateOf(false);private set
    var authorizationRequired by mutableStateOf(false)
    private var retriedAuthorization=false
    private var retryAccount:String?=null
    private var retryAfterConnect:(suspend ()->Unit)?=null
    private var observedAccount=repository.status.value.account
    private var prepared:BackupArchive.Plan?=null
    var working by mutableStateOf(false);private set
    var restored by mutableStateOf(false);private set
    var job:Job?=null;private set
    fun run(reauthorize:Boolean=true,block:suspend ()->Unit) {
        if(job?.isActive==true)return
        error=null
        working=true
        job=viewModelScope.launch {
            try { block() }
            catch(e:CancellationException) { discard();throw e }
            catch(e:Exception) {
                repository.reportFailure(e);error=repository.status.value.message
                if(e is AuthorizationNeeded || (e is DriveFailure && e.status==401))authenticationNeeded=true
                if(reauthorize && !retriedAuthorization && (e is AuthorizationNeeded || (e is DriveFailure && e.status==401))) {
                    retryAfterConnect=block;retryAccount=repository.status.value.account;authorizationRequired=true
                }
            }
            finally { working=false }
        }
    }
    fun connect(token:String) {
        val retry=retryAfterConnect;val expected=retryAccount;retryAfterConnect=null;retryAccount=null;authorizationRequired=false;retriedAuthorization=retry!=null
        run(reauthorize=false) {
            resetAccountView()
            repository.connect(token)
            authenticationNeeded=false
            observedAccount=repository.status.value.account
            runCatching { repository.backups() }.onSuccess {
                backups = it
                discovered = true
            }.onFailure {
                discovered = true
            }
            if(retry!=null && expected!=null && expected!=repository.status.value.account)
                error="Google account changed. Select the backup or action for this account again."
            else retry?.invoke()
        }
    }
    fun discover() { retriedAuthorization=false;run { backups=repository.backups();discovered=true } }
    fun backup() { retriedAuthorization=false;run { repository.backup();backups=repository.backups();discovered=true } }
    var passphrasePromptBackup by mutableStateOf<CloudBackup?>(null)

    fun restoreBackup(item:CloudBackup,userPassphrase:CharArray?=null,finished:()->Unit) { retriedAuthorization=false;run {
        restored=false
        discard()
        try {
            prepared=repository.prepare(item,userPassphrase)
        } catch(e: DrivePassphraseRequiredException) {
            passphrasePromptBackup = item
            throw e
        } catch(e: WrongBackupPassphrase) {
            passphrasePromptBackup = item
            throw e
        }
        val plan=requireNotNull(prepared);prepared=null
        repository.restore(plan)
        restored=true
        passphrasePromptBackup=null
        withContext(Dispatchers.Main) { finished() }
    } }
    fun dismissPassphrasePrompt() { passphrasePromptBackup=null }
    fun deleteCloud() { retriedAuthorization=false;run { repository.deleteCloud();backups=emptyList();discovered=true } }
    fun disconnect()=run(reauthorize=false) { repository.disconnect();resetAccountView();retryAfterConnect=null }
    fun accountChanged(account:String?) { if(account!=observedAccount) { observedAccount=account;resetAccountView() } }
    fun resetAccountView() { backups=emptyList();discovered=false;discard() }
    fun authorizationCancelled() { retryAfterConnect=null;retryAccount=null;authorizationRequired=false }
    fun cancel() { job?.cancel();discard();authorizationCancelled() }
    fun discard() { prepared?.close();prepared=null }
    override fun onCleared() { discard();super.onCleared() }
}

/** One Google AuthorizationClient launcher shared by settings and first-install onboarding. */
@Composable
internal fun rememberDriveConnection(vm: DriveBackupViewModel): () -> Unit {
    val context = LocalContext.current
    val activity = remember(context) {
        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()
    }
    val status by vm.repository.status.collectAsState()
    val google = remember(context, activity) {
        Identity.getAuthorizationClient(activity ?: context)
    }
    val resolution = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        try {
            if (result.resultCode != Activity.RESULT_OK) {
                vm.authorizationCancelled()
                vm.error = "Google Drive connection was cancelled."
            } else {
                val data = result.data
                if (data != null) {
                    val authResult = google.getAuthorizationResultFromIntent(data)
                    val token = authResult.accessToken
                    if (token != null) {
                        vm.connect(token)
                    } else {
                        vm.authorizationCancelled()
                        vm.error = "Google Drive access wasn't granted."
                    }
                } else {
                    vm.authorizationCancelled()
                    vm.error = "No authorization data received from Google Play Services."
                }
            }
        } catch (e: Exception) {
            vm.authorizationCancelled()
            vm.error = "Google Drive couldn't connect: ${e.localizedMessage ?: e.message ?: "Authentication error"}"
        }
    }
    val connect: () -> Unit = connect@ {
        if (status.busy) return@connect
        val reqAccount = status.account?.takeIf { it.contains("@") }
        google.authorize(vm.repository.request(reqAccount)).addOnSuccessListener { result ->
            if (result.hasResolution()) {
                val pending = result.pendingIntent
                if (pending == null) {
                    vm.authorizationCancelled()
                    vm.error = "Google account authorization couldn't start."
                } else {
                    runCatching {
                        resolution.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    }.onFailure { e ->
                        vm.authorizationCancelled()
                        vm.error = "Google account authorization couldn't start: ${e.localizedMessage ?: e.message}"
                    }
                }
            } else {
                result.accessToken?.let(vm::connect)
                    ?: run {
                        vm.authorizationCancelled()
                        vm.error = "Google Drive access wasn't granted."
                    }
            }
        }.addOnFailureListener { e ->
            vm.authorizationCancelled()
            vm.error = "Google Drive couldn't connect: ${e.localizedMessage ?: e.message ?: "Check your connection and Google Cloud OAuth setup."}"
        }
    }
    LaunchedEffect(vm.authorizationRequired) {
        if (vm.authorizationRequired) {
            vm.authorizationRequired = false
            connect()
        }
    }
    return connect
}

@Composable
internal fun DriveBackupScreen(onBack:()->Unit,vm:DriveBackupViewModel=viewModel(),autoBackup:Boolean=false) {
    val context=LocalContext.current
    val activity=remember(context) { generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>().firstOrNull() }
    val status by vm.repository.status.collectAsState()
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<CloudBackup?>(null) }
    var delete by remember { mutableStateOf(false) }
    var disconnect by remember { mutableStateOf(false) }
    var showPassphrase by remember { mutableStateOf(false) }
    var showFirstTimePassphrase by remember { mutableStateOf(false) }
    var firstTimePassphrase by remember { mutableStateOf<CharArray?>(null) }
    var viewPassphrase by remember { mutableStateOf("") }
    var pendingFilePassphrase by remember { mutableStateOf("") }
    var autoBackupStartedForAccount by remember { mutableStateOf<String?>(null) }
    var backupsDiscoveredForAccount by remember { mutableStateOf<String?>(null) }
    val savePassphraseLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val toSave = pendingFilePassphrase
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.writer().use { writer ->
                            writer.write("RECALL RECOVERY PASSPHRASE\n")
                            writer.write("=========================\n\n")
                            writer.write("Passphrase:\n$toSave\n\n")
                            writer.write("CRITICAL SECURITY WARNING:\n")
                            writer.write("Your Recall backups are secured with zero-knowledge, end-to-end encryption.\n")
                            writer.write("If you lose or forget this passphrase, your cloud backup data CANNOT be recovered.\n")
                            writer.write("Nobody (not even Google or Recall) can decrypt or reset it for you.\n")
                        }
                    }
                }.onSuccess {
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(context, "Recovery passphrase saved to file", android.widget.Toast.LENGTH_LONG).show()
                    }
                }.onFailure {
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(context, "Couldn't save file", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
    val connect = rememberDriveConnection(vm)
    LaunchedEffect(autoBackup, status.account, status.busy) {
        if (autoBackup && status.account == null && !status.busy) {
            connect()
            return@LaunchedEffect
        }
        val account = status.account ?: return@LaunchedEffect
        if (status.busy) return@LaunchedEffect
        if (autoBackup && autoBackupStartedForAccount != account) {
            autoBackupStartedForAccount = account
            if (!vm.repository.isPassphraseConfirmed()) {
                firstTimePassphrase = vm.repository.generatePassphrase()
                showFirstTimePassphrase = true
            } else {
                vm.backup()
            }
        } else if (!autoBackup && backupsDiscoveredForAccount != account) {
            backupsDiscoveredForAccount = account
            vm.discover()
        }
    }
    LaunchedEffect(status.account) { selected=null;vm.accountChanged(status.account) }
    val format=remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT) }
    val connected=status.account!=null
    val reconnect = !connected || vm.authenticationNeeded
    val failed = (vm.error != null || status.isFailed) && vm.passphrasePromptBackup == null
    val autoControls=status.automatic && !status.busy
    LazyColumn(contentPadding=PaddingValues(18.dp,16.dp,18.dp,28.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item {
            com.recall.app.ui.components.ScreenHeader(
                title = "Google Drive Backup",
                subtitle = "Back up and restore Recall with your Google account",
                onBack = onBack,
                inlineWithBackTitle = true,
            )
        }

        val latestBackup = vm.backups.firstOrNull { it.format == BackupCrypto.FORMAT } ?: vm.backups.firstOrNull()
        val lastRestoredId = vm.repository.lastRestoredBackupId
        val showTopRestore = connected && latestBackup != null && !vm.restored &&
            latestBackup.id != lastRestoredId &&
            (status.lastAt <= 0L || latestBackup.createdAt > status.lastAt)
        if (showTopRestore && latestBackup != null) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = RecallAccent.copy(alpha = 0.08f).compositeOver(RecallSurface),
                    border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            IconTile(Icons.Outlined.History, RecallAccent)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Restore Latest Backup", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f, fill = false))
                                    Pill("Latest", RecallSuccess)
                                }
                                Text(
                                    "${format.format(Date(latestBackup.createdAt))} · ${android.text.format.Formatter.formatFileSize(context, latestBackup.size)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RecallTextSecondary
                                )
                                Text(
                                    "Found an existing backup for this account. Tap Restore to recover your saved items.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RecallTextSecondary
                                )
                            }
                        }
                        Button(
                            onClick = { selected = latestBackup },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RecallAccent, contentColor = RecallBackground)
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Restore Latest Backup", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 1 ── Hero: status, account and the phone → lock → cloud picture
        item { DriveBackupCard(status = status, showStats = false, needsReconnect = vm.authenticationNeeded && connected,
            onDisconnect = if (connected) ({ disconnect = true }) else null, disconnectEnabled = !status.busy) }

        if (failed) {
            item {
                Text(
                    vm.error ?: status.message,
                    color = RecallError,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().background(RecallError.copy(alpha = .10f), RoundedCornerShape(12.dp)).padding(12.dp),
                )
            }
        }

        // 2 ── Settings list: automatic backup, Wi-Fi only, last backup, size, passphrase, account
        item {
            val lastRelative = if (connected && status.lastAt > 0) {
                android.text.format.DateUtils.getRelativeTimeSpanString(
                    status.lastAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
                ).toString()
            } else "Never"
            val onViewPassphrase: () -> Unit = {
                val act = activity as? FragmentActivity
                val openDialog = {
                    scope.launch(Dispatchers.IO) {
                        val pass = vm.repository.getRecoveryPassphrase()
                        withContext(Dispatchers.Main) {
                            viewPassphrase = pass?.let { String(it) }.orEmpty()
                            showPassphrase = true
                        }
                    }
                    Unit
                }
                if (act != null) {
                    AuthHelper.authenticate(act, title = "View Recovery Passphrase", subtitle = "Confirm your identity to view passphrase") { success ->
                        if (success) openDialog()
                    }
                } else {
                    openDialog()
                }
            }
            GroupCard {
                BackupRow(
                    Icons.Outlined.Schedule, Color(0xFF8FA3FF), "Automatic backup",
                    if (!connected) "Starts after you connect Google"
                    else if (status.automatic) (if (status.weekly) "Every week" else "Every day")
                    else "Automatic backup is off",
                ) {
                    Switch(status.automatic, { vm.repository.automatic(it, status.weekly, status.unmetered) }, enabled = connected && !status.busy)
                }
                HorizontalDivider(color = RecallOutline)
                BackupRow(Icons.Outlined.Wifi, RecallSuccess, "Wi-Fi only", "Save mobile data") {
                    Switch(status.unmetered, { vm.repository.automatic(status.automatic, status.weekly, it) }, enabled = autoControls && connected)
                }
                AnimatedVisibility(status.automatic) {
                    Column {
                        HorizontalDivider(color = RecallOutline)
                        Column(Modifier.padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Frequency", style = MaterialTheme.typography.labelMedium, color = RecallTextSecondary)
                            Segmented(listOf("Daily", "Weekly"), if (status.weekly) 1 else 0, autoControls && connected) {
                                vm.repository.automatic(status.automatic, it == 1, status.unmetered)
                            }
                        }
                    }
                }
                HorizontalDivider(color = RecallOutline)
                BackupRow(
                    Icons.Outlined.AccessTime, RecallWarning, "Last backup",
                    if (connected && status.lastAt > 0) format.format(Date(status.lastAt)) else null,
                ) {
                    Text(lastRelative, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                }
                HorizontalDivider(color = RecallOutline)
                BackupRow(Icons.Outlined.Storage, Color(0xFFB07CFF), "Backup size", "Notes, receipts, files, cards") {
                    Text(
                        if (connected && status.lastAt > 0 && status.size > 0) android.text.format.Formatter.formatFileSize(context, status.size) else "—",
                        style = MaterialTheme.typography.titleSmall, maxLines = 1,
                    )
                }
                HorizontalDivider(color = RecallOutline)
                BackupRow(
                    Icons.Outlined.Key, RecallAccent, "Recovery passphrase",
                    if (!connected) "Available when connected" else "Zero-knowledge encryption for cloud backups",
                ) {
                    TextButton(onClick = onViewPassphrase, enabled = connected && !status.busy) { Text("View") }
                }
            }
        }

        // 3 ── Actions: Back up now, Restore from Google Drive
        item {
            val restorable = latestBackup != null &&
                (latestBackup.format == BackupCrypto.FORMAT || (latestBackup.format == BackupCrypto.LEGACY_FORMAT && status.legacyAvailable))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (status.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = RecallAccent, trackColor = RecallOutline)
                    Text(status.message, style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary, modifier = Modifier.padding(horizontal = 4.dp))
                }
                Button(
                    onClick = {
                        if (reconnect) {
                            connect()
                        } else if (!vm.repository.isPassphraseConfirmed()) {
                            firstTimePassphrase = vm.repository.generatePassphrase()
                            showFirstTimePassphrase = true
                        } else {
                            vm.backup()
                        }
                    },
                    enabled = !status.busy,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecallAccent, contentColor = RecallOnAccent,
                        disabledContainerColor = RecallAccent.copy(alpha = .35f), disabledContentColor = RecallOnAccent.copy(alpha = .5f),
                    ),
                ) {
                    Icon(if (reconnect) Icons.Outlined.CloudOff else Icons.Outlined.CloudUpload, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(if (reconnect) "Connect Google account" else "Back up now", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                }
                OutlinedButton(
                    onClick = { latestBackup?.let { selected = it } },
                    enabled = connected && !status.busy && restorable,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, RecallAccent.copy(alpha = if (connected && !status.busy && restorable) .6f else .25f)),
                ) {
                    Text("Restore from Google Drive", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = RecallAccent)
                }
                if (status.busy) {
                    TextButton(vm::cancel, Modifier.align(Alignment.CenterHorizontally)) { Text("Cancel operation") }
                }
            }
        }

        // 4 ── Zero-knowledge note
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Lock, null, tint = RecallSuccess, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                Text(
                    "Zero-knowledge encryption. Your data is locked with a key on your phone before it leaves it, so only you can open it. " +
                        "Background backup may wait for network access or renewed Google authorization.",
                    style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary,
                )
            }
        }

        // Restore and cloud management share one contained section.
        item { GroupCard {
        Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel("Restore from Drive")
                Text("Replace this phone's Recall data using an encrypted backup.",style=MaterialTheme.typography.bodySmall,color=RecallTextSecondary)
            }
            IconButton(vm::discover,enabled=connected && !status.busy) { Icon(Icons.Outlined.Refresh,"Refresh backup history",tint=RecallAccent) }
        }
        HorizontalDivider(color=RecallOutline)
            if(vm.backups.isEmpty()) Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.CloudQueue,null,tint=RecallTextSecondary,modifier=Modifier.size(32.dp))
                Text(if(!connected) "Connect Google to find your backups." else if(vm.discovered) "No backups found for this Google account." else "Checking Google Drive for backups…",
                    textAlign=TextAlign.Center,color=RecallTextSecondary,style=MaterialTheme.typography.bodyMedium)
            } else vm.backups.forEachIndexed { index,backup ->
                if(index>0)HorizontalDivider(color=RecallOutline)
                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    IconTile(Icons.Outlined.History,RecallAccent)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text(format.format(Date(backup.createdAt)),style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f,fill=false))
                            if(backup.id==vm.backups.firstOrNull { it.format==BackupCrypto.FORMAT }?.id)Pill("Latest",RecallSuccess)
                        }
                        Text(android.text.format.Formatter.formatFileSize(context,backup.size),color=RecallTextSecondary,style=MaterialTheme.typography.bodySmall)
                        if(backup.format==BackupCrypto.LEGACY_FORMAT)Text(
                            if(status.legacyAvailable) "Legacy backup · requires this installation's local key" else "Legacy backup · create a new backup on the original configured phone",
                            color=RecallWarning,style=MaterialTheme.typography.bodySmall)
                        else if(backup.format!=BackupCrypto.FORMAT)Text("Update Recall to restore this version.",color=RecallWarning,style=MaterialTheme.typography.bodySmall)
                    }
                    FilledTonalButton(onClick={selected=backup},enabled=connected && !status.busy && (backup.format==BackupCrypto.FORMAT || (backup.format==BackupCrypto.LEGACY_FORMAT && status.legacyAvailable)),
                        colors=ButtonDefaults.filledTonalButtonColors(containerColor=RecallAccent.copy(alpha=.16f).compositeOver(RecallBackground),contentColor=RecallAccent),
                        contentPadding=PaddingValues(16.dp,0.dp)) { Text("Restore") }
                }
            }
            HorizontalDivider(color=RecallOutline)
            SettingRow(Icons.Outlined.DeleteOutline,"Delete backups from Google Drive","Local Recall data remains.",{ delete=true },connected && !status.busy,
                tint=RecallError,titleColor=RecallError)
            Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Info,null,tint=RecallTextSecondary,modifier=Modifier.size(18.dp))
            Text("Temporary Click and caches are excluded. Keep Permanently items are included in their saved destination. Recall keeps the latest three verified backups.",
                style=MaterialTheme.typography.bodySmall,color=RecallTextSecondary)
            }
        } }
    }
    selected?.let { item -> AlertDialog(onDismissRequest={selected=null},
        properties=DialogProperties(securePolicy=SecureFlagPolicy.Inherit),
        title={Text("Restore this backup?")},
        text={Text("Backup: ${format.format(Date(item.createdAt))}.\n\nYour current Recall data on this phone will be replaced with the selected backup. Recall will reopen after restoration.")},
        confirmButton={TextButton(onClick={
            selected=null
            vm.restoreBackup(item) {
                activity?.let { current -> com.recall.app.ui.util.restartRecall(current) }
            }
        },enabled=!status.busy){Text("Restore")}},
        dismissButton={TextButton(onClick={selected=null}){Text("Cancel")}}) }
    if(delete) AlertDialog(onDismissRequest={delete=false},title={Text("Delete cloud backups?")},
        text={Text("This removes Recall's encrypted backups from Google Drive and stops automatic backup. Data on this device will not be deleted.")},
        confirmButton={TextButton(onClick={delete=false;vm.deleteCloud()}){Text("Delete Backup",color=RecallError)}},dismissButton={TextButton(onClick={delete=false}){Text("Cancel")}})
    if(disconnect) AlertDialog(onDismissRequest={disconnect=false},title={Text("Disconnect Google Drive?")},
        text={Text("Automatic backup will stop. Your cloud backups will remain available for recovery.")},
        confirmButton={TextButton(onClick={disconnect=false;vm.disconnect()}){Text("Disconnect")}},dismissButton={TextButton(onClick={disconnect=false}){Text("Cancel")}})

    if (showFirstTimePassphrase && firstTimePassphrase != null) {
        var confirmedSaved by remember { mutableStateOf(false) }
        var copied by remember { mutableStateOf(false) }
        val passString = remember(firstTimePassphrase) { String(firstTimePassphrase!!) }

        AlertDialog(
            onDismissRequest = {
                showFirstTimePassphrase = false
                firstTimePassphrase?.fill('\u0000')
                firstTimePassphrase = null
            },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Save Recovery Passphrase") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Recall uses zero-knowledge end-to-end encryption. You must save this recovery passphrase now.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RecallTextPrimary
                    )
                    Text(
                        "Without it, your cloud backups CANNOT be recovered if your phone is lost or broken. Nobody (not even Google or Recall) can decrypt or reset it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RecallWarning
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RecallWarning.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, RecallWarning.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = RecallWarning, modifier = Modifier.size(20.dp))
                            Text(
                                "CRITICAL: Keep this passphrase remembered or saved! If you lose or forget it, your cloud backup data CANNOT be recovered under any circumstances. Nobody (not even Google or Recall) can decrypt or reset it for you.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = RecallWarning
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RecallBackground,
                        border = BorderStroke(1.dp, RecallOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                passString,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                                color = RecallAccent
                            )
                            IconButton(
                                onClick = {
                                    com.recall.app.util.SensitiveClipboardHelper.copySensitive(context, "Recall Recovery Passphrase", passString)
                                    copied = true
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = RecallAccent)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            pendingFilePassphrase = passString
                            savePassphraseLauncher.launch("recall_recovery_passphrase.txt")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp), tint = RecallAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Save as Text File (.txt)", fontWeight = FontWeight.SemiBold, color = RecallAccent)
                    }
                    if (copied) {
                        Text("Passphrase copied to clipboard.", style = MaterialTheme.typography.labelSmall, color = RecallSuccess)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { confirmedSaved = !confirmedSaved }
                    ) {
                        Checkbox(
                            checked = confirmedSaved,
                            onCheckedChange = { confirmedSaved = it }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "I have safely copied and stored this recovery passphrase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RecallTextPrimary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        firstTimePassphrase?.let { vm.repository.confirmRecoveryPassphrase(it) }
                        showFirstTimePassphrase = false
                        firstTimePassphrase?.fill('\u0000')
                        firstTimePassphrase = null
                        vm.backup()
                    },
                    enabled = confirmedSaved
                ) {
                    Text("Confirm & Back Up")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showFirstTimePassphrase = false
                    firstTimePassphrase?.fill('\u0000')
                    firstTimePassphrase = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPassphrase) {
        var isEditing by remember { mutableStateOf(false) }
        var newPassphrase by remember { mutableStateOf("") }
        var confirmPassphrase by remember { mutableStateOf("") }
        var showNewPassphrase by remember { mutableStateOf(false) }
        var showConfirmPassphrase by remember { mutableStateOf(false) }
        var copiedToast by remember { mutableStateOf(false) }
        var validationError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = {
                showPassphrase = false
                isEditing = false
                newPassphrase = ""
                confirmPassphrase = ""
                showNewPassphrase = false
                showConfirmPassphrase = false
            },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text(if (isEditing) "Change Recovery Passphrase" else "Cloud Recovery Passphrase") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!isEditing) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RecallWarning.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, RecallWarning.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = RecallWarning, modifier = Modifier.size(20.dp))
                                Text(
                                    "CRITICAL: Keep this passphrase remembered or saved! If you lose or forget it, your cloud backup data CANNOT be recovered under any circumstances. Nobody can decrypt or reset it for you.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = RecallWarning
                                )
                            }
                        }
                        Text(
                            "Your cloud backups are end-to-end encrypted with this passphrase. Without it, nobody can decrypt your Recall data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RecallTextSecondary
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RecallBackground,
                            border = BorderStroke(1.dp, RecallOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    viewPassphrase,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                                    color = RecallTextPrimary
                                )
                                IconButton(
                                    onClick = {
                                        com.recall.app.util.SensitiveClipboardHelper.copySensitive(context, "Recall Recovery Passphrase", viewPassphrase)
                                        copiedToast = true
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = RecallAccent)
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                pendingFilePassphrase = viewPassphrase
                                savePassphraseLauncher.launch("recall_recovery_passphrase.txt")
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp), tint = RecallAccent)
                            Spacer(Modifier.width(8.dp))
                            Text("Save as Text File (.txt)", fontWeight = FontWeight.SemiBold, color = RecallAccent)
                        }
                        if (copiedToast) {
                            Text("Passphrase copied to clipboard.", style = MaterialTheme.typography.labelSmall, color = RecallSuccess)
                        }
                    } else {
                        Text(
                            "Warning: Older cloud backups will still require your previous passphrase to restore. Your next backup will use this new passphrase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RecallWarning
                        )
                        OutlinedTextField(
                            value = newPassphrase,
                            onValueChange = { newPassphrase = it; validationError = null },
                            label = { Text("New Passphrase (min 8 chars)") },
                            singleLine = true,
                            visualTransformation = if (showNewPassphrase) {
                                androidx.compose.ui.text.input.VisualTransformation.None
                            } else {
                                androidx.compose.ui.text.input.PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showNewPassphrase = !showNewPassphrase }) {
                                    Icon(
                                        if (showNewPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showNewPassphrase) "Hide passphrase" else "Show passphrase",
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmPassphrase,
                            onValueChange = { confirmPassphrase = it; validationError = null },
                            label = { Text("Confirm New Passphrase") },
                            singleLine = true,
                            visualTransformation = if (showConfirmPassphrase) {
                                androidx.compose.ui.text.input.VisualTransformation.None
                            } else {
                                androidx.compose.ui.text.input.PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showConfirmPassphrase = !showConfirmPassphrase }) {
                                    Icon(
                                        if (showConfirmPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showConfirmPassphrase) "Hide passphrase" else "Show passphrase",
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (validationError != null) {
                            Text(validationError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = RecallError)
                        }
                    }
                }
            },
            confirmButton = {
                if (isEditing) {
                    TextButton(onClick = {
                        if (newPassphrase.length < 8) {
                            validationError = "Passphrase must be at least 8 characters."
                        } else if (newPassphrase != confirmPassphrase) {
                            validationError = "Passphrases do not match."
                        } else {
                            val chars = newPassphrase.toCharArray()
                            vm.repository.confirmRecoveryPassphrase(chars)
                            chars.fill('\u0000')
                            viewPassphrase = newPassphrase
                            newPassphrase = ""
                            confirmPassphrase = ""
                            showNewPassphrase = false
                            showConfirmPassphrase = false
                            isEditing = false
                        }
                    }) {
                        Text("Save")
                    }
                } else {
                    TextButton(onClick = { isEditing = true }) {
                        Text("Change")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPassphrase = false
                    isEditing = false
                    newPassphrase = ""
                    confirmPassphrase = ""
                }) {
                    Text("Close")
                }
            }
        )
    }

    vm.passphrasePromptBackup?.let { item ->
        var inputPassphrase by remember { mutableStateOf("") }
        var showPassword by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = {
                inputPassphrase = ""
                vm.dismissPassphrasePrompt()
            },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Enter Recovery Passphrase") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "This cloud backup is protected by a recovery passphrase. Enter the passphrase to unlock and restore your data.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RecallTextSecondary
                    )
                    OutlinedTextField(
                        value = inputPassphrase,
                        onValueChange = { inputPassphrase = it },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = if (showPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPassword) "Hide" else "Show"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (vm.error != null) {
                        Text(vm.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = RecallError)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val chars = inputPassphrase.toCharArray()
                        inputPassphrase = ""
                        vm.restoreBackup(item, chars) {
                            activity?.let { current -> com.recall.app.ui.util.restartRecall(current) }
                        }
                    },
                    enabled = inputPassphrase.isNotBlank() && !status.busy
                ) {
                    Text("Unlock & Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    inputPassphrase = ""
                    vm.dismissPassphrasePrompt()
                }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(text:String) {
    Text(text.uppercase(),style=MaterialTheme.typography.labelMedium.copy(letterSpacing=1.sp,fontWeight=FontWeight.SemiBold),
        color=RecallTextSecondary,modifier=Modifier.padding(start=4.dp))
}

@Composable
private fun GroupCard(content:@Composable ColumnScope.()->Unit) {
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),color=RecallSurface,border=BorderStroke(1.dp,RecallOutline)) { Column(content=content) }
}

@Composable
private fun IconTile(icon:ImageVector,tint:Color,size:Dp=40.dp) {
    Box(Modifier.size(size).background(tint.copy(alpha=.14f),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
        Icon(icon,null,tint=tint,modifier=Modifier.size(size*.55f))
    }
}

@Composable
private fun Pill(text:String,color:Color,dot:Boolean=false) {
    Row(Modifier.background(color.copy(alpha=.14f),CircleShape).padding(horizontal=10.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        if(dot)Box(Modifier.size(6.dp).background(color,CircleShape))
        Text(text,style=MaterialTheme.typography.labelSmall,color=color)
    }
}

@Composable
private fun SettingRow(icon:ImageVector,title:String,subtitle:String?,onClick:()->Unit,enabled:Boolean,tint:Color=RecallAccent,titleColor:Color=RecallTextPrimary) {
    Row(Modifier.fillMaxWidth().alpha(if(enabled)1f else .45f).clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(16.dp,14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        IconTile(icon,tint)
        Column(Modifier.weight(1f)) {
            Text(title,style=MaterialTheme.typography.titleSmall,color=titleColor)
            if(subtitle!=null)Text(subtitle,style=MaterialTheme.typography.bodySmall,color=RecallTextSecondary)
        }
        Icon(Icons.Outlined.ChevronRight,null,tint=RecallTextSecondary)
    }
}

@Composable
private fun Segmented(options:List<String>,selectedIndex:Int,enabled:Boolean,onSelect:(Int)->Unit) {
    val shape=RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().alpha(if(enabled)1f else .5f).background(RecallBackground,shape).border(1.dp,RecallOutline,shape).padding(4.dp),
        horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { index,label ->
            val selected=index==selectedIndex
            val bg by animateColorAsState(if(selected)RecallAccent.copy(alpha=.18f) else Color.Transparent,label="segment")
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(11.dp)).background(bg)
                .clickable(enabled=enabled,role=Role.RadioButton) { onSelect(index) },contentAlignment=Alignment.Center) {
                Text(label,style=MaterialTheme.typography.labelLarge,color=if(selected)RecallAccent else RecallTextSecondary)
            }
        }
    }
}

/** One row of the backup settings list: tinted icon tile, title + optional subtitle, and a [trailing] control or value. */
@Composable
private fun BackupRow(icon:ImageVector,tint:Color,title:String,subtitle:String?,trailing:@Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp,12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        IconTile(icon,tint)
        Column(Modifier.weight(1f)) {
            Text(title,style=MaterialTheme.typography.titleSmall)
            if(subtitle!=null)Text(subtitle,style=MaterialTheme.typography.bodySmall,color=RecallTextSecondary,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        trailing()
    }
}
