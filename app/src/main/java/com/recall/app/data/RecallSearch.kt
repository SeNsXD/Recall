package com.recall.app.data

import com.recall.app.data.local.DocumentIndexDao
import com.recall.app.data.local.DocumentIndexEntity
import com.recall.app.data.local.KnowledgeType
import kotlinx.coroutines.flow.*

class RecallSearch(
    private val memories: MemoryRepository,
    private val things: ThingRepository,
    private val reminders: ReminderRepository,
    private val files: FileRepository,
    private val knowledge: KnowledgeRepository,
    private val archive: ArchiveRepository,
    private val documentIndexDao: DocumentIndexDao? = null,
) {
    private fun <T : RecallSearchResult> Flow<List<T>>.visible() = archive.hide(this) { it.key }

    /** Custom content joins the same search layer without adding credentials or changing legacy result types. */
    fun customContent(repository: CustomLibraryRepository) = combine(repository.cards, repository.allEntries, archive.keys) { cards, entries, hidden ->
        cards to entries.filterNot { customEntryKey(it.id) in hidden }
    }

    private fun sorted(x: List<RecallSearchResult>) = x.sortedWith(compareByDescending<RecallSearchResult> { it.updatedAt }.thenByDescending { it.createdAt })

    private fun ranked(query: String, list: List<RecallSearchResult>): List<RecallSearchResult> {
        if (query.isBlank()) return sorted(list)
        return list.sortedWith(
            compareByDescending<RecallSearchResult> { item ->
                val isBodyMatch = (item as? RecallSearchResult.FileResult)?.isBodyMatch == true
                val titleBonus = if (isBodyMatch) 0 else 10_000
                val text = when (item) {
                    is RecallSearchResult.MemoryResult -> "${item.memory.title} ${item.memory.note.orEmpty()} ${item.memory.category.orEmpty()}"
                    is RecallSearchResult.ThingResult -> "${item.thing.name} ${item.thing.location} ${item.thing.note.orEmpty()}"
                    is RecallSearchResult.ReminderResult -> "${item.reminder.title} ${item.reminder.note.orEmpty()}"
                    is RecallSearchResult.FileResult -> "${item.file.title.orEmpty()} ${item.file.displayName} ${item.file.description.orEmpty()} ${item.snippet.orEmpty()}"
                    is RecallSearchResult.KnowledgeResult -> "${item.item.title} ${item.item.note.orEmpty()} ${item.item.extractedText.orEmpty()}"
                }
                titleBonus + FuzzySearchEngine.score(query, text)
            }.thenByDescending { it.updatedAt }.thenByDescending { it.createdAt }
        )
    }

    fun searchAll(q: String): Flow<List<RecallSearchResult>> = combine(
        combine(
            memories.search(q),
            things.search(q),
            reminders.search(q),
            searchFiles(q)
        ) { m, t, r, f ->
            buildList {
                addAll(m.map { RecallSearchResult.MemoryResult(it) })
                addAll(t.map { RecallSearchResult.ThingResult(it) })
                addAll(r.map { RecallSearchResult.ReminderResult(it) })
                addAll(f)
            }
        },
        combine(
            knowledge.search(q),
            archive.keys
        ) { k, hidden ->
            k.map { RecallSearchResult.KnowledgeResult(it) } to hidden
        }
    ) { coreResults, (knowledgeList, hidden) ->
        ranked(q, (coreResults + knowledgeList).filterNot { it.key in hidden })
    }

    fun searchMemories(q: String) = memories.search(q).map { it.map { x -> RecallSearchResult.MemoryResult(x) } }.visible()
    fun searchThings(q: String) = things.search(q).map { it.map { x -> RecallSearchResult.ThingResult(x) } }.visible()
    fun searchReminders(q: String) = reminders.search(q).map { it.map { x -> RecallSearchResult.ReminderResult(x) } }

    fun searchFiles(q: String): Flow<List<RecallSearchResult.FileResult>> {
        if (q.isBlank() || documentIndexDao == null) {
            return files.search(q).map { list -> list.map { RecallSearchResult.FileResult(it) } }.visible()
        }
        val pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        return combine(
            files.search(q),
            documentIndexDao.search(pattern),
            files.observeAll()
        ) { titleMatches, bodyMatches, allFiles ->
            val allFilesMap = allFiles.associateBy { it.id }
            val titleFileIds = titleMatches.map { it.id }.toSet()
            val resultList = mutableListOf<RecallSearchResult.FileResult>()

            // 1. Title matches rank above body matches
            titleMatches.forEach { file ->
                resultList.add(RecallSearchResult.FileResult(file = file, isBodyMatch = false))
            }

            // 2. Body matches: group by fileId, pick earliest page
            val bodyByFile = bodyMatches.filterNot { it.fileId in titleFileIds }.groupBy { it.fileId }
            bodyByFile.forEach { (fileId, pages) ->
                val file = allFilesMap[fileId]
                if (file != null) {
                    val firstPage = pages.minByOrNull { it.pageNumber } ?: pages.first()
                    val snippet = extractSnippet(firstPage.extractedText, q)
                    resultList.add(
                        RecallSearchResult.FileResult(
                            file = file,
                            snippet = snippet,
                            matchedPage = firstPage.pageNumber,
                            isBodyMatch = true
                        )
                    )
                }
            }
            resultList
        }.visible()
    }

    fun searchKnowledge(q: String, type: KnowledgeType) = knowledge.search(q).map { list -> list.filter { it.type == type.name }.map { x -> RecallSearchResult.KnowledgeResult(x) } }.visible()

    companion object {
        fun extractSnippet(text: String, query: String, maxLength: Int = 140): String {
            val clean = text.replace(Regex("\\s+"), " ").trim()
            if (clean.isBlank()) return ""
            val terms = query.split(Regex("\\s+")).filter { it.isNotBlank() }
            val matchIndex = terms.firstNotNullOfOrNull { term ->
                val idx = clean.indexOf(term, ignoreCase = true)
                if (idx >= 0) idx else null
            } ?: 0

            val start = (matchIndex - 35).coerceAtLeast(0)
            val end = (matchIndex + maxLength - 35).coerceAtMost(clean.length)
            var snippet = clean.substring(start, end).trim()
            if (start > 0) snippet = "…$snippet"
            if (end < clean.length) snippet = "$snippet…"
            return snippet
        }
    }
}
