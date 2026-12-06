package com.recall.app.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.ReminderInPastException
import com.recall.app.data.local.ReminderEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [loaded] stays false until Room has answered, so the empty state never flashes. */
data class RemindersUiState(
    val loaded: Boolean = false,
    val items: List<ReminderEntity> = emptyList(),
    /** Reminders that already fired (past and switched off), newest first. Removed automatically after 24 h. */
    val completed: List<ReminderEntity> = emptyList(),
)

class RemindersViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as RecallApplication).reminderRepository

    /** Upcoming reminders first (nearest first), then past ones (most recent first). */
    val state: StateFlow<RemindersUiState> = repo.observeAll()
        .map { all ->
            val now = System.currentTimeMillis()
            val (upcoming, past) = all.partition { it.scheduledAt > now }
            // Past + still armed = missed (stays in the main list); past + switched off = completed.
            val (missed, done) = past.partition { it.enabled }
            RemindersUiState(loaded = true, items = upcoming + missed.asReversed(), completed = done.sortedByDescending { it.scheduledAt })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemindersUiState())

    /**
     * Switch on a row. The switch itself is driven by the database, so a refused change simply
     * leaves it where it was. [onNeedsNewTime] is called when turning on a reminder whose time has
     * already passed; the caller sends the user to edit it.
     */
    fun setEnabled(reminder: ReminderEntity, enabled: Boolean, onNeedsNewTime: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                repo.setEnabled(reminder.id, enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ReminderInPastException) {
                onNeedsNewTime()
            } catch (e: Exception) {
                onError("Couldn't change this reminder. Please try again.")
            }
        }
    }

    /** Swipe-to-remove in the Completed recently section. */
    fun toggleHighPriority(reminder: ReminderEntity, onToggled: (Boolean) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val newPriority = !reminder.highPriority
                repo.setHighPriority(reminder.id, newPriority)
                onToggled(newPriority)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError("Couldn't update priority. Please try again.")
            }
        }
    }

    fun remove(reminder: ReminderEntity, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                repo.delete(reminder.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError("Couldn't remove this reminder. Please try again.")
            }
        }
    }

    /** Snapshot-scoped bulk removal; repository also checks each row is still completed before deleting. */
    fun clearCompleted(ids: Set<Long>, onDone: (Boolean, Int) -> Unit) {
        viewModelScope.launch {
            try { onDone(true, repo.deleteCompleted(ids)) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { onDone(false, 0) }
        }
    }
}
