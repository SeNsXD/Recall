package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What a swipe does. The two directions always hold different actions, so neither action becomes unreachable. */
enum class SwipeCardAction { Delete, Share;
    val opposite: SwipeCardAction get() = if (this == Delete) Share else Delete
}

data class CardActionSettings(
    val swipeLeft: SwipeCardAction = SwipeCardAction.Delete,
    val swipeRight: SwipeCardAction = SwipeCardAction.Share,
)

/** Persisted swipe directions from You > Delete & Share. Observed live, so every Library card updates at once. */
class CardActionPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("recall_card_actions", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<CardActionSettings> = _settings.asStateFlow()

    private fun load(): CardActionSettings {
        val left = runCatching { SwipeCardAction.valueOf(prefs.getString("swipe_left", null) ?: "") }.getOrDefault(SwipeCardAction.Delete)
        return CardActionSettings(left, left.opposite)
    }

    private fun save(next: CardActionSettings) {
        prefs.edit().putString("swipe_left", next.swipeLeft.name).putString("swipe_right", next.swipeRight.name).apply()
        _settings.value = next
    }

    /** After a backup restore replaced the stored values. */
    internal fun reloadAfterRestore() { _settings.value = load() }

    fun setSwipeLeft(action: SwipeCardAction) = save(_settings.value.copy(swipeLeft = action, swipeRight = action.opposite))

    fun setSwipeRight(action: SwipeCardAction) = save(_settings.value.copy(swipeRight = action, swipeLeft = action.opposite))
}
