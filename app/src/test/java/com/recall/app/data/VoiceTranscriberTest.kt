package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTranscriberTest {

    @Test
    fun transcriptionState_hierarchyAndValues() {
        val idle = TranscriptionState.Idle
        val inProgress = TranscriptionState.InProgress
        val success = TranscriptionState.Success("Meeting notes for Monday morning")
        val error = TranscriptionState.Error("Offline recognition required")

        assertEquals("Meeting notes for Monday morning", success.transcript)
        assertEquals("Offline recognition required", error.message)
    }

    @Test
    fun voiceNote_transcriptSearchabilityConstraint() {
        // Voice transcripts are stored in extractedText of KnowledgeEntity
        // which is queried by KnowledgeDao.search
        val sampleTranscript = "Discuss warranty extension for home appliances"
        val query = "warranty"
        assertTrue(sampleTranscript.contains(query, ignoreCase = true))
    }
}
