package com.recall.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.theme.RecallBackground

private val privacyPoints = listOf(
    "100% On-Device & Offline-First" to "Your saved places, passwords, cards, files, scanned documents, receipts, warranties, subscriptions, and reminders are stored and encrypted locally on this device. OCR text recognition and search run completely on-device without cloud AI.",
    "Zero Tracking & No Ads" to "Recall has no telemetry, no tracking analytics, and no advertising frameworks. Your personal information is never collected or sent anywhere.",
    "Zero-Knowledge Cloud Backup (Optional)" to "Google Drive backup is entirely optional. Backups are encrypted locally using AES keys on your phone before uploading, so only you can decrypt them.",
    "Hardware-Backed Protection" to "Protect your password vault, cards, and entire app with biometric authentication (fingerprint/face) and secure Android Keystore encryption.",
    "Complete Data Ownership" to "You can export all your data via Legacy Backup anytime or permanently delete everything from this device with a single action.",
)

/** Settings > Privacy as a full page (it used to be a popup). The wording is the same as the old popup. */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Scaffold(containerColor = RecallBackground) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                ScreenHeader(
                    "Privacy & Security",
                    subtitle = "100% on-device & private by design",
                    onBack = onBack,
                    inlineWithBackTitle = true,
                )
                Spacer(Modifier.height(8.dp))
            }
            items(privacyPoints, key = { it.first }) { (title, text) ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.35f)),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                        Text(text, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}
