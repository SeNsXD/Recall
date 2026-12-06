package com.recall.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class PasswordVaultEntry(
    val id: String,
    val title: String,
    val username: String = "",
    val password: String = "",
    val note: String = "",
    val imageFile: String? = null,
    val section: String = "Uncategorized",
    val website: String = "",
    val favorite: Boolean = false,
    /** Epoch millis of the last content edit; 0 when unknown (older entries). Favouriting does not change it. */
    val updatedAt: Long = 0L,
    /** Epoch millis when the entry was first saved; 0 for entries saved before this field existed. */
    val createdAt: Long = 0L,
    /** Epoch millis of the last time the password was copied or revealed; 0 if never. Does not change [updatedAt]. */
    val lastUsedAt: Long = 0L,
    /** Epoch millis when the entry was moved to the vault's own trash; 0 for live entries. */
    val deletedAt: Long = 0L,
    /** Previous password before the most recent update; empty if never changed. */
    val previousPassword: String = "",
    /** Previous username before the most recent update; empty if never changed. */
    val previousUsername: String = "",
    /** Previous title before the most recent update; empty if never changed. */
    val previousTitle: String = "",
    /** Epoch millis of the previous version before the most recent update; 0 if never updated. */
    val previousUpdatedAt: Long = 0L,
) {
    val effectiveWebsite: String
        get() = website.ifBlank {
            note.lineSequence()
                .firstOrNull { it.startsWith("URL:", ignoreCase = true) }
                ?.substringAfter(':')?.trim().orEmpty()
        }
}

/**
 * Small encrypted-at-rest password vault. Plain credentials never go into Room or SharedPreferences.
 * AES/GCM key material is generated and held by Android Keystore; only ciphertext is persisted.
 */
class PasswordVaultRepository(private val context: Context) {
    private fun requireLocalWrite() {
        check((context.applicationContext as? com.recall.app.RecallApplication)?.backupRepository?.maintenance?.value?.startsWith("Restoring")!=true) { "Restore in progress" }
    }
    private val prefs = context.getSharedPreferences("recall_password_vault", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "password_vault").apply { mkdirs() }
    private var loadFailed = false
    private var revision = 0L
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<PasswordVaultEntry>> = _entries
    private val _customSections = MutableStateFlow(loadSections())
    val customSections: StateFlow<List<String>> = _customSections
    private var trashFailed = false
    private val _trash = MutableStateFlow(loadTrash())
    /** Passwords deleted from the vault. They stay here for [TRASH_DAYS] days and are separate from the Library bin. */
    val trash: StateFlow<List<PasswordVaultEntry>> = _trash

    /** Reuse encrypted section metadata; the managed list includes defaults and empty categories. */
    private fun normalizedCategory(name: String): String {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        require(clean.length in 1..48 && clean.none(Char::isISOControl)) { "Choose a category name of 1-48 characters." }
        return clean
    }

    @Synchronized
    fun createSection(name: String): String {
        requireLocalWrite()
        ensureLoaded()
        val clean = normalizedCategory(name)
        require(_customSections.value.none { it.equals(clean, true) }) { "A category with this name already exists." }
        val sections = _customSections.value + clean
        persistCategories(_entries.value, sections)
        return clean
    }

    @Synchronized
    fun renameSection(oldName: String, newName: String) {
        requireLocalWrite()
        ensureLoaded()
        require(!oldName.equals("Uncategorized", true)) { "Uncategorized is the fallback category." }
        val clean = normalizedCategory(newName)
        require(_customSections.value.any { it.equals(oldName, true) }) { "Category no longer exists." }
        require(_customSections.value.none { !it.equals(oldName, true) && it.equals(clean, true) }) { "A category with this name already exists." }
        val sections = _customSections.value.map { if(it.equals(oldName, true)) clean else it }
        val entries = _entries.value.map { if(it.section.equals(oldName, true)) it.copy(section = clean) else it }
        persistCategories(entries, sections)
    }

