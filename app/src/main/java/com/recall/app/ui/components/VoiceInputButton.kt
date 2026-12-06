package com.recall.app.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.sin

private const val COULDNT_HEAR = "Didn't catch that"
private const val UNAVAILABLE = "Speech input isn't available. You can type instead."
private const val OFFLINE_UNAVAILABLE = "Offline speech recognition isn't available on this device or language. You can type instead."
internal fun voiceFailureMessage(error: Int, onDeviceOnly: Boolean): String = when {
    onDeviceOnly -> OFFLINE_UNAVAILABLE
    error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "No network connection"
    else -> "Speech input isn't available"
}
private val VoiceBlue = Color(0xFF8B96A8)   // was blue; now neutral grey accent for orb/caret
private val VoiceStatus = Color(0xFFC8D2E0)  // was blue-tinted; now near off-white for status text
private val VoiceWhite = Color(0xFFF2F4F8)

/** Controller to trigger voice input programmatically (e.g. for Hands-Free mode). */
class VoiceInputController {
    internal var onStartRequest: (() -> Unit)? = null
    internal var onStopRequest: (() -> Unit)? = null
    var isListening: Boolean by mutableStateOf(false)
        internal set

    fun start() { onStartRequest?.invoke() }
    fun stop() { onStopRequest?.invoke() }
}

/** Speech-to-text button. animated=true uses the in-app listening overlay; other screens retain the system recognizer dialog. */
@Composable fun VoiceInputButton(
    onText: (String) -> Unit,
    animated: Boolean = false,
    modifier: Modifier = Modifier,
    tonal: Boolean = false,
    onStart: () -> Unit = {},
    iconSize: Dp = 24.dp,
    onDeviceOnly: Boolean = false,
    controller: VoiceInputController? = null,
    onDismiss: (() -> Unit)? = null
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val latestOnText by rememberUpdatedState(onText)
    val systemLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onText)
                ?: Toast.makeText(context, COULDNT_HEAR, Toast.LENGTH_SHORT).show()
        }
    }
    fun launchSystemDialog() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Listening… Speak a Recall request. Cancel to return.")
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (onDeviceOnly) {
                intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            systemLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) { Toast.makeText(context, UNAVAILABLE, Toast.LENGTH_SHORT).show() }
    }

    var listening by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    var retry by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableFloatStateOf(0f) }
    var partial by remember { mutableStateOf("") }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var active by remember { mutableStateOf(false) }

    fun release(sr: SpeechRecognizer?) { if (sr != null) Handler(Looper.getMainLooper()).post { runCatching { sr.destroy() } } }
    fun close() {
        active = false; listening = false; processing = false; retry = false; errorMessage = null; level = 0f; partial = ""
        controller?.isListening = false
        val sr = recognizer; recognizer = null; runCatching { sr?.cancel() }; release(sr)
        onDismiss?.invoke()
    }
    fun startListening() {
        if (active) return
        val available = if (onDeviceOnly) Build.VERSION.SDK_INT >= 31 && runCatching {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        }.getOrDefault(false) else SpeechRecognizer.isRecognitionAvailable(context)
        if (!available) {
            active = false
            controller?.isListening = false
            Toast.makeText(context, if (onDeviceOnly) OFFLINE_UNAVAILABLE else UNAVAILABLE, Toast.LENGTH_LONG).show()
            return
        }
        val sr = try {
            if (onDeviceOnly) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
        } catch (_: Exception) {
            Toast.makeText(context, if (onDeviceOnly) OFFLINE_UNAVAILABLE else UNAVAILABLE, Toast.LENGTH_LONG).show()
            return
        }
        recognizer = sr; active = true; listening = true; processing = false; retry = false; errorMessage = null; partial = ""; level = 0f
        controller?.isListening = true
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { processing = true; listening = false }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onPartialResults(partialResults: Bundle?) {
                if (recognizer === sr && active) partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            }
            override fun onResults(results: Bundle?) {
                if (recognizer !== sr || !active) return
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                val finished = recognizer; recognizer = null; active = false; listening = false; processing = false; release(finished)
                controller?.isListening = false
                if (!text.isNullOrBlank()) latestOnText(text) else { retry = true; partial = "" }
            }
            override fun onError(error: Int) {
                if (recognizer !== sr || !active) return
                val failed = recognizer; recognizer = null; active = false; listening = false; processing = false; level = 0f; release(failed)
                controller?.isListening = false
                if (onDeviceOnly && (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER)) {
                    retry = false
                    errorMessage = "Offline speech recognition failed. Check that an offline language pack is available, or type instead."
                    Handler(Looper.getMainLooper()).postDelayed({ if (errorMessage != null) close() }, 2400)
                }
                else if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) { retry = true; partial = "" }
                else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { active = false; Toast.makeText(context, "Allow microphone access to speak, or type instead.", Toast.LENGTH_SHORT).show() }
                else { errorMessage = voiceFailureMessage(error, onDeviceOnly); Handler(Looper.getMainLooper()).postDelayed({ if (errorMessage != null) close() }, 1500) }
            }
        })
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag())
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, java.util.Locale.getDefault().toLanguageTag())
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            if (onDeviceOnly) {
                intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            sr.startListening(intent)
        }
        catch (_: Exception) { recognizer = null; active = false; listening = false; release(sr); Toast.makeText(context, UNAVAILABLE, Toast.LENGTH_SHORT).show() }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else { active = false; controller?.isListening = false; Toast.makeText(context, "Allow microphone access to speak, or type instead.", Toast.LENGTH_SHORT).show() }
    }

    fun startListeningInternal() {
        if (active) return
        onStart()
        if (!animated && !onDeviceOnly) launchSystemDialog()
        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(controller) {
        if (controller != null) {
            controller.onStartRequest = { startListeningInternal() }
            controller.onStopRequest = { close() }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP && active) close() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); val sr = recognizer; recognizer = null; runCatching { sr?.cancel(); sr?.destroy() } }
    }
    BackHandler(enabled = listening || processing || retry || errorMessage != null) { close() }

    IconButton(modifier = modifier, colors = if (tonal) IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = .14f).compositeOver(MaterialTheme.colorScheme.background), contentColor = MaterialTheme.colorScheme.primary) else IconButtonDefaults.iconButtonColors(), onClick = {
        startListeningInternal()
    }) { Icon(Icons.Outlined.Mic, "Speak reminder or message", modifier = Modifier.size(iconSize)) }

    if (listening || processing || retry || errorMessage != null) Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ListeningOverlay(level = level, partial = partial, processing = processing, retry = retry, errorMessage = errorMessage,
            onCancel = ::close, onRetry = { startListening() })
    }
}

