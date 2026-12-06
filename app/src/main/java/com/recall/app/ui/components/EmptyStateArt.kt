package com.recall.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallWarning
import kotlin.math.cos
import kotlin.math.sin

/** One illustration per Library section. [Cards] is the generic one used by Your Cards and custom Library cards. */
enum class EmptyStateArt { Things, Passwords, Receipts, Warranties, Subscriptions, Files, SnapText, TemporaryClick, Reminders, Cards, Bin, SharedVault }

/** Everything below is drawn on a 170 x 150 grid and scaled to fit the 220 x 194 dp box. */
private const val ArtWidth = 170f

/**
 * A small flat-vector illustration (no image files) drawn with Canvas. Every colour comes from [tint], which is the
 * section colour from RecallCategory, plus the theme's warning amber for the one yellow accent object.
 * The drawing is decorative: the title and help text next to it carry the meaning for screen readers.
 */
@Composable
fun EmptyStateIllustration(art: EmptyStateArt, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(220.dp, 194.dp)) {
        val unit = size.width / ArtWidth
        val palette = ArtPalette(tint)
        scale(unit, unit, pivot = Offset.Zero) {
            when (art) {
                EmptyStateArt.Receipts -> receipt(palette)
                EmptyStateArt.Warranties -> warranty(palette)
                EmptyStateArt.SnapText -> snapText(palette)
                EmptyStateArt.Reminders -> reminder(palette)
                EmptyStateArt.Things -> whereIPutIt(palette)
                EmptyStateArt.Passwords -> passwords(palette)
                EmptyStateArt.Subscriptions -> subscription(palette)
                EmptyStateArt.Files -> files(palette)
                EmptyStateArt.TemporaryClick -> temporaryClick(palette)
                EmptyStateArt.Cards -> cards(palette)
                EmptyStateArt.Bin -> bin(palette)
                EmptyStateArt.SharedVault -> sharedVault(palette)
            }
        }
    }
}

/** All the shades one illustration needs, derived from the section tint so every section keeps its own colour. */
private class ArtPalette(tint: Color) {
    val main = tint
    val deep = lerp(tint, Color.Black, .22f)
    val night = lerp(tint, Color.Black, .78f)
    val soft = lerp(tint, Color.White, .62f)
    val sparkle = lerp(tint, Color.White, .35f)
    val paper = lerp(tint, Color.White, .90f)
    val shadow = Color.Black.copy(alpha = .30f)
    // The one yellow accent object, taken from the theme's amber so it matches the rest of the app.
    val yellow = lerp(RecallWarning, Color.White, .28f)
    val yellowShade = lerp(RecallWarning, Color.Black, .22f)
    val yellowInk = lerp(RecallWarning, Color.Black, .62f)
    val yellowPale = lerp(RecallWarning, Color.White, .88f)
}

// ---------------------------------------------------------------------------------------------------------------
// Small drawing helpers (all coordinates are on the 170 x 150 grid)
// ---------------------------------------------------------------------------------------------------------------

private fun DrawScope.groundShadow(p: ArtPalette, cx: Float = 85f, rx: Float = 46f) {
    drawOval(p.shadow, Offset(cx - rx, 134f), Size(rx * 2f, 12f))
}

private fun DrawScope.rrect(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) {
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r, r))
}

private fun DrawScope.sparkle(color: Color, cx: Float, cy: Float, r: Float) {
    val k = r * .3f
    val star = Path().apply {
        moveTo(cx, cy - r); lineTo(cx + k, cy - k); lineTo(cx + r, cy); lineTo(cx + k, cy + k)
        lineTo(cx, cy + r); lineTo(cx - k, cy + k); lineTo(cx - r, cy); lineTo(cx - k, cy - k); close()
    }
    drawPath(star, color)
}

/** Draws [text] centred on ([cx], [baselineY]) using the platform canvas, so no font resources are needed. */
private fun DrawScope.centeredText(text: String, cx: Float, baselineY: Float, sizePx: Float, color: Color) {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        textSize = sizePx
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }
    drawContext.canvas.nativeCanvas.drawText(text, cx, baselineY, paint)
}

