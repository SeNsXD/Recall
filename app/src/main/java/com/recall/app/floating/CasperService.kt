package com.recall.app.floating

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.app.NotificationCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.recall.app.R
import com.recall.app.RecallApplication
import com.recall.app.ui.navigation.Routes
import com.recall.app.widget.QuickActionsWidget
import com.recall.app.widget.WidgetPopupActivity
import com.recall.app.ui.screens.splitStickyText
import com.recall.app.ui.theme.RecallCategory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.math.abs

/**
 * Opt-in foreground service providing Casper: a floating companion and multi-card deck.
 *
 * Users can hold and move Casper anywhere on screen to quickly jot, view, and organize notes
 * across multiple cards including quick sticky notes and cards present in the Recall Library.
 * Uses NO AccessibilityService. The optional screenshot button uses MediaProjection only for the
 * moment of a capture (see [CasperCaptureActivity] and [CasperCaptureService]); nothing keeps running.
 *
 * While only the edge tab is showing, it can be held and dragged to the other screen edge.
 */
class CasperService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var rootView: FrameLayout
    private lateinit var composeView: ComposeView
    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var prefs: CasperPreferences

    private val lifecycleOwner = OverlayLifecycleOwner()
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // UI state
    private var uiMode by mutableStateOf<CasperUiMode>(CasperUiMode.Active)
    private var isNearCorner by mutableStateOf(false)
    private var isNearLeftEdge by mutableStateOf(true)
    // Multi-Card Deck state
    private var cards by mutableStateOf<List<CasperCard>>(listOf(CasperCard()))
    private var currentCardIndex by mutableIntStateOf(0)
    /** The latest saved sticky notes, newest first (max 3), for the circles in the popup header. */
    private var recentNotes by mutableStateOf<List<CasperRecentNote>>(emptyList())

    // Bubble translucency on inactivity (idle bubble becomes translucent without transforming to edge tab)
    private var isBubbleTranslucent by mutableStateOf(false)
    // True when the user minimized an active floating Sticky Note into the floating ball (preserves draft).
    private var hasMinimizedDraft by mutableStateOf(false)

    // Inactivity timeout: auto-minimize if hideBubble is active (unless a minimized draft ball is parked), else become translucent
    private val inactivityHandler = Handler(Looper.getMainLooper())
    private val autoMinimizeRunnable = Runnable {
        if (uiMode == CasperUiMode.Active) {
            if (prefs.isHideBubble() && !hasMinimizedDraft) {
                minimize()
            } else {
                isBubbleTranslucent = true
                updateGestureExclusion()
            }
        }
    }
    private val INACTIVITY_TIMEOUT_MS = 60_000L

    private fun resetInactivityTimer() {
        inactivityHandler.removeCallbacks(autoMinimizeRunnable)
        if (uiMode == CasperUiMode.Active) {
            inactivityHandler.postDelayed(autoMinimizeRunnable, INACTIVITY_TIMEOUT_MS)
        }
    }

    // Bubble position tracking
    private var bubbleYPx by mutableStateOf(200)

    // Reactive appearance states
    private var arrowAlpha by mutableFloatStateOf(0.70f)
    private var arrowWidthDp by mutableIntStateOf(CasperPreferences.ARROW_WIDTH_DP)
    private var arrowHeightDp by mutableIntStateOf(CasperPreferences.ARROW_HEIGHT_DP)
    private var bubbleSizeDp by mutableIntStateOf(CasperPreferences.BUBBLE_SIZE_DP)
    private var hideBubble by mutableStateOf(false)

    // Drag tracking
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false
    private var touchSlop = 0

    // Edge tab "swipe to open" mode: which side the tab was docked on when the touch started,
    // and whether this gesture already opened Casper (so the rest of the gesture is ignored).
    private var swipeStartNearLeft = false
    private var swipeOpened = false

    /** Opens Casper from the docked edge tab (same action as a tap in tap mode). */
    private fun openFromEdgeTab() {
        if (prefs.isHideBubble()) openStickyNotes() else unminimize()
    }

    private val dragTouchListener = View.OnTouchListener { v, event ->
        if (isBubbleTranslucent) {
            isBubbleTranslucent = false
            updateGestureExclusion()
        }
        resetInactivityTimer()
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (isBubbleTranslucent) {
                    isBubbleTranslucent = false
                    updateGestureExclusion()
                }
                initialX = layoutParams.x
                initialY = layoutParams.y
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                isDragging = false
                isNearCorner = false
                swipeOpened = false
                swipeStartNearLeft = isNearLeftEdge
                true
            }
            MotionEvent.ACTION_MOVE -> {
                if (swipeOpened) return@OnTouchListener true
                val dx = (event.rawX - initialTouchX).toInt()
                val dy = (event.rawY - initialTouchY).toInt()
                // Swipe mode: pulling the docked tab toward the middle of the screen opens it.
                // The tab stays where it is; moving it is only possible in tap mode.
                if (uiMode == CasperUiMode.Minimized && prefs.isEdgeSwipeToOpen()) {
                    val inward = if (swipeStartNearLeft) dx else -dx
                    val openDistancePx = (40 * resources.displayMetrics.density).toInt()
                    if (inward >= openDistancePx && abs(dx) > abs(dy)) {
                        swipeOpened = true
                        isDragging = false
                        openFromEdgeTab()
                    }
                    // In swipe mode the docked tab is not movable: the gesture only opens it, it never drags it.
                    return@OnTouchListener true
                }
                val slop = if (uiMode == CasperUiMode.Minimized) {
                    maxOf(touchSlop, (14 * resources.displayMetrics.density).toInt())
                } else touchSlop
                if (!isDragging && (abs(dx) > slop || abs(dy) > slop)) {
                    isDragging = true
                }
                if (isDragging) {
                    val metrics = resources.displayMetrics
                    val density = metrics.density
                    val statusBarHeight = getStatusBarHeightPx()
                    val topMarginPx = maxOf((56 * density).toInt(), statusBarHeight + (12 * density).toInt())
                    val bottomMarginPx = (50 * density).toInt()

                    if (uiMode == CasperUiMode.Minimized) {
                        val tabW = tabWinW(density)
                        val tabH = tabWinH(density)
                        // The tab follows the finger anywhere on screen while it is held
                        layoutParams.x = (initialX + dx).coerceIn(0, (metrics.widthPixels - tabW).coerceAtLeast(0))
                        layoutParams.y = CasperDismissHelper.clampY(
                            initialY + dy, tabH, metrics.heightPixels,
                            topMarginPx, bottomMarginPx
                        )
                        // It turns to face the nearer edge as you drag
                        isNearLeftEdge = CasperDismissHelper.isNearLeftEdge(layoutParams.x, tabW, metrics.widthPixels)
                        runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
                    } else {
                        layoutParams.x = initialX + dx
                        layoutParams.y = initialY + dy

                        val cornerZonePx = (110 * density).toInt()
                        val bubblePx = (bubbleSizeDp * density).toInt()

                        isNearCorner = CasperDismissHelper.isPositionInCorner(
                            layoutParams.x, layoutParams.y,
                            bubblePx, bubblePx,
                            metrics.widthPixels, metrics.heightPixels,
                            cornerZonePx
                        )
                        runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
                    }
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                if (swipeOpened) {
                    swipeOpened = false
                    return@OnTouchListener true
                }
                if (!isDragging) {
                    v.performClick()
                    if (uiMode == CasperUiMode.Minimized) {
                        // In swipe mode a plain tap on the edge tab does nothing.
                        if (!prefs.isEdgeSwipeToOpen()) openFromEdgeTab()
                    } else if (uiMode == CasperUiMode.Active) {
                        openStickyNotes()
                    }
                } else {
                    val metrics = resources.displayMetrics
                    val density = metrics.density
                    val statusBarHeight = getStatusBarHeightPx()
                    val topMarginPx = maxOf((56 * density).toInt(), statusBarHeight + (12 * density).toInt())
                    val bottomMarginPx = (50 * density).toInt()

                    if (uiMode == CasperUiMode.Minimized) {
                        // On release the tab docks against the nearest edge (left or right)
                        val tabW = tabWinW(density)
                        isNearLeftEdge = CasperDismissHelper.isNearLeftEdge(layoutParams.x, tabW, metrics.widthPixels)
                        layoutParams.x = CasperDismissHelper.calculateMinimizedX(metrics.widthPixels, tabW, isNearLeftEdge)
                        runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
                        prefs.savePosition(layoutParams.x, layoutParams.y)
                        bubbleYPx = layoutParams.y
                    } else {
                        val cornerZonePx = (110 * density).toInt()
                        val bubblePx = (bubbleSizeDp * density).toInt()

                        val inCorner = CasperDismissHelper.isPositionInCorner(
                            layoutParams.x, layoutParams.y,
                            bubblePx, bubblePx,
                            metrics.widthPixels, metrics.heightPixels,
                            cornerZonePx
                        )
                        if (inCorner) {
                            dismissAndStopSelf()
                        } else {
                            isNearCorner = false
                            val edgeMarginPx = (12 * density).toInt()
                            layoutParams.x = CasperDismissHelper.calculateSnapX(
                                layoutParams.x, bubblePx, metrics.widthPixels, edgeMarginPx
                            )
                            layoutParams.y = CasperDismissHelper.clampY(
                                layoutParams.y, bubblePx, metrics.heightPixels, topMarginPx, bottomMarginPx
                            )
                            isNearLeftEdge = CasperDismissHelper.isNearLeftEdge(layoutParams.x, bubblePx, metrics.widthPixels)
                            runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
                            prefs.savePosition(layoutParams.x, layoutParams.y)
                            bubbleYPx = layoutParams.y
                        }
                    }
                }
                true
            }
            else -> false
        }
    }

    /** Window size of the edge tab: the visible tab plus an invisible touch margin, so it is easy to hit. */
    private fun tabWinW(density: Float): Int = ((arrowWidthDp + CasperPreferences.ARROW_TOUCH_EXTRA_W_DP) * density).toInt()
    private fun tabWinH(density: Float): Int = ((arrowHeightDp + CasperPreferences.ARROW_TOUCH_EXTRA_H_DP) * density).toInt()

    /** Keeps Android's back-swipe from stealing touches on the edge tab (it sits right in the gesture zone). */
    private fun updateGestureExclusion() {
        if (!::rootView.isInitialized) return
        rootView.post {
            rootView.systemGestureExclusionRects = if (uiMode == CasperUiMode.StickyNotes || (uiMode == CasperUiMode.Active && isBubbleTranslucent)) {
                emptyList()
            } else {
                listOf(android.graphics.Rect(0, 0, rootView.width, rootView.height))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = CasperPreferences(this)

        createNotificationChannel()
        startForegroundServiceNotification()

        if (!Settings.canDrawOverlays(this)) {
            prefs.setEnabled(false)
            instance = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        windowManager = getSystemService(WindowManager::class.java)
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop

        lifecycleOwner.onCreate()
        lifecycleOwner.onStart()
        lifecycleOwner.onResume()

        try {
            initOverlayView()
        } catch (t: Throwable) {
            android.util.Log.e("CasperService", "Fatal error initializing Casper overlay", t)
            prefs.setEnabled(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
    }

    private fun getStatusBarHeightPx(): Int {
        return runCatching {
            val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (resId > 0) resources.getDimensionPixelSize(resId) else (28 * resources.displayMetrics.density).toInt()
        }.getOrDefault((28 * resources.displayMetrics.density).toInt())
    }

    private fun initOverlayView() {
        rootView = FrameLayout(this).apply {
            setViewTreeLifecycleOwner(this@CasperService.lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(this@CasperService.lifecycleOwner)
            setViewTreeViewModelStoreOwner(this@CasperService.lifecycleOwner)
        }
        composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@CasperService.lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(this@CasperService.lifecycleOwner)
            setViewTreeViewModelStoreOwner(this@CasperService.lifecycleOwner)
        }
        rootView.addView(composeView)
        rootView.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ -> onRootLayout(r - l, b - t) }

        val density = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels

        arrowAlpha = prefs.getArrowAlpha()
        arrowWidthDp = prefs.getArrowWidthDp()
        arrowHeightDp = prefs.getArrowHeightDp()
        bubbleSizeDp = prefs.getBubbleSizeDp()
        hideBubble = prefs.isHideBubble()

        val savedX = prefs.getLastX((16 * density).toInt())
        val savedY = prefs.getLastY((200 * density).toInt())
        val startMinimized = prefs.isHideBubble()

        isNearLeftEdge = CasperDismissHelper.isNearLeftEdge(savedX, (bubbleSizeDp * density).toInt(), screenW)
        bubbleYPx = savedY

        val tabW = tabWinW(density)
        val tabH = tabWinH(density)
        val bubblePx = (bubbleSizeDp * density).toInt()

        val initialXCoord = if (startMinimized) {
            CasperDismissHelper.calculateMinimizedX(screenW, tabW, isNearLeftEdge)
        } else {
            savedX
        }

        val initialW = if (startMinimized) tabW else bubblePx
        val initialH = if (startMinimized) tabH else bubblePx

        layoutParams = WindowManager.LayoutParams(
            initialW,
            initialH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialXCoord
            y = savedY
        }

        uiMode = if (startMinimized) CasperUiMode.Minimized else CasperUiMode.Active

        // Intercept back key when modal is open
        rootView.isFocusable = true
        rootView.isFocusableInTouchMode = true
        // A focused overlay draws Android's grey "focus highlight" over the whole window, which showed up as a grey
        // box around the edge tab. The window only needs focus to catch Back, so the highlight is switched off.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            rootView.defaultFocusHighlightEnabled = false
            composeView.defaultFocusHighlightEnabled = false
        }
        rootView.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                if (uiMode == CasperUiMode.StickyNotes) {
                    requestCloseStickyNotes()
                    true
                } else {
                    false
                }
            } else {
                false
            }
        }

        rootView.setOnTouchListener(dragTouchListener)

        val app = applicationContext as RecallApplication
        composeView.setContent {
            val lockedKeys by app.libraryCardStateRepository.lockedKeys.collectAsState()
            val isAppLockEnabled by app.appLockPreferences.enabled.collectAsState()
            val activeCard = cards.getOrNull(currentCardIndex)
            val isLockedCategory = CasperSecurityHelper.isNoteProtected(
                noteId = activeCard?.id,
                lockedKeys = lockedKeys,
                isAppLockEnabled = isAppLockEnabled
            )

            val canSaveSticky = activeCard?.let {
                it.text.text.isNotBlank() || it.imagePaths.isNotEmpty()
            } ?: false

            CasperOverlayView(
                mode = uiMode,
                isNearCorner = isNearCorner,
                isNearLeftEdge = isNearLeftEdge,
                cards = cards,
                currentCardIndex = currentCardIndex,
                onSelectCard = { idx -> selectCard(idx) },
                onActiveTextChange = { next -> updateActiveText(next) },
                onNewStickyNote = { startNewSticky() },
                // Locked notes, or every note while the app lock is on, never show up as circles
                recentNotes = recentNotes.filter { note ->
                    !CasperSecurityHelper.isNoteProtected(note.id, lockedKeys, isAppLockEnabled)
                },
                onOpenRecentNote = { id -> openRecentNote(id) },
                onRemoveImageAt = { idx -> removeImageAt(idx) },
                onMoveImage = { from, to -> moveImage(from, to) },
                onPasteImage = { pasteImageFromClipboard() },
                onImagesReceived = { uris -> uris.forEach { importImageUri(it) } },
                onSaveStickyNote = {
                    autoSaveCard(currentCardIndex)
                    requestCloseStickyNotes()
                },
                onOpenCard = { idx -> openCardInApp(idx) },
                isLockedCategory = isLockedCategory,
                canSaveStickyNote = canSaveSticky,
                onUnminimize = {
                    if (prefs.isHideBubble()) {
                        openStickyNotes()
                    } else {
                        unminimize()
                    }
                },
                onCloseStickyNotes = { closeStickyNotes() },
                onMinimizeToBubble = { minimizeToFloatingBubble() },
                bubbleYPx = bubbleYPx,
                closeSignal = closeSignal,
                onPopupBounds = { rect -> onPopupBounds(rect) },
                onEditingChanged = { editing -> onPopupEditing(editing) },
                blurSignal = blurSignal,
                arrowAlpha = arrowAlpha,
                arrowWidthDp = arrowWidthDp,
                arrowHeightDp = arrowHeightDp,
                bubbleSizeDp = bubbleSizeDp,
                isBubbleTranslucent = isBubbleTranslucent
            )
        }

        runCatching { windowManager.addView(rootView, layoutParams) }
        updateGestureExclusion()
        updateLandscapeVisibility()
        resetInactivityTimer()
    }

    fun removeOverlaySafely() {
        runCatching {
            inactivityHandler.removeCallbacks(autoMinimizeRunnable)
            if (::windowManager.isInitialized && ::rootView.isInitialized) {
                if (rootView.isAttachedToWindow) {
                    windowManager.removeView(rootView)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!::prefs.isInitialized) {
            prefs = CasperPreferences(this)
        }
        if (!Settings.canDrawOverlays(this) || !::layoutParams.isInitialized || !::rootView.isInitialized || !::windowManager.isInitialized) {
            instance = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_TURN_OFF, ACTION_STOP -> {
                autoSaveCard(currentCardIndex)
                removeOverlaySafely()
                prefs.setEnabled(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_EXPAND -> {
                openStickyNotes()
            }
            ACTION_UPDATE_PREFS -> {
                onPreferencesUpdated()
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateLandscapeVisibility(newConfig.orientation)
    }

    private fun updateLandscapeVisibility(orientation: Int = resources.configuration.orientation) {
        if (!::rootView.isInitialized || !::windowManager.isInitialized || !::layoutParams.isInitialized) return
        val isLandscape = orientation == Configuration.ORIENTATION_LANDSCAPE

        if (isLandscape && uiMode == CasperUiMode.Minimized) {
            // Edge tab should disappear when phone is in landscape mode
            rootView.visibility = View.GONE
        } else if (hiddenForCapture) {
            // A screenshot / recording is running: stay hidden until it ends (setOverlayHidden(false) brings it back)
            rootView.visibility = View.INVISIBLE
        } else if (rootView.visibility != View.VISIBLE) {
            rootView.visibility = View.VISIBLE
        }

        val metrics = resources.displayMetrics
        val density = metrics.density
        val statusBarHeight = getStatusBarHeightPx()
        val topMarginPx = maxOf((56 * density).toInt(), statusBarHeight + (12 * density).toInt())
        val bottomMarginPx = (50 * density).toInt()

        if (uiMode == CasperUiMode.Active) {
            val bubblePx = (bubbleSizeDp * density).toInt()
            val edgeMarginPx = (12 * density).toInt()
            layoutParams.x = CasperDismissHelper.calculateSnapX(layoutParams.x, bubblePx, metrics.widthPixels, edgeMarginPx)
            layoutParams.y = CasperDismissHelper.clampY(layoutParams.y, bubblePx, metrics.heightPixels, topMarginPx, bottomMarginPx)
            runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
        } else if (uiMode == CasperUiMode.Minimized && !isLandscape) {
            val tabW = tabWinW(density)
            val tabH = tabWinH(density)
            layoutParams.x = CasperDismissHelper.calculateMinimizedX(metrics.widthPixels, tabW, isNearLeftEdge)
            layoutParams.y = CasperDismissHelper.clampY(layoutParams.y, tabH, metrics.heightPixels, topMarginPx, bottomMarginPx)
            runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
        }
    }

    // --- State Transitions & Live Sizing Updates ---

    fun onPreferencesUpdated() {
        if (!::prefs.isInitialized) return
        arrowAlpha = prefs.getArrowAlpha()
        arrowWidthDp = prefs.getArrowWidthDp()
        arrowHeightDp = prefs.getArrowHeightDp()
        bubbleSizeDp = prefs.getBubbleSizeDp()
        hideBubble = prefs.isHideBubble()

        if (!::layoutParams.isInitialized || !::rootView.isInitialized || !::windowManager.isInitialized) return

        if (hideBubble && uiMode == CasperUiMode.Active) {
            minimize()
        } else if (!hideBubble && uiMode == CasperUiMode.Minimized) {
            restoreActiveState()
        } else if (::rootView.isInitialized && ::windowManager.isInitialized) {
            val density = resources.displayMetrics.density
            if (uiMode == CasperUiMode.Active) {
                val sizePx = (bubbleSizeDp * density).toInt()
                layoutParams.width = sizePx
                layoutParams.height = sizePx
            } else if (uiMode == CasperUiMode.Minimized) {
                layoutParams.width = tabWinW(density)
                layoutParams.height = tabWinH(density)
            }
            rootView.post {
                rootView.requestLayout()
                runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
            }
        }
        updateLandscapeVisibility()
    }

    private fun minimize() {
        if (!::layoutParams.isInitialized || !::rootView.isInitialized || !::windowManager.isInitialized) return
        resetDockState()
        inactivityHandler.removeCallbacks(autoMinimizeRunnable)
        prefs.setMinimized(true)
        uiMode = CasperUiMode.Minimized
        isNearCorner = false
        isBubbleTranslucent = false

        val density = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels
        val tabW = tabWinW(density)
        val tabH = tabWinH(density)

        layoutParams.width = tabW
        layoutParams.height = tabH
        layoutParams.x = CasperDismissHelper.calculateMinimizedX(screenW, tabW, isNearLeftEdge)
        layoutParams.y = prefs.getLastY((200 * density).toInt())
        // Keep the popup anchor in sync with the resting tab so the next tap opens beside it,
        // not at the stale bubble position near the top of the screen.
        bubbleYPx = layoutParams.y
        layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        layoutParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING

        runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
        rootView.setOnTouchListener(dragTouchListener)
        rootView.clearFocus()
        updateGestureExclusion()
        updateLandscapeVisibility()
    }

    private fun unminimize() {
        if (prefs.isHideBubble()) {
            openStickyNotes()
            return
        }
        prefs.setMinimized(false)
        restoreActiveState()
    }

    private fun restoreActiveState() {
        if (!::layoutParams.isInitialized || !::rootView.isInitialized || !::windowManager.isInitialized) return
        resetDockState()
        if (prefs.isHideBubble()) {
            minimize()
            return
        }

        prefs.setMinimized(false)
        isBubbleTranslucent = false

        val density = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels
        val bubblePx = (bubbleSizeDp * density).toInt()

        uiMode = CasperUiMode.Active
        isNearCorner = false

        val edgeMarginPx = (12 * density).toInt()
        val targetX = CasperDismissHelper.calculateSnapX(prefs.getLastX((16 * density).toInt()), bubblePx, screenW, edgeMarginPx)
        val targetY = prefs.getLastY((200 * density).toInt())
        bubbleYPx = targetY

        isNearLeftEdge = CasperDismissHelper.isNearLeftEdge(targetX, bubblePx, screenW)

        layoutParams.width = bubblePx
        layoutParams.height = bubblePx
        layoutParams.x = targetX
        layoutParams.y = targetY
        layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        layoutParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING

        runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
        rootView.setOnTouchListener(dragTouchListener)
        rootView.clearFocus()
        updateGestureExclusion()
        updateLandscapeVisibility()
        resetInactivityTimer()
    }

    private fun dismissAndStopSelf() {
        autoSaveCard(currentCardIndex)
        removeOverlaySafely()
        prefs.setEnabled(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun openStickyNotes() {
        // The edge tab has its own Y; the list panel must open from there, not from the last
        // bubble position (which can be much higher on screen).
        if (uiMode == CasperUiMode.Minimized) {
            bubbleYPx = layoutParams.y
        }
        resetDockState()
        inactivityHandler.removeCallbacks(autoMinimizeRunnable)
        isBubbleTranslucent = false
        val resumingDraft = hasMinimizedDraft
        hasMinimizedDraft = false
        if (!resumingDraft) {
            loadDeck()
        }
        val (realW, realH) = realScreenSize()
        popupFullW = realW
        popupFullH = realH

        uiMode = CasperUiMode.StickyNotes
        rootView.visibility = View.VISIBLE
        rootView.setOnTouchListener(null)

        layoutParams.width = WindowManager.LayoutParams.MATCH_PARENT
        layoutParams.height = WindowManager.LayoutParams.MATCH_PARENT
        layoutParams.x = 0
        layoutParams.y = 0
        layoutParams.flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        @Suppress("DEPRECATION")
        layoutParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE

        runCatching {
            windowManager.updateViewLayout(rootView, layoutParams)
            rootView.requestFocus()
        }
        updateGestureExclusion()
    }

    private var hiddenForCapture = false

    private fun setOverlayHidden(hidden: Boolean) {
        hiddenForCapture = hidden
        if (!::rootView.isInitialized) return
        // Re-checks landscape too, so ending a capture never pops the edge tab up in landscape, and the tab is never
        // left invisible once the capture is over.
        if (::windowManager.isInitialized) updateLandscapeVisibility()
        else rootView.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    private var closeSignal by mutableStateOf(0)

    // --- Open note: the window shrinks to the note so the page behind it can be used ---
    //
    // While a note is open and you are not typing, the overlay window is only as big as the note (plus a small margin).
    // Touches outside it go to the app underneath, so you can scroll the page behind. The popup itself still lays out
    // on a full-screen canvas, which is shifted so it lines up with the screen.
    // Typing needs the keyboard to push the note up, so while the text box has focus the window is full-screen as before.
    // A tap outside the note puts the keyboard away, and the window shrinks again.
    private var popupDocked = false
    private var popupEditing = false
    private var popupSawKeyboard = false
    private var popupDockedRect: android.graphics.Rect? = null
    private var popupFullW = 0
    private var popupFullH = 0
    private var popupOriginX = 0
    private var popupOriginY = 0
    private var popupPendingTx = 0f
    private var popupPendingTy = 0f
    private var popupShiftQueued = false
    private var blurSignal by mutableStateOf(0)

    @Suppress("DEPRECATION")
    private fun realScreenSize(): Pair<Int, Int> {
        val m = android.util.DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(m)
        return m.widthPixels to m.heightPixels
    }

    /** Learns the full-screen size from the real window, and notices when the keyboard goes away while typing. */
    private fun onRootLayout(w: Int, h: Int) {
        if (uiMode != CasperUiMode.StickyNotes || popupDocked || w <= 0 || h <= 0) return
        val (realW, realH) = realScreenSize()
        if (!popupEditing) {
            if (w >= realW * 0.8f && h >= realH * 0.8f) {
                popupFullW = w
                popupFullH = h
                val loc = IntArray(2)
                rootView.getLocationOnScreen(loc)
                popupOriginX = loc[0]
                popupOriginY = loc[1]
            }
            return
        }
        val reduced = popupFullH > 0 && h < popupFullH - (100 * resources.displayMetrics.density)
        if (reduced) {
            popupSawKeyboard = true
        } else if (popupSawKeyboard) {
            // The keyboard was put away (back button, etc.): let go of the text box so the window can shrink again.
            popupSawKeyboard = false
            blurSignal++
        }
    }

    private fun onPopupEditing(editing: Boolean) {
        if (uiMode != CasperUiMode.StickyNotes) return
        popupEditing = editing
        popupSawKeyboard = false
        if (editing) undockPopup()
    }

    /** The open note reported where it is (in the popup canvas), or null when it isn't a settled open note. */
    private fun onPopupBounds(bounds: android.graphics.Rect?) {
        if (!::rootView.isInitialized || !::composeView.isInitialized || uiMode != CasperUiMode.StickyNotes) return
        if (bounds == null || popupEditing) {
            undockPopup()
            return
        }
        val margin = (14 * resources.displayMetrics.density).toInt()
        val (realW, realH) = realScreenSize()
        val fullW = if (popupFullW > 0) popupFullW else realW
        val fullH = if (popupFullH > 0) popupFullH else realH
        val left = (bounds.left - margin).coerceIn(0, fullW - 1)
        val top = (bounds.top - margin).coerceIn(0, fullH - 1)
        val right = (bounds.right + margin).coerceIn(left + 1, fullW)
        val bottom = (bounds.bottom + margin).coerceIn(top + 1, fullH)
        val rect = android.graphics.Rect(left, top, right, bottom)
        if (popupDocked && rect == popupDockedRect) return
        popupDocked = true
        popupDockedRect = rect

        composeView.layoutParams = FrameLayout.LayoutParams(fullW, fullH, Gravity.TOP or Gravity.START)
        layoutParams.width = rect.width()
        layoutParams.height = rect.height()
        layoutParams.x = popupOriginX + rect.left
        layoutParams.y = popupOriginY + rect.top
        layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        layoutParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
        shiftCanvasAfterWindowMoves(-rect.left.toFloat(), -rect.top.toFloat())
    }

    /** Back to the full-screen window (list view, typing, or the close animation). */
    private fun undockPopup() {
        if (!popupDocked || !::rootView.isInitialized || !::composeView.isInitialized) return
        popupDocked = false
        popupDockedRect = null
        composeView.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
        )
        layoutParams.width = WindowManager.LayoutParams.MATCH_PARENT
        layoutParams.height = WindowManager.LayoutParams.MATCH_PARENT
        layoutParams.x = 0
        layoutParams.y = 0
        layoutParams.flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        @Suppress("DEPRECATION")
        layoutParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
        shiftCanvasAfterWindowMoves(0f, 0f)
    }

    /**
     * The canvas shift has to change in the same frame as the window moves. Touches are handled before that frame is drawn,
     * so changing it earlier would make the touch position jump while you drag the note.
     */
    private fun shiftCanvasAfterWindowMoves(tx: Float, ty: Float) {
        popupPendingTx = tx
        popupPendingTy = ty
        if (popupShiftQueued) return
        popupShiftQueued = true
        rootView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (rootView.viewTreeObserver.isAlive) rootView.viewTreeObserver.removeOnPreDrawListener(this)
                popupShiftQueued = false
                composeView.translationX = popupPendingTx
                composeView.translationY = popupPendingTy
                return true
            }
        })
    }

    /** Drops any docked state without touching the window; the caller sets the window up afterwards. */
    private fun resetDockState() {
        popupEditing = false
        popupSawKeyboard = false
        popupDockedRect = null
        popupPendingTx = 0f
        popupPendingTy = 0f
        if (!::composeView.isInitialized) return
        if (popupDocked || composeView.translationX != 0f || composeView.translationY != 0f) {
            popupDocked = false
            composeView.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
            )
            composeView.translationX = 0f
            composeView.translationY = 0f
        }
    }

    private fun requestCloseStickyNotes() {
        if (uiMode == CasperUiMode.StickyNotes) closeSignal++ else closeStickyNotes()
    }

    private fun minimizeToFloatingBubble() {
        if (!::layoutParams.isInitialized || !::rootView.isInitialized || !::windowManager.isInitialized) return
        resetDockState()
        hasMinimizedDraft = true
        isBubbleTranslucent = false
        isNearCorner = false

        val density = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels
        val bubblePx = (bubbleSizeDp * density).toInt()
        val edgeMarginPx = (12 * density).toInt()
        val targetX = CasperDismissHelper.calculateSnapX(prefs.getLastX((16 * density).toInt()), bubblePx, screenW, edgeMarginPx)
        val targetY = prefs.getLastY((200 * density).toInt())
        bubbleYPx = targetY
        isNearLeftEdge = CasperDismissHelper.isNearLeftEdge(targetX, bubblePx, screenW)

        uiMode = CasperUiMode.Active
        layoutParams.width = bubblePx
        layoutParams.height = bubblePx
        layoutParams.x = targetX
        layoutParams.y = targetY
        layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        layoutParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING

        runCatching { windowManager.updateViewLayout(rootView, layoutParams) }
        rootView.setOnTouchListener(dragTouchListener)
        rootView.clearFocus()
        updateGestureExclusion()
        updateLandscapeVisibility()
        resetInactivityTimer()
    }

    private fun closeStickyNotes() {
        hasMinimizedDraft = false
        autoSaveCard(currentCardIndex)
        if (prefs.isHideBubble()) {
            minimize()
        } else {
            restoreActiveState()
        }
    }

    // --- Multi-Card Deck Management (Sticky Notes + Library Cards) ---

    /**
     * Opens a card the same way it looks inside the app, as a floating window over whatever is on screen
     * (the same floating screens the home-screen widget uses). Locks and App Lock work exactly as in the app.
     */
    private fun openCardInApp(index: Int) {
        val card = cards.getOrNull(index) ?: return
        val intent = when {
            card.key == CasperPreferences.DOCUMENTS_KEY -> Intent(this, WidgetPopupActivity::class.java)
                .putExtra(QuickActionsWidget.EXTRA_DESTINATION, QuickActionsWidget.DEST_FILES)
            card.key == CasperPreferences.COMMITMENTS_KEY -> Intent(this, WidgetPopupActivity::class.java)
                .putExtra(QuickActionsWidget.EXTRA_DESTINATION, QuickActionsWidget.DEST_COMMITMENTS)
            card.key == CasperPreferences.CAPTURES_KEY -> Intent(this, WidgetPopupActivity::class.java)
                .putExtra(QuickActionsWidget.EXTRA_DESTINATION, QuickActionsWidget.DEST_CAPTURES)
            card.key == CasperPreferences.YOUR_CARDS_KEY -> Intent(this, WidgetPopupActivity::class.java)
                .putExtra(QuickActionsWidget.EXTRA_DESTINATION, QuickActionsWidget.DEST_YOUR_CARDS)
            card.type == CasperCardType.CUSTOM_LIBRARY -> {
                val id = card.customCardId ?: return
                Intent(this, WidgetPopupActivity::class.java)
                    .putExtra(QuickActionsWidget.EXTRA_DESTINATION, Routes.customLibrary(id))
            }
            card.type == CasperCardType.LIBRARY_CATEGORY -> {
                val category = card.category ?: return
                val dest = when (category) {
                    RecallCategory.Passwords -> QuickActionsWidget.DEST_PASSWORDS
                    RecallCategory.Reminders -> QuickActionsWidget.DEST_REMINDERS
                    RecallCategory.Files -> QuickActionsWidget.DEST_FILES
                    RecallCategory.Warranties, RecallCategory.Subscriptions -> QuickActionsWidget.DEST_COMMITMENTS
                    RecallCategory.Screenshots, RecallCategory.TemporaryClick -> QuickActionsWidget.DEST_CAPTURES
                    else -> QuickActionsWidget.DEST_LIBRARY_PREFIX + category.name
                }
                Intent(this, WidgetPopupActivity::class.java)
                    .putExtra(QuickActionsWidget.EXTRA_DESTINATION, dest)
            }
            card.type == CasperCardType.DOCUMENTS -> Intent(this, WidgetPopupActivity::class.java)
                .putExtra(QuickActionsWidget.EXTRA_DESTINATION, QuickActionsWidget.DEST_FILES)
            card.type == CasperCardType.STICKY_NOTE -> return
            else -> return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Couldn't open ${card.title}", Toast.LENGTH_SHORT).show()
            return
        }
        // Casper goes back to its bubble / edge tab; the card now shows in its own floating window
        requestCloseStickyNotes()
    }

    /** Reads the 3 newest unlocked sticky notes. Only the first letter of the title is kept for the circle. */
    private fun loadRecentNotes() {
        val app = applicationContext as RecallApplication
        serviceScope.launch(Dispatchers.IO) {
            val latest = runCatching { app.database.memoryDao().getRecentStickyNotes(20) }.getOrDefault(emptyList())
                .filter { !it.locked }
                .sortedWith(compareByDescending<com.recall.app.data.local.MemoryEntity> { it.updatedAt }.thenByDescending { it.id })
                .take(3)
            val circles = latest.map { n ->
                val first = (n.title.ifBlank { n.note.orEmpty() }).trim().firstOrNull { it.isLetterOrDigit() }
                CasperRecentNote(n.id, (first?.uppercaseChar() ?: '•').toString())
            }
            withContext(Dispatchers.Main) {
                recentNotes = circles
            }
        }
    }

    /** A circle was tapped: save the note being edited, then open the chosen saved note in the same popup. */
    private fun openRecentNote(id: Long) {
        val idx = currentCardIndex
        val card = cards.getOrNull(idx) ?: return
        if (card.type != CasperCardType.STICKY_NOTE || card.id == id) return
        autoSaveCard(idx)
        val app = applicationContext as RecallApplication
        serviceScope.launch(Dispatchers.IO) {
            val memory = app.memoryRepository.get(id) ?: return@launch
            val paths = memory.images()
            val files = paths.map { app.memoryRepository.photoFile(it) }
            withContext(Dispatchers.Main) {
                if (idx !in cards.indices || cards[idx].type != CasperCardType.STICKY_NOTE) return@withContext
                val text = com.recall.app.ui.screens.joinStickyText(memory.title, memory.note)
                val opened = CasperCard(
                    key = "sticky:note:$id",
                    id = id,
                    type = CasperCardType.STICKY_NOTE,
                    title = "Sticky Note",
                    text = TextFieldValue(text, androidx.compose.ui.text.TextRange(text.length)),
                    imageFiles = files,
                    imagePaths = paths,
                )
                val updated = cards.toMutableList()
                updated[idx] = opened
                cards = updated
            }
        }
    }

    private fun loadDeck() {
        loadRecentNotes()
        val app = applicationContext as RecallApplication
        serviceScope.launch(Dispatchers.IO) {
            val customCards = runCatching { app.database.customLibraryDao().getAllCards() }.getOrDefault(emptyList())
            // The deck is picked on the Casper page: 1 to 4 cards, already cleaned up by the preferences.
            val savedKeys = prefs.getDeckKeys()

            val loadedCards = mutableListOf<CasperCard>()

            for (key in savedKeys) {
                when {
                    key.startsWith("sticky") -> {
                        // The sticky note card is always a fresh, blank note. Saved notes live in Recall.
                        loadedCards.add(
                            CasperCard(
                                key = CasperPreferences.STICKY_KEY,
                                type = CasperCardType.STICKY_NOTE,
                                title = "Sticky Note"
                            )
                        )
                    }
                    key == CasperPreferences.DOCUMENTS_KEY || key == CasperPreferences.SHARED_VAULT_KEY -> {
                        loadedCards.add(CasperCard(key = CasperPreferences.DOCUMENTS_KEY, type = CasperCardType.DOCUMENTS, title = "Documents"))
                    }
                    key == CasperPreferences.COMMITMENTS_KEY -> {
                        loadedCards.add(CasperCard(key = key, type = CasperCardType.LIBRARY_CATEGORY, title = "Commitments", category = RecallCategory.Subscriptions))
                    }
                    key == CasperPreferences.CAPTURES_KEY -> {
                        loadedCards.add(CasperCard(key = key, type = CasperCardType.LIBRARY_CATEGORY, title = "Captures", category = RecallCategory.Screenshots))
                    }
                    key == CasperPreferences.YOUR_CARDS_KEY -> {
                        loadedCards.add(CasperCard(key = key, type = CasperCardType.LIBRARY_CATEGORY, title = "Your Cards", category = RecallCategory.Passwords))
                    }
                    key.startsWith("custom:") -> {
                        val customId = key.removePrefix("custom:").toLongOrNull()
                        val customCard = customCards.firstOrNull { it.id == customId }
                        if (customCard != null) {
                            loadedCards.add(
                                CasperCard(
                                    key = key,
                                    id = customCard.id,
                                    type = CasperCardType.CUSTOM_LIBRARY,
                                    title = customCard.name,
                                    customCardId = customCard.id,
                                    iconId = customCard.iconId,
                                    accentId = customCard.accentId
                                )
                            )
                        }
                    }
                    key.startsWith("category:") -> {
                        val catName = key.removePrefix("category:")
                        val category = RecallCategory.entries.firstOrNull { it.name.equals(catName, true) }
                        if (category != null) {
                            loadedCards.add(
                                CasperCard(
                                    key = key,
                                    type = CasperCardType.LIBRARY_CATEGORY,
                                    title = category.label,
                                    category = category
                                )
                            )
                        }
                    }
                }
            }

            // A picked card may have been deleted from the Library; never open with an empty deck.
            if (loadedCards.isEmpty()) {
                loadedCards.add(CasperCard(key = CasperPreferences.STICKY_KEY, type = CasperCardType.STICKY_NOTE, title = "Sticky Note"))
            }

            withContext(Dispatchers.Main) {
                cards = loadedCards
                currentCardIndex = currentCardIndex.coerceIn(0, loadedCards.lastIndex)
                // Only one card picked and it isn't the sticky note: open it straight away
                if (loadedCards.size == 1 && loadedCards[0].type != CasperCardType.STICKY_NOTE &&
                    uiMode == CasperUiMode.StickyNotes
                ) {
                    openCardInApp(0)
                }
            }
        }
    }

    private fun selectCard(newIndex: Int) {
        if (newIndex !in cards.indices || newIndex == currentCardIndex) return
        autoSaveCard(currentCardIndex)
        currentCardIndex = newIndex
    }

    /** "+" on the sticky note: save the current note to Recall, then continue on a blank one. */
    private fun startNewSticky() {
        val idx = currentCardIndex
        val card = cards.getOrNull(idx) ?: return
        if (card.type != CasperCardType.STICKY_NOTE) return
        if (card.text.text.isBlank() && card.imagePaths.isEmpty()) return

        autoSaveCard(idx)

        // Fresh, unique key so the finishing save of the previous note can't touch this new one
        val blank = CasperCard(
            key = "sticky:new:${System.nanoTime()}",
            type = CasperCardType.STICKY_NOTE,
            title = "Sticky Note"
        )
        val updated = cards.toMutableList()
        updated[idx] = blank
        cards = updated
    }

    private fun updateActiveText(newText: TextFieldValue) {
        if (currentCardIndex in cards.indices) {
            val updated = cards.toMutableList()
            val cur = updated[currentCardIndex]
            updated[currentCardIndex] = cur.copy(text = newText)
            cards = updated
        }
    }

    private val autoSaveMutex = kotlinx.coroutines.sync.Mutex()
    private val createdIdsByCardKey = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun autoSaveCard(index: Int) {
        if (index !in cards.indices) return
        val card = cards[index]
        if (card.type != CasperCardType.STICKY_NOTE) return

        val text = card.text.text.trim()
        val paths = card.imagePaths
        if (text.isBlank() && paths.isEmpty()) return

        val app = applicationContext as RecallApplication
        val currentId = card.id
        val cardKey = card.key
        serviceScope.launch(Dispatchers.IO) {
            autoSaveMutex.withLock {
                val (title, note) = splitStickyText(text)
                val effectiveId = currentId ?: createdIdsByCardKey[cardKey]
                if (effectiveId != null) {
                    app.memoryRepository.update(
                        id = effectiveId,
                        title = title,
                        note = note,
                        category = null,
                        images = paths
                    )
                    loadRecentNotes()
                } else {
                    val newId = app.memoryRepository.create(
                        title = title,
                        note = note,
                        category = null,
                        images = paths
                    )
                    createdIdsByCardKey[cardKey] = newId
                    loadRecentNotes()
                    withContext(Dispatchers.Main) {
                        // Only attach the new id if this slot still holds the same note
                        val slot = cards.indexOfFirst { it.key == cardKey && it.id == null }
                        if (slot >= 0) {
                            val updated = cards.toMutableList()
                            updated[slot] = updated[slot].copy(id = newId)
                            cards = updated
                        }
                    }
                }
            }
        }
    }

    private fun removeImageAt(imgIndex: Int) {
        if (currentCardIndex in cards.indices) {
            val curCard = cards[currentCardIndex]
            if (imgIndex in curCard.imagePaths.indices) {
                val app = applicationContext as RecallApplication
                val path = curCard.imagePaths[imgIndex]
                val newPaths = curCard.imagePaths.toMutableList().apply { removeAt(imgIndex) }
                val newFiles = curCard.imageFiles.toMutableList().apply {
                    if (imgIndex in indices) removeAt(imgIndex)
                }
                val updated = cards.toMutableList()
                updated[currentCardIndex] = curCard.copy(imagePaths = newPaths, imageFiles = newFiles)
                cards = updated
                serviceScope.launch(Dispatchers.IO) {
                    app.memoryRepository.discardImage(path)
                }
            }
        }
    }

    private fun moveImage(fromIndex: Int, toIndex: Int) {
        if (currentCardIndex in cards.indices) {
            val curCard = cards[currentCardIndex]
            if (fromIndex in curCard.imagePaths.indices && toIndex in curCard.imagePaths.indices) {
                val newPaths = curCard.imagePaths.toMutableList().apply {
                    val item = removeAt(fromIndex)
                    add(toIndex, item)
                }
                val newFiles = curCard.imageFiles.toMutableList().apply {
                    if (fromIndex in indices && toIndex in indices) {
                        val item = removeAt(fromIndex)
                        add(toIndex, item)
                    }
                }
                val updated = cards.toMutableList()
                updated[currentCardIndex] = curCard.copy(imagePaths = newPaths, imageFiles = newFiles)
                cards = updated
            }
        }
    }

    private fun pasteImageFromClipboard() {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount == 0) return

        for (i in 0 until clip.itemCount) {
            val uri = clip.getItemAt(i)?.uri
            if (uri != null) {
                importImageUri(uri)
                return
            }
        }
        Toast.makeText(this, "No image found in clipboard", Toast.LENGTH_SHORT).show()
    }

    private fun importImageUri(uri: Uri) {
        val app = applicationContext as RecallApplication
        if ((cards.getOrNull(currentCardIndex)?.imagePaths?.size ?: 0) >= 15) {
            Toast.makeText(this, "Maximum 15 images per note", Toast.LENGTH_SHORT).show()
            return
        }
        serviceScope.launch(Dispatchers.IO) {
            val localPath = app.memoryRepository.importImage(uri)
            if (localPath != null) {
                val file = app.memoryRepository.photoFile(localPath)
                withContext(Dispatchers.Main) {
                    if (currentCardIndex in cards.indices) {
                        val cur = cards[currentCardIndex]
                        val updated = cards.toMutableList()
                        val newPaths = cur.imagePaths + localPath
                        val newFiles = if (file.isFile) cur.imageFiles + file else cur.imageFiles
                        updated[currentCardIndex] = cur.copy(imagePaths = newPaths, imageFiles = newFiles)
                        cards = updated
                    }
                }
            }
        }
    }

    // --- Foreground Notification ---

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            runCatching { manager.deleteNotificationChannel("casper_assistant") }
            runCatching { manager.deleteNotificationChannel("casper_silent_v2") }

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Echo Edge",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Quiet status while the Echo Edge floating assistant is active"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundServiceNotification() {
        val notification = buildOngoingNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                androidx.core.app.ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Throwable) {
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (_: Throwable) {}
        }
    }

    private fun buildOngoingNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_echo_sparkle)
            // Android requires a notification while this foreground service is active.
            // Keep the required status silent and dismissible, without an action or extra text.
            .setOngoing(false)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        removeOverlaySafely()
        runCatching { autoSaveCard(currentCardIndex) }
        runCatching { lifecycleOwner.onDestroy() }
        serviceScope.cancel()
    }

    companion object {
        const val CHANNEL_ID = "echo_edge_active"
        const val NOTIFICATION_ID = 4001
        const val ACTION_STOP = "com.recall.app.casper.ACTION_STOP"
        const val ACTION_TURN_OFF = "com.recall.app.casper.ACTION_TURN_OFF"
        const val ACTION_EXPAND = "com.recall.app.casper.ACTION_EXPAND"
        const val ACTION_UPDATE_PREFS = "com.recall.app.casper.ACTION_UPDATE_PREFS"

        private var instance: CasperService? = null

        fun notifyPrefsChanged(context: Context) {
            val inst = instance ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                inst.onPreferencesUpdated()
            } else {
                Handler(Looper.getMainLooper()).post {
                    inst.onPreferencesUpdated()
                }
            }
        }

        /** Hides/shows Casper's overlay around a screenshot. Always shown again when the capture ends. */
        fun setHiddenForCapture(hidden: Boolean) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                instance?.setOverlayHidden(hidden)
            } else {
                Handler(Looper.getMainLooper()).post { instance?.setOverlayHidden(hidden) }
            }
        }

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, CasperService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                instance?.removeOverlaySafely()
            }
            val intent = Intent(context, CasperService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {}
        }
    }
}
