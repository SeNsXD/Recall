package com.recall.app

import android.app.Application
import com.recall.app.data.DataResetRepository
import com.recall.app.data.DropExpiry
import com.recall.app.data.DropFileStore
import com.recall.app.data.DropRepository
import com.recall.app.data.MemoryRepository
import com.recall.app.data.PermanentFileStore
import com.recall.app.data.FileRepository
import com.recall.app.data.KnowledgeRepository
import com.recall.app.data.KnowledgeFileStore
import com.recall.app.data.OcrEngine
import com.recall.app.data.RecallSearch
import com.recall.app.data.ReminderRepository
import com.recall.app.data.ReplayRepository
import com.recall.app.data.ThingPhotoStore
import com.recall.app.data.ThingRepository
import com.recall.app.data.ThingPinRepository
import com.recall.app.data.LibraryCardStateRepository
import com.recall.app.data.PasswordVaultRepository
import com.recall.app.data.CustomLibraryRepository
import com.recall.app.data.DocumentIndexer
import com.recall.app.data.RecordLinkRepository
import com.recall.app.data.SharedVaultRepository
import com.recall.app.data.ViewModePreferences
import com.recall.app.data.local.RecallDatabase
import com.recall.app.drop.DropCleanupScheduler
import com.recall.app.reminders.ReminderNotifications
import com.recall.app.reminders.ReminderScheduler
import com.recall.app.screenshots.ScreenshotObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

