package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Choices from Settings > Home Life Feed and Home section order. Observed live so Home updates immediately. */
class HomeCardPreferences(context: Context) {
    private val context0 = context.applicationContext
    private val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
    private fun load(key: String) = MutableStateFlow(prefs.getBoolean(key, true))
    private fun save(key: String, flow: MutableStateFlow<Boolean>, on: Boolean) {
        prefs.edit().putBoolean(key, on).apply()
        flow.value = on
    }

    private val _calendarDays = load(KEY_CALENDAR_DAYS)
    private val _birthdays = load(KEY_BIRTHDAYS)
    private val _anniversaries = load(KEY_ANNIVERSARIES)
    private val _alarms = load(KEY_ALARMS)
    private val _reminders = load(KEY_REMINDERS)
    private val _whereIPutIt = load(KEY_WHERE_I_PUT_IT)
    private val _warrantyAlerts = load(KEY_WARRANTY_ALERTS)
    private val _subscriptionAlerts = load(KEY_SUBSCRIPTION_ALERTS)
    private val _moviePlans = load(KEY_MOVIE_PLANS)
    private val _travelPlans = load(KEY_TRAVEL_PLANS)
    private val _tipOfTheDay = load(KEY_TIP_OF_THE_DAY)
    private val _needsAttention = load(KEY_NEEDS_ATTENTION)
    private val _tipState = MutableStateFlow(loadTipState())
    private val _hiddenStackCards = MutableStateFlow(loadHiddenStackCards())
    private val _sectionOrder = MutableStateFlow(loadSectionOrder())

    private fun loadHiddenStackCards(): Set<String> {
        val raw = prefs.getStringSet(KEY_HIDDEN_STACK_CARDS, emptySet()).orEmpty()
        return raw.flatMap { key ->
            when (key) {
                LibraryCardStateRepository.VAULT_KEY, "category-Files", "category-SharedVault" ->
                    listOf(LibraryCardStateRepository.DOCUMENTS_KEY)
                LibraryCardStateRepository.SECURITY_KEY ->
                    listOf(LibraryCardStateRepository.PASSWORDS_KEY, LibraryCardStateRepository.YOUR_CARDS_KEY)
                else -> listOf(key)
            }
        }.toSet()
    }

    private fun loadSectionOrder(): List<String> {
        val raw = prefs.getString(KEY_SECTION_ORDER, null)
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        return normalizeSectionOrder(raw)
    }

    private fun loadTipState(): TipState {
        val own = prefs.getStringSet(KEY_TIPS_OPENED, emptySet()).orEmpty()
        // Tips opened from the old At a Glance card stay opened.
        val legacy = context0.getSharedPreferences("at_a_glance", Context.MODE_PRIVATE)
            .getStringSet("dismissed_tip_ids", emptySet()).orEmpty()
        return TipState(own + legacy, prefs.getLong(KEY_TIP_DONE_DAY, -1L))
    }

    /** Show upcoming festivals and special days from the calendar on the "All clear" card. */
    val calendarDays: StateFlow<Boolean> = _calendarDays.asStateFlow()
    /** Show birthdays from the phone's Birthdays calendar. */
    val birthdays: StateFlow<Boolean> = _birthdays.asStateFlow()
    /** Show anniversaries from the phone's Birthdays calendar. */
    val anniversaries: StateFlow<Boolean> = _anniversaries.asStateFlow()
    /** Alarms in the Home stack. */
    val alarms: StateFlow<Boolean> = _alarms.asStateFlow()
    /** Reminder cards in the Home stack. */
    val reminders: StateFlow<Boolean> = _reminders.asStateFlow()
    /** "Where I put it" cards (and voice notes) in the Home stack. */
    val whereIPutIt: StateFlow<Boolean> = _whereIPutIt.asStateFlow()
    /** Warranties expiring within 24 hours. */
    val warrantyAlerts: StateFlow<Boolean> = _warrantyAlerts.asStateFlow()
    /** Subscriptions renewing or ending within 24 hours. */
    val subscriptionAlerts: StateFlow<Boolean> = _subscriptionAlerts.asStateFlow()
    /** Upcoming movie plans from visible calendars. */
    val moviePlans: StateFlow<Boolean> = _moviePlans.asStateFlow()
    /** Upcoming travel plans from visible calendars. */
    val travelPlans: StateFlow<Boolean> = _travelPlans.asStateFlow()

    /** Show one app tip a day as a card in the Home feed. */
    val tipOfTheDay: StateFlow<Boolean> = _tipOfTheDay.asStateFlow()
    /** Show "Needs attention" card on Home when permissions are missing. Defaults to on. */
    val needsAttention: StateFlow<Boolean> = _needsAttention.asStateFlow()
    /** Which tips were already opened, and the day (epoch day) the last one was opened on. */
    val tipState: StateFlow<TipState> = _tipState.asStateFlow()
    /** Keys of Home stack cards explicitly hidden by the user (empty = all shown). */
    val hiddenStackCards: StateFlow<Set<String>> = _hiddenStackCards.asStateFlow()
    /** User-chosen order of the 6 Home vault section cards. */
    val sectionOrder: StateFlow<List<String>> = _sectionOrder.asStateFlow()

