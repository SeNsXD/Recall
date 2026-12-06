package com.recall.app.data

import android.content.Context
import androidx.room.withTransaction
import com.recall.app.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class SmartNotesRepository(
    private val context: Context,
    private val db: RecallDatabase,
    private val smartNoteDao: SmartNoteDao = db.smartNoteDao(),
    private val smartFolderDao: SmartFolderDao = db.smartFolderDao(),
    val versionDao: SmartNoteVersionDao = db.smartNoteVersionDao(),
    private val annotationDao: SmartNoteAnnotationDao = db.smartNoteAnnotationDao(),
    private val recordLinkDao: RecordLinkDao = db.recordLinkDao(),
    private val bin: BinRepository? = null
) {
    companion object {
        const val CARD_KEY = "category-SmartNotes"
        const val CARD_TITLE = "Smart Notes"
        const val ROUTE_TAB = "SmartNotes"
    }

    // In-memory decrypted cache for notes unlocked in the current app session
    private val sessionUnlockedContent = ConcurrentHashMap<Long, String>()

    val allNotes: Flow<List<SmartNoteEntity>> = smartNoteDao.observeAllNotes()
    val unlockedNotes: Flow<List<SmartNoteEntity>> = smartNoteDao.observeUnlockedNotes()
    val allFolders: Flow<List<SmartFolderEntity>> = smartFolderDao.observeAllFolders()
    val pinnedUnlockedNotes: Flow<List<SmartNoteEntity>> = smartNoteDao.observePinnedUnlockedNotes()
    val totalCount: Flow<Int> = smartNoteDao.observeNotesCount()

    fun observeNote(id: Long): Flow<SmartNoteEntity?> = smartNoteDao.observeNoteById(id)

    suspend fun getNote(id: Long): SmartNoteEntity? = smartNoteDao.getNoteById(id)

    /**
     * Retrieve decrypted content for display or editing.
     * If the note is locked and has ciphertext, uses in-memory session cache or decrypts with Keystore.
     */
    fun getDecryptedContent(note: SmartNoteEntity): String {
        if (!note.isLocked) return note.content
        sessionUnlockedContent[note.id]?.let { return it }
        val cipher = note.encryptedContent
        if (!cipher.isNullOrBlank()) {
            val decrypted = SmartNoteSecrets.open(cipher)
            if (decrypted != null) {
                sessionUnlockedContent[note.id] = decrypted
                return decrypted
            }
        }
        return note.content
    }

    /**
     * Cache decrypted content in memory after successful biometric authentication.
     */
    fun unlockNoteInSession(noteId: Long, plainContent: String) {
        sessionUnlockedContent[noteId] = plainContent
    }

    /**
     * Clear decrypted cache for this note.
     */
    fun lockNoteInSession(noteId: Long) {
        sessionUnlockedContent.remove(noteId)
    }

    /**
     * Save or update a note.
     * When [note.isLocked] is true, protects content at rest using Keystore AES-GCM.
     * Saves a snapshot to version history if content changed substantially.
     */
    suspend fun saveNote(
        note: SmartNoteEntity,
        plainContent: String,
        autoVersion: Boolean = true
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val isNew = note.id <= 0L
        val existing = if (!isNew) smartNoteDao.getNoteById(note.id) else null

        val (storedContent, storedCipher) = if (note.isLocked) {
            val sealed = SmartNoteSecrets.seal(plainContent)
            // Mask plain content on disk when locked
            Pair("", sealed)
        } else {
            Pair(plainContent, null)
        }

        val updatedEntity = note.copy(
            content = storedContent,
            encryptedContent = storedCipher,
            updatedAt = now,
            createdAt = if (isNew) now else note.createdAt
        )

        val id = if (isNew) {
            smartNoteDao.insertNote(updatedEntity)
        } else {
            smartNoteDao.updateNote(updatedEntity)
            note.id
        }

        // Cache the plain content for immediate UI access
        sessionUnlockedContent[id] = plainContent

        // Automatic version history tracking
        if (autoVersion) {
            val existingPlain = existing?.let { getDecryptedContent(it) }.orEmpty()
            if (isNew || existingPlain != plainContent) {
                val latestVer = versionDao.getLatestVersionNumber(id) ?: 0
                val versionEntity = SmartNoteVersionEntity(
                    noteId = id,
                    title = note.title,
                    content = plainContent,
                    versionNumber = latestVer + 1,
                    timestamp = now,
                    summary = if (isNew) "Created note" else "Edited note"
                )
                versionDao.insertVersion(versionEntity)
            }
        }

        // Pictures follow the note: encrypted on disk while it is locked, normal files once it is unlocked
        runCatching { applyPictureProtection(id, note.isLocked, plainContent) }

        // Sync cross-entity links for [[Note Title]] or [[note:id]] references
        syncNoteLinks(id, plainContent)

        id
    }

    /**
     * Keeps the picture files of a note in step with its lock state.
     * Locked: every picture it shows is encrypted (the same Keystore key as the text).
     * Unlocked: its pictures go back to normal files, unless another locked note also shows the same picture.
     */
    private suspend fun applyPictureProtection(noteId: Long, locked: Boolean, plainContent: String) {
        val names = SmartNoteImageStore.referencedFiles(plainContent)
        if (names.isEmpty()) return
        if (locked) {
            names.forEach { SmartNoteImageStore.protect(context, it) }
            return
        }
        val encrypted = names.filter { SmartNoteImageStore.isProtected(context, it) }
        if (encrypted.isEmpty()) return
        val stillNeeded = picturesUsedByLockedNotes(excludingNoteId = noteId)
        encrypted.filter { it !in stillNeeded }.forEach { SmartNoteImageStore.unprotect(context, it) }
    }

    private suspend fun picturesUsedByLockedNotes(excludingNoteId: Long): Set<String> =
        smartNoteDao.getAllNotesSync()
            .filter { it.isLocked && it.id != excludingNoteId }
            .flatMap { SmartNoteImageStore.referencedFiles(getDecryptedContent(it)) }
            .toSet()

    private val lockedPicturesChecked = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * One pass per app run: notes that were locked before pictures were encrypted still have normal picture
     * files, so encrypt those now. Safe to repeat; files that are already encrypted are skipped.
     */
    suspend fun protectLockedNotePictures() = withContext(Dispatchers.IO) {
        if (!lockedPicturesChecked.compareAndSet(false, true)) return@withContext
        smartNoteDao.getAllNotesSync().filter { it.isLocked }.forEach { note ->
            runCatching {
                SmartNoteImageStore.referencedFiles(getDecryptedContent(note))
                    .forEach { SmartNoteImageStore.protect(context, it) }
            }
        }
    }

    suspend fun deleteNote(id: Long): Boolean = withContext(Dispatchers.IO) {
        sessionUnlockedContent.remove(id)
        // Normal path: the note goes to the Bin and can be restored for 30 days.
        if (bin != null) return@withContext bin.moveSmartNote(id)
        versionDao.deleteVersionsForNote(id)
        recordLinkDao.deleteAllForRecord(LinkedRecordType.NOTE.name, id)
        smartNoteDao.deleteById(id) > 0
    }

    /** Undo for "Move to Bin": takes the note back out of the Bin. */
    suspend fun undoDeleteNote(id: Long): Boolean = bin?.restoreLatestSmartNote(id) ?: false

    /**
     * Observe dynamic Smart Folder notes or regular folder notes.
     */
    fun observeFolderNotes(folder: SmartFolderEntity?): Flow<List<SmartNoteEntity>> {
        if (folder == null) return unlockedNotes
        if (!folder.isSmart) {
            return smartNoteDao.observeNotesByFolder(folder.id)
        }
        val rules = SmartFolderRules.fromJson(folder.rulesJson)
        return allNotes.map { list ->
            list.filter { note ->
                val plain = getDecryptedContent(note)
                rules.matches(note, plain)
            }
        }
    }

    // Version History
    fun observeVersions(noteId: Long): Flow<List<SmartNoteVersionEntity>> =
        versionDao.observeVersionsForNote(noteId)

    suspend fun restoreVersion(noteId: Long, version: SmartNoteVersionEntity): Boolean = withContext(Dispatchers.IO) {
        val current = smartNoteDao.getNoteById(noteId) ?: return@withContext false
        val currentPlain = getDecryptedContent(current)

        // Save current state as a new version first so restoration never loses work!
        val latestVer = versionDao.getLatestVersionNumber(noteId) ?: 0
        versionDao.insertVersion(
            SmartNoteVersionEntity(
                noteId = noteId,
                title = current.title,
                content = currentPlain,
                versionNumber = latestVer + 1,
                timestamp = System.currentTimeMillis(),
                summary = "Snapshot before restoring v${version.versionNumber}"
            )
        )

        // Apply older version
        saveNote(current.copy(title = version.title), version.content, autoVersion = true)
        true
    }

    // Backlinks & Cross-module links
    suspend fun getBacklinks(noteId: Long, title: String): List<SmartNoteBacklink> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SmartNoteBacklink>()

        // 1. In-text mentions from other Smart Notes: "[[title]]" or title mentions
        val allOtherNotes = smartNoteDao.getUnlockedNotesSync().filter { it.id != noteId }
        val searchToken = "[[$title]]"
        for (other in allOtherNotes) {
            val plain = getDecryptedContent(other)
            if (plain.contains(searchToken, ignoreCase = true) || (title.length > 3 && plain.contains(title, ignoreCase = true))) {
                val snippet = extractSnippet(plain, title)
                results.add(SmartNoteBacklink(LinkedRecordType.NOTE.name, other.id, other.title, snippet))
            }
        }

        // 2. Database record links via RecordLinkDao
        val links = recordLinkDao.getLinksForRecord(LinkedRecordType.NOTE.name, noteId)
        for (link in links) {
            val (otherType, otherId) = if (link.sourceType == LinkedRecordType.NOTE.name && link.sourceId == noteId) {
                Pair(link.targetType, link.targetId)
            } else {
                Pair(link.sourceType, link.sourceId)
            }
            if (results.none { it.sourceRecordType == otherType && it.sourceRecordId == otherId }) {
                val label = resolveRecordLabel(otherType, otherId)
                results.add(SmartNoteBacklink(otherType, otherId, label, "Linked Recall record"))
            }
        }

        results
    }

    private suspend fun resolveRecordLabel(type: String, id: Long): String {
        return runCatching {
            when (type) {
                LinkedRecordType.REMINDER.name -> db.reminderDao().get(id)?.title ?: "Reminder"
                LinkedRecordType.FILE.name -> db.fileDao().get(id)?.displayName ?: "File"
                LinkedRecordType.THING.name -> db.thingDao().get(id)?.name ?: "Location"
                LinkedRecordType.CUSTOM_ENTRY.name -> db.customLibraryDao().card(id)?.name ?: "Card Entry"
                LinkedRecordType.NOTE.name -> smartNoteDao.getNoteById(id)?.title ?: "Note"
                else -> type
            }
        }.getOrDefault(type)
    }

    private fun extractSnippet(text: String, keyword: String): String {
        val idx = text.indexOf(keyword, ignoreCase = true)
        if (idx < 0) return text.take(60)
        val start = (idx - 25).coerceAtLeast(0)
        val end = (idx + keyword.length + 25).coerceAtMost(text.length)
        return "..." + text.substring(start, end).replace("\n", " ") + "..."
    }

    private suspend fun syncNoteLinks(noteId: Long, content: String) {
        val matches = Regex("\\[\\[([^\\]]+)\\]\\]").findAll(content)
        for (match in matches) {
            val target = match.groupValues[1].trim()
            if (target.startsWith("file:", ignoreCase = true)) {
                target.removePrefix("file:").toLongOrNull()?.let { fileId ->
                    recordLinkDao.insertLink(RecordLinkEntity(LinkedRecordType.NOTE.name, noteId, LinkedRecordType.FILE.name, fileId))
                }
            } else if (target.startsWith("reminder:", ignoreCase = true)) {
                target.removePrefix("reminder:").toLongOrNull()?.let { reminderId ->
                    recordLinkDao.insertLink(RecordLinkEntity(LinkedRecordType.NOTE.name, noteId, LinkedRecordType.REMINDER.name, reminderId))
                }
            } else {
                // Link to another note by title
                val other = smartNoteDao.findNotesWithMatchingTitle(target, noteId).firstOrNull()
                if (other != null) {
                    recordLinkDao.insertLink(RecordLinkEntity(LinkedRecordType.NOTE.name, noteId, LinkedRecordType.NOTE.name, other.id))
                }
            }
        }
    }

    suspend fun suggestLinks(noteId: Long, content: String): List<SmartNoteEntity> = withContext(Dispatchers.IO) {
        val notes = smartNoteDao.getUnlockedNotesSync().filter { it.id != noteId }
        val suggestions = mutableListOf<SmartNoteEntity>()
        for (candidate in notes) {
            if (candidate.title.length > 2 && content.contains(candidate.title, ignoreCase = true)) {
                if (!content.contains("[[${candidate.title}]]", ignoreCase = true)) {
                    suggestions.add(candidate)
                }
            }
        }
        suggestions.take(5)
    }

    // Duplicate detection
    suspend fun detectDuplicates(): List<NoteDuplicateCandidate> = withContext(Dispatchers.IO) {
        val notes = smartNoteDao.getUnlockedNotesSync()
        val candidates = mutableListOf<NoteDuplicateCandidate>()

        for (i in 0 until notes.size) {
            for (j in (i + 1) until notes.size) {
                val n1 = notes[i]
                val n2 = notes[j]
                val c1 = getDecryptedContent(n1)
                val c2 = getDecryptedContent(n2)

                val exactTitle = n1.title.trim().equals(n2.title.trim(), ignoreCase = true)
                val exactContent = c1.trim() == c2.trim() && c1.isNotBlank()
                val similarity = SmartNoteMarkdownUtils.computeSimilarity(c1, c2)

                if (exactTitle && exactContent) {
                    candidates.add(NoteDuplicateCandidate(n1, n2, 1.0f, "Exact duplicate title and content"))
                } else if (exactTitle && similarity > 0.6f) {
                    candidates.add(NoteDuplicateCandidate(n1, n2, similarity, "Identical title with similar content"))
                } else if (similarity > 0.8f) {
                    candidates.add(NoteDuplicateCandidate(n1, n2, similarity, "Very high content similarity (${(similarity * 100).toInt()}%)"))
                }
            }
        }
        candidates
    }

    suspend fun mergeNotes(keepId: Long, duplicateId: Long): Boolean = withContext(Dispatchers.IO) {
        val keep = smartNoteDao.getNoteById(keepId) ?: return@withContext false
        val dup = smartNoteDao.getNoteById(duplicateId) ?: return@withContext false

        val keepPlain = getDecryptedContent(keep)
        val dupPlain = getDecryptedContent(dup)

        val mergedContent = keepPlain + "\n\n---\n*Merged from note: " + dup.title + "*\n\n" + dupPlain

        // Merge tags
        val tags1 = SmartFolderRules.parseTags(keep.tagsJson).toSet()
        val tags2 = SmartFolderRules.parseTags(dup.tagsJson).toSet()
        val mergedTagsJson = JSONArray((tags1 + tags2).toList()).toString()

        saveNote(keep.copy(tagsJson = mergedTagsJson), mergedContent, autoVersion = true)
        deleteNote(duplicateId)
        true
    }

    // Smart Folder Management
    suspend fun createFolder(name: String, isSmart: Boolean, rules: SmartFolderRules = SmartFolderRules(), icon: String? = null): Long =
        withContext(Dispatchers.IO) {
            smartFolderDao.insertFolder(
                SmartFolderEntity(
                    name = name,
                    isSmart = isSmart,
                    rulesJson = rules.toJson(),
                    iconName = icon
                )
            )
        }

    suspend fun updateFolder(folder: SmartFolderEntity): Boolean = withContext(Dispatchers.IO) {
        smartFolderDao.updateFolder(folder) > 0
    }

    suspend fun deleteFolder(folderId: Long): Boolean = withContext(Dispatchers.IO) {
        smartFolderDao.deleteById(folderId) > 0
    }

    // PDF Annotations
    fun observeAnnotationsForNote(noteId: Long): Flow<List<SmartNoteAnnotationEntity>> =
        annotationDao.observeAnnotationsForNote(noteId)

    fun observeAnnotationsForFile(fileId: Long): Flow<List<SmartNoteAnnotationEntity>> =
        annotationDao.observeAnnotationsForFile(fileId)

    suspend fun createAnnotation(
        noteId: Long?,
        fileId: Long,
        pageIndex: Int,
        text: String,
        comment: String? = null,
        rectJson: String? = null
    ): Long = withContext(Dispatchers.IO) {
        annotationDao.insertAnnotation(
            SmartNoteAnnotationEntity(
                noteId = noteId,
                fileId = fileId,
                pageIndex = pageIndex,
                selectedText = text,
                comment = comment,
                rectJson = rectJson
            )
        )
    }

    suspend fun deleteAnnotation(id: Long): Boolean = withContext(Dispatchers.IO) {
        annotationDao.deleteById(id) > 0
    }

    // Selective Backup & Markdown Export
    suspend fun exportMarkdown(notes: List<SmartNoteEntity>): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        for (note in notes) {
            val content = getDecryptedContent(note)
            sb.append("# ").append(note.title).append("\n\n")
            if (note.priority != SmartNotePriority.NONE.name) {
                sb.append("**Priority:** ").append(note.priority).append("\n")
            }
            val tags = SmartFolderRules.parseTags(note.tagsJson)
            if (tags.isNotEmpty()) {
                sb.append("**Tags:** ").append(tags.joinToString(", ") { "#$it" }).append("\n")
            }
            sb.append("\n").append(content).append("\n\n---\n\n")
        }
        sb.toString()
    }

    suspend fun createSelectiveBackupJson(
        selectedNoteIds: Set<Long>,
        selectedFolderIds: Set<Long>,
        includeVersions: Boolean
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("version", 1)
        root.put("timestamp", System.currentTimeMillis())

        val notesArr = JSONArray()
        val allNotesList = smartNoteDao.getAllNotesSync()
        for (note in allNotesList) {
            if (note.id in selectedNoteIds || (note.folderId != null && note.folderId in selectedFolderIds)) {
                val obj = JSONObject()
                obj.put("id", note.id)
                obj.put("title", note.title)
                obj.put("content", getDecryptedContent(note))
                obj.put("priority", note.priority)
                obj.put("folderId", note.folderId ?: JSONObject.NULL)
                obj.put("isPinned", note.isPinned)
                obj.put("tagsJson", note.tagsJson)
                obj.put("attachmentsJson", note.attachmentsJson)
                obj.put("createdAt", note.createdAt)
                obj.put("updatedAt", note.updatedAt)

                if (includeVersions) {
                    val vers = versionDao.getVersionsForNote(note.id)
                    val verArr = JSONArray()
                    for (v in vers) {
                        val vo = JSONObject()
                        vo.put("versionNumber", v.versionNumber)
                        vo.put("title", v.title)
                        vo.put("content", v.content)
                        vo.put("timestamp", v.timestamp)
                        vo.put("summary", v.summary ?: JSONObject.NULL)
                        verArr.put(vo)
                    }
                    obj.put("versions", verArr)
                }
                notesArr.put(obj)
            }
        }
        root.put("notes", notesArr)

        val foldersArr = JSONArray()
        val allFoldersList = smartFolderDao.getAllFoldersSync()
        for (folder in allFoldersList) {
            if (folder.id in selectedFolderIds) {
                val fo = JSONObject()
                fo.put("id", folder.id)
                fo.put("name", folder.name)
                fo.put("isSmart", folder.isSmart)
                fo.put("rulesJson", folder.rulesJson)
                fo.put("iconName", folder.iconName ?: JSONObject.NULL)
                foldersArr.put(fo)
            }
        }
        root.put("folders", foldersArr)

        root.toString()
    }

    suspend fun restoreSelectiveBackup(jsonString: String): Int = withContext(Dispatchers.IO) {
        val root = runCatching { JSONObject(jsonString) }.getOrNull() ?: return@withContext 0
        val notesArr = root.optJSONArray("notes") ?: JSONArray()
        val foldersArr = root.optJSONArray("folders") ?: JSONArray()
        var restoredCount = 0

        val folderIdMap = mutableMapOf<Long, Long>()

        // 1. Restore folders
        for (i in 0 until foldersArr.length()) {
            val fo = foldersArr.getJSONObject(i)
            val oldId = fo.optLong("id")
            val newId = smartFolderDao.insertFolder(
                SmartFolderEntity(
                    name = fo.getString("name"),
                    isSmart = fo.optBoolean("isSmart", false),
                    rulesJson = fo.optString("rulesJson", "{}"),
                    iconName = fo.optString("iconName", null)
                )
            )
            if (oldId > 0) folderIdMap[oldId] = newId
        }

        // 2. Restore notes
        for (i in 0 until notesArr.length()) {
            val no = notesArr.getJSONObject(i)
            val oldFolderId = if (no.isNull("folderId")) null else no.optLong("folderId")
            val mappedFolderId = oldFolderId?.let { folderIdMap[it] }

            val title = no.getString("title")
            val plainContent = no.getString("content")
            val priority = no.optString("priority", SmartNotePriority.NONE.name)
            val isPinned = no.optBoolean("isPinned", false)
            val tagsJson = no.optString("tagsJson", "[]")
            val attachmentsJson = no.optString("attachmentsJson", "[]")

            val noteEntity = SmartNoteEntity(
                title = title,
                content = plainContent,
                priority = priority,
                folderId = mappedFolderId,
                isPinned = isPinned,
                tagsJson = tagsJson,
                attachmentsJson = attachmentsJson,
                createdAt = no.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = no.optLong("updatedAt", System.currentTimeMillis())
            )
            val newNoteId = saveNote(noteEntity, plainContent, autoVersion = false)

            val verArr = no.optJSONArray("versions")
            if (verArr != null) {
                for (v in 0 until verArr.length()) {
                    val vo = verArr.getJSONObject(v)
                    versionDao.insertVersion(
                        SmartNoteVersionEntity(
                            noteId = newNoteId,
                            title = vo.optString("title", title),
                            content = vo.optString("content", plainContent),
                            versionNumber = vo.optInt("versionNumber", v + 1),
                            timestamp = vo.optLong("timestamp", System.currentTimeMillis()),
                            summary = vo.optString("summary", "Restored version")
                        )
                    )
                }
            }
            restoredCount++
        }
        restoredCount
    }
}
