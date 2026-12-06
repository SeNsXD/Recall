package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AskRecallFollowUpTest {
    @Test
    fun recognizesSupportedOrdinalReferences() {
        assertEquals(0, AskRecallIntentRouter.resultIndex("open the first one"))
        assertEquals(1, AskRecallIntentRouter.resultIndex("Open the second one."))
        assertEquals(2, AskRecallIntentRouter.resultIndex("show result 3"))
        assertEquals(4, AskRecallIntentRouter.resultIndex("open 5"))
        assertEquals(1, AskRecallIntentRouter.resultIndex("Tell me more about the second result"))
        assertEquals(0, AskRecallIntentRouter.resultIndex("What about the first one?"))
    }

    @Test
    fun doesNotTreatUnclearPhrasesAsResultReferences() {
        assertNull(AskRecallIntentRouter.resultIndex("open the sixth one"))
        assertNull(AskRecallIntentRouter.resultIndex("search for the second one"))
        assertNull(AskRecallIntentRouter.resultIndex("open the second note please"))
    }
}
