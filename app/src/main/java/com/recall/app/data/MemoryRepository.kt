package com.recall.app.data

import androidx.room.withTransaction
import com.recall.app.data.local.MemoryDao
import com.recall.app.data.local.MemoryEntity
import com.recall.app.data.local.RecallDatabase
import com.recall.app.data.local.ReplayDao
import com.recall.app.data.local.ReplayEventType
import com.recall.app.data.local.replayEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Every write that changes a Memory records its Replay event in the SAME database transaction,
 * so the two can't drift apart: if the write fails or does nothing, no event is saved.
 */
class MemoryRepository(
    private val db: RecallDatabase,
    private val dao: MemoryDao,
    private val replay: ReplayDao,
    private val photos: ThingPhotoStore,
    private val bin: BinRepository,
    /** Called with the id of every newly created note (the app uses it to clear stale archive markers). */
    private val onCreated: (Long) -> Unit = {},
) {

    fun photoFile(relativePath: String) = photos.file(relativePath)

    /** Copies a picked/pasted image into Recall's private photo store. Null if it isn't a readable image. */
    suspend fun importImage(uri: android.net.Uri): String? = com.recall.app.backup.RecallDataGate.access { photos.copyIn(uri) }

    /** Removes a staged picture that never got saved. */
    fun discardImage(relativePath: String?) = photos.delete(relativePath)

    fun observeAll(): Flow<List<MemoryEntity>> = dao.observeAll().map { list -> if (list.isEmpty()) DemoDataProvider.demoMemories else list }

    fun observeRecent(limit: Int): Flow<List<MemoryEntity>> = dao.observeRecent(limit).map { list -> if (list.isEmpty()) DemoDataProvider.demoMemories else list }

    fun observeCount(): Flow<Int> = dao.observeCount()

    /**
     * Searches title, note and category. Every word of the query must match somewhere
     * (see [SearchTerms]). A blank query returns everything. Newest-updated first.
     */
    fun search(query: String): Flow<List<MemoryEntity>> =
        dao.search(SearchTerms.query("memories", listOf("title", "note", "category"), SearchTerms.split(query)))

    suspend fun get(id: Long): MemoryEntity? = dao.get(id)

    /**
     * The id the next saved note will receive (the table is AUTOINCREMENT, so it is the last id handed out plus one).
     * A sticky note's colour comes from its id, so the note-entry box uses this to already look like the note it will become.
     */
    suspend fun nextId(): Long = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            db.openHelper.readableDatabase.query("SELECT seq FROM sqlite_sequence WHERE name = 'memories'").use { c ->
                if (c.moveToFirst()) c.getLong(0) + 1L else 1L
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            1L
        }
    }

    /** Returns the new id. Throws if the write fails (and then no Replay event exists either). */
    suspend fun create(
        title: String,
        note: String?,
        category: String?,
        imagePath: String? = null,
        pinned: Boolean = false,
        images: List<String> = if (imagePath != null) listOf(imagePath) else emptyList(),
        pinnedOrder: Int = 0,
        locked: Boolean = false,
    ): Long = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        val finalImages = if (images.isNotEmpty()) images.take(15) else listOfNotNull(imagePath)
        val primaryImage = finalImages.firstOrNull()
        val imagePathsJson = if (finalImages.isNotEmpty()) org.json.JSONArray(finalImages).toString() else null
        return@access db.withTransaction {
            val id = dao.insert(
                MemoryEntity(
                    title = title,
                    note = note,
                    category = category,
                    createdAt = now,
                    updatedAt = now,
                    imagePath = primaryImage,
                    pinned = pinned,
                    imagePaths = imagePathsJson,
                    pinnedOrder = pinnedOrder,
                    locked = locked,
                )
            )
            replay.insert(replayEvent(ReplayEventType.MEMORY_CREATED, id, title, category, now))
            id
        }.also { newId ->
            // The archive is a list of "memory-<id>" keys. A leftover key for this id (from a deleted note, a restore or a reset)
            // would hide the brand-new note straight in the Archive box, so a new note always starts un-archived.
            runCatching { onCreated(newId) }
        }
    }

    suspend fun setPinned(id: Long, pinned: Boolean): Boolean = com.recall.app.backup.RecallDataGate.access {
        db.withTransaction {
            dao.setPinned(id, pinned) == 1
        }
    }

    suspend fun togglePin(id: Long): Boolean = com.recall.app.backup.RecallDataGate.access {
        db.withTransaction {
            val old = dao.get(id) ?: return@withTransaction false
            val newPinned = !old.pinned
            dao.setPinned(id, newPinned)
            if (newPinned) {
                dao.updatePinnedOrder(id, 0)
            }
            newPinned
        }
    }

    suspend fun setPinnedOrder(id: Long, order: Int): Unit = com.recall.app.backup.RecallDataGate.access {
        db.withTransaction {
            dao.updatePinnedOrder(id, order)
        }
    }

    suspend fun reorderPinned(orderedIds: List<Long>): Unit = com.recall.app.backup.RecallDataGate.access {
        db.withTransaction {
            orderedIds.forEachIndexed { index, id ->
                dao.updatePinnedOrder(id, index)
            }
        }
    }

    suspend fun setLocked(id: Long, locked: Boolean): Boolean = com.recall.app.backup.RecallDataGate.access {
        db.withTransaction {
            dao.setLocked(id, locked) == 1
        }
    }

    /**
     * Updates note content and list of attached images (up to 15).
     */
    suspend fun update(
        id: Long,
        title: String,
        note: String?,
        category: String?,
        images: List<String>,
    ): Unit = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        val finalImages = images.take(15)
        val primaryImage = finalImages.firstOrNull()
        val imagePathsJson = if (finalImages.isNotEmpty()) org.json.JSONArray(finalImages).toString() else null
        val staleFiles = mutableListOf<String>()

        db.withTransaction<Unit> {
            val old = dao.get(id) ?: error("Memory $id no longer exists")
            val oldImages = old.images()
            val imagesChanged = oldImages != finalImages
            if (old.title == title && old.note == note && old.category == category && !imagesChanged) return@withTransaction
            check(dao.updateWithImages(id, title, note, category, primaryImage, imagePathsJson, now) == 1) { "Memory $id no longer exists" }
            staleFiles.addAll(oldImages.filter { it !in finalImages })
            replay.insert(replayEvent(ReplayEventType.MEMORY_UPDATED, id, title, category, now))
        }
        staleFiles.forEach { photos.delete(it) }
    }

    /**
     * Legacy update with single image change.
     */
    suspend fun update(id: Long, title: String, note: String?, category: String?, image: PhotoChange = PhotoChange.Keep): Unit = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        var staleFile: String? = null
        db.withTransaction<Unit> {
            val old = dao.get(id) ?: error("Memory $id no longer exists")
            val imageChanged = when (image) {
                PhotoChange.Keep -> false
                PhotoChange.Clear -> old.imagePath != null
                is PhotoChange.Replace -> image.path != old.imagePath
            }
            if (old.title == title && old.note == note && old.category == category && !imageChanged) return@withTransaction
            if (image == PhotoChange.Keep) {
                check(dao.update(id, title, note, category, now) == 1) { "Memory $id no longer exists" }
            } else {
                val new = (image as? PhotoChange.Replace)?.path
                val newPathsJson = new?.let { org.json.JSONArray().put(it).toString() }
                check(dao.updateWithImages(id, title, note, category, new, newPathsJson, now) == 1) { "Memory $id no longer exists" }
                val oldImages = old.images()
                if (new == null) {
                    oldImages.forEach { photos.delete(it) }
                } else if (new !in oldImages) {
                    oldImages.filter { it != new }.forEach { photos.delete(it) }
                }
            }
            replay.insert(replayEvent(ReplayEventType.MEMORY_UPDATED, id, title, category, now))
        }
        photos.delete(staleFile)
    }

    /** Snapshots the title/category into a "Deleted" event before the row goes, in one transaction. */
    suspend fun delete(id: Long): Unit = com.recall.app.backup.RecallDataGate.access { bin.moveMemory(id); Unit }

    /** Removes an immediately-undone Shared Vault text note without leaving a second Bin entry. */
    suspend fun removePermanently(id: Long): Boolean = com.recall.app.backup.RecallDataGate.access {
        val old = dao.get(id) ?: return@access false
        val deleted = db.withTransaction {
            if (dao.delete(id) <= 0) return@withTransaction false
            replay.insert(replayEvent(ReplayEventType.MEMORY_DELETED, id, old.title, old.category, System.currentTimeMillis()))
            true
        }
        if (deleted) {
            old.images().forEach { photos.delete(it) }
        }
        deleted
    }
}
