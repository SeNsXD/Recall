package com.recall.app.ui.screens

import com.recall.app.R
import android.text.format.Formatter
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallWarning
import com.recall.app.ui.theme.AppTheme
import com.recall.app.ui.components.PrimaryButton
import com.recall.app.ui.components.RecallFilterChip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.border
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.roundToInt
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DeleteSweep
import com.recall.app.ui.components.RecallTextField
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.ui.components.ChevronTrailing
import com.recall.app.data.CardActionPreferences
import com.recall.app.data.AlertSettings
import com.recall.app.reminders.SubscriptionAlerts
import com.recall.app.ui.components.SubscriptionAlertsDialog
import androidx.compose.material.icons.outlined.NotificationsActive
import com.recall.app.data.CardActionSettings
import com.recall.app.data.SwipeCardAction
import androidx.compose.ui.graphics.lerp
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.components.RecallSwitch
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.components.SegmentedSettingsList
import com.recall.app.ui.components.SettingsDivider
import com.recall.app.ui.components.SettingsGroup
import com.recall.app.ui.components.SectionHeader
import com.recall.app.ui.components.SettingsRow
import com.recall.app.ui.util.appVersionName
import com.recall.app.ui.util.openAppSettings
import com.recall.app.ui.util.openNotificationSettings
import com.recall.app.ui.util.recallNotificationsOn

private data class SettingsSectionTone(
    val header: Color,
    val iconContainer: Color,
    val iconTint: Color,
    val switchOnThumb: Color,
)

private object SettingsPalettes {
    val Home = SettingsSectionTone(
        header = Color(0xFF6BC2FF),
        iconContainer = Color(0xFF153B63),
        iconTint = Color(0xFF74C7FF),
        switchOnThumb = Color(0xFF002A4A),
    )
    val Backup = SettingsSectionTone(
        header = Color(0xFF5CE8C4),
        iconContainer = Color(0xFF10453E),
        iconTint = Color(0xFF63EECA),
        switchOnThumb = Color(0xFF00382B),
    )
    val LookAndFeel = SettingsSectionTone(
        header = Color(0xFFF59AE6),
        iconContainer = Color(0xFF4D2258),
        iconTint = Color(0xFFF8A5EA),
        switchOnThumb = Color(0xFF4A0A44),
    )
    val Assistant = SettingsSectionTone(
        header = Color(0xFFFFC46B),
        iconContainer = Color(0xFF4F3816),
        iconTint = Color(0xFFFFCA78),
        switchOnThumb = Color(0xFF472900),
    )
    val Notifications = SettingsSectionTone(
        header = Color(0xFFFF8F9B),
        iconContainer = Color(0xFF571E2E),
        iconTint = Color(0xFFFF9AA4),
        switchOnThumb = Color(0xFF5D080D),
    )
    val Security = SettingsSectionTone(
        header = Color(0xFF64DCFA),
        iconContainer = Color(0xFF104157),
        iconTint = Color(0xFF72E2FF),
        switchOnThumb = Color(0xFF003546),
    )
}

private enum class YouDialog { Storage, Permissions, Privacy, DeleteConfirm, DeleteFinal, GoogleAccount, DisconnectGoogle, CardActions, YourName, SubAlerts, Widget, FloatingNote, SpeakingSpeed, EchoVoice }

private const val HOME_CALENDAR_PERMISSION_PREFS = "home_life_feed_permissions"
private const val CALENDAR_PERMISSION_PROMPTED_KEY = "calendar_permission_prompted"

