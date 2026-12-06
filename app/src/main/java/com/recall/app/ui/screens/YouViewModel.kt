package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.RecallStorage
import com.recall.app.data.ResetResult
import com.recall.app.data.StorageBreakdown
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class YouViewModel(app: Application) : AndroidViewModel(app) {
    private val storageMeter = RecallStorage(app)

    /** Enabled reminders still in the future, from Room. Null until first loaded. */
    val activeReminders: StateFlow<Int?> = (app as RecallApplication).reminderRepository.observeAll()
        .map { list ->
            val now = System.currentTimeMillis()
            list.count { it.enabled && it.scheduledAt > now }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _storage = MutableStateFlow<StorageBreakdown?>(null)
    val storage: StateFlow<StorageBreakdown?> = _storage

    private val resetRepo = (app as RecallApplication).dataResetRepository

    private val _resetting = MutableStateFlow(false)
    val resetting: StateFlow<Boolean> = _resetting

    /** One-shot result text for the screen to show, then [consumeMessage]. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun consumeMessage() {
        _message.value = null
    }

    /** Runs the bulk reset once at a time. The success text is only set after it truly finished. */
    fun deleteAllData(wipeRecoveryPassphrase: Boolean = false) {
        if (_resetting.value) return
        _resetting.value = true
        viewModelScope.launch {
            try {
                when (resetRepo.deleteAll(wipeRecoveryPassphrase)) {
                    ResetResult.Success -> _message.value = "Recall data deleted"
                    ResetResult.PhotosIncomplete ->
                        _message.value = "Recall data deleted, but some files couldn't be removed"
                    ResetResult.EchoMemoryIncomplete ->
                        _message.value = "Recall data deleted, but Echo memories couldn't be cleared. Review Echo memory."
                    ResetResult.CleanupIncomplete ->
                        _message.value = "Recall data deleted, but Echo memory and some files couldn't be cleared. Review Echo memory and reopen Recall."
                    ResetResult.Failed -> _message.value = "Couldn't delete your data. Nothing was changed."
                    ResetResult.AlreadyRunning -> Unit
                }
            } finally {
                _resetting.value = false
                refreshStorage()
            }
        }
    }

    private var job: Job? = null

    /** Re-measures off the main thread. Called when the You screen resumes. */
    fun refreshStorage() {
        job?.cancel()
        job = viewModelScope.launch {
            try {
                _storage.value = storageMeter.measure()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
}
