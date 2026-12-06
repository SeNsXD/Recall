package com.recall.app.capture

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.util.regex.Pattern

enum class CaptureDestination(val label: String) {
    SHARED_VAULT("Documents"),
    NOTE("Note"),
    SNAP_TEXT("Screen Snap"),
    FILES("Documents")
}

const val MAX_CAPTURE_ITEMS = 10
const val MAX_CAPTURE_FILE_SIZE_BYTES = 100L * 1024L * 1024L // 100 MB

data class CaptureMediaItem(
    val uri: Uri? = null,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long? = null,
) {
    val isOversized: Boolean get() = sizeBytes != null && sizeBytes > MAX_CAPTURE_FILE_SIZE_BYTES
}

data class ParsedCapture(
    val text: String? = null,
    val subject: String? = null,
    val mediaItems: List<CaptureMediaItem> = emptyList(),
) {
    val hasText: Boolean get() = !text.isNullOrBlank()
    val hasMedia: Boolean get() = mediaItems.isNotEmpty()
    val isSingleImage: Boolean get() = mediaItems.size == 1 && isImage(mediaItems.first())
    val isMultipleImages: Boolean get() = mediaItems.size > 1 && mediaItems.all { isImage(it) }
    val isDocument: Boolean get() = mediaItems.isNotEmpty() && !isSingleImage && !isMultipleImages
    val isUrl: Boolean get() = text != null && isUrlText(text)
    val isEmpty: Boolean get() = !hasText && !hasMedia
    val hasOversizedItem: Boolean get() = mediaItems.any { it.isOversized }

    val suggestedTitle: String
        get() {
            if (!subject.isNullOrBlank()) return subject.trim().take(100)
            if (mediaItems.size == 1) {
                val name = mediaItems.first().displayName
                val clean = name.substringBeforeLast('.').trim()
                if (clean.isNotBlank()) return clean.take(100)
            }
            if (hasText) {
                val t = text!!.trim()
                if (isUrl) {
                    val domain = extractDomain(t)
                    if (!domain.isNullOrBlank()) return domain
                }
                val firstLine = t.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                if (firstLine.isNotBlank()) {
                    return if (firstLine.length > 80) firstLine.take(80).trimEnd() + "…" else firstLine
                }
            }
            return when {
                isSingleImage -> "Captured Photo"
                isMultipleImages -> "${mediaItems.size} Photos"
                isDocument -> "Shared File"
                else -> "Captured Note"
            }
        }

    val availableDestinations: List<CaptureDestination>
        get() = if (isEmpty) emptyList() else listOf(CaptureDestination.SHARED_VAULT)

    val defaultDestination: CaptureDestination
        get() = availableDestinations.firstOrNull() ?: CaptureDestination.NOTE

    companion object {
        fun isImage(item: CaptureMediaItem): Boolean {
            val mime = item.mimeType?.lowercase().orEmpty()
            if (mime.startsWith("image/")) return true
            val ext = item.displayName.substringAfterLast('.', "").lowercase()
            return ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
        }

        fun isUrlText(text: String): Boolean {
            val trimmed = text.trim()
            return (trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)) &&
                    !trimmed.contains(" ")
        }

        fun extractDomain(url: String): String? {
            return try {
                val clean = url.trim()
                val withoutProto = if (clean.contains("://")) clean.substringAfter("://") else clean
                val host = withoutProto.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').removePrefix("www.")
                if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) null else host.ifBlank { null }
            } catch (_: Exception) {
                null
            }
        }
    }
}

object CaptureParser {
    fun parse(intent: Intent, contentResolver: ContentResolver? = null): ParsedCapture {
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE && action != Intent.ACTION_PROCESS_TEXT) {
            return ParsedCapture()
        }

        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            ?: intent.getStringExtra(Intent.EXTRA_TITLE)

        var rawText: String? = null
        if (action == Intent.ACTION_PROCESS_TEXT) {
            val processText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            if (!processText.isNullOrBlank()) {
                rawText = processText.toString()
            }
        }
        if (rawText.isNullOrBlank()) {
            val extraText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
            if (!extraText.isNullOrBlank()) {
                rawText = extraText.toString()
            }
        }
        if (rawText.isNullOrBlank()) {
            val html = intent.getStringExtra(Intent.EXTRA_HTML_TEXT)
            if (!html.isNullOrBlank()) {
                rawText = cleanHtml(html)
            }
        }

        val uris = linkedSetOf<Uri>()
        if (action == Intent.ACTION_SEND) {
            val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } catch (_: Exception) {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            streamUri?.let { uris.add(it) }
            intent.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
            }
            if (uris.isEmpty()) intent.data?.let(uris::add)
        } else if (action == Intent.ACTION_SEND_MULTIPLE) {
            val streamUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } catch (_: Exception) {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
            }
            streamUris.orEmpty().filterNotNull().forEach { uris.add(it) }
            intent.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
            }
            if (uris.isEmpty()) intent.data?.let(uris::add)
        }

        // ClipData fallback for text
        if (rawText.isNullOrBlank()) {
            rawText = intent.clipData?.let { clip ->
                (0 until clip.itemCount).asSequence()
                    .mapNotNull { clip.getItemAt(it).text?.toString()?.takeIf { text -> text.isNotBlank() } }
                    .firstOrNull()
            }
        }

        val mediaItems = uris.take(MAX_CAPTURE_ITEMS).map { uri ->
            resolveMediaItem(uri, contentResolver, intent.type)
        }

        return ParsedCapture(
            text = rawText?.trim()?.ifBlank { null },
            subject = subject?.trim()?.ifBlank { null },
            mediaItems = mediaItems
        )
    }

    fun resolveMediaItem(uri: Uri, contentResolver: ContentResolver?, fallbackMimeType: String?): CaptureMediaItem {
        var displayName: String? = null
        var sizeBytes: Long? = null
        var mimeType: String? = null

        if (contentResolver != null) {
            try {
                mimeType = contentResolver.getType(uri)
            } catch (_: Exception) {}

            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                try {
                    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        val resolvedDisplayName = displayName?.ifBlank { null }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
            ?: "shared_file"

        if (mimeType.isNullOrBlank() || mimeType == "*/*") {
            mimeType = fallbackMimeType?.takeUnless { it == "*/*" }
        }
        if (mimeType.isNullOrBlank() || mimeType == "*/*") {
            val ext = resolvedDisplayName.substringAfterLast('.', "").lowercase()
            if (ext.isNotBlank()) {
                mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            }
        }

        return CaptureMediaItem(
            uri = uri,
            displayName = resolvedDisplayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes
        )
    }

    fun cleanHtml(html: String): String {
        return html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<p\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]*>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .trim()
    }
}

