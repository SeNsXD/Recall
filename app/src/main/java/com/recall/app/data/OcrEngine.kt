package com.recall.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.*
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OcrEngine(private val context: Context) {
    suspend fun read(file: File): String = read(Uri.fromFile(file))
    // Existing image imports treat OCR as optional; subscription scanning exposes failures to its review flow.
    suspend fun read(uri: Uri): String = try { readStrict(uri) }
    catch (_: TimeoutCancellationException) { "" }
    catch (e: CancellationException) { throw e }
    catch (_: Exception) { "" }

    /** Reads a saved image file; failures are thrown (not swallowed) so the caller can tell the user. Large images are scaled down first. */
    suspend fun readFileStrict(file: File): String = withTimeout(30_000) {
        val bitmap = withContext(Dispatchers.IO) {
            if (!file.isFile) throw java.io.FileNotFoundException("Image file is missing")
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 3000 || bounds.outHeight / sample > 3000) sample *= 2
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts) ?: throw java.io.IOException("Couldn't decode image")
        }
        val rotation = withContext(Dispatchers.IO) {
            runCatching {
                when (android.media.ExifInterface(file.absolutePath).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }.getOrDefault(0)
        }
        val image = InputImage.fromBitmap(bitmap, rotation)
        suspendCancellableCoroutine { c ->
            val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            c.invokeOnCancellation { client.close(); bitmap.recycle() }
            client.process(image).addOnSuccessListener { if (c.isActive) c.resume(extractSpatialText(it)) }
                .addOnFailureListener { if (c.isActive) c.resumeWithException(it) }.addOnCompleteListener { client.close(); bitmap.recycle() }
        }
    }

    suspend fun readStrict(uri: Uri): String = withTimeout(30_000) {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
        suspendCancellableCoroutine { c ->
            val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            c.invokeOnCancellation { client.close() }
            client.process(image).addOnSuccessListener { if (c.isActive) c.resume(extractSpatialText(it)) }
                .addOnFailureListener { if (c.isActive) c.resumeWithException(it) }.addOnCompleteListener { client.close() }
        }
    }

    suspend fun readBitmap(bitmap: Bitmap): String = withTimeout(15_000) {
        val image = InputImage.fromBitmap(bitmap, 0)
        suspendCancellableCoroutine { c ->
            val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            c.invokeOnCancellation { client.close() }
            client.process(image)
                .addOnSuccessListener { if (c.isActive) c.resume(extractSpatialText(it)) }
                .addOnFailureListener { if (c.isActive) c.resumeWithException(it) }
                .addOnCompleteListener { client.close() }
        }
    }

    /** Reads a few PDF pages for transient classification only; extracted text is returned in memory. */
    suspend fun readPdf(file: File, maxPages: Int = 8, maxChars: Int = 8_000): String = withContext(Dispatchers.IO) {
        if (!file.isFile || file.length() > 30L * 1024L * 1024L) return@withContext ""
        var descriptor: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        val result = StringBuilder()
        try {
            descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(descriptor)
            val pages = minOf(renderer.pageCount, maxPages.coerceAtLeast(1))
            for (index in 0 until pages) {
                coroutineContext.ensureActive()
                var page: PdfRenderer.Page? = null
                var bitmap: Bitmap? = null
                try {
                    page = renderer.openPage(index)
                    val width = minOf(page.width, 1080)
                    val height = ((page.height.toFloat() / page.width.toFloat()) * width).toInt().coerceAtLeast(1)
                    bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val text = readBitmap(bitmap)
                    if (text.isNotBlank()) {
                        if (result.isNotEmpty()) result.append('\n')
                        result.append(text.take((maxChars - result.length).coerceAtLeast(0)))
                    }
                    if (result.length >= maxChars) break
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // An unreadable or protected page does not stop classification of other pages.
                } finally {
                    bitmap?.recycle()
                    page?.close()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A malformed or encrypted PDF is kept as a regular PDF without extracted text.
        } finally {
            runCatching { renderer?.close() }
            runCatching { descriptor?.close() }
        }
        result.toString()
    }

    private fun extractSpatialText(result: com.google.mlkit.vision.text.Text): String {
        val allLines = result.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return result.text
        if (allLines.any { it.boundingBox == null }) return result.text

        // Cluster lines that belong to the same visual horizontal row based on vertical overlap
        val sorted = allLines.sortedWith(compareBy({ it.boundingBox!!.top }, { it.boundingBox!!.left }))
        val rows = mutableListOf<MutableList<com.google.mlkit.vision.text.Text.Line>>()

        for (line in sorted) {
            val box = line.boundingBox!!
            val lineCenterY = box.centerY()
            val lineHeight = box.height().coerceAtLeast(1)

            val matchingRow = rows.find { row ->
                val rowBox = row.first().boundingBox!!
                val rowCenterY = rowBox.centerY()
                val rowHeight = rowBox.height().coerceAtLeast(1)
                Math.abs(lineCenterY - rowCenterY) <= Math.max(lineHeight, rowHeight) * 0.65
            }

            if (matchingRow != null) {
                matchingRow.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }

        // Sort rows top-to-bottom, and lines within each row left-to-right
        return rows.sortedBy { row -> row.minOf { it.boundingBox!!.top } }
            .joinToString("\n") { row ->
                row.sortedBy { it.boundingBox!!.left }.joinToString(" ") { it.text }
            }
    }
}