    @Synchronized
    fun deleteSection(name: String) {
        requireLocalWrite()
        ensureLoaded()
        require(!name.equals("Uncategorized", true)) { "Uncategorized is the fallback category." }
        require(_customSections.value.any { it.equals(name, true) }) { "Category no longer exists." }
        val sections = _customSections.value.filterNot { it.equals(name, true) }
        val entries = _entries.value.map { if(it.section.equals(name, true)) it.copy(section = "Uncategorized") else it }
        persistCategories(entries, sections)
    }

    @Synchronized
    fun reorderSections(fromIndex: Int, toIndex: Int) {
        requireLocalWrite()
        ensureLoaded()
        val sections = _customSections.value.toMutableList()
        if (fromIndex in sections.indices && toIndex in sections.indices && fromIndex != toIndex) {
            val item = sections.removeAt(fromIndex)
            sections.add(toIndex, item)
            persistCategories(_entries.value, sections)
        }
    }

    /** Replaces the saved category order. Unknown names are ignored; missing categories stay at the end. */
    @Synchronized
    fun setSectionOrder(order: List<String>) {
        requireLocalWrite()
        ensureLoaded()
        val current = _customSections.value
        val ranked = order.mapNotNull { name -> current.firstOrNull { it.equals(name, true) } }
            .distinctBy { it.lowercase(java.util.Locale.ROOT) }
        val missing = current.filter { existing -> ranked.none { it.equals(existing, true) } }
        val next = ranked + missing
        if (next != current) persistCategories(_entries.value, next)
    }

    /** Category changes and credential reassignment use one checked encrypted preference commit. */
    private fun persistCategories(entries: List<PasswordVaultEntry>, sections: List<String>) {
        persist(entries, sections = sections)
        _customSections.value = sections
        _entries.value = entries
        revision++
    }

    private fun loadSections(): List<String> {
        val encoded = prefs.getString("sections_blob", null)
        return runCatching {
            val stored = if(encoded == null) emptyList() else {
                val bytes = decryptBytes(Base64.decode(encoded, Base64.NO_WRAP))
                val array = try { JSONArray(String(bytes, Charsets.UTF_8)) } finally { bytes.fill(0) }
                List(array.length()) { array.getString(it) }
            }
            // Existing custom-only section blobs gain defaults once. Deleted/renamed defaults do not reappear.
            val seed = if(prefs.getBoolean("categories_managed", false)) {
                if (stored.isEmpty()) DEFAULT_SECTIONS else stored
            } else DEFAULT_SECTIONS + stored
            (seed + _entries.value.map { it.section } + "Uncategorized")
                .map { normalizedCategory(it) }.distinctBy { it.lowercase(java.util.Locale.ROOT) }
        }.getOrElse { loadFailed = true; emptyList() }
    }

