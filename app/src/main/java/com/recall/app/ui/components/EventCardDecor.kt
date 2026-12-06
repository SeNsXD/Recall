package com.recall.app.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** How many different background designs every kind of event card can wear. */
internal const val EVENT_DECOR_DESIGNS = 3

/** Light-to-deep backgrounds the cards without a library colour pick from. White text stays above 4.5:1 on every light end. */
internal class EventRandomPalette(val g1: Color, val g2: Color, val glow: Color)

internal val EventRandomPalettes = listOf(
    EventRandomPalette(Color(0xFFB0305C), Color(0xFF7A1F4A), Color(0xFFFFB3C6)), // rose
    EventRandomPalette(Color(0xFFB5384A), Color(0xFF6F1D35), Color(0xFFFFB3B8)), // crimson
    EventRandomPalette(Color(0xFF1F7A6B), Color(0xFF0F4A44), Color(0xFF9FE8D6)), // teal
    EventRandomPalette(Color(0xFF9A650C), Color(0xFF634008), Color(0xFFFFD98A)), // amber
    EventRandomPalette(Color(0xFF3F4AB8), Color(0xFF232C78), Color(0xFFB3BCFF)), // indigo
    EventRandomPalette(Color(0xFF5B3FB0), Color(0xFF37236F), Color(0xFFCFC3FF)), // violet
    EventRandomPalette(Color(0xFF9C4A2B), Color(0xFF5A2616), Color(0xFFFFC9A8)), // brown
    EventRandomPalette(Color(0xFFA8322E), Color(0xFF5E1A1C), Color(0xFFFFB0A6)), // red
    EventRandomPalette(Color(0xFF2A6FB0), Color(0xFF164070), Color(0xFFA8D8FF)), // blue
    EventRandomPalette(Color(0xFF1E7A4A), Color(0xFF0E4A2C), Color(0xFFA6F0C4)), // emerald
    EventRandomPalette(Color(0xFF9A2F9A), Color(0xFF5A1A66), Color(0xFFF0B3F5)), // plum
    EventRandomPalette(Color(0xFF1B6F8A), Color(0xFF0E3F55), Color(0xFFA8E6FA)), // lagoon
    EventRandomPalette(Color(0xFF5E7A1E), Color(0xFF33470F), Color(0xFFDCF29A)), // olive
)

/** A well-mixed Int from a few Ints, so nearby seeds (reminder ids 41, 42, 43) still land on very different looks. */
internal fun mixSeed(vararg parts: Int): Int {
    var h = 0x9E3779B9.toInt()
    for (p in parts) {
        h = (h xor p) * -0x61c88647
        h = h xor (h ushr 15)
    }
    h = h xor (h ushr 13)
    h *= 0x2C1B3C6D
    h = h xor (h ushr 12)
    return h
}

/** The pastel of the random background a seed lands on; the Home stack's page dot uses it. */
internal fun eventGlowFor(seed: Int): Color = EventRandomPalettes[Math.floorMod(seed, EventRandomPalettes.size)].glow

/**
 * One style seed per card of the Home stack, from the card's key. The same card always keeps the same look, and a card
 * never gets the same colour as the card before it (or, for the last card, the first), so a deck always shows variety.
 */
internal fun eventStyleSeeds(keys: List<String>): List<Int> {
    val n = EventRandomPalettes.size
    fun pal(s: Int) = Math.floorMod(s, n)
    val out = ArrayList<Int>(keys.size)
    keys.forEachIndexed { i, key ->
        var s = mixSeed(key.hashCode(), 0x51ED)
        var guard = 0
        while (i > 0 && pal(s) == pal(out[i - 1]) && guard++ < 40) s = mixSeed(s, 1)
        if (i == keys.lastIndex && i >= 2) {
            while ((pal(s) == pal(out[0]) || pal(s) == pal(out[i - 1])) && guard++ < 80) s = mixSeed(s, 1)
        }
        out.add(s)
    }
    return out
}

// ---------------------------------------------------------------------------------------------------------------------
// Drawing. Everything is soft (low alpha) so the title, tag and pill on the left stay easy to read, and every shape's
// position, size and angle comes from the card's seed, so no two cards are a copy of each other.
// ---------------------------------------------------------------------------------------------------------------------

