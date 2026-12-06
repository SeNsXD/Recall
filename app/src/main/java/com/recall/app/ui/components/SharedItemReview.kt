package com.recall.app.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.recall.app.RecallApplication
import com.recall.app.data.SubscriptionCandidate
import com.recall.app.data.SubscriptionParser
import com.recall.app.data.local.KnowledgeType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** Something another app shared with Recall: text (an email, an order message) or a picture or PDF. */
data class SharedItem(val text: String?, val uri: Uri?)

enum class SharedKind(val label: String) { Subscription("Subscription"), Warranty("Warranty"), Receipt("Receipt") }

/** Reads an ACTION_SEND intent. Returns null for anything Recall can't use. */
fun sharedItemFrom(intent: Intent?): SharedItem? {
    if (intent?.action != Intent.ACTION_SEND) return null
    val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
    val uri = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    else @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
    if (text == null && uri == null) return null
    return SharedItem(text, uri)
}

/**
 * Review card for a shared item. Recall guesses what it is (subscription, warranty or receipt) and fills in
 * what it can read. Nothing is saved until Save is tapped, and the normal manual buttons still work as before.
 */
@Composable
fun SharedItemReview(item: SharedItem, onDone: () -> Unit) {
    val app = LocalContext.current.applicationContext as RecallApplication
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reading by remember(item) { mutableStateOf(true) }
    var busy by remember(item) { mutableStateOf(false) }
    var error by remember(item) { mutableStateOf<String?>(null) }
    var kind by remember(item) { mutableStateOf(SharedKind.Receipt) }
    var title by remember(item) { mutableStateOf("") }
    var amountText by remember(item) { mutableStateOf("") }
    var dateText by remember(item) { mutableStateOf("") }
    var notes by remember(item) { mutableStateOf("") }

    LaunchedEffect(item) {
        val found: SubscriptionCandidate? = withContext(Dispatchers.IO) {
            runCatching {
                if (item.text != null) SubscriptionParser.parse(item.text)
                else item.uri?.let { app.knowledgeRepository.scanSubscriptionImage(it) }
            }.getOrNull()
        }
        val looksLikeSubscription = found != null && (found.amount != null || found.renewsAt != null)
        kind = when {
            looksLikeSubscription -> SharedKind.Subscription
            item.text?.contains("warrant", ignoreCase = true) == true -> SharedKind.Warranty
            else -> SharedKind.Receipt
        }
        found?.let {
            title = it.name
            notes = it.details
            amountText = it.amount?.toString().orEmpty()
            dateText = (it.renewsAt ?: it.expiresAt)?.let { ms ->
                java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
            }.orEmpty()
        }
        reading = false
    }

    fun dateMillis(text: String): Long? {
        if (text.isBlank()) return null
        return LocalDate.parse(text.trim()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun save() {
        val name = title.trim()
        if (name.isBlank()) { error = "Give it a name."; return }
        val date = runCatching { dateMillis(dateText) }.getOrElse { error = "Use the date format YYYY-MM-DD."; return }
        val amount = amountText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
        error = null
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val repo = app.knowledgeRepository
                    when (kind) {
                        SharedKind.Subscription -> repo.saveSubscription(
                            SubscriptionCandidate(name, notes.trim(), amount, renewsAt = date), item.uri)
                        SharedKind.Warranty ->
                            if (item.uri != null) repo.importWarrantyDocument(item.uri, name)
                            else repo.add(KnowledgeType.WARRANTY, name, note = notes.trim().ifBlank { null }, text = item.text, expiresAt = date)
                        SharedKind.Receipt ->
                            if (item.uri != null) repo.importReceipt(item.uri, name)
                            else repo.add(KnowledgeType.RECEIPT, name, note = notes.trim().ifBlank { null }, text = item.text, amount = amount)
                    }
                }
                Toast.makeText(context, "Saved to Library", Toast.LENGTH_SHORT).show()
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                busy = false
                error = "Couldn't save this. Please try again."
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text("Save to Recall") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (reading) {
                    Text("Reading what you shared…", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SharedKind.entries.forEach { k ->
                            RecallFilterChip(label = k.label, selected = kind == k, onClick = { kind = k })
                        }
                    }
                    OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    if (kind != SharedKind.Warranty) OutlinedTextField(amountText, { amountText = it }, label = { Text("Amount (optional)") },
                        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    if (kind != SharedKind.Receipt) OutlinedTextField(dateText, { dateText = it },
                        label = { Text(if (kind == SharedKind.Subscription) "Renews (YYYY-MM-DD)" else "Ends (YYYY-MM-DD)") },
                        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(2.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { save() }, enabled = !reading && !busy) { Text(if (busy) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDone, enabled = !busy) { Text("Cancel") } },
    )
}
