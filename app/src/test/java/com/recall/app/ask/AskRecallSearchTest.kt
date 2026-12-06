package com.recall.app.ask

import com.recall.app.data.RecallSearchResult
import com.recall.app.data.local.MemoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AskRecallSearchTest {
    private fun result(
        key: String,
        title: String,
        detail: String = "",
        updatedAt: Long = 0,
        searchable: String = "$title $detail",
    ) = AskRecallResult(key, title, detail, "Notes", "saved_notes", emptySet(), updatedAt, searchable)

    @Test
    fun exactTitleRanksAboveNewerContentMatch() {
        val contentMatch = result("content", "College notes", "A plan for the gym", updatedAt = 100)
        val titleMatch = result("title", "Gym plan", "Workout schedule", updatedAt = 1)

        val matches = AskRecallSearch.match(AskRecallIntent.Search(listOf("gym", "plan")), listOf(contentMatch, titleMatch))

        assertEquals(listOf("title", "content"), matches.map { it.key })
        assertEquals("Exact title match", matches.first().matchReason)
    }

    @Test
    fun allTermsCanMatchContentAndPreviewShowsMatchingLine() {
        val document = result("note", "College", "Course list\nGym plan for winter", searchable = "College Course list Gym plan for winter")

        val matches = AskRecallSearch.match(AskRecallIntent.Search(listOf("gym", "winter")), listOf(document))

        assertEquals("Matched saved details", matches.single().matchReason)
        assertEquals("Gym plan for winter", matches.single().preview)
    }

    @Test
    fun toleratesOneCharacterTypoInLongTerms() {
        val document = result("note", "College schedule", "Classes begin Monday")

        val matches = AskRecallSearch.match(AskRecallIntent.Search(listOf("colleqe")), listOf(document))

        assertEquals("note", matches.single().key)
    }

    @Test
    fun emptyTermsAndUnrelatedContentReturnNoResults() {
        val documents = listOf(result("note", "College schedule", "Classes begin Monday"))

        assertTrue(AskRecallSearch.match(AskRecallIntent.Search(emptyList()), documents).isEmpty())
        assertTrue(AskRecallSearch.match(AskRecallIntent.Search(listOf("volcano")), documents).isEmpty())
    }

    @Test
    fun categoryAndCustomCardFiltersStayScoped() {
        val note = result("note", "College", "Course list")
        val custom = result("custom", "College plan", "Gym schedule").copy(category = "Study", cardId = 7)

        assertEquals(listOf("note"), AskRecallSearch.match(AskRecallIntent.Search(listOf("college"), "Notes"), listOf(note, custom)).map { it.key })
        assertEquals(listOf("custom"), AskRecallSearch.match(AskRecallIntent.Search(listOf("college"), cardId = 7), listOf(note, custom)).map { it.key })
    }

    @Test
    fun naturalLanguageSearchDropsRelationshipWordsButKeepsUsefulTerms() {
        val otp = AskRecallIntentRouter.route("Find the screenshot containing an OTP", emptyList()) as AskRecallIntent.Search
        assertEquals("Screenshots", otp.category)
        assertEquals(listOf("otp"), otp.terms)

        val email = AskRecallIntentRouter.route("Find the screenshot with email address", emptyList()) as AskRecallIntent.Search
        assertEquals(listOf("email", "address"), email.terms)
    }

    @Test
    fun otpSearchFindsLabeledVerificationCodeButNotAnArbitraryNumber() {
        val labeled = result("screenshot-labeled", "Login screenshot", "Your verification code is 482913")
            .copy(category = "Screenshots")
        val unlabeled = result("screenshot-order", "Order screenshot", "Order number 482913")
            .copy(category = "Screenshots")
        val query = AskRecallIntent.Search(listOf("otp"), "Screenshots")

        val matches = AskRecallSearch.match(query, listOf(labeled, unlabeled))

        assertEquals(listOf("screenshot-labeled"), matches.map { it.key })
        assertEquals("Your verification code is 482913", matches.single().preview)
    }

    @Test
    fun lockedSavedTextIsRemovedBeforeMatchingOrCreatingASnippet() {
        val secret = MemoryEntity(id = 42, title = "Private login", note = "Your verification code is 482913",
            createdAt = 1, updatedAt = 1)
        val locked = AskRecallSearch.documents(
            builtIn = listOf(RecallSearchResult.MemoryResult(secret)),
            cards = emptyList(),
            entries = emptyList(),
            locks = setOf("memory-42"),
        )

        assertTrue(AskRecallSearch.match(AskRecallIntent.Search(listOf("verification")), locked).isEmpty())
    }
}