    @Synchronized
    fun save(entry: PasswordVaultEntry): PasswordVaultEntry {
        requireLocalWrite()
        ensureLoaded()
        val rawSection = entry.section.trim()
        val cleanSection = if (rawSection.isBlank() || rawSection.equals("Uncategorized", true)) {
            "Uncategorized"
        } else {
            runCatching { normalizedCategory(rawSection) }.getOrDefault("Uncategorized")
        }
        val existingMatch = _customSections.value.firstOrNull { it.equals(cleanSection, true) }
        val targetSection = existingMatch ?: cleanSection
        val normalized = entry.copy(
            id = entry.id.ifBlank { UUID.randomUUID().toString() },
            section = targetSection
        )
        val list = _entries.value.toMutableList()
        val index = list.indexOfFirst { it.id == normalized.id }
        val prior = list.getOrNull(index)
        val now = System.currentTimeMillis()
        val stamped = when {
            prior == null -> normalized.copy(
                updatedAt = now,
                createdAt = if (normalized.createdAt > 0L) normalized.createdAt else now,
                deletedAt = 0L,
            )
            prior.copy(
                favorite = normalized.favorite,
                updatedAt = normalized.updatedAt,
                lastUsedAt = normalized.lastUsedAt,
                previousPassword = normalized.previousPassword,
                previousUsername = normalized.previousUsername,
                previousTitle = normalized.previousTitle,
                previousUpdatedAt = normalized.previousUpdatedAt,
            ) != normalized -> {
                val nextPrevPassword = if (prior.password != normalized.password && prior.password.isNotEmpty()) prior.password else prior.previousPassword
                val nextPrevUsername = if (prior.username != normalized.username && prior.username.isNotBlank()) prior.username else prior.previousUsername
                val nextPrevTitle = if (prior.title != normalized.title && prior.title.isNotBlank()) prior.title else prior.previousTitle
                val nextPrevUpdatedAt = if (prior.updatedAt > 0L) prior.updatedAt else prior.createdAt
                normalized.copy(
                    updatedAt = now,
                    createdAt = if (prior.createdAt > 0L) prior.createdAt else now,
                    deletedAt = 0L,
                    previousPassword = nextPrevPassword,
                    previousUsername = nextPrevUsername,
                    previousTitle = nextPrevTitle,
                    previousUpdatedAt = nextPrevUpdatedAt,
                )
            }
            else -> normalized.copy(
                updatedAt = prior.updatedAt,
                createdAt = prior.createdAt,
                deletedAt = 0L,
                previousPassword = prior.previousPassword,
                previousUsername = prior.previousUsername,
                previousTitle = prior.previousTitle,
                previousUpdatedAt = prior.previousUpdatedAt,
            )
        }
        if (index >= 0) list[index] = stamped else list.add(0, stamped)

        if (targetSection != "Uncategorized" && existingMatch == null) {
            val updatedSections = _customSections.value + targetSection
            persist(list, sections = updatedSections)
            _customSections.value = updatedSections
        } else {
            persist(list)
        }
        _entries.value = list
        revision++
        return stamped
    }

    /** Stores shared text as an encrypted note; the caller must authenticate before invoking this. */
    @Synchronized
    fun saveSharedText(title: String, text: String): PasswordVaultEntry {
        require(text.isNotBlank()) { "There is no text to save" }
        return save(PasswordVaultEntry(id = UUID.randomUUID().toString(), title = title.ifBlank { "Shared password" },
            note = text, section = "Shared Vault"))
    }

    /** Stores a reviewed password image as an encrypted vault attachment. */
    @Synchronized
    fun saveSharedImage(title: String, source: File): PasswordVaultEntry {
        require(source.isFile) { "Shared image is no longer available" }
        val id = UUID.randomUUID().toString()
        val encryptedImage = attachImage(id, Uri.fromFile(source)) ?: error("Couldn't add this image to Passwords")
        return try {
            save(PasswordVaultEntry(id = id, title = title.ifBlank { "Shared password image" },
                imageFile = encryptedImage, note = "Shared from Shared Vault", section = "Shared Vault"))
        } catch (t: Throwable) {
            File(dir, encryptedImage).delete()
            throw t
        }
    }

    @Synchronized
    fun delete(id: String) {
        requireLocalWrite()
        ensureLoaded()
        val existing = _entries.value.firstOrNull { it.id == id }
        existing?.imageFile?.let { File(dir, it).delete() }
        val list = _entries.value.filterNot { it.id == id }
        persist(list)
        _entries.value = list
        revision++
    }

    /** Pins or unpins a password. Only the pin changes; the edit date stays as it was. */
    @Synchronized
    fun setFavorite(id: String, favorite: Boolean) {
        requireLocalWrite()
        ensureLoaded()
        val list = _entries.value.map { if (it.id == id) it.copy(favorite = favorite) else it }
        persist(list)
        _entries.value = list
        revision++
    }