/** An arc with an arrow head on its end, used for the "repeat" symbol. */
private fun DrawScope.arcArrow(center: Offset, r: Float, startDeg: Float, sweepDeg: Float, color: Color, width: Float) {
    drawArc(
        color, startDeg, sweepDeg, false, Offset(center.x - r, center.y - r), Size(r * 2f, r * 2f),
        style = Stroke(width, cap = StrokeCap.Round),
    )
    val a = Math.toRadians((startDeg + sweepDeg).toDouble())
    val px = center.x + r * cos(a).toFloat()
    val py = center.y + r * sin(a).toFloat()
    val tx = -sin(a).toFloat()
    val ty = cos(a).toFloat()
    val nx = cos(a).toFloat()
    val ny = sin(a).toFloat()
    val head = Path().apply {
        moveTo(px + tx * 6f, py + ty * 6f)
        lineTo(px + nx * 5f, py + ny * 5f)
        lineTo(px - nx * 5f, py - ny * 5f)
        close()
    }
    drawPath(head, color)
}

// ---------------------------------------------------------------------------------------------------------------
// Illustrations
// ---------------------------------------------------------------------------------------------------------------

/** Paper receipt with a zig-zag bottom edge, tilted slightly, plus a yellow rupee coin. */
private fun DrawScope.receipt(p: ArtPalette) {
    groundShadow(p)
    rotate(-4f, Offset(85f, 70f)) {
        val paper = Path().apply {
            moveTo(44f, 14f); lineTo(126f, 14f); lineTo(126f, 122f)
            lineTo(116f, 115f); lineTo(106f, 122f); lineTo(95f, 115f); lineTo(85f, 122f)
            lineTo(75f, 115f); lineTo(64f, 122f); lineTo(54f, 115f); lineTo(44f, 122f); close()
        }
        // soft drop shadow under the paper
        translateShadow(paper, p.shadow.copy(alpha = .16f), 0f, 4f)
        drawPath(paper, p.paper)
        rrect(p.main, 58f, 30f, 54f, 7f, 3.5f)
        rrect(p.soft, 58f, 48f, 40f, 5f, 2.5f)
        rrect(p.soft, 58f, 60f, 48f, 5f, 2.5f)
        rrect(p.soft, 58f, 72f, 34f, 5f, 2.5f)
        drawLine(
            p.soft, Offset(58f, 88f), Offset(112f, 88f), strokeWidth = 1.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
        )
        rrect(p.main, 58f, 96f, 24f, 7f, 3.5f)
        rrect(p.main, 92f, 96f, 20f, 7f, 3.5f)
    }
    drawCircle(p.shadow.copy(alpha = .18f), 17f, Offset(132f, 42f))
    drawCircle(p.yellow, 17f, Offset(132f, 38f))
    drawCircle(p.yellowShade, 17f, Offset(132f, 38f), style = Stroke(2f))
    centeredText("\u20B9", 132f, 45f, 20f, p.yellowInk)
    sparkle(p.sparkle, 26f, 66f, 10f)
    sparkle(p.soft, 146f, 82f, 5f)
}

