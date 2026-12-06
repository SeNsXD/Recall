package com.recall.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.RecallApplication
import com.recall.app.backup.BackupCrypto
import com.recall.app.backup.CloudBackup
import com.recall.app.data.OnboardingPreferences
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.RecallWarning
import java.text.DateFormat
import java.util.Date
import kotlin.math.cos
import kotlin.math.sin

private data class StagePalette(
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val container: Color,
)

private fun paletteForStage(stage: Int): StagePalette = when (stage) {
    0 -> StagePalette(
        primary = Color(0xFF8EB8FF),
        onPrimary = Color(0xFF062559),
        secondary = Color(0xFF9C4BB3),
        container = Color(0xFF17274F),
    )
    1 -> StagePalette(
        primary = Color(0xFF72CAFF),
        onPrimary = Color(0xFF002D4A),
        secondary = Color(0xFF5D62D6),
        container = Color(0xFF14304E),
    )
    2 -> StagePalette(
        primary = Color(0xFF9EA8FF),
        onPrimary = Color(0xFF131A63),
        secondary = Color(0xFF1A8273),
        container = Color(0xFF21265C),
    )
    3 -> StagePalette(
        primary = Color(0xFFFFC46B),
        onPrimary = Color(0xFF472900),
        secondary = Color(0xFFC24A6B),
        container = Color(0xFF422F15),
    )
    else -> StagePalette(
        primary = Color(0xFF5CE8C4),
        onPrimary = Color(0xFF00382C),
        secondary = Color(0xFF3364C7),
        container = Color(0xFF103E37),
    )
}

/**
 * Redesigned Material You Expressive Onboarding for Recall (zero white glare, fluid spring motion).
 *
 * Stages:
 * 0 — Welcome (animated organic hero + floating vault badges)
 * 1 — Profile Name (focused personalization; no theme/Dynamic Color picker)
 * 2 — Mandatory App Lock Setup (blocks progression until verified; requires system screen lock)
 * 3 — Essential Permissions (Notifications, Camera, Photos/Screenshots with live checkmarks)
 * 4 — Cloud / Legacy Backup Restore or Start Fresh
 */
