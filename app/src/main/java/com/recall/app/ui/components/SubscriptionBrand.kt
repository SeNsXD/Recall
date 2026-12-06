package com.recall.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The little picture drawn on a brand's tile. Drawn in code, so no logo files are bundled with the app. */
internal enum class BrandMark { Spotify, YouTube, Netflix, Star, GoogleOne, GooglePlay, Letter }

private val Charcoal = Color(0xFF14171D)

/** The real four-colour Google "G" (48 x 48 grid), parsed once. Replaces the old hand-drawn arcs, which looked off. */
private val GoogleG: List<Pair<Color, Path>> by lazy {
    listOf(
        Color(0xFFEA4335) to "M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z",
        Color(0xFF4285F4) to "M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z",
        Color(0xFFFBBC05) to "M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z",
        Color(0xFF34A853) to "M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z",
    ).map { (color, data) -> color to PathParser().parsePathString(data).toPath() }
}

/**
 * A popular service's colours and icon. [accent] and [deep] are the brand's own colours; the card gradient
 * ([top] to [bottom]) mixes them well into the app's dark charcoal so it hints at the brand without shouting.
 */
internal class SubscriptionBrand(val accent: Color, deep: Color, val mark: BrandMark, val letter: String = "") {
    val top: Color = lerp(accent, Charcoal, .55f)
    val bottom: Color = lerp(deep, Charcoal, .35f)
}

private val brands: List<Pair<List<String>, SubscriptionBrand>> = listOf(
    listOf("spotify") to SubscriptionBrand(Color(0xFF179A47), Color(0xFF0A3D22), BrandMark.Spotify),
    listOf("youtube", "yt premium") to SubscriptionBrand(Color(0xFFE62117), Color(0xFF4F0909), BrandMark.YouTube),
    listOf("netflix") to SubscriptionBrand(Color(0xFFE50914), Color(0xFF1A0507), BrandMark.Netflix),
    listOf("hotstar", "jiocinema") to SubscriptionBrand(Color(0xFF2B3FD1), Color(0xFF0B1033), BrandMark.Star),
    listOf("prime video", "amazon prime", "prime") to SubscriptionBrand(Color(0xFF0597C9), Color(0xFF0A2533), BrandMark.Letter, "P"),
    listOf("apple music", "apple tv", "icloud") to SubscriptionBrand(Color(0xFFFA2D48), Color(0xFF45091A), BrandMark.Letter, "A"),
    listOf("chatgpt", "openai") to SubscriptionBrand(Color(0xFF10A37F), Color(0xFF063D31), BrandMark.Letter, "G"),
    listOf("claude") to SubscriptionBrand(Color(0xFFD97757), Color(0xFF5A2A1C), BrandMark.Letter, "C"),
    listOf("canva") to SubscriptionBrand(Color(0xFF00A6B0), Color(0xFF5B34C4), BrandMark.Letter, "C"),
    listOf("google one") to SubscriptionBrand(Color(0xFF4285F4), Color(0xFF1A2F6B), BrandMark.GoogleOne),
    listOf("google play") to SubscriptionBrand(Color(0xFF4285F4), Color(0xFF1A2F6B), BrandMark.GooglePlay),
    listOf("linkedin") to SubscriptionBrand(Color(0xFF0A66C2), Color(0xFF06274A), BrandMark.Letter, "in"),
    listOf("zee5") to SubscriptionBrand(Color(0xFF7B2CBF), Color(0xFF2A0A4A), BrandMark.Letter, "Z"),
    listOf("sonyliv", "sony liv") to SubscriptionBrand(Color(0xFF2A2A3A), Color(0xFF000000), BrandMark.Letter, "S"),
    listOf("notion") to SubscriptionBrand(Color(0xFF3A3A3A), Color(0xFF111111), BrandMark.Letter, "N"),
)

/** The brand for a subscription's title ("Spotify Premium" -> Spotify), or null for anything not in the list. */
internal fun brandFor(title: String): SubscriptionBrand? {
    val t = title.lowercase()
    return brands.firstOrNull { (keys, _) -> keys.any { it in t } }?.second
}

