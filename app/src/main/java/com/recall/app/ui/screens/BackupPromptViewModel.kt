package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.recall.app.RecallApplication
import com.recall.app.backup.BackupReminderPolicy
import com.recall.app.backup.BackupWork
import com.recall.app.backup.PendingChanges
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

enum class BackupPromptMode { Prompt, Retry, Running }

/** What the Home backup card shows. A null state means "nothing to show": all current data is backed up. */
data class BackupPromptState(
    val mode: BackupPromptMode,
    val pendingItems: Int,
    /** Real upload progress 0..1; null while preparing/encrypting (shown as an indeterminate bar). */
    val fraction: Float? = null,
    /** Queued but not started yet, usually waiting for a connection. */
    val waiting: Boolean = false,
    val failure: String? = null,
)

/**
 * Drives the Home "Backup your data now" card. It reuses the existing Drive backup repository and
 * only reads/starts it; it never marks anything as backed up itself.
 */
class BackupPromptViewModel(app: Application) : AndroidViewModel(app) {
    private val application = app as RecallApplication
    private val repo = application.backupRepository
    private val tracker = repo.tracker

    private data class Measured(val changes: PendingChanges, val at: Long)
    private data class Queue(val starting: Boolean, val running: Boolean, val waiting: Boolean)
    private data class Repo(val account: String?, val backingUp: Boolean, val fraction: Float?)

    /** Bridges the gap between the tap and WorkManager reporting the new work. */
    private val starting = MutableStateFlow(false)

    @OptIn(kotlinx.coroutines.FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val measured: Flow<Measured?> = merge(
        tracker.changes().debounce(300),          // data changed
        tracker.state.map { },                    // a backup attempt started, finished or failed: re-measure immediately
        flow { while (true) { emit(Unit); delay(60_000) } }, // lets the "stale backup" rule trigger without any data change
    ).conflate().mapLatest<Unit, Measured?> { Measured(tracker.measure(), System.currentTimeMillis()) }

    private val queue: Flow<Queue> = combine(
        WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(BackupWork.MANUAL_NAME), starting,
    ) { infos, tapped ->
        Queue(
            starting = tapped,
            running = infos.any { it.state == WorkInfo.State.RUNNING },
            // Enqueued for the first time (e.g. no network yet); a retry after failure is shown as a failure instead.
            waiting = infos.any { it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount == 0 },
        )
    }

    private val repoState: Flow<Repo> = combine(repo.status, repo.backingUp, repo.progress) { status, backingUp, fraction ->
        Repo(status.account, backingUp, fraction)
    }

    val state: StateFlow<BackupPromptState?> = combine(measured, repoState, tracker.state, queue) { m, r, t, q ->
        if (m == null || r.account == null) return@combine null
        val total = m.changes.total
        val failed = t.failed || (t.attemptOpen && !r.backingUp)
        when {
            r.backingUp -> BackupPromptState(BackupPromptMode.Running, total, r.fraction)
            q.starting || q.running -> BackupPromptState(BackupPromptMode.Running, total)
            q.waiting -> BackupPromptState(BackupPromptMode.Running, total, waiting = true)
            // A failed or interrupted backup keeps the prompt visible while anything is unbacked.
            failed && total > 0 -> BackupPromptState(BackupPromptMode.Retry, total, failure = t.failureReason)
            BackupReminderPolicy.shouldPrompt(m.changes, t.lastSuccessAt, m.at) -> BackupPromptState(BackupPromptMode.Prompt, total)
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun startBackup() {
        if (state.value?.mode == BackupPromptMode.Running) return
        starting.value = true
        BackupWork.runNow(application)
        viewModelScope.launch { delay(2_500); starting.value = false }
    }
}
