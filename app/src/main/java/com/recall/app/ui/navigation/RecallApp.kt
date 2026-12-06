package com.recall.app.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import android.provider.Settings
import com.recall.app.ui.components.GlowLineNavBar
import com.recall.app.ui.components.GlowNavItem
import com.recall.app.ui.components.TourSteps
import com.recall.app.ui.components.icon
import com.recall.app.ui.components.RecallSwipeDismissSnackbar
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.ui.screens.DropViewModel
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import com.recall.app.ui.theme.recallAtmosphere
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.recall.app.RecallApplication
import com.recall.app.model.QuickActionType
import com.recall.app.ui.components.CreateAction
import com.recall.app.ui.components.CreateSheet
import com.recall.app.ui.components.QuickCapture
import com.recall.app.ui.screens.CapturesHubScreen
import com.recall.app.ui.screens.CommitmentsHubScreen
import com.recall.app.ui.screens.DropScreen
import com.recall.app.ui.screens.HomeScreen
import com.recall.app.ui.screens.LibraryScreen
import com.recall.app.ui.screens.LibraryHubScreen
import com.recall.app.ui.screens.DocumentsHubScreen
import com.recall.app.ui.screens.LibraryBrowserViewModel
import com.recall.app.ui.screens.LibraryViewModel
import com.recall.app.ui.screens.PasswordsScreen
import com.recall.app.ui.screens.YourCardsScreen
import com.recall.app.ui.util.rememberUiTime
import com.recall.app.data.DropExpiry
import com.recall.app.ui.screens.AskRecallScreen
import com.recall.app.ui.screens.AskRecallViewModel
import com.recall.app.ui.screens.SavedNotesScreen
import com.recall.app.ui.screens.RecallScreen
import com.recall.app.ui.screens.ReminderFormScreen
import com.recall.app.ui.screens.RemindersScreen
import com.recall.app.ui.screens.ReplayScreen
import com.recall.app.ui.screens.SaveSomethingScreen
import com.recall.app.ui.screens.ThingFormScreen
import com.recall.app.ui.screens.ThingsScreen
import com.recall.app.ui.screens.YouScreen
import com.recall.app.ui.util.openNotificationSettings
import com.recall.app.ui.theme.RecallCategory
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.flow.filter
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.PagerState

private val idArg = listOf(navArgument("id") { type = NavType.StringType })
private const val HOME_PAGE_INDEX = 0

private fun rootPageIndex(destination: TopLevelDestination): Int = TopLevelDestination.entries.indexOf(destination) + HOME_PAGE_INDEX

private fun destinationForRootPage(page: Int): TopLevelDestination =
    TopLevelDestination.entries.getOrNull(page - HOME_PAGE_INDEX) ?: TopLevelDestination.Home

/**
 * [openReminderId] is set when the user tapped a reminder notification; it is opened once and then
 * [onOpenReminderHandled] clears it. A reminder that no longer exists falls back to the list.
 */
