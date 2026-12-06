package com.recall.app.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import com.recall.app.ui.theme.RecallAccent
import kotlinx.coroutines.delay
import com.recall.app.data.DocxTextReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal enum class RecallFilePreviewKind { IMAGE, VIDEO, PDF, DOCX, TEXT, OTHER }

internal fun recallFilePreviewKind(mimeType: String?, fileName: String): RecallFilePreviewKind {
    val mime = mimeType.orEmpty().lowercase()
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") -> RecallFilePreviewKind.IMAGE
        mime.startsWith("video/") || ext in setOf("mp4", "3gp", "webm", "mkv", "mov") -> RecallFilePreviewKind.VIDEO
        mime == "application/pdf" || ext == "pdf" -> RecallFilePreviewKind.PDF
        mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" || ext == "docx" -> RecallFilePreviewKind.DOCX
        mime.startsWith("text/") || ext in setOf("txt", "md", "csv", "json", "xml", "log", "kt", "java", "html", "css", "js") -> RecallFilePreviewKind.TEXT
        else -> RecallFilePreviewKind.OTHER
    }
}

/**
 * Recall's in-app file viewer. Images, PDFs and text-based files stay inside the app.
 * Other binary formats get a safe fallback card instead of silently handing them away.
 */
@Composable
fun FilePreviewDialog(
    file: File,
    title: String,
    mimeType: String?,
    onDismiss: () -> Unit,
    onOpenExternally: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
) {
    val kind = recallFilePreviewKind(mimeType, file.name)
    val info = remember(file.path, mimeType) { previewInfo(file, mimeType, kind) }
    when (kind) {
        RecallFilePreviewKind.IMAGE ->
            ImagePreviewDialog(model = file, title = title, onDismiss = onDismiss, secure = false, onOpenExternally = onOpenExternally, onShare = onShare,
                extraActions = {}, subtitle = info.subtitle, details = info.details)
        RecallFilePreviewKind.VIDEO ->
            VideoPreviewDialog(file = file, title = title, onDismiss = onDismiss, onOpenExternally = onOpenExternally, onShare = onShare, info = info)
        RecallFilePreviewKind.PDF ->
            PdfPreviewDialog(file = file, title = title, onDismiss = onDismiss, onOpenExternally = onOpenExternally, onShare = onShare, info = info)
        RecallFilePreviewKind.DOCX ->
            DocxPreviewDialog(file = file, title = title, onDismiss = onDismiss, onOpenExternally = onOpenExternally, onShare = onShare, info = info)
        RecallFilePreviewKind.TEXT ->
            TextFilePreviewDialog(file = file, title = title, onDismiss = onDismiss, onOpenExternally = onOpenExternally, onShare = onShare, info = info)
        RecallFilePreviewKind.OTHER -> UnsupportedFilePreviewDialog(file, title, mimeType, onDismiss, onOpenExternally, onShare, info)
    }
}

private fun readableSize(bytes: Long): String = when {
    bytes <= 0L -> "—"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}

private class PreviewInfo(val subtitle: String, val details: PreviewDetails)

/** Type, size and date for the viewer's header line and Details sheet. */
private fun previewInfo(file: File, mimeType: String?, kind: RecallFilePreviewKind): PreviewInfo {
    val label = when (kind) {
        RecallFilePreviewKind.IMAGE -> "Image"
        RecallFilePreviewKind.VIDEO -> "Video"
        RecallFilePreviewKind.PDF -> "PDF"
        RecallFilePreviewKind.DOCX -> "Word document"
        RecallFilePreviewKind.TEXT -> "Text"
        RecallFilePreviewKind.OTHER -> "Document"
    }
    val size = readableSize(file.length())
    val date = if (file.lastModified() > 0) java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(file.lastModified())) else null
    val type = mimeType?.takeIf { it.isNotBlank() } ?: file.extension.uppercase().ifBlank { "Unknown" }
    val rows = buildList {
        add("Type" to type)
        add("Size" to size)
        if (date != null) add("Date" to date)
    }
    return PreviewInfo(listOfNotNull(label, size.takeIf { it != "—" }, date).joinToString(" · "), PreviewDetails(rows))
}

