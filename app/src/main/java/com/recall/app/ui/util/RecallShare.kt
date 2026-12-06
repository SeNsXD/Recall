package com.recall.app.ui.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.recall.app.RecallApplication
import com.recall.app.data.local.MemoryEntity
import com.recall.app.data.local.ThingEntity
import com.recall.app.ui.screens.joinStickyText
import java.io.File
import java.util.Locale

/** Sharing reads current locks again immediately before constructing the outbound intent. */
object RecallShare {
    fun report(result:OpenResult,onMessage:(String)->Unit) {
        when(result) {
            OpenResult.Opened -> Unit
            OpenResult.NoApp -> onMessage("No app is available to share this content")
            OpenResult.Failed -> onMessage("This content couldn't be shared. It may be locked or unavailable.")
        }
    }
    private val roots = setOf("drop", "files", "thing_photos", "custom_library", "screenshots", "receipts", "warranties", "subscriptions", "voice_notes")
    fun allowed(context: Context, lockKeys: Set<String>): Boolean =
        (context.applicationContext as RecallApplication).libraryCardStateRepository.lockedKeys.value.none { it in lockKeys }

    private fun launch(context: Context, intent: Intent): OpenResult = try {
        context.startActivity(Intent.createChooser(intent, "Share").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if(intent.hasExtra(Intent.EXTRA_STREAM))addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
        OpenResult.Opened
    } catch(_: ActivityNotFoundException) { OpenResult.NoApp }
    catch(_: Exception) { OpenResult.Failed }

    fun text(context: Context, text: String, lockKeys: Set<String> = emptySet()): OpenResult {
        if(!allowed(context,lockKeys) || text.isBlank())return OpenResult.Failed
        return launch(context, Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text))
    }
    fun file(context: Context, file: File, name: String, mime: String?, lockKeys: Set<String>, text: String? = null): OpenResult = try {
        check(allowed(context,lockKeys))
        val root=context.filesDir.canonicalFile
        val owned=file.canonicalFile
        require(owned.isFile && roots.any { owned.path.startsWith(File(root,it).path+File.separator) })
        val type=mime?.takeIf { it.contains('/') && !it.endsWith("/*") }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(owned.extension.lowercase(Locale.ROOT)) ?: "application/octet-stream"
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",owned,name)
        launch(context,Intent(Intent.ACTION_SEND).apply {
            this.type=type;putExtra(Intent.EXTRA_STREAM,uri)
            text?.let { putExtra(Intent.EXTRA_TEXT,it) }
            clipData=ClipData.newUri(context.contentResolver,name,uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    } catch(_: Exception) { OpenResult.Failed }
    fun note(context: Context, note: MemoryEntity): OpenResult {
        val lockKeys = setOf("memory-${note.id}", "category-SaveSomething")
        if (!allowed(context, lockKeys)) return OpenResult.Failed
        val images = note.images()
        if (images.isEmpty()) {
            return text(context, joinStickyText(note.title, note.note), lockKeys)
        }
        val app = context.applicationContext as RecallApplication
        val imageFiles = images.map { app.memoryRepository.photoFile(it) }.filter { it.isFile }
        val pdfFile = NotePdfGenerator(context).generateNotePdf(note, imageFiles)
            ?: return text(context, joinStickyText(note.title, note.note), lockKeys)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        return launch(context, Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, pdfFile.name, uri)
            putExtra(Intent.EXTRA_SUBJECT, note.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }

    fun notes(context: Context, notes: List<MemoryEntity>): OpenResult {
        val keys = notes.map { "memory-${it.id}" }.toSet() + "category-SaveSomething"
        if (!allowed(context, keys)) return OpenResult.Failed
        val hasAnyImages = notes.any { it.images().isNotEmpty() }
        if (!hasAnyImages) {
            return text(context, notes.joinToString("\n\n\n") { joinStickyText(it.title, it.note) }, keys)
        }
        val app = context.applicationContext as RecallApplication
        val pdfFile = NotePdfGenerator(context).generateNotesPdf(notes) { path -> app.memoryRepository.photoFile(path) }
            ?: return text(context, notes.joinToString("\n\n\n") { joinStickyText(it.title, it.note) }, keys)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        return launch(context, Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, pdfFile.name, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${notes.size} Notes")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }
    fun thing(context:Context,thing:ThingEntity,photo:File?):OpenResult {
        val keys=setOf("thing-${thing.id}","category-Things")
        val description="${thing.name} — ${thing.location}"
        return if(photo!=null)file(context,photo,thing.name,"image/*",keys,description) else text(context,description,keys)
    }
}