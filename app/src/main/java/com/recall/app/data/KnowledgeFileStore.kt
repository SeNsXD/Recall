package com.recall.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class KnowledgeFileStore(context: Context) {
    private val app = context.applicationContext
    data class Copied(val relativePath:String, val sizeBytes:Long, val displayName:String, val mimeType:String?)

    suspend fun copyIn(uri:Uri, folder:String, extension:String="jpg"):Pair<String,Long> = withContext(Dispatchers.IO) {
        val copied = copyOriginalInternal(uri, folder, extension)
        copied.relativePath to copied.sizeBytes
    }

    /** Keeps the picked document's real extension/MIME so PDFs remain PDFs and images remain images. */
    suspend fun copyOriginal(uri: Uri, folder: String): Copied = withContext(Dispatchers.IO) {
        copyOriginalInternal(uri, folder, null)
    }

    /** Copies an already-imported private file into a knowledge category, preserving its type. */
    suspend fun copyFile(source: File, folder: String): Copied = withContext(Dispatchers.IO) {
        require(source.isFile) { "Shared file is no longer available" }
        val cleanName = source.name.filter { !it.isISOControl() }.take(150).ifBlank { "Document" }
        val ext = cleanName.substringAfterLast('.', "").lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
        val mime = ext?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
        val dir = File(app.filesDir, folder).apply { mkdirs() }
        val target = File(dir, "item_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}${ext?.let { ".$it" }.orEmpty()}")
        val part = File(dir, target.name + ".part")
        try {
            val size = copyIntoPrivateFile(source.inputStream(), part)
            if (!part.renameTo(target)) error("Couldn't finish saving this file")
            Copied("$folder/${target.name}", size, cleanName, mime)
        } catch (t: Throwable) {
            part.delete()
            target.delete()
            throw t
        }
    }

    suspend fun saveBitmap(bitmap: android.graphics.Bitmap, folder: String, extension: String = "jpg"): Pair<String, Long> = withContext(Dispatchers.IO) {
        val dir = File(app.filesDir, folder).apply { mkdirs() }
        val target = File(dir, "item_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$extension")
        FileOutputStream(target).use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
            out.flush()
            out.fd.sync()
        }
        "$folder/${target.name}" to target.length()
    }

    private suspend fun copyOriginalInternal(uri: Uri, folder: String, forcedExtension: String?): Copied {
        val display = runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val index = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && c.moveToFirst()) c.getString(index) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
        val cleanName = display.orEmpty().substringAfterLast('/').filter { !it.isISOControl() }.trim().take(150).ifBlank { "Document" }
        val mime = app.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
        val nameExt = cleanName.substringAfterLast('.', "").lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
        val mimeExt = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        val ext = forcedExtension?.removePrefix(".")?.takeIf { it.isNotBlank() } ?: nameExt ?: mimeExt ?: "bin"
        val dir=File(app.filesDir, folder).apply{mkdirs()}
        val target=File(dir,"item_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext")
        val part = File(dir, target.name + ".part")
        try {
            val input = app.contentResolver.openInputStream(uri) ?: error("Cannot read media")
            val total = copyIntoPrivateFile(input, part)
            if (!part.renameTo(target)) error("Couldn't finish saving this file")
            return Copied("$folder/${target.name}", total, cleanName, mime)
        } catch(t:Throwable){ part.delete(); target.delete(); throw t }
    }

    fun file(path:String)=File(app.filesDir,path)
    fun delete(path:String?){ if(path==null)return; runCatching{file(path).delete()} }
    fun cleanupStalePartFiles(now: Long = System.currentTimeMillis()) {
        val staleBefore = now - STALE_PART_FILE_MS
        listOf("screenshots", "receipts", "warranties", "subscriptions", "voice_notes").forEach { folder ->
            File(app.filesDir, folder).listFiles()?.forEach { candidate ->
                if (candidate.isFile && candidate.name.endsWith(".part") && candidate.lastModified() < staleBefore) {
                    candidate.delete()
                }
            }
        }
    }
    fun deleteAll():Boolean { var ok=true; listOf("screenshots","receipts","warranties","subscriptions","voice_notes").forEach { d->File(app.filesDir,d).listFiles()?.forEach{if(!it.deleteRecursively())ok=false} }; return ok }

    private companion object {
        const val STALE_PART_FILE_MS = 24L * 60L * 60L * 1000L
    }
}
