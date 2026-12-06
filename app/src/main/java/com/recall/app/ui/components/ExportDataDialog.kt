package com.recall.app.ui.components

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import com.recall.app.RecallApplication
import com.recall.app.data.export.DataExporter
import com.recall.app.data.export.ExportItem
import com.recall.app.data.local.KnowledgeType
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.util.RecallShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF Report", "pdf", "application/pdf"),
    CSV("CSV Spreadsheet", "csv", "text/csv"),
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ExportDataDialog(
    initialCategory: String? = null,
    onDismiss: () -> Unit,
    onMessage: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val recall = context.applicationContext as RecallApplication
    val scope = rememberCoroutineScope()

    val categories = listOf("All", "Warranties", "Receipts", "Subscriptions", "Notes", "Things", "Reminders", "Files")
    var selectedCategory by remember {
        mutableStateOf(
            when (initialCategory?.lowercase(Locale.ROOT)) {
                "warranty", "warranties" -> "Warranties"
                "receipt", "receipts" -> "Receipts"
                "subscription", "subscriptions" -> "Subscriptions"
                "note", "notes", "sticky notes" -> "Notes"
                "thing", "things", "where i put it" -> "Things"
                "reminder", "reminders" -> "Reminders"
                "file", "files" -> "Files"
                else -> "All"
            }
        )
    }

    var selectedFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var includeSensitive by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingSaveBytes by remember { mutableStateOf<ByteArray?>(null) }

    // Launcher for saving through system file picker
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri ->
        if (uri != null && pendingSaveBytes != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(pendingSaveBytes!!)
                    }
                }.onSuccess {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Saved successfully", Toast.LENGTH_SHORT).show()
                        pendingSaveBytes = null
                        onDismiss()
                    }
                }.onFailure {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Failed to save file", Toast.LENGTH_SHORT).show()
                        pendingSaveBytes = null
                    }
                }
            }
        } else {
            pendingSaveBytes = null
        }
    }

    fun handleSensitiveToggle() {
        if (!includeSensitive) {
            if (activity != null) {
                AuthHelper.authenticate(
                    activity,
                    title = "Export Sensitive Data",
                    subtitle = "Confirm your identity to include passwords and locked items"
                ) { success ->
                    if (success) {
                        includeSensitive = true
                    } else {
                        Toast.makeText(context, "Authentication failed. Sensitive items excluded.", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                includeSensitive = true
            }
        } else {
            includeSensitive = false
        }
    }

    suspend fun collectItems(cat: String): List<ExportItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<ExportItem>()
        when (cat) {
            "Notes" -> {
                val list = recall.database.memoryDao().observeAll().first()
                list.forEach { m ->
                    val photo = m.images().firstOrNull()?.let { File(recall.filesDir, it) }
                    items.add(ExportItem(
                        id = m.id,
                        category = "Sticky Notes",
                        title = m.title,
                        notes = m.note,
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(m.createdAt)),
                        imageFile = photo,
                        isSensitive = m.locked
                    ))
                }
            }
            "Things" -> {
                val list = recall.database.thingDao().observeAll().first()
                list.forEach { t ->
                    val photo = t.photoPath?.let { File(recall.filesDir, it) }
                    items.add(ExportItem(
                        id = t.id,
                        category = "Where I Put It",
                        title = t.name,
                        details = t.location,
                        notes = t.note,
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t.createdAt)),
                        imageFile = photo,
                        isSensitive = false
                    ))
                }
            }
            "Reminders" -> {
                val list = recall.database.reminderDao().observeAll().first()
                list.forEach { r ->
                    items.add(ExportItem(
                        id = r.id,
                        category = "Reminders",
                        title = r.title,
                        details = "Scheduled: ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(r.scheduledAt))}",
                        notes = r.note,
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(r.createdAt)),
                        isSensitive = false
                    ))
                }
            }
            "Warranties" -> {
                val list = recall.database.knowledgeDao().observeAll().first().filter { it.type == KnowledgeType.WARRANTY.name }
                list.forEach { k ->
                    val img = k.filePath?.let { File(recall.filesDir, it) }
                    val expiry = k.expiresAt?.let { "Expires: ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it))}" }
                    items.add(ExportItem(
                        id = k.id,
                        category = "Warranties",
                        title = k.title,
                        details = listOfNotNull(k.note, expiry).joinToString(" · "),
                        amount = k.amount?.let { "$it" },
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(k.createdAt)),
                        imageFile = img,
                        isSensitive = false
                    ))
                }
            }
            "Receipts" -> {
                val list = recall.database.knowledgeDao().observeAll().first().filter { it.type == KnowledgeType.RECEIPT.name }
                list.forEach { k ->
                    val img = k.filePath?.let { File(recall.filesDir, it) }
                    items.add(ExportItem(
                        id = k.id,
                        category = "Receipts",
                        title = k.title,
                        details = k.note,
                        amount = k.amount?.let { "$it" },
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(k.createdAt)),
                        imageFile = img,
                        isSensitive = false
                    ))
                }
            }
            "Subscriptions" -> {
                val list = recall.database.knowledgeDao().observeAll().first().filter { it.type == KnowledgeType.SUBSCRIPTION.name }
                list.forEach { k ->
                    val img = k.filePath?.let { File(recall.filesDir, it) }
                    val renews = k.renewsAt?.let { "Renews: ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it))}" }
                    items.add(ExportItem(
                        id = k.id,
                        category = "Subscriptions",
                        title = k.title,
                        details = listOfNotNull(k.note, renews).joinToString(" · "),
                        amount = k.amount?.let { "$it" },
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(k.createdAt)),
                        imageFile = img,
                        isSensitive = false
                    ))
                }
            }
            "Files" -> {
                val list = recall.database.fileDao().observeAll().first()
                list.forEach { f ->
                    val fileObj = File(recall.filesDir, f.filePath)
                    items.add(ExportItem(
                        id = f.id,
                        category = "Files",
                        title = f.displayName,
                        details = "${f.mimeType ?: "File"} · ${f.sizeBytes / 1024} KB",
                        notes = f.description,
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(f.createdAt)),
                        imageFile = if (f.mimeType?.startsWith("image/") == true) fileObj else null,
                        isSensitive = false
                    ))
                }
            }
            "All" -> {
                listOf("Notes", "Things", "Reminders", "Receipts", "Warranties", "Subscriptions", "Files").forEach { c ->
                    items.addAll(collectItems(c))
                }
                if (includeSensitive) {
                    val passList = recall.passwordVaultRepository.entries.value
                    passList.forEach { p ->
                        items.add(ExportItem(
                            id = p.id.hashCode().toLong(),
                            category = "Passwords",
                            title = p.title,
                            details = "Username: ${p.username}",
                            notes = "Password: ${p.password}\n${p.note}".trim(),
                            date = if (p.updatedAt > 0) SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(p.updatedAt)) else null,
                            isSensitive = true
                        ))
                    }
                }
            }
        }
        items
    }

    fun startExport(shareDirectly: Boolean) {
        if (isExporting) return
        isExporting = true
        scope.launch {
            try {
                val items = collectItems(selectedCategory)
                if (items.isEmpty()) {
                    Toast.makeText(context, "No items found to export in $selectedCategory.", Toast.LENGTH_SHORT).show()
                    isExporting = false
                    return@launch
                }

                if (selectedFormat == ExportFormat.PDF) {
                    val pdfFile = withContext(Dispatchers.IO) {
                        DataExporter.generatePdf(context, selectedCategory, items, includeSensitive)
                    }
                    if (pdfFile != null && pdfFile.exists()) {
                        if (shareDirectly) {
                            val shareUri = androidx.core.content.FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                pdfFile
                            )
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(android.content.Intent.EXTRA_STREAM, shareUri)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(android.content.Intent.createChooser(intent, "Share Recall Report"))
                            onDismiss()
                        } else {
                            pendingSaveBytes = pdfFile.readBytes()
                            createDocumentLauncher.launch("Recall_${selectedCategory}_Report.pdf")
                        }
                    } else {
                        Toast.makeText(context, "Failed to generate PDF report.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val csvString = withContext(Dispatchers.IO) {
                        DataExporter.generateCsv(selectedCategory, items, includeSensitive)
                    }
                    val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
                    val csvFile = File(sharedDir, "Recall_${selectedCategory}_Export.csv")
                    csvFile.writeText(csvString)

                    if (shareDirectly) {
                        val shareUri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            csvFile
                        )
                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(android.content.Intent.EXTRA_STREAM, shareUri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(android.content.Intent.createChooser(intent, "Share Recall CSV"))
                        onDismiss()
                    } else {
                        pendingSaveBytes = csvString.toByteArray(Charsets.UTF_8)
                        createDocumentLauncher.launch("Recall_${selectedCategory}_Export.csv")
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Export error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isExporting = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .padding(vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Outlined.FileDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            "Export Data",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Export as a clean PDF report or CSV spreadsheet",
                            style = MaterialTheme.typography.bodySmall,
                            color = RecallTextSecondary
                        )
                    }
                }

                HorizontalDivider()

                // Category selector
                Text("Category", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                // Format selector
                Text("Format", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExportFormat.values().forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.label) },
                            leadingIcon = {
                                Icon(
                                    if (fmt == ExportFormat.PDF) Icons.Outlined.PictureAsPdf else Icons.Outlined.TableChart,
                                    null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                // Sensitive items toggle
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().clickable { handleSensitiveToggle() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Checkbox(
                            checked = includeSensitive,
                            onCheckedChange = { handleSensitiveToggle() }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Include sensitive data",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                            )
                            Text(
                                "Locked notes, passwords, and secure cards (requires authentication)",
                                style = MaterialTheme.typography.bodySmall,
                                color = RecallTextSecondary
                            )
                        }
                    }
                }

                if (includeSensitive) {
                    Text(
                        "Sensitive items will be included and clearly marked in the export.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = { startExport(shareDirectly = true) },
                        enabled = !isExporting,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }

                    FilledTonalButton(
                        onClick = { startExport(shareDirectly = false) },
                        enabled = !isExporting,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }
                }
            }
        }
    }
}
