package com.recall.app.ui.screens

import com.recall.app.ui.components.SecureCardView
import com.recall.app.ui.components.SecureCardReviewDialog
import com.recall.app.ui.components.SecureCardDetailDialog
import com.recall.app.ui.components.expiryText
import com.recall.app.ui.components.CardScannerDialog
import com.recall.app.data.secureFields
import com.recall.app.data.toDraft
import com.recall.app.data.toFields
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import com.recall.app.data.withBack
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.recall.app.data.CustomLibraryRepository
import com.recall.app.data.local.CustomLibraryCardEntity
import com.recall.app.data.local.CustomLibraryEntryEntity
import com.recall.app.ui.components.*
import com.recall.app.ui.theme.*
import com.recall.app.ui.util.OpenResult
import com.recall.app.ui.util.openDropFile
import com.recall.app.ui.util.rememberClipboardImagePaster

@Composable
private fun CustomEditorDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().padding(18.dp).heightIn(max = 720.dp), shape = RoundedCornerShape(24.dp), color = RecallSurface) {
            Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                content()
            }
        }
    }
}

@Composable
internal fun CustomCardEditor(card: CustomLibraryCardEntity?, vm: CustomLibraryViewModel, onDismiss: () -> Unit, onSaved: (Long) -> Unit) {
    var name by remember(card?.id) { mutableStateOf(card?.name.orEmpty()) }
    var description by remember(card?.id) { mutableStateOf(card?.description.orEmpty()) }
    var icon by remember(card?.id) { mutableStateOf(card?.iconId ?: "folder") }
    var accent by remember(card?.id) { mutableStateOf(card?.accentId ?: "navy") }
    CustomEditorDialog(if (card == null) "Create Library Card" else "Edit Card", { if (!vm.busy) onDismiss() }) {
        OutlinedTextField(name, { name = it; vm.clearError() }, label = { Text("Card name") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), enabled = !vm.busy, shape = RoundedCornerShape(14.dp))
        OutlinedTextField(description, { description = it }, label = { Text("Description (optional)") },
            modifier = Modifier.fillMaxWidth(), enabled = !vm.busy, shape = RoundedCornerShape(14.dp))
        Text("Choose icon", style = MaterialTheme.typography.labelMedium)
        CustomLibraryRepository.ICON_IDS.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { id ->
                    IconToggleButton(checked = icon == id, onCheckedChange = { icon = id }, enabled = !vm.busy,
                        modifier = Modifier.size(48.dp), colors = IconButtonDefaults.iconToggleButtonColors(
                            checkedContainerColor = customCardAccent(accent).surface, checkedContentColor = customCardAccent(accent).ink)) {
                        Icon(customCardIcon(id), id.replaceFirstChar { it.uppercase() })
                    }
                }
            }
        }
        Text("Choose accent", style = MaterialTheme.typography.labelMedium)
        customCardAccents.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { value ->
                    FilterChip(selected = accent == value.id, onClick = { accent = value.id }, enabled = !vm.busy,
                        label = { Text(value.label) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = value.surface, selectedLabelColor = value.ink))
                }
            }
        }
        vm.error?.let { Text(it, color = RecallError) }
        PrimaryButton(if (vm.busy) "Saving…" else if (card == null) "Create Card" else "Save changes", {
            vm.saveCard(card?.id, name, description, icon, accent, onSaved)
        }, enabled = !vm.busy)
        TextButton(onClick = onDismiss, enabled = !vm.busy) { Text("Cancel") }
    }
}

@Composable
internal fun DeleteCustomCardDialog(card: CustomLibraryCardEntity, vm: CustomLibraryViewModel, onDismiss: () -> Unit, onDeleted: (Boolean) -> Unit) {
    AlertDialog(onDismissRequest = { if (!vm.busy) onDismiss() }, title = { Text("Delete \"${card.name}\"?") },
        text = { Column {
            Text("This will permanently delete this Library card and all items saved inside it. This cannot be undone.")
            vm.error?.let { Text(it, color = RecallError) }
        } },
        confirmButton = { TextButton(onClick = { vm.deleteCard(card.id, onDeleted) }, enabled = !vm.busy) { Text("Delete", color = RecallError) } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !vm.busy) { Text("Cancel") } })
}