    fun setTipOfTheDay(on: Boolean) = save(KEY_TIP_OF_THE_DAY, _tipOfTheDay, on)
    fun setNeedsAttention(on: Boolean) = save(KEY_NEEDS_ATTENTION, _needsAttention, on)

    fun setStackCardVisible(cardKey: String, visible: Boolean) {
        val next = if (visible) _hiddenStackCards.value - cardKey else _hiddenStackCards.value + cardKey
        prefs.edit().putStringSet(KEY_HIDDEN_STACK_CARDS, next.toSet()).apply()
        _hiddenStackCards.value = next
    }

    fun resetStackCards() {
        prefs.edit().remove(KEY_HIDDEN_STACK_CARDS).apply()
        _hiddenStackCards.value = emptySet()
    }

    fun setSectionOrder(order: List<String>) {
        val normalized = normalizeSectionOrder(order)
        prefs.edit().putString(KEY_SECTION_ORDER, normalized.joinToString(",")).apply()
        _sectionOrder.value = normalized
        runCatching { com.recall.app.shortcut.RecallShortcuts.sync(context0) }
    }

    fun moveSection(cardKey: String, delta: Int) {
        val next = moveSectionKey(_sectionOrder.value, cardKey, delta)
        if (next != _sectionOrder.value) setSectionOrder(next)
    }

    fun resetSectionOrder() {
        prefs.edit().remove(KEY_SECTION_ORDER).apply()
        _sectionOrder.value = DEFAULT_SECTION_ORDER
        runCatching { com.recall.app.shortcut.RecallShortcuts.sync(context0) }
    }

    /** The person opened today's tip: it never comes back, and no other tip shows until tomorrow. */
    fun markTipOpened(id: String, epochDay: Long) {
        val opened = _tipState.value.opened + id
        prefs.edit().putStringSet(KEY_TIPS_OPENED, opened.toSet()).putLong(KEY_TIP_DONE_DAY, epochDay).apply()
        _tipState.value = TipState(opened, epochDay)
    }

    fun setCalendarDays(on: Boolean) = save(KEY_CALENDAR_DAYS, _calendarDays, on)
    fun setBirthdays(on: Boolean) = save(KEY_BIRTHDAYS, _birthdays, on)
    fun setAnniversaries(on: Boolean) = save(KEY_ANNIVERSARIES, _anniversaries, on)
    fun setAlarms(on: Boolean) = save(KEY_ALARMS, _alarms, on)
    fun setReminders(on: Boolean) = save(KEY_REMINDERS, _reminders, on)
    fun setWhereIPutIt(on: Boolean) = save(KEY_WHERE_I_PUT_IT, _whereIPutIt, on)
    fun setWarrantyAlerts(on: Boolean) = save(KEY_WARRANTY_ALERTS, _warrantyAlerts, on)
    fun setSubscriptionAlerts(on: Boolean) = save(KEY_SUBSCRIPTION_ALERTS, _subscriptionAlerts, on)
    fun setMoviePlans(on: Boolean) = save(KEY_MOVIE_PLANS, _moviePlans, on)
    fun setTravelPlans(on: Boolean) = save(KEY_TRAVEL_PLANS, _travelPlans, on)

    /** After a backup restore replaced the stored values. */
    internal fun reloadAfterRestore() {
        _calendarDays.value = prefs.getBoolean(KEY_CALENDAR_DAYS, true)
        _birthdays.value = prefs.getBoolean(KEY_BIRTHDAYS, true)
        _anniversaries.value = prefs.getBoolean(KEY_ANNIVERSARIES, true)
        _alarms.value = prefs.getBoolean(KEY_ALARMS, true)
        _reminders.value = prefs.getBoolean(KEY_REMINDERS, true)
        _whereIPutIt.value = prefs.getBoolean(KEY_WHERE_I_PUT_IT, true)
        _warrantyAlerts.value = prefs.getBoolean(KEY_WARRANTY_ALERTS, true)
        _subscriptionAlerts.value = prefs.getBoolean(KEY_SUBSCRIPTION_ALERTS, true)
        _moviePlans.value = prefs.getBoolean(KEY_MOVIE_PLANS, true)
        _travelPlans.value = prefs.getBoolean(KEY_TRAVEL_PLANS, true)
        _tipOfTheDay.value = prefs.getBoolean(KEY_TIP_OF_THE_DAY, true)
        _needsAttention.value = prefs.getBoolean(KEY_NEEDS_ATTENTION, true)
        _tipState.value = loadTipState()
        _hiddenStackCards.value = loadHiddenStackCards()
        _sectionOrder.value = loadSectionOrder()
    }