@Composable
fun RecallApp(
    onSetAppLock: (Boolean, (Boolean, String?) -> Unit) -> Unit = { _, result -> result(false, "App Lock unavailable") },
    openReminderId: Long? = null,
    onOpenReminderHandled: () -> Unit = {},
    openAddThing: Boolean = false,
    onOpenAddThingHandled: () -> Unit = {},
    openTemporaryClick: Boolean = false,
    onOpenTemporaryClickHandled: () -> Unit = {},
    openWidgetDestination: String? = null,
    onOpenWidgetDestinationHandled: () -> Unit = {},
    initialGuidedTour: Boolean = false,
    onGuidedTourFinished: () -> Unit = {},
    /** False while the opening animation is still showing; the other root tabs are only composed after it. */
    preloadTabs: Boolean = true,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: TopLevelDestination.Home.route
    var showCreate by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val reminderTaps = remember { mutableListOf<Long>() }
    var isGuidedTourActive by rememberSaveable { mutableStateOf(initialGuidedTour) }
    var guidedTourStep by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(com.recall.app.ui.components.TourSteps.HOLD_REMINDERS) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    // Activity-scoped: the Drop tab and the global + sheet share one import pipeline.
    val dropVm: DropViewModel = viewModel()
    val askVm: AskRecallViewModel = viewModel()
    val inboxLibraryVm: LibraryViewModel = viewModel()
    val dropItems by dropVm.items.collectAsState()
    val screenshots by inboxLibraryVm.screenshots.collectAsState()
    val now = rememberUiTime()
    val urgentInbox = dropItems.orEmpty().any {
        val left = (it.item.expiresAt ?: DropExpiry.expiresAt(it.item.createdAt)) - now
        left > 0 && left < 6 * DropExpiry.HOUR_MS
    } || screenshots.any { it.expiresAt?.let { expiry -> expiry > now && expiry - now < 6 * DropExpiry.HOUR_MS } == true }

    // Keep the main navigation available everywhere so Home is always one tap away, including
    // forms, settings and nested Library pages.
    val showBottomBar = true

    val swipeRegions = remember { PageSwipeRegions() }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val rootRoutes = TopLevelDestination.entries.map { it.route }
    // New key: Password Manager replaces Quick Access in the 4-tab root dock.
    val pagerState = androidx.compose.runtime.key("recall-root-pager-v4") {
        rememberPagerState(initialPage = HOME_PAGE_INDEX, pageCount = { TopLevelDestination.entries.size })
    }
    val rootState = rememberSaveableStateHolder()
    val tabRise = remember { TabRise() }
    val isRoot = route in rootRoutes
    // Read lazily: these touch pagerState, and reading it here would recompose the whole app on every page change.
    val swipeEnabled: () -> Boolean = { isRoot && !showCreate }
    val selectedRoot: () -> String = { destinationForRootPage(pagerState.currentPage).route }

    fun goTo(target: String) {
        val destination = TopLevelDestination.entries.firstOrNull { it.route == target } ?: return
        val page = rootPageIndex(destination)
        showCreate=false
        focus.clearFocus(force=true);keyboard?.hide()
        if(nav.currentDestination?.route != TopLevelDestination.Home.route) {
            if(!nav.popBackStack(TopLevelDestination.Home.route,false))nav.navigate(TopLevelDestination.Home.route) {
                popUpTo(nav.graph.findStartDestination().id);launchSingleTop=true
            }
        }
        scope.launch {
            // A tapped tab jumps straight to its page and the page rises in (see TabRise); no sliding across the pages in between.
            if (pagerState.currentPage == page) return@launch
            tabRise.gliding = true
            pagerState.scrollToPage(page)
            tabRise.tick++
            kotlinx.coroutines.delay(300)
            tabRise.gliding = false
        }
    }
    LaunchedEffect(route) {
        if(isRoot && route != TopLevelDestination.Home.route) {
            val destination = TopLevelDestination.entries.firstOrNull { it.route==route }
            val page = destination?.let(::rootPageIndex) ?: -1
            if(page>=0) { pagerState.scrollToPage(page);nav.popBackStack(TopLevelDestination.Home.route,false) }
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.filter { it }.collect { focus.clearFocus(force=true);keyboard?.hide() }
    }
    PagerBackHandler(pagerState,isRoot) { goTo(TopLevelDestination.Home.route) }

    fun open(target: String) {
        if (target == "passwords") {
            goTo(TopLevelDestination.Passwords.route)
        } else if (TopLevelDestination.entries.any { it.route == target }) {
            goTo(target)
        } else {
            // The root pages stay alive behind the new screen, so release focus/keyboard explicitly.
            focus.clearFocus(force = true); keyboard?.hide()
            nav.navigate(target) { launchSingleTop = true }
        }
    }

    fun message(text: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }

    fun undoMessage(text: String, onUndo: () -> Unit, onCommit: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = text,
                actionLabel = "Undo",
                withDismissAction = true,
                duration = androidx.compose.material3.SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) onUndo() else onCommit()
        }
    }

    // System file picker (no storage permission): the chosen file is copied into private storage.
    val dropPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) dropVm.importFile(uri) { open(Routes.DROP) }
    }

    fun startDrop() {
        if (dropVm.importing.value) message("Still adding the last file") else dropPicker.launch(arrayOf("*/*"))
    }

    val dropMessage by dropVm.message.collectAsState()
    LaunchedEffect(dropMessage) {
        dropMessage?.let {
            if (!com.recall.app.ui.components.isAddConfirmation(it)) message(it)
            if (!com.recall.app.ui.components.isAddConfirmation(it)) dropVm.consumeMessage()
        }
    }

    fun soon(label: String) = message("$label is coming in a later phase")

    /** Shown after saving an armed reminder while notifications are blocked: says so, and offers the fix. */
    fun notificationsOffWarning() {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = "Saved, but notifications are off, so Recall can't remind you yet.",
                actionLabel = "Turn on",
                duration = androidx.compose.material3.SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) openNotificationSettings(context)
        }
    }

    // Tapping a reminder notification: open that reminder, or the list if it was deleted.
    LaunchedEffect(openReminderId) {
        val id = openReminderId ?: return@LaunchedEffect
        showCreate = false
        val exists = try {
            (context.applicationContext as RecallApplication).reminderRepository.get(id) != null
        } catch (e: Exception) {
            false
        }
        nav.navigate(if (exists) Routes.reminderForm(id.toString()) else Routes.REMINDERS) { launchSingleTop = true }
        onOpenReminderHandled()
    }

    // Quick Settings "Remember" tile: open the normal Add Thing form. Pushing it never replaces or
    // resets other screens, so unsaved forms underneath stay intact. If a Thing form is already
    // showing we leave it exactly as it is (new form: nothing to do; editing: say so).
    LaunchedEffect(openAddThing) {
        if (!openAddThing) return@LaunchedEffect
        showCreate = false
        val current = nav.currentBackStackEntry
        if (current?.destination?.route == Routes.THING_FORM) {
            if (current.arguments?.getString("id") != Routes.NEW) message("Finish or close this saved item first")
        } else {
            nav.navigate(Routes.thingForm(Routes.NEW)) { launchSingleTop = true }
        }
        onOpenAddThingHandled()
    }

    // Capture-only bridge: saves a private photo, without mounting locked collection previews.
    LaunchedEffect(openTemporaryClick) {
        if (!openTemporaryClick) return@LaunchedEffect
        showCreate = false
        try {
            context.startActivity(android.content.Intent(context, com.recall.app.widget.TemporaryClickCaptureActivity::class.java))
        } catch (_: RuntimeException) {
            message("Couldn't open the camera. Please try again.")
        }
        onOpenTemporaryClickHandled()
    }

    // 4x2 home screen widget or floating Echo popup: jump straight to the tapped section or route.
    LaunchedEffect(openWidgetDestination) {
        val destination = openWidgetDestination ?: return@LaunchedEffect
        showCreate = false
        when (destination) {
            com.recall.app.widget.QuickActionsWidget.DEST_STICKY -> open(Routes.SAVED_NOTES_WRITE)
            com.recall.app.widget.QuickActionsWidget.DEST_FILES -> open(Routes.documents())
            com.recall.app.widget.QuickActionsWidget.DEST_REMINDERS -> open(Routes.REMINDERS)
            com.recall.app.widget.QuickActionsWidget.DEST_PASSWORDS -> open(Routes.passwords())
            com.recall.app.widget.QuickActionsWidget.DEST_COMMITMENTS -> open(Routes.commitments())
            com.recall.app.widget.QuickActionsWidget.DEST_CAPTURES -> open(Routes.captures())
            com.recall.app.widget.QuickActionsWidget.DEST_YOUR_CARDS -> open(Routes.yourCards())
            else -> when {
                destination.startsWith(com.recall.app.widget.QuickActionsWidget.DEST_LIBRARY_PREFIX) -> {
                    val tab = destination.removePrefix(com.recall.app.widget.QuickActionsWidget.DEST_LIBRARY_PREFIX)
                    when {
                        tab.equals("Documents", true) || tab.equals("Files", true) ||
                            tab.equals("Vault", true) || tab.equals("SharedVault", true) -> open(Routes.documents())
                        tab.equals("Commitments", true) || tab.equals("Warranties", true) ||
                            tab.equals("Subscriptions", true) -> open(Routes.commitments())
                        tab.equals("Captures", true) || tab.equals("Screenshots", true) ||
                            tab.equals("TemporaryClick", true) -> open(Routes.captures())
                        tab.equals("YourCards", true) || tab.equals("Your Cards", true) -> open(Routes.yourCards())
                        tab.equals("Passwords", true) -> open(Routes.passwords())
                        tab.equals("Reminders", true) -> open(Routes.REMINDERS)
                        tab.equals("Receipts", true) -> open(Routes.library("Receipts"))
                        else -> Unit
                    }
                }
                TopLevelDestination.entries.any { it.route == destination } ||
                    destination == Routes.SAVED_NOTES || destination == Routes.SAVED_NOTES_WRITE ||
                    destination == Routes.REPLAY || destination.startsWith("library_card") ||
                    destination.startsWith("documents") || destination.startsWith("passwords") ||
                    destination.startsWith("your_cards") ||
                    destination.startsWith("captures") || destination.startsWith("commitments") ||
                    destination.startsWith("save_something") || destination.startsWith("thing_form") ||
                    destination.startsWith("reminder_form") -> open(destination)
            }
        }
        onOpenWidgetDestinationHandled()
    }

    CompositionLocalProvider(
        LocalPageSwipeRegions provides swipeRegions,
        com.recall.app.ui.components.LocalTourStep provides if (isGuidedTourActive) guidedTourStep else -1,
        com.recall.app.ui.components.LocalTourHighlightNavReminders provides false,
        com.recall.app.ui.components.LocalTourHighlightNavLibrary provides false,
        com.recall.app.ui.components.LocalTourBlinkThreeDot provides false,
        com.recall.app.ui.components.LocalTourHighlightEditCards provides false,
        com.recall.app.ui.components.LocalTourHighlightLibraryCard provides (isGuidedTourActive && guidedTourStep == TourSteps.HOLD_CARD),
        com.recall.app.ui.components.LocalTourOnEditCardsDone provides { },
        com.recall.app.ui.components.LocalTourOnCardOptionsGotIt provides { if (isGuidedTourActive && guidedTourStep == TourSteps.HOLD_CARD) guidedTourStep = TourSteps.TAP_THREE_DOT },
        com.recall.app.ui.components.LocalTourOnThreeDotOpened provides { if (isGuidedTourActive && guidedTourStep == TourSteps.TAP_THREE_DOT) guidedTourStep = TourSteps.THREE_DOT_INFO },
    ) {
    Scaffold(
        modifier = Modifier.fillMaxSize().recallAtmosphere(),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = {
            SnackbarHost(snackbar, modifier = Modifier.padding(bottom = com.recall.app.ui.components.SnackbarLift.height)) { data ->
                RecallSwipeDismissSnackbar(
                    data = data,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.inversePrimary,
                    shape = RoundedCornerShape(18.dp),
                )
            }
        },
        bottomBar = {
            if (showBottomBar) {
                GlowLineNavBar(
                    items = TopLevelDestination.entries.map { destination ->
                        GlowNavItem(
                            route = destination.route,
                            label = destination.label,
                            icon = destination.icon,
                            selectedIcon = destination.selectedIcon,
                            iconRes = null,
                        )
                    },
                    selectedRoute = if (isRoot) selectedRoot() else if (route == Routes.REMINDERS)
                        TopLevelDestination.Reminders.route else when (route) {
                        Routes.PASSWORDS -> TopLevelDestination.Passwords.route
                        Routes.LIBRARY_CARD, Routes.TRASH_CLICK -> when (nav.previousBackStackEntry?.destination?.route) {
                            Routes.REPLAY -> TopLevelDestination.Home.route
                            TopLevelDestination.Home.route -> selectedRoot()
                            else -> nav.previousBackStackEntry?.destination?.route.orEmpty()
                        }
                        Routes.THINGS, Routes.SEARCH, Routes.ARCHIVE, Routes.BIN,
                        Routes.REPLAY, Routes.EXPIRY_DETAIL,
                        Routes.DOCUMENTS, Routes.YOUR_CARDS,
                        Routes.CAPTURES, Routes.COMMITMENTS,
                        Routes.SAVED_NOTES, Routes.SAVED_NOTES_WRITE -> TopLevelDestination.Home.route
                        else -> route
                    },
                    urgent = urgentInbox,
                    onSelect = { item ->
                        goTo(item.route)
                        // Hidden: five quick taps on Reminders turn Quick Reminders (the timers on Today) on, and five more turn them off.
                        if (item.route == TopLevelDestination.Reminders.route) {
                            val t = System.currentTimeMillis()
                            reminderTaps.removeAll { old -> t - old > 3_000L }
                            reminderTaps.add(t)
                            if (reminderTaps.size >= 5) {
                                reminderTaps.clear()
                                val prefs = (context.applicationContext as com.recall.app.RecallApplication).claudeAccountPreferences
                                if (!prefs.unlocked.value) { prefs.setMinimized(false); prefs.setUnlocked(true); message("Quick Reminders are on. Find them on Today.") }
                                else { prefs.setUnlocked(false); message("Quick Reminders are off") }
                            }
                        }
                    },
                    indicatorPosition = rememberGlideIndicator(
                        if (isRoot) (pagerState.currentPage - HOME_PAGE_INDEX + pagerState.currentPageOffsetFraction).coerceIn(0f, (TopLevelDestination.entries.lastIndex).toFloat()) else null,
                        tabRise,
                    ),
                )
            }
        },
    ) { padding ->
        val cardExpandRoutes = remember {
            setOf(
                Routes.DOCUMENTS,
                Routes.PASSWORDS,
                Routes.YOUR_CARDS,
                Routes.CAPTURES,
                Routes.COMMITMENTS,
                Routes.SAVED_NOTES,
                Routes.SAVED_NOTES_WRITE,
                Routes.LIBRARY_CARD,
            )
        }
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
        NavHost(
            navController = nav,
            startDestination = TopLevelDestination.Home.route,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                val targetRoute = targetState.destination.route
                when {
                    targetRoute in rootRoutes -> androidx.compose.animation.EnterTransition.None
                    reducedMotion -> fadeIn(tween(80))
                    targetRoute in cardExpandRoutes ->
                        scaleIn(
                            initialScale = 0.91f,
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                        ) + fadeIn(tween(190))
                    else -> fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
                }
            },
            exitTransition = {
                if (initialState.destination.route in rootRoutes) androidx.compose.animation.ExitTransition.None
                else fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
            },
            popEnterTransition = {
                fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
            },
            popExitTransition = {
                val initialRoute = initialState.destination.route
                when {
                    reducedMotion -> fadeOut(tween(80))
                    initialRoute in cardExpandRoutes ->
                        scaleOut(
                            targetScale = 0.93f,
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                        ) + fadeOut(tween(160))
                    else -> fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
                }
            },
        ) {
            composable(TopLevelDestination.Home.route) { }
            composable(Routes.SEARCH) {
                RecallScreen(
                    onOpenMemory = { open(Routes.editMemory(it)) },
                    onOpenThing = { open(Routes.editThing(it)) },
                    onOpenReminder = { open(Routes.reminderForm(it.toString())) },
                    onOpenLibrary = { goTo(TopLevelDestination.Home.route) },
                    onOpenFile = { folderId -> open(Routes.library("Files", folderId?.let { "folder-$it" })) },
                )
            }
            val actionOnlyArgs = listOf(
                navArgument("action") { type = NavType.StringType; defaultValue = "" },
            )
            val mergedHubArgs = listOf(
                navArgument("tab") { type = NavType.StringType; defaultValue = "" },
                navArgument("action") { type = NavType.StringType; defaultValue = "" },
            )
            composable(Routes.DOCUMENTS, arguments = actionOnlyArgs) { entry ->
                DocumentsHubScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                    onUndoMessage = ::undoMessage,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.PASSWORDS, arguments = actionOnlyArgs) { entry ->
                PasswordsScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.YOUR_CARDS, arguments = actionOnlyArgs) { entry ->
                YourCardsScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.CAPTURES, arguments = mergedHubArgs) { entry ->
                CapturesHubScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                    dropVm = dropVm,
                    initialTab = entry.arguments?.getString("tab").orEmpty(),
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.COMMITMENTS, arguments = mergedHubArgs) { entry ->
                CommitmentsHubScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                    initialTab = entry.arguments?.getString("tab").orEmpty(),
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.SCREENSHOTS) {
                CapturesHubScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                    dropVm = dropVm,
                    initialTab = "snaps",
                )
            }
            composable(Routes.TRASH_CLICK) {
                CapturesHubScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                    dropVm = dropVm,
                    initialTab = "temp",
                )
            }
            composable(Routes.DROP) {
                CapturesHubScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                    dropVm = dropVm,
                    initialTab = "temp",
                )
            }
            composable(Routes.YOU) { }

            composable(Routes.THINGS) {
                ThingsScreen(
                    onBack = { nav.popBackStack() },
                    onAdd = { open(Routes.thingForm(Routes.NEW)) },
                    onOpen = { open(Routes.editThing(it)) },
                    onMessage = ::message,
                )
            }
            composable(Routes.THING_FORM, arguments = idArg + navArgument("input") { type = NavType.StringType; defaultValue = "" }) { entry ->
                // "new" (or anything that isn't a number) means create.
                val thingId = entry.arguments?.getString("id")?.toLongOrNull()
                ThingFormScreen(thingId = thingId, onBack = { nav.popBackStack() },
                    initialInput = entry.arguments?.getString("input").orEmpty(),
                    onSaved = { armed ->
                        nav.popBackStack()
                        message(if (armed) "Item and reminder saved" else "Item saved to Where I Put It")
                        if (armed && !com.recall.app.reminders.ReminderNotifications.canPost(context)) notificationsOffWarning()
                    })
            }
            composable(
                Routes.SAVE_SOMETHING,
                arguments = listOf(
                    navArgument(Routes.MEMORY_ID) {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) { entry ->
                val memoryId = entry.arguments?.getLong(Routes.MEMORY_ID)?.takeIf { it >= 0 }
                SaveSomethingScreen(memoryId = memoryId, onBack = { nav.popBackStack() })
            }
            // Keep the root route registered for saved NavController state; its visible page is the pager page below.
            composable(TopLevelDestination.Reminders.route) { }
            composable(Routes.REMINDERS) {
                RemindersScreen(
                    onBack = { nav.popBackStack() },
                    onNew = { open(Routes.reminderForm(Routes.NEW)) },
                    onOpen = { open(Routes.reminderForm(it.toString())) },
                    onMessage = ::message,
                )
            }
            composable(Routes.REMINDER_FORM, arguments = idArg + navArgument("input") { type = NavType.StringType; defaultValue = "" }) { entry ->
                // "new" (or anything that isn't a number) means create.
                val reminderId = entry.arguments?.getString("id")?.toLongOrNull()
                ReminderFormScreen(
                    reminderId = reminderId,
                    initialInput = entry.arguments?.getString("input").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onSaved = { armed ->
                        val fromReminderLibraryCard = nav.previousBackStackEntry?.arguments?.getString("tab")
                            ?.equals(RecallCategory.Reminders.name, ignoreCase = true) == true
                        nav.popBackStack()
                        if (reminderId == null && !fromReminderLibraryCard && pagerState.currentPage != rootPageIndex(TopLevelDestination.Reminders)) open(Routes.REMINDERS)
                        message("Reminder saved")
                        if (armed && !com.recall.app.reminders.ReminderNotifications.canPost(context)) notificationsOffWarning()
                    },
                )
            }
            composable(Routes.LIBRARY_CARD, arguments = listOf(
                navArgument("tab") { type = NavType.StringType; defaultValue = "" },
                navArgument("action") { type = NavType.StringType; defaultValue = "" },
                navArgument("customCardId") { type = NavType.LongType; defaultValue = -1L },
            )) { entry ->
                val tab = entry.arguments?.getString("tab").orEmpty()
                val customCardId = entry.arguments?.getLong("customCardId")?.takeIf { it > 0 }
                if (tab.isBlank() && customCardId == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                } else {
                    LibraryHubScreen(
                        onOpen = ::open,
                        onMessage = ::message,
                        onUndoMessage = ::undoMessage,
                        dropVm = dropVm,
                        initialTab = tab,
                        initialAction = entry.arguments?.getString("action").orEmpty(),
                        initialCustomCardId = customCardId,
                        directDestination = true,
                        onDestinationBack = { nav.popBackStack() },
                    )
                }
            }
            composable(Routes.DRIVE_BACKUP,arguments=listOf(navArgument("backupNow") { type=NavType.BoolType;defaultValue=false })) { entry ->
                com.recall.app.ui.screens.DriveBackupScreen(onBack={nav.popBackStack()},autoBackup=entry.arguments?.getBoolean("backupNow") == true)
            }
            composable(Routes.LEGACY_BACKUP) {
                com.recall.app.ui.screens.LegacyBackupScreen(onBack = { nav.popBackStack() }, onMessage = ::message)
            }
            composable(Routes.ARCHIVE) { com.recall.app.ui.screens.ArchiveScreen(onBack = { nav.popBackStack() }, onMessage = ::message, onOpen = ::open) }
            composable(Routes.BIN) { com.recall.app.ui.screens.BinScreen(onBack = { nav.popBackStack() }, onMessage = ::message) }
            composable(Routes.SAVED_NOTES) { SavedNotesScreen(onBack = { nav.popBackStack() }, onOpen = ::open, onMessage = ::message, onUndoMessage = ::undoMessage) }
            composable(Routes.SAVED_NOTES_WRITE) { SavedNotesScreen(onBack = { nav.popBackStack() }, onOpen = ::open, onMessage = ::message, onUndoMessage = ::undoMessage, focusComposer = true) }
            composable(TopLevelDestination.Passwords.route) { }
            composable(Routes.ASK_RECALL) { }
            composable(Routes.REPLAY) {
                ReplayScreen(
                    onBack = { nav.popBackStack() },
                    onOpen = { open(it) },
                )
            }
            composable(Routes.EXPIRY_DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                com.recall.app.ui.screens.ExpiryDetailScreen(
                    itemId = entry.arguments?.getLong("id") ?: -1L,
                    onBack = { nav.popBackStack() },
                    onOpenInLibrary = { tab, action -> open(Routes.library(tab, action.ifBlank { null })) },
                    onMessage = ::message,
                )
            }
            composable(Routes.HOME_CARDS) {
                com.recall.app.ui.screens.HomeCardsScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                )
            }
            composable(Routes.SOCIALS) {
                com.recall.app.ui.screens.SocialsScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                )
            }
            composable(Routes.PERMISSIONS) {
                com.recall.app.ui.screens.PermissionsScreen(
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.PRIVACY) {
                com.recall.app.ui.screens.PrivacyScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.CASPER) {
                com.recall.app.ui.screens.CasperScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                )
            }
            composable(Routes.WIDGET_MANAGER) {
                com.recall.app.ui.screens.WidgetManagerScreen(
                    onBack = { nav.popBackStack() },
                    onMessage = ::message,
                )
            }
        }
        // Keep the five root pages ALIVE when a sub-screen opens (this used to be `if(isRoot)`, which destroyed all of them
        // and rebuilt all of them on every return: the ~1s freeze and the black frames). Now it just cross-fades out and is
        // parked off-screen (placement only: no re-measure, no touches), so coming back is instant.
        val pagerAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (isRoot) 1f else 0f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            label = "root pager alpha",
        )
        Box(Modifier.fillMaxSize()
            .graphicsLayer { alpha = pagerAlpha }
            .offset { if(!isRoot && pagerAlpha == 0f) androidx.compose.ui.unit.IntOffset(0, 100_000) else androidx.compose.ui.unit.IntOffset.Zero }
            // During the short fade-out the hidden pages must not react to touches.
            .then(if(!isRoot) Modifier.pointerInput(Unit) {
                awaitPointerEventScope { while(true) { awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }
            } else Modifier)
            .pagerGestureEligibility(swipeRegions)) {
            RootPager(
                pagerState,
                swipeEnabled,
                swipeRegions,
                rootState,
                pageKey = { page -> page - HOME_PAGE_INDEX },
                rise = tabRise,
                preloadTabs = preloadTabs,
            ) { page, active ->
                    CompositionLocalProvider(LocalRootPageActive provides (active && isRoot)) {
                        when(destinationForRootPage(page)) {
                            TopLevelDestination.Home -> {

                HomeScreen(
                    onAsk = { _ -> open(Routes.SEARCH) },
                    onBin = { open(Routes.BIN) },
                    onLibraryAction = { tab, action -> open(Routes.library(tab, action)) },
                    onCustomCardAction = { id, action -> open(Routes.customLibrary(id, action)) },
                    onNewReminderWithInput = { input -> open(Routes.newReminder(input)) },
                    onReminderNotificationsOff = ::notificationsOffWarning,
                    onCaptureTemporaryClick = {
                        try {
                            context.startActivity(android.content.Intent(context, com.recall.app.widget.TemporaryClickCaptureActivity::class.java))
                        } catch (_: RuntimeException) {
                            message("Couldn't open the camera. Please try again.")
                        }
                    },
                    onDocuments = { open(Routes.documents()) },
                    onPasswords = { goTo(TopLevelDestination.Passwords.route) },
                    onYourCards = { open(Routes.yourCards()) },
                    onCaptures = { open(Routes.captures()) },
                    onCommitments = { open(Routes.commitments()) },
                    onCategory = { open(Routes.library(it.name)) },
                    onCustomCard = { open(Routes.customLibrary(it)) },
                    onSaveSomething = { open(Routes.SAVED_NOTES) },
                    onWriteNote = { open(Routes.SAVED_NOTES_WRITE) },
                    onInbox = { open(Routes.DROP) },
                    onQuickCapture = { kind ->
                        when (kind) {
                            QuickCapture.Text -> open(Routes.newMemory())
                            QuickCapture.Photo, QuickCapture.Location -> open(Routes.newMemory())
                            QuickCapture.File -> startDrop()
                        }
                    },
                    onSeeAllReminders = { goTo(TopLevelDestination.Reminders.route) },
                    onOpenHomeLifeFeed = { open(Routes.HOME_CARDS) },
                    onOpenSocials = { open(Routes.SOCIALS) },
                    onOpenPermissions = { open(Routes.PERMISSIONS) },
                    onDriveBackup = { open(Routes.driveBackup()) },
                    onOpenMemory = { open(Routes.editMemory(it)) },
                    onOpenThing = { open(Routes.editThing(it)) },
                    onOpenReminder = { open(Routes.reminderForm(it.toString())) },
                    dropVm = dropVm,
                    vm = viewModel(key="root-home"),
                    onMessage = ::message,
                    onUndoMessage = ::undoMessage,
                    onOpenRecent = ::open,
                )
            
                            }
                            TopLevelDestination.Passwords -> {

                PasswordsScreen(
                    onBack = { goTo(TopLevelDestination.Home.route) },
                    onMessage = ::message,
                    isRootTab = true,
                )
            
                            }
                            TopLevelDestination.Reminders -> {
                RemindersScreen(
                    onBack = { goTo(TopLevelDestination.Home.route) },
                    onNew = { open(Routes.reminderForm(Routes.NEW)) },
                    onOpen = { open(Routes.reminderForm(it.toString())) },
                    onMessage = ::message,
                )
                            }
                            TopLevelDestination.You -> {

                YouScreen(
                    onSetAppLock = onSetAppLock,
                    onBack = { goTo(TopLevelDestination.Home.route) },
                    onOpenThings = { open(Routes.library("Things")) },
                    onOpenReminders = { open(Routes.REMINDERS) },
                    onOpenReplay = { open(Routes.REPLAY) },
                    onOpenLibrary = { goTo(TopLevelDestination.Home.route) },
                    onAskRecall = { open(Routes.SEARCH) },
                    // Settings opens backup management/reconnect only. Starting a backup here could
                    // upload a fresh-start database before the user has a chance to restore an
                    // existing Drive backup from onboarding's "Do it later" path.
                    onBackup = { open(Routes.driveBackup()) },
                    onOpenLegacyBackup = { open(Routes.LEGACY_BACKUP) },
                    onOpenCasper = { open(Routes.CASPER) },
                    onOpenWidgetManager = { open(Routes.WIDGET_MANAGER) },
                    onOpenHomeCards = { open(Routes.HOME_CARDS) },
                    onOpenSocials = { open(Routes.SOCIALS) },
                    onOpenPermissions = { open(Routes.PERMISSIONS) },
                    onOpenPrivacy = { open(Routes.PRIVACY) },
                    onMessage = ::message,
                )
            
                            }
                        }
                    }
            }
        }
    }

    }
    if (showCreate) {
        CreateSheet(
            onDismiss = { showCreate = false },
            onSelect = { action ->
                when (action) {
                    CreateAction.Remind -> open(Routes.reminderForm(Routes.NEW))
                    CreateAction.DropFile -> startDrop()
                    CreateAction.ScanReceipt -> open(Routes.library("Receipts", "scan"))
                    CreateAction.AddSubscription -> open(Routes.library("Subscriptions", "add"))
                }
            },
        )
    }
    if (isGuidedTourActive) {
        com.recall.app.ui.components.GuidedFeatureTourOverlay(
            pagerState = pagerState,
            tourStep = guidedTourStep,
            onStepChange = { guidedTourStep = it },
            accentColor = MaterialTheme.colorScheme.primary,
            isOnLibrary = false,
            onNavigateToPage = { page ->
                scope.launch {
                    pagerState.animateScrollToPage(
                        page,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    )
                }
            },
            onContinueToToday = { goTo(TopLevelDestination.Home.route) },
            onFinishTour = {
                isGuidedTourActive = false
                guidedTourStep = com.recall.app.ui.components.TourSteps.HOLD_REMINDERS
                onGuidedTourFinished()
            }
        )
    }
    }
}