    /** Pins or unpins several passwords in one save. */
    @Synchronized
    fun setFavoriteMany(ids: Set<String>, favorite: Boolean) {
        requireLocalWrite()
        ensureLoaded()
        if (ids.isEmpty()) return
        val list = _entries.value.map { if (it.id in ids) it.copy(favorite = favorite) else it }
        persist(list)
        _entries.value = list
        revision++
    }

    /** Moves several passwords to the vault's own trash in one step. Their images are kept so they can be restored. */
    @Synchronized
    fun moveToTrashMany(ids: Set<String>) {
        requireLocalWrite()
        ensureLoaded()
        ensureTrashLoaded()
        val moving = _entries.value.filter { it.id in ids }
        if (moving.isEmpty()) return
        val now = System.currentTimeMillis()
        val nextTrash = moving.map { it.copy(deletedAt = now) } + _trash.value.filterNot { it.id in ids }
        persistTrash(nextTrash)
        _trash.value = nextTrash
        val list = _entries.value.filterNot { it.id in ids }
        persist(list)
        _entries.value = list
        revision++
    }

    /** Remembers that the password was just copied or revealed, so it can be listed under recently used. */
    @Synchronized
    fun markUsed(id: String) {
        requireLocalWrite()
        ensureLoaded()
        val now = System.currentTimeMillis()
        val list = _entries.value.map { if (it.id == id) it.copy(lastUsedAt = now) else it }
        persist(list)
        _entries.value = list
        revision++
    }

    /** Moves a password into the vault's own trash. Its image is kept so it can be restored. */
    @Synchronized
    fun moveToTrash(id: String) {
        requireLocalWrite()
        ensureLoaded()
        ensureTrashLoaded()
        val existing = _entries.value.firstOrNull { it.id == id } ?: return
        val nextTrash = listOf(existing.copy(deletedAt = System.currentTimeMillis())) + _trash.value.filterNot { it.id == id }
        persistTrash(nextTrash)
        _trash.value = nextTrash
        val list = _entries.value.filterNot { it.id == id }
        persist(list)
        _entries.value = list
        revision++
    }

    /** Puts a trashed password back into the vault. */
    @Synchronized
    fun restoreFromTrash(id: String) {
        requireLocalWrite()
        ensureLoaded()
        ensureTrashLoaded()
        val item = _trash.value.firstOrNull { it.id == id } ?: return
        val restored = item.copy(deletedAt = 0L)
        val section = _customSections.value.firstOrNull { it.equals(restored.section, true) } ?: "Uncategorized"
        val list = listOf(restored.copy(section = section)) + _entries.value.filterNot { it.id == id }
        persist(list)
        _entries.value = list
        val nextTrash = _trash.value.filterNot { it.id == id }
        persistTrash(nextTrash)
        _trash.value = nextTrash
        revision++
    }

    /** Permanently removes one trashed password and its image. */
    @Synchronized
    fun deleteFromTrash(id: String) {
        requireLocalWrite()
        ensureTrashLoaded()
        val item = _trash.value.firstOrNull { it.id == id } ?: return
        val nextTrash = _trash.value.filterNot { it.id == id }
        persistTrash(nextTrash)
        _trash.value = nextTrash
        item.imageFile?.let { File(dir, it).delete() }
    }

    /** Permanently removes everything in the trash. */
    @Synchronized
    fun emptyTrash() {
        requireLocalWrite()
        ensureTrashLoaded()
        val old = _trash.value
        persistTrash(emptyList())
        _trash.value = emptyList()
        old.forEach { item -> item.imageFile?.let { File(dir, it).delete() } }
    }

    @Synchronized
    private fun ensureTrashLoaded() {
        if (trashFailed) {
            trashFailed = false
            val loaded = loadTrash()
            if (!trashFailed) _trash.value = loaded
        }
        check(!trashFailed) { "Trash unavailable" }
    }