    companion object {
        const val STORE = "recall_home_cards"
        private const val KEY_CALENDAR_DAYS = "calendar_days"
        private const val KEY_BIRTHDAYS = "birthdays"
        private const val KEY_ANNIVERSARIES = "anniversaries"
        private const val KEY_ALARMS = "alarms"
        private const val KEY_REMINDERS = "reminders"
        private const val KEY_WHERE_I_PUT_IT = "where_i_put_it"
        private const val KEY_WARRANTY_ALERTS = "warranty_alerts"
        private const val KEY_SUBSCRIPTION_ALERTS = "subscription_alerts"
        private const val KEY_MOVIE_PLANS = "movie_plans"
        private const val KEY_TRAVEL_PLANS = "travel_plans"
        private const val KEY_TIP_OF_THE_DAY = "tip_of_the_day"
        private const val KEY_NEEDS_ATTENTION = "needs_attention"
        private const val KEY_TIPS_OPENED = "tips_opened"
        private const val KEY_TIP_DONE_DAY = "tip_done_day"
        private const val KEY_HIDDEN_STACK_CARDS = "hidden_stack_cards"
        const val KEY_SECTION_ORDER = "home_section_order"

        val DEFAULT_SECTION_ORDER: List<String> = listOf(
            "category-Receipts",
            LibraryCardStateRepository.DOCUMENTS_KEY,
            LibraryCardStateRepository.COMMITMENTS_KEY,
            LibraryCardStateRepository.CAPTURES_KEY,
            LibraryCardStateRepository.STICKY_NOTES_KEY,
            LibraryCardStateRepository.YOUR_CARDS_KEY,
        )

        /** Keeps valid Home section keys in user order and appends any missing defaults. */
        fun normalizeSectionOrder(
            raw: List<String>,
            defaults: List<String> = DEFAULT_SECTION_ORDER,
        ): List<String> {
            val allowed = defaults.toSet()
            val mapped = raw.mapNotNull { key ->
                val canonical = when (key) {
                    LibraryCardStateRepository.VAULT_KEY, "category-Files", "category-SharedVault" ->
                        LibraryCardStateRepository.DOCUMENTS_KEY
                    "category-SaveSomething" -> LibraryCardStateRepository.STICKY_NOTES_KEY
                    else -> key
                }
                canonical.takeIf { it in allowed }
            }.distinct()
            return mapped + defaults.filter { it !in mapped }
        }

        /** Moves [cardKey] by [delta] (-1 up, +1 down) within a normalized section list. */
        fun moveSectionKey(
            current: List<String>,
            cardKey: String,
            delta: Int,
            defaults: List<String> = DEFAULT_SECTION_ORDER,
        ): List<String> {
            val normalized = normalizeSectionOrder(current, defaults).toMutableList()
            val index = normalized.indexOf(cardKey)
            if (index < 0) return normalized
            val target = (index + delta).coerceIn(0, normalized.lastIndex)
            return reorderSectionKeys(normalized, index, target, defaults)
        }

        /** Moves the section at [fromIndex] to [toIndex] within a normalized section order list. */
        fun reorderSectionKeys(
            current: List<String>,
            fromIndex: Int,
            toIndex: Int,
            defaults: List<String> = DEFAULT_SECTION_ORDER,
        ): List<String> {
            val normalized = normalizeSectionOrder(current, defaults).toMutableList()
            if (fromIndex !in normalized.indices || toIndex !in normalized.indices || fromIndex == toIndex) {
                return normalized
            }
            val item = normalized.removeAt(fromIndex)
            normalized.add(toIndex, item)
            return normalized
        }

        /**
         * Returns the adjacent target index to swap into when dragging the item at [currentIndex]
         * whose visual vertical center is [draggedCenterY], given ordered nullable `(top, bottom)` bounds.
         */
        fun computeDragSwapTarget(
            currentIndex: Int,
            draggedCenterY: Float,
            itemBounds: List<Pair<Int, Int>?>,
        ): Int {
            if (currentIndex !in itemBounds.indices) return currentIndex
            if (currentIndex > 0) {
                val prev = itemBounds[currentIndex - 1]
                if (prev != null) {
                    val prevMid = (prev.first + prev.second) / 2f
                    if (draggedCenterY < prevMid) return currentIndex - 1
                }
            }
            if (currentIndex < itemBounds.lastIndex) {
                val next = itemBounds[currentIndex + 1]
                if (next != null) {
                    val nextMid = (next.first + next.second) / 2f
                    if (draggedCenterY > nextMid) return currentIndex + 1
                }
            }
            return currentIndex
        }
    }
}

/** Tips opened so far, and the epoch day the last one was opened on (-1 when none). */
data class TipState(val opened: Set<String>, val doneDay: Long)