/** App hub: shortcuts, real notification/storage status, privacy and about. Nothing here is persisted or faked. */
@Composable
fun YouScreen(
    onSetAppLock: (Boolean, (Boolean, String?) -> Unit) -> Unit = { _, result -> result(false, "App Lock unavailable") },
    onBack: (() -> Unit)? = null,
    onOpenThings: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenReplay: () -> Unit,
    onOpenLibrary: () -> Unit,
    onAskRecall: () -> Unit,
    onMessage: (String) -> Unit,
    onBackup: () -> Unit = {},
    onOpenLegacyBackup: () -> Unit = {},
    onOpenCasper: () -> Unit = {},
    onOpenWidgetManager: () -> Unit = {},
    onOpenHomeCards: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenSocials: () -> Unit = {},
    modifier: Modifier = Modifier,
    vm: YouViewModel = viewModel(),
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val driveVm:DriveBackupViewModel=viewModel(key="you-drive-actions")
    val backupStatus by (context.applicationContext as com.recall.app.RecallApplication).backupRepository.status.collectAsState()
    val owner = LocalLifecycleOwner.current
    val cardPrefs = remember { (context.applicationContext as com.recall.app.RecallApplication).cardActionPreferences }
    val cardActions by cardPrefs.settings.collectAsState()
    val homeCardPrefs = remember { (context.applicationContext as com.recall.app.RecallApplication).homeCardPreferences }
    val homeCardSwitches = listOf(
        homeCardPrefs.alarms.collectAsState().value,
        homeCardPrefs.reminders.collectAsState().value,
        homeCardPrefs.needsAttention.collectAsState().value,
        homeCardPrefs.warrantyAlerts.collectAsState().value,
        homeCardPrefs.subscriptionAlerts.collectAsState().value,
    )
    var dialog by rememberSaveable { mutableStateOf<YouDialog?>(null) }
    var updatesOpen by rememberSaveable { mutableStateOf(false) }
    val profile = remember { (context.applicationContext as com.recall.app.RecallApplication).profilePreferences }

    val yourName by profile.name.collectAsState()
    val clearEchoOnClose by profile.clearEchoOnClose.collectAsState()
    val dailyBriefingInEcho by profile.dailyBriefingInEcho.collectAsState()
    val proactiveWarrantyPrompt by profile.proactiveWarrantyPrompt.collectAsState()
    val speakingSpeed by profile.speakingSpeed.collectAsState()
    val preferredVoiceName by profile.preferredVoiceName.collectAsState()
    val alertApp = context.applicationContext as com.recall.app.RecallApplication
    val alerts by remember { alertApp.subscriptionAlertPreferences.settings }.collectAsState()

    val activeReminders by vm.activeReminders.collectAsState()
    val storage by vm.storage.collectAsState()
    val versionName = remember { appVersionName(context) }
    val resetting by vm.resetting.collectAsState()
    val resetMessage by vm.message.collectAsState()
    var typed by rememberSaveable { mutableStateOf("") }
    var wipePassphrase by rememberSaveable { mutableStateOf(false) }
    var shotTick by remember { mutableStateOf(0) }
    val shotOn = remember(shotTick) {
        com.recall.app.screenshots.ScreenshotSyncWorker.isEnabled(context) && com.recall.app.screenshots.ScreenshotSyncWorker.hasPermission(context)
    }
    val permissionsToRequest = remember {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            arrayOf(android.Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
    val shotPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val photoGranted = if (android.os.Build.VERSION.SDK_INT >= 33) {
            results[android.Manifest.permission.READ_MEDIA_IMAGES] == true
        } else {
            results[android.Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        val partialAccess = if (android.os.Build.VERSION.SDK_INT >= 34) {
            results["android.permission.READ_MEDIA_VISUAL_USER_SELECTED"] == true
        } else false
        if (photoGranted) {
            com.recall.app.screenshots.ScreenshotSyncWorker.setEnabled(context, true)
            onMessage("Screenshot auto-import turned on")
        } else if (partialAccess) {
            onMessage("Recall needs full photo access to detect new screenshots automatically, not just selected photos.")
        } else {
            onMessage("Photo access is required to detect screenshots.")
        }
        shotTick++
    }

    LaunchedEffect(resetMessage) {
        resetMessage?.let {
            onMessage(it)
            vm.consumeMessage()
        }
    }

    val casperPrefs = remember { com.recall.app.floating.CasperPreferences(context) }
    val casperEnabled by casperPrefs.enabled.collectAsState()

    // Re-measure storage whenever You becomes visible again (first open, back from Things, etc.).
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshStorage()
                casperPrefs.refresh()
                shotTick++
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { ScreenHeader("Settings", onBack = onBack, inlineWithBackTitle = onBack != null) }

        // Who you are, connected cloud Gmail, and security status at a glance. The update card stays tucked behind it.
        item {
            ProfileWithUpdateDrawer(
                name = yourName,
                accountEmail = backupStatus.account,
                connected = backupStatus.account != null,
                version = versionName,
                open = updatesOpen,
                onToggle = { updatesOpen = !updatesOpen },
                onEditName = { dialog = YouDialog.YourName },
                onBackupClick = onBackup,
                onMessage = onMessage,
                onAppLockClick = {
                    onMessage("App Lock is always active to keep your vault protected.")
                },
            )
        }

        item {
            val tone = SettingsPalettes.Home
            val app = remember { context.applicationContext as com.recall.app.RecallApplication }
            val socialRepo = remember { app.socialLinks }
            val socialLinks by socialRepo.links.collectAsState()
            val socialsOn by socialRepo.enabled.collectAsState()

            SegmentedSettingsList(
                title = "Home",
                accentColor = tone.header,
                rows = listOf(
                    {
                        SettingsRow(
                            title = "Notice Strip",
                            icon = Icons.Outlined.DynamicFeed,
                            iconTint = tone.iconTint,
                            iconContainerColor = tone.iconContainer,
                            horizontalPadding = 14.dp,
                            subtitle = when (val on = homeCardSwitches.count { it }) {
                                homeCardSwitches.size -> "All ${homeCardSwitches.size} notices active on Home"
                                0 -> "Notice strip is switched off"
                                else -> "$on of ${homeCardSwitches.size} notices switched on"
                            },
                            onClick = onOpenHomeCards,
                            trailing = { ChevronTrailing() },
                        )
                    },
                    {
                        SettingsRow(
                            title = "Your Socials",
                            icon = Icons.Outlined.Link,
                            iconTint = tone.iconTint,
                            iconContainerColor = tone.iconContainer,
                            horizontalPadding = 14.dp,
                            subtitle = if (socialLinks.isEmpty()) {
                                "Save your social links in one place"
                            } else {
                                "${socialLinks.size} ${if (socialLinks.size == 1) "link" else "links"} · tap to manage"
                            },
                            onClick = onOpenSocials,
                            trailing = {
                                RecallSwitch(
                                    checked = socialsOn,
                                    accentColor = tone.header,
                                    onAccentColor = tone.switchOnThumb,
                                ) { socialRepo.setEnabled(it) }
                            },
                        )
                    },
                    {
                        SettingsRow(
                            title = "Widget Customization",
                            icon = Icons.Outlined.GridView,
                            iconTint = tone.iconTint,
                            iconContainerColor = tone.iconContainer,
                            horizontalPadding = 14.dp,
                            subtitle = "Transparency, shortcuts & home screen style",
                            onClick = onOpenWidgetManager,
                            trailing = { ChevronTrailing() },
                        )
                    },
                ),
            )
        }

        item {
            val tone = SettingsPalettes.Backup
            Column(Modifier.fillMaxWidth()) {
                driveVm.error?.let {
                    Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                }
                val driveConnected = backupStatus.account != null
                val legacyLastExportAt = rememberLegacyLastExportAt()
                SegmentedSettingsList(
                    title = "Backup & sync",
                    accentColor = tone.header,
                    rows = listOf(
                        {
                            SettingsRow(
                                title = "Google Drive Backup",
                                icon = if (driveConnected) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
                                iconTint = tone.iconTint,
                                iconContainerColor = tone.iconContainer,
                                horizontalPadding = 14.dp,
                                subtitle = if (driveConnected) {
                                    backupStatus.account
                                } else {
                                    "Encrypted backups saved to your own Google Drive"
                                },
                                status = when {
                                    !driveConnected -> "Not connected"
                                    backupStatus.isFailed -> "Needs attention"
                                    backupStatus.busy -> "Backing up…"
                                    backupStatus.lastAt > 0L -> "Connected · Last backup " + android.text.format.DateUtils.getRelativeTimeSpanString(
                                        backupStatus.lastAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
                                    ).toString().replaceFirstChar { it.lowercase() }
                                    else -> "Connected · Never backed up"
                                },
                                statusColor = when {
                                    !driveConnected -> colors.onSurfaceVariant
                                    backupStatus.isFailed -> RecallWarning
                                    else -> tone.header
                                },
                                onClick = onBackup,
                                trailing = { ChevronTrailing() },
                            )
                        },
                        {
                            SettingsRow(
                                title = "Legacy Backup",
                                icon = Icons.Outlined.FileUpload,
                                iconTint = tone.iconTint,
                                iconContainerColor = tone.iconContainer,
                                horizontalPadding = 14.dp,
                                subtitle = "Export or import one password-protected file",
                                status = if (legacyLastExportAt > 0L) {
                                    "Last export " + android.text.format.DateUtils.getRelativeTimeSpanString(
                                        legacyLastExportAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
                                    ).toString().replaceFirstChar { it.lowercase() }
                                } else {
                                    "Not exported yet"
                                },
                                statusColor = if (legacyLastExportAt > 0L) tone.header else colors.onSurfaceVariant,
                                onClick = onOpenLegacyBackup,
                                trailing = { ChevronTrailing() },
                            )
                        },
                    ),
                )
            }
        }

        item {
            val tone = SettingsPalettes.LookAndFeel
            SegmentedSettingsList(
                title = "Look & feel",
                accentColor = tone.header,
                rows = listOf(
                    {
                        SettingsRow(
                            title = "Card swipe actions",
                            icon = Icons.Outlined.SwapHoriz,
                            iconTint = tone.iconTint,
                            iconContainerColor = tone.iconContainer,
                            horizontalPadding = 14.dp,
                            subtitle = "Swipe left to ${cardActions.swipeLeft.name.lowercase()}, right to ${cardActions.swipeRight.name.lowercase()}",
                            onClick = { dialog = YouDialog.CardActions },
                            trailing = { ChevronTrailing() },
                        )
                    },
                ),
            )
        }

        item {
            val tone = SettingsPalettes.Assistant
            val hasOverlayPermission = remember(shotTick) { android.provider.Settings.canDrawOverlays(context) }
            val isQuickAccessActive = casperEnabled && hasOverlayPermission
            SegmentedSettingsList(
                title = "Assistant",
                accentColor = tone.header,
                rows = listOf(
                    {
                        SettingsRow(
                            title = "Clear Quick Tools on close",
                            icon = Icons.Outlined.DeleteSweep,
                            iconTint = tone.iconTint,
                            iconContainerColor = tone.iconContainer,
                            horizontalPadding = 14.dp,
                            subtitle = if (clearEchoOnClose) "Quick Tools starts fresh every time you open Recall" else "Off. Quick Tools keeps your last chat",
                            trailing = {
                                RecallSwitch(
                                    checked = clearEchoOnClose,
                                    accentColor = tone.header,
                                    onAccentColor = tone.switchOnThumb,
                                ) { profile.setClearEchoOnClose(it) }
                            },
                        )
                    },
                    {
                        CasperSettingsRow(
                            active = isQuickAccessActive,
                            iconContainerColor = tone.iconContainer,
                            switchAccent = tone.header,
                            switchOnThumb = tone.switchOnThumb,
                            onOpen = { if (isQuickAccessActive) onOpenCasper() },
                            onToggle = { on ->
                                if (on) {
                                    if (!android.provider.Settings.canDrawOverlays(context)) {
                                        onOpenCasper()
                                    } else {
                                        casperPrefs.setEnabled(true)
                                        com.recall.app.floating.CasperService.start(context)
                                        onMessage("Echo Quick Access active")
                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                            val statusBarManager = context.getSystemService(android.app.StatusBarManager::class.java)
                                            val component = android.content.ComponentName(context, com.recall.app.tile.CasperTileService::class.java)
                                            statusBarManager?.requestAddTileService(
                                                component,
                                                "Echo",
                                                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_echo_sparkle),
                                                context.mainExecutor
                                            ) { /* callback */ }
                                        }
                                    }
                                } else {
                                    casperPrefs.setEnabled(false)
                                    com.recall.app.floating.CasperService.stop(context)
                                    onMessage("Echo Quick Access turned off")
                                }
                            },
                        )
                    },
                ),
            )
        }

        item {
            val tone = SettingsPalettes.Notifications
            var callStyle by remember { mutableStateOf(com.recall.app.data.PriorityCallPreferences.isEnabled(context)) }
            // Re-checked every time the person comes back from Android's settings (shotTick bumps on resume).
            val overlayOk = remember(shotTick) { com.recall.app.reminders.CallScreenLauncher.canDrawOverlays(context) }
            val needsOverlay = callStyle && !overlayOk
            val androidNotificationsOn = remember(shotTick) {
                recallNotificationsOn(context, com.recall.app.reminders.SubscriptionAlerts.CHANNEL_ID)
            }
            val isPartial = remember(shotTick) { com.recall.app.screenshots.ScreenshotSyncWorker.isPartialPhotoAccess(context) }

            val notificationRows = buildList<@Composable () -> Unit> {
                add {
                    SettingsRow(
                        title = "Priority reminders ring like a call",
                        icon = Icons.Outlined.PhoneInTalk,
                        iconTint = tone.iconTint,
                        iconContainerColor = tone.iconContainer,
                        horizontalPadding = 14.dp,
                        subtitle = when {
                            !callStyle -> "Off. Priority reminders show the plain alarm screen"
                            needsOverlay -> "Tap to allow \"Display over other apps\" so the call opens by itself"
                            else -> "Answer to hear your reminder read out loud"
                        },
                        subtitleColor = if (needsOverlay) RecallWarning else null,
                        onClick = if (needsOverlay) ({ com.recall.app.reminders.CallScreenLauncher.openOverlaySettings(context) }) else null,
                        trailing = {
                            RecallSwitch(
                                checked = callStyle,
                                accentColor = tone.header,
                                onAccentColor = tone.switchOnThumb,
                            ) { on ->
                                callStyle = on
                                com.recall.app.data.PriorityCallPreferences.setEnabled(context, on)
                                if (on) ensureCallScreenAccess(context)
                            }
                        },
                    )
                }
                add {
                    SettingsRow(
                        title = "Subscription phone notifications",
                        icon = Icons.Outlined.NotificationsActive,
                        iconTint = tone.iconTint,
                        iconContainerColor = tone.iconContainer,
                        horizontalPadding = 14.dp,
                        subtitle = if (alerts.enabled) "Before renewal or expiry: ${alerts.summary().ifBlank { "no alerts chosen" }}" else "Off",
                        onClick = { dialog = YouDialog.SubAlerts },
                        trailing = {
                            RecallSwitch(
                                checked = alerts.enabled,
                                accentColor = tone.header,
                                onAccentColor = tone.switchOnThumb,
                            ) { SubscriptionAlerts.update(alertApp, alerts.copy(enabled = it)) }
                        },
                    )
                }
                if (!androidNotificationsOn) {
                    add {
                        SettingsRow(
                            title = "Android is blocking phone alerts",
                            icon = Icons.Outlined.NotificationsOff,
                            iconTint = colors.onErrorContainer,
                            iconContainerColor = colors.errorContainer,
                            horizontalPadding = 14.dp,
                            subtitle = "Turn them on in Android settings to receive subscription alerts.",
                            subtitleColor = colors.error,
                            onClick = { openNotificationSettings(context, com.recall.app.reminders.SubscriptionAlerts.CHANNEL_ID) },
                            trailing = {
                                TextButton(onClick = { openNotificationSettings(context, com.recall.app.reminders.SubscriptionAlerts.CHANNEL_ID) }) {
                                    Text("Open", color = colors.error, fontWeight = FontWeight.SemiBold)
                                }
                            },
                        )
                    }
                }
                add {
                    SettingsRow(
                        title = "Screenshot Auto-Import",
                        icon = Icons.Outlined.Screenshot,
                        iconTint = tone.iconTint,
                        iconContainerColor = tone.iconContainer,
                        horizontalPadding = 14.dp,
                        subtitle = when {
                            isPartial -> "Partial photo access granted. Tap to allow full access so Recall can detect new screenshots."
                            shotOn -> "Automatically save new screenshots to Screen Snap"
                            else -> "Off. Needs photo access"
                        },
                        subtitleColor = if (isPartial) RecallWarning else null,
                        onClick = if (isPartial) ({ shotPermLauncher.launch(permissionsToRequest) }) else null,
                        trailing = {
                            RecallSwitch(
                                checked = shotOn,
                                accentColor = tone.header,
                                onAccentColor = tone.switchOnThumb,
                            ) { on ->
                                if (!on) {
                                    com.recall.app.screenshots.ScreenshotSyncWorker.setEnabled(context, false)
                                    shotTick++
                                } else if (com.recall.app.screenshots.ScreenshotSyncWorker.hasPermission(context)) {
                                    com.recall.app.screenshots.ScreenshotSyncWorker.setEnabled(context, true)
                                    shotTick++
                                } else {
                                    shotPermLauncher.launch(permissionsToRequest)
                                }
                            }
                        },
                    )
                }
            }
            SegmentedSettingsList(
                title = "Notifications & automation",
                accentColor = tone.header,
                rows = notificationRows,
            )
        }

        item {
            val tone = SettingsPalettes.Security
            SegmentedSettingsList(
                title = "Security & data",
                accentColor = tone.header,
                rows = listOf(
                    {
                        SettingsRow(
                            title = "Storage",
                            icon = Icons.Outlined.Storage,
                            iconTint = tone.iconTint,
                            iconContainerColor = tone.iconContainer,
                            horizontalPadding = 14.dp,
                            subtitle = storage?.let { "${size(context, it.totalBytes)} used" } ?: "Calculating...",
                            onClick = { dialog = YouDialog.Storage },
                            trailing = { ChevronTrailing() },
                        )
                    },
                    {
                        SettingsRow(
                            title = "Permissions",
                            icon = Icons.Outlined.AdminPanelSettings,
                            iconTint = tone.iconTint,
                            iconContainerColor = tone.iconContainer,
                            horizontalPadding = 14.dp,
                            subtitle = "$RecallPermissionCount permissions Recall asks for, and why",
                            onClick = onOpenPermissions,
                            trailing = { ChevronTrailing() },
                        )
                    },
                    {
                        SettingsRow(
                            title = "Privacy",
                            icon = Icons.Outlined.Lock,
                            iconTint = tone.iconTint,
                            iconContainerColor = tone.iconContainer,
                            horizontalPadding = 14.dp,
                            subtitle = "What Recall keeps, and where",
                            onClick = onOpenPrivacy,
                            trailing = { ChevronTrailing() },
                        )
                    },
                ),
            )
        }

        item {
            XdnotLabsSection(
                onOpenLink = { url -> openCommunityLink(context, url, onMessage) }
            )
        }

    }

    if (resetting) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Deleting...") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text("Erasing your Recall data. Please wait.")
                }
            },
            confirmButton = {},
        )
    }

    when (dialog) {
        YouDialog.CardActions -> CardActionsDialog(cardActions, cardPrefs) { dialog = null }
        YouDialog.Widget -> WidgetManagerDialog(onDismiss = { dialog = null }, onMessage = onMessage)
        YouDialog.FloatingNote -> CasperSettingsDialog(onDismiss = { dialog = null }, onMessage = onMessage)
        YouDialog.YourName -> {
            var typedName by rememberSaveable { mutableStateOf(yourName) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                containerColor = colors.surfaceContainerHigh,
                shape = RoundedCornerShape(28.dp),
                title = { Text("Edit name", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Your display name in Recall. It also fills in the cardholder on scanned cards when a card's name can't be read.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = typedName,
                            onValueChange = { typedName = it.take(40) },
                            label = { Text("Display name") },
                            placeholder = { Text("Enter your name") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        profile.setName(typedName)
                        dialog = null
                        onMessage(if (typedName.isBlank()) "Name removed" else "Name saved")
                    }) { Text("Save", fontWeight = FontWeight.SemiBold) }
                },
                dismissButton = {
                    TextButton(onClick = { dialog = null }) { Text("Cancel") }
                },
            )
        }
        YouDialog.GoogleAccount -> GoogleAccountDialog(
            account = backupStatus.account,
            busy = backupStatus.busy,
            onDisconnect = { dialog = YouDialog.DisconnectGoogle },
            onDismiss = { dialog = null },
        )
        YouDialog.DisconnectGoogle -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Disconnect Google Account?") },
            text = { Text("Automatic backup will stop. Your cloud backups will remain available for recovery.") },
            confirmButton = {
                TextButton(
                    onClick = { dialog = null; driveVm.disconnect() },
                    enabled = !backupStatus.busy,
                ) { Text("Disconnect", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )

        YouDialog.Storage -> InfoDialog(
            title = "Recall storage",
            onDismiss = { dialog = null },
        ) {
            val s = storage
            if (s == null) {
                Text("Calculating...", color = colors.onSurfaceVariant)
            } else {
                StorageLine("Database", size(context, s.databaseBytes))
                StorageLine("Item photos", size(context, s.thingPhotoBytes))
                StorageLine("Drop files", size(context, s.dropBytes))
                StorageLine("Saved files", size(context, s.fileBytes))
                StorageLine("Screenshots & receipts", size(context, s.knowledgeBytes))
                if (s.otherBytes > 0) StorageLine("Other Recall files", size(context, s.otherBytes))
                StorageLine("Total", size(context, s.totalBytes), emphasized = true)
                Text(
                    "Only data Recall stores privately on this device. The app itself isn't included.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            HorizontalDivider(Modifier.padding(top = 12.dp), color = colors.outline.copy(alpha = 0.7f))
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button) { if (!resetting) dialog = YouDialog.DeleteConfirm }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(38.dp).background(colors.error.copy(alpha = 0.14f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = colors.error, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Delete all Recall data", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium), color = colors.error)
                    Text("Erase everything stored in Recall", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }



        YouDialog.SubAlerts -> SubscriptionAlertsDialog(
            current = alerts,
            androidNotificationsOn = recallNotificationsOn(context, com.recall.app.reminders.SubscriptionAlerts.CHANNEL_ID),
            onOpenAndroidSettings = { openNotificationSettings(context, com.recall.app.reminders.SubscriptionAlerts.CHANNEL_ID) },
            onDismiss = { dialog = null },
            onSave = { next: AlertSettings ->
                SubscriptionAlerts.update(alertApp, next)
                dialog = null
                onMessage("Subscription alerts updated")
            },
        )

        YouDialog.Permissions -> PermissionsDialog(onDismiss = { dialog = null })

        YouDialog.Privacy -> PrivacyDialog(onDismiss = { dialog = null })

        YouDialog.DeleteConfirm -> AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("Delete all Recall data?") },
            text = {
                Text("This will permanently delete your saved places, passwords, cards, files, scanned documents, receipts, warranties, subscriptions, screenshots and reminders from this device.")
            },
            confirmButton = {
                TextButton(onClick = {
                    typed = ""
                    dialog = YouDialog.DeleteFinal
                }) { Text("Continue", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel", color = colors.onSurface) } },
        )

        YouDialog.DeleteFinal -> AlertDialog(
            onDismissRequest = { dialog = null; typed = ""; wipePassphrase = false },
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("This cannot be undone") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Type DELETE to permanently erase your Recall data from this device.")
                    RecallTextField(value = typed, onValueChange = { typed = it }, label = "Confirmation", placeholder = "DELETE")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { wipePassphrase = !wipePassphrase }
                    ) {
                        Checkbox(
                            checked = wipePassphrase,
                            onCheckedChange = { wipePassphrase = it },
                            colors = CheckboxDefaults.colors(checkedColor = colors.error)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Also remove recovery passphrase", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                            Text("If checked, past Drive backups will require your written recovery key to restore.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = typed == "DELETE" && !resetting,
                    onClick = {
                        val wipe = wipePassphrase
                        dialog = null
                        typed = ""
                        wipePassphrase = false
                        vm.deleteAllData(wipe)
                    },
                ) { Text("Delete everything", color = if (typed == "DELETE") colors.error else colors.onSurfaceVariant) }
            },
            dismissButton = { TextButton(onClick = { dialog = null; typed = ""; wipePassphrase = false }) { Text("Cancel", color = colors.onSurface) } },
        )

        YouDialog.SpeakingSpeed -> {
            var selectedSpeed by remember { mutableStateOf(speakingSpeed) }
            val options = listOf(
                0.8f to "Slow (0.8x)",
                1.0f to "Normal (1.0x)",
                1.2f to "Fast (1.2x)",
                1.5f to "Very fast (1.5x)"
            )
            AlertDialog(
                onDismissRequest = { dialog = null },
                containerColor = colors.surface,
                title = { Text("Echo speaking speed") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.forEach { (sp, label) ->
                            val isSel = selectedSpeed == sp
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) colors.primary.copy(alpha = 0.18f) else colors.surfaceVariant.copy(alpha = 0.4f),
                                border = if (isSel) BorderStroke(1.dp, colors.primary) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSpeed = sp
                                        profile.setSpeakingSpeed(sp)
                                        dialog = null
                                        onMessage("Speaking speed set to ${sp}x")
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isSel) colors.primary else colors.onSurface,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    if (isSel) {
                                        Icon(Icons.Outlined.Check, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialog = null }) { Text("Close") }
                }
            )
        }

        YouDialog.EchoVoice -> {
            val speechOutput = remember(context) { com.recall.app.ui.components.EchoSpeechOutput(context) }
            val availableVoices = remember { speechOutput.getAvailableOfflineVoices() }
            AlertDialog(
                onDismissRequest = { dialog = null },
                containerColor = colors.surface,
                title = { Text("Echo offline voice") },
                text = {
                    if (availableVoices.isEmpty()) {
                        Text(
                            "No offline voice packages found for your device language. Echo uses your system's default offline voice.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    } else {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isDefaultSel = preferredVoiceName.isBlank()
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isDefaultSel) colors.primary.copy(alpha = 0.18f) else colors.surfaceVariant.copy(alpha = 0.4f),
                                border = if (isDefaultSel) BorderStroke(1.dp, colors.primary) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        profile.setPreferredVoiceName("")
                                        dialog = null
                                        onMessage("Using default offline voice")
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Default offline voice",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isDefaultSel) colors.primary else colors.onSurface,
                                        fontWeight = if (isDefaultSel) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    if (isDefaultSel) {
                                        Icon(Icons.Outlined.Check, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            availableVoices.forEach { voice ->
                                val isSel = preferredVoiceName == voice.name
                                val cleanName = voice.name.replace("_", " ").substringAfterLast('.')
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) colors.primary.copy(alpha = 0.18f) else colors.surfaceVariant.copy(alpha = 0.4f),
                                    border = if (isSel) BorderStroke(1.dp, colors.primary) else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            profile.setPreferredVoiceName(voice.name)
                                            dialog = null
                                            onMessage("Echo voice set to $cleanName")
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            cleanName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isSel) colors.primary else colors.onSurface,
                                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                        if (isSel) {
                                            Icon(Icons.Outlined.Check, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialog = null }) { Text("Close") }
                }
            )
        }

        null -> Unit
    }
}

private fun openCommunityLink(context: android.content.Context, url: String, onMessage: (String) -> Unit) {
    try {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    } catch (_: Exception) { onMessage("No app is available to open this link.") }
}

private fun size(context: android.content.Context, bytes: Long): String = Formatter.formatFileSize(context, bytes)

@Composable
private fun StorageLine(label: String, value: String, emphasized: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (emphasized) colors.onSurface else colors.onSurfaceVariant)
        Text(value, color = colors.onSurface)
    }
}

@Composable
private fun InfoDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { content() } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = colors.primary) } },
    )
}


