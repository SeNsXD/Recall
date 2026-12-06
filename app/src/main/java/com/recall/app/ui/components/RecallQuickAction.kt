package com.recall.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.*

/** Visible button affordance and a calm pressed fill, using Recall’s original palette. */
@Composable
fun RecallQuickAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    OutlinedButton(onClick=onClick,interactionSource=interaction,shape=RoundedCornerShape(22.dp),
        modifier=Modifier.heightIn(min=48.dp),contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp),
        border=BorderStroke(1.dp,RecallAccent.copy(alpha=if(pressed) .65f else .40f)),
        colors=ButtonDefaults.outlinedButtonColors(containerColor=if(pressed) RecallSurfaceHigh else RecallSurface,contentColor=RecallTextPrimary)) {
        Icon(icon,null,tint=RecallAccent,modifier=Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(label,style=MaterialTheme.typography.labelLarge,maxLines=1)
    }
}
