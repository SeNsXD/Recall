package com.recall.app.data

import android.content.Context
import androidx.room.withTransaction
import com.recall.app.data.local.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Local, recoverable deletion for ordinary saved content. Credentials and timed/active records stay in their own stores. */
class BinRepository(context: Context, private val db: RecallDatabase) {
    private data class RestoredSnapshot(val row: BinEntity, val restoredId: Long, val fileIds: List<Long>)
    private val app = context.applicationContext
    private val dao = db.binDao()
    var onKnowledgeChanged: ((Long, String, Boolean) -> Unit)? = null
    var onFileRestored: ((Long) -> Unit)? = null
    fun observeAll(): Flow<List<BinEntity>> = dao.observeAll()

    suspend fun moveMemory(id: Long): Boolean = com.recall.app.backup.RecallDataGate.access { db.withTransaction {
        val old = db.memoryDao().get(id) ?: return@withTransaction false
        dao.insert(entry("MEMORY", old.id, old.title, json(old), System.currentTimeMillis()))
        check(db.memoryDao().delete(id) == 1)
        db.replayDao().insert(replayEvent(ReplayEventType.MEMORY_DELETED, id, old.title, old.category, System.currentTimeMillis()))
        true
    } }

    /** Smart Notes go to the Bin too. Version history and links stay until the Bin row is removed for good. */
    suspend fun moveSmartNote(id: Long): Boolean = com.recall.app.backup.RecallDataGate.access { db.withTransaction {
        val old = db.smartNoteDao().getNoteById(id) ?: return@withTransaction false
        dao.insert(entry("SMART_NOTE", old.id, old.title.ifBlank { "Untitled note" }, json(old), System.currentTimeMillis()))
        check(db.smartNoteDao().deleteById(id) == 1)
        true
    } }

    suspend fun moveThing(id: Long): Boolean = com.recall.app.backup.RecallDataGate.access { db.withTransaction {
        val old = db.thingDao().get(id) ?: return@withTransaction false
        dao.insert(entry("THING", old.id, old.name, json(old), System.currentTimeMillis()))
        check(db.thingDao().delete(id) == 1)
        db.replayDao().insert(replayEvent(ReplayEventType.THING_DELETED, id, old.name, old.location, System.currentTimeMillis()))
        true
    } }

    suspend fun moveKnowledge(id: Long, expectedType: KnowledgeType? = null): Pair<Boolean, String?> = com.recall.app.backup.RecallDataGate.access { db.withTransaction {
        val old = db.knowledgeDao().get(id) ?: return@withTransaction false to null
        if (expectedType != null && old.type != expectedType.name) return@withTransaction false to null
        dao.insert(entry("KNOWLEDGE", old.id, old.title, json(old), System.currentTimeMillis()))
        check(db.knowledgeDao().delete(id) == 1)
        if (old.type != KnowledgeType.SCREENSHOT.name) db.replayDao().insert(replayEvent(ReplayEventType.KNOWLEDGE_DELETED, old.id, old.title, knowledgeReplayDetails(old.type, old.amount), System.currentTimeMillis()))
        true to old.type
    } }.also { (moved, type) -> if (moved && type != null) onKnowledgeChanged?.invoke(id, type, true) }

    suspend fun moveKnowledgeOfType(ids: Set<Long>, type: KnowledgeType): Int = com.recall.app.backup.RecallDataGate.access {
        var moved = 0
        ids.distinct().forEach { id -> if (moveKnowledge(id, type).first) moved++ }
        moved
    }

    suspend fun moveKnowledgeBatchForUndo(ids: Collection<Long>, type: KnowledgeType? = null): List<Long> = com.recall.app.backup.RecallDataGate.access {
        val binIds = mutableListOf<Long>()
        ids.distinct().forEach { id ->
            val binId = db.withTransaction {
                val old = db.knowledgeDao().get(id) ?: return@withTransaction null
                if (type != null && old.type != type.name) return@withTransaction null
                val bId = dao.insert(entry("KNOWLEDGE", old.id, old.title, json(old), System.currentTimeMillis()))
                check(db.knowledgeDao().delete(id) == 1)
                if (old.type != KnowledgeType.SCREENSHOT.name) db.replayDao().insert(replayEvent(ReplayEventType.KNOWLEDGE_DELETED, old.id, old.title, knowledgeReplayDetails(old.type, old.amount), System.currentTimeMillis()))
                bId
            }
            if (binId != null) {
                binIds.add(binId)
                if (type != null) onKnowledgeChanged?.invoke(id, type.name, true)
            }
        }
        binIds
    }

