package com.recall.app.widget

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.recall.app.MainActivity
import com.recall.app.RecallApplication
import com.recall.app.ui.components.stickyToneFor
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.screens.LibraryHubScreen
import com.recall.app.ui.screens.ReminderFormScreen
import com.recall.app.ui.screens.RemindersScreen
import com.recall.app.ui.screens.SaveSomethingScreen
import com.recall.app.ui.screens.SavedNotesScreen
import com.recall.app.ui.screens.ThingFormScreen
import com.recall.app.ui.screens.ThingsScreen
import com.recall.app.ui.theme.RecallTheme
import com.recall.app.ui.theme.recallAtmosphere
import java.io.File
import kotlinx.coroutines.launch

/**
 * Any widget button except Echo opens here: the same screen as in the app, shown as a floating card
 * over the home screen, so nothing else of Recall opens. Same history and data as the app; honours App Lock.
 * "Open Recall" at the top jumps to the full app on the same screen.
 */
class WidgetPopupActivity : FragmentActivity() {
    private var unlocked by mutableStateOf(false)
    private var destination by mutableStateOf<String?>(null)
    private val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        destination = intent?.getStringExtra(QuickActionsWidget.EXTRA_DESTINATION)
        val app = application as RecallApplication
        val lockOn = app.appLockPreferences.enabled.value
        if (lockOn) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (!lockOn) unlocked = true
        else authenticate()

