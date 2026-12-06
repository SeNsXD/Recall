package com.recall.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.recall.app.data.Festival

/** Width : height of every illustration drawn by [FestivalArt]. */
const val FestivalArtRatio = 160f / 140f

/** Every public festival gets a themed illustration so the editorial hero treatment is consistent. */
fun festivalHasArt(festival: Festival): Boolean = true

/**
 * The illustration on the right of a festival card, drawn with vectors (no image file) on a 160 x 140 grid and scaled
 * to fit [modifier]. Size it with [FestivalArtRatio].
 */
@Composable
fun FestivalArt(festival: Festival, modifier: Modifier = Modifier, variant: Int = 0) {
    Canvas(modifier) {
        val unit = size.width / 160f
        scale(unit, unit, pivot = Offset.Zero) {
            when (festival) {
                Festival.DurgaPuja -> durga()
                Festival.Diwali -> diwali()
                Festival.Christmas -> christmas()
                Festival.Birthday -> if (variant == 1) birthdayCake() else birthday()
                Festival.Anniversary -> if (variant == 1) anniversaryFlutes() else anniversary()
                Festival.Custom -> if (variant == 1) customCalendarStar() else gift()
                else -> publicFestivalMotif(festival)
            }
        }
    }
}

/** Themed, locally drawn motifs for Indian public holidays without a dedicated portrait asset. */
private fun DrawScope.publicFestivalMotif(festival: Festival) {
    val gold = Color(0xFFFFD78A)
    val light = Color(0xFFFFF0C4)
    val accent = Color(0xFFFFA56B)
    val rose = Color(0xFFFF8FA8)
    val teal = Color(0xFF80E2C1)
    val blue = Color(0xFF8DCBFF)

    // Shared halo + ornamental rings give each symbol the same premium poster treatment.
    drawCircle(gold.copy(alpha = .13f), 56f, Offset(82f, 72f))
    drawCircle(gold.copy(alpha = .25f), 47f, Offset(82f, 72f), style = Stroke(1.2f))
    drawCircle(gold.copy(alpha = .14f), 38f, Offset(82f, 72f), style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 4f))))
    sparkle(30f, 28f, 6f, light)
    sparkle(132f, 34f, 5f, gold)
    sparkle(126f, 112f, 4f, accent)

    when (festival) {
        Festival.RepublicDay, Festival.IndependenceDay -> {
            // Tricolour flag with a small Ashoka wheel.
            drawLine(gold.copy(alpha = .8f), Offset(47f, 26f), Offset(47f, 124f), 3f)
            drawRect(Color(0xFFFFA45C), Offset(49f, 30f), Size(62f, 14f))
            drawRect(Color(0xFFFFF0D2), Offset(49f, 44f), Size(62f, 14f))
            drawRect(Color(0xFF36C98B), Offset(49f, 58f), Size(62f, 14f))
            drawCircle(Color(0xFF4774C8), 5f, Offset(80f, 51f), style = Stroke(1.4f))
            for (i in 0 until 12) {
                val a = i * (Math.PI / 6.0)
                drawLine(Color(0xFF4774C8), Offset(80f, 51f), Offset(80f + (4.2 * kotlin.math.cos(a)).toFloat(), 51f + (4.2 * kotlin.math.sin(a)).toFloat()), .65f)
            }
            drawPath(path { moveTo(47f, 124f); lineTo(33f, 132f); lineTo(61f, 132f); close() }, gold.copy(alpha = .8f))
        }
        Festival.MakarSankranti, Festival.Pongal, Festival.Baisakhi -> {
            drawCircle(Color(0xFFFFB85C), 19f, Offset(82f, 56f))
            for (i in 0 until 12) {
                val a = i * (Math.PI / 6.0)
                drawLine(gold.copy(alpha = .9f), Offset(82f + (23 * kotlin.math.cos(a)).toFloat(), 56f + (23 * kotlin.math.sin(a)).toFloat()), Offset(82f + (31 * kotlin.math.cos(a)).toFloat(), 56f + (31 * kotlin.math.sin(a)).toFloat()), 2f)
            }
            drawPath(path { moveTo(53f, 96f); quadraticBezierTo(82f, 116f, 111f, 96f); lineTo(104f, 119f); quadraticBezierTo(82f, 130f, 60f, 119f); close() }, Color(0xFFD98B48))
            drawLine(teal, Offset(62f, 120f), Offset(53f, 135f), 3f)
            drawLine(teal, Offset(82f, 121f), Offset(82f, 137f), 3f)
            drawLine(teal, Offset(102f, 120f), Offset(111f, 135f), 3f)
        }
        Festival.MahaShivratri -> {
            drawCircle(blue.copy(alpha = .95f), 13f, Offset(82f, 40f))
            drawCircle(Color(0xFF242A55), 12f, Offset(88f, 36f))
            drawLine(gold, Offset(82f, 48f), Offset(82f, 118f), 4f, StrokeCap.Round)
            drawLine(gold, Offset(58f, 65f), Offset(106f, 65f), 4f, StrokeCap.Round)
            drawLine(gold, Offset(58f, 65f), Offset(58f, 48f), 4f, StrokeCap.Round)
            drawLine(gold, Offset(106f, 65f), Offset(106f, 48f), 4f, StrokeCap.Round)
            drawPath(path { moveTo(66f, 118f); lineTo(98f, 118f); lineTo(106f, 132f); lineTo(58f, 132f); close() }, accent)
        }
        Festival.Holi -> {
            listOf(Triple(53f, 48f, rose), Triple(108f, 43f, blue), Triple(61f, 93f, Color(0xFFFFD36B)), Triple(110f, 100f, teal), Triple(82f, 69f, Color(0xFFCE8CFF))).forEach { (x, y, c) ->
                drawCircle(c.copy(alpha = .78f), 12f, Offset(x, y))
                drawCircle(Color.White.copy(alpha = .24f), 4f, Offset(x - 3f, y - 4f))
            }
            drawRoundRect(Color(0xFFFFC6E2), Offset(44f, 105f), Size(72f, 12f), CornerRadius(6f))
            drawRoundRect(Color(0xFFFF8FB8), Offset(72f, 101f), Size(16f, 20f), CornerRadius(4f))
        }
        Festival.EidUlFitr, Festival.EidUlAdha, Festival.EidEMilad, Festival.Muharram -> {
            drawCircle(gold, 28f, Offset(78f, 58f))
            drawCircle(Color(0xFF20213B), 25f, Offset(91f, 49f))
            sparkle(105f, 35f, 7f, light)
            drawRect(gold.copy(alpha = .85f), Offset(47f, 94f), Size(70f, 31f))
            drawPath(path { moveTo(43f, 94f); lineTo(82f, 69f); lineTo(121f, 94f); close() }, teal.copy(alpha = .9f))
            drawRect(Color(0xFF163B34), Offset(75f, 104f), Size(14f, 21f))
            drawCircle(gold, 4f, Offset(82f, 75f))
            drawPath(path { moveTo(58f, 94f); lineTo(58f, 79f); quadraticBezierTo(65f, 66f, 72f, 79f); lineTo(72f, 94f); close() }, gold.copy(alpha = .9f))
            drawPath(path { moveTo(92f, 94f); lineTo(92f, 79f); quadraticBezierTo(99f, 66f, 106f, 79f); lineTo(106f, 94f); close() }, gold.copy(alpha = .9f))
        }
        Festival.RamNavami, Festival.Dussehra -> {
            drawArc(gold, 215f, 250f, false, Offset(39f, 22f), Size(82f, 104f), style = Stroke(4f, cap = StrokeCap.Round))
            drawLine(gold, Offset(58f, 37f), Offset(106f, 112f), 2.5f, StrokeCap.Round)
            drawPath(path { moveTo(106f, 112f); lineTo(101f, 101f); lineTo(113f, 106f); close() }, light)
            drawCircle(accent.copy(alpha = .35f), 18f, Offset(82f, 72f))
            if (festival == Festival.Dussehra) {
                drawPath(path { moveTo(82f, 25f); cubicTo(61f, 47f, 70f, 59f, 82f, 64f); cubicTo(95f, 54f, 102f, 42f, 82f, 25f); close() }, accent)
            }
        }
        Festival.MahavirJayanti, Festival.BuddhaPurnima -> {
            drawCircle(Color(0xFFFFD27A).copy(alpha = .3f), 25f, Offset(82f, 52f))
            drawCircle(gold, 16f, Offset(82f, 48f), style = Stroke(1.8f))
            drawCircle(light, 7f, Offset(82f, 48f))
            val lotus = if (festival == Festival.BuddhaPurnima) Color(0xFFFFC66D) else rose
            for (i in -2..2) {
                val x = 82f + i * 12f
                drawOval(lotus.copy(alpha = if (i == 0) .95f else .72f), Offset(x - 8f, 81f + kotlin.math.abs(i) * 3f), Size(16f, 31f))
            }
            drawOval(teal, Offset(49f, 108f), Size(66f, 15f))
            drawLine(gold, Offset(48f, 126f), Offset(116f, 126f), 2f)
        }
        Festival.GoodFriday -> {
            drawPath(path { moveTo(73f, 31f); lineTo(91f, 31f); lineTo(91f, 61f); lineTo(116f, 61f); lineTo(116f, 78f); lineTo(91f, 78f); lineTo(91f, 122f); lineTo(73f, 122f); lineTo(73f, 78f); lineTo(48f, 78f); lineTo(48f, 61f); lineTo(73f, 61f); close() }, gold)
            drawCircle(Color.White.copy(alpha = .12f), 46f, Offset(82f, 76f), style = Stroke(1f))
        }
        Festival.RathYatra -> {
            drawPath(path { moveTo(42f, 55f); lineTo(82f, 27f); lineTo(122f, 55f); close() }, accent)
            drawRect(Color(0xFFFFD27A), Offset(48f, 55f), Size(68f, 42f))
            drawRect(Color(0xFF9A3329), Offset(56f, 64f), Size(52f, 33f))
            drawCircle(gold, 11f, Offset(60f, 108f), style = Stroke(4f))
            drawCircle(gold, 11f, Offset(104f, 108f), style = Stroke(4f))
            drawLine(gold, Offset(82f, 29f), Offset(82f, 13f), 2f)
            sparkle(82f, 12f, 6f, light)
        }
        Festival.RakshaBandhan -> {
            drawCircle(Color(0xFFFFC2D5).copy(alpha = .3f), 39f, Offset(82f, 72f))
            drawCircle(gold, 27f, Offset(82f, 72f), style = Stroke(5f))
            drawCircle(rose, 17f, Offset(82f, 72f))
            drawCircle(gold, 8f, Offset(82f, 72f))
            for (i in 0 until 8) {
                val a = i * (Math.PI / 4.0)
                drawCircle(light, 3f, Offset(82f + (22 * kotlin.math.cos(a)).toFloat(), 72f + (22 * kotlin.math.sin(a)).toFloat()))
            }
            drawPath(path { moveTo(61f, 94f); lineTo(42f, 123f); lineTo(69f, 111f); close() }, rose)
            drawPath(path { moveTo(103f, 94f); lineTo(122f, 123f); lineTo(95f, 111f); close() }, rose)
        }
        Festival.KrishnaJanmashtami -> {
            drawLine(gold, Offset(45f, 91f), Offset(118f, 68f), 5f, StrokeCap.Round)
            drawCircle(rose, 4f, Offset(49f, 90f)); drawCircle(rose, 4f, Offset(114f, 69f))
            drawPath(path { moveTo(82f, 57f); cubicTo(54f, 33f, 65f, 20f, 82f, 35f); cubicTo(102f, 14f, 111f, 38f, 82f, 57f); close() }, teal)
            drawLine(gold, Offset(82f, 57f), Offset(82f, 108f), 3f)
            drawCircle(Color(0xFF75C5FF), 17f, Offset(82f, 113f))
            drawCircle(Color(0xFF243F8B), 13f, Offset(82f, 113f))
            drawCircle(gold, 3f, Offset(77f, 110f)); drawCircle(gold, 3f, Offset(87f, 110f))
        }
        Festival.GaneshChaturthi -> {
            // Stylised elephant-headed silhouette, intentionally symbolic rather than photorealistic.
            drawCircle(Color(0xFFFFB56D), 25f, Offset(82f, 60f))
            drawOval(Color(0xFFFFC987), Offset(45f, 42f), Size(27f, 43f))
            drawOval(Color(0xFFFFC987), Offset(92f, 42f), Size(27f, 43f))
            drawCircle(Color(0xFF6B2A10), 4f, Offset(74f, 58f)); drawCircle(Color(0xFF6B2A10), 4f, Offset(90f, 58f))
            drawPath(path { moveTo(82f, 62f); cubicTo(99f, 76f, 91f, 94f, 79f, 90f); cubicTo(70f, 86f, 80f, 80f, 82f, 84f); close() }, Color(0xFFFFA05C))
            drawPath(path { moveTo(67f, 32f); lineTo(82f, 13f); lineTo(97f, 32f); close() }, gold)
            drawCircle(rose, 4f, Offset(82f, 41f))
            drawPath(path { moveTo(54f, 103f); quadraticBezierTo(82f, 88f, 110f, 103f); lineTo(118f, 126f); lineTo(46f, 126f); close() }, Color(0xFFDA8A42))
        }
        Festival.GandhiJayanti -> {
            drawCircle(gold.copy(alpha = .16f), 42f, Offset(82f, 69f))
            drawCircle(gold, 22f, Offset(70f, 67f), style = Stroke(4f))
            drawCircle(gold, 22f, Offset(98f, 67f), style = Stroke(4f))
            drawLine(gold, Offset(88f, 67f), Offset(80f, 67f), 4f)
            drawLine(gold, Offset(61f, 88f), Offset(102f, 88f), 3f)
            drawPath(path { moveTo(56f, 100f); quadraticBezierTo(82f, 119f, 108f, 100f); lineTo(104f, 125f); lineTo(60f, 125f); close() }, Color(0xFFE8D9B8))
        }
        Festival.ChhathPuja -> {
            drawCircle(Color(0xFFFFB65C), 22f, Offset(82f, 51f))
            drawCircle(Color(0xFF52251C), 20f, Offset(91f, 43f))
            drawLine(Color(0xFFFFB66B), Offset(30f, 91f), Offset(134f, 91f), 2f)
            drawPath(path { moveTo(28f, 103f); quadraticBezierTo(54f, 92f, 82f, 103f); quadraticBezierTo(108f, 114f, 136f, 103f); lineTo(136f, 119f); quadraticBezierTo(82f, 132f, 28f, 119f); close() }, blue.copy(alpha = .8f))
            drawLine(gold, Offset(52f, 130f), Offset(112f, 130f), 2f)
        }
        Festival.GuruNanakJayanti -> {
            drawCircle(gold.copy(alpha = .24f), 34f, Offset(82f, 63f))
            drawCircle(gold, 25f, Offset(82f, 63f), style = Stroke(2f))
            drawPath(path { moveTo(82f, 35f); cubicTo(68f, 45f, 68f, 53f, 82f, 58f); cubicTo(96f, 53f, 96f, 45f, 82f, 35f); close() }, light)
            drawPath(path { moveTo(53f, 88f); quadraticBezierTo(82f, 68f, 111f, 88f); lineTo(101f, 108f); lineTo(63f, 108f); close() }, teal)
            drawLine(gold, Offset(52f, 116f), Offset(112f, 116f), 2f)
        }
        else -> gift()
    }
}

