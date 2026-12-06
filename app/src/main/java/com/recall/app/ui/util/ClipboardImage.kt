package com.recall.app.ui.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Reads an image that was copied to the system clipboard (for example "Copy" on a screenshot, or a
 * long-press copy in Chrome/Gallery/Gboard).
 *
 * The image is copied straight into cache/camera/ (an already shareable, auto-cleaned folder) and a
 * FileProvider uri for that private copy is returned, so every existing "pick an image" flow can use it
 * exactly like a gallery pick, and it keeps working even if the clipboard changes a moment later.
 */
object ClipboardImage {
    private const val MAX_BYTES = 30L * 1024 * 1024

    /** Cheap check that doesn't read the content, so it never triggers Android's "pasted from" toast. */
    fun hasImage(context: Context): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        if (!clipboard.hasPrimaryClip()) return false
        val description = clipboard.primaryClipDescription ?: return false
        return description.hasMimeType("image/*") || (0 until description.mimeTypeCount).any { description.getMimeType(it).startsWith("image/") }
    }

    /** Returns a uri for a private copy of the clipboard image, or null if the clipboard holds no readable image. */
    suspend fun importToCache(context: Context): Uri? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@withContext null
        val clip: ClipData = runCatching { clipboard.primaryClip }.getOrNull() ?: return@withContext null
        for (index in 0 until clip.itemCount) {
            val source = clip.getItemAt(index).uri ?: continue
            val mime = try { app.contentResolver.getType(source) } catch (_: Exception) { null }
            val declaredImage = mime?.startsWith("image/") == true || clip.description.hasMimeType("image/*")
            if (!declaredImage) continue
            val result = copy(app, source, mime)
            if (result != null) return@withContext result
        }
        null
    }

    /** Puts a private image file on the clipboard so another app can paste it. */
    fun copyFile(context: Context, file: File): Boolean {
        if (!file.isFile) return false
        return try {
            val app = context.applicationContext
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            val clip = ClipData.newUri(app.contentResolver, file.name, uri)
            val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            clipboard.setPrimaryClip(clip)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Puts one or more private image files on the clipboard. Returns how many were copied (0 = nothing copied). */
    fun copyFiles(context: Context, files: List<File>): Int {
        val usable = files.filter { it.isFile }
        if (usable.isEmpty()) return 0
        return try {
            val app = context.applicationContext
            val uris = usable.map { FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", it) }
            val clip = ClipData.newUri(app.contentResolver, usable.first().name, uris.first())
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return 0
            clipboard.setPrimaryClip(clip)
            uris.size
        } catch (_: Exception) {
            0
        }
    }

    private fun copy(app: Context, source: Uri, mime: String?): Uri? {
        val extension = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "png"
        val directory = File(app.cacheDir, "camera").apply { mkdirs() }
        val target = File(directory, "paste_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$extension")
        return try {
            var total = 0L
            val input = app.contentResolver.openInputStream(source) ?: return null
            input.use { stream ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BYTES) { target.delete(); return null }
                        out.write(buffer, 0, read)
                    }
                }
            }
            // Bounds only: proves it is a real image without decoding pixels into memory.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(target.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) { target.delete(); return null }
            FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", target)
        } catch (e: CancellationException) {
            target.delete(); throw e
        } catch (_: Exception) {
            target.delete(); null
        }
    }
}

const val NO_CLIPBOARD_IMAGE_MESSAGE = "No image found on the clipboard. Copy an image first, then try again."

/**
 * Returns a function to call from a "Paste image" button. It reads the clipboard image and hands the
 * resulting uri to [onImage]; if there is none it calls [onMessage] instead.
 */
@Composable
fun rememberClipboardImagePaster(onMessage: (String) -> Unit, onImage: (Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestImage by rememberUpdatedState(onImage)
    val latestMessage by rememberUpdatedState(onMessage)
    return remember(context, scope) {
        {
            scope.launch {
                val uri = ClipboardImage.importToCache(context)
                if (uri == null) latestMessage(NO_CLIPBOARD_IMAGE_MESSAGE) else latestImage(uri)
            }
            Unit
        }
    }
}
