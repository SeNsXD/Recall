package com.recall.app.ui.screens

import com.recall.app.ui.navigation.excludeFromPageSwipe
import com.recall.app.ui.navigation.LocalRootPageActive
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.*
import kotlinx.coroutines.launch
import android.Manifest
import java.io.File
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.recall.app.ask.*
import com.recall.app.data.customCardKey
import com.recall.app.ui.components.RecallQuickAction
import com.recall.app.ui.components.EchoSpeechOutput
import com.recall.app.ui.components.SubscriptionReviewDialog
import com.recall.app.ui.components.DocumentScannerDialog
import com.recall.app.ui.components.FilePreviewDialog
import com.recall.app.ui.components.AskFileInlinePreview
import com.recall.app.ui.components.AddReceiptDialog
import androidx.compose.foundation.border
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.theme.*
import com.recall.app.ui.util.OpenResult
import com.recall.app.ui.util.openDropFile
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AskRecallScreen(
    onBack: (() -> Unit)?,
    onOpen: (String) -> Unit = {},
    onReminderSaved: (Boolean) -> Unit = {},
    onUndoMessage: ((String, () -> Unit, () -> Unit) -> Unit)? = null,
    vm: AskRecallViewModel = viewModel(),
) {
    // Echo uses its own font (Manrope); colors still follow the app theme accent.
    MaterialTheme(colorScheme = MaterialTheme.colorScheme, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography.withEchoFont()) {
        AskRecallScreenBody(onBack, onOpen, onReminderSaved, onUndoMessage, vm)
    }
}

