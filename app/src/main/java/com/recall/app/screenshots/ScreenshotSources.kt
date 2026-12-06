package com.recall.app.screenshots

import android.content.Context
import android.net.Uri
import android.provider.MediaStore

/**
 * Remembers which gallery picture each auto-imported screenshot came from, so deleting the screenshot in Recall can
 * optionally delete the original from the phone too. Kept in a small preferences file (no database change).
 */
object ScreenshotSources {
    private const val PREFS = "recall_screenshot_sources"
    private fun key(knowledgeId: Long) = "src_$knowledgeId"

    fun record(context: Context, knowledgeId: Long, source: Uri) {
        // Only real gallery (MediaStore) pictures can be deleted later; picker or other uris cannot.
        if (!source.toString().startsWith(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString())) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key(knowledgeId), source.toString()).apply()
    }

    /** The gallery original of this screenshot, or null if unknown or it no longer exists on the phone. */
    fun existingOriginal(context: Context, knowledgeId: Long): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(knowledgeId), null) ?: return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val exists = runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media._ID), null, null, null)?.use { it.moveToFirst() } == true
        }.getOrDefault(false)
        return if (exists) uri else null
    }

    fun forget(context: Context, knowledgeId: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(key(knowledgeId)).apply()
    }
}
