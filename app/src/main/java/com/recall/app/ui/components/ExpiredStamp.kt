package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val StampInk = Color(0xFFFF8A80)

/** A tilted "EXPIRED" rubber stamp for the empty right side of a warranty or ended subscription card. */
@Composable
internal fun ExpiredStamp(modifier: Modifier = Modifier, compact: Boolean = false) {
    val shape = RoundedCornerShape(6.dp)
    Text(
        "EXPIRED", color = StampInk, fontSize = if (compact) 10.sp else 13.sp, fontWeight = FontWeight.Bold,
        letterSpacing = if (compact) 1.sp else 2.sp, maxLines = 1, softWrap = false,
        modifier = modifier
            .graphicsLayer { rotationZ = -12f }
            .background(Color.Black.copy(alpha = .30f), shape)
            .border(2.dp, StampInk, shape)
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = if (compact) 2.dp else 3.dp),
    )
}