@Composable
private fun StandaloneAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandIn(),
    exit: ExitTransition = shrinkOut() + fadeOut(),
    label: String = "AnimatedVisibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter,
        exit = exit,
        label = label,
        content = content
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AskRecallScreenBody(
    onBack: (() -> Unit)?,
    onOpen: (String) -> Unit,
    onReminderSaved: (Boolean) -> Unit,
    onUndoMessage: ((String, () -> Unit, () -> Unit) -> Unit)?,
    vm: AskRecallViewModel,
) {
    val content by vm.content.collectAsState()
    val locks by vm.locks.collectAsState()
    var previewKey by remember { mutableStateOf<String?>(null) }
    var stagedPreviewId by remember { mutableStateOf<String?>(null) }
    var detailKey by remember { mutableStateOf<String?>(null) }
    var otherDestination by remember { mutableStateOf(false) }
    var reviewSubscription by remember { mutableStateOf(false) }
    var showLocked by remember { mutableStateOf(false) }
    var externalError by remember { mutableStateOf<String?>(null) }
    var permissionPending by remember { mutableStateOf(false) }
    var showScannerDialog by remember { mutableStateOf(false) }
    var visibleCount by remember(vm.request) { mutableIntStateOf(5) }
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val recall = context.applicationContext as com.recall.app.RecallApplication
    var quickSearchQuery by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = quickSearchQuery.isNotBlank()) {
        quickSearchQuery = ""
    }
    val storedPasswords by recall.passwordVaultRepository.entries.collectAsState()
    val storedMemories by recall.database.memoryDao().observeAll().collectAsState(emptyList())
    val storedCards by recall.database.customLibraryDao().observeAllEntries().collectAsState(emptyList())
    val storedFiles by recall.fileRepository.observeAll().collectAsState(emptyList())
    val storedReminders by recall.database.reminderDao().observeAll().collectAsState(emptyList())
    val storedSmartNotes by recall.database.smartNoteDao().observeUnlockedNotes().collectAsState(emptyList())
    val storedKnowledge by recall.knowledgeRepository.observeAll().collectAsState(emptyList())
    val socialLinks by recall.socialLinks.links.collectAsState()

    val searchResults = remember(quickSearchQuery, storedPasswords, storedMemories, storedCards, storedFiles, storedReminders, storedSmartNotes, storedKnowledge) {
        searchRecallStoredItems(
            query = quickSearchQuery,
            passwords = storedPasswords,
            memories = storedMemories,
            customEntries = storedCards,
            files = storedFiles,
            reminders = storedReminders,
            smartNotes = storedSmartNotes,
            knowledgeItems = storedKnowledge,
        )
    }

    val copySearchItem: (QuickSearchItem) -> Unit = { item ->
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(item.copyLabel, item.copyText))
        Toast.makeText(context, "${item.copyLabel} copied to clipboard", Toast.LENGTH_SHORT).show()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val speechOutput = remember(context) { EchoSpeechOutput(context) }
    val speaking by speechOutput.speaking.collectAsState()
    val echoMemories by vm.echoMemories.collectAsState()
    val profilePrefs = remember(context) { com.recall.app.data.ProfilePreferences(context) }
    val speakingSpeed by profilePrefs.speakingSpeed.collectAsState()
    val preferredVoiceName by profilePrefs.preferredVoiceName.collectAsState()
    val userName by profilePrefs.name.collectAsState()
    val hello = remember {
        when (java.time.LocalTime.now().hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Hello"
        }
    }
    val greeting = (if (userName.isBlank()) hello else "$hello, $userName").uppercase()
    val voiceController = remember { com.recall.app.ui.components.VoiceInputController() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(speakingSpeed) { speechOutput.setSpeechRate(speakingSpeed) }
    LaunchedEffect(preferredVoiceName) { speechOutput.setPreferredVoice(preferredVoiceName) }

    DisposableEffect(speechOutput, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                voiceController.stop()
                speechOutput.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            voiceController.stop()
            speechOutput.close()
        }
    }

    LaunchedEffect(speechOutput) {
        speechOutput.onAudioFocusLost = {
            voiceController.stop()
        }
    }

    fun speakEcho(text: String) {
        if (speaking) speechOutput.stop()
        else if (!speechOutput.speak(text)) Toast.makeText(context, "An offline voice for your device language isn't ready. Check your offline text-to-speech voices, or keep reading.", Toast.LENGTH_LONG).show()
    }
    val working = vm.isWorking || permissionPending
    val memoryOnlyRequest = when (vm.request) {
        is AskRecallIntent.RememberPreference, AskRecallIntent.ListEchoMemories,
        is AskRecallIntent.ForgetEchoMemory, AskRecallIntent.ClearEchoMemories,
        is AskRecallIntent.InAppSetting, is AskRecallIntent.InAppUtility, is AskRecallIntent.FollowUp,
        is AskRecallIntent.MathResult -> true
        else -> false
    }
    val results = remember(content, vm.request, locks) { vm.results(content) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::attach) }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::attach) }
    val imagePicker = galleryPicker
    // Camera capture for the attach menu. The path is saved so a rotation while the camera is open doesn't lose the shot.
    var showAttachSheet by remember { mutableStateOf(false) }
    var capturePath by rememberSaveable { mutableStateOf<String?>(null) }
    fun captureUri(file: java.io.File) = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    fun finishCapture(ok: Boolean) {
        val file = capturePath?.let { File(it) }
        capturePath = null
        if (ok && file != null && file.isFile && file.length() > 0L) vm.attach(captureUri(file))
        else { file?.delete(); if (ok) externalError = "The camera didn't save anything. Try again." }
    }
    val photoCapture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> finishCapture(ok) }
    val videoCapture = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok -> finishCapture(ok) }
    fun launchCapture(video: Boolean) {
        if (working) return
        try {
            val dir = File(context.cacheDir, "camera/echo").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
            dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
            val file = File(dir, "echo_${java.util.UUID.randomUUID()}.${if (video) "mp4" else "jpg"}").apply { createNewFile() }
            capturePath = file.path
            if (video) videoCapture.launch(captureUri(file)) else photoCapture.launch(captureUri(file))
        } catch (_: android.content.ActivityNotFoundException) {
            capturePath?.let { File(it).delete() }; capturePath = null
            externalError = "No camera app is available."
        } catch (_: Exception) {
            capturePath?.let { File(it).delete() }; capturePath = null
            externalError = "Couldn't open the camera. Try again."
        }
    }
    var showExtractDialog by rememberSaveable { mutableStateOf(false) }
    var extractLoading by remember { mutableStateOf(false) }
    var quickExtractedText by rememberSaveable { mutableStateOf("") }
    var extractError by rememberSaveable { mutableStateOf<String?>(null) }

    val extractTextLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            extractLoading = true
            quickExtractedText = ""
            extractError = null
            showExtractDialog = true
            coroutineScope.launch {
                try {
                    val text = recall.ocrEngine.readStrict(uri).trim()
                    if (text.isBlank()) {
                        extractError = "No readable text found in this image."
                    } else {
                        quickExtractedText = text
                    }
                } catch (e: Exception) {
                    extractError = "Failed to extract text: ${e.localizedMessage ?: "Unknown error"}"
                } finally {
                    extractLoading = false
                }
            }
        }
    }

    var receiptCapturePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingReceiptUri by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }

    val receiptCameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = receiptCapturePath
        receiptCapturePath = null
        if (ok && path != null) {
            val file = File(path)
            if (file.isFile && file.length() > 0L) {
                pendingReceiptUri = captureUri(file)
            } else {
                file.delete()
            }
        }
    }

    val launchReceiptCapture = {
        if (!working) {
            try {
                val dir = File(context.cacheDir, "camera/receipts").apply { mkdirs() }
                val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg").apply { createNewFile() }
                receiptCapturePath = file.path
                receiptCameraLauncher.launch(captureUri(file))
            } catch (_: Exception) {
                Toast.makeText(context, "Couldn't open camera", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionPending = false
        vm.saveParsedAction(onReminderSaved)
    }
    fun confirmAction() {
        if (working || !vm.validateAction()) return
        val armed = vm.request is AskRecallIntent.CreateReminder || (vm.request as? AskRecallIntent.SaveLocation)?.parsed?.reminder != null
        if (armed && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissionPending = true; permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else vm.saveParsedAction(onReminderSaved)
    }
    fun send() { if (vm.submit(vm.draft)) { vm.draft = ""; keyboard?.hide() } }
    fun handleChip(chip: EchoQuickChip) {
        if (working) return
        if (chip.submitImmediately) {
            if (vm.submit(chip.command, withAttachment = false)) keyboard?.hide()
        } else {
            vm.draft = chip.command
        }
    }
    fun openResult(result: AskRecallResult) {
        if (result.lockKeys.any { it in vm.locks.value }) return
        vm.rememberOpenedResult(result.key)
        if (result.file != null) previewKey = result.key
        else if (result.key.startsWith("knowledge-")) detailKey = result.key
        else { vm.recordOpened(); onOpen(result.route) }
    }
    // A receipt row on the spending card opens that receipt's card; if it can't be found, the Receipts list opens.
    fun openReceipt(receipt: SpendReceipt) {
        val key = "knowledge-${receipt.id}"
        if (content.documents.any { it.key == key && it.lockKeys.none(locks::contains) }) {
            vm.rememberOpenedResult(key)
            detailKey = key
        } else {
            vm.recordOpened()
            onOpen(receipt.route)
        }
    }
    fun remindOnResultDate(result: AskRecallResult, date: java.time.LocalDate) {
        if (working) return
        val formattedDate = date.format(DateTimeFormatter.ofPattern("MMMM d yyyy", Locale.ENGLISH))
        val timeToken = if (date == java.time.LocalDate.now() && java.time.LocalTime.now().hour >= 9) "6pm" else "9am"
        vm.submit("Remind me to check ${result.title} on $formattedDate at $timeToken", withAttachment = false)
    }
    fun external(file: java.io.File, name: String, mime: String?) {
        externalError = when(openDropFile(context, file, name, mime)) {
            OpenResult.Opened -> null
            OpenResult.NoApp -> "No compatible app is installed."
            OpenResult.Failed -> "Couldn't open this attachment."
        }
    }
    val lockedScopes = remember(locks, content.cards, vm.request) {
        val search = vm.request as? AskRecallIntent.Search
        if (search == null) emptyList() else buildList<Pair<String, String>> {
            listOf("Things", "Receipts", "Warranties", "Subscriptions", "Files", "Screenshots").forEach { category ->
                if ("category-$category" in locks && (search.category == null || search.category == category) && search.cardId == null)
                    add(AskRecallSearch.label(category) to AskRecallSearch.categoryRoute(category))
            }
            content.cards.filter { customCardKey(it.id) in locks && search.category == null && (search.cardId == null || search.cardId == it.id) }
                .forEach { add(it.name to Routes.customLibrary(it.id)) }
        }
    }
    LaunchedEffect(vm.turnId) { stagedPreviewId = null; previewKey = null; detailKey = null; otherDestination = false }
    val history by vm.history.collectAsState()
    val conversations by vm.conversations.collectAsState()
    val conversationSummaries by vm.conversationSummaries.collectAsState()
    val pageActive=LocalRootPageActive.current
    var responseReady by rememberSaveable(vm.turnId) { mutableStateOf(vm.question.isBlank()) }
    LaunchedEffect(vm.turnId,vm.request!=null,pageActive) {
        if(pageActive && vm.request!=null && !responseReady) { kotlinx.coroutines.delay(220);responseReady=true }
    }
    val visibleMessages = remember(history, vm.originalUserMessages, vm.activeTurnStartedAt) {
        collapseBulkCardLines(mergeAskRecallTranscript(history, vm.originalUserMessages, vm.activeTurnStartedAt))
    }
    val showHome = history.isEmpty() && vm.request == null && vm.question.isBlank() && vm.submittedAttachment == null && !vm.busy
    // Coming up, Recently added and Storage are questions to Echo; the chat answers them with its own cards.
    fun askShortcut(question: String) { if (vm.submit(question, withAttachment = false)) keyboard?.hide() }
    val pickExtractImage = {
        extractTextLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val launchTempClick = {
        try {
            context.startActivity(
                android.content.Intent(context, com.recall.app.widget.TemporaryClickCaptureActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: RuntimeException) {
            Toast.makeText(context, "Couldn't open the camera. Please try again.", Toast.LENGTH_SHORT).show()
        }
    }
    val launchTempRecording = {
        try {
            context.startActivity(
                android.content.Intent(context, com.recall.app.widget.TemporaryClickCaptureActivity::class.java)
                    .putExtra(com.recall.app.widget.TemporaryClickCaptureActivity.EXTRA_VIDEO, true)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: RuntimeException) {
            Toast.makeText(context, "Couldn't open the camera. Please try again.", Toast.LENGTH_SHORT).show()
        }
    }
    val lastAsked = vm.question.ifBlank { visibleMessages.lastOrNull { it.role == "user" }?.text.orEmpty() }
    val activeShortcut = EchoShortcutAsk.match(lastAsked)
    LaunchedEffect(vm.turnId, visibleMessages.size, vm.actionSaved, vm.savedAttachment, vm.textSaved, responseReady) {
        kotlinx.coroutines.delay(80)
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) listState.animateScrollToItem(count - 1)
    }
    var showCardPicker by remember { mutableStateOf(false) }
    BackHandler(enabled = showCardPicker) { showCardPicker = false }
    var showHistory by remember { mutableStateOf(false) }
    var showMemoryManager by remember { mutableStateOf(false) }
    var clearEchoMemoryConfirmation by remember { mutableStateOf(false) }
    var deleteHistory by remember { mutableStateOf(false) }
    // Date / time pickers opened by tapping the rows on the Reminder Preview card.
    var editReminderDate by remember(vm.turnId) { mutableStateOf(false) }
    var editReminderTime by remember(vm.turnId) { mutableStateOf(false) }
    var editReminderTitle by remember(vm.turnId) { mutableStateOf(false) }
    // "Edit details" opens the full form as a popup over the chat instead of navigating to a new page.
    var editReminderForm by remember(vm.turnId) { mutableStateOf(false) }
    var editLocationForm by remember(vm.turnId) { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .recallAtmosphere()
    ) {
        // Quick Tools shared navy glow background.
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) com.recall.app.ui.components.RecallBackButton(onClick = onBack)
                val searchCategory = (vm.request as? AskRecallIntent.Search)?.category?.let { AskRecallSearch.label(it) }
                val topBarTitle = vm.taggedCard ?: searchCategory ?: "Quick Tools"
                IconButton(onClick = { vm.newConversation() }, enabled = !working, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.EditNote, "New chat", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                }
                if (showHome) Spacer(Modifier.weight(1f))
                else {
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(topBarTitle, style = MaterialTheme.typography.titleLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold), color = AskRecallPalette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (vm.taggedCard != null) Text("Scoped · Stays in this card", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = echoCardTint(vm.taggedCard!!).second)
                        else Text("On-device", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = AskRecallPalette.muted)
                    }
                    Spacer(Modifier.size(40.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(visibleMessages, key = { it.key }) { message ->
                    if (message.role == "user") {
                        ChatBubble(
                            text = message.text,
                            user = true,
                            timestamp = message.timestamp,
                            action = false,
                            tag = message.tag,
                            attachmentUri = message.attachmentUri,
                            onSpeak = null,
                            speaking = false
                        )
                    } else {
                        when (message.cardType) {
                            "math" -> {
                                val res = message.cardTitle ?: message.text.substringAfter("=").trim()
                                val expr = message.cardDetail ?: message.text.substringBefore("=").trim()
                                AskActionCard(
                                    label = "Math",
                                    title = res,
                                    detail = expr
                                ) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (vm.taggedCard == "Sticky Notes" || vm.taggedCard == "Notes") {
                                            AskPrimary("Save to Sticky Note", {
                                                vm.submit("save to sticky note: $expr = $res", withAttachment = false)
                                            }, !working)
                                            AskSecondary("Copy Result", {
                                                clipboardManager.setText(AnnotatedString(res))
                                            }, !working)
                                        } else {
                                            AskPrimary("Copy Result", {
                                                clipboardManager.setText(AnnotatedString(res))
                                            }, !working)
                                            AskSecondary("Save to Note", {
                                                vm.submit("save to sticky note: $expr = $res", withAttachment = false)
                                            }, !working)
                                        }
                                    }
                                }
                            }
                            "note_saved" -> {
                                val title = message.cardTitle ?: message.text
                                val cat = message.cardTarget ?: "Notes"
                                val route = if (cat.equals("Notes", ignoreCase = true) || cat.equals("Sticky Notes", ignoreCase = true)) Routes.SAVED_NOTES else AskRecallSearch.categoryRoute(cat)
                                AskSuccess(
                                    message = message.text.ifBlank { "Saved \"$title\" to $cat" },
                                    action = "Open $cat",
                                    onOpen = { vm.recordOpened(); onOpen(route) }
                                )
                            }
                            "photo_attached" -> {
                                AskSuccess(
                                    message = message.text.ifBlank { "Attached photo to note." },
                                    action = "Open Notes",
                                    onOpen = { vm.recordOpened(); onOpen(Routes.SAVED_NOTES) }
                                )
                            }
                            "reminder" -> {
                                AskSuccess(
                                    message = message.text.ifBlank { message.cardTitle ?: "Reminder created" },
                                    action = "Open Reminders",
                                    onOpen = { vm.recordOpened(); onOpen(Routes.REMINDERS) }
                                )
                            }
                            "utility" -> {
                                AskActionCard(
                                    label = "Utility",
                                    title = message.cardTitle ?: "Utility",
                                    detail = message.cardDetail ?: message.text
                                ) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        when (message.cardTarget) {
                                            "ScanDocument" -> AskPrimary("Open Scanner", { showScannerDialog = true }, !working)
                                            "EmptyBin" -> {
                                                AskPrimary("Empty Bin Now", vm::emptyBinNow, !working)
                                                AskSecondary("Open Bin", { vm.recordOpened(); onOpen(Routes.BIN) }, !working)
                                            }
                                            "CreateBackup" -> AskPrimary("Open Backup", { vm.recordOpened(); onOpen(Routes.DRIVE_BACKUP) }, !working)
                                            "OpenVault" -> AskPrimary("Open Passwords", { vm.recordOpened(); onOpen(Routes.passwords()) }, !working)
                                            else -> if (message.cardAction != null) AskPrimary(message.cardAction, { onOpen(com.recall.app.ui.navigation.TopLevelDestination.Home.route) }, !working)
                                        }
                                    }
                                }
                            }
                            "setting" -> {
                                AskActionCard(
                                    label = "Settings",
                                    title = message.cardTitle ?: "Settings",
                                    detail = message.cardDetail ?: message.text
                                ) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AskPrimary("Open Settings", { onOpen(Routes.YOU) }, !working)
                                    }
                                }
                            }
                            ECHO_BULK_CARD_TYPE -> {
                                // A "Move to Bin" card loaded from saved history is always read-only.
                                EchoAssistantBlock {
                                    ChatBubble(message.text, false, message.timestamp, onSpeak = ::speakEcho, speaking = speaking)
                                    EchoBulkResultCard(
                                        outcome = historyBulkOutcome(message.cardAction),
                                        count = historyBulkCount(message),
                                        remainingMs = 0L,
                                        enabled = !working,
                                        onUndo = {},
                                        onOpenBin = { vm.recordOpened(); onOpen(Routes.BIN) },
                                        meta = android.text.format.DateFormat.format("d MMM, h:mm a", message.timestamp).toString(),
                                    )
                                }
                            }
                            else -> {
                                ChatBubble(
                                    text = message.text,
                                    user = false,
                                    timestamp = message.timestamp,
                                    action = message.action,
                                    tag = message.tag,
                                    attachmentUri = message.attachmentUri,
                                    onSpeak = ::speakEcho,
                                    speaking = speaking
                                )
                            }
                        }
                    }
                }
                if (showHome) item {
                    // The spacer fills the visible list height, so the start screen can sit low in it.
                    var viewportPx by remember { mutableStateOf(0) }
                    val landing: @Composable () -> Unit = {
                        EchoHomeLanding(
                            greeting = greeting,
                            viewportPx = viewportPx,
                            onScanDocs = { showScannerDialog = true },
                            onExtractText = pickExtractImage,
                            onScanReceipt = launchReceiptCapture,
                            onStartStickyNote = { onOpen(Routes.SAVED_NOTES_WRITE) },
                            onTempClick = launchTempClick,
                            onTempRecording = launchTempRecording,
                            socialLinks = socialLinks,
                            onOpenSocials = { onOpen(Routes.SOCIALS) },
                            onNewReminder = { onOpen(Routes.REMINDERS) },
                            onOpenPasswords = { onOpen(Routes.passwords()) },
                            onOpenYourCards = { onOpen(Routes.yourCards()) },
                            onOpenDocuments = { onOpen(Routes.documents()) },
                            onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                            enabled = !working,
                            compact = false,
                            searchBar = {
                                QuickToolsSearchBar(
                                    query = quickSearchQuery,
                                    onQueryChange = { quickSearchQuery = it },
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                                )
                            },
                            searchResults = if (quickSearchQuery.isNotBlank()) {
                                {
                                    QuickToolsSearchResults(
                                        items = searchResults,
                                        onCopy = copySearchItem,
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                    )
                                }
                            } else null
                        )
                    }
                    Box(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.width(0.dp).fillParentMaxHeight().onSizeChanged { viewportPx = it.height })
                        AskRecallHome(
                            onPick = { vm.draft = it },
                            selectedTag = vm.taggedCard,
                            onSelectScope = { tag -> if (tag == null) vm.clearCardTag() else vm.setCardTag(tag, null) },
                            lockedScopes = lockedScopes,
                            onOpenLocked = { showLocked = true },
                            panel = landing,
                            onScanClick = pickExtractImage
                        )
                    }
                }
                if (vm.question.isNotBlank() || vm.submittedAttachment != null || vm.savedAttachment != null) item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Surface(color = AskRecallPalette.userBubble, shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp), modifier = Modifier.fillMaxWidth(.86f)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                vm.activeQuestionTag?.let { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = AskRecallPalette.userBubbleText.copy(alpha = 0.12f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Icon(cardCategoryIcon(tag), null, tint = AskRecallPalette.userBubbleText, modifier = Modifier.size(13.dp))
                                            Text(tag, style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = AskRecallPalette.userBubbleText)
                                        }
                                    }
                                }
                                vm.submittedAttachment?.let { file ->
                                    if (file.mime?.startsWith("image/") == true) AskStagedImagePreview(
                                        file, { stagedPreviewId = file.id }, { vm.removeAttachment(file.id) }, !working,
                                    ) else AskAttachmentTile(file, { stagedPreviewId = file.id }, { vm.removeAttachment(file.id) }, !working)
                                }
                                vm.savedAttachment?.let { saved ->
                                    val locked = saved.lockKeys.any { it in locks }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(if (locked) Icons.Outlined.Lock else attachmentIcon(saved.mime, saved.name), null, tint = RecallTextSecondary, modifier = Modifier.size(20.dp))
                                        Text(if (locked) "Saved attachment" else saved.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (vm.question.isNotBlank()) Text(vm.question, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold), color = AskRecallPalette.userBubbleText)
                            }
                        }
                    }
                }
            if (vm.request !is AskRecallIntent.Conversation && !memoryOnlyRequest) {
                if (content.failed) item {
                    Surface(color = RecallError.copy(alpha = .10f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Outlined.ErrorOutline, null, tint = RecallError, modifier = Modifier.size(18.dp))
                            Text("Couldn't read your Library. Reopen Recall and try again.", color = RecallError, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                else if (!content.loaded) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }

            if(!responseReady && vm.question.isNotBlank() && !working) item { RecallTypingIndicator() }
            if(responseReady)when(val intent = vm.request) {
                is AskRecallIntent.Conversation -> responseItem(vm.turnId) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChatBubble(intent.response, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                        EchoQuickChipRow(EchoReplies.followUpChipsFor(intent), enabled = !working, onChipClick = ::handleChip)
                    }
                }
                is AskRecallIntent.RememberPreference -> responseItem(vm.turnId) {
                    when {
                        vm.echoMemorySaved -> AskSuccess("Preference saved in Echo memory on this device", "Manage memories") { showMemoryManager = true }
                        vm.echoMemoryDismissed -> ChatBubble("Okay, I didn't save it.", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                        com.recall.app.data.EchoMemoryRules.isSensitive(intent.text) -> AskActionCard("Echo memory", "This looks like sensitive information", "Echo won't store passwords, verification codes, keys, or similar secrets.") { AskSecondary("Manage memories", { showMemoryManager = true }) }
                        else -> AskActionCard("Remember this preference?", intent.text) {
                            Text("This stays on this device and can be changed or deleted in Echo memory.", color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AskPrimary("Remember this", { vm.saveEchoMemory(intent.text) }, !working)
                                AskSecondary("Don't save", vm::dismissEchoMemory, !working)
                            }
                        }
                    }
                }
                AskRecallIntent.ListEchoMemories -> responseItem(vm.turnId) {
                    if (echoMemories.isEmpty()) AskActionCard("Echo memory", "No preferences saved", "Only information you explicitly choose to remember is kept.") {
                        AskSecondary("Manage memories", { showMemoryManager = true })
                    } else AskActionCard("Echo memory", "Saved on this device", "These are your explicit Echo preferences.") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            echoMemories.take(5).forEach { Text("• ${it.text}", style = MaterialTheme.typography.bodyMedium, color = AskRecallPalette.text) }
                            if (echoMemories.size > 5) Text("${echoMemories.size - 5} more", color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall)
                            AskSecondary("Manage memories", { showMemoryManager = true })
                        }
                    }
                }
                is AskRecallIntent.ForgetEchoMemory -> responseItem(vm.turnId) {
                    val matches = echoMemories.filter { com.recall.app.data.EchoMemoryRules.matches(it, intent.query) }
                    if (matches.isEmpty()) ChatBubble("I couldn't find a matching Echo memory. You can review all memories in settings.", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                    else AskActionCard("Choose a memory to forget", "${matches.size} matching ${if (matches.size == 1) "memory" else "memories"}") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            matches.take(8).forEach { memory ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(memory.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    AskSecondary("Forget", { vm.forgetEchoMemory(memory.id) }, !working)
                                }
                            }
                            if (matches.size > 8) Text("Manage Echo memory to see the rest.", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
                            AskSecondary("Manage memories", { showMemoryManager = true })
                        }
                    }
                }
                AskRecallIntent.ClearEchoMemories -> responseItem(vm.turnId) {
                    AskActionCard("Clear Echo memories", "${echoMemories.size} saved ${if (echoMemories.size == 1) "memory" else "memories"}", "This does not delete saved notes, screenshots, or reminders.") {
                        AskPrimary("Review and clear", { clearEchoMemoryConfirmation = true }, !working && echoMemories.isNotEmpty())
                        AskSecondary("Manage memories", { showMemoryManager = true })
                    }
                }
                is AskRecallIntent.CreateReminder -> responseItem(vm.turnId) {
                    val p = intent.parsed
                    val choices = AskRecallIntentRouter.timeChoices(intent)
                    val clarifyChips = remember(intent) { EchoReplies.reminderClarificationChips(intent) }
                    when {
                        vm.actionSaved -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val confirmLine = vm.actionConfirmationText ?: EchoReplies.reminderCreated(p.title, p.date, p.time)
                            AskSuccess(
                                message = confirmLine,
                                action = "Open reminders",
                                onEdit = if (vm.actionUndone) null else ({ vm.reminderEditor?.editDetails(); editReminderForm = true }),
                                onUndo = if (vm.canUndoReminder && !working) vm::undoSavedReminder else null,
                            ) {
                                vm.recordOpened(); onOpen(Routes.REMINDERS)
                            }
                            EchoQuickChipRow(EchoReplies.followUpChipsFor(intent), enabled = !working, onChipClick = ::handleChip)
                        }
                        choices.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChatBubble("${choices[0].first} or ${choices[1].first}?", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                choices.forEach { (label, input) -> AskSecondary(label, { vm.submit(input, withAttachment = false) }, !working) }
                                AskSecondary("Edit details", { vm.reminderEditor?.editDetails(); editReminderForm = true }, !working)
                            }
                        }
                        p.title.isBlank() || p.missingDate || p.missingTime || p.problem != null -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val questionLine = when {
                                p.title.isBlank() -> "What should I remind you about?"
                                p.missingDate && p.missingTime -> "When should I remind you?"
                                p.missingTime -> "What time ${askDay(p.date).lowercase()}?"
                                p.problem != null -> p.problem
                                else -> "Which day?"
                            }
                            ChatBubble(questionLine, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            if (p.title.isNotBlank()) Text("Reminder: ${p.title}", color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall)
                            EchoQuickChipRow(clarifyChips, enabled = !working, onChipClick = ::handleChip)
                            AskSecondary("Edit details", { vm.reminderEditor?.editDetails(); editReminderForm = true }, !working)
                        }
                        else -> AskReminderPreviewCard(
                            title = p.title,
                            date = p.date?.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault())).orEmpty(),
                            time = p.time?.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())).orEmpty(),
                            problem = p.problem,
                            onEditDate = if (working) null else ({ editReminderDate = true }),
                            onEditTime = if (working) null else ({ editReminderTime = true }),
                            onEditTitle = if (working) null else ({ editReminderTitle = true }),
                            repeat = p.repeat,
                            onRepeat = if (working) null else vm::editReminderRepeat,
                            highPriority = vm.reminderEditor?.highPriority == true,
                            onHighPriority = if (working) null else vm::editReminderPriority,
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AskPrimary("Create reminder", ::confirmAction, !working && vm.actionCanSave && p.problem == null)
                                AskSecondary("Edit", { vm.reminderEditor?.editDetails(); editReminderForm = true }, !working)
                            }
                        }
                    }
                }
                is AskRecallIntent.SaveLocation -> responseItem(vm.turnId) {
                    val p = intent.parsed
                    when {
                        vm.actionSaved -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val confirmLine = vm.actionConfirmationText ?: EchoReplies.locationSaved(p.item.orEmpty(), p.location.orEmpty())
                            AskSuccess(confirmLine, "Open Where I Put It") { vm.recordOpened(); onOpen(Routes.library("Things")) }
                            EchoQuickChipRow(EchoReplies.followUpChipsFor(intent), enabled = !working, onChipClick = ::handleChip)
                        }
                        vm.locationPartlySaved -> AskActionCard("Where I Put It", "Your item is saved", "Its reminder still needs attention.") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AskPrimary("Retry reminder", ::confirmAction, !working)
                                AskSecondary("Edit reminder", { vm.draft = vm.locationReminderInput }, !working)
                                AskSecondary("Keep without reminder", vm::keepLocationWithoutReminder, !working)
                            }
                        }
                        p.missingItem || p.missingLocation -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val promptText = if (p.missingItem) "What did you put there?" else "Where did you put ${p.item}?"
                            ChatBubble(promptText, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            val locationChips = if (p.missingLocation) listOf(
                                EchoQuickChip("Desk drawer", "in the desk drawer"),
                                EchoQuickChip("Blue suitcase", "in the blue suitcase"),
                                EchoQuickChip("Cupboard", "in the cupboard"),
                            ) else listOf(
                                EchoQuickChip("Passport", "my passport"),
                                EchoQuickChip("Spare keys", "my spare keys"),
                                EchoQuickChip("Charger", "my charger"),
                            )
                            EchoQuickChipRow(locationChips, enabled = !working, onChipClick = ::handleChip)
                            AskSecondary("Edit details", { vm.locationEditor?.editDetails(); editLocationForm = true }, !working)
                        }
                        else -> AskActionCard("Where I Put It", p.item.orEmpty(), p.location.orEmpty()) {
                            Text("Stored ${askDay(p.storedOn).lowercase()}${p.storedTimeText?.let { " · $it" }.orEmpty()}", color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall)
                            p.problem?.let { Text(it, color = RecallWarning, style = MaterialTheme.typography.bodySmall) }
                            p.reminder?.let { r -> Text("Reminder · ${askDay(r.date)} · ${r.time?.format(DateTimeFormatter.ofPattern("h:mm a")) ?: "Time needed"}", color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall) }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AskPrimary("Save", ::confirmAction, !working && vm.actionCanSave)
                                AskSecondary("Edit", { vm.locationEditor?.editDetails(); editLocationForm = true }, !working)
                            }
                        }
                    }
                }
                is AskRecallIntent.SaveText -> responseItem(vm.turnId) {
                    val locked = (intent.customId?.let(::customCardKey) ?: "category-${intent.category}") in locks
                    when {
                        locked -> AskActionCard("Locked destination", intent.category) {
                            AskPrimary("Unlock in Library", { onOpen(intent.customId?.let(Routes::customLibrary) ?: AskRecallSearch.categoryRoute(intent.category)) })
                        }
                        intent.text.isBlank() -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChatBubble("What would you like to save in ${intent.category}?", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            EchoQuickChipRow(
                                listOf(
                                    EchoQuickChip("Buy groceries", "Buy milk, eggs, and bread"),
                                    EchoQuickChip("Meeting notes", "Team sync takeaways"),
                                    EchoQuickChip("Wi-Fi info", "Guest Wi-Fi details"),
                                ),
                                enabled = !working,
                                onChipClick = ::handleChip,
                            )
                        }
                        vm.textSaved -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val confirmLine = vm.actionConfirmationText ?: "Done. Saved to ${intent.category}."
                            val onEditAction: (() -> Unit)? = if (!vm.actionUndone && intent.category == "Subscriptions" && intent.customId == null) ({ reviewSubscription = true }) else null
                            AskSuccess(
                                message = confirmLine,
                                action = "Open ${intent.category}",
                                onEdit = onEditAction,
                                onUndo = if (vm.canUndoSavedText && !working) vm::undoSavedText else null,
                            ) {
                                vm.recordOpened(); onOpen(intent.customId?.let(Routes::customLibrary) ?: AskRecallSearch.categoryRoute(intent.category))
                            }
                            EchoQuickChipRow(EchoReplies.followUpChipsFor(intent), enabled = !working, onChipClick = ::handleChip)
                        }
                        intent.category == "Subscriptions" && intent.customId == null -> {
                            val candidate = com.recall.app.data.SubscriptionParser.parse(intent.text)
                            AskActionCard("Subscriptions", candidate.name.ifBlank { "Service name needed" }, candidate.expiresAt?.let { "Expires " + java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() } ?: candidate.renewsAt?.let { "Renews " + java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }.orEmpty()) {
                                AskPrimary("Review & save", { reviewSubscription = true }, !working)
                            }
                        }
                        else -> {
                            val extracted = remember(intent.text) { EchoDetailExtractor.extract(intent.text) }
                            val detailLine = listOfNotNull(
                                extracted.formattedAmount?.let { "Amount: $it" },
                                extracted.date?.let { "Date: ${EchoDetailExtractor.formatShortDate(it)}" },
                            ).joinToString(" · ")
                            AskActionCard(intent.category, extracted.itemName.ifBlank { intent.text }, detailLine) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AskPrimary("Save", vm::confirmText, !working)
                                    AskSecondary("Edit", { vm.draft = if(intent.customId != null) "Save ${intent.text} to ${intent.category}" else when(intent.category) { "Receipts" -> "Save receipt: ${intent.text}"; "Warranties" -> "Save warranty: ${intent.text}"; "Subscriptions" -> "Save subscription: ${intent.text}"; else -> "Save: ${intent.text}" } }, !working)
                                }
                            }
                        }
                    }
                }
                is AskRecallIntent.SaveAttachment -> responseItem(vm.turnId) {
                    val saved = vm.savedAttachment
                    if (saved != null) AskSuccess(if (saved.lockKeys.any { it in locks }) "Saved" else "Done. Saved to ${saved.destination}.", "Open") { vm.recordOpened(); onOpen(saved.route) }
                    else if (vm.submittedAttachment != null) {
                        val destination = intent.destination
                        val locked = destination?.let { (it.customId?.let(::customCardKey) ?: "category-${it.label}") in locks } == true
                        val chosen = intent.description.startsWith("Ready for ")
                        AskActionCard(if (chosen) "Destination" else destination?.label ?: "Attachment",
                            if (chosen && destination != null) destination.label else intent.description) {
                            if (destination?.label == "Screenshots" && destination.customId == null) Text("Expires in 24h", color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall)
                            if (locked) Text("Unlock this card in Library before saving here.", color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                when {
                                    destination == null -> AskPrimary("Choose destination", { otherDestination = true }, !working)
                                    locked -> AskPrimary("Open locked card", { vm.recordOpened(); onOpen(destination.customId?.let(Routes::customLibrary) ?: AskRecallSearch.categoryRoute(destination.label)) }, !working)
                                    else -> AskPrimary("Save to ${destination.label}", { vm.saveAttachment(destination.label, destination.customId) }, !working)
                                }
                                if (destination != null) AskSecondary("Other destination", { otherDestination = true }, !working)
                            }
                        }
                    } else AskActionCard("Attachment", intent.description) {
                        AskPrimary("Choose file", { vm.draft=vm.question; picker.launch(arrayOf("*/*")) }, !working)
                    }
                }
                is AskRecallIntent.OpenCategory -> responseItem(vm.turnId) {
                    val locked = "category-${intent.category}" in locks
                    val catItems = remember(content, intent.category, locks) { vm.categoryItems(content, intent.category) }
                    val label = AskRecallSearch.label(intent.category)
                    if (locked) {
                        AskActionCard("Library", label, "This card is locked.") {
                            AskPrimary("Unlock & open", { vm.recordOpened(); onOpen(AskRecallSearch.categoryRoute(intent.category)) })
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (catItems.isNotEmpty()) {
                                ChatBubble("Here are your recent ${label.lowercase()} (${catItems.size} saved):", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                                catItems.take(3).forEach { result ->
                                    val remindDate = EchoDetailExtractor.extractResultDate(result)
                                    val remindLabel = remindDate?.let { "Remind me on ${EchoDetailExtractor.formatShortDate(it)}" }
                                    AskSearchResultCard(
                                        typeLabel = AskRecallSearch.label(result.category),
                                        title = result.title,
                                        dateText = EchoDetailExtractor.formatResultTimestamp(result.updatedAt),
                                        detail = result.detail,
                                        remindOnDateLabel = remindLabel,
                                        onRemindOnDate = remindDate?.let { d -> { remindOnResultDate(result, d) } },
                                    ) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AskSecondary("Open item", { openResult(result) })
                                        }
                                    }
                                }
                            }
                            AskActionCard("Library", label, if (catItems.isEmpty() && intent.category in listOf("Receipts", "Warranties", "Subscriptions", "Notes", "Things")) "No ${label.lowercase()} saved yet." else "") {
                                AskPrimary("Open $label", { vm.recordOpened(); onOpen(AskRecallSearch.categoryRoute(intent.category)) })
                            }
                            EchoQuickChipRow(EchoReplies.followUpChipsFor(intent), enabled = !working, onChipClick = ::handleChip)
                        }
                    }
                }
                is AskRecallIntent.OpenCustomCard -> responseItem(vm.turnId) {
                    val card = content.cards.firstOrNull { it.id == intent.id }
                    val locked = customCardKey(intent.id) in locks
                    AskActionCard("Library", card?.name ?: "Card unavailable", if (locked) "This card is locked." else card?.description.orEmpty()) {
                        if (card != null) AskPrimary(if (locked) "Unlock & open" else "Open", { vm.recordOpened(); onOpen(Routes.customLibrary(card.id)) })
                    }
                }
                is AskRecallIntent.OpenResult -> responseItem(vm.turnId) {
                    val result = content.documents.firstOrNull { it.key == intent.key && it.lockKeys.none(locks::contains) }
                    if (result == null) ChatBubble("That result is no longer available. Search again.", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                    else {
                        LaunchedEffect(vm.turnId, intent.key) { openResult(result) }
                        ChatBubble("Opening ${result.title}…", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                    }
                }
                AskRecallIntent.ExtractImageText -> responseItem(vm.turnId) {
                    when {
                        vm.extractedImageText != null -> {
                            val extractedText = vm.extractedImageText.orEmpty()
                            AskExtractedTextCard(extractedText) {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = ClipData.newPlainText("Extracted image text", extractedText).apply {
                                    description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                                }
                                clipboard?.setPrimaryClip(clip)
                                Toast.makeText(context, if (clipboard == null) "Couldn't access clipboard." else "Text copied.", Toast.LENGTH_SHORT).show()
                            }
                        }
                        vm.extractionMessage != null -> ChatBubble(vm.extractionMessage.orEmpty(), false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                        vm.submittedAttachment == null -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Choose an image to extract its visible text.", style = MaterialTheme.typography.bodyLarge)
                            AskPrimary("Choose image", {
                                vm.draft = "Extract text from this image"
                                galleryPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }, !working)
                        }
                        else -> Text("Reading the attached image…", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                AskRecallIntent.ListActiveReminders -> responseItem(vm.turnId) {
                    val answer = vm.insightAnswer
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (answer == null) Text("Checking your reminders…", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium)
                        else ChatBubble(answer.text, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                        AskPrimary("Open reminders", { vm.recordOpened(); onOpen(Routes.REMINDERS) })
                        EchoQuickChipRow(vm.contextualChips().ifEmpty { EchoReplies.followUpChipsFor(intent) }, enabled = !working, onChipClick = ::handleChip)
                    }
                }
                is AskRecallIntent.Insight -> responseItem(vm.turnId) {
                    val answer = vm.insightAnswer
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (answer == null) Text("Checking your Library…", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium)
                        else {
                            val comparison = answer.comparison
                            val hasRows = comparison == null && answer.items.isNotEmpty()
                            // One short line, then the evidence as cards under it, all under one accent line.
                            EchoAssistantBlock {
                                ChatBubble(
                                    text = comparison?.headline
                                        ?: (if (intent.query.kind == InsightKind.ComingUp) echoNextDaysHeadline(answer.items) else null)
                                        ?: echoAnswerHeadline(answer.text, hasRows),
                                    user = false,
                                    timestamp = vm.activeTurnStartedAt,
                                    onSpeak = ::speakEcho,
                                    speaking = speaking,
                                    speakText = answer.text,
                                )
                                if (intent.query.kind == InsightKind.ComingUp && answer.items.isNotEmpty()) {
                                    EchoNextDaysCard(
                                        items = answer.items,
                                        onOpenItem = { item -> item.route?.let { route -> vm.recordOpened(); onOpen(route) } },
                                    )
                                } else if (answer.items.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        answer.items.forEach { item ->
                                            EchoResultRow(item, onClick = {
                                                if (item.route != null) {
                                                    vm.recordOpened()
                                                    onOpen(item.route)
                                                }
                                            })
                                        }
                                    }
                                    answer.provenanceText?.let { source ->
                                        EchoWhyLink(source.replaceFirstChar { c -> c.uppercase() } + ". Nothing leaves this phone.", resetKey = vm.turnId)
                                    }
                                }
                            }
                            answer.openCategory?.let { category ->
                                AskSecondary("Open ${AskRecallSearch.label(category)}", { vm.recordOpened(); onOpen(AskRecallSearch.categoryRoute(category)) })
                            }
                            if (intent.query.kind != InsightKind.ComingUp)
                                EchoQuickChipRow(vm.contextualChips().ifEmpty { EchoReplies.followUpChipsFor(intent) }, enabled = !working, onChipClick = ::handleChip)
                            val topic = intent.query.subject ?: when(intent.query.kind) {
                                InsightKind.Renewing, InsightKind.SubscriptionCost -> "subscriptions"
                                InsightKind.Spend, InsightKind.ItemCost, InsightKind.Priciest -> "receipts"
                                InsightKind.Expiring -> "warranties"
                                InsightKind.Reminders, InsightKind.WhenDue, InsightKind.DueBefore -> "reminders"
                                else -> "library"
                            }
                            EchoSearchFooter("Search completed across on-device $topic")
                        }
                    }
                }
                is AskRecallIntent.ReminderAction -> responseItem(vm.turnId) {
                    val change = vm.reminderChange
                    val message = vm.reminderChangeMessage
                    val removing = change?.kind == ReminderActionKind.Delete
                    if (change != null) {
                        AskActionCard(
                            if (removing) "Remove this reminder?" else "Change this reminder?",
                            change.title,
                            if (removing) "Set for ${com.recall.app.ui.util.formatReminderFull(change.oldAt)}"
                            else "From ${com.recall.app.ui.util.formatReminderFull(change.oldAt)} to ${change.newAt?.let { com.recall.app.ui.util.formatReminderFull(it) }.orEmpty()}",
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AskPrimary(if (removing) "Remove it" else "Change it", vm::confirmReminderChange, !working)
                                AskSecondary("Keep it", vm::cancelReminderChange, !working)
                            }
                        }
                    } else if (message != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChatBubble(message, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            val chips = if (vm.itemDisambiguationChips.isNotEmpty()) vm.itemDisambiguationChips else vm.contextualChips().ifEmpty { EchoReplies.followUpChipsFor(intent) }
                            EchoQuickChipRow(chips, enabled = !working, onChipClick = ::handleChip)
                        }
                    } else {
                        Text("Looking for that reminder…", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is AskRecallIntent.ItemAction -> responseItem(vm.turnId) {
                    val pendingDelete = vm.pendingItemDelete
                    val message = vm.itemDeleteMessage
                    if (pendingDelete != null) {
                        EchoAssistantBlock {
                            ChatBubble("Move this to Bin?", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            EchoConfirmCard(
                                title = "Move to Bin",
                                icon = Icons.Outlined.DeleteOutline,
                                itemTitle = pendingDelete.title,
                                itemDetail = "${AskRecallSearch.label(pendingDelete.category)} · ${EchoDetailExtractor.formatResultTimestamp(pendingDelete.updatedAt)}",
                                confirmLabel = "Move to Bin",
                                cancelLabel = "Keep it",
                                enabled = !working,
                                onConfirm = vm::confirmItemDelete,
                                onCancel = vm::cancelItemDelete,
                            )
                        }
                    } else if (message != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChatBubble(message, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            val chips = if (vm.itemDisambiguationChips.isNotEmpty()) vm.itemDisambiguationChips else vm.contextualChips().ifEmpty { EchoReplies.followUpChipsFor(intent) }
                            EchoQuickChipRow(chips, enabled = !working, onChipClick = ::handleChip)
                        }
                    } else {
                        Text("Checking your Library…", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is AskRecallIntent.InAppSetting -> responseItem(vm.turnId) {
                    val active = vm.inAppSettingState == true
                    AskActionCard(
                        label = "Setting",
                        title = intent.kind.label,
                        detail = intent.kind.description
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (active) "Status: Enabled (ON)" else "Status: Disabled (OFF)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (active) MaterialTheme.colorScheme.primary else RecallTextSecondary
                            )
                            Switch(
                                checked = active,
                                onCheckedChange = { vm.toggleInAppSetting(intent.kind, it) },
                                enabled = !working
                            )
                        }
                        if (intent.kind == InAppSettingKind.QuickAccess) {
                            Text(
                                "Control the Quick Island / Edge Tab overlay anywhere on your device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RecallTextSecondary
                            )
                        }
                    }
                }
                is AskRecallIntent.InAppUtility -> responseItem(vm.turnId) {
                    when (intent.kind) {
                        InAppUtilityKind.ScanDocument -> {
                            AskActionCard(
                                label = "Utility",
                                title = "Document Scanner",
                                detail = vm.inAppUtilityMessage ?: "Scan pages, auto-crop, apply filters, and export PDF."
                            ) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AskPrimary("Open Scanner", { showScannerDialog = true }, !working)
                                }
                            }
                        }
                        InAppUtilityKind.EmptyBin -> {
                            AskActionCard(
                                label = "Utility",
                                title = "Empty Bin",
                                detail = vm.inAppUtilityMessage ?: "Permanently delete all recoverable items in the Bin."
                            ) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AskPrimary("Empty Bin Now", vm::emptyBinNow, !working)
                                    AskSecondary("Open Bin", { vm.recordOpened(); onOpen(Routes.BIN) }, !working)
                                }
                            }
                        }
                        InAppUtilityKind.CreateBackup -> {
                            AskActionCard(
                                label = "Utility",
                                title = "Backup & Restore",
                                detail = vm.inAppUtilityMessage ?: "Export or sync your Recall data and attachments."
                            ) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AskPrimary("Open Backup", { vm.recordOpened(); onOpen(Routes.DRIVE_BACKUP) }, !working)
                                }
                            }
                        }
                        InAppUtilityKind.OpenVault -> {
                            AskActionCard(
                                label = "Utility",
                                title = "Password Vault",
                                detail = vm.inAppUtilityMessage ?: "View credentials in your protected Password Vault."
                            ) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AskPrimary("Open Passwords", { vm.recordOpened(); onOpen(Routes.library("Passwords")) }, !working)
                                }
                            }
                        }
                    }
                }
                is AskRecallIntent.FollowUp -> responseItem(vm.turnId) {
                    val confirm = vm.actionConfirmationText
                    if (confirm != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AskSuccess(
                                message = confirm,
                                action = "Open Notes"
                            ) {
                                vm.recordOpened()
                                onOpen(Routes.library("Notes"))
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChatBubble(vm.status ?: "Processing note update…", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                        }
                    }
                }
                is AskRecallIntent.MathResult -> responseItem(vm.turnId) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AskActionCard(
                            label = "Math",
                            title = intent.result,
                            detail = intent.expression
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (vm.taggedCard == "Sticky Notes" || vm.taggedCard == "Notes") {
                                    AskPrimary("Save to Sticky Note", {
                                        vm.submit("save to sticky note: ${intent.expression} = ${intent.result}", withAttachment = false)
                                    }, !working)
                                    AskSecondary("Copy Result", {
                                        clipboardManager.setText(AnnotatedString(intent.result))
                                    }, !working)
                                } else {
                                    AskPrimary("Copy Result", {
                                        clipboardManager.setText(AnnotatedString(intent.result))
                                    }, !working)
                                    AskSecondary("Save to Note", {
                                        vm.submit("save to sticky note: ${intent.expression} = ${intent.result}", withAttachment = false)
                                    }, !working)
                                }
                            }
                        }
                    }
                }
                AskRecallIntent.Password -> responseItem(vm.turnId) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text("View credentials in your protected vault."); AskPrimary("Open Passwords", { vm.recordOpened(); onOpen(Routes.library("Passwords")) }) }
                }
                AskRecallIntent.Attachment -> responseItem(vm.turnId) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text("Choose an image or file."); AskPrimary("Choose file", { picker.launch(arrayOf("*/*")) }, !working) }
                }
                is AskRecallIntent.FileQuestion -> responseItem(vm.turnId) {
                    val answer = vm.fileQuestionAnswer
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (answer == null) {
                            Text("Checking your files…", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            ChatBubble(answer.answerText, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            val chips = if (answer.choiceChips.isNotEmpty()) answer.choiceChips else vm.contextualChips()
                            if (chips.isNotEmpty()) {
                                EchoQuickChipRow(chips, enabled = !working, onChipClick = ::handleChip)
                            }
                            if (answer.result != null) {
                                AskPrimary("Open file", { openResult(answer.result) }, !working)
                            }
                        }
                    }
                }
                is AskRecallIntent.Unknown -> responseItem(vm.turnId) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChatBubble(intent.prompt, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                        val chips = if (intent.chips.isNotEmpty()) intent.chips else EchoReplies.fallbackChipsFor(vm.question)
                        EchoQuickChipRow(chips, enabled = !working, onChipClick = ::handleChip)
                    }
                }
                is AskRecallIntent.Search -> {
                    if (content.loaded) responseItem(vm.turnId) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val headerText = vm.searchHeaderText ?: EchoReplies.searchHeader(results.size, intent.terms.joinToString(" ").ifBlank { "this request" })
                            ChatBubble(headerText, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            if (results.isEmpty()) {
                                EchoQuickChipRow(EchoReplies.followUpChipsFor(intent, hasResults = false), enabled = !working, onChipClick = ::handleChip)
                            }
                        }
                    }
                    items(results.take(visibleCount), key = { it.key }) { result ->
                        ResponseEntrance(vm.turnId) {
                            val remindDate = remember(result) { EchoDetailExtractor.extractResultDate(result) }
                            val remindLabel = remindDate?.let { "Remind me on ${EchoDetailExtractor.formatShortDate(it)}" }
                            AskSearchResultCard(
                                typeLabel = AskRecallSearch.label(result.category),
                                title = result.title,
                                dateText = EchoDetailExtractor.formatResultTimestamp(result.updatedAt),
                                detail = result.preview ?: result.detail,
                                matchReason = result.matchReason,
                                remindOnDateLabel = remindLabel,
                                onRemindOnDate = remindDate?.let { d -> { remindOnResultDate(result, d) } },
                            ) {
                                result.file?.let { attachment ->
                                    val file = vm.file(result)
                                    if (file != null && file.isFile) {
                                        AskFileInlinePreview(file, attachment.name, attachment.mime) { openResult(result) }
                                    } else {
                                        Text("This file is no longer available.", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AskPrimary(if (result.file != null) "View attachment" else "Open", { openResult(result) })
                                    if (result.file != null) AskSecondary("Open card", { vm.recordOpened(); onOpen(result.route) })
                                }
                            }
                        }
                    }
                    if (results.size > visibleCount) responseItem(vm.turnId) { AskSecondary("Show more", { visibleCount += 5 }) }
                    if (results.isNotEmpty()) responseItem(vm.turnId) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            EchoQuickChipRow(EchoReplies.followUpChipsFor(intent, hasResults = true), enabled = !working, onChipClick = ::handleChip)
                            EchoSearchFooter("Search completed across on-device library")
                        }
                    }
                }
                is AskRecallIntent.CreateWarranty -> responseItem(vm.turnId) {
                    if (vm.actionSaved) {
                        AskSuccess(
                            message = vm.actionConfirmationText ?: "Warranty for “${intent.prefill.name}” saved.",
                            action = "Open Warranties",
                            onOpen = { vm.recordOpened(); onOpen(Routes.library("Warranties")) }
                        )
                    } else {
                        AskActionCard(
                            label = "Warranty",
                            title = "Track warranty for “${intent.prefill.name}”?",
                            detail = "${intent.prefill.months ?: 12} months coverage${intent.receiptHint?.let { " · from $it" }.orEmpty()}"
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AskPrimary("Review warranty", {
                                    vm.warrantyReviewPrefill = intent.prefill
                                    vm.showWarrantyReviewDialog = true
                                }, !working)
                            }
                        }
                    }
                }
                is AskRecallIntent.CreateSubscription -> responseItem(vm.turnId) {
                    if (vm.actionSaved) {
                        AskSuccess(
                            message = vm.actionConfirmationText ?: "Subscription “${intent.candidate.name}” saved.",
                            action = "Open Subscriptions",
                            onOpen = { vm.recordOpened(); onOpen(Routes.library("Subscriptions")) }
                        )
                    } else {
                        val amtText = intent.candidate.amount?.let { "₹${it.toLong()} · " }.orEmpty()
                        AskActionCard(
                            label = "Subscription",
                            title = "Track subscription for “${intent.candidate.name}”?",
                            detail = "$amtText${intent.candidate.details}"
                        ) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AskPrimary("Review subscription", {
                                    vm.subscriptionReviewCandidate = intent.candidate
                                    vm.showSubscriptionReviewDialog = true
                                }, !working)
                            }
                        }
                    }
                }
                is AskRecallIntent.BulkAction -> responseItem(vm.turnId) {
                    val msg = vm.bulkActionMessage
                    val pending = vm.pendingBulkAction
                    val moved = vm.bulkMoveResult
                    val cancelled = vm.cancelledBulk
                    if (msg != null || pending != null || cancelled != null) {
                        EchoAssistantBlock {
                            if (msg != null) {
                                ChatBubble(msg, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            } else if (pending != null) {
                                ChatBubble(pending.title, false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            }
                            if (moved != null) {
                                EchoLiveBulkCard(
                                    count = moved.count,
                                    appliedAt = moved.appliedAt,
                                    undone = moved.undone,
                                    enabled = !working,
                                    onUndo = vm::undoBulkMove,
                                    onOpenBin = { vm.recordOpened(); onOpen(Routes.BIN) },
                                )
                            } else if (pending != null) {
                                // Move and snooze lists can be unticked item by item; a checklist untick is all or nothing.
                                val selectable = bulkItemsSelectable(pending.kind) && pending.itemIds.size == pending.itemLabels.size
                                val rows = if (selectable) pending.itemIds.zip(pending.itemLabels) { id, label -> EchoBulkItem(id, label) }
                                else pending.itemLabels.mapIndexed { index, label -> EchoBulkItem(index.toLong(), label) }
                                EchoBulkConfirmCard(
                                    title = bulkCardTitle(pending.kind),
                                    icon = echoBulkIcon(pending.kind),
                                    items = rows,
                                    selectable = selectable,
                                    note = pending.description,
                                    confirmLabel = { n -> bulkConfirmLabel(pending.kind, n) },
                                    enabled = !working,
                                    onConfirm = { ids -> vm.applyBulkAction(onUndoMessage, ids) },
                                    onCancel = { vm.cancelBulkAction() },
                                    resetKey = vm.turnId,
                                )
                            } else if (cancelled != null) {
                                EchoBulkResultCard(
                                    outcome = EchoBulkOutcome.Cancelled,
                                    count = cancelled.itemLabels.size,
                                    remainingMs = 0L,
                                    enabled = false,
                                    onUndo = {},
                                    onOpenBin = {},
                                    title = bulkCardTitle(cancelled.kind),
                                )
                            }
                        }
                    }
                }
                is AskRecallIntent.LinkQuery -> responseItem(vm.turnId) {
                    val lq = vm.linkQueryResult
                    if (lq == null) {
                        Text("Looking for linked records…", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChatBubble(lq.message ?: if (lq.linkedSummaries.isNotEmpty()) "Here's what I found linked to “${lq.queryTitle}”:" else if (lq.candidates.isNotEmpty()) "Nothing is linked yet, but I found this related record:" else "Nothing is currently linked to “${lq.queryTitle}”.", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                            lq.linkedSummaries.forEach { item ->
                                AskActionCard(label = item.type.name.lowercase().replaceFirstChar { it.uppercase() }, title = item.title, detail = item.subtitle.orEmpty()) {
                                    item.route?.let { r -> AskPrimary("Open", { vm.recordOpened(); onOpen(r) }) }
                                }
                            }
                            if (lq.candidates.isNotEmpty()) {
                                Text("Suggested link:", style = MaterialTheme.typography.labelMedium, color = RecallTextSecondary)
                                lq.candidates.forEach { cand ->
                                    AskActionCard(label = cand.type.name.lowercase().replaceFirstChar { it.uppercase() }, title = cand.title, detail = cand.subtitle.orEmpty()) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AskPrimary("Link together", { vm.linkCandidate(cand) }, !working)
                                            cand.route?.let { r -> AskSecondary("Open", { vm.recordOpened(); onOpen(r) }) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                is AskRecallIntent.ShareItem -> responseItem(vm.turnId) {
                    val preview = vm.pendingSharePreview
                    if (preview == null) {
                        Text("Preparing item to share…", color = RecallTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    } else if (preview.isLocked) {
                        AskActionCard(label = "Locked item", title = preview.title, detail = preview.lockMessage ?: "This item is locked. Unlock it in your Library before sharing.") {
                            Text("Sensitive or locked cards cannot be shared from Echo without unlocking.", style = MaterialTheme.typography.bodySmall, color = RecallWarning)
                        }
                    } else if (preview.content.isBlank()) {
                        ChatBubble(preview.lockMessage ?: "I couldn't find an item matching that name to share.", false, vm.activeTurnStartedAt, onSpeak = ::speakEcho, speaking = speaking)
                    } else {
                        AskActionCard(label = "Share", title = preview.title, detail = preview.subtitle ?: "Ready to share") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(color = RecallSurfaceHigh, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(preview.content, Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall, maxLines = 6, overflow = TextOverflow.Ellipsis)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AskPrimary("Share", { com.recall.app.ui.util.RecallShare.text(context, preview.content) }, !working)
                                }
                            }
                        }
                    }
                }
                null -> Unit
            }
            vm.proactiveWarrantyForReceipt?.let { prefill ->
                item {
                    AskActionCard(
                        label = "Warranty",
                        title = "Add a warranty for “${prefill.name}”?",
                        detail = "Would you like to track warranty coverage for this receipt?"
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AskPrimary("Add warranty", {
                                vm.warrantyReviewPrefill = prefill
                                vm.showWarrantyReviewDialog = true
                                vm.dismissProactiveWarranty()
                            }, !working)
                            AskSecondary("Not now", { vm.dismissProactiveWarranty() }, !working)
                        }
                    }
                }
            }
            (vm.actionError ?: vm.status)?.let { message -> item {
                Surface(color = RecallWarning.copy(alpha = .10f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.ErrorOutline, null, tint = RecallWarning, modifier = Modifier.size(18.dp))
                        Text(message, color = RecallWarning, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } }
            if (working) item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(if (vm.submittedAttachment != null && vm.request == null) "Reading your attachment…" else "Saving to Recall…", color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
            }
        if (false && vm.attachment == null && !working && !showHome) AskQuickActions(
            onPick = { vm.draft = it },
            onScanClick = pickExtractImage,
            modifier = Modifier.excludeFromPageSwipe()
        )
        AnimatedVisibility(
            visible = speaking,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    onClick = {
                        speechOutput.stop()
                        voiceController.stop()
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.StopCircle, contentDescription = "Stop", modifier = Modifier.size(18.dp))
                        Text(
                            "Stop speaking",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
        // Quick tools dock shown when viewing tool results
        AnimatedVisibility(visible = !showHome && quickSearchQuery.isBlank()) {
            EchoShortcutDock(
                active = activeShortcut,
                enabled = !working,
                onScanDocs = { showScannerDialog = true },
                onExtractText = pickExtractImage,
                onScanReceipt = launchReceiptCapture,
                onStartStickyNote = { onOpen(Routes.SAVED_NOTES_WRITE) },
                onTempClick = launchTempClick,
                onTempRecording = launchTempRecording,
                modifier = Modifier
                    .excludeFromPageSwipe()
                    .padding(horizontal = 4.dp)
                    .padding(bottom = 8.dp),
            )
        }
    }
    (vm.request as? AskRecallIntent.CreateReminder)?.parsed?.let { reminder ->
        val date = reminder.date; val time = reminder.time
        if (editReminderDate && date != null && time != null) ReminderDatePickerDialog(
            initial = date, onPick = { vm.editReminderSchedule(it, time) }, onDismiss = { editReminderDate = false })
        if (editReminderTime && date != null && time != null) ReminderTimePickerDialog(
            initial = time, is24Hour = android.text.format.DateFormat.is24HourFormat(context),
            onPick = { vm.editReminderSchedule(date, it) }, onDismiss = { editReminderTime = false })
    }
    (vm.request as? AskRecallIntent.CreateReminder)?.parsed?.let { reminder ->
        if (editReminderTitle) AskEditTitleDialog(reminder.title, onSave = vm::editReminderTitle, onDismiss = { editReminderTitle = false })
    }
    val reminderEditor = vm.reminderEditor
    if (editReminderForm && reminderEditor != null && vm.request is AskRecallIntent.CreateReminder) {
        AskEditPopup(onDismiss = { editReminderForm = false; vm.syncReminderFromForm() }) {
            ReminderFormScreen(
                reminderId = null,
                onBack = { editReminderForm = false; vm.syncReminderFromForm() },
                onSaved = { armed -> editReminderForm = false; vm.markActionSaved(); onReminderSaved(armed) },
                vm = reminderEditor,
                showTriggers = false,
            )
        }
    }
    val locationEditor = vm.locationEditor
    if (editLocationForm && locationEditor != null && vm.request is AskRecallIntent.SaveLocation && !vm.actionSaved) {
        AskEditPopup(onDismiss = { editLocationForm = false; vm.syncLocationFromForm() }) {
            ThingFormScreen(
                thingId = null,
                onBack = { editLocationForm = false; vm.syncLocationFromForm() },
                onSaved = { armed -> editLocationForm = false; vm.markActionSaved(); onReminderSaved(armed) },
                vm = locationEditor,
            )
        }
    }
    val subscriptionIntent = vm.request as? AskRecallIntent.SaveText
    if(reviewSubscription && subscriptionIntent?.category == "Subscriptions" && subscriptionIntent.customId == null) {
        SubscriptionReviewDialog(com.recall.app.data.SubscriptionParser.parse(subscriptionIntent.text),working,vm.status,
            onSave={ candidate -> vm.confirmSubscription(candidate); reviewSubscription = false },onDismiss={reviewSubscription=false})
    }
    if (vm.showWarrantyReviewDialog && vm.warrantyReviewPrefill != null) {
        AskEditPopup(onDismiss = { vm.showWarrantyReviewDialog = false }) {
            AddWarrantyScreen(
                prefill = vm.warrantyReviewPrefill,
                initialAttachments = emptyList(),
                onSave = { draft, files -> vm.confirmWarranty(draft, files) },
                onDismiss = { vm.showWarrantyReviewDialog = false }
            )
        }
    }
    if (vm.showSubscriptionReviewDialog && vm.subscriptionReviewCandidate != null) {
        SubscriptionReviewDialog(
            candidate = vm.subscriptionReviewCandidate!!,
            busy = working,
            error = vm.actionError,
            onSave = { c -> vm.confirmSubscription(c) },
            onDismiss = { vm.showSubscriptionReviewDialog = false }
        )
    }
    if (deleteHistory) AlertDialog(onDismissRequest = { deleteHistory = false }, title = { Text("Delete all conversations?") },
        text = { Text("This removes Echo history from this device. Saved Library items and reminders remain.") },
        confirmButton = { TextButton(onClick = { deleteHistory = false; vm.deleteHistory() }) { Text("Delete", color = RecallError) } },
        dismissButton = { TextButton(onClick = { deleteHistory = false }) { Text("Cancel") } })
    if (showMemoryManager) EchoMemoryManagerSheet(vm.echoMemoryStore) { showMemoryManager = false }
    if (clearEchoMemoryConfirmation) AlertDialog(
        onDismissRequest = { clearEchoMemoryConfirmation = false },
        title = { Text("Clear all Echo memories?") },
        text = { Text("This permanently removes ${echoMemories.size} saved ${if (echoMemories.size == 1) "memory" else "memories"} from this device. Recall notes and reminders remain.") },
        confirmButton = { TextButton(onClick = { clearEchoMemoryConfirmation = false; vm.clearEchoMemories() }, enabled = !working) { Text("Clear all", color = RecallError) } },
        dismissButton = { TextButton(onClick = { clearEchoMemoryConfirmation = false }) { Text("Cancel") } },
    )
    if (showAttachSheet) AskAttachSheet(onDismiss = { showAttachSheet = false }, onTakePhoto = { launchCapture(false) },
        onRecordVideo = { launchCapture(true) }, onChooseFile = { picker.launch(arrayOf("*/*")) })
    if (showHistory) ModalBottomSheet(
        modifier = Modifier.excludeFromPageSwipe(),
        onDismissRequest = { showHistory = false },
        containerColor = RecallSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        LazyColumn(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Past conversations", style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, fontWeight = FontWeight.SemiBold), color = Color(0xFFE3E2E6))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Always visible at the top, so clearing everything doesn't mean scrolling to the end of a long list.
                        if (conversationSummaries.isNotEmpty()) {
                            TextButton(onClick = { showHistory = false; deleteHistory = true }, enabled = !working) {
                                Icon(Icons.Outlined.DeleteOutline, null, tint = RecallError, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete all", color = RecallError, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        IconButton(onClick = { vm.newConversation(); showHistory = false }) {
                            Icon(Icons.Outlined.AddComment, "New conversation", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            if (conversationSummaries.isEmpty()) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No conversation history yet.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF8D9199))
                    }
                }
            } else {
                items(conversationSummaries, key = { it.conversationId }) { summary ->
                    val isActive = summary.conversationId == vm.activeConversationId.value
                    val dateStr = remember(summary.lastTimestamp) {
                        try {
                            DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())
                                .format(java.time.Instant.ofEpochMilli(summary.lastTimestamp).atZone(java.time.ZoneId.systemDefault()))
                        } catch (_: Exception) { "" }
                    }
                    Surface(
                        onClick = {
                            vm.selectConversation(summary.conversationId)
                            showHistory = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) Color(0xFF1F1F23) else Color.Transparent,
                        border = BorderStroke(1.dp, if (isActive) MaterialTheme.colorScheme.primary else Color(0xFF23262C)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                Modifier.size(36.dp).background(Color(0xFF292A2D), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (isActive) Icons.Outlined.AutoAwesome else Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = if (isActive) MaterialTheme.colorScheme.primary else Color(0xFF8D9199),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    summary.previewText ?: "Conversation",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal),
                                    color = Color(0xFFE3E2E6),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (dateStr.isNotBlank()) {
                                    Text(
                                        dateStr,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                        color = Color(0xFF8D9199)
                                    )
                                }
                            }
                            if (isActive) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        "Active",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showHistory = false; showMemoryManager = true }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Outlined.Psychology, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Text("Echo memories", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        TextButton(onClick = { showHistory = false; deleteHistory = true }, enabled = !working && conversationSummaries.isNotEmpty()) {
                            Text("Delete all history", color = RecallError, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
    if (otherDestination && vm.submittedAttachment != null) AskDestinationSheet(vm.submittedAttachment!!, content.cards, locks,
        (vm.request as? AskRecallIntent.SaveAttachment)?.destination,
        onSelect = { vm.chooseAttachmentDestination(it); otherDestination = false },
        onLocked = { otherDestination = false; vm.recordOpened(); onOpen(Routes.customLibrary(it)) }, onDismiss = { otherDestination = false })
    if (showLocked) ModalBottomSheet(modifier = Modifier.excludeFromPageSwipe(), onDismissRequest = { showLocked = false }, containerColor = RecallSurface) {
        LazyColumn(Modifier.heightIn(max = 460.dp), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("Locked Library cards", style = MaterialTheme.typography.cardTitle) }
            items(lockedScopes) { (name, route) -> AskSecondary("Unlock $name", { showLocked = false; onOpen(route) }) }
        }
    }
    // A staged preview can exist only while its current request still owns that temporary file.
    listOfNotNull(vm.attachment, vm.submittedAttachment).firstOrNull { it.id == stagedPreviewId }?.let { pending ->
        val file = vm.stagedFile(pending.id)
        if (file != null && file.isFile) FilePreviewDialog(file, pending.name, pending.mime,
            onDismiss = { stagedPreviewId = null }, onOpenExternally = { external(file, pending.name, pending.mime) })
        else AlertDialog(onDismissRequest = { stagedPreviewId = null }, title = { Text("Attachment unavailable") }, text = { Text("Remove it and choose the file again. Your message is still here.") },
            confirmButton = { TextButton(onClick = { stagedPreviewId = null }) { Text("Close") } })
    }
    val selected = content.documents.firstOrNull { it.key == previewKey && it.lockKeys.none(locks::contains) }
    selected?.let { result ->
        val file = vm.file(result)
        if (file != null && file.isFile) FilePreviewDialog(file, result.file!!.name, result.file.mime,
            onDismiss = { previewKey = null }, onOpenExternally = { if (result.lockKeys.none(vm.locks.value::contains)) external(file, result.file.name, result.file.mime) })
        else AlertDialog(onDismissRequest = { previewKey = null }, title = { Text("Attachment unavailable") }, text = { Text("Open its Library card to check.") }, confirmButton = { TextButton(onClick = { previewKey = null }) { Text("Close") } })
    }
    content.documents.firstOrNull { it.key == detailKey && it.lockKeys.none(locks::contains) }?.let { result ->
        AlertDialog(onDismissRequest = { detailKey = null }, title = { Text(result.title) }, text = { Text(result.detail, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { detailKey = null; vm.recordOpened(); onOpen(result.route) }) { Text("Open ${result.category}") } },
            dismissButton = { TextButton(onClick = { detailKey = null }) { Text("Close") } })
    }
    externalError?.let { message -> AlertDialog(onDismissRequest = { externalError = null }, title = { Text("Can't open attachment") }, text = { Text(message) },
        confirmButton = { TextButton(onClick = { externalError = null }) { Text("OK") } }) }

    if (showScannerDialog) {
        DocumentScannerDialog(
            fileRepository = recall.fileRepository,
            onDismiss = { showScannerDialog = false },
            onDocumentSaved = { title: String ->
                showScannerDialog = false
                vm.submit("I scanned document $title", withAttachment = false)
            }
        )
    }

    if (showExtractDialog) {
        AlertDialog(
            onDismissRequest = { showExtractDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.CropFree, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Extracted Text", style = MaterialTheme.typography.titleLarge)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (extractLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 16.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary)
                            Text("Extracting text with on-device OCR…", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else if (extractError != null) {
                        Text(extractError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        SelectionContainer {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(18.dp))
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = quickExtractedText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!extractLoading && quickExtractedText.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Extracted Text", quickExtractedText))
                                Toast.makeText(context, "Text copied to clipboard", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy")
                        }
                        TextButton(
                            onClick = {
                                val noteTitle = quickExtractedText.lines().firstOrNull { it.isNotBlank() }?.take(60) ?: "Extracted Text"
                                coroutineScope.launch {
                                    recall.smartNotesRepository.saveNote(
                                        com.recall.app.data.local.SmartNoteEntity(
                                            title = noteTitle,
                                            content = quickExtractedText
                                        ),
                                        quickExtractedText
                                    )
                                    Toast.makeText(context, "Saved to Smart Notes", Toast.LENGTH_SHORT).show()
                                    showExtractDialog = false
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.EditNote, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Note")
                        }
                    }
                    TextButton(onClick = { showExtractDialog = false }) {
                        Text("Done")
                    }
                }
            }
        )
    }

    pendingReceiptUri?.let { uri ->
        AddReceiptDialog(
            imageUri = uri,
            detect = { receiptUri -> recall.knowledgeRepository.detectReceipt(receiptUri) },
            onSave = { title, amount, note ->
                pendingReceiptUri = null
                coroutineScope.launch {
                    recall.knowledgeRepository.importReceipt(uri, title, amount, note)
                    Toast.makeText(context, "Receipt saved", Toast.LENGTH_SHORT).show()
                }
            },
            onCancel = {
                pendingReceiptUri = null
            }
        )
    }

    EchoCardPickerDrawer(
        show = showCardPicker,
        onDismiss = { showCardPicker = false },
        selectedTag = vm.taggedCard,
        onSelectTag = { name, id ->
            vm.setCardTag(name, id)
            showCardPicker = false
        },
        onNewChat = {
            vm.newConversation()
            showCardPicker = false
        },
        content = content,
        locks = locks
    )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskSuccess(
    message: String,
    action: String,
    onEdit: (() -> Unit)? = null,
    onUndo: (() -> Unit)? = null,
    onOpen: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.CheckCircle, null, tint = RecallSuccess, modifier = Modifier.size(22.dp))
            Text(message, style = MaterialTheme.typography.conversationText)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AskSecondary(action, onOpen)
            if (onEdit != null) AskSecondary("Edit", onEdit)
            if (onUndo != null) AskSecondary("Undo", onUndo)
        }
    }
}

@Composable
private fun ChatBubble(
    text: String,
    user: Boolean,
    timestamp: Long?,
    action: Boolean = false,
    tag: String? = null,
    attachmentUri: String? = null,
    onSpeak: ((String) -> Unit)? = null,
    speaking: Boolean = false,
    speakText: String? = null,
) {
    if (user) {
        val onAccent = AskRecallPalette.userBubbleText
        val context = LocalContext.current
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                color = AskRecallPalette.userBubble,
                shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp),
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (attachmentUri != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AskRecallPalette.canvas,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(attachmentUri)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Attached image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 160.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }
                    if (text.isNotBlank() || tag != null) {
                        Text(
                            buildAnnotatedString {
                                if (tag != null) {
                                    withStyle(SpanStyle(background = onAccent.copy(alpha = 0.16f), fontWeight = FontWeight.ExtraBold)) { append(" @$tag ") }
                                    append(" ")
                                }
                                append(text)
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
                            color = AskRecallPalette.userBubbleText
                        )
                    }
                }
            }
            timestamp?.let {
                Text(
                    android.text.format.DateFormat.format("h:mm a", it).toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = AskRecallPalette.muted,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
        }
    } else {
        // Echo's replies have no bubble: one short line with a thin accent line on the left. Inside an
        // EchoAssistantBlock the block draws the line, so it also covers the cards under the text.
        val railModifier = if (LocalEchoRail.current) Modifier else Modifier.echoRail(MaterialTheme.colorScheme.primary)
        Column(Modifier.fillMaxWidth().then(railModifier)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text,
                    Modifier.weight(1f).padding(vertical = if (onSpeak != null) 10.dp else 0.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
                    color = RecallTextPrimary
                )
                if (onSpeak != null) {
                    IconButton(onClick = { onSpeak(speakText ?: text) }, modifier = Modifier.size(44.dp)) {
                        Icon(
                            if (speaking) Icons.Outlined.StopCircle else Icons.Outlined.VolumeUp,
                            if (speaking) "Stop speaking" else "Read aloud with offline voice",
                            tint = AskRecallPalette.muted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            timestamp?.let {
                Text(
                    android.text.format.DateFormat.format("h:mm a", it).toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = AskRecallPalette.muted
                )
            }
        }
    }
}
