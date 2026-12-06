package com.recall.app.ui.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.ClipData
import androidx.core.content.FileProvider
import java.io.File

/** Shares only an existing Recall-owned drop image, without mutating its row or expiry. */
fun shareTemporaryImage(context: Context, file: File, displayName: String, mimeType: String?): OpenResult = try {
    val ownedRoot = File(context.filesDir, "drop").canonicalFile
    val ownedFile = file.canonicalFile
    require(ownedFile.isFile && ownedFile.path.startsWith(ownedRoot.path + File.separator))
    val mime = mimeType?.takeIf { it.startsWith("image/") }
        ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
            ?.takeIf { it.startsWith("image/") }
        ?: error("Unsupported image type")
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", ownedFile, displayName)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, displayName, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share image").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    })
    OpenResult.Opened
} catch (_: ActivityNotFoundException) { OpenResult.NoApp }
catch (_: Exception) { OpenResult.Failed }

enum class OpenResult { Opened, NoApp, Failed }

/**
 * Opens a Drop file with an installed app via ACTION_VIEW and a content:// FileProvider URI
 * (never file://) with temporary read permission. The provider reports [displayName] to the viewer.
 */
fun openDropFile(context: Context, file: File, displayName: String, mimeType: String?): OpenResult {
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file, displayName)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType ?: "*/*")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
        OpenResult.Opened
    } catch (_: ActivityNotFoundException) {
        OpenResult.NoApp
    } catch (_: Exception) {
        OpenResult.Failed
    }
}
