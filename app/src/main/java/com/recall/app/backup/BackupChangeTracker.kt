package com.recall.app.backup

import android.content.Context
import android.content.SharedPreferences
import androidx.room.InvalidationTracker
import com.recall.app.RecallApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

internal data class TrackerState(
    val lastSuccessAt: Long = 0,
    /** The last attempt ended in an error or was cancelled. */
    val failed: Boolean = false,
    /** An attempt started and has not yet succeeded or failed. If nothing is running, the app died mid-backup. */
    val attemptOpen: Boolean = false,
    val failureReason: String? = null,
    val revision: Long = 0,
)

/**
 * Tracks which data is already safe in the cloud.
 *
 * Model: every user record carries createdAt/updatedAt. A backup attempt records a *mark* (the time
 * it began) before the snapshot is taken. Only when the upload is verified does the mark become the
 * "backed up" watermark. Anything created or edited after the watermark is pending, so changes made
 * during a backup stay pending, and a failed/killed backup never advances the watermark.
 */
internal class BackupChangeTracker(private val app: RecallApplication) {
    private val prefs = app.getSharedPreferences("recall_backup_tracker", Context.MODE_PRIVATE)
    private var revision = 0L
    private val _state = MutableStateFlow(read())
    val state: StateFlow<TrackerState> = _state

    private fun read() = TrackerState(
        prefs.getLong(LAST_SUCCESS, 0), prefs.getBoolean(FAILED, false), prefs.getBoolean(OPEN, false),
        prefs.getString(REASON, null), revision,
    )
    private fun publish() { revision++; _state.value = read() }

    @Synchronized fun beginAttempt() {
        prefs.edit().putLong(MARK, System.currentTimeMillis()).putString(MARK_VAULT, vaultFingerprint())
            .putBoolean(OPEN, true).putBoolean(FAILED, false).remove(REASON).apply()
        publish()
    }

    /** Call only after the upload has been verified. Promotes the attempt's mark to the backed-up watermark. */
    @Synchronized fun commitAttempt() {
        prefs.edit().putLong(BACKED_UP, prefs.getLong(MARK, 0)).putString(BACKED_UP_VAULT, prefs.getString(MARK_VAULT, NO_VAULT))
            .putLong(LAST_SUCCESS, System.currentTimeMillis()).putBoolean(OPEN, false).putBoolean(FAILED, false).remove(REASON).apply()
        publish()
    }

    @Synchronized fun failAttempt() {
        prefs.edit().putBoolean(OPEN, false).putBoolean(FAILED, true).apply()
        publish()
    }

    @Synchronized fun recordFailureReason(text: String) {
        prefs.edit().putString(REASON, text).apply()
        publish()
    }

    /** After a restore the device matches a cloud backup, so everything present counts as backed up. */
    @Synchronized fun markCurrentAsBackedUp() {
        val now = System.currentTimeMillis()
        prefs.edit().putLong(BACKED_UP, now).putString(BACKED_UP_VAULT, vaultFingerprint()).putLong(LAST_SUCCESS, now)
            .putBoolean(OPEN, false).putBoolean(FAILED, false).remove(REASON).apply()
        publish()
    }

    /** Account changed/disconnected, cloud copies deleted, or local data reset: nothing is known to be backed up. */
    @Synchronized fun reset() {
        prefs.edit().clear().apply()
        publish()
    }

    private fun vaultFingerprint(): String {
        val vault = app.getSharedPreferences("recall_password_vault", Context.MODE_PRIVATE)
        // Settings ride along in the same fingerprint, so changing one makes the backup show one pending change.
        return (listOf("vault_blob", "sections_blob").map { (vault.getString(it, null) ?: "").hashCode().toString() } + BackupSettings.fingerprint(app)).joinToString("|")
    }