    suspend fun moveFile(id: Long): Boolean = com.recall.app.backup.RecallDataGate.access { db.withTransaction {
        val old = db.fileDao().get(id) ?: return@withTransaction false
        dao.insert(entry("FILE", old.id, old.title?.takeIf { it.isNotBlank() } ?: old.displayName, json(old), System.currentTimeMillis()))
        check(db.fileDao().delete(id) == 1)
        db.replayDao().insert(replayEvent(ReplayEventType.FILE_DELETED, old.id, old.title?.takeIf { it.isNotBlank() } ?: old.displayName, null, System.currentTimeMillis()))
        true
    } }

    /** Moves a file to Bin and returns the Bin row so a short-lived Undo action can restore it exactly. */
    suspend fun moveFileForUndo(id: Long): Long? = com.recall.app.backup.RecallDataGate.access { db.withTransaction {
        val old = db.fileDao().get(id) ?: return@withTransaction null
        val binId = dao.insert(entry("FILE", old.id, old.title?.takeIf { it.isNotBlank() } ?: old.displayName, json(old), System.currentTimeMillis()))
        check(db.fileDao().delete(id) == 1)
        db.replayDao().insert(replayEvent(ReplayEventType.FILE_DELETED, old.id, old.title?.takeIf { it.isNotBlank() } ?: old.displayName, null, System.currentTimeMillis()))
        binId
    } }

    /** Deletes a folder atomically while moving every contained file to the recoverable Bin. */
    suspend fun moveFolder(id: Long): List<Long>? = com.recall.app.backup.RecallDataGate.access { db.withTransaction {
        val folder = db.fileFolderDao().get(id) ?: return@withTransaction null
        val files = db.fileDao().inFolder(folder.id)
        val now = System.currentTimeMillis()
        val group = UUID.randomUUID().toString()
        dao.insert(entry("FILE_FOLDER", folder.id, folder.name,
            JSONObject().put("id", folder.id).put("name", folder.name).put("createdAt", folder.createdAt)
                .put("childCount", files.size).put("folderDeletionGroup", group), now))
        files.forEach { file ->
            val payload = json(file).put("folderDeletionGroup", group)
            dao.insert(entry("FILE", file.id, file.title?.takeIf { it.isNotBlank() } ?: file.displayName, payload, now))
            check(db.fileDao().delete(file.id) == 1)
        }
        check(db.fileFolderDao().delete(folder.id) == 1)
        files.map { it.id }
    } }

    suspend fun restoreBatch(binIds: Collection<Long>): Int = com.recall.app.backup.RecallDataGate.access {
        var count = 0
        binIds.distinct().forEach { binId ->
            if (restore(binId)) count++
        }
        count
    }

