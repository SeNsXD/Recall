package com.recall.app.backup

import android.accounts.Account
import android.content.Context
import com.recall.app.data.copyIntoPrivateFile
import androidx.work.*
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.recall.app.RecallApplication
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal suspend fun <T> Task<T>.awaitBackup():T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if(continuation.isActive)continuation.resume(it) }
    addOnFailureListener { if(continuation.isActive)continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
/** How long after the last change the automatic backup waits, so a burst of edits becomes one backup. */
private const val AUTO_BACKUP_DELAY_MS=10_000L
internal class AuthorizationNeeded:Exception()
class RecoveryPassphraseNotConfirmedException : IllegalStateException("Recovery passphrase must be saved and confirmed before the first cloud backup.")
class RecoveryPassphraseUnreadableException(cause: Throwable) : IllegalStateException("Your recovery key cannot be decrypted from Android Keystore. Operation stopped to protect existing backups.", cause)
/** configured is a compatibility alias for connected; there is no recovery setup state. */
data class BackupStatus(val account:String?=null,val lastAt:Long=0,val size:Long=0,val automatic:Boolean=true,
                        val weekly:Boolean=false,val unmetered:Boolean=true,val configured:Boolean=false,val busy:Boolean=false,
                        val message:String="Never backed up",val legacyAvailable:Boolean=false,val migrated:Boolean=false,
                        val isFailed:Boolean=false)

/** One coordinator shared by settings, WorkManager, reset and startup recovery. */
class DriveBackupRepository(private val app:RecallApplication) {
    private val prefs=app.getSharedPreferences("recall_drive_backup",Context.MODE_PRIVATE)
    val lastRestoredBackupId: String? get() = prefs.getString("last_restored_backup_id", null)

    fun markBackupRestored(backupId: String, createdAt: Long, size: Long = 0L) {
        prefs.edit()
            .putString("last_restored_backup_id", backupId)
            .putLong("last_at", createdAt)
            .apply { if (size > 0L) putLong("size", size) }
            .commit()
    }
    private val recoveryPrefs=app.getSharedPreferences("recall_recovery_vault",Context.MODE_PRIVATE)
    private val mutex=Mutex()
    private val secrets=LocalBackupSecrets()
    private val archive=BackupArchive(app)
    /** Which data is already safely backed up; drives the Home backup prompt. */
    internal val tracker=BackupChangeTracker(app)

    init {
        // Migrate legacy stored sealed passphrase to dedicated recovery vault if present
        if (prefs.contains("recovery_passphrase_sealed") && !recoveryPrefs.contains("recovery_passphrase_sealed")) {
            prefs.getString("recovery_passphrase_sealed", null)?.let {
                recoveryPrefs.edit().putString("recovery_passphrase_sealed", it).putBoolean("recovery_passphrase_confirmed", true).apply()
            }
            prefs.edit().remove("recovery_passphrase_sealed").apply()
        }
    }

    sealed interface RecoveryPassphraseState {
        object NotSet : RecoveryPassphraseState
        data class Ready(val passphrase: CharArray) : RecoveryPassphraseState
        data class Unreadable(val cause: Throwable) : RecoveryPassphraseState
    }

    fun hasRecoveryPassphrase(): Boolean = recoveryPrefs.contains("recovery_passphrase_sealed")

    fun isPassphraseConfirmed(): Boolean = recoveryPrefs.getBoolean("recovery_passphrase_confirmed", false)

    fun getRecoveryPassphraseState(): RecoveryPassphraseState {
        val sealed = recoveryPrefs.getString("recovery_passphrase_sealed", null) ?: return RecoveryPassphraseState.NotSet
        return try {
            val bytes = secrets.open(sealed.unb64())
            val str = String(bytes, Charsets.UTF_8)
            bytes.fill(0)
            RecoveryPassphraseState.Ready(str.toCharArray())
        } catch (e: Throwable) {
            RecoveryPassphraseState.Unreadable(e)
        }
    }

    fun getRecoveryPassphrase(): CharArray? {
        return when (val state = getRecoveryPassphraseState()) {
            is RecoveryPassphraseState.Ready -> state.passphrase
            is RecoveryPassphraseState.Unreadable -> throw RecoveryPassphraseUnreadableException(state.cause)
            is RecoveryPassphraseState.NotSet -> null
        }
    }

    fun setRecoveryPassphrase(passphrase: CharArray) {
        val bytes = String(passphrase).toByteArray(Charsets.UTF_8)
        try {
            val sealed = secrets.seal(bytes).b64()
            recoveryPrefs.edit().putString("recovery_passphrase_sealed", sealed).apply()
        } finally {
            bytes.fill(0)
        }
    }

    fun generatePassphrase(): CharArray {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val random = java.security.SecureRandom()
        return CharArray(16) { chars[random.nextInt(chars.length)] }
    }

    fun confirmRecoveryPassphrase(passphrase: CharArray) {
        setRecoveryPassphrase(passphrase)
        recoveryPrefs.edit().putBoolean("recovery_passphrase_confirmed", true).apply()
    }

    fun wipeRecoveryPassphrase() {
        recoveryPrefs.edit().clear().apply()
    }
    /** True only while a backup upload is being prepared/sent (not for restore, listing or connect). */
    val backingUp=MutableStateFlow(false)
    /** Real upload progress 0..1, or null while no measurable progress exists (preparing/encrypting). */
    val progress=MutableStateFlow<Float?>(null)
    private var activeJob:Job?=null
    private var activeToken:String?=null
    fun cancelOperation() { activeJob?.cancel() }
    private val _status=MutableStateFlow(readStatus())
    val status:StateFlow<BackupStatus> = _status
    val maintenance=MutableStateFlow<String?>(null)
    private fun readStatus()=BackupStatus(prefs.getString("account",null),prefs.getLong("last_at",0),prefs.getLong("size",0),
        prefs.getBoolean("automatic",true),prefs.getBoolean("weekly",false),prefs.getBoolean("unmetered",true),prefs.getString("account",null)!=null,
        message=prefs.getString("message","Never backed up") ?: "Never backed up",
        legacyAvailable=prefs.contains("legacy_master") || prefs.contains("master"),migrated=prefs.getInt("encryption_version",0)==2,
        isFailed=prefs.getBoolean("is_failed",false))
    private fun message(text:String) { prefs.edit().putString("message",text).apply();_status.value=readStatus().copy(busy=mutex.isLocked) }
    fun request(account:String?=_status.value.account):AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(
            Scope(DriveBackupClient.SCOPE),
            Scope("https://www.googleapis.com/auth/userinfo.email")
        ))
        .apply {
            if (!account.isNullOrBlank() && account.contains("@")) {
                setAccount(Account(account, "com.google"))
            }
        }.build()
    suspend fun connect(accessToken:String):Unit=operation {
        activeToken=accessToken
        val email=DriveBackupClient(accessToken).account().ifBlank {
            _status.value.account ?: "Connected Google Account"
        }
        if(prefs.getString("account",null)!=email) {
            check(prefs.edit().clear().putString("account",email).commit());tracker.reset()
            BackupWork.schedule(app,false,false,true)
        }
        if(!prefs.contains("automatic"))check(prefs.edit().putBoolean("automatic",true).commit())
        check(prefs.edit().putString("account",email).putString("message","Drive connected").commit());_status.value=readStatus().copy(busy=true)
        refreshAutomaticSchedule()
        if (isPassphraseConfirmed()) {
            nudgeAutoBackup()
        }
    }
    private suspend fun token():String {
        val account=prefs.getString("account",null) ?: throw AuthorizationNeeded()
        val requestAccount = if (account.contains("@")) account else null
        val result=Identity.getAuthorizationClient(app).authorize(request(requestAccount)).awaitBackup()
        if(result.hasResolution())throw AuthorizationNeeded()
        val token=result.accessToken ?: throw AuthorizationNeeded()
        activeToken=token
        val retrieved = DriveBackupClient(token).account()
        if(retrieved.isNotBlank() && account.contains("@") && !retrieved.equals(account, ignoreCase = true)) throw AuthorizationNeeded()
        return token
    }
    fun automatic(enabled:Boolean,weekly:Boolean,unmetered:Boolean) {
        require(!enabled || _status.value.account!=null)
        prefs.edit().putBoolean("automatic",enabled).putBoolean("weekly",weekly).putBoolean("unmetered",unmetered).apply()
        refreshAutomaticSchedule();_status.value=readStatus()
        if(enabled)nudgeAutoBackup()
    }
    // ---- Back up shortly after new data is added ----
    private val autoNudges=MutableSharedFlow<Unit>(extraBufferCapacity=1,onBufferOverflow=BufferOverflow.DROP_OLDEST)
    private var autoWatcher:Job?=null
    /** Asks the watcher to re-check soon (after connecting Drive or switching automatic backup on). */
    fun nudgeAutoBackup() { autoNudges.tryEmit(Unit) }
    /**
     * Watches the backed-up tables and the password vault. A few seconds after something new is saved
     * (or edited) it queues one quiet backup, so data no longer waits for the daily job. Call once at startup.
     * Temporary Snap Text screenshots are never counted by [BackupChangeTracker.measure], so they don't trigger it.
     * Honours the Automatic backup switch and the Wi-Fi only setting, and never runs during first-launch Restore/Start fresh.
     */
    @OptIn(FlowPreview::class)
    fun startAutoBackupOnChange() {
        if(autoWatcher?.isActive==true)return
        autoWatcher=app.appScope.launch {
            try { RecallDataGate.ready.await() } catch(e:Exception) { return@launch }
            merge(
                merge(tracker.changes(),autoNudges).debounce(AUTO_BACKUP_DELAY_MS).map { false },
                // A backup that finished (or failed) while more data arrived: check again, but never loop on failure.
                tracker.state.drop(1).debounce(AUTO_BACKUP_DELAY_MS).map { true },
            ).collect { fromBackupResult ->
                try { backupIfPending(fromBackupResult) } catch(e:CancellationException) { throw e } catch(_:Exception) {}
            }
        }
    }
    private suspend fun backupIfPending(fromBackupResult:Boolean) {
        val s=readStatus()
        if(!s.automatic || s.account==null)return
        if(!isPassphraseConfirmed())return
        val onboarding=app.getSharedPreferences("recall_onboarding",Context.MODE_PRIVATE)
        if(onboarding.getBoolean("initialized",false) && !onboarding.getBoolean("completed",true))return
        if(fromBackupResult && tracker.state.value.failed)return
        if(backingUp.value || mutex.isLocked)return
        if(tracker.measure().total<=0)return
        BackupWork.runAuto(app,s.unmetered)
    }
    /** Default-on never uploads before a fresh install's Restore/Start Fresh decision is complete. */
    fun refreshAutomaticSchedule() {
        val s=readStatus()
        val onboarding=app.getSharedPreferences("recall_onboarding",Context.MODE_PRIVATE)
        val onboardingPending=onboarding.getBoolean("initialized",false) && !onboarding.getBoolean("completed",true)
        BackupWork.schedule(app,s.automatic && s.account!=null && !onboardingPending,s.weekly,s.unmetered)
    }
    private suspend fun <T> operation(block:suspend ()->T):T {
        check(mutex.tryLock()) { "A backup operation is already running" }
        _status.value=readStatus().copy(busy=true)
        activeJob=currentCoroutineContext()[Job]
        try { return withContext(Dispatchers.IO) { RecallDataGate.ready.await();block() } }
        catch(e:Exception) {
            if(e is CancellationException)message("Backup operation cancelled")
            if(e is DriveFailure && e.status==401)activeToken?.let { invalid -> withContext(NonCancellable) {
                runCatching { Identity.getAuthorizationClient(app).clearToken(ClearTokenRequest.builder().setToken(invalid).build()).awaitBackup() }
            } };throw e
        }
        finally { activeToken=null;activeJob=null;maintenance.value=null;progress.value=null;mutex.unlock();_status.value=readStatus() }
    }
    internal suspend fun backups():List<CloudBackup> = operation { DriveBackupClient(token()).list() }
    /** [quiet] keeps the blocking Drive dialog away so a backup started from Home stays on Home. */
    internal suspend fun backup(quiet:Boolean=false):Unit = operation {
        backingUp.value=true
        tracker.beginAttempt()
        try { uploadBackup(quiet) } catch(e:Throwable) { tracker.failAttempt();throw e } finally { backingUp.value=false }
    }
    private suspend fun uploadBackup(quiet:Boolean) {
        val account=prefs.getString("account",null) ?: throw AuthorizationNeeded()
        if (!isPassphraseConfirmed()) throw RecoveryPassphraseNotConfirmedException()
        val passphrase = when (val state = getRecoveryPassphraseState()) {
            is RecoveryPassphraseState.Ready -> state.passphrase
            is RecoveryPassphraseState.Unreadable -> throw RecoveryPassphraseUnreadableException(state.cause)
            is RecoveryPassphraseState.NotSet -> throw RecoveryPassphraseNotConfirmedException()
        }
        val target=File(app.noBackupFilesDir,"backup_work/${UUID.randomUUID()}.rcb")
        target.parentFile?.mkdirs()
        try {
            val drive=DriveBackupClient(token())
            val exportResult = BackupCrypto.passphraseHeaderWithWrap(app, passphrase)
            try {
                if(!quiet)maintenance.value="Preparing encrypted backup…"
                try { archive.export(target, { exportResult.header to exportResult.dataKey }) { message(it);if(!quiet)maintenance.value=it } }
                finally { maintenance.value=null }
                val coroutine=currentCoroutineContext()
                BackupCrypto.verifyPassphraseWithWrap(target, exportResult.wrapKey) { coroutine.ensureActive() }
            } finally {
                exportResult.wrapKey.fill(0)
                exportResult.dataKey.fill(0)
            }
            currentCoroutineContext().ensureActive();message("Uploading…")
            val uploaded=drive.upload(target,::message) { progress.value=it }
            require(prefs.getString("account",null)==account && uploaded.format==BackupCrypto.FORMAT)
            // Upload verifies the complete encrypted package against Drive's size/checksum before
            // old recovery settings are retired or retention may delete an older cloud backup.
            val editor=prefs.edit().putLong("last_at",uploaded.createdAt).putLong("size",uploaded.size)
                .putInt("encryption_version",2).putString("message","Backup complete").putBoolean("is_failed", false)
            prefs.getString("master",null)?.let { editor.putString("legacy_master",it) }
            check(editor.remove("master").remove("recovery").commit())
            // Only now, with the encrypted package verified in Drive, is the data marked backed up.
            tracker.commitAttempt()
            // Retention failures never invalidate the verified new backup or the old ones.
            runCatching { drive.retainThree() }
            runCatching { drive.deleteLegacyEmbeddedBackups() }
        } finally { passphrase.fill('\u0000');target.delete() }
    }
    internal suspend fun prepare(backup:CloudBackup, userPassphrase:CharArray?=null):BackupArchive.Plan {
        var prepared:BackupArchive.Plan?=null
        try { return operation {
            val account=prefs.getString("account",null) ?: throw AuthorizationNeeded()
            maintenance.value="Downloading and validating backup…"
            val target=File(app.noBackupFilesDir,"backup_work/${UUID.randomUUID()}.rcb").apply { parentFile?.mkdirs() }
            var legacyMaster:ByteArray?=null
            try {
                val drive=DriveBackupClient(token());drive.download(backup,target,::message)
                currentCoroutineContext().ensureActive();message("Validating backup…")
                val header = target.inputStream().buffered().use { BackupCrypto.readHeader(it).first }
                val format = header.getInt("formatVersion")
                require(format==backup.format)
                val recoveryMode = if (format == BackupCrypto.FORMAT) header.getString("recoveryMode") else "LEGACY"
                val coroutine=currentCoroutineContext()
                if (recoveryMode == "PASSPHRASE") {
                    // Restoring always asks the person to type the recovery passphrase. It used to fall back to the copy
                    // sealed on this phone, so no prompt ever appeared (and an unreadable sealed copy blocked the restore
                    // with an error instead of asking).
                    val pass = userPassphrase ?: throw DrivePassphraseRequiredException()
                    val wrap = try {
                        BackupCrypto.passphraseWrapKey(header, pass)
                    } catch (e: Exception) {
                        throw WrongBackupPassphrase()
                    }
                    try {
                        archive.prepare(target, wrap, "PASSPHRASE") { coroutine.ensureActive() }.also {
                            it.account = account
                            prepared = it
                            confirmRecoveryPassphrase(pass)
                        }
                    } finally {
                        wrap.fill(0)
                    }
                } else if(format==BackupCrypto.LEGACY_FORMAT) {
                    val sealed=prefs.getString("legacy_master",null) ?: prefs.getString("master",null)
                    ?: throw LegacyBackupUnavailable()
                    legacyMaster=try { secrets.open(sealed.unb64()) } catch(_:Exception) { throw LegacyBackupUnavailable() }
                    archive.prepare(target,legacyMaster) { coroutine.ensureActive() }.also { it.account=account;prepared=it }
                } else {
                    archive.prepare(target, null, "GOOGLE_ACCOUNT") { coroutine.ensureActive() }.also { it.account = account; prepared = it }
                }
            } finally { legacyMaster?.fill(0);target.delete() }
        }
        } catch(e:Exception) { prepared?.close();throw e }
    }
    internal suspend fun restore(plan:BackupArchive.Plan):Unit = try {
        operation {
            // A validated plan is bound to its owning account. Recheck authorization before commit.
            if(plan.account==null || plan.account!=prefs.getString("account",null))throw AuthorizationNeeded()
            token()
            maintenance.value="Restoring validated backup…"
            archive.restore(plan);tracker.markCurrentAsBackedUp();message("Restore complete")
            val restoredBackupId = plan.header.optString("id", "")
            val backupCreatedAt = plan.header.optLong("createdAt", System.currentTimeMillis())
            val backupSize = plan.header.optLong("size", 0L)
            markBackupRestored(restoredBackupId, backupCreatedAt, backupSize)
            check(prefs.edit().putBoolean("is_failed", false).commit())
            getRecoveryPassphrase()?.let { confirmRecoveryPassphrase(it) }
            Unit
        }
    } finally { plan.close() }
    /**
     * Legacy Backup system: writes the same encrypted backup to a file the user chooses, locked with their own password.
     * Shares the Drive coordinator's lock so it can never run at the same time as a Drive backup or restore.
     */
    internal suspend fun exportLegacyFile(destination:android.net.Uri,passphrase:CharArray):Unit=operation {
        val target=File(app.noBackupFilesDir,"backup_work/${UUID.randomUUID()}.rcb").apply { parentFile?.mkdirs() }
        val exportResult = BackupCrypto.passphraseHeaderWithWrap(app, passphrase)
        try {
            maintenance.value="Preparing backup file…"
            archive.export(target,{ exportResult.header to exportResult.dataKey }) { maintenance.value=it }
            val coroutine=currentCoroutineContext()
            maintenance.value="Verifying backup file…"
            BackupCrypto.verifyPassphraseWithWrap(target, exportResult.wrapKey) { coroutine.ensureActive() }
            maintenance.value="Saving file…"
            val output=app.contentResolver.openOutputStream(destination,"wt") ?: throw java.io.IOException("Cannot open destination")
            output.use { out -> target.inputStream().use { it.copyTo(out) };out.flush() }
        } finally {
            exportResult.wrapKey.fill(0)
            exportResult.dataKey.fill(0)
            passphrase.fill('\u0000')
            target.delete()
        }
    }
    /** Legacy Backup system: validates a password-protected backup file completely, then replaces this phone's data with it. */
    internal suspend fun importLegacyFile(source:android.net.Uri,passphrase:CharArray):Unit=operation {
        val temp=File(app.noBackupFilesDir,"backup_work/${UUID.randomUUID()}.rcb").apply { parentFile?.mkdirs() }
        var plan:BackupArchive.Plan?=null
        var wrap:ByteArray?=null
        try {
            maintenance.value="Reading backup file…"
            val input=app.contentResolver.openInputStream(source) ?: throw java.io.IOException("Cannot open file")
            copyIntoPrivateFile(input, temp)
            val header=try { temp.inputStream().buffered().use { BackupCrypto.readHeader(it).first } } catch(_:Exception) { throw NotLegacyBackupFile() }
            if(header.getInt("formatVersion")!=BackupCrypto.FORMAT || header.getString("recoveryMode")!="PASSPHRASE")throw NotLegacyBackupFile()
            maintenance.value="Unlocking and validating…"
            wrap=BackupCrypto.passphraseWrapKey(header,passphrase)
            val coroutine=currentCoroutineContext()
            plan=archive.prepare(temp,wrap,"PASSPHRASE") { coroutine.ensureActive() }
            maintenance.value="Restoring…"
            archive.restore(requireNotNull(plan))
            confirmRecoveryPassphrase(passphrase)
            check(prefs.edit().putBoolean("is_failed", false).commit())
        } finally { wrap?.fill(0);passphrase.fill('\u0000');runCatching { plan?.close() };temp.delete() }
    }
    internal suspend fun deleteCloud():Unit=operation {
        DriveBackupClient(token()).deleteAll();tracker.reset()
        BackupWork.schedule(app,false,false,true)
        check(prefs.edit().remove("last_at").remove("size").remove("last_restored_backup_id").putBoolean("automatic",false).putString("message","Cloud backups deleted").commit())
    }
    internal suspend fun disconnect():Unit=operation {
        val account=prefs.getString("account",null)
        try {
            if(account!=null)Identity.getAuthorizationClient(app).revokeAccess(RevokeAccessRequest.builder()
                .setAccount(Account(account,"com.google")).setScopes(listOf(Scope(DriveBackupClient.SCOPE))).build()).awaitBackup()
        } finally {
            BackupWork.schedule(app,false,false,true);prefs.edit().clear().apply();tracker.reset();message("Drive disconnected")
        }
    }
    /** Local reset never calls any Drive deletion endpoint. Automatic backup is stopped. */
    fun onLocalReset() { BackupWork.schedule(app,false,false,true);prefs.edit().clear().apply();tracker.reset();_status.value=readStatus() }
    suspend fun recoverInterruptedRestore() {
        archive.recover()
        File(app.noBackupFilesDir,"backup_work").deleteRecursively()
        refreshAutomaticSchedule()
    }
    fun reportFailure(error:Throwable) {
        android.util.Log.e("RecallDriveBackup", "Backup operation failed", error)
        // Two backup requests overlapped (for example Back Up Now while an automatic one was starting). The running one finishes; this is not a failed backup.
        if (error is IllegalStateException && error.message == "A backup operation is already running") return
        val root = generateSequence(error) { it.cause }.firstOrNull {
            it is AuthorizationNeeded || it is LegacyBackupUnavailable ||
            it is WrongBackupPassphrase || it is DrivePassphraseRequiredException ||
            it is RecoveryPassphraseNotConfirmedException || it is RecoveryPassphraseUnreadableException ||
            it is com.google.android.gms.common.api.ApiException || it is DriveFailure ||
            it is java.io.IOException || it is SecurityException ||
            it is android.database.sqlite.SQLiteException ||
            it is java.net.UnknownHostException || it is java.net.SocketTimeoutException ||
            it.javaClass.name.contains("GoogleAuth")
        } ?: error
        val failedStep = when {
            _status.value.message.contains("encrypt", ignoreCase = true) -> "while encrypting the backup"
            _status.value.message.contains("upload", ignoreCase = true) -> "while uploading to Google Drive"
            _status.value.message.contains("prepar", ignoreCase = true) -> "while preparing saved data"
            else -> null
        }
        val text = when(root) {
            is AuthorizationNeeded -> "Reconnect Google Drive to continue."
            is WrongBackupPassphrase -> "Incorrect recovery passphrase for this backup."
            is DrivePassphraseRequiredException -> "Recovery passphrase required to restore this backup."
            is RecoveryPassphraseNotConfirmedException -> "Save and confirm your recovery passphrase to enable cloud backups."
            is RecoveryPassphraseUnreadableException -> "Recovery passphrase could not be read securely. Unlock your device and try again."
            is LegacyBackupUnavailable -> "This legacy backup cannot be restored on this installation. Open Recall on the original configured phone and create a new backup; this cloud copy has not been changed."
            is com.google.android.gms.common.api.ApiException -> when(root.statusCode) {
                10 -> "Google Cloud OAuth setup is required for this app's signing certificate."
                16 -> "Google authorization was cancelled."
                7 -> "Network connection interrupted. Please try again."
                else -> "Google authorization needs attention. Reconnect Drive."
            }
            is DriveFailure -> when(root.status) {
                401 -> "Google authorization expired. Reconnect Drive."
                403,429 -> "Drive could not accept this request. Check storage and permissions, then retry."
                else -> "Drive is unavailable. Please try again later."
            }
            is android.database.sqlite.SQLiteFullException -> "Phone storage is full. Free some space, then try the backup again."
            is android.database.sqlite.SQLiteException -> "Recall couldn't read its saved data. Restart Recall and try the backup again."
            is java.net.UnknownHostException -> "No internet connection is available. Connect to the internet and try again."
            is java.net.SocketTimeoutException -> "Google Drive took too long to respond. Check your connection and try again."
            is SecurityException -> "Recall couldn't access a file needed for the backup. Check the file's access and try again."
            is java.io.IOException -> "Connection or storage interrupted. Your previous backup and local data are safe."
            is IllegalArgumentException -> "Some saved data failed a backup safety check. Nothing was uploaded; update Recall and try again."
            is IllegalStateException -> when (root.message) {
                "Vault unavailable" -> "Recall couldn't unlock your password vault for the backup. Unlock your phone, open Recall and try again. Nothing was uploaded and your previous backup is untouched."
                "Recovery required" -> "Recall is finishing a restore recovery. Close and reopen Recall, then try the backup again."
                else -> "Recall couldn't prepare the backup from its current data state" + (root.message?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") + ". Your local data is unchanged; reopen Recall and retry."
            }
            else -> {
                if(root.javaClass.name.contains("GoogleAuth")) "Google authorization needs attention. Reconnect Drive."
                else "Backup failed${failedStep?.let { " $it" } ?: ""} (${root.javaClass.simpleName}). Local data is still on this phone; retry and note this error type if it keeps failing."
            }
        }
        prefs.edit().putBoolean("is_failed", true).apply()
        message(text);tracker.recordFailureReason(text)
    }
}

internal object BackupWork {
    const val MANUAL_NAME="recall_drive_backup_now"
    /** Home "Backup your data now": one-time work survives the app closing and retries with backoff. */
    fun runNow(context:Context) {
        val request=OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setInputData(workDataOf(DriveBackupWorker.KEY_MANUAL to true))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,1,TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniqueWork(MANUAL_NAME,ExistingWorkPolicy.REPLACE,request)
    }
    /** Queued by the change watcher: one quiet backup of whatever is pending. Joins any backup already queued or running. */
    fun runAuto(context:Context,unmeteredOnly:Boolean) {
        val request=OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setInputData(workDataOf(DriveBackupWorker.KEY_AUTO to true))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if(unmeteredOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,1,TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniqueWork(MANUAL_NAME,ExistingWorkPolicy.KEEP,request)
    }
    fun schedule(context:Context,enabled:Boolean,weekly:Boolean,unmetered:Boolean) {
        val manager=WorkManager.getInstance(context)
        if(!enabled) { manager.cancelUniqueWork("recall_drive_backup");return }
        val constraints=Constraints.Builder().setRequiredNetworkType(if(unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresStorageNotLow(true).build()
        manager.enqueueUniquePeriodicWork("recall_drive_backup",ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<DriveBackupWorker>(if(weekly) 7L else 1L,TimeUnit.DAYS)
                .setConstraints(constraints).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.MINUTES).build())
    }
}
class DriveBackupWorker(context:Context,parameters:WorkerParameters):CoroutineWorker(context,parameters) {
    companion object { const val KEY_MANUAL="manual";const val KEY_AUTO="auto" }
    private fun foreground():ForegroundInfo {
        val manager=applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.createNotificationChannel(android.app.NotificationChannel("recall_drive_backup","Recall backup",android.app.NotificationManager.IMPORTANCE_LOW))
        val notification=androidx.core.app.NotificationCompat.Builder(applicationContext,"recall_drive_backup")
            .setSmallIcon(com.recall.app.R.drawable.ic_tile_remember).setContentTitle("Recall encrypted backup")
            .setContentText("Preparing or uploading your private backup").setOngoing(true).setProgress(0,0,true)
            .addAction(0,"Cancel",WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)).build()
        return if(android.os.Build.VERSION.SDK_INT>=29)ForegroundInfo(7193,notification,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(7193,notification)
    }
    override suspend fun doWork():Result {
        val app=applicationContext as RecallApplication;val repo=app.backupRepository
        val manual=inputData.getBoolean(KEY_MANUAL,false)
        val auto=inputData.getBoolean(KEY_AUTO,false)
        if(repo.status.value.account==null || (!manual && !repo.status.value.automatic))return Result.success()
        if(repo.status.value.busy)return Result.retry()
        // Change-triggered backups stay silent (no "backup in progress" notification each time something is saved).
        return try { if(!auto)setForeground(foreground());repo.backup(quiet=manual||auto);Result.success() }
        catch(e:CancellationException) { throw e }
        catch(e:Exception) {
            if (e is RecoveryPassphraseUnreadableException) {
                val km = applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
                if (km?.isDeviceLocked == true) return Result.retry()
            }
            repo.reportFailure(e)
            if(e is AuthorizationNeeded || e is RecoveryPassphraseNotConfirmedException || e is RecoveryPassphraseUnreadableException || (e is DriveFailure && e.status in listOf(401,403))) Result.failure()
            else if(runAttemptCount<3) Result.retry() else Result.failure()
        }
    }
}
