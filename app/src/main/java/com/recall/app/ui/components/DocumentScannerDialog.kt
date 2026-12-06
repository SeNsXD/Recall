package com.recall.app.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Size
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.recall.app.data.CornerId
import com.recall.app.data.CornerPoint
import com.recall.app.data.DocumentCorners
import com.recall.app.data.DocumentEdgeDetector
import com.recall.app.data.DocumentFilter
import com.recall.app.data.FileRepository
import com.recall.app.data.OcrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Page model supporting non-destructive cropping, visual filters, and lossless rotation. */
data class ScannedPage(
    val id: String = UUID.randomUUID().toString(),
    val rawFile: File,
    val processedFile: File,
    val rotationDegrees: Int = 0,
    val filter: DocumentFilter = DocumentFilter.ENHANCE,
    val corners: DocumentCorners = DocumentCorners.defaultInset()
)

enum class PdfPageSize(val label: String) {
    A4("A4"),
    LETTER("Letter"),
    AUTO("Auto / Receipt")
}

enum class PdfQuality(val label: String, val maxDimension: Int) {
    SCREEN("Screen", 1500),
    PRINT("Print", 2500),
    ARCHIVE("Archive", 3400)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScannerDialog(
    fileRepository: FileRepository,
    folderId: Long? = null,
    onDismiss: () -> Unit,
    onDocumentSaved: (title: String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val pages = remember { mutableStateListOf<ScannedPage>() }
    var inReviewMode by remember { mutableStateOf(false) }
    var selectedPageIndex by remember { mutableIntStateOf(0) }
    var retakePageIndex by remember { mutableStateOf<Int?>(null) }
    var cropAdjustPageIndex by remember { mutableStateOf<Int?>(null) }

    var docTitle by remember {
        val dateStr = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date())
        mutableStateOf("Scan $dateStr")
    }
    var runOcr by remember { mutableStateOf(true) }
    var selectedPageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var selectedQuality by remember { mutableStateOf(PdfQuality.PRINT) }

    var isSaving by remember { mutableStateOf(false) }
    var savingStatus by remember { mutableStateOf("") }
    var isProcessingFilter by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var cameraRetry by remember { mutableIntStateOf(0) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    // Completion / Share Sheet State
    var savedPdfFile by remember { mutableStateOf<File?>(null) }
    var savedPdfTitle by remember { mutableStateOf("") }

    fun discardPages() {
        pages.forEach {
            runCatching { it.rawFile.delete() }
            runCatching { it.processedFile.delete() }
        }
        pages.clear()
    }

    fun requestDismiss() {
        if (isSaving) return
        if (pages.isEmpty() || savedPdfFile != null) {
            discardPages()
            onDismiss()
        } else {
            showDiscardConfirm = true
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (!saved) {
                discardPages()
            }
        }
    }

    val scanDir = remember { File(context.cacheDir, "scans").apply { mkdirs() } }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val rawFile = withContext(Dispatchers.IO) { copyToScanCache(context, uri) }
            if (rawFile == null) {
                errorMessage = "Couldn't add that image"
                return@launch
            }
            val processedFile = File(scanDir, "page_proc_${System.currentTimeMillis()}.jpg")
            val corners = withContext(Dispatchers.IO) { DocumentEdgeDetector.detectCorners(rawFile) }
            withContext(Dispatchers.IO) {
                DocumentEdgeDetector.warpAndFilter(rawFile, processedFile, corners, DocumentFilter.ENHANCE)
            }
            pages.add(ScannedPage(rawFile = rawFile, processedFile = processedFile, corners = corners))
            errorMessage = null
        }
    }