@Composable
internal fun AskFileInlinePreview(file: File, title: String, mimeType: String?, onExpand: () -> Unit) {
    val kind = recallFilePreviewKind(mimeType, file.name)
    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .35f), shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (kind == RecallFilePreviewKind.IMAGE) Icons.Outlined.Image else Icons.Outlined.Description,
                    null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.weight(1f))
                Text(when (kind) {
                    RecallFilePreviewKind.IMAGE -> "Image"
                    RecallFilePreviewKind.PDF -> "PDF"
                    RecallFilePreviewKind.TEXT -> "Text"
                    RecallFilePreviewKind.VIDEO -> "Video"
                    RecallFilePreviewKind.DOCX -> "Word document"
                    RecallFilePreviewKind.OTHER -> mimeType ?: file.extension.uppercase().ifBlank { "File" }
                }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                !file.isFile -> Text("This file is no longer available.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                kind == RecallFilePreviewKind.IMAGE -> InlineImagePreview(file, title, onExpand)
                kind == RecallFilePreviewKind.PDF -> Box(Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.small)) {
                    PdfPage(file, 0)
                }
                kind == RecallFilePreviewKind.TEXT -> InlineTextPreview(file)
                else -> Text("Inline preview isn't available for this file type.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onExpand, modifier = Modifier.heightIn(min = 44.dp)) { Text("Expand preview") }
        }
    }
}

@Composable
private fun InlineImagePreview(file: File, title: String, onExpand: () -> Unit) {
    var failed by remember(file.path) { mutableStateOf(false) }
    if (failed) {
        Text("This image couldn't be previewed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        AsyncImage(
            model = file,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onExpand),
            onError = { failed = true },
        )
    }
}

@Composable
private fun InlineTextPreview(file: File) {
    var text by remember(file.path) { mutableStateOf<String?>(null) }
    var failed by remember(file.path) { mutableStateOf(false) }
    LaunchedEffect(file.path) {
        runCatching { readTextPreview(file, 1_200) }
            .onSuccess { text = it }
            .onFailure { failed = true }
    }
    when {
        failed -> Text("This file couldn't be previewed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        text == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        else -> Text(text.orEmpty(), style = MaterialTheme.typography.bodySmall, maxLines = 8, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** Plays a saved video inside Recall with modern play/seek controls placed safely above the action bar. */
@Composable
private fun VideoPreviewDialog(file: File, title: String, onDismiss: () -> Unit, onOpenExternally: (() -> Unit)?, onShare: (() -> Unit)?, info: PreviewInfo) {
    var videoViewRef by remember { mutableStateOf<android.widget.VideoView?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(videoViewRef, isPlaying) {
        while (true) {
            val vv = videoViewRef
            if (vv != null && !isSeeking) {
                currentPosition = vv.currentPosition.toLong().coerceAtLeast(0L)
                val dur = vv.duration.toLong().coerceAtLeast(0L)
                if (dur > 0L) duration = dur
                isPlaying = vv.isPlaying
            }
            delay(200L)
        }
    }

    FullScreenPreviewShell(
        title = title,
        onDismiss = onDismiss,
        subtitle = info.subtitle,
        onOpenExternally = onOpenExternally,
        onShare = onShare,
        bottomBar = true,
        details = info.details,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        val vv = videoViewRef ?: return@clickable
                        if (vv.isPlaying) {
                            vv.pause()
                            isPlaying = false
                        } else {
                            vv.start()
                            isPlaying = true
                        }
                    },
                factory = { ctx ->
                    android.widget.FrameLayout(ctx).apply {
                        val video = android.widget.VideoView(ctx).apply {
                            setVideoPath(file.absolutePath)
                            setOnPreparedListener { mp ->
                                duration = mp.duration.toLong().coerceAtLeast(0L)
                                mp.isLooping = false
                                start()
                                isPlaying = true
                            }
                            setOnCompletionListener {
                                isPlaying = false
                            }
                        }
                        videoViewRef = video
                        addView(
                            video,
                            android.widget.FrameLayout.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.Gravity.CENTER
                            )
                        )
                    }
                },
                onRelease = {
                    videoViewRef?.stopPlayback()
                    videoViewRef = null
                },
            )

            // Modern, sleek Compose video controls placed safely ABOVE the bottom Open in app bar
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 84.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xD910131C),
                border = BorderStroke(1.dp, Color(0x25FFFFFF)),
                shadowElevation = 12.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatVideoDuration(if (isSeeking) (seekProgress * duration).toLong() else currentPosition),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        )

                        Surface(
                            onClick = {
                                val vv = videoViewRef ?: return@Surface
                                if (vv.isPlaying) {
                                    vv.pause()
                                    isPlaying = false
                                } else {
                                    vv.start()
                                    isPlaying = true
                                }
                            },
                            shape = CircleShape,
                            color = RecallAccent,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color(0xFF14161C),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Text(
                            text = formatVideoDuration(duration),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        )
                    }

                    Slider(
                        value = if (duration > 0) {
                            if (isSeeking) seekProgress else (currentPosition.toFloat() / duration).coerceIn(0f, 1f)
                        } else 0f,
                        onValueChange = {
                            isSeeking = true
                            seekProgress = it
                        },
                        onValueChangeFinished = {
                            val targetMs = (seekProgress * duration).toInt()
                            videoViewRef?.seekTo(targetMs)
                            currentPosition = targetMs.toLong()
                            isSeeking = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = RecallAccent,
                            activeTrackColor = RecallAccent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                    )
                }
            }
        }
    }
}

