package com.recall.app.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Read-only look at the file the user just picked, before it is copied into Recall. */
@Composable
fun SelectedFilePreview(uri: Uri, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val meta = produceState(initialValue = "Selected file" to null as String?, uri) {
        value = withContext(Dispatchers.IO) {
            var name = "Selected file"
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) name = cursor.getString(index) ?: name
                    }
                }
            }
            name to context.contentResolver.getType(uri)
        }
    }.value
    val name = meta.first
    val mime = meta.second.orEmpty()
    val ext = name.substringAfterLast('.', "").lowercase()
    val image = mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    val pdf = mime == "application/pdf" || ext == "pdf"
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("This is the file you are about to add", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Surface(
            modifier = Modifier.fillMaxWidth().height(if (image || pdf) 180.dp else 84.dp),
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceVariant,
        ) {
            when {
                image -> AsyncImage(
                    model = uri,
                    contentDescription = "Preview of $name",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                )
                pdf -> ContentPdfThumb(uri, Modifier.fillMaxSize())
                else -> Row(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(dropIconFor(mime.ifBlank { null }), null, tint = colors.primary, modifier = Modifier.size(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(mime.ifBlank { ext.uppercase().ifBlank { "File" } }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        if (image || pdf) {
            Text(name, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ContentPdfThumb(uri: Uri, modifier: Modifier) {
    val context = LocalContext.current
    val bitmap = produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        if (renderer.pageCount <= 0) return@runCatching null
                        renderer.openPage(0).use { page ->
                            val width = 480
                            val height = (width * (page.height / page.width.toFloat())).toInt().coerceIn(120, 720)
                            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { output ->
                                output.eraseColor(android.graphics.Color.WHITE)
                                page.render(output, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    }
                }
            }.getOrNull()
        }
    }.value
    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "PDF preview",
            contentScale = ContentScale.Fit,
            modifier = modifier.background(androidx.compose.ui.graphics.Color.White),
        )
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(dropIconFor("application/pdf"), null, tint = MaterialTheme.colorScheme.primary)
                Text("PDF", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
