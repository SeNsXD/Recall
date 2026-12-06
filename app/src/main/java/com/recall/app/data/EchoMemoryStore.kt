package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class EchoMemory(val id: String, val text: String, val createdAt: Long, val updatedAt: Long)

enum class EchoMemoryRejection { Empty, TooLong, Sensitive, Full, Storage }

sealed interface EchoMemoryWriteResult {
    data class Saved(val memory: EchoMemory, val updated: Boolean) : EchoMemoryWriteResult
    data class Rejected(val reason: EchoMemoryRejection) : EchoMemoryWriteResult
}

/** Small, explicit, private preference memories. Recall's saved notes remain the content source of truth. */
class EchoMemoryStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("echo_memory", Context.MODE_PRIVATE)
    private val gate = Any()
    private val _memories = MutableStateFlow(read())
    val memories: StateFlow<List<EchoMemory>> = _memories.asStateFlow()

    suspend fun save(text: String): EchoMemoryWriteResult {
        val clean = EchoMemoryRules.clean(text)
            ?: return EchoMemoryWriteResult.Rejected(if (text.trim().isEmpty()) EchoMemoryRejection.Empty else EchoMemoryRejection.TooLong)
        if (EchoMemoryRules.isSensitive(clean)) return EchoMemoryWriteResult.Rejected(EchoMemoryRejection.Sensitive)
        return withContext(Dispatchers.IO) {
            synchronized(gate) {
                val current = _memories.value
                val now = System.currentTimeMillis()
                val existing = current.firstOrNull { EchoMemoryRules.normalize(it.text) == EchoMemoryRules.normalize(clean) }
                val memory = if (existing == null) EchoMemory(UUID.randomUUID().toString(), clean, now, now)
                    else existing.copy(text = clean, updatedAt = now)
                if (existing == null && current.size >= MAX_MEMORIES)
                    return@synchronized EchoMemoryWriteResult.Rejected(EchoMemoryRejection.Full)
                val next = if (existing == null) listOf(memory) + current else current.map { if (it.id == existing.id) memory else it }
                if (!persist(next)) return@synchronized EchoMemoryWriteResult.Rejected(EchoMemoryRejection.Storage)
                _memories.value = next
                EchoMemoryWriteResult.Saved(memory, existing != null)
            }
        }
    }

    suspend fun update(id: String, text: String): EchoMemoryWriteResult {
        val clean = EchoMemoryRules.clean(text)
            ?: return EchoMemoryWriteResult.Rejected(if (text.trim().isEmpty()) EchoMemoryRejection.Empty else EchoMemoryRejection.TooLong)
        if (EchoMemoryRules.isSensitive(clean)) return EchoMemoryWriteResult.Rejected(EchoMemoryRejection.Sensitive)
        return withContext(Dispatchers.IO) {
            synchronized(gate) {
                val current = _memories.value
                val old = current.firstOrNull { it.id == id }
                    ?: return@synchronized EchoMemoryWriteResult.Rejected(EchoMemoryRejection.Storage)
                val now = System.currentTimeMillis()
                val updated = old.copy(text = clean, updatedAt = now)
                val duplicate = current.firstOrNull { it.id != id && EchoMemoryRules.normalize(it.text) == EchoMemoryRules.normalize(clean) }
                val next = current.filterNot { it.id == duplicate?.id }.map { if (it.id == id) updated else it }
                if (!persist(next)) return@synchronized EchoMemoryWriteResult.Rejected(EchoMemoryRejection.Storage)
                _memories.value = next
                EchoMemoryWriteResult.Saved(updated, true)
            }
        }
    }

    suspend fun delete(id: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(gate) {
            val next = _memories.value.filterNot { it.id == id }
            if (next.size == _memories.value.size) return@synchronized false
            if (!persist(next)) return@synchronized false
            _memories.value = next
            true
        }
    }

    suspend fun clear(): Boolean = withContext(Dispatchers.IO) {
        synchronized(gate) {
            if (!preferences.edit().remove(KEY).commit()) return@synchronized false
            _memories.value = emptyList()
            true
        }
    }

    /** After a backup restore or data reset replaced the stored preferences. */
    fun reloadAfterRestore() {
        synchronized(gate) {
            _memories.value = read()
        }
    }

    private fun persist(rows: List<EchoMemory>): Boolean {
        val json = JSONArray()
        rows.forEach { memory ->
            json.put(JSONObject().put("id", memory.id).put("text", memory.text)
                .put("createdAt", memory.createdAt).put("updatedAt", memory.updatedAt))
        }
        return preferences.edit().putString(KEY, json.toString()).commit()
    }

    private fun read(): List<EchoMemory> = runCatching {
        val json = JSONArray(preferences.getString(KEY, "[]"))
        buildList {
            for (index in 0 until json.length().coerceAtMost(MAX_MEMORIES)) {
                val item = json.optJSONObject(index) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val text = EchoMemoryRules.clean(item.optString("text")) ?: continue
                if (EchoMemoryRules.isSensitive(text)) continue
                add(EchoMemory(id, text, item.optLong("createdAt"), item.optLong("updatedAt")))
            }
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val KEY = "memories_v1"
        const val MAX_MEMORIES = 50
    }
}

object EchoMemoryRules {
    const val MAX_LENGTH = 240
    private val sensitiveTerms = Regex(
        "\\b(?:password|passcode|pin|otp|2fa|one[ -]time (?:password|code)|verification code|security code|" +
            "secret|api key|private key|access token|bearer token|recovery (?:code|phrase)|credential|login|username|" +
            "credit card|debit card|bank account|card number|cvv|ssn|social security|passport number|birth date)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val extraSensitive = Regex(
        "\\b(?:wi-?fi\\s+pass|(?:locker|safe|door|gate|alarm|lock)\\s+(?:code|combination)|passport\\s+(?:no|number|#)|" +
            "aadhaar|aadhar|upi\\s+pin|atm\\s+pin|mpin)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun clean(text: String): String? = text.trim().replace(Regex("\\s+"), " ")
        .takeIf { it.isNotEmpty() && it.length <= MAX_LENGTH && it.none { character -> character.isISOControl() } }

    fun isSensitive(text: String): Boolean = sensitiveTerms.containsMatchIn(text) ||
        Regex("\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) ||
        Regex("(?<!\\w)(?:\\+?\\d[\\d ()-]{7,}\\d)(?!\\w)").containsMatchIn(text) ||
        Regex("\\b[A-Z]{5}\\d{4}[A-Z]\\b").containsMatchIn(text.uppercase()) ||
        Regex("\\b[\\w.-]{2,}@[a-z]{2,}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) ||
        extraSensitive.containsMatchIn(text)

    fun normalize(text: String): String = text.lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")

    fun matches(memory: EchoMemory, query: String?): Boolean {
        val terms = normalize(query.orEmpty()).split(' ').filter(String::isNotBlank)
        if (terms.isEmpty()) return true
        val candidate = normalize(memory.text).split(' ').filter(String::isNotBlank)
        return terms.all { term -> candidate.any { it == term || (term.length >= 4 && it.startsWith(term)) } }
    }
}