private fun path(build: Path.() -> Unit) = Path().apply(build)

private fun DrawScope.sparkle(x: Float, y: Float, r: Float, color: Color) {
    drawPath(
        path {
            moveTo(x, y - r); lineTo(x + r / 4, y - r / 4); lineTo(x + r, y); lineTo(x + r / 4, y + r / 4)
            lineTo(x, y + r); lineTo(x - r / 4, y + r / 4); lineTo(x - r, y); lineTo(x - r / 4, y - r / 4); close()
        },
        color,
    )
}

private fun DrawScope.heart(x: Float, y: Float, s: Float, color: Color) {
    translate(x, y) {
        scale(s, s, pivot = Offset.Zero) {
            drawPath(
                path {
                    moveTo(0f, 0f); cubicTo(-6f, -8f, -18f, -2f, -10f, 8f); lineTo(0f, 18f); lineTo(10f, 8f); cubicTo(18f, -2f, 6f, -8f, 0f, 0f); close()
                },
                color,
            )
        }
    }
}

/** Durga: halo, crown, ten arms each ending in a small mark, a flowing robe and a lotus. */
private fun DrawScope.durga() {
    val gold = Brush.verticalGradient(listOf(Color(0xFFFFE3A0), Color(0xFFD98A3D)), startY = 0f, endY = 140f)
    drawCircle(Color(0xFFFFD68A).copy(alpha = .45f), 46f, Offset(80f, 50f), style = Stroke(1.5f))
    drawCircle(Color(0xFFFFB347).copy(alpha = .12f), 38f, Offset(80f, 50f))
    val arms = listOf(
        floatArrayOf(72f, 66f, 34f, 34f), floatArrayOf(72f, 70f, 24f, 54f), floatArrayOf(72f, 74f, 26f, 78f),
        floatArrayOf(74f, 78f, 38f, 100f), floatArrayOf(74f, 62f, 48f, 16f),
        floatArrayOf(88f, 66f, 126f, 34f), floatArrayOf(88f, 70f, 136f, 54f), floatArrayOf(88f, 74f, 134f, 78f),
        floatArrayOf(86f, 78f, 122f, 100f), floatArrayOf(86f, 62f, 112f, 16f),
    )
    arms.forEach { a ->
        drawLine(gold, Offset(a[0], a[1]), Offset(a[2], a[3]), strokeWidth = 2.2f, cap = StrokeCap.Round)
        drawCircle(Color(0xFFFFE3A0), 3.5f, Offset(a[2], a[3]))
    }
    drawPath(path { moveTo(66f, 66f); quadraticBezierTo(80f, 58f, 94f, 66f); lineTo(106f, 132f); lineTo(54f, 132f); close() }, gold, alpha = .9f)
    drawCircle(Color(0xFFFFE3A0), 11f, Offset(80f, 46f))
    drawPath(
        path { moveTo(67f, 40f); lineTo(70f, 22f); lineTo(76f, 31f); lineTo(80f, 18f); lineTo(84f, 31f); lineTo(90f, 22f); lineTo(93f, 40f); close() },
        Color(0xFFFFD27A),
    )
    val lotus = Color(0xFFFF8FA8)
    rotate(-18f, Offset(60f, 134f)) { drawOval(lotus, Offset(48f, 129f), Size(24f, 10f)) }
    rotate(18f, Offset(100f, 134f)) { drawOval(lotus, Offset(88f, 129f), Size(24f, 10f)) }
    drawOval(lotus, Offset(70f, 125f), Size(20f, 12f))
}

