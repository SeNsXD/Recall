package com.recall.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Pure Kotlin 2D point avoiding unmocked Android SDK stubs in unit tests. */
data class CornerPoint(val x: Float, val y: Float)

/**
 * 4-corner normalized coordinates (0f..1f) representing the document boundary.
 * Top-left, top-right, bottom-right, and bottom-left.
 */
data class DocumentCorners(
    val topLeft: CornerPoint = CornerPoint(0f, 0f),
    val topRight: CornerPoint = CornerPoint(1f, 0f),
    val bottomRight: CornerPoint = CornerPoint(1f, 1f),
    val bottomLeft: CornerPoint = CornerPoint(0f, 1f)
) {
    fun copyWithOffset(corner: CornerId, x: Float, y: Float): DocumentCorners {
        val cx = x.coerceIn(0f, 1f)
        val cy = y.coerceIn(0f, 1f)
        return when (corner) {
            CornerId.TOP_LEFT -> copy(topLeft = CornerPoint(cx, cy))
            CornerId.TOP_RIGHT -> copy(topRight = CornerPoint(cx, cy))
            CornerId.BOTTOM_RIGHT -> copy(bottomRight = CornerPoint(cx, cy))
            CornerId.BOTTOM_LEFT -> copy(bottomLeft = CornerPoint(cx, cy))
        }
    }

    fun isFullImage(): Boolean {
        return topLeft.x <= 0.01f && topLeft.y <= 0.01f &&
                topRight.x >= 0.99f && topRight.y <= 0.01f &&
                bottomRight.x >= 0.99f && bottomRight.y >= 0.99f &&
                bottomLeft.x <= 0.01f && bottomLeft.y >= 0.99f
    }

    companion object {
        fun fullImage() = DocumentCorners(
            topLeft = CornerPoint(0f, 0f),
            topRight = CornerPoint(1f, 0f),
            bottomRight = CornerPoint(1f, 1f),
            bottomLeft = CornerPoint(0f, 1f)
        )

        fun defaultInset() = DocumentCorners(
            topLeft = CornerPoint(0.05f, 0.05f),
            topRight = CornerPoint(0.95f, 0.05f),
            bottomRight = CornerPoint(0.95f, 0.95f),
            bottomLeft = CornerPoint(0.05f, 0.95f)
        )
    }
}

enum class CornerId {
    TOP_LEFT, TOP_RIGHT, BOTTOM_RIGHT, BOTTOM_LEFT
}

/**
 * Post-processing visual modes for scanned documents.
 */
enum class DocumentFilter(val label: String) {
    ORIGINAL("Original"),
    ENHANCE("Enhance"),
    BW("B&W"),
    GRAYSCALE("Grayscale")
}

/**
 * On-device document edge detection, perspective correction, and document enhancement.
 * Runs 100% locally and offline without external dependencies.
 */
object DocumentEdgeDetector {

