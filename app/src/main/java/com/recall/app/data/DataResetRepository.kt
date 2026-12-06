package com.recall.app.data

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.room.withTransaction
import com.recall.app.data.local.DropDao
import com.recall.app.data.local.MemoryDao
import com.recall.app.data.local.RecallDatabase
import com.recall.app.data.local.ReminderDao
import com.recall.app.data.local.ReplayDao
import com.recall.app.data.local.ThingDao
import com.recall.app.data.local.FileDao
import com.recall.app.data.local.KnowledgeDao
import com.recall.app.reminders.ReminderScheduler
import com.recall.app.reminders.ReminderSnooze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

sealed interface ResetResult {
    /** Everything was removed. */
    data object Success : ResetResult

    /** Database cleared (Drop included), but some files couldn't be removed (swept at next app start). */
    data object PhotosIncomplete : ResetResult

    /** Recall data was cleared, but Echo's separate preference memory could not be removed. */
    data object EchoMemoryIncomplete : ResetResult

    /** Both Echo memory and some file cleanup failed after the database commit. */
    data object CleanupIncomplete : ResetResult

    /** Nothing was deleted (the database clear failed and was rolled back). */
    data object Failed : ResetResult

    /** Another reset is already running. */
    data object AlreadyRunning : ResetResult
}

/**
 * "Delete all Recall data". Order, chosen so no failure can leave a surviving reminder that is
 * silently dead or a reminder that fires after its data is gone:
 *
 *  1. Read all reminder ids (nothing changed yet; failure here = Failed).
 *  2. Cancel each alarm with [ReminderScheduler.cancel] (same PendingIntent identity as Feature #6).
 *     Per-id failures are ignored: the alarm receiver ignores ids that no longer exist in Room.
 *  3. ONE Room transaction clears reminders, replay_events, things, memories. If it fails it rolls
 *     back completely, and the alarms from step 2 are re-armed from Room, so nothing is half-done.
 *  4. Only after the commit: delete photo and Drop files (they are no longer referenced, so a failure here
 *     can't leave Room pointing at missing files) and cancel shown notifications.
 *
 * recall.db itself, its schema, migrations, the notification channel and Android settings are untouched.
 * Runs non-cancellably so leaving the screen can't abandon it midway; one reset at a time.
 */
