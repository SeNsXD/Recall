package com.recall.app.data

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Pictures added to Smart Notes (from the gallery or the clipboard). Stored privately inside the app.
 *
 * Pictures that belong to a LOCKED note are encrypted on disk with the same Keystore key that protects the
 * note text. An encrypted file starts with [MAGIC]; every reader here ([readBytes], [openPlain], [loadBitmap])
 * handles both kinds, so the rest of the app never needs to know which one a picture is.
 */
object SmartNoteImageStore {
    private const val MAX_SIDE = 2048
    private val MAGIC = "RCLIMG01".toByteArray(Charsets.US_ASCII)
    private val IMAGE_LINE = Regex("^!\\[[^\\]]*\\]\\(sn-img:([^)\\s]+)\\)\\s*$")

    const val FOLDER = "smart_note_images"

    private fun dir(context: Context): File = File(context.filesDir, FOLDER).apply { mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name.substringAfterLast('/'))

    /** The picture file names a note's text points at (one `![image](sn-img:name)` line each). */
    fun referencedFiles(text: String): Set<String> =
        text.lineSequence().mapNotNull { IMAGE_LINE.find(it.trim())?.groupValues?.get(1) }.toSet()

    /** The picture currently on the clipboard, if there is one. */
    fun clipboardImageUri(context: Context): Uri? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val uri = clip.getItemAt(0).uri ?: return null
        val mime = clip.description?.takeIf { it.mimeTypeCount > 0 }?.getMimeType(0)
            ?: context.contentResolver.getType(uri)
        return if (mime?.startsWith("image/") == true) uri else null
    }

    /**
     * Copies the picture into the app (shrunk to a sensible size) and returns its file name, or null if it failed.
     * Pass [encrypt] = true when the note is locked so the picture is never stored in the clear.
     */
    suspend fun import(context: Context, uri: Uri, encrypt: Boolean = false): String? = withContext(Dispatchers.IO) {
        runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val png = bitmap.hasAlpha()
            val name = "img_${System.currentTimeMillis()}_${(0..9999).random()}.${if (png) "png" else "jpg"}"
            FileOutputStream(file(context, name)).use { out ->
                if (png) bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                else bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            if (encrypt) protect(context, name)
            name
        }.getOrNull()
    }

    // ---- Protection (locked notes) -------------------------------------------------------------------------

    private fun isProtectedFile(f: File): Boolean {
        if (!f.isFile || f.length() < MAGIC.size) return false
        return runCatching {
            f.inputStream().use { input ->
                val head = ByteArray(MAGIC.size)
                var read = 0
                while (read < head.size) {
                    val n = input.read(head, read, head.size - read)
                    if (n < 0) return@use false
                    read += n
                }
                head.contentEquals(MAGIC)
            }
        }.getOrDefault(false)
    }

    /** True when the picture is stored encrypted. */
    fun isProtected(context: Context, name: String): Boolean = isProtectedFile(file(context, name))

    /** The picture's real bytes, whether it is stored encrypted or not. Null if missing or it cannot be opened. */
    fun readBytes(context: Context, name: String): ByteArray? = readBytes(file(context, name))

    fun readBytes(f: File): ByteArray? {
        if (!f.isFile) return null
        val raw = runCatching { f.readBytes() }.getOrNull() ?: return null
        if (raw.size < MAGIC.size || !raw.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return raw
        return SmartNoteSecrets.openBytes(raw.copyOfRange(MAGIC.size, raw.size))
    }

    /** A stream of the picture's real bytes (used by backups). */
    fun openPlain(context: Context, name: String): InputStream =
        ByteArrayInputStream(readBytes(context, name) ?: throw java.io.FileNotFoundException(name))

    /** Encrypts the picture in place. Safe to call again; does nothing for a missing or already-encrypted file. */
    fun protect(context: Context, name: String): Boolean = protectFile(file(context, name))

    fun protectFile(f: File): Boolean = runCatching {
        if (!f.isFile || isProtectedFile(f)) return@runCatching f.isFile
        val sealed = SmartNoteSecrets.sealBytes(f.readBytes())
        replaceContents(f, MAGIC + sealed)
        true
    }.getOrDefault(false)

    /** Turns an encrypted picture back into a normal file (note unlocked). Does nothing if it cannot be decrypted. */
    fun unprotect(context: Context, name: String): Boolean = runCatching {
        val f = file(context, name)
        if (!isProtectedFile(f)) return@runCatching true
        val plain = readBytes(f) ?: return@runCatching false
        replaceContents(f, plain)
        true
    }.getOrDefault(false)

    /** Writes next to the file and swaps it in, so a crash never leaves a half-written picture. */
    private fun replaceContents(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        try {
            FileOutputStream(tmp).use { it.write(bytes); it.fd.sync() }
            if (!tmp.renameTo(f)) {
                f.delete()
                check(tmp.renameTo(f)) { "Could not replace picture" }
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    /** Decodes the picture (shrunk to [maxSide]) whether it is encrypted or not. Call off the main thread. */
    fun loadBitmap(context: Context, name: String, maxSide: Int = 1600): Bitmap? {
        val bytes = readBytes(context, name) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sample > maxSide) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