@Composable
internal fun CustomLibraryScreen(
    card: CustomLibraryCardEntity,
    vm: CustomLibraryViewModel,
    onBack: () -> Unit,
    onEditCard: () -> Unit,
    onDeleteCard: () -> Unit,
    onMessage: (String) -> Unit,
    initialAction: String = "",
    onInitialActionHandled: () -> Unit = {},
    embeddedInHub: Boolean = false,
) {
    val entries by remember(card.id) { vm.entries(card.id) }.collectAsState(initial = null)
    var menu by remember { mutableStateOf(false) }
    var editorOpen by rememberSaveable(card.id) { mutableStateOf(false) }
    var editingId by rememberSaveable(card.id) { mutableStateOf<Long?>(null) }
    val editing = entries?.firstOrNull { it.id == editingId }
    var chooseFileOnOpen by rememberSaveable(card.id) { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CustomLibraryEntryEntity?>(null) }
    var preview by remember { mutableStateOf<CustomLibraryEntryEntity?>(null) }
    var confirmationMessage by remember { mutableStateOf<String?>(null) }
    val (savedEntryMode, setEntryMode) = rememberSectionViewMode("custom-${card.id}")
    val context = LocalContext.current
    val isYourCards = card.normalizedName == CustomLibraryRepository.YOUR_CARDS_NAME.lowercase()
    // Cards section is permanently locked to List view with no view-mode switcher.
    val entryMode = if (isYourCards) ViewMode.List else savedEntryMode
    // Saved order of the scanned cards (hold and drag to change). Kept on the device; cards it doesn't know yet go first.
    val listState = rememberLazyListState()
    val orderPrefs = remember { context.getSharedPreferences("recall_card_order", android.content.Context.MODE_PRIVATE) }
    var savedOrder by remember(card.id) {
        mutableStateOf(orderPrefs.getString("order_${card.id}", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() })
    }
    val secureEntries = run {
        val rank = savedOrder.withIndex().associate { it.value to it.index }
        entries.orEmpty().filter { it.cardKind != null }.sortedBy { rank[it.id] ?: -1 }
    }
    val reorder = remember(card.id) {
        DragReorderState(listState, { "secure-$it" }, { (it as? String)?.removePrefix("secure-")?.toLongOrNull() },
            onOrderChange = { savedOrder = it },
            onFinished = { ids -> orderPrefs.edit().putString("order_${card.id}", ids.joinToString(",")).apply() })
    }
    reorder.order = secureEntries.map { it.id }
    // Scanning: a live camera view finds the card and hands back its details. No photo is kept.
    var scannerOpen by remember { mutableStateOf(false) }
    var scanDraft by remember { mutableStateOf<com.recall.app.data.SecureCardDraft?>(null) }
    var scanEditingId by rememberSaveable(card.id) { mutableStateOf<Long?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var reviewOpen by remember { mutableStateOf(false) }
    var viewingSecureEntry by remember { mutableStateOf<CustomLibraryEntryEntity?>(null) }
    var viewingSecureFields by remember { mutableStateOf<com.recall.app.data.SecureCardFields?>(null) }
    // "Scan" dropdown menu in Cards bottom bar (Scan from image / Scan with camera) + legacy dialog state.
    var scanMenuOpen by remember { mutableStateOf(false) }
    var addCardOpen by remember { mutableStateOf(false) }
    var backScanOpen by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var handledInitialAction by remember(card.id, initialAction) { mutableStateOf(false) }
    // The Settings name fills the cardholder whenever a card's own name can't be read.
    val settingsName by (context.applicationContext as com.recall.app.RecallApplication).profilePreferences.name.collectAsState()
    fun com.recall.app.data.SecureCardDraft.withHolder() = if (holder.isBlank()) copy(holder = settingsName) else this
    LaunchedEffect(card.id, initialAction) {
        if (!handledInitialAction && initialAction.isNotBlank()) {
            when {
                initialAction.equals("add", ignoreCase = true) -> {
                    handledInitialAction = true
                    if (isYourCards) {
                        scanDraft = com.recall.app.data.SecureCardDraft(kind = null).withHolder()
                        scanEditingId = null
                        scanError = null
                        reviewOpen = true
                    } else {
                        editingId = null
                        chooseFileOnOpen = false
                        editorOpen = true
                    }
                    onInitialActionHandled()
                }
                initialAction.equals("scan", ignoreCase = true) && isYourCards -> {
                    handledInitialAction = true
                    scannerOpen = true
                    onInitialActionHandled()
                }
            }
        }
    }
    // After a new debit/credit card is saved: offer to lock Cards behind the phone's screen lock.
    var lockOffer by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ocr = remember { com.recall.app.data.OcrEngine(context) }
    val cardImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        if (picked.isNotEmpty()) {
            vm.saveMultipleEntries(card.id, "Card image", "", picked) { count ->
                confirmationMessage = if (count == 1) "Card image saved" else "$count card images saved"
            }
        }
    }
    val galleryScanPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        when {
            picked.size == 1 -> {
                val single = picked.first()
                reading = true
                scope.launch {
                    val text = runCatching { ocr.readStrict(single) }.getOrDefault("")
                    val accent = withContext(Dispatchers.IO) { com.recall.app.data.CardColorExtractor.fromUri(context, single) } ?: 0
                    val draft = com.recall.app.data.SecureCardParser.parse(text).withHolder().copy(accent = accent)
                    reading = false
                    scanDraft = draft; scanEditingId = null; vm.clearError()
                    // Whatever was read is filled in; the person can fix it or pick the type before saving.
                    scanError = if (draft.kind == null || draft.number.isBlank()) "Couldn't read every detail. Pick the type and check the rest." else null
                    reviewOpen = true
                }
            }
            picked.size > 1 -> {
                vm.saveMultipleScannedOrImageCards(card.id, settingsName, picked) { count ->
                    confirmationMessage = "$count cards saved"
                }
            }
        }
    }
    fun deleteScannedCard() {
        val id = scanEditingId
        reviewOpen = false
        deleting = entries?.firstOrNull { it.id == id }
    }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(18.dp, 20.dp, 18.dp, 100.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            if (!(isYourCards && embeddedInHub)) {
                ScreenHeader(
                    title = if (isYourCards) "Cards" else card.name,
                    subtitle = if (isYourCards) CustomLibraryRepository.YOUR_CARDS_DESCRIPTION else card.description,
                    onBack = onBack,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!isYourCards) {
                                ViewModeSelector(entryMode, setEntryMode, stackedFirst = false)
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Manage ${card.name}") }
                                    RecallDropdownMenu(menu, { menu = false }) {
                                        RecallMenuItem("Edit Card", { menu = false; vm.clearError(); onEditCard() }, Icons.Outlined.Edit)
                                        RecallMenuItem("Delete Card", { menu = false; vm.clearError(); onDeleteCard() }, Icons.Outlined.Delete, MenuTone.Destructive)
                                    }
                                }
                            }
                        }
                    },
                    inlineWithBackTitle = true,
                )
            }
            confirmationMessage?.let { CardConfirmationMessage(it) }
        }
        // Scanned cards (Your Cards only) always show as cards, above the other entries.
        // Grid view piles them into one swipeable stack; List folds each to one line with a drop-down arrow; Gallery shows them open.
        fun openSecure(entry: CustomLibraryEntryEntity, fields: com.recall.app.data.SecureCardFields?) {
            if (fields != null) {
                viewingSecureEntry = entry
                viewingSecureFields = fields
            } else {
                onMessage("This card can't be opened on this device.")
            }
        }
        if (entryMode == ViewMode.Grid && secureEntries.isNotEmpty()) {
            item(key = "secure-stack") {
                val stackItems = remember(secureEntries.map { it.id to it.secureData }) {
                    secureEntries.map { e -> com.recall.app.ui.components.SecureStackItem(e.id, e.secureFields()) }
                }
                androidx.compose.runtime.key(stackItems.map { it.id }) {
                    com.recall.app.ui.components.SecureCardStack(stackItems) { picked ->
                        secureEntries.firstOrNull { it.id == picked.id }?.let { openSecure(it, picked.fields) }
                    }
                }
            }
        } else secureEntries.forEach { entry ->
            item(key = "secure-${entry.id}") {
                val fields = remember(entry.id, entry.secureData) { entry.secureFields() }
                val dragging = reorder.draggingId == entry.id
                // Hold a card, then drag it up or down to rearrange.
                Box(Modifier
                    .then(if (dragging) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                    .let { if (secureEntries.size > 1) it.dragReorder(reorder, entry.id) else it }) {
                    SecureCardView(fields, collapsible = entryMode == ViewMode.List,
                        onClick = { if (reorder.clickAllowed()) openSecure(entry, fields) })
                }
            }
        }
        if (entries == null) item { Text("Loading…", color = RecallTextSecondary) }
        else if (entries!!.isEmpty()) recallEmptyStateItem(
            tint = RecallArtworkAccent,
            art = EmptyStateArt.Cards,
            title = if (isYourCards) "No cards yet" else "Nothing in this card yet",
            message = if (isYourCards) "Tap Manual Entry or Scan below to add a card." else "Add a note, image or file to this card.",
        )
        else if (entryMode == ViewMode.List && !isYourCards) items(entries.orEmpty().filter { it.cardKind == null }, key = { it.id }) { entry ->
            SwipeActionCard(shareKeys = setOf(com.recall.app.data.customCardKey(card.id)), onMessage = onMessage,
                onShare = { val text = listOfNotNull(entry.title, entry.note?.takeIf { it.isNotBlank() }).joinToString("\n\n")
                    if (entry.attachmentPath != null) com.recall.app.ui.util.RecallShare.file(context, vm.file(entry.attachmentPath), entry.attachmentName ?: entry.title, entry.attachmentType, setOf(com.recall.app.data.customCardKey(card.id)), text)
                    else com.recall.app.ui.util.RecallShare.text(context, text, setOf(com.recall.app.data.customCardKey(card.id))) },
                onDelete = { deleting = entry; vm.clearError() }, confirmDelete = false) {
                RecallCard(Modifier.fillMaxWidth(), onClick = { editingId = entry.id; chooseFileOnOpen = false; vm.clearError(); editorOpen = true }) {
                    Text(entry.title, style = MaterialTheme.typography.titleMedium)
                    entry.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = RecallTextSecondary) }
                    if (entry.attachmentPath != null) TextButton(onClick = {
                        if (vm.file(entry.attachmentPath).isFile) preview = entry else onMessage("This attachment is missing.")
                    }) { Icon(Icons.Outlined.AttachFile, null); Spacer(Modifier.width(6.dp)); Text(entry.attachmentName ?: "Open attachment") }
                    ContentActionRow(centerLabel="Edit",
                        onCenter={editingId=entry.id;chooseFileOnOpen=false;vm.clearError();editorOpen=true})
                }
            }
        } else viewModeItems(entries.orEmpty().filter { it.cardKind == null }, grid = entryMode == ViewMode.Grid, key = { it.id }) { entry ->
            val file = entry.attachmentPath?.let(vm::file)?.takeIf { it.isFile }
            val ext = file?.extension?.lowercase().orEmpty()
            val image = file != null && (entry.attachmentType?.startsWith("image/") == true || ext in setOf("jpg", "jpeg", "png", "webp", "gif"))
            val pdf = file != null && (entry.attachmentType == "application/pdf" || ext == "pdf")
            SwipeActionCard(shareKeys = setOf(com.recall.app.data.customCardKey(card.id)), onMessage = onMessage,
                onShare = { val text = listOfNotNull(entry.title, entry.note?.takeIf { it.isNotBlank() }).joinToString("\n\n")
                    if (entry.attachmentPath != null) com.recall.app.ui.util.RecallShare.file(context, vm.file(entry.attachmentPath), entry.attachmentName ?: entry.title, entry.attachmentType, setOf(com.recall.app.data.customCardKey(card.id)), text)
                    else com.recall.app.ui.util.RecallShare.text(context, text, setOf(com.recall.app.data.customCardKey(card.id))) },
                onDelete = { deleting = entry; vm.clearError() }, confirmDelete = false) {
                CollectionCard(
                    // In Your Cards the card photo is shown large, even in List view.
                    mode = if (isYourCards && entryMode == ViewMode.List) ViewMode.Gallery else entryMode,
                    title = entry.title.ifBlank { entry.attachmentName ?: "Entry" },
                    meta = entry.note?.takeIf { it.isNotBlank() } ?: entry.attachmentName.orEmpty(),
                    preview = file,
                    image = image,
                    pdf = pdf,
                    icon = dropIconFor(entry.attachmentType),
                    onClick = {
                        if (isYourCards && image) preview = entry
                        else { editingId = entry.id; chooseFileOnOpen = false; vm.clearError(); editorOpen = true }
                    },
                    actions = {
                        ContentActionRow(
                            centerLabel = "Edit",
                            onCenter = { editingId = entry.id; chooseFileOnOpen = false; vm.clearError(); editorOpen = true },
                        )
                    },
                )
            }
        }
    }
    BottomActionArea(Modifier.align(Alignment.BottomCenter)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isYourCards) {
                PrimaryButton(
                    text = "Manual Entry",
                    onClick = {
                        vm.clearError()
                        scanDraft = com.recall.app.data.SecureCardDraft(kind = null).withHolder()
                        scanEditingId = null
                        scanError = null
                        reviewOpen = true
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !vm.busy,
                    leadingIcon = Icons.Outlined.EditNote,
                )
                Box {
                    Surface(
                        onClick = { vm.clearError(); scanMenuOpen = true },
                        enabled = !vm.busy && !reading,
                        shape = RoundedCornerShape(999.dp),
                        color = RecallNavBlueButtonSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, RecallNavBlueBorderTop),
                    ) {
                        Row(
                            modifier = Modifier
                                .height(50.dp)
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (reading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = androidx.compose.ui.graphics.Color.White,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.DocumentScanner,
                                    contentDescription = null,
                                    tint = androidx.compose.ui.graphics.Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = if (reading) "Reading…" else "Scan",
                                style = MaterialTheme.typography.labelLarge,
                                color = androidx.compose.ui.graphics.Color.White,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    RecallDropdownMenu(expanded = scanMenuOpen, onDismissRequest = { scanMenuOpen = false }) {
                        RecallMenuItem(
                            text = "Scan from image",
                            onClick = {
                                scanMenuOpen = false
                                galleryScanPicker.launch(arrayOf("image/*"))
                            },
                            icon = Icons.Outlined.PhotoLibrary,
                        )
                        RecallMenuItem(
                            text = "Scan with camera",
                            onClick = {
                                scanMenuOpen = false
                                scannerOpen = true
                            },
                            icon = Icons.Outlined.PhotoCamera,
                        )
                    }
                }
            } else {
                PrimaryButton("Add files", { editingId = null; chooseFileOnOpen = true; vm.clearError(); editorOpen = true }, Modifier.weight(1f), enabled = !vm.busy, leadingIcon = Icons.Outlined.Add)
                IconPillButton(
                    icon = Icons.Outlined.Edit,
                    description = "Add note",
                    onClick = { editingId = null; chooseFileOnOpen = false; vm.clearError(); editorOpen = true },
                    enabled = !vm.busy,
                )
            }
        }
    }
    }
    if (addCardOpen) AlertDialog(
        onDismissRequest = { addCardOpen = false },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Add a card") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AddCardOption(Icons.Outlined.EditNote, "Enter details", "Pick the card type, then fill it in") {
                    addCardOpen = false
                    scanDraft = com.recall.app.data.SecureCardDraft(kind = null).withHolder(); scanEditingId = null; scanError = null; reviewOpen = true
                }
                AddCardOption(Icons.Outlined.AddPhotoAlternate, "Add card image", "Keep a photo of the card here") {
                    addCardOpen = false; cardImagePicker.launch(arrayOf("image/*"))
                }
                AddCardOption(Icons.Outlined.DocumentScanner, "Scan image from gallery", "Read the details from a photo of the card") {
                    addCardOpen = false; galleryScanPicker.launch(arrayOf("image/*"))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { addCardOpen = false }) { Text("Cancel") } },
    )
    if (scannerOpen) CardScannerDialog(
        onFound = { draft -> scannerOpen = false; scanDraft = draft.withHolder(); scanEditingId = null; scanError = null; reviewOpen = true },
        onEnterManually = { scannerOpen = false; scanDraft = com.recall.app.data.SecureCardDraft(kind = null).withHolder(); scanEditingId = null; scanError = null; reviewOpen = true },
        onCancel = { scannerOpen = false },
    )
    if (backScanOpen) CardScannerDialog(
        back = true,
        backKind = scanDraft?.kind,
        onFound = {},
        onEnterManually = {},
        onFoundBack = { back -> backScanOpen = false; scanDraft = scanDraft?.withBack(back); reviewOpen = true },
        onCancel = { backScanOpen = false; reviewOpen = true },
    )
    viewingSecureFields?.let { fields ->
        val entry = viewingSecureEntry
        if (entry != null) {
            SecureCardDetailDialog(
                fields = fields,
                onClose = {
                    viewingSecureEntry = null
                    viewingSecureFields = null
                },
                onEdit = {
                    val currentEntry = entry
                    viewingSecureEntry = null
                    viewingSecureFields = null
                    scanDraft = fields.toDraft()
                    scanEditingId = currentEntry.id
                    scanError = null
                    reviewOpen = true
                },
                onDelete = {
                    val currentEntry = entry
                    viewingSecureEntry = null
                    viewingSecureFields = null
                    deleting = currentEntry
                },
                onShare = {
                    val shareText = buildString {
                        appendLine("${fields.kind.label}: ${com.recall.app.data.SecureCardParser.maskedNumber(fields.kind, fields.number)}")
                        if (fields.holder.isNotBlank()) appendLine("Cardholder: ${fields.holder}")
                        if (fields.expires.isNotBlank()) appendLine("Expires: ${expiryText(fields.kind, fields.expires)}")
                        if (fields.detail.isNotBlank()) appendLine("Issued by: ${fields.detail}")
                        if (fields.address.isNotBlank()) appendLine("Address: ${fields.address}")
                    }.trim()
                    com.recall.app.ui.util.RecallShare.text(context, shareText, setOf(com.recall.app.data.customCardKey(card.id)))
                },
            )
        }
    }
    if (reviewOpen && !backScanOpen) scanDraft?.let { draft ->
        SecureCardReviewDialog(
            draft = draft,
            isEdit = scanEditingId != null,
            busy = vm.busy,
            error = scanError ?: vm.error,
            onChange = { scanDraft = it; scanError = null },
            onSave = {
                val fields = draft.toFields()
                val isNewCard = scanEditingId == null
                if (fields == null) scanError = "Pick a card type and enter the number."
                else vm.saveSecureEntry(card.id, scanEditingId, fields) {
                    reviewOpen = false; scanDraft = null; scanEditingId = null
                    confirmationMessage = "Card saved"
                    val locks = (context.applicationContext as com.recall.app.RecallApplication).libraryCardStateRepository.lockedKeys.value
                    if (isNewCard && fields.kind == com.recall.app.data.SecureCardKind.BankCard &&
                        com.recall.app.data.customCardKey(card.id) !in locks) lockOffer = true
                }
            },
            onDelete = if (scanEditingId != null) ::deleteScannedCard else null,
            onScanBack = { reviewOpen = false; backScanOpen = true },
            onDismiss = { reviewOpen = false; scanDraft = null; scanEditingId = null; scanError = null },
        )
    }
    if (lockOffer) AlertDialog(
        onDismissRequest = { lockOffer = false },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = { Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Lock this card for extra safety?") },
        text = { Text("Debit and credit card details are sensitive. Lock ${card.name} and Recall will ask for your phone's screen lock every time it opens.") },
        confirmButton = {
            TextButton(onClick = {
                lockOffer = false
                val secure = (context.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceSecure
                if (!secure) onMessage("Set a screen lock on your phone first, then lock this card from the Library.")
                else {
                    val repo = (context.applicationContext as com.recall.app.RecallApplication).libraryCardStateRepository
                    val key = com.recall.app.data.customCardKey(card.id)
                    if (key !in repo.lockedKeys.value) repo.toggleLock(key)
                    onMessage("Card locked")
                }
            }) { Text("Lock") }
        },
        dismissButton = { TextButton(onClick = { lockOffer = false }) { Text("Not now") } },
    )
    if (editorOpen && (editingId == null || editing != null)) CustomEntryEditor(card.id, editing, vm,
        onDismiss = { editorOpen = false }, onSaved = { editorOpen = false; confirmationMessage = "Entry saved" }, chooseFileOnOpen = chooseFileOnOpen)
    deleting?.let { entry ->
        AlertDialog(onDismissRequest = { if (!vm.busy) deleting = null }, title = { Text("Delete entry?") },
            text = { Column { Text("This entry and its attachment will be permanently deleted."); vm.error?.let { Text(it, color = RecallError) } } },
            confirmButton = { TextButton(onClick = {
                vm.deleteEntry(card.id, entry.id) { complete -> deleting = null; onMessage(if (complete) "Entry deleted" else "Entry deleted; file cleanup will retry at next launch") }
            }, enabled = !vm.busy) { Text("Delete", color = RecallError) } },
            dismissButton = { TextButton(onClick = { deleting = null }, enabled = !vm.busy) { Text("Cancel") } })
    }
    preview?.let { entry ->
        FilePreviewDialog(vm.file(entry.attachmentPath!!), entry.attachmentName ?: entry.title, entry.attachmentType,
            onDismiss = { preview = null }, onOpenExternally = {
                when (openDropFile(context, vm.file(entry.attachmentPath), entry.attachmentName ?: entry.title, entry.attachmentType)) {
                    OpenResult.Opened -> Unit
                    OpenResult.NoApp -> onMessage("No app is available to open this file.")
                    OpenResult.Failed -> onMessage("Couldn't open this file.")
                }
            })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomEntryEditor(cardId: Long, entry: CustomLibraryEntryEntity?, vm: CustomLibraryViewModel,
    onDismiss: () -> Unit, onSaved: () -> Unit, chooseFileOnOpen: Boolean = false) {
    var title by rememberSaveable { mutableStateOf(entry?.title.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(entry?.note.orEmpty()) }
    var selectedUris by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val uris = remember(selectedUris) { selectedUris.map(Uri::parse) }
    var remove by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        if (picked.isNotEmpty()) {
            selectedUris = if (entry != null) listOf(picked.first().toString()) else (selectedUris + picked.map { it.toString() }).distinct()
            remove = false
        }
    }
    var pickerLaunched by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if(chooseFileOnOpen && entry == null && !pickerLaunched) { pickerLaunched = true; picker.launch(arrayOf("*/*")) }
    }
    CustomEditorDialog(if (entry == null) "Add entry" else "Edit entry", { if (!vm.busy) onDismiss() }) {
        OutlinedTextField(title, { title = it; vm.clearError() }, label = { Text("Title") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), enabled = !vm.busy, shape = RoundedCornerShape(14.dp))
        OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, minLines = 3,
            modifier = Modifier.fillMaxWidth(), enabled = !vm.busy, shape = RoundedCornerShape(14.dp))
        if (uris.isNotEmpty() || (entry?.attachmentPath != null && !remove)) {
            val attachmentLabel = when {
                uris.size > 1 -> "${uris.size} attachments selected (each saved as a separate entry)"
                uris.size == 1 -> "New attachment selected"
                else -> entry?.attachmentName ?: "Attachment"
            }
            Text(attachmentLabel, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { selectedUris = emptyList(); remove = true }, enabled = !vm.busy) { Text("Remove attachment") }
        }
        FlowRow {
            TextButton(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !vm.busy) { Text("Add Image") }
            TextButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !vm.busy) { Text("Add File") }
        }
        Text("Select one or multiple files. Multiple files create separate entries.", style = MaterialTheme.typography.bodySmall, color = RecallTextSecondary)
        vm.error?.let { Text(it, color = RecallError) }
        PrimaryButton(if (vm.busy) "Saving…" else "Save", {
            if (entry == null && uris.size > 1) {
                vm.saveMultipleEntries(cardId, title, note, uris) { onSaved() }
            } else {
                vm.saveEntry(cardId, entry?.id, title, note, uris.firstOrNull(), remove, onSaved)
            }
        }, enabled = !vm.busy)
        TextButton(onClick = onDismiss, enabled = !vm.busy) { Text("Cancel") }
    }
}

@Composable
private fun AddCardOption(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(colors.surfaceVariant.copy(alpha = .35f))
            .border(1.dp, colors.outline, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(42.dp).background(colors.primary.copy(alpha = .16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = colors.primary, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}