/** A white tile carrying the brand's mark, or the plain renew icon when the service isn't a known one. */
@Composable
internal fun SubscriptionIcon(brand: SubscriptionBrand?, tile: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(tile * 0.3f)
    if (brand == null) {
        Box(modifier.size(tile).background(Color.White.copy(alpha = .18f), shape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Autorenew, null, tint = Color.White, modifier = Modifier.size(tile * 0.55f))
        }
        return
    }
    val inner = tile * 0.64f
    Box(modifier.size(tile).background(Color.White, shape), contentAlignment = Alignment.Center) {
        when (brand.mark) {
            BrandMark.Spotify -> Canvas(Modifier.size(inner)) {
                val w = size.width
                drawCircle(Color(0xFF1DB954))
                val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
                fun arc(x1: Float, y1: Float, cx: Float, cy: Float, x2: Float, y2: Float) {
                    val p = Path().apply { moveTo(w * x1, w * y1); quadraticBezierTo(w * cx, w * cy, w * x2, w * y2) }
                    drawPath(p, Color.Black, style = stroke)
                }
                arc(0.23f, 0.38f, 0.52f, 0.28f, 0.79f, 0.43f)
                arc(0.27f, 0.54f, 0.51f, 0.46f, 0.73f, 0.58f)
                arc(0.31f, 0.69f, 0.50f, 0.63f, 0.68f, 0.72f)
            }
            BrandMark.YouTube -> Canvas(Modifier.size(inner)) {
                val w = size.width
                drawRoundRect(
                    Color(0xFFFF0000), topLeft = Offset(0f, w * 0.14f), size = Size(w, w * 0.72f),
                    cornerRadius = CornerRadius(w * 0.22f, w * 0.22f),
                )
                val play = Path().apply {
                    moveTo(w * 0.40f, w * 0.34f); lineTo(w * 0.40f, w * 0.66f); lineTo(w * 0.67f, w * 0.50f); close()
                }
                drawPath(play, Color.White)
            }
            BrandMark.Netflix -> Text("N", color = Color(0xFFE50914), fontSize = (tile.value * 0.66f).sp, fontWeight = FontWeight.Black)
            BrandMark.Star -> Icon(Icons.Filled.Star, null, tint = brand.accent, modifier = Modifier.size(tile * 0.66f))
            BrandMark.GoogleOne -> Canvas(Modifier.size(inner)) {
                withTransform({ scale(size.width / 48f, size.height / 48f, pivot = Offset.Zero) }) {
                    GoogleG.forEach { (color, path) -> drawPath(path, color) }
                }
            }
            BrandMark.GooglePlay -> Canvas(Modifier.size(inner)) {
                val w = size.width
                fun triangle(color: Color, first: Offset, second: Offset, third: Offset) {
                    val path = Path().apply {
                        moveTo(first.x, first.y)
                        lineTo(second.x, second.y)
                        lineTo(third.x, third.y)
                        close()
                    }
                    drawPath(path, color)
                }
                val leftTop = Offset(w * .12f, w * .08f)
                val leftBottom = Offset(w * .12f, w * .92f)
                val center = Offset(w * .43f, w * .50f)
                val upperSplit = Offset(w * .68f, w * .37f)
                val lowerSplit = Offset(w * .68f, w * .63f)
                val tip = Offset(w * .94f, w * .50f)
                triangle(Color(0xFF34A853), leftTop, upperSplit, center)
                triangle(Color(0xFF4285F4), upperSplit, tip, center)
                triangle(Color(0xFFFBBC05), center, tip, lowerSplit)
                triangle(Color(0xFFEA4335), center, lowerSplit, leftBottom)
            }
            BrandMark.Letter -> Text(brand.letter, color = brand.accent, fontSize = (tile.value * 0.5f).sp, fontWeight = FontWeight.Black)
        }
    }
}