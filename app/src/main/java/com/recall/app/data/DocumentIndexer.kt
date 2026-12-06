package com.recall.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.recall.app.data.local.DocumentIndexDao
import com.recall.app.data.local.DocumentIndexEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

data class DocumentSearchMatch(
    val fileId: Long,
    val pageNumber: Int,
    val matchedSnippet: String,
)

class DocumentIndexer(
    private val context: Context,
    private val dao: DocumentIndexDao,
    private val ocrEngine: OcrEngine,
) {
    companion object {
        const val MAX_PDF_PAGES = 30
        const val MAX_DOCUMENT_SIZE_BYTES = 30L * 1024L * 1024L // 30 MB
        const val MAX_TEXT_FILE_SIZE_BYTES = 2L * 1024L * 1024L  // 2 MB
        const val RENDER_MAX_WIDTH = 1080
    }

    suspend fun indexFile(fileId: Long, file: File, mimeType: String?, displayName: String): Int = withContext(Dispatchers.IO) {
        if (!file.isFile || !file.canRead()) return@withContext 0
        if (file.length() > MAX_DOCUMENT_SIZE_BYTES) return@withContext 0

        val ext = displayName.substringAfterLast('.', "").lowercase()
        val mime = mimeType?.lowercase().orEmpty()

        when {
            // Text and code files
            mime.startsWith("text/") || ext in setOf("txt", "md", "csv", "json", "xml", "log", "kt", "java", "html", "css", "js", "yaml", "yml") -> {
                indexTextFile(fileId, file)
            }
            // PDF files
            mime == "application/pdf" || ext == "pdf" -> {
                indexPdfFile(fileId, file)
            }
            else -> 0
        }
    }

    private suspend fun indexTextFile(fileId: Long, file: File): Int = withContext(Dispatchers.IO) {
        if (file.length() > MAX_TEXT_FILE_SIZE_BYTES) return@withContext 0
        try {
            val content = file.readText(Charsets.UTF_8).trim()
            if (content.isNotBlank()) {
                val entity = DocumentIndexEntity(
                    fileId = fileId,
                    pageNumber = 1,
                    extractedText = content.take(50_000),
                    indexedAt = System.currentTimeMillis()
                )
                dao.insertPage(entity)
                1
            } else 0
        } catch (_: Exception) {
            0
        }
    }

    private suspend fun indexPdfFile(fileId: Long, file: File): Int = withContext(Dispatchers.IO) {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var indexedCount = 0

        try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val pagesToProcess = minOf(renderer.pageCount, MAX_PDF_PAGES)

            for (pageIndex in 0 until pagesToProcess) {
                coroutineContext.ensureActive()
                var page: PdfRenderer.Page? = null
                var bitmap: Bitmap? = null
                try {
                    page = renderer.openPage(pageIndex)
                    val width = minOf(page.width, RENDER_MAX_WIDTH)
                    val height = ((page.height.toFloat() / page.width.toFloat()) * width).toInt().coerceAtLeast(1)
                    bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    val text = ocrEngine.readBitmap(bitmap).trim()
                    if (text.isNotBlank()) {
                        dao.insertPage(
                            DocumentIndexEntity(
                                fileId = fileId,
                                pageNumber = pageIndex + 1,
                                extractedText = text,
                                indexedAt = System.currentTimeMillis()
                            )
                        )
                        indexedCount++
                    }
                } catch (_: Exception) {
                    // Skip unreadable page
                } finally {
                    bitmap?.recycle()
                    page?.close()
                }
            }
        } catch (_: Exception) {
            // Catches encrypted/password-protected/corrupt PDFs
        } finally {
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
        indexedCount
    }

    fun searchContent(query: String): Flow<List<DocumentIndexEntity>> {
        val escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return dao.search("%$escaped%")
    }

    suspend fun removeForFile(fileId: Long) {
        dao.deleteForFile(fileId)
    }
}
