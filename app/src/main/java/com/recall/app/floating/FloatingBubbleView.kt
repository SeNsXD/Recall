package com.recall.app.floating

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import java.io.File

/**
 * Backward compatibility wrapper delegating to Casper components.
 */
@Composable
fun FloatingBubbleOverlay(
    isExpanded: Boolean,
    isNearCorner: Boolean,
    activeText: TextFieldValue,
    onActiveTextChange: (TextFieldValue) -> Unit,
    imageFiles: List<File>,
    onRemoveImageAt: (Int) -> Unit,
    onMoveImage: (Int, Int) -> Unit,
    onPasteImage: () -> Unit,
    onImagesReceived: (List<android.net.Uri>) -> Unit,
    onSave: () -> Unit,
    onCollapse: () -> Unit,
    onNewNote: () -> Unit,
    isLockedCategory: Boolean,
    canSave: Boolean,
    modifier: Modifier = Modifier
) {
    if (isExpanded) {
        CasperStickyNotesDialog(
            activeText = activeText,
            onActiveTextChange = onActiveTextChange,
            imageFiles = imageFiles,
            onRemoveImageAt = onRemoveImageAt,
            onMoveImage = onMoveImage,
            onPasteImage = onPasteImage,
            onImagesReceived = onImagesReceived,
            onSave = onSave,
            onNewNote = onNewNote,
            onClose = onCollapse,
            isLockedCategory = isLockedCategory,
            canSave = canSave
        )
    } else {
        CasperCompanionIcon(
            isNearCorner = isNearCorner,
            modifier = modifier
        )
    }
}

@Composable
fun FloatingBubbleIcon(
    isNearCorner: Boolean,
    modifier: Modifier = Modifier
) {
    CasperCompanionIcon(
        isNearCorner = isNearCorner,
        modifier = modifier
    )
}
