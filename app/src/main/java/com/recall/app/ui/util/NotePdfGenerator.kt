package com.recall.app.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.recall.app.data.local.MemoryEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates clean, paginated PDF documents for sticky notes with images using [PdfDocument].
 * Renders note title, timestamp, body text, and embedded images across standard A4 pages.
 * Temporary PDFs are written to cacheDir/shared/ and old files are cleaned up automatically.
 */
class NotePdfGenerator(private val context: Context) {

    private val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }

    /**
     * Cleans up temporary note PDFs older than 1 hour or clears old shared files.
     */
    fun cleanupTemporaryPdfs() {
        runCatching {
            val cutoff = System.currentTimeMillis() - STALE_PDF_MS
            sharedDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(PREFIX) && file.name.endsWith(".pdf") && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
    }

    /**
     * Generates a paginated PDF for a single sticky note and returns the temporary file, or null on failure.
     */
    fun generateNotePdf(note: MemoryEntity, imageFiles: List<File>): File? = runCatching {
        cleanupTemporaryPdfs()
        val document = PdfDocument()
        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas
        var currentY = MARGIN.toFloat()

        val titlePaint = TextPaint().apply {
            color = Color.BLACK
            textSize = 18f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val datePaint = TextPaint().apply {
            color = Color.DKGRAY
            textSize = 10f
            isAntiAlias = true
        }

        val bodyPaint = TextPaint().apply {
            color = Color.parseColor("#1C1C1E")
            textSize = 12f
            isAntiAlias = true
        }

        fun advancePage() {
            document.finishPage(page)
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            page = document.startPage(pageInfo)
            canvas = page.canvas
            currentY = MARGIN.toFloat()
        }

        // 1. Draw Title
        if (note.title.isNotBlank()) {
            val titleLayout = StaticLayout.Builder.obtain(note.title, 0, note.title.length, titlePaint, PRINTABLE_WIDTH)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.15f)
                .setIncludePad(true)
                .build()

            if (currentY + titleLayout.height > PAGE_HEIGHT - MARGIN) {
                advancePage()
            }

            canvas.save()
            canvas.translate(MARGIN.toFloat(), currentY)
            titleLayout.draw(canvas)
            canvas.restore()
            currentY += titleLayout.height + 8f
        }

        // 2. Draw Date
        val dateText = formatPdfDate(note.updatedAt)
        val dateLayout = StaticLayout.Builder.obtain(dateText, 0, dateText.length, datePaint, PRINTABLE_WIDTH)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()

        canvas.save()
        canvas.translate(MARGIN.toFloat(), currentY)
        dateLayout.draw(canvas)
        canvas.restore()
        currentY += dateLayout.height + 16f

        // 3. Draw Body Text (with multi-page pagination)
        val body = note.note.orEmpty().trim()
        if (body.isNotBlank()) {
            val bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length, bodyPaint, PRINTABLE_WIDTH)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.25f)
                .setIncludePad(true)
                .build()

            var lineStart = 0
            while (lineStart < bodyLayout.lineCount) {
                val availableHeight = (PAGE_HEIGHT - MARGIN) - currentY
                val firstLineHeight = bodyLayout.getLineBottom(lineStart) - bodyLayout.getLineTop(lineStart)
                if (availableHeight < firstLineHeight) {
                    advancePage()
                }

                var lineEnd = lineStart
                while (lineEnd < bodyLayout.lineCount &&
                    (bodyLayout.getLineBottom(lineEnd) - bodyLayout.getLineTop(lineStart)) <= (PAGE_HEIGHT - MARGIN - currentY)
                ) {
                    lineEnd++
                }
                if (lineEnd == lineStart) lineEnd = lineStart + 1

                val clipTop = bodyLayout.getLineTop(lineStart).toFloat()
                val clipBottom = bodyLayout.getLineBottom(lineEnd - 1).toFloat()
                val drawnHeight = clipBottom - clipTop

                canvas.save()
                canvas.clipRect(MARGIN.toFloat(), currentY, (PAGE_WIDTH - MARGIN).toFloat(), currentY + drawnHeight)
                canvas.translate(MARGIN.toFloat(), currentY - clipTop)
                bodyLayout.draw(canvas)
                canvas.restore()

                currentY += drawnHeight + 16f
                lineStart = lineEnd
            }
        }

        // 4. Draw Attached Images
        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (file in imageFiles) {
            if (!file.isFile) continue
            val bitmap = decodeDownsampled(file, maxDimension = 1200) ?: continue

            val origW = bitmap.width.toFloat()
            val origH = bitmap.height.toFloat()
            val maxAllowedHeight = 360f
            val scale = minOf(PRINTABLE_WIDTH.toFloat() / origW, maxAllowedHeight / origH, 1f)
            val drawW = origW * scale
            val drawH = origH * scale

            if (currentY + drawH > PAGE_HEIGHT - MARGIN) {
                advancePage()
            }

            val drawX = MARGIN + (PRINTABLE_WIDTH - drawW) / 2f
            val destRect = RectF(drawX, currentY, drawX + drawW, currentY + drawH)
            canvas.drawBitmap(bitmap, null, destRect, imagePaint)
            currentY += drawH + 16f
        }

        document.finishPage(page)

        val outputFile = File(sharedDir, "${PREFIX}${note.id}_${System.currentTimeMillis()}.pdf")
        outputFile.outputStream().use { out ->
            document.writeTo(out)
        }
        document.close()
        outputFile
    }.getOrNull()

    /**
     * Generates a paginated PDF combining multiple sticky notes.
     */
    fun generateNotesPdf(notes: List<MemoryEntity>, imageLoader: (String) -> File): File? = runCatching {
        cleanupTemporaryPdfs()
        val document = PdfDocument()
        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas
        var currentY = MARGIN.toFloat()

        val titlePaint = TextPaint().apply {
            color = Color.BLACK
            textSize = 16f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val datePaint = TextPaint().apply {
            color = Color.DKGRAY
            textSize = 9f
            isAntiAlias = true
        }

        val bodyPaint = TextPaint().apply {
            color = Color.parseColor("#1C1C1E")
            textSize = 11f
            isAntiAlias = true
        }

        val dividerPaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }

        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun advancePage() {
            document.finishPage(page)
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            page = document.startPage(pageInfo)
            canvas = page.canvas
            currentY = MARGIN.toFloat()
        }

        notes.forEachIndexed { noteIndex, note ->
            if (noteIndex > 0) {
                if (currentY + 24f > PAGE_HEIGHT - MARGIN) {
                    advancePage()
                } else {
                    canvas.drawLine(MARGIN.toFloat(), currentY, (PAGE_WIDTH - MARGIN).toFloat(), currentY, dividerPaint)
                    currentY += 16f
                }
            }

            // Title
            if (note.title.isNotBlank()) {
                val titleLayout = StaticLayout.Builder.obtain(note.title, 0, note.title.length, titlePaint, PRINTABLE_WIDTH)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build()
                if (currentY + titleLayout.height > PAGE_HEIGHT - MARGIN) advancePage()
                canvas.save()
                canvas.translate(MARGIN.toFloat(), currentY)
                titleLayout.draw(canvas)
                canvas.restore()
                currentY += titleLayout.height + 4f
            }

            // Date
            val dateText = formatPdfDate(note.updatedAt)
            val dateLayout = StaticLayout.Builder.obtain(dateText, 0, dateText.length, datePaint, PRINTABLE_WIDTH)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            canvas.save()
            canvas.translate(MARGIN.toFloat(), currentY)
            dateLayout.draw(canvas)
            canvas.restore()
            currentY += dateLayout.height + 8f

            // Body
            val body = note.note.orEmpty().trim()
            if (body.isNotBlank()) {
                val bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length, bodyPaint, PRINTABLE_WIDTH)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.2f)
                    .build()

                var lineStart = 0
                while (lineStart < bodyLayout.lineCount) {
                    val availableHeight = (PAGE_HEIGHT - MARGIN) - currentY
                    val firstLineHeight = bodyLayout.getLineBottom(lineStart) - bodyLayout.getLineTop(lineStart)
                    if (availableHeight < firstLineHeight) advancePage()

                    var lineEnd = lineStart
                    while (lineEnd < bodyLayout.lineCount &&
                        (bodyLayout.getLineBottom(lineEnd) - bodyLayout.getLineTop(lineStart)) <= (PAGE_HEIGHT - MARGIN - currentY)
                    ) {
                        lineEnd++
                    }
                    if (lineEnd == lineStart) lineEnd = lineStart + 1

                    val clipTop = bodyLayout.getLineTop(lineStart).toFloat()
                    val clipBottom = bodyLayout.getLineBottom(lineEnd - 1).toFloat()
                    val drawnHeight = clipBottom - clipTop

                    canvas.save()
                    canvas.clipRect(MARGIN.toFloat(), currentY, (PAGE_WIDTH - MARGIN).toFloat(), currentY + drawnHeight)
                    canvas.translate(MARGIN.toFloat(), currentY - clipTop)
                    bodyLayout.draw(canvas)
                    canvas.restore()

                    currentY += drawnHeight + 12f
                    lineStart = lineEnd
                }
            }

            // Images
            val images = note.images()
            for (path in images) {
                val file = imageLoader(path)
                if (!file.isFile) continue
                val bitmap = decodeDownsampled(file, maxDimension = 1000) ?: continue
                val origW = bitmap.width.toFloat()
                val origH = bitmap.height.toFloat()
                val maxH = 260f
                val scale = minOf(PRINTABLE_WIDTH.toFloat() / origW, maxH / origH, 1f)
                val drawW = origW * scale
                val drawH = origH * scale

                if (currentY + drawH > PAGE_HEIGHT - MARGIN) advancePage()

                val drawX = MARGIN + (PRINTABLE_WIDTH - drawW) / 2f
                val destRect = RectF(drawX, currentY, drawX + drawW, currentY + drawH)
                canvas.drawBitmap(bitmap, null, destRect, imagePaint)
                currentY += drawH + 12f
            }
        }

        document.finishPage(page)

        val outputFile = File(sharedDir, "${PREFIX}batch_${System.currentTimeMillis()}.pdf")
        outputFile.outputStream().use { out -> document.writeTo(out) }
        document.close()
        outputFile
    }.getOrNull()

    private fun decodeDownsampled(file: File, maxDimension: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val maxOut = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxOut / (sample * 2) >= maxDimension) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    private fun formatPdfDate(timestamp: Long): String =
        SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(timestamp))

    companion object {
        const val PAGE_WIDTH = 595 // Standard A4 points
        const val PAGE_HEIGHT = 842
        const val MARGIN = 40
        const val PRINTABLE_WIDTH = PAGE_WIDTH - (MARGIN * 2)
        private const val PREFIX = "note_share_"
        private const val STALE_PDF_MS = 60 * 60 * 1000L // 1 hour
    }
}
