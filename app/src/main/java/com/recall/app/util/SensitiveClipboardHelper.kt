package com.recall.app.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.util.Base64
import androidx.work.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

object SensitiveClipboardHelper {

    private const val PREFS_NAME = "recall_clipboard_security"
    private const val KEY_PENDING_SALT = "pending_clear_salt"
    private const val KEY_PENDING_HASH = "pending_clear_hash"
    private const val KEY_PENDING_EXPIRY = "pending_clear_expiry"
    private const val KEY_MIGRATED_V2 = "clipboard_security_migrated_v2"
    private const val WORK_NAME = "recall_sensitive_clipboard_clear"

    // Legacy keys to purge
    private const val LEGACY_KEY_PENDING_TEXT = "pending_clear_text"

    @Volatile
    private var pendingClearSalt: ByteArray? = null

    @Volatile
    private var pendingClearHash: ByteArray? = null

    @Volatile
    private var pendingClearAt: Long = 0L

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val clearRunnable = Runnable {
        clearIfExpiredInternal()
    }

    private var appContext: Context? = null

    /**
     * One-time migration: deletes any legacy recall_clipboard_security.xml entries
     * that stored plaintext credentials, and cancels any queued WorkManager tasks
     * whose input data carried the raw plaintext.
     */
    fun migrateLegacyStorage(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.contains(LEGACY_KEY_PENDING_TEXT) || !prefs.getBoolean(KEY_MIGRATED_V2, false)) {
            prefs.edit().clear().putBoolean(KEY_MIGRATED_V2, true).apply()
            try {
                WorkManager.getInstance(app).cancelUniqueWork(WORK_NAME)
            } catch (_: Exception) {}
        }
    }

    /**
     * Cryptographically hashes [text] with [salt] using SHA-256.
     * Never stores or persists [text].
     */
    internal fun computeHash(text: CharSequence, salt: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(text.toString().toByteArray(Charsets.UTF_8))
        return md.digest()
    }

    internal fun matchesHash(candidate: CharSequence?, expectedHash: ByteArray, salt: ByteArray): Boolean {
        if (candidate == null) return false
        val computed = computeHash(candidate, salt)
        return MessageDigest.isEqual(computed, expectedHash)
    }

    /**
     * Copies sensitive text (credit card, password, recovery key) to the clipboard:
     * - Marks with ClipDescription.EXTRA_IS_SENSITIVE so Android hides it from clipboard preview overlays.
     * - Computes a salted SHA-256 hash. Plaintext is NEVER persisted to disk or WorkManager.
     * - Schedules automatic purge after [autoClearMs] (default 30 seconds).
     * - Enqueues a WorkManager task carrying only the salt and hash to survive process death.
     */
    fun copySensitive(
        context: Context,
        label: String,
        text: String,
        autoClearMs: Long = 30_000L
    ) {
        val app = context.applicationContext
        appContext = app
        migrateLegacyStorage(app)

        val clip = ClipData.newPlainText(label, text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(clip)

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = computeHash(text, salt)
        val expiry = System.currentTimeMillis() + autoClearMs

        pendingClearSalt = salt
        pendingClearHash = hash
        pendingClearAt = expiry

        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(hash, Base64.NO_WRAP)

        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_PENDING_SALT, saltB64)
            .putString(KEY_PENDING_HASH, hashB64)
            .putLong(KEY_PENDING_EXPIRY, expiry)
            .putBoolean(KEY_MIGRATED_V2, true)
            .apply()

        mainHandler.removeCallbacks(clearRunnable)
        mainHandler.postDelayed(clearRunnable, autoClearMs)

        // Enqueue WorkManager job to survive process termination; only pass hash & salt
        try {
            val clearRequest = OneTimeWorkRequestBuilder<ClipboardClearWorker>()
                .setInitialDelay(autoClearMs, TimeUnit.MILLISECONDS)
                .setInputData(
                    workDataOf(
                        ClipboardClearWorker.KEY_SALT to saltB64,
                        ClipboardClearWorker.KEY_EXPECTED_HASH to hashB64,
                    )
                )
                .build()
            WorkManager.getInstance(app).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                clearRequest
            )
        } catch (_: Exception) {}
    }

    /**
     * Called when MainActivity enters foreground (onResume).
     * On Android 10+ (API 29+), background clipboard inspection throws SecurityException.
     * When returning to foreground, check if a sensitive copy expired and clear it immediately if matching.
     */
    fun checkAndClear(context: Context) {
        val app = context.applicationContext
        appContext = app
        migrateLegacyStorage(app)

        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val salt = pendingClearSalt ?: prefs.getString(KEY_PENDING_SALT, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return
        val hash = pendingClearHash ?: prefs.getString(KEY_PENDING_HASH, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return
        val expiry = if (pendingClearAt > 0L) pendingClearAt else prefs.getLong(KEY_PENDING_EXPIRY, 0L)
        val now = System.currentTimeMillis()

        if (now >= expiry) {
            clearClipboardIfMatchesHash(app, hash, salt)
            pendingClearSalt = null
            pendingClearHash = null
            pendingClearAt = 0L
            prefs.edit().remove(KEY_PENDING_SALT).remove(KEY_PENDING_HASH).remove(KEY_PENDING_EXPIRY).apply()
            mainHandler.removeCallbacks(clearRunnable)
            try { WorkManager.getInstance(app).cancelUniqueWork(WORK_NAME) } catch (_: Exception) {}
        } else {
            mainHandler.removeCallbacks(clearRunnable)
            mainHandler.postDelayed(clearRunnable, expiry - now)
        }
    }

    private fun clearIfExpiredInternal() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val salt = pendingClearSalt ?: prefs.getString(KEY_PENDING_SALT, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return
        val hash = pendingClearHash ?: prefs.getString(KEY_PENDING_HASH, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return
        val expiry = if (pendingClearAt > 0L) pendingClearAt else prefs.getLong(KEY_PENDING_EXPIRY, 0L)

        if (System.currentTimeMillis() >= expiry) {
            clearClipboardIfMatchesHash(ctx, hash, salt)
            pendingClearSalt = null
            pendingClearHash = null
            pendingClearAt = 0L
            prefs.edit().remove(KEY_PENDING_SALT).remove(KEY_PENDING_HASH).remove(KEY_PENDING_EXPIRY).apply()
        }
    }

    internal fun clearClipboardIfMatchesHash(context: Context, expectedHash: ByteArray, salt: ByteArray) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            val current = cm.primaryClip
            if (current != null && current.itemCount > 0) {
                val clipText = current.getItemAt(0)?.text
                if (matchesHash(clipText, expectedHash, salt)) {
                    cm.clearPrimaryClip()
                }
            }
        } catch (_: Exception) {
            // Silently caught if in background on Android 10+; checkAndClear() will purge on resume.
        }
    }
}

class ClipboardClearWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    companion object {
        const val KEY_SALT = "salt"
        const val KEY_EXPECTED_HASH = "expected_hash"
    }

    override suspend fun doWork(): Result {
        val saltB64 = inputData.getString(KEY_SALT) ?: return Result.success()
        val hashB64 = inputData.getString(KEY_EXPECTED_HASH) ?: return Result.success()
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expectedHash = Base64.decode(hashB64, Base64.NO_WRAP)
        SensitiveClipboardHelper.clearClipboardIfMatchesHash(applicationContext, expectedHash, salt)
        return Result.success()
    }
}
