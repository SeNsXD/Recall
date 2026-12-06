package com.recall.app.data

import android.content.Context
import android.net.Uri
import com.recall.app.data.local.FileItemEntity
import com.recall.app.data.local.KnowledgeType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SharedVaultInput(val uri: Uri, val title: String, val mimeType: String?)

enum class SharedVaultCategory(val label: String, val reason: String) {
    PASSWORDS("Passwords", "Credential-related content"),
    RECEIPTS("Receipts", "Looks like a receipt or invoice"),
    SUBSCRIPTIONS("Subscriptions", "Looks like a renewal or subscription"),
    WARRANTIES("Warranties", "Looks like warranty information"),
    IMAGES("Images", "Image file"),
    VIDEOS("Videos", "Video file"),
    PDF("PDFs", "PDF document"),
    FILES("Files", "File shared to Recall"),
    TEXT("Text", "Text shared to Recall");

    companion object {
        fun parse(value: String?): SharedVaultCategory? = entries.firstOrNull { it.name == value }
    }
}

data class SharedVaultSuggestion(val category: SharedVaultCategory, val reason: String = category.reason)
data class SharedVaultSaveResult(val count: Int, val folderNames: List<String>)
data class SharedVaultRouteResult(val message: String, val undoToken: String)
data class SharedVaultOrganizeResult(
    val organized: Int,
    val remaining: Int,
    val moves: List<String> = emptyList(),
    val undoToken: String? = null,
)

data class SharedVaultHistoryRecord(
    val id: String,
    val itemId: Long,
    val itemName: String,
    val category: SharedVaultCategory,
    val destinationLabel: String,
    val timestamp: Long,
    val undoToken: String,
)

private enum class UndoDestination { BIN, FOLDER, KNOWLEDGE, PASSWORD, MEMORY }
private data class SharedVaultUndoRecord(
    val itemId: Long,
    val category: SharedVaultCategory,
    val destination: UndoDestination,
    val sourceFolderId: Long?,
    val binId: Long? = null,
    val destinationId: Long? = null,
    val passwordId: String? = null,
)

