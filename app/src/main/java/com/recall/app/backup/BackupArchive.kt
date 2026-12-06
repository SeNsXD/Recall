package com.recall.app.backup

import android.content.ContentValues
import android.content.Context
import android.os.StatFs
import android.util.AtomicFile
import androidx.room.withTransaction
import com.recall.app.RecallApplication
import com.recall.app.data.CardSecrets
import com.recall.app.data.SmartNoteImageStore
import com.recall.app.data.SmartNoteSecrets
import com.recall.app.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal class BackupArchive(private val app: RecallApplication) {
    private val db get()=app.database
    private val roots=setOf("thing_photos","files","screenshots","receipts","warranties","subscriptions","voice_notes","custom_library","smart_note_images","drop")
    private val smartCollections=listOf("smart_folders","smart_notes","smart_note_annotations","smart_note_versions")
    // A locked Smart Note is sealed with a key that only exists on this phone, so the backup carries its text as
    // "plain:<text>" (the whole backup is encrypted); restore seals it again with the new phone's key.
    private val plainPrefix="plain:"
    private fun smartNoteText(row:JSONObject):String {
        val sealed=if(row.isNull("encryptedContent")) "" else row.optString("encryptedContent","")
        return if(sealed.startsWith(plainPrefix)) sealed.removePrefix(plainPrefix) else row.optString("content","")
    }
    private fun validPictureName(name:String)=name.isNotEmpty() && name!=".." && name.none { it=='/' || it=='\\' || it.isISOControl() }
    private val preferenceNames=listOf("recall_library_card_state","recall_home_pins","ask_history")
    private val secrets=LocalBackupSecrets()
    private val journal=AtomicFile(File(app.noBackupFilesDir,"recall_restore_journal.enc"))
    private fun file(path:String):File {
        val rel = if (path.startsWith(app.filesDir.path)) path.removePrefix(app.filesDir.path).trimStart('/', '\\') else path.trimStart('/', '\\')
        require(rel.substringBefore('/') in roots && !rel.contains("..") && !File(rel).isAbsolute)
        return File(app.filesDir,rel).canonicalFile.also { require(it.path.startsWith(app.filesDir.canonicalPath+File.separator)) }
    }
    private fun snapshotPreferences(includeConversationHistory:Boolean=true):JSONObject = JSONObject().apply {
        (preferenceNames.filter { includeConversationHistory || it != "ask_history" }+listOf("recall_archive","recall_password_vault","recall_view_modes")).forEach { name ->
            val values=JSONObject()
            app.getSharedPreferences(name,Context.MODE_PRIVATE).all.forEach { (key,value) ->
                values.put(key,if(value is Set<*>) JSONArray(value.toList()) else value)
            };put(name,values)
        }
        put("recall_screenshots",JSONObject().put("enabled",app.getSharedPreferences("recall_screenshots",0).getBoolean("enabled",false)))
    }
    private fun putPreferences(values:JSONObject) {
        (preferenceNames+listOf("recall_archive","recall_password_vault","recall_screenshots","recall_view_modes")).forEach { name ->
            // Backups made before Archive existed have no "recall_archive"; backups made before view mode backup existed have no "recall_view_modes"
            val editor=app.getSharedPreferences(name,0).edit().clear();val data=if(name=="recall_archive" || name=="ask_history" || name=="recall_view_modes")values.optJSONObject(name) ?: JSONObject() else values.getJSONObject(name)
            data.keys().forEach { key -> when(val value=data.get(key)) {
                is String -> editor.putString(key,value)
                is Boolean -> editor.putBoolean(key,value)
                is Int -> editor.putInt(key,value)
                is Number -> editor.putLong(key,value.toLong())
                is JSONArray -> editor.putStringSet(key,(0 until value.length()).map { value.getString(it) }.toSet())
                else -> error("Unsupported setting")
            } }
            if(name=="recall_screenshots")editor.putLong("last_seen",System.currentTimeMillis()/1000)
            check(editor.commit())
        }
    }
    private suspend fun records(includeTemporary:Boolean,includeConversationHistory:Boolean=true):JSONObject = db.withTransaction {
        JSONObject().apply {
            BackupCollections.filter { includeTemporary || it.name!="temporary" }.forEach { spec ->
                val list=JSONArray()
                val orderClause = if(spec.fields.any { it.name == "id" }) "ORDER BY `id`" else "ORDER BY rowid"
                if(includeConversationHistory || spec.name!="history") db.openHelper.writableDatabase.query("SELECT ${spec.fields.joinToString(",") { "`${it.name}`" }} FROM `${spec.table}` $orderClause").use { cursor ->
                    while(cursor.moveToNext()) {
                        val row=JSONObject()
                        spec.fields.forEachIndexed { i,f -> row.put(f.name,if(cursor.isNull(i)) JSONObject.NULL else when(f.kind) {
                            "INTEGER" -> cursor.getLong(i);"REAL" -> cursor.getDouble(i);else -> cursor.getString(i)
                        }) }
                        if(!includeTemporary && spec.name=="replay" && row.getString("entityType")=="DROP")continue
                        if(spec.name=="temporary" && !row.isNull("expiresAt") && row.getLong("expiresAt")<=System.currentTimeMillis())continue
                        // Scanned cards are sealed with a key that only exists on THIS phone's Keystore, so a restore on
                        // another phone (or after a reinstall) could never open them. The backup payload is already
                        // encrypted, so it carries the details as plain JSON; restore seals them again with the new key.
                        if(spec.name=="entries" && !row.isNull("secureData")) {
                            val secured = row.optString("secureData", "")
                            if (secured.isNotBlank()) {
                                val raw = if (secured.trimStart().startsWith("{")) {
                                    secured
                                } else {
                                    CardSecrets.open(secured) ?: error("Device must be unlocked to back up saved cards")
                                }
                                val clean = runCatching {
                                    val o = JSONObject(raw)
                                    o.remove("cvv")
                                    o.toString()
                                }.getOrDefault(raw)
                                row.put("secureData", clean)
                            }
                        }
                        if(spec.name=="smart_notes" && row.getLong("isLocked")==1L && !row.isNull("encryptedContent")) {
                            // If the key can't open it (should not happen), keep the sealed text rather than fail the whole backup.
                            SmartNoteSecrets.open(row.getString("encryptedContent"))?.let { row.put("encryptedContent",plainPrefix+it) }
                        }
                        if(spec.name=="knowledge" && row.getString("type")=="SCREENSHOT" &&
                            !row.isNull("expiresAt") && row.getLong("expiresAt")<=System.currentTimeMillis())continue
                        list.put(row)
                    }
                };put(spec.name,list)
            }
        }
    }
    private fun attachments(data:JSONObject, vault:JSONObject,checkCancelled:()->Unit):List<Pair<JSONObject,()->InputStream>> {
        val result=mutableListOf<Pair<JSONObject,()->InputStream>>()
        fun add(collection:String,row:JSONObject,field:String,path:String,password:Boolean=false,smartPicture:Boolean=false) {
            val id=UUID.randomUUID().toString().replace("-","")
            val source:()->InputStream=if(smartPicture) ({ SmartNoteImageStore.openPlain(app,path.substringAfter('/')) }) else if(password) ({
                val bytes=app.passwordVaultRepository.readImage(path) ?: error("Required attachment unavailable")
                object:ByteArrayInputStream(bytes) { override fun close() { bytes.fill(0);super.close() } }
            }) else ({ file(path).inputStream() })
            val digest=MessageDigest.getInstance("SHA-256");var size=0L
            source().use { input -> val buffer=ByteArray(BackupCrypto.CHUNK)
                try { while(true) { checkCancelled();val n=input.read(buffer);if(n<0)break;digest.update(buffer,0,n);size+=n } }
                finally { buffer.fill(0) }
            }
            if(password)require(size<=64L*1024*1024) { "Password image exceeds the portable restore limit" }
            val manifest=JSONObject().put("id",id).put("owner",collection).put("ownerId",row.get("id"))
                .put("field",field).put("path",path).put("size",size).put("hash",digest.digest().b64())
                .put("name",row.optString("displayName",row.optString("attachmentName",row.optString("title","Attachment"))))
                .put("mime",row.optString("mimeType",row.optString("attachmentType",if(password) "image/*" else "application/octet-stream")))
                .put("password",password)
            result+=manifest to source
        }
        listOf("locations" to "photoPath","files" to "filePath","knowledge" to "filePath","entries" to "attachmentPath","temporary" to "filePath").forEach { (c,f) ->
            val rows=data.optJSONArray(c) ?: JSONArray();for(i in 0 until rows.length()) { val row=rows.getJSONObject(i)
                if(!row.isNull(f)) {
                    val rawPath=row.optString(f,"").trim()
                    val rel = if (rawPath.startsWith(app.filesDir.path)) rawPath.removePrefix(app.filesDir.path).trimStart('/', '\\') else rawPath.trimStart('/', '\\')
                    val isValid = rel.isNotEmpty() && rel.substringBefore('/') in roots && !rel.contains("..") && !File(rel).isAbsolute
                    val targetFile = if(isValid) File(app.filesDir,rel) else null
                    if(isValid && targetFile!=null && targetFile.exists() && targetFile.isFile) {
                        row.put(f,rel);add(c,row,f,rel)
                    } else {
                        row.put(f,JSONObject.NULL)
                    }
                }
                if (c == "knowledge" && row.optString("type") == "WARRANTY" && !row.isNull("note")) {
                    val info = com.recall.app.data.WarrantyMeta.parse(row.optString("note"))
                    if (info.extraFiles.isNotEmpty()) {
                        val validExtras = mutableListOf<String>()
                        info.extraFiles.forEach { rawPath ->
                            val rel = if (rawPath.startsWith(app.filesDir.path)) rawPath.removePrefix(app.filesDir.path).trimStart('/', '\\') else rawPath.trimStart('/', '\\')
                            val isValid = rel.isNotEmpty() && rel.substringBefore('/') in roots && !rel.contains("..") && !File(rel).isAbsolute
                            val targetFile = if (isValid) File(app.filesDir, rel) else null
                            if (isValid && targetFile != null && targetFile.exists() && targetFile.isFile) {
                                val idx = validExtras.size
                                validExtras.add(rel)
                                add("knowledge", row, "extraFiles:$idx", rel)
                            }
                        }
                        row.put("note", com.recall.app.data.WarrantyMeta.compose(info.copy(extraFiles = validExtras)))
                    }
                }
            }
        }
        val noteRows = data.getJSONArray("notes")
        for (i in 0 until noteRows.length()) {
            val row = noteRows.getJSONObject(i)
            val candidatePaths = mutableListOf<String>()
            if (!row.isNull("imagePaths")) {
                val raw = row.optString("imagePaths", "")
                runCatching {
                    val a = JSONArray(raw)
                    for (k in 0 until a.length()) {
                        val p = a.getString(k).trim()
                        if (p.isNotEmpty()) candidatePaths.add(p)
                    }
                }
            } else if (!row.isNull("imagePath")) {
                val p = row.optString("imagePath", "").trim()
                if (p.isNotEmpty()) candidatePaths.add(p)
            }
            val validPaths = mutableListOf<String>()
            candidatePaths.take(15).forEachIndexed { idx, rawPath ->
                val rel = if (rawPath.startsWith(app.filesDir.path)) rawPath.removePrefix(app.filesDir.path).trimStart('/', '\\') else rawPath.trimStart('/', '\\')
                val isValid = rel.isNotEmpty() && rel.substringBefore('/') in roots && !rel.contains("..") && !File(rel).isAbsolute
                val targetFile = if (isValid) File(app.filesDir, rel) else null
                if (isValid && targetFile != null && targetFile.exists() && targetFile.isFile) {
                    val field = if (candidatePaths.size == 1 && row.isNull("imagePaths")) "imagePath" else "imagePaths:$idx"
                    validPaths.add(rel)
                    add("notes", row, field, rel)
                }
            }
            if (validPaths.isEmpty()) {
                row.put("imagePath", JSONObject.NULL)
                row.put("imagePaths", JSONObject.NULL)
            } else {
                row.put("imagePath", validPaths.first())
                if (validPaths.size > 1 || !row.isNull("imagePaths")) {
                    row.put("imagePaths", JSONArray(validPaths).toString())
                } else {
                    row.put("imagePaths", JSONObject.NULL)
                }
            }
        }
        // Smart Note pictures. Pictures of locked notes are encrypted on the phone; the backup carries their real bytes.
        val smartRows=data.getJSONArray("smart_notes")
        for(i in 0 until smartRows.length()) { val row=smartRows.getJSONObject(i)
            SmartNoteImageStore.referencedFiles(smartNoteText(row)).forEach { name ->
                if(validPictureName(name) && SmartNoteImageStore.readBytes(app,name)!=null)
                    add("smart_notes",row,"img:$name","${SmartNoteImageStore.FOLDER}/$name",smartPicture=true)
            }
        }
        val rows=vault.getJSONArray("records");for(i in 0 until rows.length()) { val row=rows.getJSONObject(i)
            if(!row.isNull("imageFile")) {
                val path=row.optString("imageFile","").trim()
                if(path.isNotEmpty() && File(path).name==path && app.passwordVaultRepository.hasImageFile(path)) {
                    add("passwords",row,"imageFile",path,true)
                } else {
                    row.put("imageFile",JSONObject.NULL)
                }
            }
        }
        val trashRows=vault.optJSONArray("trash")
        if(trashRows != null) {
            for(i in 0 until trashRows.length()) {
                val row=trashRows.getJSONObject(i)
                if(!row.isNull("imageFile")) {
                    val path=row.optString("imageFile","").trim()
                    if(path.isNotEmpty() && File(path).name==path && app.passwordVaultRepository.hasImageFile(path)) {
                        add("passwords_trash",row,"imageFile",path,true)
                    } else {
                        row.put("imageFile",JSONObject.NULL)
                    }
                }
            }
        }
        return result
    }
    suspend fun export(target:File,headerFactory:()->Pair<JSONObject,ByteArray> = { BackupCrypto.header(app) },progress:(String)->Unit) = RecallDataGate.access {
        withContext(Dispatchers.IO) {
            progress("Preparing backup…")
            val coroutine=currentCoroutineContext()
            // Include all saved Recall data plus active non-expired Temporary Click captures; Echo chat history stays local.
            val data=records(includeTemporary=true,includeConversationHistory=false)
            // Filter out any temporary rows whose underlying file was missing on disk (filePath nulled during attachment scan).
            val tempRows = data.optJSONArray("temporary")
            if (tempRows != null) {
                val keptTemp = JSONArray()
                for (i in 0 until tempRows.length()) {
                    val row = tempRows.getJSONObject(i)
                    val rawPath = if (row.isNull("filePath")) "" else row.optString("filePath", "").trim()
                    val rel = if (rawPath.startsWith(app.filesDir.path)) rawPath.removePrefix(app.filesDir.path).trimStart('/', '\\') else rawPath.trimStart('/', '\\')
                    val f = if (rel.isNotEmpty() && rel.substringBefore('/') in roots && !rel.contains("..")) File(app.filesDir, rel) else null
                    if (f != null && f.exists() && f.isFile) keptTemp.put(row)
                }
                data.put("temporary", keptTemp)
            }
            synchronized(app.passwordVaultRepository) {
                val vault=app.passwordVaultRepository.portableBackup()
                val prefs=snapshotPreferences(includeConversationHistory=false);prefs.remove("recall_password_vault")
                val manifest=attachments(data,vault) { coroutine.ensureActive() }
                val settings=BackupSettings.snapshot(app)
                val payload=JSONObject().put("payloadVersion",1).put("collections",data).put("vault",vault)
                    .put("preferences",prefs).put("settings",settings).put("attachments",JSONArray(manifest.map { it.first }))
                validate(data,vault,prefs,payload.getJSONArray("attachments"));BackupSettings.validate(settings)
                progress("Encrypting… ${android.text.format.Formatter.formatFileSize(app,manifest.sumOf { it.first.getLong("size") })} of attachments")
                val (header,key)=headerFactory()
                val output=BackupCrypto.EncryptedOutput(target.outputStream().buffered(),header,key)
                ZipOutputStream(output).use { zip ->
                    zip.putNextEntry(ZipEntry("payload.json"))
                    val bytes=payload.toString().toByteArray(Charsets.UTF_8)
                    try { require(bytes.size<=64*1024*1024);zip.write(bytes) } finally { bytes.fill(0) };zip.closeEntry()
                    manifest.forEach { (item,source) ->
                        zip.putNextEntry(ZipEntry("a/${item.getString("id")}"))
                        val digest=MessageDigest.getInstance("SHA-256");var count=0L;val buffer=ByteArray(BackupCrypto.CHUNK)
                        try { source().use { input -> while(true) { coroutine.ensureActive();val n=input.read(buffer);if(n<0)break
                            digest.update(buffer,0,n);zip.write(buffer,0,n);count+=n } } }
                        finally { buffer.fill(0) }
                        require(count==item.getLong("size") && digest.digest().b64()==item.getString("hash"));zip.closeEntry()
                    }
                }
            }
        }
    }
    private fun readBounded(input:InputStream,limit:Long):ByteArray {
        require(limit in 0..64L*1024*1024)
        val out=ByteArrayOutputStream();val buffer=ByteArray(BackupCrypto.CHUNK);var count=0L
        try { while(true) { val n=input.read(buffer);if(n<0)break;count+=n;require(count<=limit);out.write(buffer,0,n) };return out.toByteArray() }
        finally { buffer.fill(0);out.reset() }
    }
    private fun validate(data:JSONObject,vault:JSONObject,prefs:JSONObject,manifest:JSONArray) {
        val expectedKeys = BackupCollections.map { it.name }.toSet()
        val optionalCollections = setOf("temporary", "smart_folders", "smart_notes", "smart_note_annotations", "smart_note_versions", "record_links")
        val presentKeys = data.keys().asSequence().toSet()
        require(presentKeys == expectedKeys || (expectedKeys - presentKeys).all { it in optionalCollections })
        BackupCollections.filter { data.has(it.name) }.forEach { spec ->
            val rows=data.getJSONArray(spec.name);require(rows.length()<=100_000);val ids=mutableSetOf<Long>()
            for(i in 0 until rows.length()) { val row=rows.getJSONObject(i)
                // Backups made before sticky note pictures existed have no "imagePath"; treat it as absent (null).
                val expected=spec.fields.map { it.name }.toSet();val present=row.keys().asSequence().toSet()
                val addedLater=when(spec.name) { "notes" -> setOf("imagePath","pinned","imagePaths","pinnedOrder","locked");"entries" -> setOf("cardKind","secureData");"reminders" -> setOf("repeatRule","highPriority");"files" -> setOf("title","description","folderId");else -> emptySet() }
                require(present.all { it in expected } && (expected-present-addedLater).isEmpty())
                if (spec.fields.any { it.name == "id" }) {
                    require(row.getLong("id")>0 && ids.add(row.getLong("id")))
                }
                spec.fields.forEach { f -> if(row.isNull(f.name))require(!f.required) else when(f.kind) {
                    "INTEGER" -> require(row.get(f.name) is Int || row.get(f.name) is Long)
                    "REAL" -> require(row.get(f.name) is Number && row.getDouble(f.name).isFinite())
                    else -> require(row.get(f.name) is String && row.getString(f.name).length<=5_000_000)
                } }
            }
        }
        val folderIds = (0 until data.getJSONArray("file_folders").length())
            .map { data.getJSONArray("file_folders").getJSONObject(it).getLong("id") }.toSet()
        for (i in 0 until data.getJSONArray("files").length()) {
            val file = data.getJSONArray("files").getJSONObject(i)
            if (!file.isNull("folderId")) require(file.getLong("folderId") in folderIds)
        }
        val cards=data.getJSONArray("cards");val cardIds=(0 until cards.length()).map { cards.getJSONObject(it).getLong("id") }.toSet()
        require((0 until cards.length()).map { cards.getJSONObject(it).getString("normalizedName") }.toSet().size==cards.length())
        val entries=data.getJSONArray("entries");for(i in 0 until entries.length())require(entries.getJSONObject(i).getLong("cardId") in cardIds)
        val categories=vault.getJSONArray("categories");require(categories.length() in 1..10_000)
        val names=(0 until categories.length()).map { categories.getString(it) }
        require(names.any { it=="Uncategorized" } && names.all { it.length in 1..48 && it.none(Char::isISOControl) })
        require(names.map { it.lowercase(java.util.Locale.ROOT) }.distinct().size==names.size)
        val passwords=vault.getJSONArray("records");val ids=mutableSetOf<String>();require(passwords.length()<=100_000)
        for(i in 0 until passwords.length()) { val row=passwords.getJSONObject(i)
            require(row.getString("id").length in 1..200 && ids.add(row.getString("id")))
            listOf("title","username","password","note","section").forEach { require(row.get(it) is String && row.getString(it).length<=5_000_000) }
            require(row.getString("section") in names)
        }
        val prefKeys=prefs.keys().asSequence().toSet()-"recall_archive"-"recall_view_modes"
        val expectedPreferences=(preferenceNames+"recall_screenshots").toSet()
        require(prefKeys==expectedPreferences || prefKeys==(expectedPreferences-"ask_history"))
        prefs.optJSONObject("recall_archive")?.let { archived ->
            require(archived.keys().asSequence().all { it=="archived_keys" })
            archived.optJSONArray("archived_keys")?.let { a -> require(a.length()<=100_000);for(i in 0 until a.length())require(a.get(i) is String) }
        }
        prefs.optJSONObject("recall_view_modes")?.let { modes ->
            modes.keys().forEach { k ->
                val v = modes.get(k)
                when (v) {
                    is Boolean -> Unit
                    is String -> require(v == "Grid" || v == "List" || v == "Gallery")
                    is JSONArray -> {
                        // The Library card editor stores expanded card keys as a StringSet in this preferences file.
                        require(k == "library_hub_wide_cards" && v.length() <= 100_000)
                        for (index in 0 until v.length()) {
                            val key = v.get(index)
                            require(key is String && key.startsWith("category-") && key.length <= 100)
                        }
                    }
                    else -> require(false)
                }
            }
        }
        require(prefs.getJSONObject("recall_screenshots").get("enabled") is Boolean)
        val allowed=mapOf(
            "recall_library_card_state" to setOf(
                "pinned_keys",
                "locked_keys",
                "card_order",
                "pinned_card_order",
                "category_card_migrated_v2",
                "merged_cards_migrated_v1",
                "documents_split_migrated_v1",
                "pinned_folder_order",
                "navigation_library_card",
            ),
            "recall_home_pins" to setOf("thing_ids"),
            "ask_history" to setOf("current"),
        )
        allowed.forEach { (name,keys) -> val values=if(name=="ask_history")prefs.optJSONObject(name) ?: return@forEach else prefs.getJSONObject(name)
            require(values.keys().asSequence().all { it in keys });values.keys().forEach { k -> val v=values.get(k)
                require(v is String || v is Boolean || v is JSONArray);if(v is JSONArray)require(v.length()<=100_000) }
        }
        val library=prefs.getJSONObject("recall_library_card_state")
        listOf("pinned_keys","locked_keys").forEach { k -> if(library.has(k)) {
            val values=library.getJSONArray(k);require(k!="pinned_keys" || values.length()<=com.recall.app.data.LibraryCardStateRepository.MAX_PINNED_KEYS)
            for(i in 0 until values.length())require(values.get(i) is String)
        } }
        if(library.has("card_order"))JSONArray(library.getString("card_order")).let { a -> for(i in 0 until a.length())require(a.get(i) is String) }
        if(library.has("pinned_card_order"))JSONArray(library.getString("pinned_card_order")).let { a -> for(i in 0 until a.length())require(a.get(i) is String) }
        if(library.has("pinned_folder_order"))JSONArray(library.getString("pinned_folder_order")).let { a -> for(i in 0 until a.length())require(a.get(i) is String) }
        if(library.has("category_card_migrated_v2"))require(library.get("category_card_migrated_v2") is Boolean)
        if(library.has("merged_cards_migrated_v1"))require(library.get("merged_cards_migrated_v1") is Boolean)
        if(library.has("documents_split_migrated_v1"))require(library.get("documents_split_migrated_v1") is Boolean)
        if(library.has("navigation_library_card")) {
            require(library.get("navigation_library_card") is String)
            require(library.getString("navigation_library_card") in setOf(
                com.recall.app.data.LibraryCardStateRepository.DOCUMENTS_KEY,
                com.recall.app.data.LibraryCardStateRepository.PASSWORDS_KEY,
                com.recall.app.data.LibraryCardStateRepository.YOUR_CARDS_KEY,
                com.recall.app.data.LibraryCardStateRepository.VAULT_KEY,
                com.recall.app.data.LibraryCardStateRepository.SECURITY_KEY,
                com.recall.app.data.LibraryCardStateRepository.CAPTURES_KEY,
                com.recall.app.data.LibraryCardStateRepository.COMMITMENTS_KEY,
                com.recall.app.data.LibraryCardStateRepository.STICKY_NOTES_KEY,
                "category-SharedVault", "category-Things", "category-Passwords", "category-Receipts",
                "category-Warranties", "category-Subscriptions", "category-Files", "category-Screenshots",
                "category-Reminders",
            ))
        }
        val pins=prefs.getJSONObject("recall_home_pins")
        if(pins.has("thing_ids"))pins.getJSONArray("thing_ids").let { a -> require(a.length()<=4);for(i in 0 until a.length())require(a.getString(i).toLongOrNull()!=null) }
        prefs.optJSONObject("ask_history")?.let { history ->
            if(history.has("current"))require(history.get("current") is String && history.getString("current").length in 1..200)
        }
        val owners=mutableSetOf<String>();val attachmentIds=mutableSetOf<String>()
        for(i in 0 until manifest.length()) { val m=manifest.getJSONObject(i)
            require(m.getString("id").matches(Regex("[a-f0-9]{32}")) && attachmentIds.add(m.getString("id")))
            require(m.getLong("size")>=0 && m.getString("hash").unb64().size==32)
            val owner=m.getString("owner");val field=m.getString("field");val ownerId=m.get("ownerId").toString()
            require(owners.add("$owner/$ownerId/$field"))
            val rows=when(owner) {
                "passwords" -> passwords
                "passwords_trash" -> vault.optJSONArray("trash") ?: JSONArray()
                else -> data.getJSONArray(owner)
            }
            val row=(0 until rows.length()).map { rows.getJSONObject(it) }.single { it.get("id").toString()==ownerId }
            if (owner == "smart_notes") {
                require(field.startsWith("img:"))
                val name = field.substringAfter("img:")
                require(validPictureName(name) && m.getString("path") == "${SmartNoteImageStore.FOLDER}/$name")
                require(name in SmartNoteImageStore.referencedFiles(smartNoteText(row)))
            } else if (owner == "notes" && field.startsWith("imagePaths:")) {
                val idx = field.substringAfter("imagePaths:").toInt()
                val a = JSONArray(row.getString("imagePaths"))
                require(a.getString(idx) == m.getString("path"))
            } else if (owner == "knowledge" && field.startsWith("extraFiles:")) {
                val idx = field.substringAfter("extraFiles:").toInt()
                val extras = com.recall.app.data.WarrantyMeta.parse(row.optString("note")).extraFiles
                require(idx in extras.indices && extras[idx] == m.getString("path"))
            } else {
                require(row.getString(field)==m.getString("path"))
            }
            if(owner=="passwords" || owner=="passwords_trash") { require(field=="imageFile" && m.getBoolean("password"));require(File(m.getString("path")).name==m.getString("path")) }
            else {
                require(!m.getBoolean("password"))
                if (owner == "smart_notes") {
                    require(field.startsWith("img:")) // fully checked above
                } else if (owner == "notes" && field.startsWith("imagePaths:")) {
                    val idx = field.substringAfter("imagePaths:").toIntOrNull()
                    require(idx != null && idx in 0..14)
                } else if (owner == "knowledge" && field.startsWith("extraFiles:")) {
                    val idx = field.substringAfter("extraFiles:").toIntOrNull()
                    require(idx != null && idx >= 0)
                } else {
                    require(mapOf("locations" to "photoPath","files" to "filePath","knowledge" to "filePath","entries" to "attachmentPath","notes" to "imagePath","temporary" to "filePath")[owner]==field)
                }
                file(m.getString("path"))
            }
        }
        var references=0
        listOf("locations" to "photoPath","files" to "filePath","knowledge" to "filePath","entries" to "attachmentPath","temporary" to "filePath","passwords" to "imageFile").forEach { (c,f) ->
            val rows=if(c=="passwords")passwords else (data.optJSONArray(c) ?: JSONArray())
            for(i in 0 until rows.length()) {
                val row=rows.getJSONObject(i)
                if(!row.isNull(f) && row.optString(f).isNotBlank()) { references++;require("$c/${row.get("id")}/$f" in owners) }
                if(c=="knowledge" && row.optString("type")=="WARRANTY" && !row.isNull("note")) {
                    val extras=com.recall.app.data.WarrantyMeta.parse(row.optString("note")).extraFiles
                    extras.forEachIndexed { idx, _ ->
                        references++
                        require("knowledge/${row.get("id")}/extraFiles:$idx" in owners)
                    }
                }
            }
        }
        vault.optJSONArray("trash")?.let { trashRows ->
            for(i in 0 until trashRows.length()) {
                val row=trashRows.getJSONObject(i)
                if(!row.isNull("imageFile") && row.optString("imageFile").isNotBlank()) {
                    references++
                    require("passwords_trash/${row.get("id")}/imageFile" in owners)
                }
            }
        }
        val noteRows = data.getJSONArray("notes")
        for (i in 0 until noteRows.length()) {
            val row = noteRows.getJSONObject(i)
            if (!row.isNull("imagePaths")) {
                val a = JSONArray(row.getString("imagePaths"))
                for (idx in 0 until a.length()) {
                    references++
                    require("notes/${row.get("id")}/imagePaths:$idx" in owners)
                }
            } else if (!row.isNull("imagePath")) {
                references++
                require("notes/${row.get("id")}/imagePath" in owners)
            }
        }
        // Smart Note pictures were each checked against the note's text in the attachment loop above.
        references += (0 until manifest.length()).count { manifest.getJSONObject(it).getString("owner")=="smart_notes" }
        require(references==manifest.length())
    }
    data class Plan(val payload:JSONObject,val stage:File,val files:Map<String,String>,val header:JSONObject,val stageKey:ByteArray,var account:String?=null) {
        fun close() { stageKey.fill(0);stage.deleteRecursively() }
    }
    fun prepare(source:File,legacyMaster:ByteArray?,requiredMode:String="GOOGLE_ACCOUNT",checkCancelled:()->Unit):Plan {
        val stage=File(app.filesDir,"backup_restore/${UUID.randomUUID()}").apply { mkdirs() }
        val stageKey=randomBytes(32)
        try {
            source.inputStream().buffered().use { raw ->
                val (header,headerBytes)=BackupCrypto.readHeader(raw)
                if(header.getInt("formatVersion")==BackupCrypto.FORMAT)
                    require(header.getString("recoveryMode")==requiredMode)
                val key=BackupCrypto.payloadKey(header,legacyMaster)
                BackupCrypto.DecryptedInput(raw,header,headerBytes,key).use { decrypted ->
                    ZipInputStream(decrypted).use { zip ->
                        require(zip.nextEntry?.name=="payload.json")
                        val bytes=readBounded(zip,64L*1024*1024)
                        val payload=try { JSONObject(String(bytes,Charsets.UTF_8)) } finally { bytes.fill(0) }
                        require(payload.getInt("payloadVersion")==1)
                        val data=payload.getJSONObject("collections");val vault=payload.getJSONObject("vault")
                        // Earlier archives have no file folders or folderId column; keep them restorable as root files.
                        if (!data.has("file_folders")) data.put("file_folders", JSONArray())
                        data.optJSONArray("files")?.let { files ->
                            for (i in 0 until files.length()) {
                                val file = files.getJSONObject(i)
                                if (!file.has("folderId")) file.put("folderId", JSONObject.NULL)
                            }
                        }
                        // Backups made before Smart Notes were included have none of these collections: keep the notes already on this phone.
                        val isAncientSmartBackup = !data.has("smart_notes") && !data.has("smart_folders")
                        if (isAncientSmartBackup) {
                            payload.put("keepSmartNotes", true)
                        }
                        smartCollections.forEach { if (!data.has(it)) data.put(it, JSONArray()) }
                        if (!data.has("record_links")) data.put("record_links", JSONArray())
                        if (!data.has("temporary")) data.put("temporary", JSONArray())
                        val manifest=payload.getJSONArray("attachments");validate(data,vault,payload.getJSONObject("preferences"),manifest);payload.optJSONObject("settings")?.let(BackupSettings::validate)
                        val expected=(0 until manifest.length()).associate { manifest.getJSONObject(it).let { m -> "a/${m.getString("id")}" to m } }
                        val total=expected.values.fold(0L) { sum,m -> Math.addExact(sum,m.getLong("size")) }
                        val stagingSpace=Math.addExact(Math.multiplyExact(total,2L),Math.multiplyExact(expected.size.toLong(),32L*1024))
                        require(stagingSpace < StatFs(app.filesDir.path).availableBytes - 32L*1024*1024)
                        val seen=mutableSetOf<String>();val paths=mutableMapOf<String,String>()
                        while(true) {
                            checkCancelled()
                            val entry=zip.nextEntry ?: break
                            val m=expected[entry.name] ?: error("Unexpected backup entry");require(seen.add(entry.name))
                            val id=m.getString("id");val path=m.getString("path")
                            val passwordImage=m.getBoolean("password")
                            val ext=if(passwordImage) "img.enc" else path.substringAfterLast('.'," ").trim().takeIf { it.matches(Regex("[a-zA-Z0-9]{1,12}")) } ?: "bin"
                            val directory=if(passwordImage) "password_vault" else path.substringBefore('/')
                            val destination="$directory/restore_${stage.name}_$id.$ext";paths[id]=destination
                            val target=File(stage,id);val digest=MessageDigest.getInstance("SHA-256");var count=0L
                            if(passwordImage) {
                                val image=readBounded(zip,m.getLong("size"));count=image.size.toLong();digest.update(image)
                                try { val encrypted=app.passwordVaultRepository.encryptRestoredImage(image)
                                    FileOutputStream(target).use { it.write(encrypted);it.fd.sync() } }
                                finally { image.fill(0) }
                            } else FileOutputStream(target).use { fileOut ->
                                val (stageHeader,stageDataKey)=BackupCrypto.stagingHeader(app,stageKey)
                                val nonClosing=object:FilterOutputStream(fileOut) {
                                    override fun write(bytes:ByteArray,offset:Int,length:Int) { fileOut.write(bytes,offset,length) }
                                    override fun close() { flush() }
                                }
                                BackupCrypto.EncryptedOutput(nonClosing,stageHeader,stageDataKey).use { out ->
                                    val buffer=ByteArray(BackupCrypto.CHUNK)
                                    try { while(true) { checkCancelled();val n=zip.read(buffer);if(n<0)break;count+=n;require(count<=m.getLong("size"))
                                        digest.update(buffer,0,n);out.write(buffer,0,n) } }
                                    finally { buffer.fill(0) }
                                };fileOut.fd.sync()
                            }
                            require(count==m.getLong("size") && digest.digest().b64()==m.getString("hash"))
                        }
                        require(seen==expected.keys);decrypted.authenticateEnd();checkCancelled()
                        return Plan(payload,stage,paths,header,stageKey)
                    }
                }
            }
        } catch(e:Exception) { stageKey.fill(0);stage.deleteRecursively();throw e }
    }
    private suspend fun replaceRecords(data:JSONObject,keepSmartNotes:Boolean=false) = db.withTransaction {
        val sql=db.openHelper.writableDatabase
        sql.execSQL("DELETE FROM `document_index`")
        val kept:Set<String> = if(keepSmartNotes) smartCollections.toSet() else emptySet<String>()
        BackupCollections.asReversed().filter { it.name !in kept }.forEach { sql.execSQL("DELETE FROM `${it.table}`") }
        BackupCollections.filter { it.name !in kept }.forEach { spec ->
            val rows=data.optJSONArray(spec.name) ?: JSONArray()
            for(i in 0 until rows.length()) { val row=rows.getJSONObject(i);val values=ContentValues()
                spec.fields.forEach { f -> if(row.isNull(f.name)) {
                    if(spec.name=="reminders" && f.name=="highPriority")values.put(f.name,0L)
                    else if(spec.name=="notes" && f.name=="pinned")values.put(f.name,0L)
                    else values.putNull(f.name)
                } else when(f.kind) {
                    "INTEGER" -> values.put(f.name,row.getLong(f.name));"REAL" -> values.put(f.name,row.getDouble(f.name))
                    else -> values.put(f.name,row.getString(f.name).let { text ->
                        // Plain card JSON starts with "{" (sealed data is base64 and never does).
                        if(spec.name=="entries" && f.name=="secureData" && text.startsWith("{")) {
                            val clean = runCatching {
                                val o = JSONObject(text)
                                o.remove("cvv")
                                o.toString()
                            }.getOrDefault(text)
                            CardSecrets.seal(clean)
                        } else if(spec.name=="smart_notes" && f.name=="encryptedContent" && text.startsWith(plainPrefix)) {
                            SmartNoteSecrets.seal(text.removePrefix(plainPrefix))
                        } else text })
                } };sql.insert(spec.table,android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE,values)
            }
        }
    }
    private fun saveJournal(data:JSONObject) {
        val bytes=data.toString().toByteArray(Charsets.UTF_8)
        val encrypted=try { secrets.seal(bytes) } finally { bytes.fill(0) }
        val output=journal.startWrite()
        try { output.write(encrypted);journal.finishWrite(output) } catch(e:Exception) { journal.failWrite(output);throw e }
    }
    private fun refreshPreferences() {
        runCatching { app.passwordVaultRepository.reloadAfterRestore() }
        runCatching { app.libraryCardStateRepository.reloadAfterRestore() }
        runCatching { app.archiveRepository.reloadAfterRestore() }
        runCatching { app.thingPinRepository.reloadAfterRestore() }
        runCatching { app.profilePreferences.reloadAfterRestore() }
        runCatching { app.cardActionPreferences.reloadAfterRestore() }
        runCatching { app.homeCardPreferences.reloadAfterRestore() }
        runCatching { app.socialLinks.reloadAfterRestore() }
        runCatching { app.customDaysRepository.reloadAfterRestore() }
        runCatching { app.temporaryClickPreferences.reloadAfterRestore() }
        runCatching { app.claudeAccountPreferences.reloadAfterRestore() }
        runCatching { app.subscriptionAlertPreferences.reloadAfterRestore() }
        runCatching { app.echoMemoryStore.reloadAfterRestore() }
        runCatching { app.appThemePreferences.reloadAfterRestore() }
        runCatching { com.recall.app.floating.CasperPreferences(app).refresh() }
        runCatching { com.recall.app.floating.CasperService.notifyPrefsChanged(app) }
        // The home screen widgets read their preferences straight from storage; redraw with the restored ones.
        runCatching { com.recall.app.widget.QuickActionsWidget.refresh(app) }
        runCatching { com.recall.app.widget.StickyNoteWidget.refresh(app) }
        runCatching { com.recall.app.shortcut.RecallShortcuts.sync(app) }
    }
    private suspend fun reconcileAlarms(oldIds:List<Long>) {
        val scheduler=ReminderScheduler(app)
        oldIds.forEach { runCatching { scheduler.cancel(it) } }
        val now=System.currentTimeMillis()
        db.reminderDao().getEnabledFuture(now).forEach { runCatching { scheduler.schedule(it.id,it.scheduledAt) } }
        runCatching { com.recall.app.reminders.ReminderSnooze.rescheduleAll(app) }
        runCatching { androidx.core.app.NotificationManagerCompat.from(app).cancelAll() }
        runCatching { com.recall.app.reminders.SubscriptionAlerts.rescheduleAll(app) }
    }
    suspend fun recover():Unit = RecallDataGate.exclusive {
        withContext(NonCancellable+Dispatchers.IO) {
            if(journal.baseFile.exists() || File(journal.baseFile.path+".bak").exists()) {
                val bytes=secrets.open(journal.readFully())
                val old=try { JSONObject(String(bytes,Charsets.UTF_8)) } finally { bytes.fill(0) }
                val ids=db.reminderDao().allIds()
                // A journal written before Smart Notes were backed up has no notes in it; leave the notes on the phone alone.
                replaceRecords(old.getJSONObject("collections"),keepSmartNotes=!old.getJSONObject("collections").has("smart_notes"));putPreferences(old.getJSONObject("preferences"))
                old.optJSONObject("settings")?.let { BackupSettings.apply(app,it) };refreshPreferences()
                reconcileAlarms(ids)
                val paths=old.getJSONArray("newPaths")
                for(i in 0 until paths.length()) {
                    val path=paths.getString(i)
                    require(path.matches(Regex("(password_vault|thing_photos|files|screenshots|receipts|warranties|subscriptions|voice_notes|custom_library|smart_note_images|drop)/restore_[a-f0-9-]+_[a-f0-9]{32}\\.[a-zA-Z0-9.]+")))
                    File(app.filesDir,path).delete()
                };journal.delete()
            }
            File(app.filesDir,"backup_restore").deleteRecursively()
        }
    }
    suspend fun restore(plan:Plan):Unit = RecallDataGate.access {
        withContext(NonCancellable+Dispatchers.IO) {
            val payload=plan.payload;val data=payload.getJSONObject("collections");val vault=payload.getJSONObject("vault")
            val prefs=payload.getJSONObject("preferences")
            val manifest=payload.getJSONArray("attachments")
            val keepSmartNotes=payload.optBoolean("keepSmartNotes",false)
            val lockedPictures=mutableSetOf<String>() // restored picture files that belong to locked notes
            for(i in 0 until manifest.length()) { val m=manifest.getJSONObject(i);val owner=m.getString("owner")
                val rows=when(owner) {
                    "passwords" -> vault.getJSONArray("records")
                    "passwords_trash" -> vault.optJSONArray("trash") ?: JSONArray()
                    else -> data.getJSONArray(owner)
                }
                val row=(0 until rows.length()).map { rows.getJSONObject(it) }.single { it.get("id").toString()==m.get("ownerId").toString() }
                val path=plan.files.getValue(m.getString("id"))
                val field=m.getString("field")
                if (owner == "smart_notes" && field.startsWith("img:")) {
                    // The picture gets a new file name on this phone; point the note's text at it.
                    val from = "(sn-img:${field.substringAfter("img:")})"
                    val to = "(sn-img:${path.substringAfter('/')})"
                    val sealed = if (row.isNull("encryptedContent")) "" else row.getString("encryptedContent")
                    if (sealed.startsWith(plainPrefix)) row.put("encryptedContent", plainPrefix + sealed.removePrefix(plainPrefix).replace(from, to))
                    else row.put("content", row.getString("content").replace(from, to))
                    if (row.getLong("isLocked") == 1L) lockedPictures.add(path)
                } else if (owner == "notes" && field.startsWith("imagePaths:")) {
                    val idx = field.substringAfter("imagePaths:").toInt()
                    val a = if (row.isNull("imagePaths")) JSONArray() else runCatching { JSONArray(row.getString("imagePaths")) }.getOrDefault(JSONArray())
                    while (a.length() <= idx) a.put("")
                    a.put(idx, path)
                    row.put("imagePaths", a.toString())
                    if (idx == 0) row.put("imagePath", path)
                } else if (owner == "knowledge" && field.startsWith("extraFiles:")) {
                    val idx = field.substringAfter("extraFiles:").toInt()
                    val info = com.recall.app.data.WarrantyMeta.parse(row.optString("note"))
                    val updatedExtras = info.extraFiles.toMutableList()
                    while (updatedExtras.size <= idx) updatedExtras.add("")
                    updatedExtras[idx] = path
                    row.put("note", com.recall.app.data.WarrantyMeta.compose(info.copy(extraFiles = updatedExtras)))
                } else {
                    row.put(field, if(owner=="passwords" || owner=="passwords_trash") path.substringAfter('/') else path)
                    if (owner == "notes" && field == "imagePath") {
                        val a = JSONArray().put(path)
                        row.put("imagePaths", a.toString())
                    }
                }
            }
            prefs.put("recall_password_vault",app.passwordVaultRepository.preparePortableRestore(vault))
            val old=JSONObject().put("collections",records(true)).put("preferences",synchronized(app.passwordVaultRepository) { snapshotPreferences() })
                .put("settings",BackupSettings.snapshot(app)).put("newPaths",JSONArray(plan.files.values.toList()))
            val oldIds=db.reminderDao().allIds();saveJournal(old)
            try {
                plan.files.forEach { (id,path) ->
                    val destination=File(app.filesDir,path);destination.parentFile?.mkdirs();check(!destination.exists())
                    val item=(0 until manifest.length()).map { manifest.getJSONObject(it) }.single { it.getString("id")==id }
                    val staged=File(plan.stage,id)
                    if(item.getBoolean("password"))check(staged.renameTo(destination))
                    else staged.inputStream().buffered().use { raw ->
                        val (stageHeader,stageBytes)=BackupCrypto.readHeader(raw)
                        val stageDataKey=BackupCrypto.payloadKey(stageHeader,plan.stageKey)
                        BackupCrypto.DecryptedInput(raw,stageHeader,stageBytes,stageDataKey).use { input ->
                            FileOutputStream(destination).use { out ->
                                val buffer=ByteArray(BackupCrypto.CHUNK);val digest=MessageDigest.getInstance("SHA-256");var size=0L
                                try { while(true) { val n=input.read(buffer);if(n<0)break;size+=n
                                    require(size<=item.getLong("size"));digest.update(buffer,0,n);out.write(buffer,0,n) }
                                    require(size==item.getLong("size") && digest.digest().b64()==item.getString("hash"));out.fd.sync()
                                } finally { buffer.fill(0) }
                            }
                        }
                    }
                    // Pictures of locked notes are stored encrypted, like the note text.
                    if(path in lockedPictures)check(SmartNoteImageStore.protectFile(destination))
                }
                replaceRecords(data,keepSmartNotes);putPreferences(prefs);payload.optJSONObject("settings")?.let { BackupSettings.apply(app,it) };refreshPreferences();reconcileAlarms(oldIds)
                journal.delete() // All stores committed; no old files were deleted before this point.
                check(!journal.baseFile.exists())
                com.recall.app.reminders.ReminderSnooze.cancelAll(app)
                // Only after the rollback boundary is retired, remove obsolete private copies.
                runCatching {
                    listOf("locations" to "photoPath","files" to "filePath","knowledge" to "filePath","entries" to "attachmentPath","notes" to "imagePath","temporary" to "filePath").forEach { (c,f) ->
                        val rows=old.getJSONObject("collections").optJSONArray(c) ?: JSONArray()
                        for(i in 0 until rows.length()) {
                            val row=rows.getJSONObject(i)
                            if(!row.isNull(f))runCatching { file(row.getString(f)).delete() }
                            if(c=="notes" && !row.isNull("imagePaths")) {
                                runCatching {
                                    val arr=JSONArray(row.getString("imagePaths"))
                                    for(j in 0 until arr.length()) runCatching { file(arr.getString(j)).delete() }
                                }
                            }
                            if(c=="knowledge" && row.optString("type")=="WARRANTY" && !row.isNull("note")) {
                                com.recall.app.data.WarrantyMeta.parse(row.optString("note")).extraFiles.forEach { p ->
                                    runCatching { file(p).delete() }
                                }
                            }
                        }
                    }
                    if(!keepSmartNotes) {
                        val oldNotes=old.getJSONObject("collections").optJSONArray("smart_notes") ?: JSONArray()
                        for(i in 0 until oldNotes.length()) SmartNoteImageStore.referencedFiles(smartNoteText(oldNotes.getJSONObject(i))).forEach { name ->
                            if(validPictureName(name))runCatching { SmartNoteImageStore.file(app,name).delete() }
                        }
                    }
                    val newImages=(app.passwordVaultRepository.entries.value.mapNotNull { it.imageFile } +
                        app.passwordVaultRepository.trash.value.mapNotNull { it.imageFile }).toSet()
                    File(app.filesDir,"password_vault").listFiles()?.filter { it.isFile && it.name !in newImages }?.forEach { it.delete() }
                }
                app.appScope.launch(Dispatchers.IO) {
                    runCatching {
                        val filesArr = data.optJSONArray("files") ?: JSONArray()
                        for (i in 0 until filesArr.length()) {
                            val r = filesArr.getJSONObject(i)
                            val id = r.getLong("id")
                            val p = if (r.isNull("filePath")) null else r.optString("filePath").takeIf { it.isNotBlank() }
                            if (p != null) {
                                val f = file(p)
                                val mime = if (r.isNull("mimeType")) null else r.optString("mimeType")
                                val name = if (r.isNull("displayName")) f.name else r.optString("displayName", f.name)
                                if (f.isFile) app.documentIndexer.indexFile(id, f, mime, name)
                            }
                        }
                    }
                }
                runCatching { plan.close() }
            } catch(e:Exception) {
                try { recover() } catch(recovery:Exception) {
                    RecallDataGate.freeze();app.backupReady.value=false;app.backupRecoveryFailed.value=true;throw recovery
                };throw e
            }
        }
    }
}
