package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.recall.app.RecallApplication
import com.recall.app.backup.BackupWork
import com.recall.app.backup.PendingChanges
import com.recall.app.backup.RecallDataGate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SyncMode { Synced, NotSynced, Syncing, Failed, NotConnected }

/** What the Home "sync" chip shows. A null state means "not measured yet": the chip stays hidden. */
data class SyncStatusState(
    val mode: SyncMode,
    val pendingItems: Int = 0,
    /** Real upload progress 0..1; null while preparing or when the size isn't known. */
    val fraction: Float? = null,
    /** Queued but not started yet, usually waiting for a connection. */
    val waiting: Boolean = false,
)

/**
 * Drives the sync chip at the top of Home. Like [BackupPromptViewModel] it only reads and starts the
 * existing Drive backup (same tracker, same [BackupWork]); it never marks anything as backed up itself.
 * Unlike the prompt card, any pending change counts as "not synced" (no item threshold).
 */
class BackupSyncViewModel(app: Application) : AndroidViewModel(app) {
    private val application = app as RecallApplication
    private val repo = application.backupRepository
    private val tracker = repo.tracker

    private data class Measured(val changes: PendingChanges)
    private data class Queue(val starting: Boolean, val running: Boolean, val waiting: Boolean)
    private data class Repo(val account: String?, val backingUp: Boolean, val fraction: Float?)

    /** Bridges the gap between the tap and WorkManager reporting the new work. */
    private val starting = MutableStateFlow(false)

    @OptIn(kotlinx.coroutines.FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val measured: Flow<Measured?> = merge(
        tracker.changes().debounce(300),
        tracker.state.map { },
        flow { while (true) { emit(Unit); delay(60_000) } },
    ).conflate().mapLatest<Unit, Measured?> {
        val changes = tracker.measure()
        // While startup recovery/restore holds the data gate shut the count is meaningless: stay hidden.
        if (!RecallDataGate.ready.isCompleted || RecallDataGate.ready.isCancelled) null else Measured(changes)
    }

    private val queue: Flow<Queue> = combine(
        WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(BackupWork.MANUAL_NAME), starting,
    ) { infos, tapped ->
        Queue(
            starting = tapped,
            running = infos.any { it.state == WorkInfo.State.RUNNING },
            waiting = infos.any { it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount == 0 },
        )
    }

    private val repoState: Flow<Repo> = combine(repo.status, repo.backingUp, repo.progress) { status, backingUp, fraction ->
        Repo(status.account, backingUp, fraction)
    }

    val state: StateFlow<SyncStatusState?> = combine(measured, repoState, tracker.state, queue) { m, r, t, q ->
        // No Google account connected: there is nothing to sync, so the chip stays hidden.
        if (r.account == null) return@combine null
        if (m == null) return@combine null
        val total = m.changes.total
        val failed = t.failed || (t.attemptOpen && !r.backingUp)
        when {
            r.backingUp -> SyncStatusState(SyncMode.Syncing, total, r.fraction)
            q.starting || q.running -> SyncStatusState(SyncMode.Syncing, total)
            q.waiting -> SyncStatusState(SyncMode.Syncing, total, waiting = true)
            failed && total > 0 -> SyncStatusState(SyncMode.Failed, total)
            total > 0 -> SyncStatusState(SyncMode.NotSynced, total)
            else -> SyncStatusState(SyncMode.Synced)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** True when the recovery passphrase still needs to be saved/confirmed before Drive backup can run. */
    fun needsSetup(): Boolean = repo.status.value.account == null || !repo.isPassphraseConfirmed()

    /**
     * Starts the normal manual Drive backup in place.
     * Returns false when Drive setup / passphrase confirmation is required so the caller can open DriveBackupScreen.
     */
    fun startBackup(): Boolean {
        val mode = state.value?.mode
        if (mode == SyncMode.Syncing || mode == SyncMode.NotConnected) return true
        if (needsSetup()) return false
        starting.value = true
        BackupWork.runNow(application)
        viewModelScope.launch { delay(2_500); starting.value = false }
        return true
    }
}