private fun DrawScope.diya(x: Float, y: Float, s: Float) {
    translate(x, y) {
        scale(s, s, pivot = Offset.Zero) {
            drawPath(path { moveTo(-18f, 0f); quadraticBezierTo(0f, 22f, 18f, 0f); close() }, Color(0xFFE8943A))
            drawPath(
                path { moveTo(0f, -3f); cubicTo(-9f, -15f, -3f, -26f, 0f, -36f); cubicTo(3f, -26f, 9f, -15f, 0f, -3f); close() },
                Color(0xFFFFD36B),
            )
        }
    }
}

/** Diwali: three lit diyas inside a glowing, dotted ring, with sparkles. */
private fun DrawScope.diwali() {
    drawCircle(Color(0xFFFFB347).copy(alpha = .14f), 52f, Offset(80f, 84f))
    drawCircle(
        Color(0xFFFFD68A).copy(alpha = .4f), 34f, Offset(80f, 84f),
        style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f))),
    )
    diya(80f, 70f, 1.2f); diya(40f, 104f, .9f); diya(120f, 104f, .9f)
    val spark = Color(0xFFFFE9B0)
    sparkle(30f, 30f, 8f, spark); sparkle(128f, 26f, 6f, spark); sparkle(112f, 60f, 4f, spark)
}