    /** Reads the encrypted trash. Items older than [TRASH_DAYS] days are dropped (with their images) the first time it loads. */
    private fun loadTrash(): List<PasswordVaultEntry> {
        val encoded = prefs.getString(TRASH_KEY, null) ?: return emptyList()
        return runCatching {
            val bytes = decryptBytes(Base64.decode(encoded, Base64.NO_WRAP))
            val array = try { JSONArray(String(bytes, Charsets.UTF_8)) } finally { bytes.fill(0) }
            val cutoff = System.currentTimeMillis() - TRASH_DAYS * 24L * 60L * 60L * 1000L
            val all = buildList {
                for (i in 0 until array.length()) add(entryFromJson(array.getJSONObject(i)))
            }
            val (keep, expired) = all.partition { it.deletedAt <= 0L || it.deletedAt >= cutoff }
            if (expired.isNotEmpty()) {
                expired.forEach { item -> item.imageFile?.let { File(dir, it).delete() } }
                runCatching { persistTrash(keep) }
            }
            keep
        }.getOrElse { trashFailed = true; emptyList() }
    }

    private fun persistTrash(list: List<PasswordVaultEntry>) {
        val array = JSONArray()
        list.forEach { array.put(entryToJson(it)) }
        val plain = array.toString().toByteArray(Charsets.UTF_8)
        val encrypted = try { encryptBytes(plain) } finally { plain.fill(0) }
        requireLocalWrite()
        check(prefs.edit().putString(TRASH_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit()) { "Trash save failed" }
    }

    @Synchronized
    fun currentRevision(): Long { ensureLoaded(); return revision }

    /** One encrypted blob commit, same persist/key/cipher as manual saves. No existing IDs replaced. */
    @Synchronized
    fun importNew(rows: List<PasswordImportCandidate>, allowDuplicate: Set<Int>, expectedRevision: Long,
        authorized: () -> Boolean, onProgress: (Int, Int) -> Unit): PasswordImportSaveResult {
        check(!loadFailed && revision == expectedRevision) { "Vault changed; review again" }
        val seen = _entries.value.flatMap(PasswordCsvImport::identifiers).toMutableSet()
        val additions = ArrayList<PasswordVaultEntry>()
        var skipped = 0
        var failed = 0
        rows.forEachIndexed { index, row ->
            check(authorized()) { "Import cancelled" }
            val keys = PasswordCsvImport.identifiers(row.title, row.username, row.url)
            if (keys.any(seen::contains) && row.row !in allowDuplicate) skipped++
            else {
                try {
                    val entry = row.entry(PasswordCsvImport.categoryFor(row.title, row.url, _customSections.value))
                    if (entry.title.isBlank() || entry.password.isEmpty()) failed++
                    else {
                        val now = System.currentTimeMillis()
                        additions.add(entry.copy(id = UUID.randomUUID().toString(), updatedAt = now, createdAt = now)); seen.addAll(keys)
                    }
                } catch (_: Exception) { failed++ }
            }
            onProgress(index + 1, rows.size)
        }
        check(authorized()) { "Import cancelled" }
        if (additions.isNotEmpty()) {
            val combined = additions + _entries.value
            val currentSections = _customSections.value.toMutableList()
            var sectionsChanged = false
            additions.forEach { entry ->
                val sec = entry.section.trim()
                if (sec.isNotBlank() && !sec.equals("Uncategorized", true) && currentSections.none { it.equals(sec, true) }) {
                    currentSections.add(sec)
                    sectionsChanged = true
                }
            }
            if (sectionsChanged) persistCategories(combined, currentSections) else persist(combined, authorized)
            if (!sectionsChanged) _entries.value = combined
            if (!sectionsChanged) revision++
        }
        return PasswordImportSaveResult(additions.size, skipped, failed,
            additions.count { it.section.equals("Uncategorized", true) })
    }

    @Synchronized
    fun attachImage(id: String, uri: Uri): String? {
        requireLocalWrite()
        val rawBytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val data = ByteArray(8192)
                var total = 0
                var n: Int
                while (input.read(data).also { n = it } != -1) {
                    total += n
                    if (total > 15 * 1024 * 1024) return@runCatching null // Enforce 15 MB cap
                    buffer.write(data, 0, n)
                }
                buffer.toByteArray()
            }
        }.getOrNull() ?: return null

