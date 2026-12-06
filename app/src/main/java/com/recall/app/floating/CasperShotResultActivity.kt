package com.recall.app.floating

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.recall.app.RecallApplication
import com.recall.app.ui.components.AppLockOverlay
import com.recall.app.ui.components.AuthHelper
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.RecallTheme
import kotlinx.coroutines.launch

/**
 * What happens to a Casper screenshot: only two choices.
 *  - Save to Screen Snap (the screenshot is kept in Screen Snap and its text is read in the background)
 *  - Extract text (reads the text right here so you can copy it)
 * Honors Recall's App Lock like the other capture screens.
 */
class CasperShotResultActivity : FragmentActivity() {

    private var unlocked by mutableStateOf(false)
    private var isSaving by mutableStateOf(false)
    private var isExtracting by mutableStateOf(false)
    private var extractedText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri: Uri? = intent.data
        if (uri == null) {
            finish()
            return
        }

        val app = application as RecallApplication
        val lockOn = app.appLockPreferences.enabled.value
        if (lockOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            promptUnlock()
        } else {
            unlocked = true
        }

        setContent {
            RecallTheme {
                val ready by app.backupReady.collectAsState()
                BackHandler { if (!isSaving) finish() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { if (!isSaving) finish() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (lockOn && !unlocked) {
                        AppLockOverlay(onUnlock = { promptUnlock() }, deviceLockAvailable = true)
                    } else if (ready && unlocked) {
                        ResultSheet(
                            uri = uri,
                            isSaving = isSaving,
                            isExtracting = isExtracting,
                            extractedText = extractedText,
                            onSave = { saveToSnapText(uri) },
                            onExtract = { extractText(uri) },
                            onCopyImage = {
                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                try {
                                    cm.setPrimaryClip(ClipData.newUri(contentResolver, "Screenshot", uri))
                                    Toast.makeText(this@CasperShotResultActivity, "Screenshot copied", Toast.LENGTH_SHORT).show()
                                } catch (_: Exception) {
                                    Toast.makeText(this@CasperShotResultActivity, "Couldn't copy the screenshot", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onShare = { shareScreenshot(uri) },
                            onCopy = {
                                val text = extractedText.orEmpty()
                                if (text.isNotBlank()) {
                                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Extracted text", text))
                                    Toast.makeText(this@CasperShotResultActivity, "Text copied", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onClose = { finish() }
                        )
                    }
                }
            }
        }
    }

    private fun appendToSmartNote(captured: String) {
        if (captured.isBlank()) return
        val app = application as RecallApplication
        lifecycleScope.launch {
            val timeStr = java.text.SimpleDateFormat("MMM dd, yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
            val noteContent = "> " + captured + "\n\n*Captured via Casper on " + timeStr + "*\n"
            app.smartNotesRepository.saveNote(
                com.recall.app.data.local.SmartNoteEntity(
                    title = "Screen Capture (" + timeStr + ")",
                    content = noteContent
                ),
                noteContent
            )
            Toast.makeText(this@CasperShotResultActivity, "Saved to Smart Notes", Toast.LENGTH_SHORT).show()
        }
    }

    private fun promptUnlock() {
        AuthHelper.authenticate(
            activity = this,
            title = "Unlock Recall",
            subtitle = "Confirm your identity to save this screenshot"
        ) { success ->
            if (success) unlocked = true else finish()
        }
    }

    private fun saveToSnapText(uri: Uri) {
        if (isSaving) return
        val app = application as RecallApplication
        isSaving = true
        lifecycleScope.launch {
            try {
                val id = app.knowledgeRepository.importScreenshot(uri, "Screenshot")
                // Read the text in the background so it is searchable in Snap Text
                app.appScope.launch {
                    try { app.knowledgeRepository.extractScreenshotText(id) } catch (_: Exception) {}
                }
                Toast.makeText(this@CasperShotResultActivity, "Saved to Screen Snap", Toast.LENGTH_SHORT).show()
                finish()
            } catch (t: Throwable) {
                isSaving = false
                Toast.makeText(this@CasperShotResultActivity, "Couldn't save the screenshot", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun extractText(uri: Uri) {
        if (isExtracting) return
        val app = application as RecallApplication
        isExtracting = true
        lifecycleScope.launch {
            val text = try {
                app.ocrEngine.readStrict(uri).trim()
            } catch (_: Exception) {
                null
            }
            isExtracting = false
            if (text == null) {
                Toast.makeText(this@CasperShotResultActivity, "Couldn't read the text", Toast.LENGTH_SHORT).show()
            } else {
                extractedText = text
            }
        }
    }

    private fun shareScreenshot(uri: Uri) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, "Screenshot", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(Intent.createChooser(shareIntent, "Share screenshot")) }
            .onFailure { Toast.makeText(this, "Couldn't share the screenshot", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
private fun ResultSheet(
    uri: Uri,
    isSaving: Boolean,
    isExtracting: Boolean,
    extractedText: String?,
    onSave: () -> Unit,
    onExtract: () -> Unit,
    onCopyImage: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onClose: () -> Unit,
    onAddToNote: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = RecallSurface,
        border = BorderStroke(1.dp, RecallOutline),
        modifier = Modifier
            .fillMaxWidth()
            // swallow taps so they don't dismiss the sheet
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Screenshot",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RecallTextPrimary
                )
                IconButton(onClick = onClose, enabled = !isSaving, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = RecallTextSecondary)
                }
            }

            AsyncImage(
                model = uri,
                contentDescription = "Screenshot preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = if (extractedText == null) 260.dp else 140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RecallSurfaceHigh)
            )

            if (extractedText != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RecallSurfaceHigh,
                    border = BorderStroke(1.dp, RecallOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = extractedText.ifBlank { "No text found in this screenshot." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (extractedText.isBlank()) RecallTextSecondary else RecallTextPrimary
                            )
                        }
                        if (extractedText.isNotBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = onAddToNote) {
                                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp), tint = com.recall.app.ui.theme.RecallSmartNotesTint)
                                    Spacer(Modifier.size(4.dp))
                                    Text("Add to Note", color = com.recall.app.ui.theme.RecallSmartNotesTint, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.size(8.dp))
                                TextButton(onClick = onCopy) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = RecallAccent)
                                    Spacer(Modifier.size(6.dp))
                                    Text("Copy", color = RecallAccent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSave,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RecallAccent, contentColor = Color(0xFF14161C)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF14161C))
                    } else {
                        Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Save to Snap", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onExtract,
                    enabled = !isSaving && !isExtracting,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RecallAccent),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    if (isExtracting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = RecallAccent)
                    } else {
                        Icon(Icons.Outlined.TextFields, contentDescription = null, modifier = Modifier.size(18.dp), tint = RecallAccent)
                        Spacer(Modifier.size(6.dp))
                        Text("Extract text", color = RecallAccent, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onCopyImage,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RecallOutline),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp), tint = RecallTextPrimary)
                    Spacer(Modifier.size(6.dp))
                    Text("Copy", color = RecallTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onShare,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RecallOutline),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp), tint = RecallAccent)
                    Spacer(Modifier.size(6.dp))
                    Text("Share", color = RecallAccent, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