@Composable
fun RecallOnboarding(
    prefs: OnboardingPreferences,
    deviceLockAvailable: Boolean = true,
    onOpenSecuritySettings: () -> Unit = {},
    onSetAppLock: (Boolean, (Boolean, String?) -> Unit) -> Unit = { _, result -> result(false, "App Lock unavailable") },
    onFinished: (startGuidedTour: Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication
    val profile = app.profilePreferences

    var stage by rememberSaveable { mutableIntStateOf(0) }
    var jumpToBackupAfterLock by rememberSaveable { mutableStateOf(false) }
    var userName by rememberSaveable { mutableStateOf(profile.name.value) }
    var appLockVerified by rememberSaveable { mutableStateOf(false) }
    var appLockMessage by remember { mutableStateOf<String?>(null) }
    var restoredComplete by rememberSaveable { mutableStateOf(false) }

    // Drive Backup integration
    val vm: DriveBackupViewModel = viewModel(key = "onboarding-drive")
    val status by vm.repository.status.collectAsState()
    val connect = rememberDriveConnection(vm)
    var restoreDialogItem by remember { mutableStateOf<CloudBackup?>(null) }
    val legacyImport = rememberOnboardingLegacyImport {
        prefs.markRestored()
        restoredComplete = true
        userName = profile.name.value
    }
    val compatibleBackup = vm.backups.firstOrNull { it.format == BackupCrypto.FORMAT }
    val isBusy = status.busy || vm.working

    LaunchedEffect(stage) {
        if (stage == 4 && status.account != null && !vm.discovered) {
            vm.discover()
        }
    }
    LaunchedEffect(vm.restored) {
        if (vm.restored && stage == 4) {
            prefs.markRestored()
            restoredComplete = true
            userName = profile.name.value
        }
    }

    val palette = paletteForStage(stage)

    BackHandler(enabled = stage > 0 && !isBusy) {
        if (stage > 0 && !isBusy) {
            stage -= 1
        }
    }

    val completeOnboarding: (Boolean) -> Unit = { startTour ->
        if (userName.isNotBlank()) profile.setName(userName)
        app.appLockPreferences.setEnabled(true)
        prefs.markEchoIntroSeen()
        prefs.complete()
        onFinished(startTour)
    }

    OnboardingAura(
        accentColor = palette.primary,
        secondaryColor = palette.secondary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            OnboardingTopBar(
                currentStep = stage,
                totalSteps = 5,
                accentColor = palette.primary,
                onBack = if (stage > 0 && !isBusy) ({ stage -= 1 }) else null,
                // Mandatory App Lock (stage 2) can NEVER be skipped.
                onSkip = when {
                    isBusy -> null
                    stage == 1 -> ({ stage = 2 })
                    stage == 3 -> ({ stage = 4 })
                    else -> null
                },
            )

            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                        dampingRatio = 0.84f,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                    if (forward) {
                        (slideInHorizontally(slideSpec) { it / 2 } + fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.96f))
                            .togetherWith(slideOutHorizontally(slideSpec) { -it / 3 } + fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f))
                    } else {
                        (slideInHorizontally(slideSpec) { -it / 2 } + fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.96f))
                            .togetherWith(slideOutHorizontally(slideSpec) { it / 3 } + fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f))
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "onboardingStageAnim",
            ) { targetStage ->
                when (targetStage) {
                    0 -> OnboardingWelcomeStage(
                        palette = palette,
                        onGetStarted = {
                            jumpToBackupAfterLock = false
                            stage = 1
                        },
                        onHasBackup = {
                            if (appLockVerified) {
                                stage = 4
                            } else {
                                jumpToBackupAfterLock = true
                                stage = 2
                            }
                        },
                    )
                    1 -> OnboardingProfileStage(
                        palette = palette,
                        userName = userName,
                        onNameChange = { userName = it.take(40) },
                        onContinue = {
                            if (userName.isNotBlank()) profile.setName(userName)
                            stage = 2
                        },
                    )
                    2 -> OnboardingMandatoryLockStage(
                        palette = palette,
                        deviceLockAvailable = deviceLockAvailable,
                        appLockVerified = appLockVerified,
                        statusMessage = appLockMessage,
                        onOpenSecuritySettings = onOpenSecuritySettings,
                        onVerifyAppLock = {
                            appLockMessage = null
                            onSetAppLock(true) { ok, msg ->
                                if (ok) {
                                    appLockVerified = true
                                    appLockMessage = null
                                    stage = if (jumpToBackupAfterLock) 4 else 3
                                    jumpToBackupAfterLock = false
                                } else {
                                    appLockMessage = msg
                                }
                            }
                        },
                        onContinue = {
                            stage = if (jumpToBackupAfterLock) 4 else 3
                            jumpToBackupAfterLock = false
                        },
                    )
                    3 -> OnboardingPermissionsStage(
                        palette = palette,
                        onContinue = { stage = 4 },
                    )
                    4 -> OnboardingBackupAndReadyStage(
                        palette = palette,
                        userName = userName,
                        statusAccount = status.account,
                        compatibleBackup = compatibleBackup,
                        isBusy = isBusy,
                        isLegacyImporting = legacyImport.working,
                        restoredComplete = restoredComplete,
                        errorMessage = vm.error,
                        onConnectGoogle = { connect() },
                        onRestoreBackup = { b -> restoreDialogItem = b },
                        onStartLegacyImport = legacyImport.start,
                        onStartFresh = {
                            if (status.account == null && !restoredComplete) {
                                prefs.markDeferredDriveSetup()
                            }
                            completeOnboarding(false)
                        },
                        onStartTour = {
                            if (status.account == null && !restoredComplete) {
                                prefs.markDeferredDriveSetup()
                            }
                            completeOnboarding(true)
                        },
                    )
                }
            }
        }
    }

    // Restore Confirmation Dialog
    restoreDialogItem?.let {
        AlertDialog(
            onDismissRequest = { restoreDialogItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Restore this backup?", color = RecallTextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Your current local Recall data will be replaced with this cloud backup.", color = RecallTextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toRestore = restoreDialogItem
                        restoreDialogItem = null
                        if (toRestore != null) vm.restoreBackup(toRestore) {}
                    },
                    enabled = !isBusy,
                ) { Text("Restore", color = palette.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { restoreDialogItem = null }) { Text("Cancel", color = RecallTextSecondary) }
            },
        )
    }

    // Cloud Backup Passphrase Prompt Dialog
    vm.passphrasePromptBackup?.let { item ->
        var inputPassphrase by remember { mutableStateOf("") }
        var showPassword by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = {
                inputPassphrase = ""
                vm.dismissPassphrasePrompt()
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Enter Backup Passphrase", color = RecallTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "This cloud backup is protected by an encryption passphrase. Enter it below to unlock and restore.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RecallTextSecondary,
                    )
                    OutlinedTextField(
                        value = inputPassphrase,
                        onValueChange = { inputPassphrase = it },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPassword) "Hide" else "Show",
                                    tint = RecallTextSecondary,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (vm.error != null) {
                        Text(vm.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = RecallError)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val chars = inputPassphrase.toCharArray()
                        inputPassphrase = ""
                        vm.restoreBackup(item, chars) {}
                    },
                    enabled = inputPassphrase.isNotBlank() && !isBusy,
                ) {
                    Text("Unlock & Restore", color = palette.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    inputPassphrase = ""
                    vm.dismissPassphrasePrompt()
                }) {
                    Text("Cancel", color = RecallTextSecondary)
                }
            },
        )
    }
}

