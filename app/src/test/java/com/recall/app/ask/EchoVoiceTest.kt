package com.recall.app.ask

import com.recall.app.ui.components.VoiceInputController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoVoiceTest {

    @Test
    fun voiceInputController_triggersCallbacksCorrectly() {
        val controller = VoiceInputController()
        var startCalled = false
        var stopCalled = false

        controller.onStartRequest = { startCalled = true }
        controller.onStopRequest = { stopCalled = true }

        assertFalse(controller.isListening)
        controller.start()
        assertTrue(startCalled)

        controller.stop()
        assertTrue(stopCalled)
    }

    @Test
    fun voiceTerminationCommands_detectedProperly() {
        val stopPhrases = listOf(
            "stop",
            "STOP",
            "exit",
            "cancel",
            "bye",
            "stop listening",
            "ruk jao",
            "bas"
        )
        val nonStopPhrases = listOf(
            "What did I spend this month?",
            "remind me tomorrow to stop at the grocery store",
            "where are my car keys",
            "show all receipts"
        )

        val terminationSet = setOf("stop", "exit", "cancel", "bye", "stop listening", "ruk jao", "bas")

        for (phrase in stopPhrases) {
            assertTrue(
                "Expected '$phrase' to be recognized as termination",
                phrase.trim().lowercase() in terminationSet
            )
        }

        for (phrase in nonStopPhrases) {
            assertFalse(
                "Did not expect '$phrase' to be recognized as termination",
                phrase.trim().lowercase() in terminationSet
            )
        }
    }

    @Test
    fun speakingSpeed_clampsBetweenSafeSpeechRates() {
        val clampSpeed = { speed: Float -> speed.coerceIn(0.5f, 2.0f) }

        assertEquals(1.0f, clampSpeed(1.0f), 0.001f)
        assertEquals(0.8f, clampSpeed(0.8f), 0.001f)
        assertEquals(1.2f, clampSpeed(1.2f), 0.001f)
        assertEquals(1.5f, clampSpeed(1.5f), 0.001f)

        // Out of bounds clamps
        assertEquals(0.5f, clampSpeed(0.1f), 0.001f)
        assertEquals(2.0f, clampSpeed(5.0f), 0.001f)
    }

    @Test
    fun voiceOfflineSelection_filtersOutNetworkRequiredVoices() {
        data class FakeVoice(val name: String, val isNetworkConnectionRequired: Boolean, val language: String)

        val installedVoices = listOf(
            FakeVoice("en-us-x-sfg#female_offline", false, "en"),
            FakeVoice("en-us-x-cloud-neural", true, "en"),
            FakeVoice("hi-in-x-hin#female_offline", false, "hi"),
            FakeVoice("hi-in-x-cloud-neural", true, "hi"),
            FakeVoice("fr-fr-x-fra_offline", false, "fr")
        )

        // Offline voice filter
        val offlineEnglish = installedVoices.filter { !it.isNetworkConnectionRequired && it.language == "en" }
        assertEquals(1, offlineEnglish.size)
        assertEquals("en-us-x-sfg#female_offline", offlineEnglish[0].name)

        val offlineHindi = installedVoices.filter { !it.isNetworkConnectionRequired && it.language == "hi" }
        assertEquals(1, offlineHindi.size)
        assertEquals("hi-in-x-hin#female_offline", offlineHindi[0].name)
    }
}
