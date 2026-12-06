package com.recall.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.recall.app.ui.components.IconPillButton
import com.recall.app.ui.components.PrimaryButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.RecallApplication
import com.recall.app.data.BinRepository
import com.recall.app.data.CalendarDays
import com.recall.app.data.CalendarPlan
import com.recall.app.data.CalendarPlanKind
import com.recall.app.data.HomeExpiryAlert
import com.recall.app.data.OcrEngine
import com.recall.app.data.RecallStorage
import com.recall.app.data.SpecialDay
import com.recall.app.data.StorageBreakdown
import com.recall.app.data.local.KnowledgeType
import com.recall.app.data.local.ReminderEntity
import com.recall.app.data.upcomingExpiryAlerts
import com.recall.app.ui.components.icon
import com.recall.app.ui.navigation.LocalRootPageActive
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.navigation.excludeFromPageSwipe
import com.recall.app.ui.theme.RecallCategory
import com.recall.app.ui.util.RecallPermissions
import com.recall.app.ui.util.rememberUiTime
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val GLANCE_HORIZON_DAYS = 7L
private const val GLANCE_HORIZON_MILLIS = GLANCE_HORIZON_DAYS * 24L * 60L * 60L * 1000L

private data class GlanceUpcomingItem(
    val timestamp: Long,
    val title: String,
    val kind: String,
    val allDay: Boolean,
    val tint: Color,
    val recurrenceLabel: String? = null,
)

private const val GLANCE_COLLAPSED_UPCOMING = 4

private val GlanceReminderTint = Color(0xFF5EE0D0)
private val GlanceWarrantyTint = Color(0xFFFF8FB1)
private val GlanceSubscriptionTint = Color(0xFFFFA45C)
private val GlanceSpecialDayTint = Color(0xFFC7A6FF)
private val GlanceMovieTint = Color(0xFF9DB4FF)
private val GlanceTravelTint = Color(0xFF7FD6FF)
private val GlanceAttentionDark = Color(0xFFFFB84D)
private val GlanceAttentionLight = Color(0xFFB45F06)
private val QuickRecallAccent = Color(0xFFC4B5FD)

private data class GlanceAttentionItem(
    val title: String,
    val detail: String,
    val action: String,
    val count: Int,
    val icon: ImageVector,
    val tint: Color,
    val route: String,
    val priority: Int,
    val onAction: (() -> Unit)? = null,
)

private data class GlanceStorageSegment(val label: String, val bytes: Long, val color: Color)

private enum class QuickRecallSection(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val lockedOn: Boolean = false,
) {
    NeedsAttention("needs_attention", "Needs attention", "Shows only when needed"),
    ComingUp("coming_up", "Coming up", "Always on", lockedOn = true),
    RecentlyAdded("recently_added", "Recently added"),
    Storage("storage", "Storage"),
}

private const val QUICK_RECALL_PREFS = "recall_quick_recall_prefs"
private const val PREF_SECTION_ORDER = "section_order"
private const val PREF_DISABLED_SECTIONS = "disabled_sections"

