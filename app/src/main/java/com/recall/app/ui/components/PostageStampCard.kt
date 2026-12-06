package com.recall.app.ui.components

import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.recall.app.data.DropExpiry
import com.recall.app.ui.theme.RecallMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/**
 * Custom Compose [Shape] with crisp semicircular postage-stamp perforations along all four edges.
 */
class PostageStampShape(
    private val toothDiameter: Dp = 8.dp,
    private val toothSpacing: Dp = 5.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return Outline.Rectangle(Rect(0f, 0f, w, h))

        val r = with(density) { (toothDiameter / 2f).toPx() }.coerceAtMost(minOf(w, h) / 10f)
        val pitch = with(density) { (toothDiameter + toothSpacing).toPx() }.coerceAtLeast(r * 2.4f)
        val cornerPad = r * 1.45f

        val path = Path().apply {
            moveTo(0f, 0f)

            // Top edge: left -> right, semicircular bites dipping inward (+y)
            val usableW = (w - cornerPad * 2f).coerceAtLeast(r * 2f)
            val countH = max(3, floor(usableW / pitch).toInt())
            val stepH = usableW / countH
            for (i in 0 until countH) {
                val cx = cornerPad + stepH * (i + 0.5f)
                lineTo(cx - r, 0f)
                arcTo(
                    rect = Rect(cx - r, -r, cx + r, r),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
            }
            lineTo(w, 0f)

            // Right edge: top -> bottom, semicircular bites dipping inward (-x)
            val usableH = (h - cornerPad * 2f).coerceAtLeast(r * 2f)
            val countV = max(3, floor(usableH / pitch).toInt())
            val stepV = usableH / countV
            for (i in 0 until countV) {
                val cy = cornerPad + stepV * (i + 0.5f)
                lineTo(w, cy - r)
                arcTo(
                    rect = Rect(w - r, cy - r, w + r, cy + r),
                    startAngleDegrees = 270f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
            }
            lineTo(w, h)

            // Bottom edge: right -> left, semicircular bites dipping inward (-y)
            for (i in (countH - 1) downTo 0) {
                val cx = cornerPad + stepH * (i + 0.5f)
                lineTo(cx + r, h)
                arcTo(
                    rect = Rect(cx - r, h - r, cx + r, h + r),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
            }
            lineTo(0f, h)

            // Left edge: bottom -> top, semicircular bites dipping inward (+x)
            for (i in (countV - 1) downTo 0) {
                val cy = cornerPad + stepV * (i + 0.5f)
                lineTo(0f, cy + r)
                arcTo(
                    rect = Rect(-r, cy - r, r, cy + r),
                    startAngleDegrees = 90f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
            }
            close()
        }
        return Outline.Generic(path)
    }
}

/** Curated bright Material You tinted stamp paper surfaces with high-contrast dark Polaroid ink. */
data class StampPaperTone(
    val paper: Color,
    val photoMat: Color,
    val ink: Color,
    val mutedInk: Color,
)

private val StampPaperTones = listOf(
    StampPaperTone(
        paper = Color(0xFFF4EFE4),
        photoMat = Color(0xFFE4DDD0),
        ink = Color(0xFF151924),
        mutedInk = Color(0xFF4F586E),
    ),
    StampPaperTone(
        paper = Color(0xFFE3F2EC),
        photoMat = Color(0xFFD0E6DD),
        ink = Color(0xFF121D1A),
        mutedInk = Color(0xFF445D56),
    ),
    StampPaperTone(
        paper = Color(0xFFE5EEFA),
        photoMat = Color(0xFFD2E1F5),
        ink = Color(0xFF131B2A),
        mutedInk = Color(0xFF485773),
    ),
    StampPaperTone(
        paper = Color(0xFFEEE8FA),
        photoMat = Color(0xFFDFD5F4),
        ink = Color(0xFF1C162A),
        mutedInk = Color(0xFF564B70),
    ),
    StampPaperTone(
        paper = Color(0xFFF7EBE2),
        photoMat = Color(0xFFECD9CB),
        ink = Color(0xFF231814),
        mutedInk = Color(0xFF665148),
    ),
    StampPaperTone(
        paper = Color(0xFFEBF2E4),
        photoMat = Color(0xFFDBE7D0),
        ink = Color(0xFF171F14),
        mutedInk = Color(0xFF4E5E49),
    ),
)

/** Deterministic paper tone selection so every capture keeps a stable, vibrant Material You stamp color. */
fun stampPaperToneFor(idSeed: Long): StampPaperTone {
    val idx = (abs(idSeed * 31L + 7L) % StampPaperTones.size).toInt()
    return StampPaperTones[idx]
}

/**
 * Pure helper: clamps natural media aspect ratio to an aesthetically balanced Polaroid stamp range
 * (`0.68f` portrait to `1.42f` landscape) so captures keep their authentic shape without extreme slivers.
 */
fun stampAspectRatioFor(width: Int, height: Int, fallback: Float = 0.88f): Float {
    if (width <= 0 || height <= 0) return fallback
    return (width.toFloat() / height.toFloat()).coerceIn(0.68f, 1.42f)
}

/**
 * Pure helper: deterministic subtle organic tilt in degrees (`-1.8f` to `+1.8f`, never flat 0)
 * giving the masonry gallery an authentic hand-placed stamp feel.
 */
fun stampTiltDegrees(idSeed: Long): Float {
    val steps = floatArrayOf(-1.6f, 1.3f, -1.1f, 1.7f, -1.4f, 0.9f, -1.8f, 1.5f)
    val idx = (abs(idSeed * 17L + 3L) % steps.size).toInt()
    return steps[idx]
}

/**
 * Pure helper: produces a clean, concise uppercase Polaroid caption from a capture title/filename.
 */
fun formatStampCaption(rawTitle: String, fallback: String): String {
    val noExt = rawTitle.trim().replace(Regex("\\.[A-Za-z0-9]{2,5}$"), "")
    val cleaned = noExt
        .replace(Regex("^(IMG|VID|PXL|SCREENSHOT|TEMP|SNAP|PHOTO|CAPTURE)[_\\-\\s]*", RegexOption.IGNORE_CASE), "")
        .replace(Regex("[_\\-]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    val chosen = when {
        cleaned.isBlank() -> fallback
        // Pure timestamp digits like "20261205 143022" aren't readable titles — fall back cleanly
        cleaned.matches(Regex("^[0-9\\s]{8,}$")) -> fallback
        else -> cleaned
    }
    return chosen.uppercase(Locale.getDefault())
}

/** Formats a short uppercase stamp date like "5 DEC" for the Polaroid sub-caption. */
fun formatStampDate(epochMs: Long): String = runCatching {
    DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMs))
        .uppercase(Locale.getDefault())
}.getOrDefault("")

/**
 * Postage-stamp Polaroid photo card for the Captures 2-column staggered masonry gallery.
 * Renders a perforated stamp frame, natural-aspect media inset, clean expiry/video/bookmark overlays,
 * high-contrast uppercase Polaroid caption footer, subtle organic tilt, and spring press feedback.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PostageStampCaptureCard(
    idSeed: Long,
    title: String,
    sourceLabel: String,
    capturedAtMs: Long,
    file: File?,
    mime: String?,
    isVideo: Boolean,
    isSaved: Boolean,
    remainingLabel: String,
    remainingMs: Long,
    saving: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSave: () -> Unit,
    videoThumbnail: @Composable (File, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val stampShape = remember { PostageStampShape(toothDiameter = 8.dp, toothSpacing = 5.dp) }
    val paperTone = remember(idSeed) { stampPaperToneFor(idSeed) }
    val restTilt = remember(idSeed) { stampTiltDegrees(idSeed) }
    val caption = remember(title, sourceLabel) { formatStampCaption(title, sourceLabel) }
    val dateLabel = remember(capturedAtMs) { formatStampDate(capturedAtMs) }
    val metaLine = remember(sourceLabel, dateLabel) {
        if (dateLabel.isNotBlank()) "${sourceLabel.uppercase(Locale.getDefault())} \u00B7 $dateLabel"
        else sourceLabel.uppercase(Locale.getDefault())
    }

    val isImage = !isVideo && file?.isFile == true && (mime == null || mime.startsWith("image/"))
    val naturalRatio by produceState(initialValue = if (isVideo) 0.85f else 0.88f, file?.path, isVideo) {
        value = if (file == null || !file.isFile) {
            0.88f
        } else {
            withContext(Dispatchers.IO) {
                decodeMediaAspectRatio(file, isVideo)
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = RecallMotion.SpatialBouncyFloat,
        label = "stampPressScale",
    )
    val rotation by animateFloatAsState(
        targetValue = if (pressed) 0f else restTilt,
        animationSpec = RecallMotion.SpatialBouncyFloat,
        label = "stampTilt",
    )

    val isUrgent = !isSaved && remainingMs <= 3 * DropExpiry.HOUR_MS
    val (badgeBg, badgeInk, badgeText) = remember(isSaved, remainingMs, remainingLabel, isUrgent, cs) {
        when {
            isSaved -> Triple(Color(0xE6142642), Color(0xFFBFDBFE), "Saved")
            isUrgent && remainingMs < DropExpiry.HOUR_MS ->
                Triple(Color(0xF05B1722), Color(0xFFFFDAD6), remainingLabel)
            isUrgent ->
                Triple(Color(0xEB4A2B0E), Color(0xFFFFDFB8), remainingLabel)
            else ->
                Triple(Color(0xD90E131D), Color(0xFFF3F6FC), remainingLabel)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 3.dp, vertical = 4.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = rotation
            }
            .shadow(
                elevation = if (pressed) 4.dp else 10.dp,
                shape = stampShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.72f),
                spotColor = Color.Black.copy(alpha = 0.85f),
            )
            .clip(stampShape)
            .background(paperTone.paper)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = paperTone.ink.copy(alpha = 0.14f)),
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 11.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Photo / Video inset window preserving natural portrait or landscape aspect ratio
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(naturalRatio)
                    .clip(RoundedCornerShape(6.dp))
                    .background(paperTone.photoMat),
            ) {
                if (isImage && file != null) {
                    AsyncImage(
                        model = file,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (isVideo && file != null && file.isFile) {
                    videoThumbnail(file, Modifier.fillMaxSize())
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = null,
                            tint = paperTone.mutedInk,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.labelSmall,
                            color = paperTone.mutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Video play emblem
                if (isVideo) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xBD0B0E16)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                // Top-end Save / Bookmark toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isSaved) Color(0xE61A2B4C) else Color(0xBF0B0E16))
                        .clickable(enabled = !isSaved && !saving, onClick = onSave),
                    contentAlignment = Alignment.Center,
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (isSaved) "Saved" else "Keep forever",
                            tint = if (isSaved) Color(0xFF93C5FD) else Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                // Bottom-start Expiry / Saved pill
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = badgeInk,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            // Polaroid Caption Footer inside stamp frame
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.85.sp,
                    ),
                    color = paperTone.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = paperTone.mutedInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun decodeMediaAspectRatio(file: File, isVideo: Boolean): Float {
    return runCatching {
        if (isVideo) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val (effW, effH) = if (rot == 90 || rot == 270) h to w else w to h
                stampAspectRatioFor(effW, effH, fallback = 0.85f)
            } finally {
                runCatching { retriever.release() }
            }
        } else {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            var w = opts.outWidth
            var h = opts.outHeight
            if (w > 0 && h > 0) {
                val orientation = runCatching {
                    ExifInterface(file.absolutePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                if (orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                    orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                    orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                    orientation == ExifInterface.ORIENTATION_TRANSVERSE
                ) {
                    val tmp = w
                    w = h
                    h = tmp
                }
            }
            stampAspectRatioFor(w, h, fallback = 0.88f)
        }
    }.getOrDefault(0.88f)
}
