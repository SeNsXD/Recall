package com.recall.app.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** Uses a voice explicitly marked as local by Android. Echo never selects a network-required voice. */
internal class EchoSpeechOutput(context: Context) {
    private val appContext = context.applicationContext
    private val _available = MutableStateFlow(false)
    val available = _available.asStateFlow()
    private val _speaking = MutableStateFlow(false)
    val speaking = _speaking.asStateFlow()
    private var selectedVoice: Voice? = null
    private var engine: TextToSpeech? = null
    private var speechRate: Float = 1.0f
    private var preferredVoiceName: String? = null

    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: Any? = null

    var onDoneSpeaking: (() -> Unit)? = null
    var onAudioFocusLost: (() -> Unit)? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
        ) {
            stop()
            onAudioFocusLost?.invoke()
        }
    }

    init {
        engine = TextToSpeech(appContext) { status ->
            val tts = engine ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            applyVoiceSelection(tts)
            tts.setSpeechRate(speechRate)
            _available.value = selectedVoice != null
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _speaking.value = true }
                override fun onDone(utteranceId: String?) {
                    _speaking.value = false
                    abandonAudioFocus()
                    onDoneSpeaking?.invoke()
                }
                override fun onError(utteranceId: String?) {
                    _speaking.value = false
                    abandonAudioFocus()
                }
            })
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val playbackAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(playbackAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = request
            am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (focusRequest as? AudioFocusRequest)?.let { am.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusChangeListener)
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 2.0f)
        runCatching { engine?.setSpeechRate(speechRate) }
    }

    fun setPreferredVoice(name: String?) {
        preferredVoiceName = name?.trim()?.takeIf { it.isNotEmpty() }
        engine?.let { applyVoiceSelection(it) }
    }

    private fun applyVoiceSelection(tts: TextToSpeech) {
        val language = Locale.getDefault().language
        val offlineVoices = runCatching {
            tts.voices.orEmpty().filter { !it.isNetworkConnectionRequired }
        }.getOrDefault(emptyList())

        val chosen = if (!preferredVoiceName.isNullOrBlank()) {
            offlineVoices.firstOrNull { it.name == preferredVoiceName }
                ?: pickDefaultVoice(offlineVoices, language)
        } else {
            pickDefaultVoice(offlineVoices, language)
        }

        if (chosen != null && runCatching { tts.voice = chosen; true }.getOrDefault(false)) {
            selectedVoice = chosen
            _available.value = true
        }
    }

    private fun pickDefaultVoice(offlineVoices: List<Voice>, language: String): Voice? {
        return offlineVoices.asSequence()
            .filter { it.locale.language == language }
            .sortedWith(compareByDescending<Voice> { it.locale == Locale.getDefault() }.thenByDescending { it.quality })
            .firstOrNull() ?: offlineVoices.firstOrNull()
    }

    fun getAvailableOfflineVoices(): List<Voice> {
        val tts = engine ?: return emptyList()
        val language = Locale.getDefault().language
        return runCatching {
            tts.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired && it.locale.language == language }
                .sortedBy { it.name }
        }.getOrDefault(emptyList())
    }

    fun speak(text: String): Boolean {
        val tts = engine ?: return false
        if (!_available.value || selectedVoice == null || text.isBlank()) return false
        requestAudioFocus()
        val result = runCatching {
            tts.setSpeechRate(speechRate)
            tts.speak(text.take(MAX_SPOKEN_CHARACTERS), TextToSpeech.QUEUE_FLUSH, null, "echo-${System.nanoTime()}")
        }.getOrDefault(TextToSpeech.ERROR)
        if (result != TextToSpeech.SUCCESS) {
            abandonAudioFocus()
            return false
        }
        return true
    }

    fun stop() {
        runCatching { engine?.stop() }
        abandonAudioFocus()
        _speaking.value = false
    }

    fun close() {
        stop()
        runCatching { engine?.shutdown() }
        engine = null
        selectedVoice = null
        _available.value = false
        _speaking.value = false
        onDoneSpeaking = null
        onAudioFocusLost = null
    }

    private companion object { const val MAX_SPOKEN_CHARACTERS = 3_000 }
}
