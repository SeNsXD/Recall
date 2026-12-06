package com.recall.app.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportItem(
    val id: Long,
    val category: String,
    val title: String,
    val details: String? = null,
    val date: String? = null,
    val amount: String? = null,
    val notes: String? = null,
    val imageFile: File? = null,
    val isSensitive: Boolean = false,
)

object DataExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40
    private const val PRINTABLE_WIDTH = PAGE_WIDTH - (MARGIN * 2)

    /**
     * Pure RFC 4180 compliant CSV field escaping.
     * Encloses field in quotes if it contains commas, quotes, carriage returns, or line feeds.
     * Escapes internal double-quotes by doubling them.
     */
    fun escapeCsv(value: String?): String {
        if (value == null) return ""
        if (value.isEmpty()) return ""
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    /**
     * Filters items based on sensitivity rules.
     * Sensitive items (passwords, locked notes, secure cards) are excluded unless explicitly allowed.
     */
    fun filterExportItems(items: List<ExportItem>, includeSensitive: Boolean): List<ExportItem> {
        return if (includeSensitive) {
            items
        } else {
            items.filterNot { it.isSensitive }
        }
    }

    /**
     * Generates a well-formatted CSV string with header and rows.
     */
    fun generateCsv(category: String, items: List<ExportItem>, includeSensitive: Boolean): String {
        val filtered = filterExportItems(items, includeSensitive)
        val sb = StringBuilder()

        if (includeSensitive && filtered.any { it.isSensitive }) {
            sb.append("# NOTICE: THIS FILE CONTAINS SENSITIVE DATA\n")
        }
        sb.append("Category,Title,Details,Date,Amount,Notes,Sensitive\n")

        for (item in filtered) {
            sb.append(escapeCsv(item.category)).append(",")
            sb.append(escapeCsv(item.title)).append(",")
            sb.append(escapeCsv(item.details)).append(",")
            sb.append(escapeCsv(item.date)).append(",")
            sb.append(escapeCsv(item.amount)).append(",")
            sb.append(escapeCsv(item.notes)).append(",")
            sb.append(if (item.isSensitive) "YES" else "NO").append("\n")
        }

        return sb.toString()
    }

    /**
     * Generates a clean, paginated PDF report using [PdfDocument].
     */
    fun generatePdf(
        context: Context,
        category: String,
        items: List<ExportItem>,
        includeSensitive: Boolean
    ): File? = runCatching {
        val filtered = filterExportItems(items, includeSensitive)
        val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val dateStr = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(Date())
        val cleanCat = category.replace(Regex("[^A-Za-z0-9]"), "_")
        val outputFile = File(sharedDir, "Recall_Export_${cleanCat}_$dateStr.pdf")

        val document = PdfDocument()
        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas
        var currentY = MARGIN.toFloat()

        val headerPaint = TextPaint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 20f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val subHeaderPaint = TextPaint().apply {
            color = Color.parseColor("#64748B")
            textSize = 10f
            isAntiAlias = true
        }

        val warningPaint = TextPaint().apply {
            color = Color.parseColor("#DC2626")
            textSize = 11f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val itemTitlePaint = TextPaint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 14f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val bodyPaint = TextPaint().apply {
            color = Color.parseColor("#334155")
            textSize = 11f
            isAntiAlias = true
        }

        val labelPaint = TextPaint().apply {
            color = Color.parseColor("#475569")
            textSize = 11f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val linePaint = android.graphics.Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        fun advancePage() {
            document.finishPage(page)
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            page = document.startPage(pageInfo)
            canvas = page.canvas
            currentY = MARGIN.toFloat()
        }

        // Draw Document Header
        val displayDate = SimpleDateFormat("d MMMM yyyy, h:mm a", Locale.getDefault()).format(Date())
        val headerText = "Recall Report — $category"
        canvas.drawText(headerText, MARGIN.toFloat(), currentY + 18f, headerPaint)
        currentY += 26f

        canvas.drawText("Exported: $displayDate · Total items: ${filtered.size}", MARGIN.toFloat(), currentY + 10f, subHeaderPaint)
        currentY += 18f

        if (includeSensitive && filtered.any { it.isSensitive }) {
            canvas.drawText("CONFIDENTIAL: THIS REPORT CONTAINS SENSITIVE DATA", MARGIN.toFloat(), currentY + 12f, warningPaint)
            currentY += 20f
        }

        canvas.drawLine(MARGIN.toFloat(), currentY, (PAGE_WIDTH - MARGIN).toFloat(), currentY, linePaint)
        currentY += 16f

        // Draw Items
        for (item in filtered) {
            if (currentY > PAGE_HEIGHT - MARGIN - 60) {
                advancePage()
            }

            // Title
            val titleLayout = StaticLayout.Builder.obtain(item.title, 0, item.title.length, itemTitlePaint, PRINTABLE_WIDTH)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()

            canvas.save()
            canvas.translate(MARGIN.toFloat(), currentY)
            titleLayout.draw(canvas)
            canvas.restore()
            currentY += titleLayout.height + 6f

            // Key Fields (Dates, Amounts, Details)
            val metaParts = listOfNotNull(
                item.date?.let { "Date: $it" },
                item.amount?.let { "Amount: $it" },
                item.details?.takeIf { it.isNotBlank() }
            )
            if (metaParts.isNotEmpty()) {
                val metaText = metaParts.joinToString("  |  ")
                val metaLayout = StaticLayout.Builder.obtain(metaText, 0, metaText.length, labelPaint, PRINTABLE_WIDTH)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build()

                canvas.save()
                canvas.translate(MARGIN.toFloat(), currentY)
                metaLayout.draw(canvas)
                canvas.restore()
                currentY += metaLayout.height + 4f
            }

            // Notes
            if (!item.notes.isNullOrBlank()) {
                val notesLayout = StaticLayout.Builder.obtain(item.notes, 0, item.notes.length, bodyPaint, PRINTABLE_WIDTH)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build()

                if (currentY + notesLayout.height > PAGE_HEIGHT - MARGIN) {
                    advancePage()
                }

                canvas.save()
                canvas.translate(MARGIN.toFloat(), currentY)
                notesLayout.draw(canvas)
                canvas.restore()
                currentY += notesLayout.height + 6f
            }

            // Image if present
            if (item.imageFile != null && item.imageFile.isFile && item.imageFile.canRead()) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(item.imageFile.absolutePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        val maxImgWidth = PRINTABLE_WIDTH.toFloat()
                        val maxImgHeight = 160f
                        val scale = minOf(maxImgWidth / opts.outWidth, maxImgHeight / opts.outHeight)
                        val drawWidth = (opts.outWidth * scale).toInt()
                        val drawHeight = (opts.outHeight * scale).toInt()

                        if (currentY + drawHeight > PAGE_HEIGHT - MARGIN) {
                            advancePage()
                        }

                        val sampleOpts = BitmapFactory.Options().apply {
                            inSampleSize = calculateInSampleSize(opts, drawWidth, drawHeight)
                        }
                        val bitmap = BitmapFactory.decodeFile(item.imageFile.absolutePath, sampleOpts)
                        if (bitmap != null) {
                            val destRect = android.graphics.RectF(MARGIN.toFloat(), currentY, MARGIN.toFloat() + drawWidth, currentY + drawHeight)
                            canvas.drawBitmap(bitmap, null, destRect, null)
                            bitmap.recycle()
                            currentY += drawHeight + 10f
                        }
                    }
                }
            }

            // Separator between items
            currentY += 8f
            canvas.drawLine(MARGIN.toFloat(), currentY, (PAGE_WIDTH - MARGIN).toFloat(), currentY, linePaint)
            currentY += 14f
        }

        document.finishPage(page)
        document.writeTo(outputFile.outputStream())
        document.close()
        outputFile
    }.getOrNull()

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.run { outHeight to outWidth }
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
