package com.recall.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.recall.app.data.FileRepository
import com.recall.app.data.OcrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PendingMlKitScan(
    val pdfUri: Uri?,
    val pageImageUris: List<Uri>,
    val pageCount: Int,
    val suggestedTitle: String,
)

/**
 * Launches Google ML Kit Document Scanner (auto edge detection, perspective deskew, filters,
 * multi-page PDF export, and gallery import). If Google Play Services scanner is unavailable
 * or fails to start, invokes [onFallbackToInApp] seamlessly so the in-app CameraX scanner takes over.
 */
@Composable
fun rememberMlKitDocumentScanner(
    fileRepository: FileRepository,
    folderId: Long?,
    onFallbackToInApp: () -> Unit,
    onSaved: (title: String) -> Unit,
    onMessage: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingScan by remember { mutableStateOf<PendingMlKitScan?>(null) }
    var docTitle by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    val scannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(24)
            .setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
            )
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
    }
    val scannerClient = remember(scannerOptions) {
        GmsDocumentScanning.getClient(scannerOptions)
    }

    val intentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        if (activityResult.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
        if (scanResult == null) {
            onMessage("Scan cancelled or returned no pages")
            return@rememberLauncherForActivityResult
        }
        val pdf = scanResult.pdf
        val pages = scanResult.pages.orEmpty().map { it.imageUri }
        val pageCount = pdf?.pageCount ?: pages.size
        if (pdf?.uri == null && pages.isEmpty()) {
            onMessage("No pages were scanned")
            return@rememberLauncherForActivityResult
        }
        val defaultTitle = "Scan ${SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())}"
        docTitle = defaultTitle
        pendingScan = PendingMlKitScan(
            pdfUri = pdf?.uri,
            pageImageUris = pages,
            pageCount = pageCount.coerceAtLeast(1),
            suggestedTitle = defaultTitle,
        )
    }

    pendingScan?.let { scan ->
        val cs = MaterialTheme.colorScheme
        AlertDialog(
            onDismissRequest = { if (!saving) pendingScan = null },
            containerColor = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Save scanned PDF",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface,
                        )
                        Surface(
                            shape = CircleShape,
                            color = cs.secondaryContainer,
                        ) {
                            Text(
                                text = "${scan.pageCount} ${if (scan.pageCount == 1) "page" else "pages"} \u00B7 PDF",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = docTitle,
                        onValueChange = { if (it.length <= 80) docTitle = it },
                        label = { Text("Document name") },
                        placeholder = { Text(scan.suggestedTitle) },
                        singleLine = true,
                        enabled = !saving,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceContainer,
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Saved as a high-clarity PDF directly in your Documents vault.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    onClick = {
                        saving = true
                        val finalTitle = docTitle.trim().ifBlank { scan.suggestedTitle }
                        scope.launch {
                            val result = persistMlKitScan(
                                context = context,
                                fileRepository = fileRepository,
                                scan = scan,
                                title = finalTitle,
                                folderId = folderId,
                            )
                            saving = false
                            if (result.isSuccess) {
                                pendingScan = null
                                onSaved(finalTitle)
                            } else {
                                onMessage("Couldn't save scanned PDF. Please try again.")
                            }
                        }
                    },
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = cs.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Saving…", fontWeight = FontWeight.Bold)
                    } else {
                        Text("Save PDF", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !saving,
                    onClick = { pendingScan = null },
                ) {
                    Text("Discard", color = cs.onSurfaceVariant)
                }
            },
        )
    }

    return remember(context, scannerClient, intentLauncher, onFallbackToInApp) {
        {
            val activity = context.findHostActivity()
            if (activity == null) {
                onFallbackToInApp()
            } else {
                scannerClient.getStartScanIntent(activity)
                    .addOnSuccessListener { intentSender ->
                        try {
                            (context.applicationContext as? com.recall.app.RecallApplication)
                                ?.protectedSessionManager
                                ?.markTransientSystemFlow()
                            intentLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                        } catch (_: Exception) {
                            onFallbackToInApp()
                        }
                    }
                    .addOnFailureListener {
                        onFallbackToInApp()
                    }
            }
        }
    }
}

private suspend fun persistMlKitScan(
    context: Context,
    fileRepository: FileRepository,
    scan: PendingMlKitScan,
    title: String,
    folderId: Long?,
): Result<Long> = withContext(Dispatchers.IO) {
    runCatching {
        var tempBuiltPdf: File? = null
        try {
            val targetPdfUri: Uri = scan.pdfUri ?: run {
                val built = buildPdfFromImageUris(context, scan.pageImageUris)
                tempBuiltPdf = built
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", built)
            }

            // Optional on-device OCR summary from the scanned pages for crisp searchability.
            val ocrEngine = OcrEngine(context)
            val ocrSnippet = buildString {
                for (pageUri in scan.pageImageUris.take(6)) {
                    val bmp = decodeScaledBitmap(context, pageUri, maxDim = 1800) ?: continue
                    try {
                        val text = runCatching { ocrEngine.readBitmap(bmp) }.getOrNull().orEmpty().trim()
                        if (text.isNotEmpty()) {
                            if (isNotEmpty()) append("\n\n")
                            append(text)
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
            }.take(4000).ifBlank { null }

            fileRepository.import(
                uri = targetPdfUri,
                title = title,
                description = ocrSnippet,
                folderId = folderId,
                indexForSearch = true,
                mimeTypeHint = "application/pdf",
            )
        } finally {
            tempBuiltPdf?.delete()
        }
    }
}

private fun buildPdfFromImageUris(context: Context, uris: List<Uri>): File {
    val pdfDir = File(context.cacheDir, "mlkit_scans").apply { mkdirs() }
    val outFile = File(pdfDir, "scan_${System.currentTimeMillis()}.pdf")
    val document = PdfDocument()
    try {
        uris.forEachIndexed { idx, uri ->
            val bitmap = decodeScaledBitmap(context, uri, maxDim = 2400) ?: return@forEachIndexed
            try {
                val pageWidth = 1240
                val pageHeight = ((bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)) * pageWidth)
                    .toInt()
                    .coerceIn(600, 2600)
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                val page = document.startPage(pageInfo)
                val canvas: Canvas = page.canvas
                canvas.drawColor(AndroidColor.WHITE)
                canvas.drawBitmap(bitmap, null, Rect(0, 0, pageWidth, pageHeight), null)
                document.finishPage(page)
            } finally {
                bitmap.recycle()
            }
        }
        FileOutputStream(outFile).use { document.writeTo(it) }
    } finally {
        document.close()
    }
    return outFile
}

private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
