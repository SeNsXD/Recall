package com.recall.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchEngineTest {

    @Test
    fun editDistance_exactMatches() {
        assertEquals(0, FuzzySearchEngine.editDistance("password", "password"))
        assertEquals(0, FuzzySearchEngine.editDistance("receipt", "receipt"))
    }

    @Test
    fun editDistance_transpositions_damerauLevenshtein() {
        // Transpositions count as 1 edit distance
        assertEquals(1, FuzzySearchEngine.editDistance("passwrod", "password"))
        assertEquals(1, FuzzySearchEngine.editDistance("reciept", "receipt"))
    }

    @Test
    fun editDistance_singleTypo() {
        assertEquals(1, FuzzySearchEngine.editDistance("waranty", "warranty"))
        assertEquals(1, FuzzySearchEngine.editDistance("laptp", "laptop"))
        assertEquals(1, FuzzySearchEngine.editDistance("notess", "notes"))
        assertEquals(2, FuzzySearchEngine.editDistance("warenty", "warranty"))
    }

    @Test
    fun isWordMatch_findsTypoTolerantMatches() {
        assertTrue(FuzzySearchEngine.isWordMatch("passwrod", "password") > 0)
        assertTrue(FuzzySearchEngine.isWordMatch("reciept", "receipt") > 0)
        assertTrue(FuzzySearchEngine.isWordMatch("warenty", "warranty") > 0)
        assertTrue(FuzzySearchEngine.isWordMatch("laptp", "laptop") > 0)
    }

    @Test
    fun isWordMatch_synonymExpansion() {
        assertTrue(FuzzySearchEngine.isWordMatch("pwd", "password") > 0)
        assertTrue(FuzzySearchEngine.isWordMatch("pass", "password") > 0)
        assertTrue(FuzzySearchEngine.isWordMatch("bill", "receipt") > 0)
        assertTrue(FuzzySearchEngine.isWordMatch("invoice", "receipt") > 0)
        assertTrue(FuzzySearchEngine.isWordMatch("doc", "document") > 0)
        assertTrue(FuzzySearchEngine.isWordMatch("screen", "screenshot") > 0)
    }

    @Test
    fun score_multiWordQueryWithTypo_scoresPositively() {
        val score = FuzzySearchEngine.score(
            query = "drving licnse",
            title = "Driving License",
            content = "Valid until 2030"
        )
        assertTrue("Score should be positive for typos", score > 0)
    }

    @Test
    fun score_titleMatchRanksHigherThanContentMatch() {
        val titleScore = FuzzySearchEngine.score(
            query = "laptop receipt",
            title = "Apple Laptop",
            content = "Invoice #12345"
        )
        val contentScore = FuzzySearchEngine.score(
            query = "laptop receipt",
            title = "Miscellaneous note",
            content = "Bought an Apple laptop and kept the receipt"
        )
        assertTrue("Title match should rank higher than content match", titleScore > contentScore)
    }

    @Test
    fun score_noMatchReturnsZero() {
        val score = FuzzySearchEngine.score(
            query = "airplane ticket",
            title = "Grocery list",
            content = "Milk and eggs"
        )
        assertEquals(0, score)
    }
}
