package com.recall.app.ui.components

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import com.recall.app.ui.theme.*

/** Retain the existing controls; avoid fading unavailable labels/icons into the dark background. */
@Composable
fun recallPrimaryButtonColors() = ButtonDefaults.buttonColors(
    containerColor = RecallAccent, contentColor = contentColorForBackground(RecallAccent),
    disabledContainerColor = RecallSurfaceHigh, disabledContentColor = RecallTextSecondary,
)

@Composable
fun recallTonalButtonColors() = ButtonDefaults.filledTonalButtonColors(
    containerColor = RecallSurfaceHigh, contentColor = RecallTextPrimary,
    disabledContainerColor = RecallSurface, disabledContentColor = RecallTextSecondary,
)

@Composable
fun recallOutlinedButtonColors() = ButtonDefaults.outlinedButtonColors(
    contentColor = RecallAccent, disabledContentColor = RecallTextSecondary,
)

@Composable
fun recallTextButtonColors() = ButtonDefaults.textButtonColors(
    contentColor = RecallAccent, disabledContentColor = RecallTextSecondary,
)

@Composable
fun recallIconButtonColors() = IconButtonDefaults.iconButtonColors(
    contentColor = RecallTextPrimary, disabledContentColor = RecallTextSecondary,
)

@Composable
fun recallOutlinedTextFieldColors() = OutlinedTextFieldDefaults.colors(
    disabledTextColor = RecallTextSecondary, disabledLabelColor = RecallTextSecondary,
    disabledPlaceholderColor = RecallTextSecondary, disabledLeadingIconColor = RecallTextSecondary,
    disabledTrailingIconColor = RecallTextSecondary, disabledSupportingTextColor = RecallTextSecondary,
)
