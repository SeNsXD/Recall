package com.recall.app.ui.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import com.recall.app.data.SmartNoteImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sharing for Smart Notes.
 *
 * A note without pictures is shared as plain text, exactly as before. A note WITH pictures is shared as a PDF
 * that shows the real pictures in place (text, lists, tables and pictures in the order they appear in the note),
 * because plain text can only say "[Image]". Pictures of locked notes are decrypted only to draw the PDF; the
 * temporary PDF lives in cache/shared and is deleted automatically after an hour.
 */
object SmartNoteShare {
    private const val PAGE_WIDTH = 595 // A4 in points
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2
    private const val MAX_PICTURE_HEIGHT = 420f
    private const val PREFIX = "smartnote_share_"
    private const val STALE_MS = 60 * 60 * 1000L

    /** Opens the share sheet for the note. Call from a coroutine; the PDF is built off the main thread. */
    suspend fun share(context: Context, title: String, content: String, updatedAt: Long) {
        val hasPictures = SmartNoteImageStore.referencedFiles(content).isNotEmpty()
        val pdf = if (hasPictures) {
            withContext(Dispatchers.IO) { runCatching { buildPdf(context.applicationContext, title, content, updatedAt) }.getOrNull() }
        } else null

        val intent = if (pdf != null) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdf)
            Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                clipData = ClipData.newUri(context.contentResolver, pdf.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            if (hasPictures) Toast.makeText(context, "Couldn't add the pictures, sharing the text only", Toast.LENGTH_SHORT).show()
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, SmartNoteRich.toPlainText(title, content))
            }
        }
        try {
            val chooser = Intent.createChooser(intent, "Share note")
            if (pdf != null) chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app is available to share this note", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * A plain copy of one note picture in cache/shared, for sharing or copying. A picture from a locked note is
     * stored encrypted, so it is decrypted into this temporary copy, which is deleted after an hour like the PDF.
     */
    private suspend fun plainPictureCopy(context: Context, name: String): File? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = SmartNoteImageStore.readBytes(context, name) ?: return@runCatching null
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - STALE_MS
            dir.listFiles()?.forEach { if (it.isFile && it.name.startsWith(PREFIX) && it.lastModified() < cutoff) it.delete() }
            val extension = name.substringAfterLast('.', "jpg").lowercase()
            File(dir, "${PREFIX}pic_${System.currentTimeMillis()}.$extension").also { it.writeBytes(bytes) }
        }.getOrNull()
    }

    /** Opens the share sheet for one picture of a note. Call from a coroutine. */
    suspend fun sharePicture(context: Context, name: String) {
        val file = plainPictureCopy(context, name)
        if (file == null) {
            Toast.makeText(context, "Couldn't share this picture", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (file.extension == "png") "image/png" else "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share picture").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app is available to share this picture", Toast.LENGTH_SHORT).show()
        }
    }

    /** Puts one picture of a note on the clipboard. Returns false if it could not be copied. Call from a coroutine. */
    suspend fun copyPicture(context: Context, name: String): Boolean {
        val file = plainPictureCopy(context, name) ?: return false
        return ClipboardImage.copyFile(context, file)
    }

    private fun buildPdf(context: Context, title: String, content: String, updatedAt: Long): File {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - STALE_MS
        dir.listFiles()?.forEach { if (it.isFile && it.name.startsWith(PREFIX) && it.lastModified() < cutoff) it.delete() }

        fun paint(size: Float, bold: Boolean = false, color: Int = Color.parseColor("#1C1C1E")) =
            TextPaint().apply { textSize = size; isFakeBoldText = bold; this.color = color; isAntiAlias = true }
        val titlePaint = paint(18f, true, Color.BLACK)
        val datePaint = paint(10f, color = Color.DKGRAY)
        val bodyPaint = paint(12f)
        val donePaint = paint(12f, color = Color.GRAY)
        val headPaints = mapOf(1 to paint(18f, true, Color.BLACK), 2 to paint(15f, true, Color.BLACK), 3 to paint(13f, true, Color.BLACK))
        val tableHeadPaint = paint(11f, true)
        val tableBodyPaint = paint(11f)
        val noticePaint = paint(10f, color = Color.GRAY)
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.8f; style = Paint.Style.STROKE }
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val doc = PdfDocument()
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNo).create())
        var y = MARGIN.toFloat()
        val bottom = (PAGE_HEIGHT - MARGIN).toFloat()

        fun newPage() {
            doc.finishPage(page)
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNo).create())
            y = MARGIN.toFloat()
        }

        fun layout(text: String, p: TextPaint, width: Int): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, p, width.coerceAtLeast(10))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.2f).setIncludePad(true).build()

        // Draws a paragraph, continuing onto the next page when it is longer than what is left.
        fun paragraph(text: String, p: TextPaint) {
            val l = layout(text, p, CONTENT_WIDTH)
            var start = 0
            while (start < l.lineCount) {
                val top = l.getLineTop(start)
                var end = start
                while (end < l.lineCount && l.getLineBottom(end) - top <= bottom - y) end++
                if (end == start) { newPage(); continue }
                val h = (l.getLineBottom(end - 1) - top).toFloat()
                val c = page.canvas
                c.save()
                c.clipRect(MARGIN.toFloat(), y, (MARGIN + CONTENT_WIDTH).toFloat(), y + h)
                c.translate(MARGIN.toFloat(), y - top)
                l.draw(c)
                c.restore()
                y += h
                start = end
                if (start < l.lineCount) newPage()
            }
        }

        if (title.isNotBlank()) { paragraph(title.trim(), titlePaint); y += 4f }
        paragraph(SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(updatedAt)), datePaint)
        y += 14f

        for (block in SmartNoteRich.parseBlocks(content) { 0L }) {
            when (block) {
                is SmartNoteRich.TextBlock -> block.value.text.split("\n").forEach { raw ->
                    val prefix = SmartNoteRich.prefixOf(raw.trimStart())
                    val text = SmartNoteRich.plainLine(raw).replace(SmartNoteRich.ZWSP, "")
                    if (text.isBlank()) { y += 8f; return@forEach }
                    val heading = prefix.isNotEmpty() && prefix.all { it == '#' || it == ' ' }
                    val p = when {
                        heading -> headPaints[prefix.count { it == '#' }.coerceIn(1, 3)] ?: bodyPaint
                        text.startsWith(SmartNoteRich.CHECKED) -> donePaint
                        else -> bodyPaint
                    }
                    paragraph(text, p)
                    y += if (heading) 6f else 3f
                }

                is SmartNoteRich.TableBlock -> {
                    val cols = block.weights.size.coerceAtLeast(1)
                    val total = block.weights.sum().coerceAtLeast(0.1f)
                    val widths = List(cols) { CONTENT_WIDTH * block.weights.getOrElse(it) { 1f } / total }
                    block.rows.forEachIndexed { r, row ->
                        val cells = List(cols) { c ->
                            layout(row.getOrElse(c) { "" }.replace(SmartNoteRich.ZWSP, ""), if (r == 0) tableHeadPaint else tableBodyPaint, (widths[c] - 8f).toInt())
                        }
                        val rowH = (cells.maxOf { it.height } + 8f).coerceAtMost(bottom - MARGIN)
                        if (y + rowH > bottom) newPage()
                        val c = page.canvas
                        var x = MARGIN.toFloat()
                        for (i in 0 until cols) {
                            c.drawRect(RectF(x, y, x + widths[i], y + rowH), linePaint)
                            c.save()
                            c.clipRect(x + 2f, y + 2f, x + widths[i] - 2f, y + rowH - 2f)
                            c.translate(x + 4f, y + 4f)
                            cells[i].draw(c)
                            c.restore()
                            x += widths[i]
                        }
                        y += rowH
                    }
                    y += 10f
                }

                is SmartNoteRich.ImageBlock -> {
                    val bmp = SmartNoteImageStore.loadBitmap(context, block.file, 1600)
                    if (bmp == null) {
                        paragraph("Picture not available", noticePaint)
                        y += 6f
                    } else {
                        try {
                            val scale = minOf(CONTENT_WIDTH * block.widthPercent / 100f / bmp.width.toFloat(), MAX_PICTURE_HEIGHT / bmp.height.toFloat(), 1f)
                            val w = bmp.width * scale
                            val h = bmp.height * scale
                            if (y + h > bottom) newPage()
                            val x = MARGIN + (CONTENT_WIDTH - w) / 2f
                            page.canvas.drawBitmap(bmp, null, RectF(x, y, x + w, y + h), bitmapPaint)
                            y += h + 12f
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        doc.finishPage(page)
        val out = File(dir, "$PREFIX${System.currentTimeMillis()}.pdf")
        try {
            out.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        return out
    }
}
