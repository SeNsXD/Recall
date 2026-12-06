package com.recall.app.data

import androidx.sqlite.db.SimpleSQLiteQuery

/**
 * The one place Recall's text-search rules live, shared by Memories and Things.
 *
 * - The query is trimmed and split on whitespace; EVERY word must match somewhere
 *   (in any searched column), so "blue folder" finds "Inside blue document folder".
 * - Matching is a plain substring LIKE (case-insensitive for ordinary English text).
 *   No fuzzy matching, typo correction, stemming or semantic search.
 * - Words are bound as query parameters, never concatenated into SQL, and LIKE
 *   wildcards typed by the user (%, _) and the escape character (\) are escaped.
 */
internal object SearchTerms {
    private val WHITESPACE = Regex("[\\s\\u00A0\\u2007\\u202F]+")

    fun split(query: String): List<String> =
        query.trim().split(WHITESPACE).filter { it.isNotEmpty() }

    fun escapeLike(term: String): String =
        term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    /**
     * Builds "SELECT * FROM [table] [WHERE ...] ORDER BY updatedAt DESC, id DESC".
     * [table] and [columns] must be compile-time constants from Recall's own code;
     * only [terms] come from the user, and they only ever travel as bound arguments.
     * An empty [terms] list means "no filter": every row, newest-updated first.
     */
    fun query(table: String, columns: List<String>, terms: List<String>): SimpleSQLiteQuery {
        val args = ArrayList<Any>()
        val where = terms.joinToString(" AND ") { term ->
            val pattern = "%" + escapeLike(term) + "%"
            columns.joinToString(" OR ", "(", ")") { column ->
                args.add(pattern)
                "$column LIKE ? ESCAPE '\\'"
            }
        }
        val sql = buildString {
            append("SELECT * FROM ").append(table)
            if (terms.isNotEmpty()) append(" WHERE ").append(where)
            append(" ORDER BY updatedAt DESC, id DESC")
        }
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }
}
