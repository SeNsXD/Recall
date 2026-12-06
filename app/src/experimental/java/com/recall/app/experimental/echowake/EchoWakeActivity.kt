package com.recall.app.experimental.echowake

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.recall.app.MainActivity
import com.recall.app.RecallApplication
import com.recall.app.experimental.echowake.ui.EchoWakeFloatingSheet
import com.recall.app.experimental.echowake.ui.EchoWakeUiState
import com.recall.app.ui.components.EchoSpeechOutput
import com.recall.app.ui.navigation.Routes
import com.recall.app.ui.screens.AskRecallViewModel
import com.recall.app.ui.theme.RecallTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Floating Hands-Free Activity for Echo Wake in Recall X.
 *
 * Capabilities:
 * - Wakes the screen and presents itself over the lock screen using supported APIs.
 * - Automatically enters voice listening mode upon wake when permissions permit.
 * - Displays an ambient animated floating sheet.
 * - Submits user voice commands into the existing [AskRecallViewModel] on-device pipeline.
 * - Speaks answers aloud via [EchoSpeechOutput] (offline TTS).
 * - Allows continuing hands-free conversation.
 * - Automatically resumes background double-clap monitoring on dismissal.
 */
class EchoWakeActivity : ComponentActivity() {

    private lateinit var app: RecallApplication
    private lateinit var viewModel: AskRecallViewModel
    private lateinit var speechOutput: EchoSpeechOutput

    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var uiState by mutableStateOf(EchoWakeUiState.LISTENING)
    private var rmsLevel by mutableFloatStateOf(0f)
    private var userQuery by mutableStateOf("")
    private var partialText by mutableStateOf("")
    private var answerText by mutableStateOf("")
    private var isSpeaking by mutableStateOf(false)
    private var errorMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as RecallApplication
        viewModel = ViewModelProvider(this)[AskRecallViewModel::class.java]
        speechOutput = EchoSpeechOutput(this)

        configureLockScreenAndWake()

        speechOutput.onDoneSpeaking = {
            isSpeaking = false
            // Hands-free continuation: after Echo finishes speaking, automatically listen again
            mainHandler.postDelayed({
                if (!isFinishing && !isDestroyed && uiState == EchoWakeUiState.RESPONDING) {
                    startListening()
                }
            }, 500L)
        }

        setContent {
            RecallTheme {
                BackHandler { finish() }

                // Full-screen dismissable translucent scrim
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finish() }
                ) {
                    EchoWakeFloatingSheet(
                        uiState = uiState,
                        rmsLevel = rmsLevel,
                        userQuery = userQuery,
                        partialText = partialText,
                        answerText = answerText,
                        isSpeaking = isSpeaking,
                        errorMessage = errorMessage,
                        onClose = { finish() },
                        onMicToggle = { toggleMic() },
                        onStopSpeaking = { stopSpeaking() },
                        onOpenFullApp = { openFullApp() },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
            }
        }

        // Start listening automatically after the activity is initialized and audio hardware settles
        mainHandler.postDelayed({
            checkPermissionAndListen()
        }, 500L)
    }

    private fun configureLockScreenAndWake() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun checkPermissionAndListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startListening()
        } else {
            uiState = EchoWakeUiState.RETRY_OR_ERROR
            errorMessage = "Microphone permission is required for Echo hands-free voice."
        }
    }

    private fun startListening() {
        stopSpeaking()
        destroyRecognizer()

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            uiState = EchoWakeUiState.RETRY_OR_ERROR
            errorMessage = "Speech recognition isn't available on this device."
            return
        }

        val sr = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (_: Exception) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                } else null
            } catch (_: Exception) { null }
        }

        if (sr == null) {
            uiState = EchoWakeUiState.RETRY_OR_ERROR
            errorMessage = "Could not initialize speech recognizer."
            return
        }

        speechRecognizer = sr
        uiState = EchoWakeUiState.LISTENING
        partialText = ""
        errorMessage = null
        rmsLevel = 0f

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                rmsLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                uiState = EchoWakeUiState.PROCESSING
                rmsLevel = 0f
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    partialText = text
                }
            }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                destroyRecognizer()

                if (text.isNotBlank()) {
                    userQuery = text
                    processQuery(text)
                } else {
                    uiState = EchoWakeUiState.RETRY_OR_ERROR
                    errorMessage = "Didn't catch that. Tap below to speak again."
                }
            }
            override fun onError(error: Int) {
                destroyRecognizer()
                val reason = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "Didn't catch that. Tap the mic to speak."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Audio permission required."
                    SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        "Microphone was busy. Tap the mic to speak."
                    else -> "Tap the mic to try speaking again."
                }
                uiState = EchoWakeUiState.RETRY_OR_ERROR
                errorMessage = reason
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
            sr.startListening(intent)
        } catch (_: Exception) {
            destroyRecognizer()
            uiState = EchoWakeUiState.RETRY_OR_ERROR
            errorMessage = "Speech recognizer unavailable. Tap to retry."
        }
    }

    private fun processQuery(query: String) {
        uiState = EchoWakeUiState.PROCESSING

        lifecycleScope.launch {
            // Submit the spoken command directly into existing AskRecallViewModel
            viewModel.submit(query, withAttachment = false)

            // Collect response
            val history = viewModel.history.first { it.isNotEmpty() }
            val lastRecallMsg = history.lastOrNull { it.role == "recall" }

            val response = viewModel.latestSpokenResponse ?: lastRecallMsg?.displayText
            if (!response.isNullOrBlank()) {
                answerText = response
                uiState = EchoWakeUiState.RESPONDING
                speakAnswer(response)
            } else {
                answerText = "Done."
                uiState = EchoWakeUiState.RESPONDING
                speakAnswer(answerText)
            }
        }
    }

    private fun speakAnswer(text: String) {
        isSpeaking = true
        if (!speechOutput.speak(text)) {
            isSpeaking = false
        }
    }

    private fun stopSpeaking() {
        if (isSpeaking) {
            speechOutput.stop()
            isSpeaking = false
        }
    }

    private fun toggleMic() {
        if (uiState == EchoWakeUiState.LISTENING) {
            destroyRecognizer()
            uiState = EchoWakeUiState.RETRY_OR_ERROR
            errorMessage = "Listening paused. Tap to speak."
        } else {
            startListening()
        }
    }

    private fun openFullApp() {
        stopSpeaking()
        destroyRecognizer()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("navigate_to", Routes.ASK_RECALL)
        }
        startActivity(intent)
        finish()
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
        rmsLevel = 0f
    }

    override fun onDestroy() {
        destroyRecognizer()
        stopSpeaking()
        speechOutput.close()

        // Resume background clap monitoring now that EchoWakeActivity has released the mic
        EchoWakeService.resumeMonitoring(this)

        super.onDestroy()
    }
}
