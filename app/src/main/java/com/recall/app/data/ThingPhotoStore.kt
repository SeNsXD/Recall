package com.recall.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Recall's private copies of Thing photos, in filesDir/thing_photos/.
 * Paths handed around are relative to filesDir so they stay valid if the app's data folder moves.
 */
class ThingPhotoStore(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, DIR)
    private val captureDir = File(appContext.cacheDir, "camera")
    private val lock = Mutex()

    fun file(relativePath: String): File = File(appContext.filesDir, relativePath)

    /**
     * Copies the picked image into private storage and returns its relative path, or null if
     * the image could not be read or is not a decodable image. Nothing is left behind on failure.
     */
    suspend fun copyIn(uri: Uri): String? = withContext(Dispatchers.IO) {
        lock.withLock {
            dir.mkdirs()
            // The source's declared type can be missing or wrong (keyboards and clipboards often leave it blank), so the
            // file is first written under a neutral name and renamed after its real format has been read from its bytes.
            val stem = "thing_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
            val target = File(dir, "$stem.part")
            try {
                val input = appContext.contentResolver.openInputStream(uri)
                if (input == null) {
                    null
                } else {
                    copyIntoPrivateFile(input, target, maxBytes = MAX_IMAGE_FILE_BYTES)
                    // Bounds only: confirms it is a real image without decoding pixels into memory.
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(target.path, bounds)
                    if (bounds.outWidth in 1..MAX_IMAGE_DIMENSION && bounds.outHeight in 1..MAX_IMAGE_DIMENSION) {
                        val ext = extensionFor(bounds.outMimeType, appContext.contentResolver.getType(uri))
                        val finalFile = File(dir, "$stem.$ext")
                        if (!target.renameTo(finalFile)) {
                            target.delete()
                            return@withContext null
                        }
                        "$DIR/${finalFile.name}"
                    } else {
                        target.delete()
                        null
                    }
                }
            } catch (e: CancellationException) {
                target.delete()
                throw e
            } catch (e: Exception) {
                target.delete()
                null
            }
        }
    }

    /** File extension for the image's real format ([sniffed], read from the bytes), else its declared type, else jpg. */
    private fun extensionFor(sniffed: String?, declared: String?): String {
        fun map(mime: String?) = when (mime?.lowercase()) {
            "image/png" -> "png"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/heic" -> "heic"
            "image/heif" -> "heif"
            "image/avif" -> "avif"
            "image/bmp" -> "bmp"
            else -> null
        }
        return map(sniffed) ?: map(declared) ?: "jpg"
    }

    /**
     * Safely decodes a bitmap downsampled to [maxDimension] to avoid OOM errors.
     */
    fun decodeSampledBitmap(relativePath: String, maxDimension: Int = 2048): android.graphics.Bitmap? {
        val f = file(relativePath)
        if (!f.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            val maxOut = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxOut / (sample * 2) >= maxDimension) sample *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    /** A temporary file for the camera app to write into, plus the content URI to hand it. */
    class CaptureTarget(val file: File, val uri: Uri)

    /** Creates an empty temp file in cache/camera/ and a FileProvider URI for it. Null if that fails. */
    fun newCaptureTarget(): CaptureTarget? = try {
        captureDir.mkdirs()
        val f = File.createTempFile("capture_", ".jpg", captureDir)
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", f)
        CaptureTarget(f, uri)
    } catch (_: Exception) {
        null
    }

    /** Deletes a temp camera file. Ignores null and anything outside cache/camera/. */
    fun discardCapture(file: File?) {
        if (file == null) return
        try {
            if (file.parentFile?.canonicalPath == captureDir.canonicalPath) file.delete()
        } catch (_: Exception) {
        }
    }

    /** Removes temp camera files older than an hour (left by a crash or killed process). */
    fun deleteStaleCaptures() {
        try {
            val cutoff = System.currentTimeMillis() - STALE_CAPTURE_MS
            captureDir.listFiles()?.forEach { if (it.isFile && it.lastModified() < cutoff) it.delete() }
        } catch (_: Exception) {
        }
    }

    /** Deletes one private photo. Ignores null, missing files and anything outside thing_photos/. */
    fun delete(relativePath: String?) {
        if (relativePath == null || !relativePath.startsWith("$DIR/")) return
        try {
            file(relativePath).delete()
        } catch (_: Exception) {
        }
    }

    /**
     * Deletes every file in thing_photos/ that no Thing references (left by a crash mid-edit).
     * Run once at app start; holds the same lock as [copyIn] so it cannot race a new import.
     */
    suspend fun deleteUnreferenced(loadReferenced: suspend () -> List<String>) = withContext(Dispatchers.IO) {
        lock.withLock {
            val keep = loadReferenced().map { file(it).name }.toSet()
            dir.listFiles()?.forEach { f -> if (f.isFile && f.name !in keep) f.delete() }
        }
    }

    /**
     * Deletes every photo file in thing_photos/ (bulk reset). Same lock as [copyIn]. Returns false
     * if anything could not be removed; leftovers are swept by [deleteUnreferenced] at next start.
     */
    suspend fun deleteAll(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            var ok = true
            dir.listFiles()?.forEach { f -> if (!f.deleteRecursively()) ok = false }
            ok
        }
    }

    private companion object {
        const val DIR = "thing_photos"
        const val STALE_CAPTURE_MS = 60 * 60 * 1000L
        const val MAX_IMAGE_FILE_BYTES = 25L * 1024 * 1024
        const val MAX_IMAGE_DIMENSION = 12000
    }

}