    suspend fun restore(binId: Long): Boolean = com.recall.app.backup.RecallDataGate.access {
        val existing = dao.get(binId) ?: return@access false
        if (existing.deletedAt <= System.currentTimeMillis() - RETENTION_MS) {
            purgeRows(associatedRows(existing, dao.all()))
            return@access false
        }
        val restored = db.withTransaction {
            val row = dao.get(binId) ?: return@withTransaction null
            val p = JSONObject(row.payload)
            val id = row.originalId
            val restoredId: Long
            val fileIds: List<Long>
            when (row.itemType) {
                "MEMORY" -> {
                    val useId = if (db.memoryDao().get(id) == null) id else 0L
                    val newId = db.memoryDao().insert(MemoryEntity(useId, p.getString("title"), p.optNullableString("note"), p.optNullableString("category"), p.getLong("createdAt"), p.getLong("updatedAt"), p.optNullableString("imagePath"), p.optBoolean("pinned", false), p.optNullableString("imagePaths"), p.optInt("pinnedOrder", 0), p.optBoolean("locked", false)))
                    db.replayDao().insert(replayEvent(ReplayEventType.MEMORY_CREATED, newId, p.getString("title"), p.optNullableString("category"), System.currentTimeMillis()))
                    restoredId = newId
                    fileIds = emptyList()
                }
                "SMART_NOTE" -> {
                    val useId = if (db.smartNoteDao().getNoteById(id) == null) id else 0L
                    restoredId = db.smartNoteDao().insertNote(SmartNoteEntity(
                        id = useId,
                        title = p.getString("title"),
                        content = p.optString("content", ""),
                        priority = p.optString("priority", SmartNotePriority.NONE.name),
                        folderId = p.optNullableLong("folderId")?.takeIf { db.smartFolderDao().getFolderById(it) != null },
                        isLocked = p.optBoolean("isLocked", false),
                        isPinned = p.optBoolean("isPinned", false),
                        colorTag = p.optNullableString("colorTag"),
                        tagsJson = p.optString("tagsJson", "[]"),
                        encryptedContent = p.optNullableString("encryptedContent"),
                        attachmentsJson = p.optString("attachmentsJson", "[]"),
                        createdAt = p.getLong("createdAt"),
                        updatedAt = p.getLong("updatedAt"),
                    ))
                    fileIds = emptyList()
                }
                "THING" -> {
                    val useId = if (db.thingDao().get(id) == null) id else 0L
                    val newId = db.thingDao().insert(ThingEntity(useId, p.getString("name"), p.getString("location"), p.optNullableString("note"), p.optNullableString("photoPath"), p.getLong("createdAt"), p.getLong("updatedAt")))
                    db.replayDao().insert(replayEvent(ReplayEventType.THING_CREATED, newId, p.getString("name"), p.getString("location"), System.currentTimeMillis()))
                    restoredId = newId
                    fileIds = emptyList()
                }
                "KNOWLEDGE" -> {
                    val useId = if (db.knowledgeDao().get(id) == null) id else 0L
                    restoredId = db.knowledgeDao().insert(KnowledgeEntity(useId, p.getString("type"), p.getString("title"), p.optNullableString("note"), p.optNullableString("extractedText"), p.optNullableString("filePath"), p.optNullableString("mimeType"), p.optNullableDouble("amount"), p.optNullableLong("renewsAt"), p.optNullableLong("expiresAt"), p.getLong("createdAt"), p.getLong("updatedAt")))
                    fileIds = emptyList()
                }
                "FILE" -> {
                    if (p.optString("folderDeletionGroup").isNotBlank()) return@withTransaction null
                    val useId = if (db.fileDao().get(id) == null) id else 0L
                    val folderId = p.optNullableLong("folderId")?.takeIf { db.fileFolderDao().get(it) != null }
                    restoredId = db.fileDao().insert(FileItemEntity(useId, p.getString("displayName"), p.optNullableString("title"), p.optNullableString("description"), p.optNullableString("mimeType"), p.getString("filePath"), p.getLong("sizeBytes"), p.getLong("createdAt"), folderId))
                    fileIds = listOf(restoredId)
                }
                "FILE_FOLDER" -> {
                    val group = p.optString("folderDeletionGroup").takeIf { it.isNotBlank() } ?: return@withTransaction null
                    val useId = if (db.fileFolderDao().get(id) == null) id else 0L
                    restoredId = db.fileFolderDao().insert(
                        FileFolderEntity(useId, p.getString("name"), p.getLong("createdAt")),
                    )
                    val children = dao.all().filter { it.itemType == "FILE" && folderDeletionGroup(it) == group }
                    val restoredFiles = mutableListOf<Long>()
                    children.forEach { child ->
                        val cp = JSONObject(child.payload)
                        val fileId = if (db.fileDao().get(child.originalId) == null) child.originalId else 0L
                        restoredFiles += db.fileDao().insert(
                            FileItemEntity(fileId, cp.getString("displayName"), cp.optNullableString("title"),
                                cp.optNullableString("description"), cp.optNullableString("mimeType"), cp.getString("filePath"),
                                cp.getLong("sizeBytes"), cp.getLong("createdAt"), restoredId),
                        )
                    }
                    children.forEach { dao.delete(it.id) }
                    fileIds = restoredFiles
                }
                else -> return@withTransaction null
            }
            dao.delete(binId)
            RestoredSnapshot(row, restoredId, fileIds)
        }
        if (restored?.row?.itemType == "KNOWLEDGE") {
            val p = JSONObject(restored.row.payload)
            onKnowledgeChanged?.invoke(restored.restoredId, p.getString("type"), false)
        }
        restored?.fileIds?.forEach { onFileRestored?.invoke(it) }
        restored != null
    }