/** Private inbox for Android shares. Classification hints contain category names only, never OCR text. */
class SharedVaultRepository(
    context: Context,
    private val files: FileRepository,
    private val knowledge: KnowledgeRepository,
    private val passwords: PasswordVaultRepository,
    private val memories: MemoryRepository,
    private val ocr: OcrEngine,
) {
    private val prefs = context.applicationContext.getSharedPreferences("recall_shared_vault", Context.MODE_PRIVATE)
    private val folderMutex = Mutex()
    private val routingMutex = Mutex()
    private val undoRecords = mutableMapOf<String, List<SharedVaultUndoRecord>>()
    private val folderId = MutableStateFlow<Long?>(null)
    private val _suggestions = MutableStateFlow(loadSuggestions())
    val suggestions: MutableStateFlow<Map<Long, SharedVaultSuggestion>> = _suggestions
    private val _history = MutableStateFlow(loadHistory())
    val history: MutableStateFlow<List<SharedVaultHistoryRecord>> = _history
    val items: Flow<List<FileItemEntity>> = combine(files.observeAll(), folderId) { all, id ->
        if (id == null) emptyList() else all.filter { it.folderId == id }
    }
    fun categoryFor(item: FileItemEntity): SharedVaultCategory = _suggestions.value[item.id]?.category ?: classify(item, "").category
    fun suggestionFor(item: FileItemEntity): SharedVaultSuggestion = _suggestions.value[item.id] ?: classify(item, "")

    suspend fun ensureFolder() {
        folderMutex.withLock {
            val existing = files.folderByName(INTERNAL_FOLDER_NAME)
            val id = existing?.id ?: files.createFolder(INTERNAL_FOLDER_NAME)
            folderId.value = id
            pruneSuggestions(files.observeAll().first().filter { it.folderId == id }.map { it.id }.toSet())
        }
    }

    /**
     * Zero-data-loss migration from legacy Vault / Shared Vault into Documents:
     * Moves any items remaining in the internal Shared Vault staging folder into a visible "Shared"
     * folder inside Documents so every user file and folder is preserved and accessible.
     */
    suspend fun migrateStagedItemsToDocuments() {
        ensureFolder()
        val stagingId = folderId.value ?: return
        val stagedIds = files.observeAll().first()
            .filter { it.folderId == stagingId }
            .map { it.id }
            .toSet()
        if (stagedIds.isEmpty()) return
        val targetFolderId = getOrCreateFolder(SHARED_FILES_FOLDER)
        files.moveFiles(stagedIds, targetFolderId)
        stagedIds.forEach { removeSuggestion(it) }
    }

    /** Copies every shared item first, analyzes it, and auto-routes it into its dedicated Shared Vault folder. */
    suspend fun saveCapture(
        sharedFiles: List<SharedVaultInput>,
        sharedText: String?,
        title: String,
        description: String?,
    ): Int = saveCaptureWithDetails(sharedFiles, sharedText, title, description).count

    suspend fun saveCaptureWithDetails(
        sharedFiles: List<SharedVaultInput>,
        sharedText: String?,
        title: String,
        description: String?,
    ): SharedVaultSaveResult {
        ensureFolder()
        val stagingFolder = folderId.value ?: error("Shared Vault is unavailable")
        val savedIds = mutableListOf<Long>()
        try {
            for (input in sharedFiles) {
                savedIds += files.import(
                    input.uri,
                    title = if (sharedFiles.size == 1 && sharedText.isNullOrBlank()) title else null,
                    description = description,
                    folderId = stagingFolder,
                    indexForSearch = false,
                    mimeTypeHint = input.mimeType,
                )
            }
            if (!sharedText.isNullOrBlank()) {
                val textTitle = if (sharedFiles.isEmpty()) title else "Shared text"
                savedIds += files.importText(
                    sharedText,
                    textTitle,
                    title = textTitle,
                    description = description,
                    folderId = stagingFolder,
                    indexForSearch = false,
                )
            }
        } catch (t: Throwable) {
            savedIds.forEach { runCatching { files.removePermanently(it) } }
            throw t
        }

        // OCR is on-device and used only to choose a category. Extracted words are discarded.
        val destinationFolders = linkedSetOf<String>()
        savedIds.forEach { id ->
            val item = files.get(id) ?: return@forEach
            val sourceText = if (item.mimeType.orEmpty().startsWith("text/")) {
                runCatching { readTextSample(files.file(item.filePath), MAX_ANALYSIS_CHARS) }.getOrDefault("")
            } else ""
            val imageText = if (item.mimeType.orEmpty().startsWith("image/") && item.sizeBytes <= MAX_OCR_FILE_BYTES) {
                try {
                    ocr.read(files.file(item.filePath)).take(MAX_ANALYSIS_CHARS)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { "" }
            } else ""
            val pdfText = if ((item.mimeType.equals("application/pdf", true) || item.displayName.endsWith(".pdf", true)) &&
                item.sizeBytes <= MAX_PDF_ANALYSIS_BYTES) {
                try {
                    ocr.readPdf(files.file(item.filePath), maxChars = MAX_ANALYSIS_CHARS)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { "" }
            } else ""
            val docxText = if ((item.mimeType.equals(DOCX_MIME, true) || item.displayName.endsWith(".docx", true)) &&
                item.sizeBytes <= MAX_DOCX_ANALYSIS_BYTES) {
                try {
                    readDocxText(files.file(item.filePath))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { "" }
            } else ""
            val analyzedText = "$sourceText\n$imageText\n$pdfText\n$docxText"
            val suggestion = classify(item, "$title\n$analyzedText")
            val targetFolderName = dedicatedFolderFor(suggestion.category)
            val moved = runCatching {
                val targetFolderId = getOrCreateFolder(targetFolderName)
                files.moveFiles(setOf(id), targetFolderId) == 1
            }.getOrDefault(false)
            if (moved) {
                destinationFolders += targetFolderName
                removeSuggestion(id)
            } else {
                // Keep in legacy staging folder if move fails unexpectedly.
                putSuggestion(id, suggestion)
            }
        }
        return SharedVaultSaveResult(
            count = savedIds.size,
            folderNames = destinationFolders.toList(),
        )
    }

    /** Sends a reviewed item to its existing Recall destination. Password notes/images are encrypted. */
    suspend fun route(id: Long, category: SharedVaultCategory): SharedVaultRouteResult = routingMutex.withLock {
        val item = files.get(id)
        val name = item?.title?.ifBlank { null } ?: item?.displayName ?: "Shared item"
        val (message, record) = routeLocked(id, category)
        val token = UUID.randomUUID().toString()
        undoRecords[token] = listOf(record)
        recordHistory(id, name, category, destinationLabel(category), token)
        SharedVaultRouteResult(message, token)
    }

    private suspend fun routeLocked(id: Long, category: SharedVaultCategory): Pair<String, SharedVaultUndoRecord> {
        val item = files.get(id) ?: error("This shared item is no longer available")
        val sourceCategory = categoryFor(item)
        var binId: Long? = null
        var destinationId: Long? = null
        val destination = when (category) {
            SharedVaultCategory.RECEIPTS, SharedVaultCategory.WARRANTIES, SharedVaultCategory.SUBSCRIPTIONS -> UndoDestination.KNOWLEDGE
            SharedVaultCategory.PASSWORDS -> UndoDestination.PASSWORD
            SharedVaultCategory.TEXT -> UndoDestination.MEMORY
            else -> UndoDestination.FOLDER
        }
        when (category) {
            SharedVaultCategory.RECEIPTS -> {
                destinationId = knowledge.importSharedVaultFile(files.file(item.filePath), KnowledgeType.RECEIPT, item.title ?: item.displayName)
            }
            SharedVaultCategory.WARRANTIES -> {
                val source = files.file(item.filePath)
                val text = readDocumentText(item, source)
                val details = SharedVaultDetailParser.warranty(text, item.title ?: item.displayName)
                destinationId = knowledge.importSharedVaultWarranty(source, item.title ?: item.displayName, details)
            }
            SharedVaultCategory.SUBSCRIPTIONS -> {
                val source = files.file(item.filePath)
                val text = readDocumentText(item, source)
                val candidate = SharedVaultDetailParser.subscription(text, item.title ?: item.displayName)
                destinationId = knowledge.importSharedVaultSubscription(source, item.title ?: item.displayName, candidate)
            }
            SharedVaultCategory.PASSWORDS -> {
                val source = files.file(item.filePath)
                val saved = when {
                    item.mimeType.orEmpty().startsWith("text/") -> {
                        check(item.sizeBytes <= MAX_PASSWORD_TEXT_BYTES) { "This shared text is too large for a protected note" }
                        val text = source.readText(Charsets.UTF_8)
                        passwords.saveSharedText(item.title ?: item.displayName, text)
                    }
                    item.mimeType.orEmpty().startsWith("image/") -> passwords.saveSharedImage(item.title ?: item.displayName, source)
                    else -> error("For safety, only shared text and images can be saved directly to Passwords. This item is still in Shared Vault.")
                }
                val passwordId = saved.id
                binId = files.moveToBinForUndo(id) ?: run {
                    passwords.delete(passwordId)
                    error("This shared item is no longer available")
                }
                removeSuggestion(id)
                return "Saved securely to Passwords" to SharedVaultUndoRecord(
                    itemId = id, category = sourceCategory, destination = destination, sourceFolderId = item.folderId,
                    binId = binId, passwordId = passwordId,
                )
            }
            SharedVaultCategory.TEXT -> {
                val text = sourceText(files.file(item.filePath))
                require(text.isNotBlank()) { "This shared text is empty" }
                destinationId = memories.create(title = "Shared Vault text", note = text, category = "Shared Vault")
            }
            else -> {
                val folderName = when (category) {
                    SharedVaultCategory.IMAGES -> "Shared Images"
                    SharedVaultCategory.VIDEOS -> "Shared Videos"
                    SharedVaultCategory.PDF -> "Shared PDFs"
                    else -> "Shared Files"
                }
                val targetFolder = getOrCreateFolder(folderName)
                val moved = files.moveFiles(setOf(id), targetFolder)
                check(moved == 1) { "Couldn't move this item to Files" }
            }
        }
        if (destination != UndoDestination.FOLDER) {
            binId = files.moveToBinForUndo(id) ?: run {
                when (destination) {
                    UndoDestination.KNOWLEDGE -> destinationId?.let { knowledge.removePermanently(it) }
                    UndoDestination.MEMORY -> destinationId?.let { memories.removePermanently(it) }
                    else -> Unit
                }
                error("This shared item is no longer available")
            }
        }
        removeSuggestion(id)
        val label = destinationLabel(category)
        val message = when (category) {
            SharedVaultCategory.PASSWORDS -> "Saved securely to Passwords"
            SharedVaultCategory.TEXT -> "Saved as a sticky note titled Shared Vault text"
            else -> "Moved to $label"
        }
        return message to SharedVaultUndoRecord(
            itemId = id,
            category = sourceCategory,
            destination = destination,
            sourceFolderId = item.folderId,
            binId = binId,
            destinationId = destinationId,
        )
    }

    /** Organizes a visible inbox selection using each item's on-device category suggestion. */
    suspend fun organize(ids: Collection<Long>): SharedVaultOrganizeResult {
        return routingMutex.withLock {
            var organized = 0
            var remaining = 0
            val records = mutableListOf<SharedVaultUndoRecord>()
            val moves = mutableListOf<String>()
            ids.distinct().forEach { id ->
                try {
                    val item = files.get(id) ?: return@forEach
                    val category = categoryFor(item)
                    val (_, record) = routeLocked(id, category)
                    records += record
                    moves += "${item.title?.ifBlank { null } ?: item.displayName} → ${destinationLabel(category)}"
                    organized++
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep any item that cannot be safely routed in Shared Vault for manual review.
                    remaining++
                }
            }
            val undoToken = records.takeIf { it.isNotEmpty() }?.let {
                UUID.randomUUID().toString().also { token -> undoRecords[token] = it }
            }
            if (undoToken != null) {
                records.forEachIndexed { idx, record ->
                    val moveStr = moves.getOrNull(idx)
                    val name = moveStr?.substringBefore(" → ") ?: "Shared item"
                    val cat = record.category
                    recordHistory(record.itemId, name, cat, destinationLabel(cat), undoToken)
                }
            }
            SharedVaultOrganizeResult(organized, remaining, moves, undoToken)
        }
    }

    private fun sourceText(file: File): String = file.readText(Charsets.UTF_8)

    /** Extracts only a small on-device text sample used to fill the destination card's existing fields. */
    private suspend fun readDocumentText(item: FileItemEntity, file: File): String {
        val mime = item.mimeType.orEmpty().lowercase()
        val name = item.displayName.lowercase()
        return try {
            when {
                mime.startsWith("text/") || name.endsWith(".txt") || name.endsWith(".csv") || name.endsWith(".md") || name.endsWith(".log") ->
                    withContext(Dispatchers.IO) { readTextSample(file, MAX_ANALYSIS_CHARS) }
                mime.startsWith("image/") || name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp") ->
                    if (item.sizeBytes <= MAX_OCR_FILE_BYTES) ocr.read(file).take(MAX_ANALYSIS_CHARS) else ""
                mime.equals("application/pdf", true) || name.endsWith(".pdf") ->
                    if (item.sizeBytes <= MAX_PDF_ANALYSIS_BYTES) ocr.readPdf(file, maxChars = MAX_ANALYSIS_CHARS) else ""
                mime == DOCX_MIME || name.endsWith(".docx") ->
                    if (item.sizeBytes <= MAX_DOCX_ANALYSIS_BYTES) readDocxText(file) else ""
                else -> ""
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ""
        }
    }

    private suspend fun readDocxText(file: File): String = DocxTextReader.read(file, MAX_ANALYSIS_CHARS)

    suspend fun moveToBin(id: Long): SharedVaultRouteResult = routingMutex.withLock {
        val item = files.get(id) ?: error("This shared item is no longer available")
        val binId = files.moveToBinForUndo(id) ?: error("This shared item is no longer available")
        val category = categoryFor(item)
        removeSuggestion(id)
        val token = UUID.randomUUID().toString()
        undoRecords[token] = listOf(SharedVaultUndoRecord(id, category, UndoDestination.BIN, item.folderId, binId = binId))
        SharedVaultRouteResult("Moved to Bin", token)
    }

    private suspend fun undoLocked(token: String): Boolean {
        val records = undoRecords[token] ?: return false
        records.asReversed().forEach { record ->
            when (record.destination) {
                UndoDestination.BIN -> Unit
                UndoDestination.FOLDER -> check(files.moveFiles(setOf(record.itemId), record.sourceFolderId) == 1) { "Couldn't restore this item to Shared Vault" }
                UndoDestination.KNOWLEDGE -> check(record.destinationId?.let { knowledge.removePermanently(it) } == true) { "Couldn't undo this category move" }
                UndoDestination.PASSWORD -> check(record.passwordId?.let { passwords.delete(it); true } == true) { "Couldn't undo this password save" }
                UndoDestination.MEMORY -> check(record.destinationId?.let { memories.removePermanently(it) } == true) { "Couldn't undo this sticky note" }
            }
            if (record.binId != null) check(files.restoreFromBin(record.binId)) { "Couldn't restore the original shared item" }
            putSuggestion(record.itemId, SharedVaultSuggestion(record.category))
        }
        undoRecords.remove(token)
        return true
    }

    suspend fun undo(token: String): Boolean = routingMutex.withLock {
        undoLocked(token)
    }

    suspend fun commit(token: String): Boolean = routingMutex.withLock {
        val records = undoRecords[token] ?: return@withLock false
        records.forEach { record ->
            record.binId?.let { check(files.discardBinItem(it)) { "Couldn't finish moving an item out of Shared Vault" } }
        }
        undoRecords.remove(token)
        true
    }

    private fun destinationLabel(category: SharedVaultCategory): String = when (category) {
        SharedVaultCategory.IMAGES -> "Images in Documents"
        SharedVaultCategory.VIDEOS -> "Videos in Documents"
        SharedVaultCategory.PDF -> "PDFs in Documents"
        SharedVaultCategory.FILES -> "Documents"
        SharedVaultCategory.TEXT -> "Sticky note"
        else -> category.label
    }

    private suspend fun getOrCreateFolder(name: String): Long = folderMutex.withLock {
        files.folderByName(name)?.id ?: files.createFolder(name)
    }

    private fun classify(item: FileItemEntity, content: String): SharedVaultSuggestion {
        val sample = (item.displayName + "\n" + item.title.orEmpty() + "\n" + content).lowercase()
        val category = when {
            PASSWORD_TERMS.any(sample::contains) -> SharedVaultCategory.PASSWORDS
            RECEIPT_TERMS.any(sample::contains) -> SharedVaultCategory.RECEIPTS
            WARRANTY_TERMS.any(sample::contains) -> SharedVaultCategory.WARRANTIES
            SUBSCRIPTION_TERMS.any(sample::contains) -> SharedVaultCategory.SUBSCRIPTIONS
            item.mimeType.orEmpty().startsWith("image/") -> SharedVaultCategory.IMAGES
            item.mimeType.orEmpty().startsWith("video/") -> SharedVaultCategory.VIDEOS
            item.mimeType.equals("application/pdf", true) || item.displayName.endsWith(".pdf", true) -> SharedVaultCategory.PDF
            item.mimeType.orEmpty().startsWith("text/") -> SharedVaultCategory.TEXT
            else -> SharedVaultCategory.FILES
        }
        return SharedVaultSuggestion(category)
    }

    private fun readTextSample(file: File, maxChars: Int): String = file.inputStream().bufferedReader(Charsets.UTF_8).use { reader ->
        val buffer = CharArray(maxChars)
        val count = reader.read(buffer)
        if (count <= 0) "" else String(buffer, 0, count)
    }

    private fun loadSuggestions(): Map<Long, SharedVaultSuggestion> = runCatching {
        val obj = JSONObject(prefs.getString(SUGGESTIONS_KEY, "{}") ?: "{}")
        buildMap {
            obj.keys().forEach { key ->
                val id = key.toLongOrNull() ?: return@forEach
                val category = SharedVaultCategory.parse(obj.optString(key)) ?: return@forEach
                put(id, SharedVaultSuggestion(category))
            }
        }
    }.getOrDefault(emptyMap())

    @Synchronized private fun putSuggestion(id: Long, suggestion: SharedVaultSuggestion) {
        _suggestions.value = _suggestions.value + (id to suggestion)
        persistSuggestions()
    }

    @Synchronized private fun removeSuggestion(id: Long) {
        _suggestions.value = _suggestions.value - id
        persistSuggestions()
    }

    @Synchronized private fun pruneSuggestions(validIds: Set<Long>) {
        val next = _suggestions.value.filterKeys { it in validIds }
        if (next != _suggestions.value) {
            _suggestions.value = next
            persistSuggestions()
        }
    }

    suspend fun undoHistoryItem(historyId: String): Boolean = routingMutex.withLock {
        val record = _history.value.firstOrNull { it.id == historyId } ?: return@withLock false
        val success = undoLocked(record.undoToken)
        if (success) {
            _history.value = _history.value.filterNot { it.id == historyId }
            persistHistory()
        }
        return@withLock success
    }

    suspend fun reRouteHistoryItem(historyId: String, newCategory: SharedVaultCategory): SharedVaultRouteResult? = routingMutex.withLock {
        val historyRecord = _history.value.firstOrNull { it.id == historyId } ?: return@withLock null
        val id = historyRecord.itemId
        val name = historyRecord.itemName
        undoLocked(historyRecord.undoToken)
        _history.value = _history.value.filterNot { it.id == historyId }
        persistHistory()
        val (message, record) = routeLocked(id, newCategory)
        val token = UUID.randomUUID().toString()
        undoRecords[token] = listOf(record)
        recordHistory(id, name, newCategory, destinationLabel(newCategory), token)
        SharedVaultRouteResult(message, token)
    }

    @Synchronized
    fun clearHistory() {
        _history.value = emptyList()
        prefs.edit().remove(HISTORY_KEY).apply()
    }

    private fun loadHistory(): List<SharedVaultHistoryRecord> = runCatching {
        val array = JSONArray(prefs.getString(HISTORY_KEY, "[]") ?: "[]")
        val now = System.currentTimeMillis()
        val list = mutableListOf<SharedVaultHistoryRecord>()
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val ts = o.optLong("timestamp", 0L)
            if (now - ts <= MAX_HISTORY_AGE_MS) {
                val cat = SharedVaultCategory.parse(o.optString("category")) ?: SharedVaultCategory.FILES
                list.add(
                    SharedVaultHistoryRecord(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        itemId = o.optLong("itemId"),
                        itemName = o.optString("itemName", "Shared item"),
                        category = cat,
                        destinationLabel = o.optString("destinationLabel", cat.label),
                        timestamp = ts,
                        undoToken = o.optString("undoToken")
                    )
                )
            }
        }
        list.sortedByDescending { it.timestamp }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun recordHistory(
        itemId: Long,
        itemName: String,
        category: SharedVaultCategory,
        destinationLabel: String,
        undoToken: String
    ) {
        val record = SharedVaultHistoryRecord(
            id = UUID.randomUUID().toString(),
            itemId = itemId,
            itemName = itemName,
            category = category,
            destinationLabel = destinationLabel,
            timestamp = System.currentTimeMillis(),
            undoToken = undoToken
        )
        val now = System.currentTimeMillis()
        val updated = (listOf(record) + _history.value).filter { now - it.timestamp <= MAX_HISTORY_AGE_MS }
        _history.value = updated
        persistHistory()
    }

    private fun persistHistory() {
        val array = JSONArray()
        _history.value.forEach { rec ->
            val o = JSONObject()
                .put("id", rec.id)
                .put("itemId", rec.itemId)
                .put("itemName", rec.itemName)
                .put("category", rec.category.name)
                .put("destinationLabel", rec.destinationLabel)
                .put("timestamp", rec.timestamp)
                .put("undoToken", rec.undoToken)
            array.put(o)
        }
        prefs.edit().putString(HISTORY_KEY, array.toString()).apply()
    }

    private fun persistSuggestions() {
        val obj = JSONObject()
        _suggestions.value.forEach { (id, suggestion) -> obj.put(id.toString(), suggestion.category.name) }
        prefs.edit().putString(SUGGESTIONS_KEY, obj.toString()).apply()
    }

    companion object {
        const val CARD_KEY = "category-SharedVault"
        const val CARD_TITLE = "Documents"
        const val ROUTE_TAB = "Documents"
        const val INTERNAL_FOLDER_NAME = "__recall_internal_shared_vault__"
        const val SHARED_IMAGES_FOLDER = "Shared Images"
        const val SHARED_VIDEOS_FOLDER = "Shared Videos"
        const val SHARED_PDFS_FOLDER = "Shared PDFs"
        const val SHARED_TEXT_FOLDER = "Shared Text"
        const val SHARED_FILES_FOLDER = "Shared Files"
        val DEDICATED_SHARED_FOLDERS: Set<String> = setOf(
            SHARED_IMAGES_FOLDER,
            SHARED_VIDEOS_FOLDER,
            SHARED_PDFS_FOLDER,
            SHARED_TEXT_FOLDER,
            SHARED_FILES_FOLDER,
        )

        fun isSharedFolderName(name: String): Boolean {
            val trimmed = name.trim()
            return trimmed == INTERNAL_FOLDER_NAME ||
                DEDICATED_SHARED_FOLDERS.any { it.equals(trimmed, ignoreCase = true) }
        }

        fun dedicatedFolderFor(category: SharedVaultCategory): String = when (category) {
            SharedVaultCategory.IMAGES -> SHARED_IMAGES_FOLDER
            SharedVaultCategory.VIDEOS -> SHARED_VIDEOS_FOLDER
            SharedVaultCategory.PDF -> SHARED_PDFS_FOLDER
            SharedVaultCategory.TEXT -> SHARED_TEXT_FOLDER
            SharedVaultCategory.PASSWORDS,
            SharedVaultCategory.RECEIPTS,
            SharedVaultCategory.SUBSCRIPTIONS,
            SharedVaultCategory.WARRANTIES,
            SharedVaultCategory.FILES -> SHARED_FILES_FOLDER
        }

        private const val SUGGESTIONS_KEY = "category_suggestions"
        private const val HISTORY_KEY = "vault_history"
        private const val MAX_HISTORY_AGE_MS = 30L * 24 * 60 * 60 * 1000L
        private const val MAX_ANALYSIS_CHARS = 8_000
        private const val MAX_PASSWORD_TEXT_BYTES = 400_000L
        private const val MAX_OCR_FILE_BYTES = 15L * 1024L * 1024L
        private const val MAX_PDF_ANALYSIS_BYTES = 30L * 1024L * 1024L
        private const val MAX_DOCX_ANALYSIS_BYTES = 20L * 1024L * 1024L
        private const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        private val PASSWORD_TERMS = listOf("password", "passcode", "login credentials", "username:", "one-time password", "otp code", "secret key")
        private val RECEIPT_TERMS = listOf("receipt", "invoice", "subtotal", "grand total", "amount paid", "tax invoice")
        private val WARRANTY_TERMS = listOf("warranty", "guarantee", "warranty period", "warranty expires")
        private val SUBSCRIPTION_TERMS = listOf(
            "subscription", "renews", "renewal", "next bill", "next billing", "next payment", "next charge",
            "billing cycle", "auto-renew", "auto renew", "recurring payment", "membership", "per week",
            "per month", "monthly plan", "monthly subscription", "billed monthly", "per year", "autopay",
        )
    }
}
