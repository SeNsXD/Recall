package com.recall.app.widget

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.recall.app.RecallApplication
import com.recall.app.ui.screens.DropViewModel
import com.recall.app.ui.screens.TemporaryCaptureViewModel
import com.recall.app.ui.theme.RecallTheme

class TemporaryWidgetState(private val saved: SavedStateHandle) : ViewModel() {
    val interruptedImport = saved.get<Boolean>("import_started") == true
    var completed by mutableStateOf(false)
    fun importStarted() { saved["import_started"] = true }
    fun imported() { saved["import_started"] = false; completed = true }
}

/** A private bridge: uses the normal capture validation and atomic private-copy import pipeline. */
class TemporaryClickCaptureActivity : ComponentActivity() {
    companion object { const val EXTRA_VIDEO = "com.recall.app.extra.TEMPORARY_VIDEO" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { RecallTheme {
            val app = application as RecallApplication
            val ready by app.backupReady.collectAsState()
            val recoveryFailed by app.backupRecoveryFailed.collectAsState()
            val capture: TemporaryCaptureViewModel = viewModel()
            val drop: DropViewModel = viewModel()
            val session: TemporaryWidgetState = viewModel()
            val message by drop.message.collectAsState()
            var launched by rememberSaveable { mutableStateOf(false) }
            // True while the system camera-permission dialog is open, so the clean-up effect below does not close this screen.
            var asking by rememberSaveable { mutableStateOf(false) }
            val importing by drop.importing.collectAsState()
            val isVideo = remember { intent.getBooleanExtra(EXTRA_VIDEO, false) }
            val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
                capture.finishCamera(ok)
                if (!ok) finish()
            }
            val videoCamera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
                capture.finishCamera(ok)
                if (!ok) finish()
            }
            fun launchCameraApp() {
                val uri = capture.prepareCamera(isVideo)
                if (uri == null) finish()
                else try { if (isVideo) videoCamera.launch(uri) else camera.launch(uri) } catch (_: Exception) {
                    capture.cameraUnavailable()
                    Toast.makeText(this@TemporaryClickCaptureActivity, "No camera app is available.", Toast.LENGTH_LONG).show()
                    finish()
                }
            }
            val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                asking = false
                if (granted) {
                    launchCameraApp()
                } else {
                    capture.cameraUnavailable()
                    Toast.makeText(this@TemporaryClickCaptureActivity, "Camera permission is required to capture photos.", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            BackHandler(enabled = importing) { /* Finish the atomic import before closing the bridge. */ }
            DisposableEffect(capture) {
                onDispose {
                    if(!isChangingConfigurations) { capture.releaseImport(); capture.clear() }
                }
            }
            LaunchedEffect(ready, recoveryFailed) {
                if (recoveryFailed) { Toast.makeText(this@TemporaryClickCaptureActivity, "Open Recall to recover an interrupted restore first.", Toast.LENGTH_LONG).show(); finish() }
                else if (ready && !launched) {
                    launched = true
                    val hasPerm = androidx.core.content.ContextCompat.checkSelfPermission(
                        this@TemporaryClickCaptureActivity,
                        android.Manifest.permission.CAMERA
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (hasPerm) {
                        launchCameraApp()
                    } else {
                        asking = true
                        permissionLauncher.launch(android.Manifest.permission.CAMERA)
                    }
                }
            }
            LaunchedEffect(session.completed) { if(session.completed) {
                Toast.makeText(this@TemporaryClickCaptureActivity, if (isVideo) "Video kept temporarily" else "Photo kept temporarily", Toast.LENGTH_SHORT).show()
                finish()
            } }
            LaunchedEffect(Unit) {
                // After process death a commit may already have succeeded. Never blindly import twice.
                if(session.interruptedImport) { capture.releaseImport(); capture.clear(); finish() }
            }
            LaunchedEffect(ready, launched, asking, capture.cameraInFlight, capture.validating, capture.chosenImage) {
                if(ready && launched && !asking && !capture.cameraInFlight && !capture.validating && capture.chosenImage == null && !importing && !session.completed) {
                    kotlinx.coroutines.delay(300)
                    if(!asking && !capture.cameraInFlight && !capture.validating && capture.chosenImage == null && !drop.importing.value) {
                        capture.clear(); finish()
                    }
                }
            }
            LaunchedEffect(capture.chosenImage, capture.validating, capture.error) {
                val uri = capture.chosenImage
                if (uri != null && !capture.validating && !importing && !session.interruptedImport && !session.completed) {
                    session.importStarted()
                    capture.holdForImport()
                    drop.importFile(uri, app.temporaryClickPreferences.hours.value * 3_600_000L) {
                        capture.imported()
                        session.imported()
                    }
                } else if (capture.error != null && !capture.validating) {
                    Toast.makeText(this@TemporaryClickCaptureActivity, capture.error, Toast.LENGTH_LONG).show()
                    capture.clear(); finish()
                }
            }
            LaunchedEffect(message) {
                if (message != null) {
                    capture.releaseImport(); capture.clear()
                    Toast.makeText(this@TemporaryClickCaptureActivity, message, Toast.LENGTH_LONG).show()
                    drop.consumeMessage(); finish()
                }
            }
            // No root navigation or sensitive previews are mounted in this activity.
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator()
                    Text(if (importing) (if (isVideo) "Keeping video temporarily…" else "Keeping photo temporarily…") else "Opening camera…")
                }
            }
        } }
    }
}