/** Christmas: a decorated tree under a star, with snow. */
private fun DrawScope.christmas() {
    drawCircle(Color.White.copy(alpha = .05f), 54f, Offset(80f, 76f))
    drawPath(path { moveTo(80f, 14f); lineTo(106f, 54f); lineTo(54f, 54f); close() }, Color(0xFF46C98A))
    drawPath(path { moveTo(80f, 36f); lineTo(114f, 82f); lineTo(46f, 82f); close() }, Color(0xFF37B27A))
    drawPath(path { moveTo(80f, 60f); lineTo(122f, 112f); lineTo(38f, 112f); close() }, Color(0xFF2A9A68))
    drawRect(Color(0xFFC98B5A), Offset(74f, 112f), Size(12f, 12f))
    sparkle(80f, 10f, 9f, Color(0xFFFFD27A))
    listOf(70f to 70f, 94f to 92f, 62f to 100f).forEach { (x, y) -> drawCircle(Color(0xFFFF8A8A), 4f, Offset(x, y)) }
    listOf(92f to 58f, 80f to 84f).forEach { (x, y) -> drawCircle(Color(0xFFFFD27A), 3.5f, Offset(x, y)) }
    listOf(Triple(22f, 30f, 2.5f), Triple(136f, 44f, 2f), Triple(26f, 90f, 2f), Triple(140f, 100f, 2.5f), Triple(118f, 14f, 2f))
        .forEach { (x, y, r) -> drawCircle(Color.White.copy(alpha = .85f), r, Offset(x, y)) }
}

