package com.recall.app.ui.screens

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.ask.*
import com.recall.app.data.OcrEngine
import com.recall.app.data.PermanentFileStore
import com.recall.app.data.customCardKey
import com.recall.app.data.local.CustomLibraryCardEntity
import com.recall.app.data.local.KnowledgeType
import com.recall.app.reminders.ReminderSnooze
import com.recall.app.ui.navigation.Routes
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.Locale

data class AskContent(val cards: List<CustomLibraryCardEntity> = emptyList(), val documents: List<AskRecallResult> = emptyList(),
    val loaded: Boolean = false, val failed: Boolean = false)
data class AskAttachment(val id: String, val uri: Uri, val name: String, val mime: String?, val sizeBytes: Long? = null,
    val stagedPath: String? = null)
/** A reminder change waiting for the person's confirmation. [newAt] is null when the reminder is being removed. */
data class PendingReminderChange(val id: Long, val title: String, val kind: ReminderActionKind, val oldAt: Long, val newAt: Long?)
data class AskSavedAttachment(val name: String, val mime: String?, val sizeBytes: Long?, val destination: String,
    val route: String, val lockKeys: Set<String>)
data class FileQuestionAnswer(val answerText: String, val value: String? = null, val fileName: String? = null,
    val pageNumber: Int? = null, val choiceChips: List<EchoQuickChip> = emptyList(), val result: AskRecallResult? = null)

/** Local assistant. History contains sanitized intent summaries, never vault or result contents. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
/** Ask: Echo only answers. Add: whatever is typed is saved to the place the person picked with @. */
enum class EchoComposerMode { Ask, Add }

class AskRecallViewModel(app: Application) : AndroidViewModel(app) {
    private val recall = app as RecallApplication
    val echoMemoryStore: com.recall.app.data.EchoMemoryStore get() = recall.echoMemoryStore
    private val reminderFollowUp = AskRecallReminderFollowUp()
    private var recentSearch: AskRecallIntent.Search? = null
    private var lastSearchResults: List<AskRecallResult> = emptyList()
    private var recentExtractedTextContext: String? = null
    private var lastOpenedResultKey: String? = null
    private var lastSavedItemKey: String? = null
    private var lastCreatedReminderId: Long? = null
    private var lastCreatedReminderIntent: AskRecallIntent.CreateReminder? = null
    private var pendingNoteCategory: String? = null
    private var pendingNoteCustomId: Long? = null
    private var activeTurnAttachmentUri: String? = null
    private var activeTurnAttachmentName: String? = null