        val processedBytes = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val maxDim = 2048
                val exif = try {
                    java.io.ByteArrayInputStream(rawBytes).use { android.media.ExifInterface(it) }
                } catch (_: Exception) {
                    null
                }
                val orientation = exif?.getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                ) ?: android.media.ExifInterface.ORIENTATION_NORMAL
                val rotationDegrees = when (orientation) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }

                if (bounds.outWidth > maxDim || bounds.outHeight > maxDim || rotationDegrees != 0) {
                    var sampleSize = 1
                    while (bounds.outWidth / (sampleSize * 2) >= maxDim || bounds.outHeight / (sampleSize * 2) >= maxDim) {
                        sampleSize *= 2
                    }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                    if (bitmap != null) {
                        val upright = if (rotationDegrees != 0) {
                            val matrix = android.graphics.Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                            if (rotated != bitmap) bitmap.recycle()
                            rotated
                        } else {
                            bitmap
                        }
                        val out = ByteArrayOutputStream()
                        upright.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        upright.recycle()
                        out.toByteArray()
                    } else {
                        rawBytes
                    }
                } else {
                    rawBytes
                }
            } else {
                rawBytes
            }
        }.getOrDefault(rawBytes)

        val fileName = "${id}_${System.currentTimeMillis()}.img.enc"
        File(dir, fileName).writeBytes(encryptBytes(processedBytes))
        return fileName
    }

    fun readImage(fileName: String?): ByteArray? {
        if (fileName.isNullOrBlank()) return null
        return runCatching { decryptBytes(File(dir, fileName).readBytes()) }.getOrNull()
    }

    fun displayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Password image"
    }

    fun cachedCount(): Int =
        if (!loadFailed) _entries.value.size else prefs.getInt("cached_entry_count", _entries.value.size)

    fun hasImageFile(fileName: String?): Boolean =
        !fileName.isNullOrBlank() && File(dir, fileName).isFile

    /** Authorized backup flow only: portable records remain in memory, never an export file. */
    @Synchronized
    internal fun portableBackup(): JSONObject {
        ensureLoaded()
        ensureTrashLoaded()
        val records = JSONArray()
        _entries.value.forEach { e ->
            val obj = JSONObject().put("id",e.id).put("title",e.title)
                .put("username",e.username).put("password",e.password).put("note",e.note)
                .put("imageFile",e.imageFile ?: JSONObject.NULL).put("section",e.section).put("website", e.website)
                .put("favorite", e.favorite).put("updatedAt", e.updatedAt)
                .put("createdAt", e.createdAt).put("lastUsedAt", e.lastUsedAt)
                .put("previousPassword", e.previousPassword)
                .put("previousUsername", e.previousUsername)
                .put("previousTitle", e.previousTitle)
                .put("previousUpdatedAt", e.previousUpdatedAt)
            records.put(obj)
        }
        val trashRecords = JSONArray()
        _trash.value.forEach { e ->
            val obj = JSONObject().put("id",e.id).put("title",e.title)
                .put("username",e.username).put("password",e.password).put("note",e.note)
                .put("imageFile",e.imageFile ?: JSONObject.NULL).put("section",e.section).put("website", e.website)
                .put("favorite", e.favorite).put("updatedAt", e.updatedAt)
                .put("createdAt", e.createdAt).put("lastUsedAt", e.lastUsedAt)
                .put("deletedAt", e.deletedAt)
                .put("previousPassword", e.previousPassword)
                .put("previousUsername", e.previousUsername)
                .put("previousTitle", e.previousTitle)
                .put("previousUpdatedAt", e.previousUpdatedAt)
            trashRecords.put(obj)
        }
        return JSONObject().put("records",records).put("trash",trashRecords).put("categories",JSONArray(_customSections.value))
    }

    /** Produces normal NEW-device ciphertext before any local data is replaced. */
    @Synchronized
    internal fun preparePortableRestore(portable: JSONObject): JSONObject {
        val records=JSONArray(portable.getJSONArray("records").toString())
        // Match the normal vault representation for credentials without an image.
        for(i in 0 until records.length()) {
            val row=records.getJSONObject(i)
            if(row.isNull("imageFile"))row.put("imageFile","")
            if(row.isNull("website"))row.put("website","")
        }
        val trash=JSONArray((portable.optJSONArray("trash") ?: JSONArray()).toString())
        for(i in 0 until trash.length()) {
            val row=trash.getJSONObject(i)
            if(row.isNull("imageFile"))row.put("imageFile","")
            if(row.isNull("website"))row.put("website","")
        }
        val categories=portable.getJSONArray("categories")
        val plain=records.toString().toByteArray(Charsets.UTF_8)
        val trashPlain=trash.toString().toByteArray(Charsets.UTF_8)
        val sections=categories.toString().toByteArray(Charsets.UTF_8)
        return try { JSONObject().put(DATA_KEY,encryptBytes(plain).b64Backup())
            .put(TRASH_KEY,encryptBytes(trashPlain).b64Backup())
            .put("sections_blob",encryptBytes(sections).b64Backup())
            .put("categories_managed",true) }
        finally { plain.fill(0);trashPlain.fill(0);sections.fill(0) }
    }
    internal fun encryptRestoredImage(bytes: ByteArray): ByteArray = encryptBytes(bytes)
    private fun ByteArray.b64Backup() = Base64.encodeToString(this,Base64.NO_WRAP)
    /**
     * The vault is decrypted once when Recall starts. If that failed (for example the process was started in the
     * background while the phone was still locked, so the Keystore key was unavailable) it used to stay failed until the app
     * was fully restarted, which also blocked every backup. Try again now; still failing means it really cannot be read.
     */
    @Synchronized
    private fun ensureLoaded() {
        if (loadFailed) {
            loadFailed = false
            val entries = load()
            if (!loadFailed) {
                _entries.value = entries
                val sections = loadSections()
                if (!loadFailed) { _customSections.value = sections; revision++ }
            }
        }
        check(!loadFailed) { "Vault unavailable" }
    }
    /**
     * Retries a vault read that failed earlier (for example the app was started while the phone was still locked,
     * so the Keystore key could not be used). Reads of [entries] never retried by themselves, so the list stayed
     * empty until the app was killed and reopened. Call this whenever the vault screen opens or the app resumes.
     */
    @Synchronized
    fun refreshIfNeeded() {
        if (!loadFailed && !trashFailed) return
        runCatching { ensureLoaded() }
        if (trashFailed) runCatching { ensureTrashLoaded() }
    }

    @Synchronized
    internal fun reloadAfterRestore() {
        loadFailed=false;_entries.value=load();_customSections.value=loadSections();revision++
        trashFailed=false;_trash.value=loadTrash()
        check(!loadFailed) { "Vault unavailable" }
    }

    @Synchronized
    fun deleteAll(): Boolean = runCatching {
        check(prefs.edit().clear().commit()) { "Vault deletion failed" }
        dir.listFiles()?.forEach { it.delete() }
        _entries.value = emptyList()
        _trash.value = emptyList()
        trashFailed = false
        _customSections.value = DEFAULT_SECTIONS
        loadFailed = false
        revision++
        true
    }.getOrDefault(false)

    private fun load(): List<PasswordVaultEntry> {
        val encoded = prefs.getString(DATA_KEY, null) ?: return emptyList()
        return runCatching {
            val json = String(decryptBytes(Base64.decode(encoded, Base64.NO_WRAP)), Charsets.UTF_8)
            val array = JSONArray(json)
            val result = buildList {
                for (i in 0 until array.length()) add(entryFromJson(array.getJSONObject(i)))
            }
            prefs.edit().putInt("cached_entry_count", result.size).apply()
            result
        }.getOrElse { loadFailed = true; emptyList() }
    }

    private fun entryFromJson(o: JSONObject) = PasswordVaultEntry(
        id = o.getString("id"),
        title = o.optString("title"),
        username = o.optString("username"),
        password = o.optString("password"),
        note = o.optString("note"),
        imageFile = o.optString("imageFile").takeIf { it.isNotBlank() },
        section = o.optString("section").ifBlank { "Uncategorized" },
        website = o.optString("website"),
        favorite = o.optBoolean("favorite", false),
        updatedAt = o.optLong("updatedAt", 0L),
        createdAt = o.optLong("createdAt", 0L),
        lastUsedAt = o.optLong("lastUsedAt", 0L),
        deletedAt = o.optLong("deletedAt", 0L),
        previousPassword = o.optString("previousPassword"),
        previousUsername = o.optString("previousUsername"),
        previousTitle = o.optString("previousTitle"),
        previousUpdatedAt = o.optLong("previousUpdatedAt", 0L),
    )

    private fun entryToJson(entry: PasswordVaultEntry) = JSONObject().apply {
        put("id", entry.id)
        put("title", entry.title)
        put("username", entry.username)
        put("password", entry.password)
        put("note", entry.note)
        put("imageFile", entry.imageFile ?: "")
        put("section", entry.section)
        put("website", entry.website)
        put("favorite", entry.favorite)
        put("updatedAt", entry.updatedAt)
        put("createdAt", entry.createdAt)
        put("lastUsedAt", entry.lastUsedAt)
        put("deletedAt", entry.deletedAt)
        put("previousPassword", entry.previousPassword)
        put("previousUsername", entry.previousUsername)
        put("previousTitle", entry.previousTitle)
        put("previousUpdatedAt", entry.previousUpdatedAt)
    }

    private fun persist(list: List<PasswordVaultEntry>, authorized: () -> Boolean = { true }, sections: List<String>? = null) {
        requireLocalWrite()
        val array = JSONArray()
        list.forEach { entry -> array.put(entryToJson(entry)) }
        val plain = array.toString().toByteArray(Charsets.UTF_8)
        val encrypted = try { encryptBytes(plain) } finally { plain.fill(0) }
        check(authorized()) { "Import cancelled" }
        val editor = prefs.edit().putString(DATA_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP)).putInt("cached_entry_count", list.size)
        if(sections != null) {
            val bytes = JSONArray(sections).toString().toByteArray(Charsets.UTF_8)
            val categoryBlob = try { encryptBytes(bytes) } finally { bytes.fill(0) }
            editor.putString("sections_blob", Base64.encodeToString(categoryBlob, Base64.NO_WRAP))
                .putBoolean("categories_managed", true)
        }
        requireLocalWrite()
        check(editor.commit()) { "Vault save failed" }
    }

    private fun encryptBytes(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun decryptBytes(blob: ByteArray): ByteArray {
        require(blob.size > IV_SIZE)
        val iv = blob.copyOfRange(0, IV_SIZE)
        val ciphertext = blob.copyOfRange(IV_SIZE, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        // A key that exists but cannot be read right now (device still locked, Keystore busy) must NEVER be replaced:
        // generating a new key here would make every saved password permanently undecryptable.
        check(!store.containsAlias(KEY_ALIAS)) { "Vault key temporarily unavailable" }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setUnlockedDeviceRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        val DEFAULT_SECTIONS = listOf("Social Media","Websites","Shopping","Work","Finance","Entertainment","Other","Uncategorized")
        private const val DATA_KEY = "vault_blob"
        private const val TRASH_KEY = "trash_blob"
        /** How long a deleted password stays in the vault's own trash. */
        const val TRASH_DAYS = 30
        private const val KEY_ALIAS = "recall_password_vault_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
    }
}

/** Counts only; never includes a credential or provider exception. */
data class PasswordImportSaveResult(val imported: Int, val skipped: Int, val failed: Int, val needsReview: Int = 0)
