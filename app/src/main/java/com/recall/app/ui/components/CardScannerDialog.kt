package com.recall.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.util.Size
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.recall.app.data.CardColorExtractor
import com.recall.app.data.SecureCardDraft
import com.recall.app.data.SecureCardParser
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Live card scanner. Shows the camera with a card-shaped guide. When the same card number reads
 * correctly on several frames in a row, it hands the details back automatically. No photo is saved.
 */
@Composable
fun CardScannerDialog(
    onFound: (SecureCardDraft) -> Unit,
    onEnterManually: () -> Unit,
    onCancel: () -> Unit,
    /** Back-of-card mode: reads the bank address and details instead of the front details. */
    back: Boolean = false,
    backKind: com.recall.app.data.SecureCardKind? = null,
    onFoundBack: (com.recall.app.data.SecureCardBack) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var denied by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(if (back) "Show the back of your card inside the frame" else "Hold your card still inside the frame") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
    }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (granted) LiveCameraPreview(lifecycleOwner, back, backKind, onStatus = { status = it }, onFound = onFound, onFoundBack = onFoundBack)

            Box(
                Modifier.align(Alignment.Center).fillMaxWidth(0.86f).aspectRatio(1.586f)
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)),
            )
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 56.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(status, color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (denied) Text("Allow the camera in Android settings to scan a card.", color = Color.White, textAlign = TextAlign.Center)
                if (!back) TextButton(onClick = onEnterManually) { Text("Enter manually", color = Color.White) }
                TextButton(onClick = onCancel) { Text("Cancel", color = Color.White) }
            }
        }
    }
}

@Composable
private fun LiveCameraPreview(
    lifecycleOwner: LifecycleOwner,
    back: Boolean,
    backKind: com.recall.app.data.SecureCardKind?,
    onStatus: (String) -> Unit,
    onFound: (SecureCardDraft) -> Unit,
    onFoundBack: (com.recall.app.data.SecureCardBack) -> Unit,
) {
    val latestStatus by rememberUpdatedState(onStatus)
    val latestFound by rememberUpdatedState(onFound)
    val latestFoundBack by rememberUpdatedState(onFoundBack)
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val providerHolder = remember { arrayOfNulls<ProcessCameraProvider>(1) }
    val analyzer = remember {
        CardFrameAnalyzer(
            onStatus = { s -> latestStatus(s) },
            onFound = { d -> latestFound(d) },
            back = back,
            backKind = backKind,
            onFoundBack = { b -> latestFoundBack(b) },
        )
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                val provider = future.get()
                providerHolder[0] = provider
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                // Default analysis size (640x480) is too small to read card digits, so ask for Full HD.
                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(analysisExecutor, analyzer) }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
    )

    DisposableEffect(Unit) {
        onDispose {
            providerHolder[0]?.unbindAll()
            analysisExecutor.shutdown()
        }
    }
}

/** Reads each frame with ML Kit. Only a card number that repeats on consecutive frames counts. */
@OptIn(ExperimentalGetImage::class)
private class CardFrameAnalyzer(
    private val onStatus: (String) -> Unit,
    private val onFound: (SecureCardDraft) -> Unit,
    private val back: Boolean = false,
    private val backKind: com.recall.app.data.SecureCardKind? = null,
    private val onFoundBack: (com.recall.app.data.SecureCardBack) -> Unit = {},
) : ImageAnalysis.Analyzer {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val busy = AtomicBoolean(false)
    private val finished = AtomicBoolean(false)
    private val hits = mutableMapOf<String, Int>()
    private var misses = 0

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val media = imageProxy.image
        if (finished.get() || media == null || !busy.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        val image = InputImage.fromMediaImage(media, imageProxy.imageInfo.rotationDegrees)
        recognizer.process(image)
            .addOnSuccessListener { result -> if (back) onBackText(SecureCardParser.parseBack(result.text, backKind)) else onText(SecureCardParser.parse(result.text), imageProxy) }
            .addOnCompleteListener {
                busy.set(false)
                imageProxy.close()
            }
    }

    /** The same back details read on two frames count as found, so one blurry frame can't fill in wrong details. */
    private fun onBackText(back: com.recall.app.data.SecureCardBack) {
        if (back.address.isBlank()) {
            onStatus("Show the back of your card inside the frame")
            return
        }
        val key = back.address.take(30)
        val count = (hits[key] ?: 0) + 1
        hits[key] = count
        if (count >= REQUIRED_READS && finished.compareAndSet(false, true)) onFoundBack(back)
        else onStatus("Reading the back. Hold still…")
    }

    private fun onText(draft: SecureCardDraft, frame: ImageProxy) {
        val number = SecureCardParser.compact(draft.number) // spacing can differ between frames
        if (draft.kind == null || number.isBlank()) {
            // A single blurry frame should not throw away earlier good reads.
            if (++misses > MAX_MISSES) hits.clear()
            onStatus("Hold your card still inside the frame")
            return
        }
        misses = 0
        val count = (hits[number] ?: 0) + 1
        hits[number] = count
        if (count >= REQUIRED_READS && finished.compareAndSet(false, true)) {
            // The card's own colour, read once from this last frame, so the saved card wears it.
            val accent = runCatching { CardColorExtractor.dominant(frame.toBitmap()) }.getOrDefault(0)
            onFound(draft.copy(accent = accent))
        } else {
            onStatus("Found your ${draft.kind.label}. Hold still…")
        }
    }

    private companion object {
        // The same number read twice (frames need not be back to back) is reliable enough:
        // card numbers are validated (Luhn / fixed formats) before they count.
        const val REQUIRED_READS = 2
        const val MAX_MISSES = 20
    }
}