private fun loadSectionOrder(context: Context): List<QuickRecallSection> {
    val prefs = context.getSharedPreferences(QUICK_RECALL_PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getString(PREF_SECTION_ORDER, null)
    val defaultAll = QuickRecallSection.entries
    if (raw.isNullOrBlank()) return defaultAll
    val byId = defaultAll.associateBy { it.id }
    val parsed = raw.split(",").mapNotNull { byId[it.trim()] }.distinct()
    val missing = defaultAll.filter { it !in parsed }
    return parsed + missing
}

private fun saveSectionOrder(context: Context, order: List<QuickRecallSection>) {
    context.getSharedPreferences(QUICK_RECALL_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(PREF_SECTION_ORDER, order.joinToString(",") { it.id })
        .apply()
}

private fun loadDisabledSections(context: Context): Set<String> {
    val prefs = context.getSharedPreferences(QUICK_RECALL_PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getStringSet(PREF_DISABLED_SECTIONS, emptySet()).orEmpty()
    return raw - QuickRecallSection.ComingUp.id
}

private fun saveDisabledSections(context: Context, disabled: Set<String>) {
    context.getSharedPreferences(QUICK_RECALL_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putStringSet(PREF_DISABLED_SECTIONS, disabled - QuickRecallSection.ComingUp.id)
        .apply()
}

@Composable
fun AtAGlanceScreen(
    onOpenTimeline: () -> Unit,
    onOpen: (String) -> Unit,
    onScanDocument: () -> Unit,
    onClearTemporaryScreenshots: (Set<Long>, (Boolean, Int) -> Unit) -> Unit,
    dropVm: DropViewModel,
    libraryVm: LibraryBrowserViewModel,
) {
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var extractingImageText by remember { mutableStateOf(false) }
    var extractedImageText by remember { mutableStateOf<String?>(null) }
    var extractImageError by remember { mutableStateOf<String?>(null) }
    var extractImageJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var extractImageGeneration by remember { mutableIntStateOf(0) }
    var clearingTemporaryScreenshots by remember { mutableStateOf(false) }

    var customizingPage by rememberSaveable { mutableStateOf(false) }
    var viewingAllRecent by rememberSaveable { mutableStateOf(false) }
    var sectionOrder by remember { mutableStateOf(loadSectionOrder(context)) }
    var disabledSections by remember { mutableStateOf(loadDisabledSections(context)) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            extractImageJob?.cancel()
            val generation = ++extractImageGeneration
            extractingImageText = true
            extractedImageText = null
            extractImageError = null
            extractImageJob = scope.launch {
                try {
                    val text = OcrEngine(context).readStrict(uri)
                    if (text.isBlank()) extractImageError = "No readable text was found in that image."
                    else extractedImageText = text
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    extractImageError = "Couldn't read this image. Try another one."
                } finally {
                    if (generation == extractImageGeneration) {
                        extractingImageText = false
                        extractImageJob = null
                    }
                }
            }
        }
    }
    fun chooseImageForText() {
        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    fun dismissImageText() {
        extractImageGeneration++
        extractImageJob?.cancel()
        extractImageJob = null
        extractingImageText = false
        extractedImageText = null
        extractImageError = null
    }

    val now = rememberUiTime()
    val today = remember(now) { Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate() }
    val pageActive = LocalRootPageActive.current
    val timelineVm: ReplayViewModel = viewModel(key = "at-a-glance-timeline")
    var upcomingExpanded by rememberSaveable { mutableStateOf(false) }
    var attentionDetailsExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(timelineVm, pageActive) {
        if (pageActive) timelineVm.state.collect { /* keeps timeline warm */ }
    }

    val remindersFlow = remember(app) { app.reminderRepository.observeUpcoming(500) }
    val knowledgeFlow = remember(app) { app.knowledgeRepository.observeAll() }
    val reminders by remindersFlow.collectAsState(initial = null)
    val knowledgeRows by knowledgeFlow.collectAsState(initial = null)
    val recentItems by libraryVm.recentlyKept.collectAsState()
    val allRecentItems by libraryVm.allRecentlyKept.collectAsState()
    val lockedKeys by libraryVm.lockedKeys.collectAsState()
    val binFlow = remember(app) { app.binRepository.observeAll() }
    val binRows by binFlow.collectAsState(initial = emptyList())
    val customDays by app.customDaysRepository.days.collectAsState()
    val preferences = app.homeCardPreferences
    val remindersEnabled by preferences.reminders.collectAsState()
    val calendarDaysEnabled by preferences.calendarDays.collectAsState()
    val birthdaysEnabled by preferences.birthdays.collectAsState()
    val anniversariesEnabled by preferences.anniversaries.collectAsState()
    val warrantyEnabled by preferences.warrantyAlerts.collectAsState()
    val subscriptionEnabled by preferences.subscriptionAlerts.collectAsState()
    val moviesEnabled by preferences.moviePlans.collectAsState()
    val travelEnabled by preferences.travelPlans.collectAsState()

    var calendarGranted by remember { mutableStateOf(CalendarDays.hasPermission(context)) }
    var calendarRevision by remember { mutableIntStateOf(0) }
    var permissionTick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle, context, pageActive) {
        val observer = LifecycleEventObserver { _, event ->
            if (pageActive && event == Lifecycle.Event.ON_RESUME) {
                calendarGranted = CalendarDays.hasPermission(context)
                calendarRevision++
                permissionTick++
            }
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(pageActive, context) {
        if (pageActive) {
            calendarGranted = CalendarDays.hasPermission(context)
            calendarRevision++
            permissionTick++
        }
    }
    DisposableEffect(context, pageActive, calendarGranted) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var pendingRefresh: Runnable? = null
        val observer = object : android.database.ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                pendingRefresh?.let(handler::removeCallbacks)
                val refresh = Runnable { calendarRevision++ }
                pendingRefresh = refresh
                handler.postDelayed(refresh, 250L)
            }
        }
        val registered = if (pageActive && calendarGranted && CalendarDays.hasPermission(context)) {
            runCatching {
                context.contentResolver.registerContentObserver(android.provider.CalendarContract.CONTENT_URI, true, observer)
                true
            }.getOrDefault(false)
        } else false
        onDispose {
            pendingRefresh?.let(handler::removeCallbacks)
            if (registered) runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    val specialDays by produceState(
        initialValue = emptyList<SpecialDay>(),
        pageActive, calendarDaysEnabled, birthdaysEnabled, anniversariesEnabled, customDays, calendarGranted, calendarRevision, today,
    ) {
        value = if (pageActive && (calendarDaysEnabled || birthdaysEnabled || anniversariesEnabled || customDays.isNotEmpty())) {
            CalendarDays.upcoming(
                context = context,
                today = today,
                horizonDays = GLANCE_HORIZON_DAYS.toInt(),
                limit = 100,
                festivals = calendarDaysEnabled,
                birthdays = birthdaysEnabled,
                anniversaries = anniversariesEnabled,
                custom = customDays,
            ).filter { it.daysAway in 0..GLANCE_HORIZON_DAYS.toInt() }
        } else emptyList()
    }
    val calendarPlans by produceState(
        initialValue = emptyList<CalendarPlan>(),
        pageActive, calendarGranted, calendarRevision, today, moviesEnabled, travelEnabled,
    ) {
        value = if (pageActive && calendarGranted && (moviesEnabled || travelEnabled)) {
            CalendarDays.upcomingPlans(context, today, GLANCE_HORIZON_DAYS.toInt(), now).filter { plan ->
                when (plan.kind) {
                    CalendarPlanKind.Movie -> moviesEnabled
                    CalendarPlanKind.Travel -> travelEnabled
                }
            }
        } else emptyList()
    }

    val expiryAlerts = remember(knowledgeRows, now, warrantyEnabled, subscriptionEnabled) {
        upcomingExpiryAlerts(knowledgeRows.orEmpty(), now, GLANCE_HORIZON_MILLIS).filter { alert ->
            if (alert.isWarranty) warrantyEnabled else subscriptionEnabled
        }
    }
    val upcoming = remember(
        reminders, expiryAlerts, specialDays, calendarPlans, now, remindersEnabled,
    ) {
        buildList {
            if (remindersEnabled) reminders.orEmpty().asSequence()
                .filter { it.enabled && it.scheduledAt > now && it.scheduledAt - now <= GLANCE_HORIZON_MILLIS }
                .forEach { add(reminderGlanceItem(it)) }
            expiryAlerts.forEach { add(expiryGlanceItem(it)) }
            specialDays.forEach { add(specialDayGlanceItem(it)) }
            calendarPlans.filter { it.isAllDay || it.startAt > now }.forEach { add(calendarPlanGlanceItem(it)) }
        }.sortedWith(compareBy<GlanceUpcomingItem> { it.timestamp }.thenBy { it.title.lowercase(Locale.ROOT) })
    }
    val savedKnowledge = knowledgeRows.orEmpty()
    val temporaryScreenshots = savedKnowledge.filter { row ->
        row.type == KnowledgeType.SCREENSHOT.name && row.expiresAt != null &&
            "knowledge-${row.id}" !in lockedKeys && "category-Screenshots" !in lockedKeys
    }
    val warrantiesMissingExpiry = savedKnowledge.filter { row ->
        row.type == KnowledgeType.WARRANTY.name && row.expiresAt == null &&
            "knowledge-${row.id}" !in lockedKeys && "category-Warranties" !in lockedKeys
    }
    val subscriptionsMissingRenewal = savedKnowledge.filter { row ->
        row.type == KnowledgeType.SUBSCRIPTION.name && row.renewsAt == null && row.expiresAt == null &&
            "knowledge-${row.id}" !in lockedKeys && "category-Subscriptions" !in lockedKeys
    }
    val binItemsExpiringSoon = binRows.count { row ->
        val purgeAt = row.deletedAt + BinRepository.RETENTION_MS
        purgeAt > now && purgeAt - now <= 3L * 24L * 60L * 60L * 1000L &&
            binLockKeys(row).none { it in lockedKeys }
    }
    val overdueRemindersCount = remember(reminders, now, lockedKeys, remindersEnabled) {
        if (!remindersEnabled || "category-Reminders" in lockedKeys) 0
        else reminders.orEmpty().count { it.enabled && it.scheduledAt in 1 until now }
    }

    fun clearTemporaryScreenshots() {
        val ids = temporaryScreenshots.map { it.id }.toSet()
        if (ids.isEmpty() || clearingTemporaryScreenshots) return
        clearingTemporaryScreenshots = true
        onClearTemporaryScreenshots(ids) { success, removed ->
            clearingTemporaryScreenshots = false
            val message = when {
                !success -> "Couldn't clear temporary screenshots. Try again."
                removed == 0 -> "No temporary screenshots needed clearing."
                else -> "Moved $removed temporary screenshot${if (removed == 1) "" else "s"} to Bin."
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val missingPermissions = remember(permissionTick) { RecallPermissions.missing(context) }
    val attentionTint = if (colors.background.luminance() > 0.5f) GlanceAttentionLight else GlanceAttentionDark
    var permissionsExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingPermission by remember { mutableStateOf<com.recall.app.ui.util.MissingPermission?>(null) }
    var permissionAskedAt by remember { mutableStateOf(0L) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        permissionTick++
        calendarGranted = CalendarDays.hasPermission(context)
        calendarRevision++
        val asked = pendingPermission
        pendingPermission = null
        val noPopup = System.currentTimeMillis() - permissionAskedAt < 600L
        if (asked != null && noPopup && results.values.none { it }) asked.open(context)
    }

    // Notice: "Captures waiting in Temporary Click" (Inbox) has been removed per user request.
    val attentionItems = buildList {
        missingPermissions.forEachIndexed { index, permission ->
            add(
                GlanceAttentionItem(
                    title = permission.title,
                    detail = permission.detail,
                    action = permission.action,
                    count = 1,
                    icon = when (permission.id) {
                        RecallPermissions.NOTIFICATIONS -> Icons.Outlined.NotificationsOff
                        RecallPermissions.EXACT_ALARMS, RecallPermissions.FULL_SCREEN -> Icons.Outlined.Alarm
                        RecallPermissions.OVERLAY -> Icons.Outlined.Layers
                        RecallPermissions.CALENDAR -> Icons.Outlined.CalendarMonth
                        RecallPermissions.CAMERA -> Icons.Outlined.CameraAlt
                        RecallPermissions.MICROPHONE -> Icons.Outlined.Mic
                        RecallPermissions.INSTALL -> Icons.Outlined.SystemUpdate
                        else -> Icons.Outlined.PhotoLibrary
                    },
                    tint = attentionTint,
                    route = Routes.YOU,
                    priority = -100 + index,
                    onAction = {
                        if (permission.runtime.isNotEmpty()) {
                            pendingPermission = permission
                            permissionAskedAt = System.currentTimeMillis()
                            permissionLauncher.launch(permission.runtime.toTypedArray())
                        } else permission.open(context)
                    },
                ),
            )
        }
        if (binItemsExpiringSoon > 0) add(
            GlanceAttentionItem(
                title = "Items leaving the Bin soon",
                detail = "Restore anything you still need before it is removed.",
                action = "Review Bin",
                count = binItemsExpiringSoon,
                icon = Icons.Outlined.DeleteSweep,
                tint = attentionTint,
                route = Routes.BIN,
                priority = 1,
            ),
        )
        if (warrantiesMissingExpiry.isNotEmpty()) add(
            GlanceAttentionItem(
                title = "Warranties missing an expiry date",
                detail = "Add a date so Recall can remind you before coverage ends.",
                action = "Add expiry date",
                count = warrantiesMissingExpiry.size,
                icon = RecallCategory.Warranties.icon(),
                tint = attentionTint,
                route = Routes.library("Warranties", "edit-knowledge-${warrantiesMissingExpiry.first().id}"),
                priority = 2,
            ),
        )
        if (subscriptionsMissingRenewal.isNotEmpty()) add(
            GlanceAttentionItem(
                title = "Subscriptions missing a renewal date",
                detail = "Add the next renewal or end date to get a timely reminder.",
                action = "Add renewal date",
                count = subscriptionsMissingRenewal.size,
                icon = RecallCategory.Subscriptions.icon(),
                tint = attentionTint,
                route = Routes.library("Subscriptions", "edit-knowledge-${subscriptionsMissingRenewal.first().id}"),
                priority = 3,
            ),
        )
    }.sortedBy(GlanceAttentionItem::priority)

    val warrantyEndingAlerts = remember(expiryAlerts) { expiryAlerts.filter { it.isWarranty } }
    val subscriptionRenewalAlerts = remember(expiryAlerts) { expiryAlerts.filter { !it.isWarranty } }

    val attentionSummaryLine = remember(
        overdueRemindersCount,
        warrantyEndingAlerts,
        warrantiesMissingExpiry,
        subscriptionsMissingRenewal,
        binItemsExpiringSoon,
        missingPermissions,
        today,
    ) {
        buildList {
            if (overdueRemindersCount > 0) {
                add("$overdueRemindersCount reminder${if (overdueRemindersCount == 1) "" else "s"} overdue")
            }
            if (warrantyEndingAlerts.isNotEmpty()) {
                val first = warrantyEndingAlerts.minByOrNull { it.dueAt }!!
                val days = ChronoUnit.DAYS.between(
                    today,
                    Instant.ofEpochMilli(first.dueAt).atZone(ZoneId.systemDefault()).toLocalDate(),
                ).coerceAtLeast(0L)
                if (warrantyEndingAlerts.size == 1) {
                    val whenText = when (days) {
                        0L -> "today"
                        1L -> "tomorrow"
                        else -> "in $days days"
                    }
                    add("1 warranty ends $whenText")
                } else {
                    add("${warrantyEndingAlerts.size} warranties ending soon")
                }
            }
            if (warrantiesMissingExpiry.isNotEmpty()) {
                add("${warrantiesMissingExpiry.size} warrant${if (warrantiesMissingExpiry.size == 1) "y" else "ies"} missing expiry")
            }
            if (subscriptionsMissingRenewal.isNotEmpty()) {
                add("${subscriptionsMissingRenewal.size} renewal date${if (subscriptionsMissingRenewal.size == 1) "" else "s"} missing")
            }
            if (binItemsExpiringSoon > 0) {
                add("$binItemsExpiringSoon item${if (binItemsExpiringSoon == 1) "" else "s"} leaving Bin soon")
            }
            if (missingPermissions.isNotEmpty()) {
                add("${missingPermissions.size} permission${if (missingPermissions.size == 1) "" else "s"} needed")
            }
        }.joinToString(" · ")
    }

    val storageMeter = remember(context) { RecallStorage(context) }
    var storage by remember { mutableStateOf<StorageBreakdown?>(null) }
    LaunchedEffect(pageActive, storageMeter) {
        if (pageActive) storage = runCatching { storageMeter.measure() }.getOrNull()
    }
    val storageTotalBytes = storage?.totalBytes ?: 0L
    val storageSegments = storage?.let { breakdown ->
        listOf(
            GlanceStorageSegment("Files", breakdown.fileBytes, QuickRecallAccent),
            GlanceStorageSegment("Images", breakdown.knowledgeBytes + breakdown.thingPhotoBytes, colors.secondary),
            GlanceStorageSegment("Captures", breakdown.dropBytes, colors.tertiary),
            GlanceStorageSegment("App data", breakdown.databaseBytes + breakdown.otherBytes, colors.outline),
        ).filter { it.bytes > 0L }
    }.orEmpty()

    val upcomingRows = upcoming.map { item -> item to glanceDayLabel(item.timestamp, today) }
    val visibleUpcoming = if (upcomingExpanded) upcomingRows else upcomingRows.take(GLANCE_COLLAPSED_UPCOMING)
    val hiddenUpcoming = (upcomingRows.size - GLANCE_COLLAPSED_UPCOMING).coerceAtLeast(0)

    if (customizingPage) {
        BackHandler { customizingPage = false }
        QuickRecallCustomizePage(
            order = sectionOrder,
            disabledIds = disabledSections,
            onOrderChange = { updated ->
                sectionOrder = updated
                saveSectionOrder(context, updated)
            },
            onToggleSection = { section, enabled ->
                if (!section.lockedOn) {
                    val next = if (enabled) disabledSections - section.id else disabledSections + section.id
                    disabledSections = next
                    saveDisabledSections(context, next)
                }
            },
            onDone = { customizingPage = false },
        )
        return
    }

    if (viewingAllRecent) {
        BackHandler { viewingAllRecent = false }
        QuickRecallRecentlyAddedPage(
            items = allRecentItems ?: recentItems.orEmpty(),
            onBack = { viewingAllRecent = false },
            onOpenItem = { route ->
                viewingAllRecent = false
                onOpen(route)
            },
        )
        return
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 20.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Header: "Quick Recall" on the left, circular 3-dots customize button on the right
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Quick Recall",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = { customizingPage = true },
                    modifier = Modifier.size(36.dp).excludeFromPageSwipe(),
                    shape = CircleShape,
                    color = colors.surfaceVariant.copy(alpha = 0.75f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = "Customize page",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            sectionOrder.forEach { section ->
                val isEnabled = section.lockedOn || section.id !in disabledSections
                if (!isEnabled) return@forEach

                when (section) {
                    QuickRecallSection.NeedsAttention -> {
                        if (attentionSummaryLine.isNotEmpty() || attentionItems.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize()
                                    .clickable {
                                        if (attentionItems.isNotEmpty()) {
                                            attentionDetailsExpanded = !attentionDetailsExpanded
                                        } else if (overdueRemindersCount > 0) {
                                            onOpen(Routes.REMINDERS)
                                        } else if (warrantyEndingAlerts.isNotEmpty()) {
                                            onOpen(Routes.library("Warranties"))
                                        }
                                    }
                                    .excludeFromPageSwipe(),
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0xFF282012),
                                border = BorderStroke(1.dp, attentionTint.copy(alpha = 0.28f)),
                            ) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = attentionTint,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                "Needs attention",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = attentionTint,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                attentionSummaryLine.ifBlank {
                                                    "${attentionItems.sumOf { it.count }} item${if (attentionItems.sumOf { it.count } == 1) "" else "s"} to review"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    AnimatedVisibility(visible = attentionDetailsExpanded && attentionItems.isNotEmpty()) {
                                        Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                                            HorizontalDivider(color = attentionTint.copy(alpha = 0.18f))
                                            Spacer(Modifier.height(6.dp))
                                            val permissionItems = attentionItems.filter { it.onAction != null }
                                            val hiddenPermissions = if (permissionsExpanded) emptyList() else permissionItems.drop(3)
                                            val shownItems = attentionItems.filterNot { it in hiddenPermissions }
                                            shownItems.forEachIndexed { index, item ->
                                                if (item.onAction != null) GlancePermissionRow(item)
                                                else GlanceAttentionRow(item) { onOpen(item.route) }
                                                if (index < shownItems.lastIndex) {
                                                    HorizontalDivider(color = attentionTint.copy(alpha = 0.18f))
                                                }
                                            }
                                            if (permissionItems.size > 3) {
                                                TextButton(
                                                    onClick = { permissionsExpanded = !permissionsExpanded },
                                                    modifier = Modifier.fillMaxWidth().excludeFromPageSwipe(),
                                                ) {
                                                    Text(
                                                        if (permissionsExpanded) "Show fewer permissions"
                                                        else "Show ${permissionItems.size - 3} more permissions",
                                                        color = attentionTint,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    QuickRecallSection.ComingUp -> {
                        Column(Modifier.fillMaxWidth().animateContentSize()) {
                            QuickRecallSectionHeader(
                                title = "Coming up",
                                trailing = {
                                    Text(
                                        "Next 7 days",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                },
                            )
                            if (upcoming.isEmpty()) {
                                Text(
                                    "Nothing scheduled in the next 7 days.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                            } else {
                                Column(Modifier.padding(top = 6.dp)) {
                                    visibleUpcoming.forEachIndexed { index, (item, _) ->
                                        GlanceUpcomingRow(item, now, today)
                                        if (index < visibleUpcoming.lastIndex) {
                                            HorizontalDivider(
                                                color = colors.outlineVariant.copy(alpha = 0.35f),
                                            )
                                        }
                                    }
                                    if (hiddenUpcoming > 0) {
                                        TextButton(
                                            onClick = { upcomingExpanded = !upcomingExpanded },
                                            modifier = Modifier.align(Alignment.End).excludeFromPageSwipe(),
                                        ) {
                                            Text(
                                                if (upcomingExpanded) "Show less" else "+$hiddenUpcoming more",
                                                color = QuickRecallAccent,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    QuickRecallSection.RecentlyAdded -> {
                        Column(Modifier.fillMaxWidth()) {
                            QuickRecallSectionHeader(
                                title = "Recently added",
                                trailing = {
                                    Text(
                                        "View all ›",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { viewingAllRecent = true }
                                            .excludeFromPageSwipe()
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                },
                            )
                            when {
                                recentItems == null -> Text(
                                    "Checking your recent saves…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                                recentItems.isNullOrEmpty() -> Text(
                                    "Your recent saves will appear here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                                else -> Column(Modifier.padding(top = 6.dp)) {
                                    recentItems.orEmpty().forEachIndexed { index, item ->
                                        GlanceRecentRow(item, now) { onOpen(item.route) }
                                        if (index < recentItems.orEmpty().lastIndex) {
                                            HorizontalDivider(
                                                color = colors.outlineVariant.copy(alpha = 0.35f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    QuickRecallSection.Storage -> {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            QuickRecallSectionHeader(
                                title = "Storage",
                                trailing = {
                                    Text(
                                        storage?.totalBytes?.let { "${formatStorageSize(it)} used" } ?: "Measuring…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                },
                            )
                            if (storageTotalBytes > 0L) {
                                Row(
                                    Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                                        .background(colors.surfaceVariant),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    storageSegments.forEach { segment ->
                                        Box(
                                            Modifier
                                                .weight(segment.bytes.toFloat().coerceAtLeast(1f))
                                                .fillMaxHeight()
                                                .background(segment.color),
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.surfaceVariant),
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Temporary screenshots",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        "${temporaryScreenshots.size} item${if (temporaryScreenshots.size == 1) "" else "s"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    onClick = { clearTemporaryScreenshots() },
                                    enabled = temporaryScreenshots.isNotEmpty() && !clearingTemporaryScreenshots,
                                    modifier = Modifier.heightIn(min = 38.dp).excludeFromPageSwipe(),
                                    shape = RoundedCornerShape(20.dp),
                                    color = colors.surfaceVariant.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f)),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = colors.onSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            if (clearingTemporaryScreenshots) "Clearing…" else "Clear",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.onSurface,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom gradient fade
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(120.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, colors.background))),
        )

        // Bottom Action Bar: Long Timeline Button + Circular Extract Text & Scan Docs buttons (matching image)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .excludeFromPageSwipe(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Long button: Timeline (themed with active app theme)
            PrimaryButton(
                text = "Timeline",
                onClick = onOpenTimeline,
                modifier = Modifier.weight(1f),
                leadingIcon = Icons.Outlined.History,
            )

            // Circular button: Extract text (themed with active app theme)
            IconPillButton(
                icon = Icons.Outlined.CameraAlt,
                description = "Extract text",
                onClick = { chooseImageForText() },
            )

            // Circular button: Scan doc (themed with active app theme)
            IconPillButton(
                icon = Icons.Outlined.DocumentScanner,
                description = "Scan docs",
                onClick = onScanDocument,
            )
        }
    }

    if (extractingImageText || extractedImageText != null || extractImageError != null) {
        val lineCount = remember(extractedImageText) { extractedImageText?.lines()?.count { it.isNotBlank() } ?: 0 }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dismissImageText() },
            containerColor = colors.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(44.dp).background(colors.primary.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.TextSnippet, null, tint = colors.primary, modifier = Modifier.size(24.dp))
                    }
                    Column {
                        Text(
                            if (extractingImageText) "Reading image" else if (extractImageError != null) "Couldn't read text" else "Extracted text",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when {
                                extractingImageText -> "On this device"
                                extractImageError != null -> "Nothing was saved"
                                else -> "Read on this device · $lineCount ${if (lineCount == 1) "line" else "lines"}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            },
            text = {
                when {
                    extractingImageText -> Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("Reading this image on your device…", color = colors.onSurfaceVariant)
                    }
                    extractImageError != null -> Surface(color = colors.error.copy(alpha = 0.12f), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.WarningAmber, null, tint = colors.error, modifier = Modifier.size(20.dp))
                            Text(extractImageError.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    else -> Surface(color = colors.onSurface.copy(alpha = 0.06f), shape = RoundedCornerShape(18.dp)) {
                        SelectionContainer {
                            Text(
                                extractedImageText.orEmpty(),
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurface,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    extractedImageText?.let { text ->
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                if (clipboard == null) {
                                    Toast.makeText(context, "Couldn't access clipboard.", Toast.LENGTH_SHORT).show()
                                } else {
                                    val clip = ClipData.newPlainText("Extracted image text", text).apply {
                                        description.extras = android.os.PersistableBundle().apply {
                                            putBoolean("android.content.extra.IS_SENSITIVE", true)
                                        }
                                    }
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "Text copied.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Copy")
                        }
                    }
                    androidx.compose.material3.Button(onClick = { dismissImageText() }, shape = RoundedCornerShape(50)) {
                        Text(if (extractingImageText) "Cancel" else "Done")
                    }
                }
            },
        )
    }
}

@Composable
private fun QuickRecallSectionHeader(
    title: String,
    trailing: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.5.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(QuickRecallAccent),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun QuickRecallCustomizePage(
    order: List<QuickRecallSection>,
    disabledIds: Set<String>,
    onOrderChange: (List<QuickRecallSection>) -> Unit,
    onToggleSection: (QuickRecallSection, Boolean) -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 64.dp.toPx() }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .excludeFromPageSwipe(),
    ) {
        Text(
            "Customize page",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onSurface,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Hold ≡ to reorder. Switch off what you don't use.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))

        order.forEachIndexed { index, section ->
            val isDragging = draggingIndex == index
            val checked = section.lockedOn || section.id !in disabledIds
            Column(
                Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) },
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        Icons.Outlined.DragHandle,
                        contentDescription = "Reorder ${section.title}",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .pointerInput(order, index) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        draggingIndex = index
                                        dragOffsetY = 0f
                                    },
                                    onDragEnd = {
                                        draggingIndex = null
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggingIndex = null
                                        dragOffsetY = 0f
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount
                                        val currentIdx = draggingIndex ?: return@detectVerticalDragGestures
                                        val steps = (dragOffsetY / rowHeightPx).toInt()
                                        if (steps != 0) {
                                            val targetIdx = (currentIdx + steps).coerceIn(0, order.lastIndex)
                                            if (targetIdx != currentIdx) {
                                                val mutable = order.toMutableList()
                                                val moved = mutable.removeAt(currentIdx)
                                                mutable.add(targetIdx, moved)
                                                onOrderChange(mutable)
                                                draggingIndex = targetIdx
                                                dragOffsetY -= steps * rowHeightPx
                                            }
                                        }
                                    },
                                )
                            },
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            section.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface,
                            fontWeight = FontWeight.Bold,
                        )
                        if (section.subtitle != null) {
                            Text(
                                section.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = checked,
                        onCheckedChange = { enabled -> onToggleSection(section, enabled) },
                        enabled = !section.lockedOn,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF14131D),
                            checkedTrackColor = QuickRecallAccent,
                            disabledCheckedThumbColor = colors.onSurfaceVariant.copy(alpha = 0.6f),
                            disabledCheckedTrackColor = colors.surfaceVariant,
                        ),
                    )
                }
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
            }
        }

        Spacer(Modifier.height(28.dp))
        Surface(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(26.dp),
            color = QuickRecallAccent,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "Done",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF14131D),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private enum class RecentFilterTab(val label: String) {
    All("All"),
    Notes("Notes"),
    Receipts("Receipts"),
    Files("Files"),
    Snaps("Snaps"),
}

@Composable
private fun QuickRecallRecentlyAddedPage(
    items: List<RecentlyKeptItem>,
    onBack: () -> Unit,
    onOpenItem: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var selectedTab by rememberSaveable { mutableStateOf(RecentFilterTab.All) }

    val filteredItems = remember(items, selectedTab) {
        items.filter { item ->
            when (selectedTab) {
                RecentFilterTab.All -> true
                RecentFilterTab.Notes -> item.typeLabel.equals("Saved note", ignoreCase = true) || item.typeLabel.contains("Note", ignoreCase = true)
                RecentFilterTab.Receipts -> item.typeLabel.equals("Receipt", ignoreCase = true)
                RecentFilterTab.Files -> item.typeLabel.equals("File", ignoreCase = true)
                RecentFilterTab.Snaps -> item.typeLabel.equals("Screen Snap", ignoreCase = true) || item.typeLabel.contains("Snap", ignoreCase = true)
            }
        }
    }

    val groupedByDate = remember(filteredItems) {
        val zone = ZoneId.systemDefault()
        val formatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
        filteredItems.groupBy { item ->
            Instant.ofEpochMilli(item.createdAt).atZone(zone).toLocalDate()
                .format(formatter)
                .uppercase(Locale.getDefault())
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .excludeFromPageSwipe(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onBack() }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.ChevronLeft,
                contentDescription = "Back",
                tint = colors.onSurface,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "Recently added",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onSurface,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        Spacer(Modifier.height(16.dp))

        // Filter bar: All | Notes | Receipts | Files | Snaps
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF181922),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RecentFilterTab.entries.forEach { tab ->
                    val active = selectedTab == tab
                    Surface(
                        onClick = { selectedTab = tab },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) QuickRecallAccent else Color.Transparent,
                    ) {
                        Text(
                            tab.label,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) Color(0xFF14131D) else colors.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        if (groupedByDate.isEmpty()) {
            Text(
                "No items in ${selectedTab.label.lowercase(Locale.getDefault())}.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            groupedByDate.entries.forEachIndexed { groupIdx, (dateHeader, dayItems) ->
                if (groupIdx > 0) Spacer(Modifier.height(18.dp))
                Text(
                    dateHeader,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                )
                Spacer(Modifier.height(6.dp))
                dayItems.forEachIndexed { idx, item ->
                    val tint = item.category?.tint ?: QuickRecallAccent
                    val icon = item.category?.icon() ?: if (item.typeLabel == "Reminder") Icons.Outlined.Alarm else Icons.Outlined.Description
                    val (_, timeText) = glanceDateAndTime(item.createdAt)
                    val subtitleText = if (item.typeLabel == "Receipt" && item.amount != null && item.amount > 0.0) {
                        "Receipt · ₹${formatCompactCurrency(item.amount)}"
                    } else {
                        item.typeLabel
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpenItem(item.route) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(Color(0xFF1C1D26), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (timeText.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF1F202B),
                            ) {
                                Text(
                                    timeText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (idx < dayItems.lastIndex) {
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}

@Composable
private fun GlanceQuickAction(
    label: String,
    description: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val content = if (primary) Color(0xFF14131D) else colors.onSurfaceVariant
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp).semantics { contentDescription = description }.excludeFromPageSwipe(),
        shape = RoundedCornerShape(22.dp),
        color = if (primary) QuickRecallAccent else Color.Transparent,
        contentColor = content,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, null, tint = content, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                fontWeight = if (primary) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A missing permission: icon, what is missing, and an Allow button that asks right here. */
@Composable
private fun GlancePermissionRow(item: GlanceAttentionItem) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(36.dp).background(item.tint.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.icon, null, tint = item.tint, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            onClick = { item.onAction?.invoke() },
            modifier = Modifier.heightIn(min = 36.dp).excludeFromPageSwipe(),
            shape = CircleShape,
            color = item.tint,
        ) {
            Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(
                    item.action,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (item.tint.luminance() > 0.5f) Color(0xFF2B1B05) else Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun GlanceAttentionRow(item: GlanceAttentionItem, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onClick).excludeFromPageSwipe().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(item.icon, null, tint = item.tint, modifier = Modifier.size(19.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.count.toString(), style = MaterialTheme.typography.titleSmall, color = item.tint, fontWeight = FontWeight.Bold)
            Text(item.action, style = MaterialTheme.typography.labelSmall, color = item.tint, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = item.tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun GlanceRecentRow(item: RecentlyKeptItem, now: Long, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = item.category?.tint ?: colors.primary
    val icon = item.category?.icon() ?: if (item.typeLabel == "Reminder") Icons.Outlined.Alarm else Icons.Outlined.Description
    val shortType = when (item.typeLabel) {
        "Saved note" -> "Note"
        "Screen Snap" -> "Snap"
        else -> item.typeLabel
    }
    val relativeAgo = glanceRelativeAgo(item.createdAt, now)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .excludeFromPageSwipe()
            .padding(horizontal = 2.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(Color(0xFF1C1D26), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$shortType · $relativeAgo",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GlanceUpcomingRow(item: GlanceUpcomingItem, now: Long, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val countdown = glanceCountdown(item, now)
    val badgeLabel = countdown ?: glanceFutureBadge(item.timestamp, today)
    val isSoonPill = countdown != null

    val subtitle = buildString {
        append(formatGlanceMoment(item.timestamp, item.allDay))
        if (!item.recurrenceLabel.isNullOrBlank()) {
            append(" · ")
            append(item.recurrenceLabel)
        } else if (item.kind != "Reminder" && item.kind != "Special day") {
            append(" · ")
            append(item.kind)
        }
    }

    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 2.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(Color(0xFF1C1D26), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(glanceKindIcon(item.kind), null, tint = item.tint, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badgeLabel != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isSoonPill) Color(0xFF123829) else Color(0xFF1F202B),
            ) {
                Text(
                    badgeLabel,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSoonPill) Color(0xFF4ADE80) else colors.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun glanceKindIcon(kind: String): ImageVector = when (kind) {
    "Reminder" -> Icons.Outlined.Alarm
    "Expires" -> Icons.Outlined.Shield
    "Renews", "Ends" -> Icons.Outlined.Autorenew
    "Movie" -> Icons.Outlined.Movie
    "Travel" -> Icons.Outlined.Flight
    else -> Icons.Outlined.CalendarMonth
}

/** "in 22h" or "in 45m" for a timed item that is still ahead and less than a day away; null otherwise. */
private fun glanceCountdown(item: GlanceUpcomingItem, now: Long): String? {
    if (item.allDay) return null
    val minutes = (item.timestamp - now) / 60_000L
    if (minutes < 1L || minutes >= 24L * 60L) return null
    val hours = minutes / 60L
    val rest = minutes % 60L
    return when {
        hours == 0L -> "in ${rest}m"
        else -> "in ${hours}h"
    }
}

private fun glanceFutureBadge(timestamp: Long, today: LocalDate): String? {
    val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
    val days = ChronoUnit.DAYS.between(today, date)
    return when {
        days < 0L -> null
        days == 0L -> "Today"
        days == 1L -> "in 1 day"
        else -> "in $days days"
    }
}

private fun glanceRelativeAgo(createdAt: Long, now: Long): String {
    val diffMs = (now - createdAt).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "Just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 24L -> "${hours}h ago"
        days == 1L -> "1 day ago"
        else -> "$days days ago"
    }
}

/** Splits a moment into a short date ("Fri, 23 Oct") and time ("6:56 pm") for the two-line right edge of a row. */
private fun glanceDateAndTime(timestamp: Long): Pair<String, String> {
    val dateTime = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
    val date = dateTime.toLocalDate()
    val dateText = date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
    val timeText = dateTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())).lowercase(Locale.getDefault())
    return dateText to timeText
}

private fun glanceDayLabel(timestamp: Long, today: LocalDate): String {
    val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
    val days = ChronoUnit.DAYS.between(today, date)
    return when {
        days <= 0L -> "TODAY"
        days == 1L -> "TMRW"
        else -> date.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())).uppercase(Locale.getDefault())
    }
}

private fun reminderGlanceItem(reminder: ReminderEntity): GlanceUpcomingItem {
    val recurrenceLabel = reminder.repeatRule?.let {
        com.recall.app.reminders.ReminderRepeat.fromStored(it)?.label
    }
    return GlanceUpcomingItem(
        timestamp = reminder.scheduledAt,
        title = reminder.title,
        kind = "Reminder",
        allDay = false,
        tint = GlanceReminderTint,
        recurrenceLabel = recurrenceLabel,
    )
}

private fun expiryGlanceItem(alert: HomeExpiryAlert) = GlanceUpcomingItem(
    timestamp = alert.dueAt,
    title = alert.item.title,
    kind = when {
        alert.isWarranty -> "Expires"
        alert.renews -> "Renews"
        else -> "Ends"
    },
    allDay = alert.dateOnly,
    tint = if (alert.isWarranty) GlanceWarrantyTint else GlanceSubscriptionTint,
)

private fun specialDayGlanceItem(day: SpecialDay) = GlanceUpcomingItem(
    timestamp = day.date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
    title = day.title,
    kind = "Special day",
    allDay = true,
    tint = GlanceSpecialDayTint,
)

private fun calendarPlanGlanceItem(plan: CalendarPlan): GlanceUpcomingItem {
    val movie = plan.kind == CalendarPlanKind.Movie
    return GlanceUpcomingItem(
        timestamp = plan.startAt,
        title = plan.title,
        kind = if (movie) "Movie" else "Travel",
        allDay = plan.isAllDay,
        tint = if (movie) GlanceMovieTint else GlanceTravelTint,
    )
}

private fun formatGlanceMoment(timestamp: Long, allDay: Boolean = false, timeZoneId: String? = null): String {
    val zone = timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli(timestamp).atZone(zone)
    val date = dateTime.toLocalDate()
    val dateText = formatGlanceDate(date)
    return if (allDay) dateText else "$dateText · ${dateTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))}"
}

private fun formatGlanceDate(date: LocalDate): String {
    val today = LocalDate.now()
    val days = ChronoUnit.DAYS.between(today, date)
    return when (days) {
        0L -> "Today"
        1L -> "Tomorrow"
        else -> date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
    }
}

private fun formatCompactCurrency(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        minimumFractionDigits = 0
    }
    return formatter.format(amount)
}

private fun formatStorageSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var amount = bytes.toDouble()
    var unit = -1
    do {
        amount /= 1024.0
        unit++
    } while (amount >= 1024.0 && unit < units.lastIndex)
    return String.format(Locale.getDefault(), "%.1f %s", amount, units[unit])
}

// ─────────────────────────────────────────────────────────────────────────────
// Echo panel
//
// The At a glance page is gone: its Coming up, Recently added and Storage cards, plus the Timeline, Extract text
// and Scan docs buttons, now live on the Echo screen (AskRecallScreen). This composable is that content. It reuses
// the data helpers above, so what it shows is exactly what the old page showed.
// ─────────────────────────────────────────────────────────────────────────────

private val EchoPanelCard = Color(0xFF14161B)
private val EchoPanelLine = Color(0xFF262A33)
private val EchoPanelMuted = Color(0xFF9AA0AE)
private val EchoPanelText = Color(0xFFF2F3F7)

/** The "Coming up" card (reminders, expiries, special days, calendar plans for the next days). */
@Composable
internal fun EchoComingUpCard() {
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication
    val now = rememberUiTime()
    val today = remember(now) { Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate() }
    val pageActive = LocalRootPageActive.current

    var upcomingExpanded by rememberSaveable { mutableStateOf(false) }

    val remindersFlow = remember(app) { app.reminderRepository.observeUpcoming(500) }
    val knowledgeFlow = remember(app) { app.knowledgeRepository.observeAll() }
    val reminders by remindersFlow.collectAsState(initial = null)
    val knowledgeRows by knowledgeFlow.collectAsState(initial = null)
    val customDays by app.customDaysRepository.days.collectAsState()
    val preferences = app.homeCardPreferences
    val remindersEnabled by preferences.reminders.collectAsState()
    val calendarDaysEnabled by preferences.calendarDays.collectAsState()
    val birthdaysEnabled by preferences.birthdays.collectAsState()
    val anniversariesEnabled by preferences.anniversaries.collectAsState()
    val warrantyEnabled by preferences.warrantyAlerts.collectAsState()
    val subscriptionEnabled by preferences.subscriptionAlerts.collectAsState()
    val moviesEnabled by preferences.moviePlans.collectAsState()
    val travelEnabled by preferences.travelPlans.collectAsState()

    var calendarGranted by remember { mutableStateOf(CalendarDays.hasPermission(context)) }
    var calendarRevision by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                calendarGranted = CalendarDays.hasPermission(context)
                calendarRevision++
            }
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }

    val specialDays by produceState(
        initialValue = emptyList<SpecialDay>(),
        pageActive, calendarDaysEnabled, birthdaysEnabled, anniversariesEnabled, customDays, calendarGranted, calendarRevision, today,
    ) {
        value = if (pageActive && (calendarDaysEnabled || birthdaysEnabled || anniversariesEnabled || customDays.isNotEmpty())) {
            CalendarDays.upcoming(
                context = context,
                today = today,
                horizonDays = GLANCE_HORIZON_DAYS.toInt(),
                limit = 100,
                festivals = calendarDaysEnabled,
                birthdays = birthdaysEnabled,
                anniversaries = anniversariesEnabled,
                custom = customDays,
            ).filter { it.daysAway in 0..GLANCE_HORIZON_DAYS.toInt() }
        } else emptyList()
    }
    val calendarPlans by produceState(
        initialValue = emptyList<CalendarPlan>(),
        pageActive, calendarGranted, calendarRevision, today, moviesEnabled, travelEnabled,
    ) {
        value = if (pageActive && calendarGranted && (moviesEnabled || travelEnabled)) {
            CalendarDays.upcomingPlans(context, today, GLANCE_HORIZON_DAYS.toInt(), now).filter { plan ->
                when (plan.kind) {
                    CalendarPlanKind.Movie -> moviesEnabled
                    CalendarPlanKind.Travel -> travelEnabled
                }
            }
        } else emptyList()
    }

    val expiryAlerts = remember(knowledgeRows, now, warrantyEnabled, subscriptionEnabled) {
        upcomingExpiryAlerts(knowledgeRows.orEmpty(), now, GLANCE_HORIZON_MILLIS).filter { alert ->
            if (alert.isWarranty) warrantyEnabled else subscriptionEnabled
        }
    }
    val upcoming = remember(reminders, expiryAlerts, specialDays, calendarPlans, now, remindersEnabled) {
        buildList {
            if (remindersEnabled) reminders.orEmpty().asSequence()
                .filter { it.enabled && it.scheduledAt > now && it.scheduledAt - now <= GLANCE_HORIZON_MILLIS }
                .forEach { add(reminderGlanceItem(it)) }
            expiryAlerts.forEach { add(expiryGlanceItem(it)) }
            specialDays.forEach { add(specialDayGlanceItem(it)) }
            calendarPlans.filter { it.isAllDay || it.startAt > now }.forEach { add(calendarPlanGlanceItem(it)) }
        }.sortedWith(compareBy<GlanceUpcomingItem> { it.timestamp }.thenBy { it.title.lowercase(Locale.ROOT) })
    }
    val visibleUpcoming = if (upcomingExpanded) upcoming else upcoming.take(GLANCE_COLLAPSED_UPCOMING)
    val hiddenUpcoming = (upcoming.size - GLANCE_COLLAPSED_UPCOMING).coerceAtLeast(0)

    EchoPanelBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).animateContentSize()) {
            EchoPanelHeader(
                title = "Coming up",
                trailing = if (hiddenUpcoming > 0) (if (upcomingExpanded) "Show less" else "+$hiddenUpcoming more") else null,
                onTrailing = { upcomingExpanded = !upcomingExpanded },
            )
            if (upcoming.isEmpty()) {
                Text(
                    "Nothing scheduled in the next 7 days.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EchoPanelMuted,
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                )
            } else {
                visibleUpcoming.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = EchoPanelLine)
                    EchoUpcomingRow(item, today)
                }
            }
        }
    }
}

/** The "Recently added" card, with See all opening the full list. */
@Composable
internal fun EchoRecentlyAddedCard(libraryVm: LibraryBrowserViewModel, onOpen: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val now = rememberUiTime()
    var viewingAllRecent by rememberSaveable { mutableStateOf(false) }
    val recentItems by libraryVm.recentlyKept.collectAsState()
    val allRecentItems by libraryVm.allRecentlyKept.collectAsState()

    EchoPanelBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            EchoPanelHeader(
                title = "Recently added",
                trailing = if (!recentItems.isNullOrEmpty()) "See all" else null,
                onTrailing = { viewingAllRecent = true },
            )
            when {
                recentItems == null -> Text(
                    "Checking your recent saves…",
                    style = MaterialTheme.typography.bodySmall,
                    color = EchoPanelMuted,
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                )
                recentItems.isNullOrEmpty() -> Text(
                    "Your recent saves will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EchoPanelMuted,
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                )
                else -> recentItems.orEmpty().take(3).forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = EchoPanelLine)
                    EchoRecentRow(item, now) { onOpen(item.route) }
                }
            }
        }
    }

    if (viewingAllRecent) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { viewingAllRecent = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                QuickRecallRecentlyAddedPage(
                    items = allRecentItems ?: recentItems.orEmpty(),
                    onBack = { viewingAllRecent = false },
                    onOpenItem = { route ->
                        viewingAllRecent = false
                        onOpen(route)
                    },
                )
            }
        }
    }
}

@Composable
private fun EchoPanelBox(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = EchoPanelCard,
        border = BorderStroke(1.dp, EchoPanelLine),
        content = content,
    )
}

@Composable
private fun EchoPanelHeader(title: String, trailing: String?, onTrailing: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTrailing)
                    .excludeFromPageSwipe()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun EchoUpcomingRow(item: GlanceUpcomingItem, today: LocalDate) {
    val zone = ZoneId.systemDefault()
    val dayLabel = glanceDayLabel(item.timestamp, today)
    val soon = dayLabel == "TODAY" || dayLabel == "TMRW"
    val timeLabel = if (item.allDay) "All day" else
        Instant.ofEpochMilli(item.timestamp).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())).lowercase(Locale.getDefault())
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            dayLabel,
            modifier = Modifier.width(46.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold),
            color = if (soon) MaterialTheme.colorScheme.primary else EchoPanelMuted,
            maxLines = 1,
        )
        Text(
            timeLabel,
            modifier = Modifier.width(54.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = EchoPanelMuted,
            maxLines = 1,
        )
        Text(
            item.title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = EchoPanelText,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(item.tint))
            Text(
                item.kind,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = item.tint,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EchoRecentRow(item: RecentlyKeptItem, now: Long, onClick: () -> Unit) {
    val tint = item.category?.tint ?: MaterialTheme.colorScheme.primary
    val icon = item.category?.icon() ?: if (item.typeLabel == "Reminder") Icons.Outlined.Alarm else Icons.Outlined.Description
    val shortType = when (item.typeLabel) {
        "Saved note" -> "Note"
        "Screen Snap" -> "Snap"
        else -> item.typeLabel
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .excludeFromPageSwipe()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).background(Color(0xFF1C1D26), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = EchoPanelText,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$shortType · ${glanceRelativeAgo(item.createdAt, now)}",
                style = MaterialTheme.typography.bodySmall,
                color = EchoPanelMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = EchoPanelMuted, modifier = Modifier.size(18.dp))
    }
}

private val EchoHeadlines = listOf(
    "What do you want to do today?",
    "What can I help you remember?",
    "What\u2019s on your mind?",
    "What should we sort out today?",
    "What do you need to find?",
    "Anything you want to keep track of?",
    "What are we remembering today?",
    "What do you want to look up?",
    "How can I help today?",
    "What would you like to save?",
    "What are you looking for?",
    "What\u2019s the plan for today?",
    "Need to find something?",
    "What do you want to get done?",
    "Ready when you are. What\u2019s up?",
    "What shall we tackle first?",
    "What do you want to recall?",
    "Got something to jot down?",
    "What\u2019s next on your list?",
    "Where should we start?",
    "What do you need to remember?",
)

/** One headline per calendar day, cycling through the list. */
internal fun echoHeadlineForToday(): String =
    EchoHeadlines[Math.floorMod(LocalDate.now().toEpochDay(), EchoHeadlines.size.toLong()).toInt()]
