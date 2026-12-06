package com.recall.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Persistent pin and lock state for Library sections, folders and files. */
class LibraryCardStateRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _pinnedKeys = MutableStateFlow(readPinnedKeys())
    private val _lockedKeys = MutableStateFlow(readSet(KEY_LOCKED))
    val pinnedKeys: StateFlow<Set<String>> = _pinnedKeys.asStateFlow()
    val lockedKeys: StateFlow<Set<String>> = _lockedKeys.asStateFlow()
    private val _navigationLibraryCardKey = MutableStateFlow(
        prefs.getString(KEY_NAVIGATION_LIBRARY_CARD, null)?.takeIf { isNavigationLibraryCard(it) }
    )
    val navigationLibraryCardKey: StateFlow<String?> = _navigationLibraryCardKey.asStateFlow()

    /** Replaces the Reminders navigation slot with a Library card; there is deliberately no clear action. */
    @Synchronized fun swapNavigationLibraryCard(key: String) {
        require(isNavigationLibraryCard(key)) { "Choose a Library card for the navigation bar" }
        prefs.edit().putString(KEY_NAVIGATION_LIBRARY_CARD, key).apply()
        _navigationLibraryCardKey.value = key
    }

    private val _orderedKeys = MutableStateFlow(runCatching {
        val array = org.json.JSONArray(prefs.getString("card_order", "[]"))
        List(array.length()) { array.getString(it) }.distinct()
    }.getOrDefault(emptyList()))
    val orderedKeys: StateFlow<List<String>> = _orderedKeys.asStateFlow()
    @Synchronized fun setOrder(keys: List<String>) {
        val clean=keys.distinct().filter { it.startsWith("category-") }
        prefs.edit().putString("card_order", org.json.JSONArray(clean).toString()).apply()
        _orderedKeys.value=clean
    }
    @Synchronized fun reconcileOrder(keys: List<String>) {
        val order=_orderedKeys.value.filter { it in keys } + keys.filter { it !in _orderedKeys.value }
        if(order != _orderedKeys.value) setOrder(order)
    }

    /**
     * Order of the Pinned section only. First run after update seeds it from what the user already saw
     * (pinned cards in their old shared order), so nothing is reset.
     */
    private val _pinnedOrder = MutableStateFlow(
        if (prefs.contains(KEY_PINNED_ORDER)) readOrder(KEY_PINNED_ORDER)
        else _orderedKeys.value.filter { it in _pinnedKeys.value } + _pinnedKeys.value.filter { it !in _orderedKeys.value }
    )
    val pinnedOrder: StateFlow<List<String>> = _pinnedOrder.asStateFlow()

    /**
     * Saves the new order of ONE section. [sectionKeys] is that section's cards in their new order.
     * Cards of the other section keep their stored slots, so rearranging one section never moves the other.
     * The regular section uses the existing `card_order` list (which still remembers pinned cards' old slots).
     */
    @Synchronized fun setSectionOrder(pinned: Boolean, sectionKeys: List<String>) {
        val clean = sectionKeys.distinct().filter { it.startsWith("category-") }
        val members = clean.toSet()
        val master = if (pinned) _pinnedOrder.value else _orderedKeys.value
        val queue = clean.iterator()
        val merged = master.map { if (it in members && queue.hasNext()) queue.next() else it }.toMutableList()
        while (queue.hasNext()) merged.add(queue.next())
        if (pinned) persistPinnedOrder(merged.distinct()) else setOrder(merged)
    }

    private val _pinnedFolderOrder = MutableStateFlow(readOrder(KEY_PINNED_FOLDER_ORDER))
    val pinnedFolderOrder: StateFlow<List<String>> = _pinnedFolderOrder.asStateFlow()

    @Synchronized fun togglePinFolder(key: String): Boolean {
        val current = _pinnedFolderOrder.value.toMutableList()
        val pinned = if (key in current) {
            current.remove(key)
            false
        } else {
            // Newly pinned folders go right to the top of the pinned list so they stay above newly created folders.
            current.add(0, key)
            true
        }
        persistPinnedFolderOrder(current)
        // Mirror inside pinnedKeys so existing pin checks stay consistent.
        val nextPins = if (pinned) _pinnedKeys.value + key else _pinnedKeys.value - key
        persistPinned(nextPins)
        return pinned
    }

    private fun persistPinnedFolderOrder(keys: List<String>) {
        val clean = keys.distinct().filter { it.startsWith("folder-") }
        prefs.edit().putString(KEY_PINNED_FOLDER_ORDER, org.json.JSONArray(clean).toString()).apply()
        _pinnedFolderOrder.value = clean
    }

    private fun persistPinnedOrder(keys: List<String>) {
        prefs.edit().putString(KEY_PINNED_ORDER, org.json.JSONArray(keys).toString()).apply()
        _pinnedOrder.value = keys
    }
    private fun readOrder(key: String): List<String> = runCatching {
        val a = org.json.JSONArray(prefs.getString(key, "[]"))
        List(a.length()) { a.getString(it) }.distinct()
    }.getOrDefault(emptyList())

    init {
        // Retire only the removed Library presentation, never saved notes.
        // Defunct categories from removed features (Where I Put It, Spendings, etc.)
        // must not count toward the Home pinned limit.
        persistPinned(_pinnedKeys.value - DEFUNCT_CATEGORY_KEYS)
        persistLocked(_lockedKeys.value - DEFUNCT_CATEGORY_KEYS)
        setOrder(_orderedKeys.value.filterNot { it in DEFUNCT_CATEGORY_KEYS })
        // Keep the existing category migration while retaining Files folder/file controls.
        if (!prefs.getBoolean(KEY_CATEGORY_CARD_MIGRATED, false)) {
            val keepKeys: (String) -> Boolean = { key ->
                (key.startsWith("category-") && key !in DEFUNCT_CATEGORY_KEYS) || key.startsWith("file-") || key.startsWith("folder-")
            }
            persistPinned(_pinnedKeys.value.filter(keepKeys).toSet())
            persistLocked(_lockedKeys.value.filter(keepKeys).toSet())
            prefs.edit().putBoolean(KEY_CATEGORY_CARD_MIGRATED, true).apply()
        }
        // Merge persisted card states for the 4 merged Home card pairs without losing any existing locks.
        if (!prefs.getBoolean(KEY_MERGED_CARDS_MIGRATED, false)) {
            val mergedPinned = _pinnedKeys.value.map(::canonicalMergedCardKey).toSet()
            val mergedLocked = _lockedKeys.value + _lockedKeys.value.map(::canonicalMergedCardKey)
            val mergedOrder = _orderedKeys.value.map(::canonicalMergedCardKey).distinct()
            val mergedPinnedOrder = _pinnedOrder.value.map(::canonicalMergedCardKey).distinct()
            persistPinned(mergedPinned)
            persistLocked(mergedLocked)
            setOrder(mergedOrder)
            persistPinnedOrder(mergedPinnedOrder)
            prefs.edit().putBoolean(KEY_MERGED_CARDS_MIGRATED, true).apply()
        }
        // Migrate Vault -> Documents and split Security -> Passwords + Your Cards without losing any existing locks.
        if (!prefs.getBoolean(KEY_DOCUMENTS_SPLIT_MIGRATED, false)) {
            val locks = _lockedKeys.value.toMutableSet()
            if (VAULT_KEY in locks || "category-Files" in locks || "category-SharedVault" in locks) {
                locks.add(DOCUMENTS_KEY)
            }
            if (SECURITY_KEY in locks) {
                locks.add(PASSWORDS_KEY)
                locks.add(YOUR_CARDS_KEY)
            }
            val migratedPinned = _pinnedKeys.value.flatMap { key ->
                when (key) {
                    VAULT_KEY, "category-Files", "category-SharedVault" -> listOf(DOCUMENTS_KEY)
                    SECURITY_KEY -> listOf(PASSWORDS_KEY, YOUR_CARDS_KEY)
                    else -> listOf(key)
                }
            }.toSet()
            val migratedOrder = _orderedKeys.value.flatMap { key ->
                when (key) {
                    VAULT_KEY, "category-Files", "category-SharedVault" -> listOf(DOCUMENTS_KEY)
                    SECURITY_KEY -> listOf(PASSWORDS_KEY, YOUR_CARDS_KEY)
                    else -> listOf(key)
                }
            }.distinct()
            val migratedPinnedOrder = _pinnedOrder.value.flatMap { key ->
                when (key) {
                    VAULT_KEY, "category-Files", "category-SharedVault" -> listOf(DOCUMENTS_KEY)
                    SECURITY_KEY -> listOf(PASSWORDS_KEY, YOUR_CARDS_KEY)
                    else -> listOf(key)
                }
            }.distinct()
            persistPinned(migratedPinned)
            persistLocked(locks)
            setOrder(migratedOrder)
            persistPinnedOrder(migratedPinnedOrder)
            prefs.edit().putBoolean(KEY_DOCUMENTS_SPLIT_MIGRATED, true).apply()
        }
    }

    @Synchronized
    fun togglePin(key: String): PinResult {
        val current = (_pinnedKeys.value - DEFUNCT_CATEGORY_KEYS).toMutableSet()
        if (!current.add(key)) {
            current.remove(key)
            persistPinned(current)
            return PinResult.Unpinned
        }
        if (current.size > MAX_PINNED_KEYS) return PinResult.LimitReached
        persistPinned(current)
        return PinResult.Pinned
    }

    @Synchronized
    fun toggleLock(key: String): Boolean {
        val current = _lockedKeys.value.toMutableSet()
        val locked = if (current.add(key)) true else { current.remove(key); false }
        persistLocked(current)
        return locked
    }

    @Synchronized
    fun removeItemKeys(keys: Set<String>) {
        if (keys.isEmpty()) return
        persistPinned(_pinnedKeys.value - keys)
        persistLocked(_lockedKeys.value - keys)
    }

    @Synchronized
    fun removeCustomCard(id: Long) {
        val key = customCardKey(id)
        persistPinned(_pinnedKeys.value - key)
        persistLocked(_lockedKeys.value - key)
        setOrder(_orderedKeys.value - key)
    }

    @Synchronized
    fun clearCustomCards() {
        setOrder(_orderedKeys.value.filterNot { it.startsWith("category-custom-") })
        persistPinned(_pinnedKeys.value.filterNot { it.startsWith("category-custom-") }.toSet())
        persistLocked(_lockedKeys.value.filterNot { it.startsWith("category-custom-") }.toSet())
    }

    @Synchronized
    fun prune(validKeys: Set<String>) {
        val validCategoryKeys = setOf(
            DOCUMENTS_KEY, PASSWORDS_KEY, YOUR_CARDS_KEY,
            VAULT_KEY, SECURITY_KEY, CAPTURES_KEY, COMMITMENTS_KEY, STICKY_NOTES_KEY, SOCIALS_KEY,
            "category-Receipts", "category-Warranties", "category-Subscriptions",
            "category-Files", "category-Screenshots", "category-TemporaryClick", "category-Reminders",
            "category-SharedVault",
        )
        val allowed = (validKeys + validCategoryKeys) - DEFUNCT_CATEGORY_KEYS
        val pins = _pinnedKeys.value.intersect(allowed)
        if (pins != _pinnedKeys.value) persistPinned(pins)
        val locks = _lockedKeys.value.intersect(allowed)
        if (locks != _lockedKeys.value) persistLocked(locks)
        val folderPins = _pinnedFolderOrder.value.filter { it in allowed }
        if (folderPins != _pinnedFolderOrder.value) persistPinnedFolderOrder(folderPins)
    }

    private fun readSet(key: String): Set<String> = prefs.getStringSet(key, emptySet()).orEmpty().toSet()
    private fun readPinnedKeys(): Set<String> {
        val navKey = prefs.getString(KEY_NAVIGATION_LIBRARY_CARD, null)?.takeIf { isNavigationLibraryCard(it) }
        return normalizePinnedKeys(readSet(KEY_PINNED), navKey)
    }
    @Synchronized
    internal fun reloadAfterRestore() {
        _pinnedKeys.value=readPinnedKeys()
        _lockedKeys.value=readSet(KEY_LOCKED) - DEFUNCT_CATEGORY_KEYS
        _orderedKeys.value=runCatching { org.json.JSONArray(prefs.getString("card_order","[]")).let { a ->
            List(a.length()) { a.getString(it) }.distinct() } }.getOrDefault(emptyList()).filterNot { it in DEFUNCT_CATEGORY_KEYS }
        val categoryPins = _pinnedKeys.value.filter { it.startsWith("category-") }
        _pinnedOrder.value=(if (prefs.contains(KEY_PINNED_ORDER)) readOrder(KEY_PINNED_ORDER) else _orderedKeys.value).let { saved ->
            saved.filter { it in categoryPins } + categoryPins.filter { it !in saved } }
        _pinnedFolderOrder.value = readOrder(KEY_PINNED_FOLDER_ORDER)
    }
    private fun persistPinned(keys: Set<String>) {
        val normalized = normalizePinnedKeys(keys, _navigationLibraryCardKey.value)
        val categoryPins = normalized.filter { it.startsWith("category-") }.toSet()
        prefs.edit().putStringSet(KEY_PINNED, normalized).apply()
        _pinnedKeys.value = normalized
        // Newly pinned cards go to the end of Pinned; unpinned ones leave the list (they return to their
        // old slot in the regular section, which still remembers it).
        val syncedOrder = _pinnedOrder.value.filter { it in categoryPins } + categoryPins.filter { it !in _pinnedOrder.value }
        if (syncedOrder != _pinnedOrder.value || !prefs.contains(KEY_PINNED_ORDER)) persistPinnedOrder(syncedOrder)
    }
    private fun persistLocked(keys: Set<String>) {
        val clean = keys - DEFUNCT_CATEGORY_KEYS
        prefs.edit().putStringSet(KEY_LOCKED, clean).apply()
        _lockedKeys.value = clean
    }

    companion object {
        const val DOCUMENTS_KEY = "category-Documents"
        const val PASSWORDS_KEY = "category-Passwords"
        const val YOUR_CARDS_KEY = "category-YourCards"
        const val VAULT_KEY = "category-Vault"
        const val SECURITY_KEY = "category-Security"
        const val CAPTURES_KEY = "category-Captures"
        const val COMMITMENTS_KEY = "category-Commitments"
        const val STICKY_NOTES_KEY = "category-StickyNotes"
        const val SOCIALS_KEY = "category-Socials"

        /** Maximum number of saved item pins accepted by backup validation. */
        const val MAX_PINNED_KEYS = 100_000
        /** Pin limit removed: all Home cards can be pinned without restriction. */
        const val MAX_PINNED = MAX_PINNED_KEYS
        /** Retained for compatibility with legacy backup callers. */
        const val LEGACY_MAX_PINNED = 5
        private const val PREFS = "recall_library_card_state"
        private const val KEY_PINNED = "pinned_keys"
        private const val KEY_LOCKED = "locked_keys"
        private const val KEY_PINNED_ORDER = "pinned_card_order"
        private const val KEY_PINNED_FOLDER_ORDER = "pinned_folder_order"
        private const val KEY_CATEGORY_CARD_MIGRATED = "category_card_migrated_v2"
        private const val KEY_MERGED_CARDS_MIGRATED = "merged_cards_migrated_v1"
        private const val KEY_DOCUMENTS_SPLIT_MIGRATED = "documents_split_migrated_v1"
        private const val KEY_NAVIGATION_LIBRARY_CARD = "navigation_library_card"

        val DEFUNCT_CATEGORY_KEYS = setOf(
            "category-Things",
            "category-Spendings",
            "category-SaveSomething",
            "category-SmartNotes",
        )

        /** Maps legacy card keys onto their canonical Home card keys. */
        fun canonicalMergedCardKey(key: String): String = when (key) {
            VAULT_KEY, "category-Files", "category-SharedVault" -> DOCUMENTS_KEY
            SECURITY_KEY -> PASSWORDS_KEY
            "category-Screenshots", "category-TemporaryClick" -> CAPTURES_KEY
            "category-Warranties", "category-Subscriptions" -> COMMITMENTS_KEY
            else -> key
        }

        internal fun isVisibleHomeCategoryPin(key: String, navKey: String?): Boolean =
            key.startsWith("category-") &&
                key != navKey &&
                key !in DEFUNCT_CATEGORY_KEYS

        internal fun countVisibleHomeCategoryPins(keys: Collection<String>, navKey: String?): Int =
            keys.count { isVisibleHomeCategoryPin(it, navKey) }

        internal fun normalizePinnedKeys(keys: Collection<String>, navKey: String?): Set<String> {
            val cleanKeys = keys.toSet() - DEFUNCT_CATEGORY_KEYS
            return cleanKeys.filterNot { it == navKey }.toSet()
        }

        private fun isNavigationLibraryCard(key: String): Boolean = key in setOf(
            DOCUMENTS_KEY, PASSWORDS_KEY, YOUR_CARDS_KEY,
            VAULT_KEY, SECURITY_KEY, CAPTURES_KEY, COMMITMENTS_KEY, STICKY_NOTES_KEY,
            "category-SharedVault",
            "category-Receipts", "category-Warranties", "category-Subscriptions",
            "category-Files", "category-Screenshots", "category-Reminders",
        )
    }
}

fun customCardKey(id: Long) = "category-custom-$id"