@androidx.compose.ui.tooling.preview.Preview(showBackground = true, backgroundColor = 0xFF07080C, widthDp = 360)
@Composable
private fun SettingsPreview() = com.recall.app.ui.theme.RecallTheme {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenHeader("Settings")
        RecallCard(Modifier.fillMaxWidth()) { Text("Stored on this device", style = MaterialTheme.typography.titleMedium) }
        SettingsGroup("About") { SettingsRow("Privacy", onClick = {}, trailing = { ChevronTrailing() }); SettingsDivider(); SettingsRow("About Recall", onClick = {}, trailing = { ChevronTrailing() }) }
    }
}

/**
 * Home Life Feed options: which kinds of card Home may show, and which special days (festivals, birthdays,
 * anniversaries) it reads from the calendar. Turning a calendar switch on asks for read-only calendar access;
 * turning it off stops Recall reading that part of the calendar at once.
 */
@Composable
fun HomeCardsScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    @Suppress("UNUSED_VARIABLE")
    val ignoredMessage = onMessage
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val app = context.applicationContext as com.recall.app.RecallApplication
    val prefs = remember { app.homeCardPreferences }
    val alarms by prefs.alarms.collectAsState()
    val reminders by prefs.reminders.collectAsState()
    val warranties by prefs.warrantyAlerts.collectAsState()
    val subscriptions by prefs.subscriptionAlerts.collectAsState()
    val needsAttention by prefs.needsAttention.collectAsState()
    var showInfo by remember { mutableStateOf(false) }

    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onSurfaceVariant) {
        val alertTotal = 5
        val alertShown = listOf(alarms, reminders, needsAttention, warranties, subscriptions).count { it }
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            HomeAlertStripHeader(
                onBack = onBack,
                shown = alertShown,
                total = alertTotal,
                onInfo = { showInfo = true },
            )
            val upcomingTone = SettingsPalettes.Home
            SegmentedSettingsList(
                title = "Upcoming",
                accentColor = upcomingTone.header,
                rows = listOf(
                    {
                        FeedRow(
                            icon = Icons.Outlined.Alarm,
                            title = "Alarms",
                            subtitle = "Your high-priority wake-up alarms.",
                            checked = alarms,
                            tone = upcomingTone,
                            onChange = prefs::setAlarms,
                        )
                    },
                    {
                        FeedRow(
                            icon = Icons.Outlined.NotificationsActive,
                            title = "Reminders",
                            subtitle = "Your next scheduled reminders.",
                            checked = reminders,
                            tone = upcomingTone,
                            onChange = prefs::setReminders,
                        )
                    },
                ),
            )
            val alertsTone = SettingsPalettes.Notifications
            SegmentedSettingsList(
                title = "Alerts & expiries",
                accentColor = alertsTone.header,
                rows = listOf(
                    {
                        FeedRow(
                            icon = Icons.Outlined.ErrorOutline,
                            title = "Needs attention",
                            subtitle = "Alert when important permissions are missing.",
                            checked = needsAttention,
                            tone = alertsTone,
                            onChange = prefs::setNeedsAttention,
                        )
                    },
                    {
                        FeedRow(
                            icon = Icons.Outlined.VerifiedUser,
                            title = "Warranty expiring",
                            subtitle = "Highlight upcoming warranty expiries on Home.",
                            checked = warranties,
                            tone = alertsTone,
                            onChange = prefs::setWarrantyAlerts,
                        )
                    },
                    {
                        FeedRow(
                            icon = Icons.Outlined.Autorenew,
                            title = "Subscription expiring",
                            subtitle = "Highlight upcoming subscription renewals and expiries.",
                            checked = subscriptions,
                            tone = alertsTone,
                            onChange = prefs::setSubscriptionAlerts,
                        )
                    },
                ),
            )
        }
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            containerColor = colors.surface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            icon = { Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.primary) },
            title = { Text("About Notice Strip") },
            text = {
                Text(
                    "The Notice strip sits at the top of your Home screen and highlights what needs attention or is due soon: alarms, reminders, expiring warranties, and renewing subscriptions. Everything stays private on your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Got it", color = colors.primary) } },
        )
    }
}