/** Shield with a tick, and a small yellow tag tilted at the bottom right. */
private fun DrawScope.warranty(p: ArtPalette) {
    groundShadow(p, rx = 44f)
    val shield = Path().apply {
        moveTo(85f, 12f); lineTo(131f, 28f); lineTo(131f, 66f)
        cubicTo(131f, 98f, 111f, 118f, 85f, 130f)
        cubicTo(59f, 118f, 39f, 98f, 39f, 66f)
        lineTo(39f, 28f); close()
    }
    translateShadow(shield, p.shadow.copy(alpha = .16f), 0f, 4f)
    drawPath(shield, p.main)
    val shade = Path().apply {
        moveTo(85f, 12f); lineTo(131f, 28f); lineTo(131f, 66f)
        cubicTo(131f, 98f, 111f, 118f, 85f, 130f); close()
    }
    drawPath(shade, p.deep)
    val face = Path().apply {
        moveTo(85f, 26f); lineTo(117f, 37f); lineTo(117f, 66f)
        cubicTo(117f, 89f, 103f, 104f, 85f, 113f)
        cubicTo(67f, 104f, 53f, 89f, 53f, 66f)
        lineTo(53f, 37f); close()
    }
    drawPath(face, p.paper)
    val tick = Path().apply { moveTo(68f, 70f); lineTo(80f, 82f); lineTo(104f, 56f) }
    drawPath(tick, p.deep, style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    rotate(14f, Offset(138f, 104f)) {
        rrect(p.shadow.copy(alpha = .2f), 118f, 96f, 40f, 26f, 6f)
        rrect(p.yellow, 118f, 92f, 40f, 26f, 6f)
        drawCircle(p.yellowInk, 3.5f, Offset(126f, 105f))
        rrect(p.yellowInk, 134f, 101f, 18f, 4f, 2f)
        rrect(p.yellowShade, 134f, 108f, 12f, 4f, 2f)
    }
    sparkle(p.sparkle, 30f, 51f, 9f)
    sparkle(p.soft, 142f, 30f, 5f)
}

/** Phone showing lines of text, four scan corner brackets, a scan line and a yellow "Aa" badge. */
private fun DrawScope.snapText(p: ArtPalette) {
    groundShadow(p, rx = 44f)
    rrect(p.shadow.copy(alpha = .18f), 48f, 14f, 74f, 122f, 14f)
    rrect(p.night, 48f, 10f, 74f, 122f, 14f)
    rrect(p.paper, 54f, 18f, 62f, 106f, 9f)
    rrect(p.main, 62f, 34f, 46f, 6f, 3f)
    rrect(p.soft, 62f, 48f, 38f, 5f, 2.5f)
    rrect(p.soft, 62f, 60f, 46f, 5f, 2.5f)
    rrect(p.soft, 62f, 72f, 30f, 5f, 2.5f)
    rrect(p.soft, 62f, 86f, 46f, 5f, 2.5f)
    val bracket = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply { moveTo(34f, 40f); lineTo(34f, 28f); quadraticBezierTo(34f, 20f, 42f, 20f); lineTo(52f, 20f) }, p.main, style = bracket)
    drawPath(Path().apply { moveTo(136f, 40f); lineTo(136f, 28f); quadraticBezierTo(136f, 20f, 128f, 20f); lineTo(118f, 20f) }, p.main, style = bracket)
    drawPath(Path().apply { moveTo(34f, 102f); lineTo(34f, 114f); quadraticBezierTo(34f, 122f, 42f, 122f); lineTo(52f, 122f) }, p.main, style = bracket)
    drawPath(Path().apply { moveTo(136f, 102f); lineTo(136f, 114f); quadraticBezierTo(136f, 122f, 128f, 122f); lineTo(118f, 122f) }, p.main, style = bracket)
    rrect(p.main.copy(alpha = .7f), 40f, 66f, 90f, 3f, 1.5f)
    rrect(p.shadow.copy(alpha = .2f), 116f, 88f, 40f, 28f, 8f)
    rrect(p.yellow, 116f, 84f, 40f, 28f, 8f)
    centeredText("Aa", 136f, 104f, 16f, p.yellowInk)
    sparkle(p.sparkle, 24f, 88f, 6f)
}