    /**
     * Reads the captured photo, normalizes EXIF orientation, detects corners,
     * perspective-warps the document region, enhances it, and saves back to the file.
     */
    suspend fun processAndCrop(file: File): Boolean {
        return try {
            val corners = detectCorners(file)
            warpAndFilter(file, file, corners, DocumentFilter.ENHANCE)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Detects the 4 perspective corners of a document in the given image file.
     */
    suspend fun detectCorners(file: File): DocumentCorners {
        val bitmap = decodeNormalizedBitmap(file, 1200) ?: return DocumentCorners.defaultInset()
        return try {
            detectCornersFromBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Warps the document perspective using the given corners, applies the chosen filter,
     * and writes the processed JPEG to [outputFile].
     */
    fun warpAndFilter(
        sourceFile: File,
        outputFile: File,
        corners: DocumentCorners,
        filter: DocumentFilter,
        maxDimension: Int = 2400
    ): Boolean {
        val rawBitmap = decodeNormalizedBitmap(sourceFile, maxDimension) ?: return false
        val warped = if (corners.isFullImage()) {
            rawBitmap
        } else {
            val w = warpPerspective(rawBitmap, corners)
            if (w != rawBitmap) rawBitmap.recycle()
            w
        }

        val filtered = applyFilter(warped, filter)
        if (filtered != warped) {
            warped.recycle()
        }

        return try {
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { out ->
                filtered.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            outputFile.setLastModified(System.currentTimeMillis())
            true
        } catch (_: Exception) {
            false
        } finally {
            filtered.recycle()
        }
    }

    /**
     * Applies perspective warp to map the 4 quadrilateral corners to an upright rectangular bitmap.
     */
    fun warpPerspective(
        sourceBitmap: Bitmap,
        corners: DocumentCorners,
        targetWidth: Int? = null,
        targetHeight: Int? = null
    ): Bitmap {
        val srcW = sourceBitmap.width.toFloat()
        val srcH = sourceBitmap.height.toFloat()

        val p0x = corners.topLeft.x * srcW
        val p0y = corners.topLeft.y * srcH
        val p1x = corners.topRight.x * srcW
        val p1y = corners.topRight.y * srcH
        val p2x = corners.bottomRight.x * srcW
        val p2y = corners.bottomRight.y * srcH
        val p3x = corners.bottomLeft.x * srcW
        val p3y = corners.bottomLeft.y * srcH

        val topW = kotlin.math.hypot(p1x - p0x, p1y - p0y)
        val botW = kotlin.math.hypot(p2x - p3x, p2y - p3y)
        val leftH = kotlin.math.hypot(p3x - p0x, p3y - p0y)
        val rightH = kotlin.math.hypot(p2x - p1x, p2y - p1y)

        val outW = targetWidth ?: max(topW, botW).toInt().coerceIn(100, 4096)
        val outH = targetHeight ?: max(leftH, rightH).toInt().coerceIn(100, 4096)

        val src = floatArrayOf(
            p0x, p0y,
            p1x, p1y,
            p2x, p2y,
            p3x, p3y
        )
        val dst = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val success = matrix.setPolyToPoly(src, 0, dst, 0, 4)
        if (!success) {
            val minX = minOf(p0x, p1x, p2x, p3x).toInt().coerceIn(0, sourceBitmap.width - 1)
            val minY = minOf(p0y, p1y, p2y, p3y).toInt().coerceIn(0, sourceBitmap.height - 1)
            val maxX = maxOf(p0x, p1x, p2x, p3x).toInt().coerceIn(minX + 1, sourceBitmap.width)
            val maxY = maxOf(p0y, p1y, p2y, p3y).toInt().coerceIn(minY + 1, sourceBitmap.height)
            return Bitmap.createBitmap(sourceBitmap, minX, minY, maxX - minX, maxY - minY)
        }

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(sourceBitmap, matrix, paint)
        return result
    }

    /**
     * Applies the selected visual filter to a bitmap.
     */
    fun applyFilter(src: Bitmap, filter: DocumentFilter): Bitmap {
        return when (filter) {
            DocumentFilter.ORIGINAL -> src
            DocumentFilter.ENHANCE -> applyEnhance(src)
            DocumentFilter.BW -> applyBw(src)
            DocumentFilter.GRAYSCALE -> applyGrayscale(src)
        }
    }

    private fun applyEnhance(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix()
        // Contrast & brightness curve: turns grayish paper into clean white while keeping text deep
        val contrast = 1.35f
        val brightness = 20f
        val scale = contrast
        val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
        cm.set(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))
        // Enhance ink/logo saturation slightly
        val sat = ColorMatrix().apply { setSaturation(1.22f) }
        cm.postConcat(sat)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun applyGrayscale(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply {
            setSaturation(0f)
        }
        // Slight contrast boost for readable text
        val contrast = 1.2f
        val scale = contrast
        val translate = (-0.5f * contrast + 0.5f) * 255f + 10f
        val contrastMatrix = ColorMatrix(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))
        cm.postConcat(contrastMatrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /**
     * High-contrast document Black & White thresholding (Bradley-Roth local adaptive algorithm).
     * Eliminates uneven shadows, phone glare, and background discoloration while preserving sharp text.
     */
    private fun applyBw(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val lum = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            lum[i] = (77 * r + 150 * g + 29 * b) shr 8
        }

        // Window size ~ 1/16th of width for localized adaptation
        val s = maxOf(8, w / 16)
        val s2 = s / 2
        val t = 11 // 11% below local neighborhood average marks text ink

        // Integral image for O(1) area sums
        val integral = LongArray(w * h)
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                val idx = y * w + x
                rowSum += lum[idx]
                integral[idx] = if (y == 0) rowSum else integral[(y - 1) * w + x] + rowSum
            }
        }

        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val y1 = maxOf(0, y - s2)
            val y2 = minOf(h - 1, y + s2)
            for (x in 0 until w) {
                val x1 = maxOf(0, x - s2)
                val x2 = minOf(w - 1, x + s2)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)

                val a = if (y1 > 0 && x1 > 0) integral[(y1 - 1) * w + (x1 - 1)] else 0L
                val b = if (y1 > 0) integral[(y1 - 1) * w + x2] else 0L
                val c = if (x1 > 0) integral[y2 * w + (x1 - 1)] else 0L
                val d = integral[y2 * w + x2]

                val sum = d - b - c + a
                val localAvg = (sum / count).toInt()
                val pixelLum = lum[y * w + x]

                val threshold = (localAvg * (100 - t)) / 100
                outPixels[y * w + x] = if (pixelLum < threshold) 0xFF121212.toInt() else 0xFFFFFFFF.toInt()
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Decodes a bitmap from file, normalizing its orientation upright based on EXIF.
     */
    fun decodeNormalizedBitmap(file: File, maxDimension: Int = 2400): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= maxDimension || bounds.outHeight / (sampleSize * 2) >= maxDimension) {
            sampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null

        val rotationDegrees = try {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }

        return if (rotationDegrees != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated != decoded) decoded.recycle()
            rotated
        } else {
            decoded
        }
    }

    private suspend fun detectCornersFromBitmap(bitmap: Bitmap): DocumentCorners {
        val origW = bitmap.width
        val origH = bitmap.height

        val sampleScale = min(1f, 400f / origW.toFloat())
        val sampleW = (origW * sampleScale).toInt().coerceAtLeast(100)
        val sampleH = (origH * sampleScale).toInt().coerceAtLeast(100)
        val sampled = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)

        var leftFrac = scanEdgeHorizontal(sampled, fromLeft = true)
        var rightFrac = scanEdgeHorizontal(sampled, fromLeft = false)
        var topFrac = scanEdgeVertical(sampled, fromTop = true)
        var bottomFrac = scanEdgeVertical(sampled, fromTop = false)

        sampled.recycle()

        // Text-assisted boundary detection via local ML Kit
        var textQuad: DocumentCorners? = null
        try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val visionText = recognizer.process(inputImage).await()
            val blocks = visionText.textBlocks

            if (blocks.isNotEmpty()) {
                var minX = origW.toFloat()
                var minY = origH.toFloat()
                var maxX = 0f
                var maxY = 0f
                var found = false

                for (block in blocks) {
                    val box = block.boundingBox ?: continue
                    minX = min(minX, box.left.toFloat())
                    minY = min(minY, box.top.toFloat())
                    maxX = max(maxX, box.right.toFloat())
                    maxY = max(maxY, box.bottom.toFloat())
                    found = true
                }

                if (found) {
                    val padX = origW * 0.06f
                    val padY = origH * 0.05f
                    val left = ((minX - padX) / origW).coerceIn(0f, 1f)
                    val top = ((minY - padY) / origH).coerceIn(0f, 1f)
                    val right = ((maxX + padX) / origW).coerceIn(0f, 1f)
                    val bottom = ((maxY + padY) / origH).coerceIn(0f, 1f)

                    textQuad = DocumentCorners(
                        topLeft = CornerPoint(left, top),
                        topRight = CornerPoint(right, top),
                        bottomRight = CornerPoint(right, bottom),
                        bottomLeft = CornerPoint(left, bottom)
                    )
                }
            }
        } catch (_: Exception) {}

        var cropL = leftFrac
        var cropR = 1f - rightFrac
        var cropT = topFrac
        var cropB = 1f - bottomFrac

        if (textQuad != null) {
            cropL = min(cropL, textQuad.topLeft.x)
            cropR = max(cropR, textQuad.topRight.x)
            cropT = min(cropT, textQuad.topLeft.y)
            cropB = max(cropB, textQuad.bottomLeft.y)
        }

        // Boundary sanity
        val wFrac = cropR - cropL
        val hFrac = cropB - cropT
        if (wFrac < 0.2f || hFrac < 0.2f || (wFrac > 0.96f && hFrac > 0.96f)) {
            return DocumentCorners.defaultInset()
        }

        return DocumentCorners(
            topLeft = CornerPoint(cropL.coerceIn(0f, 0.4f), cropT.coerceIn(0f, 0.4f)),
            topRight = CornerPoint(cropR.coerceIn(0.6f, 1f), cropT.coerceIn(0f, 0.4f)),
            bottomRight = CornerPoint(cropR.coerceIn(0.6f, 1f), cropB.coerceIn(0.6f, 1f)),
            bottomLeft = CornerPoint(cropL.coerceIn(0f, 0.4f), cropB.coerceIn(0.6f, 1f))
        )
    }