private fun DrawScope.spark4(cx: Float, cy: Float, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(cx, cy - r)
        quadraticBezierTo(cx, cy, cx + r, cy)
        quadraticBezierTo(cx, cy, cx, cy + r)
        quadraticBezierTo(cx, cy, cx - r, cy)
        quadraticBezierTo(cx, cy, cx, cy - r)
        close()
    }
    drawPath(p, color)
}

private fun heartPath(cx: Float, cy: Float, s: Float): Path = Path().apply {
    moveTo(cx, cy + s * .9f)
    cubicTo(cx - s * 1.6f, cy - s * .1f, cx - s * .9f, cy - s * 1.2f, cx, cy - s * .35f)
    cubicTo(cx + s * .9f, cy - s * 1.2f, cx + s * 1.6f, cy - s * .1f, cx, cy + s * .9f)
    close()
}

private fun starPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    for (i in 0 until 10) {
        val a = -PI / 2 + i * PI / 5
        val rr = if (i % 2 == 0) r else r * .42f
        val x = cx + (cos(a) * rr).toFloat()
        val y = cy + (sin(a) * rr).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun shieldPath(cx: Float, cy: Float, s: Float): Path = Path().apply {
    moveTo(cx, cy - s)
    lineTo(cx + s * .8f, cy - s * .7f)
    lineTo(cx + s * .8f, cy + s * .1f)
    quadraticBezierTo(cx + s * .8f, cy + s * .7f, cx, cy + s * 1.05f)
    quadraticBezierTo(cx - s * .8f, cy + s * .7f, cx - s * .8f, cy + s * .1f)
    lineTo(cx - s * .8f, cy - s * .7f)
    close()
}

private fun hexPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    for (i in 0 until 6) {
        val a = PI / 3 * i + PI / 6
        val x = cx + (cos(a) * r).toFloat()
        val y = cy + (sin(a) * r).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun cloudPath(x: Float, y: Float, s: Float): Path = Path().apply {
    addOval(androidx.compose.ui.geometry.Rect(x - s * 1.1f, y - s * .25f, x - s * .1f, y + s * .55f))
    addOval(androidx.compose.ui.geometry.Rect(x - s * .65f, y - s * .75f, x + s * .45f, y + s * .45f))
    addOval(androidx.compose.ui.geometry.Rect(x - s * .05f, y - s * .45f, x + s * .95f, y + s * .55f))
    addRoundRect(androidx.compose.ui.geometry.RoundRect(x - s * 1.1f, y + s * .05f, x + s * .95f, y + s * .55f, CornerRadius(s * .25f)))
}

/**
 * The background pattern of one event card: [design] (0 until [EVENT_DECOR_DESIGNS]) picks one of three themed looks for
 * that kind of event, [seed] jitters it so every card is different, [ink] is the card's own pastel and
 * [artCx] is where the artwork sits.
 */
internal fun DrawScope.drawEventDecor(kind: EventKind, design: Int, seed: Int, ink: Color, artCx: Float) {
    val r = Random(seed)
    val w = size.width
    val h = size.height
    val d = density
    val cy = h * .5f
    val white = Color.White
    val line = 1.4f * d

    fun pick(i: Int) = if (i % 2 == 0) ink else white

    when (kind) {
        EventKind.Birthday -> when (design) {
            0 -> { // confetti
                repeat(34) {
                    val x = r.nextFloat() * w
                    val y = r.nextFloat() * h
                    val c = when (r.nextInt(3)) { 0 -> ink; 1 -> white; else -> Color(0xFFFFD36B) }.copy(alpha = .10f + r.nextFloat() * .20f)
                    val s = (2.5f + r.nextFloat() * 3.5f) * d
                    when (r.nextInt(3)) {
                        0 -> drawCircle(c, s * .7f, Offset(x, y))
                        1 -> rotate(r.nextFloat() * 180f, Offset(x, y)) { drawRect(c, Offset(x - s, y - s * .4f), Size(s * 2f, s * .8f)) }
                        else -> drawPath(Path().apply { moveTo(x, y - s); lineTo(x + s, y + s); lineTo(x - s, y + s); close() }, c)
                    }
                }
            }
            1 -> { // streamers
                repeat(5) { i ->
                    val fromLeft = i % 2 == 0
                    val dir = if (fromLeft) 1f else -1f
                    val sx = if (fromLeft) 0f else w
                    val sy = r.nextFloat() * h * .55f
                    val p = Path().apply {
                        moveTo(sx, sy)
                        cubicTo(sx + dir * w * .25f, sy + h * .35f, sx + dir * w * .5f, sy - h * .15f, sx + dir * w * (.65f + r.nextFloat() * .3f), sy + h * (.3f + r.nextFloat() * .5f))
                    }
                    drawPath(p, pick(i).copy(alpha = .17f), style = Stroke(1.8f * d, cap = StrokeCap.Round))
                }
                repeat(14) { i -> drawCircle(pick(i).copy(alpha = .14f + r.nextFloat() * .12f), (1.8f + r.nextFloat() * 2.4f) * d, Offset(r.nextFloat() * w, r.nextFloat() * h)) }
            }
            else -> { // soft balloon bokeh
                repeat(9) { i ->
                    val c = Offset(w * (.25f + r.nextFloat() * .75f), h * r.nextFloat())
                    val rad = (10f + r.nextFloat() * 26f) * d
                    drawCircle(pick(i).copy(alpha = .06f + r.nextFloat() * .06f), rad, c)
                    drawCircle(pick(i).copy(alpha = .16f), rad, c, style = Stroke(1f * d))
                    drawCircle(white.copy(alpha = .18f), rad * .16f, Offset(c.x - rad * .35f, c.y - rad * .38f))
                }
            }
        }

        EventKind.Anniversary -> when (design) {
            0 -> repeat(12) { i -> // floating hearts
                val c = Offset(r.nextFloat() * w, r.nextFloat() * h)
                val s = (4f + r.nextFloat() * 8f) * d
                rotate(-25f + r.nextFloat() * 50f, c) { drawPath(heartPath(c.x, c.y, s), pick(i).copy(alpha = .08f + r.nextFloat() * .14f)) }
            }
            1 -> { // two sets of ripple rings that meet in the middle
                val a = Offset(artCx - 30f * d, cy + (r.nextFloat() - .5f) * 14f * d)
                val b = Offset(artCx + 30f * d, cy + (r.nextFloat() - .5f) * 14f * d)
                for (k in 1..6) {
                    drawCircle(ink.copy(alpha = (.26f - k * .03f).coerceAtLeast(.04f)), k * 17f * d, a, style = Stroke(line))
                    drawCircle(white.copy(alpha = (.22f - k * .028f).coerceAtLeast(.03f)), k * 17f * d, b, style = Stroke(line))
                }
            }
            else -> { // sparkles and petals
                repeat(7) { i ->
                    val c = Offset(r.nextFloat() * w, r.nextFloat() * h)
                    rotate(r.nextFloat() * 180f, c) { drawOval(pick(i).copy(alpha = .09f), Offset(c.x - 9f * d, c.y - 4f * d), Size(18f * d, 8f * d)) }
                }
                repeat(13) { i -> spark4(r.nextFloat() * w, r.nextFloat() * h, (2.5f + r.nextFloat() * 5f) * d, pick(i).copy(alpha = .2f + r.nextFloat() * .2f)) }
            }
        }

        EventKind.Custom -> when (design) {
            0 -> { // burst of rays behind the artwork
                val c = Offset(artCx, cy)
                val len = maxOf(w, h) * 1.2f
                val n = 16
                val start = r.nextFloat() * 360f
                for (i in 0 until n step 2) {
                    val a1 = Math.toRadians((start + i * 360.0 / n))
                    val a2 = Math.toRadians((start + (i + 1) * 360.0 / n))
                    drawPath(Path().apply {
                        moveTo(c.x, c.y)
                        lineTo(c.x + (cos(a1) * len).toFloat(), c.y + (sin(a1) * len).toFloat())
                        lineTo(c.x + (cos(a2) * len).toFloat(), c.y + (sin(a2) * len).toFloat())
                        close()
                    }, ink.copy(alpha = .07f))
                }
                repeat(8) { i -> spark4(w * (.3f + r.nextFloat() * .7f), r.nextFloat() * h, (2f + r.nextFloat() * 4f) * d, pick(i).copy(alpha = .3f)) }
            }
            1 -> { // constellation
                val pts = List(9) { Offset(w * (.3f + r.nextFloat() * .68f), h * (.08f + r.nextFloat() * .84f)) }.sortedBy { it.x }
                for (i in 0 until pts.size - 1) drawLine(ink.copy(alpha = .17f), pts[i], pts[i + 1], strokeWidth = 1f * d)
                pts.forEachIndexed { i, p -> if (i % 3 == 0) drawPath(starPath(p.x, p.y, 5f * d), white.copy(alpha = .35f)) else drawCircle(ink.copy(alpha = .4f), 2f * d, p) }
            }
            else -> { // calendar grid
                val cols = 9
                val rows = 5
                val cell = 17f * d
                val ox = w - cols * cell - 8f * d
                val oy = h - rows * cell - 10f * d
                val lit = List(5) { r.nextInt(cols * rows) }.toSet()
                for (row in 0 until rows) for (col in 0 until cols) {
                    val tl = Offset(ox + col * cell, oy + row * cell)
                    if ((row * cols + col) in lit) drawRoundRect(ink.copy(alpha = .20f), tl, Size(cell - 4f * d, cell - 4f * d), CornerRadius(4f * d))
                    else drawRoundRect(white.copy(alpha = .07f), tl, Size(cell - 4f * d, cell - 4f * d), CornerRadius(4f * d), style = Stroke(1f * d))
                }
            }
        }

        EventKind.Reminder, EventKind.Alarm -> when (design) {
            0 -> { // clock ticks
                val c = Offset(artCx, cy)
                val rad = h * .47f
                for (i in 0 until 60) {
                    val a = Math.toRadians(i * 6.0)
                    val major = i % 5 == 0
                    val inner = rad - (if (major) 9f else 4f) * d
                    drawLine(
                        (if (major) ink else white).copy(alpha = if (major) .3f else .12f),
                        Offset(c.x + (cos(a) * inner).toFloat(), c.y + (sin(a) * inner).toFloat()),
                        Offset(c.x + (cos(a) * rad).toFloat(), c.y + (sin(a) * rad).toFloat()),
                        strokeWidth = (if (major) 1.8f else 1f) * d,
                    )
                }
                drawCircle(white.copy(alpha = .08f), rad + 6f * d, c, style = Stroke(1f * d))
            }
            1 -> { // ripples from the bell
                val c = Offset(artCx + (r.nextFloat() - .5f) * 10f * d, cy)
                for (k in 1..7) drawCircle(ink.copy(alpha = (.30f - k * .035f).coerceAtLeast(.04f)), k * 19f * d, c, style = Stroke(line))
                repeat(4) { drawCircle(white.copy(alpha = .3f), 2f * d, Offset(c.x + (r.nextFloat() - .5f) * w * .5f, r.nextFloat() * h)) }
            }
            else -> { // dotted timeline with stops
                val phase = r.nextFloat() * 6f
                val pts = List(9) { i -> Offset(w * i / 8f, h * (.80f + .07f * sin(i * .9f + phase))) }
                val p = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1 until pts.size) {
                        val mid = Offset((pts[i - 1].x + pts[i].x) / 2f, (pts[i - 1].y + pts[i].y) / 2f)
                        quadraticBezierTo(pts[i - 1].x, pts[i - 1].y, mid.x, mid.y)
                    }
                    lineTo(pts.last().x, pts.last().y)
                }
                drawPath(p, ink.copy(alpha = .3f), style = Stroke(1.6f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * d, 6f * d))))
                pts.forEachIndexed { i, o -> if (i % 2 == 1) { drawCircle(ink.copy(alpha = .22f), 6f * d, o); drawCircle(white.copy(alpha = .5f), 2.2f * d, o) } }
            }
        }

        EventKind.Subscription -> when (design) {
            0 -> repeat(6) { i -> // overlapping coins
                val c = Offset(w * (.35f + r.nextFloat() * .65f), h * (.1f + r.nextFloat() * .8f))
                val rad = (12f + r.nextFloat() * 22f) * d
                drawCircle(pick(i).copy(alpha = .08f), rad, c)
                drawCircle(pick(i).copy(alpha = .22f), rad, c, style = Stroke(line))
                drawCircle(pick(i).copy(alpha = .14f), rad * .62f, c, style = Stroke(1f * d))
            }
            1 -> { // flowing waves
                for (k in 0 until 6) {
                    val base = h * (.42f + k * .1f)
                    val amp = (6f + r.nextFloat() * 9f) * d
                    val shift = r.nextFloat() * w * .3f
                    val p = Path().apply {
                        moveTo(-10f, base)
                        var x = -10f
                        var up = true
                        while (x < w + 40f * d) {
                            quadraticBezierTo(x + 35f * d + shift * .1f, base + (if (up) -amp else amp), x + 70f * d, base)
                            x += 70f * d
                            up = !up
                        }
                    }
                    drawPath(p, pick(k).copy(alpha = (.20f - k * .02f).coerceAtLeast(.05f)), style = Stroke(line))
                }
            }
            else -> { // fading dot grid in the corner
                val corner = if (r.nextBoolean()) 1f else 0f
                for (row in 0 until 6) for (col in 0 until 10) {
                    val fade = (col + (if (corner == 1f) row else 5 - row)) / 15f
                    drawCircle(ink.copy(alpha = (.06f + fade * .24f).coerceAtMost(.3f)), 2f * d, Offset(w - 10f * d - col * 15f * d, (if (corner == 1f) h - 12f * d - row * 15f * d else 12f * d + row * 15f * d)))
                }
                drawCircle(white.copy(alpha = .07f), 34f * d, Offset(artCx, cy), style = Stroke(1f * d))
            }
        }

        EventKind.Warranty -> when (design) {
            0 -> { // honeycomb
                val rad = 21f * d
                val dx = rad * 1.732f
                val dy = rad * 1.5f
                val lit = List(6) { r.nextInt(40) }.toSet()
                var idx = 0
                var row = 0
                while (row * dy < h + rad) {
                    var col = 0
                    while (col * dx < w * .75f) {
                        val c = Offset(w * .3f + col * dx + (if (row % 2 == 1) dx / 2f else 0f), row * dy)
                        val fillIt = idx++ in lit
                        drawPath(hexPath(c.x, c.y, rad - 1.5f * d), (if (fillIt) ink else white).copy(alpha = if (fillIt) .14f else .07f), style = if (fillIt) androidx.compose.ui.graphics.drawscope.Fill else Stroke(1f * d))
                        col++
                    }
                    row++
                }
            }
            1 -> { // nested shields
                for (k in 1..5) drawPath(shieldPath(artCx, cy, k * 26f * d), ink.copy(alpha = (.30f - k * .045f).coerceAtLeast(.04f)), style = Stroke(line))
            }
            else -> { // pinstripes
                val gap = (13f + r.nextFloat() * 4f) * d
                var x = -h
                while (x < w) {
                    drawLine(white.copy(alpha = .055f), Offset(x, h), Offset(x + h, 0f), strokeWidth = 1.2f * d)
                    x += gap
                }
                var x2 = w * .55f
                while (x2 < w) {
                    drawLine(ink.copy(alpha = .13f), Offset(x2, h), Offset(x2 + h, 0f), strokeWidth = 2f * d)
                    x2 += gap * 3f
                }
            }
        }

        EventKind.WhereIPutIt -> when (design) {
            0 -> { // contour map
                val c = Offset(artCx + (r.nextFloat() - .5f) * 30f * d, cy + (r.nextFloat() - .5f) * 20f * d)
                val phase = r.nextFloat() * 6f
                val tilt = r.nextFloat() * .6f
                for (k in 1..7) {
                    val base = k * 17f * d
                    val p = Path()
                    for (s in 0..72) {
                        val a = s * 2.0 * PI / 72.0
                        val rad = base * (1f + .13f * sin(3 * a + phase + k * .5).toFloat())
                        val x = c.x + (cos(a + tilt) * rad * 1.35f).toFloat()
                        val y = c.y + (sin(a + tilt) * rad).toFloat()
                        if (s == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    }
                    p.close()
                    drawPath(p, ink.copy(alpha = (.30f - k * .03f).coerceAtLeast(.05f)), style = Stroke(1.2f * d))
                }
            }
            1 -> { // trail of pins
                val p = Path().apply {
                    moveTo(w * .04f, h * .9f)
                    cubicTo(w * .3f, h * (.45f + r.nextFloat() * .3f), w * .62f, h * (.9f - r.nextFloat() * .3f), w * .96f, h * .14f)
                }
                drawPath(p, ink.copy(alpha = .3f), style = Stroke(1.6f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * d, 6f * d))))
                listOf(Offset(w * .12f, h * .82f), Offset(w * .55f, h * .66f), Offset(w * .93f, h * .2f)).forEachIndexed { i, o ->
                    drawCircle(ink.copy(alpha = .22f), (7f + i * 2f) * d, o)
                    drawCircle(white.copy(alpha = .5f), 2.2f * d, o)
                }
            }
            else -> { // street grid with a crosshair
                var x = r.nextFloat() * 30f * d
                while (x < w) { drawLine(white.copy(alpha = .06f), Offset(x, 0f), Offset(x, h), 1f * d); x += (22f + r.nextFloat() * 30f) * d }
                var y = r.nextFloat() * 20f * d
                while (y < h) { drawLine(white.copy(alpha = .06f), Offset(0f, y), Offset(w, y), 1f * d); y += (22f + r.nextFloat() * 26f) * d }
                val c = Offset(artCx, cy)
                drawCircle(ink.copy(alpha = .25f), h * .34f, c, style = Stroke(line))
                drawCircle(ink.copy(alpha = .14f), h * .2f, c, style = Stroke(1f * d))
                drawLine(ink.copy(alpha = .22f), Offset(c.x - h * .42f, c.y), Offset(c.x + h * .42f, c.y), 1f * d)
                drawLine(ink.copy(alpha = .22f), Offset(c.x, c.y - h * .42f), Offset(c.x, c.y + h * .42f), 1f * d)
            }
        }

        EventKind.Movie -> when (design) {
            0 -> { // film-strip edges
                val holeW = 8f * d
                val holeH = 5.5f * d
                val gap = 15f * d
                var x = r.nextFloat() * gap
                while (x < w) {
                    drawRoundRect(white.copy(alpha = .14f), Offset(x, 6f * d), Size(holeW, holeH), CornerRadius(1.5f * d))
                    drawRoundRect(white.copy(alpha = .14f), Offset(x, h - 6f * d - holeH), Size(holeW, holeH), CornerRadius(1.5f * d))
                    x += gap
                }
                drawLine(ink.copy(alpha = .14f), Offset(0f, 17f * d), Offset(w, 17f * d), 1f * d)
                drawLine(ink.copy(alpha = .14f), Offset(0f, h - 17f * d), Offset(w, h - 17f * d), 1f * d)
                repeat(5) { spark4(w * (.4f + r.nextFloat() * .58f), h * (.25f + r.nextFloat() * .5f), (2f + r.nextFloat() * 3f) * d, ink.copy(alpha = .35f)) }
            }
            1 -> { // spotlight beams
                val apex = Offset(w * (.78f + r.nextFloat() * .2f), -8f * d)
                for (k in 0 until 3) {
                    val spread = (.14f + k * .13f) * w
                    val tip = Offset(apex.x - w * (.15f + k * .22f), h * 1.05f)
                    drawPath(
                        Path().apply { moveTo(apex.x, apex.y); lineTo(tip.x - spread / 2f, tip.y); lineTo(tip.x + spread / 2f, tip.y); close() },
                        Brush.linearGradient(listOf(white.copy(alpha = .13f), Color.Transparent), start = apex, end = tip),
                    )
                }
            }
            else -> { // red-carpet sparkle field
                repeat(18) { i -> spark4(r.nextFloat() * w, r.nextFloat() * h, (2f + r.nextFloat() * 6f) * d, pick(i).copy(alpha = .16f + r.nextFloat() * .28f)) }
                repeat(2) { drawPath(starPath(w * (.5f + r.nextFloat() * .45f), h * (.15f + r.nextFloat() * .7f), (7f + r.nextFloat() * 6f) * d), ink.copy(alpha = .22f), style = Stroke(1.2f * d)) }
            }
        }

        EventKind.Tip -> when (design) {
            0 -> { // light rays fanning out from the bulb
                val c = Offset(artCx, cy - h * .06f)
                val len = maxOf(w, h) * 1.1f
                val n = 18
                val start = r.nextFloat() * 360f
                for (i in 0 until n step 2) {
                    val a1 = Math.toRadians((start + i * 360.0 / n))
                    val a2 = Math.toRadians((start + (i + 1) * 360.0 / n))
                    drawPath(Path().apply {
                        moveTo(c.x, c.y)
                        lineTo(c.x + (cos(a1) * len).toFloat(), c.y + (sin(a1) * len).toFloat())
                        lineTo(c.x + (cos(a2) * len).toFloat(), c.y + (sin(a2) * len).toFloat())
                        close()
                    }, ink.copy(alpha = .06f))
                }
                repeat(9) { i -> spark4(w * (.3f + r.nextFloat() * .7f), r.nextFloat() * h, (2f + r.nextFloat() * 4f) * d, pick(i).copy(alpha = .3f)) }
            }
            1 -> { // glow rings around the bulb
                val c = Offset(artCx, cy)
                for (k in 1..6) drawCircle(ink.copy(alpha = (.22f - k * .028f).coerceAtLeast(.03f)), k * 20f * d, c, style = Stroke(line))
                repeat(12) { i -> drawCircle(pick(i).copy(alpha = .16f + r.nextFloat() * .16f), (1.2f + r.nextFloat() * 2.2f) * d, Offset(w * (.3f + r.nextFloat() * .7f), r.nextFloat() * h)) }
            }
            else -> { // little idea sparks and plus signs
                repeat(10) { i -> spark4(r.nextFloat() * w, r.nextFloat() * h, (3f + r.nextFloat() * 6f) * d, pick(i).copy(alpha = .18f + r.nextFloat() * .22f)) }
                repeat(8) { i ->
                    val x = w * (.35f + r.nextFloat() * .65f)
                    val y = r.nextFloat() * h
                    val s = (3f + r.nextFloat() * 3f) * d
                    drawLine(pick(i).copy(alpha = .22f), Offset(x - s, y), Offset(x + s, y), 1.2f * d)
                    drawLine(pick(i).copy(alpha = .22f), Offset(x, y - s), Offset(x, y + s), 1.2f * d)
                }
            }
        }

        EventKind.Travel -> when (design) {
            0 -> { // dashed flight arc
                val p = Path().apply {
                    moveTo(w * .06f, h * .92f)
                    quadraticBezierTo(w * (.45f + r.nextFloat() * .2f), -h * (.1f + r.nextFloat() * .3f), w * .96f, h * .16f)
                }
                drawPath(p, ink.copy(alpha = .32f), style = Stroke(1.7f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * d, 6f * d))))
                drawCircle(ink.copy(alpha = .4f), 4f * d, Offset(w * .06f, h * .92f))
                drawCircle(white.copy(alpha = .5f), 3f * d, Offset(w * .96f, h * .16f))
                repeat(6) { i -> drawCircle(pick(i).copy(alpha = .2f), (1.4f + r.nextFloat() * 1.8f) * d, Offset(r.nextFloat() * w, r.nextFloat() * h)) }
            }
            1 -> repeat(4) { i -> // drifting clouds
                drawPath(cloudPath(w * (.15f + r.nextFloat() * .8f), h * (.15f + r.nextFloat() * .7f), (12f + r.nextFloat() * 14f) * d), white.copy(alpha = .07f + r.nextFloat() * .05f))
            }
            else -> { // globe lines
                val c = Offset(artCx, cy)
                val rad = h * .5f
                drawCircle(ink.copy(alpha = .26f), rad, c, style = Stroke(line))
                for (f in listOf(.28f, .58f, .86f)) {
                    drawOval(ink.copy(alpha = .18f), Offset(c.x - rad * f, c.y - rad), Size(rad * f * 2f, rad * 2f), style = Stroke(1f * d))
                }
                for (f in listOf(-.5f, 0f, .5f)) {
                    drawLine(ink.copy(alpha = .16f), Offset(c.x - rad * cos(Math.asin(f.toDouble())).toFloat(), c.y + rad * f), Offset(c.x + rad * cos(Math.asin(f.toDouble())).toFloat(), c.y + rad * f), 1f * d)
                }
            }
        }
    }
}
