package com.recall.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Compare actual contrast against an opaque, composited background. */
fun contrastRatio(foreground: Color, background: Color): Float {
    val opaque = background.compositeOver(RecallBackground)
    val a = foreground.compositeOver(opaque).luminance()
    val b = opaque.luminance()
    return (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
}

fun contentColorForBackground(background: Color): Color {
    val light = RecallTextPrimary
    val dark = Color(0xFF10151E)
    val soft = if (contrastRatio(light, background) >= contrastRatio(dark, background)) light else dark
    if (contrastRatio(soft, background) >= 4.5f) return soft
    // Rare mid-tone backgrounds may require a stronger endpoint to meet normal-text contrast.
    return if (contrastRatio(Color.White, background) >= contrastRatio(Color.Black, background)) Color.White else Color.Black
}

/** Preserve a chosen ink/accent when readable; otherwise select the stronger foreground. */
fun readableContentColor(background: Color, preferred: Color, minimum: Float = 4.5f): Color =
    if (contrastRatio(preferred, background) >= minimum) preferred else contentColorForBackground(background)

/** Lighten an accent only as much as needed for readable text, keeping its hue instead of falling back to white. */
fun readableAccentColor(background: Color, preferred: Color, minimum: Float = 4.5f): Color {
    if (contrastRatio(preferred, background) >= minimum) return preferred
    var low = 0f
    var high = 1f
    repeat(14) {
        val middle = (low + high) / 2f
        if (contrastRatio(lerp(preferred, Color.White, middle), background) >= minimum) high = middle
        else low = middle
    }
    return lerp(preferred, Color.White, high)
}

/** Gradient papers need ink that remains readable at both ends, including alpha compositing. */
fun readableContentColor(backgrounds: List<Color>, preferred: Color, minimum: Float = 4.5f): Color {
    if (backgrounds.all { contrastRatio(preferred, it) >= minimum }) return preferred
    val candidates = listOf(RecallTextPrimary, Color(0xFF10151E), Color.White, Color.Black)
    return candidates.firstOrNull { candidate -> backgrounds.all { contrastRatio(candidate, it) >= minimum } }
        ?: candidates.maxBy { candidate -> backgrounds.minOf { contrastRatio(candidate, it) } }
}
