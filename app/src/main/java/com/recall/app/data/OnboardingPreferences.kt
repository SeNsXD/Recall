package com.recall.app.data

import android.content.Context

/** Device-local completion, deliberately outside the restored-data preference allowlist. */
class OnboardingPreferences(private val context: Context) {
    private val prefs = context.getSharedPreferences("recall_onboarding", Context.MODE_PRIVATE)
    init {
        if (!prefs.contains("initialized")) {
            // An upgrade has an earlier install time. Conservatively skip if Android cannot identify it.
            val fresh = runCatching {
                @Suppress("DEPRECATION")
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                info.firstInstallTime == info.lastUpdateTime
            }.getOrDefault(false)
            prefs.edit().putBoolean("initialized", true).putBoolean("completed", !fresh).apply()
            if (!fresh) {
                // This is an update - flag to show update tips
                prefs.edit().putBoolean("should_show_update_tips", true).apply()
            }
        }
    }
    companion object {
        const val UPDATE_TIPS_VERSION = 1
    }
    val completed get() = prefs.getBoolean("completed", true)
    /** Shown once per install/update; false for fresh installs and for users updating from before Echo. */
    val echoIntroSeen get() = prefs.getBoolean("echo_intro_seen", false)
    fun markEchoIntroSeen() { prefs.edit().putBoolean("echo_intro_seen", true).apply() }
    // "stage_v2": a backup-options step was inserted, so older saved stage numbers no longer line up.
    // Stage 5 is the feature tour. It is only entered from Start Fresh, never after a restore, and it returns to stage 3.
    val stage get() = prefs.getInt("stage_v2", 0).coerceIn(0, 5)
    fun advance(stage: Int) { prefs.edit().putInt("stage_v2", stage.coerceIn(0, 5)).apply() }
    /** True once a Google Drive or Legacy Backup restore finished during onboarding (the restored data may already hold the person's name). */
    val restoredDuringOnboarding get() = prefs.getBoolean("restored_during_onboarding", false)
    fun markRestored() { prefs.edit().putBoolean("restored_during_onboarding", true).apply() }
    val deferredDriveSetup get() = prefs.getBoolean("deferred_drive_setup", false)
    fun markDeferredDriveSetup() { prefs.edit().putBoolean("deferred_drive_setup", true).apply() }
    fun clearDeferredDriveSetup() { prefs.edit().putBoolean("deferred_drive_setup", false).apply() }
    fun complete() {
        prefs.edit().putBoolean("completed", true).apply()
        (context.applicationContext as com.recall.app.RecallApplication).backupRepository.refreshAutomaticSchedule()
    }
    /**
     * The "What's new" tips show once per [UPDATE_TIPS_VERSION]: after setup on a fresh install, and on the first
     * launch after an update that raised the version. Raise [UPDATE_TIPS_VERSION] only when there are new tips to show.
     */
    val shouldShowUpdateTips get() = prefs.getInt("update_tips_seen_version", 0) < UPDATE_TIPS_VERSION
    fun markUpdateTipsSeen() { prefs.edit().putInt("update_tips_seen_version", UPDATE_TIPS_VERSION).apply() }
    fun markAsUpdate() { prefs.edit().putInt("update_tips_seen_version", 0).apply() }
}