/** Birthday: three balloons on strings, with confetti. */
private fun DrawScope.birthday() {
    val string = Color.White.copy(alpha = .6f)
    listOf(Offset(50f, 66f) to Offset(56f, 96f), Offset(80f, 57f) to Offset(82f, 90f), Offset(112f, 66f) to Offset(104f, 96f)).forEach { (from, c) ->
        drawPath(path { moveTo(from.x, from.y); quadraticBezierTo(c.x, c.y, 80f, 124f) }, string, style = Stroke(1.2f))
    }
    drawOval(Color(0xFFFF8FB8), Offset(33f, 27f), Size(34f, 42f))
    drawOval(Color(0xFF8FD0FF), Offset(63f, 15f), Size(34f, 42f))
    drawOval(Color(0xFFFFD36B), Offset(95f, 27f), Size(34f, 42f))
    val shine = Color.White.copy(alpha = .35f)
    drawOval(shine, Offset(40f, 33f), Size(8f, 14f)); drawOval(shine, Offset(70f, 21f), Size(8f, 14f)); drawOval(shine, Offset(102f, 33f), Size(8f, 14f))
    listOf(Triple(17f, 21f, 30f), Triple(143f, 27f, -30f), Triple(21f, 101f, 50f), Triple(141f, 93f, -50f)).forEachIndexed { i, (x, y, deg) ->
        val c = listOf(Color(0xFFFFD36B), Color(0xFFFF8FB8), Color(0xFF8FD0FF), Color(0xFFFFD36B))[i]
        rotate(deg, Offset(x, y)) { drawRect(c, Offset(x - 3f, y - 1.5f), Size(6f, 3f)) }
    }
    drawCircle(Color(0xFFFF8FB8), 2.5f, Offset(130f, 12f)); drawCircle(Color(0xFFFFD36B), 2.5f, Offset(24f, 66f))
}

