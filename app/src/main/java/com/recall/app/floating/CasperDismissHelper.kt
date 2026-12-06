package com.recall.app.floating

/**
 * Gesture and layout helper for Casper's floating companion and minimized states.
 */
object CasperDismissHelper {

    /**
     * Determines whether the companion position falls inside one of the four corner dismiss zones.
     */
    fun isPositionInCorner(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        screenWidth: Int,
        screenHeight: Int,
        cornerZonePx: Int
    ): Boolean {
        if (screenWidth <= 0 || screenHeight <= 0 || cornerZonePx <= 0) return false
        val centerX = x + width / 2
        val centerY = y + height / 2

        val inTopLeft = centerX < cornerZonePx && centerY < cornerZonePx
        val inTopRight = centerX > (screenWidth - cornerZonePx) && centerY < cornerZonePx
        val inBottomLeft = centerX < cornerZonePx && centerY > (screenHeight - cornerZonePx)
        val inBottomRight = centerX > (screenWidth - cornerZonePx) && centerY > (screenHeight - cornerZonePx)

        return inTopLeft || inTopRight || inBottomLeft || inBottomRight
    }

    /**
     * Determines whether Casper is closer to the left edge or right edge of the screen.
     */
    fun isNearLeftEdge(x: Int, width: Int, screenWidth: Int): Boolean {
        val centerX = x + width / 2
        return centerX < screenWidth / 2
    }

    /**
     * Calculates the horizontal coordinate to snap Casper to the nearest screen edge.
     */
    fun calculateSnapX(
        x: Int,
        width: Int,
        screenWidth: Int,
        edgeMarginPx: Int
    ): Int {
        return if (isNearLeftEdge(x, width, screenWidth)) {
            edgeMarginPx
        } else {
            (screenWidth - width - edgeMarginPx).coerceAtLeast(0)
        }
    }

    /**
     * Calculates the horizontal coordinate for Casper in its minimized edge state.
     */
    fun calculateMinimizedX(
        screenWidth: Int,
        tabWidth: Int,
        isLeft: Boolean
    ): Int {
        return if (isLeft) 0 else (screenWidth - tabWidth).coerceAtLeast(0)
    }

    /**
     * Constrains the vertical position of Casper within safe screen bounds.
     */
    fun clampY(
        y: Int,
        height: Int,
        screenHeight: Int,
        topMarginPx: Int,
        bottomMarginPx: Int
    ): Int {
        val minY = topMarginPx
        val maxY = (screenHeight - height - bottomMarginPx).coerceAtLeast(minY)
        return y.coerceIn(minY, maxY)
    }
}
