package com.recall.app.ask

import java.util.Locale

/** How careful to be with a kind of stored data. Cleanup candidates are listed separately in [StorageReport.cleanup]. */
enum class StorageSafety { Keep, Review }

enum class StorageCleanupKind { TemporaryScreenshots, EmptyBin }

/** One line of "where the space goes": a kind of data, what it is, how big it is, and whether it is safe to touch. */
data class StorageRow(val label: String, val detail: String, val bytes: Long, val safety: StorageSafety)

/**
 * Something that is safe to remove. [permanent] means it cannot be undone (the card asks twice); otherwise the items
 * go to the Bin and can be restored.
 */
data class StorageCleanup(
    val kind: StorageCleanupKind,
    val title: String,
    val detail: String,
    val count: Int,
    val bytes: Long,
    val actionLabel: String,
    val permanent: Boolean,
)

/** What the Storage shortcut shows: the total, where it all is, and what is safe to clear. */
data class StorageReport(val totalBytes: Long, val rows: List<StorageRow>, val cleanup: List<StorageCleanup>)

/** "812 B", "48 KB", "3.4 MB", "1.20 GB". */
fun formatStorageBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.ENGLISH, "%.0f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format(Locale.ENGLISH, "%.1f MB", bytes / 1048576.0)
    else -> String.format(Locale.ENGLISH, "%.2f GB", bytes / 1073741824.0)
}
