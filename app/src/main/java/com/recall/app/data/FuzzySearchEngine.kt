package com.recall.app.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

object FuzzySearchEngine {

    val SYNONYMS: Map<String, Set<String>> = mapOf(
        "pwd" to setOf("password", "passwords", "credentials", "login"),
        "pass" to setOf("password", "passwords", "login"),
        "passwords" to setOf("password", "pwd", "credentials", "login"),
        "password" to setOf("pwd", "pass", "credentials", "login"),
        "bill" to setOf("receipt", "invoice", "payment", "expenses"),
        "invoice" to setOf("receipt", "bill", "payment"),
        "receipt" to setOf("bill", "invoice", "charge", "payment"),
        "warr" to setOf("warranty", "guarantee"),
        "warranty" to setOf("guarantee", "warranties"),
        "sub" to setOf("subscription", "renewal", "plan"),
        "subscription" to setOf("renewal", "plan", "membership"),
        "doc" to setOf("file", "document", "pdf"),
        "pdf" to setOf("file", "document"),
        "pic" to setOf("photo", "image", "screenshot"),
        "screen" to setOf("screenshot", "Screen Snap", "snap text"),
        "ss" to setOf("screenshot", "Screen Snap", "snap text"),
        "snap" to setOf("Screen Snap", "screenshot"),
        "loc" to setOf("where", "location", "place"),
        "location" to setOf("where", "place")
    )

    fun normalize(text: String): String {
        return text.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun expandQuery(query: String): List<String> {
        val clean = query.trim()
        if (clean.isBlank()) return listOf("")
        val words = clean.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotBlank() }
        val result = mutableSetOf(clean)
        for (word in words) {
            val syns = SYNONYMS[word]
            if (syns != null) {
                result.addAll(syns)
            }
        }
        return result.toList()
    }

    /**
     * Calculates bounded Damerau-Levenshtein distance (insertions, deletions, substitutions, transpositions).
     * If the distance exceeds [maxDistance], terminates early and returns maxDistance + 1.
     */
    fun editDistance(s1: String, s2: String, maxDistance: Int = 2): Int {
        val len1 = s1.length
        val len2 = s2.length
        if (abs(len1 - len2) > maxDistance) return maxDistance + 1
        if (s1 == s2) return 0
        if (len1 == 0) return len2
        if (len2 == 0) return len1

        val d = Array(len1 + 1) { IntArray(len2 + 1) }
        for (i in 0..len1) d[i][0] = i
        for (j in 0..len2) d[0][j] = j

        for (i in 1..len1) {
            var minInRow = Int.MAX_VALUE
            for (j in 1..len2) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                var res = min(min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost)

                // Transposition
                if (i > 1 && j > 1 && s1[i - 1] == s2[j - 2] && s1[i - 2] == s2[j - 1]) {
                    res = min(res, d[i - 2][j - 2] + 1)
                }
                d[i][j] = res
                minInRow = min(minInRow, res)
            }
            if (minInRow > maxDistance) return maxDistance + 1
        }
        return d[len1][len2]
    }

    fun isWordMatch(queryTerm: String, targetWord: String): Int {
        val q = queryTerm.lowercase(Locale.ROOT)
        val t = targetWord.lowercase(Locale.ROOT)

        if (q == t) return 100
        if (t.startsWith(q) && q.length >= 2) return 85
        if (t.contains(q) && q.length >= 3) return 70

        // Synonyms
        val syns = SYNONYMS[q]
        if (syns != null && (t in syns || syns.any { t.startsWith(it) })) {
            return 80
        }

        // Bounded edit distance
        val maxAllowed = when {
            q.length <= 3 -> 0
            q.length in 4..6 -> 1
            else -> 2
        }

        if (maxAllowed > 0) {
            val dist = editDistance(q, t, maxAllowed)
            if (dist <= maxAllowed) {
                return if (dist == 1) 60 else 40
            }
        }
        return 0
    }

    /**
     * Evaluates how well a document/record matches a multi-word search query.
     * Returns a score from 0 (no match) to 100+ (strong match).
     */
    fun score(query: String, title: String, content: String? = null, category: String? = null): Int {
        val queryTerms = normalize(query).split(' ').filter { it.isNotBlank() }
        if (queryTerms.isEmpty()) return 0

        val titleTokens = normalize(title).split(' ').filter { it.isNotBlank() }
        val contentTokens = content?.let { normalize(it).split(' ').filter { it.isNotBlank() } }.orEmpty()
        val catTokens = category?.let { normalize(it).split(' ').filter { it.isNotBlank() } }.orEmpty()

        var totalScore = 0
        for (q in queryTerms) {
            var termScore = 0
            for (t in titleTokens) {
                val s = isWordMatch(q, t)
                if (s * 2 > termScore) termScore = s * 2
            }
            for (c in catTokens) {
                val s = (isWordMatch(q, c) * 1.5).toInt()
                if (s > termScore) termScore = s
            }
            for (c in contentTokens) {
                val s = isWordMatch(q, c)
                if (s > termScore) termScore = s
            }
            if (termScore == 0) return 0
            totalScore += termScore
        }
        return totalScore
    }
}