/** Chooses which swipe direction does Delete and which does Share on every Library card. Changes apply immediately; there is nothing to save. */
@Composable
private fun CardActionsDialog(settings: CardActionSettings, prefs: CardActionPreferences, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = { Text("Delete & Share") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SwipeActionPicker("Swipe left to", settings.swipeLeft) { prefs.setSwipeLeft(it) }
                SwipeActionPicker("Swipe right to", settings.swipeRight) { prefs.setSwipeRight(it) }
                Text(
                    "Applies to every card in Library, including cards you create later. Deleting by swipe always asks you to confirm.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = colors.primary) } },
    )
}

/** Delete / Share as one joined control. Picking one on a side puts the other action on the opposite side, so neither is ever unreachable. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SwipeActionPicker(label: String, selected: SwipeCardAction, onSelect: (SwipeCardAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val actions = SwipeCardAction.entries
            actions.forEachIndexed { index, action ->
                SegmentedButton(
                    selected = selected == action,
                    onClick = { onSelect(action) },
                    shape = SegmentedButtonDefaults.itemShape(index, actions.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = colors.primary.copy(alpha = 0.22f),
                        activeContentColor = colors.primary,
                        activeBorderColor = colors.primary,
                        inactiveContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        inactiveContentColor = colors.onSurfaceVariant,
                        inactiveBorderColor = colors.outline,
                    ),
                    label = { Text(action.name) },
                )
            }
        }
    }
}

@Composable
private fun GoogleAccountDialog(
    account: String?,
    busy: Boolean,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(RecallAccent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.CloudDone,
                            contentDescription = null,
                            tint = RecallAccent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Google Account",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp,
                            ),
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(RecallSuccess)
                            )
                            Text(
                                "Connected",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = RecallSuccess,
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.3f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Outlined.AccountCircle,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(26.dp),
                            )
                            Text(
                                account ?: "Not connected",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSurface,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(start = 2.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                "Encrypted Google Drive Backups",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }

                Text(
                    "Your backup data is protected with zero-knowledge, client-side encryption before uploading to Google Drive. Disconnecting stops automatic cloud sync, but existing backups remain safely in Drive for recovery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    lineHeight = 18.sp,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Close")
                    }

                    Button(
                        onClick = onDisconnect,
                        enabled = !busy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.error.copy(alpha = 0.16f),
                            contentColor = colors.error,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Disconnect", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyDialog(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(RecallAccent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = RecallAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            "Privacy & Security",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurface,
                        )
                        Text(
                            "100% on-device & private by design",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                HorizontalDivider(color = colors.outline.copy(alpha = 0.4f))

                PrivacySectionItem(
                    title = "100% On-Device & Offline-First",
                    description = "Your saved places, passwords, cards, files, scanned documents, receipts, warranties, subscriptions, and reminders are stored and encrypted locally on this device. OCR text recognition and search run completely on-device without cloud AI.",
                )

                PrivacySectionItem(
                    title = "Zero Tracking & No Ads",
                    description = "Recall has no telemetry, no tracking analytics, and no advertising frameworks. Your personal information is never collected or sent anywhere.",
                )

                PrivacySectionItem(
                    title = "Zero-Knowledge Cloud Backup (Optional)",
                    description = "Google Drive backup is entirely optional. Backups are encrypted locally using AES keys on your phone before uploading, so only you can decrypt them.",
                )

                PrivacySectionItem(
                    title = "Hardware-Backed Protection",
                    description = "Protect your password vault, cards, and entire app with biometric authentication (fingerprint/face) and secure Android Keystore encryption.",
                )

                PrivacySectionItem(
                    title = "Complete Data Ownership",
                    description = "You can export all your data via Legacy Backup anytime or permanently delete everything from this device with a single action.",
                )

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecallAccent.copy(alpha = 0.15f),
                        contentColor = RecallAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                ) {
                    Text("Close", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PrivacySectionItem(title: String, description: String) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurface,
        )
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            lineHeight = 18.sp,
        )
    }
}



private const val RECALL_GYMBROS_URL = "https://github.com/SeNsXD/GymBros/releases/tag/4.0"
private const val RECALL_GITHUB_URL = "https://github.com/SeNsXD"
private const val RECALL_DISCORD_URL = "https://discord.gg/cr4uKJXp79"
private const val RECALL_X_URL = "https://x.com/rixh4bh"
private const val RECALL_YOUTUBE_URL = "https://www.youtube.com/@xdNOTLabs"

/** Modern "More from xdNOT-Labs": other apps and social links, centered at the bottom of You. */
@Composable
private fun XdnotLabsSection(onOpenLink: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "MORE FROM",
            color = colors.onSurfaceVariant,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_xdnot_labs_wordmark),
            contentDescription = "xdNOT-Labs",
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(colors.onSurface),
            modifier = Modifier.size(width = 240.dp, height = 25.6.dp),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        )
        Spacer(Modifier.height(16.dp))
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.Top,
        ) {
            LabsAppTile("GymBros", R.drawable.ic_app_gymbros) { onOpenLink(RECALL_GYMBROS_URL) }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "SOCIALS",
            color = colors.onSurfaceVariant,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabsSocialTile("GitHub", R.drawable.ic_social_github) { onOpenLink(RECALL_GITHUB_URL) }
            LabsSocialTile("Discord", R.drawable.ic_social_discord) { onOpenLink(RECALL_DISCORD_URL) }
            LabsSocialTile("X", R.drawable.ic_social_x) { onOpenLink(RECALL_X_URL) }
            LabsSocialTile("YouTube", R.drawable.ic_social_youtube) { onOpenLink(RECALL_YOUTUBE_URL) }
        }
    }
}

