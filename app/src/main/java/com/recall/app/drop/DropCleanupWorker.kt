package com.recall.app.drop

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.recall.app.RecallApplication
import java.util.concurrent.TimeUnit

/** Periodic, lightweight Drop expiry. Calls the same repository method as app start and the Drop screen. */
class DropCleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? RecallApplication ?: return Result.success()
        return try {
            com.recall.app.data.TemporaryCaptureStore(app).cleanupStale()
            app.dropRepository.cleanupExpired()
            app.knowledgeRepository.cleanupExpired()
            app.reminderRepository.cleanupExpired()
            Result.success()
        } catch(e:kotlinx.coroutines.CancellationException) { throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object DropCleanupScheduler {
    /** Stable name: with KEEP, launching Recall many times never registers a second worker. */
    const val UNIQUE_NAME = "drop_cleanup"

    /** Every 3 hours (expiry is approximate: an item may linger up to about that long). No constraints. */
    const val INTERVAL_HOURS = 3L

    fun schedule(context: Context) {
        try {
            val request = PeriodicWorkRequestBuilder<DropCleanupWorker>(INTERVAL_HOURS, TimeUnit.HOURS).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } catch (_: Exception) {
            // App-start and Drop-screen cleanup still run if scheduling is unavailable.
        }
    }
}