        setContent {
            val theme by app.appThemePreferences.currentTheme.collectAsState()
            val themeMode by app.appThemePreferences.currentThemeMode.collectAsState()
            val dynamicColor by app.appThemePreferences.currentDynamicColor.collectAsState()
            RecallTheme(theme = theme, themeMode = themeMode, dynamicColor = dynamicColor) {
                val ready by app.backupReady.collectAsState()
                val recoveryFailed by app.backupRecoveryFailed.collectAsState()
                LaunchedEffect(recoveryFailed) {
                    if (recoveryFailed) {
                        Toast.makeText(this@WidgetPopupActivity, "Open Recall to recover an interrupted restore first.", Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
                BackHandler { finish() }
                // Tapping outside the card closes it.
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() },
                ) {
                    val target = destination
                    val isPasswords = target == QuickActionsWidget.DEST_PASSWORDS ||
                        target == QuickActionsWidget.DEST_LIBRARY_PREFIX + "Passwords"
                    val isStickyNotePopup = target?.startsWith(QuickActionsWidget.DEST_STICKY_NOTE_POPUP) == true
                    if (ready && unlocked && target != null) {
                        if (isStickyNotePopup) {
                            val noteId = Regex("id=(\\d+)").find(target)?.groupValues?.get(1)?.toLongOrNull()
                            StickyNoteWritePopup(
                                initialNoteId = noteId,
                                onDismiss = { finish() },
                                onSaved = { finish() },
                                onOpenAllNotes = { destination = QuickActionsWidget.DEST_STICKY }
                            )
                        } else {
                            Surface(
                                modifier = Modifier.align(Alignment.BottomCenter).statusBarsPadding().imePadding()
                                    .padding(12.dp).fillMaxWidth().fillMaxHeight(0.86f)
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.background,
                            ) {
                                Column(Modifier.fillMaxSize().recallAtmosphere()) {
                                    if (!isPasswords) Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { openRecall(target) }) { Text("Open Recall", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                        Box(Modifier.weight(1f))
                                        IconButton(onClick = { finish() }) {
                                            Icon(Icons.Outlined.Close, "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Box(Modifier.weight(1f).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 28.dp, bottomEnd = 28.dp))) {
                                        key(target) { PopupContent(target) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** A second widget button tapped while a popup is already open shows that section instead. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(QuickActionsWidget.EXTRA_DESTINATION)?.let { destination = it }
    }

    @androidx.compose.runtime.Composable
    private fun PopupContent(target: String) {
        val nav = rememberNavController()
        val context = this
        fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        fun back() { if (!nav.popBackStack()) finish() }
        // The popup knows these screens; anything else is opened in the full app.
        fun open(route: String) {
            val known = route.startsWith("library_card") || route.startsWith("documents") ||
                route.startsWith("passwords") || route.startsWith("your_cards") ||
                route.startsWith("thing_form") || route.startsWith("reminder_form") ||
                route.startsWith("save_something") || route == Routes.THINGS ||
                route == Routes.SAVED_NOTES || route == Routes.SAVED_NOTES_WRITE || route == Routes.REMINDERS
            if (known) nav.navigate(route) { launchSingleTop = true } else openRecall(target)
        }
        val startTab = when {
            target == QuickActionsWidget.DEST_FILES -> "Documents"
            target == QuickActionsWidget.DEST_PASSWORDS -> "Passwords"
            target == QuickActionsWidget.DEST_COMMITMENTS -> "Commitments"
            target == QuickActionsWidget.DEST_CAPTURES -> "Captures"
            target == QuickActionsWidget.DEST_YOUR_CARDS -> "YourCards"
            target.startsWith(QuickActionsWidget.DEST_LIBRARY_PREFIX) -> target.removePrefix(QuickActionsWidget.DEST_LIBRARY_PREFIX)
            else -> ""
        }
        val startCustomId = Regex("^library_card\\?customCardId=(\\d+)$").find(target)?.groupValues?.get(1)?.toLongOrNull()
        val start = when {
            target == QuickActionsWidget.DEST_STICKY -> Routes.SAVED_NOTES_WRITE
            target == QuickActionsWidget.DEST_REMINDERS -> Routes.REMINDERS
            startTab.equals("Documents", true) || startTab.equals("Files", true) ||
                startTab.equals("Vault", true) || startTab.equals("SharedVault", true) -> Routes.DOCUMENTS
            startTab.equals("Passwords", true) || startTab.equals("Security", true) -> Routes.PASSWORDS
            startTab.equals("YourCards", true) || startTab.equals("Your Cards", true) -> Routes.YOUR_CARDS
            startTab.equals("Commitments", true) || startTab.equals("Warranties", true) ||
                startTab.equals("Subscriptions", true) -> Routes.COMMITMENTS
            startTab.equals("Captures", true) || startTab.equals("Screenshots", true) ||
                startTab.equals("TemporaryClick", true) -> Routes.CAPTURES
            startTab.equals("Receipts", true) || startCustomId != null -> Routes.LIBRARY_CARD
            else -> { finish(); return }
        }
        val idArg = listOf(navArgument("id") { type = NavType.StringType })
        val inputArg = navArgument("input") { type = NavType.StringType; defaultValue = "" }
        val actionOnlyArgs = listOf(navArgument("action") { type = NavType.StringType; defaultValue = "" })
        NavHost(navController = nav, startDestination = start, modifier = Modifier.fillMaxSize()) {
            composable(Routes.DOCUMENTS, arguments = actionOnlyArgs) { entry ->
                com.recall.app.ui.screens.DocumentsHubScreen(
                    onBack = ::back,
                    onMessage = ::message,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.PASSWORDS, arguments = actionOnlyArgs) { entry ->
                com.recall.app.ui.screens.PasswordsScreen(
                    onBack = ::back,
                    onMessage = ::message,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.YOUR_CARDS, arguments = actionOnlyArgs) { entry ->
                com.recall.app.ui.screens.YourCardsScreen(
                    onBack = ::back,
                    onMessage = ::message,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.COMMITMENTS, arguments = actionOnlyArgs) { entry ->
                com.recall.app.ui.screens.CommitmentsHubScreen(
                    onBack = ::back,
                    onMessage = ::message,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(Routes.CAPTURES, arguments = actionOnlyArgs) { entry ->
                val dropVm: com.recall.app.ui.screens.DropViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                com.recall.app.ui.screens.CapturesHubScreen(
                    dropVm = dropVm,
                    onBack = ::back,
                    onMessage = ::message,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                )
            }
            composable(
                Routes.LIBRARY_CARD,
                arguments = listOf(
                    navArgument("tab") { type = NavType.StringType; defaultValue = "" },
                    navArgument("action") { type = NavType.StringType; defaultValue = "" },
                    navArgument("customCardId") { type = NavType.LongType; defaultValue = -1L },
                ),
            ) { entry ->
                // The first screen has no tab in its route; it shows the section the widget button stands for.
                val isStart = nav.previousBackStackEntry == null
                val tabArg = entry.arguments?.getString("tab").orEmpty()
                val customId = entry.arguments?.getLong("customCardId")?.takeIf { it > 0 }
                    ?: if (isStart) startCustomId else null
                LibraryHubScreen(
                    onOpen = ::open, onMessage = ::message,
                    initialTab = if (tabArg.isBlank() && isStart && customId == null) startTab else tabArg,
                    initialAction = entry.arguments?.getString("action").orEmpty(),
                    initialCustomCardId = customId,
                    directDestination = true, onDestinationBack = ::back,
                )
            }
            composable(Routes.SAVED_NOTES_WRITE) { SavedNotesScreen(onBack = ::back, onOpen = ::open, onMessage = ::message, focusComposer = true) }
            composable(Routes.SAVED_NOTES) { SavedNotesScreen(onBack = ::back, onOpen = ::open, onMessage = ::message) }
            // Tapping a sticky note card edits it right here instead of jumping to the full app.
            composable(
                Routes.SAVE_SOMETHING,
                arguments = listOf(navArgument(Routes.MEMORY_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) { entry ->
                val memoryId = entry.arguments?.getLong(Routes.MEMORY_ID)?.takeIf { it >= 0 }
                SaveSomethingScreen(memoryId = memoryId, onBack = ::back)
            }
            composable(Routes.REMINDERS) {
                RemindersScreen(
                    onBack = ::back,
                    onNew = { open(Routes.reminderForm(Routes.NEW)) },
                    onOpen = { open(Routes.reminderForm(it.toString())) },
                    onMessage = ::message,
                )
            }
            composable(Routes.REMINDER_FORM, arguments = idArg + inputArg) { entry ->
                val reminderId = entry.arguments?.getString("id")?.toLongOrNull()
                ReminderFormScreen(
                    reminderId = reminderId,
                    initialInput = entry.arguments?.getString("input").orEmpty(),
                    onBack = ::back,
                    onSaved = { _ -> nav.popBackStack(); message("Reminder saved") },
                )
            }
            composable(Routes.THINGS) {
                ThingsScreen(onBack = ::back, onAdd = { open(Routes.thingForm(Routes.NEW)) }, onOpen = { open(Routes.editThing(it)) }, onMessage = ::message)
            }
            composable(Routes.THING_FORM, arguments = idArg + inputArg) { entry ->
                val thingId = entry.arguments?.getString("id")?.toLongOrNull()
                ThingFormScreen(
                    thingId = thingId, onBack = ::back, initialInput = entry.arguments?.getString("input").orEmpty(),
                    onSaved = { _ -> nav.popBackStack(); message("Item saved") },
                )
            }
        }
    }

    /** Opens the full app on the same section. */
    private fun openRecall(target: String) {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                action = QuickActionsWidget.ACTION_OPEN
                putExtra(QuickActionsWidget.EXTRA_DESTINATION, target)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
        )
        finish()
    }

    private fun authenticate() {
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, "Open Recall to unlock first.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlocked = true }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { finish() }
        })
        try {
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Recall").setSubtitle("Confirm your identity to continue")
                    .setAllowedAuthenticators(authenticators).build()
            )
        } catch (_: Exception) { finish() }
    }

    @Composable
    private fun StickyNoteWritePopup(
        initialNoteId: Long? = null,
        onDismiss: () -> Unit,
        onSaved: () -> Unit,
        onOpenAllNotes: () -> Unit,
    ) {
        val context = LocalContext.current
        val app = context.applicationContext as RecallApplication
        val scope = rememberCoroutineScope()
        var noteText by rememberSaveable { mutableStateOf("") }
        var activeNoteId by rememberSaveable(initialNoteId) { mutableStateOf(initialNoteId) }
        val focusRequester = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current

        var draftImages by remember { mutableStateOf<List<String>>(emptyList()) }
        var draftImageBusy by remember { mutableStateOf(false) }

        LaunchedEffect(initialNoteId) {
            if (initialNoteId != null) {
                val existing = withContext(Dispatchers.IO) { app.memoryRepository.get(initialNoteId) }
                if (existing != null) {
                    noteText = com.recall.app.ui.screens.joinStickyText(existing.title, existing.note)
                    draftImages = existing.images()
                }
            }
            kotlinx.coroutines.delay(120)
            runCatching {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }

        fun stageDraftImages(uris: List<android.net.Uri>) {
            if (uris.isEmpty() || draftImageBusy) return
            val remaining = (15 - draftImages.size).coerceAtLeast(0)
            if (remaining == 0) {
                Toast.makeText(context, "Maximum 15 images per note", Toast.LENGTH_SHORT).show()
                return
            }
            draftImageBusy = true
            scope.launch {
                val imported = mutableListOf<String>()
                for (uri in uris.take(remaining)) {
                    val path = app.memoryRepository.importImage(uri)
                    if (path != null) imported.add(path)
                }
                draftImageBusy = false
                if (imported.isEmpty()) {
                    Toast.makeText(context, "Couldn't use that image", Toast.LENGTH_SHORT).show()
                } else {
                    draftImages = (draftImages + imported).take(15)
                }
            }
        }

        var pendingCapturePath by rememberSaveable { mutableStateOf<String?>(null) }
        val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val path = pendingCapturePath
            pendingCapturePath = null
            if (success && path != null) {
                val file = File(path)
                if (file.isFile) {
                    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    stageDraftImages(listOf(uri))
                }
            }
        }

        fun takePhoto() {
            try {
                val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                val file = File(dir, "note_${System.currentTimeMillis()}.jpg")
                val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                pendingCapturePath = file.absolutePath
                cameraLauncher.launch(uri)
            } catch (_: Exception) {
                Toast.makeText(context, "Couldn't open camera", Toast.LENGTH_SHORT).show()
            }
        }

        val noteImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) stageDraftImages(uris)
        }

        fun saveNote() {
            val clean = noteText.trim()
            if (clean.isBlank() && draftImages.isEmpty()) {
                Toast.makeText(context, "Write something to save", Toast.LENGTH_SHORT).show()
                return
            }
            val (title, body) = com.recall.app.ui.screens.splitStickyText(clean)
            val currentId = activeNoteId
            scope.launch {
                try {
                    if (currentId != null) {
                        app.memoryRepository.update(
                            id = currentId,
                            title = title.ifBlank { "Photo note" },
                            note = body,
                            category = null,
                            images = draftImages
                        )
                    } else {
                        app.memoryRepository.create(
                            title = title.ifBlank { "Photo note" },
                            note = body,
                            category = null,
                            imagePath = draftImages.firstOrNull(),
                            images = draftImages
                        )
                    }
                    StickyNoteWidget.refresh(context)
                    Toast.makeText(context, if (currentId != null) "Sticky note updated" else "Sticky note saved", Toast.LENGTH_SHORT).show()
                    onSaved()
                } catch (_: Exception) {
                    Toast.makeText(context, "Couldn't save note", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // The widget pop-up always opens in midnight blue, whatever colour the note has in the app.
        val tone = com.recall.app.ui.components.StickyMidnightTone

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
                shape = RoundedCornerShape(24.dp),
                color = tone.paper, // Exact sticky paper color matching in-app note
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tone.wash)
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.EditNote,
                            contentDescription = null,
                            tint = tone.accent,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (activeNoteId != null) "Edit Sticky Note" else "New Sticky Note",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = tone.ink
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onOpenAllNotes) {
                            Text(
                                "All notes",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tone.accent.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Close",
                                tint = tone.accent.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    BasicTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 220.dp)
                            .focusRequester(focusRequester),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = tone.ink,
                            fontSize = 16.sp,
                            lineHeight = 22.sp
                        ),
                        cursorBrush = SolidColor(tone.accent),
                        decorationBox = { inner ->
                            Box {
                                if (noteText.isEmpty()) {
                                    Text(
                                        "Write your sticky note here…",
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            color = tone.ink.copy(alpha = 0.45f),
                                            fontSize = 16.sp
                                        )
                                    )
                                }
                                inner()
                            }
                        }
                    )

                    if (draftImages.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(draftImages) { path ->
                                val file = app.memoryRepository.photoFile(path)
                                Box(modifier = Modifier.size(60.dp)) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(file).build(),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { noteImagePicker.launch("image/*") },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Outlined.Image, "Add photo", tint = tone.accent.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
                        }
                        IconButton(
                            onClick = ::takePhoto,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Outlined.PhotoCamera, "Take photo", tint = tone.accent.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = ::saveNote,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tone.accent,
                                contentColor = Color(0xFF07080C)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (activeNoteId != null) "Update" else "Save Note",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
