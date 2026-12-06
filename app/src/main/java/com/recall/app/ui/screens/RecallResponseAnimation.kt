package com.recall.app.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.recall.app.ui.theme.RecallTextSecondary

/** Presentation only; these states never enter Ask's history/repository. */
internal fun LazyListScope.responseItem(turn:Int,content:@Composable ()->Unit) {
    item { ResponseEntrance(turn,content) }
}
@Composable
internal fun ResponseEntrance(turn:Int,content:@Composable ()->Unit) {
    var entered by remember(turn) { mutableStateOf(false) }
    LaunchedEffect(turn) { entered=true }
    val progress by animateFloatAsState(
        if (entered) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "Recall response",
    )
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha=progress;translationY=(1f-progress)*6f*density },content={content()})
}
@Composable
internal fun RecallTypingIndicator() {
    Text("• • •",style=MaterialTheme.typography.bodyLarge,color=RecallTextSecondary,
        modifier=Modifier.semantics { contentDescription="Recall is responding" })
}
