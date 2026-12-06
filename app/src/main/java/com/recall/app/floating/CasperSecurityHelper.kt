package com.recall.app.floating

import com.recall.app.data.local.MemoryEntity

/**
 * Enforces security constraints for Casper:
 * - Never expose or access locked notes or protected categories.
 * - Disallow revealing sensitive content when app lock is engaged.
 */
object CasperSecurityHelper {

    /**
     * Returns true if note with [noteId] is protected and must NEVER be revealed by Casper.
     */
    fun isNoteProtected(
        noteId: Long?,
        lockedKeys: Set<String>,
        isAppLockEnabled: Boolean
    ): Boolean {
        if (isAppLockEnabled) return true
        if ("category-SaveSomething" in lockedKeys) return true
        if (noteId != null && "memory-$noteId" in lockedKeys) return true
        return false
    }

    /**
     * Filters a list of notes to ensure no locked notes are exposed to Casper UI.
     */
    fun filterUnlockedNotes(
        notes: List<MemoryEntity>,
        lockedKeys: Set<String>,
        isAppLockEnabled: Boolean
    ): List<MemoryEntity> {
        if (isAppLockEnabled || "category-SaveSomething" in lockedKeys) {
            return emptyList()
        }
        return notes.filterNot { isNoteProtected(it.id, lockedKeys, isAppLockEnabled = false) }
    }
}
