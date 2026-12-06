package com.recall.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID

class PermanentFileStore private constructor(context: Context, private val directory: String, temporary: Boolean) {
    constructor(context: Context, directory: String = "files") : this(context, directory, false)
    private val appContext = context.applicationContext
    private val root = if (temporary) appContext.cacheDir else appContext.filesDir
    init { require(if (temporary) directory == "ask_attachments/$processSession" else directory in setOf("files", "custom_library")) }
    private val dir = File(root, directory)

    data class Copied(val relativePath: String, val displayName: String, val mimeType: String?, val sizeBytes: Long)

    fun file(path: String) = File(root, path)

    /** Copies a user-picked file directly into Recall's permanent Files library. */
    suspend fun copyIn(uri: Uri): Copied = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val rawName = runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val index = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && c.moveToFirst()) c.getString(index) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
        val displayName = rawName.orEmpty().substringAfterLast('/').filter { !it.isISOControl() }.trim().take(150).ifBlank { "Saved file" }
        val ext = displayName.substringAfterLast('.', "").lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }?.let { ".$it" }.orEmpty()
        val mime = appContext.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
            ?: ext.removePrefix(".").takeIf { it.isNotBlank() }?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
        val target = File(dir, "file_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}$ext")
        val part = File(dir, target.name + ".part")
        try {
            val input = appContext.contentResolver.openInputStream(uri) ?: error("Couldn't read the file")
            val total = copyIntoPrivateFile(input, part)
            if (!part.renameTo(target)) error("Could not finish save")
            Copied("$directory/${target.name}", displayName, mime, total)
        } catch (t: Throwable) {
            part.delete(); target.delete(); throw t
        }
    }

    /** Writes shared text into the same private Files store as other imported items. */
    suspend fun saveText(text: String, displayName: String): Copied = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val clean = displayName.filter { !it.isISOControl() && it !in "\\\\/:*?\"<>|" }
            .trim().take(140).ifBlank { "Shared text" }
        val name = if (clean.substringAfterLast('.', "").equals("txt", true)) clean else "$clean.txt"
        val target = File(dir, "file_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.txt")
        val part = File(dir, target.name + ".part")
        try {
            val size = writeTextIntoPrivateFile(text, part)
            if (!part.renameTo(target)) error("Could not finish save")
            Copied("$directory/${target.name}", name, "text/plain", size)
        } catch (t: Throwable) {
            part.delete(); target.delete()
            throw t
        }
    }

    suspend fun moveFromDrop(source: File, displayName: String): Pair<String,Long> = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val ext = displayName.substringAfterLast('.', "").lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }?.let { ".$it" }.orEmpty()
        val target = File(dir, "file_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}$ext")
        if (!source.exists()) error("Source file missing")
        if (!source.renameTo(target)) {
            val part = File(dir, target.name + ".part")
            try {
                copyIntoPrivateFile(FileInputStream(source), part)
                if (!part.renameTo(target)) error("Could not finish save")
                if (!source.delete()) { target.delete(); error("Could not remove temporary source") }
            } catch(t:Throwable) { part.delete(); target.delete(); throw t }
        }
        "$directory/${target.name}" to target.length()
    }
    fun delete(path:String?) { if(path==null)return; runCatching { val f=file(path); if(f.parentFile?.canonicalPath==dir.canonicalPath) f.delete() } }
    fun deleteAll():Boolean { var ok=true; dir.listFiles()?.forEach { if(!it.deleteRecursively())ok=false }; return ok }
    fun cleanup(keep:Collection<String>) {
        val names = keep.map { file(it).name }.toSet()
        val stalePartCutoff = System.currentTimeMillis() - STALE_PART_FILE_MS
        dir.listFiles()?.forEach { candidate ->
            if (candidate.name in names) return@forEach
            if (candidate.name.endsWith(".part") && candidate.lastModified() >= stalePartCutoff) return@forEach
            candidate.delete()
        }
    }

    /** Caller holds its repository import/reset lock; no in-flight copy can be swept. */
    fun cleanupExclusive(keep: Collection<String>): Boolean {
        val paths = keep.map { file(it).canonicalPath }.toSet()
        var complete = true
        dir.listFiles()?.forEach { if (it.canonicalPath !in paths && !it.delete()) complete = false }
        return complete
    }

    companion object {
        private const val STALE_PART_FILE_MS = 24L * 60L * 60L * 1000L
        // Active activities share a process namespace; an orphan sweep never deletes another live draft.
        private val processSession = UUID.randomUUID().toString()
        fun askStaging(context: Context) = PermanentFileStore(context, "ask_attachments/$processSession", true)
        suspend fun cleanupOldAskStaging(context: Context) = withContext(Dispatchers.IO) {
            val root = File(context.cacheDir, "ask_attachments")
            root.listFiles()?.filter { it.name != processSession && it.canonicalFile.parentFile == root.canonicalFile }
                ?.forEach { it.deleteRecursively() }
        }
    }
}
