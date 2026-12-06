package com.recall.app.experimental.echowake.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.recall.app.R
import com.recall.app.experimental.echowake.ClapDetector
import com.recall.app.experimental.echowake.ClapSensitivity
import com.recall.app.experimental.echowake.EchoWakePreferences
import com.recall.app.experimental.echowake.EchoWakeService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated Echo Wake settings section in Recall X.
 *
 * Implements:
 * - Master enable/disable toggle (disabled by default)
 * - Microphone permission status and one-tap grant
 * - Background monitoring status badge
 * - Clap sensitivity selector (Low, Medium, High)
 * - Double-clap detection window selector (450ms, 650ms, 850ms)
 * - Activation cooldown selector (2s, 3s, 5s)
 * - Interactive in-app double-clap tester with live audio meter and hit feedback
 * - Clear explanation of Android background permissions and battery considerations
 */
@Composable
fun EchoWakeSettingsSection(
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val preferences = remember { EchoWakePreferences(context) }

    val enabled by preferences.enabled.collectAsState()
    val sensitivity by preferences.sensitivity.collectAsState()
    val windowMs by preferences.detectionWindowMs.collectAsState()
    val cooldownMs by preferences.cooldownMs.collectAsState()

    var micPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] ?: micPermissionGranted
        micPermissionGranted = micOk
        if (micOk) {
            preferences.setEnabled(true)
            EchoWakeService.start(context)
            onMessage("Echo Wake enabled")
        } else {
            preferences.setEnabled(false)
            EchoWakeService.stop(context)
            onMessage("Microphone permission required for Echo Wake")
        }
    }

    // Interactive in-app clap tester state
    var isTesting by remember { mutableStateOf(false) }
    var testAudioLevel by remember { mutableFloatStateOf(0f) }
    var testClap1Hit by remember { mutableStateOf(false) }
    var testDoubleClapHit by remember { mutableStateOf(false) }
    var testStatusText by remember { mutableStateOf("Clap twice into the microphone") }

    LaunchedEffect(isTesting, sensitivity, windowMs, cooldownMs) {
        if (!isTesting) {
            testAudioLevel = 0f
            testClap1Hit = false
            testDoubleClapHit = false
            return@LaunchedEffect
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            isTesting = false
            onMessage("Grant microphone permission to test clap detection")
            return@LaunchedEffect
        }

        withContext(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                ClapDetector.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufSize = maxOf(minBuf, 1024)

            val record = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    ClapDetector.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { isTesting = false }
                return@withContext
            }

            val detector = ClapDetector(
                sensitivity = sensitivity,
                detectionWindowMs = windowMs,
                cooldownMs = cooldownMs,
                onFirstClapDetected = {
                    coroutineScope.launch(Dispatchers.Main) {
                        testClap1Hit = true
                        testDoubleClapHit = false
                        testStatusText = "Clap 1 detected! Waiting for second clap…"
                    }
                },
                onDoubleClapDetected = {
                    coroutineScope.launch(Dispatchers.Main) {
                        testDoubleClapHit = true
                        testStatusText = "Double Clap recognized! Echo Wake triggered."
                    }
                },
                onAudioLevel = { rms ->
                    val norm = (rms / 8000f).coerceIn(0f, 1f)
                    testAudioLevel = norm
                }
            )

            try {
                record.startRecording()
                val buf = ShortArray(ClapDetector.FRAME_SIZE)
                while (isTesting && isActive) {
                    val read = record.read(buf, 0, buf.size)
                    if (read > 0) {
                        detector.processSamples(buf, read)
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { record.stop() } catch (_: Exception) {}
                try { record.release() } catch (_: Exception) {}
            }
        }
    }

    var showPrivacyBatteryDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Section Header with Recall X badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recall Xclusive",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF1E3A8A).copy(alpha = 0.5f),
                border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.4f))
            ) {
                Text(
                    text = "XCLUSIVE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF93C5FD),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        // Recall Xclusive Card Container
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Echo Wake Master Toggle Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1E3A8A).copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_echo_sparkle),
                            contentDescription = "Echo Wake",
                            tint = Color(0xFF60A5FA),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Echo Wake",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (enabled) "Double-clap wake active · Screen off or locked" else "Off · Clap twice to wake Echo assistant",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (enabled) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    Switch(
                        checked = enabled,
                        onCheckedChange = { check ->
                            if (check) {
                                val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    perms.add(Manifest.permission.POST_NOTIFICATIONS)
                                }

                                val allGranted = perms.all {
                                    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                                }

                                if (allGranted) {
                                    preferences.setEnabled(true)
                                    EchoWakeService.start(context)
                                    onMessage("Echo Wake activated")
                                } else {
                                    permissionLauncher.launch(perms.toTypedArray())
                                }
                            } else {
                                preferences.setEnabled(false)
                                EchoWakeService.stop(context)
                                onMessage("Echo Wake turned off")
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF2563EB),
                            uncheckedThumbColor = Color(0xFF64748B),
                            uncheckedTrackColor = Color(0xFF1E293B)
                        )
                    )
                }

        // Monitoring Status Pill & Permission Card (if permission needed)
        if (!micPermissionGranted) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF2D1619),
                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MicOff,
                        contentDescription = null,
                        tint = Color(0xFFF87171),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Microphone permission is required to detect claps.",
                        fontSize = 12.sp,
                        color = Color(0xFFFECACA),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            perms.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        permissionLauncher.launch(perms.toTypedArray())
                    }) {
                        Text("Grant", fontSize = 12.sp, color = Color(0xFF60A5FA), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Detailed settings when enabled
        AnimatedVisibility(visible = enabled) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(10.dp))

                // Sensitivity selector
                Text(
                    text = "CLAP SENSITIVITY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClapSensitivity.entries.forEach { sens ->
                        val selected = sens == sensitivity
                        val bgColor by animateColorAsState(if (selected) Color(0xFF1E3A8A) else Color(0xFF161B26), label = "sensBg")
                        val borderColor by animateColorAsState(if (selected) Color(0xFF3B82F6) else Color(0xFF263248), label = "sensBorder")

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bgColor,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { preferences.setSensitivity(sens) }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = sens.name.lowercase().replaceFirstChar { it.uppercase() },
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) Color(0xFF93C5FD) else Color(0xFFCBD5E1)
                                )
                                Text(
                                    text = when (sens) {
                                        ClapSensitivity.LOW -> "Firmer clap"
                                        ClapSensitivity.MEDIUM -> "Balanced"
                                        ClapSensitivity.HIGH -> "Light clap"
                                    },
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Detection Window selector
                Text(
                    text = "DOUBLE-CLAP WINDOW",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(450L to "Fast (450ms)", 650L to "Normal (650ms)", 850L to "Relaxed (850ms)").forEach { (ms, label) ->
                        val selected = ms == windowMs
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) Color(0xFF1E3A8A) else Color(0xFF161B26),
                            border = BorderStroke(1.dp, if (selected) Color(0xFF3B82F6) else Color(0xFF263248)),
                            modifier = Modifier.weight(1f).clickable { preferences.setDetectionWindowMs(ms) }
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color(0xFF93C5FD) else Color(0xFF94A3B8),
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Cooldown selector
                Text(
                    text = "ACTIVATION COOLDOWN",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(2000L to "2 Seconds", 3000L to "3 Seconds", 5000L to "5 Seconds").forEach { (ms, label) ->
                        val selected = ms == cooldownMs
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) Color(0xFF1E3A8A) else Color(0xFF161B26),
                            border = BorderStroke(1.dp, if (selected) Color(0xFF3B82F6) else Color(0xFF263248)),
                            modifier = Modifier.weight(1f).clickable { preferences.setCooldownMs(ms) }
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color(0xFF93C5FD) else Color(0xFF94A3B8),
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // In-App Interactive Clap Tester Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF111622),
                    border = BorderStroke(1.dp, Color(0xFF2A374E)),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = Color(0xFF60A5FA),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Test Clap Detection",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Spacer(Modifier.weight(1f))
                            FilledTonalButton(
                                onClick = { isTesting = !isTesting },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isTesting) Color(0xFFEF4444) else Color(0xFF2563EB),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(if (isTesting) "Stop" else "Start Test", fontSize = 12.sp)
                            }
                        }

                        if (isTesting) {
                            Spacer(Modifier.height(12.dp))

                            // Audio meter bar
                            LinearProgressIndicator(
                                progress = { testAudioLevel },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = Color(0xFF3B82F6),
                                trackColor = Color(0xFF1E293B)
                            )

                            Spacer(Modifier.height(10.dp))

                            // Clap hit pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (testClap1Hit) Color(0xFF1E3A8A) else Color(0xFF1E293B),
                                    border = BorderStroke(1.dp, if (testClap1Hit) Color(0xFF60A5FA) else Color.Transparent),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Clap 1 " + (if (testClap1Hit) "✓" else "—"),
                                        fontSize = 12.sp,
                                        color = if (testClap1Hit) Color(0xFF93C5FD) else Color(0xFF64748B),
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (testDoubleClapHit) Color(0xFF065F46) else Color(0xFF1E293B),
                                    border = BorderStroke(1.dp, if (testDoubleClapHit) Color(0xFF34D399) else Color.Transparent),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Double Clap " + (if (testDoubleClapHit) "✓" else "—"),
                                        fontSize = 12.sp,
                                        fontWeight = if (testDoubleClapHit) FontWeight.Bold else FontWeight.Normal,
                                        color = if (testDoubleClapHit) Color(0xFF6EE7B7) else Color(0xFF64748B),
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            Text(
                                text = testStatusText,
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8)
                            )
                        } else {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Calibrate and verify your clap rhythm while Recall is open.",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Privacy & Battery Considerations Card
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF131823),
            border = BorderStroke(1.dp, Color(0xFF263248)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showPrivacyBatteryDialog = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF064E3B).copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Privacy & Battery Considerations",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Tap to learn how Echo Wake runs on-device & saves battery",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "Details",
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

    if (showPrivacyBatteryDialog) {
        Dialog(onDismissRequest = { showPrivacyBatteryDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF0F141F),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF064E3B).copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Privacy & Battery",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        EchoWakeInfoItem(
                            title = "100% On-Device & Private",
                            description = "Echo Wake listens exclusively for the distinct acoustic sound of two quick claps. Audio is analyzed in temporary memory and immediately discarded. No voice, sound, or recordings are ever saved or uploaded."
                        )
                        EchoWakeInfoItem(
                            title = "Battery Efficient",
                            description = "Background listening runs at a low-power 16 kHz sample rate with a lightweight filter, ensuring negligible impact on battery life."
                        )
                        EchoWakeInfoItem(
                            title = "Screen-Off & Battery Saver",
                            description = "Device makers (such as Samsung, Xiaomi, or OnePlus) can put background services to sleep when the screen is locked. To ensure claps are detected reliably, set Recall X battery usage to \"Unrestricted\" in app settings."
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                try {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {}
                            }
                        ) {
                            Text("Battery Settings", color = Color(0xFF60A5FA))
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { showPrivacyBatteryDialog = false },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xFF1E3A8A),
                                contentColor = Color.White
                            )
                        ) {
                            Text("Got it")
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun EchoWakeInfoItem(title: String, description: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color(0xFFF1F5F9)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF94A3B8),
            lineHeight = 17.sp
        )
    }
}
