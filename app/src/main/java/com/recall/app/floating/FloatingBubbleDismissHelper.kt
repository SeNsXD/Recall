package com.recall.app.floating

/**
 * Backward compatibility wrapper delegating to [CasperDismissHelper].
 */
object FloatingBubbleDismissHelper {

    fun isPositionInCorner(
        x: Int,
        y: Int,
        bubbleWidth: Int,
        bubbleHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        cornerZonePx: Int
    ): Boolean = CasperDismissHelper.isPositionInCorner(
        x, y, bubbleWidth, bubbleHeight, screenWidth, screenHeight, cornerZonePx
    )

    fun calculateSnapX(
        x: Int,
        bubbleWidth: Int,
        screenWidth: Int,
        edgeMarginPx: Int
    ): Int = CasperDismissHelper.calculateSnapX(
        x, bubbleWidth, screenWidth, edgeMarginPx
    )

    fun clampY(
        y: Int,
        bubbleHeight: Int,
        screenHeight: Int,
        topMarginPx: Int,
        bottomMarginPx: Int
    ): Int = CasperDismissHelper.clampY(
        y, bubbleHeight, screenHeight, topMarginPx, bottomMarginPx
    )
}
