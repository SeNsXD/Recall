package com.recall.app.ui.screens

import androidx.compose.runtime.Composable

/**
 * Backward compatibility alias for [CasperSettingsDialog].
 */
@Composable
fun FloatingNoteSettingsDialog(
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    CasperSettingsDialog(
        onDismiss = onDismiss,
        onMessage = onMessage
    )
}
