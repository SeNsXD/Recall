package com.recall.app.data

import com.recall.app.data.local.SmartNoteEntity
import com.recall.app.data.local.SmartNotePriority
import org.json.JSONArray
import org.json.JSONObject

/**
 * Filter conditions for dynamic Smart Folders.
 */
data class SmartFolderRules(
    val priorities: List<SmartNotePriority> = emptyList(),
    val tags: List<String> = emptyList(),
    val dateRangeDays: Int? = null,
    val hasAttachments: Boolean? = null,
    val matchMode: String = "AND" // "AND" or "OR"
) {
    fun toJson(): String {
        val o = JSONObject()
        o.put("priorities", JSONArray(priorities.map { it.name }))
        o.put("tags", JSONArray(tags))
        dateRangeDays?.let { o.put("dateRangeDays", it) }
        hasAttachments?.let { o.put("hasAttachments", it) }
        o.put("matchMode", matchMode)
        return o.toString()
    }

    fun matches(note: SmartNoteEntity, decryptedContent: String? = null): Boolean {
        val notePriority = runCatching { SmartNotePriority.valueOf(note.priority) }.getOrDefault(SmartNotePriority.NONE)
        val noteTags = parseTags(note.tagsJson)
        val noteAttachments = parseAttachments(note.attachmentsJson)
        val now = System.currentTimeMillis()

        val results = mutableListOf<Boolean>()

        if (priorities.isNotEmpty()) {
            results.add(notePriority in priorities)
        }

        if (tags.isNotEmpty()) {
            val hasTag = tags.any { t -> noteTags.any { nt -> nt.equals(t, ignoreCase = true) } }
            results.add(hasTag)
        }

        if (dateRangeDays != null && dateRangeDays > 0) {
            val cutoff = now - (dateRangeDays * 24L * 60L * 60L * 1000L)
            results.add(note.updatedAt >= cutoff)
        }

        if (hasAttachments != null) {
            val hasAtt = noteAttachments.isNotEmpty()
            results.add(hasAtt == hasAttachments)
        }

        if (results.isEmpty()) return true

        return if (matchMode.equals("OR", ignoreCase = true)) {
            results.any { it }
        } else {
            results.all { it }
        }
    }

    companion object {
        fun fromJson(json: String?): SmartFolderRules {
            if (json.isNullOrBlank()) return SmartFolderRules()
            return runCatching {
                val o = JSONObject(json)
                val prioList = mutableListOf<SmartNotePriority>()
                o.optJSONArray("priorities")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        runCatching { prioList.add(SmartNotePriority.valueOf(arr.getString(i))) }
                    }
                }
                val tagList = mutableListOf<String>()
                o.optJSONArray("tags")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        tagList.add(arr.getString(i))
                    }
                }
                val days = if (o.has("dateRangeDays")) o.getInt("dateRangeDays") else null
                val hasAtt = if (o.has("hasAttachments")) o.getBoolean("hasAttachments") else null
                val mode = o.optString("matchMode", "AND")
                SmartFolderRules(
                    priorities = prioList,
                    tags = tagList,
                    dateRangeDays = days,
                    hasAttachments = hasAtt,
                    matchMode = mode
                )
            }.getOrDefault(SmartFolderRules())
        }

        fun parseTags(json: String?): List<String> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).map { arr.getString(it).trim() }.filter { it.isNotEmpty() }
            }.getOrDefault(emptyList())
        }

        fun parseAttachments(json: String?): List<String> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).map { arr.getString(it).trim() }.filter { it.isNotEmpty() }
            }.getOrDefault(emptyList())
        }
    }
}

/**
 * Collapsible section heading structure.
 */
data class NoteHeadingSection(
    val level: Int, // 1 for H1, 2 for H2, 3 for H3
    val title: String,
    val lineStart: Int,
    val lineEnd: Int, // exclusive
    var isCollapsed: Boolean = false
)

/**
 * Information on an interactive checklist item in the note.
 */
data class NoteChecklistItem(
    val lineIndex: Int,
    val checked: Boolean,
    val text: String
)

/**
 * Backlink reference to a Smart Note.
 */
data class SmartNoteBacklink(
    val sourceRecordType: String,
    val sourceRecordId: Long,
    val sourceTitle: String,
    val snippet: String? = null
)

/**
 * Duplicate / similarity candidate comparison.
 */
data class NoteDuplicateCandidate(
    val originalNote: SmartNoteEntity,
    val candidateNote: SmartNoteEntity,
    val similarityScore: Float,
    val matchReason: String
)
