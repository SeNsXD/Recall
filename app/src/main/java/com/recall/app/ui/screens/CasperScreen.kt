package com.recall.app.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.recall.app.R
import com.recall.app.RecallApplication
import com.recall.app.floating.CasperPreferences
import com.recall.app.floating.CasperService
import com.recall.app.floating.getCategoryIcon
import com.recall.app.tile.CasperTileService
import com.recall.app.ui.components.RecallBackButton
import com.recall.app.ui.components.RecallCard
import com.recall.app.ui.components.SectionHeader
import com.recall.app.ui.theme.*
import kotlin.math.roundToInt

enum class QuickAccessMode { Bubble, EdgeTab }

/**
 * Full-screen Material 3 Expressive configuration page for Echo Quick Access (Floating Companion).
 * Screenshot and Screen Recording have been removed; Pinned Quick Access shows only active cards.
 */
@Composable
fun CasperScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val successColor = recallSuccessColor()
    val warningColor = recallWarningColor()
    val casperPrefs = remember { CasperPreferences(context) }

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var isCasperEnabled by remember { mutableStateOf(casperPrefs.isEnabled() && hasOverlayPermission) }

    var hideBubble by remember { mutableStateOf(casperPrefs.isHideBubble()) }
    var edgeSwipeToOpen by remember { mutableStateOf(casperPrefs.isEdgeSwipeToOpen()) }

    var currentMode by remember(hideBubble) {
        mutableStateOf(if (hideBubble) QuickAccessMode.EdgeTab else QuickAccessMode.Bubble)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                isCasperEnabled = casperPrefs.isEnabled() && hasOverlayPermission
                hideBubble = casperPrefs.isHideBubble()
                edgeSwipeToOpen = casperPrefs.isEdgeSwipeToOpen()
                currentMode = if (hideBubble) QuickAccessMode.EdgeTab else QuickAccessMode.Bubble
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var arrowAlphaFloat by remember { mutableFloatStateOf(casperPrefs.getArrowAlpha()) }

    val app = remember { context.applicationContext as RecallApplication }
    val customCardsLoaded by remember { app.database.customLibraryDao().observeCards() }
        .collectAsState(initial = null)
    val customCards = customCardsLoaded.orEmpty()
    var deckKeys by remember { mutableStateOf(casperPrefs.getDeckKeys()) }

    // Only active live destinations in Pinned Quick Access (dead Echo, Vault, Screenshot, Screen Recording excluded)
    val libraryOptions = remember(customCards) {
        buildList {
            add(CasperPickOption(CasperPreferences.STICKY_KEY, "Sticky Note", "Quick note with photos", null, Icons.Outlined.NoteAlt, null))
            add(CasperPickOption("category:${RecallCategory.Receipts.name}", "Receipts", "Bills & totals", RecallCategory.Receipts, Icons.Outlined.ReceiptLong, null))
            add(CasperPickOption(CasperPreferences.DOCUMENTS_KEY, "Documents", "Files & scans", null, Icons.Outlined.FolderOpen, null))
            add(CasperPickOption(CasperPreferences.COMMITMENTS_KEY, "Commitments", "Subscriptions & warranties", null, Icons.Outlined.EventRepeat, null))
            add(CasperPickOption(CasperPreferences.CAPTURES_KEY, "Captures", "Screenshots & media", null, Icons.Outlined.PhotoLibrary, null))
            add(CasperPickOption("category:${RecallCategory.Passwords.name}", "Passwords", "Saved logins", RecallCategory.Passwords, Icons.Outlined.Key, null))
            add(CasperPickOption(CasperPreferences.YOUR_CARDS_KEY, "Your Cards", "IDs & payment cards", null, Icons.Outlined.CreditCard, null))
            add(CasperPickOption("category:${RecallCategory.Reminders.name}", "Reminders", "Alerts & alarms", RecallCategory.Reminders, Icons.Outlined.NotificationsActive, null))
            customCards
                .filterNot { it.name.equals("Your Cards", ignoreCase = true) || it.name.equals("Documents", ignoreCase = true) }
                .forEach { c ->
                    add(
                        CasperPickOption(
                            key = "custom:${c.id}",
                            title = c.name,
                            subtitle = "Custom card",
                            category = null,
                            explicitIcon = customCardIcon(c.iconId),
                            tint = customCardAccent(c.accentId).ink,
                        )
                    )
                }
        }
    }

    // Drop picked cards that are no longer active
    LaunchedEffect(customCardsLoaded) {
        if (customCardsLoaded == null) return@LaunchedEffect
        val valid = libraryOptions.map { it.key }.toSet()
        val cleaned = deckKeys.filter { it in valid }
        if (cleaned.size != deckKeys.size) {
            val fixed = CasperPreferences.normalizeDeckKeys(cleaned)
            casperPrefs.setDeckKeys(fixed)
            deckKeys = fixed
            CasperService.notifyPrefsChanged(context)
        }
    }

    fun applyCustomizationInstant() {
        CasperService.notifyPrefsChanged(context)
    }

    fun toggleDeckCard(key: String) {
        if (key in deckKeys) {
            if (deckKeys.size <= CasperPreferences.MIN_DECK_CARDS) {
                onMessage("Echo needs at least ${CasperPreferences.MIN_DECK_CARDS} card")
                return
            }
            deckKeys = deckKeys - key
        } else {
            if (deckKeys.size >= CasperPreferences.MAX_DECK_CARDS) {
                onMessage("You can pick up to ${CasperPreferences.MAX_DECK_CARDS} cards")
                return
            }
            deckKeys = deckKeys + key
        }
        casperPrefs.setDeckKeys(deckKeys)
        applyCustomizationInstant()
    }

    fun requestAddQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = context.getSystemService(StatusBarManager::class.java)
            val component = ComponentName(context, CasperTileService::class.java)
            statusBarManager?.requestAddTileService(
                component,
                "Echo",
                Icon.createWithResource(context, R.drawable.ic_echo_sparkle),
                context.mainExecutor,
            ) { result ->
                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) {
                    onMessage("Echo tile added to Quick Settings!")
                } else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                    onMessage("Tile is already in your Quick Settings panel")
                }
            }
        } else {
            onMessage("Pull down Quick Settings twice, tap Edit, and drag 'Echo' into active tiles.")
        }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = Settings.canDrawOverlays(context)
        hasOverlayPermission = granted
        if (granted) {
            when (currentMode) {
                QuickAccessMode.Bubble -> {
                    casperPrefs.setHideBubble(false)
                    casperPrefs.setEnabled(true)
                    hideBubble = false
                    isCasperEnabled = true
                    runCatching { CasperService.start(context) }
                    CasperService.notifyPrefsChanged(context)
                    onMessage("Echo Bubble active")
                }
                QuickAccessMode.EdgeTab -> {
                    casperPrefs.setHideBubble(true)
                    casperPrefs.setEnabled(true)
                    hideBubble = true
                    isCasperEnabled = true
                    runCatching { CasperService.start(context) }
                    CasperService.notifyPrefsChanged(context)
                    onMessage("Echo Quick Access active")
                }
            }
            requestAddQuickSettingsTile()
        } else {
            isCasperEnabled = false
            onMessage("Overlay permission required for Echo")
        }
    }

    val selectMode: (QuickAccessMode) -> Unit = { mode ->
        if (!hasOverlayPermission) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
            overlayPermissionLauncher.launch(intent)
        } else {
            currentMode = mode
            when (mode) {
                QuickAccessMode.Bubble -> {
                    casperPrefs.setHideBubble(false)
                    casperPrefs.setEnabled(true)
                    hideBubble = false
                    isCasperEnabled = true
                    runCatching { CasperService.start(context) }
                    CasperService.notifyPrefsChanged(context)
                    onMessage("Echo Bubble active")
                }
                QuickAccessMode.EdgeTab -> {
                    casperPrefs.setHideBubble(true)
                    casperPrefs.setEnabled(true)
                    hideBubble = true
                    isCasperEnabled = true
                    runCatching { CasperService.start(context) }
                    CasperService.notifyPrefsChanged(context)
                    onMessage("Echo Quick Access active")
                }
            }
        }
    }

    val isAnyActive = isCasperEnabled

    Scaffold(
        topBar = {
            Surface(color = cs.background, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RecallBackButton(onClick = onBack)
                        Column {
                            Text(
                                text = "Echo Quick Access",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = cs.onSurface,
                            )
                            Text(
                                text = "Floating Echo companion",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (isAnyActive) successColor.copy(alpha = 0.16f) else cs.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isAnyActive) successColor else cs.onSurfaceVariant.copy(alpha = 0.45f)),
                            )
                            Text(
                                text = if (isAnyActive) "Active" else "Off",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isAnyActive) successColor else cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        containerColor = cs.background,
        modifier = modifier.fillMaxSize(),
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (!hasOverlayPermission) item {
                SectionHeader("PERMISSION REQUIRED")
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = warningColor.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = warningColor, modifier = Modifier.size(20.dp))
                            Text(
                                "Overlay Permission Required",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = warningColor,
                            )
                        }
                        Text(
                            "Allow Echo to display over other apps so the floating assistant can help while reading, browsing, or working.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface,
                        )
                        Button(
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                )
                                overlayPermissionLauncher.launch(intent)
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                        ) {
                            Text("Grant Overlay Permission", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                SectionHeader("COMPANION STYLE")
                Spacer(Modifier.height(8.dp))
                RecallCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Choose how Echo stays accessible",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface,
                        )

                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            val modes = listOf(
                                QuickAccessMode.Bubble to "Bubble",
                                QuickAccessMode.EdgeTab to "Edge tab",
                            )
                            modes.forEachIndexed { index, (mode, label) ->
                                SegmentedButton(
                                    selected = currentMode == mode && isAnyActive,
                                    onClick = { selectMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                                    label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                )
                            }
                        }

                        Text(
                            text = when (currentMode) {
                                QuickAccessMode.Bubble -> "Floating companion bubble you can freely move anywhere on your screen."
                                QuickAccessMode.EdgeTab -> if (edgeSwipeToOpen)
                                    "Docked edge tab resting along screen border; swipe inward to expand, drag up or down to move."
                                else
                                    "Docked edge tab resting along screen border; tap to expand, drag to switch sides."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }

            if (currentMode == QuickAccessMode.EdgeTab) item {
                SectionHeader("RESTING EDGE TAB")
                Spacer(Modifier.height(8.dp))
                RecallCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Open edge tab by",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurface,
                            )
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                val openModes = listOf(false to "Tap", true to "Swipe")
                                openModes.forEachIndexed { index, (swipe, label) ->
                                    SegmentedButton(
                                        selected = edgeSwipeToOpen == swipe,
                                        onClick = {
                                            edgeSwipeToOpen = swipe
                                            casperPrefs.setEdgeSwipeToOpen(swipe)
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(index, openModes.size),
                                        label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                    )
                                }
                            }
                            Text(
                                if (edgeSwipeToOpen) "Swipe the tab toward the middle of the screen to open. A plain tap does nothing."
                                else "Tap the tab to open it. Drag vertically or across to reposition.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Edge Tab Visibility",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onSurface,
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = cs.primaryContainer,
                                ) {
                                    Text(
                                        "${(arrowAlphaFloat * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = cs.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            Text(
                                "Adjust opacity of the resting tab along the screen edge",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                            Slider(
                                value = arrowAlphaFloat,
                                onValueChange = { newVal ->
                                    arrowAlphaFloat = newVal
                                    casperPrefs.setArrowAlpha(newVal)
                                    applyCustomizationInstant()
                                },
                                valueRange = 0.15f..1.0f,
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader("PINNED QUICK ACCESS CARDS")
                Spacer(Modifier.height(8.dp))
                RecallCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Pick 1 to ${CasperPreferences.MAX_DECK_CARDS} active cards for Quick Access",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                shape = CircleShape,
                                color = cs.primaryContainer,
                            ) {
                                Text(
                                    "${deckKeys.size} / ${CasperPreferences.MAX_DECK_CARDS}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }

                        libraryOptions.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEach { option ->
                                    val order = deckKeys.indexOf(option.key)
                                    val isPicked = order >= 0
                                    val icon = option.explicitIcon ?: getCategoryIcon(option.category)
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (isPicked) cs.primaryContainer else cs.surfaceContainerHigh,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { toggleDeckCard(option.key) },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 11.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                icon,
                                                contentDescription = null,
                                                tint = if (isPicked) cs.onPrimaryContainer else (option.tint ?: cs.primary),
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                option.title,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isPicked) cs.onPrimaryContainer else cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isPicked) cs.primary else cs.surfaceContainerHighest),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isPicked) {
                                                    Text(
                                                        "${order + 1}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold),
                                                        color = cs.onPrimary,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader("PRIVACY")
                Spacer(Modifier.height(8.dp))
                RecallCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(successColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                tint = successColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            "100% on-device & private. Echo never transmits screen or note data to a cloud service.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private data class CasperPickOption(
    val key: String,
    val title: String,
    val subtitle: String,
    val category: RecallCategory?,
    val explicitIcon: ImageVector?,
    val tint: Color?,
)