    Dialog(
        onDismissRequest = { requestDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        FullScreenDialogWindow()
        SideEffect {
            val window = ((view as? DialogWindowProvider) ?: (view.parent as? DialogWindowProvider))?.window ?: return@SideEffect
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (!hasCameraPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoCamera,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Camera permission is required to scan documents",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { requestDismiss() }) {
                            Text("Cancel", color = Color.White)
                        }
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Grant Permission")
                        }
                    }
                }
            } else if (cropAdjustPageIndex != null) {
                // 4-CORNER PERSPECTIVE CROP ADJUSTMENT MODE
                val pageIndex = cropAdjustPageIndex!!.coerceIn(0, pages.size - 1)
                val targetPage = pages[pageIndex]

                CropAdjusterScreen(
                    rawFile = targetPage.rawFile,
                    initialCorners = targetPage.corners,
                    onApply = { newCorners ->
                        cropAdjustPageIndex = null
                        coroutineScope.launch {
                            isProcessingFilter = true
                            withContext(Dispatchers.IO) {
                                DocumentEdgeDetector.warpAndFilter(
                                    sourceFile = targetPage.rawFile,
                                    outputFile = targetPage.processedFile,
                                    corners = newCorners,
                                    filter = targetPage.filter
                                )
                            }
                            pages[pageIndex] = targetPage.copy(corners = newCorners)
                            isProcessingFilter = false
                        }
                    },
                    onDismiss = { cropAdjustPageIndex = null }
                )
            } else if (inReviewMode) {
                // REVIEW & COMPILE MODE
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .dialogBarsAndImePadding()
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { inReviewMode = false }, enabled = !isSaving) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to camera", tint = Color.White)
                        }
                        Text(
                            "Review Document (${pages.size} ${if (pages.size == 1) "page" else "pages"})",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = {
                                retakePageIndex = null
                                inReviewMode = false
                            },
                            enabled = !isSaving
                        ) {
                            Icon(Icons.Outlined.AddAPhoto, contentDescription = "Add page", tint = Color.White)
                        }
                    }

                    // Scrollable content area
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (pages.isNotEmpty()) {
                            val validIndex = selectedPageIndex.coerceIn(0, pages.size - 1)
                            val currentPage = pages[validIndex]

                            // Constrained preview of selected page with lossless rotation applied
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 200.dp, max = 290.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF141414)),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(currentPage.processedFile)
                                        .memoryCacheKey("${currentPage.processedFile.absolutePath}_${currentPage.filter}_${currentPage.processedFile.lastModified()}")
                                        .build(),
                                    contentDescription = "Page ${validIndex + 1}",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp)
                                        .rotate(currentPage.rotationDegrees.toFloat()),
                                    contentScale = ContentScale.Fit
                                )

                                if (isProcessingFilter) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.5f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp))
                                    }
                                }

                                // Page Counter Overlay
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.75f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = "${validIndex + 1} / ${pages.size}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // Document Filter Selector Pills (Original, Enhance, B&W, Grayscale)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Filter:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.LightGray,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                DocumentFilter.entries.forEach { f ->
                                    RecallFilterChip(
                                        label = f.label,
                                        selected = currentPage.filter == f,
                                        onClick = {
                                            if (currentPage.filter != f && !isProcessingFilter && !isSaving) {
                                                coroutineScope.launch {
                                                    isProcessingFilter = true
                                                    withContext(Dispatchers.IO) {
                                                        DocumentEdgeDetector.warpAndFilter(
                                                            sourceFile = currentPage.rawFile,
                                                            outputFile = currentPage.processedFile,
                                                            corners = currentPage.corners,
                                                            filter = f
                                                        )
                                                    }
                                                    pages[validIndex] = currentPage.copy(filter = f)
                                                    isProcessingFilter = false
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            // Page Operations Bar (Adjust Crop, Rotate, Retake, Duplicate, Move, Delete)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1E1E1E),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp, horizontal = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PageActionButton(
                                        icon = Icons.Outlined.Crop,
                                        label = "Adjust crop",
                                        enabled = !isSaving && !isProcessingFilter,
                                        onClick = { cropAdjustPageIndex = validIndex }
                                    )

                                    PageActionButton(
                                        icon = Icons.AutoMirrored.Outlined.RotateRight,
                                        label = "Rotate",
                                        enabled = !isSaving && !isProcessingFilter,
                                        onClick = {
                                            val newRot = (currentPage.rotationDegrees + 90) % 360
                                            pages[validIndex] = currentPage.copy(rotationDegrees = newRot)
                                        }
                                    )

                                    PageActionButton(
                                        icon = Icons.Outlined.Replay,
                                        label = "Retake",
                                        enabled = !isSaving && !isProcessingFilter,
                                        onClick = {
                                            retakePageIndex = validIndex
                                            inReviewMode = false
                                        }
                                    )

                                    PageActionButton(
                                        icon = Icons.Outlined.ContentCopy,
                                        label = "Duplicate",
                                        enabled = !isSaving && !isProcessingFilter,
                                        onClick = {
                                            coroutineScope.launch {
                                                val rawCopy = File(scanDir, "raw_${System.currentTimeMillis()}.jpg")
                                                val procCopy = File(scanDir, "proc_${System.currentTimeMillis()}.jpg")
                                                withContext(Dispatchers.IO) {
                                                    currentPage.rawFile.copyTo(rawCopy, overwrite = true)
                                                    currentPage.processedFile.copyTo(procCopy, overwrite = true)
                                                }
                                                val duplicated = currentPage.copy(
                                                    id = UUID.randomUUID().toString(),
                                                    rawFile = rawCopy,
                                                    processedFile = procCopy
                                                )
                                                pages.add(validIndex + 1, duplicated)
                                                selectedPageIndex = validIndex + 1
                                            }
                                        }
                                    )

                                    PageActionButton(
                                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                                        label = "Move left",
                                        enabled = validIndex > 0 && !isSaving && !isProcessingFilter,
                                        onClick = {
                                            if (validIndex > 0) {
                                                val temp = pages[validIndex]
                                                pages[validIndex] = pages[validIndex - 1]
                                                pages[validIndex - 1] = temp
                                                selectedPageIndex = validIndex - 1
                                            }
                                        }
                                    )

                                    PageActionButton(
                                        icon = Icons.AutoMirrored.Outlined.ArrowForward,
                                        label = "Move right",
                                        enabled = validIndex < pages.size - 1 && !isSaving && !isProcessingFilter,
                                        onClick = {
                                            if (validIndex < pages.size - 1) {
                                                val temp = pages[validIndex]
                                                pages[validIndex] = pages[validIndex + 1]
                                                pages[validIndex + 1] = temp
                                                selectedPageIndex = validIndex + 1
                                            }
                                        }
                                    )

                                    PageActionButton(
                                        icon = Icons.Outlined.Delete,
                                        label = "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                        enabled = !isSaving && !isProcessingFilter,
                                        onClick = {
                                            currentPage.rawFile.delete()
                                            currentPage.processedFile.delete()
                                            pages.removeAt(validIndex)
                                            if (pages.isEmpty()) {
                                                inReviewMode = false
                                            } else {
                                                selectedPageIndex = validIndex.coerceAtMost(pages.size - 1)
                                            }
                                        }
                                    )
                                }
                            }

                            // Thumbnail Strip for Multi-Page Navigation
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(pages) { idx, pg ->
                                    val isSelected = idx == validIndex
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp, 72.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { selectedPageIndex = idx }
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(pg.processedFile)
                                                .memoryCacheKey("${pg.processedFile.absolutePath}_${pg.filter}_${pg.processedFile.lastModified()}")
                                                .build(),
                                            contentDescription = "Page ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .rotate(pg.rotationDegrees.toFloat())
                                        )
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .background(Color.Black.copy(alpha = 0.65f))
                                                .fillMaxWidth(),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        // Title Input and OCR Toggle Card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = docTitle,
                                    onValueChange = { docTitle = it },
                                    label = { Text("Document Title", color = Color.LightGray) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = Color.Gray
                                    )
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { runOcr = !runOcr },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = runOcr,
                                        onCheckedChange = { runOcr = it },
                                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                                    )
                                    Column(modifier = Modifier.padding(start = 4.dp)) {
                                        Text("On-device Text Recognition (OCR)", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                        Text("Adds the text to Recall search (on-device)", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                    }
                                }

                                // PDF Page Sizing
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Page size:", style = MaterialTheme.typography.labelMedium, color = Color.LightGray)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PdfPageSize.entries.forEach { size ->
                                            RecallFilterChip(
                                                label = size.label,
                                                selected = selectedPageSize == size,
                                                onClick = { selectedPageSize = size }
                                            )
                                        }
                                    }
                                }

                                // PDF Quality
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Export quality:", style = MaterialTheme.typography.labelMedium, color = Color.LightGray)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PdfQuality.entries.forEach { q ->
                                            RecallFilterChip(
                                                label = q.label,
                                                selected = selectedQuality == q,
                                                onClick = { selectedQuality = q }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (errorMessage != null) {
                            Text(errorMessage.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    // Pinned Bottom Action Buttons: Save PDF / Cancel
                    Surface(
                        color = Color(0xFF121212),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            if (isSaving) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                                    Spacer(Modifier.width(12.dp))
                                    Text(savingStatus, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { requestDismiss() },
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                    ) {
                                        Text("Cancel")
                                    }
                                    Button(
                                        onClick = {
                                            if (pages.isEmpty()) return@Button
                                            isSaving = true
                                            savingStatus = "Compiling PDF..."
                                            coroutineScope.launch {
                                                try {
                                                    val title = docTitle.trim().ifBlank { "Scanned Document" }
                                                    val pdfFile = withContext(Dispatchers.IO) {
                                                        compilePagesToPdf(
                                                            context = context,
                                                            pages = pages,
                                                            title = title,
                                                            pageSize = selectedPageSize,
                                                            quality = selectedQuality
                                                        )
                                                    }

                                                    var ocrText: String? = null
                                                    if (runOcr) {
                                                        savingStatus = "Recognizing text (0 of ${pages.size})..."
                                                        val ocrEngine = OcrEngine(context)
                                                        var completed = 0
                                                        val deferredResults = pages.mapIndexed { i, page ->
                                                            async(Dispatchers.IO) {
                                                                val text = runCatching { ocrEngine.read(page.processedFile) }.getOrDefault("")
                                                                completed++
                                                                withContext(Dispatchers.Main) {
                                                                    savingStatus = "Recognizing text ($completed of ${pages.size})..."
                                                                }
                                                                if (text.isNotBlank()) "[Page ${i + 1}]\n$text" else null
                                                            }
                                                        }
                                                        val parts = deferredResults.awaitAll().filterNotNull()
                                                        if (parts.isNotEmpty()) {
                                                            ocrText = parts.joinToString("\n\n")
                                                            // Auto-suggest smart title if title is still the generic default
                                                            if (title.startsWith("Scan ")) {
                                                                suggestSmartTitle(parts.first())?.let { suggested ->
                                                                    docTitle = suggested
                                                                }
                                                            }
                                                        }
                                                    }

                                                    savingStatus = "Saving to Files..."
                                                    withContext(Dispatchers.IO) {
                                                        fileRepository.import(
                                                            Uri.fromFile(pdfFile),
                                                            title = title,
                                                            description = ocrText,
                                                            folderId = folderId
                                                        )
                                                    }

                                                    saved = true
                                                    savedPdfFile = pdfFile
                                                    savedPdfTitle = title
                                                    isSaving = false
                                                } catch (e: Exception) {
                                                    errorMessage = "Failed to save PDF: ${e.localizedMessage ?: "Unknown error"}"
                                                    isSaving = false
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1.5f).height(48.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                    ) {
                                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Save PDF (${pages.size})")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // LIVE CAMERA CAPTURE MODE
                var imageCapture: ImageCapture? by remember { mutableStateOf(null) }
                val lifecycleOwner = LocalLifecycleOwner.current
                var isCapturing by remember { mutableStateOf(false) }

                Box(modifier = Modifier.fillMaxSize()) {
                    CameraCapturePreview(
                        lifecycleOwner = lifecycleOwner,
                        torchOn = torchOn,
                        retryKey = cameraRetry,
                        onImageCaptureReady = { imageCapture = it },
                        onCameraError = { message ->
                            cameraError = message
                            imageCapture = null
                        }
                    )

                    // Flash feedback effect when capturing
                    AnimatedVisibility(
                        visible = isCapturing,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(modifier = Modifier.fillMaxSize().background(Color.White))
                    }

                    // Top Bar with Close, torch, gallery and page count
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .dialogStatusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { requestDismiss() },
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White)
                            }
                            IconButton(
                                onClick = { torchOn = !torchOn },
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            ) {
                                Icon(
                                    if (torchOn) Icons.Outlined.FlashOff else Icons.Outlined.FlashOn,
                                    contentDescription = if (torchOn) "Turn torch off" else "Turn torch on",
                                    tint = Color.White
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    galleryPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            ) {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Add from gallery", tint = Color.White)
                            }
                            if (pages.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.Black.copy(alpha = 0.75f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.clickable { inReviewMode = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Outlined.Description, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Text(
                                            "${pages.size} ${if (pages.size == 1) "page" else "pages"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Retake Banner Indicator if active
                    retakePageIndex?.let { retakeIdx ->
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .dialogStatusBarsPadding()
                                .padding(top = 56.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Retaking Page ${retakeIdx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = {
                                        retakePageIndex = null
                                        inReviewMode = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text("Cancel", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    // Document Alignment Framing Guide with subtle grid
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.84f)
                            .aspectRatio(0.707f)
                            .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    )

                    // Scanning feedback indicator when detecting edges
                    if (isCapturing) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center),
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.8f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                Text("Detecting edges & perspective...", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    // Bottom Shutter and Review Bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .dialogNavigationBarsPadding()
                            .padding(bottom = 28.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left: Thumbnail of last captured page
                            if (pages.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                                        .clickable { inReviewMode = true }
                                ) {
                                    AsyncImage(
                                        model = pages.last().processedFile,
                                        contentDescription = "Review",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                Spacer(Modifier.size(52.dp))
                            }

                            // Center: Shutter Button
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .border(4.dp, Color.White, CircleShape)
                                    .padding(5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable(enabled = !isCapturing && imageCapture != null) {
                                        val capture = imageCapture ?: return@clickable
                                        isCapturing = true
                                        val rawPhotoFile = File(scanDir, "raw_${System.currentTimeMillis()}.jpg")
                                        val outputOptions = ImageCapture.OutputFileOptions.Builder(rawPhotoFile).build()

                                        capture.takePicture(
                                            outputOptions,
                                            ContextCompat.getMainExecutor(context),
                                            object : ImageCapture.OnImageSavedCallback {
                                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                                    coroutineScope.launch {
                                                        val procFile = File(scanDir, "proc_${System.currentTimeMillis()}.jpg")
                                                        val corners = withContext(Dispatchers.IO) {
                                                            DocumentEdgeDetector.detectCorners(rawPhotoFile)
                                                        }
                                                        withContext(Dispatchers.IO) {
                                                            DocumentEdgeDetector.warpAndFilter(
                                                                sourceFile = rawPhotoFile,
                                                                outputFile = procFile,
                                                                corners = corners,
                                                                filter = DocumentFilter.ENHANCE
                                                            )
                                                        }
                                                        isCapturing = false

                                                        val retakeIdx = retakePageIndex
                                                        if (retakeIdx != null && retakeIdx in pages.indices) {
                                                            pages[retakeIdx] = ScannedPage(
                                                                rawFile = rawPhotoFile,
                                                                processedFile = procFile,
                                                                corners = corners
                                                            )
                                                            retakePageIndex = null
                                                            inReviewMode = true
                                                        } else {
                                                            pages.add(
                                                                ScannedPage(
                                                                    rawFile = rawPhotoFile,
                                                                    processedFile = procFile,
                                                                    corners = corners
                                                                )
                                                            )
                                                        }
                                                    }
                                                }

                                                override fun onError(exception: ImageCaptureException) {
                                                    isCapturing = false
                                                }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.PhotoCamera,
                                    contentDescription = "Capture",
                                    tint = Color.Black,
                                    modifier = Modifier.size(30.dp)
                                )
                            }

                            // Right: Done / Review Button
                            if (pages.isNotEmpty()) {
                                Button(
                                    onClick = { inReviewMode = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text("Done", color = Color.Black, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                Spacer(Modifier.size(52.dp))
                            }
                        }
                    }

                    cameraError?.let { message ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.82f))
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Outlined.PhotoCamera,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Camera unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.LightGray,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = {
                                cameraError = null
                                cameraRetry++
                            }) {
                                Text("Try again")
                            }
                        }
                    }
                }
            }

            // Post-Save Share & Completion Sheet
            savedPdfFile?.let { pdfFile ->
                AlertDialog(
                    onDismissRequest = {
                        onDocumentSaved(savedPdfTitle)
                        onDismiss()
                    },
                    containerColor = Color(0xFF1E1E1E),
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        }
                    },
                    title = { Text("Document Saved", color = Color.White, textAlign = TextAlign.Center) },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "\"$savedPdfTitle.pdf\" is saved in your Files.",
                                color = Color.LightGray,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Document"))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }

                                Button(
                                    onClick = {
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "application/pdf")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        runCatching { context.startActivity(viewIntent) }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open")
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            onDocumentSaved(savedPdfTitle)
                            onDismiss()
                        }) {
                            Text("Done", color = MaterialTheme.colorScheme.primary)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            // "Scan Another" resets the flow
                            pages.clear()
                            savedPdfFile = null
                            inReviewMode = false
                        }) {
                            Text("Scan Another", color = Color.White)
                        }
                    }
                )
            }

            if (showDiscardConfirm) {
                AlertDialog(
                    onDismissRequest = { showDiscardConfirm = false },
                    containerColor = Color(0xFF1E1E1E),
                    title = { Text("Discard scan?", color = Color.White) },
                    text = {
                        Text(
                            "${pages.size} ${if (pages.size == 1) "page" else "pages"} will be deleted.",
                            color = Color.LightGray
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showDiscardConfirm = false
                            discardPages()
                            onDismiss()
                        }) {
                            Text("Discard", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDiscardConfirm = false }) {
                            Text("Keep scanning", color = Color.White)
                        }
                    }
                )
            }
        }
    }
}

/**
 * Interactive 4-corner perspective crop adjuster with draggable pins, grid, and magnified loupe.
 */
@Composable
private fun CropAdjusterScreen(
    rawFile: File,
    initialCorners: DocumentCorners,
    onApply: (DocumentCorners) -> Unit,
    onDismiss: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var corners by remember { mutableStateOf(initialCorners) }
    var activeCorner by remember { mutableStateOf<CornerId?>(null) }
    var touchPosition by remember { mutableStateOf(Offset.Zero) }
    var rawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isDetecting by remember { mutableStateOf(false) }

    LaunchedEffect(rawFile) {
        withContext(Dispatchers.IO) {
            rawBitmap = DocumentEdgeDetector.decodeNormalizedBitmap(rawFile, 1600)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            rawBitmap?.recycle()
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .dialogBarsAndImePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "Cancel", tint = Color.White)
            }
            Text(
                "Adjust Crop & Perspective",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { corners = DocumentCorners.fullImage() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Full", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = {
                        coroutineScope.launch {
                            isDetecting = true
                            val autoCorners = withContext(Dispatchers.IO) {
                                DocumentEdgeDetector.detectCorners(rawFile)
                            }
                            corners = autoCorners
                            isDetecting = false
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Auto", color = primaryColor, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Canvas Area with Draggable Handles and Loupe
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val bm = rawBitmap
            if (bm == null || isDetecting) {
                CircularProgressIndicator(color = Color.White)
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val canvasWidth = constraints.maxWidth.toFloat()
                    val canvasHeight = constraints.maxHeight.toFloat()

                    val bmAspect = bm.width.toFloat() / bm.height.toFloat()
                    val canvasAspect = canvasWidth / canvasHeight

                    val (drawW, drawH, drawLeft, drawTop) = if (bmAspect > canvasAspect) {
                        val dw = canvasWidth
                        val dh = canvasWidth / bmAspect
                        listOf(dw, dh, 0f, (canvasHeight - dh) / 2f)
                    } else {
                        val dh = canvasHeight
                        val dw = canvasHeight * bmAspect
                        listOf(dw, dh, (canvasWidth - dw) / 2f, 0f)
                    }

                    fun toScreen(pt: CornerPoint): Offset =
                        Offset(drawLeft + pt.x * drawW, drawTop + pt.y * drawH)

                    fun toNormalized(screen: Offset): CornerPoint =
                        CornerPoint(
                            ((screen.x - drawLeft) / drawW).coerceIn(0f, 1f),
                            ((screen.y - drawTop) / drawH).coerceIn(0f, 1f)
                        )

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(drawLeft, drawTop, drawW, drawH, corners) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val touchDist = 48.dp.toPx()
                                        val tl = toScreen(corners.topLeft)
                                        val tr = toScreen(corners.topRight)
                                        val br = toScreen(corners.bottomRight)
                                        val bl = toScreen(corners.bottomLeft)

                                        val dists = mapOf(
                                            CornerId.TOP_LEFT to (offset - tl).getDistance(),
                                            CornerId.TOP_RIGHT to (offset - tr).getDistance(),
                                            CornerId.BOTTOM_RIGHT to (offset - br).getDistance(),
                                            CornerId.BOTTOM_LEFT to (offset - bl).getDistance(),
                                        )
                                        val closest = dists.minByOrNull { it.value }
                                        if (closest != null && closest.value <= touchDist * 1.6f) {
                                            activeCorner = closest.key
                                            touchPosition = offset
                                        } else {
                                            activeCorner = null
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val corner = activeCorner ?: return@detectDragGestures
                                        touchPosition += dragAmount
                                        val norm = toNormalized(touchPosition)
                                        corners = corners.copyWithOffset(corner, norm.x, norm.y)
                                    },
                                    onDragEnd = { activeCorner = null },
                                    onDragCancel = { activeCorner = null }
                                )
                            }
                    ) {
                        val imageBitmap = bm.asImageBitmap()
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(drawLeft.toInt(), drawTop.toInt()),
                            dstSize = IntSize(drawW.toInt(), drawH.toInt())
                        )

                        val tl = toScreen(corners.topLeft)
                        val tr = toScreen(corners.topRight)
                        val br = toScreen(corners.bottomRight)
                        val bl = toScreen(corners.bottomLeft)

                        // 1. Shaded overlay outside polygon
                        val cutPath = Path().apply {
                            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                            moveTo(tl.x, tl.y)
                            lineTo(tr.x, tr.y)
                            lineTo(br.x, br.y)
                            lineTo(bl.x, bl.y)
                            close()
                            fillType = PathFillType.EvenOdd
                        }
                        drawPath(cutPath, color = Color.Black.copy(alpha = 0.55f))

                        // 2. Interior 3x3 alignment grid
                        for (i in 1..2) {
                            val frac = i / 3f
                            val topP = Offset(tl.x + (tr.x - tl.x) * frac, tl.y + (tr.y - tl.y) * frac)
                            val botP = Offset(bl.x + (br.x - bl.x) * frac, bl.y + (br.y - bl.y) * frac)
                            drawLine(Color.White.copy(alpha = 0.35f), topP, botP, strokeWidth = 1.dp.toPx())

                            val leftP = Offset(tl.x + (bl.x - tl.x) * frac, tl.y + (bl.y - tl.y) * frac)
                            val rightP = Offset(tr.x + (br.x - tr.x) * frac, tr.y + (br.y - tr.y) * frac)
                            drawLine(Color.White.copy(alpha = 0.35f), leftP, rightP, strokeWidth = 1.dp.toPx())
                        }

                        // 3. Polygon outline
                        val borderPath = Path().apply {
                            moveTo(tl.x, tl.y)
                            lineTo(tr.x, tr.y)
                            lineTo(br.x, br.y)
                            lineTo(bl.x, bl.y)
                            close()
                        }
                        drawPath(borderPath, color = primaryColor, style = Stroke(width = 2.5.dp.toPx()))

                        // 4. Corner Handles
                        listOf(tl, tr, br, bl).forEach { pt ->
                            drawCircle(Color.White, radius = 14.dp.toPx(), center = pt)
                            drawCircle(primaryColor, radius = 11.dp.toPx(), center = pt)
                            drawCircle(Color.White, radius = 3.5.dp.toPx(), center = pt)
                        }
                    }

                    // 5. Magnifier / Loupe Overlay above touch point
                    if (activeCorner != null) {
                        val density = LocalDensity.current
                        val loupeSize = 88.dp
                        val loupePx = with(density) { loupeSize.toPx() }
                        val offsetAbove = with(density) { 70.dp.toPx() }
                        val edgePaddingPx = with(density) { 8.dp.toPx() }

                        val loupeX = (touchPosition.x - (loupePx / 2f)).coerceIn(edgePaddingPx, canvasWidth - loupePx - edgePaddingPx)
                        val loupeY = (touchPosition.y - offsetAbove - (loupePx / 2f)).coerceIn(edgePaddingPx, canvasHeight - loupePx - edgePaddingPx)

                        Surface(
                            modifier = Modifier
                                .offset { IntOffset(loupeX.toInt(), loupeY.toInt()) }
                                .size(loupeSize),
                            shape = CircleShape,
                            color = Color.Black,
                            border = BorderStroke(2.5.dp, Color.White),
                            shadowElevation = 8.dp
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val currentNorm = when (activeCorner) {
                                    CornerId.TOP_LEFT -> corners.topLeft
                                    CornerId.TOP_RIGHT -> corners.topRight
                                    CornerId.BOTTOM_RIGHT -> corners.bottomRight
                                    CornerId.BOTTOM_LEFT -> corners.bottomLeft
                                    null -> CornerPoint(0.5f, 0.5f)
                                }

                                val bmX = currentNorm.x * bm.width
                                val bmY = currentNorm.y * bm.height
                                val zoom = 2.4f

                                val srcW = (size.width / zoom)
                                val srcH = (size.height / zoom)
                                val srcL = (bmX - (srcW / 2f)).toInt().coerceIn(0, bm.width - srcW.toInt().coerceAtLeast(1))
                                val srcT = (bmY - (srcH / 2f)).toInt().coerceIn(0, bm.height - srcH.toInt().coerceAtLeast(1))

                                drawImage(
                                    image = bm.asImageBitmap(),
                                    srcOffset = IntOffset(srcL, srcT),
                                    srcSize = IntSize(srcW.toInt(), srcH.toInt()),
                                    dstOffset = IntOffset(0, 0),
                                    dstSize = IntSize(size.width.toInt(), size.height.toInt())
                                )

                                // Crosshairs
                                val center = Offset(size.width / 2f, size.height / 2f)
                                drawLine(primaryColor, Offset(center.x - 14.dp.toPx(), center.y), Offset(center.x + 14.dp.toPx(), center.y), strokeWidth = 2.dp.toPx())
                                drawLine(primaryColor, Offset(center.x, center.y - 14.dp.toPx()), Offset(center.x, center.y + 14.dp.toPx()), strokeWidth = 2.dp.toPx())
                                drawCircle(primaryColor, radius = 3.dp.toPx(), center = center)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Action Bar
        Surface(color = Color(0xFF141414), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onApply(corners) },
                    modifier = Modifier.weight(1.5f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Apply Crop")
                }
            }
        }
    }
}

@Composable
private fun CameraCapturePreview(
    lifecycleOwner: LifecycleOwner,
    torchOn: Boolean,
    retryKey: Int,
    onImageCaptureReady: (ImageCapture) -> Unit,
    onCameraError: (String) -> Unit
) {
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var camera by remember { mutableStateOf<Camera?>(null) }

    DisposableEffect(retryKey) {
        var disposed = false
        var boundProvider: ProcessCameraProvider? = null
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposed) return@addListener
            try {
                val provider = future.get()
                boundProvider = provider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                // High capture resolution for print-sharp scans
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setTargetResolution(Size(3200, 2400))
                    .build()

                provider.unbindAll()
                val bound = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
                camera = bound
                onImageCaptureReady(imageCapture)
                previewView.setOnTouchListener { _, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        runCatching {
                            val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                            bound.cameraControl.startFocusAndMetering(
                                FocusMeteringAction.Builder(point).build()
                            )
                        }
                    }
                    true
                }
            } catch (t: Throwable) {
                onCameraError(t.localizedMessage ?: "Camera unavailable")
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            camera = null
            previewView.setOnTouchListener(null)
            runCatching { boundProvider?.unbindAll() }
        }
    }

    LaunchedEffect(torchOn, camera) {
        runCatching { camera?.cameraControl?.enableTorch(torchOn) }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { previewView }
    )
}

private fun copyToScanCache(context: Context, uri: Uri): File? {
    return runCatching {
        val dir = File(context.cacheDir, "scans").apply { mkdirs() }
        val file = File(dir, "page_gallery_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        file
    }.getOrNull()
}

private fun decodeBoundedBitmap(file: File, maxDimension: Int = 2400): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / (sampleSize * 2) >= maxDimension || bounds.outHeight / (sampleSize * 2) >= maxDimension) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeFile(file.absolutePath, opts)
}

