package com.recall.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * App-scoped session unlock coordinator for both Recall's mandatory App Lock and
 * biometric/PIN-protected collections (Password Manager, Your Cards, and user-locked cards/folders).
 *
 * Key invariants:
 * - App Lock unlocks once per live app session (process / task lifetime).
 * - Opening Android Recent Apps, rotating the screen, or jumping to transient in-app system flows
 *   (permission prompts, Android Settings from "Needs attention", file pickers, camera, ML Kit scanner)
 *   does NOT lock an already-authenticated session while the app task stays alive.
 * - Closing Recall (finishing the Activity task or swiping it away from Recents) locks both
 *   the app session and all per-collection unlocks so the next launch requires fresh verification.
 * - Unlocked collections stay unlocked while switching tabs or screens inside the active app session
 *   and never re-trigger prompts when popping back out of a locked destination.
 */
class ProtectedSessionManager {
    private val _appSessionUnlocked = MutableStateFlow(false)
    val appSessionUnlocked: StateFlow<Boolean> = _appSessionUnlocked.asStateFlow()

    val isAppSessionUnlocked: Boolean
        get() = _appSessionUnlocked.value

    private val _unlockedKeys = MutableStateFlow<Set<String>>(emptySet())
    val unlockedKeys: StateFlow<Set<String>> = _unlockedKeys.asStateFlow()

    @Volatile
    private var activePrompts: Int = 0

    @Volatile
    private var transientSystemFlowPending: Boolean = false

    val hasActiveTransientFlow: Boolean
        get() = transientSystemFlowPending

    fun markAppSessionUnlocked() {
        _appSessionUnlocked.value = true
    }

    fun isUnlocked(key: String): Boolean = key in _unlockedKeys.value

    fun markUnlocked(key: String) {
        _unlockedKeys.update { it + key }
    }

    fun lockKey(key: String) {
        _unlockedKeys.update { it - key }
    }

    fun beginAuthPrompt() {
        activePrompts++
    }

    fun endAuthPrompt() {
        activePrompts = (activePrompts - 1).coerceAtLeast(0)
    }

    /**
     * Marks an outbound internal system flow (Android Settings for "Needs attention" permissions,
     * runtime permission sheets, file/photo pickers, camera, ML Kit scanner) so returning from it
     * never locks an already-authenticated session.
     */
    fun markTransientSystemFlow() {
        transientSystemFlowPending = true
    }

    /** Clears any pending transient system flow marker once Recall's Activity resumes. */
    fun consumeTransientSystemFlowOnResume(): Boolean {
        val wasPending = transientSystemFlowPending
        transientSystemFlowPending = false
        return wasPending
    }

    /**
     * Clears per-collection unlocks on an explicit background lock call unless an in-app
     * biometric prompt or transient system flow is currently active.
     */
    fun lockAllOnAppBackground() {
        if (activePrompts > 0 || transientSystemFlowPending) return
        _unlockedKeys.value = emptySet()
    }

    /**
     * Locks both the app-level session and all per-collection unlocks when Recall is
     * genuinely closed/finished (not on Recent Apps or configuration changes).
     */
    fun lockOnAppClosed() {
        activePrompts = 0
        transientSystemFlowPending = false
        _appSessionUnlocked.value = false
        _unlockedKeys.value = emptySet()
    }

    companion object {
        /**
         * Pure lifecycle policy: lock the app session only when the Activity is genuinely
         * finishing (closed/removed), never on configuration changes or Recent Apps overview.
         */
        fun shouldLockOnActivityDestroy(
            isFinishing: Boolean,
            isChangingConfigurations: Boolean,
        ): Boolean = isFinishing && !isChangingConfigurations

        /**
         * Pure gate deciding whether the app-level lock overlay should auto-launch BiometricPrompt.
         * Guarantees prompts only fire once the host Activity is strictly RESUMED (never during
         * onStop or mid-transition returning from Android Settings).
         */
        fun shouldAutoPromptAppLock(
            appLocked: Boolean,
            deviceLockAvailable: Boolean,
            isLifecycleResumed: Boolean,
            hasAutoPrompted: Boolean,
            authInProgress: Boolean,
        ): Boolean = appLocked &&
            deviceLockAvailable &&
            isLifecycleResumed &&
            !hasAutoPrompted &&
            !authInProgress

        /**
         * Pure gate deciding whether a screen should automatically launch a biometric prompt.
         * Guarantees prompts only fire when actively entering/viewing a resumed, locked destination—
         * never while exiting, popping the back stack, or composed off-screen in a root pager.
         */
        fun shouldAutoPromptBiometric(
            needsAuth: Boolean,
            unlocked: Boolean,
            isScreenActive: Boolean,
            isLifecycleResumed: Boolean,
            hasPrompted: Boolean,
            isExiting: Boolean,
        ): Boolean = needsAuth &&
            !unlocked &&
            isScreenActive &&
            isLifecycleResumed &&
            !hasPrompted &&
            !isExiting
    }
}
