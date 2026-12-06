package com.recall.app.data

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordImportCategoryTest {
    @Test fun knownServicesUseExistingCategories() {
        assertEquals("Shopping", PasswordCsvImport.categoryFor("Amazon", "https://www.amazon.com/login"))
        assertEquals("Social Media", PasswordCsvImport.categoryFor("Instagram", "https://instagram.com"))
        assertEquals("Finance", PasswordCsvImport.categoryFor("PayPal", "https://paypal.com/signin"))
        assertEquals("Entertainment", PasswordCsvImport.categoryFor("Netflix", "https://netflix.com"))
        assertEquals("Work", PasswordCsvImport.categoryFor("GitHub", "https://github.com"))
        assertEquals("Entertainment", PasswordCsvImport.categoryFor("", "android://hash@com.netflix.android"))
    }

    @Test fun unknownWebsiteGetsGenericWebsiteCategoryAndNoMetadataStaysUncategorized() {
        assertEquals("Websites", PasswordCsvImport.categoryFor("Member login", "https://example.org/login"))
        assertEquals("Uncategorized", PasswordCsvImport.categoryFor("", ""))
        assertEquals("Uncategorized", PasswordCsvImport.categoryFor("Unknown service", "", listOf("Shopping", "Uncategorized")))
    }

    @Test fun importedEntryPreservesCredentialsNotesAndWebsiteUrl() {
        val candidate = PasswordImportCandidate(1, "Example", "person@example.org", "https://example.org/login",
            " secret ".toCharArray(), "Keep spaces and this note".toCharArray(), "Websites")

        val entry = candidate.entry()
        assertEquals("person@example.org", entry.username)
        assertEquals(" secret ", entry.password)
        assertEquals("Websites", entry.section)
        assertTrue(entry.note.contains("Keep spaces and this note"))
        assertTrue(entry.note.contains("URL: https://example.org/login"))
        candidate.clear()
    }

    @Test fun csvReviewAndEntryKeepImportedFieldsAndSuggestedCategory() {
        val csv = "name,url,username,password,note\nAmazon,https://amazon.in/account,person@example.org,\" pass \",\"Keep this note\""
        val document = PasswordCsvImport.read(ByteArrayInputStream(csv.toByteArray()), { false })
        try {
            val entry = document.candidates.single().entry()
            assertEquals("Shopping", entry.section)
            assertEquals("person@example.org", entry.username)
            assertEquals(" pass ", entry.password)
            assertTrue(entry.note.contains("Keep this note"))
            assertTrue(entry.note.contains("URL: https://amazon.in/account"))
        } finally { document.clear() }
    }
}