    /** Counts records created or edited since the last successful backup. Cheap: a handful of indexed-free COUNTs. */
    suspend fun measure(): PendingChanges = withContext(Dispatchers.IO) {
        // Never read while startup recovery/restore holds the data gate shut.
        if (!RecallDataGate.ready.isCompleted || RecallDataGate.ready.isCancelled) return@withContext PendingChanges(0, 0, false)
        val counted = countSince(prefs.getLong(BACKED_UP, 0))
        val vaultChanged = vaultFingerprint() != prefs.getString(BACKED_UP_VAULT, NO_VAULT)
        PendingChanges(counted.items, counted.fileBytes, vaultChanged)
    }

    /** Same count against any starting point (the Legacy Backup warning uses the time of the last exported file). Vault edits aren't included. */
    suspend fun measureItemsSince(since: Long): PendingChanges = withContext(Dispatchers.IO) {
        if (!RecallDataGate.ready.isCompleted || RecallDataGate.ready.isCancelled) return@withContext PendingChanges(0, 0, false)
        countSince(since)
    }

    private fun countSince(since: Long): PendingChanges {
        val db = app.database.openHelper.readableDatabase
        var items = 0
        var fileBytes = 0L
        fun count(sql: String) {
            db.query(sql, arrayOf<Any?>(since)).use { if (it.moveToFirst()) items += it.getInt(0) }
        }
        count("SELECT COUNT(*) FROM memories WHERE updatedAt > ?")
        count("SELECT COUNT(*) FROM things WHERE updatedAt > ?")
        count("SELECT COUNT(*) FROM reminders WHERE updatedAt > ?")
        count("SELECT COUNT(*) FROM smart_notes WHERE updatedAt > ?")
        count("SELECT COUNT(*) FROM smart_folders WHERE updatedAt > ?")
        count("SELECT COUNT(*) FROM smart_note_versions WHERE timestamp > ?")
        count("SELECT COUNT(*) FROM record_links WHERE createdAt > ?")
        count("SELECT COUNT(*) FROM custom_library_cards WHERE createdAt > ?")
        count("SELECT COUNT(*) FROM custom_library_entries WHERE updatedAt > ?")
        // Receipts, warranties, subscriptions and saved screenshots. Temporary screenshots expire unless saved.
        count("SELECT COUNT(*) FROM knowledge_items WHERE updatedAt > ? AND NOT (type = 'SCREENSHOT' AND expiresAt IS NOT NULL)")
        db.query("SELECT COUNT(*), COALESCE(SUM(sizeBytes), 0) FROM files WHERE createdAt > ?", arrayOf<Any?>(since)).use {
            if (it.moveToFirst()) { items += it.getInt(0); fileBytes = it.getLong(1) }
        }
        return PendingChanges(items, fileBytes, false)
    }

    /** Emits once on subscription and whenever backed-up data (or the password vault) changes. */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : InvalidationTracker.Observer(TABLES) {
            override fun onInvalidated(tables: Set<String>) { trySend(Unit) }
        }
        val vault = app.getSharedPreferences("recall_password_vault", Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
        val settingStores = BackupSettings.stores.map { app.getSharedPreferences(it, Context.MODE_PRIVATE) }
        app.database.invalidationTracker.addObserver(observer)
        vault.registerOnSharedPreferenceChangeListener(listener)
        settingStores.forEach { it.registerOnSharedPreferenceChangeListener(listener) }
        trySend(Unit)
        awaitClose {
            app.database.invalidationTracker.removeObserver(observer)
            vault.unregisterOnSharedPreferenceChangeListener(listener)
            settingStores.forEach { it.unregisterOnSharedPreferenceChangeListener(listener) }
        }
    }.flowOn(Dispatchers.IO) // Room touches the database when an observer is added.

    private companion object {
        const val MARK = "attempt_mark"
        const val MARK_VAULT = "attempt_vault"
        const val BACKED_UP = "backed_up_mark"
        const val BACKED_UP_VAULT = "backed_up_vault"
        const val LAST_SUCCESS = "last_success_at"
        const val OPEN = "attempt_open"
        const val FAILED = "failed"
        const val REASON = "failure_reason"
        const val NO_VAULT = "0|0"
        val TABLES = arrayOf("memories", "things", "reminders", "custom_library_cards", "custom_library_entries", "knowledge_items", "files", "smart_notes", "smart_folders", "smart_note_versions", "record_links")
    }
}
