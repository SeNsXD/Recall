package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoFallbackTest {

    @Test
    fun timeWordsPutReminderFirst() {
        val input = "dentist appointment tomorrow at 4pm"
        val chips = EchoReplies.fallbackChipsFor(input)

        assertEquals(3, chips.size)
        assertEquals("Set a reminder", chips[0].label)
        assertEquals("Remind me to $input", chips[0].command)

        val hindiInput = "kal subah 9 baje meeting"
        val hindiChips = EchoReplies.fallbackChipsFor(hindiInput)
        assertEquals("Set a reminder", hindiChips[0].label)
        assertEquals("Remind me to $hindiInput", hindiChips[0].command)
    }

    @Test
    fun shortNounPhrasePutsSearchFirst() {
        val input = "car insurance policy"
        val chips = EchoReplies.fallbackChipsFor(input)

        assertEquals(3, chips.size)
        assertEquals("Search for it", chips[0].label)
        assertEquals("Search for $input", chips[0].command)

        val keysInput = "wifi password"
        val keysChips = EchoReplies.fallbackChipsFor(keysInput)
        assertEquals("Search for it", keysChips[0].label)
        assertEquals("Search for $keysInput", keysChips[0].command)
    }

    @Test
    fun noteCuesPutNoteFirst() {
        val input = "idea for a new android app feature"
        val chips = EchoReplies.fallbackChipsFor(input)

        assertEquals(3, chips.size)
        assertEquals("Save as a note", chips[0].label)
        assertEquals("Save note: $input", chips[0].command)

        val groceriesInput = "groceries to buy for dinner party"
        val groceriesChips = EchoReplies.fallbackChipsFor(groceriesInput)
        assertEquals("Save as a note", groceriesChips[0].label)
    }

    @Test
    fun chipsRunCommandWithOriginalText() {
        val raw = "passport renewal office address"
        val chips = EchoReplies.fallbackChipsFor(raw)

        for (chip in chips) {
            assertTrue("Command '${chip.command}' must contain original text '$raw'", chip.command.contains(raw))
        }
    }

    @Test
    fun neverOffersDeleteOrShareActions() {
        val inputs = listOf(
            "delete this item",
            "remove file",
            "share document",
            "export my data",
            "empty trash"
        )
        for (input in inputs) {
            val chips = EchoReplies.fallbackChipsFor(input)
            for (chip in chips) {
                assertFalse("Must never offer delete: ${chip.label}", chip.label.contains("delete", ignoreCase = true))
                assertFalse("Must never offer delete command: ${chip.command}", chip.command.startsWith("delete", ignoreCase = true))
                assertFalse("Must never offer share: ${chip.label}", chip.label.contains("share", ignoreCase = true))
                assertFalse("Must never offer export: ${chip.label}", chip.label.contains("export", ignoreCase = true))
            }
        }
    }

    @Test
    fun routerRecognizesFileQuestionPhrasings() {
        val q1 = "what's the policy number on my insurance PDF?"
        val intent1 = AskRecallIntentRouter.route(q1, emptyList())
        assertTrue("Must be FileQuestion: $intent1", intent1 is AskRecallIntent.FileQuestion)
        val fq1 = intent1 as AskRecallIntent.FileQuestion
        assertEquals("policy number", fq1.field)
        assertEquals("insurance", fq1.fileHint)

        val q2 = "which file mentions the policy number?"
        val intent2 = AskRecallIntentRouter.route(q2, emptyList())
        assertTrue("Must be FileQuestion: $intent2", intent2 is AskRecallIntent.FileQuestion)
        val fq2 = intent2 as AskRecallIntent.FileQuestion
        assertEquals("policy number", fq2.field)

        val q3 = "what is the invoice number on electricity bill"
        val intent3 = AskRecallIntentRouter.route(q3, emptyList())
        assertTrue("Must be FileQuestion: $intent3", intent3 is AskRecallIntent.FileQuestion)
        val fq3 = intent3 as AskRecallIntent.FileQuestion
        assertEquals("invoice number", fq3.field)
        assertEquals("electricity bill", fq3.fileHint)
    }
}
