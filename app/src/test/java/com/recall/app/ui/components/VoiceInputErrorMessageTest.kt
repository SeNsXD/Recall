package com.recall.app.ui.components

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceInputErrorMessageTest {
    @Test
    fun offlineLanguageFailuresGuideTheUserToTypeOrCheckOfflineSupport() {
        assertEquals(
            "Offline speech recognition isn't available on this device or language. You can type instead.",
            voiceFailureMessage(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, onDeviceOnly = true),
        )
        assertEquals(
            "Offline speech recognition isn't available on this device or language. You can type instead.",
            voiceFailureMessage(SpeechRecognizer.ERROR_CLIENT, onDeviceOnly = true),
        )
    }

    @Test
    fun networkErrorRemainsSpecificForARecognizerThatMayUseNetwork() {
        assertEquals("No network connection", voiceFailureMessage(SpeechRecognizer.ERROR_NETWORK, onDeviceOnly = false))
    }
}