/**
 * Compiles a list of scanned pages into a PDF with specified page size and quality settings.
 */
private fun compilePagesToPdf(
    context: Context,
    pages: List<ScannedPage>,
    title: String,
    pageSize: PdfPageSize,
    quality: PdfQuality
): File {
    val pdfDocument = PdfDocument()

    try {
        pages.forEachIndexed { index, page ->
            val bitmap = decodeBoundedBitmap(page.processedFile, quality.maxDimension)
            if (bitmap != null) {
                // Apply lossless rotation if any
                val orientedBitmap = if (page.rotationDegrees != 0) {
                    val mat = Matrix().apply { postRotate(page.rotationDegrees.toFloat()) }
                    val rot = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, mat, true)
                    if (rot != bitmap) bitmap.recycle()
                    rot
                } else {
                    bitmap
                }

                val isLandscape = orientedBitmap.width > orientedBitmap.height

                // Base dimensions in points (72 pt per inch)
                val (baseWidth, baseHeight) = when (pageSize) {
                    PdfPageSize.A4 -> if (isLandscape) Pair(842, 595) else Pair(595, 842)
                    PdfPageSize.LETTER -> if (isLandscape) Pair(792, 612) else Pair(612, 792)
                    PdfPageSize.AUTO -> {
                        // Fit to exact aspect ratio of document, standardizing base width to 595 pt
                        val w = 595
                        val h = (595f * (orientedBitmap.height.toFloat() / orientedBitmap.width.toFloat()))
                            .toInt().coerceIn(200, 3600)
                        Pair(w, h)
                    }
                }

                val pageInfo = PdfDocument.PageInfo.Builder(baseWidth, baseHeight, index + 1).create()
                val pdfPage = pdfDocument.startPage(pageInfo)
                val canvas = pdfPage.canvas

                val margin = if (pageSize == PdfPageSize.AUTO) 0f else 16f
                val availW = baseWidth - (margin * 2)
                val availH = baseHeight - (margin * 2)

                val scale = minOf(
                    availW / orientedBitmap.width.toFloat(),
                    availH / orientedBitmap.height.toFloat()
                )
                val scaledW = orientedBitmap.width * scale
                val scaledH = orientedBitmap.height * scale
                val left = margin + (availW - scaledW) / 2f
                val top = margin + (availH - scaledH) / 2f

                val matrix = Matrix().apply {
                    postScale(scale, scale)
                    postTranslate(left, top)
                }
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(orientedBitmap, matrix, paint)

                pdfDocument.finishPage(pdfPage)
                orientedBitmap.recycle()
            }
        }

        val outDir = File(context.cacheDir, "scans").apply { mkdirs() }
        val safeName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { out ->
            pdfDocument.writeTo(out)
        }
        return outFile
    } finally {
        pdfDocument.close()
    }
}

private fun suggestSmartTitle(text: String): String? {
    val lines = text.lines().map { it.trim() }.filter { it.length in 3..40 }
    val keywordLine = lines.firstOrNull { line ->
        val lower = line.lowercase()
        lower.contains("invoice") || lower.contains("receipt") || lower.contains("bill") ||
                lower.contains("tax") || lower.contains("statement") || lower.contains("ticket") ||
                lower.contains("agreement") || lower.contains("contract") || lower.contains("certificate")
    }
    if (keywordLine != null) return keywordLine
    return lines.firstOrNull { line -> line.any { it.isLetter() } }
}

@Composable
private fun PageActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (enabled) tint else Color.Gray.copy(alpha = 0.5f),
            modifier = Modifier.size(20.dp)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) tint else Color.Gray.copy(alpha = 0.5f),
            maxLines = 1
        )
    }
}
