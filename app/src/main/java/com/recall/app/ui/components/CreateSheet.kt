package com.recall.app.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.recall.app.ui.theme.*

enum class CreateAction(val label: String, val icon: ImageVector, val available: Boolean) {
    Remind("Remind me", Icons.Outlined.Alarm, true),
    DropFile("Drop a file", Icons.Outlined.UploadFile, true),
    ScanReceipt("Add receipt image", Icons.Outlined.ReceiptLong, true),
    AddSubscription("Add subscription", Icons.Outlined.Subscriptions, true),
}

private fun actionColors(a: CreateAction): Pair<Color, Color> = when (a) {
    CreateAction.Remind -> RecallCoralTile to RecallCoralText
    CreateAction.DropFile -> RecallTealTile to RecallTealText
    CreateAction.ScanReceipt -> RecallCategory.Receipts.surface to RecallCategory.Receipts.tint
    CreateAction.AddSubscription -> RecallCategory.Subscriptions.surface to RecallCategory.Subscriptions.tint
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateSheet(onDismiss: () -> Unit, onSelect: (CreateAction) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Capture", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            CreateAction.values().toList().chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { a ->
                        val (bg, fg) = actionColors(a)
                        QuickAction(a.label, a.icon, { onDismiss(); onSelect(a) }, Modifier.weight(1f), bg, fg)
                    }
                    if (row.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 4.dp))
        }
    }
}
