package com.recall.app.capture

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.recall.app.RecallApplication
import com.recall.app.ui.components.AppLockOverlay
import com.recall.app.ui.components.AuthHelper
import com.recall.app.ui.theme.RecallTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * CaptureActivity is Recall's native system share target ("Capture to Recall").
 * It presents a sleek, non-intrusive floating sheet over a translucent backdrop
 * allowing users to capture shared text, links, photos, PDFs, and files directly
 * into Recall's private Shared Vault inbox.
 *
 * Privacy & Security:
 * - Honors Recall's App Lock: if enabled, sets FLAG_SECURE and prompts biometric/device credential authentication.
 * - Entirely offline: zero external network traffic, zero analytics.
 * - Copies shared files into Recall's private app storage before analysis.
 */
class CaptureActivity : FragmentActivity() {

    private var unlocked by mutableStateOf(false)
    private var parsedCapture by mutableStateOf<ParsedCapture?>(null)
    private var isSaving by mutableStateOf(false)
    private var errorMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as RecallApplication
        val lockOn = app.appLockPreferences.enabled.value
        val lockedKeys = app.libraryCardStateRepository.lockedKeys.value
        val documentsLocked = com.recall.app.data.LibraryCardStateRepository.DOCUMENTS_KEY in lockedKeys ||
            com.recall.app.data.SharedVaultRepository.CARD_KEY in lockedKeys
        if (lockOn || documentsLocked) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        if (!lockOn && !documentsLocked) {
            unlocked = true
        } else {
            promptUnlock()
        }

        processIntent(intent)

        setContent {
            val theme by app.appThemePreferences.currentTheme.collectAsState()
            val themeMode by app.appThemePreferences.currentThemeMode.collectAsState()
            val dynamicColor by app.appThemePreferences.currentDynamicColor.collectAsState()
            RecallTheme(theme = theme, themeMode = themeMode, dynamicColor = dynamicColor) {
                val ready by app.backupReady.collectAsState()
                val recoveryFailed by app.backupRecoveryFailed.collectAsState()

                LaunchedEffect(recoveryFailed) {
                    if (recoveryFailed) {
                        Toast.makeText(
                            this@CaptureActivity,
                            "Open Recall to recover an interrupted restore first.",
                            Toast.LENGTH_LONG
                        ).show()
                        finish()
                    }
                }

                BackHandler { if (!isSaving) finish() }

                // Translucent dim backdrop: tapping outside dismisses
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isSaving) finish()
                        },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if ((lockOn || documentsLocked) && !unlocked) {
                        AppLockOverlay(
                            onUnlock = { promptUnlock() },
                            deviceLockAvailable = true
                        )
                    } else if (ready && unlocked) {
                        val capture = parsedCapture
                        if (capture != null && !capture.isEmpty) {
                            CaptureScreen(
                                capture = capture,
                                isSaving = isSaving,
                                errorMessage = errorMessage,
                                onSave = { destination, title, note ->
                                    saveCapture(destination, title, note)
                                },
                                onDismiss = { finish() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        processIntent(intent)
    }

    private fun promptUnlock() {
        AuthHelper.authenticate(
            activity = this,
            title = "Unlock Recall",
            subtitle = "Confirm your identity to capture into Recall"
        ) { success ->
            if (success) {
                unlocked = true
            } else {
                finish()
            }
        }
    }

    private fun processIntent(incomingIntent: Intent?) {
        if (incomingIntent == null) {
            Toast.makeText(this, "Nothing to capture", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val parsed = CaptureParser.parse(incomingIntent, contentResolver)
        if (parsed.isEmpty) {
            Toast.makeText(this, "Nothing to capture from this share", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        parsedCapture = parsed
    }

    private fun saveCapture(
        destination: CaptureDestination,
        title: String,
        note: String?
    ) {
        if (isSaving) return
        val capture = parsedCapture ?: return
        if (capture.hasOversizedItem) {
            errorMessage = "One or more files exceed the 100MB limit"
            return
        }
        val app = application as RecallApplication
        isSaving = true
        errorMessage = null

        lifecycleScope.launch {
            try {
                when (destination) {
                    CaptureDestination.SHARED_VAULT -> {
                        val result = app.sharedVaultRepository.saveCaptureWithDetails(
                            sharedFiles = capture.mediaItems.mapNotNull { item ->
                                item.uri?.let { com.recall.app.data.SharedVaultInput(it, item.displayName, item.mimeType) }
                            },
                            sharedText = capture.text,
                            title = title,
                            description = note,
                        )
                        val destText = when {
                            result.folderNames.size == 1 -> result.folderNames.first()
                            result.folderNames.isNotEmpty() -> result.folderNames.joinToString(", ")
                            else -> "Documents"
                        }
                        val toastMsg = if (result.count == 1) {
                            "Saved to $destText"
                        } else {
                            "Saved ${result.count} items to $destText"
                        }
                        Toast.makeText(this@CaptureActivity, toastMsg, Toast.LENGTH_SHORT).show()
                    }
                    CaptureDestination.NOTE -> {
                        val imagePaths = mutableListOf<String>()
                        withContext(Dispatchers.IO) {
                            for (item in capture.mediaItems) {
                                val uri = item.uri ?: continue
                                val path = app.memoryRepository.importImage(uri)
                                if (path != null) {
                                    imagePaths.add(path)
                                }
                            }
                        }
                        app.memoryRepository.create(
                            title = title,
                            note = note,
                            category = null,
                            images = imagePaths
                        )
                    }

                    CaptureDestination.SNAP_TEXT -> {
                        val primaryMedia = capture.mediaItems.firstOrNull()
                        val uri = primaryMedia?.uri ?: error("No image provided for Snap Text")
                        val screenshotId = app.knowledgeRepository.importScreenshot(uri, title)
                        // Trigger on-device OCR in background so text is immediately extracted and indexed
                        app.appScope.launch {
                            try {
                                app.knowledgeRepository.extractScreenshotText(screenshotId)
                            } catch (_: Exception) {}
                        }
                    }

                    CaptureDestination.FILES -> {
                        withContext(Dispatchers.IO) {
                            if (capture.mediaItems.isNotEmpty()) {
                                for (item in capture.mediaItems) {
                                    val uri = item.uri ?: continue
                                    app.fileRepository.import(
                                        uri = uri,
                                        title = if (capture.mediaItems.size == 1) title else item.displayName,
                                        description = note
                                    )
                                }
                            } else if (capture.hasText) {
                                error("Text cannot be saved as a file")
                            }
                        }
                    }
                }

                if (destination != CaptureDestination.SHARED_VAULT) Toast.makeText(this@CaptureActivity, "Saved to ${destination.label}", Toast.LENGTH_SHORT).show()
                finish()
            } catch (t: Throwable) {
                isSaving = false
                errorMessage = t.localizedMessage ?: "Failed to save capture"
            }
        }
    }
}
