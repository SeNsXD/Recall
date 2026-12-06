package com.recall.app.shortcut

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.recall.app.MainActivity
import com.recall.app.R
import com.recall.app.RecallApplication
import com.recall.app.data.HomeCardPreferences
import com.recall.app.data.LibraryCardStateRepository
import com.recall.app.ui.navigation.Routes
import com.recall.app.widget.QuickActionsWidget

/**
 * Publishes dynamic Android launcher app shortcuts (long-press on the Recall app icon)
 * ordered dynamically to follow the user's custom Home card order plus Passwords.
 * Every shortcut routes through MainActivity so mandatory App Lock runs cleanly before opening the target card.
 */
object RecallShortcuts {
    data class CardShortcutSpec(
        val id: String,
        val sectionKey: String,
        val shortLabel: String,
        val longLabel: String,
        val destination: String,
        @DrawableRes val iconRes: Int,
    )

    private val PASSWORDS_SPEC = CardShortcutSpec(
        id = "shortcut_passwords",
        sectionKey = LibraryCardStateRepository.PASSWORDS_KEY,
        shortLabel = "Passwords",
        longLabel = "Open Passwords",
        destination = QuickActionsWidget.DEST_PASSWORDS,
        iconRes = R.drawable.ic_shortcut_passwords,
    )

    val ALL_HOME_SPECS: Map<String, CardShortcutSpec> = linkedMapOf(
        "category-Receipts" to CardShortcutSpec(
            id = "shortcut_receipts",
            sectionKey = "category-Receipts",
            shortLabel = "Receipts",
            longLabel = "Open Receipts",
            destination = QuickActionsWidget.DEST_LIBRARY_PREFIX + "Receipts",
            iconRes = R.drawable.ic_shortcut_receipts,
        ),
        LibraryCardStateRepository.DOCUMENTS_KEY to CardShortcutSpec(
            id = "shortcut_documents",
            sectionKey = LibraryCardStateRepository.DOCUMENTS_KEY,
            shortLabel = "Documents",
            longLabel = "Open Documents",
            destination = QuickActionsWidget.DEST_FILES,
            iconRes = R.drawable.ic_shortcut_documents,
        ),
        LibraryCardStateRepository.COMMITMENTS_KEY to CardShortcutSpec(
            id = "shortcut_commitments",
            sectionKey = LibraryCardStateRepository.COMMITMENTS_KEY,
            shortLabel = "Commitments",
            longLabel = "Open Commitments",
            destination = QuickActionsWidget.DEST_COMMITMENTS,
            iconRes = R.drawable.ic_shortcut_commitments,
        ),
        LibraryCardStateRepository.CAPTURES_KEY to CardShortcutSpec(
            id = "shortcut_captures",
            sectionKey = LibraryCardStateRepository.CAPTURES_KEY,
            shortLabel = "Captures",
            longLabel = "Open Captures",
            destination = QuickActionsWidget.DEST_CAPTURES,
            iconRes = R.drawable.ic_shortcut_captures,
        ),
        LibraryCardStateRepository.STICKY_NOTES_KEY to CardShortcutSpec(
            id = "shortcut_sticky_notes",
            sectionKey = LibraryCardStateRepository.STICKY_NOTES_KEY,
            shortLabel = "Sticky Notes",
            longLabel = "Open Sticky Notes",
            destination = Routes.SAVED_NOTES,
            iconRes = R.drawable.ic_shortcut_notes,
        ),
        LibraryCardStateRepository.YOUR_CARDS_KEY to CardShortcutSpec(
            id = "shortcut_your_cards",
            sectionKey = LibraryCardStateRepository.YOUR_CARDS_KEY,
            shortLabel = "Your Cards",
            longLabel = "Open Your Cards",
            destination = QuickActionsWidget.DEST_YOUR_CARDS,
            iconRes = R.drawable.ic_shortcut_cards,
        ),
    )

    /**
     * Pure ordering function: follows the user's normalized Home section order plus Passwords,
     * capped to [maxCount]. When [maxCount] is smaller than the full 7-card catalog (most Android
     * launchers display 4 shortcuts), takes the top `(maxCount - 1)` Home cards in user order
     * followed by Passwords so Passwords is always reachable alongside the top Home cards.
     */
    fun orderedShortcutSpecs(
        sectionOrder: List<String>,
        maxCount: Int,
    ): List<CardShortcutSpec> {
        val cap = maxCount.coerceAtLeast(1)
        val normalizedHome = HomeCardPreferences.normalizeSectionOrder(sectionOrder)
            .mapNotNull { ALL_HOME_SPECS[it] }
        if (cap == 1) return normalizedHome.take(1)
        val homeBudget = (cap - 1).coerceAtMost(normalizedHome.size)
        return normalizedHome.take(homeBudget) + PASSWORDS_SPEC
    }

    /** Rebuilds and publishes Recall's dynamic launcher shortcuts using the current Home card order. */
    fun sync(context: Context) {
        val appContext = context.applicationContext
        val order = (appContext as? RecallApplication)?.homeCardPreferences?.sectionOrder?.value
            ?: HomeCardPreferences(appContext).sectionOrder.value
        val maxCount = ShortcutManagerCompat.getMaxShortcutCountPerActivity(appContext).coerceAtLeast(4)
        val specs = orderedShortcutSpecs(order, maxCount)
        val shortcuts = specs.mapIndexed { rank, spec ->
            val intent = Intent(appContext, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_CARD_SHORTCUT
                putExtra(QuickActionsWidget.EXTRA_DESTINATION, spec.destination)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            ShortcutInfoCompat.Builder(appContext, spec.id)
                .setShortLabel(spec.shortLabel)
                .setLongLabel(spec.longLabel)
                .setIcon(IconCompat.createWithResource(appContext, spec.iconRes))
                .setRank(rank)
                .setIntent(intent)
                .build()
        }
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(appContext, shortcuts)
        }
    }
}