private fun formatVideoDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

@Composable
private fun PdfPreviewDialog(file: File, title: String, onDismiss: () -> Unit, onOpenExternally: (() -> Unit)?, onShare: (() -> Unit)?, info: PreviewInfo) {
    var pageCount by remember(file.path) { mutableIntStateOf(0) }
    var failed by remember(file.path) { mutableStateOf(false) }
    LaunchedEffect(file.path) {
        runCatching {
            withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                    PdfRenderer(descriptor).use { it.pageCount }
                }
            }
        }.onSuccess { pageCount = it }.onFailure { failed = true }
    }
    val pages = rememberLazyListState()
    val current by remember { derivedStateOf { (pages.firstVisibleItemIndex+1).coerceAtMost(pageCount.coerceAtLeast(1)) } }
    FullScreenPreviewShell(title,onDismiss,subtitle=if(pageCount>0) "PDF · Page $current of $pageCount" else "PDF · Loading…",onOpenExternally=onOpenExternally,onShare=onShare,bottomBar=true,details=PreviewDetails(info.details.rows + listOfNotNull(if(pageCount>0)("Pages" to "$pageCount") else null))) {
        when {
            failed -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("This PDF couldn't be previewed.")
            }
            pageCount == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> LazyColumn(
                state=pages,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items((0 until pageCount).toList(), key = { it }) { page -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text("Page ${page + 1} of $pageCount", style = MaterialTheme.typography.labelSmall); PdfPage(file, page) } }
            }
        }
    }
}

@Composable
private fun PdfPage(file: File, pageIndex: Int) {
    var bitmap by remember(file.path, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(file.path, pageIndex) { mutableStateOf(false) }
    LaunchedEffect(file.path, pageIndex) {
        runCatching {
            withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        renderer.openPage(pageIndex).use { page ->
                            val ratio = minOf(1200f / page.width, 2400f / page.height)
                            val targetWidth = (page.width * ratio).toInt().coerceAtLeast(1)
                            val targetHeight = (page.height * ratio).toInt().coerceAtLeast(1)
                            Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888).also { output ->
                                output.eraseColor(android.graphics.Color.WHITE)
                                page.render(output, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    }
                }
            }
        }.onSuccess { bitmap = it }.onFailure { failed = true }
    }

    Surface(shape = MaterialTheme.shapes.medium, color = Color.White, modifier = Modifier.fillMaxWidth()) {
        when {
            bitmap != null -> AsyncImage(
                model = bitmap,
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth(),
            )
            failed -> Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { Text("Page ${pageIndex + 1} couldn't be rendered", color = Color.DarkGray) }
            else -> Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = com.recall.app.ui.theme.contentColorForBackground(Color.White)) }
        }
    }
}