    private val historyPreferences = app.getSharedPreferences("ask_history", android.content.Context.MODE_PRIVATE)
    // With "Clear Echo chat when app is closed" on, every new launch clears previous transcripts and starts a fresh conversation.
    private val conversation = MutableStateFlow(historyPreferences.getString("current", null)?.takeUnless { recall.profilePreferences.clearEchoOnClose.value } ?: java.util.UUID.randomUUID().toString().also {
        historyPreferences.edit().putString("current", it).apply()
        if (recall.profilePreferences.clearEchoOnClose.value) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    com.recall.app.backup.RecallDataGate.access {
                        recall.askMessageDao.deleteAll()
                    }
                }
            }
        }
    })
    val history = conversation.flatMapLatest { id -> recall.askMessageDao.observe(id).onStart { emit(emptyList()) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val conversations = recall.askMessageDao.conversations().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val conversationSummaries = recall.askMessageDao.conversationSummaries().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val activeConversationId: StateFlow<String> = conversation.asStateFlow()
    fun selectConversation(id: String) {
        if (isWorking) return
        clear()
        conversation.value = id
        historyPreferences.edit().putString("current", id).apply()
    }
    fun deleteHistory() {
        if (!isWorking) historyWrites.trySend(HistoryWrite(delete = true))
    }
    fun newConversation() {
        clearCardTag()
        latestSpokenResponse = null
        lastSavedMemoryId = null
        lastSavedMemoryTitle = null
        lastShownReminderId = null
        lastSearchResults = emptyList()
        itemDisambiguationChips = emptyList()
        selectConversation(java.util.UUID.randomUUID().toString())
    }
    private data class HistoryWrite(val messages: List<com.recall.app.data.local.AskMessageEntity> = emptyList(), val delete: Boolean = false)
    private val historyWrites = kotlinx.coroutines.channels.Channel<HistoryWrite>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    init {
        viewModelScope.launch { recall.profilePreferences.name.collect { com.recall.app.ask.AskRecallIntentRouter.greetingName = it } }
        viewModelScope.launch {
            recall.reminderRepository.observeAll().collect { list ->
                val now = System.currentTimeMillis()
                hasActiveReminders = list.any { it.enabled && it.scheduledAt > now }
            }
        }
        viewModelScope.launch {
            recall.knowledgeRepository.observeAll().collect { list ->
                val today = java.time.LocalDate.now()
                val zone = java.time.ZoneId.systemDefault()
                val last = today.minusMonths(1)
                hasLastMonthSpend = list.filter { it.type == KnowledgeType.RECEIPT.name }.any {
                    val d = java.time.Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate()
                    d.year == last.year && d.month == last.month
                }
            }
        }
        recall.appScope.launch {
            for (write in historyWrites) {
                try {
                    if (write.delete) {
                        com.recall.app.backup.RecallDataGate.access { recall.askMessageDao.deleteAll() }
                        withContext(Dispatchers.Main) { newConversation() }
                    } else com.recall.app.backup.RecallDataGate.access {
                        recall.askMessageDao.insert(write.messages)
                        recall.askMessageDao.prune(MAX_SAVED_TRANSCRIPT_ROWS)
                    }
                }
                catch (_: Exception) { withContext(Dispatchers.Main) { status = "Conversation couldn't be saved on this device." } }
            }
        }
    }
    var latestSpokenResponse by mutableStateOf<String?>(null)

    private fun record(
        role: String,
        text: String,
        timestamp: Long = System.currentTimeMillis(),
        cardType: String? = null,
        cardTitle: String? = null,
        cardDetail: String? = null,
        cardAction: String? = null,
        cardTarget: String? = null,
        attachmentUri: String? = null,
        attachmentName: String? = null,
        conversationId: String = conversation.value,
    ) {
        if (role == "recall" && text.isNotBlank()) {
            latestSpokenResponse = text
        }
        historyWrites.trySend(HistoryWrite(listOf(com.recall.app.data.local.AskMessageEntity(
            conversationId = conversationId,
            role = role,
            displayText = text,
            timestamp = timestamp,
            cardType = cardType,
            cardTitle = cardTitle,
            cardDetail = cardDetail,
            cardAction = cardAction,
            cardTarget = cardTarget,
            attachmentUri = attachmentUri,
            attachmentName = attachmentName,
        ))))
    }

    private companion object {
        const val MAX_SAVED_TRANSCRIPT_ROWS = 1_000
    }
    // No raw inputs, OCR, decrypted objects, custom names, result snippets or attachment paths persist.
    private fun recordRequest(intent: AskRecallIntent) {
        val summary = when (intent) {
            is AskRecallIntent.Conversation -> question.take(60) // only the router's exact, public conversation whitelist
            AskRecallIntent.Password -> "Open Passwords"
            is AskRecallIntent.CreateReminder -> "Set a reminder" + listOfNotNull(intent.parsed.date?.toString(), intent.parsed.time?.toString()).joinToString(" · ", prefix = " · ").takeIf { intent.parsed.date != null || intent.parsed.time != null }.orEmpty()
            is AskRecallIntent.SaveLocation -> "Remember a location"
            is AskRecallIntent.SaveText -> "Save to ${intent.category}"
            is AskRecallIntent.RememberPreference -> "Remember a preference"
            AskRecallIntent.ListEchoMemories -> "View Echo memories"
            is AskRecallIntent.ForgetEchoMemory -> "Forget an Echo memory"
            AskRecallIntent.ClearEchoMemories -> "Clear Echo memories"
            is AskRecallIntent.SaveAttachment -> "Save an attachment"
            AskRecallIntent.ExtractImageText -> "Extract text from an image"
            is AskRecallIntent.OpenCategory -> "Open ${com.recall.app.ask.AskRecallSearch.label(intent.category)}"
            is AskRecallIntent.OpenCustomCard -> "Open a custom Library card"
            is AskRecallIntent.OpenResult -> "Open a matched Library item"
            is AskRecallIntent.Search -> "Find something in my Library"
            is AskRecallIntent.Insight -> "Ask about my Library"
            is AskRecallIntent.ReminderAction -> "Change a reminder"
            is AskRecallIntent.ItemAction -> if (intent.kind == ItemActionKind.Delete) "Remove a saved item" else "Edit a saved item"
            is AskRecallIntent.InAppSetting -> "Change ${intent.kind.label}"
            is AskRecallIntent.InAppUtility -> "Use ${intent.kind.label}"
            is AskRecallIntent.FollowUp -> when (intent.kind) {
                FollowUpKind.AttachToLastNote -> "Attach image to note"
                FollowUpKind.PinLastItem -> "Pin note"
                FollowUpKind.UnpinLastItem -> "Unpin note"
                FollowUpKind.LockLastItem -> "Lock note"
                FollowUpKind.DeleteLastItem -> "Delete note"
                FollowUpKind.AppendToLastNote -> "Append to note"
                FollowUpKind.OpenSearchResult -> "Open search result"
                FollowUpKind.RescheduleLastReminder -> "Change reminder time"
                FollowUpKind.SnoozeLastReminder -> "Snooze reminder"
            }
            is AskRecallIntent.MathResult -> "${intent.expression} = ${intent.result}"
            is AskRecallIntent.FileQuestion -> "Ask about files"
            AskRecallIntent.Attachment -> "Add a file"
            else -> "Ask Echo for help"
        }
        val turnTimestamp = activeTurnStartedAt ?: System.currentTimeMillis()
        val userDisplayText = when (intent) {
            is AskRecallIntent.Conversation,
            is AskRecallIntent.InAppSetting,
            is AskRecallIntent.InAppUtility,
            is AskRecallIntent.FollowUp,
            is AskRecallIntent.MathResult,
            is AskRecallIntent.FileQuestion,
            is AskRecallIntent.SaveText -> question.take(120)
            else -> summary
        }
        record("user", userDisplayText, turnTimestamp, attachmentUri = activeTurnAttachmentUri, attachmentName = activeTurnAttachmentName)
        val shouldDeferEchoRecord = intent is AskRecallIntent.FollowUp ||
            intent is AskRecallIntent.FileQuestion ||
            (intent is AskRecallIntent.SaveText && intent.text.isNotBlank()) ||
            (intent is AskRecallIntent.CreateReminder && intent.parsed.problem == null && intent.parsed.title.isNotBlank() && !intent.parsed.missingDate && !intent.parsed.missingTime)
        if (!shouldDeferEchoRecord) {
            val echoMsg = when (intent) {
                is AskRecallIntent.Conversation -> intent.response
                AskRecallIntent.Password -> "Use the protected vault to view credentials."
                is AskRecallIntent.Search -> "Found ${results(content.value).size} matches in unlocked Library content. Reopen Library to view current details."
                is AskRecallIntent.OpenResult -> "Ready to open the selected Library item."
                is AskRecallIntent.CreateReminder -> "Reminder needs clarification. Use Edit details to choose a valid schedule."
                is AskRecallIntent.SaveLocation -> if (intent.parsed.missingItem || intent.parsed.missingLocation) "Waiting for the item and its location." else EchoReplies.locationSaved(intent.parsed.item.orEmpty(), intent.parsed.location.orEmpty())
                is AskRecallIntent.SaveText -> "Waiting for note details."
                is AskRecallIntent.SaveAttachment -> "Prepared an action for your confirmation."
                is AskRecallIntent.Insight -> "Answered from unlocked Library content."
                is AskRecallIntent.ReminderAction -> "Waiting for your confirmation before changing a reminder."
                is AskRecallIntent.ItemAction -> "Waiting for your confirmation before changing a saved item."
                is AskRecallIntent.InAppSetting -> when (intent.targetState) {
                    true -> "${intent.kind.label} is now ON."
                    false -> "${intent.kind.label} is now OFF."
                    null -> "Here are the settings for ${intent.kind.label}."
                }
                is AskRecallIntent.InAppUtility -> when (intent.kind) {
                    InAppUtilityKind.ScanDocument -> "Document Scanner is ready to scan."
                    InAppUtilityKind.EmptyBin -> "You can empty the Bin or review deleted items."
                    InAppUtilityKind.CreateBackup -> "Backup & Restore is ready."
                    InAppUtilityKind.OpenVault -> "Password Vault is ready."
                }
                is AskRecallIntent.MathResult -> "${intent.expression} = ${intent.result}"
                is AskRecallIntent.RememberPreference -> "Choose whether to keep this preference in Echo memory."
                AskRecallIntent.ListEchoMemories -> "Echo memory is managed on this device."
                is AskRecallIntent.ForgetEchoMemory -> "Choose a memory to forget."
                AskRecallIntent.ClearEchoMemories -> "Review Echo memories before clearing them."
                AskRecallIntent.ExtractImageText -> extractionMessage ?: if (extractedImageText.isNullOrBlank()) "No readable text was detected in the image." else "Text extracted from the attached image."
                else -> "Ready to open the destination or continue your request."
            }
            val cardType = when (intent) {
                is AskRecallIntent.MathResult -> "math"
                is AskRecallIntent.InAppUtility -> "utility"
                is AskRecallIntent.InAppSetting -> "setting"
                else -> null
            }
            val cardTitle = when (intent) {
                is AskRecallIntent.MathResult -> intent.result
                is AskRecallIntent.InAppUtility -> when (intent.kind) {
                    InAppUtilityKind.ScanDocument -> "Document Scanner"
                    InAppUtilityKind.EmptyBin -> "Empty Bin"
                    InAppUtilityKind.CreateBackup -> "Backup & Restore"
                    InAppUtilityKind.OpenVault -> "Password Vault"
                }
                is AskRecallIntent.InAppSetting -> intent.kind.label
                else -> null
            }
            val cardDetail = when (intent) {
                is AskRecallIntent.MathResult -> intent.expression
                is AskRecallIntent.InAppUtility -> echoMsg
                is AskRecallIntent.InAppSetting -> echoMsg
                else -> null
            }
            val cardAction = when (intent) {
                is AskRecallIntent.InAppUtility -> when (intent.kind) {
                    InAppUtilityKind.ScanDocument -> "Open Scanner"
                    InAppUtilityKind.EmptyBin -> "Empty Bin Now"
                    InAppUtilityKind.CreateBackup -> "Open Backup"
                    InAppUtilityKind.OpenVault -> "Open Passwords"
                }
                is AskRecallIntent.InAppSetting -> "Open Settings"
                else -> null
            }
            val cardTarget = when (intent) {
                is AskRecallIntent.InAppUtility -> intent.kind.name
                is AskRecallIntent.InAppSetting -> intent.kind.name
                else -> null
            }
            record("recall", echoMsg, turnTimestamp + 1, cardType = cardType, cardTitle = cardTitle, cardDetail = cardDetail, cardAction = cardAction, cardTarget = cardTarget)
        }
    }
    private fun isEchoMemoryIntent(intent: AskRecallIntent?): Boolean = when (intent) {
        is AskRecallIntent.RememberPreference, AskRecallIntent.ListEchoMemories,
        is AskRecallIntent.ForgetEchoMemory, AskRecallIntent.ClearEchoMemories -> true
        else -> false
    }
    fun recordOpened() {
        (request as? AskRecallIntent.OpenResult)?.let { rememberOpenedResult(it.key) }
        record("action", when (request) {
            AskRecallIntent.Password -> "Opened Passwords"
            is AskRecallIntent.CreateReminder -> "Opened reminder details"
            is AskRecallIntent.SaveLocation -> "Opened location details"
            else -> "Opened Library content"
        })
    }
    fun rememberOpenedResult(key: String) {
        if (content.value.documents.any { it.key == key && it.lockKeys.none(locks.value::contains) }) lastOpenedResultKey = key
    }
    private val staging = PermanentFileStore.askStaging(app)
    private var attachmentGeneration = 0
    private val stagingReady = viewModelScope.async { PermanentFileStore.cleanupOldAskStaging(app) }
    // Reuse the existing form ViewModels for validation, persistence and scheduling. One current action only.
    private val actionStore = ViewModelStore()
    private val actionModels = ViewModelProvider(actionStore, ViewModelProvider.AndroidViewModelFactory.getInstance(app))
    private var reminderForm: ReminderFormViewModel? = null
    private var locationForm: ThingFormViewModel? = null
    val locks = recall.libraryCardStateRepository.lockedKeys
    val content = combine(
        recall.recallSearch.searchAll(""),
        recall.recallSearch.customContent(recall.customLibraryRepository),
        recall.smartNotesRepository.unlockedNotes,
        locks
    ) { items, custom, smartNotes, locked ->
        AskContent(custom.first, AskRecallSearch.documents(items, custom.first, custom.second, locked, smartNotes), loaded = true)
    }.catch { emit(AskContent(failed = true)) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AskContent())
    var request by mutableStateOf<AskRecallIntent?>(null)
        private set
    var question by mutableStateOf("")
        private set
    var originalUserMessages by mutableStateOf<List<AskRecallOriginalMessage>>(emptyList())
        private set
    private var nextOriginalMessageId = 0L
    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf<String?>(null)
        private set
    var attachment by mutableStateOf<AskAttachment?>(null)
        private set
    var submittedAttachment by mutableStateOf<AskAttachment?>(null)
        private set
    var savedAttachment by mutableStateOf<AskSavedAttachment?>(null)
        private set
    var extractedImageText by mutableStateOf<String?>(null)
        private set
    var extractionMessage by mutableStateOf<String?>(null)
        private set
    var draft by mutableStateOf("")
    var activeTurnStartedAt by mutableStateOf<Long?>(null)
        private set
    var turnId by mutableIntStateOf(0)
        private set
    var textSaved by mutableStateOf(false)
        private set
    var actionUndone by mutableStateOf(false)
        private set
    var actionConfirmationText by mutableStateOf<String?>(null)
        private set
    var searchHeaderText by mutableStateOf<String?>(null)
        private set
    var taggedCard by mutableStateOf<String?>(null)
        private set
    var taggedCustomCardId by mutableStateOf<Long?>(null)
        private set
    var activeQuestionTag by mutableStateOf<String?>(null)
        private set

    fun setCardTag(name: String?, customId: Long? = null) {
        taggedCard = name
        taggedCustomCardId = customId
    }

    fun clearCardTag() {
        taggedCard = null
        taggedCustomCardId = null
    }

    var composerMode by mutableStateOf(EchoComposerMode.Ask)
        private set
    /** True while hands-free is on: nobody can tap the Ask / Add switch, so spoken saves like "remind me ..." still work. */
    var voiceMode by mutableStateOf(false)

    /** Shown under the message bar in Add mode when nothing says where to save. */
    var addModeHint by mutableStateOf<String?>(null)
        private set

    fun selectComposerMode(mode: EchoComposerMode) {
        composerMode = mode
        addModeHint = null
    }

    /** Intents that save or create something. Ask mode never runs these. */
    private fun isSaveIntent(intent: AskRecallIntent?): Boolean = intent is AskRecallIntent.SaveText ||
        intent is AskRecallIntent.SaveLocation || intent is AskRecallIntent.CreateReminder ||
        intent is AskRecallIntent.CreateWarranty || intent is AskRecallIntent.CreateSubscription

    private fun looksLikeQuestion(input: String): Boolean {
        val t = input.trim()
        return t.endsWith("?") ||
            Regex("^(?:where|what|when|how|who|why|which|show|find|search|do i|did i|can you|could you)\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)
    }

    /** Add mode: turns what was typed into a save to the @ place. A clear "remind me…" style sentence keeps its own meaning. */
    private fun addModeIntent(current: AskRecallIntent, input: String): AskRecallIntent {
        if (isSaveIntent(current)) return current
        val tag = taggedCard ?: return current
        if (looksLikeQuestion(input)) {
            return AskRecallIntent.Conversation("That looks like a question. Switch to Ask to search, or word it as something to save.")
        }
        val customId = taggedCustomCardId
        if (customId != null) return AskRecallIntent.SaveText(input, tag, customId)
        return when (tag.trim().lowercase()) {
            "sticky notes", "sticky note", "notes" -> AskRecallIntent.SaveText(input, "Notes")
            "smart notes" -> AskRecallIntent.SaveText(input, "Smart Notes")
            "subscriptions" -> AskRecallIntent.SaveText(input, "Subscriptions")
            "receipts" -> AskRecallIntent.SaveText(input, "Receipts")
            "warranties" -> AskRecallIntent.SaveText(input, "Warranties")
            "reminders", "reminder" -> {
                val phrased = if (Regex("^(?:remind|don't let|alert)", RegexOption.IGNORE_CASE).containsMatchIn(input)) input else "Remind me to $input"
                AskRecallIntentRouter.route(phrased, content.value.cards).takeIf { it is AskRecallIntent.CreateReminder }
                    ?: AskRecallIntent.Conversation("I couldn't find a time in that. Try something like “call mom tomorrow at 5 pm”.")
            }
            "where i put it", "things" ->
                AskRecallIntent.Conversation("To add to Where I Put It, say what and where, like “I put the passport in the blue drawer”.")
            else ->
                AskRecallIntent.Conversation("I can't add typed text to $tag. Use + to attach a file or photo, or pick another place with @.")
        }
    }
    /** The answer to a question about the person's own items. Computed fresh each time; never saved to history. */
    var insightAnswer by mutableStateOf<InsightAnswer?>(null)
        private set
    /** What the last clean-up on the Storage card did ("Moved 12 temporary screenshots to the Bin."). */
    var storageNotice by mutableStateOf<String?>(null)
        private set
    var storageBusy by mutableStateOf(false)
        private set
    var reminderChange by mutableStateOf<PendingReminderChange?>(null)
        private set
    var reminderChangeMessage by mutableStateOf<String?>(null)
        private set
    var pendingItemDelete by mutableStateOf<AskRecallResult?>(null)
        private set
    var itemDeleteMessage by mutableStateOf<String?>(null)
        private set
    var echoMemorySaved by mutableStateOf(false)
        private set
    var echoMemoryDismissed by mutableStateOf(false)
        private set
    val echoMemories = recall.echoMemoryStore.memories
    var lastSavedMemoryId by mutableStateOf<Long?>(null)
        private set
    var lastSavedMemoryTitle by mutableStateOf<String?>(null)
        private set
    var lastShownReminderId by mutableStateOf<Long?>(null)
        private set
    var itemDisambiguationChips by mutableStateOf<List<EchoQuickChip>>(emptyList())
        private set
    var hasLastMonthSpend by mutableStateOf(false)
        private set
    var hasActiveReminders by mutableStateOf(false)
        private set

    fun contextualChips(): List<EchoQuickChip> {
        val req = request ?: return emptyList()
        val hasFiles = content.value.documents.any { it.file != null }
        return EchoReplies.contextualChipsFor(req, hasLastMonthSpend, hasActiveReminders, hasFiles)
    }
    var inAppSettingState by mutableStateOf<Boolean?>(null)
        private set
    var inAppUtilityMessage by mutableStateOf<String?>(null)
        private set
    var fileQuestionAnswer by mutableStateOf<FileQuestionAnswer?>(null)
        private set
    var indexedFileResults by mutableStateOf<List<AskRecallResult>>(emptyList())
        private set

    data class PendingBulkAction(
        val kind: BulkActionKind,
        val title: String,
        val description: String,
        val itemLabels: List<String>,
        val itemIds: List<Long> = emptyList(),
        val noteContent: String? = null,
        val noteId: Long? = null,
    )
    var pendingBulkAction by mutableStateOf<PendingBulkAction?>(null)
        private set
    var bulkActionMessage by mutableStateOf<String?>(null)
        private set

    /** The Bin move that just happened in this chat. [turnTimestamp] and [conversationId] tie its saved-history rows together. */
    data class BulkMoveResult(
        val count: Int,
        val appliedAt: Long,
        val binIds: List<Long>,
        val turnTimestamp: Long,
        val conversationId: String,
        val undone: Boolean = false,
    )
    var bulkMoveResult by mutableStateOf<BulkMoveResult?>(null)
        private set
    /** The bulk action the person just cancelled, so the card can say so. */
    var cancelledBulk by mutableStateOf<PendingBulkAction?>(null)
        private set
    private val undoneMoves = HashSet<Long>()

    data class PendingSharePreview(
        val title: String,
        val subtitle: String?,
        val content: String,
        val isLocked: Boolean = false,
        val lockMessage: String? = null,
    )
    var pendingSharePreview by mutableStateOf<PendingSharePreview?>(null)
        private set

    data class LinkQueryResult(
        val queryTitle: String,
        val linkedSummaries: List<com.recall.app.data.LinkedRecordSummary> = emptyList(),
        val candidates: List<com.recall.app.data.LinkedRecordSummary> = emptyList(),
        val sourceRecord: Pair<com.recall.app.data.local.LinkedRecordType, Long>? = null,
        val message: String? = null,
    )
    var linkQueryResult by mutableStateOf<LinkQueryResult?>(null)
        private set

    var proactiveWarrantyForReceipt by mutableStateOf<com.recall.app.data.WarrantyMeta.Prefill?>(null)

    var warrantyReviewPrefill by mutableStateOf<com.recall.app.data.WarrantyMeta.Prefill?>(null)
    var showWarrantyReviewDialog by mutableStateOf(false)
    var subscriptionReviewCandidate by mutableStateOf<com.recall.app.data.SubscriptionCandidate?>(null)
    var showSubscriptionReviewDialog by mutableStateOf(false)

    var actionSaved by mutableStateOf(false)
        private set
    val canUndoReminder: Boolean get() = actionSaved && !actionUndone && lastCreatedReminderId != null
    val canUndoSavedText: Boolean get() = textSaved && !actionUndone && lastSavedItemKey != null
    val isWorking: Boolean get() = busy || (!actionSaved && (reminderForm?.isBusy == true || locationForm?.isBusy == true))
    val actionError: String? get() = if (actionSaved) null else reminderForm?.error ?: locationForm?.error
    val locationPartlySaved: Boolean get() = locationForm?.itemSaved == true && !actionSaved
    val locationReminderInput: String get() = locationForm?.reminderInput.orEmpty()
    val actionCanSave: Boolean get() = when(request) {
        is AskRecallIntent.CreateReminder -> reminderForm?.canConfirm == true
        is AskRecallIntent.SaveLocation -> locationForm?.canSave == true
        else -> false
    }
    private fun resetAction() {
        actionStore.clear(); reminderForm = null; locationForm = null; actionSaved = false; actionUndone = false
        actionConfirmationText = null; searchHeaderText = null
        insightAnswer = null; storageNotice = null; reminderChange = null; reminderChangeMessage = null
        pendingItemDelete = null; itemDeleteMessage = null
        inAppUtilityMessage = null
        pendingBulkAction = null; bulkActionMessage = null; bulkMoveResult = null; cancelledBulk = null
        pendingSharePreview = null; linkQueryResult = null
        proactiveWarrantyForReceipt = null; itemDisambiguationChips = emptyList()
    }
    private fun preserveCurrentQuestion() {
        val text = question
        val timestamp = activeTurnStartedAt ?: return
        if (text.isNotBlank() || activeTurnAttachmentUri != null) {
            originalUserMessages = (originalUserMessages + AskRecallOriginalMessage(
                ++nextOriginalMessageId,
                timestamp,
                text,
                activeQuestionTag,
                attachmentUri = activeTurnAttachmentUri,
                attachmentName = activeTurnAttachmentName,
            )).takeLast(50)
        }
    }
    private fun nextTurnTimestamp() = maxOf(System.currentTimeMillis(), (activeTurnStartedAt ?: 0L) + 2L)
    fun validateAction(): Boolean = reminderForm?.validate() ?: locationForm?.validate() ?: false
    fun saveParsedAction(onSaved: (Boolean) -> Unit) {
        if (isWorking || actionSaved) return
        val done: (Boolean) -> Unit = { armed ->
            actionSaved = true
            when (val r = request) {
                is AskRecallIntent.CreateReminder -> {
                    reminderFollowUp.begin(r)
                    actionConfirmationText = EchoReplies.reminderCreated(r.parsed.title, r.parsed.date, r.parsed.time)
                }
                is AskRecallIntent.SaveLocation -> {
                    actionConfirmationText = EchoReplies.locationSaved(r.parsed.item.orEmpty(), r.parsed.location.orEmpty())
                }
                else -> Unit
            }
            record("action", actionConfirmationText ?: "Saved confirmed action")
            onSaved(armed)
        }
        reminderForm?.save(done) ?: locationForm?.save(done)
    }

    /** Undoes an auto-saved reminder by removing it and canceling its scheduled alarm. */
    fun undoSavedReminder() {
        val id = lastCreatedReminderId ?: return
        if (isWorking || actionUndone) return
        operation {
            recall.reminderRepository.delete(id)
            lastCreatedReminderId = null
            lastCreatedReminderIntent = null
            if (lastSavedItemKey == "reminder-$id") lastSavedItemKey = null
            reminderFollowUp.clear()
            actionUndone = true
            actionConfirmationText = "Undone. Reminder removed."
            record("action", "Undid auto-saved reminder")
        }
    }

    /** Undoes an auto-saved note, receipt, warranty, or subscription by moving it to the Bin. */
    fun undoSavedText() {
        val key = lastSavedItemKey ?: return
        if (isWorking || actionUndone) return
        val pending = request as? AskRecallIntent.SaveText
        operation {
            when {
                key.startsWith("memory-") -> key.removePrefix("memory-").toLongOrNull()?.let { recall.memoryRepository.delete(it) }
                key.startsWith("knowledge-") -> key.removePrefix("knowledge-").toLongOrNull()?.let { recall.knowledgeRepository.delete(it) }
                key.startsWith("custom-entry-") -> {
                    val entryId = key.removePrefix("custom-entry-").toLongOrNull()
                    val cardId = pending?.customId
                    if (entryId != null && cardId != null) recall.customLibraryRepository.deleteEntry(cardId, entryId)
                }
            }
            lastSavedItemKey = null
            actionUndone = true
            actionConfirmationText = "Undone. Moved to the Bin."
            record("action", "Undid saved item (moved to Bin)")
        }
    }

    /**
     * Edits the pending reminder's date and time in place (tapping them on the Reminder Preview card), instead of
     * opening the full reminder page. Updates the form that will be saved and the preview, and re-checks the time.
     */
    fun editReminderSchedule(date: java.time.LocalDate, time: java.time.LocalTime) {
        val current = request as? AskRecallIntent.CreateReminder ?: return
        val form = reminderForm ?: return
        if (isWorking) return
        form.editDetails(); form.onDatePicked(date); form.onTimePicked(time)
        val local = date.atTime(time)
        val offsets = java.time.ZoneId.systemDefault().rules.getValidOffsets(local)
        val millis = if (offsets.size == 1) local.toInstant(offsets.single()).toEpochMilli() else null
        val problem = when {
            millis == null -> "The clock changes at that time. Choose a different time."
            millis <= System.currentTimeMillis() -> "That time has already passed. Choose a future date and time."
            else -> null
        }
        val updated = current.copy(parsed = current.parsed.copy(
            date = date, time = time, scheduledAt = millis.takeIf { problem == null }, problem = problem, explanation = null,
            missingDate = false, missingTime = false, dateSpecified = true, timeSpecified = true,
        ))
        request = updated
        reminderFollowUp.begin(updated) // later chat corrections build on the edited reminder
        lastCreatedReminderIntent = updated
        if (actionSaved && lastCreatedReminderId != null && millis != null && problem == null) {
            val id = lastCreatedReminderId!!
            viewModelScope.launch {
                runCatching {
                    val existing = recall.reminderRepository.get(id)
                    if (existing != null) {
                        recall.reminderRepository.update(id, updated.parsed.title, existing.note, millis, true, updated.parsed.repeat, existing.highPriority)
                        actionConfirmationText = EchoReplies.reminderCreated(updated.parsed.title, date, time)
                    }
                }
            }
        }
        status = null
    }
    /** The form behind the pending reminder / location, so the chat can edit it in a popup instead of a new page. */
    val reminderEditor: ReminderFormViewModel? get() = reminderForm
    val locationEditor: ThingFormViewModel? get() = locationForm

    /** Renames the pending reminder from the preview card. */
    fun editReminderTitle(title: String) {
        val current = request as? AskRecallIntent.CreateReminder ?: return
        val form = reminderForm ?: return
        if (isWorking || title.isBlank()) return
        form.title = title.trim()
        val updated = current.copy(parsed = current.parsed.copy(title = title.trim()))
        request = updated; reminderFollowUp.begin(updated); lastCreatedReminderIntent = updated; status = null
        if (actionSaved && lastCreatedReminderId != null) {
            val id = lastCreatedReminderId!!
            viewModelScope.launch {
                runCatching {
                    val existing = recall.reminderRepository.get(id)
                    if (existing != null) {
                        recall.reminderRepository.update(id, title.trim(), existing.note, existing.scheduledAt, existing.enabled, updated.parsed.repeat, existing.highPriority)
                        actionConfirmationText = EchoReplies.reminderCreated(title.trim(), updated.parsed.date, updated.parsed.time)
                    }
                }
            }
        }
    }

    /** Turns the priority (full-screen alarm) notification on or off for the pending reminder. */
    fun editReminderPriority(on: Boolean) {
        val form = reminderForm ?: return
        if (isWorking) return
        form.highPriority = on
        status = null
        if (actionSaved && lastCreatedReminderId != null) {
            val id = lastCreatedReminderId!!
            viewModelScope.launch {
                runCatching {
                    val existing = recall.reminderRepository.get(id)
                    if (existing != null) {
                        val rep = com.recall.app.reminders.ReminderRepeat.fromStored(existing.repeatRule)
                        recall.reminderRepository.update(id, existing.title, existing.note, existing.scheduledAt, existing.enabled, rep, on)
                    }
                }
            }
        }
    }

    /** Chooses how often the pending reminder repeats (null = once). */
    fun editReminderRepeat(repeat: com.recall.app.reminders.ReminderRepeat?) {
        val current = request as? AskRecallIntent.CreateReminder ?: return
        val form = reminderForm ?: return
        if (isWorking) return
        form.onRepeatPicked(repeat)
        val updated = current.copy(parsed = current.parsed.copy(repeat = repeat))
        request = updated; reminderFollowUp.begin(updated); lastCreatedReminderIntent = updated; status = null
        if (actionSaved && lastCreatedReminderId != null) {
            val id = lastCreatedReminderId!!
            viewModelScope.launch {
                runCatching {
                    val existing = recall.reminderRepository.get(id)
                    if (existing != null) {
                        recall.reminderRepository.update(id, existing.title, existing.note, existing.scheduledAt, existing.enabled, repeat, existing.highPriority)
                    }
                }
            }
        }
    }

    /** After the Edit details popup closes: show what the form now holds. */
    fun syncReminderFromForm() {
        val current = request as? AskRecallIntent.CreateReminder ?: return
        val form = reminderForm ?: return
        val date = form.date; val time = form.time
        var millis: Long? = null
        var problem: String? = null
        if (date != null && time != null) {
            val offsets = java.time.ZoneId.systemDefault().rules.getValidOffsets(date.atTime(time))
            millis = if (offsets.size == 1) date.atTime(time).toInstant(offsets.single()).toEpochMilli() else null
            problem = when {
                millis == null -> "The clock changes at that time. Choose a different time."
                millis <= System.currentTimeMillis() -> "That time has already passed. Choose a future date and time."
                else -> null
            }
        }
        val updated = current.copy(parsed = current.parsed.copy(
            title = form.title.trim(), date = date, time = time, scheduledAt = millis.takeIf { problem == null },
            problem = problem, explanation = null, missingDate = date == null, missingTime = time == null,
            dateSpecified = date != null, timeSpecified = time != null, repeat = form.repeat,
        ))
        request = updated; reminderFollowUp.begin(updated); lastCreatedReminderIntent = updated; status = null
        if (actionSaved) {
            actionConfirmationText = EchoReplies.reminderCreated(updated.parsed.title, date, time)
        }
    }

    /** After the Where I Put It popup closes: show the item and place the form now holds. */
    fun syncLocationFromForm() {
        val current = request as? AskRecallIntent.SaveLocation ?: return
        val form = locationForm ?: return
        if (actionSaved) return
        request = current.copy(parsed = current.parsed.copy(
            item = form.name.trim().ifBlank { null }, location = form.location.trim().ifBlank { null },
        ))
    }

    fun markActionSaved() {
        actionSaved = true
        when (val r = request) {
            is AskRecallIntent.CreateReminder -> {
                reminderFollowUp.begin(r)
                actionConfirmationText = EchoReplies.reminderCreated(r.parsed.title, r.parsed.date, r.parsed.time)
            }
            is AskRecallIntent.SaveLocation -> {
                actionConfirmationText = EchoReplies.locationSaved(r.parsed.item.orEmpty(), r.parsed.location.orEmpty())
            }
            else -> Unit
        }
        record("action", actionConfirmationText ?: "Saved confirmed action")
    }
    fun keepLocationWithoutReminder() {
        if (isWorking || !locationPartlySaved) return
        locationForm?.onReminderInputChanged("")
        locationForm?.save {
            actionSaved = true
            val r = request as? AskRecallIntent.SaveLocation
            actionConfirmationText = EchoReplies.locationSaved(r?.parsed?.item.orEmpty(), r?.parsed?.location.orEmpty())
            record("action", "Location kept without a reminder")
        }
    }

    private fun discard(vararg files: AskAttachment?) {
        val paths = files.mapNotNull { it?.stagedPath }.distinct()
        recall.appScope.launch { paths.forEach(staging::delete) }
    }
    fun clear() { if (!isWorking) {
        attachmentGeneration++; discard(attachment, submittedAttachment)
        request = null; question = ""; status = null; attachment = null; submittedAttachment = null
        savedAttachment = null; extractedImageText = null; recentExtractedTextContext = null
        recentSearch = null; lastSearchResults = emptyList(); lastOpenedResultKey = null; lastSavedItemKey = null
        lastCreatedReminderId = null; lastCreatedReminderIntent = null; lastSavedMemoryId = null; lastSavedMemoryTitle = null; lastShownReminderId = null
        pendingNoteCategory = null; pendingNoteCustomId = null
        itemDisambiguationChips = emptyList()
        extractionMessage = null; draft = ""; originalUserMessages = emptyList(); nextOriginalMessageId = 0L
        textSaved = false; actionUndone = false; echoMemorySaved = false; echoMemoryDismissed = false; activeTurnStartedAt = null; turnId++; resetAction(); reminderFollowUp.clear()
        activeQuestionTag = null; clearCardTag(); fileQuestionAnswer = null; indexedFileResults = emptyList()
    } }

    fun dismissEchoMemory() { echoMemoryDismissed = true }

    fun saveEchoMemory(text: String) {
        operation {
            when (val result = recall.echoMemoryStore.save(text)) {
                is com.recall.app.data.EchoMemoryWriteResult.Saved -> {
                    echoMemorySaved = true
                    status = if (result.updated) "Updated in Echo memory on this device." else "Saved in Echo memory on this device."
                }
                is com.recall.app.data.EchoMemoryWriteResult.Rejected -> status = when (result.reason) {
                    com.recall.app.data.EchoMemoryRejection.Empty -> "Add a short preference before saving."
                    com.recall.app.data.EchoMemoryRejection.TooLong -> "Echo memories are limited to 240 characters."
                    com.recall.app.data.EchoMemoryRejection.Sensitive -> "Echo won't store passwords, codes, keys, or other secrets as memory."
                    com.recall.app.data.EchoMemoryRejection.Full -> "Echo memory is full. Remove a memory before adding another."
                    com.recall.app.data.EchoMemoryRejection.Storage -> "Couldn't save that memory on this device."
                }
            }
        }
    }

    fun forgetEchoMemory(id: String) {
        operation { status = if (recall.echoMemoryStore.delete(id)) "Forgotten on this device." else "Couldn't remove that memory." }
    }

    fun clearEchoMemories() {
        operation { status = if (recall.echoMemoryStore.clear()) "Echo memories cleared from this device." else "Couldn't clear Echo memories." }
    }

    fun submit(raw: String, withAttachment: Boolean = true): Boolean {
        val pending = if (!withAttachment) null else attachment ?: submittedAttachment.takeIf { request is AskRecallIntent.SaveAttachment && AskRecallIntentRouter.isAttachmentFollowUp(raw) }
        if (isWorking || (raw.isBlank() && pending == null) || (pending != null && pending.stagedPath == null)) return false
        val preliminary = if (pending == null) AskRecallIntentRouter.route(raw, content.value.cards) else null
        addModeHint = null
        val contextualExtractedNote = com.recall.app.ask.AskRecallContext.extractedTextNote(raw, recentExtractedTextContext ?: extractedImageText)
        if (!content.value.loaded && reminderFollowUp.pending == null && pendingNoteCategory == null && preliminary !is AskRecallIntent.Conversation &&
            preliminary != AskRecallIntent.Password && preliminary != AskRecallIntent.ExtractImageText && !isEchoMemoryIntent(preliminary) && contextualExtractedNote == null) {
            status = "Your Library is still loading. Please try again in a moment."; return false
        }
        if (pending != null && pending.stagedPath?.let(staging::file)?.isFile != true) {
            status = "This attachment is no longer available. Remove it and choose the file again."
            return false
        }
        if (pending == null && locationPartlySaved && raw.trim().startsWith("remind me", ignoreCase = true)) {
            preserveCurrentQuestion()
            locationForm?.onReminderInputChanged(raw)
            val current = request as? AskRecallIntent.SaveLocation
            if (current != null) request = current.copy(parsed = current.parsed.copy(reminderText = raw, reminder = locationForm?.reminder))
            question = raw; status = null; activeTurnStartedAt = nextTurnTimestamp(); turnId++
            request?.let(::recordRequest)
            return true
        }
        preserveCurrentQuestion()
        activeTurnStartedAt = nextTurnTimestamp()
        turnId++; resetAction()
        if (pending != null) {
            activeTurnAttachmentName = pending.name
            activeTurnAttachmentUri = pending.uri.toString()
            reminderFollowUp.clear(); pendingNoteCategory = null; pendingNoteCustomId = null
            val extractText = request == AskRecallIntent.ExtractImageText || AskRecallIntentRouter.isTextExtractionRequest(raw)
            if (submittedAttachment?.id != pending.id) discard(submittedAttachment)
            submittedAttachment = pending; attachment = null; savedAttachment = null
            question = raw; request = null; textSaved = false
            extractedImageText = null; extractionMessage = null
            if (extractText) {
                question = raw.ifBlank { "Extract text from this image" }
                if (pending.mime?.startsWith("image/") != true) {
                    extractionMessage = "Text extraction supports image files. Choose or attach an image to continue."
                    request = AskRecallIntent.ExtractImageText
                    recordRequest(AskRecallIntent.ExtractImageText)
                    return true
                }
                operation {
                    try {
                        val path = pending.stagedPath ?: error("Image attachment is unavailable")
                        extractedImageText = withContext(Dispatchers.IO) {
                            OcrEngine(getApplication()).readFileStrict(staging.file(path))
                        }.takeIf { it.isNotBlank() }
                        recentExtractedTextContext = extractedImageText
                        if (extractedImageText == null) extractionMessage = "No readable text was detected in this image."
                    } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                        extractionMessage = "Text extraction took too long. Try a smaller or clearer image."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        extractionMessage = "Couldn't read this image. Try another image."
                    }
                    request = AskRecallIntent.ExtractImageText
                    recordRequest(AskRecallIntent.ExtractImageText)
                }
                return true
            }
            operation {
                val explicit = AskRecallIntentRouter.route(raw, content.value.cards, attachment = AttachmentContext(pending.name, pending.mime))
                val destinationKnown = (explicit as? AskRecallIntent.SaveAttachment)?.description?.startsWith("Ready for ") == true || explicit == AskRecallIntent.Password
                val recognized = if (!destinationKnown && pending.mime?.startsWith("image/") == true) withContext(Dispatchers.IO) {
                    try { OcrEngine(getApplication()).read(pending.uri) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { "" } // OCR is optional; the user can always choose a destination.
                } else ""
                val targetIntent = AskRecallIntentRouter.route(raw, content.value.cards,
                    attachment = AttachmentContext(pending.name, pending.mime, recognized))
                if (targetIntent == AskRecallIntent.Password) {
                    question = "Open Passwords"; discard(submittedAttachment); submittedAttachment = null
                }
                request = targetIntent
                recordRequest(targetIntent)
                if (targetIntent is AskRecallIntent.FollowUp) {
                    handleFollowUp(targetIntent)
                }
            }
            return true
        }
        discard(submittedAttachment); submittedAttachment = null; savedAttachment = null
        if (pending == null) { activeTurnAttachmentUri = null; activeTurnAttachmentName = null }
        var processedText = raw.trim()
        if (processedText.contains("@")) {
            // "@Sticky Notes hello" (two-word card) and "@Notes hello" (one word followed by the text) both work.
            val atMatch = Regex("@([A-Za-z0-9_]+)(?: ([A-Za-z0-9_]+))?").find(processedText)
            if (atMatch != null) {
                val first = atMatch.groupValues[1]
                val second = atMatch.groupValues[2]
                val categories = listOf("Sticky Notes", "Sticky Note", "Reminders", "Reminder", "Notes", "Where I Put It", "Things", "Screen Snap", "Quick Snap", "Snap Text", "Screenshots", "Your Cards", "Smart Notes", "Subscriptions", "Warranties", "Receipts", "Files")
                fun lookup(candidate: String): String? = categories.firstOrNull { it.equals(candidate, ignoreCase = true) }
                    ?: content.value.cards.firstOrNull { it.name.equals(candidate, ignoreCase = true) }?.name
                val twoWords = if (second.isNotEmpty()) "$first $second" else null
                val matchedText = if (twoWords != null && lookup(twoWords) != null) twoWords else first
                val knownCategory = lookup(matchedText)
                if (knownCategory != null) {
                    val customId = content.value.cards.firstOrNull { it.name.equals(knownCategory, ignoreCase = true) }?.id
                    setCardTag(knownCategory, customId)
                    processedText = processedText.replace("@$matchedText", "").trim()
                }
            }
        }
        val input = processedText.ifBlank { raw.trim() }
        val priorExtractedTextContext = recentExtractedTextContext ?: extractedImageText
        extractedImageText = null; extractionMessage = null
        val previous = request
        val searchContext = (previous as? AskRecallIntent.Search) ?: recentSearch

        // If the previous turn was an empty "Add a note" clarifying question, treat a plain reply as the note body.
        val waitingNoteCategory = pendingNoteCategory
        val waitingNoteCustomId = pendingNoteCustomId
        pendingNoteCategory = null; pendingNoteCustomId = null
        if (waitingNoteCategory != null && !Regex("^(?:cancel|never\\s*mind|stop|show|open|find|search|remind me|don't let me forget|alert me)\\b", RegexOption.IGNORE_CASE).containsMatchIn(input)) {
            val saveNoteIntent = AskRecallIntent.SaveText(input, waitingNoteCategory, waitingNoteCustomId)
            question = raw
            request = saveNoteIntent
            recordRequest(saveNoteIntent)
            autoSaveTextIfComplete(saveNoteIntent)
            return true
        }

        val followUpIndex = AskRecallIntentRouter.resultIndex(input)
        val isDeleteRef = AskRecallContext.isDeleteReference(input)
        val isEditRef = AskRecallContext.isEditReference(input)
        if (followUpIndex != null || isDeleteRef || isEditRef) reminderFollowUp.clear()

        // Allow "make it 8 instead" even right after a reminder was auto-created in the previous turn.
        if (reminderFollowUp.pending == null && lastCreatedReminderIntent != null && previous is AskRecallIntent.CreateReminder && !isDeleteRef && !isEditRef && followUpIndex == null) {
            reminderFollowUp.begin(lastCreatedReminderIntent!!)
        }

        val reminderOutcome = if (followUpIndex == null && !isDeleteRef && !isEditRef) reminderFollowUp.resolve(input) else ReminderFollowUpOutcome.None
        var intent = when (reminderOutcome) {
            is ReminderFollowUpOutcome.Updated -> reminderOutcome.intent
            is ReminderFollowUpOutcome.Clarification -> AskRecallIntent.Unknown(reminderOutcome.prompt)
            ReminderFollowUpOutcome.Cancelled -> AskRecallIntent.Conversation("Okay, reminder cancelled.")
            ReminderFollowUpOutcome.Replaced, ReminderFollowUpOutcome.None -> if (followUpIndex != null) {
                val priorResults = if (lastSearchResults.isNotEmpty()) lastSearchResults
                    else searchContext?.let { AskRecallSearch.match(it, content.value.documents) }.orEmpty()
                val unlockedResults = priorResults.filter { r -> r.lockKeys.none(locks.value::contains) }
                unlockedResults.getOrNull(followUpIndex)?.let { AskRecallIntent.OpenResult(it.key) }
                    ?: AskRecallIntent.Unknown("I don't have that recent result. Search first or choose a result above.")
            } else if (reminderFollowUp.pending == null) {
                val contextualResultTitle = contextResultTitle(previous, searchContext)
                com.recall.app.ask.AskRecallContext.extractedTextNote(input, priorExtractedTextContext)
                    ?: com.recall.app.ask.AskRecallContext.screenshotSearch(input, searchContext)
                    ?: com.recall.app.ask.AskRecallContext.isSingleResultReference(input).let { isReference ->
                        if (!isReference) null else {
                            val opened = contextResult(previous)
                            val matches = searchContext?.let { AskRecallSearch.match(it, content.value.documents).filter { result -> result.lockKeys.none(locks.value::contains) }.take(2) }.orEmpty()
                            when {
                                opened != null -> AskRecallIntent.OpenResult(opened.key)
                                matches.size == 1 -> AskRecallIntent.OpenResult(matches.single().key)
                                matches.size > 1 -> AskRecallIntent.Unknown("Which result should I open? Try “open the first one” or “show the second one”.")
                                else -> AskRecallIntent.Unknown("I don't have a recent result to open. Search first, then refer to it.")
                            }
                        }
                    }
                    ?: com.recall.app.ask.AskRecallContext.reminderAboutReference(input, contextualResultTitle)
                    ?: AskRecallIntentRouter.route(input, content.value.cards)
            } else AskRecallIntentRouter.route(input, content.value.cards)
        }
        recentExtractedTextContext = null
        if (previous is AskRecallIntent.SaveLocation && (previous.parsed.missingItem xor previous.parsed.missingLocation) &&
            intent is AskRecallIntent.Search && input.length < 80 && !Regex("^(find|show|where|open|search)\\b", RegexOption.IGNORE_CASE).containsMatchIn(input)) {
            val p = previous.parsed
            val item = if (p.missingItem) input else p.item
            val location = if (p.missingLocation) input.replace(Regex("^(?:in|inside|on|at)\\s+", RegexOption.IGNORE_CASE), "") else p.location
            val day = if (p.storedOn == java.time.LocalDate.now().minusDays(1)) "yesterday" else "today"
            // Only today's/yesterday's supported statement can be completed in chat; preserve its reminder.
            if (p.problem == null && p.storedOn in listOf(java.time.LocalDate.now(), java.time.LocalDate.now().minusDays(1))) {
                val statement = "I put $item in $location $day${p.storedTimeText?.let { " at $it" }.orEmpty()}${p.reminderText?.let { ", $it" }.orEmpty()}"
                intent = AskRecallIntentRouter.route(statement, content.value.cards)
            }
        }
        // Handled intents.
        var modeHandled = false
        // Password requests are never mirrored into assistant history, even if a user pasted a secret.
        question = when {
            intent == AskRecallIntent.Password -> "Open Passwords"
            intent is AskRecallIntent.RememberPreference -> "Remember a preference"
            intent == AskRecallIntent.ListEchoMemories -> "View Echo memories"
            intent is AskRecallIntent.ForgetEchoMemory -> "Forget an Echo memory"
            intent == AskRecallIntent.ClearEchoMemories -> "Clear Echo memories"
            reminderOutcome == ReminderFollowUpOutcome.Cancelled -> "Cancel reminder"
            else -> raw
        }
        activeQuestionTag = taggedCard
        if (taggedCard != null && !modeHandled) {
            val targetCat = if (taggedCustomCardId == null) AskRecallSearch.normalizedCategory(taggedCard!!) else null
            if (intent is AskRecallIntent.Search) {
                intent = intent.copy(category = targetCat, cardId = taggedCustomCardId)
            } else if (intent is AskRecallIntent.Unknown || intent is AskRecallIntent.Conversation || intent is AskRecallIntent.OpenCategory) {
                val words = input.split(Regex("[\\s,?.!]+")).filter { it.isNotBlank() && !it.startsWith("@") }
                if (words.isNotEmpty()) {
                    intent = AskRecallIntent.Search(terms = words, category = targetCat, cardId = taggedCustomCardId)
                }
            }
        }
        request = intent; status = null; textSaved = false; echoMemorySaved = false; echoMemoryDismissed = false
        // Auto-tag card based on intent so user sees active scope and can tap (x) to remove it
        when {
            intent is AskRecallIntent.SaveText && (intent.category.equals("Notes", ignoreCase = true) || intent.category.equals("Sticky Notes", ignoreCase = true)) -> setCardTag("Sticky Notes")
            intent is AskRecallIntent.FollowUp && (intent.kind == FollowUpKind.AttachToLastNote || intent.kind == FollowUpKind.AppendToLastNote) -> setCardTag("Sticky Notes")
            intent is AskRecallIntent.CreateReminder || intent is AskRecallIntent.ReminderAction || intent is AskRecallIntent.ListActiveReminders -> setCardTag("Reminders")
            intent is AskRecallIntent.SaveLocation -> setCardTag("Where I Put It")
            intent is AskRecallIntent.SaveText && intent.customId != null -> {
                val card = content.value.cards.firstOrNull { it.id == intent.customId }
                if (card != null) setCardTag(card.name, card.id)
            }
            intent is AskRecallIntent.SaveText -> setCardTag(intent.category)
            intent is AskRecallIntent.Search -> {
                val cat = intent.category
                if (cat != null) setCardTag(AskRecallSearch.label(cat))
            }
        }
        if (intent is AskRecallIntent.Search) {
            recentSearch = intent
            lastOpenedResultKey = null
            searchIndexedFiles(intent)
            lastSearchResults = results(content.value)
            searchHeaderText = EchoReplies.searchHeader(lastSearchResults.size, intent.terms.joinToString(" ").ifBlank { "this request" })
        }
        if (intent is AskRecallIntent.OpenResult) lastOpenedResultKey = intent.key
        if (intent is AskRecallIntent.CreateReminder) reminderFollowUp.begin(intent)
        recordRequest(intent)
        when(intent) {
            is AskRecallIntent.CreateReminder -> {
                val existingIdToUpdate = lastCreatedReminderId.takeIf { reminderOutcome is ReminderFollowUpOutcome.Updated && previous is AskRecallIntent.CreateReminder }
                if (existingIdToUpdate == null) lastCreatedReminderId = null
                reminderForm = actionModels[ReminderFormViewModel::class.java].also { it.load(null, intent.input) }
                autoSaveReminderIfComplete(intent, existingIdToUpdate)
            }
            is AskRecallIntent.SaveLocation -> {
                locationForm = actionModels[ThingFormViewModel::class.java].also { it.load(null, intent.input) }
                autoSaveLocationIfComplete(intent)
            }
            is AskRecallIntent.SaveText -> {
                if (intent.text.isBlank()) {
                    pendingNoteCategory = intent.category
                    pendingNoteCustomId = intent.customId
                } else {
                    autoSaveTextIfComplete(intent)
                }
            }
            is AskRecallIntent.Insight -> resolveInsight(intent.query)
            AskRecallIntent.ListActiveReminders -> resolveInsight(InsightQuery(InsightKind.Reminders))
            is AskRecallIntent.ReminderAction -> resolveReminderAction(intent.request)
            is AskRecallIntent.ItemAction -> resolveItemAction(intent)
            is AskRecallIntent.InAppSetting -> handleInAppSetting(intent)
            is AskRecallIntent.InAppUtility -> handleInAppUtility(intent)
            is AskRecallIntent.FollowUp -> handleFollowUp(intent)
            is AskRecallIntent.FileQuestion -> resolveFileQuestion(intent)
            is AskRecallIntent.MathResult -> actionConfirmationText = "${intent.expression} = ${intent.result}"
            is AskRecallIntent.CreateWarranty -> resolveCreateWarranty(intent)
            is AskRecallIntent.CreateSubscription -> resolveCreateSubscription(intent)
            is AskRecallIntent.BulkAction -> resolveBulkAction(intent)
            is AskRecallIntent.LinkQuery -> resolveLinkQuery(intent)
            is AskRecallIntent.ShareItem -> resolveShareItem(intent)
            else -> Unit
        }
        return true
    }

    /**
     * When all reminder details (title, date, time, valid future timestamp) are present, executes the reminder creation
     * (or updates the just-created reminder on a follow-up like "make it 8 instead") and confirms in one short line.
     */
    private fun autoSaveReminderIfComplete(intent: AskRecallIntent.CreateReminder, updateReminderId: Long? = null) {
        val p = intent.parsed
        val scheduledAt = p.scheduledAt ?: return
        if (p.title.isBlank() || p.missingDate || p.missingTime || p.problem != null) return
        val turn = turnId
        val ts = activeTurnStartedAt ?: System.currentTimeMillis()
        viewModelScope.launch {
            try {
                if (updateReminderId != null && recall.reminderRepository.get(updateReminderId) != null) {
                    val old = recall.reminderRepository.get(updateReminderId)!!
                    recall.reminderRepository.update(updateReminderId, p.title.trim(), old.note, scheduledAt, true, p.repeat, old.highPriority)
                    if (turn == turnId) {
                        lastCreatedReminderId = updateReminderId
                        lastCreatedReminderIntent = intent
                        lastSavedItemKey = "reminder-$updateReminderId"
                        actionSaved = true
                        actionConfirmationText = EchoReplies.reminderCreated(p.title, p.date, p.time)
                    }
                } else {
                    val createdId = recall.reminderRepository.create(
                        title = p.title.trim(),
                        note = p.note?.trim()?.ifBlank { null },
                        scheduledAt = scheduledAt,
                        enabled = true,
                        repeat = p.repeat,
                        highPriority = false,
                    )
                    if (turn == turnId) {
                        lastCreatedReminderId = createdId
                        lastCreatedReminderIntent = intent
                        lastSavedItemKey = "reminder-$createdId"
                        actionSaved = true
                        actionConfirmationText = EchoReplies.reminderCreated(p.title, p.date, p.time)
                        record(
                            role = "recall",
                            text = actionConfirmationText.orEmpty(),
                            timestamp = ts + 1,
                            cardType = "reminder",
                            cardTitle = p.title,
                            cardDetail = listOfNotNull(p.date?.toString(), p.time?.toString()).joinToString(" · "),
                            cardAction = "Open Reminders",
                            cardTarget = "Reminders"
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep preview card available for manual save if automatic write failed.
            }
        }
    }

    /** Automatically saves a complete Where I Put It location statement and confirms in one short line. */
    private fun autoSaveLocationIfComplete(intent: AskRecallIntent.SaveLocation) {
        val p = intent.parsed
        if (p.missingItem || p.missingLocation || p.problem != null) return
        if (p.reminder != null && (p.reminder.scheduledAt == null || p.reminder.problem != null)) return
        if ("category-Things" in locks.value) return
        locationForm?.save { _ ->
            actionSaved = true
            actionConfirmationText = EchoReplies.locationSaved(p.item.orEmpty(), p.location.orEmpty())
        }
    }

    /**
     * Extracts structured details (title, amount, warranty duration/expiry) and saves a note, receipt, warranty,
     * or subscription right away when unlocked, confirming in one short line.
     */
    private fun autoSaveTextIfComplete(pending: AskRecallIntent.SaveText) {
        if (pending.text.isBlank() || textSaved) return
        val lockKey = if (pending.category == "Smart Notes") com.recall.app.data.SmartNotesRepository.CARD_KEY
            else pending.customId?.let(::customCardKey) ?: "category-${pending.category}"
        if (lockKey in locks.value) return
        val turn = turnId
        val ts = activeTurnStartedAt ?: System.currentTimeMillis()
        viewModelScope.launch {
            try {
                val extracted = EchoDetailExtractor.extract(pending.text)
                val (rawTitle, rawBody) = splitStickyText(pending.text)
                val cleanTitle = extracted.itemName.ifBlank { rawTitle }.ifBlank { pending.category.trimEnd('s') }
                val savedKey: String = when {
                    pending.customId != null -> {
                        val id = recall.customLibraryRepository.saveEntry(pending.customId, null, rawTitle.ifBlank { cleanTitle }, rawBody.orEmpty(), null, false)
                        "custom-entry-$id"
                    }
                    pending.category == "Smart Notes" -> {
                        val body = rawBody.orEmpty()
                        val id = recall.smartNotesRepository.saveNote(
                            com.recall.app.data.local.SmartNoteEntity(title = rawTitle.ifBlank { cleanTitle }, content = body),
                            body,
                        )
                        "smart-note-$id"
                    }
                    pending.category == "Notes" -> {
                        val id = recall.memoryRepository.create(rawTitle.ifBlank { cleanTitle }, rawBody, null)
                        lastSavedMemoryId = id
                        lastSavedMemoryTitle = rawTitle.ifBlank { cleanTitle }
                        "memory-$id"
                    }
                    pending.category == "Subscriptions" -> {
                        val candidate = com.recall.app.data.SubscriptionParser.parse(pending.text)
                        val effectiveCandidate = if (candidate.name.isNotBlank()) candidate else candidate.copy(
                            name = cleanTitle,
                            amount = candidate.amount ?: extracted.amount,
                        )
                        val id = recall.knowledgeRepository.saveSubscription(effectiveCandidate)
                        "knowledge-$id"
                    }
                    pending.category == "Receipts" -> {
                        val id = recall.knowledgeRepository.add(
                            type = KnowledgeType.RECEIPT,
                            title = cleanTitle,
                            note = pending.text,
                            amount = extracted.amount,
                        )
                        if (recall.profilePreferences.proactiveWarrantyPrompt.value && EchoInAppActions.isWarrantyEligible(cleanTitle, pending.text)) {
                            proactiveWarrantyForReceipt = com.recall.app.data.WarrantyMeta.Prefill(name = cleanTitle, purchaseDate = java.time.LocalDate.now())
                        }
                        "knowledge-$id"
                    }
                    pending.category == "Warranties" -> {
                        val expiresMillis = extracted.date?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                        val id = recall.knowledgeRepository.add(
                            type = KnowledgeType.WARRANTY,
                            title = cleanTitle,
                            note = pending.text,
                            amount = extracted.amount,
                            expiresAt = expiresMillis,
                        )
                        "knowledge-$id"
                    }
                    else -> {
                        val id = recall.knowledgeRepository.add(KnowledgeType.RECEIPT, cleanTitle, note = pending.text, amount = extracted.amount)
                        "knowledge-$id"
                    }
                }
                if (turn == turnId) {
                    lastSavedItemKey = savedKey
                    textSaved = true
                    val savedTitle = if (pending.category == "Notes") rawTitle.ifBlank { cleanTitle } else cleanTitle
                    actionConfirmationText = EchoReplies.noteSaved(
                        title = savedTitle,
                        category = pending.category,
                        amountText = extracted.formattedAmount,
                    )
                    status = null
                    record(
                        role = "recall",
                        text = actionConfirmationText.orEmpty(),
                        timestamp = ts + 1,
                        cardType = "note_saved",
                        cardTitle = savedTitle,
                        cardAction = "Open ${pending.category}",
                        cardTarget = pending.category
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Leave manual confirmation card active if automatic save fails.
            }
        }
    }

    /** Resolves a safe delete or edit request against recent session context or unlocked Library items. */
    private fun resolveItemAction(action: AskRecallIntent.ItemAction) {
        val turn = turnId
        val ts = activeTurnStartedAt ?: System.currentTimeMillis()
        viewModelScope.launch {
            val unlockedDocs = content.value.documents.filter { it.lockKeys.none(locks.value::contains) }
            // Check if "delete that" refers to a just-created reminder in this session
            if (action.kind == ItemActionKind.Delete && action.query == null && action.resultIndex == null && lastCreatedReminderId != null && lastSavedItemKey == "reminder-$lastCreatedReminderId") {
                val r = recall.reminderRepository.get(lastCreatedReminderId!!)
                if (r != null && turn == turnId) {
                    request = AskRecallIntent.ReminderAction(ReminderActionRequest(ReminderActionKind.Delete, r.title))
                    reminderChange = PendingReminderChange(r.id, r.title, ReminderActionKind.Delete, r.scheduledAt, null)
                    return@launch
                }
            }
            val resolution = AskRecallContext.resolveItemTarget(
                action = action,
                lastTargetKey = lastOpenedResultKey ?: lastSavedItemKey,
                lastSearchResults = lastSearchResults.filter { it.lockKeys.none(locks.value::contains) },
                unlockedDocs = unlockedDocs,
            )
            if (turn != turnId) return@launch
            when (resolution) {
                is ContextualItemResolution.MissingContext -> itemDeleteMessage = resolution.message
                is ContextualItemResolution.Ambiguous -> {
                    itemDeleteMessage = resolution.message
                    itemDisambiguationChips = if (resolution.candidates.isNotEmpty()) {
                        resolution.candidates.map { cand ->
                            EchoQuickChip(
                                label = cand.title.take(24),
                                command = "${action.kind.name.lowercase()} ${cand.title}"
                            )
                        } + EchoQuickChip("None of these", "cancel")
                    } else emptyList()
                }
                is ContextualItemResolution.TargetFound -> {
                    val candidate = resolution.item
                    if (action.kind == ItemActionKind.Edit) {
                        lastOpenedResultKey = candidate.key
                        request = AskRecallIntent.OpenResult(candidate.key)
                    } else {
                        pendingItemDelete = candidate
                    }
                }
            }
        }
    }

    /** Executes the confirmed deletion (moving the item to Bin or deleting the reminder). */
    fun confirmItemDelete() {
        val target = pendingItemDelete ?: return
        if (target.lockKeys.any { it in locks.value }) {
            pendingItemDelete = null
            itemDeleteMessage = "That item is locked. Unlock it in Library first."
            return
        }
        operation {
            val key = target.key
            when {
                key.startsWith("memory-") -> key.removePrefix("memory-").toLongOrNull()?.let { recall.memoryRepository.delete(it) }
                key.startsWith("thing-") -> key.removePrefix("thing-").toLongOrNull()?.let { recall.thingRepository.delete(it) }
                key.startsWith("knowledge-") -> key.removePrefix("knowledge-").toLongOrNull()?.let { recall.knowledgeRepository.delete(it) }
                key.startsWith("file-") -> key.removePrefix("file-").toLongOrNull()?.let { recall.fileRepository.delete(it) }
                key.startsWith("reminder-") -> key.removePrefix("reminder-").toLongOrNull()?.let { recall.reminderRepository.delete(it) }
                key.startsWith("smart-note-") -> key.removePrefix("smart-note-").toLongOrNull()?.let { recall.smartNotesRepository.deleteNote(it) }
                key.startsWith("custom-entry-") -> {
                    val entryId = key.removePrefix("custom-entry-").toLongOrNull()
                    val cardId = target.cardId
                    if (entryId != null && cardId != null) recall.customLibraryRepository.deleteEntry(cardId, entryId)
                }
            }
            if (lastSavedItemKey == key) lastSavedItemKey = null
            if (lastOpenedResultKey == key) lastOpenedResultKey = null
            pendingItemDelete = null
            itemDeleteMessage = EchoReplies.itemDeleted(target.title)
            record("action", "Removed item after confirmation")
        }
    }

    fun cancelItemDelete() {
        if (isWorking) return
        pendingItemDelete = null
        itemDisambiguationChips = emptyList()
        itemDeleteMessage = "Okay, I kept it as is."
    }

    private fun handleInAppSetting(intent: AskRecallIntent.InAppSetting) {
        val current = when (intent.kind) {
            InAppSettingKind.QuickAccess -> com.recall.app.floating.CasperPreferences(recall).isEnabled()
            InAppSettingKind.FloatingBubble -> !com.recall.app.floating.CasperPreferences(recall).isHideBubble()
            InAppSettingKind.ClearChatOnClose -> recall.profilePreferences.clearEchoOnClose.value
            InAppSettingKind.DarkTheme -> true
            InAppSettingKind.Biometrics -> recall.appLockPreferences.enabled.value
        }
        val target = intent.targetState
        if (target != null) {
            toggleInAppSetting(intent.kind, target)
            actionConfirmationText = if (target) "${intent.kind.label} is now ON." else "${intent.kind.label} is now OFF."
        } else {
            inAppSettingState = current
        }
    }

    fun toggleInAppSetting(kind: InAppSettingKind, newState: Boolean) {
        inAppSettingState = newState
        when (kind) {
            InAppSettingKind.QuickAccess -> {
                val prefs = com.recall.app.floating.CasperPreferences(recall)
                prefs.setEnabled(newState)
                if (newState) {
                    com.recall.app.floating.CasperService.start(recall)
                } else {
                    com.recall.app.floating.CasperService.stop(recall)
                }
                actionConfirmationText = if (newState) "Echo Quick Access is now ON." else "Echo Quick Access is now OFF."
            }
            InAppSettingKind.FloatingBubble -> {
                val prefs = com.recall.app.floating.CasperPreferences(recall)
                prefs.setHideBubble(!newState)
                actionConfirmationText = if (newState) "Floating Bubble is now visible." else "Floating Bubble is now hidden."
            }
            InAppSettingKind.ClearChatOnClose -> {
                recall.profilePreferences.setClearEchoOnClose(newState)
                actionConfirmationText = if (newState) "Clear chat on close is now enabled." else "Clear chat on close is now disabled."
            }
            InAppSettingKind.Biometrics -> {
                recall.appLockPreferences.setEnabled(newState)
                actionConfirmationText = if (newState) "Biometric lock is now enabled." else "Biometric lock is now disabled."
            }
            InAppSettingKind.DarkTheme -> {
                actionConfirmationText = if (newState) "Dark mode is active." else "Light mode chosen."
            }
        }
    }

    private fun handleInAppUtility(intent: AskRecallIntent.InAppUtility) {
        when (intent.kind) {
            InAppUtilityKind.ScanDocument -> {
                inAppUtilityMessage = "Scan pages, auto-crop, apply filters, and export PDF."
            }
            InAppUtilityKind.EmptyBin -> {
                inAppUtilityMessage = "Permanently delete all recoverable items in the Bin."
            }
            InAppUtilityKind.CreateBackup -> {
                inAppUtilityMessage = "Export or sync your Recall data and attachments."
            }
            InAppUtilityKind.OpenVault -> {
                inAppUtilityMessage = "View credentials in your protected Password Vault."
            }
        }
    }

    fun emptyBinNow() {
        viewModelScope.launch {
            try {
                val count = recall.binRepository.clearAll()
                inAppUtilityMessage = if (count > 0) "Bin emptied. Permanently deleted $count item(s)." else "The Bin is already empty."
                actionConfirmationText = inAppUtilityMessage
                record(
                    role = "recall",
                    text = inAppUtilityMessage.orEmpty(),
                    timestamp = System.currentTimeMillis(),
                    cardType = "utility",
                    cardTitle = "Empty Bin",
                    cardDetail = inAppUtilityMessage.orEmpty(),
                    cardAction = "Open Bin",
                    cardTarget = "EmptyBin"
                )
            } catch (e: Exception) {
                status = "Failed to empty bin."
            }
        }
    }

    private fun isNoteLocked(note: com.recall.app.data.local.MemoryEntity): Boolean =
        note.locked || "Notes" in locks.value || "category-Notes" in locks.value || "memory-${note.id}" in locks.value

    private suspend fun resolveUnlockedFollowUpNote(): Pair<com.recall.app.data.local.MemoryEntity?, Boolean> {
        val targetId = lastSavedMemoryId
        if (targetId != null) {
            val m = recall.memoryRepository.get(targetId)
            if (m != null) {
                return if (isNoteLocked(m)) null to true else m to false
            }
        }
        val recent = recall.memoryRepository.observeRecent(10).first()
        val firstRecent = recent.firstOrNull() ?: return null to false
        if (isNoteLocked(firstRecent)) return null to true
        return firstRecent to false
    }

    private fun handleFollowUp(intent: AskRecallIntent.FollowUp) {
        val turn = turnId
        val ts = activeTurnStartedAt ?: System.currentTimeMillis()
        viewModelScope.launch {
            when (intent.kind) {
                FollowUpKind.AttachToLastNote -> {
                    val (memory, locked) = resolveUnlockedFollowUpNote()
                    val stagedUri = submittedAttachment?.uri ?: attachment?.uri
                    if (locked) {
                        status = "That note is locked. Unlock it in Library first."
                        return@launch
                    }
                    if (memory == null) {
                        status = "I couldn't find a recent note to attach this photo to."
                        return@launch
                    }
                    if (stagedUri == null) {
                        status = "Please choose or attach an image to add to the note."
                        return@launch
                    }
                    try {
                        val imported = recall.memoryRepository.importImage(stagedUri)
                        if (imported != null) {
                            val currentImages = memory.images()
                            val newImages = (currentImages + imported).distinct().take(15)
                            recall.memoryRepository.update(
                                id = memory.id,
                                title = memory.title,
                                note = memory.note,
                                category = memory.category,
                                images = newImages
                            )
                            if (turn == turnId) {
                                lastSavedMemoryId = memory.id
                                lastSavedMemoryTitle = memory.title
                                lastSavedItemKey = "memory-${memory.id}"
                                actionSaved = true
                                actionConfirmationText = "Attached photo to \"${memory.title.ifBlank { "Sticky Note" }}\"."
                                record(
                                    role = "recall",
                                    text = actionConfirmationText.orEmpty(),
                                    timestamp = ts + 1,
                                    cardType = "photo_attached",
                                    cardTitle = actionConfirmationText.orEmpty(),
                                    cardAction = "Open Notes",
                                    cardTarget = "Notes"
                                )
                                attachment = null
                                submittedAttachment = null
                            }
                        } else {
                            status = "Could not attach the image."
                        }
                    } catch (e: Exception) {
                        status = "Failed to attach image: ${e.message}"
                    }
                }
                FollowUpKind.PinLastItem -> {
                    val (mem, locked) = resolveUnlockedFollowUpNote()
                    if (locked) {
                        status = "That note is locked. Unlock it in Library first."
                        return@launch
                    }
                    val id = mem?.id
                    if (id != null) {
                        recall.memoryRepository.setPinned(id, true)
                        if (turn == turnId) {
                            actionSaved = true
                            actionConfirmationText = "Pinned \"${lastSavedMemoryTitle ?: "Note"}\" to the top."
                            record(
                                role = "recall",
                                text = actionConfirmationText.orEmpty(),
                                timestamp = ts + 1,
                                cardType = "note_saved",
                                cardTitle = actionConfirmationText.orEmpty(),
                                cardAction = "Open Notes",
                                cardTarget = "Notes"
                            )
                        }
                    } else {
                        status = "No recent note found to pin."
                    }
                }
                FollowUpKind.UnpinLastItem -> {
                    val (mem, locked) = resolveUnlockedFollowUpNote()
                    if (locked) {
                        status = "That note is locked. Unlock it in Library first."
                        return@launch
                    }
                    val id = mem?.id
                    if (id != null) {
                        recall.memoryRepository.setPinned(id, false)
                        if (turn == turnId) {
                            actionSaved = true
                            actionConfirmationText = "Unpinned \"${lastSavedMemoryTitle ?: "Note"}\"."
                            record(
                                role = "recall",
                                text = actionConfirmationText.orEmpty(),
                                timestamp = ts + 1,
                                cardType = "note_saved",
                                cardTitle = actionConfirmationText.orEmpty(),
                                cardAction = "Open Notes",
                                cardTarget = "Notes"
                            )
                        }
                    } else {
                        status = "No recent note found to unpin."
                    }
                }
                FollowUpKind.LockLastItem -> {
                    val (mem, locked) = resolveUnlockedFollowUpNote()
                    if (locked) {
                        status = "That note is already locked."
                        return@launch
                    }
                    val id = mem?.id
                    if (id != null) {
                        recall.memoryRepository.setLocked(id, true)
                        if (turn == turnId) {
                            actionSaved = true
                            actionConfirmationText = "Locked \"${lastSavedMemoryTitle ?: "Note"}\"."
                            record(
                                role = "recall",
                                text = actionConfirmationText.orEmpty(),
                                timestamp = ts + 1,
                                cardType = "note_saved",
                                cardTitle = actionConfirmationText.orEmpty(),
                                cardAction = "Open Notes",
                                cardTarget = "Notes"
                            )
                        }
                    } else {
                        status = "No recent note found to lock."
                    }
                }
                FollowUpKind.DeleteLastItem -> {
                    val (mem, locked) = resolveUnlockedFollowUpNote()
                    if (locked) {
                        status = "That note is locked. Unlock it in Library before moving it to the Bin."
                        return@launch
                    }
                    val id = mem?.id
                    if (id != null) {
                        recall.binRepository.moveMemory(id)
                        if (turn == turnId) {
                            actionSaved = true
                            actionConfirmationText = "Moved \"${lastSavedMemoryTitle ?: "Note"}\" to Bin."
                            record(
                                role = "recall",
                                text = actionConfirmationText.orEmpty(),
                                timestamp = ts + 1,
                                cardType = "utility",
                                cardTitle = "Bin",
                                cardDetail = actionConfirmationText.orEmpty(),
                                cardAction = "Open Bin",
                                cardTarget = "EmptyBin"
                            )
                        }
                    } else {
                        status = "No recent note found to delete."
                    }
                }
                FollowUpKind.AppendToLastNote -> {
                    val (mem, locked) = resolveUnlockedFollowUpNote()
                    if (locked) {
                        status = "That note is locked. Unlock it in Library before editing it."
                        return@launch
                    }
                    if (mem != null && !intent.text.isNullOrBlank()) {
                        val isChecklist = mem.note?.contains(Regex("[-*•]\\s*\\[[ xX]\\]")) == true
                        val addition = if (isChecklist) "- [ ] ${intent.text}" else intent.text
                        val updatedNote = if (mem.note.isNullOrBlank()) addition else "${mem.note}\n$addition"
                        recall.memoryRepository.update(
                            id = mem.id,
                            title = mem.title,
                            note = updatedNote,
                            category = mem.category,
                            images = mem.images()
                        )
                        if (turn == turnId) {
                            actionSaved = true
                            actionConfirmationText = "Appended to \"${mem.title}\"."
                            record(
                                role = "recall",
                                text = actionConfirmationText.orEmpty(),
                                timestamp = ts + 1,
                                cardType = "note_saved",
                                cardTitle = actionConfirmationText.orEmpty(),
                                cardAction = "Open Notes",
                                cardTarget = "Notes"
                            )
                        }
                    } else {
                        status = "No recent note found to append to."
                    }
                }
                FollowUpKind.OpenSearchResult -> {
                    val idx = intent.text?.toIntOrNull() ?: 0
                    val doc = lastSearchResults.getOrNull(idx)
                    if (doc != null) {
                        lastOpenedResultKey = doc.key
                        request = AskRecallIntent.OpenResult(doc.key)
                        actionConfirmationText = "Opening “${doc.title}”"
                        record("action", "Opened ${doc.title}")
                    } else {
                        status = "I don't have that recent search result."
                    }
                }
                FollowUpKind.RescheduleLastReminder -> {
                    val remId = lastCreatedReminderId
                    if (remId != null && !intent.text.isNullOrBlank()) {
                        val r = recall.reminderRepository.get(remId)
                        if (r != null) {
                            val parsed = com.recall.app.reminders.ReminderParser.parse("remind me ${intent.text}", java.time.Clock.systemDefaultZone())
                            if (parsed.date != null && parsed.time != null) {
                                val newAt = parsed.date!!.atTime(parsed.time!!).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                                recall.reminderRepository.update(
                                    id = r.id,
                                    title = r.title,
                                    note = r.note,
                                    scheduledAt = newAt,
                                    enabled = true,
                                    repeat = com.recall.app.reminders.ReminderRepeat.fromStored(r.repeatRule),
                                    highPriority = r.highPriority
                                )
                                actionSaved = true
                                actionConfirmationText = "Moved “${r.title}” to ${com.recall.app.ui.util.formatReminderFull(newAt)}."
                                record("recall", actionConfirmationText!!)
                            } else {
                                status = "Couldn't understand that time. Tell me a time like '5pm' or 'tomorrow 10am'."
                            }
                        } else {
                            status = "Reminder no longer exists."
                        }
                    } else {
                        status = "No recent reminder to change time."
                    }
                }
                FollowUpKind.SnoozeLastReminder -> {
                    val remId = lastShownReminderId ?: lastCreatedReminderId
                    val mins = intent.text?.toIntOrNull() ?: 10
                    if (remId != null) {
                        val ok = ReminderSnooze.schedule(recall, remId, mins * 60_000L)
                        val r = recall.reminderRepository.get(remId)
                        if (ok) {
                            actionSaved = true
                            actionConfirmationText = "Snoozed ${r?.title?.let { "“$it”" } ?: "reminder"} by $mins minutes."
                            record("recall", actionConfirmationText!!)
                        } else {
                            status = "Couldn't snooze that reminder."
                        }
                    } else {
                        status = "No recent reminder to snooze."
                    }
                }
            }
        }
    }

    /** Reads the saved items once and answers from them. Locked cards and items are never read into the answer. */
    private fun resolveInsight(query: InsightQuery) {
        val turn = turnId
        val ts = activeTurnStartedAt ?: System.currentTimeMillis()
        viewModelScope.launch {
            val answer = try {
                if (query.kind == InsightKind.Storage) storageInsight() else {
                val knowledge = recall.knowledgeRepository.observeAll().first()
                val reminders = recall.reminderRepository.observeAll().first()
                val events = recall.replayRepository.observeEvents().first()
                val today = java.time.LocalDate.now()
                val special = try {
                    com.recall.app.data.CalendarDays.upcoming(recall, today, horizonDays = if (query.kind == InsightKind.ComingUp) 7 else 2)
                } catch (_: Throwable) {
                    emptyList()
                }
                val briefingOn = recall.profilePreferences.dailyBriefingInEcho.value
                AskRecallInsights.answer(
                    query, knowledge, reminders, System.currentTimeMillis(),
                    java.time.ZoneId.systemDefault(), locks.value,
                    replayEvents = events,
                    specialDays = special,
                    briefingEnabled = briefingOn
                )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                InsightAnswer("I couldn't read that part of your Library right now. Try again in a moment.")
            }
            if (turn == turnId) insightAnswer = answer
        }
    }

    /** Temporary screenshots ("quick snaps") that were never saved and are not locked. */
    private suspend fun clearableTemporaryScreenshots(): List<com.recall.app.data.local.KnowledgeEntity> {
        val locked = locks.value
        return recall.knowledgeRepository.observeAll().first().filter { row ->
            row.type == KnowledgeType.SCREENSHOT.name && row.expiresAt != null &&
                "knowledge-${row.id}" !in locked && "category-Screenshots" !in locked
        }
    }

    /** Bin rows that are not locked: the ones Echo may empty. */
    private suspend fun emptiableBinRows(): List<com.recall.app.data.local.BinEntity> {
        val locked = locks.value
        return recall.binRepository.observeAll().first().filter { row -> binLockKeys(row).none { it in locked } }
    }

    /**
     * "How much storage am I using": the same numbers as the storage box in Settings, one row per kind of data, plus
     * what is safe to clear (temporary screenshots, the Bin).
     */
    private suspend fun storageInsight(): InsightAnswer {
        val s = com.recall.app.data.RecallStorage(getApplication()).measure()
        val rows = listOf(
            StorageRow("Database", "Notes, reminders and records", s.databaseBytes, StorageSafety.Keep),
            StorageRow("Item photos", "Photos on the things you saved", s.thingPhotoBytes, StorageSafety.Keep),
            StorageRow("Saved files", "Files you added to Recall", s.fileBytes, StorageSafety.Keep),
            StorageRow("Drop files", "Drop captures and voice notes", s.dropBytes, StorageSafety.Review),
            StorageRow("Screenshots & receipts", "Screenshots, receipts and warranties", s.knowledgeBytes, StorageSafety.Review),
            StorageRow("Other Recall files", "Caches and app data", s.otherBytes, StorageSafety.Review),
        ).filter { it.bytes > 0L }.sortedByDescending { it.bytes }

        val filesDir = getApplication<Application>().filesDir
        val temp = clearableTemporaryScreenshots()
        val tempBytes = withContext(Dispatchers.IO) {
            temp.sumOf { row -> row.filePath?.let { java.io.File(filesDir, it).takeIf { f -> f.isFile }?.length() } ?: 0L }
        }
        val binRows = emptiableBinRows()
        val binBytes = withContext(Dispatchers.IO) { recall.binRepository.fileBytes(binRows) }
        val cleanup = buildList {
            if (temp.isNotEmpty()) add(StorageCleanup(
                kind = StorageCleanupKind.TemporaryScreenshots,
                title = "Temporary screenshots",
                detail = "${temp.size} quick snap${if (temp.size == 1) "" else "s"} you never saved · ${formatStorageBytes(tempBytes)} · goes to the Bin",
                count = temp.size, bytes = tempBytes, actionLabel = "Move to Bin", permanent = false,
            ))
            if (binRows.isNotEmpty()) add(StorageCleanup(
                kind = StorageCleanupKind.EmptyBin,
                title = "Bin",
                detail = "${binRows.size} deleted item${if (binRows.size == 1) "" else "s"} · ${formatStorageBytes(binBytes)} · can't be restored",
                count = binRows.size, bytes = binBytes, actionLabel = "Empty Bin", permanent = true,
            ))
        }
        return InsightAnswer(
            "Recall is using ${formatStorageBytes(s.totalBytes)} on this phone.",
            null,
            emptyList(),
            "from the files Recall keeps on this phone",
            storage = StorageReport(s.totalBytes, rows, cleanup),
        )
    }

    /** Runs a Storage-card clean-up, then re-measures so the card shows the new sizes and a one-line result. */
    private fun runStorageCleanup(block: suspend () -> String) {
        if (storageBusy) return
        storageBusy = true
        storageNotice = null
        val turn = turnId
        viewModelScope.launch {
            try {
                val message = try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    "That didn't work. Try again."
                }
                val refreshed = runCatching { storageInsight() }.getOrNull()
                if (turn == turnId) {
                    if (refreshed != null) insightAnswer = refreshed
                    storageNotice = message
                }
            } finally {
                storageBusy = false
            }
        }
    }

    /** Moves the unsaved temporary screenshots to the Bin (restorable for 30 days). Locked ones are left alone. */
    fun clearTemporaryScreenshots() = runStorageCleanup {
        val ids = clearableTemporaryScreenshots().map { it.id }.toSet()
        if (ids.isEmpty()) "No temporary screenshots to clear."
        else {
            val moved = recall.knowledgeRepository.deleteOfType(ids, KnowledgeType.SCREENSHOT)
            if (moved > 0) "Moved $moved temporary screenshot${if (moved == 1) "" else "s"} to the Bin. You can restore them for 30 days."
            else "Couldn't move them. Try again."
        }
    }

    /** Permanently empties the Bin. Items from locked cards stay. */
    fun emptyBin() = runStorageCleanup {
        val all = recall.binRepository.observeAll().first()
        val rows = emptiableBinRows()
        if (rows.isEmpty()) "The Bin is already empty."
        else {
            val keys = rows.mapNotNull { row ->
                when (row.itemType) {
                    "MEMORY" -> "memory-${row.originalId}"
                    "THING" -> "thing-${row.originalId}"
                    "SMART_NOTE" -> "smartnote-${row.originalId}"
                    "FILE" -> "file-${row.originalId}"
                    "FILE_FOLDER" -> "folder-${row.originalId}"
                    "KNOWLEDGE" -> "knowledge-${row.originalId}"
                    else -> null
                }
            }.toSet()
            val removed = recall.binRepository.clear(rows.map { it.id })
            if (removed > 0) {
                recall.libraryCardStateRepository.removeItemKeys(keys)
                val kept = all.size - rows.size
                "Emptied the Bin ($removed item${if (removed == 1) "" else "s"})." + if (kept > 0) " $kept locked item${if (kept == 1) "" else "s"} kept." else ""
            } else "Couldn't empty the Bin. Try again."
        }
    }

    fun cancelBulkAction() {
        val action = pendingBulkAction
        pendingBulkAction = null
        cancelledBulk = action
        if (action != null && action.kind is BulkActionKind.MoveReceiptsToBin) {
            val ts = activeTurnStartedAt ?: System.currentTimeMillis()
            record(
                "recall", "Cancelled. Nothing was moved.", ts + 2L,
                cardType = ECHO_BULK_CARD_TYPE, cardTitle = "Move to Bin", cardDetail = action.itemLabels.size.toString(),
                cardAction = ECHO_BULK_CANCELLED, cardTarget = ts.toString(),
            )
        }
    }

    /**
     * Saved history is insert-only, so each outcome of a bulk Bin move is its own small row (only a count, never item
     * names). Rows of one move share the turn timestamp in `cardTarget`; see [collapseBulkCardLines].
     */
    private fun recordBulkMove(result: BulkMoveResult, action: String) {
        record(
            "recall", bulkMovedText(result.count) + ".", result.turnTimestamp + 2L,
            cardType = ECHO_BULK_CARD_TYPE, cardTitle = "Move to Bin", cardDetail = result.count.toString(),
            cardAction = action, cardTarget = result.turnTimestamp.toString(), conversationId = result.conversationId,
        )
    }

    /** Undo from the card. Only works while the undo time (the same 10 seconds as the snackbar) is still running. */
    fun undoBulkMove() {
        bulkMoveResult?.let { performBulkUndo(it, enforceWindow = true) }
    }

    /** One place restores a batch, so the card and the snackbar can never both do it. */
    private fun performBulkUndo(result: BulkMoveResult, enforceWindow: Boolean) {
        if (result.appliedAt in undoneMoves) return
        if (enforceWindow && System.currentTimeMillis() - result.appliedAt >= ECHO_UNDO_WINDOW_MS) return
        undoneMoves += result.appliedAt
        if (bulkMoveResult?.appliedAt == result.appliedAt) bulkMoveResult = bulkMoveResult?.copy(undone = true)
        viewModelScope.launch { recall.binRepository.restoreBatch(result.binIds) }
        recordBulkMove(result, ECHO_BULK_UNDONE)
    }

    /** [selectedIds] are the items still ticked on the card. Null means everything that was listed. */
    fun applyBulkAction(onUndoMessage: ((String, () -> Unit, () -> Unit) -> Unit)? = null, selectedIds: Set<Long>? = null) {
        val action = pendingBulkAction ?: return
        val ids = if (selectedIds == null || !bulkItemsSelectable(action.kind)) action.itemIds else action.itemIds.filter { it in selectedIds }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            when (val kind = action.kind) {
                is BulkActionKind.MoveReceiptsToBin -> {
                    val count = ids.size
                    val binIds = recall.binRepository.moveKnowledgeBatchForUndo(ids, KnowledgeType.RECEIPT)
                    pendingBulkAction = null
                    bulkActionMessage = "Moved $count receipts to Bin."
                    if (binIds.isNotEmpty()) {
                        val result = BulkMoveResult(
                            count = count,
                            appliedAt = System.currentTimeMillis(),
                            binIds = binIds,
                            turnTimestamp = activeTurnStartedAt ?: System.currentTimeMillis(),
                            conversationId = conversation.value,
                        )
                        bulkMoveResult = result
                        recordBulkMove(result, ECHO_BULK_DONE)
                        if (onUndoMessage != null) {
                            onUndoMessage("Moved $count receipts to Bin", { performBulkUndo(result, enforceWindow = false) }, {})
                        }
                    }
                }
                is BulkActionKind.SnoozeTodayReminders -> {
                    val count = ids.size
                    ids.forEach { id ->
                        ReminderSnooze.schedule(recall, id, kind.durationMinutes * 60_000L)
                    }
                    pendingBulkAction = null
                    bulkActionMessage = "Snoozed $count reminders by ${kind.durationMinutes} minutes."
                }
                is BulkActionKind.UntickChecklist -> {
                    action.noteId?.let { nid ->
                        val note = recall.memoryRepository.get(nid)
                        if (note != null && !isNoteLocked(note)) {
                            val newNote = note.note?.replace("- [x]", "- [ ]")
                                ?.replace("- [X]", "- [ ]")
                                ?.replace("[x]", "[ ]")
                                ?.replace("[X]", "[ ]")
                                ?.replace("☑", "☐")
                            recall.memoryRepository.update(id = note.id, title = note.title, note = newNote, category = note.category)
                            bulkActionMessage = "Unticked all items on “${kind.targetName}”."
                        } else {
                            bulkActionMessage = "That checklist is locked. Unlock it in Library first."
                        }
                    }
                    pendingBulkAction = null
                }
            }
        }
    }

    private fun resolveBulkAction(intent: AskRecallIntent.BulkAction) {
        viewModelScope.launch {
            when (val kind = intent.kind) {
                is BulkActionKind.MoveReceiptsToBin -> {
                    val receipts = recall.knowledgeRepository.observeAll().first()
                        .filter { it.type == KnowledgeType.RECEIPT.name && "knowledge-${it.id}" !in locks.value }
                    val today = java.time.LocalDate.now()
                    val zone = java.time.ZoneId.systemDefault()
                    val lastMonth = receipts.filter {
                        val d = java.time.Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate()
                        val last = today.minusMonths(1)
                        d.year == last.year && d.month == last.month
                    }
                    if (lastMonth.isEmpty()) {
                        bulkActionMessage = "No receipts found from last month."
                        pendingBulkAction = null
                    } else {
                        pendingBulkAction = PendingBulkAction(
                            kind = kind,
                            title = "Move ${lastMonth.size} receipts to Bin?",
                            description = "Every receipt from last month will be moved to the Bin and can be restored.",
                            itemLabels = lastMonth.map { "${it.title}${it.amount?.let { a -> " — ₹${a.toLong()}" }.orEmpty()}" },
                            itemIds = lastMonth.map { it.id }
                        )
                    }
                }
                is BulkActionKind.SnoozeTodayReminders -> {
                    val today = java.time.LocalDate.now()
                    val zone = java.time.ZoneId.systemDefault()
                    val todayRem = recall.reminderRepository.observeAll().first().filter {
                        it.enabled && java.time.Instant.ofEpochMilli(it.scheduledAt).atZone(zone).toLocalDate() == today
                    }
                    if (todayRem.isEmpty()) {
                        bulkActionMessage = "No active reminders found for today."
                        pendingBulkAction = null
                    } else {
                        pendingBulkAction = PendingBulkAction(
                            kind = kind,
                            title = "Snooze ${todayRem.size} reminders by ${kind.durationMinutes} min?",
                            description = "Every reminder due today will be delayed by ${kind.durationMinutes} minutes.",
                            itemLabels = todayRem.map { it.title },
                            itemIds = todayRem.map { it.id }
                        )
                    }
                }
                is BulkActionKind.UntickChecklist -> {
                    val notes = recall.memoryRepository.observeAll().first().filter { !isNoteLocked(it) }
                    val match = notes.firstOrNull { it.title.contains(kind.targetName, ignoreCase = true) || it.note?.contains(kind.targetName, ignoreCase = true) == true }
                    if (match != null) {
                        val content = match.note.orEmpty()
                        val tickedLines = content.lines().filter {
                            it.contains("- [x]", ignoreCase = true) || it.contains("[x]", ignoreCase = true) || it.contains("☑")
                        }
                        if (tickedLines.isEmpty()) {
                            bulkActionMessage = "No ticked items found on “${match.title}”."
                            pendingBulkAction = null
                        } else {
                            pendingBulkAction = PendingBulkAction(
                                kind = kind,
                                title = "Untick ${tickedLines.size} items on “${match.title}”?",
                                description = "Checked items will be reset to unchecked.",
                                itemLabels = tickedLines.map { it.replace(Regex("^[-*•\\s]*\\[[xX]\\]\\s*|^[-*•\\s]*☑\\s*"), "") },
                                itemIds = listOf(match.id),
                                noteId = match.id,
                                noteContent = content
                            )
                        }
                    } else {
                        bulkActionMessage = "I couldn't find a checklist matching “${kind.targetName}”."
                        pendingBulkAction = null
                    }
                }
            }
        }
    }

    fun linkRecords(fromType: com.recall.app.data.local.LinkedRecordType, fromId: Long, toType: com.recall.app.data.local.LinkedRecordType, toId: Long) {
        viewModelScope.launch {
            recall.recordLinkRepository.link(fromType, fromId, toType, toId)
            val updated = recall.recordLinkRepository.getLinkedSummaries(fromType, fromId)
            linkQueryResult = linkQueryResult?.copy(linkedSummaries = updated, candidates = emptyList(), message = "Linked successfully.")
        }
    }

    fun linkCandidate(candidate: com.recall.app.data.LinkedRecordSummary) {
        val source = linkQueryResult?.sourceRecord ?: return
        linkRecords(source.first, source.second, candidate.type, candidate.id)
    }

    fun dismissProactiveWarranty() {
        proactiveWarrantyForReceipt = null
    }

    private fun isKnowledgeLocked(k: com.recall.app.data.local.KnowledgeEntity): Boolean {
        val catKey = when (k.type) {
            KnowledgeType.RECEIPT.name -> "category-Receipts"
            KnowledgeType.WARRANTY.name -> "category-Warranties"
            KnowledgeType.SUBSCRIPTION.name -> "category-Subscriptions"
            KnowledgeType.SCREENSHOT.name -> "category-Screenshots"
            else -> "category-${k.type}"
        }
        return "knowledge-${k.id}" in locks.value || catKey in locks.value || "category-${k.type}" in locks.value
    }

    private fun resolveLinkQuery(intent: AskRecallIntent.LinkQuery) {
        viewModelScope.launch {
            val q = intent.targetName.orEmpty().ifBlank { intent.query }.lowercase()
            if (intent.targetType == com.recall.app.data.local.LinkedRecordType.REMINDER || q.contains("reminder")) {
                val rems = recall.reminderRepository.observeAll().first()
                val rem = rems.firstOrNull { it.title.lowercase().contains(q.replace("reminder", "").trim()) }
                if (rem != null) {
                    val links = recall.recordLinkRepository.getLinkedSummaries(com.recall.app.data.local.LinkedRecordType.REMINDER, rem.id)
                    val candidates = if (links.isEmpty()) {
                        recall.memoryRepository.observeAll().first()
                            .filter { !isNoteLocked(it) }
                            .filter { it.title.lowercase().contains(rem.title.lowercase()) || it.note?.lowercase()?.contains(rem.title.lowercase()) == true }
                            .map { com.recall.app.data.LinkedRecordSummary(com.recall.app.data.local.LinkedRecordType.NOTE, it.id, it.title, "Note", Routes.editMemory(it.id)) }
                    } else emptyList()
                    linkQueryResult = LinkQueryResult(rem.title, links, candidates, com.recall.app.data.local.LinkedRecordType.REMINDER to rem.id)
                    return@launch
                }
            }

            val knowledge = recall.knowledgeRepository.observeAll().first().filter { !isKnowledgeLocked(it) }
            val receipt = knowledge.firstOrNull { it.type == KnowledgeType.RECEIPT.name && (q.contains("receipt") || it.title.lowercase().contains(q)) }
            if (receipt != null && (q.contains("receipt") || q.contains("warranty"))) {
                val links = recall.recordLinkRepository.getLinkedSummaries(com.recall.app.data.local.LinkedRecordType.KNOWLEDGE, receipt.id)
                val candidates = if (links.isEmpty()) {
                    knowledge.filter { it.type == KnowledgeType.WARRANTY.name }
                        .filter { it.title.lowercase().contains(receipt.title.lowercase()) || receipt.title.lowercase().contains(it.title.lowercase()) }
                        .map { com.recall.app.data.LinkedRecordSummary(com.recall.app.data.local.LinkedRecordType.KNOWLEDGE, it.id, it.title, "Warranty", Routes.expiryDetail(it.id)) }
                } else emptyList()
                linkQueryResult = LinkQueryResult(receipt.title, links, candidates, com.recall.app.data.local.LinkedRecordType.KNOWLEDGE to receipt.id)
                return@launch
            }

            val things = recall.thingRepository.observeAll().first().filter { "Things" !in locks.value && "category-Things" !in locks.value && "thing-${it.id}" !in locks.value }
            val thing = things.firstOrNull { it.name.lowercase().contains(q) }
            if (thing != null) {
                val links = recall.recordLinkRepository.getLinkedSummaries(com.recall.app.data.local.LinkedRecordType.THING, thing.id)
                val candidates = if (links.isEmpty()) {
                    recall.fileRepository.observeAll().first()
                        .filter { "Files" !in locks.value && "category-Files" !in locks.value && "file-${it.id}" !in locks.value }
                        .filter { it.displayName.lowercase().contains(thing.name.lowercase()) }
                        .map { com.recall.app.data.LinkedRecordSummary(com.recall.app.data.local.LinkedRecordType.FILE, it.id, it.displayName, "File", Routes.library("Files")) }
                } else emptyList()
                linkQueryResult = LinkQueryResult(thing.name, links, candidates, com.recall.app.data.local.LinkedRecordType.THING to thing.id)
                return@launch
            }

            val files = recall.fileRepository.observeAll().first()
                .filter { "Files" !in locks.value && "category-Files" !in locks.value && "file-${it.id}" !in locks.value }
            val file = files.firstOrNull { it.displayName.lowercase().contains(q) }
            if (file != null) {
                val links = recall.recordLinkRepository.getLinkedSummaries(com.recall.app.data.local.LinkedRecordType.FILE, file.id)
                linkQueryResult = LinkQueryResult(file.displayName, links, emptyList(), com.recall.app.data.local.LinkedRecordType.FILE to file.id)
                return@launch
            }

            linkQueryResult = LinkQueryResult(intent.query, emptyList(), emptyList(), null)
        }
    }

    private fun resolveShareItem(intent: AskRecallIntent.ShareItem) {
        viewModelScope.launch {
            val q = intent.query.lowercase()
            val notes = recall.memoryRepository.observeAll().first()
            val note = notes.firstOrNull { it.title.lowercase().contains(q) || (if (isNoteLocked(it)) false else it.note?.lowercase()?.contains(q) == true) }
            if (note != null) {
                val isLocked = isNoteLocked(note)
                if (isLocked) {
                    pendingSharePreview = PendingSharePreview(note.title, "Note", "", isLocked = true, lockMessage = "“${note.title}” is locked. Unlock it in Library before sharing.")
                } else {
                    val body = "${note.title}\n\n${note.note.orEmpty()}".trim()
                    pendingSharePreview = PendingSharePreview(note.title, "Note", body, isLocked = false)
                }
                return@launch
            }
            val knowledge = recall.knowledgeRepository.observeAll().first()
            val k = knowledge.firstOrNull { it.title.lowercase().contains(q) }
            if (k != null) {
                val isLocked = isKnowledgeLocked(k)
                if (isLocked) {
                    pendingSharePreview = PendingSharePreview(k.title, k.type, "", isLocked = true, lockMessage = "“${k.title}” is locked. Unlock it in Library before sharing.")
                } else {
                    val body = "${k.title}\n${k.amount?.let { "Amount: ₹$it\n" }.orEmpty()}${k.note.orEmpty()}".trim()
                    pendingSharePreview = PendingSharePreview(k.title, k.type, body, isLocked = false)
                }
                return@launch
            }
            val things = recall.thingRepository.observeAll().first()
            val t = things.firstOrNull { it.name.lowercase().contains(q) }
            if (t != null) {
                val isLocked = "Things" in locks.value || "thing-${t.id}" in locks.value
                if (isLocked) {
                    pendingSharePreview = PendingSharePreview(t.name, "Thing", "", isLocked = true, lockMessage = "“${t.name}” is locked. Unlock it in Library before sharing.")
                } else {
                    val body = "${t.name}\nLocation: ${t.location}".trim()
                    pendingSharePreview = PendingSharePreview(t.name, "Thing", body, isLocked = false)
                }
                return@launch
            }
            pendingSharePreview = PendingSharePreview(intent.query, null, "", isLocked = false, lockMessage = "I couldn't find an item matching “${intent.query}” to share.")
        }
    }

    private fun resolveCreateWarranty(intent: AskRecallIntent.CreateWarranty) {
        viewModelScope.launch {
            var prefill = intent.prefill
            if (intent.receiptHint != null) {
                val receipts = recall.knowledgeRepository.observeAll().first()
                    .filter { it.type == KnowledgeType.RECEIPT.name && "knowledge-${it.id}" !in locks.value }
                val recent = receipts.firstOrNull()
                if (recent != null) {
                    val zone = java.time.ZoneId.systemDefault()
                    val pDate = java.time.Instant.ofEpochMilli(recent.createdAt).atZone(zone).toLocalDate()
                    prefill = prefill.copy(store = recent.title, purchaseDate = pDate)
                }
            }
            warrantyReviewPrefill = prefill
            showWarrantyReviewDialog = true
        }
    }

    private fun resolveCreateSubscription(intent: AskRecallIntent.CreateSubscription) {
        subscriptionReviewCandidate = intent.candidate
        showSubscriptionReviewDialog = true
    }

    fun confirmWarranty(draft: com.recall.app.data.WarrantyDraft, files: List<android.net.Uri>) {
        viewModelScope.launch {
            try {
                recall.knowledgeRepository.saveWarranty(draft, files)
                actionConfirmationText = "Warranty for “${draft.name}” saved."
                actionSaved = true
                showWarrantyReviewDialog = false
            } catch (_: Exception) {
                actionConfirmationText = "Couldn't save warranty."
            }
        }
    }

    /** Finds the reminder the person means and asks before changing it. */
    private fun resolveReminderAction(request: ReminderActionRequest) {
        val turn = turnId
        val ts = activeTurnStartedAt ?: System.currentTimeMillis()
        viewModelScope.launch {
            var pending: PendingReminderChange? = null
            var message: String? = null
            try {
                val now = System.currentTimeMillis()
                val all = recall.reminderRepository.observeAll().first()
                when (val match = AskRecallReminderActions.resolve(request.query, all, now)) {
                    is ReminderMatch.One -> {
                        val reminder = match.reminder
                        lastShownReminderId = reminder.id
                        val newAt = when (request.kind) {
                            ReminderActionKind.Delete -> null
                            ReminderActionKind.Snooze -> {
                                val mins = request.deltaMinutes ?: 10L
                                // Push a future reminder back from its own time. An overdue one starts from now,
                                // otherwise "snooze 30 minutes" is still in the past and nothing happens.
                                kotlin.math.max(reminder.scheduledAt, now) + mins * 60_000L
                            }
                            ReminderActionKind.Reschedule -> request.newAt
                        }
                        if (request.kind != ReminderActionKind.Delete && (newAt == null || newAt <= now))
                            message = "That time has already passed. Tell me a later time."
                        else pending = PendingReminderChange(reminder.id, reminder.title, request.kind, reminder.scheduledAt, newAt)
                    }
                    is ReminderMatch.Many -> {
                        message = "More than one reminder fits: " +
                            match.reminders.joinToString("; ") { "“${it.title}” (${com.recall.app.ui.util.formatReminderFull(it.scheduledAt)})" } +
                            ". Which one did you mean?"
                        itemDisambiguationChips = match.reminders.take(4).map { rem ->
                            EchoQuickChip(
                                label = rem.title.take(24),
                                command = "${request.kind.name.lowercase()} reminder ${rem.title}"
                            )
                        } + EchoQuickChip("None of these", "cancel")
                    }
                    ReminderMatch.None -> message = if (request.query == null) "You have no upcoming reminders to change."
                        else "I couldn't find an upcoming reminder matching “${request.query}”. Say “show my reminders” to see them."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "I couldn't read your reminders right now. Try again in a moment."
            }
            if (turn == turnId) { reminderChange = pending; reminderChangeMessage = message }
        }
    }

    fun confirmReminderChange() {
        val change = reminderChange ?: return
        operation {
            when (change.kind) {
                ReminderActionKind.Delete -> {
                    recall.reminderRepository.delete(change.id)
                    if (lastCreatedReminderId == change.id) lastCreatedReminderId = null
                    reminderChangeMessage = "Done. I removed “${change.title}”."
                }
                else -> {
                    val current = recall.reminderRepository.get(change.id)
                    val newAt = change.newAt
                    if (current == null || newAt == null) reminderChangeMessage = "That reminder isn't there any more."
                    else {
                        val repeat = current.repeatRule?.let { rule -> runCatching { com.recall.app.reminders.ReminderRepeat.valueOf(rule) }.getOrNull() }
                        recall.reminderRepository.update(current.id, current.title, current.note, newAt, true, repeat, current.highPriority)
                        reminderChangeMessage = "Done. “${current.title}” is now set for ${com.recall.app.ui.util.formatReminderFull(newAt)}."
                    }
                }
            }
            reminderChange = null
            record("action", "Reminder changed")
        }
    }

    fun cancelReminderChange() {
        if (isWorking) return
        reminderChange = null
        itemDisambiguationChips = emptyList()
        reminderChangeMessage = "Okay, I left it as it is."
    }

    fun results(snapshot: AskContent): List<AskRecallResult> {
        val search = request as? AskRecallIntent.Search ?: return emptyList()
        val baseMatches = AskRecallSearch.match(search, snapshot.documents).filter { result -> result.lockKeys.none { it in locks.value } }
        val existingKeys = baseMatches.map { it.key }.toSet()
        val extraBodyMatches = indexedFileResults.filter { it.key !in existingKeys && it.lockKeys.none { k -> k in locks.value } }
        return baseMatches + extraBodyMatches
    }

    private fun searchIndexedFiles(search: AskRecallIntent.Search) {
        val queryText = search.terms.joinToString(" ")
        if (queryText.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val pattern = "%" + queryText.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            val pageMatches = runCatching { recall.database.documentIndexDao().searchDirect(pattern) }.getOrDefault(emptyList())
            if (pageMatches.isEmpty()) return@launch
            val unlockedFileDocs = content.value.documents.filter { it.file != null && it.key.startsWith("file-") && it.lockKeys.none { k -> k in locks.value } }
            val docMap = unlockedFileDocs.associateBy { it.key.removePrefix("file-").toLongOrNull() }
            val results = mutableListOf<AskRecallResult>()
            pageMatches.groupBy { it.fileId }.forEach { (fileId, pages) ->
                val doc = docMap[fileId]
                if (doc != null) {
                    val firstPage = pages.minByOrNull { it.pageNumber } ?: pages.first()
                    val snippet = com.recall.app.data.RecallSearch.extractSnippet(firstPage.extractedText, queryText)
                    results.add(
                        doc.copy(
                            detail = "${doc.file?.mime ?: "File"} · Page ${firstPage.pageNumber}\n$snippet",
                            preview = snippet,
                            matchReason = "Matched page ${firstPage.pageNumber}"
                        )
                    )
                }
            }
            withContext(Dispatchers.Main) {
                indexedFileResults = results
                lastSearchResults = results(content.value)
                if (lastSearchResults.isNotEmpty()) {
                    searchHeaderText = EchoReplies.searchHeader(lastSearchResults.size, queryText)
                }
            }
        }
    }

    private fun resolveFileQuestion(intent: AskRecallIntent.FileQuestion) {
        fileQuestionAnswer = null
        val ts = activeTurnStartedAt ?: System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            val field = intent.field.trim()
            val hint = intent.fileHint?.lowercase(Locale.ROOT)?.trim()
            val unlockedDocs = content.value.documents.filter { it.file != null && it.key.startsWith("file-") && it.lockKeys.none { k -> k in locks.value } }

            if (unlockedDocs.isEmpty()) {
                withContext(Dispatchers.Main) {
                    val ans = "You don't have any files saved in your Library."
                    fileQuestionAnswer = FileQuestionAnswer(ans)
                    record("recall", ans, ts + 1)
                }
                return@launch
            }

            val candidates = if (!hint.isNullOrBlank()) {
                val matchingHint = unlockedDocs.filter { it.title.contains(hint, ignoreCase = true) || it.searchable.contains(hint, ignoreCase = true) }
                if (matchingHint.isNotEmpty()) matchingHint else unlockedDocs
            } else unlockedDocs

            data class MatchRecord(val doc: AskRecallResult, val pageNumber: Int, val value: String)
            val matches = mutableListOf<MatchRecord>()

            for (doc in candidates) {
                val fileId = doc.key.removePrefix("file-").toLongOrNull() ?: continue
                val pages = runCatching { recall.database.documentIndexDao().getForFile(fileId) }.getOrDefault(emptyList())
                for (page in pages) {
                    val extracted = EchoDetailExtractor.extractField(page.extractedText, field)
                    if (extracted != null && extracted.value.isNotBlank()) {
                        matches.add(MatchRecord(doc, page.pageNumber, extracted.value))
                        break
                    }
                }
            }

            withContext(Dispatchers.Main) {
                when {
                    matches.isEmpty() -> {
                        val ans = "I couldn't find a $field in your files."
                        fileQuestionAnswer = FileQuestionAnswer(ans)
                        record("recall", ans, ts + 1)
                    }
                    matches.size == 1 -> {
                        val m = matches.first()
                        val ans = "The $field in ${m.doc.title} (Page ${m.pageNumber}) is ${m.value}."
                        fileQuestionAnswer = FileQuestionAnswer(
                            answerText = ans,
                            value = m.value,
                            fileName = m.doc.title,
                            pageNumber = m.pageNumber,
                            result = m.doc
                        )
                        record(
                            role = "recall",
                            text = ans,
                            timestamp = ts + 1,
                            cardType = "file",
                            cardTitle = m.doc.title,
                            cardDetail = "$field: ${m.value} · Page ${m.pageNumber}",
                            cardAction = "Open file",
                            cardTarget = m.doc.key
                        )
                    }
                    else -> {
                        val first = matches.first()
                        val chips = matches.map { m ->
                            EchoQuickChip(
                                label = m.doc.title.take(24),
                                command = "what's the $field on ${m.doc.title}"
                            )
                        }
                        val ans = "I found $field in ${matches.size} files. The one in ${first.doc.title} (Page ${first.pageNumber}) is ${first.value}."
                        fileQuestionAnswer = FileQuestionAnswer(
                            answerText = ans,
                            value = first.value,
                            fileName = first.doc.title,
                            pageNumber = first.pageNumber,
                            choiceChips = chips,
                            result = first.doc
                        )
                        record(
                            role = "recall",
                            text = ans,
                            timestamp = ts + 1,
                            cardType = "file",
                            cardTitle = first.doc.title,
                            cardDetail = "$field: ${first.value} · Page ${first.pageNumber}",
                            cardAction = "Open file",
                            cardTarget = first.doc.key
                        )
                    }
                }
            }
        }
    }

    /** Unlocked items belonging to [category] for inline preview when the user asks to show receipts, subscriptions, warranties, or notes. */
    fun categoryItems(snapshot: AskContent, category: String): List<AskRecallResult> {
        if ("category-$category" in locks.value) return emptyList()
        return snapshot.documents
            .filter { it.category == category && it.lockKeys.none { k -> k in locks.value } }
            .sortedByDescending { it.updatedAt }
    }

    private fun contextResultTitle(previous: AskRecallIntent?, search: AskRecallIntent.Search?): String? {
        val opened = contextResult(previous)
        if (opened != null) return opened.title
        if (search == null) return null
        val matches = AskRecallSearch.match(search, content.value.documents).filter { it.lockKeys.none(locks.value::contains) }.take(2)
        return matches.singleOrNull()?.title
    }

    private fun contextResult(previous: AskRecallIntent?): AskRecallResult? {
        val key = (previous as? AskRecallIntent.OpenResult)?.key ?: lastOpenedResultKey ?: lastSavedItemKey
        return key?.let { candidate -> content.value.documents.firstOrNull { it.key == candidate && it.lockKeys.none(locks.value::contains) } }
    }

    private fun operation(block: suspend () -> Unit) {
        if (isWorking) return
        busy = true; status = null
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "Couldn't complete that action. Check your Library before trying again." }
            finally { busy = false }
        }
    }

    fun attach(uri: Uri) {
        if (isWorking) return
        val generation = ++attachmentGeneration
        discard(attachment, submittedAttachment); submittedAttachment = null
        extractedImageText = null; recentExtractedTextContext = null; extractionMessage = null
        if (request is AskRecallIntent.SaveAttachment) { request = null; question = ""; savedAttachment = null }
        val id = java.util.UUID.randomUUID().toString()
        attachment = AskAttachment(id, uri, "Attachment", null)
        status = null
        viewModelScope.launch {
            var copied: PermanentFileStore.Copied? = null
            var adopted = false
            try {
                stagingReady.await()
                val metadata = withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    var name = "Attachment"
                    var size: Long? = null
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val n = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val s = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (n >= 0) name = cursor.getString(n)?.substringAfterLast('/')?.substringAfterLast('\\')
                                ?.filterNot { it.isISOControl() }?.take(150)?.ifBlank { "Attachment" } ?: "Attachment"
                            if (s >= 0 && !cursor.isNull(s)) size = cursor.getLong(s).takeIf { it >= 0 }
                        }
                    }
                    val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                        ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                    AskAttachment(id, uri, name, mime, size)
                }
                if (generation != attachmentGeneration) return@launch
                attachment = metadata
                withContext(Dispatchers.IO) { copied = staging.copyIn(uri) }
                val copy = copied!!
                if (generation == attachmentGeneration) {
                    val stagedUri = FileProvider.getUriForFile(recall, "${recall.packageName}.fileprovider", staging.file(copy.relativePath), metadata.name)
                    attachment = metadata.copy(uri = stagedUri, sizeBytes = copy.sizeBytes, stagedPath = copy.relativePath)
                    adopted = true
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (generation == attachmentGeneration) { attachment = null; status = "Couldn't read that attachment. Choose it again." }
            } finally {
                if (!adopted) withContext(NonCancellable + Dispatchers.IO) { copied?.let { staging.delete(it.relativePath) } }
            }
        }
    }

    fun removeAttachment(id: String) { if (!isWorking) {
        if (attachment?.id == id) { attachmentGeneration++; discard(attachment); attachment = null }
        if (submittedAttachment?.id == id) {
            discard(submittedAttachment); submittedAttachment = null
            extractedImageText = null; extractionMessage = null
            request = AskRecallIntent.Unknown("Attachment removed.")
        }
        status = null
    } }

    fun stagedFile(id: String): java.io.File? = listOfNotNull(attachment, submittedAttachment).firstOrNull { it.id == id }
        ?.stagedPath?.let(staging::file)

    fun chooseAttachmentDestination(destination: AttachmentDestination) {
        if (!isWorking && submittedAttachment != null) request = AskRecallIntent.SaveAttachment(destination, "Ready for ${destination.label}")
    }

    fun saveAttachment(destination: String, customId: Long? = null) {
        val pending = submittedAttachment ?: return
        operation {
            val destinationKey = customId?.let(::customCardKey) ?: "category-$destination"
            if(destinationKey in locks.value) { status="Open this locked card from Library first."; return@operation }
            val resultId = if (customId != null) {
                if (customCardKey(customId) in locks.value) { status = "Open this locked card from Library first."; return@operation }
                recall.customLibraryRepository.saveEntry(customId, null, pending.name, "", pending.uri, false)
            } else when(destination) {
                "Files" -> recall.fileRepository.import(pending.uri)
                "Receipts" -> recall.knowledgeRepository.importReceipt(pending.uri, pending.name)
                "Warranties" -> recall.knowledgeRepository.importWarrantyDocument(pending.uri, pending.name)
                "Screenshots" -> {
                    require(pending.mime?.startsWith("image/") == true)
                    recall.knowledgeRepository.importScreenshot(pending.uri, pending.name)
                }
                "Subscriptions" -> {
                    // An explicit destination accepts its document without guessing OCR fields.
                    recall.knowledgeRepository.importSubscriptionDocument(pending.uri, pending.name)
                }
                else -> error("Unsupported destination")
            }
            val key = if (customId != null) customCardKey(customId) else "category-$destination"
            val itemKey = if (customId != null) "custom-entry-$resultId" else if (destination == "Files") "file-$resultId" else "knowledge-$resultId"
            lastSavedItemKey = itemKey
            savedAttachment = AskSavedAttachment(pending.name, pending.mime, pending.sizeBytes, destination,
                if (customId != null) com.recall.app.ui.navigation.Routes.customLibrary(customId) else AskRecallSearch.categoryRoute(destination), setOf(key, itemKey))
            discard(pending); submittedAttachment = null; status = null
            record("action", "Attachment saved permanently to Library")
        }
    }

    fun confirmSubscription(candidate: com.recall.app.data.SubscriptionCandidate) {
        operation {
            if("category-Subscriptions" in locks.value) { status="Unlock Subscriptions in Library before saving."; return@operation }
            val existingId = lastSavedItemKey?.removePrefix("knowledge-")?.toLongOrNull()
            if (textSaved && existingId != null && recall.knowledgeRepository.updateSubscription(existingId, candidate)) {
                actionConfirmationText = EchoReplies.noteSaved(candidate.name, "Subscriptions")
            } else {
                val id = recall.knowledgeRepository.saveSubscription(candidate)
                lastSavedItemKey = "knowledge-$id"
                textSaved = true
                actionConfirmationText = EchoReplies.noteSaved(candidate.name, "Subscriptions")
            }
            actionSaved = true
            showSubscriptionReviewDialog = false
            record("action", "Subscription saved to Library")
        }
    }
    fun confirmText() {
        val pending = request as? AskRecallIntent.SaveText ?: return
        if (textSaved) return
        operation {
            val extracted = EchoDetailExtractor.extract(pending.text)
            val (rawTitle, note) = splitStickyText(pending.text)
            val title = extracted.itemName.ifBlank { rawTitle }.ifBlank { pending.category.trimEnd('s') }
            require(title.isNotBlank())
            val key = pending.customId?.let(::customCardKey) ?: "category-${pending.category}"
            if(key in locks.value) { status="Unlock this destination in Library before saving."; return@operation }
            val savedKey = if(pending.customId != null) {
                val id = recall.customLibraryRepository.saveEntry(pending.customId,null,rawTitle.ifBlank { title },note.orEmpty(),null,false)
                "custom-entry-$id"
            } else if (pending.category == "Notes") {
                val id = recall.memoryRepository.create(rawTitle.ifBlank { title }, note, null)
                lastSavedMemoryId = id
                lastSavedMemoryTitle = rawTitle.ifBlank { title }
                "memory-$id"
            } else if(pending.category == "Subscriptions") {
                val id = recall.knowledgeRepository.saveSubscription(com.recall.app.data.SubscriptionParser.parse(pending.text))
                "knowledge-$id"
            } else {
                val expiresMillis = extracted.date?.takeIf { pending.category == "Warranties" }
                    ?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                val id = recall.knowledgeRepository.add(when(pending.category) {
                    "Receipts" -> KnowledgeType.RECEIPT; "Warranties" -> KnowledgeType.WARRANTY; else -> KnowledgeType.SUBSCRIPTION
                }, title, note = pending.text, amount = extracted.amount, expiresAt = expiresMillis)
                "knowledge-$id"
            }
            lastSavedItemKey = savedKey
            textSaved = true; status = null
            actionConfirmationText = EchoReplies.noteSaved(
                title = if (pending.category == "Notes") rawTitle.ifBlank { title } else title,
                category = pending.category,
                amountText = extracted.formattedAmount,
            )
            record("action", actionConfirmationText ?: "Saved to Library")
        }
    }

    fun file(result: AskRecallResult): java.io.File? {
        if (result.lockKeys.any { it in locks.value }) return null
        val f = result.file ?: return null
        return when(f.owner) {
            "Files" -> recall.fileRepository.file(f.path)
            "Custom" -> recall.customLibraryRepository.file(f.path)
            else -> recall.knowledgeRepository.file(f.path)
        }
    }

    override fun onCleared() {
        attachmentGeneration++; discard(attachment, submittedAttachment)
        actionStore.clear()
        historyWrites.close()
        super.onCleared()
    }
}


