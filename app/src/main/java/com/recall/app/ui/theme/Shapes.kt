package com.recall.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive shape system for Recall.
 * Uses generous corner radii (20dp–28dp) for containers and cards, full pills for chips/CTAs,
 * and segmented connected group shapes for grouped settings and lists.
 */
val RecallShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object RecallShapeTokens {
    val Pill: Shape = CircleShape
    val CardHero = RoundedCornerShape(28.dp)
    val CardLarge = RoundedCornerShape(24.dp)
    val CardMedium = RoundedCornerShape(20.dp)
    val Tile = RoundedCornerShape(20.dp)
    val Input = RoundedCornerShape(18.dp)
    val SheetTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val Dialog = RoundedCornerShape(28.dp)
    val FloatingDock = RoundedCornerShape(32.dp)
    val NavPill = RoundedCornerShape(24.dp)
    val IconSquircle = RoundedCornerShape(14.dp)

    /**
     * Expressive Material 3 segmented list item shape:
     * outer corners are generously rounded (24dp), inner shared corners stay crisp (6dp).
     */
    fun segmentedItem(
        index: Int,
        count: Int,
        outer: Dp = 24.dp,
        inner: Dp = 6.dp,
    ): RoundedCornerShape = when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}
