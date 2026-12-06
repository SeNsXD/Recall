package com.recall.app.floating

import com.recall.app.data.local.MemoryEntity

/**
 * Backward compatibility wrapper delegating to [CasperSecurityHelper].
 */
object FloatingBubbleSecurityHelper {

    fun isNoteProtected(
        noteId: Long?,
        lockedKeys: Set<String>,
        isAppLockEnabled: Boolean
    ): Boolean = CasperSecurityHelper.isNoteProtected(noteId, lockedKeys, isAppLockEnabled)

    fun filterUnlockedNotes(
        notes: List<MemoryEntity>,
        lockedKeys: Set<String>,
        isAppLockEnabled: Boolean
    ): List<MemoryEntity> = CasperSecurityHelper.filterUnlockedNotes(notes, lockedKeys, isAppLockEnabled)
}
