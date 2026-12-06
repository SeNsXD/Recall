package com.recall.app.data

import android.net.Uri
import com.recall.app.data.local.FileDao
import com.recall.app.data.local.FileFolderDao
import com.recall.app.data.local.FileFolderEntity
import com.recall.app.data.local.FileItemEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

class FileRepository(private val dao: FileDao, private val folderDao: FileFolderDao, private val store: PermanentFileStore, private val bin: BinRepository) {
    var onFileImported: ((Long, File, String?, String) -> Unit)? = null
    /** Fired after every file is saved (indexed or not): (id, display title), so the Timeline can record it. */
    var onFileAdded: ((Long, String) -> Unit)? = null
    var onFileDeleted: ((Long) -> Unit)? = null

    fun observeAll():Flow<List<FileItemEntity>> = dao.observeAll()
    fun observeFolders(): Flow<List<FileFolderEntity>> = folderDao.observeAll()
    suspend fun folderByName(name: String): FileFolderEntity? = folderDao.getByName(name)
    suspend fun createFolder(name: String): Long = com.recall.app.backup.RecallDataGate.access {
        val clean = name.trim()
        require(clean.isNotEmpty() && clean.length <= 60 && clean.none(Char::isISOControl))
        folderDao.insert(FileFolderEntity(name = clean, createdAt = System.currentTimeMillis()))
    }
    suspend fun renameFolder(id: Long, name: String): Boolean = com.recall.app.backup.RecallDataGate.access {
        val clean = name.trim()
        require(clean.isNotEmpty() && clean.length <= 60 && clean.none(Char::isISOControl))
        folderDao.rename(id, clean) == 1
    }
    suspend fun moveFiles(ids: Set<Long>, folderId: Long?): Int = com.recall.app.backup.RecallDataGate.access {
        if (folderId != null) require(folderDao.get(folderId) != null) { "This folder is no longer available" }
        val cleanIds = ids.distinct().filter { it > 0L }
        if (cleanIds.isEmpty()) 0 else dao.moveToFolder(cleanIds, folderId)
    }
    suspend fun deleteFolder(id: Long): Boolean {
        val deletedIds = bin.moveFolder(id) ?: return false
        deletedIds.forEach { onFileDeleted?.invoke(it) }
        return true
    }
    fun search(q:String):Flow<List<FileItemEntity>> = dao.search("%"+q.replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%")
    fun file(path:String):File=store.file(path)
    suspend fun get(id:Long)=dao.get(id)
    suspend fun import(uri: Uri, title: String? = null, description: String? = null, folderId: Long? = null, indexForSearch: Boolean = true, mimeTypeHint: String? = null): Long = com.recall.app.backup.RecallDataGate.access {
        require(folderId == null || folderDao.get(folderId) != null) { "This folder is no longer available" }
        val copied = store.copyIn(uri)
        return@access try {
            val mimeType = copied.mimeType ?: mimeTypeHint
            val newId = dao.insert(FileItemEntity(displayName = copied.displayName, title = title, description = description, mimeType = mimeType, filePath = copied.relativePath, sizeBytes = copied.sizeBytes, createdAt = System.currentTimeMillis(), folderId = folderId))
            onFileAdded?.invoke(newId, title?.takeIf { it.isNotBlank() } ?: copied.displayName)
            if (indexForSearch) onFileImported?.invoke(newId, store.file(copied.relativePath), mimeType, copied.displayName)
            newId
        } catch (t: Throwable) {
            store.delete(copied.relativePath)
            throw t
        }
    }
    suspend fun importText(text: String, displayName: String, title: String? = null, description: String? = null, folderId: Long? = null, indexForSearch: Boolean = true): Long = com.recall.app.backup.RecallDataGate.access {
        require(folderId == null || folderDao.get(folderId) != null) { "This folder is no longer available" }
        val copied = store.saveText(text, displayName)
        return@access try {
            val id = dao.insert(FileItemEntity(displayName = copied.displayName, title = title, description = description,
                mimeType = copied.mimeType, filePath = copied.relativePath, sizeBytes = copied.sizeBytes,
                createdAt = System.currentTimeMillis(), folderId = folderId))
            onFileAdded?.invoke(id, title?.takeIf { it.isNotBlank() } ?: copied.displayName)
            if (indexForSearch) onFileImported?.invoke(id, store.file(copied.relativePath), copied.mimeType, copied.displayName)
            id
        } catch (t: Throwable) {
            store.delete(copied.relativePath)
            throw t
        }
    }
    /** Removes a row and its private copy after an explicit move into another Recall category. */
    suspend fun removePermanently(id: Long): Boolean = com.recall.app.backup.RecallDataGate.access {
        val item = dao.get(id) ?: return@access false
        if (dao.delete(id) <= 0) return@access false
        store.delete(item.filePath)
        onFileDeleted?.invoke(id)
        true
    }
    suspend fun delete(id:Long): Unit = com.recall.app.backup.RecallDataGate.access { 
        bin.moveFile(id)
        onFileDeleted?.invoke(id)
        Unit 
    }
    suspend fun moveToBinForUndo(id: Long): Long? = com.recall.app.backup.RecallDataGate.access {
        bin.moveFileForUndo(id)?.also { onFileDeleted?.invoke(id) }
    }
    suspend fun restoreFromBin(binId: Long): Boolean = bin.restore(binId)
    suspend fun discardBinItem(binId: Long): Boolean = bin.deletePermanently(binId)
    suspend fun cleanup()=com.recall.app.backup.RecallDataGate.access { store.cleanup(dao.filePaths() + bin.retainedFilePaths().filter { it.startsWith("files/") }) }
}