class DataResetRepository(
    private val context: Context,
    private val db: RecallDatabase,
    private val memories: MemoryDao,
    private val things: ThingDao,
    private val reminderDao: ReminderDao,
    private val replay: ReplayDao,
    private val scheduler: ReminderScheduler,
    private val photos: ThingPhotoStore,
    private val reminders: ReminderRepository,
    private val drops: DropDao,
    private val dropStore: DropFileStore,
    private val files: FileDao,
    private val fileStore: PermanentFileStore,
    private val knowledge: KnowledgeDao,
    private val knowledgeStore: KnowledgeFileStore,
    private val passwordVault: PasswordVaultRepository,
    private val customLibrary: CustomLibraryRepository,
) {
    private val running = Mutex()

    suspend fun deleteAll(wipeRecoveryPassphrase: Boolean = false): ResetResult = com.recall.app.backup.RecallDataGate.access {
        if (!running.tryLock()) return@access ResetResult.AlreadyRunning
        try {
            // Held so an import in flight can't insert a Drop row after the clear.
            return@access withContext(NonCancellable + Dispatchers.IO) { dropStore.exclusive { customLibrary.exclusive { run(wipeRecoveryPassphrase) } } }
        } finally {
            running.unlock()
        }
    }

    private suspend fun run(wipeRecoveryPassphrase: Boolean): ResetResult {
        val ids = try {
            reminderDao.allIds()
        } catch (_: Exception) {
            return ResetResult.Failed
        }
        for (id in ids) {
            try {
                scheduler.cancel(id)
                scheduler.cancelSnooze(id)
            } catch (_: Exception) {
            }
        }

        try {
            db.withTransaction {
                db.askMessageDao().deleteAll()
                db.binDao().deleteAll()
                reminderDao.deleteAll()
                replay.deleteAll() // direct clear: no per-item "Deleted" events
                things.deleteAll()
                memories.deleteAll()
                drops.deleteAll()
                files.deleteAll()
                db.fileFolderDao().deleteAll()
                knowledge.deleteAll()
                db.customLibraryDao().deleteAllCustomCards()
                db.screenshotHashDao().deleteAll()
                val sql = db.openHelper.writableDatabase
                sql.execSQL("DELETE FROM `record_links`")
                sql.execSQL("DELETE FROM `document_index`")
                sql.execSQL("DELETE FROM `smart_note_versions`")
            }
        } catch (_: Exception) {
            // Rolled back: the data still exists, so put its alarms back.
            try {
                reminders.rescheduleAll()
                ReminderSnooze.rescheduleAll(context)
            } catch (_: Exception) {
            }
            return ResetResult.Failed
        }

        // Keep category preferences, but discard item and folder lock/pin keys for the cleared Library.
        (context.applicationContext as? com.recall.app.RecallApplication)?.libraryCardStateRepository?.prune(emptySet())

        // The data deletion committed; snoozes are no longer associated with a reminder.
        ReminderSnooze.cancelAll(context)

        // Stop local automatic backup; never delete the user's disaster-recovery copy in Drive.
        (context.applicationContext as? com.recall.app.RecallApplication)?.backupRepository?.onLocalReset()
        if (wipeRecoveryPassphrase) {
            (context.applicationContext as? com.recall.app.RecallApplication)?.backupRepository?.wipeRecoveryPassphrase()
        }
        (context.applicationContext as? com.recall.app.RecallApplication)?.profilePreferences?.clear()
        val echoMemoryOk = runCatching {
            (context.applicationContext as? com.recall.app.RecallApplication)?.echoMemoryStore?.clear() ?: true
        }.getOrDefault(false)
        listOf(
            "recall_card_order",
            "recall_archive",
            "recall_shared_vault",
            "recall_view_modes",
            "recall_home_pins",
            "vault_ui",
            "reminder_schedule_prefs",
            "custom_days_prefs",
            "recall_socials",
            "recall_casper",
            "recall_app_theme"
        ).forEach { prefName ->
            runCatching { context.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().commit() }
        }
        runCatching {
            val app = context.applicationContext as? com.recall.app.RecallApplication
            if (app != null) {
                app.archiveRepository.reloadAfterRestore()
                app.libraryCardStateRepository.reloadAfterRestore()
                app.thingPinRepository.reloadAfterRestore()
                app.customDaysRepository.reloadAfterRestore()
                app.cardActionPreferences.reloadAfterRestore()
                app.homeCardPreferences.reloadAfterRestore()
                app.socialLinks.reloadAfterRestore()
                app.temporaryClickPreferences.reloadAfterRestore()
                app.claudeAccountPreferences.reloadAfterRestore()
                app.echoMemoryStore.reloadAfterRestore()
                app.appThemePreferences.reloadAfterRestore()
                com.recall.app.floating.CasperPreferences(app).refresh()
                com.recall.app.floating.CasperService.notifyPrefsChanged(app)
            }
        }
        // Committed. From here on the data is gone; the rest is cleanup.
        val photosOk = try {
            photos.deleteAll()
        } catch (_: Exception) {
            false
        }
        val dropOk = try {
            dropStore.deleteAllFiles()
        } catch (_: Exception) {
            false
        }
        val filesOk = try { fileStore.deleteAll() } catch (_: Exception) { false }
        val knowledgeOk = try { knowledgeStore.deleteAll() } catch (_: Exception) { false }
        val passwordsOk = try { passwordVault.deleteAll() } catch (_: Exception) { false }
        val customOk = try { customLibrary.cleanupAfterReset() } catch (_: Exception) { false }
        val captureOk = try { TemporaryCaptureStore(context).clear() } catch(_:Exception) { false }
        val filesComplete = captureOk && photosOk && dropOk && filesOk && knowledgeOk && passwordsOk && customOk
        val complete = echoMemoryOk && filesComplete
        try {
            // Only reminder notifications exist in Recall. The channel itself is not touched.
            NotificationManagerCompat.from(context).cancelAll()
        } catch (_: Exception) {
        }
        return when {
            complete -> ResetResult.Success
            !echoMemoryOk && !filesComplete -> ResetResult.CleanupIncomplete
            !echoMemoryOk -> ResetResult.EchoMemoryIncomplete
            else -> ResetResult.PhotosIncomplete
        }
    }
}