    suspend fun restoreLatestMemory(originalId: Long): Boolean = com.recall.app.backup.RecallDataGate.access {
        val entry = dao.getLatestForMemory(originalId) ?: return@access false
        restore(entry.id)
    }

    /** Undo for "Move to Bin" on a Smart Note: puts the most recently binned copy back. */
    suspend fun restoreLatestSmartNote(originalId: Long): Boolean = com.recall.app.backup.RecallDataGate.access {
        val entry = dao.getLatestForSmartNote(originalId) ?: return@access false
        restore(entry.id)
    }

    suspend fun deletePermanently(binId: Long): Boolean = com.recall.app.backup.RecallDataGate.access {
        val row = dao.get(binId) ?: return@access false
        purgeRows(associatedRows(row, dao.all()))
    }

    suspend fun clear(ids: Collection<Long>? = null): Int = com.recall.app.backup.RecallDataGate.access {
        val allRows = dao.all()
        val selected = if (ids != null) allRows.filter { it.id in ids } else allRows
        val rows = selected.flatMap { associatedRows(it, allRows) }.distinctBy { it.id }
        if (purgeRows(rows)) rows.size else 0
    }

    suspend fun clearAll(): Int = clear(null)

    suspend fun cleanupExpired(now: Long = System.currentTimeMillis()): Int = com.recall.app.backup.RecallDataGate.access {
        val cutoff = now - RETENTION_MS
        val allRows = dao.all()
        val expired = allRows.filter { it.deletedAt <= cutoff }
        val rows = expired.flatMap { associatedRows(it, allRows) }.distinctBy { it.id }
        if (purgeRows(rows)) rows.size else 0
    }

    /** Bytes the attachments of [rows] take on disk (what emptying them would free). */
    fun fileBytes(rows: Collection<BinEntity>): Long {
        val base = app.filesDir.canonicalFile
        return rows.flatMap(::extractRowFiles).distinct().sumOf { path ->
            val clean = (if (path.startsWith(app.filesDir.path)) path.removePrefix(app.filesDir.path) else path).trimStart('/', '\\')
            if (clean.split('/', '\\').any { it == ".." }) 0L
            else runCatching { File(base, clean).takeIf { it.isFile }?.length() ?: 0L }.getOrDefault(0L)
        }
    }

    /** Paths held by Bin snapshots, so startup orphan cleanup does not remove recoverable attachments. */
    suspend fun retainedFilePaths(): List<String> = dao.payloads().flatMap { payload ->
        val p = JSONObject(payload)
        val single = listOfNotNull(p.optNullableString("imagePath"), p.optNullableString("photoPath"), p.optNullableString("filePath"))
        val multi = p.optNullableString("imagePaths")?.let { json ->
            runCatching {
                val a = org.json.JSONArray(json)
                (0 until a.length()).map { a.getString(it) }.filter { it.isNotBlank() }
            }.getOrNull()
        } ?: emptyList()
        val warrantyExtras = if (p.optNullableString("type") == "WARRANTY") {
            WarrantyMeta.parse(p.optNullableString("note")).extraFiles.filter { it.isNotBlank() }
        } else emptyList()
        (single + multi + warrantyExtras).distinct()
    }

    private fun extractRowFiles(row: BinEntity): List<String> {
        val p = runCatching { JSONObject(row.payload) }.getOrNull() ?: return emptyList()
        val single = listOfNotNull(p.optNullableString("imagePath"), p.optNullableString("photoPath"), p.optNullableString("filePath"))
        val multi = p.optNullableString("imagePaths")?.let { json ->
            runCatching {
                val a = org.json.JSONArray(json)
                (0 until a.length()).map { a.getString(it) }.filter { it.isNotBlank() }
            }.getOrNull()
        } ?: emptyList()
        val warrantyExtras = if (row.itemType == "KNOWLEDGE" && p.optNullableString("type") == "WARRANTY") {
            WarrantyMeta.parse(p.optNullableString("note")).extraFiles.filter { it.isNotBlank() }
        } else emptyList()
        return (single + multi + warrantyExtras).distinct()
    }

    private fun folderDeletionGroup(row: BinEntity): String? =
        runCatching { JSONObject(row.payload).optString("folderDeletionGroup").takeIf { it.isNotBlank() } }.getOrNull()