/** Owns the database and repositories. Deliberately simple manual wiring; no DI framework. */
class RecallApplication : Application() {
    private var screenshotObserver: ScreenshotObserver? = null
    fun ensureScreenshotObserver() {
        if (screenshotObserver == null) screenshotObserver = ScreenshotObserver(this)
        screenshotObserver?.startIfEnabled()
    }
    fun stopScreenshotObserver() {
        screenshotObserver?.stop()
        screenshotObserver = null
    }
    val database by lazy { RecallDatabase.create(this) }
    val backupRepository by lazy { com.recall.app.backup.DriveBackupRepository(this) }
    val binRepository by lazy {
        com.recall.app.data.BinRepository(this, database).also { repository ->
            repository.onFileRestored = { fileId ->
                appScope.launch {
                    try {
                        val item = database.fileDao().get(fileId) ?: return@launch
                        val file = permanentFileStore.file(item.filePath)
                        if (file.isFile) documentIndexer.indexFile(fileId, file, item.mimeType, item.displayName)
                    } catch (_: Exception) {}
                }
            }
        }
    }
    val claudeAccountPreferences by lazy { com.recall.app.data.ClaudeAccountPreferences(this) }
    val subscriptionAlertPreferences by lazy { com.recall.app.data.SubscriptionAlertPreferences(this) }
    val temporaryClickPreferences by lazy { com.recall.app.data.TemporaryClickPreferences(this) }
    val viewModePreferences by lazy { com.recall.app.data.ViewModePreferences(this) }
    val cardActionPreferences by lazy { com.recall.app.data.CardActionPreferences(this) }
    val homeCardPreferences by lazy { com.recall.app.data.HomeCardPreferences(this) }
    val socialLinks by lazy { com.recall.app.data.SocialLinksRepository(this) }
    val customDaysRepository by lazy { com.recall.app.data.CustomDaysRepository(this) }
    val profilePreferences by lazy { com.recall.app.data.ProfilePreferences(this) }
    val echoMemoryStore by lazy { com.recall.app.data.EchoMemoryStore(this) }
    val appLockPreferences by lazy { com.recall.app.data.AppLockPreferences(this) }
    val appThemePreferences by lazy { com.recall.app.data.AppThemePreferences(this) }
    val protectedSessionManager by lazy { com.recall.app.data.ProtectedSessionManager() }
    val backupReady = kotlinx.coroutines.flow.MutableStateFlow(false)
    val backupRecoveryFailed = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Shared with broadcast receivers so they can finish their work after onReceive returns. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val askMessageDao by lazy { database.askMessageDao() }
    val memoryRepository by lazy { MemoryRepository(database, database.memoryDao(), database.replayDao(), thingPhotoStore, binRepository, onCreated = { id -> archiveRepository.restore("memory-$id") }) }
    /** One shared instance so imports and the bulk reset use the same lock. */
    private val thingPhotoStore by lazy { ThingPhotoStore(this) }
    private val reminderScheduler by lazy { ReminderScheduler(this) }
    val thingRepository by lazy {
        // Sticky note pictures live in the same private photo folder, so the orphan sweep must keep them.
        ThingRepository(database, database.thingDao(), database.replayDao(), thingPhotoStore, binRepository) { database.memoryDao().imagePaths() + binRepository.retainedFilePaths().filter { it.startsWith("thing_photos/") } }
    }
    val thingPinRepository by lazy { ThingPinRepository(this) }
    val libraryCardStateRepository by lazy { LibraryCardStateRepository(this) }
    val archiveRepository by lazy { com.recall.app.data.ArchiveRepository(this) }
    val passwordVaultRepository by lazy { PasswordVaultRepository(this) }
    val customLibraryRepository by lazy {
        CustomLibraryRepository(database, database.customLibraryDao(), PermanentFileStore(this, "custom_library"), libraryCardStateRepository)
    }
    val reminderRepository by lazy {
        ReminderRepository(this, database, database.reminderDao(), database.replayDao(), reminderScheduler)
    }
    private val dropFileStore by lazy { DropFileStore(this) }
    private val permanentFileStore by lazy { PermanentFileStore(this) }
    private val knowledgeFileStore by lazy { KnowledgeFileStore(this) }
    val fileRepository by lazy {
        FileRepository(database.fileDao(), database.fileFolderDao(), permanentFileStore, binRepository).also { repo ->
            repo.onFileImported = { fileId, file, mime, name ->
                appScope.launch {
                    try { documentIndexer.indexFile(fileId, file, mime, name) } catch (_: Exception) {}
                }
            }
            repo.onFileAdded = { fileId, name ->
                appScope.launch {
                    try { database.replayDao().insert(com.recall.app.data.local.replayEvent(com.recall.app.data.local.ReplayEventType.FILE_CREATED, fileId, name, null, System.currentTimeMillis())) } catch (_: Exception) {}
                }
            }
            repo.onFileDeleted = { fileId ->
                appScope.launch {
                    try { documentIndexer.removeForFile(fileId) } catch (_: Exception) {}
                }
            }
        }
    }
    val ocrEngine by lazy { OcrEngine(this) }
    val knowledgeRepository by lazy {
        KnowledgeRepository(
            dao = database.knowledgeDao(),
            store = knowledgeFileStore,
            ocr = ocrEngine,
            bin = binRepository,
            defaultRetentionMs = { temporaryClickPreferences.hours.value * DropExpiry.HOUR_MS },
        ).also { repo ->
            repo.onSubscriptionChanged = { id, deleted ->
                appScope.launch {
                    try {
                        if (deleted) com.recall.app.reminders.SubscriptionAlerts.cancel(this@RecallApplication, id)
                        else com.recall.app.reminders.SubscriptionAlerts.refresh(this@RecallApplication, id)
                    } catch (_: Exception) {}
                }
            }
            repo.onItemAdded = { id, type, title, amount ->
                // Screenshots are skipped: they arrive automatically and would flood the Timeline.
                if (type != com.recall.app.data.local.KnowledgeType.SCREENSHOT.name) appScope.launch {
                    try { database.replayDao().insert(com.recall.app.data.local.replayEvent(com.recall.app.data.local.ReplayEventType.KNOWLEDGE_CREATED, id, title, com.recall.app.data.local.knowledgeReplayDetails(type, amount), System.currentTimeMillis())) } catch (_: Exception) {}
                }
            }
            binRepository.onKnowledgeChanged = { id, type, deleted ->
                if (type == com.recall.app.data.local.KnowledgeType.SUBSCRIPTION.name || type == com.recall.app.data.local.KnowledgeType.WARRANTY.name) repo.onSubscriptionChanged?.invoke(id, deleted)
            }
        }
    }
    val sharedVaultRepository by lazy {
        SharedVaultRepository(this, fileRepository, knowledgeRepository, passwordVaultRepository, memoryRepository, ocrEngine)
    }
    val dropRepository by lazy {
        DropRepository(
            db = database,
            dao = database.dropDao(),
            replay = database.replayDao(),
            store = dropFileStore,
            fileDao = database.fileDao(),
            permanentStore = permanentFileStore,
            defaultRetentionMs = { temporaryClickPreferences.hours.value * DropExpiry.HOUR_MS },
        )
    }
    val dataResetRepository by lazy {
        DataResetRepository(
            this, database, database.memoryDao(), database.thingDao(), database.reminderDao(),
            database.replayDao(), reminderScheduler, thingPhotoStore, reminderRepository,
            database.dropDao(), dropFileStore, database.fileDao(), permanentFileStore, database.knowledgeDao(), knowledgeFileStore, passwordVaultRepository, customLibraryRepository,
        )
    }
    val replayRepository by lazy {
        ReplayRepository(database.replayDao(), database.memoryDao(), database.thingDao(), database.reminderDao())
    }
    val recordLinkRepository by lazy {
        RecordLinkRepository(database.recordLinkDao(), memoryRepository, thingRepository, fileRepository, knowledgeRepository)
    }
    val documentIndexer by lazy {
        DocumentIndexer(this, database.documentIndexDao(), OcrEngine(this))
    }
    val smartNotesRepository by lazy {
        com.recall.app.data.SmartNotesRepository(this, database, bin = binRepository)
    }
    val recallSearch by lazy { RecallSearch(memoryRepository, thingRepository, reminderRepository, fileRepository, knowledgeRepository, archiveRepository) }

