package com.recall.app.floating

/**
 * Pixel coordinates and dimensions representing a crop region.
 */
data class CropBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
)

/**
 * Pure Kotlin helper for mapping on-screen drag selections to bitmap pixel crop rectangles.
 */
object CasperCropHelper {

    /**
     * Maps on-screen touch selection coordinates to bitmap pixel bounds.
     * Ensures bounds are clamped within [0, bitmapWidth) and [0, bitmapHeight).
     */
    fun calculateCropBounds(
        bitmapWidth: Int,
        bitmapHeight: Int,
        screenWidthPx: Float,
        screenHeightPx: Float,
        selectionLeft: Float,
        selectionTop: Float,
        selectionRight: Float,
        selectionBottom: Float
    ): CropBounds {
        val selW = selectionRight - selectionLeft
        val selH = selectionBottom - selectionTop
        if (selW <= 0f || selH <= 0f || screenWidthPx <= 0f || screenHeightPx <= 0f || bitmapWidth <= 0 || bitmapHeight <= 0) {
            return CropBounds(0, 0, bitmapWidth.coerceAtLeast(1), bitmapHeight.coerceAtLeast(1))
        }

        val scaleX = bitmapWidth.toFloat() / screenWidthPx
        val scaleY = bitmapHeight.toFloat() / screenHeightPx

        val cropX = (selectionLeft * scaleX).toInt().coerceIn(0, (bitmapWidth - 1).coerceAtLeast(0))
        val cropY = (selectionTop * scaleY).toInt().coerceIn(0, (bitmapHeight - 1).coerceAtLeast(0))
        val cropW = (selW * scaleX).toInt().coerceIn(1, (bitmapWidth - cropX).coerceAtLeast(1))
        val cropH = (selH * scaleY).toInt().coerceIn(1, (bitmapHeight - cropY).coerceAtLeast(1))

        return CropBounds(cropX, cropY, cropW, cropH)
    }
}
