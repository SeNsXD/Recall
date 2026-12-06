package com.recall.app.ask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EchoInAppActionsTest {

    @Test
    fun routesStickyNoteSaveRequestsTrailingAndLeading() {
        val trailing1 = AskRecallIntentRouter.route(
            "Meeting with Alex at 4pm discuss design - save this to sticky note",
            emptyList()
        )
        assertTrue(trailing1 is AskRecallIntent.SaveText)
        assertEquals("Meeting with Alex at 4pm discuss design", (trailing1 as AskRecallIntent.SaveText).text)
        assertEquals("Notes", trailing1.category)

        val trailing2 = AskRecallIntentRouter.route(
            "xyz xyz xx ccc ddd fff - save this to sticky note",
            emptyList()
        )
        assertTrue(trailing2 is AskRecallIntent.SaveText)
        assertEquals("xyz xyz xx ccc ddd fff", (trailing2 as AskRecallIntent.SaveText).text)
        assertEquals("Notes", trailing2.category)

        val trailing3 = AskRecallIntentRouter.route(
            "Buy milk, eggs, bread - save to notes",
            emptyList()
        )
        assertTrue(trailing3 is AskRecallIntent.SaveText)
        assertEquals("Buy milk, eggs, bread", (trailing3 as AskRecallIntent.SaveText).text)
        assertEquals("Notes", trailing3.category)

        val leading1 = AskRecallIntentRouter.route(
            "save this to sticky note: Meeting with Alex at 4pm",
            emptyList()
        )
        assertTrue(leading1 is AskRecallIntent.SaveText)
        assertEquals("Meeting with Alex at 4pm", (leading1 as AskRecallIntent.SaveText).text)
        assertEquals("Notes", leading1.category)

        val leading2 = AskRecallIntentRouter.route(
            "save to sticky note Meeting with Alex at 4pm",
            emptyList()
        )
        assertTrue(leading2 is AskRecallIntent.SaveText)
        assertEquals("Meeting with Alex at 4pm", (leading2 as AskRecallIntent.SaveText).text)
        assertEquals("Notes", leading2.category)
    }

    @Test
    fun routesQuickIslandAndEdgeTabSettings() {
        val enableIsland = AskRecallIntentRouter.route("turn on quick island", emptyList())
        assertTrue(enableIsland is AskRecallIntent.InAppSetting)
        assertEquals(InAppSettingKind.QuickAccess, (enableIsland as AskRecallIntent.InAppSetting).kind)
        assertEquals(true, enableIsland.targetState)

        val disableIsland = AskRecallIntentRouter.route("disable quick island", emptyList())
        assertTrue(disableIsland is AskRecallIntent.InAppSetting)
        assertEquals(InAppSettingKind.QuickAccess, (disableIsland as AskRecallIntent.InAppSetting).kind)
        assertEquals(false, disableIsland.targetState)

        val openEdgeTab = AskRecallIntentRouter.route("edge tab", emptyList())
        assertTrue(openEdgeTab is AskRecallIntent.InAppSetting)
        assertEquals(InAppSettingKind.QuickAccess, (openEdgeTab as AskRecallIntent.InAppSetting).kind)
    }

    @Test
    fun routesFloatingBubbleAndDarkThemeAndBiometrics() {
        val bubble = AskRecallIntentRouter.route("enable floating bubble", emptyList())
        assertTrue(bubble is AskRecallIntent.InAppSetting)
        assertEquals(InAppSettingKind.FloatingBubble, (bubble as AskRecallIntent.InAppSetting).kind)
        assertEquals(true, bubble.targetState)

        val dark = AskRecallIntentRouter.route("enable dark mode", emptyList())
        assertTrue(dark is AskRecallIntent.InAppSetting)
        assertEquals(InAppSettingKind.DarkTheme, (dark as AskRecallIntent.InAppSetting).kind)
        assertEquals(true, dark.targetState)

        val biometrics = AskRecallIntentRouter.route("turn on biometrics", emptyList())
        assertTrue(biometrics is AskRecallIntent.InAppSetting)
        assertEquals(InAppSettingKind.Biometrics, (biometrics as AskRecallIntent.InAppSetting).kind)
        assertEquals(true, biometrics.targetState)

        val clearChat = AskRecallIntentRouter.route("turn on clear chat on close", emptyList())
        assertTrue(clearChat is AskRecallIntent.InAppSetting)
        assertEquals(InAppSettingKind.ClearChatOnClose, (clearChat as AskRecallIntent.InAppSetting).kind)
        assertEquals(true, clearChat.targetState)
    }

    @Test
    fun routesInAppUtilities() {
        val scanner = AskRecallIntentRouter.route("scan document", emptyList())
        assertTrue(scanner is AskRecallIntent.InAppUtility)
        assertEquals(InAppUtilityKind.ScanDocument, (scanner as AskRecallIntent.InAppUtility).kind)

        val bin = AskRecallIntentRouter.route("empty bin", emptyList())
        assertTrue(bin is AskRecallIntent.InAppUtility)
        assertEquals(InAppUtilityKind.EmptyBin, (bin as AskRecallIntent.InAppUtility).kind)

        val backup = AskRecallIntentRouter.route("backup data", emptyList())
        assertTrue(backup is AskRecallIntent.InAppUtility)
        assertEquals(InAppUtilityKind.CreateBackup, (backup as AskRecallIntent.InAppUtility).kind)
    }

    @Test
    fun routesNoteFollowUpsWithoutAttachment() {
        val pin = AskRecallIntentRouter.route("pin that note", emptyList())
        assertTrue(pin is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.PinLastItem, (pin as AskRecallIntent.FollowUp).kind)

        val unpin = AskRecallIntentRouter.route("unpin that note", emptyList())
        assertTrue(unpin is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.UnpinLastItem, (unpin as AskRecallIntent.FollowUp).kind)

        val lock = AskRecallIntentRouter.route("lock that note", emptyList())
        assertTrue(lock is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.LockLastItem, (lock as AskRecallIntent.FollowUp).kind)

        val append = AskRecallIntentRouter.route("append to that note: remember my charger", emptyList())
        assertTrue(append is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.AppendToLastNote, (append as AskRecallIntent.FollowUp).kind)
        assertEquals("remember my charger", append.text)
    }

    @Test
    fun routesAttachmentFollowUpToSameNote() {
        val attachment = AttachmentContext(name = "receipt.jpg", mime = "image/jpeg")
        val intent = AskRecallIntentRouter.route(
            raw = "save this to the same sticky note i wrote just now",
            cards = emptyList(),
            attachment = attachment
        )
        assertTrue(intent is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.AttachToLastNote, (intent as AskRecallIntent.FollowUp).kind)

        val intent2 = AskRecallIntentRouter.route(
            raw = "add this photo to that note",
            cards = emptyList(),
            attachment = attachment
        )
        assertTrue(intent2 is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.AttachToLastNote, (intent2 as AskRecallIntent.FollowUp).kind)

        val intent3 = AskRecallIntentRouter.route(
            raw = "attach to the same note",
            cards = emptyList(),
            attachment = attachment
        )
        assertTrue(intent3 is AskRecallIntent.FollowUp)
        assertEquals(FollowUpKind.AttachToLastNote, (intent3 as AskRecallIntent.FollowUp).kind)
    }

    @Test
    fun evaluatesBasicMathExpressions() {
        val eval1 = EchoMathCalculator.evaluate("2 + 2")
        assertEquals("4", eval1?.result)

        val eval2 = EchoMathCalculator.evaluate("15% of 250")
        assertEquals("37.5", eval2?.result)

        val eval3 = EchoMathCalculator.evaluate("100 - 35")
        assertEquals("65", eval3?.result)

        val eval4 = EchoMathCalculator.evaluate("45 * 12")
        assertEquals("540", eval4?.result)

        val eval5 = EchoMathCalculator.evaluate("500 / 4")
        assertEquals("125", eval5?.result)

        val eval6 = EchoMathCalculator.evaluate("what is 50 plus 30")
        assertEquals("80", eval6?.result)

        val eval7 = EchoMathCalculator.evaluate("square root of 144")
        assertEquals("12", eval7?.result)

        val eval8 = EchoMathCalculator.evaluate("(10 + 20) * 3")
        assertEquals("90", eval8?.result)

        val eval9 = EchoMathCalculator.evaluate("500 - 10%")
        assertEquals("450", eval9?.result)

        // Math routed through router
        val routedMath = AskRecallIntentRouter.route("what is 15% of 250", emptyList())
        assertTrue(routedMath is AskRecallIntent.MathResult)
        assertEquals("37.5", (routedMath as AskRecallIntent.MathResult).result)

        // Non-math phrases should not match math
        assertNull(EchoMathCalculator.evaluate("meeting on 10/12/2026"))
        assertNull(EchoMathCalculator.evaluate("where is my passport"))
        assertNull(EchoMathCalculator.evaluate("2024"))
    }

    @Test
    fun parsesWarrantyCreationEnglishAndHinglish() {
        val today = LocalDate.of(2026, 10, 25)
        val w1 = EchoInAppActions.parseCreateWarranty(
            "add a 2-year warranty for my Dell monitor from yesterday's receipt",
            today
        )
        assertNotNull(w1)
        assertEquals("Dell Monitor", w1!!.prefill.name)
        assertEquals(24, w1.prefill.months)
        assertEquals("yesterday's receipt", w1.receiptHint)

        val w2 = EchoInAppActions.parseCreateWarranty("Dell monitor ki 2 saal ki warranty add karo", today)
        assertNotNull(w2)
        assertEquals("Dell Monitor", w2!!.prefill.name)
        assertEquals(24, w2.prefill.months)

        val w3 = EchoInAppActions.parseCreateWarranty("add 6 months warranty for Sony headphones", today)
        assertNotNull(w3)
        assertEquals("Sony Headphones", w3!!.prefill.name)
        assertEquals(6, w3.prefill.months)

        // Routed through router
        val routed = AskRecallIntentRouter.route("add a 2-year warranty for my Dell monitor", emptyList())
        assertTrue(routed is AskRecallIntent.CreateWarranty)
    }

    @Test
    fun parsesSubscriptionCreationEnglishAndHinglish() {
        val today = LocalDate.of(2026, 10, 25)
        val sub1 = EchoInAppActions.parseCreateSubscription("add Netflix 649 per month renewing on the 15th", today)
        assertNotNull(sub1)
        assertEquals("Netflix", sub1!!.candidate.name)
        assertEquals(649.0, sub1.candidate.amount)
        assertTrue(sub1.candidate.details.contains("monthly"))

        val sub2 = EchoInAppActions.parseCreateSubscription("track my gym membership 2000 quarterly", today)
        assertNotNull(sub2)
        assertEquals("Gym", sub2!!.candidate.name)
        assertEquals(2000.0, sub2.candidate.amount)
        assertTrue(sub2.candidate.details.contains("quarterly"))

        val sub3 = EchoInAppActions.parseCreateSubscription("Netflix subscription add karo 649 per month", today)
        assertNotNull(sub3)
        assertEquals("Netflix", sub3!!.candidate.name)
        assertEquals(649.0, sub3.candidate.amount)

        // Routed through router
        val routed = AskRecallIntentRouter.route("add Netflix 649 per month renewing on the 15th", emptyList())
        assertTrue(routed is AskRecallIntent.CreateSubscription)
    }

    @Test
    fun parsesBulkActionsSafely() {
        val b1 = EchoInAppActions.parseBulkAction("move all receipts from last month to Bin")
        assertNotNull(b1)
        assertTrue(b1!!.kind is BulkActionKind.MoveReceiptsToBin)

        val b2 = EchoInAppActions.parseBulkAction("snooze all today's reminders by 1 hour")
        assertNotNull(b2)
        assertTrue(b2!!.kind is BulkActionKind.SnoozeTodayReminders)
        assertEquals(60, (b2.kind as BulkActionKind.SnoozeTodayReminders).durationMinutes)

        val b3 = EchoInAppActions.parseBulkAction("untick all items on my packing list")
        assertNotNull(b3)
        assertTrue(b3!!.kind is BulkActionKind.UntickChecklist)
        assertEquals("packing", (b3.kind as BulkActionKind.UntickChecklist).targetName)

        // Routed through router
        val routed = AskRecallIntentRouter.route("move all receipts from last month to Bin", emptyList())
        assertTrue(routed is AskRecallIntent.BulkAction)
    }

    @Test
    fun parsesLinkAndShareQueries() {
        val l1 = EchoInAppActions.parseLinkQuery("which warranty goes with this receipt?")
        assertNotNull(l1)
        assertEquals(com.recall.app.data.local.LinkedRecordType.KNOWLEDGE, l1!!.targetType)

        val l2 = EchoInAppActions.parseLinkQuery("show the notes linked to my dentist reminder")
        assertNotNull(l2)
        assertEquals(com.recall.app.data.local.LinkedRecordType.REMINDER, l2!!.targetType)

        val l3 = EchoInAppActions.parseLinkQuery("what's linked to my passport?")
        assertNotNull(l3)
        assertEquals("passport", l3!!.targetName)

        val s1 = EchoInAppActions.parseShareItem("share my WiFi note")
        assertNotNull(s1)
        assertEquals("wifi note", s1!!.query)

        val s2 = EchoInAppActions.parseShareItem("share this receipt")
        assertNotNull(s2)
        assertEquals("receipt", s2!!.query)

        val s3 = EchoInAppActions.parseShareItem("share passport")
        assertNotNull(s3)
        assertEquals("passport", s3!!.query)

        // Router
        val routedLink = AskRecallIntentRouter.route("which warranty goes with this receipt?", emptyList())
        assertTrue(routedLink is AskRecallIntent.LinkQuery)
        val routedShare = AskRecallIntentRouter.route("share my WiFi note", emptyList())
        assertTrue(routedShare is AskRecallIntent.ShareItem)
    }

    @Test
    fun detectsWarrantyEligibleProducts() {
        assertTrue(EchoInAppActions.isWarrantyEligible("Dell Monitor 27-inch"))
        assertTrue(EchoInAppActions.isWarrantyEligible("iPhone 15 Pro", "Bought from Apple store"))
        assertTrue(EchoInAppActions.isWarrantyEligible("Samsung Refrigerator"))
        assertTrue(EchoInAppActions.isWarrantyEligible("Sony WH-1000XM5 headphones"))
        assertTrue(!EchoInAppActions.isWarrantyEligible("Groceries from Blinkit"))
        assertTrue(!EchoInAppActions.isWarrantyEligible("Dinner at restaurant"))
    }
}