@Composable
private fun LabsAppTile(name: String, iconRes: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(iconRes),
            contentDescription = name,
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(16.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            name,
            color = colors.onSurfaceVariant,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun LabsSocialTile(name: String, iconRes: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = androidx.compose.ui.res.painterResource(iconRes),
            contentDescription = name,
            tint = colors.onSurface,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Hero for the Notice Strip settings page: themed icon tile, title and live "x of y active" summary. */
@Composable
private fun HomeAlertStripHeader(onBack: () -> Unit, shown: Int, total: Int, onInfo: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader(
            "Notice Strip", onBack = onBack,
            inlineWithBackTitle = true,
            trailing = {
                androidx.compose.material3.IconButton(onClick = onInfo, modifier = Modifier.offset(x = 12.dp)) {
                    Icon(Icons.Outlined.Info, contentDescription = "About Notice Strip", tint = colors.onSurfaceVariant)
                }
            },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.primaryContainer,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(46.dp).background(colors.primary, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.DynamicFeed, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(24.dp)) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("$shown of $total notices active", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.onPrimaryContainer)
                    Text("Pick what appears in the Notice strip on Home.", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
private fun FeedRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    tone: SettingsSectionTone = SettingsPalettes.Home,
    onChange: (Boolean) -> Unit,
) {
    SettingsRow(
        title = title,
        icon = icon,
        iconTint = tone.iconTint,
        iconContainerColor = tone.iconContainer,
        horizontalPadding = 14.dp,
        subtitle = subtitle,
        trailing = {
            RecallSwitch(
                checked = checked,
                accentColor = tone.header,
                onAccentColor = tone.switchOnThumb,
            ) { onChange(it) }
        },
    )
}

/**
 * The profile card with an update card stacked behind it.
 * The update card is a second full-width card of the same size and shape, sitting behind the profile card with
 * only a thin strip (and an arrow) peeking out underneath. Tapping the strip slides it down out from behind the
 * profile card (it stays partly tucked behind, so the profile card's rounded corners are never touched), and the
 * rest of Settings glides down with it. The update panel is always composed, so a running check or download
 * survives closing the drawer. Every colour comes from the app theme.
 */
@Composable
private fun ProfileWithUpdateDrawer(
    name: String,
    accountEmail: String?,
    connected: Boolean,
    version: String?,
    open: Boolean,
    onToggle: () -> Unit,
    onEditName: () -> Unit,
    onBackupClick: () -> Unit,
    onMessage: (String) -> Unit,
    onAppLockClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val overlap = 24.dp // how far the update card stays tucked behind the profile card
    val peek = 28.dp // the strip that shows under the profile card when closed
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
        ),
        label = "updatesDrawer",
    )
    val toggleLabel = if (open) "Hide updates" else "Show updates"

    androidx.compose.ui.layout.Layout(
        modifier = Modifier.fillMaxWidth().clipToBounds(),
        content = {
            // 0: the update card (drawn first, so it sits behind) — kept untouched
            Box(
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .background(colors.surfaceContainerHigh),
            ) {
                Box(
                    Modifier
                        .graphicsLayer { alpha = ((progress - 0.1f) / 0.5f).coerceIn(0f, 1f) }
                        .then(if (open) Modifier else Modifier.clearAndSetSemantics { }),
                ) {
                    com.recall.app.ui.components.InlineUpdatePanel(
                        onMessage = onMessage,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = overlap + 12.dp, bottom = 14.dp),
                    )
                    if (open) {
                        Box(
                            Modifier.align(Alignment.TopEnd)
                                .padding(top = overlap + 15.dp, end = 16.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.onSurface.copy(alpha = 0.08f))
                                .clickable(role = Role.Button, onClickLabel = toggleLabel, onClick = onToggle),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.ArrowDropDown,
                                contentDescription = toggleLabel,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(26.dp).graphicsLayer { rotationZ = 180f },
                            )
                        }
                    }
                }
                if (!open) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(peek)
                            .clickable(role = Role.Button, onClickLabel = toggleLabel, onClick = onToggle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.ArrowDropDown,
                            contentDescription = toggleLabel,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
            // 1: vibrant Material You Expressive hero card with layered organic tonal shapes & deep glow (zero white glare)
            Box(
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .background(Color(0xFF10172B)),
            ) {
                ExpressiveHeroBackdrop(
                    modifier = Modifier.matchParentSize(),
                )
                SettingsProfileCard(
                    name = name,
                    accountEmail = accountEmail,
                    connected = connected,
                    version = version,
                    onEditName = onEditName,
                    onBackupClick = onBackupClick,
                    onAppLockClick = onAppLockClick,
                    onVersionClick = onToggle,
                )
            }
        },
    ) { measurables, constraints ->
        val c = constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
        val back = measurables[0].measure(c)
        val front = measurables[1].measure(c)
        val o = overlap.roundToPx()
        val pk = peek.roundToPx()
        val closedH = front.height + pk
        val openH = front.height + back.height - o
        val h = closedH + ((openH - closedH) * progress).roundToInt()
        val closedY = front.height + pk - back.height
        val openY = front.height - o
        val backY = closedY + ((openY - closedY) * progress).roundToInt()
        layout(front.width, h) {
            back.placeRelative(0, backY)
            front.placeRelative(0, 0)
        }
    }
}

/**
 * Layered organic Material You Expressive artwork backdrop for the Settings top hero card:
 * deep indigo-obsidian base with sweeping tonal waves, organic petal/clover silhouettes,
 * and rich cobalt/orchid/teal glows (zero white glare or glass specular lines).
 */
@Composable
private fun ExpressiveHeroBackdrop(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Deep rich directional tonal base
        drawRect(
            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(
                    Color(0xFF132248),
                    Color(0xFF171E3E),
                    Color(0xFF1B193B),
                ),
                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                end = androidx.compose.ui.geometry.Offset(w, h),
            )
        )

        // Top-left cobalt ambient glow
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Color(0xFF3364C7).copy(alpha = 0.42f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(w * 0.14f, h * 0.16f),
                radius = w * 0.62f,
            ),
            radius = w * 0.62f,
            center = androidx.compose.ui.geometry.Offset(w * 0.14f, h * 0.16f),
        )

        // Top-right expressive orchid-violet bloom
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Color(0xFF8C3DA1).copy(alpha = 0.40f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(w * 0.90f, h * 0.22f),
                radius = w * 0.56f,
            ),
            radius = w * 0.56f,
            center = androidx.compose.ui.geometry.Offset(w * 0.90f, h * 0.22f),
        )

        // Bottom-left deep emerald-teal glow cradling the Backup tile
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Color(0xFF137364).copy(alpha = 0.34f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.95f),
                radius = w * 0.50f,
            ),
            radius = w * 0.50f,
            center = androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.95f),
        )

        // Organic sweeping tonal ribbon wave across lower half
        val wave = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, h * 0.68f)
            cubicTo(
                w * 0.28f, h * 0.44f,
                w * 0.64f, h * 0.88f,
                w, h * 0.56f,
            )
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = wave,
            brush = androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(
                    Color(0xFF0C152B).copy(alpha = 0.52f),
                    Color(0xFF211C4A).copy(alpha = 0.46f),
                ),
                start = androidx.compose.ui.geometry.Offset(0f, h * 0.5f),
                end = androidx.compose.ui.geometry.Offset(w, h),
            ),
        )

        // Material You Expressive organic 4-lobe scallop motif nestled in top-right
        val petalCenterX = w * 0.88f
        val petalCenterY = h * 0.24f
        val lobeOffset = w * 0.055f
        val lobeRadius = w * 0.088f
        val lobeColor = Color(0xFF7FA8FF).copy(alpha = 0.11f)
        drawCircle(lobeColor, lobeRadius, androidx.compose.ui.geometry.Offset(petalCenterX - lobeOffset, petalCenterY))
        drawCircle(lobeColor, lobeRadius, androidx.compose.ui.geometry.Offset(petalCenterX + lobeOffset, petalCenterY))
        drawCircle(lobeColor, lobeRadius, androidx.compose.ui.geometry.Offset(petalCenterX, petalCenterY - lobeOffset))
        drawCircle(lobeColor, lobeRadius, androidx.compose.ui.geometry.Offset(petalCenterX, petalCenterY + lobeOffset))

        // Secondary soft rose-orchid organic pill silhouette on mid-right
        drawOval(
            color = Color(0xFFF5A3E6).copy(alpha = 0.08f),
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.56f, -h * 0.18f),
            size = androidx.compose.ui.geometry.Size(w * 0.34f, h * 0.52f),
        )
    }
}