    private fun scanEdgeHorizontal(bitmap: Bitmap, fromLeft: Boolean): Float {
        val w = bitmap.width
        val h = bitmap.height
        val maxScan = (w * 0.35f).toInt()
        val stepY = max(1, h / 20)

        var bestEdgeX = 0
        var maxGradientSum = 0
        val range = if (fromLeft) (2 until maxScan) else (w - 3 downTo w - maxScan)

        for (x in range) {
            var gradSum = 0
            for (y in 0 until h step stepY) {
                val p1 = bitmap.getPixel(if (fromLeft) x - 1 else x + 1, y)
                val p2 = bitmap.getPixel(x, y)
                gradSum += abs(luminance(p2) - luminance(p1))
            }
            if (gradSum > maxGradientSum) {
                maxGradientSum = gradSum
                bestEdgeX = if (fromLeft) x else (w - 1 - x)
            }
        }

        val avgGrad = maxGradientSum / (h / stepY).coerceAtLeast(1)
        return if (avgGrad >= 22) {
            (bestEdgeX.toFloat() / w.toFloat()).coerceIn(0f, 0.35f)
        } else {
            0.04f
        }
    }

    private fun scanEdgeVertical(bitmap: Bitmap, fromTop: Boolean): Float {
        val w = bitmap.width
        val h = bitmap.height
        val maxScan = (h * 0.35f).toInt()
        val stepX = max(1, w / 20)

        var bestEdgeY = 0
        var maxGradientSum = 0
        val range = if (fromTop) (2 until maxScan) else (h - 3 downTo h - maxScan)

        for (y in range) {
            var gradSum = 0
            for (x in 0 until w step stepX) {
                val p1 = bitmap.getPixel(x, if (fromTop) y - 1 else y + 1)
                val p2 = bitmap.getPixel(x, y)
                gradSum += abs(luminance(p2) - luminance(p1))
            }
            if (gradSum > maxGradientSum) {
                maxGradientSum = gradSum
                bestEdgeY = if (fromTop) y else (h - 1 - y)
            }
        }

        val avgGrad = maxGradientSum / (w / stepX).coerceAtLeast(1)
        return if (avgGrad >= 22) {
            (bestEdgeY.toFloat() / h.toFloat()).coerceIn(0f, 0.35f)
        } else {
            0.04f
        }
    }

    private fun luminance(color: Int): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b).toInt()
    }
}
