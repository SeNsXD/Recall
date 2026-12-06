package com.recall.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedSessionManagerTest {

    @Test
    fun sessionRemainsUnlockedAcrossTabSwitchesAndRelocksOnBackground() {
        val manager = ProtectedSessionManager()
        assertFalse(manager.isUnlocked(LibraryCardStateRepository.PASSWORDS_KEY))

        manager.markUnlocked(LibraryCardStateRepository.PASSWORDS_KEY)
        manager.markUnlocked(LibraryCardStateRepository.YOUR_CARDS_KEY)
        assertTrue(manager.isUnlocked(LibraryCardStateRepository.PASSWORDS_KEY))
        assertTrue(manager.isUnlocked(LibraryCardStateRepository.YOUR_CARDS_KEY))

        // Explicit background lock clears per-collection unlocks when no prompt/transient flow is active.
        manager.lockAllOnAppBackground()
        assertFalse(manager.isUnlocked(LibraryCardStateRepository.PASSWORDS_KEY))
        assertFalse(manager.isUnlocked(LibraryCardStateRepository.YOUR_CARDS_KEY))
    }

    @Test
    fun systemBiometricPromptDoesNotTriggerRelockDuringOnStop() {
        val manager = ProtectedSessionManager()
        manager.markUnlocked(LibraryCardStateRepository.PASSWORDS_KEY)

        manager.beginAuthPrompt()
        manager.lockAllOnAppBackground()
        assertTrue(
            "Background event while system biometric/keyguard dialog is shown must not relock session",
            manager.isUnlocked(LibraryCardStateRepository.PASSWORDS_KEY),
        )

        manager.endAuthPrompt()
        manager.lockAllOnAppBackground()
        assertFalse(manager.isUnlocked(LibraryCardStateRepository.PASSWORDS_KEY))
    }

    @Test
    fun transientSystemFlowProtectsAuthenticatedSessionUntilResume() {
        val manager = ProtectedSessionManager()
        manager.markAppSessionUnlocked()
        manager.markUnlocked(LibraryCardStateRepository.PASSWORDS_KEY)

        manager.markTransientSystemFlow()
        assertTrue(manager.hasActiveTransientFlow)
        manager.lockAllOnAppBackground()
        assertTrue(manager.isAppSessionUnlocked)
        assertTrue(manager.isUnlocked(LibraryCardStateRepository.PASSWORDS_KEY))

        assertTrue(manager.consumeTransientSystemFlowOnResume())
        assertFalse(manager.hasActiveTransientFlow)
        assertFalse(manager.consumeTransientSystemFlowOnResume())
    }

    @Test
    fun appSessionLocksOnlyWhenAppIsClosedNotOnRecentsOrConfigChange() {
        val manager = ProtectedSessionManager()
        assertFalse(manager.isAppSessionUnlocked)

        manager.markAppSessionUnlocked()
        manager.markUnlocked(LibraryCardStateRepository.PASSWORDS_KEY)
        assertTrue(manager.isAppSessionUnlocked)

        // Recent Apps or non-finishing destroy (config change) must not lock.
        assertFalse(ProtectedSessionManager.shouldLockOnActivityDestroy(isFinishing = false, isChangingConfigurations = false))
        assertFalse(ProtectedSessionManager.shouldLockOnActivityDestroy(isFinishing = true, isChangingConfigurations = true))
        assertFalse(ProtectedSessionManager.shouldLockOnActivityDestroy(isFinishing = false, isChangingConfigurations = true))

        // Genuine Activity close / removal locks both app session and per-collection keys.
        assertTrue(ProtectedSessionManager.shouldLockOnActivityDestroy(isFinishing = true, isChangingConfigurations = false))
        manager.lockOnAppClosed()
        assertFalse(manager.isAppSessionUnlocked)
        assertFalse(manager.isUnlocked(LibraryCardStateRepository.PASSWORDS_KEY))
    }

    @Test
    fun appLockAutoPromptOnlyFiresWhenResumedAndNotAlreadyPrompting() {
        assertTrue(
            ProtectedSessionManager.shouldAutoPromptAppLock(
                appLocked = true,
                deviceLockAvailable = true,
                isLifecycleResumed = true,
                hasAutoPrompted = false,
                authInProgress = false,
            ),
        )
        assertFalse(
            "Must never launch BiometricPrompt while Activity is stopped/paused returning from Settings",
            ProtectedSessionManager.shouldAutoPromptAppLock(
                appLocked = true,
                deviceLockAvailable = true,
                isLifecycleResumed = false,
                hasAutoPrompted = false,
                authInProgress = false,
            ),
        )
        assertFalse(
            ProtectedSessionManager.shouldAutoPromptAppLock(
                appLocked = true,
                deviceLockAvailable = true,
                isLifecycleResumed = true,
                hasAutoPrompted = true,
                authInProgress = false,
            ),
        )
        assertFalse(
            ProtectedSessionManager.shouldAutoPromptAppLock(
                appLocked = true,
                deviceLockAvailable = true,
                isLifecycleResumed = true,
                hasAutoPrompted = false,
                authInProgress = true,
            ),
        )
        assertFalse(
            ProtectedSessionManager.shouldAutoPromptAppLock(
                appLocked = true,
                deviceLockAvailable = false,
                isLifecycleResumed = true,
                hasAutoPrompted = false,
                authInProgress = false,
            ),
        )
        assertFalse(
            ProtectedSessionManager.shouldAutoPromptAppLock(
                appLocked = false,
                deviceLockAvailable = true,
                isLifecycleResumed = true,
                hasAutoPrompted = false,
                authInProgress = false,
            ),
        )
    }

    @Test
    fun biometricAutoPromptNeverRetriggersWhenExitingOrInactive() {
        assertTrue(
            ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = true,
                unlocked = false,
                isScreenActive = true,
                isLifecycleResumed = true,
                hasPrompted = false,
                isExiting = false,
            ),
        )
        assertFalse(
            ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = true,
                unlocked = false,
                isScreenActive = true,
                isLifecycleResumed = true,
                hasPrompted = false,
                isExiting = true,
            ),
        )
        assertFalse(
            ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = true,
                unlocked = false,
                isScreenActive = false,
                isLifecycleResumed = true,
                hasPrompted = false,
                isExiting = false,
            ),
        )
        assertFalse(
            ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = true,
                unlocked = false,
                isScreenActive = true,
                isLifecycleResumed = false,
                hasPrompted = false,
                isExiting = false,
            ),
        )
        assertFalse(
            ProtectedSessionManager.shouldAutoPromptBiometric(
                needsAuth = true,
                unlocked = true,
                isScreenActive = true,
                isLifecycleResumed = true,
                hasPrompted = false,
                isExiting = false,
            ),
        )
    }
}