/**
 * Expressive Material You top hero card: profile identity + connected Google Drive backup Gmail
 * with generous breathing room and three colorful tonal status mini-tiles (Backup, App lock, Version).
 */
@Composable
private fun SettingsProfileCard(
    name: String,
    accountEmail: String?,
    connected: Boolean,
    version: String?,
    onEditName: () -> Unit,
    onBackupClick: () -> Unit,
    onAppLockClick: (() -> Unit)? = null,
    onVersionClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val trimmedName = name.trim()
    val initial = trimmedName.firstOrNull()?.uppercaseChar()?.toString()

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Edit name", onClick = onEditName)
                .padding(start = 18.dp, end = 16.dp, top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF8EB8FF)),
                contentAlignment = Alignment.Center,
            ) {
                if (initial != null) {
                    Text(
                        initial,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = Color(0xFF062A68),
                    )
                } else {
                    Icon(
                        Icons.Outlined.Person,
                        contentDescription = null,
                        tint = Color(0xFF062A68),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (trimmedName.isBlank()) "Add your name" else trimmedName,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 21.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.35).sp,
                    ),
                    color = Color(0xFFF2F5FF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Personal encrypted vault",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = Color(0xFFB8C7EE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF283D73)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Edit,
                    contentDescription = "Edit name",
                    tint = Color(0xFFAECBFF),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Dedicated full-width Cloud Backup Gmail bar so long email addresses have clean breathing room
        Surface(
            onClick = onBackupClick,
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0E1528).copy(alpha = 0.72f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (connected && !accountEmail.isNullOrBlank()) {
                    Icon(
                        Icons.Outlined.CloudDone,
                        contentDescription = null,
                        tint = Color(0xFF5CE8C4),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        accountEmail,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color(0xFFE4ECFF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0F4A41),
                    ) {
                        Text(
                            "Synced",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color(0xFF63EECA),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                } else {
                    Icon(
                        Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = Color(0xFF9EB0D8),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        "Cloud backup not connected",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color(0xFFB5C2E0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF1F3057),
                    ) {
                        Text(
                            "Connect",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color(0xFF8EB8FF),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingsStatusTile(
                icon = if (connected) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
                label = "Backup",
                value = if (connected) "On" else "Off",
                containerColor = if (connected) Color(0xFF0E3E37) else Color(0xFF151E35),
                accentColor = if (connected) Color(0xFF5CE8C4) else colors.onSurfaceVariant,
                valueColor = if (connected) Color(0xFF63EECA) else colors.onSurfaceVariant,
                onClick = onBackupClick,
                onClickLabel = "Google Drive Backup",
                modifier = Modifier.weight(1f),
            )
            SettingsStatusTile(
                icon = Icons.Outlined.Lock,
                label = "App lock",
                value = "Always on",
                containerColor = Color(0xFF252A6B),
                accentColor = Color(0xFF9EA8FF),
                valueColor = Color(0xFFBCC4FF),
                onClick = onAppLockClick,
                onClickLabel = "App Lock status",
                modifier = Modifier.weight(1f),
            )
            if (version != null) {
                SettingsStatusTile(
                    icon = Icons.Outlined.Info,
                    label = "Version",
                    value = "v$version",
                    containerColor = Color(0xFF133358),
                    accentColor = Color(0xFF6BC2FF),
                    valueColor = Color(0xFFBDE4FF),
                    onClick = onVersionClick,
                    onClickLabel = "Toggle updates",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SettingsStatusTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    containerColor: Color,
    accentColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
                    } else Modifier
                )
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(17.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.onSurface.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Casper's row, laid out like [SettingsRow] inside a segmented card with matching typography and amber badge. */
@Composable
private fun CasperSettingsRow(
    active: Boolean,
    iconContainerColor: Color,
    switchAccent: Color,
    switchOnThumb: Color,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val clickModifier = if (active) {
            Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpen)
        } else {
            Modifier.weight(1f)
        }
        Row(
            clickModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_echo_sparkle),
                    contentDescription = "Echo Quick Access",
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "Echo Quick Access",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.15).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (active) "Active · Bubble or Edge tab" else "Off · Turn on to customize",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        RecallSwitch(
            checked = active,
            accentColor = switchAccent,
            onAccentColor = switchOnThumb,
            onCheckedChange = onToggle,
        )
    }
}

