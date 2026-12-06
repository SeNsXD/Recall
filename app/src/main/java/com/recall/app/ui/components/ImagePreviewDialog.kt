package com.recall.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.recall.app.ui.theme.*

/**
 * Image viewer. The picture fills the screen; tap to hide or show the controls, pinch or double-tap to zoom.
 * While zoomed in the controls hide and a small "Fit to screen" pill appears, which replaces the old reset button.
 */
@Composable
fun ImagePreviewDialog(model: Any, title: String, onDismiss: () -> Unit, secure: Boolean = false,
    onOpenExternally: (() -> Unit)? = null, onShare: (() -> Unit)? = null,
    extraActions: @Composable RowScope.() -> Unit = {}, subtitle: String = "Image",
    onLongPress: (() -> Unit)? = null) {
    ImagePreviewDialog(model, title, onDismiss, secure, onOpenExternally, onShare, extraActions, subtitle, null, onLongPress)
}

@Composable
internal fun ImagePreviewDialog(model: Any, title: String, onDismiss: () -> Unit, secure: Boolean,
    onOpenExternally: (() -> Unit)?, onShare: (() -> Unit)?,
    extraActions: @Composable RowScope.() -> Unit, subtitle: String, details: PreviewDetails?,
    onLongPress: (() -> Unit)? = null) {
    var zoom by remember(model) { mutableFloatStateOf(1f) }
    var offset by remember(model) { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var dragging by remember { mutableStateOf(false) }
    var loading by remember(model) { mutableStateOf(true) }
    var failed by remember(model) { mutableStateOf(false) }
    var controlsOn by remember { mutableStateOf(true) }
    val zoomed = zoom > 1.02f
    val animatedScale by animateFloatAsState(
        zoom,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "Image zoom",
    )
    val animatedX by animateFloatAsState(
        offset.x,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "Image pan x",
    )
    val animatedY by animateFloatAsState(
        offset.y,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "Image pan y",
    )
    val scale = if (dragging) zoom else animatedScale
    val x = if (dragging) offset.x else animatedX
    val y = if (dragging) offset.y else animatedY
    fun fit() { dragging = false; zoom = 1f; offset = Offset.Zero }
    FullScreenPreviewShell(title, onDismiss, subtitle = subtitle, secure = secure, onOpenExternally = onOpenExternally, onShare = onShare,
        actions = extraActions, bottomBar = true, fullBleed = true, chromeVisible = controlsOn && !zoomed, details = details) {
        Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { viewport = it }
            .pointerInput(model, onLongPress) { detectTapGestures(
                onTap = { controlsOn = !controlsOn },
                onDoubleTap = { dragging = false; zoom = if (zoom > 1f) 1f else 2.5f; offset = Offset.Zero },
                onLongPress = { onLongPress?.invoke() },
            ) }
            .pointerInput(model) { detectTransformGestures { _, pan, factor, _ ->
                dragging = true; zoom = (zoom * factor).coerceIn(1f, 5f)
                val bx = viewport.width * (zoom - 1f) / 2; val by = viewport.height * (zoom - 1f) / 2
                offset = Offset((offset.x + pan.x).coerceIn(-bx, bx), (offset.y + pan.y).coerceIn(-by, by))
            } }) {
            // Hardware bitmaps can fail to upload for some screenshots and pasted images, so this view decodes normally.
            val context = LocalContext.current
            val request = remember(model) { ImageRequest.Builder(context).data(model).allowHardware(false).crossfade(false).build() }
            // If Coil still cannot show it, try the platform decoder once before giving up.
            val fallback by produceState<ImageBitmap?>(null, model, failed) {
                value = if (failed && model is java.io.File) withContext(Dispatchers.IO) { decodeForPreview(model) } else null
            }
            val shown = fallback
            if (shown != null) {
                Image(shown, title, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(8.dp).graphicsLayer { scaleX = scale; scaleY = scale; translationX = x; translationY = y })
            } else AsyncImage(request, title, contentScale = ContentScale.Fit,
                onLoading = { loading = true; failed = false }, onSuccess = { loading = false }, onError = { loading = false; failed = true },
                modifier = Modifier.fillMaxSize().padding(8.dp).graphicsLayer { scaleX = scale; scaleY = scale; translationX = x; translationY = y })
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center), color = RecallAccent)
            if (failed && shown == null) Text("This image couldn't be displayed.", Modifier.align(Alignment.Center).padding(24.dp), color = RecallTextSecondary)

            AnimatedVisibility(
                zoomed,
                Modifier.align(Alignment.TopCenter).dialogStatusBarsPadding().padding(top = 12.dp),
                enter = fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
                exit = fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)),
            ) {
                Row(
                    Modifier.height(40.dp).clip(CircleShape).background(RecallSurface.copy(alpha = .92f)).border(1.dp, RecallOutline, CircleShape).padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("%.1f×".format(zoom), style = MaterialTheme.typography.labelLarge, color = RecallTextPrimary)
                    Box(
                        Modifier.height(28.dp).clip(CircleShape).background(RecallAccent).clickable(onClickLabel = "Fit to screen") { fit() }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Fit to screen", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium), color = RecallOnAccent) }
                }
            }
        }
    }
}

/** Multi-image full-screen viewer with navigation between images. */
@Composable
fun MultiImagePreviewDialog(
    images: List<java.io.File>,
    initialIndex: Int = 0,
    title: String = "Note image",
    onDismiss: () -> Unit,
) {
    if (images.isEmpty()) {
        onDismiss()
        return
    }
    var currentIndex by remember(images, initialIndex) { mutableIntStateOf(initialIndex.coerceIn(images.indices)) }
    val currentFile = images.getOrNull(currentIndex) ?: return
    var held by remember { mutableStateOf(false) }
    ImagePreviewDialog(
        model = currentFile,
        title = title,
        subtitle = if (images.size > 1) "Image ${currentIndex + 1} of ${images.size}" else "Image",
        onDismiss = onDismiss,
        onLongPress = { held = true },
        extraActions = {
            if (images.size > 1) {
                IconButton(
                    onClick = { if (currentIndex > 0) currentIndex-- },
                    enabled = currentIndex > 0,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Previous image",
                        tint = if (currentIndex > 0) RecallTextPrimary else RecallTextSecondary.copy(alpha = 0.4f),
                    )
                }
                IconButton(
                    onClick = { if (currentIndex < images.size - 1) currentIndex++ },
                    enabled = currentIndex < images.size - 1,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Next image",
                        tint = if (currentIndex < images.size - 1) RecallTextPrimary else RecallTextSecondary.copy(alpha = 0.4f),
                    )
                }
            }
        }
    )
    if (held) StickyImageActionDialog(currentFile) { held = false }
}

/** Decodes [file] with the platform decoder, shrunk so a very large picture cannot run the app out of memory. */
private fun decodeForPreview(file: java.io.File, maxSide: Int = 2560): ImageBitmap? = runCatching {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val options = android.graphics.BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
    }
    android.graphics.BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
}.getOrNull()
