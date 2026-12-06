package com.recall.app.data

import android.net.Uri
import com.recall.app.data.local.KnowledgeDao
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.data.local.KnowledgeType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

data class SubscriptionCandidate(val name: String, val details: String, val amount: Double? = null,
    val renewsAt: Long? = null, val expiresAt: Long? = null, val paymentMode: String? = null, val currency: String? = null,
    val isFreeTrial: Boolean = false)

/** The image was readable but is not a subscription, plan or renewal screen. */
class NotSubscriptionException : Exception("Not a subscription")

/** What the Add warranty form hands over. Dates are local; [price] goes to the item's amount. */
data class WarrantyDraft(
    val name: String, val brand: String, val store: String, val category: String?,
    val purchaseDate: java.time.LocalDate, val price: Double?, val months: Int,
    val serial: String, val support: String, val remindDays: Int?,
    val currency: String? = null,
) {
    val endDate: java.time.LocalDate get() = purchaseDate.plusMonths(months.toLong())
}

class KnowledgeRepository(
    private val dao: KnowledgeDao,
    private val store: KnowledgeFileStore,
    private val ocr: OcrEngine,
    private val bin: BinRepository,
    private val defaultRetentionMs: () -> Long = { DropExpiry.LIFETIME_MS },
) {
    /** Set by the app: (subscription id, deleted?) after a subscription is added, edited or deleted, so its alerts are re-armed. */
    /** Fired when a subscription or warranty is added, edited, deleted or restored, so its automatic alerts follow. */
    var onSubscriptionChanged: ((Long, Boolean) -> Unit)? = null
    /** Fired after any item is added: (id, type name, title, amount), so the Timeline can record it. */
    var onItemAdded: ((Long, String, String, Double?) -> Unit)? = null
    fun observeAll()=dao.observeAll()
    fun observe(type:KnowledgeType)=dao.observeType(type.name)
    fun search(q:String):Flow<List<KnowledgeEntity>> = dao.search("%"+q.replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%")
    fun file(path:String):File=store.file(path)
    suspend fun get(id: Long): KnowledgeEntity? = dao.get(id)
    suspend fun add(type:KnowledgeType,title:String,note:String?=null,text:String?=null,filePath:String?=null,mime:String?=null,amount:Double?=null,renewsAt:Long?=null,expiresAt:Long?=null):Long = com.recall.app.backup.RecallDataGate.access { val now=System.currentTimeMillis(); val newId=dao.insert(KnowledgeEntity(type=type.name,title=title,note=note,extractedText=text,filePath=filePath,mimeType=mime,amount=amount,renewsAt=renewsAt,expiresAt=expiresAt,createdAt=now,updatedAt=now))
        if(type==KnowledgeType.SUBSCRIPTION || type==KnowledgeType.WARRANTY) onSubscriptionChanged?.invoke(newId,false)
        onItemAdded?.invoke(newId,type.name,title,amount)
        return@access newId }
    /** Reads the text out of a saved screenshot, stores it on the item and returns it ("" when the image has no readable text). */
    suspend fun extractScreenshotText(id:Long):String? = com.recall.app.backup.RecallDataGate.access {
        val item=dao.get(id) ?: return@access null
        val path=item.filePath ?: return@access null
        if(item.extractedText != null) return@access item.extractedText
        val text=ocr.readFileStrict(store.file(path)).trim()
        dao.update(item.copy(extractedText=text))
        return@access text
    }
    suspend fun importScreenshot(uri:Uri,title:String="Screenshot", retentionMs: Long = defaultRetentionMs()):Long = com.recall.app.backup.RecallDataGate.access {
        val c=store.copyIn(uri,"screenshots")
        return@access add(KnowledgeType.SCREENSHOT,title,filePath=c.first,mime="image/jpeg",expiresAt=System.currentTimeMillis()+retentionMs.coerceAtLeast(DropExpiry.HOUR_MS))
    }
    suspend fun importScreenRecording(uri: Uri, title: String = "Screen Recording", retentionMs: Long = defaultRetentionMs()): Long = com.recall.app.backup.RecallDataGate.access {
        val c = store.copyOriginal(uri, "screenshots")
        return@access add(
            KnowledgeType.SCREENSHOT,
            title,
            filePath = c.relativePath,
            mime = c.mimeType ?: "video/mp4",
            expiresAt = System.currentTimeMillis() + retentionMs.coerceAtLeast(DropExpiry.HOUR_MS),
        )
    }
    suspend fun importScreenshotBitmap(
        bitmap: android.graphics.Bitmap,
        title: String = "Screenshot",
        permanent: Boolean = false,
        retentionMs: Long = defaultRetentionMs(),
    ): Pair<Long, File> = com.recall.app.backup.RecallDataGate.access {
        val c = store.saveBitmap(bitmap, "screenshots")
        val expires = if (permanent) null else System.currentTimeMillis() + retentionMs.coerceAtLeast(DropExpiry.HOUR_MS)
        val id = add(KnowledgeType.SCREENSHOT, title, filePath = c.first, mime = "image/jpeg", expiresAt = expires)
        return@access id to store.file(c.first)
    }
    suspend fun importReceipt(
        uri: Uri,
        title: String = "Receipt",
        amount: Double? = null,
        note: String? = null,
        extractedText: String? = null,
        expiresAt: Long? = null,
    ): Long = com.recall.app.backup.RecallDataGate.access {
        val c = store.copyOriginal(uri, "receipts")
        val resolvedExpiry = expiresAt ?: ReceiptMeta.parse(note).returnUntilMillis
        return@access add(
            KnowledgeType.RECEIPT,
            title.ifBlank { "Receipt" },
            note = note,
            text = extractedText?.trim()?.ifBlank { null },
            filePath = c.relativePath,
            mime = c.mimeType ?: "image/jpeg",
            amount = amount,
            expiresAt = resolvedExpiry,
        )
    }
    /** A receipt typed in by hand (no image): its details live in the note. */
    suspend fun addTextReceipt(
        title: String,
        amount: Double?,
        note: String?,
        expiresAt: Long? = null,
    ): Long = com.recall.app.backup.RecallDataGate.access {
        val resolvedExpiry = expiresAt ?: ReceiptMeta.parse(note).returnUntilMillis
        return@access add(
            KnowledgeType.RECEIPT,
            title.ifBlank { "Receipt" },
            note = note?.trim()?.ifBlank { null },
            amount = amount,
            expiresAt = resolvedExpiry,
        )
    }
    /** Reads a receipt image on-device and guesses shop, total, currency, date, category, and payment method. */
    suspend fun detectReceipt(uri: Uri): ReceiptGuess? {
        val text = ocr.read(uri).trim()
        if (text.isEmpty()) return null
        return ReceiptParser.parse(text).takeIf {
            it.name != null || it.total != null || it.currency != null ||
                it.purchaseDateMillis != null || it.category != null || it.paymentMethod != null
        }
    }
    /** Sets (or clears, with null) the amount shown on a receipt. False if the receipt no longer exists. */
    suspend fun updateReceiptAmount(id: Long, amount: Double?, note: String? = null): Boolean = com.recall.app.backup.RecallDataGate.access {
        val old = dao.get(id) ?: return@access false
        if (old.type != KnowledgeType.RECEIPT.name) return@access false
        val updatedNote = note ?: old.note
        dao.update(old.copy(amount = amount, note = updatedNote, updatedAt = System.currentTimeMillis()))
        true
    }
    /** Updates a receipt's title, amount, structured metadata note, and optional return/warranty date in place. */
    suspend fun updateReceipt(
        id: Long,
        title: String,
        amount: Double?,
        note: String?,
        expiresAt: Long? = null,
    ): Boolean = com.recall.app.backup.RecallDataGate.access {
        val old = dao.get(id) ?: return@access false
        if (old.type != KnowledgeType.RECEIPT.name) return@access false
        val resolvedExpiry = expiresAt ?: ReceiptMeta.parse(note).returnUntilMillis
        dao.update(
            old.copy(
                title = title.trim().ifBlank { old.title },
                amount = amount,
                note = note?.trim()?.ifBlank { null },
                expiresAt = resolvedExpiry,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        true
    }
    suspend fun importWarrantyDocument(uri:Uri,title:String?=null):Long = com.recall.app.backup.RecallDataGate.access {
        val c=store.copyOriginal(uri,"warranties")
        return@access add(KnowledgeType.WARRANTY,title?.takeIf{it.isNotBlank()} ?: c.displayName,filePath=c.relativePath,mime=c.mimeType)
    }
    /** Null when no text could be read. Throws [NotSubscriptionException] when text was read but it is not about a subscription. */
    suspend fun scanSubscriptionImage(uri:Uri):SubscriptionCandidate? {
        val text = ocr.readStrict(uri).trim()
        if (text.isEmpty()) return null
        if (!SubscriptionParser.looksLikeSubscription(text)) throw NotSubscriptionException()
        return detectSubscription(text)
    }
    suspend fun importSubscriptionDocument(uri: Uri, title: String): Long = com.recall.app.backup.RecallDataGate.access {  kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
        val copied=store.copyOriginal(uri,"subscriptions")
        try { add(KnowledgeType.SUBSCRIPTION,title,filePath=copied.relativePath,mime=copied.mimeType) }
        catch(t:Throwable){store.delete(copied.relativePath);throw t}
    } }
    /** Moves a reviewed Shared Vault file into an existing knowledge category. */
    suspend fun importSharedVaultFile(source: File, type: KnowledgeType, title: String): Long = com.recall.app.backup.RecallDataGate.access {
        require(type in setOf(KnowledgeType.RECEIPT, KnowledgeType.WARRANTY, KnowledgeType.SUBSCRIPTION))
        val folder = when (type) {
            KnowledgeType.RECEIPT -> "receipts"
            KnowledgeType.WARRANTY -> "warranties"
            KnowledgeType.SUBSCRIPTION -> "subscriptions"
            else -> error("Unsupported Shared Vault category")
        }
        val copied = store.copyFile(source, folder)
        try {
            add(type, title.ifBlank { copied.displayName }, filePath = copied.relativePath, mime = copied.mimeType)
        } catch (t: Throwable) {
            store.delete(copied.relativePath)
            throw t
        }
    }
    /** Imports an analyzed Shared Vault subscription while keeping its source file attached to the card. */
    suspend fun importSharedVaultSubscription(source: File, fallbackTitle: String, candidate: SubscriptionCandidate): Long =
        com.recall.app.backup.RecallDataGate.access {
            val copied = store.copyFile(source, "subscriptions")
            try {
                add(
                    KnowledgeType.SUBSCRIPTION,
                    candidate.name.trim().ifBlank { fallbackTitle.ifBlank { copied.displayName } },
                    note = candidate.details.ifBlank { null },
                    filePath = copied.relativePath,
                    mime = copied.mimeType,
                    amount = candidate.amount,
                    renewsAt = candidate.renewsAt,
                    expiresAt = candidate.expiresAt,
                )
            } catch (t: Throwable) {
                store.delete(copied.relativePath)
                throw t
            }
        }

    /** Imports an analyzed Shared Vault warranty with every detected value stored in its existing metadata block. */
    suspend fun importSharedVaultWarranty(source: File, fallbackTitle: String, details: SharedVaultWarrantyDetails): Long =
        com.recall.app.backup.RecallDataGate.access {
            val copied = store.copyFile(source, "warranties")
            try {
                val info = WarrantyInfo(
                    brand = details.brand?.trim()?.ifBlank { null },
                    store = details.store?.trim()?.ifBlank { null },
                    category = WarrantyMeta.guessCategory(details.name),
                    purchaseDate = details.purchaseDate,
                    months = details.months,
                    serial = details.serial?.trim()?.ifBlank { null },
                    support = details.support?.trim()?.ifBlank { null },
                    notes = details.sourceText.trim(),
                    currency = details.currency,
                )
                val expiryDate = details.expiresAt ?: info.endDate
                val expiry = expiryDate?.atStartOfDay(java.time.ZoneId.systemDefault())
                    ?.toInstant()?.toEpochMilli()
                add(
                    KnowledgeType.WARRANTY,
                    details.name.trim().ifBlank { fallbackTitle.ifBlank { copied.displayName } },
                    note = WarrantyMeta.compose(info).ifBlank { null },
                    filePath = copied.relativePath,
                    mime = copied.mimeType,
                    amount = details.price,
                    expiresAt = expiry,
                )
            } catch (t: Throwable) {
                store.delete(copied.relativePath)
                throw t
            }
        }
    /** Imports an image directly into a user-selected knowledge category without auto-classifying it. */
    suspend fun importImageAs(type:KnowledgeType, uri:Uri, title:String):Long = com.recall.app.backup.RecallDataGate.access {
        require(type != KnowledgeType.VOICE_NOTE)
        val folder=when(type){
            KnowledgeType.SCREENSHOT -> "screenshots"
            KnowledgeType.RECEIPT -> "receipts"
            KnowledgeType.WARRANTY -> "warranties"
            KnowledgeType.SUBSCRIPTION -> "subscriptions"
            KnowledgeType.VOICE_NOTE -> error("Voice notes are not image imports")
        }
        val copied=store.copyIn(uri,folder)
        val text=if(type == KnowledgeType.SCREENSHOT) "" else ocr.read(store.file(copied.first))
        val expires=if(type==KnowledgeType.SCREENSHOT) System.currentTimeMillis()+24*60*60*1000L else null
        return@access add(type,title,text=text.ifBlank{null},filePath=copied.first,mime="image/jpeg",expiresAt=expires)
    }
    /**
     * Lightweight, on-device classification for images sent through Ask Recall. OCR stays on the
     * device; when confidence is low the caller keeps the original in Inbox instead of guessing.
     */
    suspend fun importAnalyzedImage(uri:Uri,title:String):Pair<KnowledgeType,String>? = com.recall.app.backup.RecallDataGate.access {
        val text=ocr.read(uri)
        val sample=(title+"\n"+text).lowercase()
        val type=when {
            "screenshot" in title.lowercase() -> KnowledgeType.SCREENSHOT
            listOf("receipt","invoice","tax invoice","subtotal","grand total","amount paid").any { it in sample } -> KnowledgeType.RECEIPT
            listOf("warranty","guarantee","warranty period","warranty expires").any { it in sample } -> KnowledgeType.WARRANTY
            listOf("subscription","renews","renewal","per month","monthly","per year","yearly","autopay").any { it in sample } -> KnowledgeType.SUBSCRIPTION
            else -> return@access null
        }
        val folder=when(type){
            KnowledgeType.SCREENSHOT -> "screenshots"
            KnowledgeType.RECEIPT -> "receipts"
            KnowledgeType.WARRANTY -> "warranties"
            KnowledgeType.SUBSCRIPTION -> "subscriptions"
            KnowledgeType.VOICE_NOTE -> "voice_notes"
        }
        val copied=store.copyIn(uri,folder)
        val expires=if(type==KnowledgeType.SCREENSHOT) System.currentTimeMillis()+24*60*60*1000L else null
        add(type,title,text=text.ifBlank{null},filePath=copied.first,mime="image/jpeg",expiresAt=expires)
        val label=when(type){
            KnowledgeType.SCREENSHOT -> "Screenshots"
            KnowledgeType.RECEIPT -> "Receipts"
            KnowledgeType.WARRANTY -> "Warranties"
            KnowledgeType.SUBSCRIPTION -> "Subscriptions"
            KnowledgeType.VOICE_NOTE -> "Voice"
        }
        return@access type to label
    }
    fun detectSubscription(text:String?):SubscriptionCandidate? = text?.trim()?.takeIf { it.isNotEmpty() }?.let { SubscriptionParser.parse(it, ocr = true) }
    /** Edits an existing subscription in place; its attachment and source text are kept. False if it no longer exists. */
    suspend fun updateSubscription(id: Long, candidate: SubscriptionCandidate): Boolean = com.recall.app.backup.RecallDataGate.access {
        require(candidate.name.isNotBlank())
        val old = dao.get(id) ?: return@access false
        if (old.type != KnowledgeType.SUBSCRIPTION.name) return@access false
        dao.update(old.copy(title = candidate.name.trim(), note = candidate.details.ifBlank { null }, amount = candidate.amount,
            renewsAt = candidate.renewsAt, expiresAt = candidate.expiresAt, updatedAt = System.currentTimeMillis()))
        onSubscriptionChanged?.invoke(id,false)
        true
    }
    suspend fun saveSubscription(candidate: SubscriptionCandidate, source: Uri? = null): Long = com.recall.app.backup.RecallDataGate.access {  kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
        require(candidate.name.isNotBlank())
        val copied = source?.let { store.copyOriginal(it, "subscriptions") }
        try {
            add(KnowledgeType.SUBSCRIPTION, candidate.name.trim(), note = candidate.details.ifBlank { null },
                filePath = copied?.relativePath, mime = copied?.mimeType, amount = candidate.amount,
                renewsAt = candidate.renewsAt, expiresAt = candidate.expiresAt)
        } catch (t: Throwable) { copied?.let { store.delete(it.relativePath) }; throw t }
    } }
    /**
     * Saves a warranty from the Add warranty form. The first attachment becomes the item's file (so open, share and the Bin keep
     * working); further attachments are listed in its details. Nothing is left behind if saving fails half way.
     */
    suspend fun saveWarranty(draft: WarrantyDraft, sources: List<Uri>): Long = com.recall.app.backup.RecallDataGate.access {  kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
        require(draft.name.isNotBlank())
        val copied = ArrayList<KnowledgeFileStore.Copied>()
        try {
            sources.forEach { copied += store.copyOriginal(it, "warranties") }
            val info = WarrantyInfo(
                brand = draft.brand.trim().ifBlank { null }, store = draft.store.trim().ifBlank { null }, category = draft.category,
                purchaseDate = draft.purchaseDate, months = draft.months, serial = draft.serial.trim().ifBlank { null },
                support = draft.support.trim().ifBlank { null }, remindDays = draft.remindDays,
                extraFiles = copied.drop(1).map { it.relativePath },
                currency = draft.currency,
            )
            val endsAt = draft.endDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            add(KnowledgeType.WARRANTY, draft.name.trim(), note = WarrantyMeta.compose(info).ifBlank { null },
                filePath = copied.firstOrNull()?.relativePath, mime = copied.firstOrNull()?.mimeType, amount = draft.price, expiresAt = endsAt)
        } catch (t: Throwable) { copied.forEach { store.delete(it.relativePath) }; throw t }
    } }
    /**
     * Edits a warranty in place. Files already saved are kept; any newly picked ones are added after them. The free notes
     * and a support number saved earlier are kept too. False if the warranty no longer exists.
     */
    suspend fun updateWarranty(id: Long, draft: WarrantyDraft, sources: List<Uri>): Boolean = com.recall.app.backup.RecallDataGate.access {  kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
        require(draft.name.isNotBlank())
        val old = dao.get(id) ?: return@withContext false
        if (old.type != KnowledgeType.WARRANTY.name) return@withContext false
        val oldInfo = WarrantyMeta.parse(old.note)
        val copied = ArrayList<KnowledgeFileStore.Copied>()
        try {
            sources.forEach { copied += store.copyOriginal(it, "warranties") }
            val added = copied.map { it.relativePath }
            val hadMain = old.filePath != null
            val info = WarrantyInfo(
                brand = draft.brand.trim().ifBlank { null }, store = draft.store.trim().ifBlank { null },
                category = draft.category ?: oldInfo.category,
                purchaseDate = draft.purchaseDate, months = draft.months, serial = draft.serial.trim().ifBlank { null },
                support = draft.support.trim().ifBlank { null } ?: oldInfo.support, remindDays = draft.remindDays,
                extraFiles = oldInfo.extraFiles + (if (hadMain) added else added.drop(1)),
                notes = oldInfo.notes,
                currency = draft.currency ?: oldInfo.currency,
            )
            val endsAt = draft.endDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            dao.update(old.copy(
                title = draft.name.trim(), note = WarrantyMeta.compose(info).ifBlank { null }, amount = draft.price, expiresAt = endsAt,
                filePath = old.filePath ?: added.firstOrNull(), mimeType = if (hadMain) old.mimeType else copied.firstOrNull()?.mimeType,
                updatedAt = System.currentTimeMillis(),
            ))
            onSubscriptionChanged?.invoke(id,false) // re-arms the warranty alert for its new date
            true
        } catch (t: Throwable) { copied.forEach { store.delete(it.relativePath) }; throw t }
    } }
    suspend fun addVoiceNote(file:File,durationMs:Long,title:String="Voice note"):Long = com.recall.app.backup.RecallDataGate.access { val relative="voice_notes/${file.name}"; return@access add(KnowledgeType.VOICE_NOTE,title,note=formatDuration(durationMs),filePath=relative,mime="audio/mp4") }
    private fun formatDuration(ms:Long):String { val total=(ms/1000).coerceAtLeast(0); return "%d:%02d".format(total/60,total%60) }
    suspend fun updateVoiceTranscript(id: Long, transcript: String): Boolean = com.recall.app.backup.RecallDataGate.access {
        val old = dao.get(id) ?: return@access false
        if (old.type != KnowledgeType.VOICE_NOTE.name) return@access false
        dao.update(old.copy(extractedText = transcript.trim().ifBlank { null }, updatedAt = System.currentTimeMillis()))
        true
    }
    suspend fun delete(id:Long): Unit = com.recall.app.backup.RecallDataGate.access { bin.moveKnowledge(id); Unit }
    /** Removes a just-created Shared Vault destination when the user immediately undoes its move. */
    suspend fun removePermanently(id: Long): Boolean = com.recall.app.backup.RecallDataGate.access {
        val old = dao.get(id) ?: return@access false
        if (dao.delete(id) <= 0) return@access false
        store.delete(old.filePath)
        if (old.type == KnowledgeType.WARRANTY.name) {
            WarrantyMeta.parse(old.note).extraFiles.forEach { store.delete(it) }
        }
        if (old.type == KnowledgeType.SUBSCRIPTION.name || old.type == KnowledgeType.WARRANTY.name) {
            onSubscriptionChanged?.invoke(id, true)
        }
        true
    }
    /** Deletes only selected rows of the requested knowledge type, keeping other Library sections untouched. */
    suspend fun deleteOfType(ids:Set<Long>, type:KnowledgeType):Int = com.recall.app.backup.RecallDataGate.access {
        bin.moveKnowledgeOfType(ids, type)
    }
    suspend fun saveScreenshot(id:Long): Unit = com.recall.app.backup.RecallDataGate.access { val old=dao.get(id)?:return@access; if(old.type!=KnowledgeType.SCREENSHOT.name)return@access; dao.update(old.copy(expiresAt=null,updatedAt=System.currentTimeMillis())) }
    suspend fun extendScreenshotExpiry(id: Long, extraMs: Long = defaultRetentionMs(), now: Long = System.currentTimeMillis()): Boolean =
        com.recall.app.backup.RecallDataGate.access {
            val old = dao.get(id) ?: return@access false
            if (old.type != KnowledgeType.SCREENSHOT.name) return@access false
            val currentEnds = old.expiresAt ?: return@access true // permanently saved
            val base = maxOf(currentEnds, now)
            dao.update(old.copy(expiresAt = base + extraMs.coerceAtLeast(DropExpiry.MINUTE_MS), updatedAt = now))
            true
        }
    suspend fun cleanupExpired(
        now: Long = System.currentTimeMillis(),
        retentionMs: Long = defaultRetentionMs(),
    ): Unit = com.recall.app.backup.RecallDataGate.access {
        // Permanently saved Screen Snaps have expiresAt == null (or >= Long.MAX_VALUE / 2) and must never be deleted.
        // Temporary items with explicit expiresAt <= now are expired; retentionMs also provides the shared default policy.
        val foreverThreshold = Long.MAX_VALUE / 2
        val effectiveRetention = retentionMs.coerceAtLeast(DropExpiry.HOUR_MS)
        dao.expired(now)
            .filter { item ->
                val exp = item.expiresAt
                exp != null && exp < foreverThreshold && exp <= now &&
                    (item.createdAt + effectiveRetention <= now || exp <= now)
            }
            .forEach { if (dao.delete(it.id) > 0) store.delete(it.filePath) }
        store.cleanupStalePartFiles(now)
    }
}