/** Anniversary: two interlocked rings under a diamond, with hearts. */
private fun DrawScope.anniversary() {
    drawCircle(Color(0xFFFFB3D1).copy(alpha = .10f), 50f, Offset(80f, 70f))
    drawCircle(Color(0xFFFFD27A), 26f, Offset(64f, 76f), style = Stroke(5f))
    drawCircle(Color(0xFFF2B35E), 26f, Offset(96f, 76f), style = Stroke(5f))
    drawPath(path { moveTo(96f, 44f); lineTo(104f, 36f); lineTo(110f, 44f); lineTo(104f, 54f); close() }, Color.White.copy(alpha = .9f))
    heart(30f, 28f, .9f, Color(0xFFFF8FB8)); heart(134f, 52f, .7f, Color(0xFFFF8FB8)); heart(126f, 112f, .9f, Color(0xFFFF8FB8))
    sparkle(26f, 96f, 6f, Color(0xFFFFE9B0)); sparkle(106f, 14f, 5f, Color(0xFFFFE9B0))
}

/** Any other day: a wrapped gift with a bow, with sparkles. */
private fun DrawScope.gift() {
    drawCircle(Color.White.copy(alpha = .06f), 50f, Offset(80f, 78f))
    drawRoundRect(Color(0xFF2FC9B8), Offset(46f, 72f), Size(68f, 54f), CornerRadius(4f))
    drawRoundRect(Color(0xFF5EE0D0), Offset(40f, 58f), Size(80f, 18f), CornerRadius(4f))
    drawRect(Color(0xFFFFD27A), Offset(74f, 58f), Size(12f, 68f))
    val bow = Stroke(3.2f)
    rotate(-28f, Offset(68f, 48f)) { drawOval(Color(0xFFFFD27A), Offset(52f, 40f), Size(32f, 17f), style = bow) }
    rotate(28f, Offset(92f, 48f)) { drawOval(Color(0xFFFFD27A), Offset(76f, 40f), Size(32f, 17f), style = bow) }
    drawCircle(Color(0xFFFFD27A), 5f, Offset(80f, 52f))
    val spark = Color(0xFFFFE9B0)
    sparkle(26f, 40f, 8f, spark); sparkle(134f, 34f, 6f, spark); sparkle(136f, 100f, 5f, spark); sparkle(24f, 104f, 4f, spark)
    drawCircle(Color(0xFFFF8FB8), 2.5f, Offset(18f, 74f)); drawCircle(Color(0xFF8FD0FF), 2.5f, Offset(144f, 66f))
}