    private companion object {
        const val HOUSEKEEPING_DELAY_MS = 8_000L
    }

    override fun onCreate() {
        super.onCreate()
        // Keep RemoteViews widgets in step with the selected app accent, including after a process restart.
        appScope.launch {
            appThemePreferences.currentTheme.collect {
                com.recall.app.widget.QuickActionsWidget.refresh(this@RecallApplication)
                com.recall.app.widget.StickyNoteWidget.refresh(this@RecallApplication)
            }
        }
        appScope.launch {
            memoryRepository.observeRecent(1).collect {
                com.recall.app.widget.StickyNoteWidget.refresh(this@RecallApplication)
            }
        }
        appScope.launch {
            runCatching { com.recall.app.shortcut.RecallShortcuts.sync(this@RecallApplication) }
        }
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            android.util.Log.e("RecallCrash", "Uncaught exception in thread ${thread.name}", throwable)
            runCatching {
                val file = java.io.File(filesDir, "crash_log.txt")
                file.writeText("${java.util.Date()}\nThread: ${thread.name}\n${throwable.stackTraceToString()}\n")
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
        // Warm the colour of the next sticky note so the note-entry box is right on its first frame.
        appScope.launch { runCatching { com.recall.app.ui.components.StickyToneCache.nextNoteId = memoryRepository.nextId() } }
        appScope.launch {
            try {
                backupRepository.recoverInterruptedRestore()
                com.recall.app.backup.RecallDataGate.ready.complete(Unit)
                backupReady.value=true
                runCatching { sharedVaultRepository.ensureFolder() }
                runCatching { sharedVaultRepository.migrateStagedItemsToDocuments() }
                runCatching { backupRepository.startAutoBackupOnChange() } // must never block data access
            } catch (_: Exception) {
                // Keep writes blocked if recovery cannot safely complete.
                backupRecoveryFailed.value=true
                com.recall.app.backup.RecallDataGate.freeze()
                com.recall.app.backup.RecallDataGate.ready.completeExceptionally(IllegalStateException("Restore recovery required"))
            }
        }
        runCatching { ReminderNotifications.ensureChannel(this) }
        runCatching { com.recall.app.reminders.SubscriptionAlerts.ensureChannel(this) }
        runCatching { com.recall.app.screenshots.ScreenshotSyncWorker.ensureEnabled(this) }
        runCatching { ensureScreenshotObserver() }
        runCatching { com.recall.app.util.SensitiveClipboardHelper.migrateLegacyStorage(this) }
        // Remove photo files left behind by a crash mid-edit. Failure here is harmless.
        // Waits until Today is on screen: it used to start with the process and compete with the first composition.
        appScope.launch {
            try {
                kotlinx.coroutines.delay(HOUSEKEEPING_DELAY_MS)
                thingRepository.cleanUpOrphanPhotos()
                thingRepository.cleanUpStaleCaptures()
                com.recall.app.data.TemporaryCaptureStore(this@RecallApplication).cleanupStale()
                dropRepository.cleanupExpired() // expired items + orphan sweep, same code as the worker
                fileRepository.cleanup()
                knowledgeRepository.cleanupExpired()
                binRepository.cleanupExpired()
                val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
                listOf("camera", "shared", "recordings").forEach { sub ->
                    java.io.File(cacheDir, sub).listFiles()?.forEach { f ->
                        if (f.isFile && f.lastModified() < cutoff) {
                            runCatching { f.delete() }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        DropCleanupScheduler.schedule(this)
        appScope.launch { try { customLibraryRepository.cleanup(); customLibraryRepository.ensureYourCards() } catch (_: Exception) {} }
        // Alarms can be lost (force stop, update, reboot while Recall wasn't running). Room is the
        // source of truth, so re-arm anything enabled and still in the future. Idempotent.
        appScope.launch {
            try {
                reminderRepository.cleanupExpired()
                // Warranty alerts used to be saved as ordinary reminders; they are automatic now, so those copies go.
                reminderRepository.removeAutoWarrantyReminders()
                com.recall.app.reminders.AlarmReconciler.rescheduleAll(this@RecallApplication)
            } catch (_: Exception) {
            }
        }
    }
}
