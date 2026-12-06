package com.recall.app.ui.echo

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/**
 * Scattered "cube" pixels (the XDNOT Labs look) behind the Echo new-chat screen.
 *
 * - Only covers the top of the screen down to roughly the middle and fades out before the input bar.
 * - Uses the app's own blues plus the four accent colours of the Echo tiles.
 * - Low alpha so it reads as a texture. Cubes behind the top bar and the greeting are dimmer still.
 * - [reading] is the mode while a chat is open: cubes hug the left and right edges and nearly vanish in the middle,
 *   where the messages are, and they fade out above the input bar, so nothing gets harder to read.
 * - Clipped to its own bounds: before, cubes at the right edge spilled into the next page (Reminders) while swiping.
 * - Positions are a fixed hash of the grid cell, so the pattern never flickers or changes between draws.
 */
@Composable
internal fun EchoCubeBackdrop(modifier: Modifier = Modifier, reading: Boolean = false) {
    val primary = MaterialTheme.colorScheme.primary
    val blues = listOf(Color(0xFF8FD3FF), primary, Color(0xFF2F6BFF), Color(0xFF1E40E0))
    val accents = listOf(Color(0xFF5EE0D0), Color(0xFFFF8FB1), Color(0xFFFFA45C))

    Canvas(modifier.clipToBounds()) {
        val cell = 22.dp.toPx()
        val pitch = 32.dp.toPx()
        val radius = CornerRadius(6.dp.toPx())
        val topBar = 80.dp.toPx()
        val textBottom = 250.dp.toPx()
        val fadeStart = size.height * (if (reading) 0.50f else 0.18f)
        val fadeEnd = size.height * (if (reading) 0.88f else 0.55f)
        val cols = ceil(size.width / pitch).toInt() + 1
        val rows = ceil(fadeEnd / pitch).toInt() + 1

        for (gy in 0..rows) {
            for (gx in 0..cols) {
                val x = gx * pitch + 6.dp.toPx()
                val y = gy * pitch + 6.dp.toPx()
                if (y > fadeEnd || x + cell > size.width) continue
                val fade = if (y <= fadeStart) 1f else ((fadeEnd - y) / (fadeEnd - fadeStart)).coerceIn(0f, 1f)
                val edge = (abs(x + cell / 2f - size.width / 2f) / (size.width / 2f)).coerceIn(0f, 1f)
                val chance = if (reading) (0.04f + 0.40f * Math.pow(edge.toDouble(), 1.6).toFloat()) * fade
                else (0.22f + 0.38f * Math.pow(edge.toDouble(), 1.1).toFloat()) * fade + 0.05f
                if (hash(gx, gy, 1) >= chance) continue

                val color = if (hash(gx, gy, 2) < 0.12f) {
                    accents[(hash(gx, gy, 3) * accents.size).toInt().coerceAtMost(accents.lastIndex)]
                } else {
                    val t = (hash(gx, gy, 4) * 0.8f + 0.1f * edge).coerceIn(0f, 1f) * (blues.size - 1)
                    val i = t.toInt().coerceAtMost(blues.size - 2)
                    lerp(blues[i], blues[i + 1], t - i)
                }
                var alpha = if (reading) (0.12f + 0.18f * hash(gx, gy, 5)) * (0.25f + 0.75f * edge * edge) * fade
                else (0.22f + 0.30f * hash(gx, gy, 5)) * (0.5f + 0.5f * max(edge, fade * 0.8f)) * fade
                if (y < topBar) alpha *= if (reading) 0.5f else 0.35f
                else if (!reading && y < textBottom && x < size.width * 0.75f) alpha *= 0.45f
                if (alpha < 0.03f) continue
                drawRoundRect(color.copy(alpha = alpha), topLeft = Offset(x, y), size = Size(cell, cell), cornerRadius = radius)
            }
        }
    }
}

/** Deterministic 0..1 value for a grid cell. */
private fun hash(x: Int, y: Int, salt: Int): Float {
    var h = x * 374761393 + y * 668265263 + salt * 2147483647
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0x7fffffff) / 2147483647f
}
