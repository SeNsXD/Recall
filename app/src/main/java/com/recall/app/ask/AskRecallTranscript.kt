package com.recall.app.ask

import com.recall.app.data.local.AskMessageEntity

data class AskRecallOriginalMessage(
    val id: Long,
    val timestamp: Long,
    val text: String,
    val tag: String? = null,
    val attachmentUri: String? = null,
    val attachmentName: String? = null,
)

data class AskRecallTranscriptLine(
    val key: String,
    val role: String,
    val text: String,
    val timestamp: Long,
    val action: Boolean,
    val tag: String? = null,
    val cardType: String? = null,
    val cardTitle: String? = null,
    val cardDetail: String? = null,
    val cardAction: String? = null,
    val cardTarget: String? = null,
    val attachmentUri: String? = null,
    val attachmentName: String? = null,
)

/** Replaces persisted user summaries with exact in-memory text for turns in the current session. */
fun mergeAskRecallTranscript(
    history: List<AskMessageEntity>,
    originalMessages: List<AskRecallOriginalMessage>,
    activeTurnStartedAt: Long?,
): List<AskRecallTranscriptLine> {
    val priorOriginals = originalMessages.filter { message ->
        activeTurnStartedAt == null || message.timestamp < activeTurnStartedAt
    }
    val exactTurnTimestamps = priorOriginals.mapTo(mutableSetOf()) { it.timestamp }
    val persisted = history.asSequence()
        .filter { activeTurnStartedAt == null || it.timestamp < activeTurnStartedAt }
        .filterNot { it.role == "user" && it.timestamp in exactTurnTimestamps }
        .map { message ->
            AskRecallTranscriptLine(
                key = "history-${message.id}",
                role = message.role,
                text = message.displayText,
                timestamp = message.timestamp,
                action = message.role == "action",
                tag = null,
                cardType = message.cardType,
                cardTitle = message.cardTitle,
                cardDetail = message.cardDetail,
                cardAction = message.cardAction,
                cardTarget = message.cardTarget,
                attachmentUri = message.attachmentUri,
                attachmentName = message.attachmentName,
            )
        }
        .toList()
    val originals = priorOriginals.map { message ->
        AskRecallTranscriptLine(
            key = "original-${message.id}",
            role = "user",
            text = message.text,
            timestamp = message.timestamp,
            action = false,
            tag = message.tag,
            attachmentUri = message.attachmentUri,
            attachmentName = message.attachmentName,
        )
    }
    return (persisted + originals).sortedWith(
        compareBy<AskRecallTranscriptLine> { it.timestamp }
            .thenBy { if (it.role == "user") 0 else 1 }
            .thenBy { it.key },
    )
}
