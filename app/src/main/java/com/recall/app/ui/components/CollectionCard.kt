package com.recall.app.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.ui.graphics.Color
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Grid and Gallery layouts for a saved visual item.
 * List rows stay on their existing cards so the compact layout does not change.
 */
@Composable
fun CollectionCard(
    mode: ViewMode,
    title: String,
    meta: String,
    preview: File?,
    image: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pdf: Boolean = false,
    locked: Boolean = false,
    onLockClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    badge: (@Composable BoxScope.() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    borderColor: androidx.compose.ui.graphics.Color? = null,
    borderless: Boolean = false,
) {
    val gallery = mode == ViewMode.Gallery
    val previewHeight = if (gallery) 220.dp else 112.dp
    val shape = RoundedCornerShape(12.dp)
    val colors = MaterialTheme.colorScheme
    RecallCard(modifier.fillMaxWidth(), onClick = onClick, onLongClick = onLongClick, contentPadding = if (gallery) 10.dp else 8.dp, selected = selected, borderColor = borderColor, borderless = borderless) {
        Box(
            Modifier.fillMaxWidth().height(previewHeight).clip(shape).background(colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val isVideo = preview?.name?.endsWith(".mp4", ignoreCase = true) == true || icon == Icons.Outlined.Videocam
            when {
                locked -> Icon(Icons.Outlined.Lock, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(if (gallery) 36.dp else 26.dp))
                isVideo && preview?.isFile == true -> VideoFileThumb(preview, Modifier.fillMaxSize())
                image && preview?.isFile == true -> AsyncImage(
                    model = preview,
                    contentDescription = "Preview of $title",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                pdf && preview?.isFile == true -> PdfFileThumb(preview, Modifier.fillMaxSize())
                else -> Icon(icon, null, tint = colors.primary, modifier = Modifier.size(if (gallery) 40.dp else 28.dp))
            }
            if (badge != null) {
                badge()
            }
        }
        Spacer(Modifier.height(8.dp))
        if (gallery) {
            Text(
                if (meta.isBlank()) title else "$title · $meta",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onLockClick != null) {
            Row(
                Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .border(1.dp, colors.outline, RoundedCornerShape(999.dp))
                    .clickable(role = Role.Button, onClick = onLockClick),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    null,
                    tint = colors.primary,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    if (locked) "Unlock" else "Lock",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurface,
                )
            }
        }
        if (!locked) {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { actions() }
        }
    }
}

@Composable
fun PdfFileThumb(file: File, modifier: Modifier = Modifier) {
    var bitmap by remember(file.path) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(file.path) { mutableStateOf(false) }
    LaunchedEffect(file.path) {
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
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
        if (rendered == null) failed = true else bitmap = rendered
    }
    when {
        bitmap != null -> androidx.compose.foundation.Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "PDF preview",
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
        failed -> Box(modifier, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary)
        }
        else -> Box(modifier, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.PictureAsPdf, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
