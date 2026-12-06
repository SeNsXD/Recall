package com.recall.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How tall the bottom action buttons are on the screen now. The app's snackbar is lifted by this much so it
 * appears above the buttons instead of covering them. 0 when the screen has no bottom buttons.
 */
object SnackbarLift {
    var height by mutableStateOf(0.dp)
}

/** Fixed, thumb-accessible actions below the scrolling content; consumes system and keyboard insets. */
@Composable
fun BottomActionArea(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val density = LocalDensity.current
    // Leaving the screen (or removing the buttons) puts the snackbar back at the bottom.
    DisposableEffect(Unit) { onDispose { SnackbarLift.height = 0.dp } }
    // Transparent on purpose: the buttons float over the screen with no panel behind them.
    Surface(
        modifier = modifier.onSizeChanged { SnackbarLift.height = with(density) { it.height.toDp() } },
        color = androidx.compose.ui.graphics.Color.Transparent,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
