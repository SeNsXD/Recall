package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageBreakdown(
    val databaseBytes: Long,
    val thingPhotoBytes: Long,
    val dropBytes: Long,
    val fileBytes: Long = 0,
    val knowledgeBytes: Long = 0,
    val otherBytes: Long,
) {
    val totalBytes: Long
        get() = databaseBytes + thingPhotoBytes + dropBytes + fileBytes + knowledgeBytes + otherBytes
}

class RecallStorage(context: Context) {
    private val app = context.applicationContext

    suspend fun measure(): StorageBreakdown = withContext(Dispatchers.IO) {
        val databaseDirectory = app.getDatabasePath("recall.db").parentFile
            ?: File(app.dataDir, "databases")
        val photos = File(app.filesDir, "thing_photos")
        val captures = File(app.filesDir, "drop")
        val files = File(app.filesDir, "files")
        val screenshots = File(app.filesDir, "screenshots")
        val receipts = File(app.filesDir, "receipts")

        val databaseBytes = size(databaseDirectory)
        val photoBytes = size(photos)
        val captureBytes = size(captures)
        val fileBytes = size(files)
        val knowledgeBytes = size(screenshots) + size(receipts)
        val categorizedBytes = databaseBytes + photoBytes + captureBytes + fileBytes + knowledgeBytes

        // dataDir includes the app's files, databases, preferences, caches, and no-backup data.
        // Subtract the categorized folders to avoid counting them twice.
        val uncategorizedInternalBytes = (size(app.dataDir) - categorizedBytes).coerceAtLeast(0L)
        val appExternalDirectories = (
            app.getExternalFilesDirs(null).orEmpty().filterNotNull() +
                app.externalCacheDirs.orEmpty().filterNotNull() +
                app.externalMediaDirs.orEmpty().filterNotNull()
            ).distinctBy { it.canonicalPathOrPath() }
        val externalBytes = appExternalDirectories.sumOf(::size)

        StorageBreakdown(
            databaseBytes = databaseBytes,
            thingPhotoBytes = photoBytes,
            dropBytes = captureBytes,
            fileBytes = fileBytes,
            knowledgeBytes = knowledgeBytes,
            otherBytes = uncategorizedInternalBytes + externalBytes,
        )
    }

    private fun size(file: File): Long = runCatching {
        if (file.isFile) file.length()
        else file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    private fun File.canonicalPathOrPath(): String = runCatching { canonicalPath }.getOrDefault(path)
}
