package com.recall.app.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallWarning
import com.recall.app.ui.util.MissingPermission
import com.recall.app.ui.util.RecallPermissions

private data class PermissionInfo(
    val id: String,
    val title: String,
    val why: String,
    val icon: ImageVector,
)

/** Every permission Recall asks for, in the order Settings lists them, with the reason for each. */
private val permissionInfos = listOf(
    PermissionInfo(
        RecallPermissions.NOTIFICATIONS,
        "Notifications",
        "So reminders, expiry alerts and backup prompts can reach you.",
        Icons.Outlined.Notifications,
    ),
    PermissionInfo(
        RecallPermissions.EXACT_ALARMS,
        "Alarms & reminders",
        "Lets reminders go off at the exact time. Asked only on Android 12 and 12L; Android 13+ gets it automatically.",
        Icons.Outlined.Alarm,
    ),
    PermissionInfo(
        RecallPermissions.FULL_SCREEN,
        "Full-screen alerts",
        "Lets high priority reminders open as a full-screen alarm. Android 14+.",
        Icons.Outlined.Fullscreen,
    ),
    PermissionInfo(
        RecallPermissions.OVERLAY,
        "Display over other apps",
        "Lets Casper float on your screen and priority reminders open on their own.",
        Icons.Outlined.Layers,
    ),
    PermissionInfo(
        RecallPermissions.PHOTOS,
        "Photos",
        "So Recall can import new screenshots and let you pick images.",
        Icons.Outlined.PhotoLibrary,
    ),
    PermissionInfo(
        RecallPermissions.CAMERA,
        "Camera",
        "For Scan doc, card scanning and taking photos.",
        Icons.Outlined.CameraAlt,
    ),
    PermissionInfo(
        RecallPermissions.MICROPHONE,
        "Microphone",
        "For voice notes and talking to Echo.",
        Icons.Outlined.Mic,
    ),
    PermissionInfo(
        RecallPermissions.CALENDAR,
        "Calendar",
        "Read-only, to show festivals, birthdays and plans.",
        Icons.Outlined.CalendarMonth,
    ),
    PermissionInfo(
        RecallPermissions.INSTALL,
        "Install updates",
        "So Recall can update itself.",
        Icons.Outlined.SystemUpdate,
    ),
)

/** How many permissions Recall asks for. Shown on the Settings row and at the top of the dialog. */
val RecallPermissionCount: Int get() = permissionInfos.size

private enum class PermissionState { Allowed, Off, Automatic }

/** Alarms & reminders only matter on Android 12/12L; full-screen alerts only on Android 14+. */
private fun stateOf(id: String, missing: Map<String, MissingPermission>): PermissionState = when {
    id == RecallPermissions.EXACT_ALARMS &&
        Build.VERSION.SDK_INT !in Build.VERSION_CODES.S..Build.VERSION_CODES.S_V2 -> PermissionState.Automatic
    id == RecallPermissions.FULL_SCREEN &&
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> PermissionState.Automatic
    id in missing -> PermissionState.Off
    else -> PermissionState.Allowed
}

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val missing = remember(tick) { RecallPermissions.missing(context).associateBy { it.id } }

    androidx.compose.material3.Scaffold(
        containerColor = com.recall.app.ui.theme.RecallBackground,
    ) { padding ->
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                com.recall.app.ui.components.ScreenHeader(
                    "Permissions",
                    subtitle = "$RecallPermissionCount permissions Recall asks for, and why",
                    onBack = onBack,
                    inlineWithBackTitle = true,
                )
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
            }

            items(permissionInfos.size, key = { permissionInfos[it].id }) { index ->
                val info = permissionInfos[index]
                val state = stateOf(info.id, missing)
                val fix = missing[info.id]?.takeIf { state == PermissionState.Off }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.35f)),
                ) {
                    PermissionLine(
                        info = info,
                        state = state,
                        onFix = fix?.let { { it.open(context) } },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionsDialog(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // Re-check when the person comes back from an Android settings page.
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val missing = remember(tick) { RecallPermissions.missing(context).associateBy { it.id } }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier.size(42.dp).clip(CircleShape).background(RecallAccent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.AdminPanelSettings, null, tint = RecallAccent, modifier = Modifier.size(22.dp))
                    }
                    Column {
                        Text(
                            "Permissions",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurface,
                        )
                        Text(
                            "Recall asks for $RecallPermissionCount, and here's why",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                HorizontalDivider(color = colors.outline.copy(alpha = 0.4f), modifier = Modifier.padding(top = 8.dp))

                permissionInfos.forEachIndexed { index, info ->
                    val state = stateOf(info.id, missing)
                    val fix = missing[info.id]?.takeIf { state == PermissionState.Off }
                    PermissionLine(info, state, onFix = fix?.let { { it.open(context) } })
                    if (index < permissionInfos.lastIndex) HorizontalDivider(color = colors.outline.copy(alpha = 0.25f))
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecallAccent.copy(alpha = 0.15f),
                        contentColor = RecallAccent,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                ) {
                    Text("Close", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PermissionLine(info: PermissionInfo, state: PermissionState, onFix: (() -> Unit)?, modifier: Modifier = Modifier.padding(vertical = 12.dp)) {
    val colors = MaterialTheme.colorScheme
    val statusColor = when (state) {
        PermissionState.Allowed -> RecallSuccess
        PermissionState.Off -> RecallWarning
        PermissionState.Automatic -> colors.onSurfaceVariant
    }
    val statusText = when (state) {
        PermissionState.Allowed -> "Allowed"
        PermissionState.Off -> "Allow"
        PermissionState.Automatic -> "Automatic"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onFix != null) Modifier.clickable(onClick = onFix) else Modifier)
            .then(modifier),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(RecallAccent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(info.icon, null, tint = RecallAccent, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                info.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface,
            )
            Text(
                info.why,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            statusText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = statusColor,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
