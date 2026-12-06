package com.recall.app

import kotlinx.coroutines.launch
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.recall.app.util.SensitiveClipboardHelper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.recall.app.shortcut.TemporaryClickShortcut
import com.recall.app.reminders.ReminderScheduler
import com.recall.app.widget.QuickActionsWidget
import com.recall.app.ui.navigation.RecallApp
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.RecallTheme
import kotlinx.coroutines.delay

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.recall.app.data.ProtectedSessionManager
import com.recall.app.ui.util.WindowSecureCoordinator

class MainActivity : FragmentActivity() {
    private var appLocked by mutableStateOf(false)
    private var deviceLockAvailable by mutableStateOf(true)
    private var lockPromptResetTick by mutableStateOf(0)
    private var authInProgress by mutableStateOf(false)
    private var authPromptToken: Long = 0L
    private var biometricPrompt: BiometricPrompt? = null
    private val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    private fun isDeviceLockAvailable(): Boolean {
        val manager = BiometricManager.from(this)
        val availability = manager.canAuthenticate(authenticators)
        return availability == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun openDeviceSecuritySettings() {
        (application as RecallApplication).protectedSessionManager.markTransientSystemFlow()
        val intents = buildList {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                add(
                    Intent(android.provider.Settings.ACTION_BIOMETRIC_ENROLL).apply {
                        putExtra(android.provider.Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, authenticators)
                    }
                )
            }
            add(Intent(android.app.admin.DevicePolicyManager.ACTION_SET_NEW_PASSWORD))
            add(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
        }
        for (candidate in intents) {
            try {
                startActivity(candidate)
                return
            } catch (_: Exception) {
                // Fall through to next settings screen
            }
        }
    }

    private fun cancelActivePrompt(app: RecallApplication) {
        authPromptToken++
        runCatching { biometricPrompt?.cancelAuthentication() }
        biometricPrompt = null
        if (authInProgress) {
            authInProgress = false
            app.protectedSessionManager.endAuthPrompt()
        }
    }

    private fun authenticate(
        forceRestart: Boolean = false,
        continuation: (Boolean) -> Unit,
    ) {
        val app = application as RecallApplication
        try {
            val available = isDeviceLockAvailable()
            deviceLockAvailable = available
            if (!available) {
                cancelActivePrompt(app)
                continuation(false)
                return
            }
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                continuation(false)
                return
            }
            if (authInProgress) {
                if (!forceRestart) {
                    return
                }
                // User tapped Unlock while a prior prompt may have been dropped/cancelled by Android.
                // Cleanly invalidate the stale prompt token and launch a fresh BiometricPrompt.
                cancelActivePrompt(app)
            }
            val token = ++authPromptToken
            authInProgress = true
            app.protectedSessionManager.beginAuthPrompt()
            val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (token != authPromptToken) return
                    authInProgress = false
                    biometricPrompt = null
                    app.protectedSessionManager.endAuthPrompt()
                    app.protectedSessionManager.markAppSessionUnlocked()
                    continuation(true)
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (token != authPromptToken) return
                    authInProgress = false
                    biometricPrompt = null
                    app.protectedSessionManager.endAuthPrompt()
                    continuation(false)
                }
            })
            biometricPrompt = prompt
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Recall")
                .setSubtitle("Confirm your identity to continue")
                .setAllowedAuthenticators(authenticators)
                .build()
            prompt.authenticate(info)
        } catch (_: Exception) {
            cancelActivePrompt(app)
            continuation(false)
        }
    }

    /**
     * Set when the activity is opened from a reminder notification.
     * Consumed once by RecallApp.
     */
    private var openReminderId by mutableStateOf<Long?>(null)

    /**
     * Set when opened from the Quick Settings Remember tile.
     * Consumed once by RecallApp.
     */
    private var openAddThing by mutableStateOf(false)
    private var openTemporaryClick by mutableStateOf(false)
    /** Set when a button on the 4x2 widget is tapped. Consumed once by RecallApp. */
    private var openWidgetDestination by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as RecallApplication
        val onboarding = com.recall.app.data.OnboardingPreferences(this)
        deviceLockAvailable = isDeviceLockAvailable()
        // App Lock is 100% mandatory on fresh launches / after closing Recall.
        // While the live app task stays open (Recent Apps, permissions, pickers, rotation),
        // ProtectedSessionManager preserves the authenticated session.
        appLocked = onboarding.completed && !app.protectedSessionManager.isAppSessionUnlocked

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        // Only handle launch intents on a fresh launch.
        // Rotation/process restoration should not navigate again.
        if (savedInstanceState == null) {
            openReminderId = reminderIdFrom(intent)
            openAddThing = isRememberTile(intent)
            val isAlarmAction = intent?.action == android.provider.AlarmClock.ACTION_SET_ALARM ||
                    intent?.action == android.provider.AlarmClock.ACTION_SHOW_ALARMS
            openWidgetDestination = if (isAlarmAction) com.recall.app.ui.navigation.Routes.REMINDERS else widgetDestinationFrom(intent)
        }
        // Preserve an unconsumed shortcut while onboarding/recovery or rotation delays navigation.
        openTemporaryClick = savedInstanceState?.getBoolean("openTemporaryClick")
            ?: (intent?.action == TemporaryClickShortcut.ACTION_OPEN)

        setContent {
            val currentTheme by app.appThemePreferences.theme.collectAsState(initial = app.appThemePreferences.currentTheme.value)
            RecallTheme(
                theme = currentTheme,
                dynamicColor = false,
            ) {
                androidx.compose.runtime.DisposableEffect(Unit) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    )
                    onDispose {}
                }
                val ready by app.backupReady.collectAsState()
                val recoveryFailed by app.backupRecoveryFailed.collectAsState()
                val maintenance by app.backupRepository.maintenance.collectAsState()

                var onboardingComplete by remember { mutableStateOf(onboarding.completed) }
                var echoIntroSeen by remember { mutableStateOf(onboarding.echoIntroSeen) }
                var activeGuidedTour by rememberSaveable { mutableStateOf(false) }
                var showIntro by rememberSaveable {
                    mutableStateOf(savedInstanceState == null && !openTemporaryClick)
                }
                // The heavy first composition of the app used to run in the middle of the opening animation and froze it
                // for about a second. It now starts once the animation has finished moving (the finished logo is held on
                // screen while the app loads), so the animation itself never stutters.
                var introMotionDone by remember { mutableStateOf(false) }

                val focusManager = LocalFocusManager.current
                val keyboardController = LocalSoftwareKeyboardController.current
                val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
                var autoPromptedForLock by remember { mutableStateOf(false) }

                androidx.compose.runtime.LaunchedEffect(appLocked, lockPromptResetTick) {
                    if (!appLocked) {
                        autoPromptedForLock = false
                        WindowSecureCoordinator.release(window, SECURE_TOKEN_APP_LOCK)
                    } else {
                        autoPromptedForLock = false
                        WindowSecureCoordinator.acquire(window, SECURE_TOKEN_APP_LOCK)
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        runCatching {
                            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                            val token = window.decorView.windowToken
                            if (token != null) imm?.hideSoftInputFromWindow(token, 0)
                        }
                    }
                }

                androidx.compose.runtime.LaunchedEffect(appLocked, deviceLockAvailable, lifecycleState, lockPromptResetTick) {
                    if (ProtectedSessionManager.shouldAutoPromptAppLock(
                            appLocked = appLocked,
                            deviceLockAvailable = deviceLockAvailable,
                            isLifecycleResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED),
                            hasAutoPrompted = autoPromptedForLock,
                            authInProgress = authInProgress,
                        )
                    ) {
                        autoPromptedForLock = true
                        authenticate(forceRestart = false) { success ->
                            if (success) {
                                WindowSecureCoordinator.release(window, SECURE_TOKEN_APP_LOCK)
                                appLocked = false
                            }
                        }
                    }
                }

                if (!ready) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),contentAlignment=Alignment.Center) {
                        Text(if(recoveryFailed) "Recall couldn't safely recover an interrupted restore. Free up device storage and reopen Recall. Your recovery journal has been retained."
                        else "Opening Recall...",modifier=Modifier.padding(24.dp),color=RecallTextPrimary)
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                        // Today and the other tabs are prepared behind the opening animation, so the app is already
                        // loaded when the animation fades away (before, it only started loading after the animation).
                        if (onboardingComplete && echoIntroSeen && (!showIntro || introMotionDone)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (appLocked) {
                                            Modifier
                                                .clearAndSetSemantics { }
                                                .pointerInput(Unit) {
                                                    awaitPointerEventScope {
                                                        while (true) {
                                                            awaitPointerEvent(PointerEventPass.Initial)
                                                                .changes.forEach { it.consume() }
                                                        }
                                                    }
                                                }
                                        } else Modifier
                                    )
                            ) {
                                RecallApp(
                                    initialGuidedTour = activeGuidedTour,
                                    onGuidedTourFinished = { activeGuidedTour = false },
                                    preloadTabs = !showIntro,
                                    onSetAppLock = { enabled, result -> setAppLockEnabled(enabled, result) },
                                    openReminderId = if (appLocked) null else openReminderId,
                                    openAddThing = if (appLocked) false else openAddThing,
                                    openTemporaryClick = if (appLocked) false else openTemporaryClick,
                                    openWidgetDestination = if (appLocked) null else openWidgetDestination,
                                    onOpenWidgetDestinationHandled = {
                                        openWidgetDestination = null
                                        if (intent?.action == QuickActionsWidget.ACTION_OPEN ||
                                            intent?.action == ACTION_OPEN_CARD_SHORTCUT
                                        ) {
                                            intent.action = null
                                            intent.removeExtra(QuickActionsWidget.EXTRA_DESTINATION)
                                        }
                                    },
                                    onOpenTemporaryClickHandled = {
                                        openTemporaryClick = false
                                        if (intent?.action == TemporaryClickShortcut.ACTION_OPEN) intent.action = null
                                    },

                                    onOpenAddThingHandled = {
                                        openAddThing = false

                                        if (
                                            intent?.action ==
                                            "com.recall.app.action.REMEMBER_THING"
                                        ) {
                                            intent.action = null
                                        }
                                    },

                                    onOpenReminderHandled = {
                                        openReminderId = null

                                        intent?.removeExtra(
                                            ReminderScheduler.EXTRA_REMINDER_ID
                                        )
                                    },
                                )
                            }
                        }
                        if (showIntro) {

                            RecallOpeningAnimation(
                                onMotionDone = { introMotionDone = true },
                                onFinished = {
                                    showIntro = false
                                }
                            )

                        } else if (!onboardingComplete) {
                            com.recall.app.ui.screens.RecallOnboarding(
                                prefs = onboarding,
                                deviceLockAvailable = deviceLockAvailable,
                                onOpenSecuritySettings = { openDeviceSecuritySettings() },
                                onSetAppLock = { enabled, result -> setAppLockEnabled(enabled, result) },
                            ) { startTour ->
                                onboardingComplete = true
                                echoIntroSeen = true
                                onboarding.markEchoIntroSeen()
                                onboarding.markUpdateTipsSeen()
                                activeGuidedTour = startTour
                            }
                        } else if (!echoIntroSeen) {
                            com.recall.app.ui.echo.MeetEchoIntro(onFinished = { onboarding.markEchoIntroSeen(); echoIntroSeen = true })
                        }
                    }
                }
                maintenance?.let { text -> androidx.compose.material3.AlertDialog(onDismissRequest={},
                    properties=androidx.compose.ui.window.DialogProperties(securePolicy=androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
                    title={Text("Google Drive Backup")},text={Column { Text(text);Spacer(Modifier.height(12.dp));androidx.compose.material3.LinearProgressIndicator() }},
                    confirmButton={ if(!text.startsWith("Restoring")) androidx.compose.material3.TextButton(onClick={app.backupRepository.cancelOperation()}){Text("Cancel")} }) }
                if (appLocked) {
                    com.recall.app.ui.components.AppLockOverlay(
                        onUnlock = {
                            deviceLockAvailable = isDeviceLockAvailable()
                            authenticate(forceRestart = true) { success ->
                                if (success) {
                                    WindowSecureCoordinator.release(window, SECURE_TOKEN_APP_LOCK)
                                    appLocked = false
                                }
                            }
                        },
                        deviceLockAvailable = deviceLockAvailable,
                        onOpenSecuritySettings = { openDeviceSecuritySettings() },
                    )
                }
            }
        }
    }

    /**
     * Called when Recall is already running and the user opens
     * it again through a reminder notification or Quick Settings tile.
     */
    override fun onResume() {
        super.onResume()
        val app = application as RecallApplication
        app.protectedSessionManager.consumeTransientSystemFlowOnResume()
        SensitiveClipboardHelper.checkAndClear(this)
        com.recall.app.reminders.FullScreenAlertHelper.markPermissionChecked(this)
        val availableNow = isDeviceLockAvailable()
        val becameAvailable = !deviceLockAvailable && availableNow
        deviceLockAvailable = availableNow
        val onboardingDone = com.recall.app.data.OnboardingPreferences(this).completed
        if (onboardingDone && !app.protectedSessionManager.isAppSessionUnlocked) {
            appLocked = true
            if (becameAvailable) {
                lockPromptResetTick++
            }
        }
        // Housekeeping: not while Today is still being built on a cold start.
        app.appScope.launch { try { delay(3_000); app.dropRepository.cleanupExpired() } catch (_: Exception) {} }
        // Keeps the widget's device-theme colours (wallpaper, light/dark) current on Android 12 and 13.
        // Off the main thread: it used to run in the middle of the first frame.
        val appContext = applicationContext
        app.appScope.launch { runCatching { com.recall.app.widget.QuickActionsWidget.refresh(appContext) } }
    }

    override fun onStop() {
        // Do NOT lock on Recent Apps or temporary in-app switches while the task remains alive.
        // Sensitive screens stay private in Recents via FLAG_SECURE (WindowSecureCoordinator).
        super.onStop()
    }

    override fun onDestroy() {
        val app = application as RecallApplication
        cancelActivePrompt(app)
        WindowSecureCoordinator.release(window, SECURE_TOKEN_APP_LOCK)
        if (ProtectedSessionManager.shouldLockOnActivityDestroy(isFinishing, isChangingConfigurations)) {
            app.protectedSessionManager.lockOnAppClosed()
        }
        super.onDestroy()
    }

    fun setAppLockEnabled(enabled: Boolean, onResult: (Boolean, String?) -> Unit) {
        if (!enabled) {
            onResult(false, "App Lock is mandatory and cannot be turned off.")
            return
        }
        val available = isDeviceLockAvailable()
        deviceLockAvailable = available
        if (!available) {
            onResult(false, "Set up a screen lock or biometric in Android Settings to continue.")
            return
        }
        authenticate(forceRestart = true) { success ->
            if (success) {
                (application as RecallApplication).appLockPreferences.setEnabled(true)
                WindowSecureCoordinator.release(window, SECURE_TOKEN_APP_LOCK)
                appLocked = false
                onResult(true, null)
            } else {
                onResult(false, "Authentication was cancelled or unsuccessful. Please verify to continue.")
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)

        setIntent(intent)

        openReminderId = reminderIdFrom(intent)

        if (isRememberTile(intent)) {
            openAddThing = true
        }
        if (intent.action == TemporaryClickShortcut.ACTION_OPEN) {
            openTemporaryClick = true
        }
        widgetDestinationFrom(intent)?.let { openWidgetDestination = it }
    }

    private fun widgetDestinationFrom(intent: Intent?): String? =
        if (intent?.action == QuickActionsWidget.ACTION_OPEN || intent?.action == ACTION_OPEN_CARD_SHORTCUT) {
            intent.getStringExtra(QuickActionsWidget.EXTRA_DESTINATION)
        } else null

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("openTemporaryClick", openTemporaryClick)
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val SECURE_TOKEN_APP_LOCK = "main_app_lock"
        const val ACTION_OPEN_CARD_SHORTCUT = "com.recall.app.action.OPEN_CARD_SHORTCUT"
    }

    private fun isRememberTile(intent: Intent?): Boolean {
        return intent?.action == "com.recall.app.action.REMEMBER_THING"
    }

    private fun reminderIdFrom(intent: Intent?): Long? {
        return intent
            ?.getLongExtra(
                ReminderScheduler.EXTRA_REMINDER_ID,
                -1L
            )
            ?.takeIf {
                it >= 0
            }
    }
}

