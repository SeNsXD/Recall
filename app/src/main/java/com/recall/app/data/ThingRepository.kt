package com.recall.app.data

import androidx.room.withTransaction
import com.recall.app.data.local.RecallDatabase
import com.recall.app.data.local.ReplayDao
import com.recall.app.data.local.ReplayEventType
import com.recall.app.data.local.ThingDao
import com.recall.app.data.local.ThingEntity
import com.recall.app.data.local.replayEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What a save should do with the Thing's photo. */
sealed interface PhotoChange {
    data object Keep : PhotoChange
    data object Clear : PhotoChange
    data class Replace(val path: String) : PhotoChange
}

/**
 * Every write that changes a Thing records its Replay event in the SAME database transaction,
 * so the two can't drift apart. Replay stores text only; photo files are never copied into it.
 */
class ThingRepository(
    private val db: RecallDatabase,
    private val dao: ThingDao,
    private val replay: ReplayDao,
    private val photos: ThingPhotoStore,
    private val bin: BinRepository,
    /** Other owners of files in the photo folder (sticky note pictures); never swept as orphans. */
    private val otherReferencedPhotos: suspend () -> List<String> = { emptyList() },
) {

    fun observeAll(): Flow<List<ThingEntity>> = dao.observeAll().map { list -> if (list.isEmpty()) DemoDataProvider.demoThings else list }

    fun photoFile(relativePath: String) = photos.file(relativePath)

    fun observeCount(): Flow<Int> = dao.observeCount()

    /**
     * Searches name, location and note. Every word of the query must match somewhere
     * (see [SearchTerms]), so "blue folder" finds a note saying "blue document folder".
     * A blank query returns everything. Photos are not searchable.
     */
    fun search(query: String): Flow<List<ThingEntity>> {
        val terms = SearchTerms.split(query)
        if (terms.isEmpty()) return dao.observeAll()
        return dao.search(SearchTerms.query("things", listOf("name", "location", "note"), terms))
    }

    suspend fun get(id: Long): ThingEntity? = dao.get(id)

    /** [photoPath] must already be imported via [importPhoto]. Returns the new id; throws on failure. */
    suspend fun create(name: String, location: String, note: String?, photoPath: String? = null): Long = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        return@access db.withTransaction {
            val id = dao.insert(
                ThingEntity(name = name, location = location, note = note, photoPath = photoPath, createdAt = now, updatedAt = now)
            )
            replay.insert(replayEvent(ReplayEventType.THING_CREATED, id, name, location, now))
            id
        }
    }

    /**
     * Throws if the Thing no longer exists, so the UI never reports a save that did not happen.
     * If name, location, note and photo are all unchanged nothing is written and no "Updated"
     * event is recorded. A replaced or cleared photo's file is deleted only after the database
     * transaction committed.
     */
    suspend fun update(id: Long, name: String, location: String, note: String?, photo: PhotoChange = PhotoChange.Keep): Unit = com.recall.app.backup.RecallDataGate.access {
        val now = System.currentTimeMillis()
        var staleFile: String? = null
        db.withTransaction<Unit> {
            val old = dao.get(id) ?: error("Thing $id no longer exists")
            val textSame = old.name == name && old.location == location && old.note == note
            val photoChanged = when (photo) {
                PhotoChange.Keep -> false
                PhotoChange.Clear -> old.photoPath != null
                is PhotoChange.Replace -> photo.path != old.photoPath
            }
            if (textSame && !photoChanged) return@withTransaction
            when (photo) {
                PhotoChange.Keep -> check(dao.update(id, name, location, note, now) == 1) { "Thing $id no longer exists" }
                else -> {
                    val new = (photo as? PhotoChange.Replace)?.path
                    check(dao.updateWithPhoto(id, name, location, note, new, now) == 1) { "Thing $id no longer exists" }
                    if (old.photoPath != null && old.photoPath != new) staleFile = old.photoPath
                }
            }
            replay.insert(replayEvent(ReplayEventType.THING_UPDATED, id, name, location, now))
        }
        photos.delete(staleFile)
    }

    /** Snapshots name/location into a "Deleted" event, deletes the Thing in one transaction, then its private photo file. */
    suspend fun delete(id: Long): Unit = com.recall.app.backup.RecallDataGate.access { bin.moveThing(id); Unit }

    suspend fun importPhoto(uri: android.net.Uri): String? = com.recall.app.backup.RecallDataGate.access { photos.copyIn(uri) }

    fun newCaptureTarget() = photos.newCaptureTarget()

    fun discardCapture(file: java.io.File?) = photos.discardCapture(file)

    /** Camera captures enter the same private photo store as gallery picks (byte copy, then validated). */
    suspend fun importCapture(file: java.io.File): String? = com.recall.app.backup.RecallDataGate.access { photos.copyIn(android.net.Uri.fromFile(file)) }

    fun cleanUpStaleCaptures() = photos.deleteStaleCaptures()

    /** Removes a staged photo that never got saved. */
    fun discardPhoto(relativePath: String?) = photos.delete(relativePath)

    suspend fun cleanUpOrphanPhotos() = com.recall.app.backup.RecallDataGate.access {  photos.deleteUnreferenced { dao.photoPaths() + otherReferencedPhotos() } }
}