    private fun associatedRows(row: BinEntity, allRows: List<BinEntity>): List<BinEntity> {
        val group = folderDeletionGroup(row) ?: return listOf(row)
        return allRows.filter { folderDeletionGroup(it) == group }
    }

    /** Deletes the attachments before dropping their snapshots so a failed file deletion remains recoverable. */
    private suspend fun purgeRows(rows: List<BinEntity>): Boolean {
        if (rows.isEmpty()) return false
        val paths = rows.flatMap(::extractRowFiles).distinct()
        if (paths.any { !deletePrivateFile(it) }) return false
        return db.withTransaction {
            val removed = rows.sumOf { dao.delete(it.id) } > 0
            // A Smart Note that is gone for good also loses its version history and links.
            rows.filter { it.itemType == "SMART_NOTE" }.forEach { row ->
                if (db.smartNoteDao().getNoteById(row.originalId) == null) {
                    db.smartNoteVersionDao().deleteVersionsForNote(row.originalId)
                    db.recordLinkDao().deleteAllForRecord(LinkedRecordType.NOTE.name, row.originalId)
                }
            }
            removed
        }
    }

    private fun entry(type: String, id: Long, title: String, payload: JSONObject, now: Long) =
        BinEntity(itemType = type, originalId = id, title = title, payload = payload.toString(), deletedAt = now)

    private fun deletePrivateFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return true
        val cleanPath = if (path.startsWith(app.filesDir.path)) {
            path.removePrefix(app.filesDir.path).trimStart('/', '\\')
        } else {
            path.trimStart('/', '\\')
        }
        if (cleanPath.split('/', '\\').any { it == ".." }) return false
        return runCatching {
            val base = app.filesDir.canonicalFile
            val file = File(base, cleanPath).canonicalFile
            if (!file.path.startsWith(base.path + File.separator)) return@runCatching false
            if (!file.exists()) return@runCatching true
            if (!file.isFile) return@runCatching false
            file.delete()
        }.getOrDefault(false)
    }

    private fun json(x: MemoryEntity) = JSONObject().put("id", x.id).put("title", x.title).put("note", x.note).put("category", x.category).put("createdAt", x.createdAt).put("updatedAt", x.updatedAt).put("imagePath", x.imagePath).put("pinned", x.pinned).put("imagePaths", x.imagePaths).put("pinnedOrder", x.pinnedOrder).put("locked", x.locked)
    private fun json(x: SmartNoteEntity) = JSONObject().put("id", x.id).put("title", x.title).put("content", x.content).put("priority", x.priority).put("folderId", x.folderId).put("isLocked", x.isLocked).put("isPinned", x.isPinned).put("colorTag", x.colorTag).put("tagsJson", x.tagsJson).put("encryptedContent", x.encryptedContent).put("attachmentsJson", x.attachmentsJson).put("createdAt", x.createdAt).put("updatedAt", x.updatedAt)
    private fun json(x: ThingEntity) = JSONObject().put("id", x.id).put("name", x.name).put("location", x.location).put("note", x.note).put("photoPath", x.photoPath).put("createdAt", x.createdAt).put("updatedAt", x.updatedAt)
    private fun json(x: KnowledgeEntity) = JSONObject().put("id", x.id).put("type", x.type).put("title", x.title).put("note", x.note).put("extractedText", x.extractedText).put("filePath", x.filePath).put("mimeType", x.mimeType).put("amount", x.amount).put("renewsAt", x.renewsAt).put("expiresAt", x.expiresAt).put("createdAt", x.createdAt).put("updatedAt", x.updatedAt)
    private fun json(x: FileItemEntity) = JSONObject().put("id", x.id).put("displayName", x.displayName).put("title", x.title).put("description", x.description).put("mimeType", x.mimeType).put("filePath", x.filePath).put("sizeBytes", x.sizeBytes).put("createdAt", x.createdAt).put("folderId", x.folderId)

    private fun JSONObject.optNullableString(key: String): String? = if (!has(key) || isNull(key)) null else optString(key)
    private fun JSONObject.optNullableLong(key: String): Long? = if (isNull(key)) null else optLong(key)
    private fun JSONObject.optNullableDouble(key: String): Double? = if (isNull(key)) null else optDouble(key)

    companion object { const val RETENTION_MS = 30L * 24L * 60L * 60L * 1000L }
}
