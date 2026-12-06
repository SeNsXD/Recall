package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AskRecallMemoryIntentTest {
    @Test
    fun onlyExplicitRememberRequestsBecomeLongTermMemory() {
        assertEquals(AskRecallIntent.RememberPreference("I prefer short answers"),
            AskRecallIntentRouter.route("Remember that I prefer short answers.", emptyList()))
        assertEquals(AskRecallIntent.RememberPreference("I prefer reminders 10 minutes early"),
            AskRecallIntentRouter.route("Remember I prefer reminders 10 minutes early", emptyList()))
        assertTrue(AskRecallIntentRouter.route("I prefer short answers", emptyList()) !is AskRecallIntent.RememberPreference)
    }

    @Test
    fun memoryReadForgetAndClearRequestsAreDistinct() {
        assertEquals(AskRecallIntent.ListEchoMemories,
            AskRecallIntentRouter.route("What do you remember about my preferences?", emptyList()))
        assertEquals(AskRecallIntent.ForgetEchoMemory("reminder timing"),
            AskRecallIntentRouter.route("Forget the memory about reminder timing", emptyList()))
        assertEquals(AskRecallIntent.ClearEchoMemories,
            AskRecallIntentRouter.route("Clear all my Echo memories", emptyList()))
    }

    @Test
    fun forgettingDoesNotGuessWhichMemoryToDelete() {
        assertEquals(AskRecallIntent.ForgetEchoMemory(null),
            AskRecallIntentRouter.route("Forget that preference", emptyList()))
    }
}