private val IntroEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

// Timeline of the opening animation, in milliseconds of animation time.
private const val IntroGlowEnd = 1100f
private const val IntroLogoStart = 120f
private const val IntroLogoEnd = 870f
private const val IntroSheenStart = 700f
private const val IntroSheenEnd = 1400f
private const val IntroNameStart = 900f
private const val IntroNameEnd = 1600f
private const val IntroTagStart = 1050f
private const val IntroTagEnd = 1750f

private fun introProgress(t: Float, start: Float, end: Float, easing: androidx.compose.animation.core.Easing): Float =
    easing.transform(((t - start) / (end - start)).coerceIn(0f, 1f))

@Composable
private fun RecallOpeningAnimation(
    onMotionDone: () -> Unit,
    onFinished: () -> Unit
) {
    // Bloom + sheen: a soft glow grows behind the logo, the logo eases in, one band of light sweeps across the glass,
    // then the name and the tagline rise in. It always ends on the exact logo image.
    //
    // Everything is driven by ONE clock that advances with the frames that are really drawn, and a single slow frame can
    // only move it forward by a few milliseconds. Before, every part ran on its own wall-clock timer, so any stall
    // (the app loading behind the animation) made the light sweep get skipped and the name and tagline pop in late.
    val clock = remember { mutableStateOf(0f) }
    val screenAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            onFinished()
            return@LaunchedEffect
        }

        var last = withFrameNanos { it }
        var t = 0f
        while (t < IntroTagEnd) {
            val now = withFrameNanos { it }
            t += ((now - last) / 1_000_000f).coerceIn(0f, 24f)
            last = now
            clock.value = t
        }

        // The animation has finished moving: now let the app compose behind it. The finished logo stays on screen
        // while that happens, and a few frames later the app is on screen too, so the fade reveals a ready app.
        onMotionDone()
        repeat(3) { withFrameNanos { } }
        delay(250)
        screenAlpha.animateTo(0f, tween(220))
        onFinished()
    }

    val logoWidth = (LocalConfiguration.current.screenWidthDp * 0.62f).dp
    val cs = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxSize()
            // The fade has to wrap the background too, otherwise the intro fades to a flat colour and the app then cuts in.
            .graphicsLayer { alpha = screenAlpha.value }
            .background(cs.background)
            // The app is loading underneath: block touches until the animation is gone.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // The glow blooms outwards from the middle.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val g = introProgress(clock.value, 0f, IntroGlowEnd, IntroEase)
                    alpha = g
                    val sc = 0.6f + 0.4f * g
                    scaleX = sc
                    scaleY = sc
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(cs.primaryContainer.copy(alpha = 0.55f), ComposeColor.Transparent)
                    )
                )
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = cs.onBackground,
                modifier = Modifier.graphicsLayer {
                    val n = introProgress(clock.value, IntroNameStart, IntroNameEnd, IntroEase)
                    alpha = n
                    translationY = (1f - n) * 14.dp.toPx()
                },
            )

            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .width(logoWidth)
                    .aspectRatio(640f / 544f)
            ) {
                Image(
                    painter = painterResource(R.drawable.recall_logo_transparent),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = introProgress(clock.value, IntroLogoStart, IntroLogoEnd, IntroEase)
                            alpha = (p * 1.6f).coerceAtMost(1f)
                            val sc = 0.9f + 0.1f * p
                            scaleX = sc
                            scaleY = sc
                            translationY = (1f - p) * 16.dp.toPx()
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        // One diagonal band of light sweeps over the glass. SrcAtop keeps it on the logo's own pixels.
                        .drawWithContent {
                            drawContent()
                            val t = introProgress(clock.value, IntroSheenStart, IntroSheenEnd, FastOutSlowInEasing)
                            if (t > 0f && t < 1f) {
                                val band = size.width * 0.28f
                                val centre = -band + (size.width + 2f * band) * t
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            ComposeColor.Transparent,
                                            ComposeColor.White.copy(alpha = 0.55f),
                                            ComposeColor.Transparent,
                                        ),
                                        start = Offset(centre - band, 0f),
                                        end = Offset(centre + band, size.height * 0.35f),
                                    ),
                                    blendMode = BlendMode.SrcAtop,
                                )
                            }
                        },
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Never lose what matters.",
                color = cs.primary,
                fontSize = 17.sp,
                letterSpacing = 0.05.em,
                modifier = Modifier.graphicsLayer {
                    val a = introProgress(clock.value, IntroTagStart, IntroTagEnd, IntroEase)
                    alpha = a
                    translationY = (1f - a) * 10.dp.toPx()
                },
            )
        }
    }
}