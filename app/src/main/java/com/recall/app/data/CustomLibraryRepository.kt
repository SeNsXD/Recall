package com.recall.app.data

import android.net.Uri
import androidx.room.withTransaction
import com.recall.app.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

class CustomLibraryException(message: String) : Exception(message)

/** Independent user-card namespace: this repository cannot delete any built-in feature definition. */
class CustomLibraryRepository(
    private val db: RecallDatabase,
    private val dao: CustomLibraryDao,
    private val files: PermanentFileStore,
    private val cardState: LibraryCardStateRepository,
) {
    private val operations = Mutex()
    val cards = dao.observeCards()
    val allEntries = dao.observeAllEntries()
    fun entries(cardId: Long) = dao.observeEntries(cardId)
    fun file(path: String) = files.file(path)
    suspend fun <T> exclusive(block: suspend () -> T): T = operations.withLock { block() }

    suspend fun saveCard(id: Long?, name: String, description: String, iconId: String, accentId: String): Long = com.recall.app.backup.RecallDataGate.access {  exclusive {
        if (id != null && requireCard(id).normalizedName == YOUR_CARDS_NAME.lowercase()) throw CustomLibraryException("\"Your Cards\" is a built-in card and can't be edited.")
        val clean = name.trim()
        val normalized = clean.lowercase(Locale.ROOT)
        if (clean.isEmpty()) throw CustomLibraryException("Give your card a name.")
        if (normalized in BUILT_IN_NAMES) throw CustomLibraryException("That name belongs to a built-in Library card.")
        if (iconId !in ICON_IDS || accentId !in ACCENT_IDS) throw CustomLibraryException("Choose an icon and accent.")
        db.withTransaction {
            if (dao.duplicate(normalized, id ?: 0) != null) throw CustomLibraryException("A card with that name already exists.")
            val old = id?.let { requireCard(it) }
            val card = CustomLibraryCardEntity(id ?: 0, clean, normalized, description.trim().ifEmpty { null },
                iconId, accentId, old?.createdAt ?: System.currentTimeMillis())
            if (old == null) dao.insertCard(card) else { dao.updateCard(card); old.id }
        }
    } }

    suspend fun saveEntry(cardId: Long, id: Long?, title: String, note: String, attachment: Uri?, removeAttachment: Boolean): Long = com.recall.app.backup.RecallDataGate.access {  exclusive {
        requireCard(cardId)
        if (title.isBlank()) throw CustomLibraryException("Give this entry a title.")
        val old = id?.let { requireEntry(cardId, it) }
        val copied = attachment?.let { files.copyIn(it) }
        withContext(NonCancellable + Dispatchers.IO) {
            val path = copied?.relativePath ?: old?.attachmentPath?.takeUnless { removeAttachment }
            try {
                val result = db.withTransaction {
                    requireCard(cardId)
                    val now = System.currentTimeMillis()
                    val entry = CustomLibraryEntryEntity(id ?: 0, cardId, title.trim(), note.trim().ifEmpty { null }, path,
                        if (copied != null) copied.mimeType else old?.attachmentType?.takeUnless { removeAttachment },
                        copied?.displayName ?: old?.attachmentName?.takeUnless { removeAttachment }, old?.createdAt ?: now, now)
                    if (old == null) dao.insertEntry(entry) else {
                        if (dao.updateEntry(entry) != 1) throw CustomLibraryException("This entry no longer exists.")
                        old.id
                    }
                }
                // Sweep only this repository's private directory, keeping every other card's files.
                runCatching { cleanupFiles() } // a cleanup failure must never delete a newly committed attachment
                result
            } catch (t: Throwable) {
                copied?.let { files.delete(it.relativePath) }
                throw t
            }
        }
    } }

    /** Saves a scanned card. Creates it, or replaces the details of an existing one. The photo is never kept. */
    suspend fun saveSecureEntry(cardId: Long, id: Long?, fields: SecureCardFields): Long = com.recall.app.backup.RecallDataGate.access {  exclusive {
        requireCard(cardId)
        if (fields.number.isBlank()) throw CustomLibraryException("Enter the card number.")
        val old = id?.let { requireEntry(cardId, it) }
        // The same card can't be saved twice (compared by its number, ignoring spaces and dashes).
        val key = SecureCardParser.compact(fields.number)
        dao.secureEntries(cardId).firstOrNull { e ->
            e.id != old?.id && e.secureFields()?.number?.let { SecureCardParser.compact(it) == key } == true
        }?.let { throw CustomLibraryException("This card is already saved in Your Cards.") }
        val sealed = CardSecrets.seal(fields.toJson())
        withContext(NonCancellable + Dispatchers.IO) {
            db.withTransaction {
                requireCard(cardId)
                val now = System.currentTimeMillis()
                val entry = CustomLibraryEntryEntity(id ?: 0, cardId, fields.kind.label, null, null, null, null,
                    old?.createdAt ?: now, now, cardKind = fields.kind.name, secureData = sealed)
                if (old == null) dao.insertEntry(entry) else {
                    if (dao.updateEntry(entry) != 1) throw CustomLibraryException("This entry no longer exists.")
                    old.id
                }
            }
        }
    } }

    suspend fun deleteEntry(cardId: Long, id: Long): Boolean = com.recall.app.backup.RecallDataGate.access {  exclusive {
        withContext(NonCancellable + Dispatchers.IO) {
            db.withTransaction { requireCard(cardId); requireEntry(cardId, id); dao.deleteEntry(cardId, id) }
            runCatching { cleanupFiles() }.getOrDefault(false)
        }
    } }

    /** Requires an actual custom-card row; static built-ins never enter this API or its tables. */
    suspend fun deleteCustomCard(customCardId: Long): Boolean = com.recall.app.backup.RecallDataGate.access {  exclusive {
        withContext(NonCancellable + Dispatchers.IO) {
            db.withTransaction {
                if (requireCard(customCardId).normalizedName == YOUR_CARDS_NAME.lowercase()) throw CustomLibraryException("\"Your Cards\" can't be deleted. You can delete the cards inside it.")
                dao.deleteCustomCard(customCardId)
            } // FK cascades only its entries
            cardState.removeCustomCard(customCardId)
            runCatching { cleanupFiles() }.getOrDefault(false)
        }
    } }

    suspend fun cleanup() = com.recall.app.backup.RecallDataGate.access {  exclusive { withContext(Dispatchers.IO) { cleanupFiles() } } }
    // Also used after the reset's database transaction, while exclusive() is already held.
    suspend fun cleanupAfterReset(): Boolean = com.recall.app.backup.RecallDataGate.access {
        cardState.clearCustomCards()
        return@access cleanupFiles()
    }
    private suspend fun cleanupFiles() = files.cleanupExclusive(dao.attachmentPaths())
    private suspend fun requireCard(id: Long) = dao.card(id) ?: throw CustomLibraryException("This Library card no longer exists.")
    private suspend fun requireEntry(cardId: Long, id: Long) = dao.entry(cardId, id) ?: throw CustomLibraryException("This entry no longer exists.")

    /** Creates the protected "Your Cards" card (personal IDs etc.) once and returns its card ID. */
    suspend fun ensureYourCards(): Long = com.recall.app.backup.RecallDataGate.access { exclusive {
        db.withTransaction {
            val existingId = dao.duplicate(YOUR_CARDS_NAME.lowercase(), 0)
            if (existingId == null) {
                dao.insertCard(CustomLibraryCardEntity(0, YOUR_CARDS_NAME, YOUR_CARDS_NAME.lowercase(),
                    YOUR_CARDS_DESCRIPTION, "document", "navy", System.currentTimeMillis()))
            } else {
                val existing = dao.card(existingId)
                if (existing != null && existing.description != YOUR_CARDS_DESCRIPTION)
                    dao.updateCard(existing.copy(description = YOUR_CARDS_DESCRIPTION))
                existingId
            }
        }
    } }

    companion object {
        const val YOUR_CARDS_NAME = "Your Cards"
        const val YOUR_CARDS_DESCRIPTION = "Personal ID cards"
        val ICON_IDS = listOf("folder", "star", "work", "school", "travel", "car", "home", "book",
            "heart", "shopping", "fitness", "music", "photo", "document", "bookmark", "idea")
        val ACCENT_IDS = listOf("purple", "navy", "teal", "burgundy", "indigo", "slate")
        private val BUILT_IN_NAMES = setOf("where i put it", "passwords", "receipts", "warranties", "subscriptions",
            "files", "screenshots", "save something", YOUR_CARDS_NAME.lowercase())
    }
}
