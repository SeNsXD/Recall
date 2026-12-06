package com.recall.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush

/** Clean fallback brush for non-composable callers. */
val RecallAtmosphere = Brush.verticalGradient(listOf(RecallBackground, RecallBackground))

/**
 * Material 3 Expressive screen canvas: pure theme-driven [MaterialTheme.colorScheme.background]
 * instead of the legacy dark-only navy radial glow, adapting seamlessly to Light, Dark, and Dynamic Color.
 */
fun Modifier.recallAtmosphere(): Modifier = composed {
    background(MaterialTheme.colorScheme.background)
}

/**
 * Theme-aware opaque overlay panel background (replaces legacy dark-only aligned radial glow).
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.recallAtmosphereAligned(screenOrigin: Offset, screenSize: Size): Modifier = composed {
    background(MaterialTheme.colorScheme.background)
}

/**
 * Theme-aware pinned top bar surface so scrolled content never bleeds through.
 */
fun Modifier.recallTopGlow(): Modifier = composed {
    background(MaterialTheme.colorScheme.background)
}