@Composable
private fun ListeningOverlay(level: Float, partial: String, processing: Boolean, retry: Boolean, errorMessage: String?, onCancel: () -> Unit, onRetry: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.red < .5f
    val reduceMotion = runCatching { android.provider.Settings.Global.getFloat(androidx.compose.ui.platform.LocalContext.current.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    val transition = rememberInfiniteTransition(label = "listening clock")
    val time by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "motion clock")
    val smooth = androidx.compose.animation.core.animateFloatAsState(level, tween(120), label = "smoothed mic")
    val none = remember { MutableInteractionSource() }
    val pulse by transition.animateFloat(.0f, 1f, infiniteRepeatable(tween(1100)), label = "status pulse")
    val ring1 = time
    val ring2 = (time + .5f) % 1f
    val scale = if (reduceMotion) 1f else 1f + .045f * ((1f - kotlin.math.cos(time * 2f * PI.toFloat())) / 2f)
    val bg = MaterialTheme.colorScheme.background
    val content = MaterialTheme.colorScheme.onBackground
    val status = if (dark) VoiceStatus else Color(0xFF4A5260)
    // The old Modifier.blur only blurred the scrim itself, never the app behind the dialog. Ask the dialog window
    // to blur whatever is behind it instead (Android 12+). Devices without window blur get a firmer scrim.
    val view = LocalView.current
    val ctx = LocalContext.current
    val windowBlur = remember {
        Build.VERSION.SDK_INT >= 31 && runCatching { ctx.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled }.getOrDefault(false)
    }
    SideEffect {
        val window = ((view as? DialogWindowProvider) ?: (view.parent as? DialogWindowProvider))?.window ?: return@SideEffect
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        window.setDimAmount(0f)
        if (windowBlur) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.also { it.blurBehindRadius = 60 }
        }
    }
    val scrim = if (dark) Color(0xFF080A0E).copy(alpha = if (windowBlur) .42f else .88f)
        else Color(0xFFE9EFFA).copy(alpha = if (windowBlur) .5f else .92f)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(scrim))
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.padding(top = 150.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(VoiceBlue.copy(alpha = if (reduceMotion) 1f else .7f + .3f * pulse)))
                Text(if (processing) "Processing…" else if (errorMessage != null) errorMessage else if (retry) "Didn't catch that" else "Listening", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = status)
            }
            Box(Modifier.padding(top = 70.dp).size(200.dp), contentAlignment = Alignment.Center) {
                if (!reduceMotion && !processing && !retry && errorMessage == null) Canvas(Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f
                    for (p in floatArrayOf(ring1, ring2)) {
                        val q = p.coerceIn(0f, 1f)
                        drawCircle(VoiceBlue.copy(alpha = .5f * (1f - q)), radius * (1f + .55f * q), style = Stroke(1.5.dp.toPx()))
                    }
                }
                Box(Modifier.size(200.dp).scale(if (processing || retry || errorMessage != null) 1f else scale).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFD8E0EA), VoiceBlue, Color(0xFF5C6472))))
                    .semantics { contentDescription = if (processing) "Processing" else "Listening" }) {
                    if (!reduceMotion && !processing && !retry && errorMessage == null) Canvas(Modifier.fillMaxSize()) { drawListeningWaves(time, smooth.value) }
                    else if (!retry && errorMessage == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Box(Modifier.size(9.dp).clip(CircleShape).background(Color.White.copy(alpha = .9f))) }
                }
            }
            if (!retry && errorMessage == null) {
                Row(Modifier.fillMaxWidth().padding(top = 64.dp).heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Text(partial.ifBlank { " " }, color = VoiceWhite, fontSize = 26.sp, lineHeight = 32.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.padding(start = 3.dp).width(2.dp).height(26.dp).background(VoiceBlue))
                }
            }
            Spacer(Modifier.weight(1f))
            if (retry) Text("Try again", Modifier.padding(bottom = 16.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onRetry).background(VoiceBlue).padding(horizontal = 28.dp, vertical = 14.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Surface(onClick = onCancel, modifier = Modifier.padding(bottom = 56.dp).height(48.dp), shape = RoundedCornerShape(24.dp), color = Color.Transparent, border = androidx.compose.foundation.BorderStroke(1.dp, content.copy(alpha = .16f))) {
                Box(Modifier.padding(horizontal = 32.dp), contentAlignment = Alignment.Center) { Text("Cancel", color = content.copy(alpha = .9f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { contentDescription = "Cancel voice input" }) }
            }
        }
    }
}



private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawListeningWaves(clock: Float, inputLevel: Float) {
    val centerY = size.height / 2f
    val normalizedAmp = (.12f + .7f * inputLevel).coerceIn(.12f, .82f)
    val scroll = clock * 200f
    val specs = arrayOf(Triple(180f, 38f, .95f), Triple(90f, 28f, .60f), Triple(60f, 20f, .35f))
    val widths = floatArrayOf(3.5f, 3f, 2.5f)
    for (i in specs.indices) {
        val (period, baseAmp, alpha) = specs[i]
        val path = Path(); var x = -size.width
        path.moveTo(x, centerY)
        while (x <= size.width * 2f) {
            val y = centerY + sin(((x + if (i == 1) scroll else -scroll) / period * 2f * PI).toFloat() + i * 1.2f) * baseAmp * normalizedAmp
            path.lineTo(x, y); x += 3f
        }
        drawPath(path, Color.White.copy(alpha = alpha), style = Stroke(widths[i].dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}