/** Alarm clock with a bell and a small notification dot. */
private fun DrawScope.reminder(p: ArtPalette) {
    groundShadow(p, cx = 80f, rx = 42f)
    // the two small ringer bells on top of the clock
    rotate(-38f, Offset(46f, 52f)) { drawArc(p.deep, 180f, 180f, true, Offset(34f, 40f), Size(24f, 24f)) }
    rotate(38f, Offset(110f, 52f)) { drawArc(p.deep, 180f, 180f, true, Offset(98f, 40f), Size(24f, 24f)) }
    // legs
    drawLine(p.deep, Offset(56f, 114f), Offset(46f, 130f), strokeWidth = 7f, cap = StrokeCap.Round)
    drawLine(p.deep, Offset(100f, 114f), Offset(110f, 130f), strokeWidth = 7f, cap = StrokeCap.Round)
    drawCircle(p.shadow.copy(alpha = .16f), 42f, Offset(78f, 86f))
    drawCircle(p.main, 42f, Offset(78f, 82f))
    drawCircle(p.paper, 33f, Offset(78f, 82f))
    // hour ticks
    drawLine(p.soft, Offset(78f, 54f), Offset(78f, 60f), strokeWidth = 3f, cap = StrokeCap.Round)
    drawLine(p.soft, Offset(78f, 104f), Offset(78f, 110f), strokeWidth = 3f, cap = StrokeCap.Round)
    drawLine(p.soft, Offset(50f, 82f), Offset(56f, 82f), strokeWidth = 3f, cap = StrokeCap.Round)
    drawLine(p.soft, Offset(100f, 82f), Offset(106f, 82f), strokeWidth = 3f, cap = StrokeCap.Round)
    // hands
    drawLine(p.deep, Offset(78f, 82f), Offset(78f, 63f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawLine(p.deep, Offset(78f, 82f), Offset(92f, 91f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawCircle(p.deep, 4.5f, Offset(78f, 82f))
    // yellow bell, tilted, with a notification dot
    rotate(-12f, Offset(140f, 40f)) {
        val bell = Path().apply {
            moveTo(126f, 48f); lineTo(126f, 38f)
            cubicTo(126f, 24f, 154f, 24f, 154f, 38f)
            lineTo(154f, 48f); lineTo(158f, 53f); lineTo(122f, 53f); close()
        }
        translateShadow(bell, p.shadow.copy(alpha = .18f), 0f, 3f)
        drawPath(bell, p.yellow)
        drawCircle(p.yellowShade, 3f, Offset(140f, 21f))
        drawCircle(p.yellowShade, 4f, Offset(140f, 58f))
    }
    drawCircle(RecallError, 6.5f, Offset(153f, 24f))
    drawCircle(p.paper, 6.5f, Offset(153f, 24f), style = Stroke(1.5f))
    sparkle(p.sparkle, 22f, 28f, 8f)
}

/** A drawer or box with a yellow location pin dropping into it. */
private fun DrawScope.whereIPutIt(p: ArtPalette) {
    groundShadow(p, rx = 52f)
    // pin first, so its tip tucks behind the box
    val pin = Path().apply {
        moveTo(85f, 66f)
        cubicTo(77f, 58f, 68f, 47f, 68f, 35f)
        cubicTo(68f, 25f, 76f, 17f, 85f, 17f)
        cubicTo(94f, 17f, 102f, 25f, 102f, 35f)
        cubicTo(102f, 47f, 93f, 58f, 85f, 66f); close()
    }
    drawPath(pin, p.yellow)
    drawCircle(p.yellowPale, 7f, Offset(85f, 35f))
    rrect(p.shadow.copy(alpha = .18f), 30f, 60f, 110f, 72f, 12f)
    rrect(p.deep, 30f, 56f, 110f, 72f, 12f)
    rrect(p.main, 38f, 66f, 94f, 54f, 8f)
    rrect(p.soft.copy(alpha = .45f), 38f, 66f, 94f, 6f, 3f)
    rrect(p.paper, 68f, 88f, 34f, 9f, 4.5f)
    rrect(p.deep, 74f, 91f, 22f, 3f, 1.5f)
    sparkle(p.sparkle, 30f, 34f, 8f)
    sparkle(p.soft, 142f, 62f, 5f)
}

/** A key with a lock. */
private fun DrawScope.passwords(p: ArtPalette) {
    groundShadow(p, rx = 46f)
    // shackle, then the lock body over its feet
    drawPath(
        Path().apply { moveTo(66f, 70f); lineTo(66f, 50f); cubicTo(66f, 22f, 104f, 22f, 104f, 50f); lineTo(104f, 70f) },
        p.deep, style = Stroke(10f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    rrect(p.shadow.copy(alpha = .18f), 52f, 70f, 66f, 52f, 11f)
    rrect(p.main, 52f, 66f, 66f, 52f, 11f)
    rrect(p.deep.copy(alpha = .55f), 85f, 66f, 33f, 52f, 11f)
    drawCircle(p.paper, 7f, Offset(85f, 88f))
    rrect(p.paper, 82.5f, 90f, 5f, 14f, 2.5f)
    // yellow key, bow lower right, tip pointing at the keyhole
    rotate(35f, Offset(120f, 100f)) {
        rrect(p.yellow, 94f, 96f, 56f, 8f, 4f)
        rrect(p.yellow, 100f, 103f, 6f, 10f, 2f)
        rrect(p.yellow, 112f, 103f, 6f, 7f, 2f)
        drawCircle(p.yellow, 14f, Offset(152f, 100f), style = Stroke(8f))
    }
    sparkle(p.sparkle, 28f, 56f, 9f)
    sparkle(p.soft, 142f, 36f, 5f)
}

/** A card with a repeat arrow. */
private fun DrawScope.subscription(p: ArtPalette) {
    groundShadow(p)
    rotate(-6f, Offset(85f, 74f)) {
        rrect(p.shadow.copy(alpha = .18f), 28f, 40f, 114f, 76f, 12f)
        rrect(p.main, 28f, 36f, 114f, 76f, 12f)
        rrect(p.deep, 28f, 50f, 114f, 14f, 0f)
        rrect(p.yellow, 40f, 76f, 22f, 16f, 4f)
        rrect(p.soft, 70f, 82f, 14f, 5f, 2.5f)
        rrect(p.soft, 88f, 82f, 14f, 5f, 2.5f)
        rrect(p.soft, 106f, 82f, 14f, 5f, 2.5f)
        rrect(p.paper.copy(alpha = .8f), 40f, 98f, 30f, 5f, 2.5f)
    }
    drawCircle(p.shadow.copy(alpha = .2f), 23f, Offset(128f, 108f))
    drawCircle(p.yellow, 23f, Offset(128f, 104f))
    drawCircle(p.yellowShade, 23f, Offset(128f, 104f), style = Stroke(2f))
    arcArrow(Offset(128f, 104f), 11f, -150f, 125f, p.yellowInk, 3.5f)
    arcArrow(Offset(128f, 104f), 11f, 30f, 125f, p.yellowInk, 3.5f)
    sparkle(p.sparkle, 26f, 30f, 9f)
    sparkle(p.soft, 150f, 40f, 5f)
}

/** A folder with a page peeking out. */
private fun DrawScope.files(p: ArtPalette) {
    groundShadow(p, rx = 50f)
    rrect(p.deep, 30f, 38f, 46f, 20f, 7f)
    rrect(p.deep, 30f, 46f, 110f, 76f, 10f)
    rotate(-7f, Offset(85f, 76f)) {
        rrect(p.shadow.copy(alpha = .16f), 46f, 34f, 78f, 70f, 6f)
        rrect(p.paper, 46f, 30f, 78f, 70f, 6f)
        rrect(p.main, 56f, 42f, 40f, 6f, 3f)
        rrect(p.soft, 56f, 55f, 52f, 4f, 2f)
        rrect(p.soft, 56f, 64f, 46f, 4f, 2f)
        rrect(p.soft, 56f, 73f, 30f, 4f, 2f)
        rrect(p.yellow, 104f, 30f, 14f, 24f, 3f)
    }
    rrect(p.shadow.copy(alpha = .18f), 30f, 72f, 110f, 54f, 10f)
    rrect(p.main, 30f, 68f, 110f, 54f, 10f)
    rrect(p.soft.copy(alpha = .4f), 30f, 68f, 110f, 6f, 3f)
    sparkle(p.sparkle, 146f, 36f, 7f)
    sparkle(p.soft, 22f, 62f, 5f)
}

/** A photo with a small yellow clock. */
private fun DrawScope.temporaryClick(p: ArtPalette) {
    groundShadow(p)
    rotate(-5f, Offset(80f, 68f)) {
        rrect(p.shadow.copy(alpha = .18f), 32f, 32f, 100f, 80f, 10f)
        rrect(p.paper, 32f, 28f, 100f, 80f, 10f)
        rrect(p.soft, 40f, 36f, 84f, 54f, 6f)
        drawCircle(p.paper, 7f, Offset(58f, 52f))
        drawPath(
            Path().apply { moveTo(40f, 90f); lineTo(66f, 64f); lineTo(82f, 80f); lineTo(100f, 58f); lineTo(124f, 90f); close() },
            p.main,
        )
        drawPath(
            Path().apply { moveTo(84f, 90f); lineTo(100f, 58f); lineTo(124f, 90f); close() },
            p.deep,
        )
        rrect(p.soft, 40f, 96f, 44f, 5f, 2.5f)
    }
    drawCircle(p.shadow.copy(alpha = .2f), 23f, Offset(128f, 102f))
    drawCircle(p.yellow, 23f, Offset(128f, 98f))
    drawCircle(p.yellowShade, 23f, Offset(128f, 98f), style = Stroke(2.5f))
    drawCircle(p.yellowPale, 16.5f, Offset(128f, 98f))
    drawLine(p.yellowInk, Offset(128f, 98f), Offset(128f, 86f), strokeWidth = 3.5f, cap = StrokeCap.Round)
    drawLine(p.yellowInk, Offset(128f, 98f), Offset(137f, 103f), strokeWidth = 3.5f, cap = StrokeCap.Round)
    drawCircle(p.yellowInk, 2.5f, Offset(128f, 98f))
    sparkle(p.sparkle, 26f, 34f, 8f)
    sparkle(p.soft, 148f, 54f, 5f)
}

/** Two stacked cards, used for Your Cards and for custom Library cards. */
private fun DrawScope.cards(p: ArtPalette) {
    groundShadow(p)
    rotate(8f, Offset(88f, 56f)) {
        rrect(p.deep, 40f, 24f, 96f, 62f, 10f)
        rrect(p.soft.copy(alpha = .5f), 40f, 38f, 96f, 10f, 0f)
    }
    rotate(-6f, Offset(80f, 88f)) {
        rrect(p.shadow.copy(alpha = .18f), 30f, 52f, 100f, 66f, 10f)
        rrect(p.main, 30f, 48f, 100f, 66f, 10f)
        rrect(p.yellow, 42f, 62f, 22f, 16f, 4f)
        rrect(p.soft, 42f, 90f, 30f, 5f, 2.5f)
        rrect(p.soft, 78f, 90f, 14f, 5f, 2.5f)
        rrect(p.paper.copy(alpha = .8f), 42f, 100f, 46f, 5f, 2.5f)
    }
    sparkle(p.sparkle, 144f, 92f, 8f)
    sparkle(p.soft, 24f, 44f, 5f)
}

/** Draws [path] again, offset, as a soft shadow. */
private fun DrawScope.translateShadow(path: Path, color: Color, dx: Float, dy: Float) {
    translate(dx, dy) { drawPath(path, color) }
}

/** An open, clean, empty recycling bin with a slightly tilted lid and sparkles. */
private fun DrawScope.bin(p: ArtPalette) {
    groundShadow(p, cx = 85f, rx = 44f)
    drawRoundRect(p.paper, Offset(60f, 54f), Size(50f, 78f), CornerRadius(8f, 8f))
    drawRoundRect(p.main.copy(alpha = 0.15f), Offset(60f, 54f), Size(50f, 78f), CornerRadius(8f, 8f))
    for (x in listOf(70f, 85f, 100f)) {
        drawLine(p.main.copy(alpha = 0.4f), Offset(x, 62f), Offset(x, 122f), strokeWidth = 2.5f, cap = StrokeCap.Round)
    }
    rrect(p.main, 54f, 48f, 62f, 8f, 4f)
    rotate(-14f, Offset(85f, 44f)) {
        rrect(p.deep, 52f, 38f, 66f, 8f, 4f)
        rrect(p.yellow, 77f, 31f, 16f, 7f, 3f)
    }
    sparkle(p.sparkle, 136f, 48f, 8f)
    sparkle(p.soft, 34f, 72f, 6f)
    sparkle(p.yellow, 138f, 108f, 6f)
}

/** A secure vault safe with a round metallic dial and a share symbol above it. */
private fun DrawScope.sharedVault(p: ArtPalette) {
    groundShadow(p, cx = 85f, rx = 46f)
    rrect(p.shadow.copy(alpha = .18f), 45f, 34f, 80f, 96f, 14f)
    rrect(p.deep, 45f, 30f, 80f, 96f, 14f)
    rrect(p.main, 48f, 33f, 74f, 90f, 12f)
    rrect(p.paper.copy(alpha = 0.15f), 52f, 37f, 66f, 82f, 8f)
    drawCircle(p.night, 22f, Offset(85f, 78f))
    drawCircle(p.yellow, 20f, Offset(85f, 78f))
    drawCircle(p.yellowShade, 20f, Offset(85f, 78f), style = Stroke(2.5f))
    drawCircle(p.yellowPale, 13f, Offset(85f, 78f))
    for (deg in listOf(0f, 45f, 90f, 135f)) {
        rotate(deg, Offset(85f, 78f)) {
            drawLine(p.yellowInk, Offset(85f, 60f), Offset(85f, 96f), strokeWidth = 2.5f, cap = StrokeCap.Round)
        }
    }
    drawCircle(p.yellowInk, 4f, Offset(85f, 78f))
    rrect(p.yellow, 42f, 44f, 6f, 14f, 2f)
    rrect(p.yellow, 42f, 98f, 6f, 14f, 2f)
    drawCircle(p.sparkle, 5f, Offset(132f, 44f))
    drawCircle(p.yellow, 4f, Offset(146f, 34f))
    drawCircle(p.soft, 4f, Offset(146f, 54f))
    drawLine(p.sparkle, Offset(132f, 44f), Offset(146f, 34f), strokeWidth = 1.5f)
    drawLine(p.sparkle, Offset(132f, 44f), Offset(146f, 54f), strokeWidth = 1.5f)
    sparkle(p.sparkle, 26f, 40f, 7f)
    sparkle(p.soft, 32f, 114f, 5f)
}
