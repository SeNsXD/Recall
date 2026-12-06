package com.recall.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.recall.app.RecallApplication
import com.recall.app.data.VoiceNoteRecorder
import kotlinx.coroutines.launch

/**
 * Records a real audio voice note.
 * It never invokes speech-to-text.
 */
@Composable
fun RecordVoiceNoteButton(
    onMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication

    val recorder = remember {
        VoiceNoteRecorder(context)
    }

    val scope = rememberCoroutineScope()

    var recording by remember {
        mutableStateOf(false)
    }

    var startedAt by remember {
        mutableLongStateOf(0L)
    }

    var elapsed by remember {
        mutableLongStateOf(0L)
    }

    var status by remember {
        mutableStateOf<String?>(null)
    }

    val levels = rememberVoiceLevels(recorder, recording, 8)

    LaunchedEffect(
        recording,
        startedAt
    ) {
        while (recording) {
            elapsed =
                (
                        (System.currentTimeMillis() - startedAt) /
                                1000L
                        ).coerceAtLeast(0L)

            kotlinx.coroutines.delay(500)
        }
    }

    fun start() {
        runCatching {
            recorder.start()

            startedAt =
                System.currentTimeMillis()

            elapsed = 0L
            status = null
            recording = true

        }.onFailure {
            onMessage(
                "Couldn't start recording"
            )
        }
    }

    fun stopAndSave() {

        val result =
            recorder.stop()

        recording = false
        startedAt = 0L
        elapsed = 0L

        if (result == null) {
            status = "Couldn't save voice note"
            onMessage(
                "Couldn't save voice note"
            )
            return
        }

        scope.launch {

            runCatching {

                app.knowledgeRepository.addVoiceNote(
                    result.first,
                    result.second
                )

            }.onSuccess {

                status = "Voice note saved"
                onMessage(
                    "Voice note saved"
                )

            }.onFailure {

                result.first.delete()
                status = "Couldn't save voice note"

                onMessage(
                    "Couldn't save voice note"
                )
            }
        }
    }

    val permission =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {

                start()

            } else {

                onMessage(
                    "Microphone permission is needed to record a voice note"
                )
            }
        }

    DisposableEffect(Unit) {

        onDispose {

            if (recording) {
                recorder.cancel()
            }
        }
    }

    Row(
        verticalAlignment =
            Alignment.CenterVertically,

        horizontalArrangement =
            Arrangement.spacedBy(4.dp)
    ) {

        IconButton(
            onClick = {

                if (recording) {

                    stopAndSave()

                } else if (
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) ==
                    PackageManager.PERMISSION_GRANTED
                ) {

                    start()

                } else {

                    permission.launch(
                        Manifest.permission.RECORD_AUDIO
                    )
                }
            }
        ) {

            Icon(
                imageVector =
                    if (recording) {
                        Icons.Outlined.Stop
                    } else {
                        Icons.Outlined.Mic
                    },

                contentDescription =
                    if (recording) {
                        "Stop and save voice note"
                    } else {
                        "Record voice note"
                    }
            )
        }

        if (recording) {

            Spacer(
                modifier =
                    Modifier.width(2.dp)
            )

            VoiceLevelBars(levels, Modifier.width(44.dp), 22.dp)

            Spacer(modifier = Modifier.width(4.dp))

            Text(
                text =
                    "Recording %d:%02d".format(
                        elapsed / 60,
                        elapsed % 60
                    )
            )
        } else {
            status?.let { message ->
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = message,
                    color = if (message == "Voice note saved") {
                        androidx.compose.material3.MaterialTheme.colorScheme.primary
                    } else {
                        androidx.compose.material3.MaterialTheme.colorScheme.error
                    }
                )
            }
    }
}
}