@Composable
private fun TextFilePreviewDialog(file: File, title: String, onDismiss: () -> Unit, onOpenExternally: (() -> Unit)?, onShare: (() -> Unit)?, info: PreviewInfo) {
    var content by remember(file.path) { mutableStateOf<String?>(null) }
    var failed by remember(file.path) { mutableStateOf(false) }
    LaunchedEffect(file.path) {
        runCatching { readTextPreview(file, 200_000) }
            .onSuccess { content = it }
            .onFailure { failed = true }
    }
    FullScreenPreviewShell(title, onDismiss, subtitle=info.subtitle, onOpenExternally=onOpenExternally, onShare=onShare, bottomBar=true, details=info.details) {
        when {
            failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("This file couldn't be previewed.") }
            content == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> Text(
                text = content.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            )
        }
    }
}

@Composable
private fun DocxPreviewDialog(
    file: File,
    title: String,
    onDismiss: () -> Unit,
    onOpenExternally: (() -> Unit)?,
    onShare: (() -> Unit)?,
    info: PreviewInfo,
) {
    var content by remember(file.path) { mutableStateOf<String?>(null) }
    var failed by remember(file.path) { mutableStateOf(false) }
    LaunchedEffect(file.path) {
        runCatching { readDocxPreview(file, 200_000) }
            .onSuccess { content = it }
            .onFailure { failed = true }
    }
    FullScreenPreviewShell(title, onDismiss, subtitle = info.subtitle, onOpenExternally = onOpenExternally,
        onShare = onShare, bottomBar = true, details = info.details) {
        when {
            failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("This Word document couldn't be previewed.")
            }
            content == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            content.isNullOrBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("This document has no readable text.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> Text(
                text = content.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            )
        }
    }
}

/** Reads the main WordprocessingML document part locally; images and advanced layout stay in the original file. */
private suspend fun readDocxPreview(file: File, maxCharacters: Int): String = withContext(Dispatchers.IO) {
    val extracted = DocxTextReader.read(file, maxCharacters).trim()
    if (extracted.length >= maxCharacters) extracted.take(maxCharacters) + "\n\n… Preview truncated" else extracted
}

private suspend fun readTextPreview(file: File, maxCharacters: Int): String = withContext(Dispatchers.IO) {
    file.inputStream().bufferedReader().use { reader ->
        val chars = CharArray(maxCharacters + 1)
        var count = 0
        while (count < chars.size) {
            val read = reader.read(chars, count, chars.size - count)
            if (read < 0) break
            count += read
        }
        String(chars, 0, minOf(count, maxCharacters)) + if (count > maxCharacters) "\n\n… Preview truncated" else ""
    }
}

@Composable
private fun UnsupportedFilePreviewDialog(
    file: File,
    title: String,
    mimeType: String?,
    onDismiss: () -> Unit,
    onOpenExternally: (() -> Unit)?,
    onShare: (() -> Unit)?,
    info: PreviewInfo,
) {
    FullScreenPreviewShell(title,onDismiss,subtitle=info.subtitle,onOpenExternally=onOpenExternally,onShare=onShare,bottomBar=true,details=info.details) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Outlined.Description, null, modifier = Modifier.size(54.dp))
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("${mimeType ?: file.extension.uppercase().ifBlank { "Unknown type" }} · ${file.length() / 1024L} KB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text("Recall can preview images, PDFs and text files directly. Use Open in app below to view this file in a compatible app.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

