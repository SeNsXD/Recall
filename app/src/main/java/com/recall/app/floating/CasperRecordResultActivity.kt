package com.recall.app.floating

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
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
import java.io.File

/**
 * Preview dialog for Casper screen recordings:
 * - Play and preview the recording with native playback controls
 * - "Save to Snap": imports into Screen Snap with 24-hour expiration
 * - "Share": opens the system share sheet directly
 */
class CasperRecordResultActivity : FragmentActivity() {

    private var unlocked by mutableStateOf(false)
    private var isSaving by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val extraPath = intent.getStringExtra("video_path")
        val uri: Uri? = intent.data
        if (extraPath == null && uri == null) {
            finish()
            return
        }

        val videoFile = (extraPath?.let { File(it) } ?: uri?.path?.let { File(it) })?.takeIf { it.isFile && it.length() > 0L }
        if (videoFile == null) {
            Toast.makeText(this, "Video file not found", Toast.LENGTH_SHORT).show()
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
                        .background(Color.Black.copy(alpha = 0.65f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { if (!isSaving) finish() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (lockOn && !unlocked) {
                        AppLockOverlay(onUnlock = { promptUnlock() }, deviceLockAvailable = true)
                    } else if (ready && unlocked) {
                        VideoResultSheet(
                            videoFile = videoFile,
                            isSaving = isSaving,
                            onSave = { saveToQuickSnap(videoFile) },
                            onShare = { shareVideo(videoFile) },
                            onClose = { finish() }
                        )
                    }
                }
            }
        }
    }

    private fun promptUnlock() {
        AuthHelper.authenticate(
            activity = this,
            title = "Unlock Recall",
            subtitle = "Confirm your identity to view this recording"
        ) { success ->
            if (success) unlocked = true else finish()
        }
    }

    private fun saveToQuickSnap(file: File) {
        if (isSaving) return
        val app = application as RecallApplication
        isSaving = true
        lifecycleScope.launch {
            try {
                val fileUri = Uri.fromFile(file)
                app.knowledgeRepository.importScreenRecording(fileUri, "Screen Recording")
                Toast.makeText(this@CasperRecordResultActivity, "Saved to Screen Snap", Toast.LENGTH_SHORT).show()
                finish()
            } catch (t: Throwable) {
                isSaving = false
                Toast.makeText(this@CasperRecordResultActivity, "Couldn't save to Screen Snap", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun shareVideo(file: File) {
        try {
            val contentUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Share screen recording"))
        } catch (t: Throwable) {
            Toast.makeText(this, "Couldn't share recording", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        CasperService.setHiddenForCapture(false)
        sendBroadcast(Intent(CasperCaptureActivity.ACTION_CAPTURE_FINISHED).setPackage(packageName))
    }
}

@Composable
private fun VideoResultSheet(
    videoFile: File,
    isSaving: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = RecallSurface,
        border = BorderStroke(1.dp, RecallOutline),
        shadowElevation = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* consume clicks */ }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Screen Recording",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = RecallTextPrimary
                    )
                    Text(
                        text = "Preview your recording before saving or sharing",
                        style = MaterialTheme.typography.bodySmall,
                        color = RecallTextSecondary
                    )
                }
                IconButton(onClick = onClose, enabled = !isSaving) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = RecallTextSecondary
                    )
                }
            }

            var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
            var isPlaying by remember { mutableStateOf(true) }
            var currentPosition by remember { mutableLongStateOf(0L) }
            var duration by remember { mutableLongStateOf(0L) }
            var isSeeking by remember { mutableStateOf(false) }
            var seekProgress by remember { mutableFloatStateOf(0f) }

            LaunchedEffect(videoViewRef, isPlaying) {
                while (true) {
                    val vv = videoViewRef
                    if (vv != null && !isSeeking) {
                        currentPosition = vv.currentPosition.toLong().coerceAtLeast(0L)
                        val dur = vv.duration.toLong().coerceAtLeast(0L)
                        if (dur > 0L) duration = dur
                        isPlaying = vv.isPlaying
                    }
                    delay(200L)
                }
            }

            // Video Player
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black,
                border = BorderStroke(1.dp, RecallOutline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 380.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                val vv = videoViewRef ?: return@clickable
                                if (vv.isPlaying) {
                                    vv.pause()
                                    isPlaying = false
                                } else {
                                    vv.start()
                                    isPlaying = true
                                }
                            },
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                val videoView = VideoView(ctx).apply {
                                    setVideoPath(videoFile.absolutePath)
                                    setOnPreparedListener { mp ->
                                        duration = mp.duration.toLong().coerceAtLeast(0L)
                                        mp.isLooping = true
                                        start()
                                        isPlaying = true
                                    }
                                }
                                videoViewRef = videoView
                                val layoutParams = FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    android.view.Gravity.CENTER
                                )
                                addView(videoView, layoutParams)
                            }
                        },
                        onRelease = {
                            videoViewRef?.stopPlayback()
                            videoViewRef = null
                        }
                    )

                    // Modern video control bar inside preview card matching app theme
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(10.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xD910131C),
                        border = BorderStroke(1.dp, Color(0x25FFFFFF)),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatVideoDuration(if (isSeeking) (seekProgress * duration).toLong() else currentPosition),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                )

                                Surface(
                                    onClick = {
                                        val vv = videoViewRef ?: return@Surface
                                        if (vv.isPlaying) {
                                            vv.pause()
                                            isPlaying = false
                                        } else {
                                            vv.start()
                                            isPlaying = true
                                        }
                                    },
                                    shape = CircleShape,
                                    color = RecallAccent,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = Color(0xFF14161C),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = formatVideoDuration(duration),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                )
                            }

                            Slider(
                                value = if (duration > 0) {
                                    if (isSeeking) seekProgress else (currentPosition.toFloat() / duration).coerceIn(0f, 1f)
                                } else 0f,
                                onValueChange = {
                                    isSeeking = true
                                    seekProgress = it
                                },
                                onValueChangeFinished = {
                                    val targetMs = (seekProgress * duration).toInt()
                                    videoViewRef?.seekTo(targetMs)
                                    currentPosition = targetMs.toLong()
                                    isSeeking = false
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = RecallAccent,
                                    activeTrackColor = RecallAccent,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(20.dp)
                            )
                        }
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Save to Snap Button
                Button(
                    onClick = onSave,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecallAccent,
                        contentColor = Color(0xFF14161C)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF14161C)
                        )
                    } else {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Save to Snap", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                // Share Button
                OutlinedButton(
                    onClick = onShare,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RecallOutline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp), tint = RecallTextPrimary)
                    Spacer(Modifier.size(6.dp))
                    Text("Share", color = RecallTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

private fun formatVideoDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

