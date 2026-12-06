package com.recall.app.ui.util

import com.recall.app.data.TipState
import com.recall.app.data.local.KnowledgeType
import com.recall.app.ui.navigation.Routes

/** One "tip of the day": a feature the person has not tried yet. Opening it takes them straight there. */
data class HomeTip(
    val id: String,
    val title: String,
    val detail: String,
    val action: String,
    val route: String,
)

object HomeTips {
    /** Tips that still make sense for what the person has already saved. */
    fun candidates(hasUpcomingReminders: Boolean, savedTypes: Set<String>): List<HomeTip> = buildList {
        if (!hasUpcomingReminders) add(
            HomeTip("reminders", "Try reminders", "Set one to get a nudge at the right time.", "Add reminder", Routes.reminderForm(Routes.NEW)),
        )
        if (KnowledgeType.SCREENSHOT.name !in savedTypes) add(
            HomeTip("snap-text", "Try Snap Text", "Pick an image and copy the text Recall finds.", "Open Snap Text", Routes.library("Screenshots")),
        )
        if (KnowledgeType.WARRANTY.name !in savedTypes) add(
            HomeTip("warranties", "Track a warranty", "Save its end date to see it coming up here.", "Add warranty", Routes.library("Warranties", "add-warranty")),
        )
        if (KnowledgeType.SUBSCRIPTION.name !in savedTypes) add(
            HomeTip("subscriptions", "Track a subscription", "Save its renewal date to see it coming up here.", "Add subscription", Routes.library("Subscriptions", "add-subscription")),
        )
    }

    /**
     * Today's tip, or null when there is none: every tip is used up, or the person already opened today's.
     * The choice rotates by day, and once a tip is opened nothing else shows until tomorrow.
     */
    fun forToday(candidates: List<HomeTip>, state: TipState, epochDay: Long): HomeTip? {
        if (state.doneDay == epochDay) return null
        val open = candidates.filterNot { it.id in state.opened }
        if (open.isEmpty()) return null
        return open[Math.floorMod(epochDay, open.size.toLong()).toInt()]
    }
}
