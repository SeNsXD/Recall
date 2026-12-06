package com.recall.app.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

sealed class TranscriptionState {
    object Idle : TranscriptionState()
    object InProgress : TranscriptionState()
    data class Success(val transcript: String) : TranscriptionState()
    data class Error(val message: String) : TranscriptionState()
}

class VoiceTranscriber(
    private val context: Context,
    private val knowledgeRepo: KnowledgeRepository,
) {
    private val _state = MutableStateFlow<TranscriptionState>(TranscriptionState.Idle)
    val state: StateFlow<TranscriptionState> = _state

    companion object {
        fun isOnDeviceRecognitionSupported(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } else {
                false
            }
        }
    }

    fun isAvailable(): Boolean = isOnDeviceRecognitionSupported(context)

    suspend fun transcribeVoiceNote(
        voiceNoteId: Long,
        audioFile: File,
        language: Locale = Locale.getDefault()
    ): TranscriptionState = withContext(Dispatchers.Main) {
        if (!isAvailable()) {
            val err = TranscriptionState.Error("On-device speech recognition is not available on this device")
            _state.value = err
            return@withContext err
        }

        if (!audioFile.isFile || audioFile.length() == 0L) {
            val err = TranscriptionState.Error("Audio file is empty or missing")
            _state.value = err
            return@withContext err
        }

        _state.value = TranscriptionState.InProgress

        val recognizer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        var resultState: TranscriptionState = TranscriptionState.InProgress

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                val reason = when (error) {
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Offline recognition required: network transcription is prohibited for privacy"
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected in recording"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech recognition timed out"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Audio permission required"
                    else -> "Speech recognition error (code $error)"
                }
                resultState = TranscriptionState.Error(reason)
                _state.value = resultState
                recognizer.destroy()
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                if (text.isNotBlank()) {
                    resultState = TranscriptionState.Success(text)
                    _state.value = resultState
                } else {
                    resultState = TranscriptionState.Error("No transcript produced")
                    _state.value = resultState
                }
                recognizer.destroy()
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            resultState = TranscriptionState.Error(e.localizedMessage ?: "Failed to start recognition")
            _state.value = resultState
            recognizer.destroy()
        }

        if (resultState is TranscriptionState.Success) {
            val transcript = (resultState as TranscriptionState.Success).transcript
            knowledgeRepo.updateVoiceTranscript(voiceNoteId, transcript)
        }

        resultState
    }
}
