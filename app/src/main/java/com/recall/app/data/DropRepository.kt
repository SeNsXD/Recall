package com.recall.app.data

import androidx.room.withTransaction
import android.net.Uri
import com.recall.app.data.local.DropDao
import com.recall.app.data.local.DropItemEntity
import com.recall.app.data.local.RecallDatabase
import com.recall.app.data.local.ReplayDao
import com.recall.app.data.local.FileDao
import com.recall.app.data.local.FileItemEntity
import com.recall.app.data.local.ReplayEventType
import com.recall.app.data.local.replayEvent
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * Drop + its Replay event are written in one transaction. A row is only inserted after the private
 * copy is complete, and the copy is removed again if the insert fails, so Room never points at a
 * missing file and a failed import leaves nothing behind.
 */
class DropRepository(
    private val db: RecallDatabase,
    private val dao: DropDao,
    private val replay: ReplayDao,
    private val store: DropFileStore,
    private val fileDao: FileDao,
    private val permanentStore: PermanentFileStore,
    private val defaultRetentionMs: () -> Long = { DropExpiry.LIFETIME_MS },
) {
    /** Newest first. */
    fun observeAll(): Flow<List<DropItemEntity>> = dao.observeAll()

    fun file(relativePath: String): File = store.file(relativePath)

    suspend fun get(id: Long): DropItemEntity? = dao.get(id)

    /** Copies [uri] into Drop. Throws on any failure, with no partial file and no row left. */
    suspend fun import(uri: Uri, retentionMs: Long? = null): Long = com.recall.app.backup.RecallDataGate.access {  store.exclusive {
        require(retentionMs == null || retentionMs in 3_600_000L..604_800_000L)
        val copied = store.copyIn(uri)
        try {
            val now = System.currentTimeMillis()
            db.withTransaction {
                val id = dao.insert(
                    DropItemEntity(
                        displayName = copied.displayName, mimeType = copied.mimeType,
                        filePath = copied.relativePath, sizeBytes = copied.sizeBytes, createdAt = now,
                        expiresAt = retentionMs?.let { now + it }, trashClick = retentionMs != null,
                    )
                )
                replay.insert(replayEvent(ReplayEventType.DROP_ADDED, id, copied.displayName, null, now))
                id
            }
        } catch (e: Throwable) {
            store.delete(copied.relativePath)
            throw e
        }
    } }


    /** Saves a temporary Drop item permanently inside Temporary Click under "Saved" category. */
    suspend fun save(id: Long): Long = com.recall.app.backup.RecallDataGate.access {  store.exclusive {
        val old = dao.get(id) ?: error("Drop item no longer exists")
        val now = System.currentTimeMillis()
        val updated = dao.updateExpiry(id, Long.MAX_VALUE)
        if (updated == 0) error("Drop item expired while saving")
        replay.insert(replayEvent(ReplayEventType.DROP_SAVED, id, old.displayName, "Saved in Temporary Click", now))
        id
    } }

    /** Extends the expiry time of a Temporary Click item by [extraMs] (defaults to +24 hours). */
    suspend fun extendExpiry(id: Long, extraMs: Long = DropExpiry.LIFETIME_MS, now: Long = System.currentTimeMillis()): Boolean =
        com.recall.app.backup.RecallDataGate.access {
            store.exclusive {
                val item = dao.get(id) ?: return@exclusive false
                val currentEnds = item.expiresAt ?: DropExpiry.expiresAt(item.createdAt)
                val base = maxOf(currentEnds, now)
                dao.updateExpiry(id, base + extraMs.coerceAtLeast(DropExpiry.MINUTE_MS)) == 1
            }
        }

    suspend fun extendExpiryMany(ids: Set<Long>, extraMs: Long = DropExpiry.LIFETIME_MS, now: Long = System.currentTimeMillis()): Int {
        var count = 0
        for (id in ids) {
            if (extendExpiry(id, extraMs, now)) count++
        }
        return count
    }

    /** Removes the row (and records it in Replay) in one transaction, then deletes the private file. */
    suspend fun delete(id: Long) = com.recall.app.backup.RecallDataGate.access {  store.exclusive {
        val now = System.currentTimeMillis()
        var path: String? = null
        db.withTransaction<Unit> {
            val old = dao.get(id) ?: return@withTransaction
            if (dao.delete(id) > 0) {
                path = old.filePath
                replay.insert(replayEvent(ReplayEventType.DROP_DELETED, id, old.displayName, null, now))
            }
        }
        // If this fails the file is simply unreferenced; the start-up sweep removes it.
        store.delete(path)
    } }

    /**
     * THE expiration implementation; the worker, app start and the Drop screen all call this.
     *
     * Inside the Drop lock (so it can't overlap an import, manual delete, orphan sweep or reset):
     *  1. select rows with createdAt <= now - lifetime (persisted rows only; an in-progress ".part"
     *     import has no row yet, so it can never count as expired),
     *  2. ONE transaction deletes those rows and writes each DROP_EXPIRED event, so a failure leaves
     *     the row AND no event, and a success always has both,
     *  3. only after the commit delete the private files (a failure leaves unreferenced files),
     *  4. sweep unreferenced files, which also removes anything step 3 couldn't.
     * Returns how many items expired. [lifetimeMs] exists so tests/development can shorten it.
     */
    suspend fun cleanupExpired(
        now: Long = System.currentTimeMillis(),
        lifetimeMs: Long = defaultRetentionMs(),
    ): Int = com.recall.app.backup.RecallDataGate.access {  store.exclusive {
        val expired = dao.expiredBefore(DropExpiry.cutoff(now, lifetimeMs), now)
        val paths = ArrayList<String>(expired.size)
        if (expired.isNotEmpty()) {
            db.withTransaction {
                for (item in expired) {
                    if (dao.delete(item.id) > 0) {
                        paths += item.filePath
                        replay.insert(replayEvent(ReplayEventType.DROP_EXPIRED, item.id, item.displayName, null, now))
                    }
                }
            }
        }
        paths.forEach { store.delete(it) }
        store.deleteUnreferenced(dao.filePaths())
        paths.size
    } }

    /** Start-up sweep of unreferenced private files. Serialised with imports, so it can't hit one in flight. */
    suspend fun cleanUpOrphans() = com.recall.app.backup.RecallDataGate.access {  store.exclusive { store.deleteUnreferenced(dao.filePaths()) } }
}