/** Birthday, second design: a cake with three lit candles. Drawn on a 160 x 160 grid and fitted into the 160 x 140 one. */
private fun DrawScope.birthdayCake() = scale(.875f, .875f, pivot = Offset(80f, 0f)) {
    drawOval(Color(0x40000000), Offset(16f, 131f), Size(128f, 18f))
    drawRoundRect(Color(0xFFFF8FA8), Offset(26f, 100f), Size(108f, 38f), CornerRadius(10f))
    drawRoundRect(Color(0xFFFFD0A6), Offset(40f, 72f), Size(80f, 32f), CornerRadius(9f))
    drawRoundRect(Color(0xFFFFF0D9), Offset(54f, 48f), Size(52f, 28f), CornerRadius(8f))
    drawPath(path { moveTo(40f, 82f); quadraticBezierTo(50f, 92f, 60f, 82f); quadraticBezierTo(70f, 92f, 80f, 82f); quadraticBezierTo(90f, 92f, 100f, 82f); quadraticBezierTo(110f, 92f, 120f, 82f) }, Color.White.copy(alpha = .8f), style = Stroke(3f))
    drawRoundRect(Color(0xFF8ECBFF), Offset(62f, 30f), Size(5f, 20f), CornerRadius(2f))
    drawRoundRect(Color(0xFFFFD36B), Offset(78f, 26f), Size(5f, 24f), CornerRadius(2f))
    drawRoundRect(Color(0xFFC9A6FF), Offset(94f, 30f), Size(5f, 20f), CornerRadius(2f))
    val flame = Color(0xFFFFD36B)
    drawOval(flame, Offset(60.5f, 17f), Size(8f, 14f)); drawOval(flame, Offset(76.5f, 13f), Size(8f, 14f)); drawOval(flame, Offset(92.5f, 17f), Size(8f, 14f))
    val dot = Color.White.copy(alpha = .7f)
    drawCircle(dot, 3f, Offset(40f, 118f)); drawCircle(dot, 3f, Offset(70f, 124f)); drawCircle(dot, 3f, Offset(104f, 116f))
    sparkle(130f, 44f, 5f, Color(0xFFFFE9B8)); sparkle(24f, 62f, 4f, Color(0xFFFFE9B8))
}

