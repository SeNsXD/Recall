package com.recall.app.ui.screens

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.recall.app.RecallApplication
import com.recall.app.data.local.KnowledgeType
import com.recall.app.data.SubscriptionCandidate
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(app:Application):AndroidViewModel(app){
    private val a=app as RecallApplication
    private val filesRepo=a.fileRepository
    private val knowledge=a.knowledgeRepository
    val allFiles=filesRepo.observeAll().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000), emptyList())
    val files=a.archiveRepository.hide(allFiles){"file-${it.id}"}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000), emptyList())
    val folders=filesRepo.observeFolders().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000), null)
    val screenshots=a.archiveRepository.hide(knowledge.observe(KnowledgeType.SCREENSHOT)){"knowledge-${it.id}"}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000), emptyList())
    val receipts=a.archiveRepository.hide(knowledge.observe(KnowledgeType.RECEIPT)){"knowledge-${it.id}"}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000), emptyList())
    val warranties=a.archiveRepository.hide(knowledge.observe(KnowledgeType.WARRANTY)){"knowledge-${it.id}"}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000), emptyList())
    val subscriptions=a.archiveRepository.hide(knowledge.observe(KnowledgeType.SUBSCRIPTION)){"knowledge-${it.id}"}.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000), emptyList())
    val voiceNotes=knowledge.observe(KnowledgeType.VOICE_NOTE).stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000), emptyList())
    val pinnedKeys=a.libraryCardStateRepository.pinnedKeys
    val lockedKeys=a.libraryCardStateRepository.lockedKeys
    val message=MutableStateFlow<String?>(null)
    val detectedSubscription=MutableStateFlow<SubscriptionCandidate?>(null)
    /** Ids of screenshots whose text is being read right now. */
    val extracting=MutableStateFlow<Set<Long>>(emptySet())
    val extractionFailed=MutableStateFlow<Set<Long>>(emptySet())
    fun extractScreenshotText(id:Long){
        if(id in extracting.value) return
        extracting.value=extracting.value+id
        extractionFailed.value=extractionFailed.value-id
        viewModelScope.launch{
            try{
                val text=knowledge.extractScreenshotText(id)
                message.value=if(text.isNullOrBlank()) "No text found in this image" else "Text extracted"
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){extractionFailed.value=extractionFailed.value+id;message.value="Couldn't read this image"}
            finally{extracting.value=extracting.value-id}
        }
    }
    /**
     * Reads a screenshot's text (or uses the text already saved) and hands the outcome back, so the UI can copy it.
     * No Context here: the caller owns the clipboard. A failure keeps the usual "Couldn't read this image" message
     * and marks the card so tapping again retries.
     */
    fun readScreenshotText(id:Long,onResult:(SnapReadResult)->Unit){
        if(id in extracting.value) return
        extracting.value=extracting.value+id
        extractionFailed.value=extractionFailed.value-id
        viewModelScope.launch{
            var result:SnapReadResult
            try{
                val text=knowledge.extractScreenshotText(id)
                result=if(text.isNullOrBlank()) SnapReadResult.Empty else SnapReadResult.Text(text)
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){extractionFailed.value=extractionFailed.value+id;message.value="Couldn't read this image";result=SnapReadResult.Failed}
            finally{extracting.value=extracting.value-id}
            onResult(result)
        }
    }
    fun archive(key:String){a.archiveRepository.archive(key);message.value="Archived"}
    fun file(path:String)=filesRepo.file(path)
    fun togglePin(key:String)=a.libraryCardStateRepository.togglePin(key)
    fun toggleLock(key:String)=a.libraryCardStateRepository.toggleLock(key)
    fun knowledgeFile(path:String)=knowledge.file(path)
    suspend fun getKnowledgeItem(id: Long) = knowledge.get(id)
    fun createFolder(name: String, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val result = runCatching { filesRepo.createFolder(name) }
        result.onSuccess { message.value = "Folder created" }.onFailure { message.value = "Enter a folder name up to 60 characters" }
        onDone(result.isSuccess)
    }
    fun renameFolder(id: Long, name: String, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val result = runCatching { filesRepo.renameFolder(id, name) }.getOrDefault(false)
        message.value = if (result) "Folder renamed" else "Couldn't rename folder"
        onDone(result)
    }
    fun deleteFolder(id: Long, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val result = runCatching { filesRepo.deleteFolder(id) }.getOrDefault(false)
        if (result) {
            message.value = "Folder moved to Bin"
        } else message.value = "Couldn't delete folder"
        onDone(result)
    }
    fun moveFiles(ids: Set<Long>, folderId: Long?, onDone: (Int) -> Unit = {}) = viewModelScope.launch {
        val result = runCatching { filesRepo.moveFiles(ids, folderId) }.getOrDefault(0)
        if (result == ids.size && result > 0) message.value = "${if (result == 1) "File" else "Files"} moved"
        else if (result > 0) message.value = "$result of ${ids.size} files moved"
        else message.value = "Couldn't move files"
        onDone(result)
    }
    fun importFile(uri:Uri, title:String?=null, description:String?=null, folderId: Long?=null)=viewModelScope.launch{runCatching{filesRepo.import(uri, title, description, folderId)}.onSuccess{message.value="File added"}.onFailure{message.value="Couldn't add file"}}
    fun importFiles(uris: List<Uri>, folderId: Long? = null) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        var added = 0
        uris.forEach { uri ->
            if (runCatching { filesRepo.import(uri, null, null, folderId) }.isSuccess) added++
        }
        message.value = when {
            added == 0 -> "Couldn't add files"
            added == 1 -> "File added"
            else -> "$added files added"
        }
    }
    fun deleteFile(id:Long)=viewModelScope.launch{runCatching{filesRepo.delete(id)}.onFailure{message.value="Couldn't delete file"}}
    fun importScreenshot(uri:Uri)=viewModelScope.launch{runCatching{knowledge.importScreenshot(uri)}.onSuccess{message.value="Image added for 24 hours"}.onFailure{message.value="Couldn't add image"}}
    /** "Add Media": images follow the screenshot path, videos keep their original file/mime. */
    fun importMedia(uri:Uri)=viewModelScope.launch{
        runCatching{
            val mime=getApplication<Application>().contentResolver.getType(uri)
            if(mime?.startsWith("video/")==true) knowledge.importScreenRecording(uri,"Screen Recording")
            else knowledge.importScreenshot(uri,"Screenshot")
        }.onSuccess{message.value="Media added for 24 hours"}.onFailure{message.value="Couldn't add media"}
    }
    fun importMediaList(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        if (uris.size == 1) {
            importMedia(uris.first())
            return@launch
        }
        var added = 0
        val resolver = getApplication<Application>().contentResolver
        uris.forEach { uri ->
            val ok = runCatching {
                val mime = resolver.getType(uri)
                if (mime?.startsWith("video/") == true) knowledge.importScreenRecording(uri, "Screen Recording")
                else knowledge.importScreenshot(uri, "Screenshot")
            }.isSuccess
            if (ok) added++
        }
        message.value = when {
            added == 0 -> "Couldn't add media"
            added == 1 -> "Media added for 24 hours"
            else -> "$added media items added for 24 hours"
        }
    }
    /** Save the screenshot; OCR remains a deliberate user action. */
    fun captureScreenshot(uri:Uri,onAdded:(Long)->Unit)=viewModelScope.launch{
        runCatching{knowledge.importScreenshot(uri,"Photo")}
            .onSuccess{id->message.value="Image added for 24 hours";onAdded(id)}
            .onFailure{message.value="Couldn't add image"}
    }
    fun setReceiptAmount(id:Long, amount:Double?, note:String? = null)=viewModelScope.launch{
        runCatching{knowledge.updateReceiptAmount(id, amount, note)}
            .onSuccess{message.value=if(it)"Amount saved" else "Couldn't save amount"}
            .onFailure{message.value="Couldn't save amount"}
    }
    fun updateReceipt(id: Long, title: String, amount: Double?, note: String?, expiresAt: Long? = null) = viewModelScope.launch {
        runCatching { knowledge.updateReceipt(id, title, amount, note, expiresAt) }
            .onSuccess { message.value = if (it) "Receipt updated" else "Couldn't update receipt" }
            .onFailure { message.value = "Couldn't update receipt" }
    }
    fun importReceipt(uri:Uri)=viewModelScope.launch{
        runCatching{ knowledge.importReceipt(uri) }.onSuccess{ message.value="Receipt image added" }.onFailure{message.value="Couldn't add receipt image"}
    }
    /** Saves a receipt image with structured details from the Add receipt sheet. */
    fun saveReceipt(
        uri: Uri,
        title: String,
        amount: Double?,
        note: String?,
        extractedText: String? = null,
        expiresAt: Long? = null,
    ) = viewModelScope.launch {
        runCatching { knowledge.importReceipt(uri, title.ifBlank { "Receipt" }, amount, note, extractedText, expiresAt) }
            .onSuccess { message.value = "Receipt added" }
            .onFailure { message.value = "Couldn't add receipt image" }
    }
    /** Saves each URI as a separate receipt entry, auto-detecting shop name, total, date, category, and payment method when readable. */
    fun importMultipleReceipts(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val resolver = getApplication<Application>().contentResolver
        var added = 0
        uris.forEach { uri ->
            val fallbackName = runCatching {
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()?.substringBeforeLast('.')?.trim().orEmpty()
            val guess = runCatching { knowledge.detectReceipt(uri) }.getOrNull()
            val title = guess?.name?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "Receipt" }
            val note = com.recall.app.data.ReceiptMeta.compose(
                com.recall.app.data.ReceiptDetails(
                    merchant = title,
                    currency = guess?.currency ?: "₹",
                    category = guess?.category,
                    paymentMethod = guess?.paymentMethod,
                    purchaseDateMillis = guess?.purchaseDateMillis,
                ),
            )
            if (runCatching { knowledge.importReceipt(uri, title, guess?.total, note, guess?.extractedText) }.isSuccess) {
                added++
            }
        }
        message.value = when {
            added == 0 -> "Couldn't add receipts"
            added == 1 -> "Receipt added"
            else -> "$added receipts added"
        }
    }
    /** Copies a file already saved in Recall's Files collection into Receipts. */
    fun importReceiptFromFiles(file: File, title: String) = viewModelScope.launch {
        runCatching { knowledge.importSharedVaultFile(file, KnowledgeType.RECEIPT, title) }
            .onSuccess { message.value = "Receipt added from Files" }
            .onFailure { message.value = "Couldn't add this file as a receipt" }
    }
    /** Saves a receipt that was written as text, with no image. */
    fun saveTextReceipt(title: String, amount: Double?, note: String?, expiresAt: Long? = null) = viewModelScope.launch {
        runCatching { knowledge.addTextReceipt(title, amount, note, expiresAt) }
            .onSuccess { message.value = "Receipt added" }
            .onFailure { message.value = "Couldn't save receipt" }
    }
    /** Reads a receipt image on this device for the Add receipt sheet. Null when nothing could be read. */
    suspend fun detectReceipt(uri:Uri)=runCatching{ knowledge.detectReceipt(uri) }.getOrNull()
    fun importWarrantyDocument(uri:Uri)=viewModelScope.launch{
        runCatching{ knowledge.importWarrantyDocument(uri) }.onSuccess{message.value="Warranty document added"}.onFailure{message.value="Couldn't add warranty document"}
    }
    /** Saves each URI as a separate warranty entry. */
    fun importMultipleWarranties(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        var added = 0
        uris.forEach { uri ->
            if (runCatching { knowledge.importWarrantyDocument(uri) }.isSuccess) added++
        }
        message.value = when {
            added == 0 -> "Couldn't add warranties"
            added == 1 -> "Warranty added"
            else -> "$added warranties added"
        }
    }
    val scanning = MutableStateFlow(false)
    val scanError = MutableStateFlow<String?>(null)
    val savingSubscription = MutableStateFlow(false)
    private var scanSource: Uri? = null
    fun scanSubscriptionImage(uri:Uri)=viewModelScope.launch {
        if (scanning.value || savingSubscription.value) return@launch
        scanning.value=true; scanError.value=null; scanSource=uri
        try {
            detectedSubscription.value=knowledge.scanSubscriptionImage(uri)
            if(detectedSubscription.value == null) scanError.value="No readable text found. Try a clearer image or enter details manually."
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) { scanError.value="Scanning timed out. Try again or enter details manually." }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: com.recall.app.data.NotSubscriptionException) { scanError.value="This is not a subscription. Choose an image of a plan, bill or renewal screen, or enter the details manually." }
        catch (_: Exception) { scanError.value="Couldn't read this image. Choose another image or enter details manually." }
        finally { scanning.value=false }
    }
    /** Scans and saves each URI as a separate subscription entry. */
    fun scanMultipleSubscriptionImages(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        if (uris.size == 1) {
            scanSubscriptionImage(uris.first())
            return@launch
        }
        if (scanning.value || savingSubscription.value) return@launch
        scanning.value = true
        scanError.value = null
        val resolver = getApplication<Application>().contentResolver
        var added = 0
        try {
            uris.forEach { uri ->
                val fallbackName = runCatching {
                    resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()?.substringBeforeLast('.')?.trim().orEmpty().ifBlank { "Subscription" }
                val candidate = runCatching { knowledge.scanSubscriptionImage(uri) }.getOrNull()
                val ok = if (candidate != null) {
                    runCatching { knowledge.saveSubscription(candidate, uri) }.isSuccess
                } else {
                    runCatching { knowledge.importSubscriptionDocument(uri, fallbackName) }.isSuccess
                }
                if (ok) added++
            }
            message.value = when {
                added == 0 -> "Couldn't add subscriptions"
                added == 1 -> "Subscription added"
                else -> "$added subscriptions added"
            }
        } finally {
            scanning.value = false
        }
    }
    fun retrySubscriptionScan() { scanSource?.let(::scanSubscriptionImage) }
    fun clearScanError() { scanError.value=null }

    fun scanSubscriptionEmail(text:String){
        if(scanning.value || savingSubscription.value) return
        scanSource=null
        val candidate=knowledge.detectSubscription(text)
        if(candidate == null) message.value="Couldn't detect a subscription in that email" else detectedSubscription.value=candidate
    }
    fun saveScreenshot(id: Long) = viewModelScope.launch {
        val shot = screenshots.value.firstOrNull { it.id == id }
        val isVid = shot?.mimeType?.startsWith("video/") == true || shot?.filePath?.endsWith(".mp4", ignoreCase = true) == true
        knowledge.saveScreenshot(id)
        message.value = if (isVid) "Recording saved" else "Image saved permanently"
    }
    fun deleteKnowledge(id:Long)=viewModelScope.launch{knowledge.delete(id)}
    fun deleteKnowledgeOfType(ids:Set<Long>,type:KnowledgeType,onDone:(Boolean,Int)->Unit) = viewModelScope.launch {
        try { onDone(true,knowledge.deleteOfType(ids,type)) }
        catch(e:kotlinx.coroutines.CancellationException) { throw e }
        catch(_:Exception) { onDone(false,0) }
    }
    fun addWarranty(title:String,note:String,expiresAt:Long?)=viewModelScope.launch{knowledge.add(KnowledgeType.WARRANTY,title,note=note,expiresAt=expiresAt);message.value="Warranty saved"}
    /** Saves the Add warranty form. When asked, Recall alerts ahead of the end date on its own, outside the Reminders list. */
    fun saveWarranty(draft:com.recall.app.data.WarrantyDraft,sources:List<Uri>)=viewModelScope.launch{
        val saved=runCatching{knowledge.saveWarranty(draft,sources)}
        if(saved.isFailure){message.value="Couldn't save warranty";return@launch}
        val days=draft.remindDays
        if(days==null){message.value="Warranty saved";return@launch}
        // The alert is armed by Recall itself (see SubscriptionAlerts), so nothing is added to the Reminders list.
        val at=draft.endDate.minusDays(days.toLong()).atTime(9,0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        message.value=if(at<=System.currentTimeMillis()) "Warranty saved. Its alert date has already passed" else "Warranty saved with an alert"
    }
    /** Saves changes from the Edit warranty form. Its reminder setting is stored; an already-created reminder is not duplicated. */
    fun updateWarranty(id:Long,draft:com.recall.app.data.WarrantyDraft,sources:List<Uri>)=viewModelScope.launch{
        runCatching{knowledge.updateWarranty(id,draft,sources)}
            .onSuccess{message.value=if(it)"Warranty updated" else "Couldn't update warranty"}
            .onFailure{message.value="Couldn't update warranty"}
    }
    fun addSubscription(title:String,note:String)=viewModelScope.launch{knowledge.add(KnowledgeType.SUBSCRIPTION,title,note=note);message.value="Subscription saved"}
    /** Adds a subscription typed in by hand, with its amount and date. */
    fun addSubscription(candidate:SubscriptionCandidate)=viewModelScope.launch{
        runCatching{knowledge.saveSubscription(candidate)}
            .onSuccess{message.value="Subscription added"}
            .onFailure{message.value="Couldn't save subscription"}
    }
    fun updateSubscription(id:Long,candidate:SubscriptionCandidate)=viewModelScope.launch{
        runCatching{knowledge.updateSubscription(id,candidate)}
            .onSuccess{message.value=if(it)"Subscription updated" else "Couldn't update subscription"}
            .onFailure{message.value="Couldn't update subscription"}
    }
    fun acceptDetectedSubscription(candidate:SubscriptionCandidate)=viewModelScope.launch {
        if(savingSubscription.value) return@launch
        savingSubscription.value=true; scanError.value=null
        try { knowledge.saveSubscription(candidate,scanSource); detectedSubscription.value=null; scanSource=null; message.value="Subscription added" }
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){scanError.value="Couldn't save. Your review is still here; try again."}
        finally{savingSubscription.value=false}
    }
    fun dismissDetectedSubscription(){if(!savingSubscription.value){detectedSubscription.value=null;scanSource=null;scanError.value=null}}

    fun saveVoiceNote(file:File,durationMs:Long)=viewModelScope.launch{runCatching{knowledge.addVoiceNote(file,durationMs)}.onSuccess{message.value="Voice note saved"}.onFailure{file.delete();message.value="Couldn't save voice note"}}
    fun consume(){message.value=null}
}

/** Outcome of reading a screenshot for a quick copy. */
sealed interface SnapReadResult {
    data class Text(val text:String):SnapReadResult
    /** The image was read but holds no text. */
    object Empty:SnapReadResult
    /** The read failed; the "Couldn't read this image" message has already been posted. */
    object Failed:SnapReadResult
}
