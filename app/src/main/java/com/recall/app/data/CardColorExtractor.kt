package com.recall.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri

/**
 * Reads the main colour of a card from its photo, so a scanned card can wear the same colours.
 * Only a small grid of pixels from the middle of the photo (where the card sits) is looked at, and the
 * photo itself is never kept.
 */
object CardColorExtractor {
    private const val HUE_BUCKETS = 12
    private const val GRID = 36

    /**
     * ARGB colour of the card, or 0 when the photo is too small to read.
     * Coloured cards win over the grey/white of the table and the printed text; black and silver
     * cards (no clear colour) give their average shade instead.
     */
    fun dominant(bitmap: Bitmap): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) return 0
        // The middle half of the frame. A centred box looks the same whichever way the photo is rotated.
        val x0 = w / 4
        val y0 = h / 4
        val cw = w / 2
        val ch = h / 2
        val weight = FloatArray(HUE_BUCKETS)
        val red = FloatArray(HUE_BUCKETS)
        val green = FloatArray(HUE_BUCKETS)
        val blue = FloatArray(HUE_BUCKETS)
        var allR = 0f
        var allG = 0f
        var allB = 0f
        var samples = 0
        val hsv = FloatArray(3)
        for (gy in 0 until GRID) {
            for (gx in 0 until GRID) {
                val px = bitmap.getPixel(x0 + (gx * cw) / GRID, y0 + (gy * ch) / GRID)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                allR += r; allG += g; allB += b; samples++
                Color.RGBToHSV(r, g, b, hsv)
                // Skip washed-out, near-white and near-black pixels (glare, text, shadows).
                if (hsv[1] < 0.28f || hsv[2] < 0.22f || (hsv[2] > 0.95f && hsv[1] < 0.45f)) continue
                val bucket = ((hsv[0] / 360f) * HUE_BUCKETS).toInt().coerceIn(0, HUE_BUCKETS - 1)
                val w8 = hsv[1] * hsv[2]
                weight[bucket] += w8
                red[bucket] += r * w8
                green[bucket] += g * w8
                blue[bucket] += b * w8
            }
        }
        if (samples == 0) return 0
        var best = 0
        for (i in 1 until HUE_BUCKETS) if (weight[i] > weight[best]) best = i
        // Enough coloured pixels to call it a coloured card (about a tenth of what was sampled).
        if (weight[best] >= samples * 0.1f) {
            val total = weight[best]
            return Color.rgb((red[best] / total).toInt(), (green[best] / total).toInt(), (blue[best] / total).toInt())
        }
        return Color.rgb((allR / samples).toInt(), (allG / samples).toInt(), (allB / samples).toInt())
    }

    /** Small decode of a picture from the gallery, then [dominant]. Null if the picture can't be read. */
    fun fromUri(context: Context, uri: Uri): Int? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 480 && bounds.outHeight / (sample * 2) >= 480) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return@runCatching null
        try { dominant(bitmap).takeIf { it != 0 } } finally { bitmap.recycle() }
    }.getOrNull()
}
