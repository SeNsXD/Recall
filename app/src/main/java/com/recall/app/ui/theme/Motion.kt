package com.recall.app.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/**
 * Material 3 Expressive spring physics tokens.
 * Spatial springs carry subtle expressive overshoot for layout/movement/morphing;
 * effects springs stay critically damped (zero overshoot) for colors and opacity.
 */
object RecallMotion {
    const val SPATIAL_DEFAULT_DAMPING = 0.80f
    const val SPATIAL_DEFAULT_STIFFNESS = 380f

    const val SPATIAL_BOUNCY_DAMPING = 0.65f
    const val SPATIAL_BOUNCY_STIFFNESS = 450f

    const val SPATIAL_FAST_DAMPING = 0.85f
    const val SPATIAL_FAST_STIFFNESS = 700f

    const val EFFECTS_DAMPING = 1.0f
    const val EFFECTS_STIFFNESS = 500f

    fun <T> spatialDefault(): SpringSpec<T> = spring(
        dampingRatio = SPATIAL_DEFAULT_DAMPING,
        stiffness = SPATIAL_DEFAULT_STIFFNESS,
    )

    fun <T> spatialBouncy(): SpringSpec<T> = spring(
        dampingRatio = SPATIAL_BOUNCY_DAMPING,
        stiffness = SPATIAL_BOUNCY_STIFFNESS,
    )

    fun <T> spatialFast(): SpringSpec<T> = spring(
        dampingRatio = SPATIAL_FAST_DAMPING,
        stiffness = SPATIAL_FAST_STIFFNESS,
    )

    fun <T> effects(): SpringSpec<T> = spring(
        dampingRatio = EFFECTS_DAMPING,
        stiffness = EFFECTS_STIFFNESS,
    )

    val SpatialDefaultFloat: SpringSpec<Float> = spatialDefault()
    val SpatialBouncyFloat: SpringSpec<Float> = spatialBouncy()
    val SpatialFastFloat: SpringSpec<Float> = spatialFast()
    val SpatialDefaultDp: SpringSpec<Dp> = spatialDefault()
    val SpatialBouncyDp: SpringSpec<Dp> = spatialBouncy()
    val SpatialFastDp: SpringSpec<Dp> = spatialFast()
    val SpatialDefaultOffset: SpringSpec<IntOffset> = spatialDefault()
    val EffectsColor: SpringSpec<Color> = effects()
    val EffectsFloat: SpringSpec<Float> = effects()
}