/** Separate scope so reading currentPage only recomposes this tiny function, not RecallApp. */
@Composable
private fun PagerBackHandler(pagerState: PagerState, isRoot: Boolean, onBack: () -> Unit) {
    BackHandler(isRoot && pagerState.currentPage != HOME_PAGE_INDEX, onBack)
}

/**
 * Outlined Vault Safe vector icon for Shared Vault in the bottom navigation bar.
 * Avoids tinting the opaque PNG drawable into a solid filled rectangle.
 */
internal val SharedVaultNavIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SharedVaultNav",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Outer safe body (rounded rectangle from (3, 3.5) to (21, 18.5), radius 2.5)
            moveTo(5.5f, 3.5f)
            lineTo(18.5f, 3.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 21f, 6f)
            lineTo(21f, 16f)
            arcTo(2.5f, 2.5f, 0f, false, true, 18.5f, 18.5f)
            lineTo(5.5f, 18.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 3f, 16f)
            lineTo(3f, 6f)
            arcTo(2.5f, 2.5f, 0f, false, true, 5.5f, 3.5f)
            close()

            // Two safe feet at the bottom
            moveTo(6.5f, 18.5f)
            lineTo(6.5f, 20.8f)
            moveTo(8.5f, 18.5f)
            lineTo(8.5f, 20.8f)
            moveTo(6.5f, 20.8f)
            lineTo(8.5f, 20.8f)

            moveTo(15.5f, 18.5f)
            lineTo(15.5f, 20.8f)
            moveTo(17.5f, 18.5f)
            lineTo(17.5f, 20.8f)
            moveTo(15.5f, 20.8f)
            lineTo(17.5f, 20.8f)

            // Combination dial circle at (10.2, 11), radius 3.3
            moveTo(13.5f, 11f)
            arcTo(3.3f, 3.3f, 0f, true, true, 6.9f, 11f)
            arcTo(3.3f, 3.3f, 0f, true, true, 13.5f, 11f)
            close()

            // Dial spokes / ticks
            moveTo(10.2f, 7.7f)
            lineTo(10.2f, 9.1f)
            moveTo(10.2f, 12.9f)
            lineTo(10.2f, 14.3f)
            moveTo(6.9f, 11f)
            lineTo(8.3f, 11f)
            moveTo(12.1f, 11f)
            lineTo(13.5f, 11f)

            // Safe handle on the right side
            moveTo(17.2f, 8.8f)
            lineTo(17.2f, 13.2f)
        }
    }.build()
}

