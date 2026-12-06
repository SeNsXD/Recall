package com.recall.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import java.io.File

/**
 * Loads a private Thing photo off the main thread, downsampled to the size it is drawn at.
 * [onFailed] fires if the file is missing or unreadable, so callers can show a fallback.
 */
@Composable
fun ThingPhotoImage(file: File, modifier: Modifier = Modifier, onFailed: () -> Unit = {}) {
    AsyncImage(
        model = file,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { onFailed() },
        modifier = modifier,
    )
}
