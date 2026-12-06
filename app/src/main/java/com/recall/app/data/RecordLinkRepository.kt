package com.recall.app.data

import com.recall.app.data.local.LinkedRecordType
import com.recall.app.data.local.RecordLinkDao
import com.recall.app.data.local.RecordLinkEntity
import kotlinx.coroutines.flow.Flow

data class LinkedRecordSummary(
    val type: LinkedRecordType,
    val id: Long,
    val title: String,
    val subtitle: String? = null,
    val route: String? = null,
)

class RecordLinkRepository(
    private val dao: RecordLinkDao,
    private val memoryRepo: MemoryRepository,
    private val thingRepo: ThingRepository,
    private val fileRepo: FileRepository,
    private val knowledgeRepo: KnowledgeRepository,
) {
    fun observeLinks(type: LinkedRecordType, id: Long): Flow<List<RecordLinkEntity>> =
        dao.observeLinksForRecord(type.name, id)

    suspend fun link(fromType: LinkedRecordType, fromId: Long, toType: LinkedRecordType, toId: Long) {
        if (fromType == toType && fromId == toId) return
        val link1 = RecordLinkEntity(
            sourceType = fromType.name,
            sourceId = fromId,
            targetType = toType.name,
            targetId = toId,
            createdAt = System.currentTimeMillis()
        )
        dao.insertLink(link1)
    }

    suspend fun unlink(fromType: LinkedRecordType, fromId: Long, toType: LinkedRecordType, toId: Long): Boolean {
        return dao.deleteLink(fromType.name, fromId, toType.name, toId) > 0
    }

    suspend fun deleteForRecord(type: LinkedRecordType, id: Long): Int {
        return dao.deleteAllForRecord(type.name, id)
    }

    suspend fun getLinkedSummaries(type: LinkedRecordType, id: Long): List<LinkedRecordSummary> {
        val links = dao.getLinksForRecord(type.name, id)
        val summaries = mutableListOf<LinkedRecordSummary>()
        val seen = mutableSetOf<Pair<LinkedRecordType, Long>>()

        for (link in links) {
            val (otherTypeStr, otherId) = if (link.sourceType == type.name && link.sourceId == id) {
                link.targetType to link.targetId
            } else {
                link.sourceType to link.sourceId
            }
            val otherType = runCatching { LinkedRecordType.valueOf(otherTypeStr) }.getOrNull() ?: continue
            val key = otherType to otherId
            if (seen.add(key)) {
                val summary = resolveSummary(otherType, otherId)
                if (summary != null) {
                    summaries.add(summary)
                }
            }
        }
        return summaries
    }

    suspend fun resolveSummary(type: LinkedRecordType, id: Long): LinkedRecordSummary? {
        return when (type) {
            LinkedRecordType.NOTE -> {
                val mem = memoryRepo.get(id) ?: return null
                LinkedRecordSummary(type, id, mem.title.ifBlank { "Note" }, mem.category, "note")
            }
            LinkedRecordType.THING -> {
                val thing = thingRepo.get(id) ?: return null
                LinkedRecordSummary(type, id, thing.name, thing.location, "where")
            }
            LinkedRecordType.FILE -> {
                val f = fileRepo.get(id) ?: return null
                LinkedRecordSummary(type, id, f.title ?: f.displayName, f.mimeType, "file")
            }
            LinkedRecordType.KNOWLEDGE -> {
                val k = knowledgeRepo.get(id) ?: return null
                LinkedRecordSummary(type, id, k.title, k.type, "knowledge")
            }
            else -> null
        }
    }
}