/** Anniversary, second design: two champagne glasses clinking. */
private fun DrawScope.anniversaryFlutes() = scale(.875f, .875f, pivot = Offset(80f, 0f)) {
    drawCircle(Color.White.copy(alpha = .06f), 56f, Offset(80f, 70f))
    fun glass(x: Float, y: Float) {
        drawPath(path { moveTo(x - 12f, y - 92f); lineTo(x + 12f, y - 92f); lineTo(x + 9f, y - 34f); quadraticBezierTo(x, y - 26f, x - 9f, y - 34f); close() }, Color(0xE6FFE9B8))
        drawPath(path { moveTo(x - 10f, y - 70f); lineTo(x + 10f, y - 70f); lineTo(x + 8f, y - 34f); quadraticBezierTo(x, y - 28f, x - 8f, y - 34f); close() }, Color(0xFFF6C76B))
        drawRect(Color(0xFFFFE9B8), Offset(x - 2f, y - 34f), Size(4f, 30f))
        drawOval(Color(0xFFFFE9B8), Offset(x - 13f, y - 7f), Size(26f, 8f))
    }
    rotate(-16f, Offset(58f, 128f)) { glass(58f, 128f) }
    rotate(16f, Offset(102f, 128f)) { glass(102f, 128f) }
    drawCircle(Color(0xFFFFE9B8), 3f, Offset(74f, 30f)); drawCircle(Color.White, 2f, Offset(88f, 20f)); drawCircle(Color(0xFFFFE9B8), 2f, Offset(82f, 40f))
    sparkle(80f, 14f, 8f, Color(0xFFFFF4CF)); sparkle(132f, 72f, 5f, Color(0xFFFFE9B8))
}

/** Other day, second design: a calendar sheet with a star. */
private fun DrawScope.customCalendarStar() = scale(.875f, .875f, pivot = Offset(80f, 0f)) {
    drawOval(Color(0x40000000), Offset(28f, 137f), Size(104f, 14f))
    drawRoundRect(Color(0xFFFFF3D6), Offset(34f, 34f), Size(92f, 104f), CornerRadius(16f))
    drawRoundRect(Color(0xFFFF9F43), Offset(34f, 34f), Size(92f, 30f), CornerRadius(16f))
    drawRect(Color(0xFFFF9F43), Offset(34f, 48f), Size(92f, 16f))
    drawRoundRect(Color(0xFFFFE0B0), Offset(56f, 24f), Size(7f, 22f), CornerRadius(3f))
    drawRoundRect(Color(0xFFFFE0B0), Offset(97f, 24f), Size(7f, 22f), CornerRadius(3f))
    drawPath(path { moveTo(80f, 78f); lineTo(89f, 97f); lineTo(110f, 100f); lineTo(95f, 115f); lineTo(99f, 136f); lineTo(80f, 126f); lineTo(61f, 136f); lineTo(65f, 115f); lineTo(50f, 100f); lineTo(71f, 97f); close() }, Color(0xFFFF9F43))
    sparkle(134f, 40f, 7f, Color(0xFFFFF4CF)); sparkle(22f, 76f, 5f, Color(0xFFFFE9B8))
}