// ===================================================================================================
// STAGE 0: WELCOME — Expressive morphing vault hero + orbiting colorful section chips
// ===================================================================================================
@Composable
private fun OnboardingWelcomeStage(
    palette: StagePalette,
    onGetStarted: () -> Unit,
    onHasBackup: () -> Unit,
) {
    val motion = rememberInfiniteTransition(label = "welcomeHero")
    val spin by motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Restart),
        label = "scallopSpin",
    )
    val floatPhase by motion.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "badgeFloat",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(6.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            StaggeredEntrance(index = 0, key = "welcome") {
                Box(
                    modifier = Modifier.size(196.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Rotating organic Material You Expressive 4-lobe scallop bloom
                    Canvas(
                        modifier = Modifier
                            .size(164.dp)
                            .graphicsLayer { rotationZ = spin }
                    ) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val lobeOffset = size.width * 0.145f
                        val lobeRadius = size.width * 0.285f
                        drawCircle(Color(0xFF1A2D5E), lobeRadius, Offset(cx - lobeOffset, cy))
                        drawCircle(Color(0xFF1A2D5E), lobeRadius, Offset(cx + lobeOffset, cy))
                        drawCircle(Color(0xFF282461), lobeRadius, Offset(cx, cy - lobeOffset))
                        drawCircle(Color(0xFF282461), lobeRadius, Offset(cx, cy + lobeOffset))
                    }

                    // Center squircle emblem (zero white glare)
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(palette.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = palette.onPrimary,
                            modifier = Modifier.size(42.dp),
                        )
                    }

                    // Gently floating colorful section medallions
                    OrbitChip(
                        icon = Icons.Outlined.ReceiptLong,
                        bg = Color(0xFF10453E),
                        tint = Color(0xFF63EECA),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = 8.dp, y = (12 + sin(floatPhase) * 5).dp),
                    )
                    OrbitChip(
                        icon = Icons.Outlined.Description,
                        bg = Color(0xFF153B63),
                        tint = Color(0xFF74C7FF),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-8).dp, y = (16 + cos(floatPhase) * 5).dp),
                    )
                    OrbitChip(
                        icon = Icons.Outlined.VpnKey,
                        bg = Color(0xFF4D2258),
                        tint = Color(0xFFF8A5EA),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = 12.dp, y = (-12 + cos(floatPhase) * 5).dp),
                    )
                    OrbitChip(
                        icon = Icons.Outlined.CreditCard,
                        bg = Color(0xFF4F3816),
                        tint = Color(0xFFFFCA78),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-12).dp, y = (-10 + sin(floatPhase) * 5).dp),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StaggeredEntrance(index = 1, key = "welcome") {
                    Surface(
                        shape = CircleShape,
                        color = palette.container,
                    ) {
                        Text(
                            text = "PRIVATE · ON-DEVICE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp,
                            ),
                            color = palette.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
                StaggeredEntrance(index = 2, key = "welcome") {
                    Text(
                        text = "Welcome to Recall",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 32.sp,
                            letterSpacing = (-0.6).sp,
                        ),
                        color = RecallTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                }
                StaggeredEntrance(index = 3, key = "welcome") {
                    Text(
                        text = "Receipts, documents, passwords, cards, and reminders — encrypted privately on your phone.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        ),
                        color = RecallTextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
            }
        }

        StaggeredEntrance(index = 4, key = "welcome", modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TranslucentPillButton(
                    text = "Get Started",
                    onClick = onGetStarted,
                    accentColor = palette.primary,
                    contentColor = palette.onPrimary,
                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryPillButton(
                    text = "Restore from backup",
                    onClick = onHasBackup,
                    icon = Icons.Outlined.CloudDone,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun OrbitChip(
    icon: ImageVector,
    bg: Color,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
    }
}

// ===================================================================================================
// STAGE 1: PROFILE NAME (No theme/Dynamic Color picker — curated deeper-dark palette is locked)
// ===================================================================================================
@Composable
private fun OnboardingProfileStage(
    palette: StagePalette,
    userName: String,
    onNameChange: (String) -> Unit,
    onContinue: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val trimmed = userName.trim()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(Modifier.height(6.dp))

            StaggeredEntrance(index = 0, key = "profile") {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(palette.container),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = trimmed.firstOrNull()?.uppercaseChar()?.toString(),
                        transitionSpec = {
                            (scaleIn(spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)) + fadeIn())
                                .togetherWith(scaleOut() + fadeOut())
                        },
                        label = "avatarInitial",
                    ) { initial ->
                        if (initial != null) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = palette.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }
                }
            }

            StaggeredEntrance(index = 1, key = "profile") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "What should we call you?",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = RecallTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Used to personalize your vault and pre-fill cardholder details when scanning cards.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = RecallTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            StaggeredEntrance(index = 2, key = "profile", modifier = Modifier.fillMaxWidth()) {
                ExpressiveTonalCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 380f)),
                    containerColor = Color(0xFF131B2E),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "YOUR NAME",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.1.sp,
                            ),
                            color = palette.primary,
                        )
                        OutlinedTextField(
                            value = userName,
                            onValueChange = onNameChange,
                            placeholder = {
                                Text("Enter your name or nickname", color = RecallTextSecondary.copy(alpha = 0.65f))
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Person,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    onContinue()
                                }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = Color(0xFF283452),
                                focusedContainerColor = Color(0xFF0C111E),
                                unfocusedContainerColor = Color(0xFF0C111E),
                                focusedTextColor = RecallTextPrimary,
                                unfocusedTextColor = RecallTextPrimary,
                                cursorColor = palette.primary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AnimatedVisibility(
                            visible = trimmed.isNotEmpty(),
                            enter = fadeIn(tween(240)) + expandVertically(spring(dampingRatio = 0.8f, stiffness = 400f)),
                            exit = fadeOut(tween(180)) + shrinkVertically(tween(180)),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = palette.container,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        "Ready to build your vault, $trimmed.",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        TranslucentPillButton(
            text = if (trimmed.isEmpty()) "Continue without name" else "Continue",
            onClick = {
                focusManager.clearFocus()
                keyboard?.hide()
                onContinue()
            },
            accentColor = palette.primary,
            contentColor = palette.onPrimary,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ===================================================================================================
// STAGE 2: MANDATORY APP LOCK SETUP (Blocks progression until verified; requires device screen lock)
// ===================================================================================================
@Composable
private fun OnboardingMandatoryLockStage(
    palette: StagePalette,
    deviceLockAvailable: Boolean,
    appLockVerified: Boolean,
    statusMessage: String?,
    onOpenSecuritySettings: () -> Unit,
    onVerifyAppLock: () -> Unit,
    onContinue: () -> Unit,
) {
    val badgeBg by animateColorAsState(
        targetValue = when {
            appLockVerified -> Color(0xFF10453E)
            !deviceLockAvailable -> Color(0xFF541C24)
            else -> palette.container
        },
        animationSpec = tween(350),
        label = "lockBadgeBg",
    )
    val badgeTint by animateColorAsState(
        targetValue = when {
            appLockVerified -> Color(0xFF63EECA)
            !deviceLockAvailable -> Color(0xFFFF9AA4)
            else -> palette.primary
        },
        animationSpec = tween(350),
        label = "lockBadgeTint",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            StaggeredEntrance(index = 0, key = "lock") {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when {
                            appLockVerified -> Icons.Outlined.VerifiedUser
                            !deviceLockAvailable -> Icons.Outlined.GppMaybe
                            else -> Icons.Outlined.Fingerprint
                        },
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(42.dp),
                    )
                }
            }

            StaggeredEntrance(index = 1, key = "lock") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = badgeBg,
                    ) {
                        Text(
                            text = when {
                                appLockVerified -> "APP LOCK VERIFIED"
                                !deviceLockAvailable -> "SCREEN LOCK REQUIRED"
                                else -> "REQUIRED FOR YOUR VAULT"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.1.sp,
                            ),
                            color = badgeTint,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    Text(
                        text = if (deviceLockAvailable) "Mandatory App Lock" else "Set up a Screen Lock",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = RecallTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = if (deviceLockAvailable) {
                            "Recall locks automatically every time you leave the app so your passwords, cards, and documents stay private."
                        } else {
                            "To keep your vault secure, Recall requires a device PIN, pattern, password, or biometric lock before you can continue."
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = RecallTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            StaggeredEntrance(index = 2, key = "lock", modifier = Modifier.fillMaxWidth()) {
                ExpressiveTonalCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = Color(0xFF131B2E),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SecurityHighlightRow(
                            icon = Icons.Outlined.Fingerprint,
                            iconBg = Color(0xFF21265C),
                            iconTint = Color(0xFFAAB3FF),
                            title = "Biometrics & device PIN",
                            subtitle = "Uses your phone's hardware-backed screen lock.",
                        )
                        SecurityHighlightRow(
                            icon = Icons.Outlined.Lock,
                            iconBg = Color(0xFF10453E),
                            iconTint = Color(0xFF63EECA),
                            title = "Instant background lock",
                            subtitle = "Automatically protects your vault when switching apps.",
                        )
                        SecurityHighlightRow(
                            icon = Icons.Outlined.Shield,
                            iconBg = Color(0xFF153B63),
                            iconTint = Color(0xFF74C7FF),
                            title = "100% on-device privacy",
                            subtitle = "No accounts, tracking, or telemetry — ever.",
                        )
                    }
                }
            }

            if (statusMessage != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF471C24),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = Color(0xFFFFB2B8),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                appLockVerified -> {
                    TranslucentPillButton(
                        text = "Continue",
                        onClick = onContinue,
                        accentColor = Color(0xFF5CE8C4),
                        contentColor = Color(0xFF00382C),
                        icon = Icons.Outlined.Check,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                !deviceLockAvailable -> {
                    TranslucentPillButton(
                        text = "Open Security Settings",
                        onClick = onOpenSecuritySettings,
                        accentColor = Color(0xFFFF8F9B),
                        contentColor = Color(0xFF4A0A12),
                        icon = Icons.Outlined.Security,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryPillButton(
                        text = "I've set it up — Verify",
                        onClick = onVerifyAppLock,
                        icon = Icons.Outlined.Fingerprint,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    TranslucentPillButton(
                        text = "Verify & Activate App Lock",
                        onClick = onVerifyAppLock,
                        accentColor = palette.primary,
                        contentColor = palette.onPrimary,
                        icon = Icons.Outlined.Fingerprint,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SecurityHighlightRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = RecallTextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = RecallTextSecondary,
            )
        }
    }
}

// ===================================================================================================
// STAGE 3: ESSENTIAL PERMISSIONS (Live status checks with expressive animated badges)
// ===================================================================================================
@Composable
private fun OnboardingPermissionsStage(
    palette: StagePalette,
    onContinue: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationsGranted = remember(tick) {
        if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val cameraGranted = remember(tick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val photosGranted = remember(tick) {
        com.recall.app.screenshots.ScreenshotSyncWorker.hasPermission(context)
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val photosLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val granted = if (Build.VERSION.SDK_INT >= 33) {
            results[Manifest.permission.READ_MEDIA_IMAGES] == true
        } else {
            results[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        if (granted) {
            com.recall.app.screenshots.ScreenshotSyncWorker.setEnabled(context, true)
        }
        tick++
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            StaggeredEntrance(index = 0, key = "perms") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Essential Permissions",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = RecallTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Allow what you want now — you can change any permission later in Settings.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = RecallTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            StaggeredEntrance(index = 1, key = "perms", modifier = Modifier.fillMaxWidth()) {
                PermissionCardRow(
                    icon = Icons.Outlined.NotificationsActive,
                    iconBg = Color(0xFF571E2E),
                    iconTint = Color(0xFFFF9AA4),
                    title = "Notifications",
                    subtitle = "Reminders, alarms & renewal alerts",
                    granted = notificationsGranted,
                    onRequest = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
            }

            StaggeredEntrance(index = 2, key = "perms", modifier = Modifier.fillMaxWidth()) {
                PermissionCardRow(
                    icon = Icons.Outlined.CameraAlt,
                    iconBg = Color(0xFF153B63),
                    iconTint = Color(0xFF74C7FF),
                    title = "Camera",
                    subtitle = "Scan receipts, cards & quick snaps",
                    granted = cameraGranted,
                    onRequest = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                )
            }

            StaggeredEntrance(index = 3, key = "perms", modifier = Modifier.fillMaxWidth()) {
                PermissionCardRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    iconBg = Color(0xFF10453E),
                    iconTint = Color(0xFF63EECA),
                    title = "Photos & Screenshots",
                    subtitle = "Auto-import new screenshots to Captures",
                    granted = photosGranted,
                    onRequest = {
                        val perms = if (Build.VERSION.SDK_INT >= 33) {
                            arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
                        } else {
                            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                        photosLauncher.launch(perms)
                    },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        TranslucentPillButton(
            text = "Continue",
            onClick = onContinue,
            accentColor = palette.primary,
            contentColor = palette.onPrimary,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PermissionCardRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    granted: Boolean,
    onRequest: () -> Unit,
) {
    ExpressiveTonalCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (granted) Color(0xFF0F2625) else Color(0xFF131B2E),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (granted) Color(0xFF10453E) else iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (granted) Icons.Outlined.Check else icon,
                    contentDescription = null,
                    tint = if (granted) Color(0xFF63EECA) else iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                    color = RecallTextPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = RecallTextSecondary,
                )
            }
            if (granted) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF10453E),
                ) {
                    Text(
                        text = "Allowed",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF63EECA),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            } else {
                Surface(
                    onClick = onRequest,
                    shape = CircleShape,
                    color = Color(0xFF1F2B46),
                ) {
                    Text(
                        text = "Allow",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF9AC0FF),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

// ===================================================================================================
// STAGE 4: CLOUD DRIVE / LEGACY BACKUP RESTORE OR START FRESH
// ===================================================================================================
@Composable
private fun OnboardingBackupAndReadyStage(
    palette: StagePalette,
    userName: String,
    statusAccount: String?,
    compatibleBackup: CloudBackup?,
    isBusy: Boolean,
    isLegacyImporting: Boolean,
    restoredComplete: Boolean,
    errorMessage: String?,
    onConnectGoogle: () -> Unit,
    onRestoreBackup: (CloudBackup) -> Unit,
    onStartLegacyImport: () -> Unit,
    onStartFresh: () -> Unit,
    onStartTour: () -> Unit,
) {
    val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val greetingName = userName.trim().ifBlank { "there" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            StaggeredEntrance(index = 0, key = "backup") {
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(palette.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (restoredComplete) Icons.Outlined.CheckCircle else Icons.Outlined.CloudDone,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }

            StaggeredEntrance(index = 1, key = "backup") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (restoredComplete) "Welcome back, $greetingName!" else "Backup & Restore",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = RecallTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = if (restoredComplete) {
                            "Your vault has been restored completely and protected with App Lock."
                        } else {
                            "Connect encrypted Google Drive backup, import a .recall file, or start fresh right away."
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = RecallTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            if (isBusy || isLegacyImporting) {
                LinearProgressIndicator(
                    color = palette.primary,
                    trackColor = Color(0xFF1B243A),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape),
                )
            }

            if (!restoredComplete) {
                // Google Drive Cloud Backup card
                StaggeredEntrance(index = 2, key = "backup", modifier = Modifier.fillMaxWidth()) {
                    ExpressiveTonalCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = Color(0xFF131B2E),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF10453E)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.CloudUpload,
                                        contentDescription = null,
                                        tint = Color(0xFF63EECA),
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Google Drive Backup",
                                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                                        color = RecallTextPrimary,
                                    )
                                    Text(
                                        statusAccount ?: "Zero-knowledge encrypted backups in your Drive",
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = if (statusAccount != null) Color(0xFF63EECA) else RecallTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (statusAccount == null) {
                                SecondaryPillButton(
                                    text = "Connect Google Drive",
                                    onClick = onConnectGoogle,
                                    enabled = !isBusy && !isLegacyImporting,
                                    containerColor = Color(0xFF10453E),
                                    contentColor = Color(0xFF63EECA),
                                    icon = Icons.Outlined.CloudDone,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else if (compatibleBackup != null) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF0E302C),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            "Backup found · ${dateFmt.format(Date(compatibleBackup.createdAt))}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = Color(0xFF63EECA),
                                        )
                                        TranslucentPillButton(
                                            text = "Restore Cloud Backup",
                                            onClick = { onRestoreBackup(compatibleBackup) },
                                            accentColor = Color(0xFF5CE8C4),
                                            contentColor = Color(0xFF00382C),
                                            enabled = !isBusy,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    "Connected · Automatic encrypted backups are ready.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF63EECA),
                                )
                            }
                        }
                    }
                }

                // Legacy .recall File Backup Card
                StaggeredEntrance(index = 3, key = "backup", modifier = Modifier.fillMaxWidth()) {
                    ExpressiveTonalCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = Color(0xFF131B2E),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF153B63)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.FileDownload,
                                        contentDescription = null,
                                        tint = Color(0xFF74C7FF),
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Legacy File Restore",
                                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                                        color = RecallTextPrimary,
                                    )
                                    Text(
                                        "Import an encrypted .recall backup from storage",
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = RecallTextSecondary,
                                    )
                                }
                            }
                            SecondaryPillButton(
                                text = "Import .recall file",
                                onClick = onStartLegacyImport,
                                enabled = !isBusy && !isLegacyImporting,
                                icon = Icons.Outlined.FileDownload,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF471C24),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = RecallWarning,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TranslucentPillButton(
                text = if (restoredComplete) "Enter Recall" else "Start Fresh & Enter Recall",
                onClick = onStartFresh,
                accentColor = palette.primary,
                contentColor = palette.onPrimary,
                icon = Icons.Outlined.Check,
                enabled = !isBusy && !isLegacyImporting,
                modifier = Modifier.fillMaxWidth(),
            )
            SecondaryPillButton(
                text = "Take a Quick Tour",
                onClick = onStartTour,
                icon = Icons.Outlined.AutoAwesome,
                enabled = !isBusy && !isLegacyImporting,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
