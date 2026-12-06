package com.recall.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Recall's private copies of Drop files, in filesDir/drop/. Paths handed around are relative to filesDir.
 *
 * Physical names are generated ("drop_<time>_<random>[.ext]"), never taken from the provider, so
 * names can't collide or traverse directories. The user-facing name is kept separately in Room.
 *
 * Copies are streamed to "<name>.part" and renamed only when complete, so a finished name always
 * means a complete file. [exclusive] serialises import, orphan cleanup and bulk reset: cleanup can
 * therefore never see a file whose row isn't inserted yet.
 */
class DropFileStore(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, DIR)
    private val lock = Mutex()

    class Copied(val relativePath: String, val displayName: String, val mimeType: String?, val sizeBytes: Long)

    suspend fun <T> exclusive(block: suspend () -> T): T = lock.withLock { block() }

    fun file(relativePath: String): File = File(appContext.filesDir, relativePath)

    /**
     * Streams [uri] into drop/. Call inside [exclusive]. Throws on failure after removing any partial
     * file. Never buffers the whole file: a 64 KB buffer; the size is the real copied byte count.
     */
    suspend fun copyIn(uri: Uri): Copied = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val display = cleanName(queryDisplayName(uri))
        val ext = safeExtension(display)
        val mime = appContext.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
            ?: ext.removePrefix(".").takeIf { it.isNotEmpty() }
                ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
        val base = "drop_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        val part = File(dir, "$base.part")
        val target = File(dir, base + ext)
        try {
            val input = appContext.contentResolver.openInputStream(uri) ?: throw IOException("Couldn't read the file")
            val total = copyIntoPrivateFile(input, part)
            if (!part.renameTo(target)) throw IOException("Couldn't finish the copy")
            Copied("$DIR/${target.name}", display, mime, total)
        } catch (e: Throwable) {
            part.delete()
            throw e
        }
    }

    /** Deletes one private file. Ignores anything that isn't directly inside drop/. */
    fun delete(relativePath: String?) {
        if (relativePath == null) return
        try {
            val f = file(relativePath)
            if (f.parentFile?.canonicalPath == dir.canonicalPath) f.delete()
        } catch (_: Exception) {
        }
    }

    /** Deletes every file in drop/ (bulk reset). Call inside [exclusive]. False if anything remains. */
    fun deleteAllFiles(): Boolean {
        var ok = true
        dir.listFiles()?.forEach { if (!it.deleteRecursively()) ok = false }
        return ok
    }

    /** Deletes files in drop/ that no row references, including leftover ".part" files. Call inside [exclusive]. */
    fun deleteUnreferenced(referencedPaths: Collection<String>) {
        val keep = referencedPaths.map { file(it).name }.toSet()
        dir.listFiles()?.forEach { f -> if (f.isFile && f.name !in keep) f.delete() }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else null
        } ?: uri.lastPathSegment
    } catch (_: Exception) {
        uri.lastPathSegment
    }

    /** Display only: no path parts, no control characters, bounded length. */
    private fun cleanName(raw: String?): String {
        val cleaned = raw.orEmpty().substringAfterLast('/').filter { !it.isISOControl() }.trim().take(150)
        return cleaned.ifBlank { "Dropped file" }
    }

    /** ".pdf" for "x.PDF"; empty if the extension isn't plain letters/digits. */
    private fun safeExtension(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext.matches(Regex("[a-z0-9]{1,8}"))) ".$ext" else ""
    }

    private companion object {
        const val DIR = "drop"
    }
}
