package com.recall.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.recall.app.RecallApplication
import com.recall.app.data.VoiceNoteRecorder
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Voice notes dropped from "Where I put it" are stored as normal voice-note records under this title. */
const val VOICE_DROP_TITLE = "Voice drop note"

/**
 * Live microphone level, newest last, each 0..1. Polls the recorder while [recording]; this is what proves
 * sound is being captured (a flat line means the mic is silent or blocked).
 */
@Composable
fun rememberVoiceLevels(recorder: VoiceNoteRecorder, recording: Boolean, count: Int): List<Float> {
    val levels = remember(count) { mutableStateListOf<Float>().also { l -> repeat(count) { l.add(0f) } } }
    LaunchedEffect(recording) {
        for (i in levels.indices) levels[i] = 0f
        recorder.maxAmplitude() // first read after start is always 0; discard it
        while (recording) {
            delay(70)
            val raw = (recorder.maxAmplitude() / 32767f).coerceIn(0f, 1f)
            val level = kotlin.math.sqrt(raw) // boost quiet speech so it is visible
            levels.removeAt(0)
            levels.add(level)
        }
    }
    return levels
}

/** Scrolling bars that rise and fall with the voice. */
@Composable
fun VoiceLevelBars(levels: List<Float>, modifier: Modifier = Modifier, height: Dp = 48.dp, color: Color = MaterialTheme.colorScheme.primary) {
    Canvas(modifier.height(height)) {
        val n = levels.size
        if (n == 0) return@Canvas
        val gap = 3.dp.toPx()
        val barW = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
        val minH = 4.dp.toPx()
        levels.forEachIndexed { i, l ->
            val h = minH + l * (size.height - minH)
            drawRoundRect(
                color = color.copy(alpha = 0.35f + 0.65f * l),
                topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}

/** Add Location long button, with Snap Placement (photo) and Voice Note circle pills beside it in a single row. */
@Composable
fun ThingsAddActions(onAdd: () -> Unit, onSnap: () -> Unit, onVoice: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrimaryButton("Add Location", onAdd, Modifier.weight(1f), leadingIcon = Icons.Outlined.AddLocationAlt)
        IconPillButton(Icons.Outlined.PhotoCamera, "Snap Placement", onSnap)
        IconPillButton(Icons.Outlined.Mic, "Voice Note", onVoice)
    }
}

/** Record a voice note. Stopping prompts for an optional title; it then appears in [VoiceDropNotesSection]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceDropSheet(onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as RecallApplication
    val recorder = remember { VoiceNoteRecorder(context) }
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var recorded by remember { mutableStateOf<Pair<File, Long>?>(null) }
    var titleText by remember { mutableStateOf("") }

    LaunchedEffect(recording, startedAt) {
        while (recording) {
            elapsed = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(0L)
            delay(500)
        }
    }
    val levels = rememberVoiceLevels(recorder, recording, 36)
    val heardRecently = levels.takeLast(40).any { it > 0.08f }
    val noSound = recording && elapsed >= 3 && !heardRecently
    val ring by animateFloatAsState(if (recording) 1f + (levels.lastOrNull() ?: 0f) * 0.5f else 1f, tween(90), label = "ring")
    DisposableEffect(Unit) {
        onDispose {
            if (recording) recorder.cancel()
            recorded?.first?.delete()
        }
    }

    fun start() {
        runCatching {
            recorder.start()
            startedAt = System.currentTimeMillis()
            elapsed = 0L
            recording = true
            recorded = null
            titleText = ""
        }.onFailure { onMessage("Couldn't start recording") }
    }

    fun stopRecording() {
        val result = recorder.stop()
        recording = false
        if (result == null) {
            onMessage("Couldn't save voice note")
            onDismiss()
            return
        }
        recorded = result
    }

    fun discard() {
        if (recording) {
            recorder.cancel()
            recording = false
        }
        recorded?.first?.delete()
        recorded = null
        onDismiss()
    }

    fun saveNote() {
        val result = recorded ?: return
        saving = true
        val title = titleText.trim().ifEmpty { VOICE_DROP_TITLE }
        scope.launch {
            runCatching { app.knowledgeRepository.addVoiceNote(result.first, result.second, title) }
                .onSuccess {
                    recorded = null
                    onMessage("Voice note saved")
                    onDismiss()
                }
                .onFailure {
                    result.first.delete()
                    recorded = null
                    onMessage("Couldn't save voice note")
                    onDismiss()
                }
            saving = false
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else onMessage("Microphone permission is needed to record a voice note")
    }

    ModalBottomSheet(
        onDismissRequest = { if (!saving) discard() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val currentRecorded = recorded
            if (currentRecorded == null) {
                Text("Voice Drop Note", style = MaterialTheme.typography.titleLarge)
                Text(
                    when {
                        saving -> "Saving…"
                        noSound -> "Recording %d:%02d · no sound detected, check your mic".format(elapsed / 60, elapsed % 60)
                        recording -> "Recording %d:%02d · sound is being captured".format(elapsed / 60, elapsed % 60)
                        else -> "Tap the mic and say where you put it."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (noSound) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (recording) VoiceLevelBars(levels, Modifier.fillMaxWidth().padding(horizontal = 12.dp), 56.dp,
                    if (noSound) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                    if (recording) Box(Modifier.size(72.dp).scale(ring * 1.25f).background(MaterialTheme.colorScheme.error.copy(alpha = 0.22f), CircleShape))
                    FilledIconButton(
                        onClick = {
                            if (recording) stopRecording()
                            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                            else permission.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        enabled = !saving,
                        modifier = Modifier.size(72.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            if (recording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            contentDescription = if (recording) "Stop recording" else "Record voice note",
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                TextButton(onClick = { discard() }, enabled = !saving) { Text("Cancel") }
                Spacer(Modifier.height(8.dp))
            } else {
                val durSec = (currentRecorded.second / 1000L).coerceAtLeast(1L)
                Text("Name your voice note", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Recorded %d:%02d · Title is optional".format(durSec / 60, durSec % 60),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("e.g. Car keys in drawer") },
                    label = { Text("Title (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (!saving) saveNote() }),
                    shape = RoundedCornerShape(14.dp),
                    enabled = !saving,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { discard() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !saving,
                    ) {
                        Text("Discard")
                    }
                    Button(
                        onClick = { saveNote() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !saving,
                    ) {
                        if (saving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text("Save")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** Saved voice drop notes: play/pause or delete. Draws nothing when there are none. */
@Composable
fun VoiceDropNotesSection(onMessage: (String) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as RecallApplication
    val all by app.knowledgeRepository.observe(KnowledgeType.VOICE_NOTE).collectAsState(initial = emptyList())
    val notes = all.filter { it.type == KnowledgeType.VOICE_NOTE.name }
    if (notes.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "VOICE DROP NOTES (${notes.size})",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        notes.forEach { note -> key(note.id) { VoiceDropNoteRow(note, onMessage) } }
    }
}

@Composable
private fun VoiceDropNoteRow(note: KnowledgeEntity, onMessage: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as RecallApplication
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val holder = remember { arrayOfNulls<MediaPlayer>(1) }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { runCatching { holder[0]?.release() }; holder[0] = null } }

    fun toggle() {
        val current = holder[0]
        if (current != null && playing) { runCatching { current.pause() }; playing = false; return }
        runCatching {
            val player = current ?: run {
                val file = app.knowledgeRepository.file(note.filePath ?: error("missing"))
                check(file.isFile)
                MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnCompletionListener { playing = false; runCatching { seekTo(0) } }
                    prepare()
                }.also { holder[0] = it }
            }
            player.start()
            playing = true
        }.onFailure {
            runCatching { holder[0]?.release() }; holder[0] = null; playing = false
            onMessage("Couldn't play this voice note")
        }
    }

    SwipeActionCard(shareKeys = setOf("knowledge-${note.id}"), onMessage = onMessage,
        onShare = note.filePath?.let { path -> { app.knowledgeRepository.file(path).let { f ->
            if (f.isFile) com.recall.app.ui.util.RecallShare.file(app, f, note.title, note.mimeType ?: "audio/mp4", setOf("knowledge-${note.id}"))
            else com.recall.app.ui.util.OpenResult.Failed } } },
        onDelete = { scope.launch { runCatching { app.knowledgeRepository.delete(note.id) } } }, deleteTitle = "this voice note") {
        RecallCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CardUtilityButton(
                    { toggle() },
                    if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    if (playing) "Pause voice note" else "Play voice note",
                    androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Unspecified,
                )
                Column(Modifier.weight(1f)) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(note.note, android.text.format.DateFormat.format("d MMM · h:mm a", note.createdAt).toString()).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
